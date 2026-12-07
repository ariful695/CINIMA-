package com.ariful.euthopiar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val API_BASE: String = BuildConfig.API_BASE_URL.ifBlank {
    "https://ais-pre-cnufzr6kisnvduc2qzcrnu-868448564139.asia-east1.run.app"
}
private const val IMAGE_BASE = "https://image.tmdb.org/t/p"

internal data class Film(
    val id: String,
    val title: String,
    val type: String,
    val year: String,
    val poster: String,
    val backdrop: String,
    val overview: String,
    val rating: Double = 0.0,
)

internal data class StreamSource(val label: String, val url: String, val language: String = "")

internal object CatalogApi {
    suspend fun trending(): List<Film> = getFilms("/api/tmdb/trending/all/day", "")
    suspend fun trendingMovies(): List<Film> = getFilms("/api/tmdb/trending/movie/week", "movie")
    suspend fun popularTv(): List<Film> = getFilms("/api/tmdb/tv/popular", "tv")
    suspend fun topRatedMovies(): List<Film> = getFilms("/api/tmdb/movie/top_rated", "movie")

    suspend fun discover(type: String): List<Film> {
        val endpoint = if (type == "Movie") "/api/tmdb/discover/movie" else "/api/tmdb/discover/tv"
        return getFilms(endpoint, if (type == "Movie") "movie" else "tv", "sort_by" to "popularity.desc", "page" to "1")
    }

    suspend fun search(query: String): List<Film> {
        val encoded = encode(query)
        val json = request("/api/tmdb/search/multi?query=$encoded&include_adult=false&language=en-US")
        return parseFilms(json.optJSONArray("results"), "")
    }

    suspend fun details(film: Film): Film {
        val type = if (film.type == "Series") "tv" else "movie"
        val json = request("/api/tmdb/$type/${encode(film.id)}?append_to_response=credits,similar&language=en-US")
        return film.copy(
            title = json.optString("title", json.optString("name", film.title)),
            overview = json.optString("overview", film.overview),
            poster = image(json.optString("poster_path"), "w500").ifBlank { film.poster },
            backdrop = image(json.optString("backdrop_path"), "w1280").ifBlank { film.backdrop },
            year = json.optString("release_date", json.optString("first_air_date", film.year)).take(4),
            rating = json.optDouble("vote_average", film.rating),
        )
    }

    suspend fun streams(film: Film): List<StreamSource> {
        val type = if (film.type == "Series") "tv" else "movie"
        val query = "tmdbId=${encode(film.id)}&mediaType=$type&title=${encode(film.title)}&year=${encode(film.year)}"
        val json = request("/api/nuvio/streams?$query")
        val array = json.optJSONArray("sources") ?: JSONArray()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val url = item.optString("url").takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: return@mapNotNull null
            val label = listOf(item.optString("providerName"), item.optString("quality"), item.optString("audioLanguage"))
                .filter { it.isNotBlank() }.joinToString(" · ")
            StreamSource(label.ifBlank { item.optString("label", "Stream ${i + 1}") }, url, item.optString("audioLanguage"))
        }
    }

    private suspend fun getFilms(path: String, forcedType: String, vararg params: Pair<String, String>): List<Film> {
        val query = (listOf("language" to "en-US") + params.toList()).joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        val json = request("$path?$query")
        return parseFilms(json.optJSONArray("results"), forcedType)
    }

    private fun parseFilms(results: JSONArray?, forcedType: String): List<Film> {
        if (results == null) return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val item = results.optJSONObject(i) ?: return@mapNotNull null
            val type = when (forcedType) {
                "movie" -> "Movie"
                "tv" -> "Series"
                else -> if (item.optString("media_type") == "tv") "Series" else "Movie"
            }
            val id = item.optString("id")
            if (id.isBlank()) return@mapNotNull null
            val release = item.optString("release_date", item.optString("first_air_date"))
            Film(
                id = id,
                title = item.optString("title", item.optString("name", "Untitled")),
                type = type,
                year = release.take(4),
                poster = image(item.optString("poster_path"), "w500"),
                backdrop = image(item.optString("backdrop_path"), "w1280"),
                overview = item.optString("overview"),
                rating = item.optDouble("vote_average", 0.0),
            )
        }
    }

    private suspend fun request(path: String): JSONObject = withContext(Dispatchers.IO) {
        val connection = (URL(API_BASE.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Server returned HTTP $code")
            JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun image(path: String?, size: String): String {
        if (path.isNullOrBlank() || path == "null") return ""
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return "$IMAGE_BASE/$size/$path"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
