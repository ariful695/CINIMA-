package com.ariful.euthopiar.update

import android.content.Context
import android.content.SharedPreferences
import com.ariful.euthopiar.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface FetchConfigResult {
    data class Success(val config: UpdateConfig, val fromCache: Boolean = false) : FetchConfigResult
    data class Failure(val errorMessage: String, val cachedConfig: UpdateConfig?) : FetchConfigResult
}

class UpdateRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("avoplay_update_prefs", Context.MODE_PRIVATE)
    private val appPrefs = com.ariful.euthopiar.data.AppPreferences(context.applicationContext)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getCandidateUpdateUrls(serverBaseUrl: String): List<String> {
        val candidates = mutableListOf<String>()

        fun addIfHttps(raw: String?) {
            val clean = raw?.trim().orEmpty()
            if (clean.startsWith("https://", ignoreCase = true) && !candidates.contains(clean)) {
                candidates.add(clean)
            }
        }

        // The release-hosted manifest is authoritative and is updated on every successful build.
        // The raw main-branch file can lag behind when the workflow cannot push its metadata commit.
        addIfHttps(BuildConfig.UPDATE_RELEASE_URL)
        addIfHttps(BuildConfig.UPDATE_MANIFEST_URL)
        val cleanBase = serverBaseUrl.trim().trimEnd('/')
        if (cleanBase.startsWith("https://", ignoreCase = true)) {
            addIfHttps("$cleanBase/update.json")
            addIfHttps("$cleanBase/api/app/update.json")
        }
        return candidates
    }

    suspend fun fetchRemoteConfig(serverBaseUrl: String): FetchConfigResult = withContext(Dispatchers.IO) {
        val urls = getCandidateUpdateUrls(serverBaseUrl)
        if (urls.isEmpty()) {
            return@withContext FetchConfigResult.Failure(
                errorMessage = "No HTTPS update manifest endpoint configured.",
                cachedConfig = loadCachedConfig()
            )
        }

        var lastError = "Unable to reach update server."
        var bestConfig: UpdateConfig? = null
        var bestConfigJson: String? = null

        // Check every configured source and select the highest valid versionCode.
        // This prevents a stale raw-GitHub manifest from hiding a newer release manifest.
        for (url in urls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache, no-store, max-age=0")
                    .header("Pragma", "no-cache")
                    .header("Accept", "application/json")
                    .header("User-Agent", "AVOPLAY-Android/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "Update server returned HTTP ${response.code}"
                        return@use
                    }
                    if (!response.request.url.isHttps) {
                        lastError = "Rejected insecure non-HTTPS redirect"
                        return@use
                    }
                    val body = response.body?.string()?.trim().orEmpty()
                    if (body.isEmpty()) {
                        lastError = "Update server returned empty response"
                        return@use
                    }
                    val parsed = parseUpdateConfig(body)
                    if (parsed != null) {
                        val currentBest = bestConfig
                        if (currentBest == null || parsed.latestVersionCode > currentBest.latestVersionCode) {
                            bestConfig = parsed
                            bestConfigJson = body
                        }
                    } else {
                        lastError = "Invalid or incomplete update.json format"
                    }
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network error while checking for updates"
            }
        }

        val selectedConfig = bestConfig
        if (selectedConfig != null) {
            bestConfigJson?.let(::saveCachedConfig)
            return@withContext FetchConfigResult.Success(selectedConfig, fromCache = false)
        }

        FetchConfigResult.Failure(
            errorMessage = lastError,
            cachedConfig = loadCachedConfig()
        )
    }

    fun loadCachedConfig(): UpdateConfig? {
        val raw = prefs.getString(KEY_CACHED_CONFIG_JSON, null) ?: return null
        return parseUpdateConfig(raw)
    }

    private fun saveCachedConfig(rawJson: String) {
        prefs.edit()
            .putString(KEY_CACHED_CONFIG_JSON, rawJson)
            .putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis())
            .apply()
    }

    fun parseUpdateConfig(rawJson: String): UpdateConfig? {
        return try {
            val clean = rawJson.removePrefix("\uFEFF").trim()
            val json = JSONObject(clean)
            val latestVersionCode = json.optInt("latestVersionCode", 0)
            val latestVersion = json.optString("latestVersion", "").trim()
            val downloadUrl = json.optString("downloadUrl", "").trim()
            val sha256 = json.optString("sha256", "").trim().lowercase()
            if (
                latestVersionCode <= 0 ||
                latestVersion.isEmpty() ||
                !downloadUrl.startsWith("https://", ignoreCase = true) ||
                !Regex("^[a-f0-9]{64}$").matches(sha256)
            ) {
                return null
            }
            val includePreReleases = appPrefs.getSettingBoolean("prerelease_updates", false)
            val isPreRelease = json.optBoolean("preRelease", false) ||
                Regex("(alpha|beta|rc\\d*)", RegexOption.IGNORE_CASE).containsMatchIn(latestVersion)
            if (isPreRelease && !includePreReleases) {
                return null
            }
            UpdateConfig(
                appName = json.optString("appName", "AVOPLAY").ifBlank { "AVOPLAY" },
                latestVersion = latestVersion,
                latestVersionCode = latestVersionCode,
                minimumSupportedVersionCode = json.optInt("minimumSupportedVersionCode", 1).coerceAtLeast(1),
                downloadUrl = downloadUrl,
                sha256 = sha256,
                fileSizeBytes = json.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                releaseNotes = json.optString("releaseNotes", "").trim(),
                forceUpdate = json.optBoolean("forceUpdate", false),
                updatedAt = json.optString("updatedAt", "").trim()
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val KEY_CACHED_CONFIG_JSON = "cached_update_config_json"
        private const val KEY_LAST_CHECK_MS = "last_update_check_ms"
    }
}
