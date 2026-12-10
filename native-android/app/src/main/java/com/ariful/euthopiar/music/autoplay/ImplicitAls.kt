package com.ariful.euthopiar.music.autoplay

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Matrix factorization for implicit feedback (Hu, Koren, Volinsky, 2008).
 *
 * On-device rows are listening sessions and columns are songs.
 * Alternating least squares solves for one factor vector per session and per song.
 * Songs with similar column vectors are played together in the same sessions.
 */
class ImplicitAls(
    private val factors: Int = 32,
    private val regularization: Double = 0.08,
    private val alpha: Double = 15.0,
    private val iterations: Int = 10,
    private val seed: Long = 42L,
) {
    data class Interaction(val row: Int, val col: Int, val count: Float)

    class Result(val rowFactors: Array<FloatArray>, val colFactors: Array<FloatArray>)

    private class Sparse(val idx: Array<IntArray>, val conf: Array<DoubleArray>)

    fun fit(rows: Int, cols: Int, data: List<Interaction>): Result {
        require(rows > 0 && cols > 0) { "rows and cols must be positive" }
        val rnd = java.util.Random(seed)
        val rowF = Array(rows) { DoubleArray(factors) { (rnd.nextDouble() - 0.5) * 0.1 } }
        val colF = Array(cols) { DoubleArray(factors) { (rnd.nextDouble() - 0.5) * 0.1 } }
        val byRow = buildSparse(rows, data, { it.row }, { it.col })
        val byCol = buildSparse(cols, data, { it.col }, { it.row })

        repeat(iterations) {
            solveSide(rowF, colF, byRow)
            solveSide(colF, rowF, byCol)
        }
        return Result(toFloat(rowF), toFloat(colF))
    }

    private fun buildSparse(
        n: Int,
        data: List<Interaction>,
        rowOf: (Interaction) -> Int,
        colOf: (Interaction) -> Int,
    ): Sparse {
        val counts = IntArray(n)
        for (d in data) counts[rowOf(d)]++
        val idx = Array(n) { IntArray(counts[it]) }
        val conf = Array(n) { DoubleArray(counts[it]) }
        val fill = IntArray(n)
        for (d in data) {
            val r = rowOf(d)
            val p = fill[r]++
            idx[r][p] = colOf(d)
            conf[r][p] = 1.0 + alpha * ln(1.0 + d.count)
        }
        return Sparse(idx, conf)
    }

    /** Solve every vector of [target] with [fixed] held constant. */
    private fun solveSide(target: Array<DoubleArray>, fixed: Array<DoubleArray>, sp: Sparse) {
        val f = factors
        val yty = Array(f) { DoubleArray(f) }
        for (v in fixed) {
            for (p in 0 until f) {
                val vp = v[p]
                for (q in 0 until f) yty[p][q] += vp * v[q]
            }
        }
        val a = Array(f) { DoubleArray(f) }
        val b = DoubleArray(f)
        for (r in target.indices) {
            for (i in 0 until f) {
                System.arraycopy(yty[i], 0, a[i], 0, f)
                a[i][i] += regularization
                b[i] = 0.0
            }
            val idx = sp.idx[r]
            val conf = sp.conf[r]
            for (k in idx.indices) {
                val y = fixed[idx[k]]
                val c = conf[k]
                for (i in 0 until f) {
                    val yi = y[i]
                    b[i] += c * yi
                    val w = (c - 1.0) * yi
                    for (j in 0 until f) a[i][j] += w * y[j]
                }
            }
            target[r] = choleskySolve(a, b, f)
        }
    }

    private fun choleskySolve(a: Array<DoubleArray>, b: DoubleArray, n: Int): DoubleArray {
        val l = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in 0..i) {
                var s = a[i][j]
                for (k in 0 until j) s -= l[i][k] * l[j][k]
                if (i == j) l[i][i] = sqrt(max(s, 1e-12)) else l[i][j] = s / l[j][j]
            }
        }
        val y = DoubleArray(n)
        for (i in 0 until n) {
            var s = b[i]
            for (k in 0 until i) s -= l[i][k] * y[k]
            y[i] = s / l[i][i]
        }
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var s = y[i]
            for (k in i + 1 until n) s -= l[k][i] * x[k]
            x[i] = s / l[i][i]
        }
        return x
    }

    private fun toFloat(m: Array<DoubleArray>): Array<FloatArray> =
        Array(m.size) { r -> FloatArray(m[r].size) { c -> m[r][c].toFloat() } }
}
