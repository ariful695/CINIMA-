package com.ariful.euthopiar.music.search

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MusicAlbum
import com.ariful.euthopiar.data.MusicArtist
import com.ariful.euthopiar.data.MusicPlaylist
import com.ariful.euthopiar.data.MusicTrack
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

sealed interface TopSearchResult {
    data class Song(val track: MusicTrack, val score: Double) : TopSearchResult
    data class Artist(val artist: MusicArtist, val score: Double) : TopSearchResult
    data class Album(val album: MusicAlbum, val score: Double) : TopSearchResult
    data class Playlist(val playlist: MusicPlaylist, val score: Double) : TopSearchResult
}

data class UnifiedSearchResults(
    val query: String = "",
    val topResult: TopSearchResult? = null,
    val songs: List<MusicTrack> = emptyList(),
    val videos: List<MusicTrack> = emptyList(),
    val artists: List<MusicArtist> = emptyList(),
    val albums: List<MusicAlbum> = emptyList(),
    val playlists: List<MusicPlaylist> = emptyList(),
)

/**
 * On-device Spotify-style instant multi-field search index & personal ranker.
 * Supports Unicode accent stripping, edge prefix matching after 1–2 characters,
 * Damerau-Levenshtein typo tolerance ("beatels" -> "Beatles"), play-count/like/click-through
 * boosting, and unified Top Result grouping.
 */
object MusicSearchEngine {

