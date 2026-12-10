package com.ariful.euthopiar.music.autoplay

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Builds the "content" vector of a track from its metadata and audio attributes.
 *
 * The tag part uses signed feature hashing, so the vector size stays fixed however
 * many genres, moods or artists exist. The audio part is a small dense block.
 * The result has unit length, so cosine similarity is a dot product.
 */
object ContentEmbedder {
    const val TAG_DIMS = 48
    const val AUDIO_DIMS = 10
    const val DIMS = TAG_DIMS + AUDIO_DIMS

    private const val TAG_SHARE = 0.62f

    fun embed(t: Track): FloatArray {
        val tags = FloatArray(TAG_DIMS)

        fun add(key: String, weight: Float) {
            val h = mix(key.hashCode())
            val idx = (h ushr 1) % TAG_DIMS
            val sign = if ((h and 1) == 0) 1f else -1f
            tags[idx] += sign * weight
        }

        for (g in t.genres) add("g:$g", 1.0f)
        for (m in t.moods) add("m:$m", 0.6f)
        add("l:${t.language}", 0.9f)
        for (a in t.artistIds) add("a:$a", 0.5f)

        val audio = FloatArray(AUDIO_DIMS)
        audio[0] = ((t.tempoBpm - 60f) / 120f).coerceIn(0f, 1f) * 2f - 1f
        audio[1] = t.energy.coerceIn(0f, 1f) * 2f - 1f
        audio[2] = t.valence.coerceIn(0f, 1f) * 2f - 1f
        audio[3] = t.danceability.coerceIn(0f, 1f) * 2f - 1f
        audio[4] = t.acousticness.coerceIn(0f, 1f) * 2f - 1f
        if (t.key in 0..11) {
            // Circle-of-fifths order puts harmonically close keys next to each other.
            val angle = 2.0 * PI * ((t.key * 7) % 12) / 12.0
            audio[5] = sin(angle).toFloat()
            audio[6] = cos(angle).toFloat()
        }
        audio[7] = if (t.mode == 1) 0.5f else -0.5f
        audio[8] = ((t.year - 1950) / 80f).coerceIn(0f, 1f) * 2f - 1f
        audio[9] = t.popularity.coerceIn(0f, 1f) * 2f - 1f

        val tagUnit = Vec.scaled(Vec.normalized(tags), sqrt(TAG_SHARE))
        val audioUnit = Vec.scaled(Vec.normalized(audio), sqrt(1f - TAG_SHARE))
        return Vec.concat(tagUnit, audioUnit)
    }

    /** Murmur3 finalizer, so similar strings land in unrelated buckets. */
    private fun mix(x: Int): Int {
        var h = x
        h = h xor (h ushr 16)
        h *= 0x85ebca6bu.toInt()
        h = h xor (h ushr 13)
        h *= 0xc2b2ae35u.toInt()
        h = h xor (h ushr 16)
        return h
    }
}
