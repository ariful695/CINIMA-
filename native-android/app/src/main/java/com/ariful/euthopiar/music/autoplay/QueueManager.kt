package com.ariful.euthopiar.music.autoplay

import java.text.Normalizer
import java.util.Locale

enum class Origin { USER_QUEUE, CONTEXT, AUTOPLAY }

enum class RepeatMode { OFF, ALL, ONE }

data class QueueItem(
    val track: Track,
    val origin: Origin,
    val pick: AutoplayPick? = null,
    /** For CONTEXT items: position in the play order, used by [QueueManager.previous]. */
    val contextPos: Int = -1,
)

data class QueueConfig(
    val autoplayBatch: Int = 10,
    /** Fetch another batch when fewer than this many autoplay songs are waiting. */
    val refillBelow: Int = 4,
)

/**
 * Decides the order of play and when autoplay takes over:
 * 1. songs the listener added to the queue
 * 2. the rest of the album, playlist or list they started
 * 3. autoplay, when it is on and nothing above is left
 */
class QueueManager(
    private var engine: AutoplayEngine,
    private val cfg: QueueConfig = QueueConfig(),
    seed: Long = System.nanoTime(),
) {
    var autoplayEnabled: Boolean = true
    val isSongRadioActive: Boolean get() = radioModeEnabled
    var repeatMode: RepeatMode = RepeatMode.OFF
    var shuffle: Boolean = true
        private set

    var current: QueueItem? = null
        private set

    private val rnd = java.util.Random(seed)
    private var context: List<Track> = emptyList()
    private var order: List<Int> = emptyList()
    /** Index in [order] of the last context song played; -1 when there is no context. */
    private var cursor = -1
    private val userQueue = ArrayDeque<Track>()
    // Metrolist-style recommendations are kept separate from manually queued tracks.
    private val autoNext = ArrayDeque<Track>()
    private val autoplay = ArrayDeque<AutoplayPick>()
    private var autoplayStarted = false
    // Similar-content radio is only active when the listener explicitly starts Song Radio.
    private var radioModeEnabled = false
    private val played = ArrayDeque<QueueItem>()
    /** Songs stepped back over with [previous]; "next" returns to them first. */
    private val forward = ArrayDeque<QueueItem>()

    /** Swap to a rebuilt [AutoplayEngine] after catalog growth without breaking playback order. */
    internal fun swapEngine(nextEngine: AutoplayEngine, rebuildUpcomingAutoplay: Boolean = false) {
        engine = nextEngine
        if (radioModeEnabled && (rebuildUpcomingAutoplay || (autoplayStarted && autoplay.size < cfg.refillBelow))) {
            autoplay.clear()
            ensureAutoplay()
        }
    }

    // ---------------------------------------------------------------- starting playback

    /** Play [tracks] (an album, playlist or search result) beginning at [startIndex]. */
    fun playContext(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = true): QueueItem? {
        if (tracks.isEmpty()) return null
        val start = startIndex.coerceIn(0, tracks.size - 1)
        engine.clearRadioSeed()
        radioModeEnabled = false
        context = tracks
        // The selected song stays first; all remaining tracks are shuffled.
        this.shuffle = true
        order = buildOrder(tracks.size, start, true)
        cursor = 0
        autoplay.clear()
        autoNext.clear()
        autoplayStarted = false
        played.clear()
        forward.clear()
        val item = QueueItem(tracks[order[cursor]], Origin.CONTEXT, contextPos = cursor)
        current = item
        return item
    }

    /** Launch a dedicated Song Radio seeded solely by [track]. */
    fun startRadioFromTrack(track: Track): QueueItem {
        autoplayEnabled = true
        radioModeEnabled = true
        context = listOf(track)
        shuffle = true
        order = listOf(0)
        cursor = 0
        played.clear()
        forward.clear()
        autoplay.clear()
        autoNext.clear()
        engine.startSongRadio(track.id)
        autoplayStarted = true
        val item = QueueItem(track, Origin.CONTEXT, contextPos = 0)
        current = item
        ensureAutoplay()
        return item
    }

    fun enableShuffle(on: Boolean) {
        // OFF is intentionally ignored: AVOPLAY always keeps shuffle enabled.
        if (shuffle && order.isNotEmpty()) return
        shuffle = true
        if (context.isEmpty()) return
        val curIdx = if (cursor in order.indices) order[cursor] else 0
        order = buildOrder(context.size, curIdx, true)
        cursor = 0
    }

    private fun buildOrder(n: Int, start: Int, shuffle: Boolean): List<Int> {
        if (!shuffle) return List(n) { it }
        val rest = (0 until n).filter { it != start }.toMutableList()
        rest.shuffle(rnd)
        return listOf(start) + rest
    }

    // ---------------------------------------------------------------- user queue

    fun addToQueue(track: Track) { userQueue.addLast(track) }
    fun playNext(track: Track) { userQueue.addFirst(track) }
    fun removeFromQueue(index: Int) { if (index in userQueue.indices) userQueue.removeAt(index) }
    fun moveUpcomingUpById(trackId: String): Boolean {
        val uqIdx = userQueue.indexOfFirst { it.id == trackId }
        if (uqIdx > 0) {
            val item = userQueue.removeAt(uqIdx)
            userQueue.add(uqIdx - 1, item)
            return true
        }
        val nextIdx = autoNext.indexOfFirst { it.id == trackId }
        if (nextIdx > 0) {
            val item = autoNext.removeAt(nextIdx)
            autoNext.add(nextIdx - 1, item)
            return true
        }
        val apIdx = autoplay.indexOfFirst { it.track.id == trackId }
        if (apIdx > 0) {
            val item = autoplay.removeAt(apIdx)
            autoplay.add(apIdx - 1, item)
            return true
        }
        return false
    }
    fun clearQueue() { userQueue.clear() }
    fun queued(): List<Track> = userQueue.toList()

    /** Append related tracks behind the listener's current context, like Metrolist auto-load-more. */
    fun addAutoNext(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val blocked = HashSet<String>()
        current?.track?.id?.let(blocked::add)
        userQueue.forEach { blocked.add(it.id) }
        autoNext.forEach { blocked.add(it.id) }
        autoplay.forEach { blocked.add(it.track.id) }
        forward.forEach { blocked.add(it.track.id) }
        played.toList().takeLast(15).forEach { blocked.add(it.track.id) }
        if (cursor >= 0) {
            order.drop(cursor + 1).forEach { context.getOrNull(it)?.id?.let(blocked::add) }
        }
        tracks.forEach { track ->
            if (track.id.isNotBlank() && blocked.add(track.id)) autoNext.addLast(track)
        }
    }

    fun autoNextPreview(): List<Track> = autoNext.toList()

    /** Removes a queued, context (upcoming), or autoplay item by [trackId]. */
    fun removeUpcomingById(trackId: String): Boolean {
        val fwdIdx = forward.indexOfFirst { it.track.id == trackId }
        if (fwdIdx >= 0) {
            forward.removeAt(fwdIdx)
            return true
        }
        val uqIdx = userQueue.indexOfFirst { it.id == trackId }
        if (uqIdx >= 0) {
            userQueue.removeAt(uqIdx)
            return true
        }
        val nextIdx = autoNext.indexOfFirst { it.id == trackId }
        if (nextIdx >= 0) {
            autoNext.removeAt(nextIdx)
            return true
        }
        val apIdx = autoplay.indexOfFirst { it.track.id == trackId }
        if (apIdx >= 0) {
            autoplay.removeAt(apIdx)
            ensureAutoplay()
            return true
        }
        if (cursor >= 0) {
            val remainingOrder = order.indices.firstOrNull { idx -> idx > cursor && context[order[idx]].id == trackId }
            if (remainingOrder != null) {
                order = order.filterIndexed { idx, _ -> idx != remainingOrder }
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------- moving through songs

    /**
     * Advances and returns the song to play, or null when everything has ended.
     * Pass [naturalEnd] = true when the song finished by itself so repeat-one applies.
     */
    fun next(naturalEnd: Boolean = false): QueueItem? {
        val cur = current
        if (naturalEnd && repeatMode == RepeatMode.ONE && cur != null) return cur
        if (cur != null) {
            played.addLast(cur)
            while (played.size > 50) played.removeFirst()
        }
        val nxt = consumeNext()
        current = nxt
        return nxt
    }

    private fun consumeNext(): QueueItem? {
        forward.removeFirstOrNull()?.let { item ->
            if (item.origin == Origin.CONTEXT && item.contextPos >= 0 && item.contextPos < order.size) {
                cursor = item.contextPos
            }
            return item
        }
        userQueue.removeFirstOrNull()?.let { return QueueItem(it, Origin.USER_QUEUE) }

        if (cursor >= 0 && cursor + 1 < order.size) {
            cursor++
            return QueueItem(context[order[cursor]], Origin.CONTEXT, contextPos = cursor)
        }
        if (cursor >= 0 && repeatMode == RepeatMode.ALL && order.isNotEmpty()) {
            if (shuffle) order = buildOrder(context.size, order[order.size - 1], true)
            cursor = 0
            return QueueItem(context[order[0]], Origin.CONTEXT, contextPos = 0)
        }
        autoNext.removeFirstOrNull()?.let { return QueueItem(it, Origin.AUTOPLAY) }
        if (radioModeEnabled) {
            ensureAutoplay()
            val pick = autoplay.removeFirstOrNull() ?: return null
            if (autoplay.size < cfg.refillBelow) ensureAutoplay()
            return QueueItem(pick.track, Origin.AUTOPLAY, pick)
        }
        return null
    }

    /** Goes back: restarts the current song after 3 s of playback, otherwise steps back one. */
    fun previous(positionMs: Long): QueueItem? {
        val cur = current
        if (cur != null && positionMs > 3_000L) return cur
        val prev = played.removeLastOrNull() ?: return cur
        if (cur != null) forward.addFirst(cur)
        if (prev.origin == Origin.CONTEXT && prev.contextPos >= 0 && prev.contextPos < order.size) {
            cursor = prev.contextPos
        }
        current = prev
        return prev
    }

    /** The next [n] songs, in the order [next] will return them. */
    fun lookahead(n: Int): List<QueueItem> {
        val out = ArrayList<QueueItem>()
        for (f in forward) {
            if (out.size >= n) return out
            out.add(f)
        }
        if (forward.isNotEmpty()) return out
        for (t in userQueue) {
            if (out.size >= n) return out
            out.add(QueueItem(t, Origin.USER_QUEUE))
        }
        if (cursor >= 0) {
            var c = cursor + 1
            while (c < order.size && out.size < n) {
                out.add(QueueItem(context[order[c]], Origin.CONTEXT, contextPos = c))
                c++
            }
        }
        val contextExhausted = cursor < 0 || cursor + 1 >= order.size
        val wraps = repeatMode == RepeatMode.ALL && cursor >= 0
        if (out.size < n && !wraps) {
            for (track in autoNext) {
                if (out.size >= n) break
                out.add(QueueItem(track, Origin.AUTOPLAY))
            }
        }
        if (out.size < n && contextExhausted && !wraps && radioModeEnabled) {
            ensureAutoplay()
            for (p in autoplay) {
                if (out.size >= n) break
                out.add(QueueItem(p.track, Origin.AUTOPLAY, p))
            }
        }
        return out
    }

    /** Autoplay songs already lined up, for an "Autoplay" section in the queue screen. */
    fun autoplayPreview(): List<AutoplayPick> = autoplay.toList()

    // ---------------------------------------------------------------- learning

    /** Forward the player's report; rebuilds the autoplay line-up after a strong negative. */
    fun onPlaybackEvent(e: PlaybackEvent) {
        engine.record(e)
        if (engine.consumeRefresh()) rebuildAutoplay()
    }

    fun onExplicitFeedback(trackId: String, kind: ExplicitFeedback) {
        engine.feedback(trackId, kind)
        if (kind == ExplicitFeedback.DISLIKE) {
            // Remove disliked track from pending userQueue and future context items too
            userQueue.removeAll { it.id == trackId }
            autoNext.removeAll { it.id == trackId }
            forward.removeAll { it.track.id == trackId }
        }
        if (engine.consumeRefresh()) rebuildAutoplay()
    }

    fun forceRebuildAutoplay() {
        if (!radioModeEnabled || !autoplayStarted) return
        autoplay.clear()
        ensureAutoplay()
    }

    private fun rebuildAutoplay() {
        if (!radioModeEnabled || !autoplayStarted) return
        autoplay.clear()
        ensureAutoplay()
    }

    private fun ensureAutoplay() {
        if (!radioModeEnabled) return
        if (!autoplayStarted) {
            engine.startAutoplay(anchorIds())
            autoplayStarted = true
        }
        if (autoplay.size >= cfg.refillBelow) return

        // IDs differ across providers for the same recording. Block title duplicates too.
        val excludedIds = HashSet<String>()
        val excludedTitles = HashSet<String>()
        fun block(track: Track) {
            if (track.id.isNotBlank()) excludedIds.add(track.id)
            val key = duplicateTitleKey(track.title)
            if (key.isNotBlank()) excludedTitles.add(key)
        }

        current?.let { block(it.track) }
        // Only unplayed context items are reserved. Old played tracks can re-enter
        // after the recent-history window, preventing small libraries from stalling.
        if (cursor < 0) {
            context.forEach(::block)
        } else {
            order.drop(cursor + 1).forEach { contextIndex -> context.getOrNull(contextIndex)?.let(::block) }
        }
        userQueue.forEach(::block)
        played.toList().takeLast(12).forEach { block(it.track) }
        forward.forEach { block(it.track) }
        autoplay.forEach { block(it.track) }

        var attempts = 0
        while (autoplay.size < cfg.autoplayBatch && attempts < 6) {
            val batch = engine.nextBatch(
                count = (cfg.autoplayBatch * 4).coerceAtLeast(24),
                exclude = excludedIds
            )
            if (batch.isEmpty()) break

            var accepted = 0
            for (pick in batch) {
                excludedIds.add(pick.track.id)
                val titleKey = duplicateTitleKey(pick.track.title)
                if (titleKey.isBlank() || excludedTitles.add(titleKey)) {
                    autoplay.addLast(pick)
                    accepted++
                }
            }
            if (accepted == 0) break
            attempts++
        }
    }

    private fun duplicateTitleKey(raw: String): String {
        val baseTitle = raw.trim()
            .replace(
                Regex("""\s*[\(\[]\s*(?:feat\.?|ft\.?|with)\s+[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE),
                ""
            )
            .replace(
                Regex("""\s*[-–—]\s*(?:remaster(?:ed)?|radio edit|single version|live version|acoustic version)$""", RegexOption.IGNORE_CASE),
                ""
            )
        return Normalizer.normalize(baseTitle, Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^\p{L}\p{N}]"""), "")
    }

    /** The end of the listener's own selection, which autoplay should continue from. */
    private fun anchorIds(): List<String> {
        if (cursor >= 0 && order.isNotEmpty()) return order.takeLast(5).map { context[it].id }
        val cur = current
        return if (cur != null) listOf(cur.track.id) else emptyList()
    }
}
