package com.ariful.euthopiar.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.widthIn
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.engine.StreamAcceleratorEngine
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier

private val VIDEO_CODEC_AV1_REGEX = Regex("\\bav1\\b", RegexOption.IGNORE_CASE)
private val VIDEO_CODEC_HEVC_REGEX = Regex("\\b(?:hevc|h\\.?265|x265|10bit)\\b", RegexOption.IGNORE_CASE)
private val VIDEO_CODEC_AVC_REGEX = Regex("\\b(?:h\\.?264|x264|avc)\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_ATMOS_REGEX = Regex("\\batmos\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_TRUEHD_REGEX = Regex("\\btruehd\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_DTSHD_REGEX = Regex("\\bdts[-\\s._]*hd\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_DTS_REGEX = Regex("\\bdts\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_FLAC_REGEX = Regex("\\bflac\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_EAC3_REGEX = Regex("\\b(?:eac3|e-ac-3|ddp\\d?(?:\\.\\d)?|dd\\+)\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_AC3_REGEX = Regex("\\b(?:ac3|dd5\\.1|dolby\\s*digital)\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_OPUS_REGEX = Regex("\\bopus\\b", RegexOption.IGNORE_CASE)
private val AUDIO_CODEC_AAC_REGEX = Regex("\\baac\\b", RegexOption.IGNORE_CASE)
private val FILE_SIZE_BADGE_REGEX = Regex("\\b(\\d+(?:\\.\\d+)?)\\s*(GB|MB)\\b", RegexOption.IGNORE_CASE)

private fun formatSpeedBadge(speedKbps: Long?): String? {
    if (speedKbps == null || speedKbps <= 0L) return null
    return if (speedKbps >= 1024L) {
        String.format(Locale.US, "%.1f MB/s", speedKbps / 1024.0)
    } else {
        "$speedKbps KB/s"
    }
}

private fun extractMediaBadges(source: StreamSource): List<String> {
    val meta = listOfNotNull(source.sizeLabel, source.label, source.note).joinToString(" ")
    if (meta.isBlank()) return emptyList()
    val badges = ArrayList<String>(3)
    val videoCodec = when {
        VIDEO_CODEC_AV1_REGEX.containsMatchIn(meta) -> "AV1"
        VIDEO_CODEC_HEVC_REGEX.containsMatchIn(meta) -> "HEVC"
        VIDEO_CODEC_AVC_REGEX.containsMatchIn(meta) -> "AVC"
        else -> null
    }
    if (videoCodec != null) badges.add(videoCodec)

    val audioCodec = when {
        AUDIO_CODEC_ATMOS_REGEX.containsMatchIn(meta) -> "Atmos"
        AUDIO_CODEC_TRUEHD_REGEX.containsMatchIn(meta) -> "TrueHD"
        AUDIO_CODEC_DTSHD_REGEX.containsMatchIn(meta) -> "DTS-HD"
        AUDIO_CODEC_DTS_REGEX.containsMatchIn(meta) -> "DTS"
        AUDIO_CODEC_FLAC_REGEX.containsMatchIn(meta) -> "FLAC"
        AUDIO_CODEC_EAC3_REGEX.containsMatchIn(meta) -> "EAC3"
        AUDIO_CODEC_AC3_REGEX.containsMatchIn(meta) -> "AC3"
        AUDIO_CODEC_OPUS_REGEX.containsMatchIn(meta) -> "Opus"
        AUDIO_CODEC_AAC_REGEX.containsMatchIn(meta) -> "AAC"
        else -> null
    }
    if (audioCodec != null) badges.add(audioCodec)

    val rawSize = source.sizeLabel?.trim()?.takeIf { it.isNotBlank() }
    val sizeBadge = if (rawSize != null) {
        rawSize
    } else {
        FILE_SIZE_BADGE_REGEX.find(meta)?.let { m ->
            "${m.groupValues[1]} ${m.groupValues[2].uppercase(Locale.US)}"
        }
    }
    if (!sizeBadge.isNullOrBlank()) badges.add(sizeBadge)
    return badges
}

private fun isHindiOrDualSource(source: StreamSource, tags: Set<String>): Boolean {
    if ("Hindi" in tags) return true
    val combined = "${source.audioLanguage} ${source.label}"
    return combined.contains("hindi", ignoreCase = true) ||
        combined.contains("dual", ignoreCase = true) ||
        combined.contains("multi audio", ignoreCase = true)
}



private fun serverSelectionKey(source: StreamSource): String =
    "${source.url.trim().lowercase()}::${source.audioLanguage}::${source.id}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerPickerSheet(
    target: ServerPickerTarget,
    repository: AvoRepository,
    preferredQuality: String,
    onSelectStream: (StreamSource, List<StreamSource>, List<SubtitleTrack>) -> Unit,
    onDownloadStream: (StreamSource, List<StreamSource>) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { AppPreferences(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sources by remember(target) { mutableStateOf<List<StreamSource>>(emptyList()) }
    var subtitles by remember(target) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var isFastLoading by remember(target) { mutableStateOf(true) }
    var isFullScanning by remember(target) { mutableStateOf(true) }
    var isBenchmarking by remember(target) { mutableStateOf(false) }
    var selectedLanguage by remember(target) { mutableStateOf("All") }
    var activeTypeFilter by remember(target) { mutableStateOf("All") }
    var activeQualityFilter by remember(target) { mutableStateOf("All") }
    var hideUnverifiedOrDead by remember(target) { mutableStateOf(false) }
    var preferHindiDualDefault by remember {
        mutableStateOf(prefs.getSettingBoolean("default_prefer_hindi_dual", false))
    }
    var selectedSourceKey by remember(target) { mutableStateOf<String?>(null) }
    var lastResolveError by remember(target) { mutableStateOf<String?>(null) }
    var refreshSeed by remember(target) { mutableIntStateOf(0) }
    var preloadedRefreshTick by remember(target) { mutableIntStateOf(0) }
    val multiPartPrewarmed = remember(target, refreshSeed) { ConcurrentHashMap.newKeySet<String>() }
    val launchDispatched = remember(target) { AtomicBoolean(false) }

    LaunchedEffect(target, refreshSeed) {
        val forceRefresh = refreshSeed > 0
        StreamingPlaybackCacheManager.warmCacheAsync(context)
        isFastLoading = sources.isEmpty() || forceRefresh
        isFullScanning = true
        isBenchmarking = false
        lastResolveError = null
        if (forceRefresh) {
            sources = emptyList()
            subtitles = emptyList()
            selectedSourceKey = null
        }
        val isAnimeSheetTarget = AvoRepository.isLikelyAnimeTarget(
            target.item.genreIds,
            target.item.originalLanguage,
            target.item.title
        )
        val probedByUrl = ConcurrentHashMap<String, StreamSource>()
        val probedOrInFlight = ConcurrentHashMap.newKeySet<String>()

        fun triggerTopMultiPartWarmup(candidateList: List<StreamSource>, maxTargets: Int = 2) {
            candidateList.asSequence()
                .filter {
                    !isP2pSource(it) &&
                        it.url.startsWith("http", true) &&
                        !it.url.startsWith("stremio-lazy://", true) &&
                        it.isReachable != false &&
                        !PlayerPlaybackNetworking.isStreamUrlLikelyExpired(it.url)
                }
                .take(maxTargets)
                .forEachIndexed { rankIdx, topSrc ->
                    val key = topSrc.url.trim()
                    if (multiPartPrewarmed.add(key)) {
                        if (rankIdx == 0) {
                            StreamAcceleratorEngine.prewarmSelectedClickAsync(
                                context = context,
                                rawUrl = topSrc.url,
                                headers = topSrc.headers,
                                isHeavyHint = StreamAcceleratorEngine.isHeavyLink(topSrc),
                                resumeMs = target.effectiveInitialTimeMs,
                                onComplete = { ok ->
                                    if (ok) preloadedRefreshTick++
                                }
                            )
                        } else {
                            StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                                context = context,
                                rawUrl = topSrc.url,
                                headers = topSrc.headers,
                                isHeavyHint = StreamAcceleratorEngine.isHeavyLink(topSrc),
                                resumeMs = target.effectiveInitialTimeMs,
                                onComplete = { ok ->
                                    if (ok) preloadedRefreshTick++
                                }
                            )
                        }
                    }
                }
        }

        fun mergeAndSort(rawList: List<StreamSource>): List<StreamSource> {
            val merged = rawList.filter { !isP2pSource(it) && !isBlockedDeadProvider(it) }
                .distinctBy { "${it.url.trim().lowercase()}::${it.audioLanguage}" }
                .map { src -> probedByUrl[src.url.trim()] ?: src }
            val sortLang = if (selectedLanguage == "All" && preferHindiDualDefault) "Hindi" else selectedLanguage
            return sortSourcesLikeWebsite(merged, target.item.title, sortLang, preferredQuality)
        }

        val latestRawRef = AtomicReference<List<StreamSource>>(emptyList())
        val sortFlushSignal = Channel<Unit>(Channel.CONFLATED)
        val firstBatchPublished = AtomicBoolean(false)

        try {
            coroutineScope {
                val processorJob = launch(Dispatchers.Default) {
                    var lastFlushAt = 0L
                    for (_sig in sortFlushSignal) {
                        val isFirst = !firstBatchPublished.get()
                        if (!isFirst) {
                            val sinceLast = System.currentTimeMillis() - lastFlushAt
                            if (sinceLast < 180L) {
                                kotlinx.coroutines.delay(180L - sinceLast)
                            }
                            while (sortFlushSignal.tryReceive().isSuccess) {
                                // Drain coalesced notifications so heavy sort runs once per window
                            }
                        }
                        val snapshot = latestRawRef.get()
                        if (snapshot.isEmpty()) continue
                        val sorted = mergeAndSort(snapshot)
                        lastFlushAt = System.currentTimeMillis()
                        firstBatchPublished.set(true)
                        withContext(Dispatchers.Main) {
                            sources = sorted
                            isFastLoading = false
                            if (selectedSourceKey == null && sorted.isNotEmpty()) {
                                selectedSourceKey = serverSelectionKey(sorted.first())
                            }
                        }
                        // Defer multi-MB prewarming while scrapers are actively fetching unless a fast direct server is already verified live
                        val verifiedLive = sorted.filter { it.isReachable == true && isFastDirectShowcaseSource(it) }
                        if (verifiedLive.isNotEmpty()) {
                            triggerTopMultiPartWarmup(verifiedLive, maxTargets = 1)
                        }
                        val toProbeNow = sorted.filter {
                            it.url.startsWith("http", true) &&
                                !it.url.startsWith("stremio-lazy://", true) &&
                                it.isReachable == null &&
                                probedOrInFlight.add(it.url.trim())
                        }.take(16)
                        if (toProbeNow.isNotEmpty()) {
                            launch(Dispatchers.IO) {
                                withContext(Dispatchers.Main) { isBenchmarking = true }
                                try {
                                    val probed = benchmarkServerSources(toProbeNow)
                                    probed.forEach { p ->
                                        probedByUrl[p.url.trim()] = p
                                    }
                                    sortFlushSignal.trySend(Unit)
                                } finally {
                                    withContext(Dispatchers.Main) { isBenchmarking = false }
                                }
                            }
                        }
                    }
                }

                repository.resolveStreamsProgressive(target, forceRefresh = forceRefresh).collect { batch ->
                    val filteredBatch = batch.sources.filter {
                        !isP2pSource(it) &&
                            !isBlockedDeadProvider(it) &&
                            AvoRepository.isAllowedStreamLanguage(it, isAnimeSheetTarget, target.item.originalLanguage)
                    }
                    if (filteredBatch.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                        if (filteredBatch.isNotEmpty()) {
                            latestRawRef.set(filteredBatch)
                            isFastLoading = false
                            sortFlushSignal.trySend(Unit)
                        }
                        if (batch.subtitles.isNotEmpty()) {
                            subtitles = batch.subtitles
                        }
                    }
                }
                sortFlushSignal.close()
                processorJob.join()
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Throwable) {
            lastResolveError = e.message?.takeIf { it.isNotBlank() }?.take(140)
                ?: "Unable to reach streaming providers."
        } finally {
            sortFlushSignal.close()
        }
        isFastLoading = false
        isFullScanning = false
        val remainingUnprobed = sources.filter {
            it.url.startsWith("http", true) &&
                !it.url.startsWith("stremio-lazy://", true) &&
                it.isReachable == null &&
                probedOrInFlight.add(it.url.trim())
        }.take(32)
        if (remainingUnprobed.isNotEmpty()) {
            isBenchmarking = true
            try {
                remainingUnprobed.chunked(16).forEach { chunk ->
                    val probed = benchmarkServerSources(chunk)
                    probed.forEach { p -> probedByUrl[p.url.trim()] = p }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
            } finally {
                isBenchmarking = false
            }
        }
        val finalRaw = latestRawRef.get().ifEmpty { sources }
        if (finalRaw.isNotEmpty() && (remainingUnprobed.isNotEmpty() || probedByUrl.isNotEmpty())) {
            val mergedFinal = withContext(Dispatchers.Default) {
                mergeAndSort(finalRaw)
            }
            sources = mergedFinal
            if (selectedSourceKey == null && mergedFinal.isNotEmpty()) {
                selectedSourceKey = serverSelectionKey(mergedFinal.first())
            }
            triggerTopMultiPartWarmup(
                mergedFinal.filter { it.isReachable == true }.ifEmpty { mergedFinal },
                maxTargets = 2
            )
        }
    }

    val sourceLanguageTags = remember(sources) {
        sources.associate { src ->
            serverSelectionKey(src) to websiteLanguageTags(src.audioLanguage + " " + src.label)
        }
    }
    val languageCounts = remember(sources, sourceLanguageTags) {
        val counts = linkedMapOf<String, Int>()
        val tags = listOf("Hindi", "Bengali", "English", "Dual Audio")
        tags.forEach { tag ->
            val count = sources.count { source ->
                val lTags = sourceLanguageTags[serverSelectionKey(source)].orEmpty()
                if (tag == "Dual Audio") {
                    (source.audioLanguage.contains("dual", true) || source.audioLanguage.contains("/", true) || source.label.contains("dual", true)) &&
                        ("Hindi" in lTags || "Bengali" in lTags)
                } else {
                    tag in lTags
                }
            }
            if (count > 0) counts[tag] = count
        }
        counts
    }
    val hasAnyVerifiedLive = remember(sources) {
        sources.any { src -> src.isReachable == true }
    }
    val hiddenUnverifiedOrDeadCount = remember(sources, hasAnyVerifiedLive) {
        if (hasAnyVerifiedLive) sources.count { src -> src.isReachable != true }
        else sources.count { src -> src.isReachable == false }
    }
    val filteredSources = remember(
        sources,
        sourceLanguageTags,
        selectedLanguage,
        activeTypeFilter,
        activeQualityFilter,
        preferredQuality,
        hideUnverifiedOrDead,
        preferHindiDualDefault
    ) {
        val matchingCriteria = sources.filter { src ->
            if (isP2pSource(src) || isBlockedDeadProvider(src)) return@filter false
            val lTags = sourceLanguageTags[serverSelectionKey(src)].orEmpty()
            val langOk = when (selectedLanguage) {
                "All" -> true
                "Dual Audio" -> (src.audioLanguage.contains("dual", true) || src.audioLanguage.contains("/", true) || src.label.contains("dual", true)) &&
                    ("Hindi" in lTags || "Bengali" in lTags)
                else -> selectedLanguage in lTags
            }
            val type = websiteSourceType(src)
            val typeOk = when (activeTypeFilter) {
                "All" -> true
                "Fast Direct" -> isFastDirectShowcaseSource(src) || isDirectMp4Source(src) || type == "Direct"
                "Verified" -> src.isReachable == true || (src.isVerified && src.isDirectPlayable)
                else -> type == activeTypeFilter
            }
            val q = src.quality.uppercase()
            val qualityOk = when (activeQualityFilter) {
                "4K" -> q.contains("4K") || q.contains("2160")
                "1080p" -> q.contains("1080") || q.contains("FHD")
                "720p" -> q.contains("720")
                "480p" -> q.contains("480") || q.contains("SD")
                else -> true
            }
            langOk && typeOk && qualityOk
        }.distinctBy { "${it.url.trim().lowercase()}::${it.audioLanguage}" }
        val healthFiltered = if (hideUnverifiedOrDead) {
            val liveOnly = matchingCriteria.filter { it.isReachable == true }
            if (liveOnly.isNotEmpty()) liveOnly
            else matchingCriteria.filter { it.isReachable != false }.ifEmpty { matchingCriteria }
        } else {
            matchingCriteria.filter { it.isReachable != false }.ifEmpty { matchingCriteria }
        }
        val effectiveSortLang = when {
            selectedLanguage != "All" -> selectedLanguage
            preferHindiDualDefault -> "Hindi"
            else -> "All"
        }
        val ranked = if (effectiveSortLang == "All") healthFiltered
        else sortSourcesLikeWebsite(healthFiltered, target.item.title, effectiveSortLang, preferredQuality)
        if (preferHindiDualDefault && selectedLanguage == "All") {
            ranked.sortedByDescending { src ->
                isHindiOrDualSource(src, sourceLanguageTags[serverSelectionKey(src)].orEmpty())
            }
        } else {
            ranked
        }
    }

    val activeSelectedSource = remember(filteredSources, selectedSourceKey) {
        filteredSources.firstOrNull { serverSelectionKey(it) == selectedSourceKey }
            ?: filteredSources.firstOrNull()
    }

    // Mockup Obsidian-Violet color palette
    val sheetBg = Color(0xFF12111D)
    val cardBg = Color(0xFF1C1B2A)
    val cardBorder = Color(0xFF2B2A3E)
    val violetStart = Color(0xFF7C3AED)
    val violetEnd = Color(0xFF9333EA)
    val violetAccent = Color(0xFF8B5CF6)
    val violetLight = Color(0xFFA855F7)
    val violetGradient = remember { Brush.horizontalGradient(listOf(violetStart, violetEnd)) }
    val subtleText = Color(0xFF9CA3AF)

    val fastestLatencyMs = remember(filteredSources) {
        filteredSources.mapNotNull { it.responseMs ?: it.pingMs }.filter { it > 0L }.minOrNull()
    }
    val bestQualityLabel = remember(filteredSources) {
        if (filteredSources.isEmpty()) {
            "—"
        } else {
            val bestRank = filteredSources.maxOfOrNull { websiteQualityRank(it.quality) } ?: 2
            when {
                bestRank >= 4 -> "4K"
                bestRank == 3 -> "1080p"
                bestRank == 2 -> "720p"
                else -> "480p"
            }
        }
    }
    val healthLabel = remember(filteredSources, fastestLatencyMs, isFullScanning, lastResolveError) {
        val reachableCount = filteredSources.count { it.isReachable == true }
        val ms = fastestLatencyMs
        when {
            filteredSources.isEmpty() && isFullScanning -> "Scanning"
            filteredSources.isEmpty() && lastResolveError != null -> "Error"
            filteredSources.isEmpty() -> "Offline"
            (ms != null && ms <= 120L) || reachableCount >= 2 || filteredSources.any(::isFastDirectShowcaseSource) -> "Excellent"
            reachableCount >= 1 || (ms != null && ms <= 250L) -> "Good"
            else -> "Stable"
        }
    }
    val healthColor = when (healthLabel) {
        "Excellent", "Good" -> Color(0xFF22C55E)
        "Stable" -> Color(0xFFFACC15)
        "Offline" -> Color(0xFFF59E0B)
        "Error" -> Color(0xFFEF4444)
        else -> subtleText
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF4A495C))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row matching mockup: Purple gradient server rack icon + "Server Selection" + Subtitle + Compact action controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(violetGradient),
                    contentAlignment = Alignment.Center
                ) {
                    StackedServerIcon(
                        color = Color.White,
                        holeColor = violetStart,
                        sizeDp = 21.dp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Server Selection",
                        color = Color.White,
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleDisplay = when {
                        isFastLoading && sources.isEmpty() -> "Finding fastest servers..."
                        else -> "Tap a server to select & play"
                    }
                    Text(
                        text = subtitleDisplay,
                        color = subtleText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeSelectedSource != null) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.dp, cardBorder, CircleShape)
                                .clickable { onDownloadStream(activeSelectedSource, sources) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = "Download Selected Server",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.dp, cardBorder, CircleShape)
                            .clickable {
                                repository.resetAllProviderCooldowns()
                                hideUnverifiedOrDead = false
                                lastResolveError = null
                                refreshSeed++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh Servers",
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.dp, cardBorder, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Compact Filter Pills Strip (Hindi/Dual default toggle + Audio + Source Engine + Quality)
            if (sources.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "default-hindi-dual") {
                        PickerFilterChip(
                            label = if (preferHindiDualDefault) "★ Hindi/Dual Default" else "Hindi/Dual Default",
                            active = preferHindiDualDefault,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            activeColor = Color(0xFF059669),
                            onClick = {
                                val next = !preferHindiDualDefault
                                preferHindiDualDefault = next
                                prefs.setSettingBoolean("default_prefer_hindi_dual", next)
                                selectedSourceKey = null
                            }
                        )
                    }
                    if (languageCounts.isNotEmpty()) {
                        item(key = "lang-all") {
                            val active = selectedLanguage == "All"
                            PickerFilterChip(
                                label = "All (${sources.size})",
                                active = active,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                activeColor = violetStart,
                                onClick = { selectedLanguage = "All" }
                            )
                        }
                        items(languageCounts.entries.toList(), key = { "lang-${it.key}" }) { (lang, count) ->
                            val active = selectedLanguage == lang
                            val displayLabel = if (lang == "Dual Audio") "Dual" else lang
                            PickerFilterChip(
                                label = "$displayLabel ($count)",
                                active = active,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                activeColor = violetStart,
                                onClick = { selectedLanguage = if (active) "All" else lang }
                            )
                        }
                    }
                    items(listOf("Euthopiar", "Fast Direct", "Nuvio", "Stremio"), key = { "type-$it" }) { typeFilter ->
                        val active = activeTypeFilter == typeFilter
                        PickerFilterChip(
                            label = typeFilter,
                            active = active,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            activeColor = violetStart,
                            onClick = { activeTypeFilter = if (active) "All" else typeFilter }
                        )
                    }
                    items(listOf("4K", "1080p", "720p"), key = { "qual-$it" }) { qFilter ->
                        val active = activeQualityFilter == qFilter
                        PickerFilterChip(
                            label = qFilter,
                            active = active,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            activeColor = violetStart,
                            onClick = { activeQualityFilter = if (active) "All" else qFilter }
                        )
                    }
                }
            }

            // Optional Subtle Scan / Subtitle / Unverified-Dead Filter Status Line
            if (isFastLoading || isFullScanning || isBenchmarking || subtitles.isNotEmpty() || hiddenUnverifiedOrDeadCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (isFastLoading || isFullScanning || isBenchmarking) {
                            Material3ExpressiveLoader(size = 15.dp, color = violetLight)
                            Text(
                                text = when {
                                    sources.isEmpty() -> "Scanning fast direct servers..."
                                    isBenchmarking -> "Testing ping, speed & preloading..."
                                    else -> "Loading remaining servers..."
                                },
                                color = subtleText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "${filteredSources.size} ${if (hideUnverifiedOrDead && hasAnyVerifiedLive) "verified " else ""}server${if (filteredSources.size == 1) "" else "s"} · Tap to select",
                                color = subtleText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hiddenUnverifiedOrDeadCount > 0) {
                            Text(
                                text = if (hideUnverifiedOrDead) "+$hiddenUnverifiedOrDeadCount hidden" else "Verified only",
                                color = violetLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { hideUnverifiedOrDead = !hideUnverifiedOrDead }
                            )
                        }
                        if (subtitles.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.Subtitles, null, tint = subtleText, modifier = Modifier.size(13.dp))
                                Text(text = "${subtitles.size}", color = subtleText, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Server List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 170.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                if (isFastLoading && sources.isEmpty()) {
                    item(key = "m3FastLoader") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Material3ExpressiveLoader(size = 38.dp, color = violetAccent)
                            Text(
                                text = "Finding fastest direct servers...",
                                color = subtleText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    items(3) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(66.dp))
                    }
                } else if (filteredSources.isEmpty() && !isFullScanning) {
                    item(key = "noServers") {
                        val healthSummary = remember(sources.size, refreshSeed, isFullScanning) {
                            AvoRepository.nuvioEngine().getScraperHealthSummary()
                        }
                        val emptyTitle = when {
                            sources.isNotEmpty() -> "No servers match your filters."
                            lastResolveError != null -> "Couldn't load servers."
                            else -> "No playable servers found."
                        }
                        val emptyBody = when {
                            sources.isNotEmpty() -> "Reset filters to show all ${sources.size} available servers."
                            lastResolveError != null -> "$lastResolveError\nCheck your connection or retry all providers."
                            healthSummary.quarantinedCount > 0 ->
                                "${healthSummary.quarantinedCount} scrapers were temporarily paused after errors. Tap Retry to clear cooldowns and re-scan."
                            else -> "Providers returned no streams for this title right now. Check internet/DNS settings or tap Retry All Providers."
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = emptyTitle,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = emptyBody,
                                color = subtleText,
                                fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(violetGradient)
                                    .clickable {
                                        selectedLanguage = "All"
                                        activeTypeFilter = "All"
                                        activeQualityFilter = "All"
                                        hideUnverifiedOrDead = false
                                        lastResolveError = null
                                        repository.resetAllProviderCooldowns()
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Retry All Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    itemsIndexed(filteredSources, key = { _, it -> serverSelectionKey(it) }) { idx, src ->
                        val itemKey = serverSelectionKey(src)
                        val isSelected = activeSelectedSource != null && serverSelectionKey(activeSelectedSource) == itemKey
                        ServerSourceCard(
                            source = src,
                            index = idx,
                            isSelected = isSelected,
                            preloadedTick = preloadedRefreshTick,
                            onClick = {
                                if (!isP2pSource(src) && src.url.startsWith("http", true) && !src.url.startsWith("stremio-lazy://", true)) {
                                    StreamAcceleratorEngine.prewarmSelectedClickAsync(
                                        context = context,
                                        rawUrl = src.url,
                                        headers = src.headers,
                                        isHeavyHint = StreamAcceleratorEngine.isHeavyLink(src),
                                        resumeMs = target.effectiveInitialTimeMs,
                                        onComplete = { ok ->
                                            if (ok) preloadedRefreshTick++
                                        }
                                    )
                                }
                                if (isSelected) {
                                    if (launchDispatched.compareAndSet(false, true)) {
                                        onSelectStream(src, sources, subtitles)
                                    }
                                } else {
                                    selectedSourceKey = itemKey
                                }
                            }
                        )
                    }
                }
            }

            // 3-Column Summary Telemetry Box (Server Health | Best Quality | Fastest Response)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF22C55E),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Column {
                        Text("Server Health", color = subtleText, fontSize = 10.sp, maxLines = 1)
                        Text(healthLabel, color = healthColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                Box(modifier = Modifier.width(1.dp).height(26.dp).background(cardBorder))

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PurpleDiamondIcon(color = violetLight, sizeDp = 19.dp)
                    Spacer(Modifier.width(7.dp))
                    Column {
                        Text("Best Quality", color = subtleText, fontSize = 10.sp, maxLines = 1)
                        Text(bestQualityLabel, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                Box(modifier = Modifier.width(1.dp).height(26.dp).background(cardBorder))

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = Color(0xFFFACC15),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Column {
                        Text("Fastest Response", color = subtleText, fontSize = 10.sp, maxLines = 1)
                        val fastestText = when {
                            fastestLatencyMs != null -> "$fastestLatencyMs ms"
                            isFullScanning || filteredSources.isNotEmpty() -> "Ready"
                            else -> "—"
                        }
                        val fastestColor = when {
                            fastestLatencyMs != null || filteredSources.isNotEmpty() -> Color(0xFF22C55E)
                            else -> subtleText
                        }
                        Text(
                            text = fastestText,
                            color = fastestColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Primary Full-Width Purple Gradient CTA Button
            val playEnabled = activeSelectedSource != null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .alpha(if (playEnabled) 1f else 0.55f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(violetGradient)
                    .clickable(enabled = playEnabled) {
                        val chosen = activeSelectedSource ?: return@clickable
                        if (!isP2pSource(chosen) && chosen.url.startsWith("http", true) && !chosen.url.startsWith("stremio-lazy://", true)) {
                            StreamAcceleratorEngine.prewarmSelectedClickAsync(
                                context = context,
                                rawUrl = chosen.url,
                                headers = chosen.headers,
                                isHeavyHint = StreamAcceleratorEngine.isHeavyLink(chosen),
                                resumeMs = target.effectiveInitialTimeMs
                            )
                        }
                        if (launchDispatched.compareAndSet(false, true)) {
                            onSelectStream(chosen, sources, subtitles)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Play with Selected Server",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerFilterChip(
    label: String,
    active: Boolean,
    cardBg: Color,
    cardBorder: Color,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(27.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active) activeColor else cardBg)
            .border(1.dp, if (active) Color(0xFFA855F7) else cardBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color.White else Color(0xFFD1D5DB),
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun StackedServerIcon(
    color: Color,
    holeColor: Color,
    sizeDp: Dp
) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val barH = h * 0.24f
        val gap = h * 0.14f
        val corner = CornerRadius(barH * 0.35f, barH * 0.35f)
        for (i in 0..2) {
            val top = i * (barH + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, top),
                size = Size(w, barH),
                cornerRadius = corner
            )
            val dotR = barH * 0.18f
            drawCircle(
                color = holeColor,
                radius = dotR,
                center = Offset(w * 0.20f, top + barH * 0.5f)
            )
            drawCircle(
                color = holeColor,
                radius = dotR,
                center = Offset(w * 0.36f, top + barH * 0.5f)
            )
        }
    }
}

@Composable
private fun OutlinedPlayTriangleIcon(
    color: Color,
    sizeDp: Dp
) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.50f)
            lineTo(w * 0.22f, h * 0.88f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = w * 0.11f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun PurpleDiamondIcon(
    color: Color,
    sizeDp: Dp
) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * 0.26f, h * 0.16f)
            lineTo(w * 0.74f, h * 0.16f)
            lineTo(w * 0.94f, h * 0.42f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.06f, h * 0.42f)
            close()
        }
        drawPath(outer, color = color.copy(alpha = 0.28f))
        drawPath(
            outer,
            color = color,
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(color, Offset(w * 0.08f, h * 0.42f), Offset(w * 0.92f, h * 0.42f), strokeWidth = w * 0.075f)
        drawLine(color, Offset(w * 0.34f, h * 0.16f), Offset(w * 0.50f, h * 0.86f), strokeWidth = w * 0.065f)
        drawLine(color, Offset(w * 0.66f, h * 0.16f), Offset(w * 0.50f, h * 0.86f), strokeWidth = w * 0.065f)
    }
}

@Composable
private fun SignalStrengthBars(
    latencyMs: Long?,
    isReachable: Boolean?,
    isFastPriority: Boolean
) {
    val activeBars = when {
        isReachable == false -> 1
        latencyMs != null && latencyMs <= 80L -> 4
        latencyMs != null && latencyMs <= 160L -> 3
        latencyMs != null -> 2
        isFastPriority -> 4
        else -> 3
    }
    val activeColor = when {
        isReachable == false -> Color(0xFFF87171)
        latencyMs != null && latencyMs <= 80L -> Color(0xFF22C55E)
        latencyMs != null && latencyMs <= 160L -> Color(0xFFF59E0B)
        latencyMs != null -> Color(0xFFE2E8F0)
        isFastPriority -> Color(0xFF22C55E)
        else -> Color(0xFF94A3B8)
    }
    val inactiveColor = Color(0xFF3A394C)

    Canvas(modifier = Modifier.width(17.dp).height(13.dp)) {
        val barWidth = size.width / 6.2f
        val gap = (size.width - (barWidth * 4f)) / 3f
        val heights = floatArrayOf(0.32f, 0.54f, 0.76f, 1.0f)
        for (i in 0..3) {
            val bh = size.height * heights[i]
            val x = i * (barWidth + gap)
            val y = size.height - bh
            drawRoundRect(
                color = if (i < activeBars) activeColor else inactiveColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)
            )
        }
    }
}

@Composable
private fun ServerSourceCard(
    source: StreamSource,
    index: Int = 0,
    isSelected: Boolean = false,
    preloadedTick: Int = 0,
    onClick: () -> Unit
) {
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.985f)
    val isShowcase = remember(source.url, source.providerName, source.id) {
        isFastDirectShowcaseSource(source)
    }
    val isDirectMp4 = remember(source.url, source.format) {
        isDirectMp4Source(source)
    }
    val srcType = remember(source.id, source.format, source.providerName) {
        websiteSourceType(source)
    }
    val isEuthopiar = remember(source.url, source.providerName, source.id) {
        isEuthopiarSource(source)
    }
    val providerDisplayName = remember(source.providerName, source.id, source.label, source.url, isEuthopiar) {
        when {
            isPlavioHdSource(source) -> "PALVIO HD"
            isEuthopiar && !source.providerName.contains("Euthopiar", ignoreCase = true) ->
                "Euthopiar (${source.providerName.ifBlank { "Core" }})"
            else -> source.providerName.ifBlank { source.label.ifBlank { "Direct Server" } }
        }
    }
    val isPartCached = remember(source.url, preloadedTick) {
        StreamingPlaybackCacheManager.hasPreloadedParts(source.url)
    }

    val qualityShortBadge = remember(source.quality) {
        val u = source.quality.uppercase()
        when {
            u.contains("4K") || u.contains("2160") -> "4K"
            u.contains("1080") || u.contains("FHD") -> "HD"
            u.contains("720") -> "HD"
            u.contains("480") || u.contains("360") -> "SD"
            else -> "HD"
        }
    }
    val resolutionText = remember(source.quality) {
        val u = source.quality.uppercase()
        when {
            u.contains("4K") || u.contains("2160") -> "4K"
            u.contains("1080") || u.contains("FHD") -> "1080p"
            u.contains("720") -> "720p"
            u.contains("480") -> "480p"
            u.contains("360") -> "360p"
            else -> "1080p"
        }
    }
    val speedDescriptor = remember(source.isReachable, isShowcase, isPartCached, isDirectMp4, source.pingMs, source.responseMs, resolutionText) {
        val ms = source.responseMs ?: source.pingMs
        when {
            source.isReachable == false -> "Offline Mirror"
            isPartCached -> "Instant Ready"
            ms != null && ms <= 120L -> "Ultra Fast"
            ms != null && ms <= 350L -> "Fast"
            ms != null && ms <= 800L -> "Moderate"
            ms != null -> "Slow"
            resolutionText == "480p" || resolutionText == "360p" -> "Low Data"
            isDirectMp4 || isShowcase -> "Direct"
            else -> "Stable"
        }
    }
    val langSuffix = remember(source.audioLanguage) {
        val lang = source.audioLanguage.trim()
        if (lang.isBlank() || lang.equals("Original", true)) "" else " • $lang"
    }
    val mediaBadges = remember(source.sizeLabel, source.label, source.note) {
        extractMediaBadges(source)
    }
    val subtitleLine = remember(resolutionText, speedDescriptor, langSuffix) {
        "$resolutionText • $speedDescriptor$langSuffix"
    }

    val measuredMs = source.responseMs ?: source.pingMs
    val speedLabel = remember(source.speedKbps) { formatSpeedBadge(source.speedKbps) }
    val latencyLabel = when {
        source.isReachable == false -> "Offline"
        measuredMs != null -> "$measuredMs ms"
        isPartCached -> "Ready"
        isShowcase -> "Checking"
        else -> "Unverified"
    }
    val latencyColor = when {
        source.isReachable == false -> Color(0xFFF87171)
        measuredMs != null && measuredMs <= 120L -> Color(0xFF22C55E)
        measuredMs != null && measuredMs <= 350L -> Color(0xFFFACC15)
        measuredMs != null -> Color(0xFFE2E8F0)
        isPartCached -> Color(0xFF22C55E)
        else -> Color(0xFF9CA3AF)
    }

    val iconKind = remember(isShowcase, isDirectMp4, srcType, isEuthopiar, index) {
        when {
            isEuthopiar -> 0 // Luminous violet Euthopiar icon
            isShowcase && (index == 0 || isPlavioHdSource(source)) -> 0 // Violet Play triangle outline
            isDirectMp4 || source.providerName.contains("mirror", true) || source.providerName.contains("cloud", true) -> 1 // Sky-blue CloudDownload
            srcType == "Nuvio" -> 2 // Coral/Red Lightning Bolt
            srcType == "Stremio" -> 3 // Cyan Globe
            srcType == "CloudStream" -> 4 // Magenta Stacked Server
            else -> when (index % 5) {
                0 -> 0
                1 -> 1
                2 -> 2
                3 -> 3
                else -> 4
            }
        }
    }

    val shape = RoundedCornerShape(14.dp)
    val selectedGradient = remember {
        Brush.horizontalGradient(listOf(Color(0xFF241645), Color(0xFF1A1432)))
    }
    val unselectedBg = Color(0xFF1C1B2A)
    val cardBorderColor = when {
        isSelected -> Color(0xFF8B5CF6)
        source.isReachable == false -> Color(0xFFF87171).copy(alpha = 0.45f)
        else -> Color(0xFF29283B)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .then(tapMod)
            .clip(shape)
            .clipToBounds()
            .then(
                if (isSelected) Modifier.background(selectedGradient)
                else Modifier.background(unselectedBg)
            )
            .border(if (isSelected) 1.5.dp else 1.dp, cardBorderColor, shape)
    ) {
        // Top-Right Purple Corner Ribbon with White Star on Selected Card (exact mockup match)
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(34.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cornerPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(cornerPath, color = Color(0xFF8B5CF6))
                }
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Selected Server",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .size(11.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Colored Provider / Type Icon matching screenshot rows
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                when (iconKind) {
                    0 -> OutlinedPlayTriangleIcon(color = Color(0xFF8B5CF6), sizeDp = 24.dp)
                    1 -> Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(26.dp)
                    )
                    2 -> Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = Color(0xFFF43F5E),
                        modifier = Modifier.size(27.dp)
                    )
                    3 -> Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = Color(0xFF0EA5E9),
                        modifier = Modifier.size(25.dp)
                    )
                    else -> StackedServerIcon(
                        color = Color(0xFFD946EF),
                        holeColor = if (isSelected) Color(0xFF20153C) else unselectedBg,
                        sizeDp = 22.dp
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            // Center Column: Provider Name + HD/4K Pill & Clean Subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = providerDisplayName,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isEuthopiar) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF7C3AED).copy(alpha = 0.32f))
                                .border(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Euthopiar",
                                color = Color(0xFFC4B5FD),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSelected) Color(0xFF7C3AED) else Color(0xFF2E2D40))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = qualityShortBadge,
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (isPartCached) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                        )
                    }
                }

                Text(
                    text = subtitleLine,
                    color = Color(0xFF9CA3AF),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (mediaBadges.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        mediaBadges.forEach { badge ->
                            val isSize = badge.endsWith("GB", true) || badge.endsWith("MB", true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (isSize) Color(0xFF1F2937) else Color(0xFF2A2442))
                                    .border(
                                        0.75.dp,
                                        if (isSize) Color(0xFF374151) else Color(0xFF4C3E7A),
                                        RoundedCornerShape(5.dp)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = badge,
                                    color = if (isSize) Color(0xFFCBD5E1) else Color(0xFFD8B4FE),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            // Vertical Divider matching mockup
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(Color(0xFF2D2C3F))
            )

            Spacer(Modifier.width(8.dp))

            // Right Signal Bars + Real-time Ping/Speed + Radio Circle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                SignalStrengthBars(
                    latencyMs = measuredMs,
                    isReachable = source.isReachable,
                    isFastPriority = isShowcase || isPartCached
                )

                Column(
                    modifier = Modifier.widthIn(min = 54.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = latencyLabel,
                        color = latencyColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (speedLabel != null) {
                        Text(
                            text = speedLabel,
                            color = if ((source.speedKbps ?: 0L) >= 1024L) Color(0xFF4ADE80) else Color(0xFF94A3B8),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) Color(0xFF3E1E78) else Color.Transparent)
                        .border(
                            width = if (isSelected) 2.dp else 1.5.dp,
                            color = if (isSelected) Color(0xFF8B5CF6) else Color(0xFF64748B),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }
        }
    }
}



