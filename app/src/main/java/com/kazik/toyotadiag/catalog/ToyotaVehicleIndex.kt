package com.kazik.toyotadiag.catalog

import com.kazik.toyotadiag.elm.ObdProtocol
import java.util.regex.Pattern

/**
 * Structured Toyota/Lexus model ⇒ generation ⇒ engine index, ported from the desktop
 * suite's `toyota_vehicles.py` (CHASSIS_MAP / ENGINE_MAP / YEAR_CODES / WMI_MAP / decode_vin).
 *
 * `catalog.sqlite`'s own `vehicles` table only carries one free-text Techstream vehicle
 * name per row, with no separate model/generation/engine/year columns - so this index is
 * what lets the UI offer a real cascading "Model → Generation/years → Engine" picker
 * instead of a single search box. Selecting a leaf here also gives a best-guess catalog
 * search string and a suggested [ObdProtocol] (K-Line vs CAN) for cars built before the
 * catalog is even downloaded.
 */
object ToyotaVehicleIndex {

    data class EngineOption(val code: String, val displayText: String)

    data class Generation(
        val model: String,
        val generationName: String,
        val productionSpan: String,
        val protocol: ObdProtocol,
        val engines: List<EngineOption>,
        /** Regex used only for VIN auto-detection; not needed for manual picking. */
        val vinPattern: Pattern,
    )

