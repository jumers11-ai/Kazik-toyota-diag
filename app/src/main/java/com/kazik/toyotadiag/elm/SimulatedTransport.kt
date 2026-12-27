package com.kazik.toyotadiag.elm

import com.kazik.toyotadiag.obd.ObdPid
import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sin
import kotlin.random.Random

/**
 * A fully software ELM327 + virtual Toyota ECU, so every screen (dashboard, DTC scan,
 * active tests, adaptations, service functions) can be exercised end to end without any
 * real adapter or car. It answers the exact AT/OBD/UDS byte strings [Elm327Manager],
 * [com.kazik.toyotadiag.obd.ObdService], [com.kazik.toyotadiag.uds.UdsClient] and
 * [com.kazik.toyotadiag.kwp.Kwp2000Client] send, on a background thread, so from the
 * rest of the app's point of view it behaves exactly like [BluetoothTransport].
 */
class SimulatedTransport : Elm327Transport {

    override val name: String = "Simulated Toyota ECU (demo mode)"

    private val toDevice = PipedOutputStream()
    private val fromDeviceSink = PipedOutputStream()
    private lateinit var toDeviceIn: PipedInputStream
    private lateinit var fromDeviceOut: PipedInputStream
    private var running = AtomicBoolean(false)
    private var worker: Thread? = null
    private val engine = SimulatedEcu()

    override val isOpen: Boolean get() = running.get()

    @Throws(IOException::class)
    override fun open() {
        toDeviceIn = PipedInputStream(toDevice, 8192)
        fromDeviceOut = PipedInputStream(fromDeviceSink, 1 shl 20)
        running.set(true)
        worker = Thread({ runLoop() }, "simulated-ecu").apply { isDaemon = true; start() }
    }

    override fun inputStream() = fromDeviceOut
    override fun outputStream() = toDevice

    override fun close() {
        running.set(false)
        runCatching { toDevice.close() }
        runCatching { fromDeviceSink.close() }
        worker?.interrupt()
    }

    private fun runLoop() {
        val buf = StringBuilder()
        val readBuf = ByteArray(256)
        try {
            while (running.get()) {
                val n = toDeviceIn.read(readBuf)
                if (n < 0) break
                for (i in 0 until n) {
                    val c = readBuf[i].toInt().toChar()
                    if (c == '\r' || c == '\n') {
                        if (buf.isNotEmpty()) {
                            val cmd = buf.toString().trim()
                            buf.clear()
                            val response = engine.handle(cmd)
                            write(response + "\r>")
                        }
                    } else {
                        buf.append(c)
                    }
                }
            }
        } catch (_: IOException) {
            // Transport closed — normal on disconnect.
        }
    }

    private fun write(s: String) {
        runCatching {
            fromDeviceSink.write(s.toByteArray(Charsets.US_ASCII))
            fromDeviceSink.flush()
        }
    }
}

/**
 * Minimal but believable virtual ECU: idles at a realistic RPM/voltage/temperature,
 * answers Mode 01 live data, Mode 03/04/07 DTCs (seeded with a couple of real Toyota
 * codes so the DTC screen and catalog lookup have something to show), UDS 0x22/0x2E
 * customization DIDs with a tiny in-memory store so writes round-trip on read-back, and
 * KWP2000 Mode 0x30 active-test acknowledgements.
 */
private class SimulatedEcu {
    private val startedAt = System.currentTimeMillis()
    private var headerOn = true
    private var protocol = ObdProtocol.ISO_15765_11_500
    private var header = "7E0"
    private var confirmedDtc = mutableListOf("P0171", "P0420", "C1551")
    private var pendingDtc = mutableListOf("P0300")
    private val didStore = HashMap<Int, IntArray>().apply {
        put(0xF190, "JTDBR32E720123456".map { it.code }.toIntArray()) // simulated VIN
        put(0x1001, intArrayOf(0x01)) // simulated customization byte (e.g. door-lock mode)
        put(0x1002, intArrayOf(0x02)) // simulated customization byte (e.g. light timer)
    }
    private var rpm = 820.0

    fun handle(cmdRaw: String): String {
        val cmd = cmdRaw.uppercase()
        return when {
            cmd.startsWith("ATZ") -> "ELM327 v1.5 (SIMULATED)"
            cmd.startsWith("ATE0") -> "OK"
            cmd.startsWith("ATL0") -> "OK"
            cmd.startsWith("ATS0") -> "OK"
            cmd.startsWith("ATH1") -> { headerOn = true; "OK" }
            cmd.startsWith("ATH0") -> { headerOn = false; "OK" }
            cmd.startsWith("ATAL") -> "OK"
            cmd.startsWith("ATCAF") -> "OK"
            cmd.startsWith("ATCRA") -> "OK"
            cmd.startsWith("ATSH") -> { header = cmd.removePrefix("ATSH"); "OK" }
            cmd.startsWith("ATSP") -> { "OK" }
            cmd.startsWith("ATDPN") -> "A6"
            cmd.startsWith("AT") -> "OK"
            cmd.startsWith("01") -> handleMode01(cmd.removePrefix("01"))
            cmd == "03" -> dtcResponse(0x43, confirmedDtc)
            cmd == "07" -> dtcResponse(0x47, pendingDtc)
            cmd == "0A" -> dtcResponse(0x4A, emptyList())
            cmd == "04" -> { confirmedDtc = mutableListOf(); pendingDtc = mutableListOf(); frame("44") }
            cmd.startsWith("0902") -> vinResponse()
            cmd.startsWith("22") -> readDidResponse(cmd.removePrefix("22"))
            cmd.startsWith("2E") -> writeDidResponse(cmd.removePrefix("2E"))
            cmd.startsWith("19") -> udsDtcResponse(cmd.removePrefix("19"))
            cmd.startsWith("14") -> { confirmedDtc = mutableListOf(); pendingDtc = mutableListOf(); frame("54") }
            cmd.startsWith("3E") -> frame("7E")
            cmd.startsWith("10") -> frame("50" + cmd.removePrefix("10"))
            cmd.startsWith("30") -> frame("70" + cmd.take(2)) // KWP IOControl positive response echo
            cmd.startsWith("31") -> frame("71" + cmd.drop(2))
            cmd.startsWith("21") -> frame("61" + cmd.removePrefix("21") + "00")
            cmd.startsWith("1A") -> frame("5A" + cmd.removePrefix("1A") + "4B5A45313248") // "KZE12H"
            else -> "NO DATA"
        }
    }

