package com.liquidglass.launcher

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.liquidglass.launcher.data.GlassNotification
import com.liquidglass.launcher.data.HomeItem
import com.liquidglass.launcher.data.LayoutStore
import com.liquidglass.launcher.lockscreen.DepthLockscreenActivity
import com.liquidglass.launcher.render.GlassDrawable
import com.liquidglass.launcher.render.LiquidGlassIconRenderer
import com.liquidglass.launcher.service.GlassNotificationListenerService
import com.liquidglass.launcher.settings.SettingsActivity
import com.liquidglass.launcher.ui.*
import com.liquidglass.launcher.util.Utils
import kotlin.math.abs

/**
 * Main Liquid Glass Home Screen Launcher (Strictly NO App Drawer — Home Screen Only!).
 * Integrates Depth Stage, Depth Clock, Rainbow Search Pill, Liquid Glass Dock,
 * 9 Scrolling Effects, Water Drop FX, Animated Icons, Glass Folders,
 * Liquid Glass Notifications, Control Center, and Instant Search.
 */
class MainActivity : AppCompatActivity() {

    private val prefs get() = LiquidGlassApp.prefs
    private lateinit var store: LayoutStore
    private lateinit var iconRenderer: LiquidGlassIconRenderer

    private lateinit var root: FrameLayout
    private lateinit var depthStage: DepthStageView
    private lateinit var pager: GlassPagerView
    private lateinit var indicator: PageIndicatorView
    private lateinit var searchPill: RainbowSearchPillView
    private lateinit var dockContainer: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var overlayLayer: FrameLayout
    private lateinit var bannerHost: FrameLayout
    private lateinit var waterDrops: WaterDropOverlayView

    private val liveIconViews = ArrayList<AnimatedIconView>()
    private val iconViewsByPkg = HashMap<String, MutableList<AnimatedIconView>>()
    private val handler = Handler(Looper.getMainLooper())
    private var liveLoopRunning = false
    private var lastSettingsVersion = -1L
    private var torchOn = false
    private var activeOverlay: View? = null
    private var bannerDismissRunnable: Runnable? = null

    private val livePulseRunnable = object : Runnable {
        override fun run() {
            if (!liveLoopRunning) return
            val mode = prefs.iconAnimationMode
            val speed = prefs.iconAnimSpeed / 100f
            val intensity = prefs.iconAnimIntensity / 100f
            if (mode == 0 || mode == 1) {
                val dt = 0.055f * speed
                for (iv in liveIconViews) {
                    iv.applyLivePulse(dt, intensity, mode)
                }
            }
            val delay = when (prefs.performanceMode) {
                2 -> 900L
                1 -> 28L
                else -> 40L
            }
            handler.postDelayed(this, delay)
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            store.loadInstalledAndSync()
            rebuildWorkspace(animate = false)
        }
    }

    private val notifListener: (List<GlassNotification>, GlassNotification?) -> Unit = { list, latest ->
        updateBadges()
        if (latest != null && prefs.notifBannerEnabled) {
            showGlassBanner(latest)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LayoutStore(this, prefs)
        iconRenderer = LiquidGlassIconRenderer(this, prefs)

        buildRootUi()
        store.loadInstalledAndSync()
        lastSettingsVersion = prefs.settingsVersion
        rebuildWorkspace(animate = true)

        val pf = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageReceiver, pf, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(packageReceiver, pf)
        }
    }

