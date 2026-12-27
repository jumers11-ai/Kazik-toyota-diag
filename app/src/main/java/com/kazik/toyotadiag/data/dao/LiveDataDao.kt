package com.kazik.toyotadiag.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.kazik.toyotadiag.data.entity.LiveDataSampleEntity

@Dao
interface LiveDataDao {
    @Insert
    suspend fun insertAll(samples: List<LiveDataSampleEntity>)

    @Query("SELECT * FROM live_data_log WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun forSession(sessionId: Long): List<LiveDataSampleEntity>

    @Query("SELECT DISTINCT sessionId FROM live_data_log ORDER BY sessionId DESC")
    suspend fun sessions(): List<Long>
}
