package com.ariful.euthopiar.player

import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.TreeMap

/**
 * Handles:
 * 1) ClearKey MPD ContentProtection + ISO BMFF v1 CENC PSSH injection for DASH streams
 *    that only advertise Widevine/PlayReady/mp4protection in their MPD.
 * 2) Disguised HLS playlists & MPEG-TS chunks served under non-video extensions
 *    (.png, .jpg, .html, .txt, .js) or prepended with fake image headers.
 */
@OptIn(UnstableApi::class)
class DisguisedHlsDataSource(
    private val upstream: DataSource,
    private val factory: Factory,
    private val initialMasterQuery: String? = null,
    private val initialMasterHeaders: Map<String, String> = emptyMap()
) : DataSource {

    private var currentDataSpec: DataSpec? = null
    private var prefixBuffer: ByteArray? = null
    private var prefixOffset: Int = 0
    private var prefixLimit: Int = 0
    private var bufferedOnlyMode: Boolean = false
    private var capturedUri: Uri? = null
    private var capturedResponseHeaders: Map<String, List<String>>? = null

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        prefixBuffer = null
        prefixOffset = 0
        prefixLimit = 0
        bufferedOnlyMode = false
        capturedUri = null
        capturedResponseHeaders = null

        var spec = dataSpec
        val uri = spec.uri
        val masterQuery = factory.sharedMasterQuery ?: initialMasterQuery
        val masterHost = factory.sharedMasterHost
        val uriHost = uri.host.orEmpty()
        val isSameHost = masterHost.isNullOrBlank() || uriHost.equals(masterHost, ignoreCase = true)
        val path = uri.path?.lowercase().orEmpty()
        val isProxyPath = path.contains("/api/stream-proxy") || path.contains("/api/proxy")
        val isDashSegment = path.endsWith(".m4s") || path.endsWith(".mp4") || path.endsWith(".m4a") ||
            path.endsWith(".cmfv") || path.endsWith(".cmfa") || path.endsWith(".cmf") ||
            uri.toString().contains("init", ignoreCase = true)
        if (!masterQuery.isNullOrBlank() && masterQuery.trim('&').isNotBlank() && uri.encodedQuery.isNullOrBlank() && !isProxyPath && isSameHost && !isDashSegment && !factory.sharedHasClearKeyDrm && factory.sharedClearKeyKids.isEmpty()) {
            if (!path.endsWith(".m3u8") && !path.endsWith(".m3u") && !path.endsWith(".mpd")) {
                val rebuilt = uri.buildUpon().encodedQuery(masterQuery).build()
                spec = spec.withUri(rebuilt)
            }
        }
        val headers = factory.sharedMasterHeaders.ifEmpty { initialMasterHeaders }
        if (headers.isNotEmpty()) {
            val merged = LinkedHashMap<String, String>(spec.httpRequestHeaders.size + headers.size)
            headers.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    val isSensitiveOriginHeader = k.equals("Cookie", ignoreCase = true)
                    if (!isSensitiveOriginHeader || isSameHost) {
                        merged[k] = v
                    }
                }
            }
            spec.httpRequestHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
            }
            spec = spec.buildUpon().setHttpRequestHeaders(merged).build()
        }
        currentDataSpec = spec
        val openedLen = upstream.open(spec)

        val ckKids = factory.sharedClearKeyKids
        val hasClearKeyDrm = factory.sharedHasClearKeyDrm || ckKids.isNotEmpty()
        val uriStr = spec.uri.toString().lowercase()
        val respHeaders = TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER).apply {
            putAll(upstream.responseHeaders)
        }
        val ct = respHeaders["Content-Type"]?.firstOrNull()?.lowercase().orEmpty()
        val isMediaSegment = path.endsWith(".m4s") || path.endsWith(".mp4") || path.endsWith(".ts") ||
            path.endsWith(".m4a") || path.endsWith(".m4v") || path.endsWith(".cmfv") ||
            path.endsWith(".cmfa") || path.endsWith(".cmf") || path.endsWith(".m3u8")
        val isMpdManifest = !isMediaSegment && hasClearKeyDrm && (
            path.endsWith(".mpd") || uriStr.contains(".mpd?") || uriStr.contains(".mpd&") ||
                uriStr.contains("%2empd") || ct.contains("dash+xml") || uriStr.contains("format=mpd")
            )

        if (isMpdManifest && spec.position == 0L) {
            capturedUri = upstream.uri ?: spec.uri
            val baos = ByteArrayOutputStream()
            val tmp = ByteArray(8192)
            var total = 0
            while (total < 2 * 1024 * 1024) {
                val n = upstream.read(tmp, 0, tmp.size)
                if (n == C.RESULT_END_OF_INPUT || n <= 0) break
                baos.write(tmp, 0, n)
                total += n
            }
            runCatching { upstream.close() }

            val rawBytes = baos.toByteArray()
            val rawXml = String(rawBytes, Charsets.UTF_8).replace("\uFEFF", "")
            val outBytes = if (rawXml.contains("<MPD", ignoreCase = true)) {
                val rewritten = runCatching { injectClearKeyContentProtection(rawXml, ckKids) }.getOrDefault(rawXml)
                rewritten.toByteArray(Charsets.UTF_8)
            } else {
                rawBytes
            }
            respHeaders.remove("Content-Encoding")
            respHeaders.remove("Transfer-Encoding")
            respHeaders["Content-Type"] = listOf("application/dash+xml; charset=utf-8")
            respHeaders["Content-Length"] = listOf(outBytes.size.toString())
            capturedResponseHeaders = respHeaders
            prefixBuffer = outBytes
            prefixOffset = 0
            prefixLimit = outBytes.size
            bufferedOnlyMode = true
            return outBytes.size.toLong()
        }

        // Pre-probe initial bytes for non-range requests so getResponseHeaders() has peekText immediately
        val isRangeSeek = spec.position > 0L
        val isExplicitManifest = path.endsWith(".m3u8") || path.endsWith(".m3u") || path.endsWith(".mpd") || uriStr.contains("format=m3u8")
        val isM4sOrMp4 = path.endsWith(".m4s") || path.endsWith(".mp4") || path.endsWith(".cmfv") || path.endsWith(".cmfa") || uriStr.contains(".m4s?") || uriStr.contains(".mp4?")
        val isKeyOrKeyPath = uriStr.contains("key=") || path.endsWith(".key") || ct.contains("application/binary")
        val isExplicitSegmentExt = path.endsWith(".ts") || path.endsWith(".aac") || path.endsWith(".mp3") || path.endsWith(".vtt") || path.endsWith(".srt")
        val mightBeDisguised = !isRangeSeek && !isExplicitManifest && !isM4sOrMp4 && !isKeyOrKeyPath && !isExplicitSegmentExt && !ct.startsWith("video/") && (
            ct.startsWith("image/") ||
                ct.startsWith("text/") ||
                ct.contains("application/octet-stream") ||
                ct.isBlank() ||
                path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".txt") || path.endsWith(".js") || path.endsWith(".webp") ||
                path.endsWith(".php")
        )

        if (mightBeDisguised) {
            val probeBuf = ByteArray(2048)
            val bytesRead = upstream.read(probeBuf, 0, probeBuf.size).coerceAtLeast(0)
            if (bytesRead > 0) {
                val fourcc = if (bytesRead >= 8) String(probeBuf, 4, 4, Charsets.US_ASCII) else ""
                val headStr = String(probeBuf, 0, minOf(bytesRead, 256), Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                val isStandardTs = probeBuf[0] == 0x47.toByte() && (bytesRead < 189 || probeBuf[188] == 0x47.toByte())
                val isPlaylistOrFmp4 =
                    headStr.startsWith("#EXTM3U", ignoreCase = true) ||
                        headStr.contains("<MPD", ignoreCase = true) ||
                        (fourcc in setOf("ftyp", "styp", "moof", "moov", "sidx", "emsg", "prft"))
                val hasFakeWrapperMagic = bytesRead >= 4 && (
                    (probeBuf[0] == 0x89.toByte() && probeBuf[1] == 0x50.toByte() && probeBuf[2] == 0x4E.toByte() && probeBuf[3] == 0x47.toByte()) ||
                        (probeBuf[0] == 0xFF.toByte() && probeBuf[1] == 0xD8.toByte() && probeBuf[2] == 0xFF.toByte()) ||
                        (probeBuf[0] == 0x47.toByte() && probeBuf[1] == 0x49.toByte() && probeBuf[2] == 0x46.toByte() && probeBuf[3] == 0x38.toByte()) ||
                        (probeBuf[0] == 0x52.toByte() && probeBuf[1] == 0x49.toByte() && probeBuf[2] == 0x46.toByte() && probeBuf[3] == 0x46.toByte()) ||
                        (probeBuf[0] == 0x42.toByte() && probeBuf[1] == 0x4D.toByte())
                )
                var syncOffset = 0
                if (!isStandardTs && !isPlaylistOrFmp4 && (ct.startsWith("image/") || hasFakeWrapperMagic) && bytesRead >= 188 * 2) {
                    for (i in 1 until (bytesRead - 188)) {
                        if (probeBuf[i] == 0x47.toByte() && probeBuf[i + 188] == 0x47.toByte()) {
                            syncOffset = i
                            break
                        }
                    }
                }
                prefixBuffer = probeBuf
                prefixOffset = syncOffset
                prefixLimit = bytesRead
            } else {
                prefixLimit = -1
            }
        } else {
            prefixLimit = -1
        }

        return openedLen
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bufferedOnlyMode) {
            val pBuf = prefixBuffer ?: return C.RESULT_END_OF_INPUT
            val available = prefixLimit - prefixOffset
            if (available <= 0) return C.RESULT_END_OF_INPUT
            val bytesToCopy = minOf(length, available)
            System.arraycopy(pBuf, prefixOffset, buffer, offset, bytesToCopy)
            prefixOffset += bytesToCopy
            return bytesToCopy
        }

        val pBuf = prefixBuffer
        if (pBuf != null && prefixOffset < prefixLimit) {
            val available = prefixLimit - prefixOffset
            val bytesToCopy = minOf(length, available)
            System.arraycopy(pBuf, prefixOffset, buffer, offset, bytesToCopy)
            prefixOffset += bytesToCopy
            if (prefixOffset >= prefixLimit) {
                prefixBuffer = null
            }
            return bytesToCopy
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = capturedUri ?: upstream.uri ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        capturedResponseHeaders?.let { return it }
        val original = upstream.responseHeaders
        val headers = TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER)
        headers.putAll(original)
        val uri = currentDataSpec?.uri ?: upstream.uri
        val uriStr = uri?.toString()?.lowercase().orEmpty()
        val path = uri?.path?.lowercase().orEmpty()
        val isPlaylist = path.endsWith(".m3u8") || path.endsWith(".m3u") || path.endsWith(".mpd") || uriStr.contains("format=m3u8")
        val isFmp4 = path.endsWith(".m4s") || path.endsWith(".mp4") || path.endsWith(".cmfv") || path.endsWith(".cmfa") || uriStr.contains(".m4s?") || uriStr.contains(".mp4?")
        if (!isPlaylist && !isFmp4) {
            val rawContentType = headers["Content-Type"]?.firstOrNull()?.lowercase().orEmpty()
            val isDisguisedExt = path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".txt") || path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".webp") ||
                path.endsWith(".php") ||
                uriStr.contains(".png?") || uriStr.contains(".jpg?") || uriStr.contains(".jpeg?") ||
                uriStr.contains(".txt?") || uriStr.contains(".js?")
            val isBinaryGenericMime = rawContentType.contains("application/octet-stream") || rawContentType.isBlank()
            val isExplicitDisguisedMime = rawContentType.startsWith("image/") ||
                rawContentType.startsWith("text/plain") ||
                rawContentType.startsWith("text/javascript") ||
                rawContentType.startsWith("application/javascript") ||
                rawContentType.startsWith("text/html")
            if (isDisguisedExt || isExplicitDisguisedMime || isBinaryGenericMime) {
                val pBuf = prefixBuffer
                val validLen = if (pBuf != null) (prefixLimit - prefixOffset).coerceAtLeast(0) else 0
                val peekText = if (pBuf != null && validLen > 0) {
                    String(pBuf, prefixOffset, minOf(validLen, 128), Charsets.UTF_8)
                        .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                } else ""
                val isTsSync = pBuf != null && validLen > 0 && pBuf[prefixOffset] == 0x47.toByte() &&
                    (validLen <= 188 || (prefixOffset + 188 < prefixLimit && pBuf[prefixOffset + 188] == 0x47.toByte()))
                val fourcc = if (pBuf != null && validLen >= 8) {
                    String(pBuf, prefixOffset + 4, 4, Charsets.US_ASCII)
                } else ""
                val isMp4Magic = fourcc in setOf("ftyp", "styp", "moof", "moov")
                val isMkvMagic = pBuf != null && validLen >= 4 &&
                    pBuf[prefixOffset] == 0x1A.toByte() &&
                    pBuf[prefixOffset + 1] == 0x45.toByte() &&
                    pBuf[prefixOffset + 2] == 0xDF.toByte() &&
                    pBuf[prefixOffset + 3] == 0xA3.toByte()
                val assignedMime = when {
                    peekText.startsWith("#EXTM3U", ignoreCase = true) -> "application/vnd.apple.mpegurl"
                    peekText.contains("<MPD", ignoreCase = true) -> "application/dash+xml"
                    peekText.startsWith("<!doctype", ignoreCase = true) ||
                        peekText.startsWith("<html", ignoreCase = true) ||
                        peekText.startsWith("<?xml", ignoreCase = true) ||
                        peekText.startsWith("{\"error\"", ignoreCase = true) -> null
                    isMp4Magic -> "video/mp4"
                    isMkvMagic -> "video/x-matroska"
                    isTsSync || isDisguisedExt || isExplicitDisguisedMime -> "video/mp2t"
                    else -> null
                }
                if (assignedMime != null) {
                    headers["Content-Type"] = listOf(assignedMime)
                }
            }
        }
        return headers
    }

    override fun close() {
        val wasBufferedOnly = bufferedOnlyMode
        prefixBuffer = null
        prefixOffset = 0
        prefixLimit = 0
        bufferedOnlyMode = false
        capturedUri = null
        capturedResponseHeaders = null
        currentDataSpec = null
        if (!wasBufferedOnly) {
            upstream.close()
        }
    }

    private fun decodeKidTo16Bytes(rawKid: String): ByteArray? {
        val clean = rawKid.trim()
        val hex = clean.replace(Regex("[^0-9a-fA-F]"), "")
        if (hex.length == 32 && clean.replace("-", "").matches(Regex("^[0-9a-fA-F]{32}$"))) {
            return ByteArray(16) { idx -> hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte() }
        }
        return runCatching {
            val norm = clean.replace("-", "+").replace("_", "/")
            val padded = when (norm.length % 4) {
                2 -> "$norm=="
                3 -> "$norm="
                else -> norm
            }
            val decoded = Base64.decode(padded, Base64.DEFAULT)
            if (decoded.size == 16) decoded else null
        }.getOrNull()
    }

    private fun buildCommonPsshBase64(rawKids: List<String>): String? {
        val seen = HashSet<String>()
        val kidBytesList = ArrayList<ByteArray>()
        rawKids.forEach { raw ->
            val bytes = decodeKidTo16Bytes(raw)
            if (bytes != null) {
                val key = bytes.joinToString("") { "%02x".format(it) }
                if (seen.add(key)) kidBytesList.add(bytes)
            }
        }
        if (kidBytesList.isEmpty()) return null

        val totalSize = 32 + 16 * kidBytesList.size
        val buf = ByteBuffer.allocate(totalSize)
        buf.putInt(totalSize)
        buf.put("pssh".toByteArray(Charsets.US_ASCII))
        buf.putInt(0x01000000) // version 1, flags 0
        // Common SystemID 1077efec-c0b2-4d02-ace3-3c1e52e2fb4b
        val commonUuidHex = "1077efecc0b24d02ace33c1e52e2fb4b"
        for (i in 0 until 16) {
            buf.put(commonUuidHex.substring(i * 2, i * 2 + 2).toInt(16).toByte())
        }
        buf.putInt(kidBytesList.size)
        kidBytesList.forEach { buf.put(it) }
        return Base64.encodeToString(buf.array(), Base64.NO_WRAP)
    }

    private fun injectClearKeyContentProtection(mpdXml: String, configuredKids: List<String>): String = try {
        fun stripUuid(uuid: String, xml: String): String {
            val re = Regex(
                "<ContentProtection\\b[^>]*$uuid[^>]*(?:/>|>[\\s\\S]*?</ContentProtection>)",
                setOf(RegexOption.IGNORE_CASE)
            )
            return re.replace(xml, "")
        }

        var out = stripUuid("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed", mpdXml)
        out = stripUuid("9a04f079-9840-4286-ab92-e65be0885f95", out)
        out = stripUuid("94ce86fb-07ff-4f43-adb8-93d2fa968ca2", out)

        val hasClearKeyUuid = out.contains("e2719d58-a985-b3c9-781a-b030af78d30e", ignoreCase = true)
        val hasPsshOrCommon = out.contains("<cenc:pssh", ignoreCase = true) ||
            out.contains("1077efec-c0b2-4d02-ace3-3c1e52e2fb4b", ignoreCase = true)
        if (hasClearKeyUuid && hasPsshOrCommon) {
            out
        } else {
            val mpdKids = Regex("(?:[a-z0-9_]+:)?default_KID=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                .findAll(out)
                .map { it.groupValues[1] }
                .toList()
            val safeFirstKid = mpdKids.firstOrNull()
                ?.replace(Regex("[^0-9a-fA-F\\-]"), "")
                ?.takeIf { it.isNotBlank() }
            val kidAttr = if (!safeFirstKid.isNullOrBlank()) " cenc:default_KID=\"$safeFirstKid\"" else ""
            val psshB64 = buildCommonPsshBase64(mpdKids.ifEmpty { configuredKids })

            val clearKeyBlocks = if (!psshB64.isNullOrBlank()) {
                """
                <ContentProtection schemeIdUri="urn:uuid:e2719d58-a985-b3c9-781a-b030af78d30e" value="ClearKey1.0"$kidAttr xmlns:cenc="urn:mpeg:cenc:2013">
                  <cenc:pssh>$psshB64</cenc:pssh>
                </ContentProtection>
                <ContentProtection schemeIdUri="urn:uuid:1077efec-c0b2-4d02-ace3-3c1e52e2fb4b" value="ClearKey1.0"$kidAttr xmlns:cenc="urn:mpeg:cenc:2013">
                  <cenc:pssh>$psshB64</cenc:pssh>
                </ContentProtection>
                """.trimIndent()
            } else {
                """
                <ContentProtection schemeIdUri="urn:uuid:e2719d58-a985-b3c9-781a-b030af78d30e" value="ClearKey1.0"$kidAttr xmlns:cenc="urn:mpeg:cenc:2013"/>
                <ContentProtection schemeIdUri="urn:uuid:1077efec-c0b2-4d02-ace3-3c1e52e2fb4b" value="ClearKey1.0"$kidAttr xmlns:cenc="urn:mpeg:cenc:2013"/>
                """.trimIndent()
            }

            val mp4ProtRegex = Regex(
                "(<ContentProtection\\b[^>]*urn:mpeg:dash:mp4protection:2011[^>]*(?:/>|>[\\s\\S]*?</ContentProtection>))",
                RegexOption.IGNORE_CASE
            )
            var injected = false
            out = mp4ProtRegex.replace(out) { m ->
                injected = true
                "${m.value}\n$clearKeyBlocks"
            }
            if (!injected) {
                val adaptRegex = Regex("(<AdaptationSet\\b[^>]*>)", RegexOption.IGNORE_CASE)
                out = adaptRegex.replace(out) { m -> "${m.value}\n$clearKeyBlocks" }
            }
            out
        }
    } catch (_: Throwable) {
        mpdXml
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        initialMasterUrl: String? = null,
        initialMasterHeaders: Map<String, String> = emptyMap(),
        initialClearKeyKids: List<String> = emptyList(),
        initialHasClearKeyDrm: Boolean = initialClearKeyKids.isNotEmpty()
    ) : DataSource.Factory {
        @Volatile
        var sharedMasterHost: String? = initialMasterUrl?.let { runCatching { Uri.parse(it).host }.getOrNull() }

        @Volatile
        var sharedMasterQuery: String? = initialMasterUrl?.let { runCatching { Uri.parse(it).encodedQuery }.getOrNull() }

        @Volatile
        var sharedMasterHeaders: Map<String, String> = initialMasterHeaders

        @Volatile
        var sharedClearKeyKids: List<String> = initialClearKeyKids

        @Volatile
        var sharedHasClearKeyDrm: Boolean = initialHasClearKeyDrm

        fun updateActiveSource(
            url: String?,
            headers: Map<String, String>,
            clearKeyKids: List<String> = emptyList(),
            hasClearKeyDrm: Boolean = clearKeyKids.isNotEmpty()
        ) {
            sharedMasterHost = url?.let { runCatching { Uri.parse(it).host }.getOrNull() }
            sharedMasterQuery = url?.let { runCatching { Uri.parse(it).encodedQuery }.getOrNull() }
            sharedMasterHeaders = headers
            sharedClearKeyKids = clearKeyKids
            sharedHasClearKeyDrm = hasClearKeyDrm || clearKeyKids.isNotEmpty()
        }

        override fun createDataSource(): DataSource {
            return DisguisedHlsDataSource(
                upstream = upstreamFactory.createDataSource(),
                factory = this,
                initialMasterQuery = sharedMasterQuery,
                initialMasterHeaders = sharedMasterHeaders
            )
        }
    }
}
