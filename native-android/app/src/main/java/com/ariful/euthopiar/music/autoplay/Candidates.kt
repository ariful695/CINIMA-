package com.ariful.euthopiar.music.autoplay

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Thompson-sampling bandit over candidate sources.
 */
class SourceBandit(private val rnd: java.util.Random) {
    private val alpha = HashMap<CandidateSource, Double>()
    private val beta = HashMap<CandidateSource, Double>()

    init {
        for (s in CandidateSource.values()) {
            alpha[s] = 2.0
            beta[s] = 2.0
        }
    }

    fun sample(): Map<CandidateSource, Double> {
        val out = HashMap<CandidateSource, Double>()
        for (s in CandidateSource.values()) out[s] = sampleBeta(alpha.getValue(s), beta.getValue(s))
        return out
    }

    fun mean(s: CandidateSource): Double = alpha.getValue(s) / (alpha.getValue(s) + beta.getValue(s))

    fun reward(source: CandidateSource, success: Boolean) {
        if (success) alpha[source] = alpha.getValue(source) + 1.0
        else beta[source] = beta.getValue(source) + 1.0
        // Forget slowly so the belief can follow a changing mood.
        if (alpha.getValue(source) + beta.getValue(source) > 80.0) {
            alpha[source] = max(1.0, alpha.getValue(source) * 0.9)
            beta[source] = max(1.0, beta.getValue(source) * 0.9)
        }
    }

    private fun sampleBeta(a: Double, b: Double): Double {
        val x = sampleGamma(a)
        val y = sampleGamma(b)
        return x / (x + y)
    }

    /** Marsaglia-Tsang gamma sampler. */
    private fun sampleGamma(shape: Double): Double {
        if (shape < 1.0) {
            val u = rnd.nextDouble().coerceAtLeast(1e-12)
            return sampleGamma(shape + 1.0) * u.pow(1.0 / shape)
        }
        val d = shape - 1.0 / 3.0
        val c = 1.0 / sqrt(9.0 * d)
        while (true) {
            val x = rnd.nextGaussian()
            val t = 1.0 + c * x
            if (t <= 0.0) continue
            val v = t * t * t
            val u = rnd.nextDouble().coerceAtLeast(1e-12)
            if (ln(u) < 0.5 * x * x + d - d * v + d * ln(v)) return d * v
        }
    }

    fun writeTo(out: DataOutputStream) {
        val all = CandidateSource.values()
        out.writeInt(all.size)
        for (s in all) {
            out.writeUTF(s.name)
            out.writeDouble(alpha.getValue(s))
            out.writeDouble(beta.getValue(s))
        }
    }

    fun readFrom(inp: DataInputStream) {
        val n = inp.readInt()
        repeat(n) {
            val name = inp.readUTF()
            val a = inp.readDouble()
            val b = inp.readDouble()
            val s = CandidateSource.values().firstOrNull { it.name == name }
            if (s != null) {
                alpha[s] = a
                beta[s] = b
            }
        }
    }
}

class Candidate(val track: Track, val sources: LinkedHashSet<CandidateSource>) {
    val primary: CandidateSource get() = sources.first()
}

/**
 * Stage one of the pipeline: gather a few hundred plausible next songs from six sources.
 */
