package com.kazik.toyotadiag.elm

/**
 * ELM327 `ATSP` protocol numbers, matching the protocols the desktop Toyota Diagnostic
 * Suite probes for (see kwp2000_probe.py / toyota_can.py): K-Line Toyota ECUs answer to
 * ISO 9141-2 or ISO 14230 (KWP2000), 2005+ CAN vehicles answer to ISO 15765-4.
 */
enum class ObdProtocol(val atCode: String, val label: String) {
    AUTO("0", "Automatic"),
    SAE_J1850_PWM("1", "SAE J1850 PWM"),
    SAE_J1850_VPW("2", "SAE J1850 VPW"),
    ISO_9141_2("3", "ISO 9141-2 (Toyota M-OBD)"),
    ISO_14230_5BAUD("4", "ISO 14230-4 KWP (5-baud init)"),
    ISO_14230_FAST("5", "ISO 14230-4 KWP (fast init)"),
    ISO_15765_11_500("6", "ISO 15765-4 CAN (11 bit, 500 kbps)"),
    ISO_15765_29_500("7", "ISO 15765-4 CAN (29 bit, 500 kbps)"),
    ISO_15765_11_250("8", "ISO 15765-4 CAN (11 bit, 250 kbps)"),
    ISO_15765_29_250("9", "ISO 15765-4 CAN (29 bit, 250 kbps)");

    val isCan: Boolean get() = this in setOf(ISO_15765_11_500, ISO_15765_29_500, ISO_15765_11_250, ISO_15765_29_250)
    val isKLine: Boolean get() = this in setOf(ISO_9141_2, ISO_14230_5BAUD, ISO_14230_FAST)
}
