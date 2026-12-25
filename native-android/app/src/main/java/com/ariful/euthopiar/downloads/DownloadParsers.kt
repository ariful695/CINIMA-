package com.ariful.euthopiar.downloads

import android.util.Xml
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URI
import java.util.Locale
import kotlin.math.ceil

sealed class HlsPlaylistResult {
    data class Master(val variants: List<DownloadVariant>) : HlsPlaylistResult()
    data class Media(
        val segments: List<DownloadSegment>,
        val targetDurationSec: Double,
        val mediaSequence: Long,
        val isLive: Boolean,
        val isFmp4: Boolean,
        val hasDrm: Boolean,
        val drmMessage: String = ""
    ) : HlsPlaylistResult()
}

data class DashManifestResult(
    val variants: List<DownloadVariant>,
    val isDynamic: Boolean,
    val hasDrm: Boolean,
    val drmMessage: String = ""
)

data class DashTrackSegments(
    val segments: List<DownloadSegment>,
    val initUrl: String?,
    val mimeType: String,
    val containerExt: String
)

object DownloadParsers {

    fun resolveRelativeUrl(baseUrl: String, ref: String): String {
        val clean = ref.trim()
        if (clean.isBlank()) return clean
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
        val encodedRef = if (clean.contains(' ')) clean.replace(" ", "%20") else clean
        baseUrl.toHttpUrlOrNull()?.resolve(encodedRef)?.toString()?.let { return it }
        return runCatching {
            URI(baseUrl).resolve(encodedRef).toString()
        }.getOrDefault(clean)
    }

    private fun parseHlsAttributes(line: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        val body = line.substringAfter(':', "")
        val regex = Regex("""([A-Z0-9\-]+)=("([^"]*)"|[^,]*)""")
        regex.findAll(body).forEach { m ->
            val key = m.groupValues[1].uppercase(Locale.US)
            val value = if (m.groupValues[2].startsWith('"')) m.groupValues[3] else m.groupValues[2]
            out[key] = value.trim()
        }
        return out
    }

    fun parseHlsPlaylist(body: String, baseUrl: String): HlsPlaylistResult {
        val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val isMaster = lines.any { it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }

        if (isMaster) {
            val audioByGroup = mutableMapOf<String, MutableList<Map<String, String>>>()
            val subByGroup = mutableMapOf<String, MutableList<Map<String, String>>>()
            val variants = mutableListOf<DownloadVariant>()

            for (i in lines.indices) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) {
                    val attrs = parseHlsAttributes(line)
                    val groupId = attrs["GROUP-ID"].orEmpty()
                    when (attrs["TYPE"]?.uppercase(Locale.US)) {
                        "AUDIO" -> if (groupId.isNotBlank()) audioByGroup.getOrPut(groupId) { mutableListOf() }.add(attrs)
                        "SUBTITLES" -> if (groupId.isNotBlank()) subByGroup.getOrPut(groupId) { mutableListOf() }.add(attrs)
                    }
                }
            }

