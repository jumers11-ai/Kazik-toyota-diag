package com.kazik.toyotadiag.uds

/**
 * A small, named DID reference for the electric power steering ECU, recovered from an
 * independent firmware-level reverse-engineering project (not Toyota's or this app's
 * own catalog): confirmed against EPS software id `8965B4512000` (Toyota Sienna,
 * P4CAN transport). Each DID below was matched to a firmware callback at an exact
 * byte offset, so the *name* and *response length* are solid; no decode formula was
 * recovered, so values are shown as raw hex, not physical units.
 *
 * This is deliberately narrow: it names only the ECU/DIDs actually confirmed for that
 * one software id. On a different EPS variant the same DID number can hold something
 * else entirely (ReadDataByIdentifier has no catalog-wide guarantee of DID stability
 * across firmware revisions) - the UI must say so next to these readings.
 */
object EpsDidReference {
    data class KnownDid(val did: Int, val name: String, val byteLength: Int)

    const val CONFIRMED_SOFTWARE_ID = "8965B4512000"
    const val CONFIRMED_VEHICLE = "Toyota Sienna (EPS P4CAN)"

    val DIDS: List<KnownDid> = listOf(
        KnownDid(0x0101, "Kody diagnostyczne przy zapisie FFD", 0x20),
        KnownDid(0x0102, "Prędkość pojazdu", 0x07),
        KnownDid(0x0103, "Obroty silnika", 0x04),
        KnownDid(0x0105, "Zadany prąd silnika EPS", 0x0C),
        KnownDid(0x0109, "Moment skrętu kierownicy", 0x06),
        KnownDid(0x010B, "Wyjście czujnika momentu 2", 0x10),
        KnownDid(0x0110, "Stan stacyjki (IG)", 0x04),
        KnownDid(0x0111, "Zasilanie czujnika momentu", 0x04),
        KnownDid(0x0112, "Liczba zapisanych kodów diagnostycznych", 0x04),
    )
}
