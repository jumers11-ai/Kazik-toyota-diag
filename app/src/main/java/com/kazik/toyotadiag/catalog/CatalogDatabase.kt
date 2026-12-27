package com.kazik.toyotadiag.catalog

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File

/**
 * Thin read-only wrapper around the downloaded `catalog.sqlite`. Opened with
 * [SQLiteDatabase.OPEN_READONLY] since the file is a 330 MB factory database the app only
 * ever queries, never writes — exactly like the desktop suite's `ToyotaCatalog`.
 */
class CatalogDatabase private constructor(private val db: SQLiteDatabase) {

    fun raw(): SQLiteDatabase = db

    fun close() = runCatching { db.close() }

    companion object {
        fun open(file: File): CatalogDatabase? {
            if (!file.exists()) return null
            return try {
                val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                CatalogDatabase(db)
            } catch (e: SQLiteException) {
                null
            }
        }
    }
}
