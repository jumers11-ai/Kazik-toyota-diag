package com.kazik.toyotadiag.data.dao

import androidx.room.*
import com.kazik.toyotadiag.data.entity.SavedVehicleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {
    @Query("SELECT * FROM saved_vehicles ORDER BY lastConnectedAt DESC")
    fun observeAll(): Flow<List<SavedVehicleEntity>>

    @Query("SELECT * FROM saved_vehicles WHERE vin = :vin LIMIT 1")
    suspend fun findByVin(vin: String): SavedVehicleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(vehicle: SavedVehicleEntity): Long

    @Delete
    suspend fun delete(vehicle: SavedVehicleEntity)
}
