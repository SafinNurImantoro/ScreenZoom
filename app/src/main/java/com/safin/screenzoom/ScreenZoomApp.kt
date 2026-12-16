package com.safin.screenzoom

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class ScreenZoomApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createKeepAliveNotificationChannel()
    }

    private fun createKeepAliveNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID_KEEP_ALIVE,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager?.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID_KEEP_ALIVE = "screenzoom_keep_alive"
    }
}
