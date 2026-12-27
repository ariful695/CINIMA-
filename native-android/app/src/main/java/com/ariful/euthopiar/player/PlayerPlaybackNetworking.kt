package com.ariful.euthopiar.player

import android.net.Uri
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp networking layer adapted from Euthopiar for Media3 & server probing:
 * - Single shared ConnectionPool + zero-handshake socket reuse between probe & playback
 * - Split-Horizon IPv4-first DNS with Cloudflare DoH fallback against ISP sinkholes
 * - Pre-signed cloud storage header stripping (R2/S3/GCS/Backblaze) on cross-host redirects
 * - Adaptive 403/428 libmpv UA fallback & inline `url|Header=Value` parser
 */
object PlayerPlaybackNetworking {

    const val DEFAULT_MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_CHROME_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val NATIVE_PLAYER_USER_AGENT = "libmpv"

    val sharedConnectionPool = ConnectionPool(20, 5, TimeUnit.MINUTES)

    val sharedPlaybackDispatcher: okhttp3.Dispatcher by lazy {
        okhttp3.Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 8
        }
    }

    val probeDispatcher: okhttp3.Dispatcher by lazy {
        okhttp3.Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 6
        }
    }

    private val probeConnectionPool = ConnectionPool(16, 2, TimeUnit.MINUTES)

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val timestampMs: Long)
    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private const val DNS_CACHE_TTL_MS = 15 * 60 * 1000L

    private val nativeUaPreferredHosts = ConcurrentHashMap.newKeySet<String>()

    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1800, TimeUnit.MILLISECONDS)
            .readTimeout(1800, TimeUnit.MILLISECONDS)
            .callTimeout(2400, TimeUnit.MILLISECONDS)
            .build()
    }

    @Volatile
    var configuredDohProvider: String = "CLOUDFLARE"
        private set

    fun configureDohProvider(provider: String) {
        val normalized = provider.trim().uppercase().ifBlank { "CLOUDFLARE" }
        if (configuredDohProvider != normalized) {
            configuredDohProvider = normalized
            dnsCache.clear()
        }
    }

    private fun dohEndpointFor(provider: String): String? = when (provider.uppercase()) {
        "OFF", "NONE", "SYSTEM" -> null
        "GOOGLE" -> "https://dns.google/resolve"
        "QUAD9" -> "https://dns.quad9.net:5053/dns-query"
        "ADGUARD" -> "https://dns.adguard-dns.com/resolve"
        else -> "https://1.1.1.1/dns-query"
    }

    private class SplitHorizonDns : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val now = System.currentTimeMillis()
            dnsCache[hostname]?.let { cached ->
                if (now - cached.timestampMs < DNS_CACHE_TTL_MS && cached.addresses.isNotEmpty()) {
                    return cached.addresses
                }
            }
            if (isLoopbackHost(hostname)) {
                val loopback = Dns.SYSTEM.lookup(hostname)
                dnsCache[hostname] = CachedDnsEntry(loopback, now)
                return loopback
            }
            val dohUrl = dohEndpointFor(configuredDohProvider)
            val resolved: List<InetAddress> = try {
                val sys = Dns.SYSTEM.lookup(hostname)
                if (dohUrl != null && (sys.isEmpty() || sys.all { it.isLoopbackAddress || it.isAnyLocalAddress })) {
                    resolveViaDoh(hostname, dohUrl).ifEmpty { sys }
                } else {
                    sys
                }
            } catch (e: UnknownHostException) {
                if (dohUrl != null) resolveViaDoh(hostname, dohUrl).ifEmpty { throw e } else throw e
            } catch (t: Throwable) {
                if (dohUrl != null) resolveViaDoh(hostname, dohUrl).ifEmpty { throw t } else throw t
            }
            val ordered = interleaveIpv4First(resolved)
            if (ordered.isNotEmpty()) dnsCache[hostname] = CachedDnsEntry(ordered, now)
            return ordered
        }

        private fun resolveViaDoh(hostname: String, endpoint: String): List<InetAddress> {
            fun queryType(qType: String): List<InetAddress> {
                val out = mutableListOf<InetAddress>()
                try {
                    val req = Request.Builder()
                        .url("$endpoint?name=$hostname&type=$qType")
                        .header("Accept", "application/dns-json")
                        .build()
                    dohBootstrapClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return emptyList()
                        val body = res.body?.string().orEmpty()
                        val ans = JSONObject(body).optJSONArray("Answer") ?: return emptyList()
                        for (i in 0 until ans.length()) {
                            val data = ans.optJSONObject(i)?.optString("data").orEmpty().trim()
                            if (data.isNotBlank()) {
                                runCatching { InetAddress.getByName(data) }.getOrNull()?.let { addr ->
                                    if (!addr.isLoopbackAddress && !addr.isAnyLocalAddress) out.add(addr)
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
                return out
            }
            // Query IPv4 A records first; only pay the round-trip for AAAA if no IPv4 exists
            val v4 = queryType("A")
            return v4.ifEmpty { queryType("AAAA") }
        }

        private fun interleaveIpv4First(addresses: List<InetAddress>): List<InetAddress> {
            if (addresses.size <= 1) return addresses
            val v4 = ArrayList<InetAddress>(addresses.size)
            val v6 = ArrayList<InetAddress>(addresses.size)
            for (addr in addresses) {
                if (addr is Inet4Address) v4.add(addr) else v6.add(addr)
            }
            return if (v4.isNotEmpty()) v4 + v6 else addresses
        }
    }

    val playbackDns: Dns = SplitHorizonDns()

    private data class OriginRequestMetadata(
        val originalHost: String,
        val referer: String?,
        val origin: String?,
        val authorization: String?,
        val cookie: String?
    )

    fun isLoopbackHost(host: String): Boolean = when (host.lowercase()) {
        "127.0.0.1", "localhost", "::1" -> true
        else -> false
    }

    fun isPreSignedStorageUrl(url: HttpUrl): Boolean {
        val host = url.host.lowercase()
        val fullUrl = url.toString().lowercase()
        val isStorageHost = host.contains("r2.cloudflarestorage.com") ||
            host.contains(".r2.dev") ||
            host.contains("amazonaws.com") ||
            host.contains("storage.googleapis.com") ||
            host.contains("blob.core.windows.net") ||
            host.contains("digitaloceanspaces.com") ||
            host.contains("backblazeb2.com")
        val hasSigParams = url.queryParameterNames.any { name ->
            val l = name.lowercase()
            l.startsWith("x-amz-") || l == "sig" || l == "signature" || l.contains("signature") || l == "googleaccessid"
        } || fullUrl.contains("x-amz-signature") || fullUrl.contains("signature=")
        return isStorageHost || hasSigParams
    }

    private val cookieStore = ConcurrentHashMap<String, MutableList<okhttp3.Cookie>>()

    private val sessionCookieJar = object : okhttp3.CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<okhttp3.Cookie>) {
            if (cookies.isEmpty() || isPreSignedStorageUrl(url)) return
            val host = url.host.lowercase()
            val list = cookieStore.getOrPut(host) { java.util.Collections.synchronizedList(mutableListOf()) }
            val now = System.currentTimeMillis()
            synchronized(list) {
                list.removeAll { it.expiresAt < now }
                for (c in cookies) {
                    list.removeAll { it.name == c.name && it.path == c.path && it.domain == c.domain }
                    if (c.expiresAt >= now && c.value.isNotBlank()) {
                        list.add(c)
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<okhttp3.Cookie> {
            if (isPreSignedStorageUrl(url)) return emptyList()
            val now = System.currentTimeMillis()
            val host = url.host.lowercase()
            val valid = mutableListOf<okhttp3.Cookie>()
            cookieStore.forEach { (storedHost, cookies) ->
                if (host == storedHost || host.endsWith(".$storedHost")) {
                    synchronized(cookies) {
                        cookies.removeAll { it.expiresAt < now }
                        cookies.forEach { c ->
                            if (c.matches(url)) valid.add(c)
                        }
                    }
                }
            }
            return valid
        }
    }

    private fun isStrictHeaderCdnHost(host: String): Boolean {
        return host.contains("aiv-cdn.net") ||
            host.contains("pv-cdn.net") ||
            host.contains("fancode") ||
            host.contains("sonyliv") ||
            host.contains("slivcdn") ||
            host.contains("sonymtmnew") ||
            host.contains("sonyeventsglobal") ||
            host.contains("akamaized") ||
            host.contains("cloudfront") ||
            host.contains("hotstar") ||
            host.contains("jiotv") ||
            host.contains("jio.com") ||
            host.contains("zee5") ||
            host.contains("toffee") ||
            host.contains("willow") ||
            host.contains("gpcdn") ||
            host.contains("vgcdn") ||
            host.contains("aynaott") ||
            host.contains("jagobd") ||
            host.contains("sonarbanglatv") ||
            host.contains("alex4528") ||
            host.contains("tangotv") ||
            host.contains("ranapk") ||
            host.contains("izzigo") ||
            host.contains("tapmad") ||
            host.contains("sunnxt") ||
            host.contains("watcho") ||
            host.contains("amagi.tv") ||
            host.contains("mediatailor") ||
            host.contains("pishow") ||
            host.contains("baila-lentoo") ||
            host.contains("spidy.online") ||
            host.contains("opplex") ||
            host.contains("windows-devs") ||
            host.contains("icc-cricket") ||
            host.contains("icctv") ||
            host.contains("icc.tv") ||
            host.contains("brightcove") ||
            host.contains("boltdns") ||
            host.contains("fastly") ||
            host.contains("akamaihd") ||
            host.contains("llnwd") ||
            host.contains("edgecast") ||
            host.contains("bitmovin") ||
            host.contains("jwplayer") ||
            host.contains("mux.com") ||
            host.contains("dazn")
    }

    private fun isLiveOrHeaderSensitiveRequest(request: Request): Boolean {
        val urlStr = request.url.toString().lowercase()
        val host = request.url.host.lowercase()
        return urlStr.contains("/api/stream-proxy") ||
            urlStr.contains("edge-cache-token") ||
            isStrictHeaderCdnHost(host)
    }

    private fun isPlayFyCdnHost(host: String): Boolean {
        val h = host.lowercase()
        return h.contains("easypdfmaker") ||
            h.contains("playfy") ||
            h.contains("spidy.online") ||
            h.contains("opplex") ||
            h.contains("windows-devs")
    }

    private fun requiresNativePlayerUserAgent(host: String): Boolean {
        val h = host.lowercase()
        return h in nativeUaPreferredHosts ||
            h.contains("hakunaymatata.com") ||
            h.contains("aoneroom.com") ||
            h.contains("inmoviebox.com")
    }

    private const val PLAYFY_STREAM_UA = "PLAYFy/1.7 (Android)"
    const val IPTV_PLAYER_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
    const val CRICFY_M3U_USER_AGENT = "okhttp/4.12.0"

    private fun deriveOriginFromReferer(referer: String?): String? {
        if (referer.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(referer.trim())
            val scheme = uri.scheme?.takeIf { it.equals("http", true) || it.equals("https", true) } ?: return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            "$scheme://$host$port"
        }.getOrNull()
    }

    private fun nextFallbackRequest(request: Request, response: Response, attempt: Int = 0): Request? {
        val code = response.code
        // Hard-stop account/geo/concurrency/device rejections (401, 451-453, 455-456, 458, 462-463): never blindly retry
        if (code in setOf(401, 451, 452, 453, 455, 456, 458, 462, 463)) return null
        val isUaRejected = code in setOf(454, 457, 461)
        val isRateLimited = code == 429
        val isBlocked = isUaRejected || isRateLimited || code == 403 || code == 406 || code == 428
        if (!isBlocked) return null

        if (isRateLimited) {
            if (attempt >= 1) return null
            val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull() ?: 1L
            val backoffMs = (retryAfterSec * 1000L).coerceIn(500L, 2500L)
            runCatching { Thread.sleep(backoffMs) }
            return request.newBuilder().build()
        }

        val ua = request.header("User-Agent").orEmpty()
        val referer = request.header("Referer")
        val origin = request.header("Origin")

        if (isUaRejected && !ua.equals(IPTV_PLAYER_USER_AGENT, ignoreCase = true)) {
            return request.newBuilder()
                .header("User-Agent", IPTV_PLAYER_USER_AGENT)
                .build()
        }

        // Pre-signed storage URLs reject extra Referer/Origin/Cookie/Authorization headers
        if (code == 403 && isPreSignedStorageUrl(request.url)) {
            if (!referer.isNullOrBlank() || !origin.isNullOrBlank() ||
                !request.header("Authorization").isNullOrBlank() || !request.header("Cookie").isNullOrBlank()
            ) {
                return request.newBuilder()
                    .removeHeader("Referer")
                    .removeHeader("Origin")
                    .removeHeader("Authorization")
                    .removeHeader("Cookie")
                    .build()
            }
        }

        val isStrictLive = isLiveOrHeaderSensitiveRequest(request)
        val isPlayFyHost = isPlayFyCdnHost(request.url.host)
        val isCricfyPlaylistHost = request.url.host.lowercase().contains("alex4528")
        val hasCustomNonBrowserUa = ua.isNotBlank() && !ua.startsWith("Mozilla/5.0") && !ua.equals(DEFAULT_MOBILE_USER_AGENT, true)

        // Attempt 0: Fill missing Origin from Referer while preserving explicit custom headers.
        // Only switch to PLAYFY_STREAM_UA on attempt 0 for real PlayFy hosts when no custom UA is already set.
        if (attempt == 0) {
            val derivedOrigin = if (origin.isNullOrBlank()) deriveOriginFromReferer(referer) else null
            val nextUa = when {
                isCricfyPlaylistHost && code == 406 && !hasCustomNonBrowserUa -> CRICFY_M3U_USER_AGENT
                isPlayFyHost && !hasCustomNonBrowserUa && !ua.equals(PLAYFY_STREAM_UA, ignoreCase = true) -> PLAYFY_STREAM_UA
                else -> ua
            }
            val builder = request.newBuilder()
            var modified = false
            if (!derivedOrigin.isNullOrBlank()) {
                builder.header("Origin", derivedOrigin)
                modified = true
            }
            if (nextUa != ua) {
                builder.header("User-Agent", nextUa)
                modified = true
            }
            if (modified) return builder.build()
        }

        // Attempt 1: Try alternate player/playlist User-Agent while keeping valid Referer/Origin
        if (attempt == 1) {
            val nextUa = when {
                isPlayFyHost -> PLAYFY_STREAM_UA
                isCricfyPlaylistHost && !ua.equals(CRICFY_M3U_USER_AGENT, true) -> CRICFY_M3U_USER_AGENT
                isStrictLive && !ua.equals(IPTV_PLAYER_USER_AGENT, true) -> IPTV_PLAYER_USER_AGENT
                isStrictLive && !ua.equals(CRICFY_M3U_USER_AGENT, true) -> CRICFY_M3U_USER_AGENT
                else -> NATIVE_PLAYER_USER_AGENT
            }
            if (!ua.equals(nextUa, ignoreCase = true)) {
                return request.newBuilder()
                    .header("User-Agent", nextUa)
                    .build()
            }
        }

        // Attempt 2: Try Desktop Chrome UA (many sports/ICC/CDN WAFs reject VLC/mobile/okhttp UAs with 403)
        if (attempt == 2) {
            val nextUa = when {
                isPlayFyHost -> PLAYFY_STREAM_UA
                !ua.equals(DESKTOP_CHROME_USER_AGENT, ignoreCase = true) -> DESKTOP_CHROME_USER_AGENT
                !ua.equals(CRICFY_M3U_USER_AGENT, ignoreCase = true) -> CRICFY_M3U_USER_AGENT
                else -> DEFAULT_MOBILE_USER_AGENT
            }
            if (!ua.equals(nextUa, ignoreCase = true)) {
                return request.newBuilder()
                    .header("User-Agent", nextUa)
                    .build()
            }
        }

        // Attempt 3 (final 403/406 recovery): strip stale/mismatched Referer & Origin even on strict CDNs
        if (code == 403 || code == 406 || !isStrictLive) {
            if (!isStrictLive) {
                nativeUaPreferredHosts.add(request.url.host.lowercase())
            }
            val fallbackUa = when {
                isPlayFyHost -> PLAYFY_STREAM_UA
                isStrictLive -> DEFAULT_MOBILE_USER_AGENT
                else -> NATIVE_PLAYER_USER_AGENT
            }
            val hadRefOrOrigin = !referer.isNullOrBlank() || !origin.isNullOrBlank()
            if (hadRefOrOrigin || !ua.equals(fallbackUa, ignoreCase = true)) {
                return request.newBuilder()
                    .header("User-Agent", fallbackUa)
                    .removeHeader("Referer")
                    .removeHeader("Origin")
                    .build()
            }
        }
        return null
    }

    val playbackHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(sharedPlaybackDispatcher)
            .connectionPool(sharedConnectionPool)
            .cookieJar(sessionCookieJar)
            .dns(playbackDns)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .addInterceptor { chain ->
                val originalRequest = chain.request()
                val isLoopback = isLoopbackHost(originalRequest.url.host)
                val isStreamProxy = originalRequest.url.encodedPath.contains("/api/stream-proxy", ignoreCase = true)
                val reqChain = when {
                    isLoopback -> chain.withConnectTimeout(65, TimeUnit.SECONDS)
                        .withReadTimeout(65, TimeUnit.SECONDS)
                        .withWriteTimeout(65, TimeUnit.SECONDS)
                    isStreamProxy -> chain.withConnectTimeout(22, TimeUnit.SECONDS)
                        .withReadTimeout(38, TimeUnit.SECONDS)
                        .withWriteTimeout(20, TimeUnit.SECONDS)
                    else -> chain
                }

                var current = originalRequest.newBuilder().apply {
                    if (originalRequest.header("User-Agent").isNullOrBlank()) {
                        header("User-Agent", DEFAULT_MOBILE_USER_AGENT)
                    }
                    if (originalRequest.tag(OriginRequestMetadata::class.java) == null) {
                        tag(
                            OriginRequestMetadata::class.java,
                            OriginRequestMetadata(
                                originalHost = originalRequest.url.host,
                                referer = originalRequest.header("Referer"),
                                origin = originalRequest.header("Origin"),
                                authorization = originalRequest.header("Authorization"),
                                cookie = originalRequest.header("Cookie")
                            )
                        )
                    }
                }.build()

                val targetHost = current.url.host.lowercase()
                if (requiresNativePlayerUserAgent(targetHost) && !isLiveOrHeaderSensitiveRequest(current)) {
                    val ua = current.header("User-Agent").orEmpty()
                    if (ua.startsWith("Mozilla/5.0") || ua.isBlank()) {
                        current = current.newBuilder()
                            .header("User-Agent", NATIVE_PLAYER_USER_AGENT)
                            .removeHeader("Referer")
                            .removeHeader("Origin")
                            .build()
                    }
                }
                if (isPreSignedStorageUrl(current.url)) {
                    current = current.newBuilder()
                        .removeHeader("Referer")
                        .removeHeader("Origin")
                        .removeHeader("Authorization")
                        .removeHeader("Cookie")
                        .build()
                }

                var response = reqChain.proceed(current)
                var attempts = 0
                while (!response.isSuccessful && attempts < 4) {
                    val retryReq = nextFallbackRequest(current, response, attempts) ?: break
                    response.close()
                    current = retryReq
                    attempts++
                    response = reqChain.proceed(current)
                }
                response
            }
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                val meta = req.tag(OriginRequestMetadata::class.java)
                val reqHost = req.url.host
                val isCrossHost = meta != null && !meta.originalHost.equals(reqHost, ignoreCase = true)
                val isPreSigned = isPreSignedStorageUrl(req.url)
                val updated = req.newBuilder().apply {
                    if (isPreSigned || (isCrossHost && (req.url.toString().contains("x-amz-", true) || req.url.toString().contains("signature=", true)))) {
                        removeHeader("Referer")
                        removeHeader("Origin")
                        removeHeader("Authorization")
                        removeHeader("Cookie")
                    }
                }.build()
                chain.proceed(updated)
            }
            .build()
    }

    val streamingHttpClient: OkHttpClient by lazy {
        playbackHttpClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    // Dedicated HTTP/1.1 fallback client used ONLY when a live stream hits transient HTTP/2 errors
    val liveHttp1Client: OkHttpClient by lazy {
        playbackHttpClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val probeHttpClient: OkHttpClient by lazy {
        playbackHttpClient.newBuilder()
            .dispatcher(probeDispatcher)
            .connectionPool(probeConnectionPool)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private fun canonicalHeaderName(rawKey: String): String {
        return when (rawKey.trim().lowercase()) {
            "user-agent", "user_agent" -> "User-Agent"
            "referer", "referrer" -> "Referer"
            "origin" -> "Origin"
            "cookie" -> "Cookie"
            "authorization" -> "Authorization"
            "accept" -> "Accept"
            "accept-language" -> "Accept-Language"
            "range" -> "Range"
            else -> rawKey.trim()
        }
    }

    private val validHeaderNameRegex = Regex("^[!#$%&'*+\\-.^_`|~0-9A-Za-z]+$")

    private fun cleanHeaderValue(raw: String): String {
        return raw.replace(Regex("[\\r\\n\\t\\u0000-\\u001F\\u007F]"), "")
            .filter { ch -> ch.code in 0x20..0x7E || ch.code in 0xA0..0xFF }
            .trim()
    }

    fun parseUrlAndInlineHeaders(
        rawUrl: String,
        baseHeaders: Map<String, String> = emptyMap()
    ): Pair<String, Map<String, String>> {
        val merged = LinkedHashMap<String, String>(baseHeaders.size + 4)
        baseHeaders.forEach { (k, v) ->
            val key = canonicalHeaderName(k)
            val value = cleanHeaderValue(v)
            if (key.isNotBlank() && validHeaderNameRegex.matches(key) && value.isNotBlank()) {
                merged[key] = value
            }
        }
        val pipeIdx = rawUrl.indexOf('|')
        if (pipeIdx <= 0) return rawUrl.trim() to merged
        val cleanUrl = rawUrl.substring(0, pipeIdx).trim()
        val headerPart = rawUrl.substring(pipeIdx + 1).trim()
        if (headerPart.isNotBlank()) {
            headerPart.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val key = canonicalHeaderName(
                        runCatching { Uri.decode(pair.substring(0, eq)).trim() }
                            .getOrDefault(pair.substring(0, eq).trim())
                    )
                    val value = cleanHeaderValue(
                        runCatching { Uri.decode(pair.substring(eq + 1)).trim() }
                            .getOrDefault(pair.substring(eq + 1).trim())
                    )
                    if (key.isNotBlank() && validHeaderNameRegex.matches(key) && value.isNotBlank()) {
                        merged[key] = value
                    }
                }
            }
        }
        val ref = merged["Referer"]
        if (!ref.isNullOrBlank() && merged["Origin"].isNullOrBlank()) {
            deriveOriginFromReferer(ref)?.let { derivedOrigin ->
                merged["Origin"] = derivedOrigin
            }
        }
        return cleanUrl to merged
    }

    fun sanitizeOutboundHeaders(headers: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>(headers.size + 2)
        headers.forEach { (k, v) ->
            if (k.equals("X-Source-Label", ignoreCase = true) || k.equals("X-Server-Name", ignoreCase = true)) return@forEach
            val key = canonicalHeaderName(k)
            val value = cleanHeaderValue(v)
            if (key.isNotBlank() && validHeaderNameRegex.matches(key) && value.isNotBlank()) {
                out[key] = value
            }
        }
        if (!out.containsKey("User-Agent")) out["User-Agent"] = DEFAULT_MOBILE_USER_AGENT
        if (!out.containsKey("Accept")) out["Accept"] = "*/*"
        return out
    }
}
