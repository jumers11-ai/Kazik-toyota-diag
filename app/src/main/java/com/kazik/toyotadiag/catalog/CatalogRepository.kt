package com.kazik.toyotadiag.catalog

import android.content.Context
import android.database.Cursor
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Query layer over `catalog.sqlite`, ported query-for-query from the desktop suite's
 * `toyota_catalog.py` (ToyotaCatalog class): vehicles, their installed ECUs, the
 * customizations (adaptations/calibrations) compatible with those ECUs, and DTC text.
 *
 * The 344 MB factory catalog ships **built into the APK** as `assets/catalog.sqlite`
 * (placed there by the CI build, verified by SHA-256 before packaging — see
 * `.github/workflows/android-build.yml`). There is no in-app download: on first launch
 * [extractIfNeeded] copies it once from the read-only asset into app-private storage so
 * SQLite can open it, and every later launch is instant because the copy already exists.
 */
class CatalogRepository(context: Context) {

    private val appContext = context.applicationContext
    private val catalogFile = File(appContext.filesDir, "catalog/catalog.sqlite")
    private var db: CatalogDatabase? = null
    private val offline = DtcOfflineDatabase(appContext)

    private val _state = MutableStateFlow(stateFor())
    val state: StateFlow<CatalogState> = _state

    private val _extracting = MutableStateFlow(false)
    val extracting: StateFlow<Boolean> = _extracting

    private fun stateFor(): CatalogState {
        val exists = catalogFile.exists()
        val sizeMb = if (exists) catalogFile.length() / (1024 * 1024) else 0
        return CatalogState(available = exists, sizeMb = sizeMb, path = catalogFile.absolutePath)
    }

    suspend fun reload() = withContext(Dispatchers.IO) {
        db?.close()
        db = CatalogDatabase.open(catalogFile)
        _state.value = stateFor()
    }

