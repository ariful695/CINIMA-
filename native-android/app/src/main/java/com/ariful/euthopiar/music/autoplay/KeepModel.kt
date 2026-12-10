package com.ariful.euthopiar.music.autoplay

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.sqrt

/**
 * Online logistic regression that predicts "will the listener keep this song"
 * (finish it or like it) rather than skip it, using AdaGrad updates anchored toward [prior].
 */
class KeepModel(
    private val prior: FloatArray,
    private val learningRate: Float = 0.08f,
    private val pullToPrior: Float = 0.002f,
) {
    private val w = prior.copyOf()
    private val g2 = FloatArray(prior.size) { 1f }

    var observations = 0
        private set

    fun predict(x: FloatArray): Float = Vec.sigmoid(Vec.dot(w, x))

    fun update(x: FloatArray, keep: Boolean) {
        val y = if (keep) 1f else 0f
        val err = predict(x) - y
        for (i in w.indices) {
            val g = err * x[i] + pullToPrior * (w[i] - prior[i])
            g2[i] += g * g
            w[i] -= learningRate * g / sqrt(g2[i])
        }
        observations++
    }

    fun weights(): FloatArray = w.copyOf()

    fun writeTo(out: DataOutputStream) {
        out.writeInt(w.size)
        for (v in w) out.writeFloat(v)
        out.writeInt(observations)
    }

    fun readFrom(inp: DataInputStream) {
        val n = inp.readInt()
        val saved = FloatArray(n) { inp.readFloat() }
        val obs = inp.readInt()
        if (n == w.size) {
            System.arraycopy(saved, 0, w, 0, n)
            observations = obs
        }
    }
}
