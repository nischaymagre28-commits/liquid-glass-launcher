package com.liquidglass.launcher.render

import android.graphics.*
import android.graphics.drawable.Drawable
import com.liquidglass.launcher.util.Utils

/**
 * Hardware-accelerated Liquid Glass surface Drawable inspired by the user's
 * iridescent glass search pill & glossy translucent icon frames:
 * - Translucent frosted fill with top-to-bottom tint gradient
 * - Prismatic rainbow refractive border (or crisp crystal white)
 * - Dual upper specular glass sheen curves
 * - Soft chromatic caustic glow shadow underneath
 * - Optional tiny surface water droplets
 */
class GlassDrawable(
    private var cornerRadiusPx: Float,
    private var transparencyPercent: Int = 68,
    private var rainbowBorder: Boolean = true,
    private var darkMode: Boolean = false,
    private var accentColors: IntArray = Utils.accentColors(0),
    private var strokeWidthPx: Float = 3.2f,
    private var drawDroplets: Boolean = false,
    private var shadowEnabled: Boolean = true,
    private var shimmerPhase: Float = 0f
) : Drawable() {

    private val rect = RectF()
    private val innerRect = RectF()
    private val clipPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var cachedW = 0
    private var cachedH = 0
    private var cachedShimmer = -1f
    private var fillShader: Shader? = null
    private var borderShader: Shader? = null
    private var sheenShader: Shader? = null

    fun setCornerRadius(px: Float) {
        if (cornerRadiusPx != px) { cornerRadiusPx = px; invalidateSelf() }
    }

    fun setShimmerPhase(phase: Float) {
        shimmerPhase = phase
        invalidateSelf()
    }

    fun updateStyle(
        transparency: Int = transparencyPercent,
        rainbow: Boolean = rainbowBorder,
        dark: Boolean = darkMode,
        accents: IntArray = accentColors,
        droplets: Boolean = drawDroplets
    ) {
        transparencyPercent = transparency
        rainbowBorder = rainbow
        darkMode = dark
        accentColors = accents
        drawDroplets = droplets
        cachedW = 0 // force shader refresh
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 0 || h <= 0) return

        val pad = if (shadowEnabled) strokeWidthPx * 1.8f else strokeWidthPx
        rect.set(b.left + pad, b.top + pad * 0.6f, b.right - pad, b.bottom - pad * 1.4f)
        val r = minOf(cornerRadiusPx, rect.height() / 2f)

        // Ensure shaders stay cached (zero allocations during idle draws!)
        if (cachedW != w || cachedH != h || kotlin.math.abs(cachedShimmer - shimmerPhase) > 0.004f) {
            cachedW = w
            cachedH = h
            cachedShimmer = shimmerPhase

            val baseAlpha = ((100 - transparencyPercent.coerceIn(10, 95)) * 2.15f).toInt().coerceIn(22, 195)
            val topCol = if (darkMode) Color.argb((baseAlpha * 1.15f).toInt().coerceAtMost(215), 28, 36, 62)
            else Color.argb((baseAlpha * 1.25f).toInt().coerceAtMost(215), 255, 255, 255)
            val botCol = if (darkMode) Color.argb((baseAlpha * 0.85f).toInt().coerceAtLeast(18), 16, 22, 42)
            else Color.argb((baseAlpha * 0.72f).toInt().coerceAtLeast(18), 232, 240, 255)
            fillShader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, topCol, botCol, Shader.TileMode.CLAMP)

            val colors = if (rainbowBorder) {
                accentColors.map { Utils.withAlpha(it, if (darkMode) 225 else 210) }.toIntArray()
            } else {
                intArrayOf(
                    Color.argb(235, 255, 255, 255),
                    Color.argb(95, 255, 255, 255),
                    Color.argb(175, 255, 255, 255)
                )
            }
            val shift = shimmerPhase * rect.width()
            borderShader = LinearGradient(
                rect.left - rect.width() * 0.4f + shift, rect.top,
                rect.right + rect.width() * 0.4f + shift, rect.bottom,
                colors, null, Shader.TileMode.MIRROR
            )

            sheenShader = LinearGradient(
                rect.left, rect.top, rect.left, rect.top + rect.height() * 0.52f,
                Color.argb(if (darkMode) 82 else 135, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }

        // 1. Soft chromatic caustic cast shadow underneath (matches search pill photo!)
        if (shadowEnabled) {
            shadowPaint.color = if (darkMode) Color.argb(72, 0, 0, 0) else Color.argb(38, 60, 82, 130)
            innerRect.set(rect.left + 4f, rect.top + 6f, rect.right - 4f, rect.bottom + 7f)
            canvas.drawRoundRect(innerRect, r, r, shadowPaint)
            if (rainbowBorder) {
                val c1 = Utils.withAlpha(accentColors[0], if (darkMode) 36 else 26)
                val c2 = Utils.withAlpha(accentColors.getOrElse(3) { accentColors.last() }, if (darkMode) 36 else 26)
                shadowPaint.shader = LinearGradient(
                    innerRect.left, innerRect.centerY(), innerRect.right, innerRect.centerY(),
                    c1, c2, Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(innerRect, r, r, shadowPaint)
                shadowPaint.shader = null
            }
        }

        // 2. Frosted translucent body
        fillPaint.shader = fillShader
        canvas.drawRoundRect(rect, r, r, fillPaint)

        // 3. Upper curved glass specular sheen
        clipPath.reset()
        clipPath.addRoundRect(rect, r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)
        sheenPaint.shader = sheenShader
        innerRect.set(rect.left - rect.width() * 0.08f, rect.top - rect.height() * 0.1f,
            rect.right + rect.width() * 0.08f, rect.top + rect.height() * 0.46f)
        canvas.drawOval(innerRect, sheenPaint)

        // Subtle sweeping bright reflection streak when shimmering
        if (shimmerPhase > 0.01f) {
            val sx = rect.left + (shimmerPhase % 1f) * (rect.width() + rect.height()) - rect.height() * 0.5f
            sheenPaint.shader = LinearGradient(
                sx - 40f, rect.top, sx + 40f, rect.bottom,
                intArrayOf(0, Color.argb(if (darkMode) 48 else 85, 255, 255, 255), 0),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(rect, sheenPaint)
        }

        // 4. Optional tiny glossy water droplets on surface (matches Chrome/Photos icons!)
        if (drawDroplets && rect.width() > 90f) {
            drawMiniDroplet(canvas, rect.left + rect.width() * 0.11f, rect.top + rect.height() * 0.32f, 5.5f)
            drawMiniDroplet(canvas, rect.left + rect.width() * 0.15f, rect.top + rect.height() * 0.62f, 3.2f)
            drawMiniDroplet(canvas, rect.right - rect.width() * 0.12f, rect.top + rect.height() * 0.28f, 4.6f)
            drawMiniDroplet(canvas, rect.right - rect.width() * 0.18f, rect.bottom - rect.height() * 0.26f, 3.8f)
        }
        canvas.restore()

        // 5. Inner white glass bevel line
        innerRimPaint.strokeWidth = maxOf(1.2f, strokeWidthPx * 0.42f)
        innerRimPaint.color = Color.argb(if (darkMode) 95 else 165, 255, 255, 255)
        innerRect.set(rect.left + strokeWidthPx * 0.7f, rect.top + strokeWidthPx * 0.7f,
            rect.right - strokeWidthPx * 0.7f, rect.bottom - strokeWidthPx * 0.7f)
        canvas.drawRoundRect(innerRect, maxOf(2f, r - strokeWidthPx * 0.7f), maxOf(2f, r - strokeWidthPx * 0.7f), innerRimPaint)

        // 6. Outer refractive prism / crystal border
        borderPaint.strokeWidth = strokeWidthPx
        borderPaint.shader = borderShader
        canvas.drawRoundRect(rect, r, r, borderPaint)
    }

    private fun drawMiniDroplet(canvas: Canvas, cx: Float, cy: Float, rad: Float) {
        dropPaint.color = Color.argb(46, 0, 18, 42)
        canvas.drawCircle(cx + 1.2f, cy + 1.8f, rad, dropPaint)
        dropPaint.color = Color.argb(72, 255, 255, 255)
        canvas.drawCircle(cx, cy, rad, dropPaint)
        dropPaint.color = Color.argb(235, 255, 255, 255)
        canvas.drawCircle(cx - rad * 0.32f, cy - rad * 0.32f, rad * 0.34f, dropPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        borderPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        borderPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
