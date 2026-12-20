package com.mochitube.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    companion object {
        private const val CODE_NOTIF = 100
        private const val CODE_MIC = 101
        private const val EXTRA_PREFS = "mochi_extra_prefs"
        private const val KEY_PIP_ENABLED = "pip_enabled"
    }

    private lateinit var rootFrame: FrameLayout
    private lateinit var shellColumn: LinearLayout
    private lateinit var headerFrame: FrameLayout
    private lateinit var defaultHeader: LinearLayout
    private lateinit var searchHeader: LinearLayout
    private lateinit var queryBox: EditText
    private lateinit var pullRefresh: SwipeRefreshLayout
    private lateinit var playerWebView: BackgroundWebView
    private lateinit var navDivider: View
    private lateinit var bottomBar: LinearLayout

    private data class TabItem(val box: LinearLayout, val icon: ImageView, val title: TextView, val isShorts: Boolean)

    private val tabs = mutableListOf<TabItem>()
    private var activeUrl = "https://m.youtube.com/"
    private var lastBrowseUrl = "https://m.youtube.com/"
    private var lastInjectedUrl = ""
    private var currentTitle = "MochiTube"
    private var isMediaPlaying = false
    private var bgServiceRunning = false
    private var pipLayoutApplied = false

    private var fullScreenView: View? = null
    private var fullScreenHost: FullscreenGestureContainer? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null
    private var savedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var waitingMicRequest: PermissionRequest? = null

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var draggingVideo = false

    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) {
                queryBox.setText(text)
                runSearch(text)
            }
        }
    }

    private val mediaControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BackgroundPlayService.ACTION_PLAY -> playCurrentVideo()
                BackgroundPlayService.ACTION_PAUSE -> pauseCurrentVideo()
                BackgroundPlayService.ACTION_PLAY_PAUSE -> if (isMediaPlaying) pauseCurrentVideo() else playCurrentVideo()
                BackgroundPlayService.ACTION_NEXT -> skipToNextVideo()
                BackgroundPlayService.ACTION_PREV -> skipToPrevVideo()
            }
        }
    }

    private fun dp(n: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, n.toFloat(), resources.displayMetrics).toInt()

    private fun themeBg(): Int = Color.parseColor(if (AppPrefs.isOledBlack(this)) "#000000" else "#0F0F0F")

    private fun isPipEnabled(): Boolean =
        getSharedPreferences(EXTRA_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PIP_ENABLED, true)

    private fun setPipEnabled(enabled: Boolean) {
        getSharedPreferences(EXTRA_PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PIP_ENABLED, enabled).apply()
    }

    private fun isInPip(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
    private fun isWatchPage(): Boolean = (playerWebView.url ?: activeUrl).contains("/watch")
    private fun isShortsPage(): Boolean = (playerWebView.url ?: activeUrl).contains("/shorts")
    private fun isMediaPage(): Boolean = isWatchPage() || isShortsPage()
    private fun fullLp(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askNotificationPermission()

        val filter = IntentFilter().apply {
            addAction(BackgroundPlayService.ACTION_PLAY)
            addAction(BackgroundPlayService.ACTION_PAUSE)
            addAction(BackgroundPlayService.ACTION_PLAY_PAUSE)
            addAction(BackgroundPlayService.ACTION_NEXT)
            addAction(BackgroundPlayService.ACTION_PREV)
        }
        runCatching {
            ContextCompat.registerReceiver(this, mediaControlReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }

        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        shellColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = fullLp()
        }
        headerFrame = createHeader()
        navDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#242424"))
        }
        bottomBar = createBottomBar()

        playerWebView = BackgroundWebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            configureWebSettings(settings)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
            }
            addJavascriptInterface(Bridge(), "MochiBridge")
            webViewClient = buildWebClient()
            webChromeClient = buildChromeClient()
            setOnTouchListener { v, ev -> handleVideoSwipeDown(v, ev) }
        }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(playerWebView, true)

        pullRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setColorSchemeColors(Color.parseColor("#FF3B6B"))
            setProgressBackgroundColorSchemeColor(Color.parseColor("#222222"))
            setOnRefreshListener {
                lastInjectedUrl = ""
                playerWebView.reload()
                postDelayed({ isRefreshing = false }, 1200)
            }
            setOnChildScrollUpCallback { _, _ -> playerWebView.scrollY > 0 || isMediaPage() || fullScreenView != null }
            addView(playerWebView)
        }

        shellColumn.addView(headerFrame)
        shellColumn.addView(pullRefresh)
        shellColumn.addView(navDivider)
        shellColumn.addView(bottomBar)
        rootFrame.addView(shellColumn)
        setContentView(rootFrame)

        refreshThemeColors()
        refreshShortsTabVisibility()
        selectTab(0)
        setupBackButton()

        if (savedInstanceState == null) {
            playerWebView.loadUrl("https://m.youtube.com/")
            UpdateChecker.checkForUpdate(this, manual = false)
        } else {
            playerWebView.restoreState(savedInstanceState)
        }
    }

    private fun playCurrentVideo() {
        isMediaPlaying = true
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiManualPause=false;var v=document.querySelector('video');if(v)v.play().catch(function(){});})();",
            null
        )
        refreshPipAndNotification()
    }

    private fun pauseCurrentVideo() {
        isMediaPlaying = false
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiManualPause=true;var v=document.querySelector('video');if(v){if(window.__mochiOrigPause)window.__mochiOrigPause.call(v);else v.pause();}})();",
            null
        )
        refreshPipAndNotification()
    }

    private fun skipToNextVideo() {
        isMediaPlaying = true
        val js = "(function(){window.__mochiManualPause=false;" +
            "var s=['button.ytp-next-button','a.ytp-next-button','button[aria-label*=\"Next video\"]','button[aria-label*=\"Video tiếp theo\"]','button[aria-label*=\"Tiếp theo\"]','button[aria-label*=\"Next\"]','.icon-button[aria-label*=\"Next\"]','.icon-button[aria-label*=\"Tiếp\"]'];" +
            "for(var i=0;i<s.length;i++){var b=document.querySelector(s[i]);if(b&&!b.disabled&&b.getAttribute('aria-disabled')!=='true'){b.click();return;}}" +
            "var l=document.querySelectorAll('ytm-compact-video-renderer a[href*=\"/watch\"],ytm-video-with-context-renderer a[href*=\"/watch\"],a[href*=\"/watch?v=\"]');" +
            "for(var j=0;j<l.length;j++){if(l[j].href&&l[j].href!==location.href&&l[j].href.indexOf('v=')!==-1){l[j].click();return;}}})();"
        playerWebView.evaluateJavascript(js, null)
        refreshPipAndNotification()
    }

    private fun skipToPrevVideo() {
        isMediaPlaying = true
        val js = "(function(){window.__mochiManualPause=false;var v=document.querySelector('video');" +
            "if(v&&v.currentTime>3){v.currentTime=0;v.play().catch(function(){});return;}" +
            "var s=['button.ytp-prev-button','a.ytp-prev-button','button[aria-label*=\"Previous\"]','button[aria-label*=\"Trước\"]'];" +
            "for(var i=0;i<s.length;i++){var b=document.querySelector(s[i]);if(b&&!b.disabled&&b.getAttribute('aria-disabled')!=='true'){b.click();return;}}" +
            "if(history.length>1)history.back();})();"
        playerWebView.evaluateJavascript(js, null)
        refreshPipAndNotification()
    }

    private fun keepPlayingOnceIfNeeded() {
        if (!isMediaPage()) return
        playerWebView.evaluateJavascript(
            "(function(){if(window.__mochiManualPause)return;var v=document.querySelector('video');if(v&&v.paused&&!v.ended)v.play().catch(function(){});})();",
            null
        )
    }

    private fun refreshPipAndNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPip()) {
            runCatching { setPictureInPictureParams(makePipParams()) }
        }
        if (bgServiceRunning || isInPip()) startOrUpdateBgService()
    }

    private fun applyVideoZoom(scale: Float) {
        val js = if (scale in 0.99f..1.01f) {
            "(function(){var v=document.querySelector('video');if(v){v.style.removeProperty('transform');v.style.removeProperty('transform-origin');}})();"
        } else {
            val s = String.format(Locale.US, "%.3f", scale)
            "(function(){var v=document.querySelector('video');if(v){var c=v.closest('.html5-video-container');if(c)c.style.overflow='hidden';v.style.setProperty('transform-origin','center center','important');v.style.setProperty('transform','scale($s)','important');}})();"
        }
        playerWebView.evaluateJavascript(js, null)
    }

    @SuppressLint("ClickableViewAccessibility")
    private inner class FullscreenGestureContainer(ctx: Context) : FrameLayout(ctx) {
        private val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
        private val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        private val barWidth = dp(124)

        private var mode = 0
        private var downX = 0f
        private var downY = 0f
        private var startVal = 0f
        private var lastAppliedVol = -1
        private var currentBrightness = -1f
        private var rawZoom = 1f
        private var lastSentZoom = 1f
        private var isPinching = false
        private var lastScaleEvTime = -1L

        private val hudLabel = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        private val hudFill = View(ctx).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF3B6B"))
                cornerRadius = dp(3).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(0, dp(4))
        }
        private val hudBox = LinearLayout(ctx).apply {
            val track = FrameLayout(ctx).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#55FFFFFF"))
                    cornerRadius = dp(3).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(barWidth, dp(4)).apply { topMargin = dp(6) }
                addView(hudFill)
            }
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            isClickable = false
            isFocusable = false
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC141414"))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(24) }
            addView(hudLabel)
            addView(track)
        }
        private val hideHudTask = Runnable {
            hudBox.animate().alpha(0f).setDuration(220).withEndAction { hudBox.visibility = View.GONE }.start()
        }

        private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinching = true
                mode = 3
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                rawZoom = (rawZoom * detector.scaleFactor).coerceIn(0.6f, 3.0f)
                val shown = if (rawZoom in 0.96f..1.04f) 1.0f else rawZoom
                if (abs(shown - lastSentZoom) >= 0.015f || (shown == 1.0f && lastSentZoom != 1.0f)) {
                    lastSentZoom = shown
                    applyVideoZoom(shown)
                }
                val label = if (shown == 1.0f) "🔍 1.0x (Mặc định)" else String.format(Locale.US, "🔍 %.2fx", shown)
                val pct = ((shown - 0.6f) / 2.4f).coerceIn(0f, 1f)
                showHud(label, pct)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                if (rawZoom in 0.96f..1.04f) {
                    rawZoom = 1.0f
                    lastSentZoom = 1.0f
                    applyVideoZoom(1.0f)
                }
                scheduleHideHud()
            }
        })

        fun attachHudOverlay() {
            if (hudBox.parent == null) addView(hudBox)
            hudBox.bringToFront()
        }

        fun resetZoom() {
            removeCallbacks(hideHudTask)
            rawZoom = 1.0f
            lastSentZoom = 1.0f
            applyVideoZoom(1.0f)
        }

        private fun feedScale(ev: MotionEvent) {
            if (ev.eventTime != lastScaleEvTime)
