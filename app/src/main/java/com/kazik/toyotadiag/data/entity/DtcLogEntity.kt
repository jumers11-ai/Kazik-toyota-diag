package com.kazik.toyotadiag.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dtc_log")
data class DtcLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vin: String,
    val code: String,
    val status: String,
    val ecuName: String,
    val description: String,
    val timestamp: Long = System.currentTimeMillis(),
    val cleared: Boolean = false,
)