class CandidateGenerator(
    private val catalog: Catalog,
    private val bandit: SourceBandit,
    private val config: () -> AutoplayConfig,
    private val rnd: java.util.Random,
) {
    private val prior = mapOf(
        CandidateSource.SEED_NEIGHBORS to 0.30,
        CandidateSource.TRACK_NEIGHBORS to 0.20,
        CandidateSource.RELATED_ARTISTS to 0.12,
        CandidateSource.ATTRIBUTE_MATCH to 0.13,
        CandidateSource.FAVORITES to 0.10,
        CandidateSource.EXPLORE to 0.15,
    )

    fun generate(ctx: RankContext, exclude: Set<String>, banned: Set<String>, poolSize: Int): List<Candidate> {
        val cfg = config()
        val blocked = HashSet<String>(exclude.size + banned.size)
        blocked.addAll(exclude)
        blocked.addAll(banned)
        val out = LinkedHashMap<String, Candidate>()

        fun eligible(id: String): Track? {
            if (id in blocked) return null
            val t = catalog.track(id) ?: return null
            if (!cfg.allowExplicit && t.explicit) return null
            if (t.durationMs < cfg.minDurationMs || t.durationMs > cfg.maxDurationMs) return null
            if (cfg.strictLanguages && cfg.preferredLanguages.isNotEmpty() && t.language !in cfg.preferredLanguages) return null

            // Hard continuity guard: do not let the taste model jump to an unrelated
            // genre. Same album and same artist remain valid higher-priority exceptions.
            val anchor = ctx.anchor
            val sameAlbum = !anchor.albumId.isNullOrBlank() && t.albumId == anchor.albumId
            val sameArtist = t.artistIds.any { it in anchor.artistIds }
            val sameGenre = anchor.genres.isNotEmpty() && t.genres.any { it in anchor.genres }
            val sameMood = anchor.moods.isEmpty() || t.moods.isEmpty() || t.moods.any { it in anchor.moods }
            val sameGenreAndMood = sameGenre && sameMood
            val contentSimilarity = catalog.similarity(anchor.id, t.id)
            val semanticallyRelated = contentSimilarity >= 0.58f
            if (!sameAlbum && !sameArtist && !sameGenreAndMood && !semanticallyRelated) return null
            return t
        }

        fun take(source: CandidateSource, ids: List<String>, quota: Int) {
            var added = 0
            for (id in ids) {
                if (added >= quota) break
                val t = eligible(id) ?: continue
                val existing = out[id]
                if (existing != null) {
                    existing.sources.add(source)
                    continue
                }
                out[id] = Candidate(t, linkedSetOf(source))
                added++
            }
        }

        val quotas = allocate(poolSize)

        // Continuity-first candidates: keep an album together, then continue with the
        // current artist before broad similarity sources are considered.
        val anchorAlbumId = ctx.anchor.albumId
        if (!anchorAlbumId.isNullOrBlank()) {
            val albumTracks = catalog.allTracks()
                .asSequence()
                .filter { it.albumId == anchorAlbumId }
                .sortedByDescending { it.popularity }
                .map { it.id }
                .toList()
            take(CandidateSource.TRACK_NEIGHBORS, albumTracks, minOf(16, poolSize))
        }
        val sameArtistTracks = ctx.anchor.artistIds
            .flatMap { catalog.tracksOfArtist(it) }
            .distinct()
        take(CandidateSource.TRACK_NEIGHBORS, sameArtistTracks, minOf(12, poolSize))

        // 1. Songs closest to the blended seed vector.
        take(
            CandidateSource.SEED_NEIGHBORS,
            catalog.nearest(ctx.seedFused, quotas.getValue(CandidateSource.SEED_NEIGHBORS) * 3, blocked).map { it.first },
            quotas.getValue(CandidateSource.SEED_NEIGHBORS),
        )

        // 2. Songs closest to each of the strongest individual seeds, interleaved.
        val topSeeds = ctx.seeds.sortedByDescending { it.weight }.take(3)
        val perSeed = quotas.getValue(CandidateSource.TRACK_NEIGHBORS)
        val lists = topSeeds.mapNotNull { s ->
            catalog.fused(s.track.id)?.let { v -> catalog.nearest(v, perSeed, blocked).map { it.first } }
        }
        val interleaved = ArrayList<String>()
        var pos = 0
        while (lists.any { pos < it.size }) {
            for (l in lists) if (pos < l.size) interleaved.add(l[pos])
            pos++
        }
        take(CandidateSource.TRACK_NEIGHBORS, interleaved, perSeed)

        // 3. Other songs by the seed artists and by artists that sound like them.
        val artistIds = ArrayList<String>()
        for (a in ctx.seedArtists.take(3)) {
            artistIds.add(a)
            artistIds.addAll(catalog.artistNeighbors(a, 3))
        }
        val artistTracks = ArrayList<String>()
        for (a in artistIds.distinct()) artistTracks.addAll(catalog.tracksOfArtist(a).take(4))
        artistTracks.shuffle(rnd)
        take(CandidateSource.RELATED_ARTISTS, artistTracks, quotas.getValue(CandidateSource.RELATED_ARTISTS))

        // 4. Same genre and language as the seeds, popular first, lightly shuffled.
        val topGenres = ctx.seedGenres.entries.sortedByDescending { it.value }.take(6).map { it.key }
        val topLangs = ctx.seedLanguages.entries.sortedByDescending { it.value }.take(2).map { it.key }.toSet()
        val attr = catalog.topByGenres(topGenres, max(quotas.getValue(CandidateSource.ATTRIBUTE_MATCH) * 12, 120))
            .filter { id -> topLangs.isEmpty() || catalog.track(id)?.language in topLangs }
            .toMutableList()
        attr.shuffle(rnd)
        take(CandidateSource.ATTRIBUTE_MATCH, attr, quotas.getValue(CandidateSource.ATTRIBUTE_MATCH))

        // 5. Songs the listener already loves that fit this moment and have rested a while.
        val restMs = 6L * 3_600_000L
        val favs = ctx.playCounts.entries
            .asSequence()
            .filter { it.value >= 2 }
            .filter { (ctx.lastPlayedMs[it.key] ?: 0L) < ctx.nowMs - restMs }
            .mapNotNull { e ->
                val v = catalog.fused(e.key) ?: return@mapNotNull null
                val sim = max(0f, Vec.cosine(ctx.seedFused, v))
                val fam = ln(1f + e.value) / ln(1f + max(ctx.maxPlayCount, 1))
                e.key to (0.5f * fam + 0.5f * sim)
            }
            .sortedByDescending { it.second }
            .take(60)
            .map { it.first }
            .toList()
        take(CandidateSource.FAVORITES, favs, quotas.getValue(CandidateSource.FAVORITES))

        // 6. Songs near the listener's taste that they have never played.
        val blend = ctx.seedFused.copyOf()
        Vec.axpy(0.5f, ctx.tasteVec, blend)
        val exploreQuota = quotas.getValue(CandidateSource.EXPLORE)
        val fresh = catalog.nearest(Vec.normalized(blend), exploreQuota * 6, blocked)
            .filter { (ctx.playCounts[it.first] ?: 0) == 0 }
            .filter { catalog.similarity(ctx.anchor.id, it.first) < 0.92f }
            .map { it.first }
            .toMutableList()
        fresh.shuffle(rnd)
        take(CandidateSource.EXPLORE, fresh, exploreQuota)

        // Last local discovery tier: scan the indexed catalogue by semantic similarity.
        // This fills sparse radio pools without introducing completely unrelated genres.
        if (out.size < poolSize) {
            val semantic = catalog.allTracks()
                .asSequence()
                .filterNot { it.id in blocked }
                .sortedByDescending { catalog.similarity(ctx.anchor.id, it.id) }
                .map { it.id }
                .toList()
            take(CandidateSource.SEED_NEIGHBORS, semantic, poolSize - out.size)
        }

        // Cold-start safety net remains subject to the same relevance guard.
        if (out.size < 12) {
            take(CandidateSource.ATTRIBUTE_MATCH, catalog.mostPopular(120).map { it.id }, 60)
        }
        return out.values.toList()
    }

    /** Splits the pool between sources: fixed prior times a Thompson-sampled factor. */
    private fun allocate(poolSize: Int): Map<CandidateSource, Int> {
        val theta = bandit.sample()
        val raw = HashMap<CandidateSource, Double>()
        var total = 0.0
        for ((s, p) in prior) {
            val w = p * (0.4 + theta.getValue(s))
            raw[s] = w
            total += w
        }
        val out = HashMap<CandidateSource, Int>()
        for ((s, w) in raw) out[s] = max(4, Math.round(poolSize * w / total).toInt())
        return out
    }
}
