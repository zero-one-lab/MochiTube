package com.mochitube.player

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.ContextThemeWrapper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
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
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    companion object {
        private const val CODE_NOTIF = 100
        private const val CODE_MIC = 101
        private const val EXTRA_PREFS = "mochi_extra_prefs"
        private const val KEY_PIP_ENABLED = "pip_enabled"
        private const val HOME_URL = "https://m.youtube.com/"

        /** Trang nhẹ dùng để làm nóng player; không bao giờ được mở ở WebView duyệt video. */
        private const val PREWARM_URL = "https://m.youtube.com/results"
        private const val REFRESH_TIMEOUT_MS = 10_000L
        private const val REVEAL_PROBE_MS = 150L
        private const val REVEAL_NO_VIDEO_MS = 2_500L
        private const val REVEAL_TIMEOUT_MS = 10_000L
        private val LIVE_VIDEO_ID = Regex("[A-Za-z0-9_-]{6,20}")
    }

    private enum class PlayerState { HIDDEN, EXPANDED, MINI }

    private data class ZoomSnap(val scale: Float, val label: String, val dwell: Float)

    private inner class SmartSwipeRefreshLayout(ctx: Context) : SwipeRefreshLayout(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var startX = 0f
        private var startY = 0f
        private var horizontalLocked = false

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.x
                    startY = ev.y
                    horizontalLocked = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (horizontalLocked) return false
                    val dx = abs(ev.x - startX)
                    val dy = ev.y - startY
                    if (dx > slop && dx > abs(dy) * 0.7f) {
                        horizontalLocked = true
                        return false
                    }
                    if (dy < dp(24) || dy <= dx * 2.2f) {
                        return false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    horizontalLocked = false
                }
            }
            return super.onInterceptTouchEvent(ev)
        }
    }

    private lateinit var rootFrame: FrameLayout
    private lateinit var shellColumn: FrameLayout
    private lateinit var browseContainer: FrameLayout
    private lateinit var headerOverlay: LinearLayout
    private lateinit var incognitoBanner: TextView
    private lateinit var statusScrim: View
    private lateinit var headerFrame: FrameLayout
    private lateinit var headerDivider: View
    private lateinit var defaultHeader: LinearLayout
    private lateinit var searchHeader: LinearLayout
    private lateinit var brandLogoWrap: FrameLayout
    private lateinit var brandTitleView: TextView
    private lateinit var queryBox: EditText
    private lateinit var pullRefresh: SwipeRefreshLayout
    private lateinit var browseWebContext: ContextThemeWrapper
    private lateinit var playerWebContext: ContextThemeWrapper
    private lateinit var browseWebView: WebView
    private lateinit var playerWebView: BackgroundWebView
    private lateinit var playerLoadingOverlay: FrameLayout
    private lateinit var loadingSpinner: ProgressBar
    private lateinit var loadingLogoWrap: FrameLayout
    private lateinit var loadingCaption: TextView
    private lateinit var navDivider: View
    private lateinit var bottomBar: LinearLayout
    private lateinit var bottomChrome: LinearLayout
    private var navHidden = false
    private var navHideFraction = 0f
    private var navScrollAccum = 0f
    private var navIgnoreScrollUntil = 0L
    private var navAnimator: ValueAnimator? = null

    private lateinit var miniBar: LinearLayout
    private lateinit var miniTitle: TextView
    private lateinit var miniStatus: TextView
    private lateinit var miniStatusDot: View
    private lateinit var miniPlayPauseBtn: ImageButton
    private lateinit var miniCloseBtn: ImageButton
    private lateinit var speed2xBadge: TextView

    private data class TabItem(
        val box: LinearLayout,
        val pill: FrameLayout,
        val icon: ImageView,
        val title: TextView,
        val isShorts: Boolean
    )

    private val tabs = mutableListOf<TabItem>()
    private val headerCircleBtns = mutableListOf<FrameLayout>()
    private val themedIcons = mutableListOf<ImageButton>()
    private var currentTheme: AppTheme = AppPrefs.THEMES.first()
    private var currentMode: AppearanceMode = AppearanceMode.DARK
    private var selectedTabIdx = 0
    private var sysTopPx = 0
    private var headerScrollOffset = 0f
    private var activeBrowseUrl = "https://m.youtube.com/"
    private var lastBrowseUrl = "https://m.youtube.com/"
    private var lastBrowseInjectedUrl = ""
    private var lastPlayerInjectedUrl = ""
    private var currentWatchUrl = ""
    private var currentTitle = "MochiTube"
    private var currentVideoAspect = 16f / 9f
    private var playerState = PlayerState.HIDDEN
    private var videoOnlyMode = 0
    private var isMediaPlaying = false
    private var bgServiceRunning = false

    private var waitingPlayerReveal = false
    private var pendingVideoId = ""
    private val revealProbeTask = Runnable { probePlayerPage() }
    private var maskShownAt = 0L
    private val refreshTimeoutTask = Runnable { pullRefresh.isRefreshing = false }

    @Volatile
    private var adBlockEnabled = true
    @Volatile
    private var incognitoEnabled = false
    private var audioSaverApplied = false
    private var playerWarmed = false
    private var prewarmScheduled = false
    private var clearPrewarmHistory = false
    private var pendingBrowseGoBack = false
    private var pendingNavUrl = ""
    private var navFallbackTask: Runnable? = null

    private var lastInterceptUrl = ""
    private var lastInterceptTime = 0L

    private var fullScreenView: View? = null
    private var fullScreenHost: FullscreenGestureContainer? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null
    private var savedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var waitingMicRequest: PermissionRequest? = null
    private var settingsSheet: BottomSheetDialog? = null
    private var liveChatPanel: LinearLayout? = null
    private var liveChatWebView: WebView? = null
    private var liveChatVideoId = ""

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var draggingVideo = false
    private var holding2xPortrait = false
    private var portrait2xTask: Runnable? = null
    private var miniTouchX = 0f
    private var miniTouchY = 0f
    private var miniSwipingX = false

    private var sleepTimerEndMs = 0L
    private var sleepEndOfVideo = false
    private val sleepTimerTask = Runnable { triggerSleepTimer() }
    private var lastSponsorVideoId = ""
    private var lastDislikeVideoId = ""
    private var lastBgVideoId = ""

    private val miniOutline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, dp(12).toFloat())
        }
    }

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

    private fun isLightMode(): Boolean = currentMode == AppearanceMode.LIGHT
    private fun accentCol(): Int = currentTheme.accentColor(isLightMode())
    private fun accentSoftCol(): Int = currentTheme.accentSoftColor(isLightMode())
    private fun onAccentCol(): Int = currentTheme.onAccentColor(isLightMode())
    private fun pillBgCol(): Int = currentTheme.pillBgColor(isLightMode())
    private fun borderGlowCol(): Int = currentTheme.borderGlowColor(isLightMode())
    private fun themeBg(): Int = currentTheme.surfaceColor(currentMode)
    private fun themeCardBg(): Int = currentTheme.cardColor(currentMode)
    private fun primaryTextCol(): Int = if (isLightMode()) Color.parseColor("#14141C") else Color.WHITE
    private fun secondaryTextCol(): Int = if (isLightMode()) Color.parseColor("#626274") else Color.parseColor("#9A9AA8")
    private fun hairlineCol(): Int = if (isLightMode()) Color.parseColor("#16000000") else Color.parseColor("#18FFFFFF")

    private fun buildBrandTitleSpannable(accentColor: Int, baseTextColor: Int = primaryTextCol()): SpannableString {
        return SpannableString("MochiTube").apply {
            setSpan(ForegroundColorSpan(baseTextColor), 0, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(accentColor), 5, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun styleSwitch(sw: SwitchCompat, t: AppTheme, light: Boolean) {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked)
        )
        val offThumb = if (light) Color.parseColor("#7A7A8C") else Color.parseColor("#B8B8C4")
        val offTrack = if (light) Color.parseColor("#24000000") else Color.parseColor("#2A2A34")
        sw.thumbTintList = ColorStateList(states, intArrayOf(t.accentColor(light), offThumb))
        sw.trackTintList = ColorStateList(states, intArrayOf(t.pillBgColor(light), offTrack))
    }

    private fun syncYoutubeThemeCookie(isLight: Boolean) {
        runCatching {
            val cm = CookieManager.getInstance()
            val existing = cm.getCookie("https://m.youtube.com").orEmpty()
            val prefRaw = existing.split(";")
                .map { it.trim() }
                .firstOrNull { it.startsWith("PREF=") }
                ?.removePrefix("PREF=")
                .orEmpty()
            val darkBit = 0x400L
            val oldFlags = prefRaw.split("&")
                .firstOrNull { it.startsWith("f6=") }
                ?.removePrefix("f6=")
                ?.toLongOrNull(16)
                ?: 0x40000L
            val flags = if (isLight) (oldFlags or 0x40000L) and darkBit.inv() else (oldFlags or darkBit) and 0x40000L.inv()
            val targetF6 = flags.toString(16)
            val parts = prefRaw.split("&")
                .filter { it.isNotBlank() && !it.startsWith("f6=") }
                .toMutableList()
            parts.add("f6=$targetF6")
            val cookieVal = "PREF=${parts.joinToString("&")}; domain=.youtube.com; path=/; max-age=31536000; SameSite=Lax"
            cm.setCookie("https://m.youtube.com", cookieVal)
            cm.setCookie("https://www.youtube.com", cookieVal)
            cm.flush()
        }
    }

    /**
     * WebView suy ra prefers-color-scheme từ theme của context. Dùng theme cố định theo cài đặt của app
     * để khi xoay ngang/toàn màn hình không bị lấy theo chế độ tối của điện thoại.
     */
    private fun webThemeRes(): Int =
        if (isLightMode()) android.R.style.Theme_Material_Light_NoActionBar else android.R.style.Theme_Material_NoActionBar

    private fun applyWebColorScheme() {
        browseWebContext.setTheme(webThemeRes())
        playerWebContext.setTheme(webThemeRes())
        browseWebView.dispatchConfigurationChanged(resources.configuration)
        playerWebView.dispatchConfigurationChanged(resources.configuration)
    }

    private fun isPipEnabled(): Boolean =
        getSharedPreferences(EXTRA_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PIP_ENABLED, true)

    private fun setPipEnabled(enabled: Boolean) {
        getSharedPreferences(EXTRA_PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PIP_ENABLED, enabled).apply()
    }

    private fun isInPip(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
    private fun isShortsPage(): Boolean = (browseWebView.url ?: activeBrowseUrl).contains("/shorts")
    private fun hasActiveVideo(): Boolean = playerState != PlayerState.HIDDEN
    private fun fullLp(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    private fun expandedPlayerLp(): FrameLayout.LayoutParams =
        fullLp().apply { topMargin = if (isInPip() || fullScreenView != null) 0 else sysTopPx }

    private fun browseTopPadDp(): Int {
        if (headerOverlay.visibility != View.VISIBLE) return 0
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val bannerDp = if (::incognitoBanner.isInitialized && incognitoBanner.visibility == View.VISIBLE) 26f else 0f
        return ((sysTopPx / density) + 59f + bannerDp).roundToInt()
    }

    private fun syncBrowseTopPaddingJs() {
        val pad = browseTopPadDp()
        browseWebView.evaluateJavascript(
            "document.documentElement.style.setProperty('--mochi-browse-top-pad','${pad}px');",
            null
        )
    }

    private fun resetHeaderScroll() {
        headerScrollOffset = 0f
        headerOverlay.translationY = 0f
        statusScrim.alpha = 0f
    }

    /** Đường kẻ 1dp + thanh tab 64dp. */
    private fun navChromeHeight(): Int = dp(1) + dp(64)

    private fun setBrowseBottomMargin(px: Int) {
        val lp = browseContainer.layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.bottomMargin == px) return
        lp.bottomMargin = px
        browseContainer.layoutParams = lp
    }

    private fun applyNavHideFraction(fraction: Float) {
        navHideFraction = fraction
        bottomChrome.translationY = navChromeHeight() * fraction
        val miniShift = if (playerState == PlayerState.MINI) dp(58) * fraction else 0f
        miniBar.translationY = miniShift
        if (playerState == PlayerState.MINI && !isInPip()) playerWebView.translationY = miniShift
    }

    /** Hiện lại thanh tab ngay, dùng khi đổi trang / đổi trạng thái màn hình. */
    private fun resetBottomBar() {
        navAnimator?.cancel()
        navAnimator = null
        navHidden = false
        navScrollAccum = 0f
        applyNavHideFraction(0f)
        setBrowseBottomMargin(if (bottomBar.visibility == View.VISIBLE) navChromeHeight() else 0)
    }

    /**
     * Ẩn/hiện thanh tab khi cuộn. Khung web chỉ đổi kích thước một lần mỗi lần ẩn/hiện
     * (không đổi theo từng khung hình) để cuộn không bị giật.
     */
    private fun setNavHidden(hidden: Boolean) {
        if (navHidden == hidden || bottomBar.visibility != View.VISIBLE) return
        navHidden = hidden
        navScrollAccum = 0f
        navIgnoreScrollUntil = SystemClock.uptimeMillis() + 280L
        navAnimator?.cancel()
        if (hidden) setBrowseBottomMargin(0)
        val animator = ValueAnimator.ofFloat(navHideFraction, if (hidden) 1f else 0f)
        navAnimator = animator
        animator.duration = 180L
        animator.addUpdateListener { applyNavHideFraction(it.animatedValue as Float) }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (navAnimator !== animator) return
                navAnimator = null
                if (!navHidden && bottomBar.visibility == View.VISIBLE) {
                    navIgnoreScrollUntil = SystemClock.uptimeMillis() + 120L
                    setBrowseBottomMargin(navChromeHeight())
                }
            }
        })
        animator.start()
    }

    private fun onBrowseScrolled(scrollY: Int, dy: Int) {
        if (scrollY <= dp(6)) {
            setNavHidden(false)
            return
        }
        if (dy == 0 || SystemClock.uptimeMillis() < navIgnoreScrollUntil) return
        if ((dy > 0) != (navScrollAccum > 0f)) navScrollAccum = 0f
        navScrollAccum += dy
        if (navScrollAccum > dp(24) && browseWebView.canScrollVertically(1)) {
            setNavHidden(true)
        } else if (navScrollAccum < -dp(16)) {
            setNavHidden(false)
        }
    }

    private fun videoIdFromUrl(url: String): String? = runCatching {
        val u = Uri.parse(url)
        u.getQueryParameter("v")?.takeIf { it.length >= 6 } ?: run {
            val segs = u.pathSegments
            val liveIdx = segs.indexOf("live")
            if (liveIdx >= 0 && liveIdx + 1 < segs.size) {
                segs[liveIdx + 1].takeIf { it.length >= 6 }
            } else {
                null
            }
        }
    }.getOrNull()

    private fun isWatchLikeUrl(url: String): Boolean =
        url.contains("/watch", ignoreCase = true) || url.contains("/live/", ignoreCase = true)

    /** `/results` không có từ khóa luôn hiện "Không tìm thấy kết quả" nên không phải trang hợp lệ để duyệt. */
    private fun isEmptyResultsUrl(url: String): Boolean = runCatching {
        val u = Uri.parse(url)
        u.host?.endsWith("youtube.com", ignoreCase = true) == true &&
            u.path?.trimEnd('/') == "/results" &&
            u.getQueryParameter("search_query").isNullOrBlank() &&
            u.getQueryParameter("q").isNullOrBlank()
    }.getOrDefault(false)

    private fun isBrowseRoute(url: String): Boolean {
        if (isWatchLikeUrl(url) || isEmptyResultsUrl(url)) return false
        return url.contains("youtube.com/@", ignoreCase = true) ||
            url.contains("youtube.com/channel/", ignoreCase = true) ||
            url.contains("youtube.com/c/", ignoreCase = true) ||
            url.contains("youtube.com/user/", ignoreCase = true) ||
            url.contains("youtube.com/results", ignoreCase = true) ||
            url.contains("youtube.com/feed/", ignoreCase = true) ||
            url.contains("youtube.com/playlist", ignoreCase = true) ||
            url.contains("youtube.com/shorts", ignoreCase = true)
    }

    private fun openBrowseUrlFromPlayer(url: String) {
        if (url.isBlank() || isEmptyResultsUrl(url)) return
        if (playerState == PlayerState.EXPANDED) {
            minimizePlayer()
        }
        browseWebView.loadUrl(url)
    }

    private fun refreshBrowsePage() {
        lastBrowseInjectedUrl = ""
        pullRefresh.removeCallbacks(refreshTimeoutTask)
        pullRefresh.postDelayed(refreshTimeoutTask, REFRESH_TIMEOUT_MS)
        val current = browseWebView.url.orEmpty()
        if (!current.startsWith("http") || isEmptyResultsUrl(current)) {
            browseWebView.loadUrl(HOME_URL)
        } else {
            browseWebView.reload()
        }
    }

    private fun finishBrowseRefresh() {
        pullRefresh.removeCallbacks(refreshTimeoutTask)
        pullRefresh.isRefreshing = false
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        currentMode = AppPrefs.getAppearanceMode(this)
        currentTheme = AppPrefs.getTheme(this)
        AppCompatDelegate.setDefaultNightMode(
            if (isLightMode()) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        )
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        askNotificationPermission()
        adBlockEnabled = AppPrefs.isAdBlockEnabled(this)
        incognitoEnabled = AppPrefs.isIncognitoEnabled(this)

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
        shellColumn = FrameLayout(this).apply {
            layoutParams = fullLp()
        }
        headerFrame = createHeader()
        headerDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#14FFFFFF"))
        }
        navDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#18FFFFFF"))
        }
        bottomBar = createBottomBar()

        browseWebContext = ContextThemeWrapper(this, webThemeRes())
        playerWebContext = ContextThemeWrapper(this, webThemeRes())
        browseWebView = WebView(browseWebContext).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            configureWebSettings(settings)
            addJavascriptInterface(Bridge(isPlayer = false), "MochiBridge")
            webViewClient = buildBrowseWebClient()
            webChromeClient = buildChromeClient(isPlayer = false)
            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                if (headerOverlay.visibility != View.VISIBLE || searchHeader.visibility == View.VISIBLE || isShortsPage()) {
                    return@setOnScrollChangeListener
                }
                val hideMax = headerOverlay.height.toFloat().coerceAtLeast((sysTopPx + dp(59)).toFloat())
                if (scrollY <= dp(6)) {
                    headerScrollOffset = 0f
                } else {
                    val dy = (scrollY - oldScrollY).toFloat()
                    headerScrollOffset = (headerScrollOffset + dy).coerceIn(0f, hideMax)
                }
                headerOverlay.translationY = -headerScrollOffset
                statusScrim.alpha = (headerScrollOffset / hideMax.coerceAtLeast(1f)).coerceIn(0f, 1f)
                onBrowseScrolled(scrollY, scrollY - oldScrollY)
            }
        }

        playerWebView = BackgroundWebView(playerWebContext).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            visibility = View.GONE
            layoutParams = fullLp()
            configureWebSettings(settings)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
            }
            addJavascriptInterface(Bridge(isPlayer = true), "MochiBridge")
            webViewClient = buildPlayerWebClient()
            webChromeClient = buildChromeClient(isPlayer = true)
            setOnTouchListener { v, ev -> handlePlayerTouch(v, ev) }
        }

        loadingLogoWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(80), dp(80))
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(ImageView(this@MainActivity).apply {
                setImageResource(brandLogoDrawable())
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = fullLp()
            })
        }
        loadingSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(accentCol())
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply { topMargin = dp(18) }
        }
        loadingCaption = TextView(this).apply {
            text = "Đang tải video..."
            setTextColor(secondaryTextCol())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val loadingStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            addView(loadingLogoWrap)
            addView(loadingSpinner)
            addView(loadingCaption)
        }
        playerLoadingOverlay = FrameLayout(this).apply {
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            elevation = dp(10).toFloat()
            layoutParams = fullLp()
            addView(loadingStack)
        }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(browseWebView, true)
        cm.setAcceptThirdPartyCookies(playerWebView, true)
        syncYoutubeThemeCookie(isLightMode())

        pullRefresh = SmartSwipeRefreshLayout(this).apply {
            layoutParams = fullLp()
            setColorSchemeColors(accentCol())
            setProgressBackgroundColorSchemeColor(themeCardBg())
            setOnRefreshListener { refreshBrowsePage() }
            setOnChildScrollUpCallback { _, _ ->
                browseWebView.scrollY > 0 || isShortsPage() || playerState == PlayerState.EXPANDED || fullScreenView != null
            }
            addView(browseWebView)
        }

        incognitoBanner = TextView(this).apply {
            text = "🕵️ Chế độ Ẩn danh đang bật • Không lưu lịch sử (chạm để tắt)"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setBackgroundColor(Color.parseColor("#2A2438"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26))
            visibility = if (incognitoEnabled) View.VISIBLE else View.GONE
            setOnClickListener {
                setIncognitoMode(false)
            }
        }

        headerOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(4).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
            addView(headerFrame)
            addView(incognitoBanner)
            addView(headerDivider)
        }

        statusScrim = View(this).apply {
            isClickable = false
            isFocusable = false
            alpha = 0f
            elevation = dp(5).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(36),
                Gravity.TOP
            )
        }

        browseContainer = FrameLayout(this).apply {
            layoutParams = fullLp().apply { bottomMargin = navChromeHeight() }
            addView(pullRefresh)
            addView(headerOverlay)
            addView(statusScrim)
        }

        miniBar = createMiniBar()

        shellColumn.addView(browseContainer)
        bottomChrome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            addView(navDivider)
            addView(bottomBar)
        }
        shellColumn.addView(bottomChrome)

        rootFrame.addView(shellColumn)
        rootFrame.addView(miniBar)
        rootFrame.addView(playerWebView)
        rootFrame.addView(playerLoadingOverlay)

        speed2xBadge = TextView(this).apply {
            text = "⏩ Tua nhanh 2.0x"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
            elevation = dp(12).toFloat()
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DD14141C"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(14) }
        }
        rootFrame.addView(speed2xBadge)
        setContentView(rootFrame)

        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { v, insets ->
            if (fullScreenView != null || isInPip()) {
                v.setPadding(0, 0, 0, 0)
            } else {
                val sys = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()
                )
                val isPortrait = resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                val padLeft = if (isPortrait) 0 else sys.left
                val padRight = if (isPortrait) 0 else sys.right
                sysTopPx = sys.top
                v.setPadding(padLeft, 0, padRight, sys.bottom)
                headerOverlay.setPadding(0, sysTopPx, 0, 0)
                statusScrim.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    sysTopPx + dp(12),
                    Gravity.TOP
                )
                val topH = sysTopPx + dp(59)
                pullRefresh.setProgressViewOffset(false, topH, topH + dp(48))
                playerLoadingOverlay.layoutParams = expandedPlayerLp()
                if (playerState == PlayerState.EXPANDED) {
                    playerWebView.layoutParams = expandedPlayerLp()
                }
                (speed2xBadge.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                    lp.topMargin = sysTopPx + dp(14)
                    speed2xBadge.layoutParams = lp
                }
                syncBrowseTopPaddingJs()
            }
            WindowInsetsCompat.CONSUMED
        }

        refreshThemeColors()
        toggleSystemBars(true)
        refreshShortsTabVisibility()
        selectTab(0)
        setupBackButton()

        if (savedInstanceState == null) {
            browseWebView.loadUrl("https://m.youtube.com/")
            UpdateChecker.checkForUpdate(this, manual = false)
        } else {
            browseWebView.restoreState(savedInstanceState)
        }
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun normalizeYoutubeUrl(raw: String): String? {
        val match = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE).find(raw.trim())?.value ?: return null
        val uri = runCatching { Uri.parse(match) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        if (host == "youtu.be" || host.endsWith(".youtu.be")) {
            val vid = uri.pathSegments.firstOrNull()?.takeIf { it.length >= 6 } ?: return null
            val t = uri.getQueryParameter("t")
            return if (!t.isNullOrBlank()) {
                "https://m.youtube.com/watch?v=$vid&t=${Uri.encode(t)}"
            } else {
                "https://m.youtube.com/watch?v=$vid"
            }
        }
        if (host == "youtube.com" || host.endsWith(".youtube.com")) {
            return uri.buildUpon().scheme("https").authority("m.youtube.com").build().toString()
        }
        return null
    }

    private fun handleIncomingIntent(inIntent: Intent?) {
        val intentObj = inIntent ?: return
        val raw = when (intentObj.action) {
            Intent.ACTION_VIEW -> intentObj.dataString
            Intent.ACTION_SEND -> intentObj.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return
        val target = normalizeYoutubeUrl(raw) ?: return
        if (target.contains("/watch")) {
            rootFrame.post { openVideoInPlayer(target) }
        } else {
            rootFrame.post {
                if (playerState == PlayerState.EXPANDED) minimizePlayer()
                browseWebView.loadUrl(target)
            }
        }
    }

    private fun setVideoPlaybackRate(rate: Float, holding2x: Boolean = false) {
        val r = String.format(Locale.US, "%.2f", rate)
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiHold2x=$holding2x;var v=document.querySelector('video');if(v)v.playbackRate=$r;})();",
            null
        )
    }

    private fun setIncognitoMode(enabled: Boolean) {
        incognitoEnabled = enabled
        AppPrefs.setIncognitoEnabled(this, enabled)
        if (::incognitoBanner.isInitialized) {
            incognitoBanner.visibility = if (enabled) View.VISIBLE else View.GONE
        }
        if (!enabled) {
            browseWebView.clearHistory()
            Toast.makeText(this, "Đã tắt Chế độ Ẩn danh", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "🕵️ Đã bật Ẩn danh • Chặn lưu lịch sử YouTube", Toast.LENGTH_SHORT).show()
        }
        resetHeaderScroll()
        syncBrowseTopPaddingJs()
    }

    private fun loadDislikeForUrl(url: String) {
        val vid = videoIdFromUrl(url) ?: return
        if (!AppPrefs.isShowDislikeEnabled(this)) {
            playerWebView.evaluateJavascript(
                "(function(){window.__mochiDislikeEnabled=false;window.__mochiLikeText='';window.__mochiDislikeText='';" +
                    "document.querySelectorAll('.mochi-vote-count,.mochi-dislike-count').forEach(function(e){e.remove();});" +
                    "document.querySelectorAll('.mochi-watch-action-row,.mochi-actions-bar,.mochi-actions-bar-wrap,.mochi-like-wrap,.mochi-dislike-wrap,.mochi-vote-btn,.mochi-like-half,.mochi-dislike-half,.mochi-other-action,.mochi-other-btn').forEach(function(e){e.classList.remove('mochi-watch-action-row','mochi-actions-bar','mochi-actions-bar-wrap','mochi-like-wrap','mochi-dislike-wrap','mochi-vote-btn','mochi-like-half','mochi-dislike-half','mochi-other-action','mochi-other-btn');});})();",
                null
            )
            return
        }
        if (vid == lastDislikeVideoId) return
        lastDislikeVideoId = vid
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiDislikeEnabled=true;window.__mochiDislikeVid='$vid';window.__mochiLikeText='';window.__mochiDislikeText='';})();",
            null
        )
        ReturnDislikeClient.fetchVotes(vid) { votes ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (videoIdFromUrl(currentWatchUrl) == vid || lastDislikeVideoId == vid) {
                    val safeLikes = votes.likes.replace("'", "")
                    val safeDislikes = votes.dislikes.replace("'", "")
                    playerWebView.evaluateJavascript(
                        "(function(){window.__mochiDislikeEnabled=true;window.__mochiDislikeVid='$vid';window.__mochiLikeText='$safeLikes';window.__mochiDislikeText='$safeDislikes';if(window.__mochiRenderDislike)window.__mochiRenderDislike();})();",
                        null
                    )
                }
            }
        }
    }

    private fun setBackgroundAudioSaver(active: Boolean) {
        if (!hasActiveVideo()) {
            audioSaverApplied = false
            return
        }
        if (active) {
            if (!AppPrefs.isAudioSaverBgEnabled(this) || audioSaverApplied) return
            audioSaverApplied = true
            playerWebView.evaluateJavascript(
                "(function(){window.__mochiAudioSaver=true;var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');if(!mp)return;try{if(typeof mp.setPlaybackQualityRange==='function')mp.setPlaybackQualityRange('tiny','small');if(typeof mp.setPlaybackQuality==='function')mp.setPlaybackQuality('tiny');}catch(e){}setTimeout(function(){if(!window.__mochiManualPause){var v=document.querySelector('video');if(v&&v.paused&&!v.ended)v.play().catch(function(){});}},350);})();",
                null
            )
        } else {
            if (!audioSaverApplied) return
            audioSaverApplied = false
            val preferHd = AppPrefs.isPreferHdEnabled(this)
            playerWebView.evaluateJavascript(
                "(function(){window.__mochiAudioSaver=false;window.__mochiHdDoneFor='';var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');if(!mp)return;try{if($preferHd&&window.__mochiApplyHd){window.__mochiApplyHd();}else{if(typeof mp.setPlaybackQualityRange==='function')mp.setPlaybackQualityRange('auto','auto');if(typeof mp.setPlaybackQuality==='function')mp.setPlaybackQuality('auto');}}catch(e){}})();",
                null
            )
        }
    }

    private fun enterFullscreenFromSwipe() {
        if (fullScreenView != null || playerState != PlayerState.EXPANDED) return
        playerWebView.evaluateJavascript(
            "(function(){" +
                "var btn=document.querySelector('button.fullscreen-icon,button.ytp-fullscreen-button,button[aria-label*=\"Toàn màn hình\" i],button[aria-label*=\"Full screen\" i],button[aria-label*=\"Fullscreen\" i]');" +
                "if(btn){try{btn.click();return;}catch(e){}}" +
                "var v=document.querySelector('#movie_player video')||document.querySelector('video');" +
                "var p=document.getElementById('movie_player')||v;" +
                "if(p){try{if(p.requestFullscreen)p.requestFullscreen();else if(p.webkitRequestFullscreen)p.webkitRequestFullscreen();else if(v&&v.webkitEnterFullscreen)v.webkitEnterFullscreen();}catch(e){}}" +
                "})();",
            null
        )
    }

    private fun loadSponsorBlockForUrl(url: String) {
        val vid = videoIdFromUrl(url) ?: return
        if (!AppPrefs.isSponsorBlockEnabled(this)) {
            playerWebView.evaluateJavascript("window.__mochiSbEnabled=false;window.__mochiSbSegments=[];", null)
            return
        }
        if (vid == lastSponsorVideoId) return
        lastSponsorVideoId = vid
        playerWebView.evaluateJavascript("window.__mochiSbEnabled=true;window.__mochiSbSegments=[];window.__mochiSbVid='$vid';", null)
        SponsorBlockClient.fetchSegmentsJson(vid) { segJson ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (videoIdFromUrl(currentWatchUrl) == vid || lastSponsorVideoId == vid) {
                    playerWebView.evaluateJavascript(
                        "(function(){window.__mochiSbEnabled=true;window.__mochiSbVid='$vid';window.__mochiSbSegments=$segJson;window.__mochiSbLastSkip=0;})();",
                        null
                    )
                }
            }
        }
    }

    private fun setSleepTimerMinutes(minutes: Int) {
        rootFrame.removeCallbacks(sleepTimerTask)
        sleepEndOfVideo = false
        if (minutes <= 0) {
            sleepTimerEndMs = 0L
            return
        }
        val delayMs = minutes * 60_000L
        sleepTimerEndMs = System.currentTimeMillis() + delayMs
        rootFrame.postDelayed(sleepTimerTask, delayMs)
        Toast.makeText(this, "🌙 Hẹn giờ tắt sau $minutes phút", Toast.LENGTH_SHORT).show()
    }

    private fun setSleepAtEndOfVideo() {
        rootFrame.removeCallbacks(sleepTimerTask)
        sleepTimerEndMs = 0L
        sleepEndOfVideo = true
        playerWebView.evaluateJavascript("window.__mochiSleepEnd=true;", null)
        Toast.makeText(this, "🌙 Sẽ tạm dừng khi hết video này", Toast.LENGTH_SHORT).show()
    }

    private fun cancelSleepTimer() {
        rootFrame.removeCallbacks(sleepTimerTask)
        sleepTimerEndMs = 0L
        sleepEndOfVideo = false
        if (::playerWebView.isInitialized) {
            playerWebView.evaluateJavascript("window.__mochiSleepEnd=false;", null)
        }
    }

    private fun triggerSleepTimer() {
        cancelSleepTimer()
        if (hasActiveVideo()) {
            pauseCurrentVideo()
            Toast.makeText(this, "🌙 Hẹn giờ tắt: Đã tạm dừng phát", Toast.LENGTH_LONG).show()
        }
    }

    private fun sleepTimerSummary(): String {
        if (sleepEndOfVideo) return "Hết video này"
        if (sleepTimerEndMs <= 0L) return "Đang tắt"
        val remainMin = ((sleepTimerEndMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L) + 1L
        return "Còn ~$remainMin phút"
    }

    private fun pauseBrowseWebView() {
        browseWebView.evaluateJavascript(
            "(function(){window.__mochiViewHidden=true;window.__mochiPlayerActive=true;document.querySelectorAll('video').forEach(function(v){v.pause();});})();",
            null
        )
        browseWebView.onPause()
        browseWebView.visibility = View.INVISIBLE
    }

    private fun resumeBrowseWebView() {
        shellColumn.visibility = View.VISIBLE
        browseWebView.visibility = View.VISIBLE
        browseWebView.onResume()
        if (pendingBrowseGoBack) {
            pendingBrowseGoBack = false
            if (browseWebView.canGoBack()) browseWebView.goBack() else browseWebView.loadUrl(lastBrowseUrl)
        }
        val active = hasActiveVideo()
        browseWebView.evaluateJavascript(
            "(function(){window.__mochiViewHidden=false;window.__mochiPlayerActive=$active;if($active&&location.pathname.indexOf('/shorts')===-1){document.querySelectorAll('video').forEach(function(v){v.pause();});}})();",
            null
        )
    }

    private fun resetPlayerViewportLayout() {
        playerWebView.scrollTo(0, 0)
        playerWebView.evaluateJavascript(
            "(function(){" +
                "var d=document.documentElement;" +
                "d.style.removeProperty('--mochi-zoom');" +
                "d.style.removeProperty('--mochi-pan-x');" +
                "d.style.removeProperty('--mochi-pan-y');" +
                "d.style.removeProperty('--mochi-zoom-tr');" +
                "var st=document.getElementById('mochi-zoom-css');" +
                "if(st)st.remove();" +
                "d.scrollLeft=0;if(document.body)document.body.scrollLeft=0;" +
                "window.scrollTo(0,window.scrollY||0);" +
                "window.dispatchEvent(new Event('resize'));" +
                "})();",
            null
        )
    }

    /** [syncPlayer] phát lại sự kiện play/pause cho player của YouTube; chỉ cần khi quay về từ nền hoặc PiP. */
    private fun restoreUiForCurrentState(syncPlayer: Boolean = true) {
        if (isInPip() || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val inBg = !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        playerWebView.evaluateJavascript("window.__mochiInBg=$inBg;window.__mochiInPip=false;", null)
        if (fullScreenView != null) {
            shellColumn.visibility = View.GONE
            miniBar.visibility = View.GONE
            toggleSystemBars(false)
            return
        }
        toggleSystemBars(true)
        shellColumn.visibility = View.VISIBLE
        when (playerState) {
            PlayerState.HIDDEN -> {
                hidePlayerLoadingMaskImmediate()
                miniBar.visibility = View.GONE
                playerWebView.visibility = View.GONE
                setVideoOnlyCss(active = false)
                resumeBrowseWebView()
            }
            PlayerState.MINI -> {
                hidePlayerLoadingMaskImmediate()
                resumeBrowseWebView()
                playerWebView.translationY = 0f
                miniBar.visibility = View.VISIBLE
                updateMiniBarUi()
                updateMiniPositions()
                playerWebView.elevation = dp(11).toFloat()
                playerWebView.outlineProvider = miniOutline
                playerWebView.clipToOutline = true
                playerWebView.visibility = View.VISIBLE
                playerWebView.bringToFront()
                setVideoOnlyCss(active = true, inMini = true, force = true)
            }
            PlayerState.EXPANDED -> {
                if (!waitingPlayerReveal) hidePlayerLoadingMaskImmediate()
                liveChatPanel?.visibility = View.VISIBLE
                miniBar.visibility = View.GONE
                playerWebView.translationY = 0f
                playerWebView.elevation = 0f
                playerWebView.clipToOutline = false
                playerWebView.outlineProvider = ViewOutlineProvider.BACKGROUND
                playerWebView.layoutParams = expandedPlayerLp()
                playerLoadingOverlay.layoutParams = expandedPlayerLp()
                playerWebView.visibility = View.VISIBLE
                setVideoOnlyCss(active = false, force = true)
                pauseBrowseWebView()
                if (syncPlayer) syncPlayerUiAfterPip()
            }
        }
        syncBrowseChrome(browseWebView.url ?: activeBrowseUrl)
    }

    private fun showPlayerLoadingMask(videoId: String) {
        pendingVideoId = videoId
        waitingPlayerReveal = true
        playerLoadingOverlay.removeCallbacks(revealProbeTask)
        playerLoadingOverlay.animate().cancel()
        playerLoadingOverlay.alpha = 1f
        playerLoadingOverlay.visibility = View.VISIBLE
        setLoadingMaskTop(0)
        playerLoadingOverlay.bringToFront()
        maskShownAt = SystemClock.uptimeMillis()
        playerLoadingOverlay.postDelayed(revealProbeTask, REVEAL_PROBE_MS)
    }

    private fun setLoadingMaskTop(px: Int) {
        val lp = playerLoadingOverlay.layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.topMargin == px) return
        lp.topMargin = px
        playerLoadingOverlay.layoutParams = lp
    }

    /** Trả về "video|tiêu đề|đáy player (css px)" và ẩn thanh đầu trang của YouTube nếu nó đang che player. */
    private fun playerProbeJs(videoId: String): String =
        "(function(){try{" +
            "var vid='$videoId';if(vid&&location.href.indexOf(vid)===-1)return '0|0|0';" +
            "var pc=document.getElementById('player-container-id')||document.querySelector('.player-container');" +
            "var v=document.querySelector('video');" +
            "if(pc){var st=document.elementsFromPoint(window.innerWidth/2,6);" +
            "for(var i=0;i<st.length;i++){var e=st[i];if(pc.contains(e)||e.contains(pc))break;" +
            "var r=e.getBoundingClientRect();if(r.top<=1&&r.height<=64&&r.width>=window.innerWidth*0.9)e.style.setProperty('display','none','important');}}" +
            "var m=document.querySelector('ytm-slim-video-metadata-section-renderer,ytm-watch-metadata,ytm-slim-video-information-renderer');" +
            "var mOk=!!m&&m.offsetHeight>=40&&(m.textContent||'').trim().length>3;" +
            "var prev=window.__mochiPrevSrc||'';var src=v?(v.currentSrc||v.src||''):'';" +
            "var vOk=!!v&&v.readyState>=2&&(!prev||src!==prev||!!window.__mochiNavFinished);" +
            "return (vOk?1:0)+'|'+(mOk?1:0)+'|'+(pc?Math.round(pc.getBoundingClientRect().bottom):0);" +
            "}catch(e){return '0|0|0';}})();"

    /**
     * Chỉ mở trang xem khi nội dung đã sẵn sàng. Mạng chậm mà video chạy trước tiêu đề thì để lộ phần video,
     * phần dưới vẫn giữ màn hình chờ thay vì hiện khoảng trắng.
     */
    private fun probePlayerPage() {
        playerLoadingOverlay.removeCallbacks(revealProbeTask)
        if (!waitingPlayerReveal || isFinishing || isDestroyed) return
        val startedAt = maskShownAt
        val elapsed = SystemClock.uptimeMillis() - startedAt
        if (elapsed >= REVEAL_TIMEOUT_MS) {
            revealPlayerNow()
            return
        }
        playerLoadingOverlay.postDelayed(revealProbeTask, REVEAL_PROBE_MS)
        val safeId = pendingVideoId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        playerWebView.evaluateJavascript(playerProbeJs(safeId)) { raw ->
            if (isFinishing || isDestroyed || !waitingPlayerReveal || startedAt != maskShownAt) return@evaluateJavascript
            val parts = raw?.trim('"')?.split('|').orEmpty()
            if (parts.size != 3) return@evaluateJavascript
            val videoReady = parts[0] == "1"
            val detailsReady = parts[1] == "1"
            val bottomPx = dp(parts[2].toIntOrNull() ?: 0)
            when {
                videoReady && detailsReady -> revealPlayerNow()
                // Video bị chặn hoặc tải quá lâu: vẫn cho xem trang để người dùng thấy thông báo của YouTube
                detailsReady && elapsed >= REVEAL_NO_VIDEO_MS -> revealPlayerNow()
                videoReady && playerState == PlayerState.EXPANDED && fullScreenView == null && !isInPip() &&
                    bottomPx in dp(80)..(rootFrame.height * 6 / 10) -> setLoadingMaskTop(sysTopPx + bottomPx)
            }
        }
    }

    private fun revealPlayerNow() {
        if (!waitingPlayerReveal && playerLoadingOverlay.visibility != View.VISIBLE) return
        waitingPlayerReveal = false
        playerLoadingOverlay.removeCallbacks(revealProbeTask)
        if (playerLoadingOverlay.visibility == View.VISIBLE) {
            playerLoadingOverlay.animate()
                .alpha(0f)
                .setDuration(90)
                .withEndAction {
                    playerLoadingOverlay.visibility = View.GONE
                    playerLoadingOverlay.alpha = 1f
                }
                .start()
        }
    }

    private fun hidePlayerLoadingMaskImmediate() {
        waitingPlayerReveal = false
        playerLoadingOverlay.removeCallbacks(revealProbeTask)
        playerLoadingOverlay.animate().cancel()
        playerLoadingOverlay.visibility = View.GONE
        playerLoadingOverlay.alpha = 1f
    }

    private fun createMiniBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            elevation = dp(8).toFloat()
            background = GradientDrawable().apply {
                setColor(themeCardBg())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#29FFFFFF"))
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(68),
                Gravity.BOTTOM
            ).apply {
                leftMargin = dp(10)
                rightMargin = dp(10)
                bottomMargin = dp(72)
            }
        }

        val videoSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(114), ViewGroup.LayoutParams.MATCH_PARENT)
        }

        miniTitle = TextView(this).apply {
            text = currentTitle
            setTextColor(primaryTextCol())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        miniStatusDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentCol())
            }
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(6) }
        }

        miniStatus = TextView(this).apply {
            text = "Đang phát"
            setTextColor(secondaryTextCol())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
        }

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
            addView(miniStatusDot)
            addView(miniStatus)
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnTouchListener { _, ev -> handleMiniSwipeTouch(ev) }
            addView(miniTitle)
            addView(statusRow)
        }

        miniPlayPauseBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_media_pause)
            contentDescription = "Phát/Tạm dừng"
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setColorFilter(onAccentCol())
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentCol())
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener {
                if (isMediaPlaying) pauseCurrentVideo() else playCurrentVideo()
            }
        }

        miniCloseBtn = iconBtn(R.drawable.ic_close, "Đóng video") {
            closePlayer()
        }.apply {
            setColorFilter(secondaryTextCol())
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
        }

        bar.addView(videoSpacer)
        bar.addView(textCol)
        bar.addView(miniPlayPauseBtn)
        bar.addView(miniCloseBtn)
        return bar
    }

    private fun updateMiniBarUi() {
        miniTitle.text = currentTitle
        miniTitle.setTextColor(primaryTextCol())
        miniStatus.text = if (isMediaPlaying) "Đang phát" else "Đã tạm dừng"
        miniStatus.setTextColor(secondaryTextCol())
        miniPlayPauseBtn.setImageResource(
            if (isMediaPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
        (miniStatusDot.background as? GradientDrawable)?.setColor(
            if (isMediaPlaying) accentCol() else Color.parseColor("#8A8A98")
        )
    }

    private fun updateMiniPositions() {
        if (playerState != PlayerState.MINI || isInPip()) return
        val bottomGap = if (bottomBar.visibility == View.VISIBLE) dp(72) else dp(14)
        miniBar.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(68),
            Gravity.BOTTOM
        ).apply {
            leftMargin = dp(10)
            rightMargin = dp(10)
            bottomMargin = bottomGap
        }
        playerWebView.layoutParams = FrameLayout.LayoutParams(
            dp(104),
            dp(56),
            Gravity.BOTTOM or Gravity.START
        ).apply {
            leftMargin = dp(16)
            bottomMargin = bottomGap + dp(6)
        }
    }

    /** Trang chat chỉ hoạt động với trình duyệt desktop; giữ đúng phiên bản Chrome của WebView. */
    private fun desktopUserAgent(): String {
        val chrome = Regex("Chrome/[\\d.]+").find(playerWebView.settings.userAgentString)?.value ?: "Chrome/130.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chrome Safari/537.36"
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showLiveChat(videoId: String, playerBottomCss: Int) {
        if (playerState != PlayerState.EXPANDED || fullScreenView != null || isInPip()) return
        if (liveChatPanel != null && liveChatVideoId == videoId) return
        closeLiveChat()
        liveChatVideoId = videoId

        val maxTop = (rootFrame.height * 0.6f).toInt().coerceAtLeast(0)
        val top = (sysTopPx + dp(playerBottomCss.coerceAtLeast(0))).coerceAtMost(maxTop)

        val title = TextView(this).apply {
            text = "🔴 Trò chuyện trực tiếp"
            setTextColor(primaryTextCol())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(primaryTextCol())
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Đóng trò chuyện"
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { closeLiveChat() }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(6), 0)
            setBackgroundColor(themeCardBg())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46))
            addView(title)
            addView(closeBtn)
        }
        val web = WebView(ContextThemeWrapper(this, webThemeRes())).apply {
            setBackgroundColor(themeBg())
            configureWebSettings(settings)
            settings.useWideViewPort = false
            settings.loadWithOverviewMode = false
            settings.userAgentString = desktopUserAgent()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            webViewClient = buildLiveChatWebClient()
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            elevation = dp(8).toFloat()
            setBackgroundColor(themeBg())
            layoutParams = fullLp().apply { topMargin = top }
            addView(header)
            addView(web)
        }
        liveChatPanel = panel
        liveChatWebView = web
        rootFrame.addView(panel)
        val dark = if (isLightMode()) 0 else 1
        web.loadUrl("https://www.youtube.com/live_chat?is_popout=1&v=$videoId&dark_theme=$dark")
    }

    private fun closeLiveChat() {
        val panel = liveChatPanel ?: return
        val web = liveChatWebView
        liveChatPanel = null
        liveChatWebView = null
        liveChatVideoId = ""
        rootFrame.removeView(panel)
        panel.removeAllViews()
        web?.destroy()
    }

    private fun buildLiveChatWebClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean {
            val uri = req?.url ?: return false
            if (!req.isForMainFrame) return false
            val host = uri.host.orEmpty()
            if (host.endsWith("youtube.com") && uri.path.orEmpty().startsWith("/live_chat")) return false
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme != "http" && scheme != "https") return true
            if (!req.hasGesture()) return true
            val target = uri.toString()
            when {
                host == "accounts.google.com" || isBrowseRoute(target) ->
                    openBrowseUrlFromPlayer(normalizeYoutubeUrl(target) ?: target)
                isWatchLikeUrl(target) && host.endsWith("youtube.com") ->
                    openVideoInPlayer(normalizeYoutubeUrl(target) ?: target)
                else -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            }
            return true
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            runOnUiThread { if (view === liveChatWebView) closeLiveChat() }
            return true
        }
    }

    private fun openVideoInPlayer(url: String) {
        hideSearchBar()
        closeLiveChat()
        val newId = videoIdFromUrl(url)
        val curId = videoIdFromUrl(currentWatchUrl)
        if (playerState == PlayerState.MINI && !newId.isNullOrEmpty() && newId == curId) {
            expandPlayer()
            return
        }
        currentWatchUrl = url
        lastPlayerInjectedUrl = ""
        isMediaPlaying = true
        expandPlayer(reloadUrl = url)
    }

    private fun cancelNavFallback() {
        navFallbackTask?.let { playerWebView.removeCallbacks(it) }
        navFallbackTask = null
        pendingNavUrl = ""
    }

    private fun schedulePlayerPrewarm() {
        if (prewarmScheduled || playerWarmed || playerState != PlayerState.HIDDEN) return
        prewarmScheduled = true
        rootFrame.postDelayed({
            if (!isFinishing && !isDestroyed && !playerWarmed && playerState == PlayerState.HIDDEN) {
                clearPrewarmHistory = true
                playerWebView.loadUrl(PREWARM_URL)
            }
        }, 1200)
    }

    private fun navigatePlayerTo(url: String) {
        cancelNavFallback()
        videoOnlyMode = 0
        val newVid = videoIdFromUrl(url) ?: ""
        showPlayerLoadingMask(newVid)

        val currentUrl = playerWebView.url ?: ""
        val canTrySpa = playerWarmed &&
            isWatchLikeUrl(currentUrl) &&
            isWatchLikeUrl(url)

        if (!canTrySpa) {
            playerWebView.loadUrl(url)
            return
        }

        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val relPath = buildString {
            append(parsed?.encodedPath?.ifEmpty { "/watch" } ?: "/watch")
            val q = parsed?.encodedQuery
            if (!q.isNullOrEmpty()) {
                append('?')
                append(q)
            }
        }
        val safeRel = relPath.replace("\\", "\\\\").replace("'", "\\'")
        val safeVid = newVid.replace("\\", "\\\\").replace("'", "\\'")

        pendingNavUrl = url
        val spaJs = "(function(){" +
            "try{" +
            "var ps=document.getElementById('mochi-pip-css');if(ps)ps.remove();" +
            "window.__mochiInPip=false;window.__mochiInMini=false;window.__mochiInBg=false;" +
            "window.__mochiViewHidden=false;window.__mochiManualPause=false;" +
            "window.__mochiReadySentFor='';window.__mochiNavFinished=false;window.__mochiUserScrolled=false;window.scrollTo(0,0);" +
            "window.__mochiPendingVid='$safeVid';window.__mochiUnmuteUntil=Date.now()+4500;" +
            "var app=document.querySelector('ytm-app');" +
            "if(!app||location.hostname.indexOf('youtube.com')===-1)return 'FALLBACK';" +
            "var v=document.querySelector('video');" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "var target='$safeRel';" +
            "if(location.pathname+location.search===target){" +
            "if(mp&&typeof mp.unMute==='function'){try{mp.unMute();}catch(e){}}" +
            "if(mp&&typeof mp.playVideo==='function'){try{mp.playVideo();}catch(e){}}" +
            "if(v){v.muted=false;if(v.volume===0)v.volume=1;v.play().catch(function(){});}" +
            "return 'SAME';}" +
            "window.__mochiPrevSrc=v?(v.currentSrc||v.src||''):'';" +
            "if(v){if(window.__mochiOrigPause)window.__mochiOrigPause.call(v);else v.pause();}" +
            "if(mp&&typeof mp.stopVideo==='function'){try{mp.stopVideo();}catch(e){}}" +
            "var a=document.createElement('a');" +
            "a.href=target;" +
            "a.style.cssText='position:fixed;left:-9999px;top:-9999px;width:1px;height:1px;opacity:0;pointer-events:auto;';" +
            "app.appendChild(a);" +
            "a.click();" +
            "setTimeout(function(){if(a.parentNode)a.parentNode.removeChild(a);},120);" +
            "return 'SPA';" +
            "}catch(e){return 'FALLBACK';}})();"

        playerWebView.evaluateJavascript(spaJs) { raw ->
            if (isFinishing || isDestroyed || pendingNavUrl != url) return@evaluateJavascript
            when (raw?.replace("\"", "")?.trim()) {
                "SAME" -> {
                    cancelNavFallback()
                    revealPlayerNow()
                    syncPlayerUiAfterPip()
                }
                "SPA" -> {
                    val task = Runnable {
                        if (!isFinishing && !isDestroyed && pendingNavUrl == url) {
                            cancelNavFallback()
                            playerWarmed = false
                            playerWebView.loadUrl(url)
                        }
                    }
                    navFallbackTask = task
                    playerWebView.postDelayed(task, 280)
                }
                else -> {
                    cancelNavFallback()
                    playerWarmed = false
                    playerWebView.loadUrl(url)
                }
            }
        }
    }

    private fun expandPlayer(reloadUrl: String? = null) {
        playerState = PlayerState.EXPANDED
        playerWebView.onResume()
        playerWebView.resumeTimers()
        shellColumn.visibility = View.VISIBLE
        miniBar.visibility = View.GONE
        playerWebView.translationY = 0f
        playerWebView.elevation = 0f
        playerWebView.clipToOutline = false
        playerWebView.outlineProvider = ViewOutlineProvider.BACKGROUND
        playerWebView.layoutParams = expandedPlayerLp()
        playerLoadingOverlay.layoutParams = expandedPlayerLp()
        playerWebView.visibility = View.VISIBLE
        pauseBrowseWebView()
        val effectiveReload = reloadUrl ?: run {
            val curUrl = playerWebView.url.orEmpty()
            if (curUrl.isNotEmpty() && !isWatchLikeUrl(curUrl) && isWatchLikeUrl(currentWatchUrl)) {
                currentWatchUrl
            } else {
                null
            }
        }
        if (effectiveReload != null) {
            navigatePlayerTo(effectiveReload)
        } else {
            setVideoOnlyCss(active = false, force = true)
            hidePlayerLoadingMaskImmediate()
            syncPlayerUiAfterPip()
            playerWebView.postDelayed({ if (!isFinishing && !isDestroyed) syncPlayerUiAfterPip() }, 220)
        }
    }

    private fun minimizePlayer() {
        if (playerState != PlayerState.EXPANDED) return
        closeLiveChat()
        hidePlayerLoadingMaskImmediate()
        playerState = PlayerState.MINI
        resumeBrowseWebView()
        syncBrowseChrome(browseWebView.url ?: activeBrowseUrl)
        playerWebView.translationY = 0f
        miniBar.visibility = View.VISIBLE
        updateMiniBarUi()
        updateMiniPositions()
        playerWebView.elevation = dp(11).toFloat()
        playerWebView.outlineProvider = miniOutline
        playerWebView.clipToOutline = true
        playerWebView.visibility = View.VISIBLE
        playerWebView.bringToFront()
        setVideoOnlyCss(active = true, inMini = true, force = true)
        playerWebView.postDelayed({
            if (!isFinishing && !isDestroyed && playerState == PlayerState.MINI) keepPlayingOnceIfNeeded()
        }, 300)
    }

    private fun closePlayer() {
        closeLiveChat()
        cancelNavFallback()
        hidePlayerLoadingMaskImmediate()
        playerState = PlayerState.HIDDEN
        videoOnlyMode = 0
        isMediaPlaying = false
        currentWatchUrl = ""
        lastPlayerInjectedUrl = ""
        miniBar.visibility = View.GONE
        miniBar.translationX = 0f
        miniBar.alpha = 1f
        playerWebView.visibility = View.GONE
        playerWebView.translationX = 0f
        playerWebView.translationY = 0f
        playerWebView.alpha = 1f
        lastSponsorVideoId = ""
        lastDislikeVideoId = ""
        lastBgVideoId = ""
        audioSaverApplied = false
        playerWebView.elevation = 0f
        playerWebView.clipToOutline = false
        playerWebView.outlineProvider = ViewOutlineProvider.BACKGROUND
        playerWebView.layoutParams = fullLp()
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiManualPause=true;window.__mochiInMini=false;window.__mochiInPip=false;window.__mochiViewHidden=true;" +
                "var ps=document.getElementById('mochi-pip-css');if(ps)ps.remove();" +
                "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
                "if(mp&&typeof mp.stopVideo==='function'){try{mp.stopVideo();}catch(e){}}" +
                "var v=document.querySelector('video');if(v){if(window.__mochiOrigPause)window.__mochiOrigPause.call(v);else v.pause();}})();",
            null
        )
        playerWebView.onPause()
        resumeBrowseWebView()
        syncBrowseChrome(browseWebView.url ?: activeBrowseUrl)
        stopBgService()
    }

    private fun interceptBrowseWatch(url: String) {
        val now = System.currentTimeMillis()
        if (url == lastInterceptUrl && now - lastInterceptTime < 1200L) return
        lastInterceptUrl = url
        lastInterceptTime = now
        pendingBrowseGoBack = true
        openVideoInPlayer(url)
    }

    private fun playCurrentVideo() {
        if (!hasActiveVideo()) return
        isMediaPlaying = true
        val inBg = !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        playerWebView.resumeTimers()
        playerWebView.onResume()
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiInBg=$inBg;window.__mochiManualPause=false;var v=document.querySelector('video');if(v)v.play().catch(function(){});})();",
            null
        )
        updateMiniBarUi()
        refreshPipAndNotification()
    }

    private fun pauseCurrentVideo() {
        if (!hasActiveVideo()) return
        isMediaPlaying = false
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiManualPause=true;var v=document.querySelector('video');if(v){if(window.__mochiOrigPause)window.__mochiOrigPause.call(v);else v.pause();}})();",
            null
        )
        updateMiniBarUi()
        refreshPipAndNotification()
    }

    private fun skipToNextVideo() {
        if (!hasActiveVideo()) return
        isMediaPlaying = true
        val js = "(function(){window.__mochiManualPause=false;" +
            "var s=['button.ytp-next-button','a.ytp-next-button','button[aria-label*=\"Next video\"]','button[aria-label*=\"Video tiếp theo\"]','button[aria-label*=\"Tiếp theo\"]','button[aria-label*=\"Next\"]','.icon-button[aria-label*=\"Next\"]','.icon-button[aria-label*=\"Tiếp\"]'];" +
            "for(var i=0;i<s.length;i++){var b=document.querySelector(s[i]);if(b&&!b.disabled&&b.getAttribute('aria-disabled')!=='true'){b.click();return;}}" +
            "var l=document.querySelectorAll('ytm-compact-video-renderer a[href*=\"/watch\"],ytm-video-with-context-renderer a[href*=\"/watch\"],a[href*=\"/watch?v=\"]');" +
            "for(var j=0;j<l.length;j++){if(l[j].href&&l[j].href!==location.href&&l[j].href.indexOf('v=')!==-1){l[j].click();return;}}})();"
        playerWebView.evaluateJavascript(js, null)
        updateMiniBarUi()
        refreshPipAndNotification()
    }

    private fun skipToPrevVideo() {
        if (!hasActiveVideo()) return
        isMediaPlaying = true
        val js = "(function(){window.__mochiManualPause=false;var v=document.querySelector('video');" +
            "if(v&&v.currentTime>3){v.currentTime=0;v.play().catch(function(){});return;}" +
            "var s=['button.ytp-prev-button','a.ytp-prev-button','button[aria-label*=\"Previous\"]','button[aria-label*=\"Trước\"]'];" +
            "for(var i=0;i<s.length;i++){var b=document.querySelector(s[i]);if(b&&!b.disabled&&b.getAttribute('aria-disabled')!=='true'){b.click();return;}}" +
            "if(history.length>1)history.back();})();"
        playerWebView.evaluateJavascript(js, null)
        updateMiniBarUi()
        refreshPipAndNotification()
    }

    private fun keepPlayingOnceIfNeeded() {
        if (!hasActiveVideo()) return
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

    private fun applyVideoZoom(
        scale: Float,
        panX: Float = 0f,
        panY: Float = 0f,
        smooth: Boolean = false,
        immediateClear: Boolean = false
    ) {
        val js = if (immediateClear) {
            "(function(){" +
                "var d=document.documentElement;" +
                "d.style.removeProperty('--mochi-zoom');" +
                "d.style.removeProperty('--mochi-pan-x');" +
                "d.style.removeProperty('--mochi-pan-y');" +
                "d.style.removeProperty('--mochi-zoom-tr');" +
                "var st=document.getElementById('mochi-zoom-css');" +
                "if(st)st.remove();" +
                "d.scrollLeft=0;if(document.body)document.body.scrollLeft=0;" +
                "})();"
        } else if (scale in 0.995f..1.005f && abs(panX) < 0.1f && abs(panY) < 0.1f) {
            val tr = if (smooth) "transform 0.16s ease-out" else "none"
            "(function(){" +
                "var d=document.documentElement;" +
                "d.style.setProperty('--mochi-zoom-tr','$tr');" +
                "d.style.setProperty('--mochi-pan-x','0vw');" +
                "d.style.setProperty('--mochi-pan-y','0vh');" +
                "d.style.setProperty('--mochi-zoom','1');" +
                "setTimeout(function(){if(d.style.getPropertyValue('--mochi-zoom')==='1'){var st=document.getElementById('mochi-zoom-css');if(st)st.remove();d.style.removeProperty('--mochi-zoom');d.style.removeProperty('--mochi-pan-x');d.style.removeProperty('--mochi-pan-y');d.style.removeProperty('--mochi-zoom-tr');}},190);" +
                "})();"
        } else {
            val s = String.format(Locale.US, "%.3f", scale)
            val px = String.format(Locale.US, "%.2fvw", panX)
            val py = String.format(Locale.US, "%.2fvh", panY)
            val tr = if (smooth) "transform 0.16s ease-out" else "none"
            "(function(){" +
                "var d=document.documentElement;" +
                "var st=document.getElementById('mochi-zoom-css');" +
                "if(!st){st=document.createElement('style');st.id='mochi-zoom-css';(document.head||document.documentElement).appendChild(st);" +
                "st.textContent='html,body{overflow-x:hidden!important;}#movie_player video,video.html5-main-video,video{transform:translate3d(var(--mochi-pan-x,0vw),var(--mochi-pan-y,0vh),0) scale(var(--mochi-zoom,1))!important;transform-origin:50% 50%!important;transition:var(--mochi-zoom-tr,none)!important;}';}" +
                "d.style.setProperty('--mochi-zoom-tr','$tr');" +
                "d.style.setProperty('--mochi-pan-x','$px');" +
                "d.style.setProperty('--mochi-pan-y','$py');" +
                "d.style.setProperty('--mochi-zoom','$s');" +
                "})();"
        }
        playerWebView.evaluateJavascript(js, null)
    }

    @SuppressLint("ClickableViewAccessibility")
    private inner class FullscreenGestureContainer(ctx: Context) : FrameLayout(ctx) {
        private val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
        private val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        private val barWidth = dp(136)

        private var mode = 0
        private var downX = 0f
        private var downY = 0f
        private var startVal = 0f
        private var lastAppliedVol = -1
        private var currentBrightness = -1f

        private var activeSnaps: List<ZoomSnap> = listOf(ZoomSnap(1.0f, "Gốc", 0.08f))
        private var currentZoom = 1.0f
        private var virtualZoom = 1.04f
        private var panX = 0f
        private var panY = 0f
        private var lastSentZoom = 1.0f
        private var lastSentPanX = 0f
        private var lastSentPanY = 0f
        private var lastZoomSendMs = 0L
        private var lastSnapLabel = "Gốc"
        private var prevFocusX = 0f
        private var prevFocusY = 0f
        private var lastPanTouchX = 0f
        private var lastPanTouchY = 0f
        private var isPinching = false
        private val fs2xTask = Runnable {
            if (mode == 0 && !isPinching) {
                mode = 5
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                setVideoPlaybackRate(2.0f, true)
                showHud("⏩ Tua nhanh 2.0x", 1f)
            }
        }
        private val hudLabel = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        private val hudFill = View(ctx).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accentCol(), accentSoftCol())
            ).apply {
                cornerRadius = dp(4).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(0, dp(5))
        }
        private val hudBox = LinearLayout(ctx).apply {
            val track = FrameLayout(ctx).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#38FFFFFF"))
                    cornerRadius = dp(4).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(barWidth, dp(5)).apply { topMargin = dp(7) }
                addView(hudFill)
            }
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            isClickable = false
            isFocusable = false
            elevation = dp(12).toFloat()
            setPadding(dp(18), dp(11), dp(18), dp(11))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DD14141A"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#2BFFFFFF"))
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

        private fun clampPan(scale: Float) {
            if (scale <= 1.01f) {
                panX = 0f
                panY = 0f
                return
            }
            val maxX = ((scale - 1f) * 50f).coerceAtLeast(0f)
            val maxY = ((scale - 1f) * 50f).coerceAtLeast(0f)
            panX = panX.coerceIn(-maxX, maxX)
            panY = panY.coerceIn(-maxY, maxY)
        }

        private fun buildSnaps(): List<ZoomSnap> {
            val dm = resources.displayMetrics
            val w = if (width > 0) width.toFloat() else dm.widthPixels.toFloat()
            val h = if (height > 0) height.toFloat() else dm.heightPixels.toFloat()
            val viewRatio = (w / h.coerceAtLeast(1f)).coerceIn(0.45f, 2.8f)
            val videoRatio = currentVideoAspect.coerceIn(0.45f, 2.8f)

            val list = mutableListOf(ZoomSnap(1.0f, "Gốc", 0.08f))
            val fillScale = max(viewRatio / videoRatio, videoRatio / viewRatio).coerceIn(1.0f, 2.2f)
            val cinemaScale = if (videoRatio in 1.55f..1.95f && viewRatio > 1.2f) {
                (2.39f / videoRatio).coerceIn(1.33f, 1.46f)
            } else {
                0f
            }

            if (fillScale >= 1.06f) {
                if (cinemaScale > 0f && abs(cinemaScale - fillScale) < 0.06f) {
                    list.add(ZoomSnap(max(fillScale, cinemaScale), "Khớp tràn viền & Phim rạp", 0.12f))
                } else {
                    list.add(ZoomSnap(fillScale, "Khớp tràn viền", 0.11f))
                    if (cinemaScale > fillScale + 0.06f) {
                        list.add(ZoomSnap(cinemaScale, "Khớp phim rạp 21:9", 0.11f))
                    }
                }
            } else if (cinemaScale >= 1.15f) {
                list.add(ZoomSnap(cinemaScale, "Khớp phim rạp 21:9", 0.11f))
            }

            return list.sortedBy { it.scale }
        }

        private fun mapVirtualToDisplay(v: Float, snaps: List<ZoomSnap>): Pair<Float, ZoomSnap?> {
            var usedDwell = 0f
            for (snap in snaps) {
                val start = snap.scale + usedDwell
                val end = start + snap.dwell
                if (v < start) return Pair((v - usedDwell).coerceIn(0.6f, 5.0f), null)
                if (v <= end) return Pair(snap.scale, snap)
                usedDwell += snap.dwell
            }
            return Pair((v - usedDwell).coerceIn(0.6f, 5.0f), null)
        }

        private fun mapDisplayToVirtual(d: Float, snaps: List<ZoomSnap>): Float {
            var usedDwell = 0f
            for (snap in snaps) {
                if (abs(d - snap.scale) < 0.005f) return snap.scale + usedDwell + snap.dwell * 0.5f
                if (d < snap.scale) return d + usedDwell
                usedDwell += snap.dwell
            }
            return d + usedDwell
        }

        private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinching = true
                mode = 3
                activeSnaps = buildSnaps()
                virtualZoom = mapDisplayToVirtual(currentZoom, activeSnaps)
                prevFocusX = detector.focusX
                prevFocusY = detector.focusY
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val oldZoom = currentZoom
                val factor = detector.scaleFactor.coerceIn(0.85f, 1.18f)
                val totalDwell = activeSnaps.fold(0f) { acc, s -> acc + s.dwell }
                val maxVirtual = 5.0f + totalDwell
                virtualZoom = (virtualZoom * factor).coerceIn(0.6f, maxVirtual)

                val (shown, snap) = mapVirtualToDisplay(virtualZoom, activeSnaps)
                if (width > 0 && height > 0) {
                    val fx = (detector.focusX / width.toFloat() - 0.5f) * 100f
                    val fy = (detector.focusY / height.toFloat() - 0.5f) * 100f
                    val pfx = (prevFocusX / width.toFloat() - 0.5f) * 100f
                    val pfy = (prevFocusY / height.toFloat() - 0.5f) * 100f
                    val ratio = if (oldZoom > 0.01f) shown / oldZoom else 1f
                    panX = fx - ratio * (pfx - panX)
                    panY = fy - ratio * (pfy - panY)
                    clampPan(shown)
                }
                prevFocusX = detector.focusX
                prevFocusY = detector.focusY
                currentZoom = shown
                val now = SystemClock.uptimeMillis()
                val moved = abs(shown - lastSentZoom) >= 0.006f ||
                    abs(panX - lastSentPanX) >= 0.15f ||
                    abs(panY - lastSentPanY) >= 0.15f

                if (snap != null) {
                    if (snap.label != lastSnapLabel) {
                        lastSnapLabel = snap.label
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        lastZoomSendMs = now
                        lastSentZoom = shown
                        lastSentPanX = panX
                        lastSentPanY = panY
                        applyVideoZoom(shown, panX, panY, smooth = true)
                    } else if (moved && now - lastZoomSendMs >= 16L) {
                        lastZoomSendMs = now
                        lastSentZoom = shown
                        lastSentPanX = panX
                        lastSentPanY = panY
                        applyVideoZoom(shown, panX, panY, smooth = false)
                    }
                    val text = if (snap.scale == 1.0f) {
                        "🔍 1.0x • Gốc"
                    } else {
                        String.format(Locale.US, "✨ %s (%.2fx)", snap.label, shown)
                    }
                    val pct = ((shown - 0.6f) / 4.4f).coerceIn(0f, 1f)
                    showHud(text, pct)
                } else {
                    lastSnapLabel = ""
                    if (moved && now - lastZoomSendMs >= 16L) {
                        lastZoomSendMs = now
                        lastSentZoom = shown
                        lastSentPanX = panX
                        lastSentPanY = panY
                        applyVideoZoom(shown, panX, panY, smooth = false)
                    }
                    val pct = ((shown - 0.6f) / 4.4f).coerceIn(0f, 1f)
                    showHud(String.format(Locale.US, "🔍 %.2fx", shown), pct)
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                val nearest = activeSnaps.minByOrNull { abs(it.scale - currentZoom) }
                if (nearest != null && abs(nearest.scale - currentZoom) <= 0.025f) {
                    if (lastSnapLabel != nearest.label) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    currentZoom = nearest.scale
                    lastSnapLabel = nearest.label
                    val text = if (nearest.scale == 1.0f) {
                        "🔍 1.0x • Gốc"
                    } else {
                        String.format(Locale.US, "✨ %s (%.2fx)", nearest.label, nearest.scale)
                    }
                    showHud(text, ((currentZoom - 0.6f) / 4.4f).coerceIn(0f, 1f))
                }
                clampPan(currentZoom)
                virtualZoom = mapDisplayToVirtual(currentZoom, activeSnaps)
                lastSentZoom = currentZoom
                lastSentPanX = panX
                lastSentPanY = panY
                applyVideoZoom(currentZoom, panX, panY, smooth = true)
                scheduleHideHud()
            }
        }).apply {
            isQuickScaleEnabled = false
        }

        fun attachHudOverlay() {
            if (hudBox.parent == null) addView(hudBox)
            hudBox.bringToFront()
        }

        fun resetZoom() {
            removeCallbacks(hideHudTask)
            removeCallbacks(fs2xTask)
            if (mode == 5) setVideoPlaybackRate(1.0f)
            mode = 0
            currentZoom = 1.0f
            virtualZoom = 1.04f
            panX = 0f
            panY = 0f
            lastSentZoom = 1.0f
            lastSentPanX = 0f
            lastSentPanY = 0f
            lastSnapLabel = "Gốc"
            applyVideoZoom(1.0f, 0f, 0f, immediateClear = true)
        }

        private fun readInitialBrightness(): Float {
            val winB = this@MainActivity.window.attributes.screenBrightness
            if (winB in 0.01f..1.0f) return winB
            val sysFloat = runCatching {
                Settings.System.getFloat(this@MainActivity.contentResolver, "screen_brightness_float")
            }.getOrNull()
            if (sysFloat != null && sysFloat in 0.01f..1.0f) return sysFloat
            val sysInt = runCatching {
                Settings.System.getInt(this@MainActivity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            }.getOrDefault(128)
            return (sysInt / 255f).coerceIn(0.05f, 1.0f)
        }

        private fun showHud(text: String, progress: Float) {
            removeCallbacks(hideHudTask)
            hudBox.animate().cancel()
            hudBox.alpha = 1f
            hudBox.visibility = View.VISIBLE
            hudBox.bringToFront()
            hudLabel.text = text
            val lp = hudFill.layoutParams
            lp.width = (barWidth * progress.coerceIn(0f, 1f)).roundToInt()
            hudFill.layoutParams = lp
        }

        private fun scheduleHideHud() {
            removeCallbacks(hideHudTask)
            postDelayed(hideHudTask, 700)
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(ev)
            return super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mode = 0
                    isPinching = false
                    downX = ev.x
                    downY = ev.y
                    lastPanTouchX = ev.x
                    lastPanTouchY = ev.y
                    lastAppliedVol = -1
                    removeCallbacks(fs2xTask)
                    val safeY = downY > dp(42) && downY < (height - dp(56))
                    if (safeY) {
                        postDelayed(fs2xTask, 420)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    removeCallbacks(fs2xTask)
                    if (ev.pointerCount >= 2) {
                        if (mode == 5) setVideoPlaybackRate(AppPrefs.getDefaultSpeed(this@MainActivity), false)
                        mode = 3
                        isPinching = true
                        return true
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (mode == 5) return true
                    if (ev.pointerCount >= 2 || isPinching) {
                        removeCallbacks(fs2xTask)
                        mode = 3
                        return true
                    }
                    val safeY = downY > dp(42) && downY < (height - dp(52))
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        removeCallbacks(fs2xTask)
                    }
                    if (safeY && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        val isVertical = abs(dy) > abs(dx) * 1.35f
                        val zoomedIn = currentZoom > 1.02f
                        val swipeExitEnabled = !zoomedIn && AppPrefs.isSwipeFullscreenEnabled(this@MainActivity)
                        val leftFrac = when {
                            zoomedIn -> 0.22f
                            swipeExitEnabled -> 0.33f
                            else -> 0.5f
                        }
                        val rightFrac = when {
                            zoomedIn -> 0.78f
                            swipeExitEnabled -> 0.67f
                            else -> 0.5f
                        }
                        val inLeftEdge = downX < width * leftFrac
                        val inRightEdge = downX > width * rightFrac
                        val inCenterSwipeDown = swipeExitEnabled && !inLeftEdge && !inRightEdge && dy > touchSlop
                        if (isVertical && inLeftEdge) {
                            mode = 1
                            if (currentBrightness < 0f) currentBrightness = readInitialBrightness()
                            startVal = currentBrightness
                            downY = ev.y
                            return true
                        } else if (isVertical && inRightEdge) {
                            mode = 2
                            startVal = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                            lastAppliedVol = startVal.toInt()
                            downY = ev.y
                            return true
                        } else if (isVertical && inCenterSwipeDown) {
                            mode = 6
                            downY = ev.y
                            return true
                        } else if (zoomedIn) {
                            mode = 4
                            lastPanTouchX = ev.x
                            lastPanTouchY = ev.y
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(fs2xTask)
                    if (mode == 5) {
                        setVideoPlaybackRate(AppPrefs.getDefaultSpeed(this@MainActivity), false)
                        mode = 0
                        scheduleHideHud()
                        return true
                    }
                }
            }
            return false
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> if (ev.pointerCount >= 2) {
                    removeCallbacks(fs2xTask)
                    if (mode == 5) setVideoPlaybackRate(AppPrefs.getDefaultSpeed(this@MainActivity), false)
                    mode = 3
                    isPinching = true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (mode == 5) return true
                    if (!isPinching && ev.pointerCount == 1) {
                        if (mode == 6) {
                            val pull = (ev.y - downY).coerceAtLeast(0f)
                            val pct = (pull / dp(72).toFloat()).coerceIn(0f, 1f)
                            showHud(if (pct >= 1f) "↙ Thả tay để thoát toàn màn hình" else "↙ Vuốt xuống để thu nhỏ", pct)
                        } else if (mode == 1) {
                            val range = (height * 0.65f).coerceAtLeast(1f)
                            val delta = (downY - ev.y) / range
                            val b = (startVal + delta).coerceIn(0.01f, 1.0f)
                            currentBrightness = b
                            this@MainActivity.window.attributes = this@MainActivity.window.attributes.apply {
                                screenBrightness = b
                            }
                            showHud("☀️ ${(b * 100).roundToInt()}%", b)
                        } else if (mode == 2) {
                            val range = (height * 0.65f).coerceAtLeast(1f)
                            val delta = (downY - ev.y) / range
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val rawVol = (startVal + delta * maxVol).coerceIn(0f, maxVol.toFloat())
                            val intVol = rawVol.roundToInt().coerceIn(0, maxVol)
                            if (intVol != lastAppliedVol) {
                                lastAppliedVol = intVol
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, intVol, 0)
                            }
                            val pct = rawVol / maxVol.toFloat()
                            val icon = if (intVol == 0) "🔇" else "🔊"
                            showHud("$icon ${(pct * 100).roundToInt()}%", pct)
                        } else if (mode == 4 && width > 0 && height > 0) {
                            val stepX = (ev.x - lastPanTouchX) / width.toFloat() * 100f
                            val stepY = (ev.y - lastPanTouchY) / height.toFloat() * 100f
                            lastPanTouchX = ev.x
                            lastPanTouchY = ev.y
                            panX += stepX
                            panY += stepY
                            clampPan(currentZoom)
                            val now = SystemClock.uptimeMillis()
                            if (now - lastZoomSendMs >= 16L &&
                                (abs(panX - lastSentPanX) >= 0.1f || abs(panY - lastSentPanY) >= 0.1f)
                            ) {
                                lastZoomSendMs = now
                                lastSentPanX = panX
                                lastSentPanY = panY
                                applyVideoZoom(currentZoom, panX, panY, smooth = false)
                            }
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(fs2xTask)
                    val wasExitSwipe = mode == 6
                    val pullDist = ev.y - downY
                    if (mode == 5) {
                        setVideoPlaybackRate(AppPrefs.getDefaultSpeed(this@MainActivity), false)
                    } else if (mode == 4) {
                        lastSentPanX = panX
                        lastSentPanY = panY
                        applyVideoZoom(currentZoom, panX, panY, smooth = false)
                    }
                    mode = 0
                    isPinching = false
                    scheduleHideHud()
                    if (wasExitSwipe && ev.actionMasked == MotionEvent.ACTION_UP && pullDist > dp(64)) {
                        leaveFullscreen()
                    }
                }
            }
            return true
        }
    }

    private fun handleMiniSwipeTouch(ev: MotionEvent): Boolean {
        if (playerState != PlayerState.MINI || isInPip()) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                miniTouchX = ev.rawX
                miniTouchY = ev.rawY
                miniSwipingX = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - miniTouchX
                val dy = ev.rawY - miniTouchY
                if (!miniSwipingX && abs(dx) > dp(14) && abs(dx) > abs(dy) * 1.3f) {
                    miniSwipingX = true
                }
                if (miniSwipingX) {
                    val alpha = (1f - abs(dx) / dp(220).toFloat()).coerceIn(0.25f, 1f)
                    miniBar.translationX = dx
                    miniBar.alpha = alpha
                    playerWebView.translationX = dx
                    playerWebView.alpha = alpha
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = ev.rawX - miniTouchX
                val dy = miniTouchY - ev.rawY
                if (miniSwipingX) {
                    miniSwipingX = false
                    if (abs(dx) > dp(95)) {
                        val exitX = if (dx > 0) rootFrame.width.toFloat() else -rootFrame.width.toFloat()
                        miniBar.animate().translationX(exitX).alpha(0f).setDuration(140).start()
                        playerWebView.animate().translationX(exitX).alpha(0f).setDuration(140).withEndAction {
                            closePlayer()
                        }.start()
                    } else {
                        miniBar.animate().translationX(0f).alpha(1f).setDuration(140).start()
                        playerWebView.animate().translationX(0f).alpha(1f).setDuration(140).start()
                    }
                } else if (ev.actionMasked == MotionEvent.ACTION_UP && ((abs(dx) < dp(18) && abs(dy) < dp(18)) || dy > dp(24))) {
                    expandPlayer()
                }
            }
        }
        return true
    }

    private fun cancelPortrait2x() {
        portrait2xTask?.let { playerWebView.removeCallbacks(it) }
        portrait2xTask = null
        if (holding2xPortrait) {
            holding2xPortrait = false
            setVideoPlaybackRate(AppPrefs.getDefaultSpeed(this), false)
            speed2xBadge.visibility = View.GONE
        }
    }

    private fun handlePlayerTouch(view: View, ev: MotionEvent): Boolean {
        if (fullScreenView != null || isInPip()) {
            draggingVideo = false
            cancelPortrait2x()
            return false
        }
        if (playerState == PlayerState.MINI) {
            return handleMiniSwipeTouch(ev)
        }
        if (playerState != PlayerState.EXPANDED) {
            draggingVideo = false
            cancelPortrait2x()
            return false
        }
        val playerBottom = minOf(view.width * 9f / 16f, view.height * 0.45f)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val inVideo = ev.y >= 0f && ev.y <= (playerBottom - dp(34))
                draggingVideo = inVideo
                touchStartX = ev.x
                touchStartY = ev.y
                cancelPortrait2x()
                if (inVideo) {
                    val t = Runnable {
                        if (playerState == PlayerState.EXPANDED && fullScreenView == null && draggingVideo) {
                            holding2xPortrait = true
                            draggingVideo = false
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            setVideoPlaybackRate(2.0f, true)
                            speed2xBadge.visibility = View.VISIBLE
                            speed2xBadge.bringToFront()
                        }
                    }
                    portrait2xTask = t
                    playerWebView.postDelayed(t, 420)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (holding2xPortrait) return true
                val dx = abs(ev.x - touchStartX)
                val dy = ev.y - touchStartY
                if (dx > dp(12) || abs(dy) > dp(12)) {
                    portrait2xTask?.let { playerWebView.removeCallbacks(it) }
                    portrait2xTask = null
                }
                if (draggingVideo && dy > dp(18) && dy > dx * 1.35f) {
                    if (browseWebView.visibility != View.VISIBLE || shellColumn.visibility != View.VISIBLE) {
                        resumeBrowseWebView()
                    }
                    view.translationY = ((dy - dp(18)) * 0.5f).coerceAtMost(dp(120).toFloat())
                }
            }
            MotionEvent.ACTION_UP -> {
                if (holding2xPortrait) {
                    cancelPortrait2x()
                    return true
                }
                cancelPortrait2x()
                if (draggingVideo) {
                    val dx = abs(ev.x - touchStartX)
                    val dy = ev.y - touchStartY
                    draggingVideo = false
                    if (dy > dp(65) && dy > dx * 1.35f) {
                        minimizePlayer()
                    } else if (dy < -dp(55) && abs(dy) > dx * 1.35f && AppPrefs.isSwipeFullscreenEnabled(this)) {
                        view.translationY = 0f
                        enterFullscreenFromSwipe()
                    } else {
                        view.animate().translationY(0f).setDuration(140).withEndAction {
                            if (playerState == PlayerState.EXPANDED && !draggingVideo) pauseBrowseWebView()
                        }.start()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                val was2x = holding2xPortrait
                cancelPortrait2x()
                draggingVideo = false
                if (was2x) return true
                view.animate().translationY(0f).setDuration(140).withEndAction {
                    if (playerState == PlayerState.EXPANDED && !draggingVideo) pauseBrowseWebView()
                }.start()
            }
        }
        return false
    }

    private fun brandLogoDrawable(): Int = R.drawable.ic_mochi_brand

    private fun createHeader(): FrameLayout {
        val box = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58))
        }
        defaultHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(12), 0)
            layoutParams = fullLp()
        }
        brandLogoWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            setPadding(dp(2), dp(2), dp(2), dp(2))
            addView(ImageView(this@MainActivity).apply {
                setImageResource(brandLogoDrawable())
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = fullLp()
            })
        }
        brandTitleView = TextView(this).apply {
            text = buildBrandTitleSpannable(accentCol())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = -0.02f
            setPadding(dp(9), 0, 0, 0)
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                selectTab(0)
                browseWebView.loadUrl("https://m.youtube.com/")
            }
            addView(brandLogoWrap)
            addView(brandTitleView)
        }
        headerCircleBtns.clear()
        themedIcons.clear()
        defaultHeader.addView(brand)
        defaultHeader.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        defaultHeader.addView(circleActionBtn(R.drawable.ic_search, "Tìm kiếm") { showSearchBar() })
        defaultHeader.addView(circleActionBtn(android.R.drawable.ic_btn_speak_now, "Giọng nói") { launchVoiceInput() })
        defaultHeader.addView(circleActionBtn(R.drawable.ic_settings, "Cài đặt", last = true) { openSettings() })

        searchHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(6), 0, dp(8), 0)
            layoutParams = fullLp()
        }
        queryBox = EditText(this).apply {
            hint = "Tìm kiếm trên MochiTube..."
            setHintTextColor(secondaryTextCol())
            setTextColor(primaryTextCol())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setSingleLine(true)
            isFocusable = true
            isFocusableInTouchMode = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setBackgroundResource(R.drawable.bg_search_input)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEARCH || id == EditorInfo.IME_ACTION_DONE) {
                    runSearch(text.toString()); true
                } else false
            }
            setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_UP) {
                    runSearch(text.toString()); true
                } else false
            }
        }
        searchHeader.addView(iconBtn(R.drawable.ic_arrow_back, "Quay lại") { hideSearchBar() }.also { themedIcons.add(it) })
        searchHeader.addView(queryBox)
        searchHeader.addView(iconBtn(android.R.drawable.ic_btn_speak_now, "Giọng nói") { launchVoiceInput() }.also { themedIcons.add(it) })
        searchHeader.addView(iconBtn(R.drawable.ic_close, "Xóa") {
            if (queryBox.text.isNotEmpty()) {
                queryBox.setText("")
                queryBox.requestFocus()
            } else hideSearchBar()
        }.also { themedIcons.add(it) })
        box.addView(defaultHeader)
        box.addView(searchHeader)
        return box
    }

    private fun circleActionBtn(resId: Int, desc: String, last: Boolean = false, onTap: () -> Unit): FrameLayout {
        val wrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                if (!last) marginEnd = dp(8)
            }
        }
        val btn = iconBtn(resId, desc, onTap).apply {
            layoutParams = fullLp()
            setPadding(dp(9), dp(9), dp(9), dp(9))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        themedIcons.add(btn)
        wrap.addView(btn)
        headerCircleBtns.add(wrap)
        return wrap
    }

    private fun iconBtn(resId: Int, desc: String, onTap: () -> Unit): ImageButton {
        val ripple = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        return ImageButton(this).apply {
            setImageResource(resId)
            contentDescription = desc
            setBackgroundResource(ripple.resourceId)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener { onTap() }
        }
    }

    private fun createBottomBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64))
        }
        val specs = listOf(
            Triple("Trang chủ", R.drawable.ic_nav_home, "https://m.youtube.com/"),
            Triple("Shorts", R.drawable.ic_nav_shorts, "https://m.youtube.com/shorts"),
            Triple("Đăng ký", R.drawable.ic_nav_subs, "https://m.youtube.com/feed/subscriptions"),
            Triple("Bạn", R.drawable.ic_nav_library, "https://m.youtube.com/feed/library")
        )
        tabs.clear()
        specs.forEachIndexed { idx, (label, iconRes, targetUrl) ->
            val ripple = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundResource(ripple.resourceId)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            val iv = ImageView(this).apply {
                setImageResource(iconRes)
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            }
            val pill = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(30))
                addView(iv)
            }
            val tv = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }
            cell.addView(pill)
            cell.addView(tv)
            cell.setOnClickListener {
                hideSearchBar()
                if (idx == 1 && hasActiveVideo()) pauseCurrentVideo()
                selectTab(idx)
                browseWebView.loadUrl(targetUrl)
            }
            tabs.add(TabItem(cell, pill, iv, tv, idx == 1))
            bar.addView(cell)
        }
        return bar
    }

    private fun refreshShortsTabVisibility() {
        tabs.firstOrNull { it.isShorts }?.box?.visibility = if (AppPrefs.isHideShorts(this)) View.GONE else View.VISIBLE
    }

    private fun selectTab(activeIdx: Int) {
        selectedTabIdx = activeIdx
        val activeCol = accentCol()
        val activePill = pillBgCol()
        val activeText = primaryTextCol()
        val idleCol = secondaryTextCol()
        tabs.forEachIndexed { i, tab ->
            val active = i == activeIdx
            tab.icon.setColorFilter(if (active) activeCol else idleCol)
            tab.title.setTextColor(if (active) activeText else idleCol)
            tab.title.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tab.pill.background = if (active) {
                GradientDrawable().apply {
                    setColor(activePill)
                    cornerRadius = dp(15).toFloat()
                }
            } else {
                null
            }
        }
    }

    private fun showSearchBar() {
        resetHeaderScroll()
        defaultHeader.visibility = View.GONE
        searchHeader.visibility = View.VISIBLE
        queryBox.postDelayed({
            queryBox.requestFocus()
            WindowCompat.getInsetsController(window, queryBox).show(WindowInsetsCompat.Type.ime())
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(queryBox, InputMethodManager.SHOW_IMPLICIT)
        }, 100)
    }

    private fun hideSearchBar() {
        if (searchHeader.visibility == View.VISIBLE) {
            searchHeader.visibility = View.GONE
            defaultHeader.visibility = View.VISIBLE
            WindowCompat.getInsetsController(window, queryBox).hide(WindowInsetsCompat.Type.ime())
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(queryBox.windowToken, 0)
        }
    }

    private fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói nội dung cần tìm...")
        }
        runCatching { speechLauncher.launch(intent) }.onFailure {
            Toast.makeText(this, "Máy chưa bật dịch vụ giọng nói Google.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun runSearch(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        hideSearchBar()
        browseWebView.loadUrl("https://m.youtube.com/results?search_query=${Uri.encode(q)}")
    }

    private fun dismissSettingsSheet() {
        runCatching { settingsSheet?.dismiss() }
        settingsSheet = null
    }

    private fun openSettings() {
        dismissSettingsSheet()
        val sheet = BottomSheetDialog(this)
        settingsSheet = sheet
        sheet.setOnDismissListener {
            if (settingsSheet === sheet) settingsSheet = null
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(16))
        }

        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        }
        root.addView(handle)

        val heroTitle = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        val versionBadge = TextView(this).apply {
            text = "v${BuildConfig.VERSION_NAME}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(2), dp(8), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
        }
        val heroSub = TextView(this).apply {
            text = "Chặn quảng cáo • Phát nền • PiP"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(brandLogoDrawable())
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(heroTitle)
                    addView(versionBadge)
                })
                addView(heroSub)
            })
        }
        root.addView(heroCard)

        val sectionLabels = mutableListOf<TextView>()
        fun sectionHeader(title: String): TextView = TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, dp(6))
        }.also { sectionLabels.add(it) }

        root.addView(sectionHeader("GIAO DIỆN"))

        val modeBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { bottomMargin = dp(12) }
        }
        val modeBtns = mutableListOf<Pair<AppearanceMode, TextView>>()

        root.addView(modeBar)

        val switches = mutableListOf<SwitchCompat>()
        val toggleTitles = mutableListOf<TextView>()
        val toggleSubs = mutableListOf<TextView>()
        val toggleDividers = mutableListOf<View>()

        val settingsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val updateBtn = TextView(this).apply {
            text = "Kiểm tra bản cập nhật"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { bottomMargin = dp(8) }
            setOnClickListener {
                sheet.dismiss()
                UpdateChecker.checkForUpdate(this@MainActivity, manual = true)
            }
        }
        val closeBtn = TextView(this).apply {
            text = "Đóng"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
            setOnClickListener { sheet.dismiss() }
        }

        var onSyncSleep: (() -> Unit)? = null

        fun syncSheetStyles() {
            val t = currentTheme
            val light = isLightMode()
            val bg = themeBg()
            val cardBg = themeCardBg()
            val primaryTxt = primaryTextCol()
            val secondaryTxt = secondaryTextCol()
            val lineCol = hairlineCol()
            val accent = t.accentColor(light)
            val accentSoft = t.accentSoftColor(light)
            val onAccent = t.onAccentColor(light)
            val pillBg = t.pillBgColor(light)

            handle.background = GradientDrawable().apply {
                setColor(if (light) Color.parseColor("#2A000000") else Color.parseColor("#3DFFFFFF"))
                cornerRadius = dp(3).toFloat()
            }
            root.background = GradientDrawable().apply {
                setColor(bg)
                cornerRadii = floatArrayOf(
                    dp(26).toFloat(), dp(26).toFloat(),
                    dp(26).toFloat(), dp(26).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
            heroTitle.text = buildBrandTitleSpannable(accent, primaryTxt)
            heroSub.setTextColor(secondaryTxt)
            versionBadge.setTextColor(accent)
            versionBadge.background = GradientDrawable().apply {
                setColor(pillBg)
                cornerRadius = dp(10).toFloat()
            }
            heroCard.background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), t.borderGlowColor(light))
            }
            sectionLabels.forEach { it.setTextColor(secondaryTxt) }
            modeBar.background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), lineCol)
            }
            modeBtns.forEach { (m, tv) ->
                val active = m == currentMode
                tv.setTextColor(if (active) onAccent else secondaryTxt)
                tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                tv.background = if (active) {
                    GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(accent, accentSoft)
                    ).apply { cornerRadius = dp(12).toFloat() }
                } else {
                    null
                }
            }
            settingsCard.background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), lineCol)
            }
            toggleTitles.forEach { it.setTextColor(primaryTxt) }
            toggleSubs.forEach { it.setTextColor(secondaryTxt) }
            toggleDividers.forEach { it.setBackgroundColor(lineCol) }
            switches.forEach { styleSwitch(it, t, light) }
            updateBtn.setTextColor(onAccent)
            updateBtn.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accent, accentSoft)
            ).apply { cornerRadius = dp(22).toFloat() }
            closeBtn.setTextColor(secondaryTxt)
            closeBtn.background = GradientDrawable().apply {
                setColor(if (light) Color.parseColor("#0F000000") else Color.parseColor("#14FFFFFF"))
                cornerRadius = dp(20).toFloat()
            }
            onSyncSleep?.invoke()
        }

        fun applyWebThemeLive(reloadBrowse: Boolean = false, reloadPlayer: Boolean = false) {
            lastBrowseInjectedUrl = ""
            if (reloadBrowse) {
                browseWebView.reload()
            } else {
                applyBrowseScripts(browseWebView, force = true)
            }
            if (hasActiveVideo()) {
                lastPlayerInjectedUrl = ""
                if (reloadPlayer) {
                    playerWebView.evaluateJavascript(
                        "(function(){var v=document.querySelector('video');return v?Math.floor(v.currentTime||0):0;})();"
                    ) { raw ->
                        if (isFinishing || isDestroyed) return@evaluateJavascript
                        val sec = raw?.replace("\"", "")?.trim()?.toIntOrNull() ?: 0
                        val base = (playerWebView.url ?: currentWatchUrl).ifBlank { currentWatchUrl }
                        if (base.contains("youtube.com", ignoreCase = true)) {
                            val reloadTarget = if (sec > 2 && base.contains("/watch")) {
                                runCatching {
                                    val u = Uri.parse(base)
                                    val b = u.buildUpon().clearQuery()
                                    u.queryParameterNames.filter { it != "t" }.forEach { k ->
                                        u.getQueryParameter(k)?.let { b.appendQueryParameter(k, it) }
                                    }
                                    b.appendQueryParameter("t", "${sec}s")
                                    b.build().toString()
                                }.getOrDefault(base)
                            } else {
                                base
                            }
                            playerWebView.loadUrl(reloadTarget)
                        }
                    }
                } else {
                    applyPlayerScripts(playerWebView, force = true)
                }
            } else if (reloadBrowse || reloadPlayer) {
                playerWarmed = false
            }
        }

        AppearanceMode.entries.forEach { mode ->
            val tv = TextView(this).apply {
                text = mode.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    if (currentMode == mode) return@setOnClickListener
                    val wasLight = isLightMode()
                    AppPrefs.setAppearanceMode(this@MainActivity, mode)
                    currentMode = mode
                    val nowLight = isLightMode()
                    refreshThemeColors()
                    toggleSystemBars(fullScreenView == null)
                    syncSheetStyles()
                    if (wasLight != nowLight) {
                        syncYoutubeThemeCookie(nowLight)
                        AppCompatDelegate.setDefaultNightMode(
                            if (nowLight) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
                        )
                        applyWebColorScheme()
                        applyWebThemeLive(reloadBrowse = true, reloadPlayer = true)
                    } else {
                        applyWebThemeLive(reloadBrowse = false, reloadPlayer = false)
                    }
                }
            }
            modeBtns.add(Pair(mode, tv))
            modeBar.addView(tv)
        }

        root.addView(sectionHeader("TÍNH NĂNG"))

        fun addToggleRow(
            title: String,
            subtitle: String,
            checked: Boolean,
            divider: Boolean,
            onChange: (Boolean) -> Unit
        ) {
            val sw = SwitchCompat(this).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
            }
            switches.add(sw)
            val titleTv = TextView(this).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }.also { toggleTitles.add(it) }
            val subTv = TextView(this).apply {
                text = subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            }.also { toggleSubs.add(it) }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(12), dp(10))
                setOnClickListener { sw.toggle() }
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(10)
                    }
                    addView(titleTv)
                    addView(subTv)
                })
                addView(sw)
            }
            settingsCard.addView(row)
            if (divider) {
                val div = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                        marginStart = dp(16)
                        marginEnd = dp(16)
                    }
                }.also { toggleDividers.add(it) }
                settingsCard.addView(div)
            }
        }

        addToggleRow(
            "Chặn quảng cáo",
            "Chặn quảng cáo video, banner và trang tài trợ",
            AppPrefs.isAdBlockEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setAdBlockEnabled(this, on)
            adBlockEnabled = on
            applyWebThemeLive(reloadBrowse = false)
        }

        addToggleRow(
            "SponsorBlock (Bỏ qua đoạn tài trợ)",
            "Tự động tua qua đoạn YouTuber đọc quảng cáo giữa video",
            AppPrefs.isSponsorBlockEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setSponsorBlockEnabled(this, on)
            lastSponsorVideoId = ""
            if (hasActiveVideo()) loadSponsorBlockForUrl(currentWatchUrl)
        }

        addToggleRow(
            "Hiện số lượt Like & Dislike",
            "Sắp xếp cụm 👍 | 👎 thành thanh gọn hiển thị đủ cả 2 số",
            AppPrefs.isShowDislikeEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setShowDislikeEnabled(this, on)
            lastDislikeVideoId = ""
            if (hasActiveVideo()) loadDislikeForUrl(currentWatchUrl)
        }

        addToggleRow(
            "Tự lặp lại video (Auto-Loop)",
            "Phát lặp vô hạn bài hát hiện tại & chặn hỏi tạm dừng",
            AppPrefs.isAutoLoopEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setAutoLoopEnabled(this, on)
            if (hasActiveVideo()) applyPlayerScripts(playerWebView, force = true)
        }

        addToggleRow(
            "Ưu tiên chất lượng HD (1080p)",
            "Tự chọn chất lượng cao nhất lên đến 1080p khi mở video",
            AppPrefs.isPreferHdEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setPreferHdEnabled(this, on)
            if (hasActiveVideo()) applyPlayerScripts(playerWebView, force = true)
        }

        addToggleRow(
            "Âm lượng ổn định (Stable Volume)",
            "Cân bằng đoạn nói nhỏ & tiếng quá to — chạy cho cả Livestream",
            AppPrefs.isStableVolumeEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setStableVolumeEnabled(this, on)
            if (hasActiveVideo()) applyPlayerScripts(playerWebView, force = true)
        }

        addToggleRow(
            "Tiết kiệm 4G & Pin khi phát nền",
            "Hạ hình xuống 144p khi tắt màn hình. Khi mở lại, video có thể phải tải lại",
            AppPrefs.isAudioSaverBgEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setAudioSaverBgEnabled(this, on)
            if (!on) setBackgroundAudioSaver(false)
        }

        addToggleRow(
            "Ẩn thẻ gợi ý cuối video",
            "Bỏ ô đề xuất che khung hình 15s cuối & nút mua sắm thừa",
            AppPrefs.isHideEndScreenEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setHideEndScreenEnabled(this, on)
            applyWebThemeLive(reloadBrowse = false, reloadPlayer = false)
        }

        addToggleRow(
            "Vuốt lên/xuống Toàn màn hình",
            "Vuốt lên trên video để phóng ngang, vuốt xuống giữa để thu nhỏ",
            AppPrefs.isSwipeFullscreenEnabled(this),
            divider = true
        ) { on ->
            AppPrefs.setSwipeFullscreenEnabled(this, on)
        }

        addToggleRow(
            "Ẩn YouTube Shorts",
            "Ẩn mục Shorts ở Trang chủ và thanh điều hướng",
            AppPrefs.isHideShorts(this),
            divider = true
        ) { on ->
            AppPrefs.setHideShorts(this, on)
            refreshShortsTabVisibility()
            if (on && isShortsPage()) {
                selectTab(0)
                browseWebView.loadUrl("https://m.youtube.com/")
            } else {
                applyWebThemeLive(reloadBrowse = true)
            }
        }

        addToggleRow(
            "Cửa sổ nổi PiP",
            "Tự thu nhỏ video khi thoát ra màn hình chính",
            isPipEnabled(),
            divider = true
        ) { on ->
            setPipEnabled(on)
        }

        addToggleRow(
            "Chế độ Ẩn danh (Incognito)",
            "Chặn ghi lịch sử xem/tìm kiếm mà vẫn giữ đăng nhập Google",
            AppPrefs.isIncognitoEnabled(this),
            divider = false
        ) { on ->
            setIncognitoMode(on)
        }

        root.addView(settingsCard)

        val speedTitle = sectionHeader("TỐC ĐỘ PHÁT MẶC ĐỊNH")
        root.addView(speedTitle)
        val speedBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            ).apply { bottomMargin = dp(12) }
        }
        val speedOptions = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        val speedBtns = mutableListOf<Pair<Float, TextView>>()

        val boostTitle = sectionHeader("KHUẾCH ĐẠI ÂM LƯỢNG (VOLUME BOOST)")
        val boostBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            ).apply { bottomMargin = dp(12) }
        }
        val boostOptions = listOf(100, 125, 150, 175, 200)
        val boostBtns = mutableListOf<Pair<Int, TextView>>()

        fun formatSpeed(sp: Float): String = when {
            abs(sp - 1.0f) < 0.02f -> "1.0x"
            abs(sp - 1.25f) < 0.02f -> "1.25x"
            abs(sp - 1.5f) < 0.02f -> "1.5x"
            abs(sp - 1.75f) < 0.02f -> "1.75x"
            else -> "2.0x"
        }

        fun styleExtraBars() {
            val light = isLightMode()
            val accent = currentTheme.accentColor(light)
            val onAccent = currentTheme.onAccentColor(light)
            val secondaryTxt = secondaryTextCol()
            val curSpeed = AppPrefs.getDefaultSpeed(this)
            val curBoost = AppPrefs.getVolumeBoostPercent(this)
            speedTitle.text = "TỐC ĐỘ PHÁT MẶC ĐỊNH • ${formatSpeed(curSpeed)}"
            boostTitle.text = "KHUẾCH ĐẠI ÂM LƯỢNG • $curBoost%"
            listOf(speedBar, boostBar).forEach { bar ->
                bar.background = GradientDrawable().apply {
                    setColor(themeCardBg())
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), hairlineCol())
                }
            }
            speedBtns.forEach { (sp, tv) ->
                val active = abs(sp - curSpeed) < 0.02f
                tv.setTextColor(if (active) onAccent else secondaryTxt)
                tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                tv.background = if (active) {
                    GradientDrawable().apply {
                        setColor(accent)
                        cornerRadius = dp(11).toFloat()
                    }
                } else null
            }
            boostBtns.forEach { (pct, tv) ->
                val active = pct == curBoost
                tv.setTextColor(if (active) onAccent else secondaryTxt)
                tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                tv.background = if (active) {
                    GradientDrawable().apply {
                        setColor(accent)
                        cornerRadius = dp(11).toFloat()
                    }
                } else null
            }
        }

        speedOptions.forEach { sp ->
            val label = formatSpeed(sp)
            val tv = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    AppPrefs.setDefaultSpeed(this@MainActivity, sp)
                    if (hasActiveVideo()) applyPlayerScripts(playerWebView, force = true)
                    styleExtraBars()
                }
            }
            speedBtns.add(Pair(sp, tv))
            speedBar.addView(tv)
        }
        root.addView(speedBar)

        root.addView(boostTitle)
        boostOptions.forEach { pct ->
            val tv = TextView(this).apply {
                text = "$pct%"
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    AppPrefs.setVolumeBoostPercent(this@MainActivity, pct)
                    if (hasActiveVideo()) applyPlayerScripts(playerWebView, force = true)
                    styleExtraBars()
                }
            }
            boostBtns.add(Pair(pct, tv))
            boostBar.addView(tv)
        }
        root.addView(boostBar)

        val sleepTitle = sectionHeader("HẸN GIỜ TẮT • ${sleepTimerSummary()}")
        root.addView(sleepTitle)

        val sleepBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            ).apply { bottomMargin = dp(12) }
        }
        val sleepOptions = listOf(
            Pair("Tắt", 0),
            Pair("15p", 15),
            Pair("30p", 30),
            Pair("45p", 45),
            Pair("60p", 60),
            Pair("Hết video", -1)
        )
        val sleepBtns = mutableListOf<Pair<Int, TextView>>()
        fun styleSleepBar() {
            val light = isLightMode()
            val accent = currentTheme.accentColor(light)
            val onAccent = currentTheme.onAccentColor(light)
            val secondaryTxt = secondaryTextCol()
            sleepTitle.text = "HẸN GIỜ TẮT • ${sleepTimerSummary()}"
            sleepBar.background = GradientDrawable().apply {
                setColor(themeCardBg())
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), hairlineCol())
            }
            sleepBtns.forEach { (opt, tv) ->
                val active = when (opt) {
                    0 -> !sleepEndOfVideo && sleepTimerEndMs <= 0L
                    -1 -> sleepEndOfVideo
                    else -> false
                }
                tv.setTextColor(if (active) onAccent else secondaryTxt)
                tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                tv.background = if (active) {
                    GradientDrawable().apply {
                        setColor(accent)
                        cornerRadius = dp(11).toFloat()
                    }
                } else {
                    null
                }
            }
        }
        sleepOptions.forEach { (label, mins) ->
            val tv = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    when (mins) {
                        0 -> {
                            cancelSleepTimer()
                            Toast.makeText(this@MainActivity, "Đã tắt hẹn giờ", Toast.LENGTH_SHORT).show()
                        }
                        -1 -> setSleepAtEndOfVideo()
                        else -> setSleepTimerMinutes(mins)
                    }
                    styleSleepBar()
                }
            }
            sleepBtns.add(Pair(mins, tv))
            sleepBar.addView(tv)
        }
        onSyncSleep = {
            styleExtraBars()
            styleSleepBar()
        }
        styleExtraBars()
        styleSleepBar()
        root.addView(sleepBar)

        root.addView(updateBtn)
        root.addView(closeBtn)

        syncSheetStyles()

        val scroll = NestedScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isNestedScrollingEnabled = true
            isFillViewport = true
            addView(root)
        }
        sheet.setContentView(scroll)
        sheet.setOnShowListener {
            val bs = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (bs != null) {
                bs.setBackgroundColor(Color.TRANSPARENT)
                runCatching {
                    val behavior = BottomSheetBehavior.from(bs)
                    behavior.state = BottomSheetBehavior.STATE_EXPANDED
                    behavior.skipCollapsed = true
                }
            }
        }
        sheet.show()
    }

    private fun refreshThemeColors() {
        currentTheme = AppPrefs.getTheme(this)
        currentMode = AppPrefs.getAppearanceMode(this)
        val light = isLightMode()
        val bg = themeBg()
        val cardBg = themeCardBg()
        val primaryTxt = primaryTextCol()
        val secondaryTxt = secondaryTextCol()
        val lineCol = hairlineCol()
        val accent = accentCol()
        val glow = borderGlowCol()

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        listOf(rootFrame, shellColumn, browseContainer, headerOverlay, headerFrame, bottomBar, browseWebView, playerWebView, playerLoadingOverlay).forEach {
            it.setBackgroundColor(bg)
        }
        val scrimTop = Color.argb(if (light) 118 else 115, Color.red(bg), Color.green(bg), Color.blue(bg))
        statusScrim.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(scrimTop, Color.TRANSPARENT)
        )
        headerDivider.setBackgroundColor(lineCol)
        navDivider.setBackgroundColor(lineCol)
        brandTitleView.text = buildBrandTitleSpannable(accent, primaryTxt)
        brandLogoWrap.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(1), glow)
        }
        val circleBg = if (light) Color.parseColor("#0D000000") else Color.parseColor("#16FFFFFF")
        val circleStroke = if (light) Color.parseColor("#16000000") else Color.parseColor("#1EFFFFFF")
        headerCircleBtns.forEach { wrap ->
            wrap.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(circleBg)
                setStroke(dp(1), circleStroke)
            }
        }
        themedIcons.forEach { it.setColorFilter(primaryTxt) }
        queryBox.setTextColor(primaryTxt)
        queryBox.setHintTextColor(secondaryTxt)
        queryBox.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), lineCol)
        }
        loadingLogoWrap.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(pillBgCol())
            setStroke(dp(1), glow)
        }
        loadingSpinner.indeterminateTintList = ColorStateList.valueOf(accent)
        loadingCaption.setTextColor(secondaryTxt)
        pullRefresh.setColorSchemeColors(accent)
        pullRefresh.setProgressBackgroundColorSchemeColor(cardBg)
        miniBar.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), glow)
        }
        miniPlayPauseBtn.setColorFilter(onAccentCol())
        miniPlayPauseBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
        }
        miniCloseBtn.setColorFilter(secondaryTxt)
        updateMiniBarUi()
        selectTab(selectedTabIdx)
    }

    private fun syncBrowseChrome(url: String) {
        if (isEmptyResultsUrl(url)) {
            browseWebView.loadUrl(HOME_URL)
            return
        }
        activeBrowseUrl = url
        if (isInPip() || fullScreenView != null) {
            setBarsVisible(false, false)
            return
        }
        val isAuth = url.contains("accounts.google.com") || url.contains("accounts.youtube.com")
        val isShorts = url.contains("/shorts")
        if (isShorts && AppPrefs.isHideShorts(this)) {
            browseWebView.loadUrl("https://m.youtube.com/")
            return
        }
        when {
            isAuth -> { hideSearchBar(); setBarsVisible(false, false) }
            isShorts -> { hideSearchBar(); setBarsVisible(false, true); selectTab(1) }
            else -> {
                if (url.contains("youtube.com")) lastBrowseUrl = url
                setBarsVisible(true, true)
                when {
                    url.contains("/feed/subscriptions") -> selectTab(2)
                    url.contains("/feed/library") || url.contains("/feed/you") -> selectTab(3)
                    else -> selectTab(0)
                }
            }
        }
        updateMiniPositions()
    }

    private fun setBarsVisible(top: Boolean, bottom: Boolean) {
        headerOverlay.visibility = if (top) View.VISIBLE else View.GONE
        headerFrame.visibility = if (top) View.VISIBLE else View.GONE
        headerDivider.visibility = if (top) View.VISIBLE else View.GONE
        navDivider.visibility = if (bottom) View.VISIBLE else View.GONE
        bottomBar.visibility = if (bottom) View.VISIBLE else View.GONE
        resetHeaderScroll()
        resetBottomBar()
        syncBrowseTopPaddingJs()
    }

    private fun setVideoOnlyCss(active: Boolean, inMini: Boolean = false, force: Boolean = false) {
        if (fullScreenView != null) return
        val targetMode = if (!active) 0 else if (inMini) 1 else 2
        if (!force && targetMode == videoOnlyMode) return
        videoOnlyMode = targetMode
        if (active) playerWebView.scrollTo(0, 0)
        val pipFlag = if (active && !inMini) "true" else "false"
        val miniFlag = if (active && inMini) "true" else "false"
        val js = if (active) {
            "(function(){window.__mochiInPip=$pipFlag;window.__mochiInMini=$miniFlag;window.scrollTo(0,0);" +
                "var s=document.getElementById('mochi-pip-css');if(!s){s=document.createElement('style');s.id='mochi-pip-css';(document.head||document.documentElement).appendChild(s);}" +
                "s.textContent='html,body{margin:0!important;padding:0!important;overflow:hidden!important;background:#000!important;}ytm-single-column-watch-next-results-renderer,ytm-watch-below-the-player,ytm-item-section-renderer,.player-controls-overlay,.player-controls-content,.ytp-chrome-top,.ytp-chrome-bottom,.ytp-gradient-top,.ytp-gradient-bottom,.ytm-autonav-bar,ytm-bottom-sheet-renderer,bottom-sheet-layout,.bottom-sheet-container,.bottom-sheet-media-menu-item,tp-yt-paper-dialog,.dialog-container,.ytp-settings-menu,.ytp-popup,ytm-engagement-panel-section-list-renderer{display:none!important;}#player-container-id{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;margin:0!important;padding:0!important;background:#000!important;z-index:99999!important;}#player-container-id .player-container,#player,#movie_player,.html5-video-player,.html5-video-container{width:100%!important;height:100%!important;max-width:100%!important;max-height:100%!important;margin:0!important;padding:0!important;}video{width:100%!important;height:100%!important;left:0!important;top:0!important;object-fit:contain!important;}';})();"
        } else {
            "(function(){window.__mochiInPip=false;window.__mochiInMini=false;window.__mochiInBg=false;var s=document.getElementById('mochi-pip-css');if(s)s.remove();window.dispatchEvent(new Event('resize'));})();"
        }
        playerWebView.evaluateJavascript(js, null)
    }

    private fun syncPlayerUiAfterPip() {
        if (isInPip() || playerState != PlayerState.EXPANDED) return
        val js = "(function(){window.__mochiInPip=false;window.__mochiInMini=false;window.__mochiInBg=false;" +
            "var v=document.querySelector('video');var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');if(!v)return;" +
            "if(!v.paused&&!v.ended){window.__mochiManualPause=false;if(mp&&mp.classList.contains('paused-mode')){v.dispatchEvent(new Event('play'));v.dispatchEvent(new Event('playing'));}" +
            "if(mp){mp.classList.remove('paused-mode');mp.classList.add('playing-mode');try{if(typeof mp.getPlayerState==='function'&&mp.getPlayerState()!==1&&typeof mp.playVideo==='function')mp.playVideo();}catch(e){}}" +
            "if(window.MochiBridge)window.MochiBridge.onMediaStateChanged(document.title||'MochiTube',true);}" +
            "else if(v.paused&&!v.ended){v.dispatchEvent(new Event('pause'));if(mp){mp.classList.remove('playing-mode');mp.classList.add('paused-mode');}" +
            "if(window.MochiBridge)window.MochiBridge.onMediaStateChanged(document.title||'MochiTube',false);}})();"
        playerWebView.evaluateJavascript(js, null)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pipBroadcast(action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(this, code, Intent(action).setPackage(packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun makePipParams(): PictureInPictureParams {
        val toggleIcon = if (isMediaPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (isMediaPlaying) "Tạm dừng" else "Phát"
        val actions = listOf(
            RemoteAction(Icon.createWithResource(this, android.R.drawable.ic_media_previous), "Trước", "Video trước", pipBroadcast(BackgroundPlayService.ACTION_PREV, 201)),
            RemoteAction(Icon.createWithResource(this, toggleIcon), toggleLabel, toggleLabel, pipBroadcast(BackgroundPlayService.ACTION_PLAY_PAUSE, 202)),
            RemoteAction(Icon.createWithResource(this, android.R.drawable.ic_media_next), "Tiếp", "Video tiếp theo", pipBroadcast(BackgroundPlayService.ACTION_NEXT, 203))
        )
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setAutoEnterEnabled(false)
            b.setSeamlessResizeEnabled(false)
        }
        return b.build()
    }

    private inner class Bridge(private val isPlayer: Boolean) {
        @JavascriptInterface
        fun openVideo(url: String) {
            if (url.startsWith("http")) runOnUiThread { openVideoInPlayer(url) }
        }

        @JavascriptInterface
        fun openLiveChat(videoId: String, playerBottomCss: Int) {
            if (!isPlayer || !LIVE_VIDEO_ID.matches(videoId)) return
            runOnUiThread { showLiveChat(videoId, playerBottomCss) }
        }

        @JavascriptInterface
        fun onVideoAspect(ratio: Float) {
            if (!isPlayer || ratio <= 0f) return
            runOnUiThread {
                currentVideoAspect = ratio.coerceIn(0.4f, 3.0f)
            }
        }

        @JavascriptInterface
        fun onPlayerReady(url: String) {
            if (!isPlayer) return
            runOnUiThread {
                if (!waitingPlayerReveal) return@runOnUiThread
                val readyId = videoIdFromUrl(url)
                if (pendingVideoId.isEmpty() || readyId == null || readyId == pendingVideoId) {
                    probePlayerPage()
                }
            }
        }

        @JavascriptInterface
        fun onSponsorSkipped(category: String) {
            if (!isPlayer) return
            runOnUiThread {
                val msg = when (category) {
                    "selfpromo" -> "⚡ Đã bỏ qua đoạn tự quảng bá"
                    "interaction" -> "⚡ Đã bỏ qua đoạn nhắc tương tác"
                    else -> "⚡ Đã bỏ qua đoạn tài trợ"
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun onVideoEnded() {
            if (!isPlayer) return
            runOnUiThread {
                if (sleepEndOfVideo) triggerSleepTimer()
            }
        }

        @JavascriptInterface
        fun openBrowseFromPlayer(url: String) {
            if (!isPlayer || !url.startsWith("http")) return
            runOnUiThread { openBrowseUrlFromPlayer(url) }
        }

        @JavascriptInterface
        fun onPlayerEscapedToBrowse(url: String) {
            if (!isPlayer || !url.startsWith("http") || isEmptyResultsUrl(url)) return
            runOnUiThread {
                val savedWatch = currentWatchUrl
                openBrowseUrlFromPlayer(url)
                if (hasActiveVideo() && isWatchLikeUrl(savedWatch)) {
                    playerWebView.post {
                        if (!isFinishing && !isDestroyed && hasActiveVideo()) {
                            if (playerWebView.canGoBack()) {
                                playerWebView.goBack()
                            } else {
                                playerWebView.loadUrl(savedWatch)
                            }
                        }
                    }
                }
            }
        }

        @JavascriptInterface
        fun onUrlChanged(url: String) {
            if (!url.startsWith("http")) return
            runOnUiThread {
                if (isPlayer) {
                    if (isWatchLikeUrl(url)) {
                        currentWatchUrl = url
                        loadSponsorBlockForUrl(url)
                        loadDislikeForUrl(url)
                        val newVid = videoIdFromUrl(url) ?: ""
                        if (newVid.isNotEmpty() && liveChatPanel != null && newVid != liveChatVideoId) closeLiveChat()
                        if (newVid.isNotEmpty() && newVid != lastBgVideoId && (isInPip() || bgServiceRunning)) {
                            refreshPipAndNotification()
                        }
                        if (pendingNavUrl.isNotEmpty() && videoIdFromUrl(url) == videoIdFromUrl(pendingNavUrl)) {
                            cancelNavFallback()
                            applyPlayerScripts(playerWebView, force = true)
                        }
                    } else if (hasActiveVideo() && isBrowseRoute(url)) {
                        val savedWatch = currentWatchUrl
                        openBrowseUrlFromPlayer(url)
                        if (isWatchLikeUrl(savedWatch)) {
                            playerWebView.post {
                                if (!isFinishing && !isDestroyed && hasActiveVideo()) {
                                    if (playerWebView.canGoBack()) {
                                        playerWebView.goBack()
                                    } else {
                                        playerWebView.loadUrl(savedWatch)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (isWatchLikeUrl(url)) {
                        interceptBrowseWatch(url)
                    } else {
                        syncBrowseChrome(url)
                    }
                }
            }
        }

        @JavascriptInterface
        fun onMediaStateChanged(title: String, playing: Boolean) {
            if (!isPlayer || !hasActiveVideo()) return
            runOnUiThread {
                val curPlayerUrl = playerWebView.url.orEmpty()
                if (curPlayerUrl.isNotEmpty() && !isWatchLikeUrl(curPlayerUrl)) return@runOnUiThread
                val cleaned = title.replace(" - YouTube", "").trim()
                val changed = (cleaned.isNotEmpty() && cleaned != currentTitle) || playing != isMediaPlaying
                if (cleaned.isNotEmpty()) currentTitle = cleaned
                isMediaPlaying = playing
                updateMiniBarUi()
                if (changed && (isInPip() || bgServiceRunning)) refreshPipAndNotification()
            }
        }
    }

    private fun injectEarlyShield(view: WebView?) {
        val js = "(function(){" +
            "var us=document.getElementById('mochi-unmute-css');" +
            "if(!us){us=document.createElement('style');us.id='mochi-unmute-css';(document.head||document.documentElement).appendChild(us);}" +
            "if(!us.textContent)us.textContent='.ytp-unmute,.ytp-unmute-inner,.ytp-unmute-text,.ytp-unmute-icon,ytm-unmute-button,.ytm-unmute-button,#player-container-id button[aria-label*=\"bật tiếng\" i],#player-container-id button[aria-label*=\"Unmute\" i]{opacity:0!important;visibility:hidden!important;pointer-events:none!important;position:fixed!important;left:-9999px!important;width:0!important;height:0!important;}';" +
            "var wf=document.getElementById('mochi-watch-fix-css');" +
            "if(!wf){wf=document.createElement('style');wf.id='mochi-watch-fix-css';(document.head||document.documentElement).appendChild(wf);}" +
            "if(!wf.textContent)wf.textContent='ytm-related-chip-cloud-renderer,.related-chips-slot-wrapper,ytm-feed-filter-chip-bar-renderer,ytm-chip-cloud-renderer,chip-bar-view-model,ytm-chip-bar-view-model,.feed-filter-chip-bar-renderer,.chip-bar-wrapper,.chip-bar-container{position:static!important;top:auto!important;}';" +
            "try{var lv=localStorage.getItem('yt-player-volume');if(lv&&lv.indexOf('\"muted\":true')!==-1)localStorage.setItem('yt-player-volume',lv.replace(/\"muted\":true/g,'\"muted\":false'));}catch(e){}" +
            "try{var sv=sessionStorage.getItem('yt-player-volume');if(sv&&sv.indexOf('\"muted\":true')!==-1)sessionStorage.setItem('yt-player-volume',sv.replace(/\"muted\":true/g,'\"muted\":false'));}catch(e){}" +
            "window.__mochiUnmuteUntil=Date.now()+5000;" +
            "if(window.__mochiShieldReady)return;window.__mochiShieldReady=true;" +
            "try{Object.defineProperty(document,'hidden',{get:function(){return false;},configurable:true});" +
            "Object.defineProperty(document,'visibilityState',{get:function(){return 'visible';},configurable:true});" +
            "Object.defineProperty(document,'webkitHidden',{get:function(){return false;},configurable:true});" +
            "Object.defineProperty(document,'webkitVisibilityState',{get:function(){return 'visible';},configurable:true});" +
            "document.hasFocus=function(){return true;};}catch(e){}" +
            "['visibilitychange','webkitvisibilitychange','pagehide','freeze','blur'].forEach(function(ev){" +
            "window.addEventListener(ev,function(e){e.stopImmediatePropagation();},true);" +
            "document.addEventListener(ev,function(e){e.stopImmediatePropagation();},true);});" +
            "var origPause=HTMLMediaElement.prototype.pause;window.__mochiOrigPause=origPause;" +
            "HTMLMediaElement.prototype.pause=function(){if((window.__mochiInBg||window.__mochiInPip||window.__mochiInMini)&&!window.__mochiManualPause)return;return origPause.apply(this,arguments);};})();"
        view?.evaluateJavascript(js, null)
    }

    private fun applyBrowseScripts(view: WebView?, force: Boolean = false) {
        val url = view?.url ?: activeBrowseUrl
        if (!url.contains("youtube.com", ignoreCase = true)) return
        if (!force && url == lastBrowseInjectedUrl) return
        lastBrowseInjectedUrl = url
        view?.evaluateJavascript(
            AdBlockScripts.buildInjectedJs(
                AppPrefs.isAdBlockEnabled(this),
                AppPrefs.isHideShorts(this),
                currentMode,
                currentTheme,
                browseTopPadDp(),
                AppPrefs.isHideEndScreenEnabled(this)
            ),
            null
        )
        val active = hasActiveVideo()
        val hookJs = "(function(){window.__mochiPlayerActive=$active;" +
            "if(window.__mochiBrowseClickHook)return;window.__mochiBrowseClickHook=true;" +
            "document.addEventListener('click',function(e){" +
            "var t=e.target;if(!t||!t.closest)return;" +
            "if(t.closest('button,ytm-menu-renderer,.menu-button,a[href*=\"/@\"],a[href*=\"/channel/\"],a[href*=\"/shorts\"]'))return;" +
            "var a=t.closest('a[href*=\"/watch\"],a[href*=\"/live/\"]');" +
            "if(!a){var card=t.closest('ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,ytm-media-item');if(card)a=card.querySelector('a[href*=\"/watch\"],a[href*=\"/live/\"]');}" +
            "if(a&&a.href&&(a.href.indexOf('/watch')!==-1||a.href.indexOf('/live/')!==-1)){e.preventDefault();e.stopImmediatePropagation();if(window.MochiBridge)window.MochiBridge.openVideo(a.href);}},true);" +
            "document.addEventListener('play',function(e){if(window.__mochiPlayerActive&&location.pathname.indexOf('/shorts')===-1&&e.target&&e.target.tagName==='VIDEO'){e.target.pause();}},true);})();"
        view?.evaluateJavascript(hookJs, null)
    }

    private fun applyPlayerScripts(view: WebView?, force: Boolean = false) {
        val url = view?.url ?: currentWatchUrl
        if (!url.contains("youtube.com", ignoreCase = true)) return
        injectEarlyShield(view)
        if (!force && url == lastPlayerInjectedUrl) return
        lastPlayerInjectedUrl = url
        view?.evaluateJavascript(
            AdBlockScripts.buildInjectedJs(
                AppPrefs.isAdBlockEnabled(this),
                AppPrefs.isHideShorts(this),
                currentMode,
                currentTheme,
                0,
                AppPrefs.isHideEndScreenEnabled(this)
            ),
            null
        )
        val preferHd = AppPrefs.isPreferHdEnabled(this)
        val sbEnabled = AppPrefs.isSponsorBlockEnabled(this)
        val showDislike = AppPrefs.isShowDislikeEnabled(this)
        val autoLoop = AppPrefs.isAutoLoopEnabled(this)
        val stableVol = AppPrefs.isStableVolumeEnabled(this)
        val defaultSpeedStr = String.format(Locale.US, "%.2f", AppPrefs.getDefaultSpeed(this))
        val boostGainStr = String.format(Locale.US, "%.2f", AppPrefs.getVolumeBoostPercent(this) / 100.0)
        if (isWatchLikeUrl(url)) {
            loadSponsorBlockForUrl(url)
            loadDislikeForUrl(url)
        }
        val bridgeJs = buildString {
            append(
                "(function(){" +
                "window.__mochiIsPlayer=true;" +
                "window.__mochiPreferHd=$preferHd;" +
                "window.__mochiSbEnabled=$sbEnabled;" +
                "window.__mochiDislikeEnabled=$showDislike;" +
                "window.__mochiAutoLoop=$autoLoop;" +
                "window.__mochiStableVol=$stableVol;" +
                "window.__mochiDefaultSpeed=$defaultSpeedStr;" +
                "window.__mochiBoostGain=$boostGainStr;" +
                "window.__mochiSleepEnd=$sleepEndOfVideo;" +
                "window.__mochiUnmuteUntil=Date.now()+4500;" +
                "window.__mochiReadySentFor='';" +
                "if((window.scrollY||0)<=90){window.__mochiUserScrolled=false;window.scrollTo(0,0);}" +
                "if(!window.__mochiPlayerBrowseHook){window.__mochiPlayerBrowseHook=true;" +
                "var isPlayerBrowsePath=function(u){try{var pu=new URL(u,location.href);var p=pu.pathname||'';if(p.indexOf('/results')===0&&!pu.searchParams.get('search_query')&&!pu.searchParams.get('q'))return false;if(p.indexOf('/watch')===0||p.indexOf('/live/')===0)return false;return p.indexOf('/@')===0||p.indexOf('/channel/')===0||p.indexOf('/c/')===0||p.indexOf('/user/')===0||p.indexOf('/results')===0||p.indexOf('/feed/')===0||p.indexOf('/playlist')===0||p.indexOf('/shorts')===0;}catch(e){return false;}};" +
                "var closeSheets=function(){try{document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',code:'Escape',keyCode:27,bubbles:true}));var bds=document.querySelectorAll('tp-yt-iron-overlay-backdrop,.bottom-sheet-backdrop,.dialog-backdrop,[class*=\"scrim\"],[class*=\"backdrop\"]');for(var bi=0;bi<bds.length;bi++){if(bds[bi].offsetHeight>0){try{bds[bi].click();}catch(e){}}}}catch(e){}};" +
                "var routeBrowse=function(u,e){if(e){e.preventDefault();e.stopImmediatePropagation();}closeSheets();if(window.MochiBridge&&window.MochiBridge.openBrowseFromPlayer){window.MochiBridge.openBrowseFromPlayer(u);}};" +
                "var getSingleChannelUrl=function(){" +
                "try{var ow=document.querySelector('ytm-slim-owner-renderer,ytm-slim-video-metadata-section-renderer');" +
                "if(ow){var oa=ow.querySelector('a[href*=\"/@\"],a[href*=\"/channel/\"],a[href*=\"/c/\"],a[href*=\"/user/\"]');if(oa&&oa.href&&isPlayerBrowsePath(oa.href))return oa.href;}" +
                "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
                "var resp=null;try{if(mp&&typeof mp.getPlayerResponse==='function')resp=mp.getPlayerResponse();}catch(e){}" +
                "if(!resp)resp=window.ytInitialPlayerResponse;" +
                "var cid=resp&&resp.videoDetails&&resp.videoDetails.channelId;" +
                "if(cid&&cid.length>=6)return 'https://m.youtube.com/channel/'+cid;" +
                "if(ow){var hm=(ow.textContent||'').match(/@([A-Za-z0-9._-]{2,})/);if(hm)return 'https://m.youtube.com/@'+hm[1];}" +
                "}catch(e){}return '';};" +
                "document.addEventListener('click',function(e){" +
                "var t=e.target;if(!t||!t.closest)return;" +
                "if(t.closest('#player-container-id,yt-subscribe-button-view-model,ytm-subscribe-button-renderer,like-button-view-model,dislike-button-view-model'))return;" +
                "var a=t.closest('a[href]');" +
                "if(a&&a.href&&isPlayerBrowsePath(a.href)){routeBrowse(a.href,e);return;}" +
                "var item=t.closest('yt-list-item-view-model,ytm-bottom-sheet-renderer [role=\"menuitem\"],bottom-sheet-layout [role=\"button\"],yt-sheet-view-model [role=\"listitem\"]');" +
                "if(item){var ia=item.querySelector('a[href]');if(ia&&ia.href&&isPlayerBrowsePath(ia.href)){routeBrowse(ia.href,e);return;}" +
                "var txt=(item.textContent||'');var hm=txt.match(/@([A-Za-z0-9._-]{2,})/);if(hm){routeBrowse('https://m.youtube.com/@'+hm[1],e);return;}}" +
                "var inMeta=t.closest('ytm-slim-owner-renderer,ytm-slim-video-metadata-section-renderer,ytm-watch-metadata');" +
                "if(inMeta&&!t.closest('ytm-slim-video-action-bar-renderer,.mochi-actions-bar,.mochi-actions-bar-wrap,ytm-comment-renderer,ytm-comment-view-model,ytm-engagement-panel-section-list-renderer')){" +
                "var onAvatar=t.closest('yt-avatar-shape,ytm-profile-icon,.slim-owner-icon-and-title,.slim-owner-profile-icon,.slim-owner-bylines,ytm-slim-owner-renderer img,ytm-slim-video-metadata-section-renderer img,[class*=\"owner-avatar\"],[class*=\"channel-avatar\"]');" +
                "var ownerBtn=t.closest('button,[role=\"button\"]');" +
                "if(!onAvatar&&ownerBtn&&inMeta.contains(ownerBtn)&&ownerBtn.querySelector('img,yt-avatar-shape'))onAvatar=ownerBtn;" +
                "if(onAvatar){" +
                "var isMulti=!!t.closest('yt-avatar-stack-view-model,[class*=\"avatar-stack\"]')||(inMeta.querySelectorAll('yt-avatar-stack-view-model,ytm-slim-owner-renderer img').length>1)||/@[A-Za-z0-9._-]+\\s+(và|and|및|&)\\s+@/i.test(inMeta.textContent||'');" +
                "if(!isMulti){var chUrl=getSingleChannelUrl();if(chUrl){routeBrowse(chUrl,e);return;}}" +
                "}}" +
                "},true);" +
                "window.addEventListener('yt-navigate-start',function(e){" +
                "try{var d=e&&e.detail;var ep=d&&(d.endpoint||d);var url=(ep&&ep.commandMetadata&&ep.commandMetadata.webCommandMetadata&&ep.commandMetadata.webCommandMetadata.url)||(d&&d.url)||'';" +
                "if(url&&isPlayerBrowsePath(url)){var abs=new URL(url,location.href).href;routeBrowse(abs,e);}}catch(err){}" +
                "},true);}"
            )
            append(
                "var fmtVote=function(n){" +
            "if(!n||n<=0)return '';" +
            "if(n<1000)return String(n);" +
            "if(n<10000)return (n/1000).toFixed(1).replace('.0','')+'N';" +
            "if(n<1000000)return Math.floor(n/1000)+'N';" +
            "if(n<10000000)return (n/1000000).toFixed(1).replace('.0','')+'Tr';" +
            "return Math.floor(n/1000000)+'Tr';};" +
            "var renderDislike=function(){" +
            "if(!window.__mochiDislikeEnabled)return;" +
            "var rKey=location.href+'|'+(window.__mochiLikeText||'')+'|'+(window.__mochiDislikeText||'');" +
            "var existingD=document.querySelector('.mochi-dislike-count');" +
            "if(window.__mochiLastDislikeKey===rKey&&existingD&&existingD.isConnected)return;" +
            "var isWatchBtn=function(b){return b&&!b.closest('ytm-comment-renderer,ytm-engagement-panel-section-list-renderer,#player-container-id');};" +
            "var dBtn=null;" +
            "var dList=document.querySelectorAll('dislike-button-view-model button,button[aria-label*=\"không thích\" i],button[aria-label*=\"Dislike\" i],button[aria-label*=\"싫어요\" i]');" +
            "for(var di=0;di<dList.length;di++){if(isWatchBtn(dList[di])){dBtn=dList[di];break;}}" +
            "var lBtn=null;" +
            "var lList=document.querySelectorAll('like-button-view-model button,ytm-segmented-like-dislike-button-renderer button,toggle-button-view-model button,button[aria-label*=\"Thích\" i],button[aria-label*=\"like\" i],button[aria-label*=\"좋아요\" i]');" +
            "for(var li=0;li<lList.length;li++){" +
            "var lb=lList[li];if(!isWatchBtn(lb)||lb===dBtn)continue;" +
            "var al=(lb.getAttribute('aria-label')||'').toLowerCase();" +
            "if(al.indexOf('dislike')!==-1||al.indexOf('không thích')!==-1||al.indexOf('싫어요')!==-1)continue;" +
            "if(lb.closest('like-button-view-model')||al.indexOf('thích')!==-1||al.indexOf('like')!==-1||al.indexOf('좋아요')!==-1){lBtn=lb;break;}}" +
            "if(!dBtn&&!lBtn)return;" +
            "var likeTxt='';" +
            "if(lBtn){" +
            "var rawClone=lBtn.cloneNode(true);" +
            "rawClone.querySelectorAll('.mochi-vote-count').forEach(function(x){x.remove();});" +
            "var nativeTxt=(rawClone.textContent||'').trim();" +
            "if(!nativeTxt){" +
            "var lal=lBtn.getAttribute('aria-label')||'';" +
            "var m=lal.match(/(\\d[\\d.,\\s]*)/);" +
            "if(m){var num=parseInt(m[1].replace(/[^\\d]/g,''),10);if(num>0)likeTxt=fmtVote(num);}" +
            "if(!likeTxt)likeTxt=window.__mochiLikeText||'';" +
            "}" +
            "lBtn.classList.add('mochi-vote-btn','mochi-like-half');" +
            "var lsp=lBtn.querySelector('.mochi-like-count');" +
            "if(likeTxt){if(!lsp){lsp=document.createElement('span');lsp.className='mochi-vote-count mochi-like-count';lBtn.appendChild(lsp);}if(lsp.textContent!==likeTxt)lsp.textContent=likeTxt;}" +
            "else if(lsp){lsp.remove();}" +
            "}" +
            "if(dBtn){" +
            "dBtn.classList.add('mochi-vote-btn','mochi-dislike-half');" +
            "var dTxt=window.__mochiDislikeText||'';" +
            "var dsp=dBtn.querySelector('.mochi-dislike-count');" +
            "if(dTxt){if(!dsp){dsp=document.createElement('span');dsp.className='mochi-vote-count mochi-dislike-count';dBtn.appendChild(dsp);}if(dsp.textContent!==dTxt)dsp.textContent=dTxt;}" +
            "else if(dsp){dsp.remove();}" +
            "}" +
            "if(lBtn&&dBtn){" +
            "var lca=lBtn.parentElement;" +
            "for(var h=0;h<6&&lca&&lca!==document.body;h++){if(lca.contains(dBtn))break;lca=lca.parentElement;}" +
            "if(lca&&lca.contains(dBtn)){" +
            "var directOf=function(root,el){var c=el;while(c&&c.parentElement&&c.parentElement!==root)c=c.parentElement;return c;};" +
            "var lWrap=directOf(lca,lBtn);var dWrap=directOf(lca,dBtn);" +
            "if(lWrap&&lWrap!==lBtn)lWrap.classList.add('mochi-like-wrap');" +
            "if(dWrap&&dWrap!==dBtn)dWrap.classList.add('mochi-dislike-wrap');" +
            "var bar=lca;" +
            "var btnCount=lca.querySelectorAll('button').length;" +
            "if(btnCount<=2&&lca.parentElement){" +
            "lca.classList.add('mochi-like-wrap');" +
            "bar=lca.parentElement;" +
            "}" +
            "var hasOwner=function(el){return !!el.querySelector('img,a[href*=\"/@\"],a[href*=\"/channel/\"],yt-avatar-shape,ytm-profile-icon');};" +
            "if(bar&&!hasOwner(bar)){" +
            "bar.classList.add('mochi-actions-bar');" +
            "var kids=bar.children;" +
            "for(var k=0;k<kids.length;k++){" +
            "var ch=kids[k];" +
            "if(ch.contains(lBtn)||ch.contains(dBtn))continue;" +
            "ch.classList.add('mochi-other-action');" +
            "var ob=ch.tagName==='BUTTON'?ch:ch.querySelector('button');if(ob)ob.classList.add('mochi-other-btn');" +
            "}" +
            "}" +
            "var row=bar;var actChild=bar;" +
            "for(var r=0;r<7&&row&&row!==document.body;r++){" +
            "if(hasOwner(row)){" +
            "row.classList.add('mochi-watch-action-row');" +
            "if(actChild===bar&&!hasOwner(bar)){" +
            "bar.classList.add('mochi-actions-bar');" +
            "}else if(actChild&&!hasOwner(actChild)){" +
            "actChild.classList.add('mochi-actions-bar-wrap');" +
            "}else{" +
            "row.style.setProperty('overflow-x','auto','important');" +
            "var firstAct=directOf(row,lBtn);" +
            "if(firstAct&&firstAct.parentElement===row){" +
            "var sib=firstAct.nextElementSibling;" +
            "while(sib){if(!sib.contains(dBtn)){sib.classList.add('mochi-other-action');var sb=sib.tagName==='BUTTON'?sib:sib.querySelector('button');if(sb)sb.classList.add('mochi-other-btn');}sib=sib.nextElementSibling;}" +
            "}" +
            "}" +
            "break;}" +
            "actChild=row;row=row.parentElement;}}}" +
            "if(document.querySelector('.mochi-dislike-count')||document.querySelector('.mochi-like-count')){window.__mochiLastDislikeKey=rKey;}" +
            "};" +
            "window.__mochiRenderDislike=renderDislike;"
            )
            append(
            "var applySpeedLoopBoost=function(v){" +
            "if(!v)v=document.querySelector('video');if(!v)return;" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "var isAd=mp&&(mp.classList.contains('ad-showing')||mp.classList.contains('ad-interrupting'));" +
            "v.loop=!!(window.__mochiAutoLoop&&!window.__mochiSleepEnd);" +
            "if(!isAd&&!window.__mochiHold2x){var ds=window.__mochiDefaultSpeed||1.0;if(Math.abs(v.playbackRate-ds)>0.02)v.playbackRate=ds;}" +
            "var g=window.__mochiBoostGain||1.0;" +
            "var sv=!!window.__mochiStableVol;" +
            "try{if(g>1.01||sv||v.__mochiGainNode){" +
            "if(!v.__mochiGainNode){var AC=window.AudioContext||window.webkitAudioContext;if(AC){var ctx=new AC();var src=ctx.createMediaElementSource(v);var comp=ctx.createDynamicsCompressor();var gn=ctx.createGain();src.connect(comp);comp.connect(gn);gn.connect(ctx.destination);v.__mochiAudioCtx=ctx;v.__mochiCompNode=comp;v.__mochiGainNode=gn;}}" +
            "if(v.__mochiCompNode){" +
            "if(sv){v.__mochiCompNode.threshold.value=-24;v.__mochiCompNode.knee.value=24;v.__mochiCompNode.ratio.value=8;v.__mochiCompNode.attack.value=0.004;v.__mochiCompNode.release.value=0.22;}" +
            "else{v.__mochiCompNode.threshold.value=-12;v.__mochiCompNode.knee.value=12;v.__mochiCompNode.ratio.value=(g>1.01?6:1);}" +
            "}" +
            "if(v.__mochiGainNode)v.__mochiGainNode.gain.value=(sv?Math.min(2.2,g*1.18):g);" +
            "if(v.__mochiAudioCtx&&v.__mochiAudioCtx.state==='suspended')v.__mochiAudioCtx.resume().catch(function(){});" +
            "}}catch(e){}};" +
            "window.__mochiApplySpeedLoopBoost=applySpeedLoopBoost;" +
            "var applyPreferHd=function(){" +
            "if(!window.__mochiPreferHd||window.__mochiAudioSaver)return;" +
            "if(window.__mochiHdDoneFor===location.href)return;" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "if(!mp||typeof mp.getAvailableQualityLevels!=='function')return;" +
            "try{var lv=mp.getAvailableQualityLevels();if(!lv||!lv.length)return;" +
            "var prefs=['hd1080','hd720','large'];var pick=null;" +
            "for(var i=0;i<prefs.length;i++){if(lv.indexOf(prefs[i])!==-1){pick=prefs[i];break;}}" +
            "if(pick){window.__mochiHdDoneFor=location.href;" +
            "if(typeof mp.setPlaybackQualityRange==='function')mp.setPlaybackQualityRange(pick,pick);" +
            "if(typeof mp.setPlaybackQuality==='function')mp.setPlaybackQuality(pick);}" +
            "}catch(e){}};" +
            "window.__mochiApplyHd=applyPreferHd;" +
            "var reportAspect=function(v){if(v&&v.videoWidth>0&&v.videoHeight>0&&window.MochiBridge){var r=v.videoWidth/v.videoHeight;if(Math.abs((window.__mochiLastRatio||0)-r)>0.02){window.__mochiLastRatio=r;window.MochiBridge.onVideoAspect(r);}}};" +
            "var unpinChips=function(){" +
            "var chips=document.querySelectorAll('ytm-related-chip-cloud-renderer,.related-chips-slot-wrapper,ytm-feed-filter-chip-bar-renderer,ytm-chip-cloud-renderer,chip-bar-view-model,ytm-chip-bar-view-model');" +
            "for(var i=0;i<chips.length;i++){" +
            "var el=chips[i];" +
            "if(el.__mochiUnpinned)continue;" +
            "el.__mochiUnpinned=true;" +
            "if(el.closest&&el.closest('ytm-engagement-panel-section-list-renderer,#player-container-id'))continue;" +
            "var cur=el;" +
            "for(var d=0;d<4&&cur&&cur!==document.body;d++){" +
            "var tag=(cur.tagName||'').toLowerCase();" +
            "if(tag==='ytm-watch'||tag==='ytm-single-column-watch-next-results-renderer'||tag==='ytm-section-list-renderer'||tag==='ytm-engagement-panel-section-list-renderer')break;" +
            "var pos=getComputedStyle(cur).position;" +
            "if(pos==='sticky'||pos==='fixed'){cur.style.setProperty('position','static','important');cur.style.setProperty('top','auto','important');}" +
            "cur=cur.parentElement;}}};" +
            "var forceUnmute=function(){" +
            "if(window.__mochiViewHidden&&!window.__mochiInBg&&!window.__mochiInPip)return true;" +
            "var v=document.querySelector('video');" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "var mpMuted=false;if(mp&&typeof mp.isMuted==='function'){try{mpMuted=!!mp.isMuted();}catch(e){}}" +
            "var needUnmute=(v&&(v.muted||v.volume===0))||mpMuted;" +
            "if(!needUnmute)return true;" +
            "var btn=document.querySelector('button.ytp-unmute,.ytp-unmute,ytm-unmute-button button,button.ytm-unmute-button,#player-container-id button[aria-label*=\"bật tiếng\" i],#player-container-id button[aria-label*=\"Unmute\" i]');" +
            "if(btn){try{btn.click();}catch(e){}}" +
            "try{if(mp&&typeof mp.unMute==='function')mp.unMute();if(mp&&typeof mp.setVolume==='function')mp.setVolume(100);}catch(e){}" +
            "if(v){v.muted=false;if(v.volume===0)v.volume=1;if(v.paused&&!window.__mochiManualPause)v.play().catch(function(){});}" +
            "return !!(v&&!v.muted&&v.volume>0);};" +
            "var notifyReady=function(){" +
            "if(window.__mochiViewHidden)return;" +
            "if(window.__mochiReadySentFor===location.href)return;" +
            "var pVid=window.__mochiPendingVid||'';" +
            "if(pVid&&location.href.indexOf(pVid)===-1)return;" +
            "var v=document.querySelector('video');" +
            "var curSrc=v?(v.currentSrc||v.src||''):'';" +
            "var srcChanged=!window.__mochiPrevSrc||(curSrc&&curSrc!==window.__mochiPrevSrc)||window.__mochiNavFinished;" +
            "if(v&&v.readyState>=1&&srcChanged){var rs=window.__mochiResume;if(rs&&location.href.indexOf(rs.vid)!==-1&&Date.now()-rs.at<60000&&rs.t>5&&v.currentTime<rs.t-3){try{v.currentTime=rs.t;}catch(e){}}window.__mochiResume=null;reportAspect(v);forceUnmute();window.__mochiReadySentFor=location.href;window.__mochiPrevSrc='';window.__mochiPendingVid='';if(window.MochiBridge)window.MochiBridge.onPlayerReady(location.href);}};" +
            "window.__mochiForceUnmute=forceUnmute;" +
            "window.__mochiNotifyReady=notifyReady;" +
            "window.__mochiReportAspect=reportAspect;" +
            "window.__mochiUnpinChips=unpinChips;"
            )
            append(
            "var getCurVid=function(){" +
            "try{var u=new URL(location.href);var v=u.searchParams.get('v');if(v&&v.length>=6)return v;" +
            "var lm=u.pathname.match(/\\/live\\/([A-Za-z0-9_-]{6,})/);if(lm)return lm[1];}catch(e){}" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "try{if(mp&&typeof mp.getVideoData==='function'){var vd=mp.getVideoData();if(vd&&vd.video_id)return vd.video_id;}}catch(e){}" +
            "return '';};" +
            "var syncWatchTopGap=function(){" +
            "var pc=document.getElementById('player-container-id')||document.querySelector('.player-container');" +
            "if(!pc)return;" +
            "var h=Math.round(pc.getBoundingClientRect().bottom);" +
            "if(h<80)return;" +
            "document.documentElement.style.setProperty('--mochi-player-bottom',h+'px');" +
            "if(!window.__mochiUserScrolled&&(window.scrollY||0)>0&&(window.scrollY||0)<=90){" +
            "window.scrollTo(0,0);" +
            "}" +
            "if((window.scrollY||0)>4||window.__mochiInMini||window.__mochiInPip)return;" +
            "var meta=document.querySelector('ytm-slim-video-metadata-section-renderer,ytm-watch-metadata');" +
            "if(!meta||meta.offsetHeight<20)return;" +
            "var box=meta.parentElement;" +
            "if(!box||box===document.body||box.contains(pc))box=meta;" +
            "var prop=box===meta?'margin-top':'padding-top';" +
            "var st=window.__mochiGap;" +
            "if(!st||st.box!==box||st.href!==location.href||Math.abs(st.h-h)>4){" +
            "if(st&&st.box&&st.box!==box)st.box.style.removeProperty(st.prop);" +
            "st=window.__mochiGap={box:box,prop:prop,href:location.href,h:h,base:(st&&st.box===box)?st.base:(parseFloat(getComputedStyle(box).getPropertyValue(prop))||0),pad:(st&&st.box===box)?st.pad:0,gain:1,tries:0,last:null,at:0};" +
            "}" +
            "var now=Date.now();" +
            "if(now-st.at<100)return;" +
            "var ov=h-meta.getBoundingClientRect().top;" +
            "if(st.last){var dp=st.pad-st.last.pad;if(Math.abs(dp)>=1){var g=(st.last.ov-ov)/dp;if(g>0.3&&g<4)st.gain=g;}st.last=null;}" +
            "if(Math.abs(ov)<2||st.tries>=6)return;" +
            "var next=Math.max(0,Math.min(120,Math.round(st.pad+ov/st.gain)));" +
            "if(next===st.pad)return;" +
            "st.last={pad:st.pad,ov:ov};st.pad=next;st.tries++;st.at=now;" +
            "if(next>0)box.style.setProperty(prop,(st.base+next)+'px','important');else box.style.removeProperty(prop);" +
            "setTimeout(syncWatchTopGap,130);" +
            "};" +
            "window.__mochiSyncWatchTopGap=syncWatchTopGap;" +
            "var syncLiveChat=function(){" +
            "var vid=getCurVid();" +
            "if(!vid){var oc=document.getElementById('mochi-livechat-card');if(oc)oc.remove();return;}" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "var resp=null;try{if(mp&&typeof mp.getPlayerResponse==='function')resp=mp.getPlayerResponse();}catch(e){}" +
            "if(!resp)resp=window.ytInitialPlayerResponse;" +
            "var vd=resp&&resp.videoDetails;" +
            "var ncEl=document.querySelector('ytm-live-chat-entry-point-renderer,.live-chat-entry-point');" +
            "var hasNativeChat=!!(ncEl&&ncEl.offsetHeight>24);" +
            "var anchor=document.querySelector('ytm-slim-video-metadata-section-renderer,ytm-watch-metadata');" +
            "var metaTxt=anchor?(anchor.textContent||''):'';" +
            "var hasWatching=/[0-9][0-9.,]*\\s*(N|Tr|K|M|B)?\\s*(người đang xem|watching now|명 시청 중)/i.test(metaTxt);" +
            "var isLive=!!(vd&&(!vd.videoId||vd.videoId===vid)&&(vd.isLive||vd.isUpcoming))||hasWatching;" +
            "var card=document.getElementById('mochi-livechat-card');" +
            "if(!isLive||hasNativeChat){if(card)card.remove();return;}" +
            "if(card&&card.getAttribute('data-vid')===vid&&card.isConnected)return;" +
            "if(!anchor||!anchor.parentElement)return;" +
            "if(!card){" +
            "card=document.createElement('div');card.id='mochi-livechat-card';" +
            "var mk=function(tag,cls,txt,par){var e=document.createElement(tag);if(cls)e.className=cls;if(txt)e.textContent=txt;par.appendChild(e);return e;};" +
            "var lf=mk('div','mlc-left','',card);mk('span','mlc-dot','',lf);" +
            "var tx=mk('div','','',lf);mk('div','mlc-title','Trò chuyện trực tiếp',tx);mk('div','mlc-sub','Xem bình luận livestream',tx);" +
            "mk('span','mlc-btn','Mở chat',card);" +
            "card.addEventListener('click',function(e){" +
            "e.preventDefault();e.stopPropagation();" +
            "var curVid=card.getAttribute('data-vid')||'';" +
            "var pcb=document.getElementById('player-container-id')||document.querySelector('.player-container');" +
            "var bot=pcb?Math.round(pcb.getBoundingClientRect().bottom):0;" +
            "if(curVid&&window.MochiBridge&&window.MochiBridge.openLiveChat)window.MochiBridge.openLiveChat(curVid,bot);" +
            "});}" +
            "card.setAttribute('data-vid',vid);" +
            "anchor.parentElement.insertBefore(card,anchor.nextSibling);" +
            "};" +
            "window.__mochiSyncLiveChat=syncLiveChat;" +
            "var syncPanelTop=function(){" +
            "syncWatchTopGap();" +
            "var pc=document.getElementById('player-container-id')||document.querySelector('.player-container');" +
            "if(!pc)return;" +
            "var h=Math.round(pc.getBoundingClientRect().bottom);" +
            "if(h<80)return;" +
            "document.documentElement.style.setProperty('--mochi-player-bottom',h+'px');" +
            "var panels=document.querySelectorAll('ytm-engagement-panel,ytm-engagement-panel-section-list-renderer,.engagement-panel-container');" +
            "for(var i=0;i<panels.length;i++){" +
            "var p=panels[i];" +
            "if(p.offsetHeight<100)continue;" +
            "var hasClose=!!p.querySelector('button[aria-label*=\"Đóng\" i],button[aria-label*=\"Close\" i],ytm-engagement-panel-title-header-renderer');" +
            "if(!hasClose)continue;" +
            "var pr=p.getBoundingClientRect();" +
            "if(pr.top<0||pr.top>=window.innerHeight-60)continue;" +
            "var cur=p;" +
            "for(var d=0;d<4&&cur&&cur!==document.body;d++){" +
            "if(cur.querySelector&&cur.querySelector('#player-container-id,ytm-slim-video-metadata-section-renderer,ytm-single-column-watch-next-results-renderer'))break;" +
            "var cs=getComputedStyle(cur);" +
            "if(cs.display!=='none'&&cs.visibility!=='hidden'&&(cs.position==='fixed'||cs.position==='absolute')){" +
            "var r=cur.getBoundingClientRect();" +
            "var gap=Math.round(r.top-h);" +
            "if(gap>2&&gap<220){" +
            "cur.style.setProperty('top',h+'px','important');" +
            "cur.style.setProperty('bottom','0px','important');" +
            "cur.style.setProperty('height','calc(100% - '+h+'px)','important');" +
            "cur.style.setProperty('max-height','calc(100% - '+h+'px)','important');" +
            "}}cur=cur.parentElement;}}};" +
            "window.__mochiSyncPanelTop=syncPanelTop;"
            )
            append(
            "var parseSbSpec=function(){" +
            "if(window.__mochiSbSpecHref===location.href&&window.__mochiSbBest)return window.__mochiSbBest;" +
            "var mp=document.getElementById('movie_player')||document.querySelector('.html5-video-player');" +
            "var resp=null;try{if(mp&&typeof mp.getPlayerResponse==='function')resp=mp.getPlayerResponse();}catch(e){}" +
            "if(!resp)resp=window.ytInitialPlayerResponse;" +
            "var spec=resp&&resp.storyboards&&resp.storyboards.playerStoryboardSpecRenderer&&resp.storyboards.playerStoryboardSpecRenderer.spec;" +
            "if(!spec||typeof spec!=='string')return null;" +
            "var parts=spec.split('|');if(parts.length<2)return null;" +
            "var base=parts[0];var best=null;" +
            "for(var i=1;i<parts.length;i++){" +
            "var f=parts[i].split('#');if(f.length<8)continue;" +
            "var w=parseInt(f[0],10)||0,h=parseInt(f[1],10)||0,cnt=parseInt(f[2],10)||0,cols=parseInt(f[3],10)||0,rows=parseInt(f[4],10)||0,itv=parseInt(f[5],10)||0;" +
            "var nm=f[6]||'',sigh=f[7]||'';" +
            "if(w>0&&h>0&&cols>0&&rows>0&&(!best||(w*h)>=(best.w*best.h))){" +
            "best={base:base,level:i-1,w:w,h:h,count:cnt,cols:cols,rows:rows,interval:itv,name:nm,sigh:sigh};}}" +
            "if(best){window.__mochiSbSpecHref=location.href;window.__mochiSbBest=best;}" +
            "return best;};" +
            "var fmtSec=function(s){s=Math.max(0,Math.floor(s||0));var h=Math.floor(s/3600),m=Math.floor((s%3600)/60),sc=s%60;var p=function(x){return x<10?'0'+x:String(x);};return h>0?(h+':'+p(m)+':'+p(sc)):(m+':'+p(sc));};" +
            "var hideHdScrub=function(){var wr=document.getElementById('mochi-hd-scrub-wrap');if(wr)wr.classList.remove('mochi-scrub-on');document.querySelectorAll('.mochi-sb-muted').forEach(function(e){e.classList.remove('mochi-sb-muted');});};" +
            "var updateHdScrub=function(){" +
            "if(!window.__mochiTouchActive||window.__mochiInMini||window.__mochiInPip||window.__mochiInBg){hideHdScrub();return;}" +
            "var pc=document.getElementById('player-container-id')||document.getElementById('movie_player')||document.querySelector('.player-container');" +
            "if(!pc)return;" +
            "var sbNodes=pc.querySelectorAll('[style*=\"i.ytimg.com/sb/\"],img[src*=\"i.ytimg.com/sb/\"]');" +
            "var activeSb=null;" +
            "for(var i=0;i<sbNodes.length;i++){" +
            "var n=sbNodes[i];if(n.offsetWidth<=80||n.offsetHeight<=45)continue;" +
            "var vis=true,p=n;" +
            "while(p&&p!==pc){var cs=getComputedStyle(p);if(cs.display==='none'||(!p.classList.contains('mochi-sb-muted')&&(cs.visibility==='hidden'||parseFloat(cs.opacity)<0.05))){vis=false;break;}p=p.parentElement;}" +
            "if(vis){activeSb=n;break;}}" +
            "if(!activeSb){hideHdScrub();return;}" +
            "var best=parseSbSpec();if(!best)return;" +
            "var v=document.querySelector('video');var dur=(v&&isFinite(v.duration)&&v.duration>0)?v.duration:0;" +
            "if(dur<=0)return;" +
            "activeSb.classList.add('mochi-sb-muted');" +
            "var pct=-1;" +
            "var bar=pc.querySelector('.progress-bar-line,.ytp-progress-bar,[role=\"slider\"]');" +
            "var dot=pc.querySelector('.progress-bar-playhead,.progress-bar-playhead-dot,.ytp-scrubber-button');" +
            "var played=pc.querySelector('.progress-bar-played,.ytp-play-progress');" +
            "if(bar){var br=bar.getBoundingClientRect();if(br.width>40){" +
            "if(dot){var dr=dot.getBoundingClientRect();if(dr.width>0)pct=(dr.left+dr.width/2-br.left)/br.width;}" +
            "if(pct<0&&played){var pr=played.getBoundingClientRect();pct=pr.width/br.width;}}}" +
            "var sec=-1;" +
            "var sl=pc.querySelector('[role=\"slider\"][aria-valuenow]');" +
            "if(sl){var av=parseFloat(sl.getAttribute('aria-valuenow'));if(isFinite(av)&&av>=0&&av<=dur+1)sec=av;}" +
            "if(pct<0&&sec>=0)pct=sec/dur;" +
            "if(pct<0)pct=(v.currentTime||0)/dur;" +
            "pct=Math.max(0,Math.min(1,pct));" +
            "if(sec<0)sec=pct*dur;" +
            "var itv=best.interval>0?best.interval:((dur*1000)/Math.max(1,best.count));" +
            "var idx=Math.max(0,Math.min(Math.max(0,best.count-1),Math.floor((sec*1000)/Math.max(1,itv))));" +
            "var per=best.cols*best.rows;var sIdx=Math.floor(idx/per);var rem=idx%per;" +
            "var col=rem%best.cols,row=Math.floor(rem/best.cols);" +
            "var mkUrl=function(si){var u=best.base.replace('$'+'L',String(best.level)).replace('$'+'N',best.name.replace('$'+'M',String(si)));if(best.sigh&&u.indexOf('sigh=')===-1)u+=(u.indexOf('?')===-1?'?':'&')+'sigh='+encodeURIComponent(best.sigh);return u;};" +
            "var url=mkUrl(sIdx);" +
            "if(window.__mochiSbPreIdx!==sIdx+1){window.__mochiSbPreIdx=sIdx+1;try{var pi=new Image();pi.src=mkUrl(sIdx+1);}catch(e){}}" +
            "var wr=document.getElementById('mochi-hd-scrub-wrap');" +
            "if(!wr){wr=document.createElement('div');wr.id='mochi-hd-scrub-wrap';var sc=document.createElement('div');sc.id='mochi-hd-scrub-card';var stm=document.createElement('span');stm.id='mochi-hd-scrub-time';sc.appendChild(stm);wr.appendChild(sc);pc.appendChild(wr);}" +
            "else if(wr.parentElement!==pc){pc.appendChild(wr);}" +
            "var card=document.getElementById('mochi-hd-scrub-card');var tm=document.getElementById('mochi-hd-scrub-time');" +
            "var pcW=pc.clientWidth||window.innerWidth;var isWide=pcW>520;" +
            "var cw=isWide?232:184,ch=isWide?130:104;" +
            "var leftPx=Math.max(12,Math.min(pcW-cw-12,Math.round(pct*pcW-cw/2)));" +
            "card.style.setProperty('width',cw+'px','important');" +
            "card.style.setProperty('height',ch+'px','important');" +
            "card.style.setProperty('bottom',(isWide?66:50)+'px','important');" +
            "card.style.setProperty('left',leftPx+'px','important');" +
            "card.style.backgroundImage='url(\"'+url+'\")';" +
            "card.style.backgroundSize=(best.cols*cw)+'px '+(best.rows*ch)+'px';" +
            "card.style.backgroundPosition=(-col*cw)+'px '+(-row*ch)+'px';" +
            "if(tm)tm.textContent=fmtSec(sec);" +
            "wr.classList.add('mochi-scrub-on');};" +
            "window.__mochiUpdateHdScrub=updateHdScrub;" +
            "window.__mochiHideHdScrub=hideHdScrub;"
            )
            append(
            "if(window.__mochiUnmuteTimer){clearInterval(window.__mochiUnmuteTimer);window.__mochiUnmuteTimer=0;}" +
            "window.__mochiUnmuteTimer=setInterval(function(){" +
            "var ok=window.__mochiForceUnmute();window.__mochiNotifyReady();" +
            "if((ok&&window.__mochiReadySentFor===location.href)||Date.now()>(window.__mochiUnmuteUntil||0)){" +
            "clearInterval(window.__mochiUnmuteTimer);window.__mochiUnmuteTimer=0;}},280);" +
            "if(!window.__mochiMediaBridgeReady){window.__mochiMediaBridgeReady=true;" +
            "window.addEventListener('yt-navigate-finish',function(){window.__mochiNavFinished=true;window.__mochiUserScrolled=false;window.__mochiLastDislikeKey='';window.__mochiSbSpecHref='';window.__mochiSbBest=null;if(window.__mochiHideHdScrub)window.__mochiHideHdScrub();if(window.__mochiUnpinChips)window.__mochiUnpinChips();if(window.__mochiSyncPanelTop)window.__mochiSyncPanelTop();if(window.__mochiSyncLiveChat)window.__mochiSyncLiveChat();if(window.__mochiRenderDislike)window.__mochiRenderDislike();if(window.__mochiApplySpeedLoopBoost)window.__mochiApplySpeedLoopBoost();if(window.__mochiNotifyReady)window.__mochiNotifyReady();});" +
            "window.addEventListener('scroll',function(){if(!window.__mochiUserScrolled&&(window.scrollY||0)>0&&(window.scrollY||0)<=90){window.scrollTo(0,0);}},{passive:true});" +
            "window.addEventListener('resize',function(){if(window.__mochiSyncPanelTop)window.__mochiSyncPanelTop();});" +
            "var scrubRaf=0;" +
            "var schedScrub=function(){if(scrubRaf||!window.__mochiTouchActive)return;scrubRaf=requestAnimationFrame(function(){scrubRaf=0;if(window.__mochiUpdateHdScrub)window.__mochiUpdateHdScrub();});};" +
            "document.addEventListener('touchstart',function(){window.__mochiTouchActive=true;},{passive:true,capture:true});" +
            "document.addEventListener('pointerdown',function(){window.__mochiTouchActive=true;},{passive:true,capture:true});" +
            "document.addEventListener('touchmove',function(){window.__mochiTouchActive=true;window.__mochiUserScrolled=true;schedScrub();},{passive:true,capture:true});" +
            "document.addEventListener('pointermove',function(){if(window.__mochiTouchActive)schedScrub();},{passive:true,capture:true});" +
            "document.addEventListener('touchend',function(){window.__mochiTouchActive=false;if(window.__mochiHideHdScrub)window.__mochiHideHdScrub();},{passive:true,capture:true});" +
            "document.addEventListener('pointerup',function(){window.__mochiTouchActive=false;if(window.__mochiHideHdScrub)window.__mochiHideHdScrub();},{passive:true,capture:true});" +
            "document.addEventListener('touchcancel',function(){window.__mochiTouchActive=false;if(window.__mochiHideHdScrub)window.__mochiHideHdScrub();},{passive:true,capture:true});" +
            "document.addEventListener('click',function(){if(window.__mochiSyncPanelTop){setTimeout(window.__mochiSyncPanelTop,90);setTimeout(window.__mochiSyncPanelTop,320);}},true);" +
            "try{var moTimer=0;var mo=new MutationObserver(function(){if(window.__mochiTouchActive)schedScrub();if(moTimer)return;moTimer=setTimeout(function(){moTimer=0;if(window.__mochiSyncPanelTop)window.__mochiSyncPanelTop();if(window.__mochiSyncLiveChat)window.__mochiSyncLiveChat();if(window.__mochiRenderDislike)window.__mochiRenderDislike();},260);});" +
            "if(document.body)mo.observe(document.body,{childList:true,subtree:true});}catch(e){}" +
            "var push=function(p){var t=document.title||'MochiTube';if(window.__mochiLastT===t&&window.__mochiLastP===p)return;window.__mochiLastT=t;window.__mochiLastP=p;if(window.MochiBridge)window.MochiBridge.onMediaStateChanged(t,p);};" +
            "var bind=function(){if(window.__mochiViewHidden&&!window.__mochiInBg&&!window.__mochiInPip)return;if(window.__mochiUnpinChips)window.__mochiUnpinChips();if(window.__mochiSyncPanelTop)window.__mochiSyncPanelTop();if(window.__mochiSyncLiveChat)window.__mochiSyncLiveChat();if(window.__mochiRenderDislike)window.__mochiRenderDislike();var v=document.querySelector('video');if(!v)return;" +
            "if(window.__mochiApplySpeedLoopBoost)window.__mochiApplySpeedLoopBoost(v);" +
            "if(!v.__mochiBound){v.__mochiBound=true;" +
            "v.addEventListener('play',function(){window.__mochiManualPause=false;window.__mochiReportAspect(v);if(window.__mochiApplySpeedLoopBoost)window.__mochiApplySpeedLoopBoost(v);if(Date.now()<(window.__mochiUnmuteUntil||0))window.__mochiForceUnmute();if(window.__mochiApplyHd)window.__mochiApplyHd();window.__mochiNotifyReady();push(true);});" +
            "v.addEventListener('playing',function(){window.__mochiReportAspect(v);if(window.__mochiApplySpeedLoopBoost)window.__mochiApplySpeedLoopBoost(v);if(Date.now()<(window.__mochiUnmuteUntil||0))window.__mochiForceUnmute();if(window.__mochiApplyHd)window.__mochiApplyHd();window.__mochiNotifyReady();push(true);});" +
            "v.addEventListener('loadedmetadata',function(){window.__mochiReportAspect(v);if(window.__mochiApplySpeedLoopBoost)window.__mochiApplySpeedLoopBoost(v);if(window.__mochiApplyHd)window.__mochiApplyHd();window.__mochiNotifyReady();});" +
            "v.addEventListener('loadeddata',function(){window.__mochiReportAspect(v);window.__mochiForceUnmute();window.__mochiNotifyReady();});" +
            "v.addEventListener('canplay',function(){window.__mochiReportAspect(v);window.__mochiForceUnmute();if(window.__mochiApplySpeedLoopBoost)window.__mochiApplySpeedLoopBoost(v);if(window.__mochiApplyHd)window.__mochiApplyHd();window.__mochiNotifyReady();});" +
            "v.addEventListener('volumechange',function(){if(Date.now()<(window.__mochiUnmuteUntil||0))window.__mochiForceUnmute();});" +
            "v.addEventListener('timeupdate',function(){if(!window.__mochiSbEnabled)return;var segs=window.__mochiSbSegments;if(!segs||!segs.length)return;var t=v.currentTime;var now=Date.now();if(now-(window.__mochiSbLastSkip||0)<2500)return;for(var k=0;k<segs.length;k++){var s=segs[k];if(t>=s[0]&&t<s[1]-0.4){window.__mochiSbLastSkip=now;v.currentTime=s[1];if(window.MochiBridge&&window.MochiBridge.onSponsorSkipped)window.MochiBridge.onSponsorSkipped(s[2]||'sponsor');break;}}});" +
            "v.addEventListener('ended',function(){if(window.__mochiAutoLoop&&!window.__mochiSleepEnd){v.currentTime=0;v.play().catch(function(){});return;}if(window.MochiBridge&&window.MochiBridge.onVideoEnded)window.MochiBridge.onVideoEnded();});" +
            "v.addEventListener('pause',function(){push(false);});}" +
            "window.__mochiReportAspect(v);" +
            "push(!v.paused);};" +
            "setInterval(bind,2500);bind();}" +
            "unpinChips();syncPanelTop();syncLiveChat();renderDislike();applySpeedLoopBoost();forceUnmute();notifyReady();})();"
            )
        }
        view?.evaluateJavascript(bridgeJs, null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebSettings(s: WebSettings) {
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.displayZoomControls = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { s.isAlgorithmicDarkeningAllowed = false }
        }
        s.userAgentString = s.userAgentString.replace("; wv", "")
    }

    private fun buildBrowseWebClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean {
            val u = req?.url?.toString() ?: return false
            val scheme = req.url?.scheme?.lowercase() ?: ""
            if (scheme == "intent" || scheme == "vnd.youtube") return true
            if (u.contains("youtube.com/watch") || u.contains("youtube.com/live/")) {
                runOnUiThread { openVideoInPlayer(u) }
                return true
            }
            return false
        }

        override fun shouldInterceptRequest(view: WebView?, req: WebResourceRequest?): WebResourceResponse? {
            val u = req?.url?.toString() ?: return null
            if ((adBlockEnabled && AdBlockScripts.isAdUrl(u)) || (incognitoEnabled && AdBlockScripts.isHistoryUrl(u))) {
                return WebResourceResponse("application/json", "utf-8", ByteArrayInputStream("{}".toByteArray()))
            }
            return super.shouldInterceptRequest(view, req)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            lastBrowseInjectedUrl = ""
        }

        override fun onPageCommitVisible(view: WebView?, url: String?) {
            super.onPageCommitVisible(view, url)
            if (url?.contains("youtube.com", ignoreCase = true) == true) {
                applyBrowseScripts(view, force = false)
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            finishBrowseRefresh()
            if (!url.isNullOrBlank()) {
                if (isWatchLikeUrl(url)) interceptBrowseWatch(url) else syncBrowseChrome(url)
                if (url.contains("youtube.com", ignoreCase = true)) schedulePlayerPrewarm()
            }
            applyBrowseScripts(view, force = true)
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            super.doUpdateVisitedHistory(view, url, isReload)
            if (!url.isNullOrBlank()) {
                if (isWatchLikeUrl(url)) interceptBrowseWatch(url) else syncBrowseChrome(url)
            }
            applyBrowseScripts(view, force = false)
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) recreate()
            }
            return true
        }
    }

    private fun buildPlayerWebClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean {
            val u = req?.url?.toString() ?: return false
            val scheme = req.url?.scheme?.lowercase() ?: ""
            if (scheme == "intent" || scheme == "vnd.youtube") return true
            if (hasActiveVideo() && isBrowseRoute(u)) {
                runOnUiThread { openBrowseUrlFromPlayer(u) }
                return true
            }
            return false
        }

        override fun shouldInterceptRequest(view: WebView?, req: WebResourceRequest?): WebResourceResponse? {
            val u = req?.url?.toString() ?: return null
            if ((adBlockEnabled && AdBlockScripts.isAdUrl(u)) || (incognitoEnabled && AdBlockScripts.isHistoryUrl(u))) {
                return WebResourceResponse("application/json", "utf-8", ByteArrayInputStream("{}".toByteArray()))
            }
            return super.shouldInterceptRequest(view, req)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            lastPlayerInjectedUrl = ""
            if (!url.isNullOrBlank() && pendingNavUrl.isNotEmpty() && videoIdFromUrl(url) == videoIdFromUrl(pendingNavUrl)) {
                cancelNavFallback()
            }
            if (url?.contains("youtube.com", ignoreCase = true) == true) injectEarlyShield(view)
        }

        override fun onPageCommitVisible(view: WebView?, url: String?) {
            super.onPageCommitVisible(view, url)
            if (url?.contains("youtube.com", ignoreCase = true) == true) {
                injectEarlyShield(view)
                applyPlayerScripts(view, force = false)
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            if (!url.isNullOrBlank()) {
                if (url.contains("m.youtube.com", ignoreCase = true)) playerWarmed = true
                if (isWatchLikeUrl(url)) {
                    if (clearPrewarmHistory) {
                        // Bỏ trang làm nóng khỏi lịch sử để goBack()/nút "Trước" không quay về đó
                        clearPrewarmHistory = false
                        view?.clearHistory()
                    }
                    currentWatchUrl = url
                    if (pendingNavUrl.isNotEmpty() && videoIdFromUrl(url) == videoIdFromUrl(pendingNavUrl)) {
                        cancelNavFallback()
                    }
                }
            }
            applyPlayerScripts(view, force = false)
            if (playerState == PlayerState.HIDDEN) {
                view?.evaluateJavascript(
                    "(function(){window.__mochiViewHidden=true;document.querySelectorAll('video').forEach(function(v){v.pause();});})();",
                    null
                )
                playerWebView.onPause()
            } else if (isInPip()) {
                setVideoOnlyCss(active = true, inMini = false, force = true)
            } else if (playerState == PlayerState.MINI) {
                setVideoOnlyCss(active = true, inMini = true, force = true)
            }
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            super.doUpdateVisitedHistory(view, url, isReload)
            if (!url.isNullOrBlank() && isWatchLikeUrl(url)) {
                currentWatchUrl = url
                if (pendingNavUrl.isNotEmpty() && videoIdFromUrl(url) == videoIdFromUrl(pendingNavUrl)) {
                    cancelNavFallback()
                }
            }
            applyPlayerScripts(view, force = false)
        }

        override fun onReceivedError(view: WebView?, req: WebResourceRequest?, error: WebResourceError?) {
            super.onReceivedError(view, req, error)
            val failedVideo = req?.url?.toString()?.let { videoIdFromUrl(it) }
            if (req?.isForMainFrame == true && failedVideo != null && failedVideo == pendingVideoId) revealPlayerNow()
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) recreate()
            }
            return true
        }
    }

    private fun buildChromeClient(isPlayer: Boolean): WebChromeClient = object : WebChromeClient() {
        override fun onPermissionRequest(request: PermissionRequest?) {
            runOnUiThread {
                val req = request ?: return@runOnUiThread
                val needsMic = req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                if (needsMic && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    waitingMicRequest = req
                    ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), CODE_MIC)
                } else req.grant(req.resources)
            }
        }

        override fun onShowCustomView(view: View?, cb: CustomViewCallback?) {
            if (fullScreenView != null || view == null) {
                cb?.onCustomViewHidden()
                return
            }
            hidePlayerLoadingMaskImmediate()
            savedOrientation = requestedOrientation
            fullScreenView = view
            fullScreenCallback = cb
            if (isPlayer) rotateForFullscreen()
            liveChatPanel?.visibility = View.GONE
            shellColumn.visibility = View.GONE
            miniBar.visibility = View.GONE
            val host = FullscreenGestureContainer(this@MainActivity).apply {
                elevation = dp(12).toFloat()
                layoutParams = fullLp()
                addView(view, fullLp())
                attachHudOverlay()
            }
            fullScreenHost = host
            rootFrame.addView(host, fullLp())
            toggleSystemBars(false)
            host.postDelayed({
                if (!isFinishing && !isDestroyed && fullScreenView != null) toggleSystemBars(false)
            }, 220)
        }

        override fun onHideCustomView() = finishLeaveFullscreen()
    }

    private fun rotateForFullscreen() {
        playerWebView.evaluateJavascript(
            "(function(){var v=document.querySelector('#movie_player video')||document.querySelector('video');if(!v||!v.videoWidth||!v.videoHeight)return '1.778';return (v.videoWidth/v.videoHeight).toFixed(3);})();"
        ) { res ->
            if (!isFinishing && !isDestroyed && fullScreenView != null) {
                val ratio = res?.replace("\"", "")?.trim()?.toFloatOrNull() ?: (16f / 9f)
                currentVideoAspect = ratio.coerceIn(0.4f, 3.0f)
                requestedOrientation = if (ratio < 0.95f) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == CODE_MIC) {
            val req = waitingMicRequest
            waitingMicRequest = null
            if (req != null) {
                if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) req.grant(req.resources) else req.deny()
            }
        }
    }

    /**
     * Thoát toàn màn hình do người dùng (vuốt xuống / nút Quay lại). Phải báo cho WebView thoát TRƯỚC khi
     * gỡ view: nếu gỡ trước, WebView coi trang đã bị ẩn, giải phóng bộ giải mã và video phải tải lại.
     * WebView sẽ gọi onHideCustomView() -> finishLeaveFullscreen() để dọn giao diện.
     */
    private fun leaveFullscreen() {
        val leavingView = fullScreenView ?: return
        val callback = fullScreenCallback ?: return
        fullScreenCallback = null
        fullScreenHost?.resetZoom()
        callback.onCustomViewHidden()
        rootFrame.postDelayed({
            if (!isFinishing && !isDestroyed && fullScreenView === leavingView) finishLeaveFullscreen()
        }, 500)
    }

    private fun finishLeaveFullscreen() {
        if (fullScreenView == null) return
        val host = fullScreenHost
        fullScreenHost = null
        fullScreenView = null
        fullScreenCallback = null
        host?.resetZoom()
        host?.removeAllViews()
        host?.let { rootFrame.removeView(it) }
        requestedOrientation = savedOrientation
        restoreUiForCurrentState(syncPlayer = false)
        playerWebView.postDelayed({
            if (!isFinishing && !isDestroyed && fullScreenView == null) {
                ViewCompat.requestApplyInsets(rootFrame)
                resetPlayerViewportLayout()
            }
        }, 280)
    }

    private fun toggleSystemBars(show: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (show) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
        val c = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = show && isLightMode()
        c.isAppearanceLightStatusBars = lightBars
        c.isAppearanceLightNavigationBars = lightBars
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) {
            c.show(WindowInsetsCompat.Type.systemBars())
        } else {
            c.hide(WindowInsetsCompat.Type.systemBars())
        }
        if (!show || isInPip()) {
            rootFrame.setPadding(0, 0, 0, 0)
        }
        ViewCompat.requestApplyInsets(rootFrame)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isInPip()) {
            if (fullScreenView != null) {
                toggleSystemBars(false)
            } else {
                toggleSystemBars(true)
                playerWebView.postDelayed({
                    if (!isFinishing && !isDestroyed && fullScreenView == null) {
                        ViewCompat.requestApplyInsets(rootFrame)
                        resetPlayerViewportLayout()
                    }
                }, 180)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPip()) {
            if (fullScreenView != null) {
                toggleSystemBars(false)
            } else {
                ViewCompat.requestApplyInsets(rootFrame)
            }
        }
    }

    private fun setupBackButton() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    fullScreenView != null -> leaveFullscreen()
                    liveChatPanel != null -> closeLiveChat()
                    playerState == PlayerState.EXPANDED -> minimizePlayer()
                    searchHeader.visibility == View.VISIBLE -> hideSearchBar()
                    browseWebView.canGoBack() -> browseWebView.goBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    override fun onPictureInPictureModeChanged(inPip: Boolean, cfg: Configuration) {
        super.onPictureInPictureModeChanged(inPip, cfg)
        if (inPip) {
            dismissSettingsSheet()
            hidePlayerLoadingMaskImmediate()
            fullScreenHost?.resetZoom()
            rootFrame.setPadding(0, 0, 0, 0)
            liveChatPanel?.visibility = View.GONE
            miniBar.visibility = View.GONE
            shellColumn.visibility = View.GONE
            if (hasActiveVideo()) {
                playerWebView.elevation = 0f
                playerWebView.clipToOutline = false
                playerWebView.outlineProvider = ViewOutlineProvider.BACKGROUND
                playerWebView.layoutParams = fullLp()
                playerWebView.visibility = View.VISIBLE
                playerWebView.bringToFront()
                setVideoOnlyCss(active = true, inMini = false, force = true)
                if (!bgServiceRunning) startOrUpdateBgService()
                playerWebView.postDelayed({ if (!isFinishing && !isDestroyed && isInPip()) keepPlayingOnceIfNeeded() }, 400)
            }
        } else {
            val isReturningToApp = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (!isReturningToApp) {
                if (hasActiveVideo()) {
                    val wasPlaying = isMediaPlaying
                    playerWebView.resumeTimers()
                    playerWebView.onResume()
                    playerWebView.evaluateJavascript("window.__mochiInBg=true;window.__mochiInPip=false;", null)
                    if (!bgServiceRunning) startOrUpdateBgService()
                    if (wasPlaying) {
                        playerWebView.postDelayed({
                            if (!isFinishing && !isDestroyed && !isInPip()) keepPlayingOnceIfNeeded()
                        }, 180)
                        playerWebView.postDelayed({
                            if (!isFinishing && !isDestroyed && !isInPip()) keepPlayingOnceIfNeeded()
                        }, 550)
                    }
                }
            } else {
                if (hasActiveVideo() && playerState == PlayerState.MINI) {
                    playerState = PlayerState.EXPANDED
                }
                restoreUiForCurrentState()
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (hasActiveVideo()) {
            val pipEnabled = isPipEnabled()
            playerWebView.evaluateJavascript("window.__mochiInBg=true;window.__mochiInPip=$pipEnabled;", null)
            if (!bgServiceRunning) startOrUpdateBgService()
            if (pipEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isInPip()) {
                dismissSettingsSheet()
                hideSearchBar()
                val entered = runCatching { enterPictureInPictureMode(makePipParams()) }.getOrDefault(false)
                if (!entered) {
                    playerWebView.evaluateJavascript("window.__mochiInPip=false;", null)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        playerWebView.resumeTimers()
        liveChatWebView?.onResume()
        if (hasActiveVideo() || isInPip()) {
            playerWebView.onResume()
        }
        if (!isInPip()) {
            setBackgroundAudioSaver(false)
            stopBgService()
            restoreUiForCurrentState()
        }
        UpdateChecker.resumePendingInstallIfAllowed(this)
    }

    override fun onStop() {
        super.onStop()
        if (hasActiveVideo() && !isInPip() && !isFinishing) {
            val wasPlaying = isMediaPlaying
            playerWebView.resumeTimers()
            playerWebView.onResume()
            playerWebView.evaluateJavascript("window.__mochiInBg=true;window.__mochiInPip=false;", null)
            if (!bgServiceRunning) startOrUpdateBgService()
            setBackgroundAudioSaver(true)
            if (wasPlaying) {
                playerWebView.postDelayed({
                    if (!isFinishing && !isDestroyed && !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        keepPlayingOnceIfNeeded()
                    }
                }, 260)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        browseWebView.onPause()
        liveChatWebView?.onPause()
        if (hasActiveVideo() && !isFinishing) {
            playerWebView.evaluateJavascript("window.__mochiInBg=true;", null)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        browseWebView.saveState(outState)
    }

    override fun onDestroy() {
        cancelSleepTimer()
        cancelPortrait2x()
        navAnimator?.cancel()
        navAnimator = null
        dismissSettingsSheet()
        closeLiveChat()
        cancelNavFallback()
        hidePlayerLoadingMaskImmediate()
        pullRefresh.removeCallbacks(refreshTimeoutTask)
        runCatching { unregisterReceiver(mediaControlReceiver) }
        stopBgService()
        rootFrame.removeAllViews()
        playerWebView.destroy()
        browseWebView.destroy()
        super.onDestroy()
    }

    private fun startOrUpdateBgService() {
        bgServiceRunning = true
        val vid = videoIdFromUrl(currentWatchUrl) ?: ""
        lastBgVideoId = vid
        val intent = Intent(this, BackgroundPlayService::class.java).apply {
            action = BackgroundPlayService.ACTION_UPDATE
            putExtra(BackgroundPlayService.EXTRA_TITLE, currentTitle)
            putExtra(BackgroundPlayService.EXTRA_IS_PLAYING, isMediaPlaying)
            putExtra(BackgroundPlayService.EXTRA_VIDEO_ID, vid)
        }
        runCatching { ContextCompat.startForegroundService(this, intent) }
    }

    private fun stopBgService() {
        if (!bgServiceRunning) return
        bgServiceRunning = false
        val stopIntent = Intent(this, BackgroundPlayService::class.java).apply {
            action = BackgroundPlayService.ACTION_STOP
        }
        runCatching { startService(stopIntent) }.onFailure {
            runCatching { stopService(Intent(this, BackgroundPlayService::class.java)) }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), CODE_NOTIF)
        }
    }
}
// END_MOCHITUBE
