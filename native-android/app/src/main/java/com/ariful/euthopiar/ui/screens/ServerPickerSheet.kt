package com.ariful.euthopiar.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
private val FILE_SIZE_BADGE_REGEX = Regex("\\b(\\d+(?:\\.\\d+)?)\\s*(GB|MB)\\b", RegexOption.IGNORE_CASE)

private fun formatSpeedBadge(speedKbps: Long?): String? {
    if (speedKbps == null || speedKbps <= 0L) return null
    return if (speedKbps >= 1024L) {
        String.format(Locale.US, "%.1f MB/s", speedKbps / 1024.0)
    } else {
        "$speedKbps KB/s"
    }
}

private fun extractCompactBadges(source: StreamSource): List<Pair<String, Color>> {
    val meta = listOfNotNull(source.sizeLabel, source.label, source.note).joinToString(" ")
    val out = ArrayList<Pair<String, Color>>(3)
    val fmt = source.format.lowercase(Locale.US)
    val lowUrl = source.url.lowercase(Locale.US)
    val formatTag = when {
        fmt == "hls" || lowUrl.contains(".m3u8") -> "HLS"
        fmt == "dash" || lowUrl.contains(".mpd") -> "DASH"
        fmt == "mkv" || lowUrl.contains(".mkv") -> "MKV"
        else -> "MP4"
    }
    out.add(formatTag to Color(0xFF94A3B8))

    val videoCodec = when {
        VIDEO_CODEC_AV1_REGEX.containsMatchIn(meta) -> "AV1"
        VIDEO_CODEC_HEVC_REGEX.containsMatchIn(meta) -> "HEVC"
        VIDEO_CODEC_AVC_REGEX.containsMatchIn(meta) -> "H264"
        else -> null
    }
    if (videoCodec != null) out.add(videoCodec to Color(0xFFC084FC))

    val rawSize = source.sizeLabel?.trim()?.takeIf { it.isNotBlank() }
        ?: FILE_SIZE_BADGE_REGEX.find(meta)?.let { m ->
            "${m.groupValues[1]} ${m.groupValues[2].uppercase(Locale.US)}"
        }
    if (!rawSize.isNullOrBlank()) out.add(rawSize to Color(0xFFCBD5E1))
    return out
}

private fun isHindiOrDualSource(source: StreamSource, tags: Set<String>): Boolean {
    if ("Hindi" in tags) return true
    val combined = "${source.audioLanguage} ${source.label} ${source.providerName} ${source.note.orEmpty()}"
    return combined.contains("hindi", ignoreCase = true) ||
        combined.contains("dual", ignoreCase = true) ||
        combined.contains("multi audio", ignoreCase = true) ||
        combined.contains("hin-eng", ignoreCase = true) ||
        combined.contains("eng-hin", ignoreCase = true)
}

