package com.ariful.euthopiar.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.TreeMap

/**
 * Ported from Euthopiar: handles disguised HLS playlists & MPEG-TS chunks served under
 * non-video extensions (.png, .jpg, .html, .txt, .js) or prepended with fake image headers.
 * Strips prepended bytes up to MPEG-TS 0x47 sync byte or #EXTM3U and fixes response MIME types.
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

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        prefixBuffer = null
        prefixOffset = 0
        prefixLimit = 0

        var spec = dataSpec
        val uri = spec.uri
        val masterQuery = factory.sharedMasterQuery ?: initialMasterQuery
        val path = uri.path?.lowercase().orEmpty()
        val isProxyPath = path.contains("/api/stream-proxy") || path.contains("/api/proxy")
        if (!masterQuery.isNullOrBlank() && uri.encodedQuery.isNullOrBlank() && !isProxyPath) {
            if (!path.endsWith(".m3u8") && !path.endsWith(".m3u") && !path.endsWith(".mpd")) {
                val rebuilt = uri.buildUpon().encodedQuery(masterQuery).build()
                spec = spec.withUri(rebuilt)
            }
        }
        val headers = factory.sharedMasterHeaders.ifEmpty { initialMasterHeaders }
        if (headers.isNotEmpty()) {
            val merged = LinkedHashMap<String, String>(spec.httpRequestHeaders.size + headers.size)
            merged.putAll(headers)
            spec.httpRequestHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
            }
            spec = spec.buildUpon().setHttpRequestHeaders(merged).build()
        }
        currentDataSpec = spec
        return upstream.open(spec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (prefixBuffer == null && prefixLimit == 0) {
            val uriStr = (currentDataSpec?.uri ?: upstream.uri)?.toString()?.lowercase().orEmpty()
            val path = (currentDataSpec?.uri ?: upstream.uri)?.path?.lowercase().orEmpty()
            val isPlaylist = path.endsWith(".m3u8") || path.endsWith(".m3u") || uriStr.contains("format=m3u8")
            val isM4sOrMp4 = path.endsWith(".m4s") || path.endsWith(".mp4") || uriStr.contains(".m4s?") || uriStr.contains(".mp4?")
            val ct = upstream.responseHeaders.entries
                .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
                ?.value?.firstOrNull()?.lowercase().orEmpty()
            val mightBeDisguised = !isPlaylist && !isM4sOrMp4 && (
                ct.startsWith("image/") ||
                    ct.startsWith("text/") ||
                    path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                    path.endsWith(".txt") || path.endsWith(".js") || path.endsWith(".webp")
                )
            if (mightBeDisguised) {
                val probeBuf = ByteArray(2048)
                var bytesRead = 0
                while (bytesRead < probeBuf.size) {
                    val n = upstream.read(probeBuf, bytesRead, probeBuf.size - bytesRead)
                    if (n <= 0) break
                    bytesRead += n
                }
                if (bytesRead <= 0) return -1
                val fourcc = if (bytesRead >= 8) String(probeBuf, 4, 4, Charsets.US_ASCII) else ""
                val isStandardTs = probeBuf[0] == 0x47.toByte() && (bytesRead < 189 || probeBuf[188] == 0x47.toByte())
                val isPlaylistOrFmp4 =
                    (bytesRead >= 7 && String(probeBuf, 0, 7, Charsets.US_ASCII).startsWith("#EXTM3U")) ||
                        (fourcc in setOf("ftyp", "styp", "moof", "moov", "sidx", "emsg", "prft"))
                var syncOffset = 0
                if (!isStandardTs && !isPlaylistOrFmp4 && bytesRead >= 188 * 2) {
                    for (i in 0 until (bytesRead - 188)) {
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

    override fun getUri(): Uri? = upstream.uri ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val original = upstream.responseHeaders
        val headers = TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER)
        headers.putAll(original)
        val uri = currentDataSpec?.uri ?: upstream.uri
        val uriStr = uri?.toString()?.lowercase().orEmpty()
        val path = uri?.path?.lowercase().orEmpty()
        val isPlaylist = path.endsWith(".m3u8") || path.endsWith(".m3u") || uriStr.contains("format=m3u8")
        val isFmp4 = path.endsWith(".m4s") || path.endsWith(".mp4") || uriStr.contains(".m4s?") || uriStr.contains(".mp4?")
        if (!isPlaylist && !isFmp4) {
            val rawContentType = headers["Content-Type"]?.firstOrNull()?.lowercase().orEmpty()
            val isDisguisedExt = path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".txt") || path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".webp") ||
                uriStr.contains(".png?") || uriStr.contains(".jpg?") || uriStr.contains(".jpeg?") ||
                uriStr.contains(".txt?") || uriStr.contains(".js?")
            val isDisguisedMime = rawContentType.startsWith("image/") ||
                rawContentType.startsWith("text/plain") ||
                rawContentType.startsWith("text/javascript") ||
                rawContentType.startsWith("application/javascript")
            if (isDisguisedExt || isDisguisedMime) {
                headers["Content-Type"] = listOf("video/mp2t")
            }
        }
        return headers
    }

    override fun close() {
        prefixBuffer = null
        prefixOffset = 0
        prefixLimit = 0
        currentDataSpec = null
        upstream.close()
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        initialMasterUrl: String? = null,
        initialMasterHeaders: Map<String, String> = emptyMap()
    ) : DataSource.Factory {
        @Volatile
        var sharedMasterQuery: String? = initialMasterUrl?.let { runCatching { Uri.parse(it).encodedQuery }.getOrNull() }

        @Volatile
        var sharedMasterHeaders: Map<String, String> = initialMasterHeaders

        fun updateActiveSource(url: String?, headers: Map<String, String>) {
            sharedMasterQuery = url?.let { runCatching { Uri.parse(it).encodedQuery }.getOrNull() }
            sharedMasterHeaders = headers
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
