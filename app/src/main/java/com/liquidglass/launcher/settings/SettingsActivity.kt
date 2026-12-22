package com.liquidglass.launcher.settings

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.liquidglass.launcher.LiquidGlassApp
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.lockscreen.DepthLockscreenActivity
import com.liquidglass.launcher.render.GlassDrawable
import com.liquidglass.launcher.service.GlassNotificationListenerService
import com.liquidglass.launcher.service.LockscreenMonitorService
import com.liquidglass.launcher.ui.DepthStageView
import com.liquidglass.launcher.util.Utils
import java.io.File
import java.io.FileOutputStream

/**
 * Full Liquid Glass Studio Customization Activity.
 * Styled completely in translucent liquid glass cards over the live depth wallpaper!
 */
class SettingsActivity : AppCompatActivity() {

    private val prefs get() = LiquidGlassApp.prefs
    private lateinit var bgStage: DepthStageView
    private lateinit var container: LinearLayout
    private lateinit var notifStatusText: TextView

    private val reqPickImage = 4041
    private val reqHomeRole = 4042

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Utils.applyEdgeToEdge(this, darkIcons = false)

        val root = FrameLayout(this)
        bgStage = DepthStageView(this, prefs, isLockscreen = false).apply {
            alpha = 0.92f
        }
        root.addView(bgStage, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Subtle frosted backdrop scrim so settings cards read sharply
        val scrim = View(this).apply {
            setBackgroundColor(Color.argb(if (prefs.isDarkWallpaperTheme()) 115 else 68, 12, 18, 38))
        }
        root.addView(scrim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Utils.getStatusBarHeight(context) + Utils.dpInt(context, 10f), 0, 0)
        }

