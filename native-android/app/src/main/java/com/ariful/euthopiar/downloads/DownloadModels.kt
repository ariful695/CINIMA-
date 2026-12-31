package com.ariful.euthopiar.downloads

import com.ariful.euthopiar.data.MediaType
import java.util.Locale

enum class DownloadSourceType(val label: String) {
    DIRECT("Direct"),
    HLS("HLS"),
    DASH("DASH"),
    ICY("ICY Audio"),
    TORRENT("Torrent"),
    LIVE("Live"),
    UNKNOWN("Unknown")
}

enum class DownloadState(val label: String, val isTerminal: Boolean = false) {
    QUEUED("Queued"),
    DETECTING("Detecting"),
    RESOLVING("Resolving"),
    AWAITING_CHOICE("Select Quality"),
    DOWNLOADING("Downloading"),
    POSTPROCESSING("Finalizing"),
    COMPLETED("Saved in App", isTerminal = true),
    PAUSED("Paused"),
    FAILED("Failed", isTerminal = true),
    CANCELED("Canceled", isTerminal = true);

    val isActive: Boolean
        get() = this == QUEUED || this == DETECTING || this == RESOLVING ||
            this == AWAITING_CHOICE || this == DOWNLOADING || this == POSTPROCESSING

    val isRunning: Boolean
        get() = this == DETECTING || this == RESOLVING ||
            this == DOWNLOADING || this == POSTPROCESSING

    val isServiceActive: Boolean
        get() = this == QUEUED || this == DETECTING || this == RESOLVING ||
            this == DOWNLOADING || this == POSTPROCESSING
}

enum class DownloadErrorCode(val title: String, val retryable: Boolean) {
    NETWORK("Network error", true),
    HTTP_4XX("Request rejected", false),
    HTTP_5XX("Server busy", true),
    UNSUPPORTED_SOURCE("Unsupported source", false),
    DRM_PROTECTED("DRM protected", false),
    NO_SPACE("Insufficient app storage", false),
    STORAGE_DENIED("Storage write failed", false),
    MANIFEST_INVALID("Invalid manifest", false),
    KEY_FETCH_FAILED("Decryption key error", true),
    SEGMENT_FAILED("Segments failed", true),
    TORRENT_NO_METADATA("Torrent metadata unavailable", false),
    TORRENT_ERROR("Torrent engine unavailable", false),
    VERIFY_FAILED("Integrity check failed", true),
    CANCELED("Canceled", false),
    UNKNOWN("Download failed", true)
}

enum class TrackType { VIDEO, AUDIO, SUBTITLE }

enum class SegmentState { PENDING, DONE, FAILED }

data class DownloadChunk(
    val index: Int,
    val startByte: Long,
    val endByte: Long,
    val bytesDone: Long = 0L
) {
    val totalBytes: Long
        get() = (endByte - startByte + 1L).coerceAtLeast(0L)

    val isComplete: Boolean
        get() = totalBytes > 0L && bytesDone >= totalBytes
}

data class DownloadSegment(
    val index: Int,
    val trackType: TrackType = TrackType.VIDEO,
    val url: String,
    val byteRangeStart: Long = -1L,
    val byteRangeEnd: Long = -1L,
    val durationSec: Double = 0.0,
    val keyUrl: String? = null,
    val ivHex: String? = null,
    val mediaSequence: Long = 0L,
    val isInit: Boolean = false,
    val bytesDone: Long = 0L,
    val state: SegmentState = SegmentState.PENDING
)

data class DownloadVariant(
    val id: String,
    val label: String,
    val resolution: String = "",
    val bandwidthBps: Long = 0L,
    val codecs: String = "",
    val language: String = "",
    val frameRate: Double = 0.0,
    val sizeEstimateBytes: Long = -1L,
    val url: String,
    val audioUrl: String? = null,
    val subtitleUrl: String? = null,
    val isAudioOnly: Boolean = false
)

data class DownloadMediaMeta(
    val mediaId: Int = 0,
    val mediaType: MediaType = MediaType.MOVIE,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val quality: String = "",
    val subtitleUrl: String? = null,
    val subtitleLanguage: String = "en",
    val subtitleLabel: String = "Auto Sync"
)

