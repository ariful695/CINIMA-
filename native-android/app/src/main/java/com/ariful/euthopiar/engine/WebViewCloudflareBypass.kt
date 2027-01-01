package com.ariful.euthopiar.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Off-screen Android WebView resolver for HTTP 403/503 HTML JS interstitial challenges
 * (such as Cloudflare "Just a moment..." pages) encountered by raw OkHttp scraper requests.
 *
 * Uses Android's standard WebView & CookieManager APIs:
 * - Serializes solves behind a single Mutex with one reusable off-screen WebView to cap memory.
 * - Blocks image downloads for faster challenge completion.
 * - Caches solved cookies (e.g. cf_clearance) and matching User-Agent per host for 25 minutes so
 *   subsequent OkHttp calls run directly at full native speed without invoking WebView again.
 * - Applies a 10-minute cooldown per failing host so dead/hard-blocked domains never stall scraping.
 */
object WebViewCloudflareBypass {

    data class BypassResult(
        val status: Int,
        val finalUrl: String,
        val body: String,
        val cookieHeader: String,
        val userAgent: String
    )

    private data class CachedHostSession(
        val cookieHeader: String,
        val userAgent: String,
        val expiresAtMs: Long
    )

    private const val SESSION_TTL_MS = 25L * 60L * 1000L
    private const val FAIL_COOLDOWN_MS = 3L * 60L * 1000L
    private const val MANUAL_CAPTCHA_COOLDOWN_MS = 5L * 60L * 1000L
    private const val POLL_INTERVAL_MS = 380L
    private const val IDLE_DESTROY_DELAY_MS = 90L * 1000L

    private val CHALLENGE_MARKERS = listOf(
        "cf-browser-verification",
        "just a moment",
        "attention required",
        "_cf_chl_opt",
        "cf-chl-bypass",
        "cf_chl_",
        "challenge-platform",
        "checking your browser",
        "enable javascript and cookies to continue",
        "turnstile"
    )

    private val INTERACTIVE_CAPTCHA_MARKERS = listOf(
        "cf-turnstile",
        "challenges.cloudflare.com/turnstile",
        "verify you are human",
        "are you a robot",
        "complete the security check",
        "please verify that you are human"
    )

    private val HARD_BLOCK_MARKERS = listOf(
        "error code: 1020",
        "error code: 1010",
        "error code: 1009",
        "sorry, you have been blocked",
        "access denied | cloudflare",
        "access denied | "
    )

