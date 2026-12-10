package com.ariful.euthopiar.music.autoplay

import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.tanh

/** Small dense-vector helpers on FloatArray. No allocation unless the name says copy/new. */
object Vec {
    fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        val n = if (a.size < b.size) a.size else b.size
        for (i in 0 until n) s += a[i] * b[i]
        return s
    }

    fun norm(a: FloatArray): Float = sqrt(dot(a, a))

    fun isZero(a: FloatArray): Boolean = norm(a) < 1e-9f

    fun normalized(a: FloatArray): FloatArray {
        val n = norm(a)
        val out = a.copyOf()
        if (n < 1e-9f) return out
        for (i in out.indices) out[i] /= n
        return out
    }

    fun cosine(a: FloatArray, b: FloatArray): Float {
        val na = norm(a)
        val nb = norm(b)
        if (na < 1e-9f || nb < 1e-9f) return 0f
        return dot(a, b) / (na * nb)
    }

    /** y += alpha * x */
    fun axpy(alpha: Float, x: FloatArray, y: FloatArray) {
        val n = if (x.size < y.size) x.size else y.size
        for (i in 0 until n) y[i] += alpha * x[i]
    }

    fun scaled(a: FloatArray, s: Float): FloatArray {
        val out = FloatArray(a.size)
        for (i in a.indices) out[i] = a[i] * s
        return out
    }

    fun concat(vararg parts: FloatArray): FloatArray {
        var total = 0
        for (p in parts) total += p.size
        val out = FloatArray(total)
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, pos, p.size)
            pos += p.size
        }
        return out
    }

    fun gauss(x: Float, sigma: Float): Float = exp(-(x * x) / (2f * sigma * sigma))

    fun sigmoid(x: Float): Float = 1f / (1f + exp(-x))

    fun squash(x: Float): Float = tanh(x)
}
