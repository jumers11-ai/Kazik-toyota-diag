package com.kazik.toyotadiag.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.kazik.toyotadiag.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val htmlUrl: String,
)

/**
 * Checks GitHub Releases for a newer build of the app and can download + launch the
 * system package installer on the result — the app has no other distribution channel
 * (it is not on the Play Store), so this is the whole update path.
 */
object UpdateChecker {

    private const val API_URL = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"

    suspend fun checkForUpdate(): ReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").removePrefix("v").trim()
            if (tag.isEmpty() || !isNewer(tag, BuildConfig.VERSION_NAME)) return@withContext null

            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    if (name.endsWith(".apk") && !name.contains("debug")) {
                        apkUrl = a.optString("browser_download_url")
                        break
                    }
                }
            }
            if (apkUrl == null) return@withContext null

            ReleaseInfo(
                version = tag,
                notes = json.optString("body"),
                apkUrl = apkUrl,
                htmlUrl = json.optString("html_url")
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Compares two "major.minor.patch"-ish version strings numerically, part by part. */
    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".", "-").mapNotNull { it.toIntOrNull() }
        val l = local.split(".", "-").mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    fun downloadUpdate(context: Context, release: ReleaseInfo, onQueued: (Long) -> Unit) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(release.apkUrl))
            .setTitle("Kazik Toyota Diag ${release.version}")
            .setDescription("Pobieranie aktualizacji…")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context, Environment.DIRECTORY_DOWNLOADS, "kazik-toyota-diag-${release.version}.apk"
            )
            .setAllowedOverMetered(true)
        val id = dm.enqueue(request)
        onQueued(id)
    }

    fun installDownloadedApk(context: Context, version: String) {
        val file = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "kazik-toyota-diag-$version.apk"
        )
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
