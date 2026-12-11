package com.ariful.euthopiar.music.autoplay

import android.content.Context
import com.ariful.euthopiar.data.MusicListeningInsights
import com.ariful.euthopiar.data.MusicTrack
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.pow
import kotlin.math.sqrt

data class StoredPlayEvent(
    val trackId: String,
    val sessionId: Long,
    val listenedMs: Long,
    val durationMs: Long,
    val reason: String,
    val timestampMs: Long,
    val wasAutoplay: Boolean = false,
    val excludedFromTaste: Boolean = false,
)

/**
 * File-backed persistence for the Tuneflow Autoplay engine (catalog tracks, listening events,
 * ImplicitAls collaborative-filtering vectors, and serialized AutoplayEngine learning state).
 * Data is partitioned per profile so multi-profile listeners keep distinct taste models.
 */
class TuneflowStorage(
    context: Context,
    private var profileId: String = "default",
) {
    private val rootDir = File(context.applicationContext.filesDir, "tuneflow")

    // A new listening session starts after 30 minutes of silence.
    private val sessionGapMs = 30L * 60_000L
    private var sessionId = 0L
    private var lastEventTs = 0L

    @Synchronized
    fun setProfile(nextProfileId: String) {
        val clean = nextProfileId.trim().ifBlank { "default" }
        if (clean != profileId) {
            profileId = clean
            sessionId = 0L
            lastEventTs = 0L
        }
    }

    private fun profileDir(): File {
        val safe = profileId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        return File(rootDir, safe).apply { mkdirs() }
    }

    private fun tracksFile() = File(profileDir(), "tracks_v1.json")
    private fun eventsFile() = File(profileDir(), "events_v1.json")
    private fun cfFile() = File(profileDir(), "cf_vectors_v1.bin")
    private fun stateFile() = File(profileDir(), "engine_state_v1.bin")

    @Synchronized
    fun loadTracks(): List<MusicTrack> {
        val f = tracksFile()
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    if (id.isBlank()) continue
                    val durSec = o.optInt("durationSec", 0).coerceAtLeast(0)
                    val rawDurFmt = o.optString("durationFormatted", "").trim()
                    val cleanDurFmt = when {
                        durSec > 0 && (rawDurFmt.isBlank() || rawDurFmt == "0:00") -> "%d:%02d".format(durSec / 60, durSec % 60)
                        rawDurFmt == "0:00" -> ""
                        else -> rawDurFmt
                    }
                    add(
                        MusicTrack(
                            id = id,
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            album = o.optString("album"),
                            durationSec = durSec,
                            durationFormatted = cleanDurFmt,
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
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveTracks(tracks: Collection<MusicTrack>) {
        val arr = JSONArray()
        tracks.take(2_500).forEach { t ->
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
            })
        }
        writeTextAtomic(tracksFile(), arr.toString())
    }

    @Synchronized
    fun loadEvents(): List<StoredPlayEvent> {
        val f = eventsFile()
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            val out = ArrayList<StoredPlayEvent>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("trackId")
                if (id.isBlank()) continue
                val ev = StoredPlayEvent(
                    trackId = id,
                    sessionId = o.optLong("sessionId"),
                    listenedMs = o.optLong("listenedMs"),
                    durationMs = o.optLong("durationMs"),
                    reason = o.optString("reason"),
                    timestampMs = o.optLong("timestampMs"),
                    wasAutoplay = o.optBoolean("wasAutoplay", false),
                    excludedFromTaste = o.optBoolean("excludedFromTaste", false),
                )
                out.add(ev)
                if (ev.timestampMs > lastEventTs) {
                    lastEventTs = ev.timestampMs
                    sessionId = ev.sessionId
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun appendEvent(e: PlaybackEvent): List<StoredPlayEvent> {
        val existing = loadEvents().toMutableList()
        if (sessionId == 0L || e.timestampMs - lastEventTs > sessionGapMs) {
            sessionId = e.timestampMs
        }
        lastEventTs = e.timestampMs
        existing.add(
            StoredPlayEvent(
                trackId = e.trackId,
                sessionId = sessionId,
                listenedMs = e.listenedMs,
                durationMs = e.durationMs,
                reason = e.reason.name,
                timestampMs = e.timestampMs,
                wasAutoplay = e.wasAutoplay,
                excludedFromTaste = e.excludedFromTaste,
            )
        )
        val trimmed = if (existing.size > 1_500) existing.subList(existing.size - 1_500, existing.size).toList() else existing
        val arr = JSONArray()
        for (ev in trimmed) {
            arr.put(JSONObject().apply {
                put("trackId", ev.trackId)
                put("sessionId", ev.sessionId)
                put("listenedMs", ev.listenedMs)
                put("durationMs", ev.durationMs)
                put("reason", ev.reason)
                put("timestampMs", ev.timestampMs)
                put("wasAutoplay", ev.wasAutoplay)
                put("excludedFromTaste", ev.excludedFromTaste)
            })
        }
        writeTextAtomic(eventsFile(), arr.toString())
        return trimmed
    }

    @Synchronized
    fun clearHistoryAndTaste() {
        runCatching { eventsFile().delete() }
        runCatching { cfFile().delete() }
        runCatching { stateFile().delete() }
        sessionId = 0L
        lastEventTs = 0L
    }

    fun isCountedPlay(listenedMs: Long, durationMs: Long, reason: String = ""): Boolean {
        val threshold = if (durationMs > 0L) minOf(30_000L, (durationMs * 0.5).toLong()) else 30_000L
        return listenedMs >= threshold || (reason == EndReason.FINISHED.name && listenedMs >= 5_000L)
    }

    /**
     * Computes 30-day half-life decayed favourites, all-time play counts, recommended hit/skip
     * evaluation metrics, and a hybrid (item-based session CF + tag/artist content) Made For You mix.
     */
    fun computeListeningStats(
        tracksById: Map<String, MusicTrack>,
        excludedIds: Set<String>,
        likedIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<MusicListeningInsights, List<MusicTrack>> {
        val events = loadEvents()
        val decayedScores = HashMap<String, Double>()
        val allTimeCounts = HashMap<String, Int>()
        val lastPlayedAt = HashMap<String, Long>()
        val sessionBuckets = LinkedHashMap<Long, MutableSet<String>>()
        val skipPenaltyByTrack = HashMap<String, Float>()
        val skipPenaltyByArtist = HashMap<String, Float>()

        var countedPlays = 0
        var recPlays = 0
        var recHits = 0
        var recSkips = 0
        var normalSkips = 0

        for (ev in events) {
            val counted = isCountedPlay(ev.listenedMs, ev.durationMs, ev.reason)
            val earlySkip = ev.listenedMs < 10_000L &&
                ev.reason != EndReason.FINISHED.name &&
                ev.reason != EndReason.USER_STOPPED.name

            if (ev.wasAutoplay) {
                recPlays++
                if (counted) recHits++
                if (earlySkip) recSkips++
            } else if (earlySkip) {
                normalSkips++
            }

            if (ev.excludedFromTaste || ev.trackId in excludedIds) continue

            if (counted) {
                countedPlays++
                val prevTs = lastPlayedAt[ev.trackId] ?: 0L
                if (ev.timestampMs > prevTs) lastPlayedAt[ev.trackId] = ev.timestampMs
                val ageDays = ((nowMs - ev.timestampMs).coerceAtLeast(0L)).toDouble() / 86_400_000.0
                val decayWeight = 0.5.pow(ageDays / 30.0)
                decayedScores[ev.trackId] = (decayedScores[ev.trackId] ?: 0.0) + decayWeight
                allTimeCounts[ev.trackId] = (allTimeCounts[ev.trackId] ?: 0) + 1
                sessionBuckets.getOrPut(ev.sessionId) { LinkedHashSet() }.add(ev.trackId)
            } else if (earlySkip) {
                skipPenaltyByTrack[ev.trackId] = (skipPenaltyByTrack[ev.trackId] ?: 0f) + 1f
                val artistKey = tracksById[ev.trackId]?.artist?.lowercase(Locale.ROOT)?.trim().orEmpty()
                if (artistKey.isNotBlank()) {
                    skipPenaltyByArtist[artistKey] = (skipPenaltyByArtist[artistKey] ?: 0f) + 0.5f
                }
            }
        }

        val decayedTopTracks = decayedScores.entries
            .sortedByDescending { it.value }
            .mapNotNull { tracksById[it.key] }
            .take(20)

        val allTimeTopTracks = allTimeCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { e -> tracksById[e.key]?.let { it to e.value } }
            .take(20)

        val insights = MusicListeningInsights(
            totalPlays = events.size,
            countedPlays = countedPlays,
            recommendedPlays = recPlays,
            recommendedHits = recHits,
            recommendedSkips = recSkips,
            normalSkips = normalSkips,
            decayedTopTracks = decayedTopTracks,
            allTimeTopTracks = allTimeTopTracks,
        )

        // Seeds: top 15 half-life decayed songs (fallback to liked songs if brand new)
        val seeds = LinkedHashMap<String, Double>()
        decayedScores.entries.sortedByDescending { it.value }.take(15).forEach {
            if (it.key in tracksById) seeds[it.key] = it.value
        }
        if (seeds.size < 4) {
            for (likedId in likedIds) {
                if (likedId !in excludedIds && likedId in tracksById && likedId !in seeds) {
                    seeds[likedId] = 0.75
                    if (seeds.size >= 8) break
                }
            }
        }
        if (seeds.isEmpty() || tracksById.isEmpty()) {
            val starter = tracksById.values
                .filterNot { it.id in excludedIds }
                .take(20)
            return insights to starter
        }

        // Item-based session collaborative filtering cosine similarity
        val trackSessCount = HashMap<String, Int>()
        val coCounts = HashMap<String, HashMap<String, Int>>()
        for (sess in sessionBuckets.values) {
            if (sess.size < 2) continue
            for (a in sess) {
                trackSessCount[a] = (trackSessCount[a] ?: 0) + 1
                val row = coCounts.getOrPut(a) { HashMap() }
                for (b in sess) {
                    if (a != b) row[b] = (row[b] ?: 0) + 1
                }
            }
        }

        fun extractTags(t: MusicTrack): Set<String> {
            val out = LinkedHashSet<String>()
            t.genre.split(',', '/', '|', '&').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.forEach(out::add)
            t.mood.split(',', '/', '|', '&').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.forEach(out::add)
            t.language.trim().lowercase(Locale.ROOT).takeIf { it.isNotBlank() && it != "unknown" }?.let(out::add)
            t.releaseYear.trim().take(3).takeIf { it.length == 3 }?.let { out.add("${it}0s") }
            return out
        }

        val tagCache = HashMap<String, Set<String>>(tracksById.size)
        val primaryArtistCache = HashMap<String, String>(tracksById.size)
        for ((id, t) in tracksById) {
            tagCache[id] = extractTags(t)
            primaryArtistCache[id] = t.artist.split(',', '&').firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        }

        fun contentSimilarity(idA: String, idB: String): Double {
            val ta = tagCache[idA].orEmpty()
            val tb = tagCache[idB].orEmpty()
            val unionSize = (ta.size + tb.size - ta.count { it in tb }).coerceAtLeast(0)
            val jaccard = if (unionSize > 0) ta.count { it in tb }.toDouble() / unionSize else 0.0
            val sameArtist = primaryArtistCache[idA]?.isNotBlank() == true &&
                primaryArtistCache[idA] == primaryArtistCache[idB]
            return 0.7 * jaccard + (if (sameArtist) 0.3 else 0.0)
        }

        // Cold-start rule (< 20 counted plays -> rely on content similarity only)
        val coldStart = countedPlays < 20
        val wCf = if (coldStart) 0.0 else 0.55
        val wContent = if (coldStart) 1.0 else 0.45
        val recentCutoffMs = nowMs - 3L * 86_400_000L

        val nonRecentPool = tracksById.values.filter { t ->
            t.id !in seeds && t.id !in excludedIds && (lastPlayedAt[t.id] ?: 0L) < recentCutoffMs
        }
        val candidates = if (nonRecentPool.size >= 16) nonRecentPool else tracksById.values.filter {
            it.id !in seeds && it.id !in excludedIds
        }

        val heardTags = HashSet<String>()
        seeds.keys.forEach { heardTags.addAll(tagCache[it].orEmpty()) }
        val likedArtists = likedIds.mapNotNull { primaryArtistCache[it]?.takeIf { a -> a.isNotBlank() } }.toSet()

        val scored = HashMap<String, Double>(candidates.size)
        for (cand in candidates) {
            var s = 0.0
            for ((seedId, seedWeight) in seeds) {
                val coMap = coCounts[seedId]
                val co = coMap?.get(cand.id) ?: 0
                val cfSim = if (co > 0) {
                    val denom = sqrt(((trackSessCount[seedId] ?: 1) * (trackSessCount[cand.id] ?: 1)).toDouble())
                    if (denom > 0.0) co.toDouble() / denom else 0.0
                } else 0.0
                val cSim = contentSimilarity(seedId, cand.id)
                s += seedWeight * (wCf * cfSim + wContent * cSim)
            }
            val artistKey = primaryArtistCache[cand.id].orEmpty()
            if (cand.id in likedIds) s *= 1.15
            if (artistKey in likedArtists) s += 0.12
            val skipP = (skipPenaltyByTrack[cand.id] ?: 0f) + (skipPenaltyByArtist[artistKey] ?: 0f)
            if (skipP > 0f) s /= (1.0 + skipP)
            scored[cand.id] = s
        }

        val ranked = candidates.sortedByDescending { scored[it.id] ?: 0.0 }
        val targetTotal = 20
        val exploreTarget = 4 // 20% exploration
        val safeTarget = targetTotal - exploreTarget
        val artistCounts = HashMap<String, Int>()
        val result = ArrayList<MusicTrack>(targetTotal)
        val pickedIds = HashSet<String>()

        for (track in ranked) {
            if (result.size >= safeTarget) break
            val ak = primaryArtistCache[track.id].orEmpty()
            val c = artistCounts[ak] ?: 0
            if (ak.isBlank() || c < 2) {
                result.add(track)
                pickedIds.add(track.id)
                if (ak.isNotBlank()) artistCounts[ak] = c + 1
            }
        }
        // Exploration tracks: prioritize tracks carrying tags the listener hasn't heard much
        val explorePool = ranked.drop(safeTarget).filter { t ->
            t.id !in pickedIds && (tagCache[t.id].orEmpty() - heardTags).isNotEmpty()
        } + ranked.filter { it.id !in pickedIds }
        for (track in explorePool) {
            if (result.size >= targetTotal) break
            if (track.id in pickedIds) continue
            val ak = primaryArtistCache[track.id].orEmpty()
            val c = artistCounts[ak] ?: 0
            if (ak.isBlank() || c < 2) {
                result.add(track)
                pickedIds.add(track.id)
                if (ak.isNotBlank()) artistCounts[ak] = c + 1
            }
        }

        return insights to result
    }

    @Synchronized
    fun loadCfVectors(): Map<String, FloatArray> {
        val f = cfFile()
        if (!f.exists()) return emptyMap()
        return runCatching {
            DataInputStream(BufferedInputStream(f.inputStream())).use { inp ->
                val version = inp.readInt()
                if (version != 1) return@use emptyMap()
                val count = inp.readInt()
                val out = HashMap<String, FloatArray>(count)
                repeat(count) {
                    val id = inp.readUTF()
                    val byteLen = inp.readInt()
                    val bytes = ByteArray(byteLen)
                    inp.readFully(bytes)
                    out[id] = decode(bytes)
                }
                out
            }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun saveCfVectors(vectors: Map<String, FloatArray>) {
        val target = cfFile()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            DataOutputStream(BufferedOutputStream(tmp.outputStream())).use { out ->
                out.writeInt(1)
                out.writeInt(vectors.size)
                for ((id, vec) in vectors) {
                    val encoded = encode(vec)
                    out.writeUTF(id)
                    out.writeInt(encoded.size)
                    out.write(encoded)
                }
            }
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }.onFailure {
            tmp.delete()
        }
    }

    @Synchronized
    fun loadEngineState(): ByteArray? {
        val f = stateFile()
        if (!f.exists()) return null
        return runCatching { f.readBytes() }.getOrNull()
    }

    @Synchronized
    fun saveEngineState(bytes: ByteArray) {
        val target = stateFile()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            tmp.writeBytes(bytes)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }.onFailure {
            tmp.delete()
        }
    }

    private fun writeTextAtomic(target: File, text: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            tmp.writeText(text)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }.onFailure {
            tmp.delete()
        }
    }

    private fun encode(v: FloatArray): ByteArray {
        val bb = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (x in v) bb.putFloat(x)
        return bb.array()
    }

    private fun decode(b: ByteArray): FloatArray {
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(b.size / 4) { bb.getFloat() }
    }
}
