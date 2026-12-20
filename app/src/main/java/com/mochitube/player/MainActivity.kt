package com.mochitube.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.*
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Rational
import android.util.TypedValue
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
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
    private fun fullLp(): FrameLayout.LayoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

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
        ContextCompat.registerReceiver(this, mediaControlReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        rootFrame = FrameLayout(this).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }
        shellColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = fullLp() }
        headerFrame = createHeader()
        navDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#242424"))
        }
        bottomBar = createBottomBar()

        val web = BackgroundWebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            configureWebSettings(settings)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            addJavascriptInterface(Bridge(), "MochiBridge")
            webViewClient = buildWebClient()
            webChromeClient = buildChromeClient()
            setOnTouchListener { v, ev -> handleVideoSwipeDown(v, ev) }
        }
        playerWebView = web
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(web, true)
        }

        pullRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT
