package com.ariful.euthopiar.music.autoplay

import android.content.Context
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.MusicListeningInsights
import com.ariful.euthopiar.data.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates the single-threaded Tuneflow [AutoplayEngine] and [QueueManager] inside AVOPLAY,
 * keeping catalog embeddings, persistent state snapshots, disliked/banned IDs, and
 * background [ImplicitAls] collaborative-filtering retraining synchronized.
 *
 * Call methods on [Dispatchers.Main.immediate] (the UI/controller thread).
 */
class TuneflowAutoplayHost(
    context: Context,
    private val prefs: AppPreferences?,
) {
    private val storage = TuneflowStorage(
        context = context,
        profileId = prefs?.getActiveProfileId() ?: "default",
    )
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val rawTracksById = LinkedHashMap<String, MusicTrack>()
    private val popularityHints = HashMap<String, Float>()
    private var cfVectors: Map<String, FloatArray> = emptyMap()

    var catalog: Catalog = Catalog.empty()
        private set
    var engine: AutoplayEngine = AutoplayEngine(catalog, buildConfig())
        private set
    var queue: QueueManager = QueueManager(engine)
        private set

    var isReady: Boolean = false
        private set

    private var eventsSinceSave = 0
    private var eventsSinceRetrain = 0
    private var rebuildPending = false
    private val isRebuilding = AtomicBoolean(false)
    private val isRetraining = AtomicBoolean(false)
    private var timeOfDayBiasEnabled: Boolean = prefs?.getSettingBoolean("music_time_of_day_bias", true) ?: true

    private fun buildConfig(): AutoplayConfig {
        val prefLangs = prefs?.getPreferredAudioLanguages()
            ?.map { MusicTrackMapper.normalizeLanguage(it) }
            ?.filter { it != "und" }
            ?.toSet()
            .orEmpty()
        return AutoplayConfig(
            preferredLanguages = prefLangs,
            timeOfDayBiasEnabled = timeOfDayBiasEnabled,
        )
    }

    fun setTimeOfDayBiasEnabled(enabled: Boolean) {
        timeOfDayBiasEnabled = enabled
        prefs?.setSettingBoolean("music_time_of_day_bias", enabled)
        engine.config = buildConfig()
        queue.forceRebuildAutoplay()
    }

    fun startSongRadio(track: MusicTrack): QueueItem {
        ensureTracksPresentSynchronously(listOf(track))
        val tfTrack = trackForMusicTrack(track)
        return queue.startRadioFromTrack(tfTrack)
    }

    fun computeInsightsAndMadeForYou(
        excludedIds: Set<String>,
        likedIds: Set<String>,
        onResult: (MusicListeningInsights, List<MusicTrack>) -> Unit,
    ) {
        val tracksSnapshot = HashMap(rawTracksById)
        ioScope.launch {
            val pair = storage.computeListeningStats(tracksSnapshot, excludedIds, likedIds)
            withContext(Dispatchers.Main.immediate) {
                onResult(pair.first, pair.second)
            }
        }
    }

    fun clearListeningHistory(onCleared: () -> Unit) {
        val curAutoplay = queue.autoplayEnabled
        val curRepeat = queue.repeatMode
        cfVectors = emptyMap()
        eventsSinceSave = 0
        eventsSinceRetrain = 0
        ioScope.launch {
            storage.clearHistoryAndTaste()
            val mapped = buildMappedTracks()
            val built = if (mapped.isNotEmpty()) Catalog.build(mapped, emptyMap()) else Catalog.empty()
            withContext(Dispatchers.Main.immediate) {
                catalog = built
                engine = AutoplayEngine(built, buildConfig())
                queue = QueueManager(engine).apply {
                    autoplayEnabled = curAutoplay
                    repeatMode = curRepeat
                }
                onCleared()
            }
        }
    }

    /**
     * Loads persisted catalog tracks, CF vectors, and engine state asynchronously,
     * then merges them with any tracks already queued in the current session.
     */
    fun initializeAsync(seedTracks: List<MusicTrack> = emptyList(), onReady: () -> Unit) {
        ioScope.launch {
            val savedTracks = storage.loadTracks()
            val savedCf = storage.loadCfVectors()
            val savedState = storage.loadEngineState()

            withContext(Dispatchers.Main.immediate) {
                storage.setProfile(prefs?.getActiveProfileId() ?: "default")
                cfVectors = savedCf
                for (t in savedTracks) {
                    if (!rawTracksById.containsKey(t.id) && !t.id.isBlank()) {
                        rawTracksById[t.id] = t
                    }
                }
                for (t in seedTracks) {
                    if (t.id.isNotBlank()) {
                        rawTracksById[t.id] = mergeTrackMetadata(rawTracksById[t.id], t)
                    }
                }
                if (rawTracksById.isNotEmpty()) {
                    val mapped = buildMappedTracks()
                    val nextCatalog = withContext(Dispatchers.Default) {
                        Catalog.build(mapped, cfVectors)
                    }
                    val nextEngine = AutoplayEngine(nextCatalog, buildConfig())
                    if (savedState != null) {
                        runCatching { nextEngine.loadState(ByteArrayInputStream(savedState)) }
                    }
                    nextEngine.copyRuntimeSessionFrom(engine)
                    catalog = nextCatalog
                    engine = nextEngine
                    queue.swapEngine(nextEngine, rebuildUpcomingAutoplay = false)
                }
                val savedAutoplay = prefs?.getSettingBoolean("music_autoplay_enabled", true) ?: true
                queue.autoplayEnabled = savedAutoplay
                isReady = true
                onReady()
            }
        }
    }

    /** Reloads profile-specific taste vectors, history, and bans after a profile switch. */
    fun reloadProfile(onReady: () -> Unit) {
        val nextProfile = prefs?.getActiveProfileId() ?: "default"
        storage.setProfile(nextProfile)
        rawTracksById.clear()
        popularityHints.clear()
        cfVectors = emptyMap()
        eventsSinceSave = 0
        eventsSinceRetrain = 0
        val freshCatalog = Catalog.empty()
        val freshEngine = AutoplayEngine(freshCatalog, buildConfig())
        catalog = freshCatalog
        engine = freshEngine
        queue = QueueManager(freshEngine)
        isReady = false
        initializeAsync(emptyList(), onReady)
    }

    /**
     * Merges newly fetched/discovered [MusicTrack]s into the catalog.
     * Ensures [syncNowTracks] are indexed immediately if lightweight, or rebuilds the ANN forest
     * in the background and hot-swaps the [AutoplayEngine] preserving all learning & queue state.
     */
    fun ingestTracks(
        tracks: Collection<MusicTrack>,
        popularityBoost: Float? = null,
        immediateForSmallContext: Boolean = false,
        onCatalogUpdated: () -> Unit = {},
    ) {
        if (tracks.isEmpty()) return
        var changed = false
        for (raw in tracks) {
            if (raw.id.isBlank()) continue
            val existing = rawTracksById[raw.id]
            val merged = mergeTrackMetadata(existing, raw)
            if (existing == null || existing != merged) {
                rawTracksById[raw.id] = merged
                changed = true
            }
            if (popularityBoost != null) {
                val cur = popularityHints[raw.id] ?: 0f
                if (popularityBoost > cur) {
                    popularityHints[raw.id] = popularityBoost.coerceIn(0f, 1f)
                }
            }
        }
        // Keep catalog bounded cleanly to recent/most rich 2,500 tracks
        if (rawTracksById.size > 2_500) {
            val overflow = rawTracksById.size - 2_500
            val iter = rawTracksById.entries.iterator()
            var removed = 0
            while (iter.hasNext() && removed < overflow) {
                iter.next()
                iter.remove()
                removed++
            }
        }
        if (!changed) return

        // Synchronous fast path for small active contexts (<= 30 tracks) when starting playback
        // so QueueManager.playContext + initial lookahead see the exact tracks immediately.
        if (immediateForSmallContext && rawTracksById.size <= 160) {
            val nextCatalog = Catalog.build(buildMappedTracks(), cfVectors)
            installRebuiltCatalog(nextCatalog)
            persistTracksSnapshot()
            onCatalogUpdated()
            return
        }

        scheduleCatalogRebuild(onCatalogUpdated)
    }

    /** Ensures the exact context tracks are present synchronously before starting playContext(). */
    fun ensureTracksPresentSynchronously(tracks: List<MusicTrack>, onCatalogUpdated: () -> Unit = {}) {
        if (tracks.isEmpty()) return
        var needImmediateBuild = false
        for (t in tracks) {
            if (t.id.isBlank()) continue
            val merged = mergeTrackMetadata(rawTracksById[t.id], t)
            if (rawTracksById[t.id] != merged) {
                rawTracksById[t.id] = merged
            }
            if (catalog.track(t.id) == null) {
                needImmediateBuild = true
            }
        }
        if (needImmediateBuild) {
            val nextCatalog = Catalog.build(buildMappedTracks(), cfVectors)
            installRebuiltCatalog(nextCatalog)
            persistTracksSnapshot()
            onCatalogUpdated()
        }
    }

    fun resolveMusicTrack(track: Track): MusicTrack {
        rawTracksById[track.id]?.let { return it }
        return MusicTrack(
            id = track.id,
            title = track.title,
            artist = track.artistIds.joinToString(", ") { word ->
                word.replace('-', ' ').replaceFirstChar { c -> c.uppercase() }
            }.ifBlank { "Unknown Artist" },
            durationSec = (track.durationMs / 1000L).toInt(),
            language = track.language,
            genre = track.genres.firstOrNull().orEmpty(),
            mood = track.moods.firstOrNull().orEmpty(),
            releaseYear = track.year.toString(),
        )
    }

    fun musicTracksFromQueueItems(items: List<QueueItem>): List<MusicTrack> =
        items.map { resolveMusicTrack(it.track) }

    fun trackForMusicTrack(track: MusicTrack): Track =
        catalog.track(track.id) ?: MusicTrackMapper.toTuneflowTrack(track, popularityHints[track.id])

    fun recordPlaybackEvent(event: PlaybackEvent) {
        queue.onPlaybackEvent(event)
        eventsSinceSave++
        eventsSinceRetrain++

        val bytes = if (eventsSinceSave >= 5 || event.reason == EndReason.FINISHED || event.reason == EndReason.USER_STOPPED) {
            eventsSinceSave = 0
            serializeEngineState()
        } else {
            null
        }

        ioScope.launch {
            val allEvents = storage.appendEvent(event)
            if (bytes != null) storage.saveEngineState(bytes)
            maybeRetrainAls(allEvents)
        }
    }

    fun recordExplicitFeedback(track: MusicTrack, kind: ExplicitFeedback) {
        ensureTracksPresentSynchronously(listOf(track))
        queue.onExplicitFeedback(track.id, kind)
        val bytes = serializeEngineState()
        ioScope.launch {
            storage.saveEngineState(bytes)
        }
    }

    fun saveSnapshotNow() {
        val bytes = serializeEngineState()
        val tracks = rawTracksById.values.toList()
        ioScope.launch {
            storage.saveTracks(tracks)
            storage.saveEngineState(bytes)
        }
    }

    private fun scheduleCatalogRebuild(onCatalogUpdated: () -> Unit) {
        if (!isRebuilding.compareAndSet(false, true)) {
            rebuildPending = true
            return
        }
        val mapped = buildMappedTracks()
        val vectors = cfVectors
        val tracksCopy = rawTracksById.values.toList()
        ioScope.launch {
            val built = Catalog.build(mapped, vectors)
            withContext(Dispatchers.IO) {
                storage.saveTracks(tracksCopy)
            }
            withContext(Dispatchers.Main.immediate) {
                installRebuiltCatalog(built)
                isRebuilding.set(false)
                onCatalogUpdated()
                if (rebuildPending) {
                    rebuildPending = false
                    scheduleCatalogRebuild(onCatalogUpdated)
                }
            }
        }
    }

    private fun installRebuiltCatalog(nextCatalog: Catalog) {
        val bytes = serializeEngineState()
        val nextEngine = AutoplayEngine(nextCatalog, buildConfig())
        runCatching { nextEngine.loadState(ByteArrayInputStream(bytes)) }
        nextEngine.copyRuntimeSessionFrom(engine)
        catalog = nextCatalog
        engine = nextEngine
        queue.swapEngine(nextEngine, rebuildUpcomingAutoplay = true)
    }

    private fun maybeRetrainAls(allEvents: List<StoredPlayEvent>) {
        // Trigger background ImplicitAls collaborative filtering once user has meaningful history
        if (eventsSinceRetrain < 12) return
        if (!isRetraining.compareAndSet(false, true)) return
        ioScope.launch {
            try {
                val since = System.currentTimeMillis() - 120L * 24 * 3_600_000L
                val qualifying = allEvents.filter { e ->
                    !e.excludedFromTaste &&
                    e.timestampMs >= since &&
                        (e.reason == EndReason.FINISHED.name ||
                            (e.durationMs > 0 && e.listenedMs.toFloat() / e.durationMs >= 0.5f))
                }
                if (qualifying.size < 16) return@launch

                val rowOf = HashMap<Long, Int>()
                val colOf = HashMap<String, Int>()
                val colIds = ArrayList<String>()
                val counts = HashMap<Long, Float>()
                for (e in qualifying) {
                    val r = rowOf.getOrPut(e.sessionId) { rowOf.size }
                    val c = colOf.getOrPut(e.trackId) {
                        colIds.add(e.trackId)
                        colIds.size - 1
                    }
                    val key = (r.toLong() shl 32) or c.toLong()
                    counts[key] = (counts[key] ?: 0f) + 1f
                }
                if (rowOf.size < 3 || colIds.size < 6) return@launch

                val data = counts.map { (k, v) ->
                    ImplicitAls.Interaction((k shr 32).toInt(), (k and 0xffffffffL).toInt(), v)
                }
                val factors = minOf(32, maxOf(8, colIds.size / 3))
                val result = ImplicitAls(factors = factors).fit(rowOf.size, colIds.size, data)
                val nextCf = HashMap<String, FloatArray>(colIds.size)
                for (i in colIds.indices) nextCf[colIds[i]] = result.colFactors[i]

                storage.saveCfVectors(nextCf)
                withContext(Dispatchers.Main.immediate) {
                    eventsSinceRetrain = 0
                    cfVectors = nextCf
                    scheduleCatalogRebuild {}
                }
            } finally {
                isRetraining.set(false)
            }
        }
    }

    private fun serializeEngineState(): ByteArray {
        val bos = ByteArrayOutputStream()
        engine.saveState(bos)
        return bos.toByteArray()
    }

    private fun persistTracksSnapshot() {
        val snapshot = rawTracksById.values.toList()
        ioScope.launch(Dispatchers.IO) {
            storage.saveTracks(snapshot)
        }
    }

    private fun buildMappedTracks(): List<Track> =
        rawTracksById.values.map { raw ->
            MusicTrackMapper.toTuneflowTrack(raw, popularityHints[raw.id])
        }

    private fun mergeTrackMetadata(existing: MusicTrack?, incoming: MusicTrack): MusicTrack {
        if (existing == null) return incoming
        return existing.copy(
            title = incoming.title.ifBlank { existing.title },
            artist = incoming.artist.ifBlank { existing.artist },
            album = incoming.album.ifBlank { existing.album },
            durationSec = if (incoming.durationSec > 0) incoming.durationSec else existing.durationSec,
            durationFormatted = if (incoming.durationFormatted.isNotBlank() && incoming.durationFormatted != "0:00") {
                incoming.durationFormatted
            } else {
                existing.durationFormatted
            },
            coverUrl = incoming.coverUrl.ifBlank { existing.coverUrl },
            audioUrl = incoming.audioUrl.ifBlank { existing.audioUrl },
            releaseYear = incoming.releaseYear.ifBlank { existing.releaseYear },
            language = if (incoming.language.isNotBlank() && !incoming.language.equals("English", true)) {
                incoming.language
            } else {
                existing.language.ifBlank { incoming.language }
            },
            genre = incoming.genre.ifBlank { existing.genre },
            mood = incoming.mood.ifBlank { existing.mood },
            albumId = incoming.albumId.ifBlank { existing.albumId },
            artistId = incoming.artistId.ifBlank { existing.artistId },
            trackNumber = if (incoming.trackNumber > 0) incoming.trackNumber else existing.trackNumber,
            discNumber = if (incoming.discNumber > 1) incoming.discNumber else existing.discNumber,
            explicit = incoming.explicit || existing.explicit,
        )
    }

    fun release() {
        runCatching {
            val bytes = serializeEngineState()
            val snapshot = rawTracksById.values.toList()
            storage.saveTracks(snapshot)
            storage.saveEngineState(bytes)
        }
        ioScope.cancel()
    }
}
