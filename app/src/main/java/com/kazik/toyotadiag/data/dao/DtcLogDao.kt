package com.kazik.toyotadiag.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.kazik.toyotadiag.data.entity.DtcLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DtcLogDao {
    @Query("SELECT * FROM dtc_log WHERE vin = :vin ORDER BY timestamp DESC")
    fun observeForVehicle(vin: String): Flow<List<DtcLogEntity>>

    @Insert
    suspend fun insertAll(entries: List<DtcLogEntity>)

    @Query("UPDATE dtc_log SET cleared = 1 WHERE vin = :vin AND cleared = 0")
    suspend fun markAllCleared(vin: String)
}
