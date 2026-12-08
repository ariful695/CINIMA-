package com.ariful.euthopiar.data

import android.content.Context
import android.content.SharedPreferences
import com.ariful.euthopiar.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("avoplay_native_prefs", Context.MODE_PRIVATE)

    fun getServerBaseUrl(): String {
        val saved = prefs.getString("server_base_url", null)?.trim().orEmpty()
        val isStalePreview = saved.contains("ais-pre-", ignoreCase = true) ||
            saved.contains("ais-dev-", ignoreCase = true) ||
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
            if (kind == ProviderKind.NUVIO) "Custom Nuvio Repo" else "Custom Stremio Addon"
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

    fun getThemeAccent(): ThemeAccent =
        ThemeAccent.fromKey(prefs.getString("theme_accent", "red"))

    fun setThemeAccent(accent: ThemeAccent) {
        prefs.edit().putString("theme_accent", accent.key).apply()
    }

    fun getThemeStyle(): ThemeStyle =
        ThemeStyle.fromKey(prefs.getString("theme_style", "material3"))

    fun setThemeStyle(style: ThemeStyle) {
        prefs.edit().putString("theme_style", style.key).apply()
    }

    fun getPreferredQuality(): String =
        prefs.getString("preferred_quality", "Auto") ?: "Auto"

    fun setPreferredQuality(quality: String) {
        prefs.edit().putString("preferred_quality", quality).apply()
    }

    fun getPlayerBufferMb(): Int =
        prefs.getInt("player_buffer_mb", 50).coerceIn(25, 100)

    fun setPlayerBufferMb(mb: Int) {
        prefs.edit().putInt("player_buffer_mb", mb).apply()
    }

    fun getWatchlist(): List<MediaItem> {
        val raw = prefs.getString("watchlist_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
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
                put("originalLanguage", item.originalLanguage)
                put("imdbId", item.imdbId ?: "")
            })
        }
        prefs.edit().putString("watchlist_json", arr.toString()).apply()
    }

    fun getContinueWatching(): List<WatchProgressItem> {
        val raw = prefs.getString("continue_watching_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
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
                            currentTimeSec = o.optLong("currentTimeSec", 0L),
                            durationSec = o.optLong("durationSec", 0L),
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
        items.take(40).forEach { item ->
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
                put("currentTimeSec", item.currentTimeSec)
                put("durationSec", item.durationSec)
                put("updatedAt", item.updatedAt)
            })
        }
        prefs.edit().putString("continue_watching_json", arr.toString()).apply()
    }

    fun upsertWatchProgress(entry: WatchProgressItem) {
        if (entry.mediaId <= 0) return
        val existing = getContinueWatching().filterNot { it.key == entry.key }
        val updated = listOf(entry) + existing
        saveContinueWatching(updated)
    }

    fun getFavoriteChannelIds(): Set<String> =
        prefs.getStringSet("favorite_live_ids", emptySet())?.toSet() ?: emptySet()

    fun saveFavoriteChannelIds(ids: Set<String>) {
        prefs.edit().putStringSet("favorite_live_ids", ids).apply()
    }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString("recent_searches_json", null) ?: return emptyList()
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
        prefs.edit().putString("recent_searches_json", arr.toString()).apply()
    }

    fun clearRecentSearches() {
        prefs.edit().remove("recent_searches_json").apply()
    }

    private fun parseTrackJsonList(raw: String?): List<MusicTrack> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        MusicTrack(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            album = o.optString("album"),
                            durationSec = o.optInt("durationSec"),
                            durationFormatted = o.optString("durationFormatted", "0:00"),
                            coverUrl = o.optString("coverUrl"),
                            audioUrl = o.optString("audioUrl"),
                            releaseYear = o.optString("releaseYear"),
                            language = o.optString("language", "English"),
                            genre = o.optString("genre")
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
            })
        }
        return arr.toString()
    }

    fun getLikedTracks(): List<MusicTrack> = parseTrackJsonList(prefs.getString("liked_tracks_json", null))

    fun saveLikedTracks(tracks: List<MusicTrack>) {
        prefs.edit().putString("liked_tracks_json", serializeTrackJsonList(tracks, 150)).apply()
    }

    fun getRecentMusicTracks(): List<MusicTrack> = parseTrackJsonList(prefs.getString("recent_music_tracks_json", null))

    fun addRecentMusicTrack(track: MusicTrack): List<MusicTrack> {
        val next = (listOf(track) + getRecentMusicTracks().filterNot { it.id == track.id }).take(25)
        prefs.edit().putString("recent_music_tracks_json", serializeTrackJsonList(next, 25)).apply()
        return next
    }
}
