package com.ariful.euthopiar.player

import android.os.Bundle
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory launch payload handoff between MainActivity and NativePlayerActivity.
 * Keeps large fallback mirror lists, header bundles, subtitle lists, and DRM JSON
 * out of Android Binder Intent extras to prevent TransactionTooLargeException crashes.
 */
object PlayerLaunchPayloadCache {
    const val EXTRA_PAYLOAD_ID = "EXTRA_LAUNCH_PAYLOAD_ID"

    private const val MAX_ENTRIES = 16
    private const val MAX_AGE_MS = 5L * 60L * 1000L

    data class Payload(
        val createdAtMs: Long = System.currentTimeMillis(),
        val fallbackUrls: ArrayList<String> = arrayListOf(),
        val fallbackFormats: ArrayList<String> = arrayListOf(),
        val fallbackProviderNames: ArrayList<String> = arrayListOf(),
        val fallbackServerLanguages: ArrayList<String> = arrayListOf(),
        val fallbackHeaderBundles: ArrayList<Bundle> = arrayListOf(),
        val fallbackDrmJsons: ArrayList<String> = arrayListOf(),
        val primaryHeaders: Bundle? = null,
        val subtitleUrls: ArrayList<String> = arrayListOf(),
        val subtitleLabels: ArrayList<String> = arrayListOf(),
        val subtitleLangs: ArrayList<String> = arrayListOf()
    )

    private val entries = ConcurrentHashMap<String, Payload>()

    fun put(payload: Payload): String {
        pruneLocked()
        val id = UUID.randomUUID().toString()
        entries[id] = payload
        return id
    }

    fun take(id: String?): Payload? {
        if (id.isNullOrBlank()) return null
        val removed = entries.remove(id)
        pruneLocked()
        return removed?.takeIf { System.currentTimeMillis() - it.createdAtMs <= MAX_AGE_MS }
    }

    fun peek(id: String?): Payload? {
        if (id.isNullOrBlank()) return null
        val found = entries[id] ?: return null
        return if (System.currentTimeMillis() - found.createdAtMs <= MAX_AGE_MS) {
            found
        } else {
            entries.remove(id)
            null
        }
    }

    private fun pruneLocked() {
        val now = System.currentTimeMillis()
        entries.entries.removeIf { (_, value) -> now - value.createdAtMs > MAX_AGE_MS }
        if (entries.size > MAX_ENTRIES) {
            val overflow = entries.entries
                .sortedBy { it.value.createdAtMs }
                .take(entries.size - MAX_ENTRIES)
            overflow.forEach { (key, _) -> entries.remove(key) }
        }
    }
}
