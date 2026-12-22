package com.liquidglass.launcher.lockscreen

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.liquidglass.launcher.LiquidGlassApp
import com.liquidglass.launcher.data.GlassNotification
import com.liquidglass.launcher.render.GlassDrawable
import com.liquidglass.launcher.service.GlassNotificationListenerService
import com.liquidglass.launcher.ui.DepthStageView
import com.liquidglass.launcher.ui.WaterDropOverlayView
import com.liquidglass.launcher.util.Utils
import kotlin.math.abs

/**
 * Full-screen Liquid Glass Depth Lockscreen featuring:
 * - Multi-layer Depth Wallpaper & giant Depth Clock behind foreground glass ridge
 * - Liquid Glass transparent Notification cards
 * - Real Flashlight & Camera glass quick buttons
 * - Swipe-Up to Unlock with smooth water drop burst ripple
 */
class DepthLockscreenActivity : AppCompatActivity() {

    private val prefs get() = LiquidGlassApp.prefs
    private lateinit var root: FrameLayout
    private lateinit var depthStage: DepthStageView
    private lateinit var waterDrops: WaterDropOverlayView
    private lateinit var contentLayer: FrameLayout
    private lateinit var notifStack: LinearLayout
    private lateinit var unlockHint: TextView

    private var torchOn = false
    private var dragStartY = 0f
    private var dragActive = false

