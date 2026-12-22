package com.liquidglass.launcher.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.liquidglass.launcher.LiquidGlassApp
import com.liquidglass.launcher.R
import com.liquidglass.launcher.lockscreen.DepthLockscreenActivity
import com.liquidglass.launcher.settings.SettingsActivity

/**
 * Optional lightweight companion service that listens for ACTION_SCREEN_OFF / ON
 * so users who enable "Auto-Show Depth Lockscreen" get the liquid glass lockscreen
 * when waking their phone. Respects Android security (never bypasses PIN/biometrics).
 */
class LockscreenMonitorService : Service() {

    private var screenReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafe()
        registerScreenReceiver()
    }

    private fun startForegroundSafe() {
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, SettingsActivity::class.java),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val notif: Notification = NotificationCompat.Builder(this, LiquidGlassApp.CHANNEL_LOCKSCREEN)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Liquid Glass Depth Lockscreen")
            .setContentText("Ready when screen wakes • Tap for settings")
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1042, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1042, notif)
        }
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF && LiquidGlassApp.prefs.lockscreenAutoShow) {
                    val i = Intent(this@LockscreenMonitorService, DepthLockscreenActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    }
                    try {
                        startActivity(i)
                    } catch (_: Exception) {
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        screenReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun syncState(context: Context, enabled: Boolean) {
            val i = Intent(context, LockscreenMonitorService::class.java)
            try {
                if (enabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
                    else context.startService(i)
                } else {
                    context.stopService(i)
                }
            } catch (_: Exception) {
            }
        }
    }
}
