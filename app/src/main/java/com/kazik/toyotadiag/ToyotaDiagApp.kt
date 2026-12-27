package com.kazik.toyotadiag

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.kazik.toyotadiag.catalog.CatalogRepository
import com.kazik.toyotadiag.data.AppDatabase
import com.kazik.toyotadiag.repository.DiagnosticRepository

/**
 * Application singleton. Wires together the small set of long-lived objects the whole
 * app shares: the Room database, the factory catalog repository and the diagnostic
 * repository that owns the live ELM327 connection. No DI framework is used on purpose,
 * to keep the build graph small and resilient.
 */
class ToyotaDiagApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var catalogRepository: CatalogRepository
        private set

    lateinit var diagnosticRepository: DiagnosticRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = AppDatabase.getInstance(this)
        catalogRepository = CatalogRepository(this)
        diagnosticRepository = DiagnosticRepository(this, catalogRepository, database)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_LOGGING,
                    "Live data logging",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    companion object {
        const val CHANNEL_LOGGING = "live_data_logging"
        lateinit var instance: ToyotaDiagApp
            private set
    }
}
