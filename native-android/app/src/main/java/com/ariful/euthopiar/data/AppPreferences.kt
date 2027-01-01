package com.ariful.euthopiar.data

import android.content.Context
import android.content.SharedPreferences
import com.ariful.euthopiar.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

data class AvoUserProfile(
    val id: String,
    val name: String,
    val avatar: String = "🎬"
)


data class MusicPlaybackSnapshot(
    val queue: List<MusicTrack>,
    val currentTrackId: String,
    val positionMs: Long,
    val wasPlaying: Boolean,
    val isShuffled: Boolean,
    val repeatMode: String,
    val audioQuality: String
)

class AppPreferences(context: Context) {
    val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("avoplay_native_prefs", Context.MODE_PRIVATE)

    fun writeCacheFile(fileName: String, content: String) {
        try {
            val file = java.io.File(appContext.cacheDir, fileName)
            file.writeText(content)
        } catch (_: Exception) {
        }
    }

    fun readCacheFile(fileName: String): String? {
        return try {
            val file = java.io.File(appContext.cacheDir, fileName)
            if (file.exists() && file.length() > 0) file.readText() else null
        } catch (_: Exception) {
            null
        }
    }

    fun getCacheFileAgeMs(fileName: String): Long {
        return try {
            val file = java.io.File(appContext.cacheDir, fileName)
            if (file.exists() && file.length() > 0) {
                (System.currentTimeMillis() - file.lastModified()).coerceAtLeast(0L)
            } else {
                Long.MAX_VALUE
            }
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    private val profileDataKeys = listOf(
        "watchlist_json",
        "continue_watching_json",
        "favorite_live_ids",
        "recent_searches_json",
        "liked_tracks_json",
        "recent_music_tracks_json",
        "downloaded_music_tracks_json",
        "music_playlists_json",
        "captured_providers_json"
    )

    init {
        if (prefs.getString("profiles_json", null).isNullOrBlank()) {
            val defaults = listOf(AvoUserProfile("default", "Main", "🎬"))
            saveProfilesInternal(defaults)
            val editor = prefs.edit()
            profileDataKeys.forEach { key ->
                val legacyValue = prefs.all[key]
                if (legacyValue is String) editor.putString("default__$key", legacyValue)
                if (legacyValue is Set<*>) {
                    @Suppress("UNCHECKED_CAST")
                    editor.putStringSet("default__$key", (legacyValue as Set<String>).toSet())
                }
            }
            editor.putString("active_profile_id", "default")
                .putBoolean("profiles_migrated", true)
                .apply()
        }

        if (!prefs.getBoolean("non_hindi_bn_eng_purged_v2", false)) {
            val foreignRegex = Regex(
                "saimuel|gowaru|mooncrown|kennethjys|abinanthankv|ilcorsaro|stremio-italia|mammamia|streamvix|cinehd|cuevana|animeflv|3rabi|indostream|extcloud|cloudx|italian|turkish|german|french|vietnamese|cakestwix|lawliet|latinobrid|spanish-streams|mico-leao|top-x|topx|mycima|diziyou|onlykdrama|kisskh|dramafull|isaidub|mallumv|animesama|vostfr|brazuca|arabcity|fenixflix|froststream",
                RegexOption.IGNORE_CASE
            )
            val cleanedCustom = getCustomProviders().filterNot { p ->
                foreignRegex.containsMatchIn("${p.id} ${p.name} ${p.manifestUrl} ${p.description}")
            }
            saveCustomProviders(cleanedCustom)
            val validIds = (
                DefaultProviders.NUVIO_REPOS.map { it.id } +
                    DefaultProviders.CLOUDSTREAM_REPOS.map { it.id } +
                    DefaultProviders.STREMIO_ADDONS.map { it.id } +
                    cleanedCustom.map { it.id }
                ).toSet()
            val cleanedDisabled = getDisabledProviderIds().filter { validIds.contains(it) }.toSet()
            prefs.edit()
                .putStringSet("disabled_provider_ids", cleanedDisabled)
                .putBoolean("non_hindi_eng_purged_v1", true)
                .putBoolean("non_hindi_bn_eng_purged_v2", true)
                .apply()
        }

        if (!prefs.getBoolean("startup_prebuffer_v2_migrated", false)) {
            val existing = prefs.getInt("startup_prebuffer_seconds", 1)
            val editor = prefs.edit().putBoolean("startup_prebuffer_v2_migrated", true)
            if (existing == 5) {
                editor.putInt("startup_prebuffer_seconds", 1)
            }
            editor.apply()
        }

        prefs.edit()
            .remove("setting_allow_p2p")
            .remove("setting_p2p_enable_upload")
            .remove("setting_p2p_hide_torrent_stats")
            .remove("setting_p2p_torrent_profile")
            .remove("setting_p2p_cache_size")
            .remove("setting_auto_clear_p2p_exit")
            .apply()

        if (prefs.contains("theme_accent")) {
            prefs.edit().remove("theme_accent").apply()
        }

        if (!prefs.getBoolean("stravo_hyper_removed_v1", false)) {
            val deadStravoRegex = Regex(
                "stravo|starvo|hyper\\.stravo|stremio-hyper|hakunaymatata",
                RegexOption.IGNORE_CASE
            )
            val cleanedCustom = getCustomProviders().filterNot { p ->
                deadStravoRegex.containsMatchIn("${p.id} ${p.name} ${p.manifestUrl} ${p.description}")
            }
            saveCustomProviders(cleanedCustom)
            val cleanedDisabled = getDisabledProviderIds().filterNot { id ->
                deadStravoRegex.containsMatchIn(id)
            }.toSet()
            prefs.edit()
                .putStringSet("disabled_provider_ids", cleanedDisabled)
                .putBoolean("stravo_hyper_removed_v1", true)
                .apply()
        }
    }

    private fun saveProfilesInternal(profiles: List<AvoUserProfile>) {
        val json = JSONArray()
        profiles.forEach { profile ->
            json.put(JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("avatar", profile.avatar)
            })
        }
        prefs.edit().putString("profiles_json", json.toString()).apply()
    }

    fun getProfiles(): List<AvoUserProfile> {
        val raw = prefs.getString("profiles_json", null) ?: return listOf(AvoUserProfile("default", "Main"))
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").trim()
                    val name = item.optString("name").trim()
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(AvoUserProfile(id, name, item.optString("avatar", "🎬")))
                    }
                }
            }.ifEmpty { listOf(AvoUserProfile("default", "Main")) }
        } catch (_: Exception) {
            listOf(AvoUserProfile("default", "Main"))
        }
    }

    fun getActiveProfileId(): String {
        val saved = prefs.getString("active_profile_id", "default") ?: "default"
        return if (getProfiles().any { it.id == saved }) saved else "default"
    }

    fun setActiveProfile(id: String): Boolean {
        if (getProfiles().none { it.id == id }) return false
        prefs.edit().putString("active_profile_id", id).apply()
        return true
    }

    fun addProfile(name: String): List<AvoUserProfile> {
        val clean = name.trim().take(24)
        val current = getProfiles()
        if (clean.isBlank() || current.size >= 6 || current.any { it.name.equals(clean, true) }) return current
        val profile = AvoUserProfile("profile-${System.currentTimeMillis()}", clean)
        return (current + profile).also(::saveProfilesInternal)
    }

    fun deleteProfile(id: String): List<AvoUserProfile> {
        val current = getProfiles()
        if (current.size <= 1 || id == "default") return current
        val next = current.filterNot { it.id == id }
        if (getActiveProfileId() == id) {
            prefs.edit().putString("active_profile_id", next.first().id).apply()
        }
        val editor = prefs.edit()
        profileDataKeys.forEach { editor.remove("${id}__${it}") }
        editor.apply()
        saveProfilesInternal(next)
        return next
    }

    private fun profileKey(key: String): String = "${getActiveProfileId()}__${key}"

    fun getServerBaseUrl(): String {
        val saved = prefs.getString("server_base_url", null)?.trim().orEmpty()
        val isStalePreview = saved.contains("ais-pre-", ignoreCase = true) ||
            saved.contains("ais-dev-", ignoreCase = true) ||
            saved.contains("cinima-1.onrender.com", ignoreCase = true) ||
            saved.contains("localhost", ignoreCase = true) ||
            saved.contains("127.0.0.1", ignoreCase = true)
        val raw = if (saved.isNotBlank() && !isStalePreview && saved.startsWith("http")) {
            saved
        } else {
            if (isStalePreview) {
                prefs.edit().remove("server_base_url").apply()
            }
            BuildConfig.API_BASE_URL
        }
        return raw.trimEnd('/')
    }

    fun setServerBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/').ifBlank { BuildConfig.API_BASE_URL }
        prefs.edit().putString("server_base_url", clean).apply()
    }

    /**
     * When enabled (default: true), Native Android runs 100% directly on-device
     * without making any network requests to Render/server.ts proxy routes.
     */
    fun isZeroBackendMode(): Boolean = true

    fun setZeroBackendMode(enabled: Boolean) {
        prefs.edit().putBoolean("zero_backend_mode", true).apply()
    }

    fun getDisabledProviderIds(): Set<String> =
        prefs.getStringSet("disabled_provider_ids", emptySet())?.toSet() ?: emptySet()

    fun setProviderEnabled(providerId: String, enabled: Boolean) {
        val next = getDisabledProviderIds().toMutableSet()
        if (enabled) next.remove(providerId) else next.add(providerId)
        prefs.edit().putStringSet("disabled_provider_ids", next).apply()
    }

    fun enableAllProviders() {
        prefs.edit().putStringSet("disabled_provider_ids", emptySet()).apply()
    }

    fun getCustomProviders(): List<ProviderConfig> {
        val raw = prefs.getString("custom_providers_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("manifestUrl").trim()
                    if (url.isBlank()) continue
                    val kindRaw = o.optString("kind", "STREMIO")
                    val kind = ProviderKind.entries.firstOrNull { it.name.equals(kindRaw, true) } ?: ProviderKind.STREMIO
                    add(
                        ProviderConfig(
                            id = o.optString("id").ifBlank { "custom-$i" },
                            name = o.optString("name").ifBlank { "Custom Provider" },
                            author = o.optString("author", "Custom"),
                            description = o.optString("description", "User-installed manifest URL"),
                            manifestUrl = url,
                            kind = kind,
                            tags = listOf("Custom"),
                            pluginCount = 1
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addCustomProvider(name: String, manifestUrl: String, kind: ProviderKind): List<ProviderConfig> {
        val cleanUrl = manifestUrl.trim()
        if (cleanUrl.isBlank()) return getCustomProviders()
        val cleanName = name.trim().ifBlank {
            when (kind) {
                ProviderKind.NUVIO -> "Custom Nuvio Repo"
                ProviderKind.CLOUDSTREAM -> "Custom CloudStream Repo"
                ProviderKind.STREMIO -> "Custom Stremio Addon"
                ProviderKind.LIVE -> "Custom Live TV Addon"
            }
        }
        val existing = getCustomProviders().filterNot { it.manifestUrl.equals(cleanUrl, ignoreCase = true) }
        val newEntry = ProviderConfig(
            id = "custom-${System.currentTimeMillis()}",
            name = cleanName,
            author = "Custom",
            description = cleanUrl,
            manifestUrl = cleanUrl,
            kind = kind,
            tags = listOf("Custom"),
            pluginCount = 1
        )
        val next = listOf(newEntry) + existing
        saveCustomProviders(next)
        return next
    }

    fun removeCustomProvider(id: String): List<ProviderConfig> {
        val next = getCustomProviders().filterNot { it.id == id }
        saveCustomProviders(next)
        return next
    }

    private fun saveCustomProviders(list: List<ProviderConfig>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("author", p.author)
                put("description", p.description)
                put("manifestUrl", p.manifestUrl)
                put("kind", p.kind.name)
            })
        }
        prefs.edit().putString("custom_providers_json", arr.toString()).apply()
    }

    fun getThemeStyle(): ThemeStyle =
        ThemeStyle.fromKey(prefs.getString("theme_style", "obsidian"))

    fun setThemeStyle(style: ThemeStyle) {
        prefs.edit().putString("theme_style", style.key).apply()
    }


    // Persisted native settings shared by Compose screens and the Media3 player.
    fun getSettingBoolean(key: String, defaultValue: Boolean = false): Boolean =
        prefs.getBoolean("setting_$key", defaultValue)

    fun setSettingBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean("setting_$key", value).apply()
    }

    fun getSettingInt(key: String, defaultValue: Int): Int =
        prefs.getInt("setting_$key", defaultValue)

    fun setSettingInt(key: String, value: Int) {
        prefs.edit().putInt("setting_$key", value).apply()
    }

    fun getSettingString(key: String, defaultValue: String): String =
        prefs.getString("setting_$key", defaultValue) ?: defaultValue

    fun setSettingString(key: String, value: String) {
        prefs.edit().putString("setting_$key", value).apply()
    }

    private val downloadQualityOptions = setOf("Auto", "360p", "480p", "720p", "1080p", "4K")

    fun getDownloadQuality(): String {
        val saved = prefs.getString("download_quality", "Auto") ?: "Auto"
        return saved.takeIf { it in downloadQualityOptions } ?: "Auto"
    }

    fun setDownloadQuality(quality: String) {
        if (quality in downloadQualityOptions) {
            prefs.edit().putString("download_quality", quality).apply()
        }
    }

    fun isAllowP2pEnabled(): Boolean = false

    fun getPreferredQuality(): String {
        val raw = prefs.getString("preferred_quality", "720p") ?: "720p"
        return when {
            raw.equals("Auto", true) -> "Auto"
            raw.contains("4k", true) || raw.contains("2160", true) -> "4K"
            raw.contains("1080", true) -> "1080p"
            raw.contains("720", true) -> "720p"
            raw.contains("480", true) -> "480p"
            raw.contains("360", true) -> "360p"
            else -> "720p"
        }
    }

    fun setPreferredQuality(quality: String) {
        prefs.edit().putString("preferred_quality", quality).apply()
    }

    fun getPlayerBufferMb(): Int =
        prefs.getInt("player_buffer_mb", 50).coerceIn(25, 100)

    fun setPlayerBufferMb(mb: Int) {
        prefs.edit().putInt("player_buffer_mb", mb).apply()
    }

    fun getStartupPrebufferSeconds(): Int =
        prefs.getInt("startup_prebuffer_seconds", 1).coerceIn(1, 15)

    fun setStartupPrebufferSeconds(seconds: Int) {
        prefs.edit().putInt("startup_prebuffer_seconds", seconds.coerceIn(1, 15)).apply()
    }

    fun getPlayerLoadingAnimationEnabled(): Boolean =
        prefs.getBoolean("player_loading_animation", true)

    fun setPlayerLoadingAnimationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("player_loading_animation", enabled).apply()
    }

    fun getPreferredAudioLanguages(): List<String> =
        prefs.getString("preferred_audio_languages", "hi,en").orEmpty()
            .split(",").map { it.trim().lowercase() }
            .filter { it.matches(Regex("[a-z]{2,3}(-[a-z]{2,4})?")) }
            .distinct().take(5)

    fun setPreferredAudioLanguages(languages: List<String>) {
        prefs.edit().putString(
            "preferred_audio_languages",
            languages.map { it.trim().lowercase() }
                .filter { it.matches(Regex("[a-z]{2,3}(-[a-z]{2,4})?")) }
                .distinct().take(5).joinToString(",")
        ).apply()
    }

    fun getLiveMatchLanguage(): String =
        prefs.getString("live_match_language", "All")?.ifBlank { "All" } ?: "All"

    fun setLiveMatchLanguage(language: String) {
        prefs.edit().putString("live_match_language", language.ifBlank { "All" }).apply()
    }

    fun getWatchlist(): List<MediaItem> {
        val raw = prefs.getString(profileKey("watchlist_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val gIds = mutableListOf<Int>()
                    o.optJSONArray("genreIds")?.let { ga ->
                        for (g in 0 until ga.length()) {
                            val gid = ga.optInt(g)
                            if (gid > 0) gIds.add(gid)
                        }
                    }
                    add(
                        MediaItem(
                            id = o.optInt("id"),
                            mediaType = MediaType.from(o.optString("mediaType")),
                            title = o.optString("title"),
                            overview = o.optString("overview"),
                            posterPath = o.optString("posterPath").ifBlank { null },
                            backdropPath = o.optString("backdropPath").ifBlank { null },
                            releaseDate = o.optString("releaseDate"),
                            voteAverage = o.optDouble("voteAverage", 0.0),
                            genreIds = gIds,
                            originalLanguage = o.optString("originalLanguage", "en"),
                            imdbId = o.optString("imdbId").ifBlank { null }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveWatchlist(items: List<MediaItem>) {
        val arr = JSONArray()
        items.take(120).forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("mediaType", item.mediaType.value)
                put("title", item.title)
                put("overview", item.overview)
                put("posterPath", item.posterPath ?: "")
                put("backdropPath", item.backdropPath ?: "")
                put("releaseDate", item.releaseDate)
                put("voteAverage", item.voteAverage)
                put("genreIds", JSONArray(item.genreIds))
                put("originalLanguage", item.originalLanguage)
                put("imdbId", item.imdbId ?: "")
            })
        }
        prefs.edit().putString(profileKey("watchlist_json"), arr.toString()).apply()
    }

    fun getPinnedFavorites(): List<MediaItem> {
        val raw = prefs.getString(profileKey("pinned_favorites_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val gIds = mutableListOf<Int>()
                    o.optJSONArray("genreIds")?.let { ga ->
                        for (g in 0 until ga.length()) {
                            val gid = ga.optInt(g)
                            if (gid > 0) gIds.add(gid)
                        }
                    }
                    add(
                        MediaItem(
                            id = o.optInt("id"),
                            mediaType = MediaType.from(o.optString("mediaType")),
                            title = o.optString("title"),
                            overview = o.optString("overview"),
                            posterPath = o.optString("posterPath").ifBlank { null },
                            backdropPath = o.optString("backdropPath").ifBlank { null },
                            releaseDate = o.optString("releaseDate"),
                            voteAverage = o.optDouble("voteAverage", 0.0),
                            genreIds = gIds,
                            originalLanguage = o.optString("originalLanguage", "en"),
                            imdbId = o.optString("imdbId").ifBlank { null }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePinnedFavorites(items: List<MediaItem>) {
        val arr = JSONArray()
        items.distinctBy { "${it.mediaType.value}:${it.id}" }.take(40).forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("mediaType", item.mediaType.value)
                put("title", item.title)
                put("overview", item.overview)
                put("posterPath", item.posterPath ?: "")
                put("backdropPath", item.backdropPath ?: "")
                put("releaseDate", item.releaseDate)
                put("voteAverage", item.voteAverage)
                put("genreIds", JSONArray(item.genreIds))
                put("originalLanguage", item.originalLanguage)
                put("imdbId", item.imdbId ?: "")
            })
        }
        prefs.edit().putString(profileKey("pinned_favorites_json"), arr.toString()).apply()
    }

    fun episodeWatchedKey(mediaId: Int, season: Int, episode: Int): String =
        "$mediaId:s$season:e$episode"

    fun getWatchedEpisodeKeys(): Set<String> {
        val raw = prefs.getString(profileKey("watched_episodes_json"), null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun saveWatchedEpisodeKeys(keys: Set<String>) {
        val capped = keys.toList().takeLast(2_000)
        prefs.edit().putString(profileKey("watched_episodes_json"), JSONArray(capped).toString()).apply()
    }

    fun setEpisodeWatched(mediaId: Int, season: Int, episode: Int, watched: Boolean): Set<String> {
        val key = episodeWatchedKey(mediaId, season, episode)
        val next = getWatchedEpisodeKeys().toMutableSet()
        if (watched) next.add(key) else next.remove(key)
        saveWatchedEpisodeKeys(next)
        return next
    }

    fun toggleEpisodeWatched(mediaId: Int, season: Int, episode: Int): Set<String> {
        val key = episodeWatchedKey(mediaId, season, episode)
        val next = getWatchedEpisodeKeys().toMutableSet()
        if (!next.add(key)) next.remove(key)
        saveWatchedEpisodeKeys(next)
        return next
    }

    fun markSeasonWatched(mediaId: Int, season: Int, episodeNumbers: List<Int>, watched: Boolean): Set<String> {
        val next = getWatchedEpisodeKeys().toMutableSet()
        episodeNumbers.forEach { ep ->
            val key = episodeWatchedKey(mediaId, season, ep)
            if (watched) next.add(key) else next.remove(key)
        }
        saveWatchedEpisodeKeys(next)
        return next
    }

    fun getContinueWatching(): List<WatchProgressItem> {
        val raw = prefs.getString(profileKey("continue_watching_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sec = o.optLong("currentTimeSec", 0L).coerceAtLeast(0L)
                    val ms = o.optLong("currentTimeMs", 0L).coerceAtLeast(0L).let {
                        if (it > 0L) it else sec * 1000L
                    }
                    val gIds = mutableListOf<Int>()
                    o.optJSONArray("genreIds")?.let { ga ->
                        for (g in 0 until ga.length()) {
                            val gid = ga.optInt(g)
                            if (gid > 0) gIds.add(gid)
                        }
                    }
                    add(
                        WatchProgressItem(
                            key = o.optString("key"),
                            mediaId = o.optInt("mediaId"),
                            mediaType = MediaType.from(o.optString("mediaType")),
                            title = o.optString("title"),
                            posterPath = o.optString("posterPath").ifBlank { null },
                            backdropPath = o.optString("backdropPath").ifBlank { null },
                            seasonNumber = if (o.has("seasonNumber") && o.optInt("seasonNumber") > 0) o.optInt("seasonNumber") else null,
                            episodeNumber = if (o.has("episodeNumber") && o.optInt("episodeNumber") > 0) o.optInt("episodeNumber") else null,
                            episodeTitle = o.optString("episodeTitle").ifBlank { null },
                            currentTimeSec = if (sec > 0L) sec else (ms / 1000L),
                            currentTimeMs = ms,
                            durationSec = o.optLong("durationSec", 0L),
                            imdbId = o.optString("imdbId").ifBlank { null },
                            releaseDate = o.optString("releaseDate").ifBlank { null },
                            genreIds = gIds,
                            originalLanguage = o.optString("originalLanguage", "en").ifBlank { "en" },
                            updatedAt = o.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveContinueWatching(items: List<WatchProgressItem>) {
        val arr = JSONArray()
        items.asSequence()
            .filter { it.durationSec <= 0L || it.currentTimeSec < (it.durationSec * 0.98).toLong() }
            .distinctBy { it.key }
            .sortedByDescending { it.updatedAt }
            .take(60)
            .forEach { item ->
            val resolvedMs = item.effectiveTimeMs
            arr.put(JSONObject().apply {
                put("key", item.key)
                put("mediaId", item.mediaId)
                put("mediaType", item.mediaType.value)
                put("title", item.title)
                put("posterPath", item.posterPath ?: "")
                put("backdropPath", item.backdropPath ?: "")
                put("seasonNumber", item.seasonNumber ?: 0)
                put("episodeNumber", item.episodeNumber ?: 0)
                put("episodeTitle", item.episodeTitle ?: "")
                put("currentTimeSec", resolvedMs / 1000L)
                put("currentTimeMs", resolvedMs)
                put("durationSec", item.durationSec)
                put("imdbId", item.imdbId ?: "")
                put("releaseDate", item.releaseDate ?: "")
                put("genreIds", JSONArray(item.genreIds))
                put("originalLanguage", item.originalLanguage)
                put("updatedAt", item.updatedAt)
            })
        }
        prefs.edit().putString(profileKey("continue_watching_json"), arr.toString()).commit()
    }

    fun upsertWatchProgress(entry: WatchProgressItem) {
        if (entry.mediaId <= 0) return
        val existing = getContinueWatching().filterNot { it.key == entry.key }
        val updated = (listOf(entry) + existing).distinctBy { it.key }.sortedByDescending { it.updatedAt }
        saveContinueWatching(updated)
    }

    fun getCapturedProvider(progressKey: String): CapturedStreamProvider? {
        if (progressKey.isBlank()) return null
        val raw = prefs.getString(profileKey("captured_providers_json"), null) ?: return null
        return try {
            val arr = JSONArray(raw)
            val now = System.currentTimeMillis()
            val maxAgeMs = 2L * 60L * 60L * 1000L
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("key") != progressKey) continue
                val url = o.optString("url").trim()
                val capturedAt = o.optLong("capturedAtMs", 0L)
                if (url.isBlank() ||
                    (capturedAt > 0L && now - capturedAt > maxAgeMs) ||
                    com.ariful.euthopiar.player.PlayerPlaybackNetworking.isStreamUrlLikelyExpired(url, now)
                ) continue
                val headers = buildMap<String, String> {
                    o.optJSONObject("headers")?.let { hObj ->
                        val it = hObj.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            val v = hObj.optString(k).trim()
                            if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                        }
                    }
                }
                val drm = o.optJSONObject("drm")?.let { dObj ->
                    val clearKeys = buildMap<String, String> {
                        dObj.optJSONObject("clearKeys")?.let { ckObj ->
                            val it = ckObj.keys()
                            while (it.hasNext()) {
                                val k = it.next()
                                val v = ckObj.optString(k).trim()
                                if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                            }
                        }
                    }
                    val lic = dObj.optString("licenseUrl").trim().ifBlank { null }
                    if (clearKeys.isEmpty() && lic == null) null
                    else LiveDrmConfig(
                        type = dObj.optString("type", "clearKey").ifBlank { "clearKey" },
                        clearKeys = clearKeys,
                        licenseUrl = lic
                    )
                }
                return CapturedStreamProvider(
                    key = progressKey,
                    url = url,
                    format = o.optString("format", "hls").ifBlank { "hls" },
                    providerName = o.optString("providerName", ""),
                    audioLanguage = o.optString("audioLanguage", "Original").ifBlank { "Original" },
                    headers = headers,
                    drm = drm,
                    resumePosMs = o.optLong("resumePosMs", 0L).coerceAtLeast(0L),
                    durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                    capturedAtMs = capturedAt
                )
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun saveCapturedProvider(entry: CapturedStreamProvider) {
        if (entry.key.isBlank() || entry.url.isBlank()) return
        try {
            val now = System.currentTimeMillis()
            val maxAgeMs = 2L * 60L * 60L * 1000L
            val existingRaw = prefs.getString(profileKey("captured_providers_json"), null)
            val existingArr = if (!existingRaw.isNullOrBlank()) JSONArray(existingRaw) else JSONArray()
            val items = mutableListOf<JSONObject>()
            val newObj = JSONObject().apply {
                put("key", entry.key)
                put("url", entry.url.trim())
                put("format", entry.format)
                put("providerName", entry.providerName)
                put("audioLanguage", entry.audioLanguage)
                put("resumePosMs", entry.resumePosMs.coerceAtLeast(0L))
                put("durationMs", entry.durationMs.coerceAtLeast(0L))
                put("capturedAtMs", if (entry.capturedAtMs > 0L) entry.capturedAtMs else now)
                if (entry.headers.isNotEmpty()) {
                    put("headers", JSONObject().apply {
                        entry.headers.forEach { (k, v) ->
                            if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                        }
                    })
                }
                entry.drm?.let { d ->
                    put("drm", JSONObject().apply {
                        put("type", d.type)
                        if (!d.licenseUrl.isNullOrBlank()) put("licenseUrl", d.licenseUrl)
                        if (d.clearKeys.isNotEmpty()) {
                            put("clearKeys", JSONObject().apply {
                                d.clearKeys.forEach { (k, v) -> put(k, v) }
                            })
                        }
                    })
                }
            }
            items.add(newObj)
            for (i in 0 until existingArr.length()) {
                val o = existingArr.optJSONObject(i) ?: continue
                val k = o.optString("key")
                val u = o.optString("url")
                val ts = o.optLong("capturedAtMs", 0L)
                if (k.isNotBlank() && k != entry.key && u.isNotBlank() && (ts <= 0L || now - ts <= maxAgeMs)) {
                    items.add(o)
                }
            }
            val outArr = JSONArray()
            items.take(40).forEach { outArr.put(it) }
            prefs.edit().putString(profileKey("captured_providers_json"), outArr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun removeCapturedProvider(progressKey: String) {
        if (progressKey.isBlank()) return
        try {
            val raw = prefs.getString(profileKey("captured_providers_json"), null) ?: return
            val arr = JSONArray(raw)
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("key") != progressKey) out.put(o)
            }
            prefs.edit().putString(profileKey("captured_providers_json"), out.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun getDownloadedVideos(): List<DownloadedVideo> {
        val raw = prefs.getString(profileKey("downloaded_videos_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        DownloadedVideo(
                            id = o.optString("id"),
                            downloadId = o.optLong("downloadId"),
                            title = o.optString("title"),
                            mediaId = o.optInt("mediaId"),
                            mediaType = MediaType.from(o.optString("mediaType")),
                            posterPath = o.optString("posterPath").ifBlank { null },
                            backdropPath = o.optString("backdropPath").ifBlank { null },
                            seasonNumber = o.optInt("seasonNumber").takeIf { it > 0 },
                            episodeNumber = o.optInt("episodeNumber").takeIf { it > 0 },
                            episodeTitle = o.optString("episodeTitle").ifBlank { null },
                            quality = o.optString("quality", "Offline"),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveDownloadedVideos(items: List<DownloadedVideo>) {
        val arr = JSONArray()
        items.distinctBy { it.id }.sortedByDescending { it.createdAt }.take(100).forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("downloadId", item.downloadId)
                put("title", item.title)
                put("mediaId", item.mediaId)
                put("mediaType", item.mediaType.value)
                put("posterPath", item.posterPath ?: "")
                put("backdropPath", item.backdropPath ?: "")
                put("seasonNumber", item.seasonNumber ?: 0)
                put("episodeNumber", item.episodeNumber ?: 0)
                put("episodeTitle", item.episodeTitle ?: "")
                put("quality", item.quality)
                put("createdAt", item.createdAt)
            })
        }
        prefs.edit().putString(profileKey("downloaded_videos_json"), arr.toString()).apply()
    }

    fun upsertDownloadedVideo(item: DownloadedVideo) {
        saveDownloadedVideos(listOf(item) + getDownloadedVideos().filterNot { it.id == item.id })
    }

    fun removeDownloadedVideo(id: String) {
        saveDownloadedVideos(getDownloadedVideos().filterNot { it.id == id })
    }

    fun getFavoriteChannelIds(): Set<String> =
        prefs.getStringSet(profileKey("favorite_live_ids"), emptySet())?.toSet() ?: emptySet()

    fun saveFavoriteChannelIds(ids: Set<String>) {
        prefs.edit().putStringSet(profileKey("favorite_live_ids"), ids).apply()
    }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString(profileKey("recent_searches_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val next = (listOf(clean) + getRecentSearches().filterNot { it.equals(clean, ignoreCase = true) }).take(10)
        val arr = JSONArray().apply { next.forEach { put(it) } }
        prefs.edit().putString(profileKey("recent_searches_json"), arr.toString()).apply()
    }

    fun clearRecentSearches() {
        prefs.edit().remove(profileKey("recent_searches_json")).apply()
    }

    private fun parseTrackJsonList(raw: String?): List<MusicTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val durSec = o.optInt("durationSec", 0).coerceAtLeast(0)
                    val rawFmt = o.optString("durationFormatted", "").trim()
                    val cleanFmt = when {
                        durSec > 0 && (rawFmt.isBlank() || rawFmt == "0:00") -> "%d:%02d".format(durSec / 60, durSec % 60)
                        rawFmt == "0:00" -> ""
                        else -> rawFmt
                    }
                    add(
                        MusicTrack(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            album = o.optString("album"),
                            durationSec = durSec,
                            durationFormatted = cleanFmt,
                            coverUrl = o.optString("coverUrl"),
                            audioUrl = o.optString("audioUrl"),
                            releaseYear = o.optString("releaseYear"),
                            language = o.optString("language", "English"),
                            genre = o.optString("genre"),
                            mood = o.optString("mood"),
                            albumId = o.optString("albumId"),
                            artistId = o.optString("artistId"),
                            trackNumber = o.optInt("trackNumber", 0),
                            discNumber = o.optInt("discNumber", 1).coerceAtLeast(1),
                            explicit = o.optBoolean("explicit", false),
                            isVideo = o.optBoolean("isVideo", false),
                            subtitleMeta = o.optString("subtitleMeta")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeTrackJsonList(tracks: List<MusicTrack>, limit: Int): String {
        val arr = JSONArray()
        tracks.take(limit).forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("artist", t.artist)
                put("album", t.album)
                put("durationSec", t.durationSec)
                put("durationFormatted", t.durationFormatted)
                put("coverUrl", t.coverUrl)
                put("audioUrl", t.audioUrl)
                put("releaseYear", t.releaseYear)
                put("language", t.language)
                put("genre", t.genre)
                put("mood", t.mood)
                put("albumId", t.albumId)
                put("artistId", t.artistId)
                put("trackNumber", t.trackNumber)
                put("discNumber", t.discNumber)
                put("explicit", t.explicit)
                put("isVideo", t.isVideo)
                put("subtitleMeta", t.subtitleMeta)
            })
        }
        return arr.toString()
    }

    fun getLikedTracks(): List<MusicTrack> = parseTrackJsonList(prefs.getString(profileKey("liked_tracks_json"), null))

    fun saveLikedTracks(tracks: List<MusicTrack>) {
        prefs.edit().putString(profileKey("liked_tracks_json"), serializeTrackJsonList(tracks, 150)).apply()
    }


    fun getDownloadedMusicTracks(): List<DownloadedMusicTrack> {
        val raw = prefs.getString(profileKey("downloaded_music_tracks_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val trackJson = item.optJSONObject("track") ?: continue
                    val parsed = parseTrackJsonList(JSONArray().put(trackJson).toString()).firstOrNull() ?: continue
                    add(DownloadedMusicTrack(parsed, item.optLong("downloadId"), item.optString("localPath", "")))
                }
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveDownloadedMusicTracks(items: List<DownloadedMusicTrack>) {
        val arr = JSONArray()
        items.distinctBy { it.track.id }.take(500).forEach { item ->
            val trackArray = JSONArray(serializeTrackJsonList(listOf(item.track), 1))
            arr.put(
                JSONObject()
                    .put("downloadId", item.downloadId)
                    .put("localPath", item.localPath)
                    .put("track", trackArray.optJSONObject(0))
            )
        }
        prefs.edit().putString(profileKey("downloaded_music_tracks_json"), arr.toString()).apply()
    }

    fun getMusicPlaylists(): List<MusicPlaylist> {
        val raw = prefs.getString(profileKey("music_playlists_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val tracks = parseTrackJsonList(item.optJSONArray("tracks")?.toString())
                    add(MusicPlaylist(
                        id = item.optString("id"),
                        title = item.optString("title"),
                        creator = item.optString("creator", "You"),
                        coverUrl = item.optString("coverUrl"),
                        trackCount = tracks.size,
                        tracks = tracks
                    ))
                }
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveMusicPlaylists(items: List<MusicPlaylist>) {
        val arr = JSONArray()
        items.take(100).forEach { playlist ->
            arr.put(JSONObject().apply {
                put("id", playlist.id)
                put("title", playlist.title)
                put("creator", playlist.creator)
                put("coverUrl", playlist.coverUrl)
                put("tracks", JSONArray(serializeTrackJsonList(playlist.tracks, 500)))
            })
        }
        prefs.edit().putString(profileKey("music_playlists_json"), arr.toString()).apply()
    }


    fun saveMusicPlaybackSnapshot(snapshot: MusicPlaybackSnapshot) {
        val safeQueue = snapshot.queue.distinctBy { it.id }.take(100)
        val json = JSONObject().apply {
            put("queue", JSONArray(serializeTrackJsonList(safeQueue, 100)))
            put("currentTrackId", snapshot.currentTrackId)
            put("positionMs", snapshot.positionMs.coerceAtLeast(0L))
            put("wasPlaying", snapshot.wasPlaying)
            put("isShuffled", snapshot.isShuffled)
            put("repeatMode", snapshot.repeatMode)
            put("audioQuality", snapshot.audioQuality)
            put("savedAt", System.currentTimeMillis())
        }
        prefs.edit().putString(profileKey("music_playback_snapshot"), json.toString()).apply()
    }

    fun getMusicPlaybackSnapshot(): MusicPlaybackSnapshot? {
        val raw = prefs.getString(profileKey("music_playback_snapshot"), null) ?: return null
        return try {
            val json = JSONObject(raw)
            val tracks = parseTrackJsonList(json.optJSONArray("queue")?.toString())
            val currentId = json.optString("currentTrackId")
            if (tracks.isEmpty() || currentId.isBlank() || tracks.none { it.id == currentId }) return null
            MusicPlaybackSnapshot(
                queue = tracks,
                currentTrackId = currentId,
                positionMs = json.optLong("positionMs", 0L).coerceAtLeast(0L),
                wasPlaying = json.optBoolean("wasPlaying", false),
                isShuffled = json.optBoolean("isShuffled", false),
                repeatMode = json.optString("repeatMode", "off").takeIf { it in setOf("off", "all", "one") } ?: "off",
                audioQuality = json.optString("audioQuality", "MAX").takeIf { it in setOf("LOW", "MED", "HIGH", "MAX") } ?: "MAX"
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearMusicPlaybackSnapshot() {
        prefs.edit().remove(profileKey("music_playback_snapshot")).apply()
    }

    fun getRecentMusicTracks(): List<MusicTrack> = parseTrackJsonList(prefs.getString(profileKey("recent_music_tracks_json"), null))

    fun addRecentMusicTrack(track: MusicTrack): List<MusicTrack> {
        val next = (listOf(track) + getRecentMusicTracks().filterNot { it.id == track.id }).take(25)
        prefs.edit().putString(profileKey("recent_music_tracks_json"), serializeTrackJsonList(next, 25)).apply()
        return next
    }

    fun getExcludedTasteTrackIds(): Set<String> =
        prefs.getStringSet(profileKey("excluded_taste_track_ids"), emptySet())?.toSet() ?: emptySet()

    fun toggleExcludedTasteTrackId(trackId: String): Set<String> {
        val next = getExcludedTasteTrackIds().toMutableSet()
        if (trackId in next) next.remove(trackId) else next.add(trackId)
        prefs.edit().putStringSet(profileKey("excluded_taste_track_ids"), next).apply()
        return next
    }

    fun getRecentMusicSearches(): List<String> {
        val raw = prefs.getString(profileKey("recent_music_searches_json"), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecentMusicSearch(query: String): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return getRecentMusicSearches()
        val next = (listOf(clean) + getRecentMusicSearches().filterNot { it.equals(clean, ignoreCase = true) }).take(12)
        val arr = JSONArray().apply { next.forEach { put(it) } }
        prefs.edit().putString(profileKey("recent_music_searches_json"), arr.toString()).apply()
        return next
    }

    fun clearRecentMusicSearches() {
        prefs.edit().remove(profileKey("recent_music_searches_json")).apply()
    }

    fun getMusicSearchClickCounts(): Map<String, Int> {
        val raw = prefs.getString(profileKey("music_search_clicks_json"), null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optInt(k, 0)
                    if (v > 0) put(k, v)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun recordMusicSearchClick(key: String): Map<String, Int> {
        if (key.isBlank()) return getMusicSearchClickCounts()
        val next = getMusicSearchClickCounts().toMutableMap()
        next[key] = (next[key] ?: 0) + 1
        val trimmed = next.entries.sortedByDescending { it.value }.take(200)
        val obj = JSONObject()
        trimmed.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(profileKey("music_search_clicks_json"), obj.toString()).apply()
        return trimmed.associate { it.key to it.value }
    }

    data class ConfigBackupSummary(
        val preferencesCount: Int = 0,
        val profilesCount: Int = 0,
        val providersCount: Int = 0,
        val watchlistCount: Int = 0,
        val historyCount: Int = 0,
        val playlistsCount: Int = 0
    )

    fun exportConfigJson(): String {
        val root = JSONObject()
        root.put("app", "AVOPLAY")
        root.put("schemaVersion", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val settingsObj = JSONObject()
        prefs.all.forEach { (k, v) ->
            val isExportable = k.startsWith("setting_") || k in setOf(
                "theme_style", "preferred_quality", "download_quality",
                "player_buffer_mb", "startup_prebuffer_seconds", "player_loading_animation",
                "preferred_audio_languages", "server_base_url"
            )
            if (isExportable && v != null) {
                when (v) {
                    is Boolean -> settingsObj.put(k, v)
                    is Int -> settingsObj.put(k, v)
                    is Long -> settingsObj.put(k, v)
                    is Float -> settingsObj.put(k, v.toDouble())
                    is String -> settingsObj.put(k, v)
                }
            }
        }
        root.put("settings", settingsObj)

        val profilesArr = JSONArray()
        getProfiles().forEach { p ->
            profilesArr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("avatar", p.avatar)
            })
        }
        root.put("profiles", profilesArr)

        val disabledArr = JSONArray()
        getDisabledProviderIds().forEach { disabledArr.put(it) }
        root.put("disabledProviderIds", disabledArr)

        val customArr = JSONArray()
        getCustomProviders().forEach { p ->
            customArr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("author", p.author)
                put("description", p.description)
                put("manifestUrl", p.manifestUrl)
                put("kind", p.kind.name)
            })
        }
        root.put("customProviders", customArr)

        root.put("watchlist", JSONArray(prefs.getString(profileKey("watchlist_json"), "[]") ?: "[]"))
        root.put("continueWatching", JSONArray(prefs.getString(profileKey("continue_watching_json"), "[]") ?: "[]"))
        root.put("musicPlaylists", JSONArray(prefs.getString(profileKey("music_playlists_json"), "[]") ?: "[]"))
        return root.toString(2)
    }

    fun importConfigJson(raw: String): ConfigBackupSummary {
        val root = JSONObject(raw)
        var prefCount = 0
        val editor = prefs.edit()
        val settingsObj = root.optJSONObject("settings")
        if (settingsObj != null) {
            val keys = settingsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = settingsObj.opt(k) ?: continue
                val allowed = k.startsWith("setting_") || k in setOf(
                    "theme_style", "preferred_quality", "download_quality",
                    "player_buffer_mb", "startup_prebuffer_seconds", "player_loading_animation",
                    "preferred_audio_languages", "server_base_url"
                )
                if (!allowed) continue
                when (v) {
                    is Boolean -> { editor.putBoolean(k, v); prefCount++ }
                    is Int -> { editor.putInt(k, v); prefCount++ }
                    is Long -> {
                        if (k == "player_buffer_mb" || k == "startup_prebuffer_seconds") {
                            editor.putInt(k, v.toInt())
                        } else {
                            editor.putLong(k, v)
                        }
                        prefCount++
                    }
                    is Double -> { editor.putFloat(k, v.toFloat()); prefCount++ }
                    is String -> { editor.putString(k, v); prefCount++ }
                }
            }
        }
        root.optJSONArray("disabledProviderIds")?.let { arr ->
            val set = buildSet {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            editor.putStringSet("disabled_provider_ids", set)
        }
        editor.apply()

        var profilesCount = 0
        root.optJSONArray("profiles")?.let { arr ->
            val restored = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val name = o.optString("name").trim()
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(AvoUserProfile(id, name, o.optString("avatar", "🎬")))
                    }
                }
            }.distinctBy { it.id }.take(6)
            if (restored.isNotEmpty()) {
                saveProfilesInternal(restored)
                profilesCount = restored.size
            }
        }

        var providersCount = 0
        root.optJSONArray("customProviders")?.let { arr ->
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("manifestUrl").trim()
                    if (url.isBlank()) continue
                    val kindRaw = o.optString("kind", "STREMIO")
                    val kind = ProviderKind.entries.firstOrNull { it.name.equals(kindRaw, true) } ?: ProviderKind.STREMIO
                    add(
                        ProviderConfig(
                            id = o.optString("id").ifBlank { "custom-$i" },
                            name = o.optString("name").ifBlank { "Custom Provider" },
                            author = o.optString("author", "Custom"),
                            description = o.optString("description", url),
                            manifestUrl = url,
                            kind = kind,
                            tags = listOf("Custom"),
                            pluginCount = 1
                        )
                    )
                }
            }
            saveCustomProviders(list)
            providersCount = list.size
        }

        var wlCount = 0
        root.optJSONArray("watchlist")?.let { arr ->
            prefs.edit().putString(profileKey("watchlist_json"), arr.toString()).apply()
            wlCount = arr.length()
        }
        var histCount = 0
        root.optJSONArray("continueWatching")?.let { arr ->
            prefs.edit().putString(profileKey("continue_watching_json"), arr.toString()).apply()
            histCount = arr.length()
        }
        var plCount = 0
        root.optJSONArray("musicPlaylists")?.let { arr ->
            prefs.edit().putString(profileKey("music_playlists_json"), arr.toString()).apply()
            plCount = arr.length()
        }
        return ConfigBackupSummary(
            preferencesCount = prefCount,
            profilesCount = profilesCount,
            providersCount = providersCount,
            watchlistCount = wlCount,
            historyCount = histCount,
            playlistsCount = plCount
        )
    }

    fun resetAppearanceDefaults() {
        prefs.edit()
            .putString("theme_style", "obsidian")
            .putBoolean("setting_true_black", false)
            .putBoolean("setting_reduce_motion", false)
            .putBoolean("setting_ui_blur_enabled", true)
            .putString("setting_card_scale_mode", "flagship")
            .putString("setting_section_label_style", "accent_bar")
            .putString("setting_top10_style", "poster_tinted")
            .putString("setting_glass_style", "liquid")
            .putString("setting_navbar_style", "floating")
            .putString("setting_long_press_style", "glass_menu")
            .putBoolean("setting_extra_content_enabled", false)
            .putString("setting_catalog_regions", "global")
            .putString("setting_app_language_tag", "")
            .apply()
    }

    fun resetPlaybackDefaults() {
        setPreferredQuality("720p")
        setPlayerBufferMb(50)
        setStartupPrebufferSeconds(1)
        setPlayerLoadingAnimationEnabled(true)
        setDownloadQuality("Auto")
        prefs.edit()
            .putBoolean("setting_hardware_accel", true)
            .putString("setting_player_decoder_mode", "AUTO")
            .putString("setting_player_aspect_ratio", "FIT")
            .putBoolean("setting_smart_failover", true)
            .putBoolean("setting_audio_passthrough", false)
            .putBoolean("setting_auto_play_next", true)
            .putInt("setting_next_episode_countdown", 8)
            .putBoolean("setting_auto_skip_intro", false)
            .putInt("setting_intro_duration_sec", 85)
            .putInt("setting_outro_duration_sec", 30)
            .putInt("setting_seek_seconds", 10)
            .putInt("setting_subtitle_size", 18)
            .putString("setting_subtitle_color", "WHITE")
            .putString("setting_subtitle_font", "SANS")
            .putBoolean("setting_subtitle_bold", true)
            .putBoolean("setting_subtitle_outline", true)
            .putString("setting_subtitle_edge", "DROP_SHADOW")
            .putBoolean("setting_subtitle_background_enabled", false)
            .putString("setting_subtitle_bg_style", "NONE")
            .putInt("setting_subtitle_bg_opacity", 60)
            .putString("setting_subtitle_animation", "FADE")
            .putString("setting_subtitle_v_pos", "BOTTOM")
            .putInt("setting_subtitle_vertical_offset_pct", 6)
            .putString("setting_subtitle_h_align", "CENTER")
            .putBoolean("setting_external_subtitles", true)
            .apply()
    }

    fun getLyricsAnimationMode(): String =
        prefs.getString("setting_lyrics_anim_mode", "APPLE") ?: "APPLE"

    fun setLyricsAnimationMode(mode: String) {
        prefs.edit().putString("setting_lyrics_anim_mode", mode).apply()
    }

    fun isLyricsLineByLineOnly(): Boolean =
        prefs.getBoolean("setting_lyrics_line_only", false)

    fun setLyricsLineByLineOnly(enabled: Boolean) {
        prefs.edit().putBoolean("setting_lyrics_line_only", enabled).apply()
    }

    fun getLyricsSyncOffsetMs(trackId: String): Long {
        if (trackId.isBlank()) return 0L
        return prefs.getLong("lyrics_offset_$trackId", 0L).coerceIn(-5000L, 5000L)
    }

    fun setLyricsSyncOffsetMs(trackId: String, offsetMs: Long) {
        if (trackId.isBlank()) return
        val clamped = offsetMs.coerceIn(-5000L, 5000L)
        if (clamped == 0L) {
            prefs.edit().remove("lyrics_offset_$trackId").apply()
        } else {
            prefs.edit().putLong("lyrics_offset_$trackId", clamped).apply()
        }
    }

    // ==================== MATCH KICKOFF REMINDERS ====================

    fun getRemindedMatchIds(): Set<String> =
        prefs.getStringSet("reminded_match_ids", emptySet())?.toSet() ?: emptySet()

    fun addRemindedMatchId(eventId: String): Set<String> {
        if (eventId.isBlank()) return getRemindedMatchIds()
        val next = getRemindedMatchIds() + eventId
        prefs.edit().putStringSet("reminded_match_ids", next).apply()
        return next
    }

    fun removeRemindedMatchId(eventId: String): Set<String> {
        if (eventId.isBlank()) return getRemindedMatchIds()
        val next = getRemindedMatchIds() - eventId
        prefs.edit().putStringSet("reminded_match_ids", next).apply()
        return next
    }

    // ==================== SHARED AUDIO BOOST & EQUALIZER ====================

    fun getAudioBoostPercent(): Int =
        prefs.getInt("setting_audio_boost_pct", 100).coerceIn(100, 200)

    fun setAudioBoostPercent(percent: Int) {
        prefs.edit().putInt("setting_audio_boost_pct", percent.coerceIn(100, 200)).apply()
    }

    fun getEqEnabled(): Boolean =
        prefs.getBoolean("setting_eq_enabled", false)

    fun setEqEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("setting_eq_enabled", enabled).apply()
    }

    fun getEqPreset(): String =
        prefs.getString("setting_eq_preset", "Flat") ?: "Flat"

    fun setEqPreset(preset: String) {
        prefs.edit().putString("setting_eq_preset", preset).apply()
    }

    fun getEqBandLevels(): List<Int> {
        val raw = prefs.getString("setting_eq_bands_csv", null) ?: return List(5) { 0 }
        val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull() }
        return if (parsed.size == 5) parsed else List(5) { 0 }
    }

    fun setEqBandLevels(levels: List<Int>) {
        val csv = (0 until 5).joinToString(",") { levels.getOrElse(it) { 0 }.coerceIn(-1200, 1200).toString() }
        prefs.edit().putString("setting_eq_bands_csv", csv).apply()
    }
}
