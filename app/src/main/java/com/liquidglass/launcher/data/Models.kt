package com.liquidglass.launcher.data

import android.app.PendingIntent
import android.content.ComponentName

/**
 * Core home screen models. NO app drawer — every installed app lives directly
 * on home screen pages or inside glass folders or the dock.
 */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String
) {
    val key: String get() = "$packageName/$activityName"
    val component: ComponentName get() = ComponentName(packageName, activityName)
}

sealed class HomeItem {
    abstract val id: String

    data class AppShortcut(
        override val id: String,
        val packageName: String,
        val activityName: String,
        var customLabel: String? = null
    ) : HomeItem() {
        val key: String get() = "$packageName/$activityName"
    }

    data class FolderItem(
        override val id: String,
        var name: String,
        val items: MutableList<AppShortcut> = mutableListOf()
    ) : HomeItem()
}

data class GlassNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val contentIntent: PendingIntent?,
    val accentColor: Int,
    val isDemo: Boolean = false
)
