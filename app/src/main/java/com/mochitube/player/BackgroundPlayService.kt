package com.mochitube.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.min

class BackgroundPlayService : Service() {

    companion object {
        const val CHANNEL_ID = "mochitube_media_playback"
        const val NOTIF_ID = 1001

        const val ACTION_UPDATE = "com.mochitube.player.ACTION_BG_UPDATE"
        const val ACTION_STOP = "com.mochitube.player.ACTION_BG_STOP"
        const val ACTION_PLAY = "com.mochitube.player.ACTION_MEDIA_PLAY"
        const val ACTION_PAUSE = "com.mochitube.player.ACTION_MEDIA_PAUSE"
        const val ACTION_PLAY_PAUSE = "com.mochitube.player.ACTION_MEDIA_PLAY_PAUSE"
        const val ACTION_NEXT = "com.mochitube.player.ACTION_MEDIA_NEXT"
        const val ACTION_PREV = "com.mochitube.player.ACTION_MEDIA_PREV"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_VIDEO_ID = "extra_video_id"

        private const val WAKELOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val thumbExecutor = Executors.newSingleThreadExecutor()
    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var brandArt: Bitmap? = null
    private var videoThumbArt: Bitmap? = null
    private var lastThumbVideoId: String = ""
    private var currentTitle: String = "MochiTube"
    private var isPlaying: Boolean = true

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        brandArt = runCatching {
            BitmapFactory.decodeResource(resources, R.drawable.ic_mochi_brand)
        }.getOrNull()

        mediaSession = MediaSession(this, "MochiTubeSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    isPlaying = true
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PLAY)
                    refreshNotification()
                }

                override fun onPause() {
                    isPlaying = false
                    releaseWakeLock()
                    dispatchToPlayer(ACTION_PAUSE)
                    refreshNotification()
                }

