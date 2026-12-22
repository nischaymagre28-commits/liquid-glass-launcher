package com.liquidglass.launcher.ui

import android.content.Context
import android.graphics.*
import android.view.View
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.util.Utils

/**
 * Liquid Glass page indicator (Glass Dots, morphing Liquid Pill, Rainbow Bar, or Hidden).
 */
class PageIndicatorView(context: Context, private val prefs: Prefs) : View(context) {
    private var pageCount = 1
    private var currentPos = 0f // continuous float during swipe!
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun setState(count: Int, pos: Float) {
        pageCount = maxOf(1, count)
        currentPos = pos.coerceIn(0f, (pageCount - 1).toFloat())
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val style = prefs.pageIndicatorStyle
        if (style == 3 || pageCount <= 1) return
        val w = width.toFloat(); val h = height.toFloat()
        val cy = h / 2f
        val d = resources.displayMetrics.density

        if (style == 2) { // Rainbow Bar
            val barW = minOf(w * 0.55f, pageCount * 28f * d)
            val left = (w - barW) / 2f
            val bh = 4.5f * d
            paint.color = Color.argb(65, 255, 255, 255)
            rect.set(left, cy - bh / 2f, left + barW, cy + bh / 2f)
            canvas.drawRoundRect(rect, bh, bh, paint)

            val segW = barW / pageCount
            val activeL = left + segW * currentPos
            paint.shader = LinearGradient(activeL, 0f, activeL + segW, 0f, Utils.accentColors(prefs.accentColorIndex), null, Shader.TileMode.CLAMP)
            rect.set(activeL, cy - bh / 2f, activeL + segW, cy + bh / 2f)
            canvas.drawRoundRect(rect, bh, bh, paint)
            paint.shader = null
            return
        }

        val dotR = 3.6f * d
        val gap = 11f * d
        val activeExtra = if (style == 1) 14f * d else 0f
        val totalW = (pageCount - 1) * (dotR * 2f + gap) + dotR * 2f + activeExtra
        var x = (w - totalW) / 2f

        for (i in 0 until pageCount) {
            val prox = (1f - kotlin.math.abs(currentPos - i)).coerceIn(0f, 1f)
            val dw = dotR * 2f + (if (style == 1) activeExtra * prox else 0f)
            val alpha = (95 + (155 * prox).toInt()).coerceIn(0, 255)
            if (prox > 0.4f && prefs.rainbowBorder && style == 1) {
                paint.shader = LinearGradient(x, 0f, x + dw, h, Utils.accentColors(prefs.accentColorIndex), null, Shader.TileMode.CLAMP)
            } else {
                paint.shader = null
                paint.color = Color.argb(alpha, 255, 255, 255)
            }
            rect.set(x, cy - dotR, x + dw, cy + dotR)
            canvas.drawRoundRect(rect, dotR, dotR, paint)
            x += dw + gap
        }
        paint.shader = null
    }
}
