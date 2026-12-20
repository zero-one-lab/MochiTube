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
import android.content.pm.PackageManager
import android.content.res.Configuration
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

    private data class TabItem(
        val box: LinearLayout,
        val icon: ImageView,
        val title: TextView,
        val isShorts: Boolean
    )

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
    private var waitingMicRequest: PermissionRequest? = null

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var draggingVideo = false

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK) {
            val text = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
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
                BackgroundPlayService.ACTION_PLAY_PAUSE -> {
                    if (isMediaPlaying) pauseCurrentVideo() else playCurrentVideo()
                }
                BackgroundPlayService.ACTION_NEXT -> skipToNextVideo()
                BackgroundPlayService.ACTION_PREV -> skipToPrevVideo()
            }
        }
    }

    private fun dp(n: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, n.toFloat(), resources.displayMetrics).toInt()

    private fun themeBg(): Int =
        Color.parseColor(if (AppPrefs.isOledBlack(this)) "#000000" else "#0F0F0F")

    private fun isPipEnabled(): Boolean =
        getSharedPreferences(EXTRA_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PIP_ENABLED, true)

    private fun setPipEnabled(enabled: Boolean) {
        getSharedPreferences(EXTRA_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PIP_ENABLED, enabled)
            .apply()
    }

    private fun isInPip(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    private fun isWatchPage(): Boolean =
        (playerWebView.url ?: activeUrl).contains("/watch")

    private fun isShortsPage(): Boolean =
        (playerWebView.url ?: activeUrl).contains("/shorts")

    private fun isMediaPage(): Boolean = isWatchPage() || isShortsPage()

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askNotificationPermission()

        val mediaFilter = IntentFilter().apply {
            addAction(BackgroundPlayService.ACTION_PLAY)
            addAction(BackgroundPlayService.ACTION_PAUSE)
            addAction(BackgroundPlayService.ACTION_PLAY_PAUSE)
            addAction(BackgroundPlayService.ACTION_NEXT)
            addAction(BackgroundPlayService.ACTION_PREV)
        }
        ContextCompat.registerReceiver(
            this,
            mediaControlReceiver,
            mediaFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        shellColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        headerFrame = createHeader()
        navDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#242424"))
        }
        bottomBar = createBottomBar()

        playerWebView = BackgroundWebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            configureWebSettings(settings)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(Bridge(), "MochiBridge")
            webViewClient = buildWebClient()
            webChromeClient = buildChromeClient()
            setOnTouchListener { v, ev -> handleVideoSwipeDown(v, ev) }
        }

        pullRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setColorSchemeColors(Color.parseColor("#FF3B6B"))
            setProgressBackgroundColorSchemeColor(Color.parseColor("#222222"))
            setOnRefreshListener {
                lastInjectedUrl = ""
                playerWebView.reload()
                postDelayed({ isRefreshing = false }, 1200)
            }
            setOnChildScrollUpCallback { _, _ ->
                playerWebView.scrollY > 0 || isMediaPage() || fullScreenView != null
            }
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
        playerWebView.onResume()
        playerWebView.resumeTimers()
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiManualPause=false;window.__mochiPipGraceUntil=Date.now()+1500;var v=document.querySelector('video');if(v){v.play().catch(function(){});}})();",
            null
        )
        refreshPipAndNotification()
    }

    private fun pauseCurrentVideo() {
        isMediaPlaying = false
        playerWebView.evaluateJavascript(
            "(function(){window.__mochiManualPause=true;window.__mochiPipGraceUntil=0;var v=document.querySelector('video');if(v){v.pause();}})();",
            null
        )
        refreshPipAndNotification()
    }

    private fun skipToNextVideo() {
        isMediaPlaying = true
        playerWebView.onResume()
        playerWebView.resumeTimers()
        val js = """
            (function(){
                window.__mochiManualPause=false;
                window.__mochiPipGraceUntil=Date.now()+2000;
                var selectors=[
                    'button.ytp-next-button',
                    'a.ytp-next-button',
                    'button[aria-label*="Next video"]',
                    'button[aria-label*="Video tiếp theo"]',
                    'button[aria-label*="Tiếp theo"]',
                    'button[aria-label*="Next"]',
                    '.icon-button[aria-label*="Next"]',
                    '.icon-button[aria-label*="Tiếp"]'
                ];
                for(var i=0;i<selectors.length;i++){
                    var btn=document.querySelector(selectors[i]);
                    if(btn && !btn.disabled && btn.getAttribute('aria-disabled')!=='true'){
                        btn.click();
                        return;
                    }
                }
                var links=document.querySelectorAll('ytm-compact-video-renderer a[href*="/watch"],ytm-video-with-context-renderer a[href*="/watch"],a[href*="/watch?v="]');
                for(var j=0;j<links.length;j++){
                    var href=links[j].href;
                    if(href && href!==location.href && href.indexOf('v=')!==-1){
                        links[j].click();
                        return;
                    }
                }
            })();
        """.trimIndent()
        playerWebView.evaluateJavascript(js, null)
        refreshPipAndNotification()
    }

    private fun skipToPrevVideo() {
        isMediaPlaying = true
        playerWebView.onResume()
        playerWebView.resumeTimers()
        val js = """
            (function(){
                window.__mochiManualPause=false;
                window.__mochiPipGraceUntil=Date.now()+2000;
                var v=document.querySelector('video');
                if(v && v.currentTime>3){
                    v.currentTime=0;
                    v.play().catch(function(){});
                    return;
                }
                var selectors=[
                    'button.ytp-prev-button',
                    'a.ytp-prev-button',
                    'button[aria-label*="Previous"]',
                    'button[aria-label*="Trước"]'
                ];
                for(var i=0;i<selectors.length;i++){
                    var btn=document.querySelector(selectors[i]);
                    if(btn && !btn.disabled && btn.getAttribute('aria-disabled')!=='true'){
                        btn.click();
                        return;
                    }
                }
                if(history.length>1){history.back();}
            })();
        """.trimIndent()
        playerWebView.evaluateJavascript(js, null)
        refreshPipAndNotification()
    }

    private fun keepPlayingDuringTransition() {
        if (!isMediaPage()) return
        val js = """
            (function(){
                if(window.__mochiManualPause)return;
                var v=document.querySelector('video');
                if(v && v.paused && !v.ended){
                    v.play().catch(function(){});
                }
            })();
        """.trimIndent()
        playerWebView.evaluateJavascript(js, null)
    }

    private fun refreshPipAndNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPip()) {
            runCatching { setPictureInPictureParams(makePipParams()) }
        }
        if (bgServiceRunning || isInPip()) {
            startOrUpdateBgService()
        }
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
            MotionEvent.ACTION_MOVE -> {
                if (draggingVideo) {
                    val dx = abs(ev.x - touchStartX)
                    val dy = ev.y - touchStartY
                    if (dy > dp(18) && dy > dx * 1.35f) {
                        view.translationY = ((dy - dp(18)) * 0.45f).coerceAtMost(dp(96).toFloat())
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (draggingVideo) {
                    val dx = abs(ev.x - touchStartX)
                    val dy = ev.y - touchStartY
                    draggingVideo = false
                    view.animate().translationY(0f).setDuration(140).start()
                    if (dy > dp(70) && dy > dx * 1.35f) {
                        exitVideoToBrowse()
                    }
                }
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
        var targetOffset = 0
        for (i in list.currentIndex - 1 downTo 0) {
            val itemUrl = list.getItemAtIndex(i)?.url ?: continue
            if (!itemUrl.contains("/watch") && !itemUrl.contains("/shorts")) {
                targetOffset = i - list.currentIndex
                break
            }
        }
        if (targetOffset < 0) {
            playerWebView.goBackOrForward(targetOffset)
        } else {
            playerWebView.loadUrl(lastBrowseUrl)
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun brandLogoDrawable(): Int {
        val custom = resources.getIdentifier("ic_mochi_brand", "drawable", packageName)
        return if (custom != 0) custom else R.drawable.ic_mochi_logo
    }

    private fun createHeader(): FrameLayout {
        val box = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52))
        }

        defaultHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(6), 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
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

        val micTop = iconBtn(android.R.drawable.ic_btn_speak_now, "Giọng nói") { launchVoiceInput() }
            .apply { setColorFilter(Color.WHITE) }

        defaultHeader.addView(brand)
        defaultHeader.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        defaultHeader.addView(iconBtn(R.drawable.ic_search, "Tìm kiếm") { showSearchBar() })
        defaultHeader.addView(micTop)
        defaultHeader.addView(iconBtn(R.drawable.ic_settings, "Cài đặt") { openSettings() })

        searchHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), 0, dp(6), 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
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
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEARCH || id == EditorInfo.IME_ACTION_DONE) {
                    runSearch(text.toString())
                    true
                } else false
            }
            setOnKeyListener { _, code, ev ->
                if (code == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_UP) {
                    runSearch(text.toString())
                    true
                } else false
            }
        }

        val micSearch = iconBtn(android.R.drawable.ic_btn_speak_now, "Giọng nói") { launchVoiceInput() }
            .apply { setColorFilter(Color.WHITE) }

        searchHeader.addView(iconBtn(R.drawable.ic_arrow_back, "Quay lại") { hideSearchBar() })
        searchHeader.addView(queryBox)
        searchHeader.addView(micSearch)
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
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58))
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
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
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
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }

            cell.addView(iv)
            cell.addView(tv)
            cell.setOnClickListener {
                hideSearchBar()
                selectTab(idx)
                playerWebView.loadUrl(targetUrl)
            }

            tabs.add(TabItem(cell, iv, tv, isShorts = (idx == 1)))
            bar.addView(cell)
        }
        return bar
    }

    private fun refreshShortsTabVisibility() {
        val hide = AppPrefs.isHideShorts(this)
        tabs.firstOrNull { it.isShorts }?.box?.visibility = if (hide) View.GONE else View.VISIBLE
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
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(queryBox, InputMethodManager.SHOW_IMPLICIT)
        }, 100)
    }

    private fun hideSearchBar() {
        if (searchHeader.visibility == View.VISIBLE) {
            searchHeader.visibility = View.GONE
            defaultHeader.visibility = View.VISIBLE
            WindowCompat.getInsetsController(window, queryBox).hide(WindowInsetsCompat.Type.ime())
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(queryBox.windowToken, 0)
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
                    playerWebView.reload()
                }
            }
            .setNeutralButton("Kiểm tra cập nhật") { _, _ ->
                UpdateChecker.checkForUpdate(this, manual = true)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun refreshThemeColors() {
        val bg = themeBg()
        window.statusBarColor = bg
        window.navigationBarColor = bg
        rootFrame.setBackgroundColor(bg)
        shellColumn.setBackgroundColor(bg)
        headerFrame.setBackgroundColor(bg)
        bottomBar.setBackgroundColor(bg)
        playerWebView.setBackgroundColor(bg)
    }

    private fun syncChrome(url: String) {
        activeUrl = url

        if (isInPip() || fullScreenView != null) {
            setBarsVisible(top = false, bottom = false)
            return
        }

        val isAuth = url.contains("accounts.google.com") || url.contains("accounts.youtube.com")
        val isWatch = url.contains("/watch")
        val isShorts = url.contains("/shorts")

        if (isShorts && AppPrefs.isHideShorts(this)) {
            playerWebView.loadUrl("https://m.youtube.com/")
            return
        }

        when {
            isAuth || isWatch -> {
                hideSearchBar()
                setBarsVisible(top = false, bottom = false)
            }
            isShorts -> {
                hideSearchBar()
                setBarsVisible(top = false, bottom = true)
                selectTab(1)
            }
            else -> {
                if (url.contains("youtube.com")) lastBrowseUrl = url
                setBarsVisible(top = true, bottom = true)
                when {
                    url.contains("/feed/subscriptions") -> selectTab(2)
                    url.contains("/feed/library") || url.contains("/feed/you") -> selectTab(3)
                    else -> selectTab(0)
                }
            }
        }
    }

    private fun setBarsVisible(top: Boolean, bottom: Boolean) {
        headerFrame.visibility = if (top) View.VISIBLE else View.GONE
        navDivider.visibility = if (bottom) View.VISIBLE else View.GONE
        bottomBar.visibility = if (bottom) View.VISIBLE else View.GONE
    }

    private fun setPipVideoOnly(active: Boolean) {
        if (fullScreenView != null) return
        if (active == pipLayoutApplied) return
        pipLayoutApplied = active
        pullRefresh.isEnabled = !active
        if (active) playerWebView.scrollTo(0, 0)
        val js = if (active) {
            """
            (function(){
                window.__mochiInPip=true;
                window.__mochiPipGraceUntil=Date.now()+1500;
                window.scrollTo(0,0);
                var s=document.getElementById('mochi-pip-css');
                if(!s){s=document.createElement('style');s.id='mochi-pip-css';(document.head||document.documentElement).appendChild(s);}
                s.textContent='html,body{margin:0!important;padding:0!important;overflow:hidden!important;background:#000!important;width:100vw!important;height:100vh!important;}ytm-mobile-topbar-renderer,.mobile-topbar-header,ytm-single-column-watch-next-results-renderer,ytm-watch-below-the-player,ytm-item-section-renderer,ytm-pivot-bar-renderer,.player-controls-overlay,.player-controls-content,.ytp-chrome-top,.ytp-chrome-bottom,.ytp-gradient-top,.ytp-gradient-bottom,.ytm-autonav-bar,#cinematics,ytm-cinematic-container-renderer{display:none!important;}#player-container-id,.player-container,#player,#movie_player,.html5-video-player,.html5-video-container{position:fixed!important;top:0!important;left:0!important;right:0!important;bottom:0!important;width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;margin:0!important;padding:0!important;transform:none!important;background:#000!important;overflow:hidden!important;}#player-container-id,.player-container{z-index:99999!important;}video{position:fixed!important;top:0!important;left:0!important;width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;object-fit:contain!important;display:block!important;visibility:visible!important;opacity:1!important;z-index:2147483647!important;}';
                var v=document.querySelector('video');
                if(v){
                    v.style.setProperty('width','100vw','important');
                    v.style.setProperty('height','100vh','important');
                    v.style.setProperty('top','0px','important');
                    v.style.setProperty('left','0px','important');
                }
            })();
            """.trimIndent()
        } else {
            """
            (function(){
                window.__mochiInPip=false;
                window.__mochiPipGraceUntil=0;
                var s=document.getElementById('mochi-pip-css');
                if(s)s.remove();
                var v=document.querySelector('video');
                if(v){
                    v.style.removeProperty('width');
                    v.style.removeProperty('height');
                    v.style.removeProperty('top');
                    v.style.removeProperty('left');
                }
                window.dispatchEvent(new Event('resize'));
            })();
            """.trimIndent()
        }
        playerWebView.evaluateJavascript(js, null)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pipBroadcast(action: String, code: Int): PendingIntent {
        return PendingIntent.getBroadcast(
            this,
            code,
            Intent(action).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun makePipParams(): PictureInPictureParams {
        val prevAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            "Trước",
            "Video trước",
            pipBroadcast(BackgroundPlayService.ACTION_PREV, 201)
        )
        val playPauseIcon = if (isMediaPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseLabel = if (isMediaPlaying) "Tạm dừng" else "Phát"
        val playPauseAction = RemoteAction(
            Icon.createWithResource(this, playPauseIcon),
            playPauseLabel,
            playPauseLabel,
            pipBroadcast(BackgroundPlayService.ACTION_PLAY_PAUSE, 202)
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "Tiếp",
            "Video tiếp theo",
            pipBroadcast(BackgroundPlayService.ACTION_NEXT, 203)
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(prevAction, playPauseAction, nextAction))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(false)
            builder.setSeamlessResizeEnabled(false)
        }
        return builder.build()
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onUrlChanged(url: String) {
            if (url.startsWith("http")) runOnUiThread { syncChrome(url) }
        }

        @JavascriptInterface
        fun onMediaStateChanged(title: String, playing: Boolean) {
            runOnUiThread {
                val cleaned = title.replace(" - YouTube", "").trim()
                val titleChanged = cleaned.isNotEmpty() && cleaned != currentTitle
                val stateChanged = playing != isMediaPlaying
                if (titleChanged) {
                    currentTitle = cleaned
                }
                isMediaPlaying = playing
                if ((titleChanged || stateChanged) && (isInPip() || bgServiceRunning)) {
                    refreshPipAndNotification()
                }
            }
        }
    }

    private fun applyAllScripts(view: WebView?, force: Boolean = false) {
        val url = view?.url ?: activeUrl
        if (!url.contains("youtube.com", ignoreCase = true)) return
        if (!force && url == lastInjectedUrl) return
        lastInjectedUrl = url

        val hideShorts = AppPrefs.isHideShorts(this)
        view?.evaluateJavascript(
            AdBlockScripts.buildInjectedJs(
                adBlockEnabled = AppPrefs.isAdBlockEnabled(this),
                hideShorts = hideShorts,
                oledBlack = AppPrefs.isOledBlack(this)
            ),
            null
        )

        val enhanceJs = """
            (function(){
                var perfCss=document.getElementById('mochi-perf-css');
                if(!perfCss){
                    perfCss=document.createElement('style');
                    perfCss.id='mochi-perf-css';
                    perfCss.textContent='#cinematics,ytm-cinematic-container-renderer,.ytm-cinematic-container{display:none!important;}';
                    (document.head||document.documentElement).appendChild(perfCss);
                }

                if(!window.__mochiVisPatched){
                    window.__mochiVisPatched=true;
                    try{
                        Object.defineProperty(document,'hidden',{get:function(){return false;},configurable:true});
                        Object.defineProperty(document,'visibilityState',{get:function(){return 'visible';},configurable:true});
                    }catch(e){}
                    ['visibilitychange','webkitvisibilitychange','pagehide'].forEach(function(evt){
                        window.addEventListener(evt,function(e){e.stopImmediatePropagation();},true);
                        document.addEventListener(evt,function(e){e.stopImmediatePropagation();},true);
                    });
                }

                if(!window.__mochiMediaHooked){
                    window.__mochiMediaHooked=true;
                    var pushState=function(playing){
                        var t=document.title||'MochiTube';
                        if(window.__mochiLastT===t && window.__mochiLastP===playing)return;
                        window.__mochiLastT=t;
                        window.__mochiLastP=playing;
                        if(window.MochiBridge)window.MochiBridge.onMediaStateChanged(t,playing);
                    };
                    var bindVideo=function(){
                        var v=document.querySelector('video');
                        if(!v)return;
                        if(!v.__mochiBound){
                            v.__mochiBound=true;
                            v.addEventListener('play',function(){
                                window.__mochiManualPause=false;
                                pushState(true);
                            });
                            v.addEventListener('pause',function(){
                                var inGrace=Date.now()<(window.__mochiPipGraceUntil||0);
                                if(inGrace && !window.__mochiManualPause && !v.ended){
                                    setTimeout(function(){
                                        if(!window.__mochiManualPause && v.paused && !v.ended){
                                            v.play().catch(function(){});
                                        }
                                    },180);
                                    return;
                                }
                                pushState(false);
                            });
                        }
                        pushState(!v.paused);
                    };
                    setInterval(bindVideo,3000);
                    bindVideo();
                }

                window.__mochiHideShorts=$hideShorts;
                var st=document.getElementById('mochi-shorts-v2');
                if($hideShorts){
                    if(!st){st=document.createElement('style');st.id='mochi-shorts-v2';(document.head||document.documentElement).appendChild(st);}
                    st.textContent='ytm-reel-shelf-renderer,ytm-shorts-lockup-view-model,ytm-shorts-lockup-view-model-v2,grid-shelf-view-model,ytm-rich-section-renderer:has(a[href*="/shorts/"]),ytm-item-section-renderer:has(ytm-reel-shelf-renderer){display:none!important;}';
                }else if(st){st.remove();}
                if(!window.__mochiShortsObserver){
                    window.__mochiShortsObserver=true;
                    var timer=null;
                    var hideFn=function(){
                        if(!window.__mochiHideShorts || window.__mochiInPip || location.pathname.indexOf('/watch')===0)return;
                        document.querySelectorAll('a[href*="/shorts/"]').forEach(function(a){
                            var box=a.closest('ytm-reel-shelf-renderer,ytm-rich-section-renderer,ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-shorts-lockup-view-model,ytm-shorts-lockup-view-model-v2');
                            if(box)box.style.display='none';
                        });
                    };
                    new MutationObserver(function(){
                        if(timer || window.__mochiInPip)return;
                        timer=setTimeout(function(){timer=null;hideFn();},600);
                    }).observe(document.body||document.documentElement,{childList:true,subtree:true});
                    hideFn();
                }
            })();
        """.trimIndent()
        view?.evaluateJavascript(enhanceJs, null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebSettings(s: WebSettings) {
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.userAgentString = s.userAgentString.replace("; wv", "")
    }

    private fun buildWebClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean {
            val scheme = req?.url?.scheme?.lowercase() ?: ""
            return scheme == "intent" || scheme == "vnd.youtube"
        }

        override fun shouldInterceptRequest(view: WebView?, req: WebResourceRequest?): WebResourceResponse? {
            val u = req?.url?.toString() ?: return null
            if (AppPrefs.isAdBlockEnabled(this@MainActivity) && AdBlockScripts.isAdUrl(u)) {
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            return super.shouldInterceptRequest(view, req)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            pullRefresh.isRefreshing = false
            if (!url.isNullOrBlank()) syncChrome(url)
            applyAllScripts(view, force = false)
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            super.doUpdateVisitedHistory(view, url, isReload)
            if (!url.isNullOrBlank()) syncChrome(url)
            applyAllScripts(view, force = false)
        }
    }

    private fun buildChromeClient(): WebChromeClient = object : WebChromeClient() {
        override fun onPermissionRequest(request: PermissionRequest?) {
            runOnUiThread {
                val req = request ?: return@runOnUiThread
                val needsMic = req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                if (needsMic && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    waitingMicRequest = req
                    ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), CODE_MIC)
                } else {
                    req.grant(req.resources)
                }
            }
        }

        override fun onShowCustomView(view: View?, cb: CustomViewCallback?) {
            if (fullScreenView != null) {
                cb?.onCustomViewHidden()
                return
            }
            fullScreenView = view
            fullScreenCallback = cb
            shellColumn.visibility = View.GONE
            rootFrame.addView(
                fullScreenView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            toggleSystemBars(false)
        }

        override fun onHideCustomView() = leaveFullscreen()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == CODE_MIC) {
            val req = waitingMicRequest
            waitingMicRequest = null
            if (req != null) {
                if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) req.grant(req.resources)
                else req.deny()
            }
        }
    }

    private fun leaveFullscreen() {
        fullScreenView?.let { rootFrame.removeView(it) }
        fullScreenView = null
        fullScreenCallback?.onCustomViewHidden()
        fullScreenCallback = null
        shellColumn.visibility = View.VISIBLE
        toggleSystemBars(true)
        syncChrome(playerWebView.url ?: activeUrl)
    }

    private fun toggleSystemBars(show: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) c.show(WindowInsetsCompat.Type.systemBars())
        else c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun setupBackButton() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    fullScreenView != null -> leaveFullscreen()
                    searchHeader.visibility == View.VISIBLE -> hideSearchBar()
                    playerWebView.canGoBack() -> playerWebView.goBack()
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
            setBarsVisible(top = false, bottom = false)
            playerWebView.onResume()
            playerWebView.resumeTimers()
            if (!bgServiceRunning) startOrUpdateBgService()
            setPipVideoOnly(true)
            playerWebView.postDelayed({
                if (isInPip()) {
                    playerWebView.onResume()
                    playerWebView.resumeTimers()
                    keepPlayingDuringTransition()
                }
            }, 250)
        } else {
            setPipVideoOnly(false)
            syncChrome(playerWebView.url ?: activeUrl)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isMediaPage()) {
            if (!bgServiceRunning) startOrUpdateBgService()
            if (isPipEnabled() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isInPip()) {
                setBarsVisible(top = false, bottom = false)
                setPipVideoOnly(true)
                runCatching { enterPictureInPictureMode(makePipParams()) }
                    .onFailure { setPipVideoOnly(false) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        playerWebView.onResume()
        playerWebView.resumeTimers()
        if (!isInPip()) {
            stopBgService()
            playerWebView.evaluateJavascript("window.__mochiInPip=false;window.__mochiPipGraceUntil=0;", null)
        }
        UpdateChecker.resumePendingInstallIfAllowed(this)
    }

    override fun onPause() {
        super.onPause()
        if (isMediaPage() && !isFinishing && !bgServiceRunning) {
            startOrUpdateBgService()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        playerWebView.saveState(outState)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(mediaControlReceiver) }
        stopBgService()
        rootFrame.removeAllViews()
        playerWebView.destroy()
        super.onDestroy()
    }

    private fun startOrUpdateBgService() {
        bgServiceRunning = true
        val intent = Intent(this, BackgroundPlayService::class.java).apply {
            action = BackgroundPlayService.ACTION_UPDATE
            putExtra(BackgroundPlayService.EXTRA_TITLE, currentTitle)
            putExtra(BackgroundPlayService.EXTRA_IS_PLAYING, isMediaPlaying)
        }
        runCatching {
            ContextCompat.startForegroundService(this, intent)
        }
    }

    private fun stopBgService() {
        bgServiceRunning = false
        stopService(Intent(this, BackgroundPlayService::class.java))
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), CODE_NOTIF)
        }
    }
}