        // Top Glass Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val hp = Utils.dpInt(context, 16f)
            setPadding(hp, Utils.dpInt(context, 6f), hp, Utils.dpInt(context, 10f))
        }
        val backBtn = makePillButton("← Home") {
            prefs.bumpSettingsVersion()
            finish()
        }
        val titleTv = TextView(this).apply {
            text = "Liquid Glass Studio"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(Utils.dpInt(context, 14f), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(backBtn)
        header.addView(titleTv)
        outer.addView(header)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, 0, 0, Utils.getNavBarHeight(this@SettingsActivity) + Utils.dpInt(this@SettingsActivity, 28f))
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = Utils.dpInt(this@SettingsActivity, 14f)
            setPadding(padH, Utils.dpInt(this@SettingsActivity, 4f), padH, Utils.dpInt(this@SettingsActivity, 16f))
        }
        scroll.addView(container)
        outer.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        root.addView(outer)
        setContentView(root)
        buildAllSections()
    }

    override fun onResume() {
        super.onResume()
        bgStage.resume()
        if (::notifStatusText.isInitialized) updateNotifStatusText()
    }

    override fun onPause() {
        bgStage.pause()
        prefs.bumpSettingsVersion()
        super.onPause()
    }

    private fun buildAllSections() {
        container.removeAllViews()

        // 0. Quick Actions Card
        val quickCard = addCard("Quick Setup")
        val quickRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow1.addView(makeActionChip("Set Default Home") { promptDefaultLauncher() }, halfLp(true))
        quickRow1.addView(makeActionChip("Depth Lockscreen") {
            startActivity(Intent(this, DepthLockscreenActivity::class.java))
        }, halfLp(false))
        quickCard.addView(quickRow1)

        val quickRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Utils.dpInt(context, 8f), 0, 0)
        }
        quickRow2.addView(makeActionChip("Test Glass Notif") {
            GlassNotificationListenerService.emitDemoNotification(this)
            toast("Glass notification queued! Go Home to preview.")
        }, halfLp(true))
        quickRow2.addView(makeActionChip("Apply & Return") {
            prefs.bumpSettingsVersion()
            finish()
        }, halfLp(false))
        quickCard.addView(quickRow2)

        // 1. Theme & Liquid Glass
        val glassCard = addCard("Liquid Glass Theme")
        addChoiceRow(glassCard, "Glass Tint Mode", Prefs.TINT_MODE_NAMES, prefs.glassTintMode) {
            prefs.glassTintMode = it; changed(refreshCards = true)
        }
        addChoiceRow(glassCard, "Refraction Accent", Prefs.ACCENT_NAMES, prefs.accentColorIndex) {
            prefs.accentColorIndex = it; changed(refreshCards = true)
        }
        addSliderRow(glassCard, "Glass Transparency", prefs.glassTransparency, 20, 92, "%") {
            prefs.glassTransparency = it; changed()
        }
        addToggleRow(glassCard, "Iridescent Rainbow Border", "Prismatic rainbow rim on icons & panels", prefs.rainbowBorder) {
            prefs.rainbowBorder = it; changed(refreshCards = true)
        }

        // 2. Icons & Animated Icons (Sliding, Jumping, Live!)
        val iconCard = addCard("Icons & Animations")
        addChoiceRow(iconCard, "Icon Glass Style", Prefs.ICON_STYLE_NAMES, prefs.iconStyle) {
            prefs.iconStyle = it; changed()
        }
        addToggleRow(iconCard, "Signature 3D Glass Art", "Use custom glossy glass icons from theme pack", prefs.useSignatureIcons) {
            prefs.useSignatureIcons = it; changed()
        }
        addChoiceRow(iconCard, "Icon Animation Effect", Prefs.ICON_ANIM_NAMES, prefs.iconAnimationMode) {
            prefs.iconAnimationMode = it; changed()
        }
        addSliderRow(iconCard, "Animation Speed", prefs.iconAnimSpeed, 50, 200, "%") {
            prefs.iconAnimSpeed = it; changed()
        }
        addSliderRow(iconCard, "Animation Intensity", prefs.iconAnimIntensity, 20, 100, "%") {
            prefs.iconAnimIntensity = it; changed()
        }
        addSliderRow(iconCard, "Icon Size", prefs.iconSizePercent, 75, 125, "%") {
            prefs.iconSizePercent = it; changed()
        }
        addSliderRow(iconCard, "Corner Radius", prefs.iconCornerPercent, 14, 50, "%") {
            prefs.iconCornerPercent = it; changed()
        }
        addToggleRow(iconCard, "Show Icon Labels", "Display app names under icons", prefs.showLabels) {
            prefs.showLabels = it; changed()
        }
        addToggleRow(iconCard, "Label Drop Shadow", "Improves readability on light glass themes", prefs.labelShadow) {
            prefs.labelShadow = it; changed()
        }
        addChoiceRow(iconCard, "Grid Columns", arrayOf("4 Columns", "5 Columns"), if (prefs.gridCols == 5) 1 else 0) {
            prefs.gridCols = if (it == 1) 5 else 4; changed()
        }
        addChoiceRow(iconCard, "Grid Rows", arrayOf("4 Rows", "5 Rows", "6 Rows"), (prefs.gridRows - 4).coerceIn(0, 2)) {
            prefs.gridRows = 4 + it; changed()
        }
        addChoiceRow(iconCard, "Dock Apps Count", arrayOf("3 Apps", "4 Apps", "5 Apps"), (prefs.dockCount - 3).coerceIn(0, 2)) {
            prefs.dockCount = 3 + it; changed()
        }
        addToggleRow(iconCard, "Glass Dock Panel", "Translucent floating pill behind dock", prefs.showDockBg) {
            prefs.showDockBg = it; changed()
        }
        addToggleRow(iconCard, "Dock Water Droplets", "Tiny glossy droplets on dock surface", prefs.dockDroplets) {
            prefs.dockDroplets = it; changed()
        }

        // 3. Scrolling & Water Drop Animation
        val scrollCard = addCard("Scrolling & Water Drop FX")
        addChoiceRow(scrollCard, "Page Scroll Effect", Prefs.SCROLL_EFFECT_NAMES, prefs.scrollEffect) {
            prefs.scrollEffect = it; changed()
        }
        addChoiceRow(scrollCard, "Water Drop Animation", Prefs.WATER_DROP_NAMES, prefs.waterDropMode) {
            prefs.waterDropMode = it; changed()
        }
        addSliderRow(scrollCard, "Water Drop Size", prefs.waterDropSize, 50, 160, "%") {
            prefs.waterDropSize = it; changed()
        }
        addToggleRow(scrollCard, "Rainbow Drop Sheen", "Prism colors on expanding ripples & splashes", prefs.waterDropRainbow) {
            prefs.waterDropRainbow = it; changed()
        }
        addToggleRow(scrollCard, "Haptic Touch Feedback", "Crisp subtle vibration on drops & taps", prefs.hapticFeedback) {
            prefs.hapticFeedback = it; changed()
        }

        // 4. Depth Wallpaper & Depth Options
        val depthCard = addCard("Depth Wallpaper & Layers")
        addChoiceRow(depthCard, "Wallpaper Source", arrayOf("Built-in Depth", "Pick Custom Photo", "Phone Live Wallpaper"), prefs.wallpaperSource) {
            prefs.wallpaperSource = it
            if (it == 1) openImagePicker()
            bgStage.reloadWallpaperIfNeeded(force = true)
            changed()
        }
        // Visual wallpaper gallery row
        val galleryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, Utils.dpInt(context, 6f), 0, Utils.dpInt(context, 8f))
        }
        val galleryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Prefs.WALLPAPER_NAMES.forEachIndexed { idx, name ->
            val wrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, 0, Utils.dpInt(context, 10f), 0)
            }
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageResource(DepthStageView.bgResFor(idx))
                background = GlassDrawable(
                    cornerRadiusPx = Utils.dp(context, 14f),
                    transparencyPercent = 20,
                    rainbowBorder = prefs.builtInWallpaper == idx,
                    darkMode = true,
                    strokeWidthPx = Utils.dp(context, if (prefs.builtInWallpaper == idx) 3.4f else 1.2f),
                    shadowEnabled = false
                )
                clipToOutline = true
                setOnClickListener {
                    prefs.wallpaperSource = 0
                    prefs.builtInWallpaper = idx
                    bgStage.reloadWallpaperIfNeeded(force = true)
                    changed(refreshCards = true)
                }
            }
            val lbl = TextView(this).apply {
                text = name
                textSize = 10f
                setTextColor(Color.argb(if (prefs.builtInWallpaper == idx) 255 else 185, 255, 255, 255))
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, Utils.dpInt(context, 4f), 0, 0)
            }
            wrap.addView(thumb, LinearLayout.LayoutParams(Utils.dpInt(this, 68f), Utils.dpInt(this, 112f)))
            wrap.addView(lbl)
            galleryRow.addView(wrap)
        }
        galleryScroll.addView(galleryRow)
        depthCard.addView(galleryScroll)

        addToggleRow(depthCard, "Depth Layer Effect", "Multi-layer 3D separation & glass ridge", prefs.depthEnabled) {
            prefs.depthEnabled = it; bgStage.invalidate(); changed()
        }
        addSliderRow(depthCard, "Depth Intensity", prefs.depthIntensity, 0, 100, "%") {
            prefs.depthIntensity = it; bgStage.invalidate(); changed()
        }
        addToggleRow(depthCard, "Gyro / Tilt Parallax", "Wallpaper & clock shift as you tilt phone", prefs.tiltParallax) {
            prefs.tiltParallax = it; changed()
        }
        addToggleRow(depthCard, "Page Scroll Parallax", "Smooth depth glide while swiping pages", prefs.scrollParallax) {
            prefs.scrollParallax = it; changed()
        }
        addToggleRow(depthCard, "Floating Glass Bubbles", "Drifting translucent dew bokeh orbs", prefs.floatingBubbles) {
            prefs.floatingBubbles = it; bgStage.invalidate(); changed()
        }
        addSliderRow(depthCard, "Wallpaper Dim Veil", prefs.wallpaperDim, 0, 55, "%") {
            prefs.wallpaperDim = it; bgStage.invalidate(); changed()
        }

        // 5. Depth Clock Options
        val clockCard = addCard("Depth Clock")
        addToggleRow(clockCard, "Show Home Depth Clock", "Giant frosted clock on Home Page 1", prefs.showHomeClock) {
            prefs.showHomeClock = it; changed()
        }
        addChoiceRow(clockCard, "Clock Style", Prefs.CLOCK_STYLE_NAMES, prefs.clockStyle) {
            prefs.clockStyle = it; bgStage.invalidate(); changed()
        }
        addChoiceRow(clockCard, "Clock Glass Tint", Prefs.CLOCK_TINT_NAMES, prefs.clockTint) {
            prefs.clockTint = it; bgStage.invalidate(); changed()
        }
        addSliderRow(clockCard, "Clock Size", prefs.clockSizePercent, 70, 135, "%") {
            prefs.clockSizePercent = it; bgStage.invalidate(); changed()
        }
        addToggleRow(clockCard, "Clock Behind Depth Wave", "Real iOS-style depth tuck behind ridge", prefs.clockBehindDepth) {
            prefs.clockBehindDepth = it; bgStage.invalidate(); changed()
        }
        addToggleRow(clockCard, "24-Hour Format", "Switch between 12h AM/PM and 24h", prefs.clock24Hour) {
            prefs.clock24Hour = it; bgStage.invalidate(); changed()
        }
        addToggleRow(clockCard, "Show Seconds", "Display ticking seconds on clock", prefs.clockShowSeconds) {
            prefs.clockShowSeconds = it; bgStage.invalidate(); changed()
        }
        addToggleRow(clockCard, "Show Date & Day", "Display full date line above clock", prefs.clockShowDate) {
            prefs.clockShowDate = it; bgStage.invalidate(); changed()
        }
        addToggleRow(clockCard, "Show Battery %", "Display live battery beside date", prefs.clockShowBattery) {
            prefs.clockShowBattery = it; bgStage.invalidate(); changed()
        }

        // 6. Depth Lockscreen
        val lockCard = addCard("Depth Lockscreen")
        addChoiceRow(lockCard, "Lockscreen Clock Style", Prefs.CLOCK_STYLE_NAMES, prefs.lockscreenClockStyle) {
            prefs.lockscreenClockStyle = it; changed()
        }
        addToggleRow(lockCard, "Auto-Show on Screen Wake", "Optional companion glass lockscreen service", prefs.lockscreenAutoShow) {
            prefs.lockscreenAutoShow = it
            LockscreenMonitorService.syncState(this, it)
            changed()
        }
        addToggleRow(lockCard, "Glass Lock Notifications", "Show transparent notification cards", prefs.lockscreenShowNotifs) {
            prefs.lockscreenShowNotifs = it; changed()
        }
        addToggleRow(lockCard, "Torch & Camera Shortcuts", "Quick glass buttons at bottom corners", prefs.lockscreenShowShortcuts) {
            prefs.lockscreenShowShortcuts = it; changed()
        }
        addToggleRow(lockCard, "Swipe Unlock Ripple", "Water drop burst on unlock swipe", prefs.lockscreenUnlockRipple) {
            prefs.lockscreenUnlockRipple = it; changed()
        }
        lockCard.addView(makeActionChip("Open Depth Lockscreen Preview") {
            startActivity(Intent(this, DepthLockscreenActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Utils.dpInt(context, 8f)
            }
        })

        // 7. Liquid Glass Notifications
        val notifCard = addCard("Liquid Glass Notifications")
        notifStatusText = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.argb(225, 255, 255, 255))
            setPadding(0, 0, 0, Utils.dpInt(context, 8f))
        }
        updateNotifStatusText()
        notifCard.addView(notifStatusText)
        val nBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        nBtnRow.addView(makeActionChip("Notification Access") {
            GlassNotificationListenerService.openAccessSettings(this)
        }, halfLp(true))
        nBtnRow.addView(makeActionChip("Send Demo Banner") {
            GlassNotificationListenerService.emitDemoNotification(this)
            toast("Sent! Press Home to see the glass banner.")
        }, halfLp(false))
        notifCard.addView(nBtnRow)
        addToggleRow(notifCard, "Floating Glass Banners", "Heads-up translucent notification popup", prefs.notifBannerEnabled) {
            prefs.notifBannerEnabled = it; changed()
        }
        addChoiceRow(notifCard, "Banner Border Style", Prefs.NOTIF_BORDER_NAMES, prefs.notifBorderStyle) {
            prefs.notifBorderStyle = it; changed()
        }
        addSliderRow(notifCard, "Banner Duration", prefs.notifBannerDurationMs / 1000, 2, 8, "s") {
            prefs.notifBannerDurationMs = it * 1000; changed()
        }
        addToggleRow(notifCard, "Live Icon Badges", "Show count bubble on app icons", prefs.notifBadgeEnabled) {
            prefs.notifBadgeEnabled = it; changed()
        }
        addChoiceRow(notifCard, "Badge Style", Prefs.BADGE_STYLE_NAMES, prefs.notifBadgeStyle) {
            prefs.notifBadgeStyle = it; changed()
        }

        // 8. Home Screen, Search & Gestures (NO App Drawer!)
        val homeCard = addCard("Home Screen & Gestures")
        addToggleRow(homeCard, "Rainbow Glass Search Pill", "Iridescent floating search bar on home", prefs.showSearchPill) {
            prefs.showSearchPill = it; changed()
        }
        addToggleRow(homeCard, "Search Pill Shimmer", "Animated prismatic light sweep", prefs.searchPillShimmer) {
            prefs.searchPillShimmer = it; changed()
        }
        addChoiceRow(homeCard, "Page Indicator Style", Prefs.INDICATOR_NAMES, prefs.pageIndicatorStyle) {
            prefs.pageIndicatorStyle = it; changed()
        }
        addChoiceRow(homeCard, "Double-Tap Home", Prefs.DOUBLE_TAP_NAMES, prefs.doubleTapAction) {
            prefs.doubleTapAction = it; changed()
        }
        addChoiceRow(homeCard, "Swipe Down Action", Prefs.SWIPE_DOWN_NAMES, prefs.swipeDownAction) {
            prefs.swipeDownAction = it; changed()
        }
        addChoiceRow(homeCard, "Swipe Up Action", Prefs.SWIPE_UP_NAMES, prefs.swipeUpAction) {
            prefs.swipeUpAction = it; changed()
        }
        homeCard.addView(makeActionChip("Manage Hidden Apps") { openHiddenAppsDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Utils.dpInt(context, 8f)
            }
        })

        // 9. Performance, Lag-Fix & Compatibility
        val perfCard = addCard("Performance & Lag-Fix")
        addChoiceRow(perfCard, "Render Engine Mode", Prefs.PERF_MODE_NAMES, prefs.performanceMode) {
            prefs.performanceMode = it; changed()
        }
        val infoTv = TextView(this).apply {
            text = "Device: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  •  Compatible API 21–36\nMode: Home Screen Only (No App Drawer) • GPU Accelerated"
            textSize = 11.5f
            setTextColor(Color.argb(190, 225, 238, 255))
            setPadding(0, Utils.dpInt(context, 8f), 0, Utils.dpInt(context, 10f))
        }
        perfCard.addView(infoTv)
        val pRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pRow.addView(makeActionChip("Reset Layout") {
            AlertDialog.Builder(this)
                .setTitle("Reset Home Layout?")
                .setMessage("All installed apps will be cleanly re-arranged across home pages.")
                .setPositiveButton("Reset") { _, _ ->
                    File(filesDir, "home_layout_v1.json").delete()
                    prefs.bumpSettingsVersion()
                    toast("Home layout reset!")
                }
                .setNegativeButton("Cancel", null)
                .show()
        }, halfLp(true))
        pRow.addView(makeActionChip("Reset All Settings") {
            AlertDialog.Builder(this)
                .setTitle("Reset All Settings?")
                .setMessage("Restore default Liquid Glass UI settings?")
                .setPositiveButton("Reset") { _, _ ->
                    prefs.resetAll()
                    bgStage.reloadWallpaperIfNeeded(force = true)
                    buildAllSections()
                    toast("Settings restored!")
                }
                .setNegativeButton("Cancel", null)
                .show()
        }, halfLp(false))
        perfCard.addView(pRow)
    }

    private fun updateNotifStatusText() {
        val enabled = GlassNotificationListenerService.isAccessEnabled(this)
        notifStatusText.text = if (enabled) "Status: ● Connected — live glass notifications active"
        else "Status: ○ Permission needed — tap Notification Access below"
        notifStatusText.setTextColor(if (enabled) Color.parseColor("#6BFFBE") else Color.parseColor("#FFD27D"))
    }

    private fun changed(refreshCards: Boolean = false) {
        prefs.bumpSettingsVersion()
        if (refreshCards) buildAllSections()
    }

    private fun addCard(title: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Utils.dpInt(context, 15f)
            setPadding(p, p - 2, p, p)
            background = GlassDrawable(
                cornerRadiusPx = Utils.dp(context, 24f),
                transparencyPercent = maxOf(50, prefs.glassTransparency),
                rainbowBorder = prefs.rainbowBorder,
                darkMode = true,
                accentColors = Utils.accentColors(prefs.accentColorIndex),
                strokeWidthPx = Utils.dp(context, 2.0f),
                shadowEnabled = true
            )
        }
        val titleTv = TextView(this).apply {
            text = title.uppercase()
            textSize = 11.5f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#AEEAFF"))
            setPadding(0, 0, 0, Utils.dpInt(context, 8f))
        }
        card.addView(titleTv)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Utils.dpInt(this@SettingsActivity, 14f)
        }
        container.addView(card, lp)
        return card
    }

    private fun addToggleRow(parent: LinearLayout, title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Utils.dpInt(context, 7f), 0, Utils.dpInt(context, 7f))
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(TextView(this).apply {
            text = title; textSize = 14f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        left.addView(TextView(this).apply {
            text = subtitle; textSize = 11.2f; setTextColor(Color.argb(175, 226, 238, 255))
        })
        val sw = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked ->
                Utils.haptic(context, prefs)
                onToggle(isChecked)
            }
        }
        row.addView(left)
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        parent.addView(row)
    }

    private fun addChoiceRow(parent: LinearLayout, title: String, options: Array<String>, selected: Int, onSelect: (Int) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Utils.dpInt(context, 9f), 0, Utils.dpInt(context, 9f))
        }
        val titleTv = TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueTv = TextView(this).apply {
            text = "${options.getOrElse(selected) { options.first() }}  ›"
            textSize = 12.5f
            setTextColor(Color.parseColor("#8CF0FF"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(Utils.dpInt(context, 10f), Utils.dpInt(context, 5f), Utils.dpInt(context, 10f), Utils.dpInt(context, 5f))
            background = GlassDrawable(Utils.dp(context, 14f), 68, false, true, strokeWidthPx = 1.4f, shadowEnabled = false)
        }
        row.addView(titleTv)
        row.addView(valueTv)
        row.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(options, selected) { dialog, which ->
                    valueTv.text = "${options[which]}  ›"
                    Utils.haptic(this, prefs)
                    onSelect(which)
                    dialog.dismiss()
                }
                .show()
        }
        parent.addView(row)
    }

    private fun addSliderRow(parent: LinearLayout, title: String, value: Int, min: Int, max: Int, suffix: String, onChange: (Int) -> Unit) {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Utils.dpInt(context, 6f), 0, Utils.dpInt(context, 6f))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tv = TextView(this).apply {
            text = title; textSize = 13.5f; setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valTv = TextView(this).apply {
            text = "$value$suffix"; textSize = 12.5f; setTextColor(Color.parseColor("#AEEAFF"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        top.addView(tv); top.addView(valTv)
        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    valTv.text = "$v$suffix"
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        wrap.addView(top)
        wrap.addView(seek)
        parent.addView(wrap)
    }

    private fun makePillButton(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(Utils.dpInt(context, 14f), Utils.dpInt(context, 8f), Utils.dpInt(context, 14f), Utils.dpInt(context, 8f))
        background = GlassDrawable(Utils.dp(context, 18f), 62, prefs.rainbowBorder, true, Utils.accentColors(prefs.accentColorIndex), Utils.dp(context, 1.8f), shadowEnabled = false)
        setOnClickListener { Utils.haptic(context, prefs); onClick() }
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(Utils.dpInt(context, 10f), Utils.dpInt(context, 10f), Utils.dpInt(context, 10f), Utils.dpInt(context, 10f))
        background = GlassDrawable(Utils.dp(context, 16f), 58, true, true, Utils.accentColors(prefs.accentColorIndex), Utils.dp(context, 1.6f), shadowEnabled = false)
        setOnClickListener { Utils.haptic(context, prefs); onClick() }
    }

    private fun halfLp(first: Boolean) = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        if (first) marginEnd = Utils.dpInt(this@SettingsActivity, 4f)
        else marginStart = Utils.dpInt(this@SettingsActivity, 4f)
    }

    private fun promptDefaultLauncher() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    @Suppress("DEPRECATION")
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), reqHomeRole)
                    return
                }
            }
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            try {
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                startActivity(Intent.createChooser(i, "Select Liquid Glass as Home"))
            } catch (_: Exception) {
                toast("Open Phone Settings → Default Apps → Home App")
            }
        }
    }

    private fun openImagePicker() {
        try {
            val i = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
            @Suppress("DEPRECATION")
            startActivityForResult(Intent.createChooser(i, "Pick Depth Wallpaper Photo"), reqPickImage)
        } catch (_: Exception) {
            toast("Unable to open gallery")
        }
    }

    private fun openHiddenAppsDialog() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }.filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        val hidden = prefs.getHiddenApps()
        val labels = apps.map { it.loadLabel(pm).toString() }.toTypedArray()
        val checked = BooleanArray(apps.size) { apps[it].activityInfo.packageName in hidden }

        AlertDialog.Builder(this)
            .setTitle("Hide Apps from Home Screen")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val pkg = apps[which].activityInfo.packageName
                if (isChecked) hidden.add(pkg) else hidden.remove(pkg)
            }
            .setPositiveButton("Save") { _, _ ->
                prefs.setHiddenApps(hidden)
                prefs.bumpSettingsVersion()
                toast("Hidden apps updated!")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqPickImage && resultCode == Activity.RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                val out = File(filesDir, "custom_depth_wp.jpg")
                contentResolver.openInputStream(uri)?.use { input ->
                    val bmp = BitmapFactory.decodeStream(input)
                    if (bmp != null) {
                        FileOutputStream(out).use { fos -> bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, fos) }
                        prefs.customWallpaperPath = out.absolutePath
                        prefs.wallpaperSource = 1
                        bgStage.reloadWallpaperIfNeeded(force = true)
                        changed(refreshCards = true)
                        toast("Custom wallpaper applied with Depth Layer!")
                    }
                }
            } catch (_: Exception) {
                toast("Could not load selected image")
            }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
