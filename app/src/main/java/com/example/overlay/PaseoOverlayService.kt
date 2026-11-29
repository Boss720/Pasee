package com.example.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.PaseoApplication
import com.example.R
import com.example.model.ConnectionStatus
import com.example.model.PaseoPreferences
import com.example.model.PaseoTelemetryState
import com.example.ui.theme.PaseoHudTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class PaseoOverlayService : Service() {

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        private const val CHANNEL_ID = "paseo_overlay_channel"
        private const val NOTIFICATION_ID = 4107

        fun start(context: Context) {
            val intent = Intent(context, PaseoOverlayService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PaseoOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var snapAnimator: ValueAnimator? = null

    private var isCompactState by mutableStateOf(false)
    private var currentPrefs: PaseoPreferences = PaseoPreferences()

    private val appContainer: PaseoApplication
        get() = application as PaseoApplication

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            appContainer.paseoRepository.setOverlayRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(appContainer.paseoRepository.telemetryState.value)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)

        if (overlayView == null) {
            serviceScope.launch {
                val prefs = appContainer.preferencesRepository.preferencesFlow.first()
                currentPrefs = prefs
                isCompactState = prefs.overlayStartCompact
                attachOverlayWindow()
                appContainer.paseoRepository.setOverlayRunning(true)

                // Auto-connect if currently disconnected
                if (appContainer.paseoRepository.telemetryState.value.connectionStatus is ConnectionStatus.Disconnected) {
                    appContainer.paseoRepository.connect(prefs)
                }
            }
            observeTelemetryForNotification()
            observePreferences()
        }

        return START_STICKY
    }

    private fun observePreferences() {
        serviceScope.launch {
            appContainer.preferencesRepository.preferencesFlow.collect { prefs ->
                currentPrefs = prefs
            }
        }
    }

    private fun observeTelemetryForNotification() {
        serviceScope.launch {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            appContainer.paseoRepository.telemetryState.collect { telemetry ->
                nm.notify(NOTIFICATION_ID, buildNotification(telemetry))
            }
        }
    }

    private fun attachOverlayWindow() {
        if (!Settings.canDrawOverlays(this) || overlayView != null) return

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val density = resources.displayMetrics.density
        val initialX = (16 * density).roundToInt()
        val initialY = (110 * density).roundToInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        val owner = OverlayLifecycleOwner()
        owner.performAttach()

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)

            setContent {
                val telemetry by appContainer.paseoRepository.telemetryState.collectAsState()
                val prefs by appContainer.preferencesRepository.preferencesFlow.collectAsState(initial = currentPrefs)

                PaseoHudTheme(darkTheme = true) {
                    PaseoFloatingOverlayHud(
                        telemetry = telemetry,
                        preferences = prefs,
                        isCompact = isCompactState,
                        onToggleCompact = {
                            isCompactState = !isCompactState
                            if (isCompactState && prefs.overlaySnapToEdge) {
                                post { snapToNearestEdge() }
                            }
                        },
                        onDragDelta = { dx, dy ->
                            updateWindowPosition(dx, dy)
                        },
                        onDragEnd = {
                            if (isCompactState && prefs.overlaySnapToEdge) {
                                snapToNearestEdge()
                            }
                        },
                        onReconnect = {
                            val repo = appContainer.paseoRepository
                            if (telemetry.connectionStatus is ConnectionStatus.Connected) {
                                repo.requestWorkspaceRefresh()
                            } else {
                                repo.connect(prefs)
                            }
                        },
                        onOpenApp = { openMainActivity() },
                        onCloseOverlay = { stopSelf() },
                        onApprove = { id -> appContainer.paseoRepository.sendApprovalDecision(id, true) },
                        onDeny = { id -> appContainer.paseoRepository.sendApprovalDecision(id, false) }
                    )
                }
            }
        }

        runCatching {
            windowManager.addView(composeView, params)
            overlayView = composeView
            overlayParams = params
            lifecycleOwner = owner
        }.onFailure {
            owner.performDetach()
            appContainer.paseoRepository.setOverlayRunning(false)
            stopSelf()
        }
    }

    private fun updateWindowPosition(dx: Float, dy: Float) {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        snapAnimator?.cancel()

        val metrics = resources.displayMetrics
        val maxX = (metrics.widthPixels - view.width).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - view.height).coerceAtLeast(0)

        params.x = (params.x + dx.roundToInt()).coerceIn(0, maxX)
        params.y = (params.y + dy.roundToInt()).coerceIn(0, maxY)

        runCatching {
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun snapToNearestEdge() {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        val metrics = resources.displayMetrics
        val marginPx = (12 * metrics.density).roundToInt()
        val viewWidth = view.width.takeIf { it > 0 } ?: (180 * metrics.density).roundToInt()
        val maxX = (metrics.widthPixels - viewWidth - marginPx).coerceAtLeast(marginPx)
        val centerX = params.x + viewWidth / 2
        val targetX = if (centerX < metrics.widthPixels / 2) marginPx else maxX

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching {
                    windowManager.updateViewLayout(view, params)
                }
            }
            start()
        }
    }

    private fun openMainActivity() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(launchIntent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.overlay_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(telemetry: PaseoTelemetryState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PaseoOverlayService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ws = telemetry.activeWorkspace
        val body = if (ws != null) {
            getString(R.string.overlay_notif_watching, ws.name, (ws.progress * 100).toInt())
        } else {
            getString(R.string.overlay_notif_disconnected)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(getString(R.string.overlay_notif_title))
            .setContentText(body)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.overlay_notif_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        overlayView = null
        overlayParams = null
        lifecycleOwner?.performDetach()
        lifecycleOwner = null
        appContainer.paseoRepository.setOverlayRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }
}