    private val notifListener: (List<GlassNotification>, GlassNotification?) -> Unit = { list, _ ->
        renderNotifs(list)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Allow displaying gracefully over lockscreen on API 21-35 without breaking PIN security
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        Utils.applyEdgeToEdge(this, darkIcons = false)

        root = FrameLayout(this)

        depthStage = DepthStageView(this, prefs, isLockscreen = true)
        root.addView(depthStage, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        contentLayer = FrameLayout(this)
        root.addView(contentLayer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Notifications stack in lower half below the depth ridge
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        notifStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = Utils.dpInt(this@DepthLockscreenActivity, 18f)
            setPadding(padH, 0, padH, Utils.dpInt(this@DepthLockscreenActivity, 12f))
        }
        scroll.addView(notifStack)
        val scrollLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM
            bottomMargin = Utils.dpInt(this@DepthLockscreenActivity, 118f)
        }
        contentLayer.addView(scroll, scrollLp)

        // Quick Glass Shortcuts (Flashlight & Camera)
        if (prefs.lockscreenShowShortcuts) {
            val btnSize = Utils.dpInt(this, 56f)
            val marginH = Utils.dpInt(this, 28f)
            val marginB = Utils.dpInt(this, 48f) + Utils.getNavBarHeight(this)

            val torchBtn = makeGlassCircleButton("🔦", btnSize) {
                toggleTorch()
            }
            contentLayer.addView(torchBtn, FrameLayout.LayoutParams(btnSize, btnSize).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                marginStart = marginH
                bottomMargin = marginB
            })

            val camBtn = makeGlassCircleButton("📷", btnSize) {
                openCamera()
            }
            contentLayer.addView(camBtn, FrameLayout.LayoutParams(btnSize, btnSize).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                marginEnd = marginH
                bottomMargin = marginB
            })
        }

        // Bottom unlock pill hint
        unlockHint = TextView(this).apply {
            text = "⌃  Swipe up to unlock"
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.argb(235, 255, 255, 255))
            gravity = Gravity.CENTER
            setPadding(Utils.dpInt(context, 18f), Utils.dpInt(context, 8f), Utils.dpInt(context, 18f), Utils.dpInt(context, 8f))
            background = GlassDrawable(
                cornerRadiusPx = Utils.dp(context, 24f),
                transparencyPercent = 66,
                rainbowBorder = prefs.rainbowBorder,
                darkMode = prefs.isDarkWallpaperTheme(),
                accentColors = Utils.accentColors(prefs.accentColorIndex),
                strokeWidthPx = Utils.dp(context, 1.8f),
                shadowEnabled = false
            )
        }
        contentLayer.addView(unlockHint, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = Utils.dpInt(this@DepthLockscreenActivity, 56f) + Utils.getNavBarHeight(this@DepthLockscreenActivity)
        })

        // Water drop overlay on top
        waterDrops = WaterDropOverlayView(this, prefs)
        root.addView(waterDrops, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Swipe-up unlock gesture
        root.setOnTouchListener { _, ev ->
            waterDrops.handleTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartY = ev.y
                    dragActive = true
                }
                MotionEvent.ACTION_MOVE -> if (dragActive) {
                    val dy = ev.y - dragStartY
                    if (dy < 0) {
                        val frac = (abs(dy) / (root.height * 0.38f)).coerceIn(0f, 1f)
                        contentLayer.translationY = dy * 0.55f
                        contentLayer.alpha = 1f - frac * 0.7f
                        depthStage.scaleX = 1f + frac * 0.04f
                        depthStage.scaleY = 1f + frac * 0.04f
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragActive) {
                    dragActive = false
                    val dy = ev.y - dragStartY
                    if (dy < -Utils.dp(this, 105f)) {
                        unlockAnimated()
                    } else {
                        contentLayer.animate().translationY(0f).alpha(1f).setDuration(240).start()
                        depthStage.animate().scaleX(1f).scaleY(1f).setDuration(240).start()
                    }
                }
            }
            true
        }

        setContentView(root)
        renderNotifs(GlassNotificationListenerService.notifications)
    }

    private fun makeGlassCircleButton(glyph: String, size: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = glyph
            textSize = 20f
            gravity = Gravity.CENTER
            background = GlassDrawable(
                cornerRadiusPx = size / 2f,
                transparencyPercent = 60,
                rainbowBorder = prefs.rainbowBorder,
                darkMode = prefs.isDarkWallpaperTheme(),
                accentColors = Utils.accentColors(prefs.accentColorIndex),
                strokeWidthPx = Utils.dp(context, 2.0f),
                shadowEnabled = true
            )
            setOnClickListener {
                Utils.haptic(context, prefs)
                animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                }.start()
                onClick()
            }
        }
    }

    private fun renderNotifs(list: List<GlassNotification>) {
        notifStack.removeAllViews()
        if (!prefs.lockscreenShowNotifs) return
        val items = if (list.isEmpty()) {
            listOf(
                GlassNotification(
                    "ls_hint", packageName, "Liquid Glass",
                    "Depth Lockscreen Active",
                    "Enable Notification Access in Settings for live notifications here.",
                    System.currentTimeMillis(), null, Color.parseColor("#6BD5FF"), true
                )
            )
        } else list.take(4)

        val dark = prefs.isDarkWallpaperTheme()
        for (n in items) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val p = Utils.dpInt(context, 14f)
                setPadding(p, p - 2, p, p - 2)
                background = GlassDrawable(
                    cornerRadiusPx = Utils.dp(context, 22f),
                    transparencyPercent = prefs.glassTransparency,
                    rainbowBorder = prefs.notifBorderStyle == 0,
                    darkMode = dark,
                    accentColors = if (prefs.notifBorderStyle == 2) intArrayOf(n.accentColor, Color.WHITE, n.accentColor)
                    else Utils.accentColors(prefs.accentColorIndex),
                    strokeWidthPx = Utils.dp(context, 2.0f),
                    shadowEnabled = true
                )
                setOnClickListener {
                    try {
                        n.contentIntent?.send()
                        finish()
                    } catch (_: Exception) {
                    }
                }
            }
            val title = TextView(this).apply {
                text = "${n.appName}  •  ${n.title}"
                textSize = 13.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(if (dark) Color.WHITE else Color.parseColor("#182544"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val body = TextView(this).apply {
                text = n.text
                textSize = 12.5f
                setTextColor(if (dark) Color.argb(215, 235, 244, 255) else Color.argb(205, 36, 52, 88))
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            card.addView(title)
            if (n.text.isNotEmpty()) card.addView(body)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = Utils.dpInt(this@DepthLockscreenActivity, 9f)
            }
            notifStack.addView(card, lp)
        }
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

    private fun openCamera() {
        try {
            startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            finish()
        } catch (_: Exception) {
        }
    }

    private fun unlockAnimated() {
        Utils.haptic(this, prefs, strong = true)
        if (prefs.lockscreenUnlockRipple) {
            waterDrops.spawnBurst(root.width / 2f, root.height * 0.72f)
        }
        contentLayer.animate()
            .translationY(-root.height * 0.35f)
            .alpha(0f)
            .setDuration(260)
            .setInterpolator(DecelerateInterpolator())
            .start()
        root.animate()
            .alpha(0f)
            .setStartDelay(80)
            .setDuration(220)
            .withEndAction {
                finish()
                overridePendingTransition(0, 0)
            }.start()
    }

    override fun onResume() {
        super.onResume()
        depthStage.resume()
        GlassNotificationListenerService.addListener(notifListener)
    }

    override fun onPause() {
        depthStage.pause()
        GlassNotificationListenerService.removeListener(notifListener)
        super.onPause()
    }
}
