package com.kazik.toyotadiag.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One logged live-data row for CSV export / the graphing screen's history. */
@Entity(tableName = "live_data_log")
data class LiveDataSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestamp: Long,
    val pid: Int,
    val label: String,
    val value: Double,
    val unit: String,
)