    // Model ⇒ generation ⇒ production span ⇒ protocol ⇒ plausible engines for that chassis.
    val GENERATIONS: List<Generation> = listOf(
        Generation(
            "Corolla", "E120 (9. generacja)", "2001–2007 (przed liftingiem 01–03 / po liftingu 04–07)",
            ObdProtocol.ISO_9141_2,
            listOf(
                EngineOption("1ZZ-FE", "1ZZ-FE 1.8L VVT-i (1 794 cm³)"),
                EngineOption("4ZZ-FE", "4ZZ-FE 1.4L VVT-i (1 398 cm³)"),
                EngineOption("3ZZ-FE", "3ZZ-FE 1.6L VVT-i (1 598 cm³)"),
                EngineOption("2ZZ-GE", "2ZZ-GE 1.8L VVTL-i (1 796 cm³)"),
                EngineOption("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
                EngineOption("1CD-FTV", "1CD-FTV 2.0L D-4D (diesel)"),
            ),
            Pattern.compile("^(?:JTDK[MTRV]2[02368]|SB1(?:KT2|KM2|KV2|ER2|EU2|EZ2)|NMT(?:KM2|KT2|KV2|EZ2))|ZZE12[0-9]|CDE120|NDE120", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Auris", "E150 (1. generacja)", "2006–2012 (lifting 2010+)",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("1ZR-FE", "1ZR-FE 1.6L Valvematic (1 598 cm³)"),
                EngineOption("4ZZ-FE", "4ZZ-FE 1.4L VVT-i (1 398 cm³)"),
                EngineOption("2ZR-FE", "2ZR-FE 1.8L VVT-i (1 798 cm³)"),
                EngineOption("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
                EngineOption("2AD-FTV", "2AD-FTV/2AD-FHV 2.0L D-4D (diesel)"),
            ),
            Pattern.compile("^(?:SB1(?:KV5|KM5|KW5|KC5|KD5|KE5|BZ5|EA|HE|ZE15)|NMT(?:KV5|KM5|ZE15))|ZRE15[0-9]|ADE150|NDE150", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Auris", "E180 (2. generacja)", "2012–2018 (lifting 2015+)",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("1NR-FE", "1NR-FE 1.33L Dual VVT-i (1 329 cm³)"),
                EngineOption("1ZR-FAE", "1ZR-FAE 1.6L Valvematic (1 598 cm³)"),
                EngineOption("2ZR-FAE", "2ZR-FAE 1.8L Valvematic (1 798 cm³)"),
                EngineOption("2ZR-FXE", "2ZR-FXE 1.8L Hybrid (1 798 cm³)"),
                EngineOption("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
                EngineOption("2WW", "1.6L D-4D-F (diesel)"),
            ),
            Pattern.compile("^(?:SB1(?:EE|EJ|EK|KS3|MS3|KE3|ZS3|ZE18))|ZWE186|NRE18[0-9]|ADE186", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Corolla", "E210 (12. generacja)", "2018–2026",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("M20A-FKS", "M20A-FKS 2.0L Dynamic Force"),
                EngineOption("2ZR-FAE", "2ZR-FAE 1.8L Valvematic"),
                EngineOption("2ZR-FXE", "2ZR-FXE 1.8L Hybrid"),
                EngineOption("M15A-FXE", "M15A-FXE 1.5L Hybrid"),
                EngineOption("M20A-FXS", "M20A-FXS 2.0L Hybrid"),
            ),
            Pattern.compile("^(?:SB1(?:ME|MF|ZG|K93|Z93|B93)|NMT(?:K93|KZ3))|ZWE211|MZEA12|ZRE21[0-9]", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Yaris", "XP10 (1. generacja)", "1999–2005 (lifting 2003+)",
            ObdProtocol.ISO_9141_2,
            listOf(
                EngineOption("1SZ-FE", "1SZ-FE 1.0L VVT-i (998 cm³)"),
                EngineOption("2NZ-FE", "2NZ-FE 1.3L VVT-i (1 299 cm³)"),
                EngineOption("1NZ-FE", "1NZ-FE 1.5L VVT-i (1 497 cm³)"),
                EngineOption("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
            ),
            Pattern.compile("^(?:JTDKW1|VNK(?:KL|KV|KW)1[0-9])|SCP1[0-9]|NLP10", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Yaris", "XP90 (2. generacja)", "2005–2011 (lifting 2009+)",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("1SZ-FE", "1SZ-FE 1.0L VVT-i (998 cm³)"),
                EngineOption("1KR-FE", "1KR-FE 1.0L (998 cm³)"),
                EngineOption("1NZ-FE", "1NZ-FE 1.5L VVT-i (1 497 cm³)"),
                EngineOption("2SZ-FE", "2SZ-FE 1.3L VVT-i (1 298 cm³)"),
                EngineOption("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
            ),
            Pattern.compile("^(?:VNKK[DHJ]9|VNK(?:KD|KH)2)|KSP90|SCP90|NSP90|NLP90", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Yaris", "XP130 (3. generacja)", "2011–2020 (lifting 2014/2017)",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("1KR-FE", "1KR-FE 1.0L (998 cm³)"),
                EngineOption("1NR-FE", "1NR-FE 1.33L Dual VVT-i (1 329 cm³)"),
                EngineOption("1NZ-FXE", "1NZ-FXE 1.5L Hybrid (1 497 cm³)"),
                EngineOption("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
            ),
            Pattern.compile("^(?:VNKK[DTJ][0-9]|VNK(?:KD|KT)13)|NHP130|KSP130|NSP130|NLP130", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Yaris", "XP210 (4. generacja)", "2020–2026",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("M15A-FKS", "M15A-FKS 1.5L Dynamic Force"),
                EngineOption("M15A-FXE", "M15A-FXE 1.5L Hybrid"),
            ),
            Pattern.compile("^(?:VNK(?:PA|PH|K[AB])|YARK)|MXPH1[0-9]|MXPA1[0-9]", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Aygo", "AB10/AB40", "2005–2021",
            ObdProtocol.ISO_15765_11_500,
            listOf(EngineOption("1KR-FE", "1KR-FE 1.0L (998 cm³)")),
            Pattern.compile("^(?:JTDKG1)", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Prius", "XW20 (2. generacja)", "2003–2009",
            ObdProtocol.ISO_15765_11_500,
            listOf(EngineOption("1NZ-FXE", "1NZ-FXE 1.5L Hybrid (1 497 cm³)")),
            Pattern.compile("^(?:JTDKB20)|NHW20", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Prius", "XW30 (3. generacja)", "2009–2015",
            ObdProtocol.ISO_15765_11_500,
            listOf(EngineOption("2ZR-FXE", "2ZR-FXE 1.8L Hybrid (1 798 cm³)")),
            Pattern.compile("^(?:JTDKN3)|ZVW30|ZVW35", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Prius", "XW50 (4. generacja)", "2015–2022",
            ObdProtocol.ISO_15765_11_500,
            listOf(EngineOption("2ZR-FXE", "2ZR-FXE 1.8L Hybrid (1 798 cm³)")),
            Pattern.compile("^(?:JTDKA[RF])|ZVW5[0-9]", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "RAV4", "XA30/XA40/XA50", "2005–2026",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("2AZ-FE", "2AZ-FE 2.4L (2 362 cm³)"),
                EngineOption("2GR-FE", "2GR-FE 3.5L V6"),
                EngineOption("2AR-FE", "2AR-FE 2.5L"),
                EngineOption("A25A-FXS", "A25A-FXS 2.5L Hybrid"),
                EngineOption("2ZR-FAE", "2ZR-FAE 2.0L Valvematic"),
                EngineOption("2AD-FTV", "2AD-FTV/1AD-FTV D-4D (diesel)"),
            ),
            Pattern.compile("^(?:JTM[BDRWZ])|ACA3[0-9]|ALA3[0-9]|AVA4[0-9]|ALA4[0-9]|ZSA4[0-9]|AXAH5[0-9]|MXAA5[0-9]", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Avensis", "T250", "2003–2008 (lifting 2006+)",
            ObdProtocol.ISO_9141_2,
            listOf(
                EngineOption("3ZZ-FE", "1.6 VVT-i (3ZZ-FE) – 110 KM"),
                EngineOption("1ZZ-FE", "1.8 VVT-i (1ZZ-FE / po liftingu 2ZR-FE) – 129 KM"),
                EngineOption("1AZ-FSE", "2.0 VVT-i (1AZ-FSE lub 3S-FSE/AZ) – 145–147 KM"),
                EngineOption("2AZ-FSE", "2.4 VVT-i (2AZ-FSE) – 163 KM"),
                EngineOption("1CD-FTV", "2.0 D-4D (1CD-FTV / po liftingu 1AD-FTV) – 116 KM (diesel)"),
                EngineOption("2AD-FTV", "2.2 D-4D (2AD-FTV / 2AD-FHV) – 150–177 KM (diesel, 177 KM po liftingu 2006)"),
            ),
            Pattern.compile("^(?:SB1B[LRS]5|SB1(?:BA|BL)7)|ZZT25[0-9]|AZT25[0-9]|CDT250", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Avensis", "T270", "2009–2018",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("1ZR-FE", "1ZR-FE 1.6L"),
                EngineOption("1AD-FTV", "1AD-FTV/2AD-FTV 2.0/2.2L D-4D (diesel)"),
                EngineOption("2AR-FE", "2AR-FE 2.0L"),
            ),
            Pattern.compile("^(?:SB1(?:B[BDE]|E[BDE])7)|ZRT27[0-9]|ADT27[0-9]", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "C-HR", "AX10 (1. generacja)", "2016–2023",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("8NR-FTS", "8NR-FTS 1.2L Turbo"),
                EngineOption("2ZR-FXE", "2ZR-FXE 1.8L Hybrid"),
                EngineOption("M20A-FXS", "M20A-FXS 2.0L Hybrid"),
            ),
            Pattern.compile("^(?:NMT(?:CH|CZ|K[HYZ][13B]))|ZYX10|NGX10|MAXH10", Pattern.CASE_INSENSITIVE),
        ),
        Generation(
            "Hilux", "AN120 / N70", "2005–2026",
            ObdProtocol.ISO_15765_11_500,
            listOf(
                EngineOption("1KD-FTV", "1KD-FTV 3.0L D-4D (diesel)"),
                EngineOption("2KD-FTV", "2KD-FTV 2.5L D-4D (diesel)"),
                EngineOption("1GD-FTV", "1GD-FTV 2.8L D-4D (diesel)"),
                EngineOption("2GD-FTV", "2GD-FTV 2.4L D-4D (diesel)"),
            ),
            Pattern.compile("GUN12[0-9]|KUN2[0-9]", Pattern.CASE_INSENSITIVE),
        ),
    )

    val MODELS: List<String> get() = GENERATIONS.map { it.model }.distinct().sorted()

    fun generationsFor(model: String): List<Generation> = GENERATIONS.filter { it.model == model }

    // ───────────────────────────── VIN decoding (optional convenience) ─────────────────────────────

    private val YEAR_CODES: Map<Char, Int> = mapOf(
        'X' to 1999, 'Y' to 2000,
        '1' to 2001, '2' to 2002, '3' to 2003, '4' to 2004, '5' to 2005, '6' to 2006,
        '7' to 2007, '8' to 2008, '9' to 2009,
        'A' to 2010, 'B' to 2011, 'C' to 2012, 'D' to 2013, 'E' to 2014, 'F' to 2015,
        'G' to 2016, 'H' to 2017, 'J' to 2018, 'K' to 2019, 'L' to 2020, 'M' to 2021,
        'N' to 2022, 'P' to 2023, 'R' to 2024, 'S' to 2025, 'T' to 2026,
    )

    data class VinDecodeResult(
        val valid: Boolean,
        val vin: String,
        val modelYear: Int?,
        val detectedModel: String?,
        val detectedGeneration: String?,
        val productionSpan: String?,
        val suggestedProtocol: ObdProtocol,
        val error: String? = null,
    )

    /** Best-effort VIN ⇒ model/generation/year decode, ported from `decode_vin()`. */
    fun decodeVin(vinRaw: String): VinDecodeResult {
        val vin = vinRaw.trim().uppercase().filter { it.isLetterOrDigit() && it != 'I' && it != 'O' && it != 'Q' }
        if (vin.length != 17) {
            return VinDecodeResult(
                false, vin, null, null, null, null, ObdProtocol.AUTO,
                error = "Nieprawidłowa długość VIN (${vin.length} zamiast 17 znaków)."
            )
        }
        val yearChar = vin[9]
        val modelYear = YEAR_CODES[yearChar]
        for (gen in GENERATIONS) {
            if (gen.vinPattern.matcher(vin).find()) {
                val protocol = if (modelYear != null && modelYear >= 2005) {
                    if (gen.protocol == ObdProtocol.ISO_9141_2) ObdProtocol.ISO_15765_11_500 else gen.protocol
                } else gen.protocol
                return VinDecodeResult(
                    true, vin, modelYear, gen.model, gen.generationName, gen.productionSpan, protocol
                )
            }
        }
        return VinDecodeResult(
            true, vin, modelYear, null, null, null,
            if (modelYear != null && modelYear >= 2005) ObdProtocol.ISO_15765_11_500 else ObdProtocol.ISO_9141_2,
            error = "Nie rozpoznano modelu po VIN — wybierz ręcznie model/generację/silnik."
        )
    }
}
