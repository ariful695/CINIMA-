package com.ariful.euthopiar.data

import android.util.Base64
import com.ariful.euthopiar.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class AvoRepository(private val prefs: AppPreferences) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val logoCache = mutableMapOf<String, String?>()
    private val imdbCache = mutableMapOf<String, String?>()

    fun baseUrl(): String = prefs.getServerBaseUrl()

    fun resolveServerUrl(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return ""
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            return clean
        }
        return if (clean.startsWith("/")) "${baseUrl()}$clean" else "${baseUrl()}/$clean"
    }

    companion object {
        fun tmdbImageUrl(path: String?, size: String = "w500"): String? {
            val clean = path?.trim().orEmpty()
            if (clean.isBlank()) return null
            if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
            val effectiveSize = if (clean.endsWith(".svg", ignoreCase = true)) "original" else size
            return if (clean.startsWith("/")) {
                "https://image.tmdb.org/t/p/$effectiveSize$clean"
            } else {
                "https://image.tmdb.org/t/p/$effectiveSize/$clean"
            }
        }

        private fun encode(v: String): String =
            URLEncoder.encode(v, StandardCharsets.UTF_8.name())
    }

    private suspend fun getText(url: String, timeoutReadSec: Long = 22): String? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/plain, */*")
                .header("User-Agent", "AVOPLAY-Android/1.2 (Linux; Android)")
                .build()
            val customClient = if (timeoutReadSec != 28L) {
                client.newBuilder().readTimeout(timeoutReadSec, TimeUnit.SECONDS).build()
            } else {
                client
            }
            customClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun postJson(url: String, jsonBody: String, timeoutReadSec: Long = 24): String? =
        withContext(Dispatchers.IO) {
            try {
                val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url(url)
                    .post(body)
                    .header("Accept", "application/json")
                    .header("User-Agent", "AVOPLAY-Android/1.2 (Linux; Android)")
                    .build()
                val customClient = if (timeoutReadSec != 28L) {
                    client.newBuilder().readTimeout(timeoutReadSec, TimeUnit.SECONDS).build()
                } else {
                    client
                }
                customClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext null
                    res.body?.string()
                }
            } catch (_: Exception) {
                null
            }
        }

    private suspend fun getTmdbJson(endpoint: String, params: Map<String, String> = emptyMap()): JSONObject? {
        val cleanEndpoint = if (endpoint.startsWith("/")) endpoint else "/$endpoint"
        val queryParts = params.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
        val suffix = if (queryParts.isNotBlank()) "&$queryParts" else ""

        // 1. Direct TMDB API first (fast & independent of backend cold start)
        val directUrl = "https://api.themoviedb.org/3$cleanEndpoint?api_key=${BuildConfig.TMDB_API_KEY}&language=en-US$suffix"
        getText(directUrl, 10)?.let { body ->
            try {
                return JSONObject(body)
            } catch (_: Exception) {
            }
        }

        // 2. Fallback via server /api/tmdb proxy (if ISP blocks api.themoviedb.org)
        val proxyUrl = "${baseUrl()}/api/tmdb$cleanEndpoint?language=en-US$suffix"
        getText(proxyUrl, 16)?.let { body ->
            try {
                return JSONObject(body)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun parseMediaArray(arr: JSONArray?, forcedType: MediaType? = null): List<MediaItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawType = o.optString("media_type")
                if (rawType == "person") continue
                val mediaType = forcedType ?: MediaType.from(rawType)
                val id = o.optInt("id")
                if (id <= 0) continue
                val title = o.optString("title").ifBlank { o.optString("name") }.ifBlank { "Untitled" }
                val genres = mutableListOf<Int>()
                o.optJSONArray("genre_ids")?.let { gArr ->
                    for (gIdx in 0 until gArr.length()) {
                        val gid = gArr.optInt(gIdx)
                        if (gid > 0) genres.add(gid)
                    }
                }
                add(
                    MediaItem(
                        id = id,
                        mediaType = mediaType,
                        title = title,
                        overview = o.optString("overview"),
                        posterPath = o.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
                        backdropPath = o.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
                        releaseDate = o.optString("release_date").ifBlank { o.optString("first_air_date") },
                        voteAverage = o.optDouble("vote_average", 0.0),
                        genreIds = genres,
                        originalLanguage = o.optString("original_language", "en")
                    )
                )
            }
        }.distinctBy { "${it.mediaType.value}:${it.id}" }
    }

    // ==================== HOME & ANIME CATALOG ====================

    suspend fun getTrendingMovies(): List<MediaItem> {
        val json = getTmdbJson("/trending/movie/week")
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        return parsed.ifEmpty { CuratedCatalog.FALLBACK_MOVIES }
    }

    suspend fun getTrendingToday(): List<MediaItem> {
        val json = getTmdbJson("/trending/all/day")
        val parsed = parseMediaArray(json?.optJSONArray("results"))
        return parsed.ifEmpty { CuratedCatalog.FALLBACK_MOVIES + CuratedCatalog.FALLBACK_SERIES }
    }

    suspend fun getPopularTvSeries(): List<MediaItem> {
        val json = getTmdbJson("/tv/popular")
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.TV)
        return parsed.ifEmpty { CuratedCatalog.FALLBACK_SERIES }
    }

    suspend fun getTopRatedMovies(): List<MediaItem> {
        val json = getTmdbJson("/movie/top_rated")
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        return parsed.ifEmpty { CuratedCatalog.FALLBACK_MOVIES }
    }

    suspend fun getByGenre(genreId: Int): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/movie",
            mapOf("with_genres" to genreId.toString(), "sort_by" to "popularity.desc")
        )
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        return parsed.ifEmpty { CuratedCatalog.FALLBACK_MOVIES }
    }

    suspend fun getMoviesByLanguage(langCode: String): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/movie",
            mapOf("with_original_language" to langCode, "sort_by" to "popularity.desc")
        )
        return parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
    }

    suspend fun getTrendingAnimeToday(): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/tv",
            mapOf(
                "with_genres" to "16",
                "with_original_language" to "ja",
                "sort_by" to "popularity.desc"
            )
        )
        return parseMediaArray(json?.optJSONArray("results"), MediaType.TV).ifEmpty { CuratedCatalog.FALLBACK_ANIME }
    }

    suspend fun getTopRatedAnime(): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/tv",
            mapOf(
                "with_genres" to "16",
                "with_original_language" to "ja",
                "sort_by" to "vote_average.desc",
                "vote_count.gte" to "250"
            )
        )
        return parseMediaArray(json?.optJSONArray("results"), MediaType.TV).ifEmpty { CuratedCatalog.FALLBACK_ANIME }
    }

    suspend fun getPopularAnimeMovies(): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/movie",
            mapOf(
                "with_genres" to "16",
                "with_original_language" to "ja",
                "sort_by" to "popularity.desc"
            )
        )
        return parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
    }

    suspend fun getAiringAnime(): List<MediaItem> {
        val json = getTmdbJson("/tv/on_the_air")
        val all = parseMediaArray(json?.optJSONArray("results"), MediaType.TV)
        return all.filter { it.genreIds.contains(16) || it.originalLanguage == "ja" }.ifEmpty {
            CuratedCatalog.FALLBACK_ANIME
        }
    }

    suspend fun getAnimeByGenre(genreId: Int): List<MediaItem> {
        val genresParam = if (genreId == 16) "16" else "16,$genreId"
        val json = getTmdbJson(
            "/discover/tv",
            mapOf(
                "with_genres" to genresParam,
                "with_original_language" to "ja",
                "sort_by" to "popularity.desc"
            )
        )
        return parseMediaArray(json?.optJSONArray("results"), MediaType.TV).ifEmpty { CuratedCatalog.FALLBACK_ANIME }
    }

    suspend fun getMediaLogoUrl(id: Int, mediaType: MediaType, imdbId: String? = null): String? {
        val cacheKey = "${mediaType.value}:$id"
        if (logoCache.containsKey(cacheKey)) return logoCache[cacheKey]

        val json = getTmdbJson("/${mediaType.value}/$id/images", mapOf("include_image_language" to "en,null"))
        val logos = json?.optJSONArray("logos")
        var bestPath: String? = null
        if (logos != null && logos.length() > 0) {
            for (i in 0 until logos.length()) {
                val logo = logos.optJSONObject(i) ?: continue
                val filePath = logo.optString("file_path")
                if (filePath.isNotBlank() && !filePath.endsWith(".svg", ignoreCase = true)) {
                    bestPath = filePath
                    break
                }
            }
            if (bestPath == null) {
                bestPath = logos.optJSONObject(0)?.optString("file_path")?.takeIf { it.isNotBlank() }
            }
        }
        val resolved = tmdbImageUrl(bestPath, "w500")
            ?: imdbId?.takeIf { it.startsWith("tt") }?.let { "https://images.metahub.space/logo/medium/$it/img" }
        logoCache[cacheKey] = resolved
        return resolved
    }

    // ==================== DETAILS & SEASONS ====================

    suspend fun getMediaDetails(id: Int, mediaType: MediaType, seed: MediaItem? = null): MediaDetails? {
        val json = getTmdbJson(
            "/${mediaType.value}/$id",
            mapOf("append_to_response" to "credits,similar,images,external_ids")
        )
        if (json == null) {
            return seed?.let { MediaDetails(item = it) }
        }

        val genres = mutableListOf<Genre>()
        json.optJSONArray("genres")?.let { gArr ->
            for (i in 0 until gArr.length()) {
                val g = gArr.optJSONObject(i) ?: continue
                genres.add(Genre(g.optInt("id"), g.optString("name")))
            }
        }

        val imdbId = json.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
            ?: seed?.imdbId
        if (!imdbId.isNullOrBlank()) {
            imdbCache["${mediaType.value}:$id"] = imdbId
        }

        val cast = mutableListOf<CastMember>()
        json.optJSONObject("credits")?.optJSONArray("cast")?.let { cArr ->
            for (i in 0 until minOf(18, cArr.length())) {
                val c = cArr.optJSONObject(i) ?: continue
                cast.add(
                    CastMember(
                        id = c.optInt("id"),
                        name = c.optString("name"),
                        character = c.optString("character"),
                        profilePath = c.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
        }

        val similar = parseMediaArray(json.optJSONObject("similar")?.optJSONArray("results"), mediaType)

        val seasons = mutableListOf<SeasonSummary>()
        json.optJSONArray("seasons")?.let { sArr ->
            for (i in 0 until sArr.length()) {
                val s = sArr.optJSONObject(i) ?: continue
                val sNum = s.optInt("season_number")
                if (sNum <= 0) continue
                seasons.add(
                    SeasonSummary(
                        id = s.optInt("id", sNum),
                        seasonNumber = sNum,
                        name = s.optString("name").ifBlank { "Season $sNum" },
                        episodeCount = s.optInt("episode_count"),
                        posterPath = s.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
        }

        var logoUrl: String? = null
        json.optJSONObject("images")?.optJSONArray("logos")?.let { logos ->
            for (i in 0 until logos.length()) {
                val l = logos.optJSONObject(i) ?: continue
                val fp = l.optString("file_path")
                if (fp.isNotBlank() && !fp.endsWith(".svg", ignoreCase = true)) {
                    logoUrl = tmdbImageUrl(fp, "w500")
                    break
                }
            }
        }
        if (logoUrl == null && imdbId != null) {
            logoUrl = "https://images.metahub.space/logo/medium/$imdbId/img"
        }

        val epRun = json.optJSONArray("episode_run_time")?.optInt(0)
        val runtime = json.optInt("runtime").takeIf { it > 0 } ?: epRun?.takeIf { it > 0 }

        val title = json.optString("title").ifBlank { json.optString("name") }.ifBlank { seed?.title ?: "Untitled" }
        val item = MediaItem(
            id = json.optInt("id", id),
            mediaType = mediaType,
            title = title,
            overview = json.optString("overview").ifBlank { seed?.overview.orEmpty() },
            posterPath = json.optString("poster_path").takeIf { it.isNotBlank() && it != "null" } ?: seed?.posterPath,
            backdropPath = json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" } ?: seed?.backdropPath,
            releaseDate = json.optString("release_date").ifBlank { json.optString("first_air_date") }.ifBlank { seed?.releaseDate.orEmpty() },
            voteAverage = json.optDouble("vote_average", seed?.voteAverage ?: 0.0),
            genreIds = genres.map { it.id },
            originalLanguage = json.optString("original_language", seed?.originalLanguage ?: "en"),
            imdbId = imdbId
        )

        return MediaDetails(
            item = item,
            runtime = runtime,
            tagline = json.optString("tagline").takeIf { it.isNotBlank() },
            status = json.optString("status").takeIf { it.isNotBlank() },
            logoUrl = logoUrl,
            genres = genres,
            cast = cast,
            similar = similar,
            seasons = seasons
        )
    }

    suspend fun getSeasonDetails(tvId: Int, seasonNumber: Int): SeasonDetails {
        val json = getTmdbJson("/tv/$tvId/season/$seasonNumber")
        val epArr = json?.optJSONArray("episodes")
        val episodes = buildList {
            if (epArr != null) {
                for (i in 0 until epArr.length()) {
                    val e = epArr.optJSONObject(i) ?: continue
                    add(
                        Episode(
                            id = e.optInt("id"),
                            episodeNumber = e.optInt("episode_number", i + 1),
                            seasonNumber = e.optInt("season_number", seasonNumber),
                            name = e.optString("name").ifBlank { "Episode ${i + 1}" },
                            overview = e.optString("overview"),
                            stillPath = e.optString("still_path").takeIf { it.isNotBlank() && it != "null" },
                            airDate = e.optString("air_date"),
                            runtime = e.optInt("runtime").takeIf { it > 0 }
                        )
                    )
                }
            }
        }
        return SeasonDetails(
            seasonNumber = seasonNumber,
            name = json?.optString("name")?.ifBlank { "Season $seasonNumber" } ?: "Season $seasonNumber",
            episodes = episodes
        )
    }

    // ==================== SEARCH & DISCOVER ====================

    suspend fun searchMulti(query: String): List<MediaItem> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val json = getTmdbJson("/search/multi", mapOf("query" to clean, "include_adult" to "false"))
        val tmdbItems = parseMediaArray(json?.optJSONArray("results"))
        if (tmdbItems.isNotEmpty()) return tmdbItems
        val allFallback = CuratedCatalog.FALLBACK_MOVIES + CuratedCatalog.FALLBACK_SERIES + CuratedCatalog.FALLBACK_ANIME
        return allFallback.filter { it.title.contains(clean, ignoreCase = true) }
    }

    suspend fun discoverByFilters(typeFilter: String, genreId: Int?, year: String?): List<MediaItem> {
        val endpoint = if (typeFilter == "tv") "/discover/tv" else "/discover/movie"
        val params = mutableMapOf("sort_by" to "popularity.desc")
        if (genreId != null) params["with_genres"] = genreId.toString()
        if (!year.isNullOrBlank()) {
            when (year) {
                "2010s" -> {
                    params[if (typeFilter == "tv") "first_air_date.gte" else "primary_release_date.gte"] = "2010-01-01"
                    params[if (typeFilter == "tv") "first_air_date.lte" else "primary_release_date.lte"] = "2019-12-31"
                }
                "2000s" -> {
                    params[if (typeFilter == "tv") "first_air_date.gte" else "primary_release_date.gte"] = "2000-01-01"
                    params[if (typeFilter == "tv") "first_air_date.lte" else "primary_release_date.lte"] = "2009-12-31"
                }
                "Classic" -> {
                    params[if (typeFilter == "tv") "first_air_date.lte" else "primary_release_date.lte"] = "1999-12-31"
                }
                else -> {
                    params[if (typeFilter == "tv") "first_air_date_year" else "primary_release_year"] = year
                }
            }
        }
        val json = getTmdbJson(endpoint, params)
        return parseMediaArray(
            json?.optJSONArray("results"),
            if (typeFilter == "tv") MediaType.TV else MediaType.MOVIE
        )
    }

    // ==================== STREAM RESOLUTION (ALL 7 NUVIO REPOS + STREMIO + ARCHIVE) ====================

    private suspend fun resolveImdbId(item: MediaItem): String? {
        item.imdbId?.takeIf { it.startsWith("tt") }?.let { return it }
        val cacheKey = "${item.mediaType.value}:${item.id}"
        imdbCache[cacheKey]?.let { return it }

        val extJson = getTmdbJson("/${item.mediaType.value}/${item.id}/external_ids")
        val tmdbImdb = extJson?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
        if (tmdbImdb != null) {
            imdbCache[cacheKey] = tmdbImdb
            return tmdbImdb
        }

        val yearQ = item.releaseDate.take(4).takeIf { it.length == 4 }?.let { "&year=$it" }.orEmpty()
        val srvUrl = "${baseUrl()}/api/resolve-imdb?tmdbId=${item.id}&mediaType=${item.mediaType.value}&title=${encode(item.title)}$yearQ"
        getText(srvUrl, 8)?.let { body ->
            try {
                val found = JSONObject(body).optString("imdbId").takeIf { it.startsWith("tt") }
                if (found != null) {
                    imdbCache[cacheKey] = found
                    return found
                }
            } catch (_: Exception) {
            }
        }

        val cineType = if (item.mediaType == MediaType.TV) "series" else "movie"
        getText("https://v3-cinemeta.strem.io/catalog/$cineType/top/search=${encode(item.title)}.json", 8)?.let { body ->
            try {
                val metas = JSONObject(body).optJSONArray("metas")
                val candidate = metas?.optJSONObject(0)
                val id = candidate?.optString("imdb_id")?.ifBlank { candidate.optString("id") }
                if (!id.isNullOrBlank() && id.startsWith("tt")) {
                    imdbCache[cacheKey] = id
                    return id
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun parseNuvioResponse(rawBody: String?): StreamResolutionResult {
        if (rawBody.isNullOrBlank()) return StreamResolutionResult(emptyList(), emptyList())
        val parsedSources = mutableListOf<StreamSource>()
        val parsedSubs = mutableListOf<SubtitleTrack>()
        try {
            val json = JSONObject(rawBody)
            val sArr = json.optJSONArray("sources")
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    val s = sArr.optJSONObject(i) ?: continue
                    val rawStreamUrl = s.optString("url")
                    if (rawStreamUrl.isBlank()) continue
                    val fullUrl = resolveServerUrl(rawStreamUrl)
                    val headersMap = mutableMapOf<String, String>()
                    s.optJSONObject("headers")?.let { hObj ->
                        val keys = hObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            headersMap[k] = hObj.optString(k)
                        }
                    }
                    parsedSources.add(
                        StreamSource(
                            id = s.optString("id").ifBlank { "src-$i" },
                            providerName = s.optString("providerName").ifBlank { "Nuvio Server" },
                            label = s.optString("label").ifBlank { "HD Server ${i + 1}" },
                            quality = s.optString("quality").ifBlank { "HD" },
                            url = fullUrl,
                            format = s.optString("format").ifBlank {
                                if (fullUrl.contains(".m3u8", ignoreCase = true)) "hls" else "mp4"
                            },
                            audioLanguage = s.optString("audioLanguage").ifBlank { "Original" },
                            sizeLabel = s.optString("sizeLabel").takeIf { it.isNotBlank() },
                            isDirectPlayable = s.optBoolean("isDirectPlayable", true),
                            isVerified = s.optBoolean("isVerified", false),
                            headers = headersMap,
                            note = s.optString("note").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
            val subArr = json.optJSONArray("subtitles")
            if (subArr != null) {
                for (i in 0 until subArr.length()) {
                    val sub = subArr.optJSONObject(i) ?: continue
                    val subUrl = resolveServerUrl(sub.optString("url"))
                    if (subUrl.isBlank()) continue
                    parsedSubs.add(
                        SubtitleTrack(
                            id = sub.optString("id").ifBlank { "sub-$i" },
                            label = sub.optString("label").ifBlank { sub.optString("language", "English") },
                            language = sub.optString("language", "en"),
                            url = subUrl
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return StreamResolutionResult(parsedSources, parsedSubs)
    }

    private suspend fun queryStremioAddon(
        addon: ProviderConfig,
        target: ServerPickerTarget,
        imdbId: String?
    ): List<StreamSource> {
        val baseId = imdbId?.takeIf { it.startsWith("tt") } ?: "tmdb:${target.item.id}"
        val stremioType = if (target.item.mediaType == MediaType.TV) "series" else "movie"
        val seg = if (target.item.mediaType == MediaType.TV) {
            "$baseId:${target.seasonNumber ?: 1}:${target.episodeNumber ?: 1}"
        } else {
            baseId
        }
        val parts = addon.manifestUrl.split("?", limit = 2)
        val cleanBase = parts[0].replace(Regex("/manifest\\.json$", RegexOption.IGNORE_CASE), "").trimEnd('/')
        val querySuffix = if (parts.size > 1 && parts[1].isNotBlank()) "?${parts[1]}" else ""
        val endpointUrl = "$cleanBase/stream/$stremioType/$seg.json$querySuffix"

        val body = getText("${baseUrl()}/api/proxy?url=${encode(endpointUrl)}", 12)
            ?: getText(endpointUrl, 8)
            ?: return emptyList()

        return try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("streams") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    var rawUrl = s.optString("url").trim()
                    if (rawUrl.isBlank() || !rawUrl.startsWith("http", ignoreCase = true)) continue

                    // Skip HTML donation/landing pages and unplayable file-locker landing pages
                    if (Regex("/redirect\\?p=|donation\\.html|discord\\.gg|hubdrive\\.|gdflix\\.|vcloud\\.|filepress\\.|mixdrop\\.|streamtape\\.|doodstream\\.", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)) {
                        continue
                    }

                    // Convert pixeldrain web page URL to direct file download URL
                    Regex("^https?://pixeldrain\\.(?:com|dev|net)/u/([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE)
                        .find(rawUrl)?.groupValues?.getOrNull(1)?.let { pdId ->
                            rawUrl = "https://pixeldrain.com/api/file/$pdId?download"
                        }

                    val name = s.optString("name")
                    val title = s.optString("title").ifBlank { s.optString("description") }
                    val combined = "$name $title"
                    val quality = when {
                        Regex("2160p|4k|uhd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "4K"
                        Regex("1080p|fhd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "1080p"
                        Regex("720p|hd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "720p"
                        else -> "HD"
                    }
                    val lang = when {
                        Regex("\\bhindi\\b|\\bhin\\b|🇮🇳", RegexOption.IGNORE_CASE).containsMatchIn(combined) &&
                            Regex("\\benglish\\b|\\beng\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Hindi / English"
                        Regex("\\bhindi\\b|\\bhin\\b|🇮🇳", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Hindi"
                        Regex("\\bbengali\\b|\\bbangla\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Bengali"
                        Regex("\\bmulti|dual", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Dual Audio"
                        else -> "Original"
                    }

                    val headersMap = mutableMapOf<String, String>()
                    s.optJSONObject("behaviorHints")
                        ?.optJSONObject("proxyHeaders")
                        ?.optJSONObject("request")
                        ?.let { hObj ->
                            val keys = hObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                headersMap[k] = hObj.optString(k)
                            }
                        }

                    val isHls = rawUrl.contains(".m3u8", ignoreCase = true)
                    val isMkv = rawUrl.contains(".mkv", ignoreCase = true) ||
                        rawUrl.contains("pixeldrain", ignoreCase = true) ||
                        rawUrl.contains("googleusercontent.com", ignoreCase = true)
                    val finalUrl = if (isMkv || headersMap.isNotEmpty()) {
                        // Use direct URL if ExoPlayer can read it cleanly OR proxy when custom headers are present
                        val headerJson = if (headersMap.isNotEmpty()) JSONObject(headersMap as Map<*, *>).toString() else ""
                        if (headerJson.isNotBlank()) {
                            val b64 = Base64.encodeToString(
                                headerJson.toByteArray(Charsets.UTF_8),
                                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                            )
                            "${baseUrl()}/api/stream-proxy?url=${encode(rawUrl)}&h=${encode(b64)}"
                        } else {
                            rawUrl
                        }
                    } else {
                        rawUrl
                    }

                    val labelLine = (title.ifBlank { name }.ifBlank { "${addon.name} Stream" })
                        .replace("\n", " · ")
                        .take(72)

                    add(
                        StreamSource(
                            id = "stremio-${addon.id}-$i",
                            providerName = addon.name,
                            label = labelLine,
                            quality = quality,
                            url = finalUrl,
                            format = if (isHls) "hls" else "mp4",
                            audioLanguage = lang,
                            isDirectPlayable = true,
                            isVerified = true,
                            headers = headersMap,
                            note = "Stremio · ${addon.name}"
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun resolveStreamsProgressive(target: ServerPickerTarget): Flow<StreamResolutionResult> = channelFlow {
        val item = target.item
        val season = target.seasonNumber ?: 1
        val episode = target.episodeNumber ?: 1
        val year = item.releaseDate.take(4)
        val disabledIds = prefs.getDisabledProviderIds()

        val enabledNuvio = DefaultProviders.NUVIO_REPOS.filter { !disabledIds.contains(it.id) }
        val hindiPriorityUrls = enabledNuvio.take(4).map { it.manifestUrl }
        val generalUrls = enabledNuvio.drop(4).map { it.manifestUrl }
        val allNuvioUrls = enabledNuvio.map { it.manifestUrl }

        fun buildNuvioUrl(manifests: List<String>, extra: String): String = buildString {
            append("${baseUrl()}/api/nuvio/streams")
            append("?tmdbId=${item.id}")
            append("&mediaType=${item.mediaType.value}")
            append("&title=${encode(item.title)}")
            if (year.length == 4) append("&year=$year")
            if (item.mediaType == MediaType.TV) {
                append("&season=$season&episode=$episode")
            }
            append("&manifestUrls=${encode(manifests.joinToString(","))}")
            append(extra)
        }

        val mutex = Mutex()
        val accumulatedSources = mutableListOf<StreamSource>()
        val accumulatedSubs = mutableListOf<SubtitleTrack>()

        suspend fun emitBatch(newSources: List<StreamSource>, newSubs: List<SubtitleTrack>) {
            if (newSources.isEmpty() && newSubs.isEmpty()) return
            val snapshot = mutex.withLock {
                val existingUrls = accumulatedSources.map { "${it.url}::${it.audioLanguage}" }.toSet()
                newSources.forEach { src ->
                    if (!existingUrls.contains("${src.url}::${src.audioLanguage}")) {
                        accumulatedSources.add(src)
                    }
                }
                val existingSubUrls = accumulatedSubs.map { it.url }.toSet()
                newSubs.forEach { sub ->
                    if (!existingSubUrls.contains(sub.url)) {
                        accumulatedSubs.add(sub)
                    }
                }
                StreamResolutionResult(
                    sources = accumulatedSources.distinctBy { "${it.url}::${it.audioLanguage}" },
                    subtitles = accumulatedSubs.distinctBy { it.url }
                )
            }
            send(snapshot)
        }

        coroutineScope {
            // Wave 1A: Hindi-priority Nuvio fast-lane
            if (hindiPriorityUrls.isNotEmpty()) {
                launch {
                    val res = parseNuvioResponse(getText(buildNuvioUrl(hindiPriorityUrls, "&lane=fast"), 16))
                    emitBatch(res.sources, res.subtitles)
                }
            }

            // Wave 1B: Remaining Nuvio fast-lane with claimedRepos dedupe
            if (generalUrls.isNotEmpty()) {
                launch {
                    val claimed = if (hindiPriorityUrls.isNotEmpty()) {
                        "&claimedRepos=${encode(hindiPriorityUrls.joinToString(","))}"
                    } else ""
                    val res = parseNuvioResponse(getText(buildNuvioUrl(generalUrls, "&lane=fast$claimed"), 16))
                    emitBatch(res.sources, res.subtitles)
                }
            }

            // Wave 2: Deep / Multi-hop Nuvio scrapers across all enabled repos
            if (allNuvioUrls.isNotEmpty()) {
                launch {
                    val res = parseNuvioResponse(getText(buildNuvioUrl(allNuvioUrls, "&excludeFast=1"), 24))
                    emitBatch(res.sources, res.subtitles)
                }
            }

            // Wave 3: Stremio Direct HTTP Addons (PlavioHD, HdHub, Bollywood, Peerflix, Pipe)
            val enabledStremio = DefaultProviders.STREMIO_ADDONS.filter {
                it.kind == ProviderKind.STREMIO && !disabledIds.contains(it.id)
            }
            if (enabledStremio.isNotEmpty()) {
                launch {
                    val resolvedImdb = resolveImdbId(item)
                    enabledStremio.map { addon ->
                        async {
                            val list = queryStremioAddon(addon, target, resolvedImdb)
                            if (list.isNotEmpty()) {
                                emitBatch(list, emptyList())
                            }
                        }
                    }.awaitAll()
                }
            }

            // Archive.org direct MP4s when available
            if (!item.archiveIdentifier.isNullOrBlank()) {
                launch {
                    val arch = resolveArchiveStreams(item.archiveIdentifier)
                    emitBatch(arch, emptyList())
                }
            }
        }
    }

    private suspend fun resolveArchiveStreams(identifier: String): List<StreamSource> {
        val body = getText("https://archive.org/metadata/${encode(identifier)}", 10) ?: return emptyList()
        return try {
            val json = JSONObject(body)
            val files = json.optJSONArray("files") ?: return emptyList()
            buildList {
                for (i in 0 until files.length()) {
                    val f = files.optJSONObject(i) ?: continue
                    val name = f.optString("name")
                    if (name.endsWith(".mp4", ignoreCase = true)) {
                        add(
                            StreamSource(
                                id = "archive-$i",
                                providerName = "Archive.org",
                                label = "Archive Direct MP4 · $name",
                                quality = "720p",
                                url = "https://archive.org/download/$identifier/${encode(name)}",
                                format = "mp4",
                                audioLanguage = "Original",
                                isDirectPlayable = true,
                                isVerified = true
                            )
                        )
                    }
                }
            }.take(3)
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ==================== LIVE TV & SPORTS ====================

    suspend fun getLiveChannels(): List<LiveChannel> {
        val body = getText("${baseUrl()}/api/playfy/catalog/tv/playfy_channels.json", 22) ?: return emptyList()
        return try {
            val json = JSONObject(body)
            val metas = json.optJSONArray("metas") ?: return emptyList()
            buildList {
                for (i in 0 until metas.length()) {
                    val m = metas.optJSONObject(i) ?: continue
                    val id = m.optString("id").ifBlank { "live-$i" }
                    val name = m.optString("name").ifBlank { "Live Channel" }
                    val genres = m.optJSONArray("genres")
                    val group = genres?.optString(0)?.takeIf { it.isNotBlank() } ?: "Entertainment"
                    val logo = resolveServerUrl(m.optString("logo").ifBlank { m.optString("poster") })
                        .takeIf { it.isNotBlank() }
                    val streams = m.optJSONArray("streams")
                    val firstStream = streams?.optJSONObject(0)
                    val streamUrl = resolveServerUrl(firstStream?.optString("url"))
                    val fallbackUrls = buildList {
                        if (streams != null) {
                            for (sIdx in 1 until streams.length()) {
                                val u = resolveServerUrl(streams.optJSONObject(sIdx)?.optString("url"))
                                if (u.isNotBlank()) add(u)
                            }
                        }
                    }
                    val headersMap = mutableMapOf<String, String>()
                    firstStream?.optJSONObject("behaviorHints")
                        ?.optJSONObject("proxyHeaders")
                        ?.optJSONObject("request")
                        ?.let { hObj ->
                            val keys = hObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                headersMap[k] = hObj.optString(k)
                            }
                        }
                    add(
                        LiveChannel(
                            id = id,
                            name = name,
                            group = group,
                            logo = logo,
                            streamUrl = streamUrl,
                            headers = headersMap,
                            playlistName = firstStream?.optString("name")?.ifBlank { "PlayFy Live" } ?: "PlayFy Live",
                            fallbackUrls = fallbackUrls
                        )
                    )
                }
            }.distinctBy { it.id }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getLiveEvents(): List<LiveEventItem> {
        val body = getText("${baseUrl()}/api/playfy/events", 15) ?: return emptyList()
        return try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("events") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val info = e.optJSONObject("eventInfo")
                    val id = e.optString("id")
                    add(
                        LiveEventItem(
                            id = id,
                            title = e.optString("title").ifBlank { info?.optString("eventName") ?: "Live Match" },
                            category = e.optString("category").ifBlank { "Sports" },
                            imageUrl = resolveServerUrl(e.optString("image")).takeIf { it.isNotBlank() },
                            teamA = info?.optString("teamA").orEmpty(),
                            teamB = info?.optString("teamB").orEmpty(),
                            statusText = info?.optString("status").orEmpty().ifBlank { "LIVE" },
                            channelId = if (id.isNotBlank()) "event:$id" else null
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun resolveLiveStream(metaId: String): Pair<String?, Map<String, String>> {
        val cleanId = metaId.removePrefix("event:")
        val body = getText("${baseUrl()}/api/playfy/stream/tv/${encode(cleanId)}.json", 15) ?: return null to emptyMap()
        return try {
            val json = JSONObject(body)
            val streams = json.optJSONArray("streams") ?: return null to emptyMap()
            val first = streams.optJSONObject(0) ?: return null to emptyMap()
            var rawUrl = resolveServerUrl(first.optString("url")).takeIf { it.isNotBlank() } ?: first.optString("url")
            val headers = mutableMapOf<String, String>()
            first.optJSONObject("behaviorHints")
                ?.optJSONObject("proxyHeaders")
                ?.optJSONObject("request")
                ?.let { hObj ->
                    val keys = hObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headers[k] = hObj.optString(k)
                    }
                }
            val headerJson = if (headers.isNotEmpty()) JSONObject(headers as Map<*, *>).toString() else ""
            val finalUrl = if (headerJson.isNotBlank()) {
                val b64 = Base64.encodeToString(
                    headerJson.toByteArray(Charsets.UTF_8),
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                "${baseUrl()}/api/stream-proxy?url=${encode(rawUrl)}&h=${encode(b64)}"
            } else {
                rawUrl
            }
            finalUrl to headers
        } catch (_: Exception) {
            null to emptyMap()
        }
    }

    // ==================== MUSIC (RHYTHM) ====================

    data class MusicTrendingPayload(
        val songs: List<MusicTrack>,
        val albums: List<MusicAlbum>,
        val artists: List<MusicArtist>,
        val recentlyPlayed: List<MusicTrack>
    )

    private fun parseMusicTracks(arr: JSONArray?): List<MusicTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    MusicTrack(
                        id = o.optString("id").ifBlank { "track-$i" },
                        title = o.optString("title").ifBlank { "Unknown Track" },
                        artist = o.optString("artist").ifBlank { "Artist" },
                        album = o.optString("album"),
                        durationSec = o.optInt("duration"),
                        durationFormatted = o.optString("durationFormatted", "0:00"),
                        coverUrl = o.optString("coverUrl"),
                        audioUrl = o.optString("audioUrl"),
                        releaseYear = o.optString("releaseYear"),
                        language = o.optString("language", "English"),
                        genre = o.optString("genre")
                    )
                )
            }
        }.distinctBy { it.id }
    }

    suspend fun getMusicTrending(): MusicTrendingPayload {
        val body = getText("${baseUrl()}/api/music/trending", 16)
            ?: return MusicTrendingPayload(emptyList(), emptyList(), emptyList(), emptyList())
        return try {
            val json = JSONObject(body)
            val songs = parseMusicTracks(json.optJSONArray("trendingSongs"))
            val recent = parseMusicTracks(json.optJSONArray("recentlyPlayed"))
            val albums = buildList {
                json.optJSONArray("featuredAlbums")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val a = arr.optJSONObject(i) ?: continue
                        add(
                            MusicAlbum(
                                id = a.optString("id"),
                                title = a.optString("title").ifBlank { a.optString("name") },
                                artist = a.optString("artist"),
                                coverUrl = a.optString("coverUrl"),
                                year = a.optString("year")
                            )
                        )
                    }
                }
            }
            val artists = buildList {
                json.optJSONArray("popularArtists")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val ar = arr.optJSONObject(i) ?: continue
                        add(
                            MusicArtist(
                                id = ar.optString("id"),
                                name = ar.optString("name"),
                                imageUrl = ar.optString("imageUrl").ifBlank { ar.optString("image") }
                            )
                        )
                    }
                }
            }
            MusicTrendingPayload(songs, albums, artists, recent)
        } catch (_: Exception) {
            MusicTrendingPayload(emptyList(), emptyList(), emptyList(), emptyList())
        }
    }

    suspend fun getMusicFlixDiscover(): FlixMusicDiscover {
        val body = getText("${baseUrl()}/api/music/flix-music/discover", 16) ?: return FlixMusicDiscover()
        return try {
            val json = JSONObject(body)
            val top = parseMusicTracks(json.optJSONArray("topTracks"))
            val trending = parseMusicTracks(json.optJSONArray("trendingTracks"))
            val audius = parseMusicTracks(json.optJSONArray("audiusTracks"))
            val playlists = buildList {
                json.optJSONArray("playlists")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        add(
                            MusicPlaylist(
                                id = p.optString("id").ifBlank { "pl-$i" },
                                title = p.optString("title"),
                                creator = p.optString("creator", "Flix-Music"),
                                coverUrl = p.optString("coverUrl"),
                                trackCount = p.optInt("trackCount")
                            )
                        )
                    }
                }
            }
            FlixMusicDiscover(top, trending, audius, playlists)
        } catch (_: Exception) {
            FlixMusicDiscover()
        }
    }

    suspend fun searchMusic(query: String): List<MusicTrack> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val body = getText("${baseUrl()}/api/music/search?q=${encode(clean)}", 15) ?: return emptyList()
        return try {
            val json = JSONObject(body)
            parseMusicTracks(json.optJSONArray("songs"))
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun resolveMusicAudioUrl(track: MusicTrack): String? {
        val url = "${baseUrl()}/api/music/resolve-stream?title=${encode(track.title)}&artist=${encode(track.artist)}"
        val body = getText(url, 15)
        if (!body.isNullOrBlank()) {
            try {
                val json = JSONObject(body)
                val direct = json.optString("audioUrl320").ifBlank {
                    json.optString("directAudioUrl").ifBlank {
                        json.optString("mediaUrl").ifBlank {
                            json.optString("audioUrl160").ifBlank {
                                json.optString("audioUrl")
                            }
                        }
                    }
                }
                val resolved = resolveServerUrl(direct)
                if (resolved.isNotBlank() && !resolved.contains("preview", ignoreCase = true)) {
                    return resolved
                }
            } catch (_: Exception) {}
        }
        if (track.audioUrl.startsWith("http", ignoreCase = true) && !track.audioUrl.contains("preview", ignoreCase = true)) {
            return track.audioUrl
        }
        return track.audioUrl.takeIf { it.isNotBlank() }
    }

    suspend fun getMusicLyrics(track: MusicTrack): String? {
        val url = "${baseUrl()}/api/music/lyrics?track=${encode(track.title)}&artist=${encode(track.artist)}"
        val body = getText(url, 10) ?: return null
        return try {
            val json = JSONObject(body)
            json.optString("plainLyrics").ifBlank { json.optString("lyrics") }.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    // ==================== PROVIDER HEALTH & SERVER STATUS ====================

    suspend fun checkProvidersHealth(providers: List<ProviderConfig>): Map<String, ProviderHealthEntry> {
        if (providers.isEmpty()) return emptyMap()
        val arr = JSONArray()
        providers.forEach { p ->
            arr.put(JSONObject().apply {
                put("key", p.id)
                put("kind", when (p.kind) {
                    ProviderKind.NUVIO -> "nuvio"
                    ProviderKind.STREMIO, ProviderKind.LIVE -> "stremio"
                })
                put("url", resolveServerUrl(p.manifestUrl))
                put("name", p.name)
            })
        }
        val payload = JSONObject().put("targets", arr).toString()
        val resBody = postJson("${baseUrl()}/api/providers/health", payload, 25) ?: return emptyMap()
        return try {
            val root = JSONObject(resBody)
            val resultsObj = root.optJSONObject("results") ?: return emptyMap()
            buildMap {
                val keys = resultsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val entry = resultsObj.optJSONObject(k) ?: continue
                    put(
                        k,
                        ProviderHealthEntry(
                            key = k,
                            status = entry.optString("status", "offline"),
                            latencyMs = entry.optLong("latency", 0L),
                            detail = entry.optString("detail")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun testServerHealth(candidateUrl: String): Pair<Boolean, Long> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val clean = candidateUrl.trim().trimEnd('/')
        if (!clean.startsWith("http")) return@withContext false to -1L
        val body = getText("$clean/api/health", 8)
        val elapsed = System.currentTimeMillis() - start
        if (body != null && body.contains("\"ok\":true")) {
            true to elapsed
        } else {
            false to elapsed
        }
    }
}
