package com.ariful.euthopiar.music.autoplay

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

        for (slot in 0 until count) {
            if (remaining.isEmpty()) break
            val prev = trail.lastOrNull()
            val explore = cfg.exploreEvery > 0 &&
                slot % cfg.exploreEvery == cfg.exploreEvery - 1 &&
                rnd.nextFloat() < cfg.exploreProbability
            val scored = remaining
                .map { it to adjusted(it, prev, trail, explore, cfg) }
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
        cfg: AutoplayConfig,
    ): Float {
        val t = sc.candidate.track
        var s = sc.keepProbability

        if (prev != null) {
            s += cfg.transitionWeight * max(0f, catalog.similarity(prev.id, t.id))
            val dE = abs(t.energy - prev.energy)
            if (dE > cfg.maxEnergyJump) s -= (dE - cfg.maxEnergyJump) * 1.5f
            val dT = tempoGap(prev.tempoBpm, t.tempoBpm)
            if (dT > cfg.maxTempoJumpBpm) s -= (dT - cfg.maxTempoJumpBpm) / 100f
        }

        var maxSim = 0f
        for (x in trail.takeLast(4)) maxSim = max(maxSim, catalog.similarity(x.id, t.id))
        s -= cfg.diversityLambda * maxSim * maxSim

        val recentArtists = HashSet<String>()
        for (x in trail.takeLast(cfg.artistGap)) recentArtists.addAll(x.artistIds)
        if (t.artistIds.any { it in recentArtists }) s -= 1.5f

        val albumId = t.albumId
        if (albumId != null) {
            for (x in trail.takeLast(cfg.albumGap)) {
                if (x.albumId == albumId) {
                    s -= 0.6f
                    break
                }
            }
        }

        if (explore && CandidateSource.EXPLORE in sc.candidate.sources) s += 0.25f
        return s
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
