package com.ariful.euthopiar.music.autoplay

import android.content.Context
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

data class StoredPlayEvent(
    val trackId: String,
    val sessionId: Long,
    val listenedMs: Long,
    val durationMs: Long,
    val reason: String,
    val timestampMs: Long,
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
                    add(
                        MusicTrack(
                            id = id,
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            album = o.optString("album"),
                            durationSec = o.optInt("durationSec"),
                            durationFormatted = o.optString("durationFormatted", "0:00"),
                            coverUrl = o.optString("coverUrl"),
                            audioUrl = o.optString("audioUrl"),
                            releaseYear = o.optString("releaseYear"),
                            language = o.optString("language", "English"),
                            genre = o.optString("genre"),
                            mood = o.optString("mood"),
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
            })
        }
        writeTextAtomic(eventsFile(), arr.toString())
        return trimmed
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
