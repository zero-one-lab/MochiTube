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
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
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

    private fun handleVideoSwipeDown(view: View, ev: MotionEvent): Boolean {
        if (!isWatchPage() || fullScreenView != null || isInPip()) {
            draggingVideo = false
            return false
        }
        val playerBottom = minOf(view.width * 9f / 16f, view.height * 0.45f)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                draggingVideo = ev.y >= 0f && ev.y <= (playerBottom - dp(34))
                touchStartX = ev.x
                touchStartY = ev.y
            }
            MotionEvent.ACTION_MOVE -> if (draggingVideo) {
                val dx = abs(ev.x - touchStartX)
                val dy = ev.y - touchStartY
                if (dy > dp(18) && dy > dx * 1.35f) {
                    view.translationY = ((dy - dp(18)) * 0.45f).coerceAtMost(dp(96).toFloat())
                }
            }
            MotionEvent.ACTION_UP -> if (draggingVideo) {
                val dx = abs(ev.x - touchStartX)
                val dy = ev.y - touchStartY
                draggingVideo = false
                view.animate().translationY(0f).setDuration(140).start()
                if (dy > dp(70) && dy > dx * 1.35f) exitVideoToBrowse()
            }
            MotionEvent.ACTION_CANCEL -> {
                draggingVideo = false
                view.animate().translationY(0f).setDuration(140).start()
            }
        }
        return false
    }

    private fun exitVideoToBrowse() {
        val list = playerWebView.copyBackForwardList()
        var offset = 0
        for (i in list.currentIndex - 1 downTo 0) {
            val u = list.getItemAtIndex(i)?.url ?: continue
            if (!u.contains("/watch") && !u.contains("/shorts")) {
                offset = i - list.currentIndex
                break
            }
        }
        if (offset < 0) playerWebView.goBackOrForward(offset) else playerWebView.loadUrl(lastBrowseUrl)
    }

    @SuppressLint("DiscouragedApi")
    private fun brandLogoDrawable(): Int =
        resources.getIdentifier("ic_mochi_brand", "drawable", packageName).takeIf { it != 0 } ?: R.drawable.ic_mochi_logo

    private fun createHeader(): FrameLayout {
        val box = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
        }
        defaultHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(6), 0)
            layoutParams = fullLp()
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                selectTab(0)
                playerWebView.loadUrl("https://m.youtube.com/")
            }
            addView(ImageView(this@MainActivity).apply {
                setImageResource(brandLogoDrawable())
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
            })
            addView(TextView(this@MainActivity).apply {
                text = "MochiTube"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(8), 0, 0, 0)
            })
        }
        defaultHeader.addView(brand)
        defaultHeader.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        defaultHeader.addView(iconBtn(R.drawable.ic_search, "Tìm kiếm") { showSearchBar() })
        defaultHeader.addView(iconBtn(android.R.drawable.ic_btn_speak_now, "Giọng nói") { launchVoiceInput() }.apply { setColorFilter(Color.WHITE) })
        defaultHeader.addView(iconBtn(R.drawable.ic_settings, "Cài đặt") { openSettings() })

        searchHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), 0, dp(6), 0)
            layoutParams = fullLp()
        }
        queryBox = EditText(this).apply {
            hint = "Tìm kiếm trên MochiTube..."
            setHintTextColor(Color.parseColor("#999999"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setSingleLine(true)
            isFocusable = true
            isFocusableInTouchMode = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setBackgroundResource(R.drawable.bg_search_input)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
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
        searchHeader.addView(iconBtn(R.drawable.ic_arrow_back, "Quay lại") { hideSearchBar() })
        searchHeader.addView(queryBox)
        searchHeader.addView(iconBtn(android.R.drawable.ic_btn_speak_now, "Giọng nói") { launchVoiceInput() }.apply { setColorFilter(Color.WHITE) })
        searchHeader.addView(iconBtn(R.drawable.ic_close, "Xóa") {
            if (queryBox.text.isNotEmpty()) {
                queryBox.setText("")
                queryBox.requestFocus()
            } else hideSearchBar()
        })
        box.addView(defaultHeader)
        box.addView(searchHeader)
        return box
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
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58))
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
            theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundResource(ripple.resourceId)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            val iv = ImageView(this).apply {
                setImageResource(iconRes)
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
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
            cell.addView(iv)
            cell.addView(tv)
            cell.setOnClickListener {
                hideSearchBar()
                selectTab(idx)
                playerWebView.loadUrl(targetUrl)
            }
            tabs.add(TabItem(cell, iv, tv, idx == 1))
            bar.addView(cell)
        }
        return bar
    }

    private fun refreshShortsTabVisibility() {
        tabs.firstOrNull { it.isShorts }?.box?.visibility = if (AppPrefs.isHideShorts(this)) View.GONE else View.VISIBLE
    }

    private fun selectTab(activeIdx: Int) {
        val activeCol = Color.parseColor("#FF3B6B")
        val idleCol = Color.parseColor("#AAAAAA")
        tabs.forEachIndexed { i, tab ->
            val c = if (i == activeIdx) activeCol else idleCol
            tab.icon.setColorFilter(c)
            tab.title.setTextColor(c)
            tab.title.typeface = if (i == activeIdx) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun showSearchBar() {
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
        playerWebView.loadUrl("https://m.youtube.com/results?search_query=${Uri.encode(q)}")
    }

    private fun openSettings() {
        val labels = arrayOf(
            "Chặn quảng cáo",
            "Ẩn YouTube Shorts (cả tab dưới & Trang chủ)",
            "Nền đen tuyền AMOLED (#000000)",
            "Bật cửa sổ nổi PiP khi thoát app"
        )
        val states = booleanArrayOf(
            AppPrefs.isAdBlockEnabled(this),
            AppPrefs.isHideShorts(this),
            AppPrefs.isOledBlack(this),
            isPipEnabled()
        )
        AlertDialog.Builder(this)
            .setTitle("Cài đặt MochiTube (v${BuildConfig.VERSION_NAME})")
            .setMultiChoiceItems(labels, states) { _, idx, isChecked -> states[idx] = isChecked }
            .setPositiveButton("Áp dụng") { _, _ ->
                AppPrefs.setAdBlockEnabled(this, states[0])
                AppPrefs.setHideShorts(this, states[1])
                AppPrefs.setOledBlack(this, states[2])
                setPipEnabled(states[3])
                refreshThemeColors()
                refreshShortsTabVisibility()
                if (states[1] && isShortsPage()) {
                    selectTab(0)
                    playerWebView.loadUrl("https://m.youtube.com/")
                } else {
                    lastInjectedUrl = ""
                    applyAllScripts(playerWebView, force = true)
                    player