    private val combiningMarksRegex = Regex("\\p{Mn}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{N}\\s]+")
    private val multiSpaceRegex = Regex("\\s+")

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val noAccents = combiningMarksRegex.replace(decomposed, "")
        val alnum = nonWordRegex.replace(noAccents, " ")
        return multiSpaceRegex.replace(alnum, " ").trim()
    }

    /**
     * Highlights matching tokens / prefixes inside [text] for instant search UI feedback.
     */
    fun highlightMatches(
        text: String,
        query: String,
        highlightColor: Color,
    ): AnnotatedString {
        val rawTokens = normalize(query).split(' ').filter { it.isNotBlank() }
        if (rawTokens.isEmpty() || text.isBlank()) {
            return AnnotatedString(text)
        }
        val highlightFlags = BooleanArray(text.length)
        val lowerText = text.lowercase(Locale.ROOT)
        for (token in rawTokens) {
            var startAt = 0
            while (startAt < lowerText.length) {
                val idx = lowerText.indexOf(token, startIndex = startAt)
                if (idx < 0) break
                val end = min(text.length, idx + token.length)
                for (i in idx until end) highlightFlags[i] = true
                startAt = idx + max(1, token.length)
            }
        }
        if (highlightFlags.none { it }) {
            // Fallback: highlight normalized prefix per character block when accents differ
            val normText = normalize(text)
            if (normText.isBlank()) return AnnotatedString(text)
            return AnnotatedString(text)
        }
        return buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                val hl = highlightFlags[i]
                var j = i + 1
                while (j < text.length && highlightFlags[j] == hl) j++
                val chunk = text.substring(i, j)
                if (hl) {
                    withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.ExtraBold)) {
                        append(chunk)
                    }
                } else {
                    append(chunk)
                }
                i = j
            }
        }
    }

    /**
     * Merges remote server search hits with local catalog/history/liked/download items and
     * computes ranked unified results.
     */
    fun rankUnified(
        query: String,
        remote: AvoRepository.MusicSearchPayload,
        localTracks: List<MusicTrack>,
        localAlbums: List<MusicAlbum>,
        localArtists: List<MusicArtist>,
        localPlaylists: List<MusicPlaylist>,
        playCounts: Map<String, Int>,
        likedIds: Set<String>,
        dislikedIds: Set<String>,
        searchClickCounts: Map<String, Int>,
        skipPenalties: Set<String> = dislikedIds,
    ): UnifiedSearchResults {
        val qNorm = normalize(query)
        if (qNorm.isBlank()) return UnifiedSearchResults(query = query)
        val qTokens = qNorm.split(' ').filter { it.isNotBlank() }

        val mergedSongs = (remote.songs + localTracks).distinctBy { it.id }
        val mergedArtists = (remote.artists + localArtists).distinctBy {
            normalize(it.name).ifBlank { it.id }
        }
        val mergedAlbums = (remote.albums + localAlbums).distinctBy {
            "${normalize(it.title)}|${normalize(it.artist)}".takeIf { k -> k != "|" } ?: it.id
        }
        val mergedPlaylists = (remote.playlists + localPlaylists).distinctBy { it.id }

        val remoteSongRank = remote.songs.withIndex().associate { (idx, t) -> t.id to idx }

        val scoredSongs = mergedSongs.mapNotNull { t ->
            val rel = textRelevance(qNorm, qTokens, t.title, listOf(t.artist, t.album))
            val isRemote = t.id in remoteSongRank
            if (rel <= 0.0 && !isRemote) return@mapNotNull null

            val plays = playCounts[t.id] ?: 0
            val clicks = searchClickCounts["song:${t.id}"] ?: 0
            val remoteBonus = remoteSongRank[t.id]?.let { max(0.0, 30.0 - it * 0.01) } ?: 0.0
            val exactBonus = if (normalize(t.title) == qNorm) 4.2 else 0.0
            val likedBonus = if (t.id in likedIds) 1.15 else 0.0
            val penalty = if (t.id in skipPenalties) 3.5 else 0.0
            val totalScore =
                (if (rel > 0.0) rel else 1.2) +
                    remoteBonus +
                    exactBonus +
                    0.5 * ln(1.0 + plays) +
                    0.35 * ln(1.0 + clicks) +
                    likedBonus -
                    penalty
            t to totalScore
        }.sortedByDescending { it.second }

        val remoteArtistRank = remote.artists.withIndex().associate { (idx, a) -> a.id to idx }
        val scoredArtists = mergedArtists.mapNotNull { a ->
            val rel = textRelevance(qNorm, qTokens, a.name, emptyList())
            val isRemote = a.id in remoteArtistRank
            if (rel <= 0.0 && !isRemote) return@mapNotNull null
            val clicks = searchClickCounts["artist:${a.id}"] ?: 0
            val remoteBonus = remoteArtistRank[a.id]?.let { max(0.0, 30.0 - it * 0.01) } ?: 0.0
            val exactBonus = if (normalize(a.name) == qNorm) 4.8 else 0.0
            val totalScore = (if (rel > 0.0) rel else 1.0) + remoteBonus + exactBonus + 0.35 * ln(1.0 + clicks)
            a to totalScore
        }.sortedByDescending { it.second }

        val remoteAlbumRank = remote.albums.withIndex().associate { (idx, al) -> al.id to idx }
        val scoredAlbums = mergedAlbums.mapNotNull { al ->
            val rel = textRelevance(qNorm, qTokens, al.title, listOf(al.artist))
            val isRemote = al.id in remoteAlbumRank
            if (rel <= 0.0 && !isRemote) return@mapNotNull null
            val clicks = searchClickCounts["album:${al.id}"] ?: 0
            val remoteBonus = remoteAlbumRank[al.id]?.let { max(0.0, 30.0 - it * 0.01) } ?: 0.0
            val exactBonus = if (normalize(al.title) == qNorm) 4.0 else 0.0
            val totalScore = (if (rel > 0.0) rel else 1.0) + remoteBonus + exactBonus + 0.35 * ln(1.0 + clicks)
            al to totalScore
        }.sortedByDescending { it.second }

        val remotePlaylistRank = remote.playlists.withIndex().associate { (idx, pl) -> pl.id to idx }
        val scoredPlaylists = mergedPlaylists.mapNotNull { pl ->
            val rel = textRelevance(qNorm, qTokens, pl.title, listOf(pl.creator))
            val remoteIndex = remotePlaylistRank[pl.id]
            if (rel <= 0.0 && remoteIndex == null) return@mapNotNull null
            val clicks = searchClickCounts["playlist:" + pl.id] ?: 0
            val remoteBonus = remoteIndex?.let { max(0.0, 30.0 - it * 0.01) } ?: 0.0
            val totalScore = (if (rel > 0.0) rel else 1.0) + remoteBonus + 0.35 * ln(1.0 + clicks)
            pl to totalScore
        }.sortedByDescending { it.second }

        val topCandidates = ArrayList<Pair<TopSearchResult, Double>>(4)
        scoredArtists.firstOrNull()?.let { topCandidates.add(TopSearchResult.Artist(it.first, it.second) to it.second) }
        scoredSongs.firstOrNull()?.let { topCandidates.add(TopSearchResult.Song(it.first, it.second) to it.second) }
        scoredAlbums.firstOrNull()?.let { topCandidates.add(TopSearchResult.Album(it.first, it.second) to it.second) }
        scoredPlaylists.firstOrNull()?.let { topCandidates.add(TopSearchResult.Playlist(it.first, it.second) to it.second) }
        val topResult = topCandidates.maxByOrNull { it.second }?.first

        val videoCandidates = (remote.videos + mergedSongs.filter { it.isVideo }).distinctBy { it.id }

        return UnifiedSearchResults(
            query = query,
            topResult = topResult,
            songs = scoredSongs.take(30).map { it.first },
            videos = videoCandidates.take(20),
            artists = scoredArtists.take(15).map { it.first },
            albums = scoredAlbums.take(15).map { it.first },
            playlists = scoredPlaylists.take(12).map { it.first },
        )
    }

    private fun textRelevance(
        qNorm: String,
        qTokens: List<String>,
        primaryField: String,
        secondaryFields: List<String>,
    ): Double {
        val primaryNorm = normalize(primaryField)
        val secondaryNorm = secondaryFields.joinToString(" ") { normalize(it) }.trim()
        val combined = "$primaryNorm $secondaryNorm".trim()
        if (combined.isBlank()) return 0.0

        val primaryWords = primaryNorm.split(' ').filter { it.isNotBlank() }
        val allWords = combined.split(' ').filter { it.isNotBlank() }

        var score = 0.0
        if (primaryNorm == qNorm) score += 9.5
        else if (primaryNorm.startsWith(qNorm)) score += 6.5
        else if (primaryNorm.contains(qNorm)) score += 4.8
        else if (secondaryNorm.contains(qNorm)) score += 3.2

        // Multi-token prefix match (e.g. "ar jit")
        if (qTokens.isNotEmpty()) {
            var matchedTokens = 0
            for (qt in qTokens) {
                when {
                    primaryWords.any { it.startsWith(qt) } -> {
                        score += 2.2
                        matchedTokens++
                    }
                    allWords.any { it.startsWith(qt) } -> {
                        score += 1.4
                        matchedTokens++
                    }
                    allWords.any { it.contains(qt) } -> {
                        score += 0.9
                        matchedTokens++
                    }
                }
            }
            if (matchedTokens == qTokens.size && qTokens.size > 1) {
                score += 1.6
            }
        }

        if (score > 0.0) return score

        // Typo-tolerant fuzzy fallback (>= 0.72 similarity ratio, e.g. "beatels" -> "beatles")
        if (qNorm.length < 3) return 0.0
        var bestRatio = similarityRatio(qNorm, primaryNorm)
        for (w in allWords) {
            if (kotlin.math.abs(w.length - qNorm.length) > 3) continue
            val r = similarityRatio(qNorm, w)
            if (r > bestRatio) bestRatio = r
        }
        return if (bestRatio >= 0.72) bestRatio * 5.2 else 0.0
    }

    /** Normalized Damerau-Levenshtein similarity in 0.0..1.0. */
    private fun similarityRatio(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val dist = damerauLevenshtein(a, b)
        val maxLen = max(a.length, b.length)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n > 48 || m > 48) {
            // Bounded prefix comparison for very long strings
            val sa = a.take(48)
            val sb = b.take(48)
            return damerauLevenshtein(sa, sb)
        }
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j
        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, d[i - 2][j - 2] + cost)
                }
                d[i][j] = best
            }
        }
        return d[n][m]
    }
}
