package com.kazik.toyotadiag.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_vehicles")
data class SavedVehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vin: String,
    val name: String,
    val region: String,
    val vehicleType: Int,
    val installSetIdsJson: String,
    val lastConnectedAt: Long = System.currentTimeMillis(),
)