    private val BINARY_EXTENSION_REGEX = Regex(
        "\\.(mp4|mkv|m3u8|mpd|ts|webm|avi|mov|flv|m4s|mp3|aac|flac|jpg|jpeg|png|webp|gif|svg|ico|woff2?|ttf|css|js|zip|rar)(\\?.*)?$",
        RegexOption.IGNORE_CASE
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var webViewRef: WebView? = null

    @Volatile
    private var lastUsedAtMs: Long = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val solveMutex = Mutex()
    private val hostSessions = ConcurrentHashMap<String, CachedHostSession>()
    private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val cleanupScheduled = AtomicBoolean(false)

    private val idleDestroyRunnable = Runnable {
        cleanupScheduled.set(false)
        val idleFor = System.currentTimeMillis() - lastUsedAtMs
        if (idleFor >= IDLE_DESTROY_DELAY_MS - 1_000L && !solveMutex.isLocked) {
            destroyWebViewOnMain()
        }
    }

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun isCloudflareChallenge(statusCode: Int, contentType: String, bodySample: String): Boolean {
        if (statusCode != 403 && statusCode != 503 && statusCode != 429) return false
        val ct = contentType.lowercase(Locale.US)
        if (ct.isNotBlank() && !ct.contains("text/html") && !ct.contains("application/xhtml")) {
            return false
        }
        if (bodySample.isBlank()) return false
        val low = bodySample.take(12_000).lowercase(Locale.US)
        return CHALLENGE_MARKERS.any { low.contains(it) }
    }

    fun isInteractiveCaptcha(bodySample: String): Boolean {
        if (bodySample.isBlank()) return false
        val low = bodySample.take(12_000).lowercase(Locale.US)
        val hasChallengeContext = low.contains("cloudflare") ||
            low.contains("captcha") ||
            low.contains("cf-ray") ||
            low.contains("ray id") ||
            low.contains("challenge-platform") ||
            low.contains("just a moment") ||
            low.contains("attention required")
        if (!hasChallengeContext) return false
        if (INTERACTIVE_CAPTCHA_MARKERS.any { low.contains(it) }) return true
        // Only treat third-party captcha scripts as a hard block on small challenge pages
        return low.length < 40_000 && (low.contains("class=\"h-captcha\"") || low.contains("class=\"g-recaptcha\""))
    }

    fun isHardBlocked(bodySample: String): Boolean {
        if (bodySample.isBlank()) return false
        val low = bodySample.take(12_000).lowercase(Locale.US)
        return HARD_BLOCK_MARKERS.any { low.contains(it) } || isInteractiveCaptcha(low)
    }

    fun cookieHeaderFor(host: String): String? {
        val key = host.lowercase(Locale.US).trim()
        if (key.isBlank()) return null
        val cached = hostSessions[key]
        if (cached != null) {
            if (cached.expiresAtMs > System.currentTimeMillis() && cached.cookieHeader.isNotBlank()) {
                return cached.cookieHeader
            }
            hostSessions.remove(key)
        }
        return runCatching {
            val fromManager = CookieManager.getInstance().getCookie("https://$key/")
            fromManager?.takeIf { it.contains("cf_clearance=", ignoreCase = true) }
        }.getOrNull()
    }

    fun userAgentFor(host: String): String? {
        val key = host.lowercase(Locale.US).trim()
        if (key.isBlank()) return null
        val cached = hostSessions[key] ?: return null
        return if (cached.expiresAtMs > System.currentTimeMillis()) cached.userAgent else null
    }

    fun mergeCookieHeaders(existing: String?, extra: String?): String? {
        if (existing.isNullOrBlank()) return extra?.takeIf { it.isNotBlank() }
        if (extra.isNullOrBlank()) return existing
        val map = LinkedHashMap<String, String>()
        for (part in (existing.split(";") + extra.split(";"))) {
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                val name = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (name.isNotBlank()) {
                    map[name] = value
                }
            }
        }
        if (map.isEmpty()) return null
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun isCoolingDown(host: String): Boolean {
        val key = host.lowercase(Locale.US).trim()
        return (hostCooldownUntilMs[key] ?: 0L) > System.currentTimeMillis()
    }

    fun clearCache() {
        hostSessions.clear()
        hostCooldownUntilMs.clear()
    }

    fun releaseIfIdle() {
        if (!solveMutex.isLocked && webViewRef != null) {
            mainHandler.post {
                if (!solveMutex.isLocked) {
                    destroyWebViewOnMain()
                }
            }
        }
    }

    suspend fun fetchWithBypass(
        url: String,
        userAgent: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 12_000L
    ): BypassResult? {
        val ctx = appContext ?: return null
        if (!url.startsWith("http", ignoreCase = true)) return null
        if (BINARY_EXTENSION_REGEX.containsMatchIn(url)) return null
        val host = extractHost(url)
        if (host.isBlank() || isCoolingDown(host)) return null

        return solveMutex.withLock {
            if (isCoolingDown(host)) return@withLock null
            lastUsedAtMs = System.currentTimeMillis()
            val pageFinished = AtomicBoolean(false)
            val fatalError = AtomicBoolean(false)
            val effectiveUa = userAgent.ifBlank {
                runCatching { WebSettings.getDefaultUserAgent(ctx) }.getOrDefault(
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
            }

            val loaded = withContext(Dispatchers.Main) {
                runCatching {
                    val wv = getOrCreateWebViewOnMain(ctx)
                    runCatching {
                        val cookieMgr = CookieManager.getInstance()
                        cookieMgr.setAcceptCookie(true)
                        cookieMgr.setAcceptThirdPartyCookies(wv, true)
                    }

                    wv.settings.userAgentString = effectiveUa
                    wv.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            pageFinished.set(true)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                val code = error?.errorCode ?: 0
                                if (code == ERROR_HOST_LOOKUP || code == ERROR_CONNECT || code == ERROR_FAILED_SSL_HANDSHAKE) {
                                    fatalError.set(true)
                                }
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            fatalError.set(true)
                            hostCooldownUntilMs[host] = System.currentTimeMillis() + FAIL_COOLDOWN_MS
                            if (view === webViewRef) {
                                webViewRef = null
                            }
                            runCatching {
                                view?.removeAllViews()
                                view?.destroy()
                            }
                            return true
                        }
                    }

                    val safeHeaders = LinkedHashMap<String, String>()
                    headers.forEach { (k, v) ->
                        if (k.isNotBlank() && v.isNotBlank() &&
                            !k.equals("User-Agent", true) &&
                            !k.equals("Host", true) &&
                            !k.equals("Content-Length", true) &&
                            !k.equals("Accept-Encoding", true)
                        ) {
                            safeHeaders[k] = v
                        }
                    }
                    wv.stopLoading()
                    wv.loadUrl(url, safeHeaders)
                    true
                }.getOrDefault(false)
            }

            if (!loaded) {
                hostCooldownUntilMs[host] = System.currentTimeMillis() + FAIL_COOLDOWN_MS
                return@withLock null
            }

            val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(4_000L, 18_000L)
            var result: BypassResult? = null
            var seenClearCandidateAt = 0L

            try {
                while (System.currentTimeMillis() < deadline && !fatalError.get()) {
                    delay(POLL_INTERVAL_MS)
                    val snapshot = withContext(Dispatchers.Main) {
                        val wv = webViewRef ?: return@withContext null
                        val currentUrl = runCatching { wv.url.orEmpty() }.getOrDefault("").ifBlank { url }
                        val cookies = runCatching {
                            CookieManager.getInstance().getCookie(currentUrl)
                                ?: CookieManager.getInstance().getCookie("https://$host/")
                        }.getOrNull().orEmpty()
                        Triple(currentUrl, cookies, evaluateHtmlSnapshot(wv))
                    } ?: break

                    val currentUrl = snapshot.first
                    val cookies = snapshot.second
                    val rawEval = snapshot.third
                    val html = awaitHtmlResult(rawEval)

                    if (html.isNullOrBlank()) continue
                    val low = html.take(12_000).lowercase(Locale.US)
                    if (isInteractiveCaptcha(low)) {
                        // Never pop up a WebView or wait out manual CAPTCHAs — skip and cool down fast
                        hostCooldownUntilMs[host] = System.currentTimeMillis() + MANUAL_CAPTCHA_COOLDOWN_MS
                        return@withLock null
                    }
                    if (isHardBlocked(low)) {
                        hostCooldownUntilMs[host] = System.currentTimeMillis() + FAIL_COOLDOWN_MS
                        return@withLock null
                    }
                    val stillChallenge = CHALLENGE_MARKERS.any { low.contains(it) }
                    val hasClearanceCookie = cookies.contains("cf_clearance=", ignoreCase = true)

                    if (!stillChallenge && html.length > 220 && (pageFinished.get() || hasClearanceCookie)) {
                        if (seenClearCandidateAt == 0L) {
                            seenClearCandidateAt = System.currentTimeMillis()
                            // Allow one short beat for any SPA redirect or cookie commit
                            if (!hasClearanceCookie) continue
                        }
                        runCatching { CookieManager.getInstance().flush() }
                        val session = CachedHostSession(
                            cookieHeader = cookies,
                            userAgent = effectiveUa,
                            expiresAtMs = System.currentTimeMillis() + SESSION_TTL_MS
                        )
                        hostSessions[host] = session
                        val finalHost = extractHost(currentUrl)
                        if (finalHost.isNotBlank() && finalHost != host) {
                            hostSessions[finalHost] = session
                        }
                        hostCooldownUntilMs.remove(host)
                        result = BypassResult(
                            status = 200,
                            finalUrl = currentUrl,
                            body = html,
                            cookieHeader = cookies,
                            userAgent = effectiveUa
                        )
                        break
                    } else {
                        seenClearCandidateAt = 0L
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    runCatching { webViewRef?.stopLoading() }
                }
                lastUsedAtMs = System.currentTimeMillis()
                scheduleIdleCleanup()
            }

            if (result == null) {
                hostCooldownUntilMs[host] = System.currentTimeMillis() + FAIL_COOLDOWN_MS
            }
            result
        }
    }

    private fun evaluateHtmlSnapshot(webView: WebView): kotlinx.coroutines.CompletableDeferred<String?> {
        val deferred = kotlinx.coroutines.CompletableDeferred<String?>()
        runCatching {
            webView.evaluateJavascript(
                "(function(){try{return document.documentElement?document.documentElement.outerHTML:'';}catch(e){return '';}})();"
            ) { raw ->
                val decoded = decodeJsString(raw)
                deferred.complete(decoded)
            }
        }.onFailure {
            deferred.complete(null)
        }
        return deferred
    }

    private suspend fun awaitHtmlResult(deferred: kotlinx.coroutines.CompletableDeferred<String?>): String? {
        return kotlinx.coroutines.withTimeoutOrNull(2_000L) {
            deferred.await()
        }
    }

    private fun decodeJsString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching {
            val parsed = JSONTokener(raw).nextValue()
            parsed as? String
        }.getOrNull()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebViewOnMain(context: Context): WebView {
        webViewRef?.let { return it }
        val wv = WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = false
            settings.blockNetworkImage = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webViewClient = object : WebViewClient() {
                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    if (view === webViewRef) webViewRef = null
                    runCatching {
                        view?.removeAllViews()
                        view?.destroy()
                    }
                    return true
                }
            }
            layout(0, 0, 1080, 1920)
        }
        webViewRef = wv
        return wv
    }

    private fun scheduleIdleCleanup() {
        if (cleanupScheduled.compareAndSet(false, true)) {
            mainHandler.postDelayed(idleDestroyRunnable, IDLE_DESTROY_DELAY_MS)
        }
    }

    private fun destroyWebViewOnMain() {
        val wv = webViewRef ?: return
        webViewRef = null
        runCatching {
            wv.stopLoading()
            wv.clearHistory()
            wv.loadUrl("about:blank")
            wv.removeAllViews()
            wv.destroy()
        }
    }

    private fun extractHost(url: String): String =
        runCatching { URI(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
}
