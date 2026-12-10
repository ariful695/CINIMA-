package com.ariful.euthopiar.music.autoplay

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Stage three: turn a ranked pool into an ordered run of songs that sounds good in sequence
 * (MMR diversity, artist/album gap rules, energy/tempo jump limits, explore slots, softmax sample).
 */
class Reranker(
    private val catalog: Catalog,
    private val config: () -> AutoplayConfig,
    private val rnd: java.util.Random,
) {
    fun select(ranked: List<ScoredCandidate>, count: Int, recent: List<Track>): List<ScoredCandidate> {
        val cfg = config()
        val remaining = ranked.take(cfg.rerankPool).toMutableList()
        val chosen = ArrayList<ScoredCandidate>()
        val trail = ArrayList<Track>(recent.takeLast(6))
        val hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

        for (slot in 0 until count) {
            if (remaining.isEmpty()) break
            val prev = trail.lastOrNull()
            val explore = cfg.exploreEvery > 0 &&
                slot % cfg.exploreEvery == cfg.exploreEvery - 1 &&
                rnd.nextFloat() < cfg.exploreProbability
            val scored = remaining
                .map { it to adjusted(it, prev, trail, explore, hourOfDay, cfg) }
                .sortedByDescending { it.second }
                .take(max(1, cfg.samplePool))
            val pick = sample(scored, cfg.temperature)
            chosen.add(pick)
            trail.add(pick.candidate.track)
            remaining.remove(pick)
        }
        return chosen
    }

    private fun adjusted(
        sc: ScoredCandidate,
        prev: Track?,
        trail: List<Track>,
        explore: Boolean,
        hourOfDay: Int,
        cfg: AutoplayConfig,
    ): Float {
        val t = sc.candidate.track
        var s = sc.keepProbability

        if (prev != null) {
            s += cfg.transitionWeight * max(0f, catalog.similarity(prev.id, t.id))
            val sameAlbum = !prev.albumId.isNullOrBlank() && t.albumId == prev.albumId
            val sameArtist = t.artistIds.any { it in prev.artistIds }
            val sameGenre = prev.genres.isNotEmpty() && t.genres.any { it in prev.genres }
            val sameMood = prev.moods.isNotEmpty() && t.moods.any { it in prev.moods }

            // Do not let diversity penalties push a different artist/genre ahead of
            // the natural album -> artist -> genre/mood continuation order.
            s += when {
                sameAlbum -> 1.15f
                sameArtist -> 0.75f
                sameGenre && sameMood -> 0.35f
                sameGenre -> 0.18f
                prev.genres.isNotEmpty() && t.genres.isNotEmpty() -> -0.65f
                else -> 0f
            }

            val dE = abs(t.energy - prev.energy)
            if (dE > cfg.maxEnergyJump) s -= (dE - cfg.maxEnergyJump) * 1.5f
            val dT = tempoGap(prev.tempoBpm, t.tempoBpm)
            if (dT > cfg.maxTempoJumpBpm) s -= (dT - cfg.maxTempoJumpBpm) / 100f
        }

        var maxSim = 0f
        for (x in trail.takeLast(4)) maxSim = max(maxSim, catalog.similarity(x.id, t.id))
        s -= cfg.diversityLambda * maxSim * maxSim

        val previousArtists = prev?.artistIds.orEmpty().toSet()
        val sameAsPreviousArtist = t.artistIds.any { it in previousArtists }
        val recentArtists = HashSet<String>()
        for (x in trail.dropLast(1).takeLast(cfg.artistGap)) recentArtists.addAll(x.artistIds)
        if (!sameAsPreviousArtist && t.artistIds.any { it in recentArtists }) s -= 0.35f

        val albumId = t.albumId
        if (albumId != null && prev?.albumId != albumId) {
            val recentlyUsedAlbum = trail.dropLast(1).takeLast(cfg.albumGap).any { it.albumId == albumId }
            if (recentlyUsedAlbum) s -= 0.15f
        }

        if (cfg.timeOfDayBiasEnabled) {
            s += timeOfDayBias(t, hourOfDay)
        }

        if (explore && CandidateSource.EXPLORE in sc.candidate.sources) s += 0.25f
        return s
    }

    private fun timeOfDayBias(t: Track, hour: Int): Float = when (hour) {
        in 22..23, in 0..5 -> {
            val calmMood = t.moods.any { it in setOf("chill", "melancholy", "romantic", "focus", "devotional") }
            val gentleGenre = t.genres.any { it in setOf("lofi", "sufi", "jazz", "indie", "classical", "folk") }
            when {
                t.energy <= 0.52f || calmMood || gentleGenre -> 0.14f
                t.energy >= 0.80f -> -0.14f
                else -> 0f
            }
        }
        in 6..11 -> {
            val freshMood = t.moods.any { it in setOf("happy", "energetic", "chill", "focus") }
            if (t.valence >= 0.52f || freshMood) 0.10f else 0f
        }
        in 18..21 -> {
            val eveningMood = t.moods.any { it in setOf("romantic", "party", "happy") }
            if (t.valence >= 0.48f || eveningMood) 0.08f else 0f
        }
        else -> {
            if (t.energy in 0.45f..0.85f) 0.05f else 0f
        }
    }

    /** Smallest bpm difference allowing for half-time and double-time matches. */
    private fun tempoGap(a: Float, b: Float): Float =
        min(abs(a - b), min(abs(a * 2f - b), abs(a / 2f - b)))

    private fun sample(top: List<Pair<ScoredCandidate, Float>>, temperature: Float): ScoredCandidate {
        if (top.size == 1) return top[0].first
        val best = top[0].second
        val t = max(temperature, 1e-3f)
        val weights = DoubleArray(top.size) { exp(((top[it].second - best) / t).toDouble()) }
        var total = 0.0
        for (w in weights) total += w
        var r = rnd.nextDouble() * total
        for (i in weights.indices) {
            r -= weights[i]
            if (r <= 0.0) return top[i].first
        }
        return top[0].first
    }
}
