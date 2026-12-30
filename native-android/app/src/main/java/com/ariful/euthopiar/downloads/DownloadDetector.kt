package com.ariful.euthopiar.downloads

import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLDecoder
import java.util.Locale

data class DetectionResult(
    val type: DownloadSourceType,
    val finalUrl: String,
    val mimeType: String = "",
    val contentLength: Long = -1L,
    val supportsRanges: Boolean = false,
    val etag: String = "",
    val lastModified: String = "",
    val suggestedFileName: String = "",
    val containerExt: String = "mp4",
    val icyMetaInt: Int = 0,
    val errorCode: DownloadErrorCode? = null,
    val errorMessage: String = ""
)

object DownloadDetector {

    private val DIRECT_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "flv", "wmv", "3gp", "m4v",
        "ts", "mp3", "aac", "m4a", "flac", "ogg", "opus", "wav", "zip"
    )

    private val LIVE_SCHEMES = setOf("rtmp", "rtmps", "rtsp", "rtp", "srt", "mms", "mmsh")

    /**
     * Fast offline protocol preview for the Add Link UI sheet (no network call).
     */
    fun quickDetectHint(rawUrl: String): DownloadSourceType {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return DownloadSourceType.UNKNOWN
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("inbuilt-torrent://") ||
            lower.startsWith("magnet:") ||
            lower.contains("/api/torrent/stream") ||
            lower.endsWith(".torrent") ||
            (lower.startsWith("file://") && lower.contains(".torrent"))
        ) {
            return DownloadSourceType.TORRENT
        }
        val scheme = lower.substringBefore("://", missingDelimiterValue = "")
        if (scheme in LIVE_SCHEMES) return DownloadSourceType.LIVE
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return DownloadSourceType.UNKNOWN
        }
        val path = runCatching { Uri.parse(trimmed).path.orEmpty() }
            .getOrDefault(trimmed.substringBefore('?'))
            .lowercase(Locale.US)
        val ext = path.substringAfterLast('.', missingDelimiterValue = "")
        return when {
            ext == "m3u8" || ext == "m3u" || path.contains(".m3u8") -> DownloadSourceType.HLS
            ext == "mpd" || path.contains(".mpd") -> DownloadSourceType.DASH
            ext == "torrent" -> DownloadSourceType.TORRENT
            ext in DIRECT_EXTENSIONS -> DownloadSourceType.DIRECT
            lower.contains("icecast") || lower.contains("shoutcast") || lower.contains("stream") -> DownloadSourceType.ICY
            else -> DownloadSourceType.DIRECT
        }
    }

    /**
     * Full 5-step detection pipeline from spec Section 6:
     * Scheme -> Path Extension -> HEAD (fallback GET Range: 0-0) -> First 2 KB Magic Bytes -> UNSUPPORTED_SOURCE
     */
    fun detect(
        client: OkHttpClient,
        rawUrl: String,
        headers: Map<String, String>
    ): DetectionResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return DetectionResult(
                type = DownloadSourceType.UNKNOWN,
                finalUrl = trimmed,
                errorCode = DownloadErrorCode.UNSUPPORTED_SOURCE,
                errorMessage = "Empty URL."
            )
        }
        val lower = trimmed.lowercase(Locale.US)

        // 1. Scheme check
        if (lower.startsWith("inbuilt-torrent://") || lower.startsWith("magnet:") || lower.contains("/api/torrent/stream")) {
            return DetectionResult(
                type = DownloadSourceType.TORRENT,
                finalUrl = trimmed,
                mimeType = "video/mp4",
                containerExt = "mp4"
            )
        }
        val scheme = lower.substringBefore("://", missingDelimiterValue = "")
        if (scheme in LIVE_SCHEMES) {
            return DetectionResult(
                type = DownloadSourceType.LIVE,
                finalUrl = trimmed,
                errorCode = DownloadErrorCode.UNSUPPORTED_SOURCE,
                errorMessage = "Live protocol (${scheme.uppercase(Locale.US)}) capture requires bundled native FFmpeg binaries. Use an HLS (.m3u8) live stream URL for in-app recording."
            )
        }
        if (lower.startsWith("file://") && lower.contains(".torrent")) {
            return DetectionResult(
                type = DownloadSourceType.TORRENT,
                finalUrl = trimmed,
                errorCode = DownloadErrorCode.TORRENT_ERROR,
                errorMessage = "Local .torrent files require a magnet link or HTTP URL."
            )
        }
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return DetectionResult(
                type = DownloadSourceType.UNKNOWN,
                finalUrl = trimmed,
                errorCode = DownloadErrorCode.UNSUPPORTED_SOURCE,
                errorMessage = "Unsupported URL scheme. Only http://, https://, and P2P links can be downloaded."
            )
        }

        // 2. Path extension hint (ignoring query string)
        val parsedUri = runCatching { Uri.parse(trimmed) }.getOrNull()
        val pathLower = parsedUri?.path.orEmpty().lowercase(Locale.US)
        val pathExt = pathLower.substringAfterLast('.', missingDelimiterValue = "")
        var hintType = when {
            pathExt == "m3u8" || pathExt == "m3u" -> DownloadSourceType.HLS
            pathExt == "mpd" -> DownloadSourceType.DASH
            pathExt == "torrent" -> DownloadSourceType.TORRENT
            pathExt in DIRECT_EXTENSIONS -> DownloadSourceType.DIRECT
            else -> DownloadSourceType.UNKNOWN
        }
        if (hintType == DownloadSourceType.TORRENT) {
            return DetectionResult(
                type = DownloadSourceType.TORRENT,
                finalUrl = trimmed,
                errorCode = DownloadErrorCode.TORRENT_ERROR,
                errorMessage = ".torrent downloads require jlibtorrent. Use a Direct MP4, HLS (.m3u8), or DASH (.mpd) URL instead."
            )
        }

        // 3. HEAD request (fallback to GET with Range: bytes=0-0 if HEAD refused)
        var finalUrl = trimmed
        var mime = ""
        var contentLength = -1L
        var supportsRanges = false
        var etag = ""
        var lastModified = ""
        var dispositionName = ""
        var icyMetaInt = 0
        var hasIcyHeader = false
        var httpCode = 0

        val (cleanInputUrl, mergedHeaders) = com.ariful.euthopiar.player.PlayerPlaybackNetworking.parseUrlAndInlineHeaders(trimmed, headers)
        val safeHeaders = com.ariful.euthopiar.player.PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        val probeClient = client.newBuilder()
            .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
        finalUrl = cleanInputUrl

        try {
            val headReq = buildRequest(cleanInputUrl, safeHeaders, isHead = true)
            probeClient.newCall(headReq).execute().use { res ->
                httpCode = res.code
                finalUrl = res.request.url.toString()
                if (res.isSuccessful) {
                    mime = res.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.US)
                    contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L
                    supportsRanges = res.header("Accept-Ranges")?.contains("bytes", true) == true && contentLength > 0L
                    etag = res.header("ETag").orEmpty().trim()
                    lastModified = res.header("Last-Modified").orEmpty().trim()
                    dispositionName = parseContentDispositionFilename(res.header("Content-Disposition").orEmpty())
                    icyMetaInt = res.header("icy-metaint")?.toIntOrNull() ?: 0
                    hasIcyHeader = res.headers.names().any { it.startsWith("icy-", ignoreCase = true) }
                }
            }
        } catch (_: IOException) {
            // Fall through to GET Range: bytes=0-0 probe
        }

        // Only abort immediately on HEAD 404; many CDNs reject HEAD with 401/403/405 while allowing GET Range
        if (httpCode == 404) {
            return DetectionResult(
                type = hintType,
                finalUrl = finalUrl,
                errorCode = DownloadErrorCode.HTTP_4XX,
                errorMessage = "Server returned HTTP 404 (not found)."
            )
        }

        var plainGetTried = false
        if (httpCode !in 200..299 || (mime.isBlank() && contentLength <= 0L)) {
            try {
                val rangeReq = buildRequest(finalUrl, safeHeaders, isHead = false)
                    .newBuilder()
                    .header("Range", "bytes=0-0")
                    .build()
                probeClient.newCall(rangeReq).execute().use { res ->
                    httpCode = res.code
                    finalUrl = res.request.url.toString()
                    if (res.code == 404) {
                        return DetectionResult(
                            type = hintType,
                            finalUrl = finalUrl,
                            errorCode = DownloadErrorCode.HTTP_4XX,
                            errorMessage = "Server returned HTTP 404."
                        )
                    }
                    if (res.isSuccessful || res.code == 206) {
                        mime = res.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.US)
                        val contentRange = res.header("Content-Range").orEmpty()
                        val totalFromRange = contentRange.substringAfter('/', missingDelimiterValue = "")
                            .trim()
                            .takeIf { it.isNotBlank() && it != "*" }
                            ?.toLongOrNull()
                        // On 206 responses for bytes=0-0, Content-Length is just 1 byte — only trust it on 200 OK
                        contentLength = if (res.code == 206) {
                            totalFromRange ?: -1L
                        } else {
                            res.header("Content-Length")?.toLongOrNull() ?: -1L
                        }
                        supportsRanges = (res.code == 206 || res.header("Accept-Ranges")?.contains("bytes", true) == true) && contentLength > 0L
                        etag = res.header("ETag").orEmpty().trim()
                        lastModified = res.header("Last-Modified").orEmpty().trim()
                        dispositionName = parseContentDispositionFilename(res.header("Content-Disposition").orEmpty())
                        icyMetaInt = res.header("icy-metaint")?.toIntOrNull() ?: 0
                        hasIcyHeader = res.headers.names().any { it.startsWith("icy-", ignoreCase = true) }
                    }
                }
            } catch (e: Exception) {
                if (e !is IOException && e !is IllegalArgumentException) throw e
                if (hintType == DownloadSourceType.UNKNOWN && e is IllegalArgumentException) {
                    return DetectionResult(
                        type = DownloadSourceType.UNKNOWN,
                        finalUrl = finalUrl,
                        errorCode = DownloadErrorCode.UNSUPPORTED_SOURCE,
                        errorMessage = e.localizedMessage ?: "Invalid URL or headers."
                    )
                }
            }

            // Some CDNs reject Range: bytes=0-0 with 403/405/416/454/457/461/501 while allowing a normal GET or alternate UA
            if (httpCode in setOf(401, 403, 405, 416, 454, 457, 461, 501) || (httpCode == 0 && mime.isBlank())) {
                plainGetTried = true
                val strippedHeaders = safeHeaders.filterKeys { k ->
                    !k.equals("Referer", true) && !k.equals("Origin", true)
                }
                val vlcUaHeaders = LinkedHashMap(safeHeaders).apply {
                    put("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
                }
                val desktopUaHeaders = LinkedHashMap(safeHeaders).apply {
                    put("User-Agent", com.ariful.euthopiar.player.PlayerPlaybackNetworking.DESKTOP_CHROME_USER_AGENT)
                }
                val probeHeadersList = buildList {
                    add(safeHeaders)
                    if (httpCode in setOf(403, 406, 454, 457, 461)) {
                        add(desktopUaHeaders)
                        add(vlcUaHeaders)
                    }
                    if ((httpCode == 401 || httpCode == 403 || httpCode == 406) && strippedHeaders.size < safeHeaders.size) {
                        add(strippedHeaders)
                    }
                }
                for ((attemptIdx, probeHeaders) in probeHeadersList.withIndex()) {
                    try {
                        val plainReq = buildRequest(finalUrl, probeHeaders, isHead = false)
                        probeClient.newCall(plainReq).execute().use { res ->
                            httpCode = res.code
                            finalUrl = res.request.url.toString()
                            if (res.code in setOf(401, 403, 404, 410, 429, 451, 452, 453, 455, 456, 458, 462, 463)) {
                                if (res.code in setOf(401, 403) && attemptIdx < probeHeadersList.lastIndex) {
                                    return@use
                                }
                                return DetectionResult(
                                    type = hintType,
                                    finalUrl = finalUrl,
                                    errorCode = DownloadErrorCode.HTTP_4XX,
                                    errorMessage = "Server returned HTTP ${res.code}."
                                )
                            }
                            if (res.isSuccessful) {
                                mime = res.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.US)
                                contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L
                                supportsRanges = res.header("Accept-Ranges")?.contains("bytes", true) == true && contentLength > 0L
                                etag = res.header("ETag").orEmpty().trim()
                                lastModified = res.header("Last-Modified").orEmpty().trim()
                                dispositionName = parseContentDispositionFilename(res.header("Content-Disposition").orEmpty())
                                icyMetaInt = res.header("icy-metaint")?.toIntOrNull() ?: 0
                                hasIcyHeader = res.headers.names().any { it.startsWith("icy-", ignoreCase = true) }
                                val stream = res.body?.byteStream()
                                if (stream != null) {
                                    val buf = ByteArray(2048)
                                    var totalRead = 0
                                    while (totalRead < buf.size) {
                                        val r = stream.read(buf, totalRead, buf.size - totalRead)
                                        if (r <= 0) break
                                        totalRead += r
                                    }
                                    if (totalRead > 0) {
                                        val bytes = buf.copyOf(totalRead)
                                        val headText = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
                                            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                                            .lowercase(Locale.US)
                                        if (headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                                            headText.startsWith("<head") || headText.startsWith("<body") ||
                                            headText.startsWith("{\"error\"")
                                        ) {
                                            return DetectionResult(
                                                type = DownloadSourceType.UNKNOWN,
                                                finalUrl = finalUrl,
                                                mimeType = mime,
                                                errorCode = DownloadErrorCode.HTTP_4XX,
                                                errorMessage = "Server returned an HTML/JSON error page instead of media."
                                            )
                                        }
                                        val (sniffedType, ext) = sniffMagicBytes(bytes)
                                        if (sniffedType != DownloadSourceType.UNKNOWN &&
                                            (hintType == DownloadSourceType.UNKNOWN ||
                                                sniffedType == DownloadSourceType.HLS ||
                                                sniffedType == DownloadSourceType.DASH)
                                        ) {
                                            hintType = sniffedType
                                            if (ext.isNotBlank()) mime = defaultMimeFor(sniffedType, ext)
                                        }
                                    }
                                }
                                return@use
                            }
                        }
                    } catch (e: IOException) {
                        if (attemptIdx == probeHeadersList.lastIndex && hintType == DownloadSourceType.UNKNOWN) {
                            return DetectionResult(
                                type = DownloadSourceType.UNKNOWN,
                                finalUrl = finalUrl,
                                errorCode = DownloadErrorCode.NETWORK,
                                errorMessage = e.localizedMessage ?: "Network probe failed."
                            )
                        }
                    } catch (e: IllegalArgumentException) {
                        if (hintType == DownloadSourceType.UNKNOWN) {
                            return DetectionResult(
                                type = DownloadSourceType.UNKNOWN,
                                finalUrl = finalUrl,
                                errorCode = DownloadErrorCode.UNSUPPORTED_SOURCE,
                                errorMessage = e.localizedMessage ?: "Invalid URL or headers."
                            )
                        }
                    }
                    if (httpCode in 200..299) break
                }
            } else if (httpCode == 401 || httpCode == 403) {
                return DetectionResult(
                    type = hintType,
                    finalUrl = finalUrl,
                    errorCode = DownloadErrorCode.HTTP_4XX,
                    errorMessage = "Server returned HTTP $httpCode."
                )
            }
        }

        // Reject obvious HTML/JSON error responses before classifying as downloadable media
        if (mime.contains("text/html") || mime.contains("application/json")) {
            return DetectionResult(
                type = DownloadSourceType.UNKNOWN,
                finalUrl = finalUrl,
                mimeType = mime,
                errorCode = DownloadErrorCode.HTTP_4XX,
                errorMessage = "Server returned an HTML/JSON page instead of a media stream."
            )
        }

        // Classify from Content-Type / ICY headers
        val typeFromHeader = when {
            mime == "application/vnd.apple.mpegurl" || mime == "application/x-mpegurl" || mime == "audio/mpegurl" ->
                DownloadSourceType.HLS
            mime == "application/dash+xml" ->
                DownloadSourceType.DASH
            mime == "application/x-bittorrent" ->
                DownloadSourceType.TORRENT
            hasIcyHeader && (mime.startsWith("audio/") || mime.isBlank()) ->
                DownloadSourceType.ICY
            mime.startsWith("video/") || mime.startsWith("audio/") || mime == "application/octet-stream" ->
                DownloadSourceType.DIRECT
            else -> DownloadSourceType.UNKNOWN
        }
        if (typeFromHeader != DownloadSourceType.UNKNOWN) {
            hintType = typeFromHeader
        }

        // 4. Sniff first 2 KB when still unknown or generic text/plain/octet-stream
        var sniffExt = ""
        if (!plainGetTried && (
                hintType == DownloadSourceType.UNKNOWN ||
                    mime.contains("text/") ||
                    (mime == "application/octet-stream" && pathExt !in DIRECT_EXTENSIONS)
                )
        ) {
            try {
                val sniffReq = buildRequest(finalUrl, safeHeaders, isHead = false)
                    .newBuilder()
                    .header("Range", "bytes=0-2047")
                    .build()
                probeClient.newCall(sniffReq).execute().use { res ->
                    if (res.isSuccessful || res.code == 206) {
                        val buf = ByteArray(2048)
                        val stream = res.body?.byteStream()
                        var totalRead = 0
                        if (stream != null) {
                            while (totalRead < buf.size) {
                                val r = stream.read(buf, totalRead, buf.size - totalRead)
                                if (r <= 0) break
                                totalRead += r
                            }
                        }
                        if (totalRead > 0) {
                            val bytes = buf.copyOf(totalRead)
                            val headText = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
                                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                                .lowercase(Locale.US)
                            if (headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                                headText.startsWith("<head") || headText.startsWith("<body") ||
                                headText.startsWith("{\"error\"")
                            ) {
                                return DetectionResult(
                                    type = DownloadSourceType.UNKNOWN,
                                    finalUrl = finalUrl,
                                    mimeType = mime,
                                    errorCode = DownloadErrorCode.HTTP_4XX,
                                    errorMessage = "Server returned an HTML/JSON error page instead of media."
                                )
                            }
                            val (sniffedType, ext) = sniffMagicBytes(bytes)
                            if (sniffedType != DownloadSourceType.UNKNOWN) {
                                hintType = sniffedType
                                sniffExt = ext
                            }
                        }
                    }
                }
            } catch (_: IOException) {
            } catch (_: IllegalArgumentException) {
            }
        }

        if (hintType == DownloadSourceType.TORRENT) {
            return DetectionResult(
                type = DownloadSourceType.TORRENT,
                finalUrl = finalUrl,
                errorCode = DownloadErrorCode.TORRENT_ERROR,
                errorMessage = "Torrent files require jlibtorrent. Use a Direct MP4, HLS (.m3u8), or DASH (.mpd) URL instead."
            )
        }

        if (hintType == DownloadSourceType.UNKNOWN) {
            // If we got an HTTP 200 direct response with binary length, fall back cautiously to DIRECT
            if (contentLength > 0L && !mime.contains("text/") && !mime.contains("json") && !mime.contains("xml")) {
                hintType = DownloadSourceType.DIRECT
            } else {
                return DetectionResult(
                    type = DownloadSourceType.UNKNOWN,
                    finalUrl = finalUrl,
                    mimeType = mime,
                    errorCode = DownloadErrorCode.UNSUPPORTED_SOURCE,
                    errorMessage = "Could not identify a playable media stream at this URL."
                )
            }
        }

        val finalPath = runCatching { Uri.parse(finalUrl).path.orEmpty() }.getOrDefault("")
        val urlFileName = finalPath.substringAfterLast('/').substringBefore('?').trim()
        val chosenExt = resolveExtension(hintType, dispositionName, urlFileName, mime, sniffExt)
        val rawName = dispositionName.ifBlank {
            runCatching { URLDecoder.decode(urlFileName, "UTF-8") }.getOrDefault(urlFileName)
        }
        return DetectionResult(
            type = hintType,
            finalUrl = finalUrl,
            mimeType = mime.ifBlank { defaultMimeFor(hintType, chosenExt) },
            contentLength = contentLength,
            supportsRanges = supportsRanges && hintType == DownloadSourceType.DIRECT,
            etag = etag,
            lastModified = lastModified,
            suggestedFileName = rawName,
            containerExt = chosenExt,
            icyMetaInt = icyMetaInt
        )
    }

    private fun sniffMagicBytes(bytes: ByteArray): Pair<DownloadSourceType, String> {
        val textPreview = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (textPreview.startsWith("#EXTM3U")) return DownloadSourceType.HLS to "mp4"
        if (textPreview.contains("<MPD", ignoreCase = true)) return DownloadSourceType.DASH to "mp4"
        if (textPreview.startsWith("d8:announce") || textPreview.startsWith("d10:")) {
            return DownloadSourceType.TORRENT to "torrent"
        }
        // MP4/MOV/M4V/3GP: 'ftyp' at offset 4
        if (bytes.size >= 8 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            return DownloadSourceType.DIRECT to "mp4"
        }
        // MKV / WebM: 1A 45 DF A3
        if (bytes.size >= 4 &&
            bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()
        ) {
            val isWebm = textPreview.contains("webm", ignoreCase = true)
            return DownloadSourceType.DIRECT to if (isWebm) "webm" else "mkv"
        }
        // AVI: RIFF....AVI
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'A'.code.toByte() && bytes[9] == 'V'.code.toByte() &&
            bytes[10] == 'I'.code.toByte()
        ) {
            return DownloadSourceType.DIRECT to "avi"
        }
        // FLV
        if (bytes.size >= 3 &&
            bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'V'.code.toByte()
        ) {
            return DownloadSourceType.DIRECT to "flv"
        }
        // WMV/ASF: 30 26 B2 75
        if (bytes.size >= 4 &&
            bytes[0] == 0x30.toByte() && bytes[1] == 0x26.toByte() &&
            bytes[2] == 0xB2.toByte() && bytes[3] == 0x75.toByte()
        ) {
            return DownloadSourceType.DIRECT to "wmv"
        }
        // MPEG-TS: 0x47 sync byte repeated every 188 bytes
        if (bytes.size >= 377 &&
            bytes[0] == 0x47.toByte() && bytes[188] == 0x47.toByte() && bytes[376] == 0x47.toByte()
        ) {
            return DownloadSourceType.DIRECT to "ts"
        }
        // MP3: ID3 or FF Fx
        if (bytes.size >= 3 &&
            bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()
        ) {
            return DownloadSourceType.DIRECT to "mp3"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0) {
            val isAdts = (bytes[1].toInt() and 0xF6) == 0xF0
            return DownloadSourceType.DIRECT to if (isAdts) "aac" else "mp3"
        }
        // ADIF AAC
        if (bytes.size >= 4 &&
            bytes[0] == 'A'.code.toByte() && bytes[1] == 'D'.code.toByte() &&
            bytes[2] == 'I'.code.toByte() && bytes[3] == 'F'.code.toByte()
        ) {
            return DownloadSourceType.DIRECT to "aac"
        }
        return DownloadSourceType.UNKNOWN to ""
    }

    private fun resolveExtension(
        type: DownloadSourceType,
        dispositionName: String,
        urlFileName: String,
        mime: String,
        sniffExt: String
    ): String {
        if (type == DownloadSourceType.ICY) {
            return if (mime.contains("aac")) "aac" else "mp3"
        }
        val dispExt = dispositionName.substringAfterLast('.', "").lowercase(Locale.US)
        if (dispExt in DIRECT_EXTENSIONS) return dispExt
        val urlExt = urlFileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (urlExt in DIRECT_EXTENSIONS) return urlExt
        if (sniffExt.isNotBlank()) return sniffExt
        return when {
            mime.contains("matroska") -> "mkv"
            mime.contains("webm") -> "webm"
            mime.contains("mp4") -> "mp4"
            mime.contains("mp2t") -> "ts"
            mime.contains("mpeg") -> "mp3"
            mime.contains("aac") -> "aac"
            mime.contains("ogg") -> "ogg"
            else -> "mp4"
        }
    }

    private fun defaultMimeFor(type: DownloadSourceType, ext: String): String = when {
        type == DownloadSourceType.ICY -> if (ext == "aac") "audio/aac" else "audio/mpeg"
        ext == "mkv" -> "video/x-matroska"
        ext == "webm" -> "video/webm"
        ext == "mp3" -> "audio/mpeg"
        ext == "m4a" -> "audio/mp4"
        ext == "aac" -> "audio/aac"
        ext == "ts" -> "video/mp2t"
        else -> "video/mp4"
    }

    private fun parseContentDispositionFilename(header: String): String {
        if (header.isBlank()) return ""
        val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE).find(header)
        if (utf8Match != null) {
            return runCatching { URLDecoder.decode(utf8Match.groupValues[1].trim('"', ' '), "UTF-8") }
                .getOrDefault("")
        }
        val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun buildRequest(url: String, headers: Map<String, String>, isHead: Boolean): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
        if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            builder.header("User-Agent", com.ariful.euthopiar.player.PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
        }
        headers.forEach { (k, v) ->
            val low = k.lowercase(Locale.US)
            if (low in setOf("range", "host", "content-length", "transfer-encoding", "connection", "accept-encoding", "x-feed-language", "x-server-name", "x-source-label")) {
                return@forEach
            }
            if (k.isNotBlank() && v.isNotBlank()) builder.header(k, v)
        }
        if (isHead) builder.head() else builder.get()
        return builder.build()
    }
}
