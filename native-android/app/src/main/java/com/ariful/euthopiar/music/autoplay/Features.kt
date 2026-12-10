package com.ariful.euthopiar.music.autoplay

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/** Positions in the feature vector, and the starting weights for the keep model. */
object F {
    const val BIAS = 0
    const val CF_SIM = 1
    const val CONTENT_SIM = 2
    const val TASTE = 3
    const val GENRE_OVERLAP = 4
    const val LANGUAGE_MATCH = 5
    const val LANGUAGE_AFFINITY = 6
    const val MOOD_OVERLAP = 7
    const val TEMPO_COMPAT = 8
    const val ENERGY_FLOW = 9
    const val VALENCE_CLOSE = 10
    const val KEY_COMPAT = 11
    const val POPULARITY = 12
    const val FAMILIARITY = 13
    const val NOVELTY = 14
    const val ARTIST_RECENT = 15
    const val YEAR_CLOSE = 16
    const val GENRE_AFFINITY = 17
    const val ARTIST_AFFINITY = 18
    const val NEGATIVE_SIM = 19
    const val RECENTLY_PLAYED = 20
    const val COUNT = 21

    /**
     * Starting weights, in log-odds of "the listener keeps this song".
     */
    val PRIOR: FloatArray = floatArrayOf(
        -4.5f, // BIAS
        2.2f,  // CF_SIM
        1.6f,  // CONTENT_SIM
        2.0f,  // TASTE
        1.2f,  // GENRE_OVERLAP
        1.4f,  // LANGUAGE_MATCH
        0.6f,  // LANGUAGE_AFFINITY
        0.7f,  // MOOD_OVERLAP
        0.8f,  // TEMPO_COMPAT
        0.9f,  // ENERGY_FLOW
        0.4f,  // VALENCE_CLOSE
        0.3f,  // KEY_COMPAT
        0.5f,  // POPULARITY
        0.3f,  // FAMILIARITY
        0.2f,  // NOVELTY
        -1.0f, // ARTIST_RECENT
        0.3f,  // YEAR_CLOSE
        0.5f,  // GENRE_AFFINITY
        0.5f,  // ARTIST_AFFINITY
        -2.0f, // NEGATIVE_SIM
        -2.5f, // RECENTLY_PLAYED
    )
}

class WeightedTrack(val track: Track, val weight: Float)

/** Everything about the listening moment that candidates are compared against. */
class RankContext(
    val nowMs: Long,
    val seeds: List<WeightedTrack>,
    val anchor: Track,
    val seedFused: FloatArray,
    val seedCf: FloatArray?,
    val seedContent: FloatArray,
    val seedGenres: Map<String, Float>,
    val seedLanguages: Map<String, Float>,
    val seedMoods: Map<String, Float>,
    val seedArtists: Set<String>,
    val seedTempo: Float,
    val seedValence: Float,
    val seedYear: Float,
    val targetEnergy: Float,
    val tasteVec: FloatArray,
    val negVec: FloatArray,
    val session: TasteProfile,
    val longTerm: TasteProfile,
    val playCounts: Map<String, Int>,
    val maxPlayCount: Int,
    val lastPlayedMs: Map<String, Long>,
    /** Most recent first. */
    val recentArtists: List<String>,
    val preferredLanguages: Set<String>,
)

/** Key compatibility in the spirit of the Camelot wheel that DJs use to mix tracks. */
object Harmonic {
    fun compat(a: Track, b: Track): Float {
        if (a.key !in 0..11 || b.key !in 0..11) return 0.5f
        if (a.key == b.key && a.mode == b.mode) return 1f
        val d = (b.key - a.key + 12) % 12
        if (a.mode == b.mode && (d == 7 || d == 5)) return 0.75f
        if (a.mode != b.mode) {
            val majorKey = if (a.mode == 1) a.key else b.key
            val minorKey = if (a.mode == 1) b.key else a.key
            if ((majorKey + 9) % 12 == minorKey) return 0.85f
            if (a.key == b.key) return 0.5f
        }
        return 0.25f
    }
}

class FeatureExtractor(private val catalog: Catalog) {
    private val hourMs = 3_600_000f

