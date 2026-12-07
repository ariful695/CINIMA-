package com.ariful.euthopiar

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var errorOverlay: View
    private lateinit var fullScreenContainer: FrameLayout

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var backPressedTime: Long = 0L

    companion object {
        const val APP_URL = "https://ais-pre-cnufzr6kisnvduc2qzcrnu-868448564139.asia-east1.run.app"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.parseColor("#07090E")
        window.navigationBarColor = Color.parseColor("#07090E")
        WindowCompat.setDecorFitsSystemWindows(window, true)

        buildLayout()
        configureWebView()
        setupBackHandler()

        webView.loadUrl(APP_URL)
    }

    private fun buildLayout() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#07090E"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        swipeRefresh = SwipeRefreshLayout(this).apply {
            setColorSchemeColors(Color.parseColor("#E50914"))
            setProgressBackgroundColorSchemeColor(Color.parseColor("#101422"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnRefreshListener {
                webView.reload()
            }
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#07090E"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        swipeRefresh.addView(webView)
        root.addView(swipeRefresh)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                8,
                android.view.Gravity.TOP
            )
            max = 100
            progressDrawable.setColorFilter(Color.parseColor("#E50914"), android.graphics.PorterDuff.Mode.SRC_IN)
            visibility = View.VISIBLE
        }
        root.addView(progressBar)

        fullScreenContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(fullScreenContainer)

        errorOverlay = buildErrorOverlay()
        root.addView(errorOverlay)

        setContentView(root)
    }

    private fun buildErrorOverlay(): View {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#07090E"))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val card = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(48, 48, 48, 48)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.CENTER
            )
        }

        val logoText = android.widget.TextView(this).apply {
            text = "AVOPLAY"
            setTextColor(Color.WHITE)
            textSize = 24f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }
        card.addView(logoText)

        val descText = android.widget.TextView(this).apply {
            text = "Could not connect to streaming service.\nPlease check your Internet connection."
            setTextColor(Color.parseColor("#9AA3B2"))
            textSize = 13f
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, 36)
        }
        card.addView(descText)

        val retryBtn = android.widget.Button(this).apply {
            text = "Retry Connection"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#E50914"))
            setPadding(48, 16, 48, 16)
            setOnClickListener {
                errorOverlay.visibility = View.GONE
                progressBar.visibility = View.VISIBLE
                webView.loadUrl(APP_URL)
            }
        }
        card.addView(retryBtn)
        overlay.addView(card)

        return overlay
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        settings.cacheMode = WebSettings.LOAD_DEFAULT

        val defaultUa = settings.userAgentString
        settings.userAgentString = "$defaultUa AVOPLAY-Android-App/1.1 (Linux; Android ${Build.VERSION.RELEASE})"

        webView.addJavascriptInterface(AndroidJsBridge(), "NativePlayer")
        webView.addJavascriptInterface(AndroidJsBridge(), "AndroidBridge")

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.grant(request.resources)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback

                swipeRefresh.visibility = View.GONE
                fullScreenContainer.visibility = View.VISIBLE
                fullScreenContainer.addView(view)

                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }

            override fun onHideCustomView() {
                if (customView == null) return

                fullScreenContainer.removeView(customView)
                fullScreenContainer.visibility = View.GONE
                swipeRefresh.visibility = View.VISIBLE

                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null

                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                errorOverlay.visibility = View.GONE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                swipeRefresh.isRefreshing = false
                progressBar.visibility = View.GONE
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    swipeRefresh.isRefreshing = false
                    progressBar.visibility = View.GONE
                    errorOverlay.visibility = View.VISIBLE
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val urlString = uri.toString()

                if (urlString.startsWith("intent://") || urlString.startsWith("vlc://") || urlString.startsWith("market://")) {
                    try {
                        val intent = Intent.parseUri(urlString, Intent.URI_INTENT_SCHEME)
                        if (intent != null) {
                            if (packageManager.resolveActivity(intent, 0) != null) {
                                startActivity(intent)
                                return true
                            }
                            val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                            if (!fallbackUrl.isNullOrBlank()) {
                                view?.loadUrl(fallbackUrl)
                                return true
                            }
                        }
                    } catch (_: Exception) {}
                    return true
                }

                if (!urlString.startsWith("http://") && !urlString.startsWith("https://")) {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        startActivity(intent)
                        return true
                    } catch (_: Exception) {}
                }

                return false
            }
        }
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    webView.webChromeClient?.onHideCustomView()
                    return
                }

                if (webView.canGoBack()) {
                    webView.goBack()
                    return
                }

                val now = System.currentTimeMillis()
                if (now - backPressedTime < 2000L) {
                    finish()
                } else {
                    backPressedTime = now
                    Toast.makeText(this@MainActivity, "Press back again to exit AVOPLAY", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    inner class AndroidJsBridge {
        @JavascriptInterface
        fun isNativeAndroid(): Boolean = true

        @JavascriptInterface
        fun openNativePlayer(payload: String): Boolean {
            try {
                val json = JSONObject(payload)
                val url = json.optString("url")
                if (url.isBlank()) return false

                val title = json.optString("title", "AVOPLAY Stream")
                val isLive = json.optBoolean("isLive", false)
                val headersJson = json.optJSONObject("headers")

                val intent = Intent(this@MainActivity, NativePlayerActivity::class.java).apply {
                    putExtra("EXTRA_URL", url)
                    putExtra("EXTRA_TITLE", title)
                    putExtra("EXTRA_IS_LIVE", isLive)

                    if (headersJson != null) {
                        val headersBundle = Bundle()
                        val keys = headersJson.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            headersBundle.putString(k, headersJson.optString(k))
                        }
                        putExtra("EXTRA_HEADERS", headersBundle)
                    }
                }
                startActivity(intent)
                return true
            } catch (e: Exception) {
                return false
            }
        }

        @JavascriptInterface
        fun setImmersiveFullscreen(payload: String): Boolean {
            runOnUiThread {
                try {
                    val json = JSONObject(payload)
                    val enabled = json.optBoolean("enabled", false)
                    val landscape = json.optBoolean("landscape", false)

                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    if (enabled) {
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                        if (landscape) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                } catch (_: Exception) {}
            }
            return true
        }

        @JavascriptInterface
        fun enterPictureInPicture(): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runOnUiThread {
                    try {
                        enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build())
                    } catch (_: Exception) {}
                }
                return true
            }
            return false
        }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        webView.destroy()
    }
}
