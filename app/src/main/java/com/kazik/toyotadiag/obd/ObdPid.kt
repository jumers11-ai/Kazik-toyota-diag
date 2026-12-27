package com.kazik.toyotadiag.obd

/** A single live-data reading produced by decoding a Mode 01 PID response. */
data class LiveValue(
    val pid: Int,
    val label: String,
    val value: Double,
    val unit: String,
    val raw: IntArray
)

/**
 * Standard SAE J1979 Mode 01 PIDs plus the two Toyota enhanced PIDs the desktop suite
 * polls (0xE6 ISC step position, 0xEF actuator status bits — see toyota_active_tests.py).
 * Each entry knows its request byte count expectation and decode formula.
 */
object ObdPid {
    data class Def(
        val pid: Int,
        val label: String,
        val unit: String,
        val bytes: Int,
        val decode: (IntArray) -> Double
    )

    val MODE01: Map<Int, Def> = listOf(
        Def(0x04, "Calculated engine load", "%", 1) { 100.0 / 255 * it[0] },
        Def(0x05, "Engine coolant temperature", "°C", 1) { it[0] - 40.0 },
        Def(0x06, "Short term fuel trim B1", "%", 1) { (it[0] - 128) * 100.0 / 128 },
        Def(0x07, "Long term fuel trim B1", "%", 1) { (it[0] - 128) * 100.0 / 128 },
        Def(0x08, "Short term fuel trim B2", "%", 1) { (it[0] - 128) * 100.0 / 128 },
        Def(0x09, "Long term fuel trim B2", "%", 1) { (it[0] - 128) * 100.0 / 128 },
        Def(0x0A, "Fuel pressure", "kPa", 1) { it[0] * 3.0 },
        Def(0x0B, "Intake manifold pressure", "kPa", 1) { it[0].toDouble() },
        Def(0x0C, "Engine RPM", "rpm", 2) { ((it[0] * 256) + it[1]) / 4.0 },
        Def(0x0D, "Vehicle speed", "km/h", 1) { it[0].toDouble() },
        Def(0x0E, "Timing advance", "° BTDC", 1) { (it[0] - 128) / 2.0 },
        Def(0x0F, "Intake air temperature", "°C", 1) { it[0] - 40.0 },
        Def(0x10, "MAF air flow rate", "g/s", 2) { ((it[0] * 256) + it[1]) / 100.0 },
        Def(0x11, "Throttle position", "%", 1) { 100.0 / 255 * it[0] },
        Def(0x1F, "Time since engine start", "s", 2) { (it[0] * 256.0) + it[1] },
        Def(0x21, "Distance with MIL on", "km", 2) { (it[0] * 256.0) + it[1] },
        Def(0x2F, "Fuel level input", "%", 1) { 100.0 / 255 * it[0] },
        Def(0x33, "Barometric pressure", "kPa", 1) { it[0].toDouble() },
        Def(0x42, "Control module voltage", "V", 2) { ((it[0] * 256) + it[1]) / 1000.0 },
        Def(0x43, "Absolute load value", "%", 2) { ((it[0] * 256) + it[1]) * 100.0 / 255 },
        Def(0x44, "Commanded equivalence ratio", "λ", 2) { ((it[0] * 256) + it[1]) * 2.0 / 65535 },
        Def(0x46, "Ambient air temperature", "°C", 1) { it[0] - 40.0 },
        Def(0x5C, "Engine oil temperature", "°C", 1) { it[0] - 40.0 },
        Def(0x5E, "Engine fuel rate", "L/h", 2) { ((it[0] * 256) + it[1]) / 20.0 },
    ).associateBy { it.pid }

    /** Toyota enhanced bit-field PIDs (not standard SAE, observed via Techstream capture). */
    const val PID_ISC_STEP = 0xE6
    const val PID_ACTUATOR_STATUS = 0xEF

    val CORE_FAST_PIDS = intArrayOf(0x0C, 0x0D, 0x05, 0x11, 0x04, 0x42)
    val FULL_PIDS = MODE01.keys.sorted().toIntArray()

    fun decode(pid: Int, data: IntArray): LiveValue? {
        val def = MODE01[pid] ?: return null
        if (data.size < def.bytes) return null
        return LiveValue(pid, def.label, def.decode(data), def.unit, data)
    }
}

/** Decoded actuator-status bits from Toyota PID 01 EF (fuel pump / A·C clutch / EVAP VSV). */
data class ActuatorStatus(val acClutch: Boolean, val fuelPump: Boolean, val evapVsv: Boolean, val raw: IntArray)

fun decodeActuatorStatus(raw: IntArray): ActuatorStatus? {
    if (raw.size < 2) return null
    return ActuatorStatus(
        acClutch = (raw[0] and 0x01) != 0,
        fuelPump = (raw[1] and 0x02) != 0,
        evapVsv = (raw[1] and 0x10) != 0,
        raw = raw
    )
}
