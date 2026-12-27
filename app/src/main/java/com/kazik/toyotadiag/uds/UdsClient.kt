package com.kazik.toyotadiag.uds

import com.kazik.toyotadiag.elm.Elm327Manager
import com.kazik.toyotadiag.elm.ElmResult
import com.kazik.toyotadiag.obd.DtcEntry
import com.kazik.toyotadiag.obd.DtcStatus
import com.kazik.toyotadiag.obd.decodeDtcBytes
import com.kazik.toyotadiag.util.Hex

/**
 * UDS (ISO 14229) client over ISO 15765-4 CAN, for the 2005+ Toyota/Lexus ECUs that the
 * catalog's `customize_item_definitions` (adaptations/calibrations) and `diagnostic_codes`
 * (DTCs) are keyed against. The ELM327's own ATCAF1 ISO-TP engine does the multi-frame
 * segmentation/flow-control, so this layer only has to send the service bytes after
 * selecting the right `ATSH` header — exactly like the desktop suite's send_raw_isotp,
 * minus manual framing.
 */
class UdsClient(private val elm: Elm327Manager) {

    private var currentHeader: String? = null

    private suspend fun selectEcu(ecu: ToyotaEcu) {
        if (currentHeader != ecu.txHeader) {
            elm.setHeader(ecu.txHeader)
            elm.setCanReceiveFilter(ecu.rxHeader)
            currentHeader = ecu.txHeader
        }
    }

    /** Service 0x3E — TesterPresent, needed to hold a non-default diagnostic session open. */
    suspend fun testerPresent(ecu: ToyotaEcu) {
        selectEcu(ecu)
        elm.sendHex("3E00")
    }

    /** Service 0x10 — DiagnosticSessionControl (0x03 = extended, needed for most writes). */
    suspend fun startExtendedSession(ecu: ToyotaEcu): Boolean {
        selectEcu(ecu)
        val res = elm.sendHex("1003")
        return (res as? ElmResult.Ok)?.lines?.any { it.contains("50", true) } == true
    }

    /** Service 0x27 — SecurityAccess seed/key exchange (vendor algorithm not published here). */
    suspend fun requestSecuritySeed(ecu: ToyotaEcu, level: Int = 0x01): IntArray? {
        selectEcu(ecu)
        val res = elm.sendHex("27%02X".format(level))
        val lines = (res as? ElmResult.Ok)?.lines ?: return null
        for (raw in lines) {
            val bytes = Hex.parseCanFrame(raw)?.payload ?: continue
            if (bytes.size > 2 && bytes[0] == 0x67) return bytes.copyOfRange(2, bytes.size)
        }
        return null
    }

    /** Service 0x22 — ReadDataByIdentifier, used for live PIDs/DIDs and customization values. */
    suspend fun readDid(ecu: ToyotaEcu, did: Int): IntArray? {
        selectEcu(ecu)
        val res = elm.sendHex("22%04X".format(did))
        val lines = (res as? ElmResult.Ok)?.lines ?: return null
        for (raw in lines) {
            val bytes = Hex.parseCanFrame(raw)?.payload ?: continue
            if (bytes.size >= 3 && bytes[0] == 0x62) {
                val respDid = (bytes[1] shl 8) or bytes[2]
                if (respDid == did) return bytes.copyOfRange(3, bytes.size)
            }
        }
        return null
    }

    /** Service 0x2E — WriteDataByIdentifier, used to push a customization/adaptation value. */
    suspend fun writeDid(ecu: ToyotaEcu, did: Int, payload: IntArray): Boolean {
        selectEcu(ecu)
        val req = "2E%04X%s".format(did, Hex.toHex(payload))
        val res = elm.sendHex(req, timeoutMs = 3000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return false
        return lines.any { raw ->
            val bytes = Hex.parseCanFrame(raw)?.payload ?: return@any false
            bytes.size >= 3 && bytes[0] == 0x6E && ((bytes[1] shl 8) or bytes[2]) == did
        }
    }

    /** Service 0x31 — RoutineControl, the modern-UDS equivalent of KWP2000 Mode 0x30 active tests. */
    suspend fun routineControl(ecu: ToyotaEcu, subFunction: Int, routineId: Int, params: IntArray = IntArray(0)): IntArray? {
        selectEcu(ecu)
        val req = "31%02X%04X%s".format(subFunction, routineId, Hex.toHex(params))
        val res = elm.sendHex(req, timeoutMs = 3000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return null
        for (raw in lines) {
            val bytes = Hex.parseCanFrame(raw)?.payload ?: continue
            if (bytes.size >= 4 && bytes[0] == 0x71) return bytes.copyOfRange(4, bytes.size)
        }
        return null
    }

    /** Service 0x19 0x02 — ReadDTCInformation (reportDTCByStatusMask). statusMask 0x08=confirmed, 0x04=pending. */
    suspend fun readDtc(ecu: ToyotaEcu, statusMask: Int): List<DtcEntry> {
        selectEcu(ecu)
        val status = when (statusMask) {
            0x08 -> DtcStatus.CONFIRMED
            0x04 -> DtcStatus.PENDING
            else -> DtcStatus.PERMANENT
        }
        val res = elm.sendHex("1902%02X".format(statusMask), timeoutMs = 3000)
        val lines = (res as? ElmResult.Ok)?.lines ?: return emptyList()
        val out = ArrayList<DtcEntry>()
        for (raw in lines) {
            val bytes = Hex.parseCanFrame(raw)?.payload ?: continue
            if (bytes.size < 2 || bytes[0] != 0x59 || bytes[1] != 0x02) continue
            var i = 2 // skip service+subfunction byte (statusAvailabilityMask already consumed)
            while (i + 2 < bytes.size) {
                val code = decodeDtcBytes(bytes[i], bytes[i + 1])
                if (code != null) out.add(DtcEntry(code, status, ecu.displayName))
                i += 3 // 2 code bytes + 1 status byte (ISO 14229-1 DTCAndStatusRecord)
            }
        }
        return out
    }

    /** Service 0x14 — ClearDiagnosticInformation (group 0xFFFFFF = all DTCs). */
    suspend fun clearDtc(ecu: ToyotaEcu): Boolean {
        selectEcu(ecu)
        val res = elm.sendHex("14FFFFFF", timeoutMs = 5000)
        return (res as? ElmResult.Ok)?.lines?.any { raw ->
            val bytes = Hex.parseCanFrame(raw)?.payload
            bytes != null && bytes.isNotEmpty() && bytes[0] == 0x54
        } == true
    }

    /** Pings every known Toyota CAN ECU with TesterPresent and reports who answers. */
    suspend fun scanEcus(): List<ToyotaEcu> {
        val found = ArrayList<ToyotaEcu>()
        for (ecu in ToyotaEcu.entries) {
            selectEcu(ecu)
            val res = elm.sendHex("3E00", timeoutMs = 400)
            if (res is ElmResult.Ok && res.lines.isNotEmpty() &&
                res.lines.none { it.contains("NO DATA", true) }
            ) {
                found.add(ecu)
            }
        }
        return found
    }
}
