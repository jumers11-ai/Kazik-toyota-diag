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
    private var confirmedDtc = mutableListOf("P0171", "P0420", "C1551", "P0135")
    private var pendingDtc = mutableListOf("P0300")
    private var permanentDtc = mutableListOf("P0171")

    // Real catalog.sqlite adaptations (now bundled in the APK) carry arbitrary writeDid
    // values per vehicle/ECU — unknown ahead of time. Rather than only answering a
    // couple of hardcoded demo DIDs, any DID that's read for the first time is lazily
    // created with a plausible default so every real catalog-sourced adaptation round
    // trips (read → write → read-back-verify) exactly like it would on a real ECU.
    private val didStore = HashMap<Int, IntArray>().apply {
        put(0xF190, "JTDBR32E720123456".map { it.code }.toIntArray()) // simulated VIN
        put(0x1001, intArrayOf(0x01)) // simulated customization byte (e.g. door-lock mode)
        put(0x1002, intArrayOf(0x02)) // simulated customization byte (e.g. light timer)
    }

    private fun didDefault(did: Int): IntArray =
        didStore.getOrPut(did) { intArrayOf(0x00, 0x00, 0x00, 0x00) }

    // ─────────────────────── Driving-cycle model (for believable live data) ───────────────────────
    private var rpm = 820.0
    private var speedKmh = 0.0
    private var throttlePct = 0.0
    private var coolantC = 22.0 // cold start, warms up like a real engine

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
            cmd.startsWith("02") -> handleFreezeFrame(cmd.removePrefix("02"))
            cmd == "03" -> dtcResponse(0x43, confirmedDtc)
            cmd == "07" -> dtcResponse(0x47, pendingDtc)
            cmd == "0A" -> dtcResponse(0x4A, permanentDtc)
            cmd == "04" -> { confirmedDtc = mutableListOf(); pendingDtc = mutableListOf(); permanentDtc = mutableListOf(); frame("44") }
            cmd.startsWith("0902") -> vinResponse()
            cmd.startsWith("22") -> readDidResponse(cmd.removePrefix("22"))
            cmd.startsWith("2E") -> writeDidResponse(cmd.removePrefix("2E"))
            cmd.startsWith("19") -> udsDtcResponse(cmd.removePrefix("19"))
            cmd.startsWith("14") -> { confirmedDtc = mutableListOf(); pendingDtc = mutableListOf(); permanentDtc = mutableListOf(); frame("54") }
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
        val data = pidData(pid) ?: return "NO DATA"
        val hex = data.joinToString("") { "%02X".format(it) }
        return frame("41" + "%02X".format(pid) + hex)
    }

    /**
     * Mode 02 (freeze frame) — only "captured" once at least one confirmed DTC exists,
     * same as a real ECU which only stores a snapshot when a fault sets the MIL. Reuses
     * the live Mode 01 model so the frozen values stay internally consistent with it.
     */
    private fun handleFreezeFrame(rest: String): String {
        if (confirmedDtc.isEmpty()) return "NO DATA"
        val pid = rest.take(2).toIntOrNull(16) ?: return "NO DATA"
        val frameNo = rest.drop(2).take(2).toIntOrNull(16) ?: 0
        val data = pidData(pid) ?: return "NO DATA"
        val hex = data.joinToString("") { "%02X".format(it) }
        return frame("42" + "%02X".format(pid) + "%02X".format(frameNo) + hex)
    }

    private fun pidData(pid: Int): IntArray? {
        val t = (System.currentTimeMillis() - startedAt) / 1000.0

        // A slow ~70s drive cycle: idle → accelerate → cruise → decelerate → idle, repeating,
        // layered with engine warm-up, so the Dashboard shows believable, moving numbers
        // instead of static placeholders.
        val cyclePos = (t % 70.0) / 70.0
        val drivingThrottle = when {
            cyclePos < 0.15 -> 0.0
            cyclePos < 0.35 -> (cyclePos - 0.15) / 0.20 // accelerating
            cyclePos < 0.65 -> 0.25 + 0.05 * sin(t)      // cruising, small throttle flutter
            cyclePos < 0.85 -> 0.0                        // decelerating / coasting
            else -> 0.0                                    // idle
        }.coerceIn(0.0, 1.0)
        throttlePct = (throttlePct * 0.8 + drivingThrottle * 100.0 * 0.2)
        val targetSpeed = when {
            cyclePos < 0.15 -> 0.0
            cyclePos < 0.35 -> (cyclePos - 0.15) / 0.20 * 90.0
            cyclePos < 0.65 -> 90.0 + 10 * sin(t)
            cyclePos < 0.85 -> 90.0 * (1 - (cyclePos - 0.65) / 0.20)
            else -> 0.0
        }.coerceIn(0.0, 180.0)
        speedKmh = speedKmh * 0.9 + targetSpeed * 0.1
        rpm = 820 + speedKmh * 28 + throttlePct * 6 + 15 * sin(t * 2.0) + Random.nextInt(-5, 5)
        coolantC = (coolantC + 0.05 * (90.0 - coolantC)).coerceAtMost(92.0) // warms toward ~90°C
        val stft = (2.0 * sin(t / 5.0)).coerceIn(-10.0, 10.0)
        val ltft = (-1.5 + 0.5 * sin(t / 30.0))
        val load = (15.0 + throttlePct * 0.7).coerceIn(10.0, 95.0)
        val timingAdv = (10.0 + throttlePct * 0.2 - speedKmh * 0.02)
        val maf = (2.0 + throttlePct * 0.25 + speedKmh * 0.08)
        val milActive = confirmedDtc.isNotEmpty()

        fun b(value: Double, scale: Double = 1.0, offset: Double = 0.0): Int =
            (((value - offset) / scale).toInt()).coerceIn(0, 255)

        return when (pid) {
            0x00 -> intArrayOf(0xBE, 0x1F, 0xB8, 0x13) // supported PIDs bitmap
            0x04 -> intArrayOf(b(load, 100.0 / 255))
            0x05 -> intArrayOf(b(coolantC, 1.0, -40.0))
            0x06 -> intArrayOf((128 + stft * 128.0 / 100.0).toInt().coerceIn(0, 255))
            0x07 -> intArrayOf((128 + ltft * 128.0 / 100.0).toInt().coerceIn(0, 255))
            0x08 -> intArrayOf(126)
            0x09 -> intArrayOf(125)
            0x0A -> intArrayOf(45) // fuel pressure
            0x0B -> intArrayOf((25 + load * 0.5).toInt().coerceIn(20, 100))
            0x0C -> { val v = (rpm * 4).toInt().coerceIn(0, 16383); intArrayOf((v shr 8) and 0xFF, v and 0xFF) }
            0x0D -> intArrayOf(speedKmh.toInt().coerceIn(0, 255))
            0x0E -> intArrayOf((128 + timingAdv * 2).toInt().coerceIn(0, 255))
            0x0F -> intArrayOf(b(coolantC - 15, 1.0, -40.0))
            0x10 -> { val v = (maf * 100).toInt().coerceIn(0, 65535); intArrayOf((v shr 8) and 0xFF, v and 0xFF) }
            0x11 -> intArrayOf(b(throttlePct, 100.0 / 255))
            0x1F -> { val s = t.toInt(); intArrayOf((s shr 8) and 0xFF, s and 0xFF) }
            0x21 -> { val km = if (milActive) 42 else 0; intArrayOf((km shr 8) and 0xFF, km and 0xFF) }
            0x2F -> intArrayOf(180)
            0x33 -> intArrayOf(101)
            0x42 -> { val mv = (14160 + Random.nextInt(-80, 80)); intArrayOf((mv shr 8) and 0xFF, mv and 0xFF) }
            0x43 -> { val v = (load * 255.0 / 100.0).toInt().coerceIn(0, 65535); intArrayOf((v shr 8) and 0xFF, v and 0xFF) }
            0x44 -> { val v = 32768; intArrayOf((v shr 8) and 0xFF, v and 0xFF) } // λ ≈ 1.0
            0x46 -> intArrayOf(58)
            0x5C -> intArrayOf(b(coolantC + 5, 1.0, -40.0))
            0x5E -> { val v = ((1.0 + throttlePct * 0.05) * 20).toInt().coerceIn(0, 65535); intArrayOf((v shr 8) and 0xFF, v and 0xFF) }
            0xE6 -> intArrayOf(0x66)
            0xEF -> intArrayOf(0x00, if (speedKmh < 1.0) 0x02 else 0x00) // fuel pump bit set only near idle
            else -> null
        }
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
        val value = didDefault(did)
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
