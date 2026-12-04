package com.example.service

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
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.session.FlowSessionCoordinator
import kotlin.math.roundToInt

private const val TAG = "FloatingPillService"
private const val CHANNEL_ID = "flowmic_floating_pill_channel"
private const val NOTIFICATION_ID = 4109

/**
 * Ultra-lightweight microphone foreground service that keeps the draggable FlowMic pill
 * floating above Gboard even when the main app UI is closed.
 */
class FloatingPillService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    companion object {
        const val ACTION_START = "com.example.flowmic.ACTION_START_PILL"
        const val ACTION_STOP = "com.example.flowmic.ACTION_STOP_PILL"

        fun start(context: Context) {
            val intent = Intent(context, FloatingPillService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingPillService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var overlayLayoutParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        FlowSessionCoordinator.initialize(applicationContext)
        createNotificationChannel()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission not granted; stopping FloatingPillService")
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundSafely()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        attachOverlayIfNeeded()
        FlowSessionCoordinator.setFloatingPillRunning(true)

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        FlowSessionCoordinator.setFloatingPillRunning(false)
        detachOverlay()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    private fun startForegroundSafely() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground microphone service", e)
            stopSelf()
        }
    }

    private fun attachOverlayIfNeeded() {
        if (overlayView != null) return

        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels
        val style = FlowSessionCoordinator.settings.value.pillStyle

        val initialX = ((screenWidth - 220 * metrics.density) * style.normalizedX).roundToInt().coerceAtLeast(16)
        val initialY = (screenHeight * style.normalizedY).roundToInt().coerceIn(80, screenHeight - 180)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            // FLAG_NOT_FOCUSABLE ensures Gboard stays open and never loses active input focus!
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }
        overlayLayoutParams = params

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingPillService)
            setViewTreeSavedStateRegistryOwner(this@FloatingPillService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                FloatingPillOverlayRoot(
                    onDragDelta = { dx, dy ->
                        val wm = windowManager ?: return@FloatingPillOverlayRoot
                        val lp = overlayLayoutParams ?: return@FloatingPillOverlayRoot
                        val dm = resources.displayMetrics
                        val viewW = width.takeIf { it > 0 } ?: (180 * dm.density).roundToInt()
                        val viewH = height.takeIf { it > 0 } ?: (52 * dm.density).roundToInt()
                        lp.x = (lp.x + dx.roundToInt()).coerceIn(8, (dm.widthPixels - viewW - 8).coerceAtLeast(8))
                        lp.y = (lp.y + dy.roundToInt()).coerceIn(48, (dm.heightPixels - viewH - 48).coerceAtLeast(48))
                        runCatching { wm.updateViewLayout(this, lp) }
                    },
                    onDragEnd = {
                        val wm = windowManager ?: return@FloatingPillOverlayRoot
                        val lp = overlayLayoutParams ?: return@FloatingPillOverlayRoot
                        val dm = resources.displayMetrics
                        val viewW = width.takeIf { it > 0 } ?: (180 * dm.density).roundToInt()
                        val maxX = (dm.widthPixels - viewW - 16).coerceAtLeast(16)
                        if (FlowSessionCoordinator.settings.value.pillStyle.snapToEdge) {
                            val centerX = lp.x + viewW / 2
                            lp.x = if (centerX < dm.widthPixels / 2) 16 else maxX
                            runCatching { wm.updateViewLayout(this, lp) }
                        }
                        val normX = (lp.x.toFloat() / maxX.toFloat()).coerceIn(0f, 1f)
                        val normY = (lp.y.toFloat() / dm.heightPixels.toFloat()).coerceIn(0.08f, 0.90f)
                        FlowSessionCoordinator.updatePillStyle { current ->
                            current.copy(normalizedX = normX, normalizedY = normY)
                        }
                    },
                    onOpenStudio = {
                        val openIntent = Intent(this@FloatingPillService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(openIntent)
                    },
                    onStopService = {
                        stopSelf()
                    },
                )
            }
        }

        runCatching {
            windowManager?.addView(composeView, params)
            overlayView = composeView
        }.onFailure {
            Log.e(TAG, "Failed to attach floating overlay view", it)
            stopSelf()
        }
    }

    private fun detachOverlay() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
        overlayLayoutParams = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingPillService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.notification_title_ready))
            .setContentText("Tap the floating pill anywhere above Gboard to dictate.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notification_action_open), openPending)
            .addAction(0, getString(R.string.notification_action_stop), stopPending)
            .build()
    }
}