    /**
     * Copies the bundled `assets/catalog.sqlite` into app-private storage the first time
     * the app runs (SQLite cannot open a file straight out of a compressed APK). Safe to
     * call on every launch — it is a no-op once the private copy already exists.
     */
    suspend fun extractIfNeeded() = withContext(Dispatchers.IO) {
        if (catalogFile.exists() && catalogFile.length() > 1_000_000) {
            if (db == null) reload()
            return@withContext
        }
        _extracting.value = true
        try {
            catalogFile.parentFile?.mkdirs()
            val tmp = File(catalogFile.parentFile, "catalog.sqlite.tmp")
            runCatching {
                appContext.assets.open("catalog.sqlite").use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output, 1 shl 20) }
                }
                if (catalogFile.exists()) catalogFile.delete()
                tmp.renameTo(catalogFile)
            }
            reload()
        } finally {
            _extracting.value = false
        }
    }

    /**
     * Replaces the active catalog with a user-picked catalog.sqlite file (SAF content Uri).
     * Lets the user point the app at a newer or alternative factory catalog from device
     * storage; the embedded one stays as the default. Returns true on success.
     */
    suspend fun importFrom(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        _extracting.value = true
        try {
            catalogFile.parentFile?.mkdirs()
            val tmp = File(catalogFile.parentFile, "catalog.sqlite.import")
            val ok = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output, 1 shl 20) }
                } ?: error("Nie można otworzyć wybranego pliku")
                // Minimal sanity check: a real SQLite file starts with "SQLite format 3\u0000".
                val header = ByteArray(16)
                tmp.inputStream().use { it.read(header) }
                require(String(header, 0, 15) == "SQLite format 3") { "To nie jest plik SQLite" }
                if (catalogFile.exists()) catalogFile.delete()
                tmp.renameTo(catalogFile)
            }.isSuccess
            if (!ok) tmp.delete()
            if (ok) reload()
            ok
        } finally {
            _extracting.value = false
        }
    }

    private suspend fun ensureOpen(): CatalogDatabase? {
        if (db == null && catalogFile.exists()) reload()
        return db
    }

    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) { catalogFile.exists() }

    // ───────────────────────────── Vehicles ─────────────────────────────

    suspend fun searchVehicles(query: String, region: String = "EU"): List<CatalogVehicle> =
        withContext(Dispatchers.IO) {
            val cat = ensureOpen() ?: return@withContext emptyList()
            val out = ArrayList<CatalogVehicle>()
            runCatching {
                cat.raw().rawQuery(
                    """
                    SELECT region, vehicle_type, name, install_set_ids
                    FROM vehicles
                    WHERE region = ? AND name LIKE ?
                    ORDER BY name, vehicle_type
                    LIMIT 50
                    """.trimIndent(),
                    arrayOf(region, "%$query%")
                ).use { c ->
                    while (c.moveToNext()) out.add(c.toVehicle())
                }
            }
            out
        }

    suspend fun vehicleModels(region: String = "EU"): List<String> = withContext(Dispatchers.IO) {
        val cat = ensureOpen() ?: return@withContext emptyList()
        val out = ArrayList<String>()
        runCatching {
            cat.raw().rawQuery(
                "SELECT DISTINCT name FROM vehicles WHERE region = ? ORDER BY name",
                arrayOf(region)
            ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        }
        out
    }

    private fun Cursor.toVehicle(): CatalogVehicle {
        val installSetIds = getString(3)?.let { raw ->
            runCatching {
                val arr = org.json.JSONArray(raw)
                (0 until arr.length()).map { arr.getInt(it) }
            }.getOrDefault(emptyList())
        } ?: emptyList()
        return CatalogVehicle(getString(0), getInt(1), getString(2), installSetIds)
    }

    // ───────────────────────────────── ECUs ─────────────────────────────

    suspend fun ecusForVehicle(vehicleType: Int, region: String = "EU"): List<CatalogEcu> =
        withContext(Dispatchers.IO) {
            val cat = ensureOpen() ?: return@withContext emptyList()
            val out = ArrayList<CatalogEcu>()
            val seen = HashSet<Int>()
            runCatching {
                cat.raw().rawQuery(
                    """
                    SELECT DISTINCT ve.category_id, ve.route_key, ve.request_address, ve.transport_kind,
                           e.key AS ecu_key, e.name AS ecu_name, e.database_name, e.support_mode
                    FROM vehicle_ecus ve
                    LEFT JOIN ecus e ON ve.category_id = e.category_id AND ve.region = e.region
                    WHERE ve.region = ? AND ve.vehicle_type = ?
                    ORDER BY e.name, ve.category_id
                    """.trimIndent(),
                    arrayOf(region, vehicleType.toString())
                ).use { c ->
                    while (c.moveToNext()) {
                        val catId = c.getInt(0)
                        if (!seen.add(catId)) continue
                        out.add(
                            CatalogEcu(
                                categoryId = catId,
                                ecuKey = c.getString(4) ?: "cat_$catId",
                                name = c.getString(5) ?: "ECU $catId",
                                databaseName = c.getString(6) ?: "",
                                supportMode = c.getString(7) ?: "",
                                transportKind = c.getString(3) ?: "ISO15765",
                                requestAddress = c.getString(2)
                            )
                        )
                    }
                }
            }
            out
        }

    // ──────────────────────── Customizations (adaptations) ───────────────

    suspend fun customizationsForVehicle(
        installedCategoryIds: List<Int>,
        groupId: Int? = null,
        region: String = "EU"
    ): List<CustomizationItem> = withContext(Dispatchers.IO) {
        val cat = ensureOpen() ?: return@withContext emptyList()
        if (installedCategoryIds.isEmpty()) return@withContext emptyList()
        val out = ArrayList<CustomizationItem>()
        runCatching {
            val placeholders = installedCategoryIds.joinToString(",") { "?" }
            val params = ArrayList<String>().apply {
                add(region)
                addAll(installedCategoryIds.map { it.toString() })
                if (groupId != null) add(groupId.toString())
            }
            var sql = """
                SELECT i.id, i.group_id, tg.value, ti.value, i.target_category_id, ecu.name,
                       i.write_did, i.current_bit_start, i.current_bit_end,
                       i.write_bit_start, i.write_bit_end, i.merge_mode, i.choice_list_id
                FROM customize_item_definitions i
                JOIN customize_group_definitions g ON i.group_id = g.group_id
                JOIN text_values tg ON g.name_id = tg.id
                JOIN text_values ti ON i.name_id = ti.id
                LEFT JOIN ecus ecu ON i.target_category_id = ecu.category_id AND ecu.region = ?
                WHERE i.target_category_id IN ($placeholders)
            """.trimIndent()
            if (groupId != null) sql += " AND i.group_id = ?"
            sql += " ORDER BY g.group_id, ti.value"

            val choiceCache = HashMap<Int, List<ChoiceOption>>()
            cat.raw().rawQuery(sql, params.toTypedArray()).use { c ->
                while (c.moveToNext()) {
                    val clId = if (c.isNull(12)) null else c.getInt(12)
                    val choices = clId?.let { id ->
                        choiceCache.getOrPut(id) { choicesForList(cat, id) }
                    } ?: emptyList()
                    out.add(
                        CustomizationItem(
                            itemId = c.getInt(0),
                            groupId = c.getInt(1),
                            groupName = c.getString(2) ?: "",
                            itemName = c.getString(3) ?: "",
                            targetCategoryId = c.getInt(4),
                            ecuName = c.getString(5) ?: "ECU ${c.getInt(4)}",
                            writeDid = if (c.isNull(6)) null else c.getInt(6),
                            currentBitStart = if (c.isNull(7)) null else c.getInt(7),
                            currentBitEnd = if (c.isNull(8)) null else c.getInt(8),
                            writeBitStart = if (c.isNull(9)) null else c.getInt(9),
                            writeBitEnd = if (c.isNull(10)) null else c.getInt(10),
                            mergeMode = c.getString(11),
                            choices = choices
                        )
                    )
                }
            }
        }
        out
    }

    private fun choicesForList(cat: CatalogDatabase, listId: Int): List<ChoiceOption> {
        val out = ArrayList<ChoiceOption>()
        runCatching {
            cat.raw().rawQuery(
                """
                SELECT m.position, d.value, tv.value
                FROM customize_choice_members m
                JOIN customize_choice_definitions d ON m.choice_id = d.id
                JOIN text_values tv ON d.name_id = tv.id
                WHERE m.list_id = ?
                ORDER BY m.position
                """.trimIndent(),
                arrayOf(listId.toString())
            ).use { c -> while (c.moveToNext()) out.add(ChoiceOption(c.getString(1) ?: "", c.getString(2) ?: "")) }
        }
        return out
    }

    suspend fun customizationGroups(): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        val cat = ensureOpen() ?: return@withContext emptyList()
        val out = ArrayList<Pair<Int, String>>()
        val seen = HashSet<Int>()
        runCatching {
            cat.raw().rawQuery(
                """
                SELECT g.group_id, t.value FROM customize_group_definitions g
                JOIN text_values t ON g.name_id = t.id ORDER BY g.group_id
                """.trimIndent(), null
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getInt(0)
                    if (seen.add(id)) out.add(id to (c.getString(1) ?: ""))
                }
            }
        }
        out
    }

    // ───────────────────────────────── DTCs ─────────────────────────────

    suspend fun lookupDtc(code: String): CatalogDtcInfo? = withContext(Dispatchers.IO) {
        val cat = ensureOpen() ?: return@withContext null
        var out: CatalogDtcInfo? = null
        runCatching {
            cat.raw().rawQuery(
                """
                SELECT tc.value, td.value, tm.value, tf.value
                FROM diagnostic_codes dc
                JOIN text_values tc ON dc.code_id = tc.id
                LEFT JOIN text_values td ON dc.description_id = td.id
                LEFT JOIN text_values tm ON dc.comment_id = tm.id
                LEFT JOIN text_values tf ON dc.failure_id = tf.id
                WHERE tc.value = ? LIMIT 1
                """.trimIndent(),
                arrayOf(code.trim().uppercase())
            ).use { c ->
                if (c.moveToNext()) {
                    out = CatalogDtcInfo(
                        code = c.getString(0) ?: code,
                        description = c.getString(1) ?: "",
                        comment = c.getString(2) ?: "",
                        failure = c.getString(3) ?: ""
                    )
                }
            }
        }
        out
    }

    /**
     * Best-effort DTC description: the factory catalog if it is downloaded (exact
     * Techstream wording), otherwise the bundled offline dictionary, otherwise a plain
     * "no description available" fallback so a code is never shown completely bare.
     */
    suspend fun describeDtc(code: String): CatalogDtcInfo {
        lookupDtc(code)?.let { if (it.description.isNotBlank()) return it }
        offline.lookup(code)?.let {
            return CatalogDtcInfo(code = it.code, description = it.description, comment = it.descriptionPl, failure = "")
        }
        return CatalogDtcInfo(code = code, description = "", comment = "", failure = "")
    }
}

data class CatalogState(val available: Boolean, val sizeMb: Long, val path: String)
