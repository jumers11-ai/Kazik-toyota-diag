package com.kazik.toyotadiag.obd

enum class DtcStatus { CONFIRMED, PENDING, PERMANENT }

data class DtcEntry(
    val code: String,
    val status: DtcStatus,
    val ecuName: String,
    val description: String = "",
    val comment: String = "",
)

/**
 * Converts the two raw DTC bytes OBD-II Mode 03/07/0A (and UDS 0x19 02) return into the
 * familiar "P0171" style code, per SAE J2012 / ISO 15031-6.
 *
 * Byte layout:  AABB CCDD  where the top two bits of AA select the letter
 * (00=P,01=C,10=B,11=U), the next two bits are the first digit, BB is the second
 * hex digit pair... i.e. standard two-byte DTC encoding.
 */
fun decodeDtcBytes(hi: Int, lo: Int): String? {
    if (hi == 0 && lo == 0) return null
    val letter = when ((hi shr 6) and 0x03) {
        0 -> 'P'
        1 -> 'C'
        2 -> 'B'
        else -> 'U'
    }
    val firstDigit = (hi shr 4) and 0x03
    val secondDigit = hi and 0x0F
    val thirdFourth = lo
    return "%c%d%X%02X".format(letter, firstDigit, secondDigit, thirdFourth)
}

/** Splits a Mode 03/07 response payload (after mode/count bytes) into DTC code pairs. */
fun extractDtcCodes(payload: IntArray, status: DtcStatus, ecuName: String): List<DtcEntry> {
    val out = ArrayList<DtcEntry>()
    var i = 0
    while (i + 1 < payload.size) {
        val code = decodeDtcBytes(payload[i], payload[i + 1])
        if (code != null) out.add(DtcEntry(code, status, ecuName))
        i += 2
    }
    return out
}
