package com.safin.screenzoom.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.safin.screenzoom.R
import com.safin.screenzoom.ScreenZoomApp
import com.safin.screenzoom.ui.MainActivity
import com.safin.screenzoom.ui.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class KeepAliveService : Service() {

    private var serviceScope: CoroutineScope? = null
    private var isForegroundStarted = false
    private var isStopping = false
    private var lastNotifiedBubbleVisible: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        isStopping = false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        serviceScope = scope

        scope.launch {
            ServiceBus.isBubbleVisible.collect { visible ->
                if (isForegroundStarted && !isStopping && lastNotifiedBubbleVisible != visible) {
                    updateNotification(visible)
                }
            }
        }

        scope.launch {
            ServiceBus.isOverlayRunning.collect { running ->
                if (isForegroundStarted && !isStopping && !running) {
                    stopForegroundAndSelf()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, null -> {
                if (!handleStart()) {
                    return START_NOT_STICKY
                }
            }
            ACTION_TOGGLE_BUBBLE -> {
                if (!handleToggleBubble()) {
                    return START_NOT_STICKY
                }
            }
            ACTION_STOP -> {
                handleStop()
                return START_NOT_STICKY
            }
            else -> {
                if (!isForegroundStarted) {
                    startInForeground(ServiceBus.isBubbleVisible.value)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope?.cancel()
        serviceScope = null
        if (!isStopping && ServiceBus.isOverlayRunning.value) {
            ServiceBus.setOverlayRunning(false)
            ServiceBus.setBubbleDesired(false)
            ServiceBus.setBubbleVisible(false)
            ServiceBus.sendCommand(ServiceCommand.STOP_OVERLAY)
        }
        isForegroundStarted = false
        lastNotifiedBubbleVisible = null
        super.onDestroy()
    }

    private fun handleStart(): Boolean {
        if (!PermissionHelper.isAccessibilityServiceEnabled(this)) {
            if (!isForegroundStarted) {
                startInForeground(bubbleVisible = false)
            }
            ServiceBus.setOverlayRunning(false)
            stopForegroundAndSelf()
            return false
        }
        isStopping = false
        ServiceBus.setOverlayRunning(true)
        ServiceBus.setBubbleDesired(true)
        startInForeground(bubbleVisible = ServiceBus.isBubbleVisible.value)
        ServiceBus.sendCommand(ServiceCommand.SHOW_BUBBLE)
        return true
    }

    private fun handleToggleBubble(): Boolean {
        if (!PermissionHelper.isAccessibilityServiceEnabled(this)) {
            ServiceBus.setOverlayRunning(false)
            stopForegroundAndSelf()
            return false
        }
        isStopping = false
        if (!ServiceBus.isOverlayRunning.value) {
            ServiceBus.setOverlayRunning(true)
        }
        if (!isForegroundStarted) {
            startInForeground(bubbleVisible = ServiceBus.isBubbleVisible.value)
        }

        val nextDesired = !ServiceBus.isBubbleVisible.value
        ServiceBus.setBubbleDesired(nextDesired)

        if (!ServiceBus.isAccessibilityConnected.value) {
            ServiceBus.setBubbleVisible(false)
            if (lastNotifiedBubbleVisible != false) {
                updateNotification(false)
            }
            return true
        }

        ServiceBus.sendCommand(
            if (nextDesired) ServiceCommand.SHOW_BUBBLE else ServiceCommand.HIDE_BUBBLE,
        )
        val actualVisible = ServiceBus.isBubbleVisible.value
        if (lastNotifiedBubbleVisible != actualVisible) {
            updateNotification(actualVisible)
        }
        return true
    }

    private fun handleStop() {
        isStopping = true
        ServiceBus.setOverlayRunning(false)
        ServiceBus.setBubbleDesired(false)
        ServiceBus.setBubbleVisible(false)
        ServiceBus.sendCommand(ServiceCommand.STOP_OVERLAY)
        isForegroundStarted = false
        lastNotifiedBubbleVisible = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopForegroundAndSelf() {
        isStopping = true
        ServiceBus.setBubbleDesired(false)
        ServiceBus.setBubbleVisible(false)
        isForegroundStarted = false
        lastNotifiedBubbleVisible = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startInForeground(bubbleVisible: Boolean) {
        val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(bubbleVisible),
            foregroundServiceType,
        )
        isForegroundStarted = true
        lastNotifiedBubbleVisible = bubbleVisible
    }

    private fun updateNotification(bubbleVisible: Boolean) {
        if (!isForegroundStarted) {
            startInForeground(bubbleVisible)
            return
        }
        val notificationManager = getSystemService(NotificationManager::class.java) ?: return
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(bubbleVisible))
            lastNotifiedBubbleVisible = bubbleVisible
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to update notification; POST_NOTIFICATIONS permission missing", e)
        }
    }

    private fun buildNotification(bubbleVisible: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = Intent(this, KeepAliveService::class.java).apply {
            action = ACTION_TOGGLE_BUBBLE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_TOGGLE_BUBBLE,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, KeepAliveService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentTextRes = if (bubbleVisible) {
            R.string.notif_text_bubble_shown
        } else {
            R.string.notif_text_bubble_hidden
        }
        val toggleLabelRes = if (bubbleVisible) {
            R.string.notif_action_hide
        } else {
            R.string.notif_action_show
        }

        return NotificationCompat.Builder(this, ScreenZoomApp.CHANNEL_ID_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_zoom_lens)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(getString(R.string.notif_title_running))
            .setContentText(getString(contentTextRes))
            .setContentIntent(openAppPendingIntent)
            .addAction(R.drawable.ic_visibility, getString(toggleLabelRes), togglePendingIntent)
            .addAction(R.drawable.ic_stop, getString(R.string.notif_action_stop), stopPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "KeepAliveService"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.safin.screenzoom.action.START"
        const val ACTION_TOGGLE_BUBBLE = "com.safin.screenzoom.action.TOGGLE_BUBBLE"
        const val ACTION_STOP = "com.safin.screenzoom.action.STOP"

        private const val REQUEST_CODE_OPEN_APP = 100
        private const val REQUEST_CODE_TOGGLE_BUBBLE = 101
        private const val REQUEST_CODE_STOP = 102

        fun start(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: IllegalStateException) {
                ServiceBus.setOverlayRunning(false)
                ServiceBus.setBubbleDesired(false)
                ServiceBus.setBubbleVisible(false)
                ServiceBus.sendCommand(ServiceCommand.STOP_OVERLAY)
                context.stopService(Intent(context, KeepAliveService::class.java))
            }
        }
    }
}