    private fun buildRootUi() {
        Utils.applyEdgeToEdge(this, darkIcons = !prefs.isDarkWallpaperTheme())
        root = FrameLayout(this)

        // 1. Multi-layer Depth Wallpaper + Depth Clock behind glass ridge
        depthStage = DepthStageView(this, prefs, isLockscreen = false)
        root.addView(depthStage, matchParent())

        // 2. Top Floating Glass Quick Action Bar (Bell, Control, Studio Settings)
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(Utils.dpInt(context, 16f), Utils.getStatusBarHeight(context) + Utils.dpInt(context, 8f), Utils.dpInt(context, 16f), 0)
        }
        topBar.addView(makeTopGlassBtn("🔔") { showNotificationCenter() })
        topBar.addView(makeTopGlassBtn("🎛") { showControlCenter() })
        topBar.addView(makeTopGlassBtn("⚙") { openSettings() })
        root.addView(topBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.TOP })

        // 3. Horizontal Home Screen Pager (NO App Drawer!)
        pager = GlassPagerView(this, prefs).apply {
            onPageScroll = { norm, cont, p0Alpha ->
                depthStage.setScrollState(norm, p0Alpha)
                indicator.setState(childCount, cont)
                // Also smoothly fade search pill when leaving Page 0
                searchPill.alpha = (0.28f + p0Alpha * 0.72f).coerceIn(0f, 1f)
            }
            onPageSettled = { newP, prevP ->
                playPageIconsEntrance(newP, fromRight = newP >= prevP)
            }
            onDoubleTap = { executeGesture(prefs.doubleTapAction) }
            onSwipeDown = { startX ->
                if (startX > width * 0.72f) showControlCenter()
                else executeGesture(prefs.swipeDownAction)
            }
            onSwipeUp = { executeGesture(prefs.swipeUpAction) }
        }
        root.addView(pager, matchParent())

        // 4. Bottom Stack: Rainbow Search Pill + Page Indicator + Liquid Glass Dock
        val bottomWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(
                Utils.dpInt(context, 14f), 0,
                Utils.dpInt(context, 14f),
                Utils.getNavBarHeight(context) + Utils.dpInt(context, 14f)
            )
        }

        // Iridescent Rainbow Glass Search Pill (matches reference photo unwz7u!)
        searchPill = RainbowSearchPillView(this, prefs).apply {
            setOnClickListener {
                Utils.haptic(context, prefs)
                showGlassSearch()
            }
        }
        bottomWrap.addView(searchPill, LinearLayout.LayoutParams(
            Utils.dpInt(this, 198f), Utils.dpInt(this, 46f)
        ).apply { bottomMargin = Utils.dpInt(this@MainActivity, 10f) })

        indicator = PageIndicatorView(this, prefs)
        bottomWrap.addView(indicator, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Utils.dpInt(this, 16f)
        ).apply { bottomMargin = Utils.dpInt(this@MainActivity, 10f) })

        dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            val hp = Utils.dpInt(context, 12f)
            val vp = Utils.dpInt(context, 10f)
            setPadding(hp, vp, hp, vp)
        }
        bottomWrap.addView(dockContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        root.addView(bottomWrap, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM })

        // 5. Overlay Host (Search, Folder, Notification Center, Control Center)
        overlayLayer = FrameLayout(this)
        root.addView(overlayLayer, matchParent())

        // 6. Floating Liquid Glass Notification Banner Host
        bannerHost = FrameLayout(this).apply {
            setPadding(
                Utils.dpInt(context, 14f),
                Utils.getStatusBarHeight(context) + Utils.dpInt(context, 10f),
                Utils.dpInt(context, 14f), 0
            )
        }
        root.addView(bannerHost, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.TOP })

        // 7. 60/120fps Water Drop Animation Overlay (never intercepts touches!)
        waterDrops = WaterDropOverlayView(this, prefs)
        root.addView(waterDrops, matchParent())

        setContentView(root)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::waterDrops.isInitialized) waterDrops.handleTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun makeTopGlassBtn(glyph: String, onClick: () -> Unit): TextView {
        val sz = Utils.dpInt(this, 36f)
        return TextView(this).apply {
            text = glyph
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = makeMiniGlassBg()
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginStart = Utils.dpInt(context, 8f)
            }
            setOnClickListener {
                Utils.haptic(context, prefs)
                animate().scaleX(0.84f).scaleY(0.84f).setDuration(75).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(OvershootInterpolator(2.2f)).start()
                }.start()
                onClick()
            }
        }
    }

    private fun makeMiniGlassBg() = GlassDrawable(
        cornerRadiusPx = Utils.dp(this, 18f),
        transparencyPercent = maxOf(54, prefs.glassTransparency),
        rainbowBorder = prefs.rainbowBorder,
        darkMode = prefs.isDarkWallpaperTheme(),
        accentColors = Utils.accentColors(prefs.accentColorIndex),
        strokeWidthPx = Utils.dp(this, 1.8f),
        shadowEnabled = false
    )

    private fun refreshChromeThemes() {
        Utils.applyEdgeToEdge(this, darkIcons = !prefs.isDarkWallpaperTheme())
        depthStage.reloadWallpaperIfNeeded(force = true)
        searchPill.visibility = if (prefs.showSearchPill) View.VISIBLE else View.GONE
        searchPill.applyTheme()
        for (i in 0 until topBar.childCount) {
            topBar.getChildAt(i).background = makeMiniGlassBg()
        }
        dockContainer.background = if (prefs.showDockBg) {
            GlassDrawable(
                cornerRadiusPx = Utils.dp(this, 32f),
                transparencyPercent = maxOf(52, prefs.glassTransparency),
                rainbowBorder = prefs.rainbowBorder,
                darkMode = prefs.isDarkWallpaperTheme(),
                accentColors = Utils.accentColors(prefs.accentColorIndex),
                strokeWidthPx = Utils.dp(this, 2.5f),
                drawDroplets = prefs.dockDroplets,
                shadowEnabled = true
            )
        } else null
    }

    private fun rebuildWorkspace(animate: Boolean) {
        refreshChromeThemes()
        liveIconViews.clear()
        iconViewsByPkg.clear()
        pager.removeAllViews()
        dockContainer.removeAllViews()

        val dm = resources.displayMetrics
        val cols = prefs.gridCols.coerceIn(4, 5)
        val rows = prefs.gridRows.coerceIn(4, 6)
        val screenW = dm.widthPixels
        val padH = Utils.dpInt(this, 14f)
        val cellW = (screenW - padH * 2) / cols
        val iconScale = prefs.iconSizePercent / 100f
        val baseIcon = minOf(cellW * 0.72f, Utils.dp(this, 62f))
        val iconPx = (baseIcon * iconScale).toInt().coerceIn(Utils.dpInt(this, 42f), Utils.dpInt(this, 82f))
        val showLbl = prefs.showLabels
        val cellH = iconPx + (if (showLbl) Utils.dpInt(this, 28f) else Utils.dpInt(this, 14f))

        val statusPad = Utils.getStatusBarHeight(this) + Utils.dpInt(this, 54f)
        val bottomReserve = Utils.getNavBarHeight(this) + Utils.dpInt(this, 198f)
        val clockReserve = if (prefs.showHomeClock) (dm.heightPixels * 0.34f).toInt() else Utils.dpInt(this, 20f)

        // Build each home screen page (NO App Drawer!)
        store.pages.forEachIndexed { pageIdx, items ->
            val pageRoot = FrameLayout(this)
            val grid = GridLayout(this).apply {
                columnCount = cols
                clipChildren = false
                clipToPadding = false
            }

            items.forEachIndexed { itemIdx, item ->
                val label = when (item) {
                    is HomeItem.AppShortcut -> store.getDisplayLabel(item)
                    is HomeItem.FolderItem -> item.name
                }
                val tile = AnimatedIconView(
                    context = this,
                    prefs = prefs,
                    renderer = iconRenderer,
                    item = item,
                    labelText = label,
                    iconSizePx = iconPx,
                    showLabel = showLbl,
                    phaseSeed = (pageIdx * 7 + itemIdx) * 0.65f
                )
                registerIconTile(tile, item)
                tile.setOnClickListener {
                    Utils.haptic(this, prefs)
                    onItemClicked(item, pageIdx)
                }
                tile.setOnLongClickListener {
                    Utils.haptic(this, prefs, strong = true)
                    showItemContextMenu(tile, item, pageIdx, fromDock = false)
                    true
                }
                val glp = GridLayout.LayoutParams().apply {
                    width = cellW
                    height = cellH
                    bottomMargin = Utils.dpInt(this@MainActivity, 6f)
                }
                grid.addView(tile, glp)
            }

            val topMargin = if (pageIdx == 0) clockReserve else statusPad
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (pageIdx == 0) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.TOP or Gravity.CENTER_HORIZONTAL
                if (pageIdx == 0) {
                    bottomMargin = bottomReserve
                } else {
                    this.topMargin = topMargin
                }
                leftMargin = padH
                rightMargin = padH
            }
            pageRoot.addView(grid, lp)
            pager.addView(pageRoot, matchParent())
        }

        // Build Liquid Glass Dock
        val dockCount = maxOf(1, store.dock.size)
        val dockIconPx = (iconPx * 0.96f).toInt()
        store.dock.forEachIndexed { idx, shortcut ->
            val tile = AnimatedIconView(
                context = this,
                prefs = prefs,
                renderer = iconRenderer,
                item = shortcut,
                labelText = "",
                iconSizePx = dockIconPx,
                showLabel = false,
                phaseSeed = idx * 0.9f
            )
            registerIconTile(tile, shortcut)
            tile.setOnClickListener {
                Utils.haptic(this, prefs)
                launchApp(shortcut.packageName, shortcut.activityName)
            }
            tile.setOnLongClickListener {
                Utils.haptic(this, prefs, strong = true)
                showItemContextMenu(tile, shortcut, pager.getCurrentPage(), fromDock = true)
                true
            }
            dockContainer.addView(tile, LinearLayout.LayoutParams(0, dockIconPx + Utils.dpInt(this, 8f), 1f))
        }

        // Keep layout crisp
        val target = pager.getCurrentPage().coerceIn(0, maxOf(0, store.pages.size - 1))
        pager.post {
            pager.snapToPage(target, smooth = false)
            indicator.setState(store.pages.size, target.toFloat())
            depthStage.setScrollState(if (store.pages.size <= 1) 0f else target.toFloat() / (store.pages.size - 1), if (target == 0) 1f else 0f)
            if (animate) playPageIconsEntrance(target, fromRight = true)
        }
        updateBadges()
    }

    private fun registerIconTile(tile: AnimatedIconView, item: HomeItem) {
        liveIconViews.add(tile)
        if (item is HomeItem.AppShortcut) {
            iconViewsByPkg.getOrPut(item.packageName) { mutableListOf() }.add(tile)
        }
    }

    private fun playPageIconsEntrance(pageIdx: Int, fromRight: Boolean) {
        val page = pager.getChildAt(pageIdx) as? ViewGroup ?: return
        val grid = page.getChildAt(0) as? ViewGroup ?: return
        for (i in 0 until grid.childCount) {
            val child = grid.getChildAt(i)
            if (child is AnimatedIconView) {
                child.playSlidingEntrance(delayMs = i * 26L, fromRight = fromRight)
            }
        }
    }

    private fun updateBadges() {
        for ((pkg, views) in iconViewsByPkg) {
            val count = GlassNotificationListenerService.countForPackage(pkg)
            for (v in views) v.setBadgeCount(count)
        }
    }

    private fun onItemClicked(item: HomeItem, pageIdx: Int) {
        when (item) {
            is HomeItem.AppShortcut -> launchApp(item.packageName, item.activityName)
            is HomeItem.FolderItem -> showFolderOverlay(item, pageIdx)
        }
    }

    private fun launchApp(pkg: String, activity: String) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(pkg, activity)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
            } catch (_: Exception) {
                Toast.makeText(this, "Cannot open app", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showItemContextMenu(anchor: View, item: HomeItem, pageIdx: Int, fromDock: Boolean) {
        val options = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        if (item is HomeItem.AppShortcut) {
            options.add("Open App"); actions.add { launchApp(item.packageName, item.activityName) }
            options.add("Rename Icon"); actions.add { promptRename(item) }
            if (fromDock) {
                options.add("Move to Home Screen"); actions.add {
                    store.moveDockItemToHome(item); rebuildWorkspace(false)
                }
            } else {
                options.add("Pin to Glass Dock"); actions.add {
                    store.moveItemToDock(item, pageIdx); rebuildWorkspace(false)
                }
                if (store.pages.getOrNull(pageIdx)?.size ?: 0 > 1) {
                    options.add("Add to Glass Folder…"); actions.add { promptAddToFolder(item, pageIdx) }
                }
            }
            options.add("Hide from Home"); actions.add {
                val h = prefs.getHiddenApps(); h.add(item.packageName); prefs.setHiddenApps(h)
                store.loadInstalledAndSync(); rebuildWorkspace(false)
            }
            options.add("App Info"); actions.add {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${item.packageName}")))
            }
            options.add("Uninstall"); actions.add {
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${item.packageName}")))
            }
        } else if (item is HomeItem.FolderItem) {
            options.add("Open Folder"); actions.add { showFolderOverlay(item, pageIdx) }
            options.add("Rename Folder"); actions.add { promptRenameFolder(item) }
        }
        options.add("Liquid Glass Studio"); actions.add { openSettings() }

        AlertDialog.Builder(this)
            .setTitle(
                when (item) {
                    is HomeItem.AppShortcut -> store.getDisplayLabel(item)
                    is HomeItem.FolderItem -> item.name
                }
            )
            .setItems(options.toTypedArray()) { _, which -> actions[which]() }
            .show()
    }

    private fun promptRename(item: HomeItem.AppShortcut) {
        val et = EditText(this).apply { setText(store.getDisplayLabel(item)) }
        AlertDialog.Builder(this)
            .setTitle("Rename Icon")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                item.customLabel = et.text.toString().trim().ifEmpty { null }
                prefs.setCustomLabel(item.key, item.customLabel)
                store.save()
                rebuildWorkspace(false)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptRenameFolder(folder: HomeItem.FolderItem) {
        val et = EditText(this).apply { setText(folder.name) }
        AlertDialog.Builder(this)
            .setTitle("Rename Glass Folder")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                folder.name = et.text.toString().trim().ifEmpty { "Glass Folder" }
                store.save()
                rebuildWorkspace(false)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptAddToFolder(dragged: HomeItem.AppShortcut, pageIdx: Int) {
        val page = store.pages.getOrNull(pageIdx) ?: return
        val targets = page.filter { it.id != dragged.id }
        if (targets.isEmpty()) return
        val names = targets.map {
            when (it) {
                is HomeItem.AppShortcut -> "Folder with ${store.getDisplayLabel(it)}"
                is HomeItem.FolderItem -> "Add to ${it.name}"
            }
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Combine into Glass Folder")
            .setItems(names) { _, which ->
                if (store.createOrMergeFolder(pageIdx, dragged, targets[which])) {
                    iconRenderer.clearCache()
                    rebuildWorkspace(false)
                }
            }
            .show()
    }

    // --- Overlays: Folder, Search, Notification Center, Control Center ---

    private fun dismissOverlay() {
        val ov = activeOverlay ?: return
        activeOverlay = null
        ov.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).setDuration(180).withEndAction {
            overlayLayer.removeView(ov)
        }.start()
    }

    private fun showOverlay(view: View) {
        activeOverlay?.let { overlayLayer.removeView(it) }
        activeOverlay = view
        view.alpha = 0f
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        overlayLayer.addView(view, matchParent())
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
            .setInterpolator(OvershootInterpolator(1.25f)).start()
    }

    private fun showFolderOverlay(folder: HomeItem.FolderItem, pageIdx: Int) {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(128, 10, 16, 36))
            setOnClickListener { dismissOverlay() }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = Utils.dpInt(context, 20f)
            setPadding(p, p, p, p)
            background = GlassDrawable(
                Utils.dp(context, 34f), maxOf(50, prefs.glassTransparency),
                prefs.rainbowBorder, true, Utils.accentColors(prefs.accentColorIndex),
                Utils.dp(context, 2.5f), drawDroplets = true, shadowEnabled = true
            )
            setOnClickListener { } // swallow tap
        }
        val title = TextView(this).apply {
            text = folder.name
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, Utils.dpInt(context, 14f))
            setOnClickListener { dismissOverlay(); promptRenameFolder(folder) }
        }
        panel.addView(title)

        val grid = GridLayout(this).apply { columnCount = 3 }
        val sz = Utils.dpInt(this, 60f)
        folder.items.forEach { app ->
            val tile = AnimatedIconView(
                this, prefs, iconRenderer, app, store.getDisplayLabel(app), sz, true, 0f
            ).apply {
                setOnClickListener {
                    dismissOverlay()
                    launchApp(app.packageName, app.activityName)
                }
                setOnLongClickListener {
                    store.removeFromFolder(folder, app, pageIdx)
                    iconRenderer.clearCache()
                    dismissOverlay()
                    rebuildWorkspace(false)
                    true
                }
            }
            grid.addView(tile, GridLayout.LayoutParams().apply {
                width = Utils.dpInt(this@MainActivity, 86f)
                height = sz + Utils.dpInt(this@MainActivity, 28f)
                bottomMargin = Utils.dpInt(this@MainActivity, 8f)
            })
        }
        panel.addView(grid)
        backdrop.addView(panel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })
        showOverlay(backdrop)
    }

    private fun showGlassSearch() {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(142, 8, 14, 30))
            setOnClickListener { dismissOverlay() }
        }
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Utils.dpInt(context, 16f),
                Utils.getStatusBarHeight(context) + Utils.dpInt(context, 24f),
                Utils.dpInt(context, 16f),
                Utils.dpInt(context, 24f)
            )
            setOnClickListener { }
        }
        val input = EditText(this).apply {
            hint = "Search apps, math (24*8), or web…"
            setHintTextColor(Color.argb(175, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 15.5f
            isSingleLine = true
            setPadding(Utils.dpInt(context, 20f), Utils.dpInt(context, 13f), Utils.dpInt(context, 20f), Utils.dpInt(context, 13f))
            background = GlassDrawable(
                Utils.dp(context, 28f), 54, true, true,
                Utils.accentColors(prefs.accentColorIndex), Utils.dp(context, 2.4f), shadowEnabled = true
            )
        }
        sheet.addView(input, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val mathBanner = TextView(this).apply {
            visibility = View.GONE
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#8CFFF0"))
            setPadding(Utils.dpInt(context, 18f), Utils.dpInt(context, 12f), Utils.dpInt(context, 18f), Utils.dpInt(context, 12f))
            background = GlassDrawable(Utils.dp(context, 20f), 62, true, true, strokeWidthPx = 2f, shadowEnabled = false)
        }
        sheet.addView(mathBanner, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Utils.dpInt(this@MainActivity, 10f) })

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val results = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Utils.dpInt(context, 12f), 0, 0)
        }
        scroll.addView(results)
        sheet.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val renderResults = { q: String ->
            results.removeAllViews()
            val math = Utils.tryEvalMath(q)
            if (math != null) {
                mathBanner.text = "=  $math"
                mathBanner.visibility = View.VISIBLE
            } else {
                mathBanner.visibility = View.GONE
            }
            val query = q.trim().lowercase()
            val matches = store.getAllApps().filter {
                query.isEmpty() || it.label.lowercase().contains(query) || it.packageName.lowercase().contains(query)
            }.take(16)
            for (app in matches) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val p = Utils.dpInt(context, 11f)
                    setPadding(p, p - 2, p, p - 2)
                    background = GlassDrawable(Utils.dp(context, 18f), 68, false, true, strokeWidthPx = 1.4f, shadowEnabled = false)
                    setOnClickListener {
                        dismissOverlay()
                        launchApp(app.packageName, app.activityName)
                    }
                }
                val iv = ImageView(this)
                iconRenderer.loadIconAsync(app.packageName, app.activityName, 84) { iv.setImageBitmap(it) }
                row.addView(iv, LinearLayout.LayoutParams(Utils.dpInt(this, 38f), Utils.dpInt(this, 38f)))
                row.addView(TextView(this).apply {
                    text = app.label; textSize = 14.5f; setTextColor(Color.WHITE)
                    setPadding(Utils.dpInt(context, 14f), 0, 0, 0)
                })
                results.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Utils.dpInt(this@MainActivity, 7f) })
            }
            if (query.isNotEmpty()) {
                val webRow = TextView(this).apply {
                    text = "🔎  Search Google for \"$q\""
                    textSize = 13.5f
                    setTextColor(Color.parseColor("#9CF2FF"))
                    setPadding(Utils.dpInt(context, 16f), Utils.dpInt(context, 12f), Utils.dpInt(context, 16f), Utils.dpInt(context, 12f))
                    background = GlassDrawable(Utils.dp(context, 18f), 64, true, true, strokeWidthPx = 1.6f, shadowEnabled = false)
                    setOnClickListener {
                        dismissOverlay()
                        try {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(q)}")))
                        } catch (_: Exception) {
                        }
                    }
                }
                results.addView(webRow, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = Utils.dpInt(this@MainActivity, 4f) })
            }
        }
        renderResults("")
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderResults(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        backdrop.addView(sheet, matchParent())
        showOverlay(backdrop)
        input.requestFocus()
    }

    private fun showNotificationCenter() {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(136, 8, 12, 28))
            setOnClickListener { dismissOverlay() }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Utils.dpInt(context, 16f)
            setPadding(p, Utils.getStatusBarHeight(context) + Utils.dpInt(context, 18f), p, p)
            setOnClickListener { }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, Utils.dpInt(context, 12f))
        }
        header.addView(TextView(this).apply {
            text = "Glass Notifications"
            textSize = 19f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(makeSmallGlassChip("Test") {
            GlassNotificationListenerService.emitDemoNotification(this)
            showNotificationCenter()
        })
        header.addView(makeSmallGlassChip("Clear") {
            GlassNotificationListenerService.clearAll()
            showNotificationCenter()
        })
        panel.addView(header)

        if (!GlassNotificationListenerService.isAccessEnabled(this)) {
            val enableBtn = TextView(this).apply {
                text = "Tap to enable Notification Access for live apps →"
                textSize = 12.5f
                setTextColor(Color.parseColor("#FFE08A"))
                gravity = Gravity.CENTER
                setPadding(Utils.dpInt(context, 12f), Utils.dpInt(context, 10f), Utils.dpInt(context, 12f), Utils.dpInt(context, 10f))
                background = GlassDrawable(Utils.dp(context, 18f), 62, true, true, strokeWidthPx = 1.6f, shadowEnabled = false)
                setOnClickListener { GlassNotificationListenerService.openAccessSettings(context) }
            }
            panel.addView(enableBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Utils.dpInt(this@MainActivity, 10f) })
        }

        val listScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val stack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val items = GlassNotificationListenerService.notifications
        if (items.isEmpty()) {
            stack.addView(TextView(this).apply {
                text = "All clear ✨  Tap 'Test' above to preview a Liquid Glass notification banner."
                textSize = 13.5f
                gravity = Gravity.CENTER
                setTextColor(Color.argb(200, 230, 240, 255))
                setPadding(0, Utils.dpInt(context, 36f), 0, Utils.dpInt(context, 36f))
            })
        } else {
            for (n in items) {
                val card = buildGlassNotifCard(n) {
                    GlassNotificationListenerService.dismiss(n.key)
                    showNotificationCenter()
                }
                stack.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Utils.dpInt(this@MainActivity, 9f) })
            }
        }
        listScroll.addView(stack)
        panel.addView(listScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        backdrop.addView(panel, matchParent())
        showOverlay(backdrop)
    }

    private fun buildGlassNotifCard(n: GlassNotification, onDismiss: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = Utils.dpInt(context, 14f)
            setPadding(p, p - 2, p, p - 2)
            background = GlassDrawable(
                cornerRadiusPx = Utils.dp(context, 22f),
                transparencyPercent = maxOf(48, prefs.glassTransparency),
                rainbowBorder = prefs.notifBorderStyle == 0,
                darkMode = true,
                accentColors = if (prefs.notifBorderStyle == 2) intArrayOf(n.accentColor, Color.WHITE, n.accentColor)
                else Utils.accentColors(prefs.accentColorIndex),
                strokeWidthPx = Utils.dp(context, 2.0f),
                shadowEnabled = true
            )
            setOnClickListener {
                try { n.contentIntent?.send() } catch (_: Exception) {}
                onDismiss()
            }
            val dot = View(context).apply {
                background = GlassDrawable(Utils.dp(context, 10f), 25, false, false, intArrayOf(n.accentColor, Color.WHITE), shadowEnabled = false)
            }
            addView(dot, LinearLayout.LayoutParams(Utils.dpInt(context, 12f), Utils.dpInt(context, 12f)).apply {
                marginEnd = Utils.dpInt(context, 12f)
            })
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(context).apply {
                text = "${n.appName}  •  ${n.title}"
                textSize = 13.5f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            if (n.text.isNotEmpty()) {
                col.addView(TextView(context).apply {
                    text = n.text; textSize = 12.2f
                    setTextColor(Color.argb(215, 232, 244, 255)); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                })
            }
            addView(col)
            addView(TextView(context).apply {
                text = "✕"; textSize = 14f; setTextColor(Color.argb(180, 255, 255, 255))
                setPadding(Utils.dpInt(context, 10f), Utils.dpInt(context, 4f), 0, Utils.dpInt(context, 4f))
                setOnClickListener { onDismiss() }
            })
        }
    }

    private fun showGlassBanner(n: GlassNotification) {
        bannerDismissRunnable?.let { handler.removeCallbacks(it) }
        bannerHost.removeAllViews()
        val card = buildGlassNotifCard(n) {
            bannerHost.removeAllViews()
        }
        card.translationY = -Utils.dp(this, 100f)
        card.alpha = 0f
        bannerHost.addView(card, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        card.animate().translationY(0f).alpha(1f).setDuration(320)
            .setInterpolator(OvershootInterpolator(1.35f)).start()

        val dismiss = Runnable {
            card.animate().translationY(-Utils.dp(this, 110f)).alpha(0f).setDuration(240)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { bannerHost.removeAllViews() }.start()
        }
        bannerDismissRunnable = dismiss
        handler.postDelayed(dismiss, prefs.notifBannerDurationMs.toLong())
    }

    private fun showControlCenter() {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(132, 8, 12, 26))
            setOnClickListener { dismissOverlay() }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Utils.dpInt(context, 18f)
            setPadding(p, p, p, p)
            background = GlassDrawable(
                Utils.dp(context, 30f), maxOf(50, prefs.glassTransparency),
                prefs.rainbowBorder, true, Utils.accentColors(prefs.accentColorIndex),
                Utils.dp(context, 2.4f), drawDroplets = true, shadowEnabled = true
            )
            setOnClickListener { }
        }
        panel.addView(TextView(this).apply {
            text = "Liquid Control Center"
            textSize = 17f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, Utils.dpInt(context, 14f))
        })

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(makeControlTile("📶", "Wi-Fi") {
            safeStart(Settings.ACTION_WIFI_SETTINGS)
        }, tileLp(true))
        row1.addView(makeControlTile("🔵", "Bluetooth") {
            safeStart(Settings.ACTION_BLUETOOTH_SETTINGS)
        }, tileLp(false))
        panel.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Utils.dpInt(context, 10f), 0, 0)
        }
        row2.addView(makeControlTile("🔦", if (torchOn) "Torch ON" else "Flashlight") {
            toggleTorch(); dismissOverlay()
        }, tileLp(true))
        row2.addView(makeControlTile("🔒", "Depth Lock") {
            dismissOverlay()
            startActivity(Intent(this, DepthLockscreenActivity::class.java))
        }, tileLp(false))
        panel.addView(row2)

        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Utils.dpInt(context, 10f), 0, 0)
        }
        row3.addView(makeControlTile("🎨", "Next Theme") {
            prefs.wallpaperSource = 0
            prefs.builtInWallpaper = (prefs.builtInWallpaper + 1) % 6
            prefs.bumpSettingsVersion()
            iconRenderer.clearCache()
            rebuildWorkspace(false)
            dismissOverlay()
        }, tileLp(true))
        row3.addView(makeControlTile("⚙", "Studio") {
            dismissOverlay(); openSettings()
        }, tileLp(false))
        panel.addView(row3)

        // Volume slider
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            panel.addView(TextView(this).apply {
                text = "🔊  Media Volume"
                textSize = 12.5f; setTextColor(Color.argb(220, 255, 255, 255))
                setPadding(0, Utils.dpInt(context, 14f), 0, Utils.dpInt(context, 4f))
            })
            val sb = SeekBar(this).apply {
                max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) try { am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0) } catch (_: Exception) {}
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            panel.addView(sb)
        }

        backdrop.addView(panel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP
            topMargin = Utils.getStatusBarHeight(this@MainActivity) + Utils.dpInt(this@MainActivity, 56f)
            marginStart = Utils.dpInt(this@MainActivity, 16f)
            marginEnd = Utils.dpInt(this@MainActivity, 16f)
        })
        showOverlay(backdrop)
    }

    private fun makeControlTile(icon: String, label: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = Utils.dpInt(context, 13f)
            setPadding(p, p, p, p)
            background = GlassDrawable(Utils.dp(context, 18f), 58, true, true, Utils.accentColors(prefs.accentColorIndex), Utils.dp(context, 1.8f), shadowEnabled = false)
            addView(TextView(context).apply { text = icon; textSize = 18f })
            addView(TextView(context).apply {
                text = label; textSize = 13f; setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(Utils.dpInt(context, 10f), 0, 0, 0)
            })
            setOnClickListener { Utils.haptic(context, prefs); onClick() }
        }
    }

    private fun tileLp(first: Boolean) = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        if (first) marginEnd = Utils.dpInt(this@MainActivity, 5f)
        else marginStart = Utils.dpInt(this@MainActivity, 5f)
    }

    private fun makeSmallGlassChip(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 12f; setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(Utils.dpInt(context, 12f), Utils.dpInt(context, 6f), Utils.dpInt(context, 12f), Utils.dpInt(context, 6f))
        background = GlassDrawable(Utils.dp(context, 14f), 62, false, true, strokeWidthPx = 1.4f, shadowEnabled = false)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = Utils.dpInt(context, 8f)
        }
        setOnClickListener { onClick() }
    }

    private fun executeGesture(action: Int) {
        when (action) {
            1 -> startActivity(Intent(this, DepthLockscreenActivity::class.java))
            2 -> showGlassSearch()
            3 -> showNotificationCenter()
            4 -> showControlCenter()
            5 -> openSettings()
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun toggleTorch() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cm.cameraIdList.firstOrNull() ?: return
                torchOn = !torchOn
                cm.setTorchMode(id, torchOn)
            } catch (_: Exception) {
            }
        }
    }

    private fun safeStart(action: String) {
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
    )

    override fun onBackPressed() {
        when {
            activeOverlay != null -> dismissOverlay()
            pager.getCurrentPage() != 0 -> pager.snapToPage(0, smooth = true)
            // Launcher home stays on home screen!
        }
    }

    override fun onResume() {
        super.onResume()
        depthStage.resume()
        GlassNotificationListenerService.addListener(notifListener)
        if (lastSettingsVersion != prefs.settingsVersion) {
            lastSettingsVersion = prefs.settingsVersion
            iconRenderer.clearCache()
            store.loadInstalledAndSync()
            store.reflowForGridChange()
            rebuildWorkspace(animate = true)
        } else {
            updateBadges()
        }
        liveLoopRunning = true
        handler.post(livePulseRunnable)
    }

    override fun onPause() {
        liveLoopRunning = false
        handler.removeCallbacks(livePulseRunnable)
        depthStage.pause()
        GlassNotificationListenerService.removeListener(notifListener)
        super.onPause()
    }

    override fun onDestroy() {
        try { unregisterReceiver(packageReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