                override fun onSkipToNext() {
                    isPlaying = true
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_NEXT)
                    refreshNotification()
                }

                override fun onSkipToPrevious() {
                    isPlaying = true
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PREV)
                    refreshNotification()
                }
            })
            isActive = true
        }
        syncSessionState()
        ensureForeground(buildNotification())
    }

    private fun ensureForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // intent == null: hệ thống tự dựng lại service sau khi app bị kill, không còn WebView để phát
        if (intent == null || intent.action == ACTION_STOP) {
            ensureForeground(buildNotification())
            releaseWakeLock()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_PLAY_PAUSE -> {
                isPlaying = !isPlaying
                if (isPlaying) {
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PLAY)
                } else {
                    releaseWakeLock()
                    dispatchToPlayer(ACTION_PAUSE)
                }
            }
            ACTION_PLAY -> {
                isPlaying = true
                acquireWakeLock()
                dispatchToPlayer(ACTION_PLAY)
            }
            ACTION_PAUSE -> {
                isPlaying = false
                releaseWakeLock()
                dispatchToPlayer(ACTION_PAUSE)
            }
            ACTION_NEXT -> {
                isPlaying = true
                acquireWakeLock()
                dispatchToPlayer(ACTION_NEXT)
            }
            ACTION_PREV -> {
                isPlaying = true
                acquireWakeLock()
                dispatchToPlayer(ACTION_PREV)
            }
            ACTION_UPDATE -> {
                val incomingTitle = intent.getStringExtra(EXTRA_TITLE)
                if (!incomingTitle.isNullOrBlank()) {
                    currentTitle = incomingTitle
                }
                if (intent.hasExtra(EXTRA_IS_PLAYING)) {
                    isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, true)
                }
                val incomingVid = intent.getStringExtra(EXTRA_VIDEO_ID)?.trim().orEmpty()
                if (incomingVid.isNotEmpty() && incomingVid != lastThumbVideoId) {
                    loadVideoThumbnail(incomingVid)
                }
                if (isPlaying) acquireWakeLock() else releaseWakeLock()
            }
        }

        syncSessionState()
        ensureForeground(buildNotification())
        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val lock = wakeLock ?: pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "MochiTube:MediaPlaybackWakeLock"
        ).apply {
            setReferenceCounted(false)
            wakeLock = this
        }
        if (!lock.isHeld) {
            runCatching { lock.acquire(WAKELOCK_TIMEOUT_MS) }
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        if (lock.isHeld) {
            runCatching { lock.release() }
        }
    }

    private fun dispatchToPlayer(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
    }

    private fun refreshNotification() {
        syncSessionState()
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIF_ID, buildNotification())
    }

    private fun activeArtBitmap(): Bitmap? = videoThumbArt ?: brandArt

    private fun makeRoundedSquareBitmap(src: Bitmap, outSize: Int = 256): Bitmap {
        val side = min(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val square = Bitmap.createBitmap(src, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(square, outSize, outSize, true)
        if (square !== src && square !== scaled) square.recycle()

        val out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = outSize * 0.22f
        canvas.drawRoundRect(RectF(0f, 0f, outSize.toFloat(), outSize.toFloat()), radius, radius, paint)
        scaled.recycle()
        return out
    }

    private fun fetchBitmap(urlStr: String): Bitmap? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", "MochiTube-Android")
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val decoded = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                conn.disconnect()
                decoded
            } else {
                conn.disconnect()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadVideoThumbnail(videoId: String) {
        lastThumbVideoId = videoId
        thumbExecutor.execute {
            val raw = fetchBitmap("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                ?: fetchBitmap("https://i.ytimg.com/vi/$videoId/mqdefault.jpg")
                ?: fetchBitmap("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")?.let { hq ->
                    // hqdefault (480x360) has 12.5% black bars top & bottom — strip them first
                    val bar = (hq.height * 0.13f).toInt()
                    val innerH = (hq.height - bar * 2).coerceAtLeast(1)
                    val trimmed = Bitmap.createBitmap(hq, 0, bar, hq.width, innerH)
                    if (trimmed !== hq) hq.recycle()
                    trimmed
                }
            val bmp = raw?.let {
                val rounded = makeRoundedSquareBitmap(it, 256)
                it.recycle()
                rounded
            }
            if (bmp != null && lastThumbVideoId == videoId) {
                mainHandler.post {
                    if (lastThumbVideoId == videoId && mediaSession != null) {
                        videoThumbArt = bmp
                        refreshNotification()
                    }
                }
            }
        }
    }

    private fun syncSessionState() {
        val session = mediaSession ?: return
        val allowedActions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS

        val playbackState = PlaybackState.Builder()
            .setActions(allowedActions)
            .setState(
                if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                if (isPlaying) 1.0f else 0.0f
            )
            .build()

        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "MochiTube")
        activeArtBitmap()?.let { bmp ->
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, bmp)
        }
        val metadata = metaBuilder.build()

        session.setPlaybackState(playbackState)
        session.setMetadata(metadata)
    }

    private fun actionIntent(action: String, code: Int): PendingIntent {
        val intent = Intent(this, BackgroundPlayService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            "Trước",
            actionIntent(ACTION_PREV, 10)
        ).build()

        val toggleIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val toggleLabel = if (isPlaying) "Tạm dừng" else "Phát"
        val toggleAction = Notification.Action.Builder(
            Icon.createWithResource(this, toggleIcon),
            toggleLabel,
            actionIntent(ACTION_PLAY_PAUSE, 11)
        ).build()

        val nextAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "Tiếp theo",
            actionIntent(ACTION_NEXT, 12)
        ).build()

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val style = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { style.setMediaSession(it) }

        activeArtBitmap()?.let { builder.setLargeIcon(it) }

        return builder
            .setSmallIcon(R.drawable.ic_notif_play)
            .setContentTitle(currentTitle)
            .setContentText(if (isPlaying) "Đang phát nền" else "Đã tạm dừng")
            .setContentIntent(openPending)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(prevAction)
            .addAction(toggleAction)
            .addAction(nextAction)
            .setStyle(style)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Điều khiển phát nhạc MochiTube",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hiện nút Trước, Tạm dừng/Phát và Tiếp theo khi phát nền"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        thumbExecutor.shutdownNow()
        releaseWakeLock()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        brandArt = null
        videoThumbArt = null
        lastThumbVideoId = ""
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
