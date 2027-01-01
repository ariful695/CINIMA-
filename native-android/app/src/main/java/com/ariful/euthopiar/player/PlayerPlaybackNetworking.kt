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

    private val is32BitDevice: Boolean = android.os.Build.SUPPORTED_64_BIT_ABIS.isEmpty()

    val sharedConnectionPool = ConnectionPool(
        if (is32BitDevice) 32 else 64,
        if (is32BitDevice) 8 else 10,
        TimeUnit.MINUTES
    )

    val sharedPlaybackDispatcher: okhttp3.Dispatcher by lazy {
        okhttp3.Dispatcher().apply {
            maxRequests = if (is32BitDevice) 96 else 128
            maxRequestsPerHost = if (is32BitDevice) 24 else 32
        }
    }

    val probeDispatcher: okhttp3.Dispatcher by lazy {
        okhttp3.Dispatcher().apply {
            maxRequests = if (is32BitDevice) 64 else 96
            maxRequestsPerHost = if (is32BitDevice) 16 else 24
        }
    }

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val timestampMs: Long)
    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private val dnsNegativeCache = ConcurrentHashMap<String, Long>()
    private val dnsRefreshing = ConcurrentHashMap.newKeySet<String>()
    private const val DNS_CACHE_TTL_MS = 60 * 60 * 1000L
    private const val DNS_STALE_MAX_MS = 6 * 60 * 60 * 1000L
    private const val DNS_NEGATIVE_TTL_MS = 15 * 1000L

    private val DEFAULT_PREWARM_HOSTS = listOf(
        "api.themoviedb.org",
        "image.tmdb.org",
        "raw.githubusercontent.com",
        "cdn.jsdelivr.net",
        "github.com",
        "api.github.com",
        "v3-cinemeta.strem.io",
        "anime-kitsu.strem.fun",
        "api.jikan.moe",
        "www.movy.sc",
        "api.wecollege.net",
        "db.wecollege.net",
        "bingr.st",
        "7movies.mn",
        "player.cinezo.live",
        "punkflix.net",
        "vidbolt.xyz",
        "net11.cc",
        "4khdhub.lol",
        "arrowtv.net",
        "sub.vdrk.site",
        "hd.plavio.site",
        "cncverse.dpdns.org",
        "cinezo.net",
        "cinezo.live",
        "7clouds.live",
        "netmirror.app",
        "raghav-sources.freedomgamingyt-c35.workers.dev"
    )

    private val nativeUaPreferredHosts = ConcurrentHashMap.newKeySet<String>()

    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1_200, TimeUnit.MILLISECONDS)
            .readTimeout(1_400, TimeUnit.MILLISECONDS)
            .callTimeout(1_800, TimeUnit.MILLISECONDS)
            .build()
    }

    private val dnsWorkerPool = java.util.concurrent.ThreadPoolExecutor(
        6,
        14,
        30L,
        TimeUnit.SECONDS,
        java.util.concurrent.LinkedBlockingQueue()
    ) { r ->
        Thread(r, "SplitHorizonDns").apply {
            isDaemon = true
            priority = (Thread.NORM_PRIORITY - 1).coerceAtLeast(Thread.MIN_PRIORITY)
        }
    }.apply {
        allowCoreThreadTimeOut(true)
    }

    @Volatile
    var configuredDohProvider: String = "CLOUDFLARE"
        private set

    fun configureDohProvider(provider: String) {
        val normalized = provider.trim().uppercase().ifBlank { "CLOUDFLARE" }
        if (configuredDohProvider != normalized) {
            configuredDohProvider = normalized
            dnsCache.clear()
            dnsNegativeCache.clear()
        }
    }

    fun clearNegativeDnsCache() {
        dnsNegativeCache.clear()
    }

    fun prewarmCriticalDnsAsync(extraHosts: List<String> = emptyList()) {
        val hosts = (DEFAULT_PREWARM_HOSTS + extraHosts).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        hosts.forEach { host ->
            dnsWorkerPool.execute {
                runCatching { playbackDns.lookup(host) }
            }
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
                val age = now - cached.timestampMs
                if (cached.addresses.isNotEmpty()) {
                    if (age < DNS_CACHE_TTL_MS) return cached.addresses
                    if (age < DNS_STALE_MAX_MS) {
                        // Return warm IPs immediately (0ms) and refresh silently in background
                        if (dnsRefreshing.add(hostname)) {
                            dnsWorkerPool.execute {
                                try {
                                    resolveFreshAndStore(hostname, System.currentTimeMillis())
                                } catch (_: Throwable) {
                                } finally {
                                    dnsRefreshing.remove(hostname)
                                }
                            }
                        }
                        return cached.addresses
                    }
                }
            }
            val negUntil = dnsNegativeCache[hostname]
            if (negUntil != null && now < negUntil) {
                throw UnknownHostException("Cached DNS failure: $hostname")
            }
            return resolveFreshAndStore(hostname, now)
        }

        private fun resolveFreshAndStore(hostname: String, now: Long): List<InetAddress> {
            if (isLoopbackHost(hostname)) {
                val loopback = Dns.SYSTEM.lookup(hostname)
                dnsCache[hostname] = CachedDnsEntry(loopback, now)
                return loopback
            }
            val dohUrl = dohEndpointFor(configuredDohProvider)
            val secondaryDohUrl = when (configuredDohProvider.uppercase()) {
                "OFF", "NONE", "SYSTEM" -> null
                "GOOGLE" -> "https://1.1.1.1/dns-query"
                else -> "https://dns.google/resolve"
            }

            fun resolveWithFallbackDoh(): List<InetAddress> {
                val primary = dohUrl?.let { resolveViaDoh(hostname, it) }.orEmpty()
                if (primary.isNotEmpty()) return primary
                return secondaryDohUrl?.let { resolveViaDoh(hostname, it) }.orEmpty()
            }

            val resolved: List<InetAddress> = if (dohUrl != null) {
                // Probe System DNS first without wasting a second thread sleeping in DoH; fall back immediately on error/empty/timeout
                val sysFuture = dnsWorkerPool.submit<List<InetAddress>> { Dns.SYSTEM.lookup(hostname) }
                val sys = try {
                    sysFuture.get(350L, TimeUnit.MILLISECONDS)
                } catch (_: Throwable) {
                    sysFuture.cancel(true)
                    emptyList()
                }
                val validSys = sys.filterNot { it.isLoopbackAddress || it.isAnyLocalAddress }
                if (validSys.isNotEmpty()) {
                    validSys
                } else {
                    val dohRes = resolveWithFallbackDoh()
                    if (dohRes.isNotEmpty()) {
                        dohRes
                    } else if (sys.isNotEmpty()) {
                        sys
                    } else {
                        dnsNegativeCache[hostname] = System.currentTimeMillis() + DNS_NEGATIVE_TTL_MS
                        throw UnknownHostException("Unable to resolve host: $hostname")
                    }
                }
            } else {
                try {
                    Dns.SYSTEM.lookup(hostname)
                } catch (e: UnknownHostException) {
                    dnsNegativeCache[hostname] = System.currentTimeMillis() + DNS_NEGATIVE_TTL_MS
                    throw e
                }
            }
            val ordered = interleaveIpv4First(resolved)
            if (ordered.isNotEmpty()) {
                dnsNegativeCache.remove(hostname)
                dnsCache[hostname] = CachedDnsEntry(ordered, now)
            }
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
            h.contains("aoneroom.com") ||
            h.contains("inmoviebox.com")
    }

    private const val PLAYFY_STREAM_UA = "PLAYFy/1.7 (Android)"
    const val IPTV_PLAYER_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
    const val CRICFY_M3U_USER_AGENT = "okhttp/4.12.0"

    fun defaultCdnHeadersForHost(host: String): Map<String, String> {
        val h = host.lowercase()
        return when {
            h.contains("fancode") || h.contains("fdlive") -> mapOf(
                "Referer" to "https://www.fancode.com/",
                "Origin" to "https://www.fancode.com"
            )
            h.contains("sonyliv") || h.contains("slivcdn") || h.contains("sonymtmnew") || h.contains("sonyeventsglobal") -> mapOf(
                "Referer" to "https://www.sonyliv.com/",
                "Origin" to "https://www.sonyliv.com"
            )
            h.contains("icc-cricket") || h.contains("icc.tv") || h.contains("icctv") -> mapOf(
                "Referer" to "https://www.icc-cricket.com/",
                "Origin" to "https://www.icc-cricket.com"
            )
            h.contains("tapmad") -> mapOf(
                "Referer" to "https://www.tapmad.com/",
                "Origin" to "https://www.tapmad.com"
            )
            h.contains("hotstar") -> mapOf(
                "Referer" to "https://www.hotstar.com/",
                "Origin" to "https://www.hotstar.com"
            )
            h.contains("jiotv") || h.contains("jiocinema") || h.contains("jio.com") -> mapOf(
                "Referer" to "https://www.jiocinema.com/",
                "Origin" to "https://www.jiocinema.com"
            )
            h.contains("willow") -> mapOf(
                "Referer" to "https://www.willow.tv/",
                "Origin" to "https://www.willow.tv"
            )
            h.contains("toffee") -> mapOf(
                "Referer" to "https://toffeelive.com/",
                "Origin" to "https://toffeelive.com"
            )
            h.contains("aynaott") -> mapOf(
                "Referer" to "https://aynaott.com/",
                "Origin" to "https://aynaott.com"
            )
            h.contains("zee5") -> mapOf(
                "Referer" to "https://www.zee5.com/",
                "Origin" to "https://www.zee5.com"
            )
            h.contains("sunnxt") -> mapOf(
                "Referer" to "https://www.sunnxt.com/",
                "Origin" to "https://www.sunnxt.com"
            )
            h.contains("dazn") -> mapOf(
                "Referer" to "https://www.dazn.com/",
                "Origin" to "https://www.dazn.com"
            )
            else -> emptyMap()
        }
    }

    private fun applyDefaultCdnHeadersIfMissing(request: Request): Request {
        val urlStr = request.url.toString()
        if (urlStr.contains("/api/stream-proxy", ignoreCase = true) || isPreSignedStorageUrl(request.url)) {
            return request
        }
        val curRef = request.header("Referer")?.takeIf { it.isNotBlank() }
        val curOrigin = request.header("Origin")?.takeIf { it.isNotBlank() }
        // Respect explicit Referer-only headers (e.g. CricFy/behaviorHints); adding Origin blindly can trigger WAF 403s
        if (curRef != null || curOrigin != null) return request
        val defaults = defaultCdnHeadersForHost(request.url.host)
        val targetRef = defaults["Referer"]
        val targetOrigin = defaults["Origin"] ?: deriveOriginFromReferer(targetRef)
        if (targetRef.isNullOrBlank() && targetOrigin.isNullOrBlank()) return request
        return request.newBuilder().apply {
            if (!targetRef.isNullOrBlank()) header("Referer", targetRef)
            if (!targetOrigin.isNullOrBlank()) header("Origin", targetOrigin)
        }.build()
    }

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

    private fun requestIdentitySignature(request: Request): String {
        val ua = request.header("User-Agent").orEmpty().trim().lowercase()
        val ref = request.header("Referer").orEmpty().trim().lowercase()
        val origin = request.header("Origin").orEmpty().trim().lowercase()
        return "$ua|$ref|$origin"
    }

    private fun buildVariantRequest(
        base: Request,
        userAgent: String?,
        referer: String?,
        origin: String?,
        stripAuthAndCookies: Boolean = false
    ): Request {
        return base.newBuilder().apply {
            if (!userAgent.isNullOrBlank()) {
                header("User-Agent", userAgent)
            }
            if (referer.isNullOrBlank()) {
                removeHeader("Referer")
            } else {
                header("Referer", referer)
            }
            if (origin.isNullOrBlank()) {
                removeHeader("Origin")
            } else {
                header("Origin", origin)
            }
            if (stripAuthAndCookies) {
                removeHeader("Authorization")
                removeHeader("Cookie")
            }
        }.build()
    }

    private fun nextFallbackRequest(
        request: Request,
        response: Response,
        attempt: Int,
        triedSignatures: Set<String>
    ): Request? {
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
        val referer = request.header("Referer")?.takeIf { it.isNotBlank() }
        val origin = request.header("Origin")?.takeIf { it.isNotBlank() }
        val host = request.url.host.lowercase()
        val isStrictLive = isLiveOrHeaderSensitiveRequest(request)
        val isPlayFyHost = isPlayFyCdnHost(host)
        val isCricfyPlaylistHost = host.contains("alex4528")

        // Pre-signed storage URLs reject extra Referer/Origin/Cookie/Authorization headers
        if (code == 403 && isPreSignedStorageUrl(request.url)) {
            if (referer != null || origin != null ||
                !request.header("Authorization").isNullOrBlank() || !request.header("Cookie").isNullOrBlank()
            ) {
                val stripped = buildVariantRequest(request, ua.ifBlank { DEFAULT_MOBILE_USER_AGENT }, null, null, stripAuthAndCookies = true)
                if (requestIdentitySignature(stripped) !in triedSignatures) return stripped
            }
            return null
        }

        val defaults = defaultCdnHeadersForHost(host)
        val effectiveRef = referer ?: defaults["Referer"]
        val effectiveOrigin = origin ?: deriveOriginFromReferer(effectiveRef) ?: defaults["Origin"]

        val candidates = ArrayList<Request>(8)

        if (isUaRejected) {
            if (isPlayFyHost) candidates.add(buildVariantRequest(request, PLAYFY_STREAM_UA, effectiveRef, effectiveOrigin))
            candidates.add(buildVariantRequest(request, IPTV_PLAYER_USER_AGENT, effectiveRef, effectiveOrigin))
            candidates.add(buildVariantRequest(request, CRICFY_M3U_USER_AGENT, effectiveRef, effectiveOrigin))
            candidates.add(buildVariantRequest(request, DESKTOP_CHROME_USER_AGENT, effectiveRef, effectiveOrigin))
        } else {
            // 1. Ensure matching Origin/Referer (explicit or domain-default) with appropriate UA
            if (isPlayFyHost) {
                candidates.add(buildVariantRequest(request, PLAYFY_STREAM_UA, effectiveRef, effectiveOrigin))
            }
            if (isCricfyPlaylistHost) {
                candidates.add(buildVariantRequest(request, CRICFY_M3U_USER_AGENT, effectiveRef, effectiveOrigin))
            }
            if (effectiveRef != null || effectiveOrigin != null) {
                candidates.add(buildVariantRequest(request, ua.ifBlank { DEFAULT_MOBILE_USER_AGENT }, effectiveRef, effectiveOrigin))
                // Try Referer-only (no Origin) since some sports CDNs/WAFs reject unexpected Origin headers with 403
                if (effectiveRef != null) {
                    candidates.add(buildVariantRequest(request, ua.ifBlank { DEFAULT_MOBILE_USER_AGENT }, effectiveRef, null))
                    candidates.add(buildVariantRequest(request, DESKTOP_CHROME_USER_AGENT, effectiveRef, null))
                }
                // 2. Keep valid CDN Referer/Origin and cycle player/browser/okhttp User-Agents
                candidates.add(buildVariantRequest(request, IPTV_PLAYER_USER_AGENT, effectiveRef, effectiveOrigin))
                candidates.add(buildVariantRequest(request, DESKTOP_CHROME_USER_AGENT, effectiveRef, effectiveOrigin))
                candidates.add(buildVariantRequest(request, CRICFY_M3U_USER_AGENT, effectiveRef, effectiveOrigin))
                candidates.add(buildVariantRequest(request, DEFAULT_MOBILE_USER_AGENT, effectiveRef, effectiveOrigin))
            } else {
                candidates.add(buildVariantRequest(request, IPTV_PLAYER_USER_AGENT, null, null))
                candidates.add(buildVariantRequest(request, DESKTOP_CHROME_USER_AGENT, null, null))
                candidates.add(buildVariantRequest(request, CRICFY_M3U_USER_AGENT, null, null))
            }
            // 3. Final recovery: strip stale/hotlink-rejected Referer & Origin completely
            if (code == 403 || code == 406 || !isStrictLive) {
                if (!isStrictLive) {
                    nativeUaPreferredHosts.add(host)
                }
                val strippedPrimaryUa = when {
                    isPlayFyHost -> PLAYFY_STREAM_UA
                    isStrictLive -> DEFAULT_MOBILE_USER_AGENT
                    else -> NATIVE_PLAYER_USER_AGENT
                }
                candidates.add(buildVariantRequest(request, strippedPrimaryUa, null, null))
                candidates.add(buildVariantRequest(request, IPTV_PLAYER_USER_AGENT, null, null))
                candidates.add(buildVariantRequest(request, DESKTOP_CHROME_USER_AGENT, null, null))
            }
        }

        // Return the first untried distinct (User-Agent, Referer, Origin) strategy so we never abort prematurely
        for (cand in candidates) {
            if (requestIdentitySignature(cand) !in triedSignatures) {
                return cand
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

                val isFastProbe = originalRequest.header("X-Avo-Probe") != null
                var current = originalRequest.newBuilder().apply {
                    removeHeader("X-Avo-Probe")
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
                } else {
                    current = applyDefaultCdnHeadersIfMissing(current)
                }

                val triedSignatures = HashSet<String>(8).apply { add(requestIdentitySignature(current)) }
                var response = reqChain.proceed(current)
                var attempts = 0
                val maxRetries = when {
                    isFastProbe -> 0
                    isStreamProxy -> 1
                    else -> 2
                }
                while (!response.isSuccessful && attempts < maxRetries) {
                    val retryReq = nextFallbackRequest(current, response, attempts, triedSignatures) ?: break
                    response.close()
                    triedSignatures.add(requestIdentitySignature(retryReq))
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
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    // Dedicated HTTP/1.1 fallback client used when Live or VOD streams hit transient HTTP/2 errors
    val liveHttp1Client: OkHttpClient by lazy {
        playbackHttpClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    val probeHttpClient: OkHttpClient by lazy {
        playbackHttpClient.newBuilder()
            .dispatcher(probeDispatcher)
            .connectionPool(sharedConnectionPool)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(2_000, TimeUnit.MILLISECONDS)
            .readTimeout(2_400, TimeUnit.MILLISECONDS)
            .callTimeout(3_000, TimeUnit.MILLISECONDS)
            .build()
    }

    fun isStreamUrlLikelyExpired(rawUrl: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val clean = rawUrl.trim().substringBefore('|').substringBefore('#')
        if (!clean.startsWith("http", ignoreCase = true)) return false
        return try {
            val uri = Uri.parse(clean)
            if (!uri.isHierarchical) return false
            val skewNowMs = nowMs + 45_000L
            for (paramName in uri.queryParameterNames) {
                val low = paramName.lowercase()
                if (low == "exp" || low == "expires" || low == "expire" || low == "e") {
                    val v = uri.getQueryParameter(paramName)?.trim()?.toLongOrNull() ?: continue
                    val expMs = when {
                        v in 1_500_000_000L..4_000_000_000L -> v * 1000L
                        v in 1_500_000_000_000L..4_000_000_000_000L -> v
                        else -> continue
                    }
                    if (expMs < skewNowMs) return true
                }
            }
            val amzDate = uri.getQueryParameter("X-Amz-Date") ?: uri.getQueryParameter("x-amz-date")
            val amzExp = (uri.getQueryParameter("X-Amz-Expires") ?: uri.getQueryParameter("x-amz-expires"))?.toLongOrNull()
            if (!amzDate.isNullOrBlank() && amzExp != null && amzExp > 0L) {
                val sdf = java.text.SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(amzDate.trim())
                if (parsed != null && parsed.time + amzExp * 1000L < skewNowMs) {
                    return true
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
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
            if (k.equals("X-Source-Label", ignoreCase = true) ||
                k.equals("X-Server-Name", ignoreCase = true) ||
                k.equals("X-Avo-Probe", ignoreCase = true)
            ) return@forEach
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
