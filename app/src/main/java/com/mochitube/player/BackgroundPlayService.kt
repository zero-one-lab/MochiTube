package com.mochitube.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

class BackgroundPlayService : Service() {

    companion object {
        const val CHANNEL_ID = "mochitube_media_playback"
        const val NOTIF_ID = 1001

        const val ACTION_UPDATE = "com.mochitube.player.ACTION_BG_UPDATE"
        const val ACTION_PLAY = "com.mochitube.player.ACTION_MEDIA_PLAY"
        const val ACTION_PAUSE = "com.mochitube.player.ACTION_MEDIA_PAUSE"
        const val ACTION_PLAY_PAUSE = "com.mochitube.player.ACTION_MEDIA_PLAY_PAUSE"
        const val ACTION_NEXT = "com.mochitube.player.ACTION_MEDIA_NEXT"
        const val ACTION_PREV = "com.mochitube.player.ACTION_MEDIA_PREV"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        private const val WAKELOCK_TIMEOUT_MS = 6L * 60L * 60L * 1000L
    }

    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var currentTitle: String = "MochiTube"
    private var isPlaying: Boolean = true
    private var pausedByTransientLoss: Boolean = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientLoss = false
                if (isPlaying) {
                    isPlaying = false
                    releaseWakeLock()
                    dispatchToPlayer(ACTION_PAUSE)
                    refreshNotification()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isPlaying) {
                    pausedByTransientLoss = true
                    isPlaying = false
                    releaseWakeLock()
                    dispatchToPlayer(ACTION_PAUSE)
                    refreshNotification()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByTransientLoss) {
                    pausedByTransientLoss = false
                    isPlaying = true
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PLAY)
                    refreshNotification()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        mediaSession = MediaSession(this, "MochiTubeSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    pausedByTransientLoss = false
                    isPlaying = true
                    requestAudioFocus()
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PLAY)
                    refreshNotification()
                }

                override fun onPause() {
                    pausedByTransientLoss = false
                    isPlaying = false
                    releaseWakeLock()
                    abandonAudioFocus()
                    dispatchToPlayer(ACTION_PAUSE)
                    refreshNotification()
                }

                override fun onSkipToNext() {
                    pausedByTransientLoss = false
                    isPlaying = true
                    requestAudioFocus()
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_NEXT)
                    refreshNotification()
                }

                override fun onSkipToPrevious() {
                    pausedByTransientLoss = false
                    isPlaying = true
                    requestAudioFocus()
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PREV)
                    refreshNotification()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                pausedByTransientLoss = false
                isPlaying = !isPlaying
                if (isPlaying) {
                    requestAudioFocus()
                    acquireWakeLock()
                    dispatchToPlayer(ACTION_PLAY)
                } else {
                    releaseWakeLock()
                    abandonAudioFocus()
                    dispatchToPlayer(ACTION_PAUSE)
                }
            }
            ACTION_PLAY -> {
                pausedByTransientLoss = false
                isPlaying = true
                requestAudioFocus()
                acquireWakeLock()
                dispatchToPlayer(ACTION_PLAY)
            }
            ACTION_PAUSE -> {
                pausedByTransientLoss = false
                isPlaying = false
                releaseWakeLock()
                abandonAudioFocus()
                dispatchToPlayer(ACTION_PAUSE)
            }
            ACTION_NEXT -> {
                pausedByTransientLoss = false
                isPlaying = true
                requestAudioFocus()
                acquireWakeLock()
                dispatchToPlayer(ACTION_NEXT)
            }
            ACTION_PREV -> {
                pausedByTransientLoss = false
                isPlaying = true
                requestAudioFocus()
                acquireWakeLock()
                dispatchToPlayer(ACTION_PREV)
            }
            ACTION_UPDATE, null -> {
                val incomingTitle = intent?.getStringExtra(EXTRA_TITLE)
                if (!incomingTitle.isNullOrBlank()) {
                    currentTitle = incomingTitle
                }
                if (intent?.hasExtra(EXTRA_IS_PLAYING) == true) {
                    isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, true)
                }
                if (isPlaying) {
                    pausedByTransientLoss = false
                    requestAudioFocus()
                    acquireWakeLock()
                } else {
                    releaseWakeLock()
                    if (!pausedByTransientLoss) {
                        abandonAudioFocus()
                    }
                }
            }
        }

        syncSessionState()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_STICKY
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
                .also { audioFocusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusListener)
        }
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

        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "MochiTube")
            .build()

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
        pausedByTransientLoss = false
        releaseWakeLock()
        abandonAudioFocus()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
