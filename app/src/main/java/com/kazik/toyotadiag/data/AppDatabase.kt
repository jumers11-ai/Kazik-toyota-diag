package com.kazik.toyotadiag.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.kazik.toyotadiag.data.dao.DtcLogDao
import com.kazik.toyotadiag.data.dao.LiveDataDao
import com.kazik.toyotadiag.data.dao.VehicleDao
import com.kazik.toyotadiag.data.entity.DtcLogEntity
import com.kazik.toyotadiag.data.entity.LiveDataSampleEntity
import com.kazik.toyotadiag.data.entity.SavedVehicleEntity

@Database(
    entities = [SavedVehicleEntity::class, DtcLogEntity::class, LiveDataSampleEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vehicleDao(): VehicleDao
    abstract fun dtcLogDao(): DtcLogDao
    abstract fun liveDataDao(): LiveDataDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kazik_toyota_diag.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
