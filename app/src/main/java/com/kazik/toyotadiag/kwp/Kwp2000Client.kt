package com.kazik.toyotadiag.kwp

import com.kazik.toyotadiag.elm.Elm327Manager
import com.kazik.toyotadiag.elm.ElmResult
import com.kazik.toyotadiag.uds.ToyotaKLineEcu
import com.kazik.toyotadiag.util.Hex

/**
 * KWP2000 (ISO 14230) / ISO 9141-2 client for pre-2005 K-Line Toyota ECUs — the format
 * the desktop suite's toyota_active_tests.py and kwp2000_probe.py drive directly through
 * J2534. The ELM327 handles the 0x68/target/source header and checksum once `ATSH` is
 * set, so this layer only has to send the KWP service bytes, exactly mirroring
 * `E12_MODE30_COMMANDS` but parameterised by ECU address instead of hard-coded to the
 * Corolla E12's 0xEA engine ECU.
 */
class Kwp2000Client(private val elm: Elm327Manager) {

    private var currentHeader: String? = null

    private suspend fun selectEcu(ecuAddr: Int, testerAddr: Int = ToyotaKLineEcu.TESTER_ADDR) {
        // 0x68 = KWP2000 physical addressing, data-length-in-header format byte used
        // throughout the desktop suite's captured Techstream frames.
        val header = "68%02X%02X".format(ecuAddr, testerAddr)
        if (currentHeader != header) {
            elm.setHeader(header)
            currentHeader = header
        }
    }

    /** Mode 0x30 (IOControlByLocalIdentifier) — Techstream-captured Active Test frame. */
    suspend fun ioControlMask(ecuAddr: Int, testId: Int, mask: Int, on: Boolean): Boolean {
        selectEcu(ecuAddr)
        val req = "30%02X%02X%02X".format(testId, mask, if (on) mask else 0x00)
        val res = elm.sendHex(req, timeoutMs = 1000)
        return res is ElmResult.Ok
    }

    /** Mode 0x30 one-byte-parameter variant (e.g. injection volume / ISC step). */
    suspend fun ioControlByte(ecuAddr: Int, testId: Int, value: Int): Boolean {
        selectEcu(ecuAddr)
        val req = "30%02X%02X".format(testId, value)
        val res = elm.sendHex(req, timeoutMs = 1000)
        return res is ElmResult.Ok
    }

    /** Mode 0x21 — custom PID read by local identifier (Toyota's legacy enhanced data list). */
    suspend fun readCustomPid(ecuAddr: Int, localId: Int): IntArray? {
        selectEcu(ecuAddr)
        val res = elm.sendHex("21%02X".format(localId), timeoutMs = 1000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return null
        for (raw in lines) {
            val bytes = Hex.toBytes(raw)
            if (bytes.size >= 2 && bytes[0] == 0x61 && bytes[1] == localId) {
                return bytes.copyOfRange(2, bytes.size)
            }
        }
        return null
    }

    /** Mode 0x1A — ECU identification record (part number / calibration ID). */
    suspend fun readEcuIdentification(ecuAddr: Int, recordId: Int = 0x80): String? {
        selectEcu(ecuAddr)
        val res = elm.sendHex("1A%02X".format(recordId), timeoutMs = 1000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return null
        for (raw in lines) {
            val bytes = Hex.toBytes(raw)
            if (bytes.size >= 2 && bytes[0] == 0x5A) {
                return bytes.drop(2).map { it.toChar() }.joinToString("").trim('\u0000', ' ')
            }
        }
        return null
    }

    /** Mode 0x01 (legacy, non-CAN) live data read — same PID space, raw KWP framing. */
    suspend fun readMode01(ecuAddr: Int, pid: Int): IntArray? {
        selectEcu(ecuAddr)
        val res = elm.sendHex("01%02X".format(pid), timeoutMs = 1000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return null
        for (raw in lines) {
            val bytes = Hex.toBytes(raw)
            if (bytes.size >= 2 && bytes[0] == 0x41 && bytes[1] == pid) {
                return bytes.copyOfRange(2, bytes.size)
            }
        }
        return null
    }

    /** Mode 0x03 — confirmed DTCs, legacy K-Line framing (no length-byte wrapper like CAN). */
    suspend fun readDtc(ecuAddr: Int): List<String> {
        selectEcu(ecuAddr)
        val res = elm.sendHex("03", timeoutMs = 2000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return emptyList()
        val out = ArrayList<String>()
        for (raw in lines) {
            val bytes = Hex.toBytes(raw)
            if (bytes.isEmpty() || bytes[0] != 0x43) continue
            var i = 1
            while (i + 1 < bytes.size) {
                com.kazik.toyotadiag.obd.decodeDtcBytes(bytes[i], bytes[i + 1])?.let(out::add)
                i += 2
            }
        }
        return out
    }

    /** Mode 0x04 — clear DTCs on the currently addressed K-Line ECU. */
    suspend fun clearDtc(ecuAddr: Int): Boolean {
        selectEcu(ecuAddr)
        return elm.sendHex("04", timeoutMs = 3000) is ElmResult.Ok
    }
}

/**
 * The exact Active Test catalogue captured from Techstream on the Corolla E12 engine ECU
 * (toyota_active_tests.py `E12_ACTIVE_TESTS`), generalised so any K-Line engine ECU
 * address can be targeted. "mask" tests toggle a relay/VSV bit; "byte" tests set a raw
 * one-byte actuator parameter (injector volume trim, ISC step position).
 */
enum class KwpTestKind { MASK, BYTE }

data class KwpActiveTest(
    val key: String,
    val nameRes: String,
    val descRes: String,
    val kind: KwpTestKind,
    val testId: Int,
    val maskOrValue: Int,
    val watchPid: Int,
    val requiresEngineStopped: Boolean = false,
)

val CorollaE12ActiveTests = listOf(
    KwpActiveTest("T05_B02", "Fuel pump relay", "Primes the fuel line; listen for the pump", KwpTestKind.MASK, 0x05, 0x02, 0xEF),
    KwpActiveTest("T05_B10", "EVAP purge VSV", "Pulses the EVAP canister purge valve", KwpTestKind.MASK, 0x05, 0x10, 0xEF),
    KwpActiveTest("T09_B01", "Idle fuel-cut prohibit", "Disables idle fuel cut", KwpTestKind.MASK, 0x09, 0x01, 0xEF),
    KwpActiveTest("T09_B02", "TC-TE1 terminal", "Forces the engine into check-connector mode", KwpTestKind.MASK, 0x09, 0x02, 0xEF),
    KwpActiveTest("T04_B01", "A/C compressor cut", "Cuts the A/C compressor clutch", KwpTestKind.MASK, 0x04, 0x01, 0xEF),
    KwpActiveTest("T01_V40", "Injection volume −12.5%", "Trims injector pulse width down", KwpTestKind.BYTE, 0x01, 0x40, 0xEF),
    KwpActiveTest("T01_VFF", "Injection volume +24.8%", "Trims injector pulse width up", KwpTestKind.BYTE, 0x01, 0xFF, 0xEF),
    KwpActiveTest("T02_V66", "ISC step 0x66", "Commands idle air control valve position", KwpTestKind.BYTE, 0x02, 0x66, 0xE6, requiresEngineStopped = true),
    KwpActiveTest("T02_V5D", "ISC step 0x5D", "Commands idle air control valve position", KwpTestKind.BYTE, 0x02, 0x5D, 0xE6, requiresEngineStopped = true),
)
