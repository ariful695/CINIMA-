package com.ariful.euthopiar.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.TreeMap

/**
 * Ported from Euthopiar: rewrites masqueraded CDN Content-Type headers (.html, .jpg, .png, /a, /b)
 * to `video/mp4` or `video/mp2t` so ExoPlayer binds the proper extractor instead of failing MIME sniffing.
 */
@OptIn(UnstableApi::class)
class MasqueradedMimeDataSource(
    private val upstream: DataSource,
    private val isMasqueradingEnabled: Boolean = true
) : DataSource {

    private var currentUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val originalHeaders = upstream.responseHeaders
        if (!isMasqueradingEnabled) return originalHeaders
        val uri = currentUri ?: return originalHeaders
        val uriStr = uri.toString().lowercase()
        val path = uri.path?.lowercase().orEmpty()
        val rawContentType = originalHeaders.entries
            .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
            ?.value?.firstOrNull()?.lowercase().orEmpty()

        val isAlreadyLegitMediaMime = rawContentType.contains("dash+xml") ||
            rawContentType.contains("apple.mpegurl") ||
            rawContentType.contains("x-mpegurl") ||
            rawContentType.startsWith("video/") ||
            rawContentType.startsWith("audio/") ||
            rawContentType == "application/octet-stream"
        val isPlaylistOrDynamicEndpoint = path.endsWith(".m3u8") ||
            path.endsWith(".m3u") ||
            path.endsWith(".mpd") ||
            path.endsWith(".php") ||
            uriStr.contains(".m3u8") ||
            uriStr.contains(".mpd") ||
            uriStr.contains("chunks=") ||
            uriStr.contains("playlist") ||
            uriStr.contains("chunklist")
        if (isAlreadyLegitMediaMime || isPlaylistOrDynamicEndpoint) return originalHeaders

        val isDisguisedMediaChunk = path.endsWith(".html") ||
            path.endsWith(".jpg") ||
            path.endsWith(".jpeg") ||
            path.endsWith(".png") ||
            path == "/a" ||
            path == "/b" ||
            rawContentType.startsWith("image/")

        if (isDisguisedMediaChunk) {
            val modified = TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER)
            modified.putAll(originalHeaders)
            val isMp4 = path.endsWith(".m4s") ||
                path.endsWith(".mp4") ||
                path == "/b" ||
                uriStr.contains("init-stream") ||
                uriStr.contains("chunk-stream") ||
                uriStr.contains(".m4s")
            val mime = if (isMp4) "video/mp4" else "video/mp2t"
            modified["Content-Type"] = listOf(mime)
            modified["content-type"] = listOf(mime)
            return modified
        }
        return originalHeaders
    }

    override fun close() {
        currentUri = null
        upstream.close()
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val isMasqueradingEnabled: Boolean = true
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return MasqueradedMimeDataSource(upstreamFactory.createDataSource(), isMasqueradingEnabled)
        }
    }
}