    fun extract(c: Track, ctx: RankContext): FloatArray {
        val x = FloatArray(F.COUNT)
        x[F.BIAS] = 1f
        val fusedC = catalog.fused(c.id) ?: return x
        val contentC = catalog.content(c.id)
        val cfC = catalog.cf(c.id)

        val contentSim = if (contentC != null) maxOf(0f, Vec.dot(ctx.seedContent, contentC)) else 0f
        x[F.CONTENT_SIM] = contentSim
        // Without listening data, fall back to content similarity at a discount.
        x[F.CF_SIM] = if (ctx.seedCf != null && cfC != null) maxOf(0f, Vec.dot(ctx.seedCf, cfC)) else contentSim * 0.8f
        x[F.TASTE] = maxOf(0f, Vec.cosine(ctx.tasteVec, fusedC))
        x[F.NEGATIVE_SIM] = maxOf(0f, Vec.cosine(ctx.negVec, fusedC))

        var g = 0f
        for (genre in c.genres) g += ctx.seedGenres[genre] ?: 0f
        x[F.GENRE_OVERLAP] = min(1f, g)
        var m = 0f
        for (mood in c.moods) m += ctx.seedMoods[mood] ?: 0f
        x[F.MOOD_OVERLAP] = min(1f, m)
        x[F.LANGUAGE_MATCH] = ctx.seedLanguages[c.language] ?: 0f

        val langAff = 0.6f * ctx.session.affinity("l:${c.language}") + 0.4f * ctx.longTerm.affinity("l:${c.language}")
        val prefer = if (ctx.preferredLanguages.isNotEmpty() && c.language in ctx.preferredLanguages) 0.5f else 0f
        x[F.LANGUAGE_AFFINITY] = (langAff + prefer).coerceIn(-1f, 1f)

        val d = abs(c.tempoBpm - ctx.seedTempo)
        val dHalfDouble = min(abs(c.tempoBpm * 2f - ctx.seedTempo), abs(c.tempoBpm / 2f - ctx.seedTempo))
        x[F.TEMPO_COMPAT] = maxOf(Vec.gauss(d, 16f), 0.8f * Vec.gauss(dHalfDouble, 10f))
        x[F.ENERGY_FLOW] = Vec.gauss(c.energy - ctx.targetEnergy, 0.22f)
        x[F.VALENCE_CLOSE] = Vec.gauss(c.valence - ctx.seedValence, 0.3f)
        x[F.KEY_COMPAT] = Harmonic.compat(ctx.anchor, c)
        x[F.POPULARITY] = c.popularity.coerceIn(0f, 1f)

        val plays = ctx.playCounts[c.id] ?: 0
        val fam = (ln(1f + plays) / ln(1f + maxOf(ctx.maxPlayCount, 1))).coerceIn(0f, 1f)
        x[F.FAMILIARITY] = fam
        x[F.NOVELTY] = 1f - fam
        x[F.YEAR_CLOSE] = Vec.gauss((c.year - ctx.seedYear) / 12f, 1f)

        var genreAff = 0f
        for (genre in c.genres) {
            val a = 0.6f * ctx.session.affinity("g:$genre") + 0.4f * ctx.longTerm.affinity("g:$genre")
            if (a > genreAff) genreAff = a
        }
        x[F.GENRE_AFFINITY] = genreAff
        var artistAff = 0f
        for (artist in c.artistIds) {
            val a = 0.6f * ctx.session.affinity("a:$artist") + 0.4f * ctx.longTerm.affinity("a:$artist")
            if (a > artistAff) artistAff = a
        }
        x[F.ARTIST_AFFINITY] = artistAff

        var idx = Int.MAX_VALUE
        for (artist in c.artistIds) {
            val i = ctx.recentArtists.indexOf(artist)
            if (i >= 0 && i < idx) idx = i
        }
        x[F.ARTIST_RECENT] = when {
            idx < 5 -> 1f
            idx < 20 -> 0.5f
            else -> 0f
        }

        val last = ctx.lastPlayedMs[c.id]
        x[F.RECENTLY_PLAYED] = if (last == null) 0f else exp(-(ctx.nowMs - last) / (72f * hourMs))
        return x
    }
}
