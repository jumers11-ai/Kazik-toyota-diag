package com.kazik.toyotadiag.catalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed class DownloadProgress {
    data class Progress(val downloaded: Long, val total: Long, val percent: Float) : DownloadProgress()
    data class Done(val path: String) : DownloadProgress()
    data class Failed(val message: String) : DownloadProgress()
}

/**
 * Downloads the Techstream/GTS factory catalog from the exact same public, token-free
 * source the desktop suite uses (kaikozlov/toyota-diagnostics, served over Git LFS media),
 * and verifies it against the same published SHA-256 — see toyota_catalog.py.
 */
object CatalogDownloader {

    const val CATALOG_SHA256 = "ff09ef63a171bf7c8386435bf9f83c4a7b84af28aa605733423244060eee1091"
    const val CATALOG_SIZE_BYTES = 344793088L
    private const val CATALOG_URL =
        "https://media.githubusercontent.com/media/kaikozlov/toyota-diagnostics/main/catalog/catalog.sqlite"

    fun download(destFile: File): Flow<DownloadProgress> = flow {
        val tmp = File(destFile.parentFile, "${destFile.name}.part")
        try {
            destFile.parentFile?.mkdirs()
            val conn = (URL(CATALOG_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
            }
            val total = conn.contentLengthLong.let { if (it > 0) it else CATALOG_SIZE_BYTES }
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var downloaded = 0L
                    var lastEmit = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        downloaded += n
                        if (downloaded - lastEmit > 1_000_000) {
                            emit(DownloadProgress.Progress(downloaded, total, downloaded * 100f / total))
                            lastEmit = downloaded
                        }
                    }
                }
            }

            if (!verifySha256(tmp)) {
                tmp.delete()
                emit(DownloadProgress.Failed("SHA-256 verification failed — the download was corrupted."))
                return@flow
            }
            if (destFile.exists()) destFile.delete()
            tmp.renameTo(destFile)
            emit(DownloadProgress.Done(destFile.absolutePath))
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            emit(DownloadProgress.Failed(e.message ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun verifySha256(file: File): Boolean {
        if (!file.exists() || file.length() < 1_000_000) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return hex.equals(CATALOG_SHA256, ignoreCase = true)
    }
}
