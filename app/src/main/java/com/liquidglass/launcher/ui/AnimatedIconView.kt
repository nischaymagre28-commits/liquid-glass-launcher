package com.liquidglass.launcher.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.liquidglass.launcher.data.HomeItem
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.render.LiquidGlassIconRenderer
import com.liquidglass.launcher.util.Utils
import kotlin.math.sin

/**
 * Home screen icon tile supporting:
 * - Off-thread cached Liquid Glass 3D icon
 * - Live Notification Badge (Ruby / Crystal / Rainbow)
 * - Sliding cascade entrance animation
 * - Jumping bounce animation
 * - Live ambient float/breathe + specular shimmer glint
 * - Jelly squash press physics & 3D tilt
 */
class AnimatedIconView(
    context: Context,
    private val prefs: Prefs,
    private val renderer: LiquidGlassIconRenderer,
    val item: HomeItem,
    labelText: String,
    iconSizePx: Int,
    showLabel: Boolean,
    private val phaseSeed: Float
) : FrameLayout(context) {

    private val iconHolder = FrameLayout(context)
    private val iconImage = ImageView(context)
    private val sheenOverlay = SheenView(context)
    private val badgeView = BadgeView(context)
    private val labelView = TextView(context)

    private var badgeCount = 0
    private var liveTime = phaseSeed

    init {
        clipChildren = false
        clipToPadding = false
        isClickable = true
        isFocusable = true

        val holderLp = LayoutParams(iconSizePx, iconSizePx).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            topMargin = Utils.dpInt(context, 4f)
        }
        iconHolder.clipChildren = false
        iconImage.scaleType = ImageView.ScaleType.FIT_CENTER
        iconHolder.addView(iconImage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        iconHolder.addView(sheenOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val bSize = Utils.dpInt(context, 21f)
        val badgeLp = LayoutParams(bSize, bSize).apply {
            gravity = Gravity.TOP or Gravity.END
            topMargin = -Utils.dpInt(context, 2f)
            marginEnd = -Utils.dpInt(context, 2f)
        }
        badgeView.visibility = View.GONE
        iconHolder.addView(badgeView, badgeLp)
        addView(iconHolder, holderLp)

        if (showLabel) {
            labelView.text = labelText
            labelView.textSize = 11.5f
            labelView.maxLines = 1
            labelView.ellipsize = android.text.TextUtils.TruncateAt.END
            labelView.gravity = Gravity.CENTER
            val dark = prefs.isDarkWallpaperTheme()
            labelView.setTextColor(if (dark) Color.argb(242, 255, 255, 255) else Color.argb(235, 24, 34, 62))
            if (prefs.labelShadow) {
                labelView.setShadowLayer(
                    Utils.dp(context, 3f), 0f, Utils.dp(context, 1.2f),
                    if (dark) Color.argb(175, 0, 0, 0) else Color.argb(110, 255, 255, 255)
                )
            }
            val lLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
                topMargin = iconSizePx + Utils.dpInt(context, 7f)
                leftMargin = Utils.dpInt(context, 2f)
                rightMargin = Utils.dpInt(context, 2f)
            }
            addView(labelView, lLp)
        }

        // Load liquid glass icon asynchronously so scrolling stays 60fps smooth
        val renderPx = (iconSizePx * 1.15f).toInt().coerceIn(72, 224)
        when (item) {
            is HomeItem.AppShortcut -> {
                renderer.getCachedIcon(item.packageName, item.activityName, renderPx)?.let {
                    iconImage.setImageBitmap(it)
                } ?: renderer.loadIconAsync(item.packageName, item.activityName, renderPx) { bmp ->
                    iconImage.setImageBitmap(bmp)
                    iconImage.alpha = 0f
                    iconImage.animate().alpha(1f).setDuration(140).start()
                }
            }
            is HomeItem.FolderItem -> {
                iconImage.setImageBitmap(renderer.renderFolderPreview(item, renderPx))
            }
        }
    }

    fun setBadgeCount(count: Int) {
        badgeCount = count
        if (count > 0 && prefs.notifBadgeEnabled) {
            badgeView.count = count
            badgeView.style = prefs.notifBadgeStyle
            badgeView.visibility = View.VISIBLE
            badgeView.invalidate()
        } else {
            badgeView.visibility = View.GONE
        }
    }

    /** Called by the home screen choreographer pulse for Live Ambient / Combo animations. */
    fun applyLivePulse(dt: Float, intensity: Float, mode: Int) {
        if (prefs.performanceMode == 2) return
        liveTime += dt
        val useLive = mode == 0 || mode == 1
        if (!useLive) {
            if (iconHolder.translationY != 0f) iconHolder.translationY = 0f
            return
        }
        val bobAmp = Utils.dp(context, 3.0f) * intensity
        val bob = sin(liveTime * 1.7f) * bobAmp
        val breathe = 1f + sin(liveTime * 1.35f + 0.8f) * 0.022f * intensity
        iconHolder.translationY = bob
        iconHolder.scaleX = breathe
        iconHolder.scaleY = breathe
        sheenOverlay.phase = ((liveTime * 0.28f) % 2.4f) - 0.7f
        sheenOverlay.active = intensity > 0.1f
        sheenOverlay.invalidate()
    }

    /** Sliding cascade entrance when a page appears or user returns home. */
    fun playSlidingEntrance(delayMs: Long, fromRight: Boolean = true) {
        val mode = prefs.iconAnimationMode
        if (mode == 6 || prefs.performanceMode == 2) return
        val spd = (100f / prefs.iconAnimSpeed.coerceIn(50, 200))
        val intensity = prefs.iconAnimIntensity / 100f
        if (mode == 0 || mode == 3) {
            val slideDist = Utils.dp(context, 34f) * intensity * (if (fromRight) 1f else -1f)
            translationX = slideDist
            translationY = Utils.dp(context, 18f) * intensity
            alpha = 0.2f
            animate().cancel()
            animate()
                .translationX(0f)
                .translationY(0f)
                .alpha(1f)
                .setStartDelay((delayMs * spd).toLong())
                .setDuration((340 * spd).toLong())
                .setInterpolator(OvershootInterpolator(1.25f))
                .start()
        } else if (mode == 2) { // Jumping entrance!
            translationY = -Utils.dp(context, 22f) * intensity
            scaleX = 0.86f
            scaleY = 0.86f
            alpha = 0.3f
            animate().cancel()
            animate()
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setStartDelay((delayMs * spd).toLong())
                .setDuration((380 * spd).toLong())
                .setInterpolator(OvershootInterpolator(2.1f))
                .start()
        }
    }

    /** Playful jumping hop effect (triggered on tap or periodic wave). */
    fun playJumpAnimation() {
        val mode = prefs.iconAnimationMode
        if (mode == 6) return
        val spd = (100f / prefs.iconAnimSpeed.coerceIn(50, 200))
        val intensity = prefs.iconAnimIntensity / 100f
        val jumpH = Utils.dp(context, 18f) * intensity

        val up = ObjectAnimator.ofFloat(iconHolder, View.TRANSLATION_Y, 0f, -jumpH).apply {
            duration = (120 * spd).toLong()
            interpolator = DecelerateInterpolator()
        }
        val down = ObjectAnimator.ofFloat(iconHolder, View.TRANSLATION_Y, -jumpH, 0f).apply {
            duration = (240 * spd).toLong()
            interpolator = OvershootInterpolator(2.4f)
        }
        val sx = ObjectAnimator.ofFloat(iconHolder, View.SCALE_X, 1f, 0.90f, 1.12f, 1f).apply {
            duration = (300 * spd).toLong()
        }
        val sy = ObjectAnimator.ofFloat(iconHolder, View.SCALE_Y, 1f, 1.14f, 0.92f, 1f).apply {
            duration = (300 * spd).toLong()
        }
        AnimatorSet().apply {
            play(up).before(down)
            play(sx).with(sy).with(up)
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val mode = prefs.iconAnimationMode
        if (mode != 6) {
            val intensity = prefs.iconAnimIntensity / 100f
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    when (mode) {
                        4 -> { // Jelly Squash
                            iconHolder.animate().scaleX(1.16f).scaleY(0.84f).setDuration(90).start()
                        }
                        5 -> { // Tilt 3D
                            val dx = (event.x - width / 2f) / maxOf(1f, width / 2f)
                            val dy = (event.y - height / 2f) / maxOf(1f, height / 2f)
                            iconHolder.animate().rotationY(dx * 22f * intensity).rotationX(-dy * 22f * intensity).scaleX(0.94f).scaleY(0.94f).setDuration(90).start()
                        }
                        else -> {
                            iconHolder.animate().scaleX(0.88f).scaleY(0.88f).setDuration(85).start()
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    iconHolder.animate()
                        .scaleX(1f).scaleY(1f)
                        .rotationX(0f).rotationY(0f)
                        .setDuration(260)
                        .setInterpolator(OvershootInterpolator(2.2f))
                        .start()
                    if (event.actionMasked == MotionEvent.ACTION_UP && (mode == 0 || mode == 2 || mode == 4)) {
                        playJumpAnimation()
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private class SheenView(context: Context) : View(context) {
        var phase = -1f
        var active = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val clip = Path()

        override fun onDraw(canvas: Canvas) {
            if (!active || phase < -0.2f || phase > 1.2f) return
            val w = width.toFloat(); val h = height.toFloat()
            val pad = w * 0.06f
            val r = w * 0.25f
            clip.reset()
            clip.addRoundRect(pad, pad, w - pad, h - pad, r, r, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            val cx = phase * w * 1.3f - w * 0.15f
            paint.shader = LinearGradient(
                cx - w * 0.24f, 0f, cx + w * 0.24f, h,
                intArrayOf(0, Color.argb(92, 255, 255, 255), 0),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            canvas.restore()
        }
    }

    private class BadgeView(context: Context) : View(context) {
        var count = 0
        var style = 0
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val r = minOf(w, h) / 2f - 1.5f
            val cx = w / 2f; val cy = h / 2f
            when (style) {
                1 -> { // Crystal White
                    bg.shader = LinearGradient(0f, 0f, w, h, Color.argb(245, 255, 255, 255), Color.argb(200, 210, 228, 255), Shader.TileMode.CLAMP)
                    txt.color = Color.parseColor("#182544")
                }
                2 -> { // Prism Rainbow
                    bg.shader = LinearGradient(0f, 0f, w, h, Utils.accentColors(0), null, Shader.TileMode.CLAMP)
                    txt.color = Color.WHITE
                }
                else -> { // Glass Ruby Red
                    bg.shader = RadialGradient(cx - r * 0.25f, cy - r * 0.3f, r * 1.4f,
                        Color.parseColor("#FF6B8A"), Color.parseColor("#D91848"), Shader.TileMode.CLAMP)
                    txt.color = Color.WHITE
                }
            }
            canvas.drawCircle(cx, cy, r, bg)
            bg.shader = null
            rim.strokeWidth = 2f
            rim.color = Color.argb(230, 255, 255, 255)
            canvas.drawCircle(cx, cy, r, rim)
            val s = if (count > 99) "99+" else count.toString()
            txt.textSize = r * (if (s.length > 2) 0.85f else 1.08f)
            val fm = txt.fontMetrics
            canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, txt)
        }
    }
}
