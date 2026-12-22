package com.liquidglass.launcher.ui

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.util.Utils
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ultra-smooth 60/120fps Water Drop touch animation overlay.
 * Renders realistic expanding liquid ripples, chromatic rainbow prism rings,
 * and glossy splashing micro-droplets with zero overhead when idle.
 */
class WaterDropOverlayView(context: Context, private val prefs: Prefs) : View(context) {

    private class Ripple(
        val x: Float, val y: Float,
        var progress: Float = 0f,
        val speed: Float,
        val maxRadius: Float,
        val hueColor: Int
    )

    private class Droplet(
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        val radius: Float,
        var alpha: Float = 1f,
        val color: Int
    )

    private val ripples = ArrayList<Ripple>(24)
    private val droplets = ArrayList<Droplet>(48)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rng = Random(System.currentTimeMillis())

    private var lastTrailTime = 0L
    private var animating = false

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!animating) return
            stepPhysics()
            if (ripples.isNotEmpty() || droplets.isNotEmpty()) {
                invalidate()
                postOnAnimation(this)
            } else {
                animating = false
                invalidate()
            }
        }
    }

    fun handleTouchEvent(ev: MotionEvent) {
        val mode = prefs.waterDropMode
        if (mode == 4 || prefs.performanceMode == 2) return // Off or Battery Saver

        val now = System.currentTimeMillis()
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> spawnDrop(ev.x, ev.y, mode, big = true)
            MotionEvent.ACTION_MOVE -> {
                if (mode == 3 && now - lastTrailTime > 38L) { // Liquid Trail
                    lastTrailTime = now
                    spawnDrop(ev.x, ev.y, mode, big = false)
                } else if (mode != 3 && now - lastTrailTime > 120L) {
                    lastTrailTime = now
                    spawnRippleOnly(ev.x, ev.y, small = true)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = ev.actionIndex
                spawnDrop(ev.getX(idx), ev.getY(idx), mode, big = true)
            }
        }
    }

    fun spawnBurst(x: Float, y: Float) {
        if (prefs.waterDropMode == 4) return
        spawnDrop(x, y, 1, big = true)
        spawnDrop(x, y, 2, big = true)
    }

    private fun spawnRippleOnly(x: Float, y: Float, small: Boolean) {
        val density = resources.displayMetrics.density
        val sizeMul = prefs.waterDropSize / 100f
        val maxR = (if (small) 42f else 92f) * density * sizeMul
        val col = pickDropColor()
        if (ripples.size < 22) {
            ripples.add(Ripple(x, y, 0f, if (small) 0.055f else 0.032f, maxR, col))
            ensureAnimating()
        }
    }

    private fun spawnDrop(x: Float, y: Float, mode: Int, big: Boolean) {
        val density = resources.displayMetrics.density
        val sizeMul = prefs.waterDropSize / 100f
        val maxR = (if (big) 96f else 52f) * density * sizeMul
        val col = pickDropColor()

        if (ripples.size < 22) {
            ripples.add(Ripple(x, y, 0f, if (big) 0.028f else 0.045f, maxR, col))
            if (big && (mode == 0 || mode == 2)) {
                ripples.add(Ripple(x, y, -0.18f, 0.026f, maxR * 0.72f, pickDropColor()))
            }
        }

        if (mode == 1 || mode == 3) { // Splash Droplets or Liquid Trail
            val count = if (big) 9 else 3
            for (i in 0 until count) {
                if (droplets.size >= 48) break
                val ang = rng.nextFloat() * Math.PI * 2.0
                val spd = (if (big) 2.2f else 0.9f) + rng.nextFloat() * (if (big) 4.4f else 1.8f)
                droplets.add(
                    Droplet(
                        x = x, y = y,
                        vx = cos(ang).toFloat() * spd * density * 0.7f,
                        vy = sin(ang).toFloat() * spd * density * 0.7f - (if (big) 1.5f * density else 0f),
                        radius = (3.2f + rng.nextFloat() * (if (big) 5.2f else 3.2f)) * density * 0.65f * sizeMul,
                        alpha = 1f,
                        color = pickDropColor()
                    )
                )
            }
        }
        ensureAnimating()
    }

    private fun pickDropColor(): Int {
        return if (prefs.waterDropRainbow) {
            val palette = Utils.accentColors(prefs.accentColorIndex)
            palette[rng.nextInt(palette.size)]
        } else {
            Color.WHITE
        }
    }

    private fun ensureAnimating() {
        if (!animating) {
            animating = true
            postOnAnimation(frameRunnable)
        }
    }

    private fun stepPhysics() {
        val rIter = ripples.iterator()
        while (rIter.hasNext()) {
            val r = rIter.next()
            r.progress += r.speed
            if (r.progress >= 1f) rIter.remove()
        }
        val dIter = droplets.iterator()
        val grav = 0.22f * resources.displayMetrics.density
        while (dIter.hasNext()) {
            val d = dIter.next()
            d.x += d.vx
            d.y += d.vy
            d.vy += grav
            d.vx *= 0.97f
            d.alpha -= 0.032f
            if (d.alpha <= 0.02f) dIter.remove()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        val mode = prefs.waterDropMode

        for (r in ripples) {
            if (r.progress < 0f) continue
            val t = r.progress.coerceIn(0f, 1f)
            // Ease-out cubic for liquid deceleration
            val eased = 1f - (1f - t) * (1f - t) * (1f - t)
            val rad = r.maxRadius * eased
            val alpha = ((1f - t) * (1f - t) * 215f).toInt().coerceIn(0, 220)

            // Soft outer refractive ring
            ringPaint.strokeWidth = ((1f - t) * (if (mode == 2) 10f else 6.5f) + 1.5f) * density
            ringPaint.color = if (prefs.waterDropRainbow || mode == 2) {
                Utils.withAlpha(r.hueColor, (alpha * 0.72f).toInt())
            } else {
                Color.argb((alpha * 0.6f).toInt(), 255, 255, 255)
            }
            canvas.drawCircle(r.x, r.y, rad, ringPaint)

            // Crisp bright specular crescent arc (makes it look like real water!)
            specPaint.strokeWidth = ((1f - t) * 3.2f + 1f) * density
            specPaint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawArc(r.x - rad, r.y - rad, r.x + rad, r.y + rad, 205f, 105f, false, specPaint)
        }

        for (d in droplets) {
            val a = (d.alpha * 220f).toInt().coerceIn(0, 220)
            // Subtle shadow
            dropPaint.color = Color.argb((a * 0.28f).toInt(), 10, 20, 48)
            canvas.drawCircle(d.x + 1.5f, d.y + 2.5f, d.radius, dropPaint)
            // Translucent water bead body
            dropPaint.color = if (prefs.waterDropRainbow) Utils.withAlpha(d.color, (a * 0.62f).toInt())
            else Color.argb((a * 0.58f).toInt(), 240, 250, 255)
            canvas.drawCircle(d.x, d.y, d.radius, dropPaint)
            // Glossy white rim highlight
            dropPaint.color = Color.argb(a, 255, 255, 255)
            canvas.drawCircle(d.x - d.radius * 0.3f, d.y - d.radius * 0.3f, d.radius * 0.36f, dropPaint)
        }
    }
}
