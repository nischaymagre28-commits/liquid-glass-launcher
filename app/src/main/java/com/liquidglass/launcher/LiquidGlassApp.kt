package com.liquidglass.launcher

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.liquidglass.launcher.data.Prefs

class LiquidGlassApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_LOCKSCREEN,
                "Depth Lockscreen Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the optional Liquid Glass depth lockscreen ready when waking the screen."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_LOCKSCREEN = "lg_lockscreen_service"
        lateinit var instance: LiquidGlassApp
            private set
        lateinit var prefs: Prefs
            private set
    }
}