data class DownloadFallbackSource(
    val url: String,
    val headers: Map<String, String> = emptyMap()
)

data class DownloadJob(
    val id: String,
    val sourceUrl: String,
    val resolvedUrl: String = sourceUrl,
    val headers: Map<String, String> = emptyMap(),
    val fallbackSources: List<DownloadFallbackSource> = emptyList(),
    val type: DownloadSourceType = DownloadSourceType.UNKNOWN,
    val title: String,
    val state: DownloadState = DownloadState.QUEUED,
    val bytesDone: Long = 0L,
    val bytesTotal: Long = -1L,
    val speedBps: Long = 0L,
    val etaSec: Long = -1L,
    val activeConnections: Int = 0,
    val maxConnections: Int = 4,
    val activeLimitReason: String = "Optimal",
    val tempDir: String = "",
    val outputPath: String = "",
    val fileName: String = "",
    val mimeType: String = "video/mp4",
    val containerExt: String = "mp4",
    val etag: String = "",
    val lastModified: String = "",
    val supportsRanges: Boolean = false,
    val errorCode: DownloadErrorCode? = null,
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val turboMode: Boolean = false,
    val isAudioOnly: Boolean = false,
    val isLiveRecording: Boolean = false,
    val liveTrackTitle: String = "",
    val selectedVariantId: String? = null,
    val selectedVariantLabel: String = "",
    val variants: List<DownloadVariant> = emptyList(),
    val chunks: List<DownloadChunk> = emptyList(),
    val segments: List<DownloadSegment> = emptyList(),
    val segmentsDoneCount: Int = 0,
    val segmentsTotalCount: Int = 0,
    val speedHistory: List<Long> = emptyList(),
    val meta: DownloadMediaMeta = DownloadMediaMeta()
) {
    val progressFraction: Float
        get() = when {
            state == DownloadState.COMPLETED -> 1f
            segmentsTotalCount > 0 && bytesTotal <= 0L ->
                (segmentsDoneCount.toFloat() / segmentsTotalCount.toFloat()).coerceIn(0f, 1f)
            bytesTotal > 0L -> (bytesDone.toFloat() / bytesTotal.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

data class DownloadEngineSettings(
    val wifiOnly: Boolean = false,
    val allowMetered: Boolean = true,
    val allowRoaming: Boolean = true,
    val maxConcurrentJobs: Int = 2,
    val turboMode: Boolean = false,
    val speedLimitBytesPerSec: Long = 0L,
    val defaultContainer: String = "MP4"
)

data class VaultStorageStats(
    val vaultUsedBytes: Long = 0L,
    val appFreeBytes: Long = 0L,
    val appTotalBytes: Long = 0L,
    val completedCount: Int = 0,
    val activeCount: Int = 0
)

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx <= 1) {
        String.format(Locale.US, "%.0f %s", value, units[unitIdx])
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIdx])
    }
}

fun formatDownloadSpeed(bps: Long): String {
    if (bps <= 0L) return "0 KB/s"
    return "${formatByteSize(bps)}/s"
}

fun formatEta(seconds: Long): String {
    if (seconds <= 0L || seconds > 86_400L * 7L) return "--"
    val h = seconds / 3600L
    val m = (seconds % 3600L) / 60L
    val s = seconds % 60L
    return when {
        h > 0L -> String.format(Locale.US, "%dh %02dm", h, m)
        m > 0L -> String.format(Locale.US, "%dm %02ds", m, s)
        else -> "${s}s"
    }
}

fun sanitizeDownloadFileName(raw: String, fallbackExt: String = "mp4"): String {
    val cleanExt = fallbackExt.trim().trimStart('.').lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]"), "")
        .ifBlank { "mp4" }
    val stripped = raw
        .substringBefore('?')
        .substringBefore('#')
        .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trim('.')
    val base = stripped.removeSuffix(".$cleanExt")
        .removeSuffix("." + cleanExt.uppercase(Locale.US))
        .replace(Regex("""[^A-Za-z0-9._()\- ]"""), "")
        .trim()
        .take(100)
        .ifBlank { "AVOPLAY_Media_${System.currentTimeMillis()}" }
    return "$base.$cleanExt"
}
