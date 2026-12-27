package com.kazik.toyotadiag.uds

/**
 * Standard Toyota 11-bit CAN diagnostic addresses (ISO 15765-4), carried over from the
 * desktop suite's toyota_can.py. Response ID is always request ID + 8 on Toyota's bus
 * layout. These are used as the ELM327 `ATSH` header / `ATCRA` filter pair.
 */
enum class ToyotaEcu(val txId: Int, val displayName: String) {
    ENGINE(0x7E0, "Engine / ECT"),
    TRANSMISSION(0x7E1, "Automatic transmission"),
    HYBRID(0x7E2, "Hybrid control"),
    METER_CLUSTER(0x7C0, "Combination meter"),
    AIR_CONDITIONER(0x7C4, "Air conditioning"),
    BODY_GATEWAY(0x750, "Body / Gateway"),
    ABS_VSC(0x7B0, "ABS / VSC / TRC"),
    EPS_EMPS(0x7B1, "Electric power steering"),
    AIRBAG_SRS(0x7B3, "SRS airbag");

    val rxId: Int get() = txId + CAN_RESPONSE_OFFSET
    val txHeader: String get() = "%03X".format(txId)
    val rxHeader: String get() = "%03X".format(rxId)

    companion object {
        const val CAN_RESPONSE_OFFSET = 8
        const val BROADCAST_FUNCTIONAL = 0x7DF

        fun byTxHeader(header: String): ToyotaEcu? =
            entries.firstOrNull { it.txHeader.equals(header, ignoreCase = true) }

        fun byRxHeader(header: String): ToyotaEcu? =
            entries.firstOrNull { it.rxHeader.equals(header, ignoreCase = true) }
    }
}

/** Legacy K-Line (ISO 9141-2 / KWP2000) physical addresses, from kwp2000_probe.py. */
enum class ToyotaKLineEcu(val address: Int, val displayName: String) {
    ENGINE_EA(0xEA, "Engine (Denso VVT-i)"),
    ENGINE_10(0x10, "Engine (alt. address)"),
    ENGINE_13(0x13, "Engine (alt. address)"),
    EMPS_40(0x40, "Electric power steering"),
    EMPS_29(0x29, "Electric power steering (alt.)"),
    ABS_28(0x28, "ABS / VSC / TRC"),
    AIRBAG_58(0x58, "SRS airbag"),
    IMMOBILISER_54(0x54, "Immobiliser");

    companion object {
        const val TESTER_ADDR = 0xF0
    }
}