            var idx = 0
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                    val attrs = parseHlsAttributes(line)
                    var nextIdx = i + 1
                    while (nextIdx < lines.size && lines[nextIdx].startsWith("#")) nextIdx++
                    if (nextIdx < lines.size) {
                        val variantUrl = resolveRelativeUrl(baseUrl, lines[nextIdx])
                        val bw = attrs["BANDWIDTH"]?.toLongOrNull() ?: attrs["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: 0L
                        val res = attrs["RESOLUTION"].orEmpty()
                        val height = res.substringAfter('x', "").toIntOrNull() ?: 0
                        val codecs = attrs["CODECS"].orEmpty()
                        val fps = attrs["FRAME-RATE"]?.toDoubleOrNull() ?: 0.0
                        val audioGroup = attrs["AUDIO"].orEmpty()
                        val subGroup = attrs["SUBTITLES"].orEmpty()
                        val audioOptions = audioByGroup[audioGroup].orEmpty()
                        val bestAudio = audioOptions.firstOrNull { it["DEFAULT"] == "YES" && !it["URI"].isNullOrBlank() }
                            ?: audioOptions.firstOrNull { !it["URI"].isNullOrBlank() }
                        val audioUrl = bestAudio?.get("URI")?.takeIf { it.isNotBlank() }?.let { resolveRelativeUrl(baseUrl, it) }
                        val audioLang = bestAudio?.get("LANGUAGE")?.ifBlank { bestAudio["NAME"].orEmpty() }.orEmpty()
                        val subUrl = subByGroup[subGroup]?.firstOrNull { !it["URI"].isNullOrBlank() }
                            ?.get("URI")?.let { resolveRelativeUrl(baseUrl, it) }
                        val label = buildString {
                            if (height > 0) append("${height}p")
                            else if (res.isNotBlank()) append(res)
                            else if (bw > 0) append("${bw / 1000} kbps")
                            else append("Variant ${idx + 1}")
                            if (fps >= 49.0) append(" ${fps.toInt()}fps")
                            if (audioLang.isNotBlank()) append(" · $audioLang")
                        }
                        variants.add(
                            DownloadVariant(
                                id = "hls-v-$idx",
                                label = label,
                                resolution = res,
                                bandwidthBps = bw,
                                codecs = codecs,
                                language = audioLang,
                                frameRate = fps,
                                url = variantUrl,
                                audioUrl = audioUrl,
                                subtitleUrl = subUrl
                            )
                        )
                        idx++
                    }
                    i = nextIdx + 1
                } else {
                    i++
                }
            }
            val sorted = variants.sortedWith(
                compareByDescending<DownloadVariant> {
                    it.resolution.substringAfter('x', "").toIntOrNull() ?: 0
                }.thenByDescending { it.bandwidthBps }
            )
            return HlsPlaylistResult.Master(sorted)
        }

        // Media playlist parsing
        var targetDuration = 6.0
        var mediaSequence = 0L
        var endList = false
        var currentKeyUrl: String? = null
        var currentIvHex: String? = null
        var hasDrm = false
        var drmMessage = ""
        var currentDuration = 0.0
        var currentByteRangeStart = -1L
        var currentByteRangeEnd = -1L
        var lastRangeEndByUrl = mutableMapOf<String, Long>()
        var isFmp4 = false
        val segments = mutableListOf<DownloadSegment>()
        var seqCursor = 0L

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-TARGETDURATION:", true) -> {
                    targetDuration = line.substringAfter(':').trim().toDoubleOrNull() ?: 6.0
                }
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", true) -> {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    seqCursor = mediaSequence
                }
                line.startsWith("#EXT-X-ENDLIST", true) -> {
                    endList = true
                }
                line.startsWith("#EXT-X-SESSION-KEY:", true) -> {
                    val attrs = parseHlsAttributes(line)
                    val method = attrs["METHOD"]?.uppercase(Locale.US).orEmpty().ifBlank { "DRM" }
                    hasDrm = true
                    drmMessage = "Stream uses session DRM ($method / #EXT-X-SESSION-KEY) unavailable for offline download."
                }
                line.startsWith("#EXT-X-KEY:", true) -> {
                    val attrs = parseHlsAttributes(line)
                    val method = attrs["METHOD"]?.uppercase(Locale.US).orEmpty()
                    val uri = attrs["URI"].orEmpty()
                    when (method) {
                        "NONE", "" -> {
                            currentKeyUrl = null
                            currentIvHex = null
                        }
                        "AES-128" -> {
                            if (uri.startsWith("skd://", ignoreCase = true)) {
                                hasDrm = true
                                drmMessage = "Stream uses FairPlay DRM (skd://) unavailable offline."
                            } else {
                                currentKeyUrl = if (uri.isNotBlank()) resolveRelativeUrl(baseUrl, uri) else null
                                currentIvHex = attrs["IV"]?.removePrefix("0x")?.removePrefix("0X")?.trim()
                            }
                        }
                        else -> {
                            hasDrm = true
                            drmMessage = "Encrypted stream ($method) cannot be saved offline."
                        }
                    }
                }
                line.startsWith("#EXT-X-MAP:", true) -> {
                    val attrs = parseHlsAttributes(line)
                    val mapUri = attrs["URI"].orEmpty()
                    if (mapUri.isNotBlank()) {
                        isFmp4 = true
                        val resolved = resolveRelativeUrl(baseUrl, mapUri)
                        val br = attrs["BYTERANGE"]?.let { parseByteRange(it, lastRangeEndByUrl[resolved] ?: 0L) }
                        if (br != null) lastRangeEndByUrl[resolved] = br.second + 1L
                        segments.add(
                            DownloadSegment(
                                index = -1,
                                trackType = TrackType.VIDEO,
                                url = resolved,
                                byteRangeStart = br?.first ?: -1L,
                                byteRangeEnd = br?.second ?: -1L,
                                keyUrl = currentKeyUrl,
                                ivHex = currentIvHex,
                                mediaSequence = seqCursor,
                                isInit = true
                            )
                        )
                    }
                }
                line.startsWith("#EXTINF:", true) -> {
                    currentDuration = line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                }
                line.startsWith("#EXT-X-BYTERANGE:", true) -> {
                    val spec = line.substringAfter(':').trim()
                    val parsed = parseByteRange(spec, 0L)
                    if (parsed != null) {
                        currentByteRangeStart = parsed.first
                        currentByteRangeEnd = parsed.second
                    }
                }
                line.startsWith("#") -> {
                    // Ignore other tags (e.g. discontinuity markers handled during assembly)
                }
                else -> {
                    val segUrl = resolveRelativeUrl(baseUrl, line)
                    var rangeStart = currentByteRangeStart
                    var rangeEnd = currentByteRangeEnd
                    if (rangeStart >= 0L && rangeEnd >= rangeStart) {
                        lastRangeEndByUrl[segUrl] = rangeEnd + 1L
                    } else if (rangeStart == -2L && rangeEnd > 0L) {
                        // Omitted offset: continue from previous range of the same resource
                        val prevEnd = lastRangeEndByUrl[segUrl] ?: 0L
                        rangeStart = prevEnd
                        rangeEnd = prevEnd + rangeEnd - 1L
                        lastRangeEndByUrl[segUrl] = rangeEnd + 1L
                    }
                    segments.add(
                        DownloadSegment(
                            index = segments.count { !it.isInit },
                            trackType = TrackType.VIDEO,
                            url = segUrl,
                            byteRangeStart = rangeStart,
                            byteRangeEnd = rangeEnd,
                            durationSec = currentDuration,
                            keyUrl = currentKeyUrl,
                            ivHex = currentIvHex,
                            mediaSequence = seqCursor,
                            isInit = false
                        )
                    )
                    seqCursor++
                    currentDuration = 0.0
                    currentByteRangeStart = -1L
                    currentByteRangeEnd = -1L
                }
            }
        }

        return HlsPlaylistResult.Media(
            segments = segments,
            targetDurationSec = targetDuration,
            mediaSequence = mediaSequence,
            isLive = !endList && segments.isNotEmpty(),
            isFmp4 = isFmp4,
            hasDrm = hasDrm,
            drmMessage = drmMessage
        )
    }

    private fun parseByteRange(spec: String, fallbackOffset: Long): Pair<Long, Long>? {
        val lenStr = spec.substringBefore('@').trim()
        val len = lenStr.toLongOrNull() ?: return null
        if (len <= 0L) return null
        return if (spec.contains('@')) {
            val offset = spec.substringAfter('@').trim().toLongOrNull() ?: fallbackOffset
            offset to (offset + len - 1L)
        } else {
            -2L to len
        }
    }

    fun parseIsoDurationSec(raw: String): Double {
        if (raw.isBlank()) return 0.0
        val regex = Regex("""P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?""", RegexOption.IGNORE_CASE)
        val m = regex.find(raw.trim()) ?: return 0.0
        val days = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val hours = m.groupValues[2].toDoubleOrNull() ?: 0.0
        val mins = m.groupValues[3].toDoubleOrNull() ?: 0.0
        val secs = m.groupValues[4].toDoubleOrNull() ?: 0.0
        return days * 86400.0 + hours * 3600.0 + mins * 60.0 + secs
    }

    fun parseDashManifest(xml: String, manifestUrl: String): DashManifestResult {
        var isDynamic = false
        var hasDrm = false
        var drmMessage = ""
        var mpdDurationSec = 0.0
        var mpdBaseUrl = manifestUrl

        data class RawRep(
            val id: String,
            val contentType: String,
            val mimeType: String,
            val lang: String,
            val bandwidth: Long,
            val width: Int,
            val height: Int,
            val codecs: String,
            val baseUrl: String
        )

        val videoReps = mutableListOf<RawRep>()
        val audioReps = mutableListOf<RawRep>()

        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var depth = 0
            var periodBaseUrl = ""
            var adaptBaseUrl = ""
            var curContentType = ""
            var curMimeType = ""
            var curLang = ""
            var inAdaptation = false
            var inRepresentation = false
            var repId = ""
            var repBandwidth = 0L
            var repWidth = 0
            var repHeight = 0
            var repCodecs = ""
            var repMimeType = ""
            var repBaseUrl = ""
            var readingBaseUrl = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().substringAfter(':')
                        depth++
                        when (tag) {
                            "MPD" -> {
                                isDynamic = parser.getAttributeValue(null, "type").equals("dynamic", true)
                                mpdDurationSec = parseIsoDurationSec(
                                    parser.getAttributeValue(null, "mediaPresentationDuration").orEmpty()
                                )
                            }
                            "Period" -> {
                                periodBaseUrl = mpdBaseUrl
                            }
                            "AdaptationSet" -> {
                                inAdaptation = true
                                adaptBaseUrl = periodBaseUrl.ifBlank { mpdBaseUrl }
                                curContentType = parser.getAttributeValue(null, "contentType").orEmpty().lowercase(Locale.US)
                                curMimeType = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase(Locale.US)
                                curLang = parser.getAttributeValue(null, "lang").orEmpty()
                            }
                            "Representation" -> {
                                inRepresentation = true
                                repId = parser.getAttributeValue(null, "id").orEmpty()
                                repBandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
                                repWidth = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                                repHeight = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
                                repCodecs = parser.getAttributeValue(null, "codecs").orEmpty()
                                val repMimeAttr = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase(Locale.US)
                                repMimeType = repMimeAttr.ifBlank { curMimeType }
                                repBaseUrl = adaptBaseUrl.ifBlank { periodBaseUrl.ifBlank { mpdBaseUrl } }
                            }
                            "BaseURL" -> readingBaseUrl = true
                            "ContentProtection" -> {
                                val scheme = parser.getAttributeValue(null, "schemeIdUri").orEmpty().lowercase(Locale.US)
                                if (scheme.isNotBlank() &&
                                    !scheme.contains("mp4protection") &&
                                    !scheme.contains("clearkey") &&
                                    !scheme.contains("e2719d58")
                                ) {
                                    hasDrm = true
                                    drmMessage = "DRM-protected DASH stream ($scheme) cannot be saved offline."
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (readingBaseUrl) {
                            val text = parser.text?.trim().orEmpty()
                            if (text.isNotBlank()) {
                                val resolved = resolveRelativeUrl(
                                    when {
                                        inRepresentation -> repBaseUrl
                                        inAdaptation -> adaptBaseUrl
                                        else -> mpdBaseUrl
                                    },
                                    text
                                )
                                when {
                                    inRepresentation -> repBaseUrl = resolved
                                    inAdaptation -> adaptBaseUrl = resolved
                                    else -> mpdBaseUrl = resolved
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty().substringAfter(':')
                        when (tag) {
                            "BaseURL" -> readingBaseUrl = false
                            "Representation" -> {
                                val effectiveMime = repMimeType.ifBlank { curMimeType }
                                val isVideo = curContentType == "video" || effectiveMime.startsWith("video/") || repHeight > 0
                                val isAudio = curContentType == "audio" || effectiveMime.startsWith("audio/")
                                val rep = RawRep(
                                    id = repId,
                                    contentType = curContentType,
                                    mimeType = effectiveMime,
                                    lang = curLang,
                                    bandwidth = repBandwidth,
                                    width = repWidth,
                                    height = repHeight,
                                    codecs = repCodecs,
                                    baseUrl = repBaseUrl
                                )
                                if (isVideo) videoReps.add(rep)
                                else if (isAudio) audioReps.add(rep)
                                repMimeType = ""
                                inRepresentation = false
                            }
                            "AdaptationSet" -> {
                                inAdaptation = false
                                curContentType = ""
                                curMimeType = ""
                                curLang = ""
                            }
                        }
                        depth--
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            return DashManifestResult(emptyList(), isDynamic = false, hasDrm = false)
        }

        val bestAudio = audioReps.maxByOrNull { it.bandwidth }
        val variants = videoReps.sortedWith(
            compareByDescending<RawRep> { it.height }.thenByDescending { it.bandwidth }
        ).mapIndexed { idx, v ->
            val estSize = if (mpdDurationSec > 0.0 && v.bandwidth > 0L) {
                val totalBw = v.bandwidth + (bestAudio?.bandwidth ?: 0L)
                ((totalBw * mpdDurationSec) / 8.0).toLong()
            } else -1L
            val label = buildString {
                if (v.height > 0) append("${v.height}p")
                else if (v.bandwidth > 0) append("${v.bandwidth / 1000} kbps")
                else append("DASH ${idx + 1}")
                if (bestAudio?.lang?.isNotBlank() == true) append(" · ${bestAudio.lang}")
            }
            DownloadVariant(
                id = "dash-v-${v.id.ifBlank { idx.toString() }}",
                label = label,
                resolution = if (v.width > 0 && v.height > 0) "${v.width}x${v.height}" else "",
                bandwidthBps = v.bandwidth,
                codecs = v.codecs,
                language = bestAudio?.lang.orEmpty(),
                sizeEstimateBytes = estSize,
                url = "$manifestUrl#rep=${v.id}",
                audioUrl = bestAudio?.let { "$manifestUrl#rep=${it.id}" }
            )
        }

        return DashManifestResult(variants = variants, isDynamic = isDynamic, hasDrm = hasDrm, drmMessage = drmMessage)
    }

    /**
     * Resolves segments for a selected DASH Representation ID (supports SegmentTemplate $Number$,
     * SegmentTimeline <S t d r>, SegmentList, and single BaseURL file fallback).
     */
    fun resolveDashTrackSegments(
        xml: String,
        manifestUrl: String,
        representationId: String,
        trackType: TrackType
    ): DashTrackSegments {
        val segments = mutableListOf<DownloadSegment>()
        var initUrl: String? = null
        var mimeType = if (trackType == TrackType.AUDIO) "audio/mp4" else "video/mp4"
        var mpdDurationSec = 0.0
        var mpdBaseUrl = manifestUrl

        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var periodBase = manifestUrl
            var adaptBase = manifestUrl
            var adaptTemplateMedia = ""
            var adaptTemplateInit = ""
            var adaptTimescale = 1L
            var adaptDuration = 0L
            var adaptStartNum = 1L
            var adaptMime = ""

            var repId = ""
            var repBandwidth = 0L
            var repBase = ""
            var repTemplateMedia = ""
            var repTemplateInit = ""
            var repTimescale = 0L
            var repDuration = 0L
            var repStartNum = -1L
            var repMime = ""
            var inAdapt = false
            var inRep = false
            var inMatchingRep = false
            var readingBaseUrl = false
            var timelineEntries = mutableListOf<Triple<Long, Long, Long>>() // t, d, r
            var listUrls = mutableListOf<Pair<String, String>>() // media, range
            var listInit = ""
            var foundMatching = false

            fun expandTemplate(pattern: String, number: Long, time: Long): String {
                var s = pattern
                    .replace("\$RepresentationID\$", repId)
                    .replace("\$Bandwidth\$", repBandwidth.toString())
                    .replace("\$Time\$", time.toString())
                val numFmt = Regex("\\\$Number(%0(\\d+)d)?\\\$")
                s = numFmt.replace(s) { m ->
                    val width = m.groupValues[2].toIntOrNull()
                    if (width != null && width > 0) String.format(Locale.US, "%0${width}d", number)
                    else number.toString()
                }
                return s
            }

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && !foundMatching) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().substringAfter(':')
                        when (tag) {
                            "MPD" -> {
                                mpdDurationSec = parseIsoDurationSec(
                                    parser.getAttributeValue(null, "mediaPresentationDuration").orEmpty()
                                )
                            }
                            "Period" -> periodBase = mpdBaseUrl
                            "AdaptationSet" -> {
                                inAdapt = true
                                adaptBase = periodBase
                                adaptTemplateMedia = ""
                                adaptTemplateInit = ""
                                adaptTimescale = 1L
                                adaptDuration = 0L
                                adaptStartNum = 1L
                                adaptMime = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase(Locale.US)
                            }
                            "Representation" -> {
                                inRep = true
                                repId = parser.getAttributeValue(null, "id").orEmpty()
                                inMatchingRep = repId == representationId
                                repBandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
                                repBase = adaptBase
                                repTemplateMedia = adaptTemplateMedia
                                repTemplateInit = adaptTemplateInit
                                repTimescale = adaptTimescale
                                repDuration = adaptDuration
                                repStartNum = adaptStartNum
                                repMime = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase(Locale.US)
                                    .ifBlank { adaptMime }
                                timelineEntries = mutableListOf()
                                listUrls = mutableListOf()
                                listInit = ""
                            }
                            "SegmentTemplate" -> {
                                val m = parser.getAttributeValue(null, "media").orEmpty()
                                val init = parser.getAttributeValue(null, "initialization").orEmpty()
                                val ts = parser.getAttributeValue(null, "timescale")?.toLongOrNull()
                                val dur = parser.getAttributeValue(null, "duration")?.toLongOrNull()
                                val start = parser.getAttributeValue(null, "startNumber")?.toLongOrNull()
                                if (inRep) {
                                    if (m.isNotBlank()) repTemplateMedia = m
                                    if (init.isNotBlank()) repTemplateInit = init
                                    if (ts != null && ts > 0) repTimescale = ts
                                    if (dur != null && dur > 0) repDuration = dur
                                    if (start != null && start >= 0) repStartNum = start
                                } else if (inAdapt) {
                                    if (m.isNotBlank()) adaptTemplateMedia = m
                                    if (init.isNotBlank()) adaptTemplateInit = init
                                    if (ts != null && ts > 0) adaptTimescale = ts
                                    if (dur != null && dur > 0) adaptDuration = dur
                                    if (start != null && start >= 0) adaptStartNum = start
                                }
                            }
                            "S" -> if (inMatchingRep) {
                                val t = parser.getAttributeValue(null, "t")?.toLongOrNull() ?: -1L
                                val d = parser.getAttributeValue(null, "d")?.toLongOrNull() ?: 0L
                                val r = parser.getAttributeValue(null, "r")?.toLongOrNull() ?: 0L
                                if (d > 0L) timelineEntries.add(Triple(t, d, r))
                            }
                            "Initialization" -> if (inMatchingRep) {
                                val srcUrl = parser.getAttributeValue(null, "sourceURL").orEmpty()
                                if (srcUrl.isNotBlank()) listInit = resolveRelativeUrl(repBase, srcUrl)
                            }
                            "SegmentURL" -> if (inMatchingRep) {
                                val media = parser.getAttributeValue(null, "media").orEmpty()
                                val range = parser.getAttributeValue(null, "mediaRange").orEmpty()
                                if (media.isNotBlank()) listUrls.add(media to range)
                            }
                            "BaseURL" -> readingBaseUrl = true
                        }
                    }
                    XmlPullParser.TEXT -> if (readingBaseUrl) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotBlank()) {
                            when {
                                inRep -> repBase = resolveRelativeUrl(repBase, txt)
                                inAdapt -> adaptBase = resolveRelativeUrl(adaptBase, txt)
                                else -> mpdBaseUrl = resolveRelativeUrl(mpdBaseUrl, txt)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty().substringAfter(':')
                        when (tag) {
                            "BaseURL" -> readingBaseUrl = false
                            "Representation" -> {
                                if (inMatchingRep) {
                                    foundMatching = true
                                    mimeType = repMime.ifBlank { mimeType }
                                    val base = repBase.ifBlank { adaptBase.ifBlank { manifestUrl } }
                                    if (repTemplateMedia.isNotBlank()) {
                                        if (repTemplateInit.isNotBlank()) {
                                            initUrl = resolveRelativeUrl(base, expandTemplate(repTemplateInit, repStartNum, 0L))
                                        }
                                        if (timelineEntries.isNotEmpty()) {
                                            var curTime = 0L
                                            var curNum = repStartNum.coerceAtLeast(0L)
                                            for ((t, d, r) in timelineEntries) {
                                                if (t >= 0L) curTime = t
                                                val repeatCount = r.coerceIn(0L, 5000L)
                                                for (k in 0L..repeatCount) {
                                                    val u = resolveRelativeUrl(base, expandTemplate(repTemplateMedia, curNum, curTime))
                                                    segments.add(
                                                        DownloadSegment(
                                                            index = segments.size,
                                                            trackType = trackType,
                                                            url = u,
                                                            durationSec = d.toDouble() / repTimescale.coerceAtLeast(1L),
                                                            mediaSequence = curNum
                                                        )
                                                    )
                                                    curTime += d
                                                    curNum++
                                                }
                                            }
                                        } else if (repDuration > 0L && mpdDurationSec > 0.0) {
                                            val segCount = ceil((mpdDurationSec * repTimescale.coerceAtLeast(1L)) / repDuration.toDouble())
                                                .toInt().coerceIn(1, 5000)
                                            val startNum = repStartNum.coerceAtLeast(0L)
                                            for (i in 0 until segCount) {
                                                val num = startNum + i
                                                val u = resolveRelativeUrl(base, expandTemplate(repTemplateMedia, num, i * repDuration))
                                                segments.add(
                                                    DownloadSegment(
                                                        index = i,
                                                        trackType = trackType,
                                                        url = u,
                                                        durationSec = repDuration.toDouble() / repTimescale.coerceAtLeast(1L),
                                                        mediaSequence = num
                                                    )
                                                )
                                            }
                                        }
                                    } else if (listUrls.isNotEmpty()) {
                                        if (listInit.isNotBlank()) initUrl = listInit
                                        listUrls.forEachIndexed { idx, (m, rng) ->
                                            val rs = rng.substringBefore('-', "").toLongOrNull() ?: -1L
                                            val re = rng.substringAfter('-', "").toLongOrNull() ?: -1L
                                            segments.add(
                                                DownloadSegment(
                                                    index = idx,
                                                    trackType = trackType,
                                                    url = resolveRelativeUrl(base, m),
                                                    byteRangeStart = rs,
                                                    byteRangeEnd = re
                                                )
                                            )
                                        }
                                    } else if (base != manifestUrl && base.startsWith("http", true)) {
                                        // Single BaseURL file representation
                                        segments.add(
                                            DownloadSegment(
                                                index = 0,
                                                trackType = trackType,
                                                url = base
                                            )
                                        )
                                    }
                                }
                                inRep = false
                                inMatchingRep = false
                            }
                            "AdaptationSet" -> inAdapt = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
        }

        val ext = when {
            mimeType.contains("webm") -> "webm"
            trackType == TrackType.AUDIO -> "m4a"
            else -> "mp4"
        }
        return DashTrackSegments(segments = segments, initUrl = initUrl, mimeType = mimeType, containerExt = ext)
    }
}
