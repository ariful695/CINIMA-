package com.ariful.euthopiar.update

import android.content.Context
import com.ariful.euthopiar.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class ApkDownloader(context: Context) {

    private val updatesDir = File(context.applicationContext.filesDir, "updates")

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .dns(com.ariful.euthopiar.player.PlayerPlaybackNetworking.playbackDns)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    private var activeCall: Call? = null

    fun cancel() {
        activeCall?.cancel()
        activeCall = null
    }

    suspend fun downloadApk(
        config: UpdateConfig,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val url = config.downloadUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS APK downloads are allowed."))
        }

        try {
            if (!updatesDir.exists()) {
                updatesDir.mkdirs()
            }
            cleanupOldApks()

            val tempFile = File(updatesDir, "AVOPLAY-update.apk.part")
            val finalFile = File(updatesDir, "AVOPLAY-update.apk")
            if (tempFile.exists()) tempFile.delete()
            if (finalFile.exists()) finalFile.delete()

            val maxAttempts = 2
            var lastError: Exception? = null
            for (attempt in 1..maxAttempts) {
                if (tempFile.exists()) tempFile.delete()
                if (finalFile.exists()) finalFile.delete()
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "AVOPLAY-Android/${BuildConfig.VERSION_NAME}")
                    .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                    .get()
                    .build()

                val call = downloadClient.newCall(request)
                activeCall = call
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            if (attempt < maxAttempts && (response.code == 408 || response.code == 429 || response.code >= 500)) {
                                lastError = IllegalStateException("Download failed with HTTP ${response.code}")
                                return@use
                            }
                            return@withContext Result.failure(
                                IllegalStateException("Download failed with HTTP ${response.code}")
                            )
                        }
                        if (!response.request.url.isHttps) {
                            return@withContext Result.failure(
                                SecurityException("Blocked non-HTTPS redirect during APK download.")
                            )
                        }
                        val ct = response.header("Content-Type").orEmpty().lowercase()
                        if (ct.contains("text/html")) {
                            return@withContext Result.failure(
                                IllegalStateException("Update link returned an HTML page instead of an APK.")
                            )
                        }

                        val body = response.body
                            ?: return@withContext Result.failure(IllegalStateException("Empty APK download body."))

                        val reportedLength = body.contentLength()
                        val totalBytes = when {
                            reportedLength > 0L -> reportedLength
                            config.fileSizeBytes > 0L -> config.fileSizeBytes
                            else -> -1L
                        }

                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReportTime = 0L
                        var lastReportedPercent = -1

                        body.byteStream().use { input ->
                            FileOutputStream(tempFile).use { output ->
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read

                                    val percent = if (totalBytes > 0L) {
                                        ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    } else {
                                        0
                                    }
                                    val now = System.currentTimeMillis()
                                    if (percent != lastReportedPercent || now - lastReportTime >= 150L) {
                                        lastReportedPercent = percent
                                        lastReportTime = now
                                        onProgress(downloaded, totalBytes, percent)
                                    }
                                }
                                output.flush()
                            }
                        }

                        if (downloaded < 512L * 1024L) {
                            tempFile.delete()
                            return@withContext Result.failure(
                                IllegalStateException("Downloaded file is too small ($downloaded bytes) and is not a valid APK.")
                            )
                        }

                        if (!tempFile.renameTo(finalFile)) {
                            tempFile.copyTo(finalFile, overwrite = true)
                            tempFile.delete()
                        }

                        onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded, 100)
                        return@withContext Result.success(finalFile)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    if (attempt >= maxAttempts) return@withContext Result.failure(e)
                }
            }
            Result.failure(lastError ?: IllegalStateException("APK download failed."))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            activeCall = null
        }
    }

    private fun cleanupOldApks() {
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk") || file.name.endsWith(".part")) {
                file.delete()
            }
        }
    }
}
