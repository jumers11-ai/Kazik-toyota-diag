package com.kazik.toyotadiag.util

import android.content.Context
import android.content.SharedPreferences

/** Small SharedPreferences wrapper for the handful of settings the app persists. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("kazik_prefs", Context.MODE_PRIVATE)

    var lastBtAddress: String?
        get() = sp.getString("last_bt_address", null)
        set(v) = sp.edit().putString("last_bt_address", v).apply()

    var lastWifiHost: String
        get() = sp.getString("last_wifi_host", "192.168.0.10") ?: "192.168.0.10"
        set(v) = sp.edit().putString("last_wifi_host", v).apply()

    var lastWifiPort: Int
        get() = sp.getInt("last_wifi_port", 35000)
        set(v) = sp.edit().putInt("last_wifi_port", v).apply()

    var protocolOverride: String
        get() = sp.getString("protocol_override", "0") ?: "0"
        set(v) = sp.edit().putString("protocol_override", v).apply()

    var selectedVehicleVin: String?
        get() = sp.getString("selected_vin", null)
        set(v) = sp.edit().putString("selected_vin", v).apply()

    var selectedVehicleType: Int
        get() = sp.getInt("selected_vehicle_type", -1)
        set(v) = sp.edit().putInt("selected_vehicle_type", v).apply()

    var autoCheckUpdates: Boolean
        get() = sp.getBoolean("auto_check_updates", true)
        set(v) = sp.edit().putBoolean("auto_check_updates", v).apply()

    var simulationMode: Boolean
        get() = sp.getBoolean("simulation_mode", false)
        set(v) = sp.edit().putBoolean("simulation_mode", v).apply()

    /** PIDs (hex, comma-separated) the Dashboard shows for the engine module; empty = defaults. */
    var selectedPidsCsv: String
        get() = sp.getString("selected_pids", "") ?: ""
        set(v) = sp.edit().putString("selected_pids", v).apply()
}
