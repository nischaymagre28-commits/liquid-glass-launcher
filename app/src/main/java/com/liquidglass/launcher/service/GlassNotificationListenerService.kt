package com.liquidglass.launcher.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.liquidglass.launcher.data.GlassNotification
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Real NotificationListenerService powering:
 * - Floating Liquid Glass transparent notification banners
 * - Live glass notification badges on app icons
 * - Liquid Glass Notification Center panel
 * - Depth Lockscreen notification stack
 */
class GlassNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        syncActive()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val gn = toGlassNotification(sbn) ?: return
        upsertNotification(gn, notifyNew = true)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        notifications.removeAll { it.key == sbn.key }
        notifyListeners(null)
    }

    private fun syncActive() {
        try {
            val active = activeNotifications ?: return
            notifications.removeAll { !it.isDemo }
            for (sbn in active) {
                if (sbn.packageName == packageName) continue
                toGlassNotification(sbn)?.let { notifications.add(it) }
            }
            notifications.sortByDescending { it.timestamp }
            notifyListeners(null)
        } catch (_: Exception) {
        }
    }

    private fun toGlassNotification(sbn: StatusBarNotification): GlassNotification? {
        val n = sbn.notification ?: return null
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
        val extras = n.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return null

        val appName = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.')
        }
        val color = if (n.color != 0) n.color else Color.parseColor("#6BD5FF")

        return GlassNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = if (title.isNotEmpty()) title else appName,
            text = text,
            timestamp = sbn.postTime,
            contentIntent = n.contentIntent,
            accentColor = color,
            isDemo = false
        )
    }

    companion object {
        private val mainHandler = Handler(Looper.getMainLooper())
        val notifications = CopyOnWriteArrayList<GlassNotification>()
        private val listeners = CopyOnWriteArrayList<(List<GlassNotification>, GlassNotification?) -> Unit>()
        @Volatile
        private var instance: GlassNotificationListenerService? = null

        fun addListener(l: (List<GlassNotification>, GlassNotification?) -> Unit) {
            if (!listeners.contains(l)) listeners.add(l)
        }

        fun removeListener(l: (List<GlassNotification>, GlassNotification?) -> Unit) {
            listeners.remove(l)
        }

        private fun upsertNotification(gn: GlassNotification, notifyNew: Boolean) {
            notifications.removeAll { it.key == gn.key }
            notifications.add(0, gn)
            while (notifications.size > 25) notifications.removeAt(notifications.lastIndex)
            notifyListeners(if (notifyNew) gn else null)
        }

        private fun notifyListeners(latest: GlassNotification?) {
            val snapshot = ArrayList(notifications)
            mainHandler.post {
                for (l in listeners) l(snapshot, latest)
            }
        }

        fun dismiss(key: String) {
            notifications.removeAll { it.key == key }
            try {
                instance?.cancelNotification(key)
            } catch (_: Exception) {
            }
            notifyListeners(null)
        }

        fun clearAll() {
            notifications.clear()
            try {
                instance?.cancelAllNotifications()
            } catch (_: Exception) {
            }
            notifyListeners(null)
        }

        fun countForPackage(pkg: String): Int {
            var c = 0
            for (n in notifications) if (n.packageName == pkg) c++
            return c
        }

        fun isAccessEnabled(context: Context): Boolean {
            return try {
                val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
                val cn = ComponentName(context, GlassNotificationListenerService::class.java)
                flat.contains(cn.flattenToString()) || flat.contains(context.packageName)
            } catch (_: Exception) {
                false
            }
        }

        fun openAccessSettings(context: Context) {
            try {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }

        fun emitDemoNotification(context: Context) {
            val samples = listOf(
                Triple("Instagram", "Aarav liked your reel", "✨ Liquid Glass UI looks insane!"),
                Triple("Messages", "Priya", "Check out the new water drop animation 💧"),
                Triple("Gmail", "Liquid Glass Studio", "Depth Clock & Lockscreen are live on your phone.")
            )
            val pick = samples[(System.currentTimeMillis() / 1000L % samples.size).toInt()]
            val colors = intArrayOf(
                Color.parseColor("#FF6FA8"),
                Color.parseColor("#4EE69E"),
                Color.parseColor("#67CFFF")
            )
            val gn = GlassNotification(
                key = "demo_${System.currentTimeMillis()}",
                packageName = context.packageName,
                appName = pick.first,
                title = pick.second,
                text = pick.third,
                timestamp = System.currentTimeMillis(),
                contentIntent = null,
                accentColor = colors[(System.currentTimeMillis() % colors.size).toInt()],
                isDemo = true
            )
            upsertNotification(gn, notifyNew = true)
        }
    }
}