private fun serverSelectionKey(source: StreamSource): String =
    "${source.url.trim().lowercase(Locale.US)}::${source.audioLanguage}::${source.id}"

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
    var verifiedOnly by remember(target) { mutableStateOf(false) }
    var searchVisible by remember(target) { mutableStateOf(false) }
    var searchQuery by remember(target) { mutableStateOf("") }
    // Default Hindi/Dual priority to TRUE so Doraemon, anime, Bollywood, and dubbed titles always float Hindi to the top
    var preferHindiDualDefault by remember {
        mutableStateOf(prefs.getSettingBoolean("default_prefer_hindi_dual", true))
    }
    var launchingSourceKey by remember(target) { mutableStateOf<String?>(null) }
    var lastResolveError by remember(target) { mutableStateOf<String?>(null) }
    var refreshSeed by remember(target) { mutableIntStateOf(0) }
    var preloadedRefreshTick by remember(target) { mutableIntStateOf(0) }
    var scanSecondsLeft by remember(target, refreshSeed) { mutableIntStateOf(8) }
    val multiPartPrewarmed = remember(target, refreshSeed) { ConcurrentHashMap.newKeySet<String>() }
    val launchDispatched = remember(target) { AtomicBoolean(false) }
    val activeScanJobRef = remember(target) { AtomicReference<Job?>(null) }

    val refreshSpinTarget = refreshSeed * 360f
    val refreshRotation by animateFloatAsState(
        targetValue = refreshSpinTarget,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "refreshSpin"
    )

    DisposableEffect(target) {
        onDispose {
            activeScanJobRef.getAndSet(null)?.cancel()
        }
    }

    LaunchedEffect(target, refreshSeed, isFullScanning) {
        if (!isFullScanning) {
            scanSecondsLeft = 0
            return@LaunchedEffect
        }
        scanSecondsLeft = 8
        while (scanSecondsLeft > 0 && isFullScanning) {
            delay(1_000L)
            if (!isFullScanning) break
            scanSecondsLeft = (scanSecondsLeft - 1).coerceAtLeast(0)
        }
    }

    LaunchedEffect(target, refreshSeed) {
        activeScanJobRef.getAndSet(coroutineContext[Job])?.cancel()
        val forceRefresh = refreshSeed > 0
        StreamingPlaybackCacheManager.warmCacheAsync(context)
        isFastLoading = sources.isEmpty() || forceRefresh
        isFullScanning = true
        isBenchmarking = false
        lastResolveError = null
        launchingSourceKey = null
        launchDispatched.set(false)
        if (forceRefresh) {
            sources = emptyList()
            subtitles = emptyList()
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
                .distinctBy { "${it.url.trim().lowercase(Locale.US)}::${it.audioLanguage}" }
                .map { src -> probedByUrl[src.url.trim()] ?: src }
            val sortLang = if (selectedLanguage == "All" && preferHindiDualDefault) "Hindi" else selectedLanguage
            return sortSourcesLikeWebsite(
                list = merged,
                title = target.item.title,
                language = sortLang,
                preferredQuality = preferredQuality,
                preferHindi = preferHindiDualDefault || selectedLanguage == "Hindi" || selectedLanguage == "Dual Audio"
            )
        }

        val latestRawRef = AtomicReference<List<StreamSource>>(emptyList())
        val sortFlushSignal = Channel<Unit>(Channel.CONFLATED)
        val firstBatchPublished = AtomicBoolean(false)

        try {
            withTimeoutOrNull(8_200L) {
                coroutineScope {
                    val processorJob = launch(Dispatchers.Default) {
                        var lastFlushAt = 0L
                        for (_sig in sortFlushSignal) {
                            val isFirst = !firstBatchPublished.get()
                            if (!isFirst) {
                                val sinceLast = System.currentTimeMillis() - lastFlushAt
                                if (sinceLast < 180L) {
                                    delay(180L - sinceLast)
                                }
                                while (sortFlushSignal.tryReceive().isSuccess) {
                                    // Coalesce rapid emissions into smooth frame updates
                                }
                            }
                            val snapshot = latestRawRef.get()
                            if (snapshot.isEmpty()) continue
                            val sorted = mergeAndSort(snapshot).take(20)
                            lastFlushAt = System.currentTimeMillis()
                            firstBatchPublished.set(true)
                            withContext(Dispatchers.Main) {
                                sources = sorted
                                isFastLoading = false
                            }
                            val verifiedLive = sorted.filter { it.isReachable == true }
                            if (verifiedLive.isNotEmpty()) {
                                triggerTopMultiPartWarmup(verifiedLive, maxTargets = 2)
                            }
                            val toProbeNow = sorted.filter {
                                it.url.startsWith("http", true) &&
                                    !it.url.startsWith("stremio-lazy://", true) &&
                                    it.isReachable == null &&
                                    probedOrInFlight.add(it.url.trim())
                            }.take(20)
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
        isBenchmarking = false
        val finalRaw = latestRawRef.get().ifEmpty { sources }
        if (finalRaw.isNotEmpty()) {
            val remainingUnprobed = finalRaw.filter {
                it.url.startsWith("http", true) &&
                    !it.url.startsWith("stremio-lazy://", true) &&
                    probedByUrl[it.url.trim()] == null &&
                    probedOrInFlight.add(it.url.trim())
            }.take(12)
            if (remainingUnprobed.isNotEmpty()) {
                isBenchmarking = true
                try {
                    withTimeoutOrNull(1_600L) {
                        benchmarkServerSources(remainingUnprobed).forEach { p ->
                            probedByUrl[p.url.trim()] = p
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                } finally {
                    isBenchmarking = false
                }
            }
            val mergedFinal = withContext(Dispatchers.Default) {
                mergeAndSort(finalRaw).take(20)
            }
            sources = mergedFinal
            triggerTopMultiPartWarmup(
                mergedFinal.filter { it.isReachable == true }.ifEmpty { mergedFinal },
                maxTargets = 3
            )
        }
    }

    val sourceLanguageTags = remember(sources) {
        sources.associate { src ->
            serverSelectionKey(src) to websiteLanguageTags(src.audioLanguage + " " + src.label + " " + src.providerName)
        }
    }
    val languageCounts = remember(sources, sourceLanguageTags) {
        val counts = linkedMapOf<String, Int>()
        val tags = listOf("Hindi", "Dual Audio", "Bengali", "English")
        tags.forEach { tag ->
            val count = sources.count { source ->
                val lTags = sourceLanguageTags[serverSelectionKey(source)].orEmpty()
                if (tag == "Dual Audio") {
                    isHindiOrDualSource(source, lTags) &&
                        (source.audioLanguage.contains("dual", true) || source.audioLanguage.contains("/", true) || source.label.contains("dual", true))
                } else {
                    tag in lTags
                }
            }
            if (count > 0) counts[tag] = count
        }
        counts
    }
    val liveCount = remember(sources) { sources.count { it.isReachable == true } }
    val hindiCount = remember(sources, sourceLanguageTags) {
        sources.count { isHindiOrDualSource(it, sourceLanguageTags[serverSelectionKey(it)].orEmpty()) }
    }
    val q720Count = remember(sources) { sources.count { it.quality.contains("720", true) } }

    val filteredSources = remember(
        sources,
        sourceLanguageTags,
        selectedLanguage,
        activeTypeFilter,
        activeQualityFilter,
        preferredQuality,
        verifiedOnly,
        preferHindiDualDefault,
        searchQuery
    ) {
        val trimmedQuery = searchQuery.trim().lowercase(Locale.US)
        val matching = sources.filter { src ->
            if (isP2pSource(src) || isBlockedDeadProvider(src)) return@filter false
            if (trimmedQuery.isNotEmpty()) {
                val hay = "${src.providerName} ${src.label} ${src.audioLanguage} ${src.quality} ${src.format}".lowercase(Locale.US)
                if (!hay.contains(trimmedQuery)) return@filter false
            }
            val lTags = sourceLanguageTags[serverSelectionKey(src)].orEmpty()
            val langOk = when (selectedLanguage) {
                "All" -> true
                "Dual Audio" -> isHindiOrDualSource(src, lTags) &&
                    (src.audioLanguage.contains("dual", true) || src.audioLanguage.contains("/", true) || src.label.contains("dual", true))
                else -> selectedLanguage in lTags
            }
            val type = websiteSourceType(src)
            val typeOk = when (activeTypeFilter) {
                "All" -> true
                "Fast Direct" -> isFastDirectShowcaseSource(src) || isDirectMp4Source(src) || type == "Direct"
                "Verified" -> src.isReachable == true
                else -> type == activeTypeFilter
            }
            val q = src.quality.uppercase(Locale.US)
            val qualityOk = when (activeQualityFilter) {
                "4K" -> q.contains("4K") || q.contains("2160")
                "1080p" -> q.contains("1080") || q.contains("FHD")
                "720p" -> q.contains("720")
                "480p" -> q.contains("480") || q.contains("SD")
                else -> true
            }
            val liveOk = if (verifiedOnly) src.isReachable == true else true
            langOk && typeOk && qualityOk && liveOk
        }.distinctBy { "${it.url.trim().lowercase(Locale.US)}::${it.audioLanguage}" }

        // Always keep visible list honestly sorted: Live -> Hindi/Dual (if enabled) -> 720p -> fastest latency!
        val sortLang = when {
            selectedLanguage != "All" -> selectedLanguage
            preferHindiDualDefault -> "Hindi"
            else -> "All"
        }
        sortSourcesLikeWebsite(
            list = matching,
            title = target.item.title,
            language = sortLang,
            preferredQuality = preferredQuality,
            preferHindi = preferHindiDualDefault || selectedLanguage == "Hindi" || selectedLanguage == "Dual Audio"
        ).distinctBy { serverSelectionKey(it) }
    }

    val topRecommended = remember(filteredSources) {
        filteredSources.firstOrNull { it.isReachable != false } ?: filteredSources.firstOrNull()
    }

    // Refined Obsidian-Violet + Cyan-Emerald Palette
    val sheetBg = Color(0xFF0E0D18)
    val surfaceBg = Color(0xFF171625)
    val surfaceBorder = Color(0xFF28263D)
    val violetStart = Color(0xFF7C3AED)
    val violetEnd = Color(0xFFA855F7)
    val cyanAccent = Color(0xFF22D3EE)
    val emeraldAccent = Color(0xFF10B981)
    val subtleText = Color(0xFF9CA3AF)
    val heroGradient = remember { Brush.horizontalGradient(listOf(violetStart, Color(0xFF9333EA), Color(0xFF6366F1))) }

    val fastestLatencyMs = remember(filteredSources) {
        filteredSources.filter { it.isReachable != false }
            .mapNotNull { it.responseMs ?: it.pingMs }
            .filter { it > 0L }
            .minOrNull()
    }

    fun triggerInstantPlay(src: StreamSource) {
        val key = serverSelectionKey(src)
        if (!launchDispatched.compareAndSet(false, true)) return
        launchingSourceKey = key
        // Cancel background scanning/probing immediately so player gets 100% network & CPU
        activeScanJobRef.getAndSet(null)?.cancel()
        if (!isP2pSource(src) && src.url.startsWith("http", true) && !src.url.startsWith("stremio-lazy://", true)) {
            StreamAcceleratorEngine.prewarmSelectedClickAsync(
                context = context,
                rawUrl = src.url,
                headers = src.headers,
                isHeavyHint = StreamAcceleratorEngine.isHeavyLink(src),
                resumeMs = target.effectiveInitialTimeMs
            )
        }
        onSelectStream(src, sources, subtitles)
    }

    ModalBottomSheet(
        onDismissRequest = {
            activeScanJobRef.getAndSet(null)?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF3E3B56))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(heroGradient)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        StackedServerIcon(
                            color = Color.White,
                            holeColor = violetStart,
                            sizeDp = 20.dp
                        )
                    }
                    if (isFullScanning || isBenchmarking) {
                        PulsingStatusDot(
                            color = cyanAccent,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(0.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Select Server",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isFullScanning && scanSecondsLeft > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cyanAccent.copy(alpha = 0.16f))
                                    .border(1.dp, cyanAccent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Material3ExpressiveLoader(size = 12.dp, color = cyanAccent)
                                Text(
                                    text = "${scanSecondsLeft}s",
                                    color = Color(0xFF67E8F9),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                        AnimatedContent(
                            targetState = sources.size,
                            transitionSpec = { (fadeIn(tween(180)) + slideInVertically { it / 2 }) togetherWith fadeOut(tween(120)) },
                            label = "serverCountBadge"
                        ) { count ->
                            if (count > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (liveCount > 0) emeraldAccent.copy(alpha = 0.18f) else violetStart.copy(alpha = 0.22f))
                                        .border(1.dp, if (liveCount > 0) emeraldAccent.copy(alpha = 0.45f) else violetEnd.copy(alpha = 0.45f), RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (liveCount > 0) "$count · $liveCount live" else "$count ready",
                                        color = if (liveCount > 0) Color(0xFF6EE7B7) else Color(0xFFD8B4FE),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = Triple(isFastLoading, isFullScanning, isBenchmarking),
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                        label = "headerSubtitle"
                    ) { (fast, scanning, bench) ->
                        val text = when {
                            fast && sources.isEmpty() -> "Fast multi-provider scan (${scanSecondsLeft}s) · Hindi & 720p..."
                            bench -> "Testing fastest ping (${scanSecondsLeft}s) · Tap any row to play"
                            scanning -> "Balancing top providers (${scanSecondsLeft}s) · Tap to play"
                            filteredSources.isEmpty() -> "Try Retry or clear active filters"
                            else -> "Tap any server to start instant playback"
                        }
                        Text(
                            text = text,
                            color = subtleText,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (sources.size > 4) {
                        HeaderIconButton(
                            icon = Icons.Rounded.Search,
                            contentDescription = "Search servers",
                            tint = if (searchVisible) cyanAccent else Color(0xFFE2E8F0),
                            bg = if (searchVisible) cyanAccent.copy(alpha = 0.16f) else surfaceBg,
                            border = if (searchVisible) cyanAccent.copy(alpha = 0.5f) else surfaceBorder,
                            onClick = {
                                searchVisible = !searchVisible
                                if (!searchVisible) searchQuery = ""
                            }
                        )
                    }
                    HeaderIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh servers",
                        tint = Color(0xFFE2E8F0),
                        bg = surfaceBg,
                        border = surfaceBorder,
                        iconModifier = Modifier.rotate(refreshRotation),
                        onClick = {
                            repository.resetAllProviderCooldowns()
                            verifiedOnly = false
                            lastResolveError = null
                            refreshSeed++
                        }
                    )
                    HeaderIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color(0xFFE2E8F0),
                        bg = surfaceBg,
                        border = surfaceBorder,
                        onClick = {
                            activeScanJobRef.getAndSet(null)?.cancel()
                            onDismiss()
                        }
                    )
                }
            }

            // Smooth animated gradient progress beam while scanning/benchmarking
            AnimatedVisibility(
                visible = isFastLoading || isFullScanning || isBenchmarking,
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(260)) + fadeOut(tween(220))
            ) {
                AnimatedScanBeam(modifier = Modifier.fillMaxWidth().height(3.dp))
            }

            // Expandable quick search bar
            AnimatedVisibility(
                visible = searchVisible,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(surfaceBg)
                        .border(1.dp, cyanAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Search, null, tint = cyanAccent, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                "Filter by provider, Hindi, 720p, HLS...",
                                color = Color(0xFF64748B),
                                fontSize = 12.5.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(cyanAccent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = subtleText,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            // Animated Filter Pills Strip
            AnimatedVisibility(
                visible = sources.isNotEmpty(),
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = fadeOut(tween(150))
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "default-hindi-dual") {
                        AnimatedFilterPill(
                            label = if (preferHindiDualDefault) "★ Hindi First" + (if (hindiCount > 0) " ($hindiCount)" else "") else "Hindi First",
                            active = preferHindiDualDefault,
                            bg = surfaceBg,
                            border = surfaceBorder,
                            activeBg = emeraldAccent.copy(alpha = 0.24f),
                            activeBorder = emeraldAccent,
                            activeText = Color(0xFF6EE7B7),
                            onClick = {
                                val next = !preferHindiDualDefault
                                preferHindiDualDefault = next
                                prefs.setSettingBoolean("default_prefer_hindi_dual", next)
                            }
                        )
                    }
                    item(key = "lang-all") {
                        AnimatedFilterPill(
                            label = "All (${sources.size})",
                            active = selectedLanguage == "All" && activeTypeFilter == "All" && activeQualityFilter == "All" && !verifiedOnly,
                            bg = surfaceBg,
                            border = surfaceBorder,
                            activeBg = violetStart.copy(alpha = 0.30f),
                            activeBorder = violetEnd,
                            activeText = Color.White,
                            onClick = {
                                selectedLanguage = "All"
                                activeTypeFilter = "All"
                                activeQualityFilter = "All"
                                verifiedOnly = false
                            }
                        )
                    }
                    if (q720Count > 0) {
                        item(key = "qual-720-fast") {
                            val active = activeQualityFilter == "720p"
                            AnimatedFilterPill(
                                label = "⚡ 720p ($q720Count)",
                                active = active,
                                bg = surfaceBg,
                                border = surfaceBorder,
                                activeBg = cyanAccent.copy(alpha = 0.20f),
                                activeBorder = cyanAccent,
                                activeText = Color(0xFF67E8F9),
                                onClick = { activeQualityFilter = if (active) "All" else "720p" }
                            )
                        }
                    }
                    if (liveCount > 0) {
                        item(key = "live-only") {
                            AnimatedFilterPill(
                                label = "Live ($liveCount)",
                                active = verifiedOnly,
                                bg = surfaceBg,
                                border = surfaceBorder,
                                activeBg = emeraldAccent.copy(alpha = 0.24f),
                                activeBorder = emeraldAccent,
                                activeText = Color(0xFF6EE7B7),
                                onClick = { verifiedOnly = !verifiedOnly }
                            )
                        }
                    }
                    items(languageCounts.entries.toList(), key = { "lang-${it.key}" }) { (lang, count) ->
                        val active = selectedLanguage == lang
                        val displayLabel = if (lang == "Dual Audio") "Dual" else lang
                        AnimatedFilterPill(
                            label = "$displayLabel ($count)",
                            active = active,
                            bg = surfaceBg,
                            border = surfaceBorder,
                            activeBg = violetStart.copy(alpha = 0.30f),
                            activeBorder = violetEnd,
                            activeText = Color.White,
                            onClick = { selectedLanguage = if (active) "All" else lang }
                        )
                    }
                    items(listOf("1080p", "4K", "480p"), key = { "q-$it" }) { qFilter ->
                        val active = activeQualityFilter == qFilter
                        AnimatedFilterPill(
                            label = qFilter,
                            active = active,
                            bg = surfaceBg,
                            border = surfaceBorder,
                            activeBg = violetStart.copy(alpha = 0.30f),
                            activeBorder = violetEnd,
                            activeText = Color.White,
                            onClick = { activeQualityFilter = if (active) "All" else qFilter }
                        )
                    }
                    items(listOf("Fast Direct", "Euthopiar", "Nuvio", "Stremio"), key = { "type-$it" }) { typeFilter ->
                        val active = activeTypeFilter == typeFilter
                        AnimatedFilterPill(
                            label = typeFilter,
                            active = active,
                            bg = surfaceBg,
                            border = surfaceBorder,
                            activeBg = violetStart.copy(alpha = 0.30f),
                            activeBorder = violetEnd,
                            activeText = Color.White,
                            onClick = { activeTypeFilter = if (active) "All" else typeFilter }
                        )
                    }
                }
            }

            // Server List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 190.dp, max = 410.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                if (isFastLoading && sources.isEmpty()) {
                    item(key = "m3FastLoader", contentType = "loader") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Material3ExpressiveLoader(
                                size = 48.dp,
                                color = Color(0xFFDDD6FE),
                                containerColor = Color(0xFF281F47)
                            )
                            Text(
                                text = "Fetching top servers across providers (${scanSecondsLeft}s)...",
                                color = Color(0xFFD1D5DB),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    items(4, key = { "shimmer-$it" }, contentType = { "shimmer" }) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                } else if (filteredSources.isEmpty() && !isFullScanning) {
                    item(key = "noServers", contentType = "empty") {
                        val healthSummary = remember(sources.size, refreshSeed, isFullScanning) {
                            AvoRepository.nuvioEngine().getScraperHealthSummary()
                        }
                        val emptyTitle = when {
                            sources.isNotEmpty() -> "No servers match your filters"
                            lastResolveError != null -> "Couldn't reach providers"
                            else -> "No streams found yet"
                        }
                        val emptyBody = when {
                            sources.isNotEmpty() -> "Clear filters to browse all ${sources.size} discovered servers."
                            lastResolveError != null -> "$lastResolveError\nCheck your network/DNS or retry all 24 repos."
                            healthSummary.quarantinedCount > 0 ->
                                "${healthSummary.quarantinedCount} scrapers were temporarily paused after errors. Tap Retry to reset & scan fresh."
                            else -> "Providers returned no streams for this title right now. Tap Retry to scan all 24 repos without cooldowns."
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(surfaceBg)
                                .border(1.dp, surfaceBorder, RoundedCornerShape(18.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(violetStart.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = violetEnd,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = emptyTitle,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = emptyBody,
                                color = subtleText,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(heroGradient)
                                    .clickable {
                                        selectedLanguage = "All"
                                        activeTypeFilter = "All"
                                        activeQualityFilter = "All"
                                        verifiedOnly = false
                                        searchQuery = ""
                                        lastResolveError = null
                                        repository.resetAllProviderCooldowns()
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                Text("Retry All Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredSources,
                        key = { _, it -> serverSelectionKey(it) },
                        contentType = { _, _ -> "serverCard" }
                    ) { idx, src ->
                        val itemKey = serverSelectionKey(src)
                        val isBest = idx == 0 && src.isReachable != false
                        val isLaunching = launchingSourceKey == itemKey
                        val isHindi = isHindiOrDualSource(src, sourceLanguageTags[itemKey].orEmpty())
                        ServerSourceCard(
                            source = src,
                            index = idx,
                            isBestPick = isBest,
                            isLaunching = isLaunching,
                            isHindi = isHindi,
                            preloadedTick = preloadedRefreshTick,
                            onDownload = { onDownloadStream(src, sources) },
                            onClick = { triggerInstantPlay(src) }
                        )
                    }
                }
            }

            // Compact Bottom Summary Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(surfaceBg)
                    .border(1.dp, surfaceBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SummaryStatCell(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.VerifiedUser,
                    iconTint = if (liveCount > 0) emeraldAccent else subtleText,
                    label = "Live",
                    value = if (liveCount > 0) "$liveCount / ${sources.size}" else if (isFullScanning) "Scanning" else "${sources.size} Ready",
                    valueColor = if (liveCount > 0) Color(0xFF6EE7B7) else Color.White
                )
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(surfaceBorder))
                SummaryStatCell(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Bolt,
                    iconTint = Color(0xFFFACC15),
                    label = "Fastest",
                    value = fastestLatencyMs?.let { "$it ms" } ?: if (sources.isNotEmpty()) "Ready" else "—",
                    valueColor = if (fastestLatencyMs != null) Color(0xFF6EE7B7) else Color.White
                )
                if (subtitles.isNotEmpty()) {
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(surfaceBorder))
                    SummaryStatCell(
                        modifier = Modifier.weight(0.75f),
                        icon = Icons.Rounded.Subtitles,
                        iconTint = cyanAccent,
                        label = "Subs",
                        value = "${subtitles.size}",
                        valueColor = Color.White
                    )
                }
            }

            // Primary Quick-Play CTA Button
            val playEnabled = topRecommended != null && launchingSourceKey == null
            val ctaScale by animateFloatAsState(
                targetValue = if (launchingSourceKey != null) 0.98f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "ctaScale"
            )
            val ctaLabel = remember(topRecommended, sourceLanguageTags, launchingSourceKey) {
                if (launchingSourceKey != null) {
                    "Opening player..."
                } else if (topRecommended == null) {
                    "Finding Best Server..."
                } else {
                    val isTopHindi = isHindiOrDualSource(topRecommended, sourceLanguageTags[serverSelectionKey(topRecommended)].orEmpty())
                    val qLabel = when {
                        topRecommended.quality.contains("720", true) -> "720p"
                        topRecommended.quality.contains("480", true) -> "480p"
                        topRecommended.quality.contains("1080", true) -> "1080p"
                        topRecommended.quality.contains("4k", true) || topRecommended.quality.contains("2160", true) -> "4K"
                        else -> "HD"
                    }
                    buildString {
                        append("Play Fastest")
                        if (isTopHindi) append(" · Hindi")
                        append(" · ")
                        append(qLabel)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .scale(ctaScale)
                    .alpha(if (topRecommended != null) 1f else 0.55f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(heroGradient)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .clickable(enabled = playEnabled) {
                        topRecommended?.let(::triggerInstantPlay)
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (launchingSourceKey != null || (isFastLoading && topRecommended == null)) {
                        Material3ExpressiveLoader(size = 18.dp, color = Color.White)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = ctaLabel,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    bg: Color,
    border: Color,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.90f)
    Box(
        modifier = Modifier
            .size(34.dp)
            .then(tapMod)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = iconModifier.size(17.dp)
        )
    }
}

@Composable
private fun SummaryStatCell(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, color = Color(0xFF9CA3AF), fontSize = 9.5.sp, maxLines = 1)
            Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun AnimatedScanBeam(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "scanBeam")
    val progress by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beamOffset"
    )
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF1F1D33))
    ) {
        val barW = size.width * 0.36f
        val left = (size.width * progress) - (barW * 0.5f)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color(0xFF7C3AED), Color(0xFF22D3EE), Color(0xFFA855F7), Color.Transparent),
                startX = left,
                endX = left + barW
            ),
            topLeft = Offset(left, 0f),
            size = Size(barW, size.height),
            cornerRadius = CornerRadius(size.height, size.height)
        )
    }
}

@Composable
private fun PulsingStatusDot(color: Color, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "pulseDot")
    val scale by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotScale"
    )
    val alpha by infinite.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotAlpha"
    )
    Box(modifier = modifier.size(12.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .scale(scale)
                .alpha(alpha)
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color(0xFF0E0D18), CircleShape)
        )
    }
}

@Composable
private fun AnimatedFilterPill(
    label: String,
    active: Boolean,
    bg: Color,
    border: Color,
    activeBg: Color,
    activeBorder: Color,
    activeText: Color,
    onClick: () -> Unit
) {
    val animBg by animateColorAsState(if (active) activeBg else bg, tween(180), label = "pillBg")
    val animBorder by animateColorAsState(if (active) activeBorder else border, tween(180), label = "pillBorder")
    val animText by animateColorAsState(if (active) activeText else Color(0xFFD1D5DB), tween(180), label = "pillText")
    val scale by animateFloatAsState(
        targetValue = if (active) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "pillScale"
    )
    Box(
        modifier = Modifier
            .height(29.dp)
            .scale(scale)
            .clip(RoundedCornerShape(50))
            .background(animBg)
            .border(1.dp, animBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = animText,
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
            drawCircle(color = holeColor, radius = dotR, center = Offset(w * 0.20f, top + barH * 0.5f))
            drawCircle(color = holeColor, radius = dotR, center = Offset(w * 0.36f, top + barH * 0.5f))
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
            moveTo(w * 0.24f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.86f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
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
        latencyMs != null && latencyMs <= 120L -> 4
        latencyMs != null && latencyMs <= 300L -> 3
        latencyMs != null -> 2
        isFastPriority -> 3
        else -> 2
    }
    val activeColor = when {
        isReachable == false -> Color(0xFFF87171)
        latencyMs != null && latencyMs <= 120L -> Color(0xFF10B981)
        latencyMs != null && latencyMs <= 300L -> Color(0xFFFACC15)
        latencyMs != null -> Color(0xFFCBD5E1)
        isFastPriority -> Color(0xFF22D3EE)
        else -> Color(0xFF64748B)
    }
    val inactiveColor = Color(0xFF2C2A40)

    Canvas(modifier = Modifier.width(15.dp).height(12.dp)) {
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
    modifier: Modifier = Modifier,
    source: StreamSource,
    index: Int = 0,
    isBestPick: Boolean = false,
    isLaunching: Boolean = false,
    isHindi: Boolean = false,
    preloadedTick: Int = 0,
    onDownload: () -> Unit,
    onClick: () -> Unit
) {
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.975f)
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
                "Euthopiar · ${source.providerName.ifBlank { "Core" }}"
            else -> source.providerName.ifBlank { source.label.ifBlank { "Direct Server" } }
        }
    }
    val isPartCached = remember(source.url, preloadedTick) {
        StreamingPlaybackCacheManager.hasPreloadedParts(source.url)
    }

    val qualityBadgeText = remember(source.quality) {
        val u = source.quality.uppercase(Locale.US)
        when {
            u.contains("4K") || u.contains("2160") -> "4K"
            u.contains("1080") || u.contains("FHD") -> "1080p"
            u.contains("720") -> "720p"
            u.contains("480") -> "480p"
            u.contains("360") -> "360p"
            else -> "HD"
        }
    }
    val qualityBadgeColor = when (qualityBadgeText) {
        "720p" -> Color(0xFF0891B2)
        "4K" -> Color(0xFFD97706)
        "1080p" -> Color(0xFF4F46E5)
        "480p", "360p" -> Color(0xFF0D9488)
        else -> Color(0xFF334155)
    }

    val compactBadges = remember(source.sizeLabel, source.label, source.note, source.format, source.url) {
        extractCompactBadges(source)
    }

    val measuredMs = source.responseMs ?: source.pingMs
    val speedLabel = remember(source.speedKbps) { formatSpeedBadge(source.speedKbps) }
    val latencyLabel = when {
        isLaunching -> "Starting"
        source.isReachable == false -> "Slow/403"
        measuredMs != null -> "$measuredMs ms"
        isPartCached -> "Instant"
        source.isReachable == true -> "Live"
        else -> "Ready"
    }
    val latencyColor = when {
        isLaunching -> Color(0xFF67E8F9)
        source.isReachable == false -> Color(0xFFFCA5A5)
        measuredMs != null && measuredMs <= 160L -> Color(0xFF34D399)
        measuredMs != null && measuredMs <= 420L -> Color(0xFFFACC15)
        measuredMs != null -> Color(0xFFE2E8F0)
        isPartCached || source.isReachable == true -> Color(0xFF34D399)
        else -> Color(0xFF94A3B8)
    }

    val shape = RoundedCornerShape(16.dp)
    val borderWidth by animateDpAsState(if (isBestPick || isLaunching) 1.5.dp else 1.dp, tween(180), label = "cardBorderW")
    val borderColor by animateColorAsState(
        targetValue = when {
            isLaunching -> Color(0xFF22D3EE)
            isBestPick -> Color(0xFF9333EA)
            source.isReachable == true -> Color(0xFF10B981).copy(alpha = 0.35f)
            source.isReachable == false -> Color(0xFFEF4444).copy(alpha = 0.30f)
            else -> Color(0xFF26243A)
        },
        animationSpec = tween(220),
        label = "cardBorderC"
    )
    val bgBrush = remember(isBestPick, isLaunching) {
        when {
            isLaunching -> Brush.horizontalGradient(listOf(Color(0xFF112A3E), Color(0xFF1D163C)))
            isBestPick -> Brush.horizontalGradient(listOf(Color(0xFF241645), Color(0xFF17152D)))
            else -> Brush.horizontalGradient(listOf(Color(0xFF171625), Color(0xFF151422)))
        }
    }
    val iconColor = when {
        isEuthopiar -> Color(0xFFA855F7)
        isBestPick -> Color(0xFF22D3EE)
        isDirectMp4 -> Color(0xFF38BDF8)
        srcType == "Nuvio" -> Color(0xFFF43F5E)
        srcType == "Stremio" -> Color(0xFF0EA5E9)
        else -> Color(0xFFD946EF)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .then(tapMod)
            .clip(shape)
            .clipToBounds()
            .background(bgBrush)
            .border(borderWidth, borderColor, shape)
    ) {
        if (isBestPick) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(32.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cornerPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(cornerPath, color = Color(0xFF9333EA))
                }
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Best Server",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 3.dp)
                        .size(11.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Icon Pod
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconColor.copy(alpha = 0.14f))
                    .border(1.dp, iconColor.copy(alpha = 0.30f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isLaunching) {
                    Material3ExpressiveLoader(size = 18.dp, color = Color(0xFF22D3EE))
                } else {
                    when {
                        isEuthopiar || isBestPick -> OutlinedPlayTriangleIcon(color = iconColor, sizeDp = 19.dp)
                        isDirectMp4 -> Icon(Icons.Rounded.Bolt, null, tint = iconColor, modifier = Modifier.size(21.dp))
                        srcType == "Stremio" -> Icon(Icons.Rounded.Language, null, tint = iconColor, modifier = Modifier.size(19.dp))
                        srcType == "Nuvio" -> Icon(Icons.Rounded.Bolt, null, tint = iconColor, modifier = Modifier.size(20.dp))
                        else -> StackedServerIcon(color = iconColor, holeColor = Color(0xFF171625), sizeDp = 18.dp)
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // Center Metadata
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = providerDisplayName,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isHindi) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF10B981).copy(alpha = 0.22f))
                                .border(0.75.dp, Color(0xFF10B981).copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "HINDI",
                                color = Color(0xFF6EE7B7),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(qualityBadgeColor)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = qualityBadgeText,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isBestPick) {
                        Text(
                            text = "TOP PICK",
                            color = Color(0xFFD8B4FE),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                    compactBadges.forEach { (badge, tint) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF232237))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = badge,
                                color = tint,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    val lang = source.audioLanguage.trim()
                    if (lang.isNotBlank() && !lang.equals("Original", true) && !(isHindi && lang.equals("Hindi", true))) {
                        Text(
                            text = lang,
                            color = Color(0xFF9CA3AF),
                            fontSize = 9.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            // Right Ping + Download + Play Trigger
            Column(
                modifier = Modifier.widthIn(min = 50.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SignalStrengthBars(
                        latencyMs = measuredMs,
                        isReachable = source.isReachable,
                        isFastPriority = isShowcase || isPartCached
                    )
                    Text(
                        text = latencyLabel,
                        color = latencyColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (speedLabel != null) {
                    Text(
                        text = speedLabel,
                        color = if ((source.speedKbps ?: 0L) >= 1024L) Color(0xFF4ADE80) else Color(0xFF94A3B8),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                } else if (isPartCached) {
                    Text(
                        text = "Preloaded",
                        color = Color(0xFF34D399),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232237))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDownload
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = "Download from this server",
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
