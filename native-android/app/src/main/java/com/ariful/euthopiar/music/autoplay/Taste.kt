package com.ariful.euthopiar.music.autoplay

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs

/** How the player's report of a finished song is turned into a signal. */
data class Feedback(
    /** Roughly -2 (strong dislike) to +2.5 (strong like). */
    val reward: Float,
    /** true = the listener kept it, false = rejected it, null = unclear (not used for training). */
    val keepLabel: Boolean?,
)

/**
 * Converts listening behaviour into a reward. A song heard to the end is a positive.
 * Skipping within seconds is a strong negative, skipping later is a weaker one.
 * Switching to a song the listener chose is only half as negative, because it says
 * more about the new song than about the old one.
 */
object FeedbackScorer {
    const val INSTANT_SKIP_MS = 5_000L

    fun score(e: PlaybackEvent): Feedback {
        val frac = if (e.durationMs > 0) (e.listenedMs.toFloat() / e.durationMs).coerceIn(0f, 1.2f) else 0f
        val reward = when (e.reason) {
            EndReason.FINISHED -> 1.0f
            EndReason.USER_SKIP_NEXT, EndReason.USER_PICKED_OTHER -> {
                val base = when {
                    e.listenedMs < INSTANT_SKIP_MS || (e.durationMs > 0 && frac < 0.1f) -> -1.0f
                    e.durationMs > 0 && frac < 0.3f -> -0.6f
                    e.durationMs > 0 && frac < 0.7f -> -0.2f
                    e.listenedMs >= 30_000L -> 0.3f
                    else -> -0.2f
                }
                if (e.reason == EndReason.USER_PICKED_OTHER && base < 0f) base * 0.5f else base
            }
            EndReason.USER_STOPPED -> if (frac >= 0.8f) 0.5f else 0f
            EndReason.ERROR -> 0f
        }
        val keep = when {
            reward >= 0.3f -> true
            reward <= -0.5f -> false
            else -> null
        }
        return Feedback(reward, keep)
    }
}

/**
 * What one listening context has taught the engine: a "liked" direction in vector
 * space, a "disliked" direction, and running scores for genres, languages, artists and
 * moods. Old evidence fades by [decay] on every update.
 */
class TasteProfile(val dim: Int, private val decay: Float) {
    private var pos = FloatArray(dim)
    private var neg = FloatArray(dim)
    private val aff = HashMap<String, Float>()

    var emaTempo = 0f; private set
    var emaEnergy = 0f; private set
    var emaValence = 0f; private set
    var momentumCount = 0; private set
    var updates = 0; private set

    fun update(track: Track, fused: FloatArray, reward: Float) {
        updates++
        for (i in pos.indices) {
            pos[i] *= decay
            neg[i] *= decay
        }
        val iter = aff.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val v = e.value * decay
            if (abs(v) < 0.02f) iter.remove() else e.setValue(v)
        }
        if (fused.size == dim) {
            if (reward > 0f) Vec.axpy(reward, fused, pos)
            else if (reward < 0f) Vec.axpy(-reward, fused, neg)
        }
        for (g in track.genres) bump("g:$g", reward * 0.4f)
        bump("l:${track.language}", reward * 0.5f)
        for (a in track.artistIds) bump("a:$a", reward * 0.6f)
        for (m in track.moods) bump("m:$m", reward * 0.3f)
        if (reward > 0.2f) {
            if (momentumCount == 0) {
                emaTempo = track.tempoBpm
                emaEnergy = track.energy
                emaValence = track.valence
            } else {
                val a = 0.35f
                emaTempo = emaTempo * (1f - a) + track.tempoBpm * a
                emaEnergy = emaEnergy * (1f - a) + track.energy * a
                emaValence = emaValence * (1f - a) + track.valence * a
            }
            momentumCount++
        }
    }

    private fun bump(key: String, delta: Float) {
        aff[key] = ((aff[key] ?: 0f) + delta).coerceIn(-3f, 3f)
    }

    /** -1..1. Keys look like "g:rock", "l:hi", "a:artist42", "m:chill". */
    fun affinity(key: String): Float = Vec.squash((aff[key] ?: 0f) / 2f)

    fun positiveVector(): FloatArray = Vec.normalized(pos)
    fun negativeVector(): FloatArray = Vec.normalized(neg)
    fun positiveMass(): Float = Vec.norm(pos)

    fun writeTo(out: DataOutputStream) {
        out.writeInt(dim)
        writeFloats(out, pos)
        writeFloats(out, neg)
        out.writeInt(aff.size)
        for ((k, v) in aff) {
            out.writeUTF(k)
            out.writeFloat(v)
        }
        out.writeFloat(emaTempo)
        out.writeFloat(emaEnergy)
        out.writeFloat(emaValence)
        out.writeInt(momentumCount)
        out.writeInt(updates)
    }

    /** Vectors are dropped when the catalog's vector size changed; scores are kept. */
    fun readFrom(inp: DataInputStream) {
        val savedDim = inp.readInt()
        val p = readFloats(inp)
        val n = readFloats(inp)
        if (savedDim == dim && p.size == dim && n.size == dim) {
            pos = p
            neg = n
        }
        aff.clear()
        val count = inp.readInt()
        repeat(count) { aff[inp.readUTF()] = inp.readFloat() }
        emaTempo = inp.readFloat()
        emaEnergy = inp.readFloat()
        emaValence = inp.readFloat()
        momentumCount = inp.readInt()
        updates = inp.readInt()
    }

    private fun writeFloats(out: DataOutputStream, a: FloatArray) {
        out.writeInt(a.size)
        for (x in a) out.writeFloat(x)
    }

    private fun readFloats(inp: DataInputStream): FloatArray {
        val n = inp.readInt()
        return FloatArray(n) { inp.readFloat() }
    }
}
