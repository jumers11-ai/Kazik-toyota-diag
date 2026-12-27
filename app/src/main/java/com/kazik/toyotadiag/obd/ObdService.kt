package com.kazik.toyotadiag.obd

import com.kazik.toyotadiag.elm.Elm327Manager
import com.kazik.toyotadiag.elm.ElmResult
import com.kazik.toyotadiag.util.Hex

/** One parsed ELM327 response line: its 3-byte header (if ATH1 is on) and payload bytes. */
data class ElmLine(val header: String, val payload: IntArray)

/**
 * Implements the standard OBD-II (SAE J1979) services the dashboard and health-check
 * screens need: Mode 01 live data, Mode 02 freeze frame, Mode 03/07/0A DTC read,
 * Mode 04 clear, and Mode 09 vehicle info (VIN). Works against whichever ECUs answer a
 * functional broadcast request — on CAN that is every responding module at once, each
 * tagged by its own header line.
 */
class ObdService(private val elm: Elm327Manager) {

    /** Splits a multi-line ELM327 response into (header, payload) pairs, stripping the header. */
    private fun splitLines(lines: List<String>): List<ElmLine> {
        val out = ArrayList<ElmLine>()
        for (raw in lines) {
            val frame = if (elm.protocol.isCan) Hex.parseCanFrame(raw) else Hex.parseKlineFrame(raw)
            if (frame != null && frame.payload.isNotEmpty()) out.add(ElmLine(frame.header, frame.payload))
        }
        return out
    }

    suspend fun readLiveData(pid: Int): List<Pair<String, LiveValue>> {
        val cmd = "01%02X".format(pid)
        val res = elm.send(cmd)
        if (res !is ElmResult.Ok) return emptyList()
        val out = ArrayList<Pair<String, LiveValue>>()
        for (line in splitLines(res.lines)) {
            if (line.payload.size < 2 || line.payload[0] != 0x41 || line.payload[1] != pid) continue
            val data = line.payload.copyOfRange(2, line.payload.size)
            ObdPid.decode(pid, data)?.let { out.add(line.header to it) }
        }
        return out
    }

    suspend fun readFreezeFrame(pid: Int, frame: Int = 0): List<Pair<String, LiveValue>> {
        val cmd = "02%02X%02X".format(pid, frame)
        val res = elm.send(cmd)
        if (res !is ElmResult.Ok) return emptyList()
        val out = ArrayList<Pair<String, LiveValue>>()
        for (line in splitLines(res.lines)) {
            if (line.payload.size < 3 || line.payload[0] != 0x42 || line.payload[1] != pid) continue
            val data = line.payload.copyOfRange(3, line.payload.size)
            ObdPid.decode(pid, data)?.let { out.add(line.header to it) }
        }
        return out
    }

    suspend fun readConfirmedDtc(ecuNames: Map<String, String> = emptyMap()): List<DtcEntry> =
        readDtcMode("03", 0x43, DtcStatus.CONFIRMED, ecuNames)

    suspend fun readPendingDtc(ecuNames: Map<String, String> = emptyMap()): List<DtcEntry> =
        readDtcMode("07", 0x47, DtcStatus.PENDING, ecuNames)

    suspend fun readPermanentDtc(ecuNames: Map<String, String> = emptyMap()): List<DtcEntry> =
        readDtcMode("0A", 0x4A, DtcStatus.PERMANENT, ecuNames)

    private suspend fun readDtcMode(
        mode: String,
        respondByte: Int,
        status: DtcStatus,
        ecuNames: Map<String, String>
    ): List<DtcEntry> {
        val res = elm.send(mode, timeoutMs = 3000)
        if (res !is ElmResult.Ok) return emptyList()
        val out = ArrayList<DtcEntry>()
        for (line in splitLines(res.lines)) {
            if (line.payload.isEmpty() || line.payload[0] != respondByte) continue
            val body = line.payload.copyOfRange(1, line.payload.size)
            // First byte of body is the DTC count on CAN UDS-style responses; harmless to include
            // as it will simply fail to decode into a valid two-byte pair at odd offsets.
            val ecu = ecuNames[line.header] ?: line.header
            out.addAll(extractDtcCodes(body, status, ecu))
        }
        return out.distinctBy { it.code to it.ecuName }
    }

    /** Mode 04 — clears confirmed/pending DTCs and resets the MIL on every responding ECU. */
    suspend fun clearDtc(): Boolean {
        val res = elm.send("04", timeoutMs = 5000)
        return res is ElmResult.Ok
    }

    /** Mode 09 PID 02 — VIN, reassembled from however many lines the ECU splits it across. */
    suspend fun readVin(): String? {
        val res = elm.send("0902", timeoutMs = 3000)
        if (res !is ElmResult.Ok) return null
        val bytes = ArrayList<Int>()
        for (line in splitLines(res.lines)) {
            val p = line.payload
            if (p.size >= 2 && p[0] == 0x49 && p[1] == 0x02) {
                bytes.addAll(p.drop(2))
            }
        }
        if (bytes.isEmpty()) return null
        val text = bytes.map { it.toChar() }.joinToString("").trim('\u0000', ' ')
        val candidate = text.takeLast(17)
        return candidate.takeIf { it.length == 17 }
    }

    suspend fun readSupportedPids(): Set<Int> {
        val supported = LinkedHashSet<Int>()
        var base = 0x00
        while (true) {
            val res = elm.send("01%02X".format(base))
            if (res !is ElmResult.Ok) break
            val line = splitLines(res.lines).firstOrNull { it.payload.size >= 6 && it.payload[0] == 0x41 } ?: break
            val bitmap = line.payload.copyOfRange(2, 6)
            val mask = (bitmap[0].toLong() shl 24) or (bitmap[1].toLong() shl 16) or
                (bitmap[2].toLong() shl 8) or bitmap[3].toLong()
            for (bit in 0 until 32) {
                if ((mask shr (31 - bit)) and 1L == 1L) supported.add(base + bit + 1)
            }
            if ((mask and 1L) == 0L) break // bit 0x20 (last bit) signals no further PID range
            base += 0x20
            if (base > 0xC0) break
        }
        return supported
    }
}
