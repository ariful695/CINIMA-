package com.ariful.euthopiar.music.autoplay

class ScoredCandidate(
    val candidate: Candidate,
    val features: FloatArray,
    val keepProbability: Float,
    val reasons: List<String>,
)

/**
 * Stage two: score every candidate with the keep model and attach short, human-readable
 * reasons for the UI ("Same genre", "Similar tempo").
 */
class Ranker(private val catalog: Catalog, private val model: KeepModel) {
    private val extractor = FeatureExtractor(catalog)

    fun rank(candidates: List<Candidate>, ctx: RankContext): List<ScoredCandidate> {
        val out = ArrayList<ScoredCandidate>(candidates.size)
        for (c in candidates) {
            val f = extractor.extract(c.track, ctx)
            out.add(ScoredCandidate(c, f, model.predict(f), reasonsFor(f, c)))
        }
        out.sortByDescending { it.keepProbability }
        return out
    }

    private fun reasonsFor(f: FloatArray, c: Candidate): List<String> {
        val r = ArrayList<String>(3)
        if (f[F.GENRE_OVERLAP] >= 0.6f) r.add("Same genre")
        if (f[F.LANGUAGE_MATCH] >= 0.6f) r.add("Same language")
        if (f[F.MOOD_OVERLAP] >= 0.5f) r.add("Similar mood")
        if (f[F.TEMPO_COMPAT] >= 0.75f) r.add("Similar tempo")
        if (f[F.CF_SIM] >= 0.6f && f[F.CONTENT_SIM] >= 0.3f) r.add("Often played together")
        if (f[F.TASTE] >= 0.55f) r.add("Matches your taste")
        if (c.primary == CandidateSource.EXPLORE) r.add("Something new")
        if (f[F.POPULARITY] >= 0.85f) r.add("Widely loved")
        return if (r.size > 3) r.subList(0, 3).toList() else r
    }
}
