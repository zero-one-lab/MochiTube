package com.mochitube.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var contentContainer: LinearLayout
    private lateinit var topBarContainer: FrameLayout
    private lateinit var normalTopBar: LinearLayout
    private lateinit var searchTopBar: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: BackgroundWebView
    private lateinit var bottomNavContainer: LinearLayout
    private lateinit var bottomNavDivider: View

    private data class NavTabViews(
        val container: LinearLayout,
        val icon: ImageView,
        val label: TextView,
        val url: String
    )

    private val navTabs = mutableListOf<NavTabViews>()
    private var currentUrl: String = "https://m.youtube.com/"

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun bgColor(): Int =
        Color.parseColor(if (AppPrefs.isOledBlack(this)) "#000000" else "#0F0F0F")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(bgColor())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        topBarContainer = buildTopBar()
        bottomNavDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            )
            setBackgroundColor(Color.parseColor("#222222"))
        }
        bottomNavContainer = buildBottomNav()

        webView = BackgroundWebView(this).apply {
            setBackgroundColor(bgColor())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setupWebSettings(settings)

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            addJavascriptInterface(MochiJsBridge(), "MochiBridge")
            webViewClient = createAdBlockWebViewClient()
            webChromeClient = createFullscreenWebChromeClient()
        }

        swipeRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setColorSchemeColors(Color.parseColor("#FF3B6B"))
            setProgressBackgroundColorSchemeColor(Color.parseColor("#222222"))
            setOnRefreshListener {
                webView.reload()
                postDelayed({ isRefreshing = false }, 1200)
            }
            setOnChildScrollUpCallback { _, _ ->
                webView.scrollY > 0 || isInShorts() || customView != null
            }
            addView(webView)
        }

        contentContainer.addView(topBarContainer)
        contentContainer.addView(swipeRefresh)
        contentContainer.addView(bottomNavDivider)
        contentContainer.addView(bottomNavContainer)

        rootContainer.addView(contentContainer)
        setContentView(rootContainer)

        applyThemeColors()
        setupBackNavigation()
        highlightTab(0)

        if (savedInstanceState == null) {
            webView.loadUrl("https://m.youtube.com/")
            UpdateChecker.checkForUpdate(this, manual = false)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    private fun buildTopBar(): FrameLayout {
        val wrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52)
            )
            setBackgroundColor(bgColor())
        }

        normalTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(6), 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                highlightTab(0)
                webView.loadUrl("https://m.youtube.com/")
            }
        }

        val logoView = ImageView(this).apply {
            setImageResource(R.drawable.ic_mochi_logo)
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
        }

        val titleView = TextView(this).apply {
            text = "MochiTube"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(8), 0, 0, 0)
            letterSpacing = -0.02f
        }

        brandRow.addView(logoView)
        brandRow.addView(titleView)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val searchBtn = createIconButton(R.drawable.ic_search, "Tìm kiếm") {
            openSearchMode()
        }

        val settingsBtn = createIconButton(R.drawable.ic_settings, "Cài đặt") {
            showSettingsDialog()
        }

        normalTopBar.addView(brandRow)
        normalTopBar.addView(spacer)
        normalTopBar.addView(searchBtn)
        normalTopBar.addView(settingsBtn)

        searchTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), 0, dp(8), 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val backBtn = createIconButton(R.drawable.ic_arrow_back, "Quay lại") {
            closeSearchMode()
        }

        searchInput = EditText(this).apply {
            hint = "Tìm kiếm trên MochiTube..."
            setHintTextColor(Color.parseColor("#999999"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setBackgroundResource(R.drawable.bg_search_input)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    performSearch(text.toString())
                    true
                } else {
                    false
                }
            }
        }

        val clearBtn = createIconButton(R.drawable.ic_close, "Xóa") {
            if (searchInput.text.isNotEmpty()) {
                searchInput.setText("")
            } else {
                closeSearchMode()
            }
        }

        searchTopBar.addView(backBtn)
        searchTopBar.addView(searchInput)
        searchTopBar.addView(clearBtn)

        wrapper.addView(normalTopBar)
        wrapper.addView(searchTopBar)
        return wrapper
    }

    private fun createIconButton(iconRes: Int, desc: String, onClick: () -> Unit): ImageButton {
        val outValue = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
        return ImageButton(this).apply {
            setImageResource(iconRes)
            contentDescription = desc
            setBackgroundResource(outValue.resourceId)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { onClick() }
        }
    }

    private fun buildBottomNav(): LinearLayout {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bgColor())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(56)
            )
        }

        val items = listOf(
            Triple("Trang chủ", R.drawable.ic_nav_home, "https://m.youtube.com/"),
            Triple("Shorts", R.drawable.ic_nav_shorts, "https://m.youtube.com/shorts"),
            Triple("Đăng ký", R.drawable.ic_nav_subs, "https://m.youtube.com/feed/subscriptions"),
            Triple("Bạn", R.drawable.ic_nav_library, "https://m.youtube.com/feed/library")
        )

        navTabs.clear()
        items.forEachIndexed { index, (title, iconRes, url) ->
            val outValue = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)

            val tabLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundResource(outValue.resourceId)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
            }

            val iconView = ImageView(this).apply {
                setImageResource(iconRes)
                layoutParams = LinearLayout.LayoutParams(dp(23), dp(23))
            }

            val labelView = TextView(this).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setPadding(0, dp(2), 0, 0)
            }

            tabLayout.addView(iconView)
            tabLayout.addView(labelView)

            tabLayout.setOnClickListener {
                closeSearchMode()
                highlightTab(index)
                webView.loadUrl(url)
            }

            navTabs.add(NavTabViews(tabLayout, iconView, labelView, url))
            nav.addView(tabLayout)
        }

        return nav
    }

    private fun highlightTab(index: Int) {
        val activeColor = Color.parseColor("#FF3B6B")
        val inactiveColor = Color.parseColor("#AAAAAA")
        navTabs.forEachIndexed { i, tab ->
            val color = if (i == index) activeColor else inactiveColor
            tab.icon.setColorFilter(color)
            tab.label.setTextColor(color)
            tab.label.typeface = if (i == index) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun openSearchMode() {
        normalTopBar.visibility = View.GONE
        searchTopBar.visibility = View.VISIBLE
        searchInput.requestFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeSearchMode() {
        if (searchTopBar.visibility == View.VISIBLE) {
            searchTopBar.visibility = View.GONE
            normalTopBar.visibility = View.VISIBLE
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        }
    }

    private fun performSearch(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        closeSearchMode()
        val encoded = Uri.encode(query)
        webView.loadUrl("https://m.youtube.com/results?search_query=$encoded")
    }

    private fun showSettingsDialog() {
        val options = arrayOf(
            "Chặn quảng cáo",
            "Ẩn YouTube Shorts ở Trang chủ",
            "Nền đen tuyền AMOLED (#000000)"
        )
        val checked = booleanArrayOf(
            AppPrefs.isAdBlockEnabled(this),
            AppPrefs.isHideShorts(this),
            AppPrefs.isOledBlack(this)
        )

        AlertDialog.Builder(this)
            .setTitle("Cài đặt MochiTube (v${BuildConfig.VERSION_NAME})")
            .setMultiChoiceItems(options, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Áp dụng") { _, _ ->
                AppPrefs.setAdBlockEnabled(this, checked[0])
                AppPrefs.setHideShorts(this, checked[1])
                AppPrefs.setOledBlack(this, checked[2])
                applyThemeColors()
                injectScripts(webView)
                webView.reload()
            }
            .setNeutralButton("Kiểm tra cập nhật") { _, _ ->
                UpdateChecker.checkForUpdate(this, manual = true)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun applyThemeColors() {
        val color = bgColor()
        window.statusBarColor = color
        window.navigationBarColor = color
        rootContainer.setBackgroundColor(color)
        contentContainer.setBackgroundColor(color)
        topBarContainer.setBackgroundColor(color)
        bottomNavContainer.setBackgroundColor(color)
        webView.setBackgroundColor(color)
    }

    private fun updateChromeForUrl(url: String) {
        currentUrl = url
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (inPip || customView != null) {
            topBarContainer.visibility = View.GONE
            bottomNavDivider.visibility = View.GONE
            bottomNavContainer.visibility = View.GONE
            return
        }

        val isGoogleAuth = url.contains("accounts.google.com") || url.contains("accounts.youtube.com")
        val isWatch = url.contains("/watch")
        val isShorts = url.contains("/shorts")

        when {
            isGoogleAuth -> {
                topBarContainer.visibility = View.GONE
                bottomNavDivider.visibility = View.GONE
                bottomNavContainer.visibility = View.GONE
            }
            isWatch -> {
                closeSearchMode()
                topBarContainer.visibility = View.GONE
                bottomNavDivider.visibility = View.GONE
                bottomNavContainer.visibility = View.GONE
            }
            isShorts -> {
                closeSearchMode()
                topBarContainer.visibility = View.GONE
                bottomNavDivider.visibility = View.VISIBLE
                bottomNavContainer.visibility = View.VISIBLE
                highlightTab(1)
            }
            else -> {
                topBarContainer.visibility = View.VISIBLE
                bottomNavDivider.visibility = View.VISIBLE
                bottomNavContainer.visibility = View.VISIBLE
                when {
                    url.contains("/feed/subscriptions") -> highlightTab(2)
                    url.contains("/feed/library") || url.contains("/feed/you") -> highlightTab(3)
                    else -> highlightTab(0)
                }
            }
        }
    }

    private inner class MochiJsBridge {
        @JavascriptInterface
        fun onUrlChanged(url: String) {
            if (url.startsWith("http://") || url.startsWith("https://")) {
                runOnUiThread {
                    updateChromeForUrl(url)
                }
            }
        }
    }

    private fun injectScripts(view: WebView?) {
        val url = view?.url ?: currentUrl
        if (!url.contains("youtube.com", ignoreCase = true)) return
        val script = AdBlockScripts.buildInjectedJs(
            adBlockEnabled = AppPrefs.isAdBlockEnabled(this),
            hideShorts = AppPrefs.isHideShorts(this),
            oledBlack = AppPrefs.isOledBlack(this)
        )
        view?.evaluateJavascript(script, null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebSettings(settings: WebSettings) {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.userAgentString = settings.userAgentString.replace("; wv", "")
    }

    private fun createAdBlockWebViewClient(): WebViewClient {
        return object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: ""
                if (scheme == "intent" || scheme == "vnd.youtube") {
                    return true
                }
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (AppPrefs.isAdBlockEnabled(this@MainActivity) && AdBlockScripts.isAdUrl(url)) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                swipeRefresh.isRefreshing = false
                if (!url.isNullOrBlank()) {
                    updateChromeForUrl(url)
                }
                injectScripts(view)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (!url.isNullOrBlank()) {
                    updateChromeForUrl(url)
                }
                injectScripts(view)
            }
        }
    }

    private fun createFullscreenWebChromeClient(): WebChromeClient {
        return object : WebChromeClient() {
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback

                contentContainer.visibility = View.GONE
                rootContainer.addView(
                    customView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
                setSystemBarsVisible(false)
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }
        }
    }

    private fun exitFullscreen() {
        customView?.let {
            rootContainer.removeView(it)
            customView = null
        }
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        contentContainer.visibility = View.VISIBLE
        setSystemBarsVisible(true)
        updateChromeForUrl(webView.url ?: currentUrl)
    }

    private fun setSystemBarsVisible(visible: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    exitFullscreen()
                } else if (searchTopBar.visibility == View.VISIBLE) {
                    closeSearchMode()
                } else if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun isInShorts(): Boolean {
        val u = webView.url ?: currentUrl
        return u.contains("/shorts")
    }

    private fun isWatchingVideo(): Boolean {
        val u = webView.url ?: currentUrl
        return u.contains("/watch") || u.contains("/shorts")
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        updateChromeForUrl(webView.url ?: currentUrl)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isWatchingVideo()) {
            startBackgroundService()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                try {
                    enterPictureInPictureMode(params)
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        stopBackgroundService()
        UpdateChecker.resumePendingInstallIfAllowed(this)
    }

    override fun onPause() {
        super.onPause()
        if (isWatchingVideo() && !isFinishing) {
            startBackgroundService()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        stopBackgroundService()
        rootContainer.removeAllViews()
        webView.destroy()
        super.onDestroy()
    }

    private fun startBackgroundService() {
        val intent = Intent(this, BackgroundPlayService::class.java)
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (_: Exception) {
        }
    }

    private fun stopBackgroundService() {
        val intent = Intent(this, BackgroundPlayService::class.java)
        stopService(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    100
                )
            }
        }
    }
}
