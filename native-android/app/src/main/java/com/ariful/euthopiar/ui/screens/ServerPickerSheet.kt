package com.ariful.euthopiar.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.TimeUnit
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor


private val serverProbeClient = OkHttpClient.Builder()
    .connectTimeout(5, TimeUnit.SECONDS)
    .readTimeout(5, TimeUnit.SECONDS)
    .writeTimeout(5, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

/** Runs three small ranged probes per source; never downloads a full video. */
private suspend fun benchmarkServerSources(sources: List<StreamSource>): List<StreamSource> = coroutineScope {
    val gate = Semaphore(4)
    sources.map { source ->
        async {
            gate.withPermit {
                withContext(Dispatchers.IO) {
                    val cleanUrl = source.url.trim()
                    if (!cleanUrl.startsWith("https://", true) && !cleanUrl.startsWith("http://", true)) {
                        return@withContext source.copy(
                            isReachable = false, pingMs = null, connectMs = null, responseMs = null,
                            speedKbps = null, reliabilityScore = null, successfulProbes = 0, totalProbes = 3
                        )
                    }
                    val responseSamples = mutableListOf<Long>()
                    val connectSamples = mutableListOf<Long>()
                    val speedSamples = mutableListOf<Long>()
                    repeat(3) {
                        try {
                            val requestBuilder = Request.Builder()
                                .url(cleanUrl)
                                .get()
                                .header("Range", "bytes=0-32767")
                                .header("Accept", "*/*")
                                .header("User-Agent", "AVOPLAY-Android/1.2")
                            source.headers.forEach { (key, value) ->
                                if (key.isNotBlank() && value.isNotBlank()) requestBuilder.header(key, value)
                            }
                            val connectStartedAt = AtomicLong(0L)
                            val measuredConnectMs = AtomicLong(-1L)
                            val probeClient = serverProbeClient.newBuilder()
                                .eventListenerFactory {
                                    object : EventListener() {
                                        override fun connectStart(call: okhttp3.Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                                            connectStartedAt.set(System.nanoTime())
                                        }
                                        override fun connectEnd(
                                            call: okhttp3.Call,
                                            inetSocketAddress: InetSocketAddress,
                                            proxy: Proxy,
                                            protocol: okhttp3.Protocol?
                                        ) {
                                            val connectedAt = connectStartedAt.get()
                                            if (connectedAt > 0L) {
                                                measuredConnectMs.set(((System.nanoTime() - connectedAt) / 1_000_000L).coerceAtLeast(1L))
                                            }
                                        }
                                    }
                                }
                                .build()
                            val startedAt = System.nanoTime()
                            probeClient.newCall(requestBuilder.build()).execute().use { response ->
                                val responseMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(1L)
                                if (response.isSuccessful) {
                                    responseSamples.add(responseMs)
                                    measuredConnectMs.get().takeIf { it >= 0L }?.let(connectSamples::add)
                                    var bytesRead = 0L
                                    val readStartedAt = System.nanoTime()
                                    response.body?.byteStream()?.use { input ->
                                        val buffer = ByteArray(8 * 1024)
                                        while (bytesRead < 32L * 1024L) {
                                            val remaining = (32L * 1024L - bytesRead).coerceAtMost(buffer.size.toLong()).toInt()
                                            val count = input.read(buffer, 0, remaining)
                                            if (count <= 0) break
                                            bytesRead += count
                                        }
                                    }
                                    if (bytesRead > 0L) {
                                        val elapsedMs = ((System.nanoTime() - readStartedAt) / 1_000_000L).coerceAtLeast(1L)
                                        speedSamples.add((bytesRead * 1000L / elapsedMs / 1024L).coerceAtLeast(1L))
                                    }
                                }
                            }
                        } catch (_: Exception) {
                            // A single timeout is one failed sample, not an automatic server ban.
                        }
                    }
                    fun median(values: List<Long>): Long? {
                        if (values.isEmpty()) return null
                        val sorted = values.sorted()
                        return sorted[sorted.size / 2]
                    }
                    val successCount = responseSamples.size
                    val medianResponse = median(responseSamples)
                    val medianSpeed = median(speedSamples)
                    val spread = if (responseSamples.size >= 2) responseSamples.maxOrNull()!! - responseSamples.minOrNull()!! else 500L
                    val availabilityPoints = successCount * 50 / 3
                    val consistencyPoints = if (successCount >= 2) (30.0 * (1.0 - (spread / 500.0).coerceIn(0.0, 1.0))).toInt() else 0
                    val speedPoints = medianSpeed?.let { (20.0 * (it / 2048.0).coerceIn(0.0, 1.0)).toInt() } ?: 0
                    val score = if (successCount == 0) 0 else (availabilityPoints + consistencyPoints + speedPoints).coerceIn(0, 100)
                    source.copy(
                        pingMs = medianResponse,
                        connectMs = median(connectSamples),
                        responseMs = medianResponse,
                        speedKbps = medianSpeed,
                        isReachable = successCount > 0,
                        reliabilityScore = score,
                        successfulProbes = successCount,
                        totalProbes = 3
                    )
                }
            }
        }
    }.awaitAll()
}

private fun isReachabilityPending(source: StreamSource): Boolean = source.isReachable == null

private fun isPlavioHdSource(source: StreamSource): Boolean {
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.url}"
    return Regex("\\bplavio(?:\\s*hd)?\\b|plavio\\.site|plaviohd", RegexOption.IGNORE_CASE).containsMatchIn(hay)
}
private fun websiteLanguageTags(raw: String): Set<String> {
    val value = raw.lowercase()
    val rules = linkedMapOf(
        "Hindi" to "\\b(hindi|hin|bolly|bollywood|hindustani)\\b|\\[hin(?:di)?\\]|\\(hin(?:di)?\\)|hin[\\s._+-]+eng|eng[\\s._+-]+hin|🇮🇳",
        "Bengali" to "\\b(bengali|bangla|ben)\\b", "Tamil" to "\\b(tamil|tam)\\b",
        "Telugu" to "\\b(telugu|tel)\\b", "Malayalam" to "\\b(malayalam|mal)\\b",
        "Kannada" to "\\b(kannada|kan)\\b", "Marathi" to "\\b(marathi|mar)\\b",
        "Punjabi" to "\\b(punjabi|pan)\\b", "English" to "\\b(english|eng)\\b",
        "French" to "\\b(french|français|francais|vostfr)\\b", "Japanese" to "\\b(japanese|jpn)\\b",
        "Korean" to "\\b(korean|kor)\\b", "Spanish" to "\\b(spanish|spa|esp)\\b",
        "Italian" to "\\b(italian|ita)\\b", "Portuguese" to "\\b(portuguese|por)\\b",
        "German" to "\\b(german|deu|ger)\\b", "Russian" to "\\b(russian|rus)\\b",
        "Arabic" to "\\b(arabic|ara)\\b", "Turkish" to "\\b(turkish|tur)\\b",
        "Indonesian" to "\\b(indonesian|indo)\\b", "Thai" to "\\bthai\\b",
        "Chinese" to "\\b(chinese|mandarin|cantonese)\\b"
    )
    return rules.filterValues { Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(value) }.keys
        .ifEmpty { setOf(raw.trim().ifBlank { "Original" }) }
}
private fun websiteQualityRank(value: String): Int {
    val q = value.uppercase()
    return when { q.contains("4K") || q.contains("2160") -> 4; q.contains("1080") || q.contains("FHD") -> 3; q.contains("720") -> 2; q.contains("480") || q.contains("360") -> 1; else -> 2 }
}
private fun websiteSourceType(source: StreamSource): String {
    if (source.isP2P || source.url.contains("/api/torrent/stream", true)) return "P2P"
    if (source.id.startsWith("cs-", true)) return "CloudStream"
    if (source.id.startsWith("nuvio-", true)) return "Nuvio"
    if (source.id.startsWith("stremio-", true)) return "Stremio"
    return if (!source.url.contains("remux=1", true) && !source.format.equals("embed", true) && !source.format.equals("youtube", true)) "Direct" else "Other"
}
private fun scoreServerChoice(source: StreamSource, targetTitle: String, preferredLanguage: String): Int {
    val p2p = source.isP2P || source.url.contains("/api/torrent/stream", true)
    val remux = source.url.contains("remux=1", true)
    val hls = source.format.equals("hls", true) || source.url.contains(".m3u8", true)
    var score = 0
    if (isPlavioHdSource(source)) score += if (remux) 700 else 950
    if (source.isVerified) score += 500
    if (source.isDirectPlayable && !p2p) score += 300
    if (hls) score += 200
    if (remux) score -= 220
    if (!source.isDirectPlayable) score -= 350
    if (p2p) score -= 120
    if (preferredLanguage != "All") score += if (websiteLanguageTags(source.audioLanguage).contains(preferredLanguage)) 450 else -200
    val words = targetTitle.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").split(Regex("\\s+")).filter { it.length >= 3 }
    if (words.isNotEmpty() && words.all { source.label.lowercase().contains(it) }) score += 120
    score += websiteQualityRank(source.quality) * 40
    if ((source.seeders ?: 0) > 0) score += minOf(60, kotlin.math.round((source.seeders ?: 0) / 8.0).toInt())
    return score
}
private fun sortSourcesLikeWebsite(list: List<StreamSource>, title: String, language: String): List<StreamSource> =
    list.sortedWith(compareBy<StreamSource> { when (it.isReachable) { true -> 0; null -> 1; false -> 2 } }
        .thenByDescending { isPlavioHdSource(it) }
        .thenByDescending { it.reliabilityScore ?: -1 }
        .thenByDescending { scoreServerChoice(it, title, language) }
        .thenBy { it.connectMs ?: Long.MAX_VALUE }
        .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE }
        .thenByDescending { it.speedKbps ?: -1L })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerPickerSheet(
    target: ServerPickerTarget,
    repository: AvoRepository,
    preferredQuality: String,
    onSelectStream: (StreamSource, List<StreamSource>, List<SubtitleTrack>) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sources by remember(target) { mutableStateOf<List<StreamSource>>(emptyList()) }
    var subtitles by remember(target) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var isFastLoading by remember(target) { mutableStateOf(true) }
    var isFullScanning by remember(target) { mutableStateOf(true) }
    var isBenchmarking by remember(target) { mutableStateOf(false) }
    var selectedLanguage by remember(target) { mutableStateOf("All") }
    var activeTypeFilter by remember(target) { mutableStateOf("All") }
    var activeQualityFilter by remember(target) { mutableStateOf("All") }
    var refreshSeed by remember(target) { mutableIntStateOf(0) }

    LaunchedEffect(target, refreshSeed) {
        isFastLoading = true
        isFullScanning = true
        isBenchmarking = false
        sources = emptyList()
        subtitles = emptyList()
        try {
            repository.resolveStreamsProgressive(target).collect { batch ->
                if (batch.sources.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                    sources = sortSourcesLikeWebsite(batch.sources, target.item.title, selectedLanguage)
                    subtitles = batch.subtitles
                    isFastLoading = false
                }
            }
        } catch (_: Exception) {
        }
        isFastLoading = false
        isFullScanning = false
        if (sources.isNotEmpty()) {
            isBenchmarking = true
            sources = sortSourcesLikeWebsite(benchmarkServerSources(sources), target.item.title, selectedLanguage)
            isBenchmarking = false
        }
    }

    val languageCounts = remember(sources) {
        val counts = linkedMapOf<String, Int>()
        val tags = listOf("Hindi", "Bengali", "Tamil", "Telugu", "Malayalam", "Kannada", "Punjabi", "Marathi", "English", "French", "Japanese", "Korean", "Spanish", "Italian", "Portuguese", "German", "Russian", "Arabic", "Turkish", "Indonesian", "Thai", "Chinese", "Dual Audio")
        tags.forEach { tag ->
            val count = sources.count { source ->
                if (tag == "Dual Audio") source.audioLanguage.contains("dual", true) || source.audioLanguage.contains("/", true) || source.label.contains("dual audio", true)
                else websiteLanguageTags(source.audioLanguage + " " + source.label).contains(tag)
            }
            if (count > 0) counts[tag] = count
        }
        counts
    }
    val filteredSources = remember(sources, selectedLanguage, activeTypeFilter, activeQualityFilter) {
        sources.filter { src ->
            val langOk = when (selectedLanguage) {
                "All" -> true
                "Dual Audio" -> src.audioLanguage.contains("dual", true) || src.audioLanguage.contains("/", true) || src.label.contains("dual audio", true)
                else -> websiteLanguageTags(src.audioLanguage + " " + src.label).contains(selectedLanguage)
            }
            val type = websiteSourceType(src)
            val typeOk = when (activeTypeFilter) {
                "All" -> true
                "Verified" -> src.isVerified && src.isDirectPlayable && type != "P2P"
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
        }.let { sortSourcesLikeWebsite(it, target.item.title, selectedLanguage) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A0D16),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Website-Style Header with Poster + SELECT AUDIO & QUALITY Badge + Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val posterUrl = AvoRepository.tmdbImageUrl(target.item.posterPath, "w185")
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF151B2B))
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(posterUrl).crossfade(true).build(),
                            contentDescription = target.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "SELECT AUDIO & QUALITY",
                        color = AvoColors.Emerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = target.item.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subLabel = if (target.item.mediaType == MediaType.TV) {
                        buildString {
                            append("Season ${target.seasonNumber ?: 1} · Episode ${target.episodeNumber ?: 1}")
                            if (!target.episodeTitle.isNullOrBlank()) append(" — ${target.episodeTitle}")
                        }
                    } else {
                        "${target.item.releaseDate.take(4).ifBlank { "Movie" }} · Tap any server to play"
                    }
                    Text(
                        text = subLabel,
                        color = AvoColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { refreshSeed++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                }
            }

            // Dynamic Audio Language Filter Pills
            if (languageCounts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item(key = "lang-all") {
                        val active = selectedLanguage == "All"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                                .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = "All" }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("All Audio (${sources.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    items(languageCounts.entries.toList(), key = { "lang-${it.key}" }) { (lang, count) ->
                        val active = selectedLanguage == lang
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                                .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = lang }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("$lang ($count)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "Direct", "Nuvio", "Stremio", "CloudStream", "P2P", "Verified")) { filter ->
                    val active = activeTypeFilter == filter
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (active) Color.White else AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp)).clickable { activeTypeFilter = filter }
                        .padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(filter, color = if (active) Color(0xFF020617) else Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "4K", "1080p", "720p", "480p")) { filter ->
                    val active = activeQualityFilter == filter
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                        .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                        .clickable { activeQualityFilter = filter }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(filter, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Scan Progress & Subtitles Indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isFastLoading || isFullScanning || isBenchmarking) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                sources.isEmpty() -> "Searching enabled providers..."
                                isBenchmarking -> "Testing connection, response time & link speed..."
                                else -> "Scanning extra & P2P providers..."
                            },
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    } else {
                        Text(
                            text = "${filteredSources.size} server${if (filteredSources.size == 1) "" else "s"} ready",
                            color = AvoColors.Emerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (subtitles.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Subtitles, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${subtitles.size} subs",
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            // Server List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                if (isFastLoading && sources.isEmpty()) {
                    items(4) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(72.dp))
                    }
                } else if (filteredSources.isEmpty() && !isFullScanning) {
                    item(key = "noServers") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(AvoColors.TileDark)
                                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No matching streams found right now.",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Check Settings -> Providers to ensure Hindi & P2P providers are enabled.",
                                color = AvoColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent)
                                    .clickable {
                                        selectedLanguage = "All"
                                        activeTypeFilter = "All"
                                        activeQualityFilter = "All"
                                        selectedLanguage = "All"
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Retry All Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    items(filteredSources, key = { "${it.id}-${it.url}-${it.audioLanguage}" }) { src ->
                        ServerSourceCard(
                            source = src,
                            onClick = { onSelectStream(src, filteredSources.ifEmpty { sources }, subtitles) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSourceCard(
    source: StreamSource,
    onClick: () -> Unit
) {
    val accent = LocalAccentColor.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f)
    val isP2P = source.isP2P || source.url.contains("/api/torrent/stream", true)
    val providerDisplayName = if (isPlavioHdSource(source)) "PLAVIO HD" else source.providerName
    val qColor = when {
        source.quality.contains("4K", true) || source.quality.contains("2160", true) -> Color(0xFFF59E0B)
        source.quality.contains("1080", true) -> AvoColors.Emerald
        else -> Color(0xFF38BDF8)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(tapMod)
            .clip(RoundedCornerShape(15.dp))
            .background(AvoColors.TileDark)
            .border(
                1.dp,
                if (isP2P) Color(0x458B5CF6) else AvoColors.GlassBorder,
                RoundedCornerShape(15.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(qColor.copy(alpha = 0.16f))
                .border(1.dp, qColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = source.quality.uppercase().take(6),
                color = qColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = source.label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (source.isVerified) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Verified",
                        tint = AvoColors.Emerald,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Instant Direct vs P2P Torrent Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (isP2P) Color(0x288B5CF6) else Color(0x2210B981))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isP2P) Icons.Rounded.CloudDownload else Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = if (isP2P) Color(0xFFC4B5FD) else AvoColors.Emerald,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = if (isP2P) "P2P" else source.format.uppercase(),
                        color = if (isP2P) Color(0xFFC4B5FD) else AvoColors.Emerald,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Text(
                    text = providerDisplayName,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (source.audioLanguage.isNotBlank() && source.audioLanguage != "Original") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.Language, null, tint = Color(0xFF93C5FD), modifier = Modifier.size(11.dp))
                        Text(source.audioLanguage, color = Color(0xFF93C5FD), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if ((source.seeders ?: 0) > 0) {
                    Text("${source.seeders} seeds", color = Color(0xFF86EFAC), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!source.sizeLabel.isNullOrBlank()) {
                    Text(source.sizeLabel, color = AvoColors.TextMuted, fontSize = 10.sp)
                }
                if (source.reliabilityScore != null) {
                    val score = source.reliabilityScore.coerceIn(0, 100)
                    Text(
                        "RELIABILITY $score/100 · ${source.successfulProbes ?: 0}/${source.totalProbes ?: 3}",
                        color = when { score >= 75 -> Color(0xFF86EFAC); score >= 45 -> Color(0xFFFCD34D); else -> Color(0xFFFCA5A5) },
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else if (isReachabilityPending(source)) {
                    Text("TESTING", color = AvoColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                } else if (source.isReachable == false) {
                    Text("UNREACHABLE", color = Color(0xFFFCA5A5), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
                if (source.isReachable == true) {
                    Text("RESP ${source.responseMs ?: source.pingMs ?: "—"} ms", color = Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        source.speedKbps?.let { if (it >= 1024L) "${"%.1f".format(java.util.Locale.US, it / 1024f)} MB/s" else "$it KB/s" } ?: "SPEED N/A",
                        color = Color(0xFF93C5FD),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (source.isReachable == true) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        text = "CONNECT " + (source.connectMs?.let { it.toString() + " ms" } ?: "reused / n/a"),
                        color = Color(0xFFC4B5FD),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.PlayArrow, "Play Stream", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}


