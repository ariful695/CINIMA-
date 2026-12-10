package com.ariful.euthopiar.music.autoplay

import java.util.PriorityQueue

/**
 * Approximate nearest-neighbour search with a forest of random-projection trees
 * (Annoy-style). Score is the dot product, so feed it length-normalised vectors.
 */
class AnnForest(
    private val ids: List<String>,
    private val vectors: List<FloatArray>,
    private val treeCount: Int = 12,
    private val leafSize: Int = 24,
    seed: Long = 7L,
) {
    private sealed class Node
    private class Leaf(val items: IntArray) : Node()
    private class Split(
        val normal: FloatArray,
        val offset: Float,
        val left: Node,
        val right: Node,
    ) : Node()

    private class Frontier(val margin: Float, val node: Node)

    private val roots: List<Node>

    init {
        require(ids.size == vectors.size) { "ids and vectors must have the same length" }
        val rnd = java.util.Random(seed)
        val all = IntArray(vectors.size) { it }
        roots = List(treeCount) { build(all, rnd) }
    }

    val size: Int get() = ids.size

    private fun build(items: IntArray, rnd: java.util.Random): Node {
        if (items.size <= leafSize) return Leaf(items)
        var normal: FloatArray? = null
        var offset = 0f
        var left = IntArray(0)
        var right = IntArray(0)
        for (attempt in 0 until 6) {
            val a = vectors[items[rnd.nextInt(items.size)]]
            val b = vectors[items[rnd.nextInt(items.size)]]
            val n = FloatArray(a.size) { a[it] - b[it] }
            if (Vec.norm(n) < 1e-6f) continue
            val mid = FloatArray(a.size) { (a[it] + b[it]) * 0.5f }
            val off = -Vec.dot(n, mid)
            val l = ArrayList<Int>()
            val r = ArrayList<Int>()
            for (i in items) {
                if (Vec.dot(n, vectors[i]) + off > 0f) r.add(i) else l.add(i)
            }
            if (l.isNotEmpty() && r.isNotEmpty()) {
                normal = n
                offset = off
                left = l.toIntArray()
                right = r.toIntArray()
                break
            }
        }
        if (normal == null) {
            val half = items.size / 2
            val zero = FloatArray(vectors[items[0]].size)
            return Split(
                zero,
                0f,
                build(items.copyOfRange(0, half), rnd),
                build(items.copyOfRange(half, items.size), rnd),
            )
        }
        return Split(normal, offset, build(left, rnd), build(right, rnd))
    }

    /**
     * Returns up to [k] (id, dot-product) pairs, best first.
     */
    fun nearest(
        query: FloatArray,
        k: Int,
        exclude: Set<String> = emptySet(),
        searchK: Int = (k + exclude.size) * treeCount,
    ): List<Pair<String, Float>> {
        if (ids.isEmpty() || k <= 0) return emptyList()
        val queue = PriorityQueue<Frontier>(compareByDescending<Frontier> { it.margin })
        for (r in roots) queue.add(Frontier(Float.MAX_VALUE, r))
        val seen = HashSet<Int>()
        val limit = maxOf(searchK, k + exclude.size)
        while (queue.isNotEmpty() && seen.size < limit) {
            val f = queue.poll() ?: break
            when (val node = f.node) {
                is Leaf -> for (i in node.items) seen.add(i)
                is Split -> {
                    val d = Vec.dot(node.normal, query) + node.offset
                    queue.add(Frontier(minOf(f.margin, d), node.right))
                    queue.add(Frontier(minOf(f.margin, -d), node.left))
                }
            }
        }
        val scored = ArrayList<Pair<String, Float>>(seen.size)
        for (i in seen) {
            val id = ids[i]
            if (id in exclude) continue
            scored.add(id to Vec.dot(query, vectors[i]))
        }
        scored.sortByDescending { it.second }
        return if (scored.size > k) scored.subList(0, k).toList() else scored
    }

    /** Exact search by scanning everything. */
    fun exact(query: FloatArray, k: Int, exclude: Set<String> = emptySet()): List<Pair<String, Float>> {
        val scored = ArrayList<Pair<String, Float>>(ids.size)
        for (i in ids.indices) {
            if (ids[i] in exclude) continue
            scored.add(ids[i] to Vec.dot(query, vectors[i]))
        }
        scored.sortByDescending { it.second }
        return if (scored.size > k) scored.subList(0, k).toList() else scored
    }
}
