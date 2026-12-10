package com.ariful.euthopiar.music.autoplay

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.exp
import kotlin.math.max

private class HistoryEntry(
    val trackId: String,
    val timestampMs: Long,
    val reward: Float,
    val autoplay: Boolean,
)

private class Served(val features: FloatArray, val source: CandidateSource)

/**
 * The autoplay brain. It decides what comes next and learns online from finishes, skips,
 * explicit likes/dislikes, and errors.
 *
 * Not thread-safe. Call it from one thread or guard it with a lock.
 */
class AutoplayEngine(
    private val catalog: Catalog,
    initialConfig: AutoplayConfig = AutoplayConfig(),
    private val clock: Clock = Clock { System.currentTimeMillis() },
    seed: Long = System.nanoTime(),
) {
    var config: AutoplayConfig = initialConfig

    private val rnd = java.util.Random(seed)
    private val dim = catalog.fusedDim
    private val session = TasteProfile(dim, 0.88f)
    private val longTerm = TasteProfile(dim, 0.997f)
    private val model = KeepModel(F.PRIOR)
    private val bandit = SourceBandit(rnd)
    private val ranker = Ranker(catalog, model)
    private val generator = CandidateGenerator(catalog, bandit, { config }, rnd)
    private val reranker = Reranker(catalog, { config }, rnd)

    private val history = ArrayList<HistoryEntry>()
    private val playCounts = HashMap<String, Int>()
    private val lastPlayed = HashMap<String, Long>()
    private val banned = HashSet<String>()
    private val served = HashMap<String, Served>()

    private var anchor: List<String> = emptyList()
    private var radioSeedOnlyId: String? = null
    private var autoplayPlayed = 0
    private var refresh = false

    // ---------------------------------------------------------------- public API

    /** Call when the listener's own selection ends and autoplay takes over. */
    fun startAutoplay(anchorTrackIds: List<String>) {
        radioSeedOnlyId = null
        anchor = anchorTrackIds.filter { catalog.track(it) != null }.takeLast(5)
        autoplayPlayed = 0
    }

    /** Dedicated Song Radio anchored strictly on one chosen song. */
    fun startSongRadio(trackId: String) {
        radioSeedOnlyId = trackId.takeIf { catalog.track(it) != null }
        anchor = listOfNotNull(radioSeedOnlyId)
        autoplayPlayed = 0
        served.clear()
    }

    fun clearRadioSeed() {
        radioSeedOnlyId = null
    }

    /** True once after feedback strong enough that songs already lined up should be rebuilt. */
    fun consumeRefresh(): Boolean {
        val r = refresh
        refresh = false
        return r
    }

    fun isBanned(trackId: String): Boolean = trackId in banned
    fun unban(trackId: String) { banned.remove(trackId) }
    fun bannedIds(): Set<String> = banned.toSet()

    /** Preserve active session state across a catalog hot-reload. */
    internal fun copyRuntimeSessionFrom(prev: AutoplayEngine) {
        anchor = prev.anchor.filter { catalog.track(it) != null }
        radioSeedOnlyId = prev.radioSeedOnlyId?.takeIf { catalog.track(it) != null }
        autoplayPlayed = prev.autoplayPlayed
        refresh = prev.refresh
        served.clear()
        served.putAll(prev.served)
    }

    /**
     * Picks the next [count] songs. [exclude] holds ids already queued or playing, so a
     * song is never suggested twice at once.
     */
    fun nextBatch(count: Int = config.queueSize, exclude: Set<String> = emptySet()): List<AutoplayPick> {
        if (catalog.size == 0) return emptyList()
        val now = clock.nowMs()
        val seeds = buildSeeds()
        if (seeds.isEmpty()) return emptyList()
        val ctx = buildContext(seeds, now)

        val avoid = HashSet<String>(exclude)
        for (h in history.takeLast(config.noRepeatWindow)) avoid.add(h.trackId)
        avoid.addAll(anchor)

        var cands = generator.generate(ctx, avoid, banned, config.poolSize)
        if (cands.size < count) {
            // The library is small or heavily played: allow older songs back in.
            val relaxed = HashSet<String>(exclude)
            relaxed.addAll(anchor)
            for (h in history.takeLast(10)) relaxed.add(h.trackId)
            cands = generator.generate(ctx, relaxed, banned, config.poolSize)
        }
        if (cands.isEmpty() && exclude.size > 0) {
            // Ultra-small catalog fallback: only block currently playing & explicitly banned songs.
            val minimal = HashSet<String>(banned)
            cands = generator.generate(ctx, exclude, minimal, config.poolSize)
        }
        if (cands.isEmpty()) return emptyList()

        val ranked = ranker.rank(cands, ctx)
        val recentTracks = history.takeLast(6).mapNotNull { catalog.track(it.trackId) }
        val chosen = reranker.select(ranked, count, recentTracks)

        val picks = ArrayList<AutoplayPick>(chosen.size)
        for (sc in chosen) {
            served[sc.candidate.track.id] = Served(sc.features, sc.candidate.primary)
            picks.add(AutoplayPick(sc.candidate.track, sc.keepProbability, sc.candidate.primary, sc.reasons))
        }
        return picks
    }

    /** Report how a song ended. This is the learning step. */
    fun record(e: PlaybackEvent) {
        val track = catalog.track(e.trackId) ?: return
        if (e.excludedFromTaste) {
            served.remove(e.trackId)
            history.add(HistoryEntry(e.trackId, e.timestampMs, -0.5f, false))
            if (history.size > 400) history.subList(0, history.size - 400).clear()
            return
        }
        val fb = FeedbackScorer.score(e)
        val fused = catalog.fused(e.trackId)
        if (fused != null) {
            session.update(track, fused, fb.reward)
            longTerm.update(track, fused, fb.reward * 0.8f)
        }

        val frac = if (e.durationMs > 0) e.listenedMs.toFloat() / e.durationMs else 0f
        val counted = e.reason == EndReason.FINISHED || e.listenedMs >= 30_000L || frac >= 0.5f
        if (counted) {
            playCounts[e.trackId] = (playCounts[e.trackId] ?: 0) + 1
            lastPlayed[e.trackId] = e.timestampMs
        }

        val wasAutoplay = e.wasAutoplay || served.containsKey(e.trackId)
        history.add(HistoryEntry(e.trackId, e.timestampMs, fb.reward, wasAutoplay))
        if (history.size > 400) history.subList(0, history.size - 400).clear()
        if (wasAutoplay) autoplayPlayed++

        val s = served.remove(e.trackId)
        val label = fb.keepLabel
        if (s != null && label != null) {
            model.update(s.features, label)
            bandit.reward(s.source, label)
        }
        if (fb.reward <= -1f) refresh = true
    }

    fun feedback(trackId: String, kind: ExplicitFeedback) {
        val t = catalog.track(trackId) ?: return
        val v = catalog.fused(trackId) ?: return
        when (kind) {
            ExplicitFeedback.LIKE -> {
                session.update(t, v, 1.5f)
                longTerm.update(t, v, 1.5f)
            }
            ExplicitFeedback.UNLIKE -> {
                session.update(t, v, -0.5f)
                longTerm.update(t, v, -0.5f)
            }
            ExplicitFeedback.DISLIKE -> {
                banned.add(trackId)
                session.update(t, v, -2f)
                longTerm.update(t, v, -2f)
                refresh = true
            }
        }
    }

    /** Current belief about each candidate source. */
    fun sourceReliability(): Map<CandidateSource, Double> =
        CandidateSource.values().associateWith { bandit.mean(it) }

    fun keepModelObservations(): Int = model.observations

    // ---------------------------------------------------------------- seeds and context

    private fun buildSeeds(): List<WeightedTrack> {
        val soloId = radioSeedOnlyId
        if (soloId != null) {
            val soloTrack = catalog.track(soloId)
            if (soloTrack != null) {
                return listOf(WeightedTrack(soloTrack, 2.0f))
            }
        }
        val weights = LinkedHashMap<String, Float>()

        var i = 0
        for (h in history.asReversed()) {
            if (i >= config.seedHistory) break
            val gain = when {
                h.reward >= 0.3f -> 1f
                h.reward > -0.3f -> 0.35f
                else -> 0f
            }
            val w = exp(-0.28f * i) * gain
            if (w > 0f) weights[h.trackId] = max(weights[h.trackId] ?: 0f, w)
            i++
        }

        // The anchor keeps the station near what the listener originally chose.
        val anchorWeight = max(0.15f, 0.6f * Math.pow(0.93, autoplayPlayed.toDouble()).toFloat())
        anchor.forEachIndexed { idx, id ->
            val w = anchorWeight * exp(-0.15f * (anchor.size - 1 - idx))
            weights[id] = max(weights[id] ?: 0f, w)
        }

        val out = ArrayList<WeightedTrack>()
        for ((id, w) in weights) {
            val t = catalog.track(id) ?: continue
            out.add(WeightedTrack(t, w))
        }
        if (out.isEmpty()) {
            // Very first run, nothing played yet: start from what is popular.
            for ((k, t) in catalog.mostPopular(8).withIndex()) out.add(WeightedTrack(t, exp(-0.2f * k)))
        }
        return out
    }

    private fun buildContext(seeds: List<WeightedTrack>, now: Long): RankContext {
        var total = 0f
        for (s in seeds) total += s.weight
        total = max(total, 1e-6f)

        val fusedAcc = FloatArray(dim)
        val contentAcc = FloatArray(ContentEmbedder.DIMS)
        var cfAcc: FloatArray? = null
        val genres = HashMap<String, Float>()
        val langs = HashMap<String, Float>()
        val moods = HashMap<String, Float>()
        val artists = LinkedHashSet<String>()
        var tempo = 0f
        var energy = 0f
        var valence = 0f
        var year = 0f

        for (s in seeds.sortedByDescending { it.weight }) {
            val t = s.track
            val nw = s.weight / total
            catalog.fused(t.id)?.let { Vec.axpy(nw, it, fusedAcc) }
            catalog.content(t.id)?.let { Vec.axpy(nw, it, contentAcc) }
            catalog.cf(t.id)?.let { v ->
                val acc = cfAcc ?: FloatArray(v.size).also { cfAcc = it }
                Vec.axpy(nw, v, acc)
            }
            if (t.genres.isNotEmpty()) for (g in t.genres) genres[g] = (genres[g] ?: 0f) + nw / t.genres.size
            langs[t.language] = (langs[t.language] ?: 0f) + nw
            if (t.moods.isNotEmpty()) for (m in t.moods) moods[m] = (moods[m] ?: 0f) + nw / t.moods.size
            artists.addAll(t.artistIds)
            tempo += nw * t.tempoBpm
            energy += nw * t.energy
            valence += nw * t.valence
            year += nw * t.year
        }

        val seedFused = Vec.normalized(fusedAcc)
        val finalCf = cfAcc
        val seedCf = if (finalCf != null && !Vec.isZero(finalCf)) Vec.normalized(finalCf) else null
        val anchorTrack = seeds.maxByOrNull { it.weight }!!.track

        val blend = FloatArray(dim)
        Vec.axpy(0.7f, session.positiveVector(), blend)
        Vec.axpy(0.3f, longTerm.positiveVector(), blend)
        val taste = if (Vec.isZero(blend)) seedFused else Vec.normalized(blend)

        val negBlend = FloatArray(dim)
        Vec.axpy(1.0f, session.negativeVector(), negBlend)
        Vec.axpy(0.5f, longTerm.negativeVector(), negBlend)
        val negVec = Vec.normalized(negBlend)

        val target = if (session.momentumCount > 0) 0.5f * energy + 0.5f * session.emaEnergy else energy

        val recentArtists = ArrayList<String>()
        for (h in history.asReversed()) {
            val t = catalog.track(h.trackId) ?: continue
            for (a in t.artistIds) if (a !in recentArtists) recentArtists.add(a)
            if (recentArtists.size >= 30) break
        }

        return RankContext(
            nowMs = now,
            seeds = seeds,
            anchor = anchorTrack,
            seedFused = seedFused,
            seedCf = seedCf,
            seedContent = Vec.normalized(contentAcc),
            seedGenres = genres,
            seedLanguages = langs,
            seedMoods = moods,
            seedArtists = artists,
            seedTempo = tempo,
            seedValence = valence,
            seedYear = year,
            targetEnergy = target,
            tasteVec = taste,
            negVec = negVec,
            session = session,
            longTerm = longTerm,
            playCounts = playCounts,
            maxPlayCount = playCounts.values.maxOrNull() ?: 1,
            lastPlayedMs = lastPlayed,
            recentArtists = recentArtists,
            preferredLanguages = config.preferredLanguages,
        )
    }

    // ---------------------------------------------------------------- persistence

    fun saveState(out: OutputStream) {
        val d = DataOutputStream(out)
        d.writeInt(STATE_VERSION)
        session.writeTo(d)
        longTerm.writeTo(d)
        model.writeTo(d)
        bandit.writeTo(d)
        d.writeInt(playCounts.size)
        for ((k, v) in playCounts) {
            d.writeUTF(k)
            d.writeInt(v)
        }
        d.writeInt(lastPlayed.size)
        for ((k, v) in lastPlayed) {
            d.writeUTF(k)
            d.writeLong(v)
        }
        d.writeInt(banned.size)
        for (b in banned) d.writeUTF(b)
        val recent = history.takeLast(200)
        d.writeInt(recent.size)
        for (h in recent) {
            d.writeUTF(h.trackId)
            d.writeLong(h.timestampMs)
            d.writeFloat(h.reward)
            d.writeBoolean(h.autoplay)
        }
        d.flush()
    }

    /** Returns false, leaving the engine untouched, when the data is from an unknown version. */
    fun loadState(inp: InputStream): Boolean {
        val d = DataInputStream(inp)
        if (d.readInt() != STATE_VERSION) return false
        session.readFrom(d)
        longTerm.readFrom(d)
        model.readFrom(d)
        bandit.readFrom(d)
        playCounts.clear()
        repeat(d.readInt()) { playCounts[d.readUTF()] = d.readInt() }
        lastPlayed.clear()
        repeat(d.readInt()) { lastPlayed[d.readUTF()] = d.readLong() }
        banned.clear()
        repeat(d.readInt()) { banned.add(d.readUTF()) }
        history.clear()
        repeat(d.readInt()) {
            history.add(HistoryEntry(d.readUTF(), d.readLong(), d.readFloat(), d.readBoolean()))
        }
        return true
    }

    private companion object {
        const val STATE_VERSION = 1
    }
}
