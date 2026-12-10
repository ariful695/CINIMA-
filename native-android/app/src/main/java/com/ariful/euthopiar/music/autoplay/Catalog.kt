package com.ariful.euthopiar.music.autoplay

import kotlin.math.sqrt

/** How much the listening-pattern vector and the content vector count in similarity. */
data class EmbeddingWeights(val cf: Float = 0.55f, val content: Float = 0.45f)

/**
 * The searchable library: tracks, their vectors and the indexes built on them.
 *
 * Each track has up to three vectors:
 * - cf:      from matrix factorization of listening data ("who plays this with what")
 * - content: from tags and audio attributes (works for brand-new songs)
 * - fused:   both blocks joined, scaled so that dot(fused a, fused b) equals
 *            wCf * cos(cf) + wContent * cos(content). This is what the index searches.
 */
class Catalog private constructor(
    private val byId: Map<String, Track>,
    private val fusedById: Map<String, FloatArray>,
    private val cfById: Map<String, FloatArray>,
    private val contentById: Map<String, FloatArray>,
    private val index: AnnForest,
    private val artistCentroids: Map<String, FloatArray>,
    private val byGenre: Map<String, List<String>>,
    private val byArtist: Map<String, List<String>>,
    private val popular: List<String>,
    val fusedDim: Int,
) {
    val size: Int get() = byId.size

    fun track(id: String): Track? = byId[id]
    fun fused(id: String): FloatArray? = fusedById[id]
    fun cf(id: String): FloatArray? = cfById[id]
    fun content(id: String): FloatArray? = contentById[id]
    fun allTracks(): Collection<Track> = byId.values

    fun similarity(a: String, b: String): Float {
        val x = fusedById[a] ?: return 0f
        val y = fusedById[b] ?: return 0f
        return Vec.cosine(x, y)
    }

    fun nearest(query: FloatArray, k: Int, exclude: Set<String> = emptySet()): List<Pair<String, Float>> =
        index.nearest(query, k, exclude)

    /** Track ids of one artist, most popular first. */
    fun tracksOfArtist(artistId: String): List<String> = byArtist[artistId] ?: emptyList()

    /** Artists whose catalog sounds most like [artistId]'s, best first. */
    fun artistNeighbors(artistId: String, k: Int): List<String> {
        val c = artistCentroids[artistId] ?: return emptyList()
        return artistCentroids.entries
            .asSequence()
            .filter { it.key != artistId }
            .map { it.key to Vec.dot(c, it.value) }
            .sortedByDescending { it.second }
            .take(k)
            .map { it.first }
            .toList()
    }

    /** Most popular ids of the given genres, merged and de-duplicated. */
    fun topByGenres(genres: Collection<String>, perGenre: Int): List<String> {
        val out = LinkedHashSet<String>()
        for (g in genres) {
            val list = byGenre[g] ?: continue
            for (i in 0 until minOf(perGenre, list.size)) out.add(list[i])
        }
        return out.toList()
    }

    fun mostPopular(n: Int): List<Track> = popular.take(n).mapNotNull { byId[it] }

    companion object {
        fun empty(): Catalog = Catalog(
            byId = emptyMap(),
            fusedById = emptyMap(),
            cfById = emptyMap(),
            contentById = emptyMap(),
            index = AnnForest(emptyList(), emptyList(), treeCount = 1),
            artistCentroids = emptyMap(),
            byGenre = emptyMap(),
            byArtist = emptyMap(),
            popular = emptyList(),
            fusedDim = ContentEmbedder.DIMS,
        )

        /**
         * [cfVectors] maps track id to its factorization vector. It may be empty, and it
         * may cover only some tracks.
         */
        fun build(
            tracks: Collection<Track>,
            cfVectors: Map<String, FloatArray> = emptyMap(),
            weights: EmbeddingWeights = EmbeddingWeights(),
            treeCount: Int = 12,
        ): Catalog {
            if (tracks.isEmpty()) return empty()
            val byId = LinkedHashMap<String, Track>()
            for (t in tracks) byId[t.id] = t

            val contentById = HashMap<String, FloatArray>()
            for (t in byId.values) contentById[t.id] = ContentEmbedder.embed(t)

            val cfDim = cfVectors.values.firstOrNull()?.size ?: 0
            val cfById = HashMap<String, FloatArray>()
            if (cfDim > 0) {
                val artistSum = HashMap<String, FloatArray>()
                for (t in byId.values) {
                    val v = cfVectors[t.id] ?: continue
                    if (v.size != cfDim) continue
                    val u = Vec.normalized(v)
                    cfById[t.id] = u
                    for (a in t.artistIds) Vec.axpy(1f, u, artistSum.getOrPut(a) { FloatArray(cfDim) })
                }
                for (t in byId.values) {
                    if (cfById.containsKey(t.id)) continue
                    val acc = FloatArray(cfDim)
                    var hits = 0
                    for (a in t.artistIds) {
                        val s = artistSum[a] ?: continue
                        Vec.axpy(1f, s, acc)
                        hits++
                    }
                    if (hits > 0 && !Vec.isZero(acc)) cfById[t.id] = Vec.normalized(acc)
                }
            }

            val cfScale = sqrt(weights.cf)
            val contentScale = sqrt(weights.content)
            val fusedById = HashMap<String, FloatArray>()
            for (t in byId.values) {
                val content = contentById.getValue(t.id)
                fusedById[t.id] = if (cfDim > 0) {
                    val cf = cfById[t.id] ?: FloatArray(cfDim)
                    Vec.concat(Vec.scaled(cf, cfScale), Vec.scaled(content, contentScale))
                } else {
                    content.copyOf()
                }
            }
            val fusedDim = fusedById.values.first().size

            val ids = ArrayList<String>(byId.size)
            val vecs = ArrayList<FloatArray>(byId.size)
            for ((id, v) in fusedById) {
                ids.add(id)
                vecs.add(v)
            }
            val index = AnnForest(ids, vecs, treeCount = treeCount)

            val byArtistRaw = HashMap<String, MutableList<Track>>()
            val byGenreRaw = HashMap<String, MutableList<Track>>()
            for (t in byId.values) {
                for (a in t.artistIds) byArtistRaw.getOrPut(a) { ArrayList() }.add(t)
                for (g in t.genres) byGenreRaw.getOrPut(g) { ArrayList() }.add(t)
            }
            val byArtist = byArtistRaw.mapValues { e ->
                e.value.sortedByDescending { it.popularity }.map { it.id }
            }
            val byGenre = byGenreRaw.mapValues { e ->
                e.value.sortedByDescending { it.popularity }.map { it.id }
            }
            val centroids = HashMap<String, FloatArray>()
            for ((artist, list) in byArtistRaw) {
                val acc = FloatArray(fusedDim)
                for (t in list) Vec.axpy(1f, fusedById.getValue(t.id), acc)
                centroids[artist] = Vec.normalized(acc)
            }
            val popular = byId.values.sortedByDescending { it.popularity }.map { it.id }
            return Catalog(
                byId, fusedById, cfById, contentById, index,
                centroids, byGenre, byArtist, popular, fusedDim,
            )
        }
    }
}