    private fun frame(dataHex: String): String {
        if (!headerOn) return dataHex
        val len = dataHex.length / 2
        return "$header " + "%02X".format(len) + dataHex
    }

    private fun handleMode01(pidHex: String): String {
        val pid = pidHex.take(2).toIntOrNull(16) ?: return "NO DATA"
        val t = (System.currentTimeMillis() - startedAt) / 1000.0
        rpm = 820 + 60 * sin(t / 2.0) + Random.nextInt(-5, 5)
        val data: IntArray = when (pid) {
            0x00 -> intArrayOf(0xBE, 0x1F, 0xB8, 0x10) // supported PIDs bitmap (placeholder)
            0x04 -> intArrayOf(45 + Random.nextInt(0, 5))
            0x05 -> intArrayOf(90) // 50°C
            0x06, 0x07, 0x08, 0x09 -> intArrayOf(128 + Random.nextInt(-3, 3))
            0x0A -> intArrayOf(45)
            0x0B -> intArrayOf(35 + Random.nextInt(0, 10))
            0x0C -> { val v = rpm.toInt() * 4; intArrayOf((v shr 8) and 0xFF, v and 0xFF) }
            0x0D -> intArrayOf(0)
            0x0E -> intArrayOf(138)
            0x0F -> intArrayOf(65)
            0x10 -> intArrayOf(0x01, 0x90)
            0x11 -> intArrayOf(14)
            0x1F -> { val s = t.toInt(); intArrayOf((s shr 8) and 0xFF, s and 0xFF) }
            0x2F -> intArrayOf(180)
            0x33 -> intArrayOf(101)
            0x42 -> intArrayOf(0x37, 0x50) // ~14.16 V
            0x46 -> intArrayOf(58)
            0xE6 -> intArrayOf(0x66)
            0xEF -> intArrayOf(0x00, 0x02) // fuel pump bit set, idle
            else -> return "NO DATA"
        }
        val hex = data.joinToString("") { "%02X".format(it) }
        return frame("41" + "%02X".format(pid) + hex)
    }

    private fun dtcResponse(respByte: Int, codes: List<String>): String {
        val sb = StringBuilder("%02X".format(respByte))
        sb.append("%02X".format(codes.size))
        for (code in codes) sb.append(encodeDtc(code))
        return frame(sb.toString())
    }

    private fun udsDtcResponse(rest: String): String {
        if (!rest.startsWith("02")) return "NO DATA"
        val mask = rest.drop(2).take(2).toIntOrNull(16) ?: 0x08
        val codes = if (mask == 0x08) confirmedDtc else pendingDtc
        val sb = StringBuilder("5902%02X".format(mask))
        for (code in codes) sb.append(encodeDtc(code)).append("08")
        return frame(sb.toString())
    }

    private fun encodeDtc(code: String): String {
        val letterBits = when (code[0]) { 'P' -> 0; 'C' -> 1; 'B' -> 2; else -> 3 }
        val firstDigit = code[1].digitToIntOrNull() ?: 0
        val hi = (letterBits shl 6) or (firstDigit shl 4) or (code[2].digitToIntOrNull(16) ?: 0)
        val lo = code.substring(3).toIntOrNull(16) ?: 0
        return "%02X%02X".format(hi, lo)
    }

    private fun vinResponse(): String {
        val vinBytes = didStore[0xF190] ?: IntArray(0)
        val hex = vinBytes.joinToString("") { "%02X".format(it and 0xFF) }
        return frame("4902" + "01" + hex)
    }

    private fun readDidResponse(rest: String): String {
        val did = rest.take(4).toIntOrNull(16) ?: return "NO DATA"
        val value = didStore[did] ?: return "NO DATA"
        val hex = value.joinToString("") { "%02X".format(it and 0xFF) }
        return frame("62" + "%04X".format(did) + hex)
    }

    private fun writeDidResponse(rest: String): String {
        val did = rest.take(4).toIntOrNull(16) ?: return "NO DATA"
        val payloadHex = rest.drop(4)
        val bytes = payloadHex.chunked(2).mapNotNull { it.toIntOrNull(16) }.toIntArray()
        didStore[did] = bytes
        return frame("6E" + "%04X".format(did))
    }
}
