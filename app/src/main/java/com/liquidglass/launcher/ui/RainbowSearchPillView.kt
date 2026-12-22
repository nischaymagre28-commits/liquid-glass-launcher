package com.liquidglass.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.render.GlassDrawable
import com.liquidglass.launcher.util.Utils

/**
 * Iridescent rainbow Liquid Glass pill search bar modeled directly after
 * the user's attached reference photo (photo-20261222-215328-unwz7u.jpg)!
 */
class RainbowSearchPillView(context: Context, private val prefs: Prefs) : View(context) {

    private var glass = GlassDrawable(
        cornerRadiusPx = Utils.dp(context, 32f),
        transparencyPercent = prefs.glassTransparency,
        rainbowBorder = true,
        darkMode = prefs.isDarkWallpaperTheme(),
        accentColors = Utils.accentColors(prefs.accentColorIndex),
        strokeWidthPx = Utils.dp(context, 2.8f),
        drawDroplets = false,
        shadowEnabled = true
    )

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val shimmerAnim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 5600L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            glass.setShimmerPhase(it.animatedValue as Float)
            invalidate()
        }
    }

    init {
        isClickable = true
        isFocusable = true
    }

    fun applyTheme() {
        glass.updateStyle(
            transparency = maxOf(52, prefs.glassTransparency),
            rainbow = prefs.rainbowBorder,
            dark = prefs.isDarkWallpaperTheme(),
            accents = Utils.accentColors(prefs.accentColorIndex)
        )
        if (prefs.searchPillShimmer && prefs.performanceMode != 2) {
            if (!shimmerAnim.isRunning) shimmerAnim.start()
        } else {
            shimmerAnim.cancel()
            glass.setShimmerPhase(0f)
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyTheme()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        shimmerAnim.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width; val h = height
        if (w <= 0 || h <= 0) return
        glass.setCornerRadius(h / 2f)
        glass.setBounds(0, 0, w, h)
        glass.draw(canvas)

        // Crisp centered glass magnifier icon (identical to photo unwz7u!)
        val cx = w / 2f
        val cy = h / 2f - Utils.dp(context, 1.5f)
        val r = Utils.dp(context, 8.2f)
        iconPaint.strokeWidth = Utils.dp(context, 2.3f)
        iconPaint.color = if (prefs.isDarkWallpaperTheme()) Color.argb(245, 255, 255, 255)
        else Color.argb(235, 255, 255, 255)
        iconPaint.setShadowLayer(6f, 0f, 2f, Color.argb(65, 28, 42, 82))
        canvas.drawCircle(cx - r * 0.15f, cy - r * 0.15f, r, iconPaint)
        canvas.drawLine(cx + r * 0.56f, cy + r * 0.56f, cx + r * 1.25f, cy + r * 1.25f, iconPaint)
        iconPaint.clearShadowLayer()
    }
}
