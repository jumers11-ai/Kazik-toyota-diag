package com.kazik.toyotadiag.util

/** Small hex helpers shared by the OBD/UDS/KWP layers. */
object Hex {
    fun toBytes(hex: String): IntArray {
        val clean = hex.replace(" ", "").replace(Regex("[^0-9A-Fa-f]"), "")
        val out = ArrayList<Int>(clean.length / 2)
        var i = 0
        while (i + 1 < clean.length) {
            out.add(clean.substring(i, i + 2).toInt(16))
            i += 2
        }
        return out.toIntArray()
    }

    fun toHex(bytes: List<Int>): String = bytes.joinToString("") { "%02X".format(it and 0xFF) }

    fun toHex(bytes: IntArray): String = bytes.joinToString("") { "%02X".format(it and 0xFF) }

    /**
     * Strips an ELM327 response line down to its payload bytes, removing the CAN/KWP
     * header (when ATH1 is active) and any leading mode-echo byte the caller already
     * knows about. [headerLength] is 3 for an 11-bit CAN header (`7E8 06 41 ...`) or a
     * 3-byte KWP header, 0 when headers are off.
     */
    fun stripHeader(line: String, headerBytes: Int): IntArray {
        val all = toBytes(line)
        return if (all.size > headerBytes) all.copyOfRange(headerBytes, all.size) else all
    }

    /**
     * One ELM327 response line, split into its address header and data payload.
     * `header` is the raw token the adapter printed before the first space — for an
     * 11-bit CAN ID (e.g. "7E8") that is 3 hex *nibbles*, not a whole number of bytes,
     * which is exactly why the header must be peeled off by whitespace, never by
     * byte-pairing the whole line as one hex blob.
     */
    data class ElmFrame(val header: String, val payload: IntArray)

    /**
     * Parses a CAN line with ELM327's auto-formatting on (ATCAF1, the default): the
     * adapter already reassembled any multi-frame ISO-TP response and prefixes the
     * payload with a one-byte length, e.g. `7E8 14 62 F1 90 4A ...` (spaces shown for
     * clarity; ATS0 removes the ones *inside* the data, the header is always
     * space-separated).
     */
    fun parseCanFrame(raw: String): ElmFrame? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val sp = trimmed.indexOf(' ')
        if (sp <= 0) return toBytes(trimmed).let { if (it.isEmpty()) null else ElmFrame("", it) }
        val header = trimmed.substring(0, sp)
        val rest = toBytes(trimmed.substring(sp + 1))
        if (rest.isEmpty()) return null
        val dataLen = rest[0]
        val payload = if (dataLen in 0..(rest.size - 1)) rest.copyOfRange(1, 1 + dataLen) else rest.copyOfRange(1, rest.size)
        return ElmFrame(header, payload)
    }

    /** Parses a KWP2000/ISO9141 line with headers on: fmt, target, source, data…, checksum. */
    fun parseKlineFrame(raw: String): ElmFrame? {
        val bytes = toBytes(raw)
        if (bytes.size < 4) return null
        val header = "%02X%02X%02X".format(bytes[0], bytes[1], bytes[2])
        val payload = bytes.copyOfRange(3, bytes.size - 1)
        return ElmFrame(header, if (payload.isNotEmpty()) payload else bytes.copyOfRange(3, bytes.size))
    }
}

fun Int.toHexByte(): String = "%02X".format(this and 0xFF)
