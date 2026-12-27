package com.kazik.toyotadiag.util

import android.content.Context
import com.kazik.toyotadiag.data.entity.LiveDataSampleEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Writes a logged live-data session to a CSV file under the app's exports folder. */
object CsvExporter {
    fun export(context: Context, sessionId: Long, samples: List<LiveDataSampleEntity>): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val name = "session_${sessionId}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
        val file = File(dir, name)
        file.bufferedWriter().use { writer ->
            writer.write("timestamp,pid,label,value,unit\n")
            for (s in samples) {
                writer.write("${s.timestamp},${s.pid},\"${s.label}\",${s.value},${s.unit}\n")
            }
        }
        return file
    }
}
