package com.liquidglass.launcher.data

import android.content.Context
import android.content.SharedPreferences

/**
 * All Liquid Glass Launcher customization settings with sensible defaults
 * tuned to match the ultra-glossy liquid glass aesthetic out of the box.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("liquid_glass_prefs", Context.MODE_PRIVATE)

    // --- Theme & Glass ---
    var glassTransparency: Int get() = sp.getInt("glass_transparency", 68); set(v) = sp.edit().putInt("glass_transparency", v).apply() // 0..100
    var glassBlurStrength: Int get() = sp.getInt("glass_blur", 75); set(v) = sp.edit().putInt("glass_blur", v).apply()
    var rainbowBorder: Boolean get() = sp.getBoolean("rainbow_border", true); set(v) = sp.edit().putBoolean("rainbow_border", v).apply()
    var glassTintMode: Int get() = sp.getInt("glass_tint_mode", 0); set(v) = sp.edit().putInt("glass_tint_mode", v).apply() // 0=Auto, 1=Light Crystal, 2=Dark Obsidian, 3=Pastel Aura
    var accentColorIndex: Int get() = sp.getInt("accent_color", 0); set(v) = sp.edit().putInt("accent_color", v).apply() // 0=Prism, 1=Cyan, 2=Pink, 3=Emerald, 4=Violet, 5=Gold

    // --- Icons & Animated Icon Effects ---
    var iconStyle: Int get() = sp.getInt("icon_style", 0); set(v) = sp.edit().putInt("icon_style", v).apply()
    // 0=Crystal Clear, 1=Aqua Jelly (droplets), 2=Prism Rainbow, 3=Frosted Pebble, 4=Wavy Orb, 5=Original+Glass
    var useSignatureIcons: Boolean get() = sp.getBoolean("use_sig_icons", true); set(v) = sp.edit().putBoolean("use_sig_icons", v).apply()
    var iconSizePercent: Int get() = sp.getInt("icon_size", 100); set(v) = sp.edit().putInt("icon_size", v).apply() // 75..125
    var iconCornerPercent: Int get() = sp.getInt("icon_corner", 26); set(v) = sp.edit().putInt("icon_corner", v).apply() // 10..50
    var showLabels: Boolean get() = sp.getBoolean("show_labels", true); set(v) = sp.edit().putBoolean("show_labels", v).apply()
    var labelShadow: Boolean get() = sp.getBoolean("label_shadow", true); set(v) = sp.edit().putBoolean("label_shadow", v).apply()
    var iconAnimationMode: Int get() = sp.getInt("icon_anim_mode", 0); set(v) = sp.edit().putInt("icon_anim_mode", v).apply()
    // 0=Combo All (Sliding+Jumping+Live), 1=Live Ambient, 2=Jumping Bounce, 3=Sliding Cascade, 4=Jelly Squash, 5=Tilt 3D, 6=Off
    var iconAnimSpeed: Int get() = sp.getInt("icon_anim_speed", 100); set(v) = sp.edit().putInt("icon_anim_speed", v).apply() // 50..200
    var iconAnimIntensity: Int get() = sp.getInt("icon_anim_intensity", 75); set(v) = sp.edit().putInt("icon_anim_intensity", v).apply() // 20..100
    var gridCols: Int get() = sp.getInt("grid_cols", 4); set(v) = sp.edit().putInt("grid_cols", v).apply() // 4..5
    var gridRows: Int get() = sp.getInt("grid_rows", 5); set(v) = sp.edit().putInt("grid_rows", v).apply() // 4..6
    var dockCount: Int get() = sp.getInt("dock_count", 4); set(v) = sp.edit().putInt("dock_count", v).apply() // 3..5
    var showDockBg: Boolean get() = sp.getBoolean("show_dock_bg", true); set(v) = sp.edit().putBoolean("show_dock_bg", v).apply()
    var dockDroplets: Boolean get() = sp.getBoolean("dock_droplets", true); set(v) = sp.edit().putBoolean("dock_droplets", v).apply()

    // --- Scrolling & Water Drop Animations ---
    var scrollEffect: Int get() = sp.getInt("scroll_effect", 0); set(v) = sp.edit().putInt("scroll_effect", v).apply()
    // 0=Parallax Glass, 1=Depth Scale, 2=Liquid Wave, 3=Cube 3D, 4=Stack Card, 5=Accordion, 6=Zoom Out, 7=Rotate Glass, 8=Classic Slide
    var waterDropMode: Int get() = sp.getInt("water_drop_mode", 1); set(v) = sp.edit().putInt("water_drop_mode", v).apply()
    // 0=Crystal Ripple, 1=Splash Droplets, 2=Prism Ring, 3=Liquid Trail, 4=Off
    var waterDropSize: Int get() = sp.getInt("water_drop_size", 100); set(v) = sp.edit().putInt("water_drop_size", v).apply() // 50..160
    var waterDropRainbow: Boolean get() = sp.getBoolean("water_drop_rainbow", true); set(v) = sp.edit().putBoolean("water_drop_rainbow", v).apply()
    var hapticFeedback: Boolean get() = sp.getBoolean("haptic_feedback", true); set(v) = sp.edit().putBoolean("haptic_feedback", v).apply()

    // --- Depth Wallpaper & Depth Options ---
    var wallpaperSource: Int get() = sp.getInt("wp_source", 0); set(v) = sp.edit().putInt("wp_source", v).apply()
    // 0=Built-in Depth Theme, 1=Custom Gallery Photo, 2=System Wallpaper
    var builtInWallpaper: Int get() = sp.getInt("wp_builtin", 0); set(v) = sp.edit().putInt("wp_builtin", v).apply() // 0..5
    var customWallpaperPath: String get() = sp.getString("wp_custom_path", "") ?: ""; set(v) = sp.edit().putString("wp_custom_path", v).apply()
    var depthEnabled: Boolean get() = sp.getBoolean("depth_enabled", true); set(v) = sp.edit().putBoolean("depth_enabled", v).apply()
    var depthIntensity: Int get() = sp.getInt("depth_intensity", 72); set(v) = sp.edit().putInt("depth_intensity", v).apply() // 0..100
    var tiltParallax: Boolean get() = sp.getBoolean("tilt_parallax", true); set(v) = sp.edit().putBoolean("tilt_parallax", v).apply()
    var scrollParallax: Boolean get() = sp.getBoolean("scroll_parallax", true); set(v) = sp.edit().putBoolean("scroll_parallax", v).apply()
    var floatingBubbles: Boolean get() = sp.getBoolean("floating_bubbles", true); set(v) = sp.edit().putBoolean("floating_bubbles", v).apply()
    var wallpaperDim: Int get() = sp.getInt("wp_dim", 12); set(v) = sp.edit().putInt("wp_dim", v).apply() // 0..60

    // --- Depth Clock ---
    var showHomeClock: Boolean get() = sp.getBoolean("show_home_clock", true); set(v) = sp.edit().putBoolean("show_home_clock", v).apply()
    var clockStyle: Int get() = sp.getInt("clock_style", 0); set(v) = sp.edit().putInt("clock_style", v).apply()
    // 0=Liquid Bold, 1=Glass Outline, 2=Analog Crystal, 3=Minimal Tall, 4=Dual Glass Pill, 5=Neon Prism
    var clockSizePercent: Int get() = sp.getInt("clock_size", 100); set(v) = sp.edit().putInt("clock_size", v).apply() // 70..135
    var clockBehindDepth: Boolean get() = sp.getBoolean("clock_behind_depth", true); set(v) = sp.edit().putBoolean("clock_behind_depth", v).apply()
    var clock24Hour: Boolean get() = sp.getBoolean("clock_24h", false); set(v) = sp.edit().putBoolean("clock_24h", v).apply()
    var clockShowSeconds: Boolean get() = sp.getBoolean("clock_seconds", false); set(v) = sp.edit().putBoolean("clock_seconds", v).apply()
    var clockShowDate: Boolean get() = sp.getBoolean("clock_date", true); set(v) = sp.edit().putBoolean("clock_date", v).apply()
    var clockShowBattery: Boolean get() = sp.getBoolean("clock_battery", true); set(v) = sp.edit().putBoolean("clock_battery", v).apply()
    var clockTint: Int get() = sp.getInt("clock_tint", 0); set(v) = sp.edit().putInt("clock_tint", v).apply() // 0=Frosted White, 1=Prism Rainbow, 2=Ice Cyan, 3=Rose Quartz, 4=Obsidian Glass

    // --- Depth Lockscreen ---
    var lockscreenAutoShow: Boolean get() = sp.getBoolean("lock_auto_show", false); set(v) = sp.edit().putBoolean("lock_auto_show", v).apply()
    var lockscreenClockStyle: Int get() = sp.getInt("lock_clock_style", 0); set(v) = sp.edit().putInt("lock_clock_style", v).apply()
    var lockscreenShowNotifs: Boolean get() = sp.getBoolean("lock_show_notifs", true); set(v) = sp.edit().putBoolean("lock_show_notifs", v).apply()
    var lockscreenShowShortcuts: Boolean get() = sp.getBoolean("lock_show_shortcuts", true); set(v) = sp.edit().putBoolean("lock_show_shortcuts", v).apply()
    var lockscreenUnlockRipple: Boolean get() = sp.getBoolean("lock_unlock_ripple", true); set(v) = sp.edit().putBoolean("lock_unlock_ripple", v).apply()

    // --- Liquid Glass Notifications ---
    var notifBannerEnabled: Boolean get() = sp.getBoolean("notif_banner_enabled", true); set(v) = sp.edit().putBoolean("notif_banner_enabled", v).apply()
    var notifBannerDurationMs: Int get() = sp.getInt("notif_banner_duration", 4000); set(v) = sp.edit().putInt("notif_banner_duration", v).apply()
    var notifBadgeEnabled: Boolean get() = sp.getBoolean("notif_badge_enabled", true); set(v) = sp.edit().putBoolean("notif_badge_enabled", v).apply()
    var notifBadgeStyle: Int get() = sp.getInt("notif_badge_style", 0); set(v) = sp.edit().putInt("notif_badge_style", v).apply() // 0=Glass Ruby, 1=Crystal White, 2=Prism Rainbow
    var notifBorderStyle: Int get() = sp.getInt("notif_border_style", 0); set(v) = sp.edit().putInt("notif_border_style", v).apply() // 0=Rainbow Prism, 1=Crystal White, 2=App Color

    // --- Home Screen & Search Pill & Gestures ---
    var showSearchPill: Boolean get() = sp.getBoolean("show_search_pill", true); set(v) = sp.edit().putBoolean("show_search_pill", v).apply()
    var searchPillShimmer: Boolean get() = sp.getBoolean("search_shimmer", true); set(v) = sp.edit().putBoolean("search_shimmer", v).apply()
    var pageIndicatorStyle: Int get() = sp.getInt("page_indicator", 1); set(v) = sp.edit().putInt("page_indicator", v).apply() // 0=Glass Dots, 1=Liquid Pill, 2=Rainbow Bar, 3=Hidden
    var doubleTapAction: Int get() = sp.getInt("gesture_double_tap", 1); set(v) = sp.edit().putInt("gesture_double_tap", v).apply() // 0=Off, 1=Depth Lockscreen, 2=Search, 3=Notifications, 4=Control Center, 5=Settings
    var swipeDownAction: Int get() = sp.getInt("gesture_swipe_down", 1); set(v) = sp.edit().putInt("gesture_swipe_down", v).apply() // 0=Off, 1=Glass Notifications, 2=System Shade, 3=Search, 4=Control Center
    var swipeUpAction: Int get() = sp.getInt("gesture_swipe_up", 1); set(v) = sp.edit().putInt("gesture_swipe_up", v).apply() // 0=Off, 1=Search, 2=Control Center, 3=Settings, 4=Depth Lockscreen

    // --- Performance / Lag-Fix ---
    var performanceMode: Int get() = sp.getInt("perf_mode", 0); set(v) = sp.edit().putInt("perf_mode", v).apply()
    // 0=Ultra Smooth (Balanced GPU), 1=Max Quality, 2=Low-RAM Battery Saver
    var layoutVersion: Long get() = sp.getLong("layout_version", 0L); set(v) = sp.edit().putLong("layout_version", v).apply()
    var settingsVersion: Long get() = sp.getLong("settings_version", 0L); set(v) = sp.edit().putLong("settings_version", v).apply()

    fun bumpSettingsVersion() {
        settingsVersion = System.currentTimeMillis()
    }

    fun getHiddenApps(): MutableSet<String> =
        HashSet(sp.getStringSet("hidden_apps", emptySet()) ?: emptySet())

    fun setHiddenApps(set: Set<String>) {
        sp.edit().putStringSet("hidden_apps", set).apply()
    }

    fun getCustomLabel(key: String): String? = sp.getString("lbl_$key", null)
    fun setCustomLabel(key: String, label: String?) {
        if (label.isNullOrBlank()) sp.edit().remove("lbl_$key").apply()
        else sp.edit().putString("lbl_$key", label.trim()).apply()
    }

    fun resetAll() {
        sp.edit().clear().apply()
        bumpSettingsVersion()
    }

    fun isDarkWallpaperTheme(): Boolean {
        return when (glassTintMode) {
            1 -> false
            2 -> true
            else -> builtInWallpaper == 1 || builtInWallpaper == 4 || builtInWallpaper == 5
        }
    }

    companion object {
        val ICON_STYLE_NAMES = arrayOf("Crystal Clear", "Aqua Jelly", "Prism Rainbow", "Frosted Pebble", "Wavy Orb", "Original + Glass")
        val ICON_ANIM_NAMES = arrayOf("Combo All", "Live Ambient", "Jumping Bounce", "Sliding Cascade", "Jelly Squash", "Tilt 3D", "Off")
        val SCROLL_EFFECT_NAMES = arrayOf("Parallax Glass", "Depth Scale", "Liquid Wave", "Cube 3D", "Stack Card", "Accordion", "Zoom Out", "Rotate Glass", "Classic Slide")
        val WATER_DROP_NAMES = arrayOf("Crystal Ripple", "Splash Droplets", "Prism Ring", "Liquid Trail", "Off")
        val WALLPAPER_NAMES = arrayOf("Iridescent Dunes", "Aurora Night", "Rose Quartz", "Emerald Dew", "Prism Horizon", "Obsidian Liquid")
        val CLOCK_STYLE_NAMES = arrayOf("Liquid Bold", "Glass Outline", "Analog Crystal", "Minimal Tall", "Dual Glass Pill", "Neon Prism")
        val CLOCK_TINT_NAMES = arrayOf("Frosted White", "Prism Rainbow", "Ice Cyan", "Rose Quartz", "Obsidian Glass")
        val TINT_MODE_NAMES = arrayOf("Auto Smart", "Light Crystal", "Dark Obsidian", "Pastel Aura")
        val ACCENT_NAMES = arrayOf("Rainbow Prism", "Ice Cyan", "Rose Pink", "Emerald Mint", "Violet Glow", "Solar Gold")
        val PERF_MODE_NAMES = arrayOf("Ultra Smooth", "Max Glass FX", "Low-RAM Saver")
        val INDICATOR_NAMES = arrayOf("Glass Dots", "Liquid Pill", "Rainbow Bar", "Hidden")
        val BADGE_STYLE_NAMES = arrayOf("Glass Ruby", "Crystal White", "Prism Rainbow")
        val NOTIF_BORDER_NAMES = arrayOf("Rainbow Prism", "Crystal White", "App Accent")
        val DOUBLE_TAP_NAMES = arrayOf("Off", "Depth Lockscreen", "Glass Search", "Notifications", "Control Center", "Settings")
        val SWIPE_DOWN_NAMES = arrayOf("Off", "Glass Notifications", "System Shade", "Glass Search", "Control Center")
        val SWIPE_UP_NAMES = arrayOf("Off", "Glass Search", "Control Center", "Settings", "Depth Lockscreen")
    }
}
