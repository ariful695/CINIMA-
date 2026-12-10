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
            val anchor = ctx.anchor
            val sameAlbum = !anchor.albumId.isNullOrBlank() && c.track.albumId == anchor.albumId
            val sameArtist = c.track.artistIds.any { it in anchor.artistIds }
            val sameGenre = anchor.genres.isNotEmpty() && c.track.genres.any { it in anchor.genres }
            val sameMood = anchor.moods.isNotEmpty() && c.track.moods.any { it in anchor.moods }

            // Add a deterministic continuity prior on top of the learned listener score.
            // The ordering is intentional: album > artist > genre + mood.
            val continuity = when {
                sameAlbum -> 0.32f
                sameArtist -> 0.22f
                sameGenre && sameMood -> 0.12f
                sameGenre -> 0.06f
                anchor.genres.isNotEmpty() && c.track.genres.isNotEmpty() -> -0.18f
                else -> 0f
            }
            val probability = (model.predict(f) + continuity).coerceIn(0f, 1f)
            out.add(ScoredCandidate(c, f, probability, reasonsFor(f, c, anchor)))
        }
        out.sortByDescending { it.keepProbability }
        return out
    }

    private fun reasonsFor(f: FloatArray, c: Candidate, anchor: Track): List<String> {
        val r = ArrayList<String>(4)
        val sameAlbum = !anchor.albumId.isNullOrBlank() && c.track.albumId == anchor.albumId
        val sameArtist = c.track.artistIds.any { it in anchor.artistIds }
        if (sameAlbum) r.add("Same album")
        else if (sameArtist) r.add("Same artist")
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
