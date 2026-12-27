package com.kazik.toyotadiag.catalog

import android.content.Context
import org.json.JSONObject

data class OfflineDtcInfo(val code: String, val description: String, val descriptionPl: String)

/**
 * Bundled offline DTC dictionary (Toyota-specific codes ported from the desktop suite's
 * `DTC_DATABASE`, plus a set of generic SAE J2012 codes), used whenever the 330 MB
 * factory catalog hasn't been downloaded yet so fault codes are never shown bare.
 */
class DtcOfflineDatabase(context: Context) {

    private val entries: Map<String, OfflineDtcInfo> by lazy {
        val map = LinkedHashMap<String, OfflineDtcInfo>()
        for (asset in listOf("dtc_database.json", "generic_dtc_database.json")) {
            runCatching {
                val text = context.assets.open(asset).bufferedReader().use { it.readText() }
                val obj = JSONObject(text)
                for (code in obj.keys()) {
                    val entry = obj.getJSONObject(code)
                    map.putIfAbsent(
                        code,
                        OfflineDtcInfo(code, entry.optString("desc"), entry.optString("pl"))
                    )
                }
            }
        }
        map
    }

    fun lookup(code: String): OfflineDtcInfo? = entries[code.trim().uppercase()]

    fun size(): Int = entries.size
}
