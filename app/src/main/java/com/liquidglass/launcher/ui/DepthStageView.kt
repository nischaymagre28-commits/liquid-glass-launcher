package com.liquidglass.launcher.ui

import android.content.Context
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.view.View
import com.liquidglass.launcher.R
import com.liquidglass.launcher.data.Prefs
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

/**
 * Multi-layer Depth Stage rendering:
 *  Layer 0: Depth Wallpaper Background (6 built-in themes, custom photo, or transparent system wallpaper)
 *  Layer 1: Giant Glassmorphic Depth Clock (moves slightly for depth!)
 *  Layer 2: Foreground Translucent Glass Ridge PNG (overlaps bottom of clock for real iOS Depth Effect!)
 *  Layer 3: Subtle floating bokeh glass bubbles / dew droplets
 *  Layer 4: Dim veil for crisp icon legibility
 */
class DepthStageView(
    context: Context,
    private val prefs: Prefs,
    private val isLockscreen: Boolean = false
) : View(context), SensorEventListener {

    private var bgBitmap: Bitmap? = null
    private var fgBitmap: Bitmap? = null
    private var loadedTheme = -1
    private var loadedSource = -1
    private var loadedCustomPath = ""

    private val clockRenderer = DepthClockRenderer(context, prefs)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    // Parallax state (smoothed sensor + horizontal page scroll)
    private var sensorManager: SensorManager? = null
    private var tiltX = 0f
    private var tiltY = 0f
    private var targetTiltX = 0f
    private var targetTiltY = 0f
    private var scrollOffset = 0f // 0..1 normalized page scroll
    private var clockVisibility = 1f // 1f on Page 0, fades softly as user swipes to other pages

    private val dstRect = RectF()
    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var bubbleTime = 0f

    private data class Bubble(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float, val alpha: Int)
    private val bubbles = List(10) { i ->
        val rng = Random(42 + i * 17)
        Bubble(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            r = 16f + rng.nextFloat() * 44f,
            speed = 0.008f + rng.nextFloat() * 0.015f,
            phase = rng.nextFloat() * 6.28f,
            alpha = 26 + rng.nextInt(34)
        )
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!active) return
            // Low-pass smooth sensor tilt
            tiltX += (targetTiltX - tiltX) * 0.14f
            tiltY += (targetTiltY - tiltY) * 0.14f
            if (prefs.floatingBubbles && prefs.performanceMode != 2) {
                bubbleTime += 0.025f
                invalidate()
            } else if (kotlin.math.abs(targetTiltX - tiltX) > 0.002f || kotlin.math.abs(targetTiltY - tiltY) > 0.002f) {
                invalidate()
            }
            val delay = if (prefs.performanceMode == 2) 1000L else if (prefs.clockShowSeconds) 250L else 36L
            handler.postDelayed(this, delay)
        }
    }

    // Refresh clock right on the minute boundary even in battery saver
    private val clockTicker = object : Runnable {
        override fun run() {
            if (!active) return
            invalidate()
            handler.postDelayed(this, if (prefs.clockShowSeconds) 1000L else 10_000L)
        }
    }

    init {
        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        reloadWallpaperIfNeeded()
    }

    fun reloadWallpaperIfNeeded(force: Boolean = false) {
        val src = prefs.wallpaperSource
        val idx = prefs.builtInWallpaper.coerceIn(0, 5)
        val cp = prefs.customWallpaperPath
        if (!force && src == loadedSource && idx == loadedTheme && cp == loadedCustomPath) return

        loadedSource = src
        loadedTheme = idx
        loadedCustomPath = cp
        bgBitmap?.recycle(); bgBitmap = null
        fgBitmap?.recycle(); fgBitmap = null

        if (src == 1 && cp.isNotEmpty() && File(cp).exists()) {
            try {
                bgBitmap = BitmapFactory.decodeFile(cp)
            } catch (_: Exception) {
            }
            if (prefs.depthEnabled) {
                // Overlay subtle frosted depth wave matching current built-in theme
                fgBitmap = decodeRes(fgResFor(idx))
            }
        } else if (src == 0 || isLockscreen) {
            bgBitmap = decodeRes(bgResFor(idx))
            fgBitmap = decodeRes(fgResFor(idx))
        }
        // src == 2 (System Wallpaper) leaves bgBitmap null so real system wallpaper shines through!
        invalidate()
    }

    private fun decodeRes(resId: Int): Bitmap? = try {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        BitmapFactory.decodeResource(resources, resId, opts)
    } catch (_: OutOfMemoryError) {
        null
    }

    fun setScrollState(normalizedScroll: Float, page0Alpha: Float) {
        scrollOffset = normalizedScroll
        clockVisibility = page0Alpha.coerceIn(0f, 1f)
        invalidate()
    }

    fun resume() {
        if (active) return
        active = true
        reloadWallpaperIfNeeded()
        if (prefs.tiltParallax && prefs.depthEnabled && prefs.performanceMode != 2) {
            val acc = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (acc != null) {
                sensorManager?.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI)
            }
        }
        handler.post(tickRunnable)
        handler.post(clockTicker)
        invalidate()
    }

    fun pause() {
        active = false
        sensorManager?.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !prefs.tiltParallax) return
        // Normalized subtle tilt -1..1
        targetTiltX = (-event.values[0] / 7.5f).coerceIn(-1f, 1f)
        targetTiltY = ((event.values[1] - 4.5f) / 7.5f).coerceIn(-1f, 1f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val depthFactor = if (prefs.depthEnabled) (prefs.depthIntensity / 100f) else 0f
        val scrollShift = if (prefs.scrollParallax) (scrollOffset - 0.5f) * -w * 0.08f * depthFactor else 0f
        val tShiftX = if (prefs.tiltParallax) tiltX * w * 0.032f * depthFactor else 0f
        val tShiftY = if (prefs.tiltParallax) tiltY * h * 0.018f * depthFactor else 0f

        // Layer 0: Background wallpaper (center-cropped with parallax bleed)
        bgBitmap?.let { bmp ->
            drawCenterCrop(canvas, bmp, w, h, bleed = 0.08f, dx = scrollShift * 0.45f + tShiftX * 0.4f, dy = tShiftY * 0.4f)
        }

        val showClock = isLockscreen || (prefs.showHomeClock && clockVisibility > 0.02f)
        val clockCenterX = w * 0.5f + tShiftX * 0.85f
        val clockCenterY = if (isLockscreen) h * 0.255f + tShiftY * 0.6f else h * 0.215f + tShiftY * 0.5f

        val dark = prefs.isDarkWallpaperTheme()
        val drawClockNow = {
            if (showClock) {
                val save = if (!isLockscreen && clockVisibility < 0.99f) {
                    canvas.saveLayerAlpha(0f, 0f, w, h * 0.55f, (clockVisibility * 255).toInt())
                } else -1
                clockRenderer.draw(
                    canvas = canvas,
                    centerX = clockCenterX,
                    centerY = clockCenterY,
                    maxWidth = w,
                    styleIndex = if (isLockscreen) prefs.lockscreenClockStyle else prefs.clockStyle,
                    scaleFactor = if (isLockscreen) 1.12f else 0.96f,
                    darkBg = dark,
                    isLockscreen = isLockscreen
                )
                if (save >= 0) canvas.restoreToCount(save)
            }
        }

        // Real iOS Depth Effect: Draw clock BEHIND foreground glass ridge when enabled!
        if (prefs.depthEnabled && prefs.clockBehindDepth) {
            drawClockNow()
        }

        // Layer 2: Foreground translucent glass wave ridge
        fgBitmap?.let { bmp ->
            if (prefs.depthEnabled || isLockscreen) {
                val fgAlpha = if (prefs.wallpaperSource == 1) 185 else 255
                paint.alpha = fgAlpha
                drawCenterCrop(canvas, bmp, w, h, bleed = 0.10f, dx = scrollShift * 1.15f + tShiftX * 1.45f, dy = tShiftY * 1.25f)
                paint.alpha = 255
            }
        }

        // If user toggled clock IN FRONT of depth ridge
        if (!prefs.depthEnabled || !prefs.clockBehindDepth) {
            drawClockNow()
        }

        // Layer 3: Floating liquid glass bokeh bubbles (ambient depth sparkle!)
        if (prefs.floatingBubbles && prefs.performanceMode != 2) {
            val density = resources.displayMetrics.density
            for (b in bubbles) {
                val by = ((b.y - bubbleTime * b.speed) % 1.15f + 1.15f) % 1.15f - 0.08f
                val bx = b.x + sin(bubbleTime * 0.9f + b.phase) * 0.025f
                val cx = bx * w + tShiftX * (1.2f + b.r / 50f)
                val cy = by * h + tShiftY * 0.8f
                val r = b.r * density * 0.42f
                bubblePaint.color = Color.argb((b.alpha * 0.45f).toInt(), 255, 255, 255)
                canvas.drawCircle(cx, cy, r, bubblePaint)
                bubbleStroke.strokeWidth = 1.6f
                bubbleStroke.color = Color.argb(b.alpha + 24, 255, 255, 255)
                canvas.drawCircle(cx, cy, r, bubbleStroke)
                // Specular highlight dot on bubble
                bubblePaint.color = Color.argb(minOf(200, b.alpha * 3), 255, 255, 255)
                canvas.drawCircle(cx - r * 0.34f, cy - r * 0.34f, r * 0.18f, bubblePaint)
            }
        }

        // Layer 4: Subtle readability dim veil
        val dim = prefs.wallpaperDim
        if (dim > 0) {
            canvas.drawColor(Color.argb((dim * 2.55f).toInt().coerceIn(0, 160), 6, 10, 22))
        }
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, w: Float, h: Float, bleed: Float, dx: Float, dy: Float) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val targetW = w * (1f + bleed)
        val targetH = h * (1f + bleed)
        val scale = maxOf(targetW / bw, targetH / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = (w - dw) / 2f + dx
        val top = (h - dh) / 2f + dy
        dstRect.set(left, top, left + dw, top + dh)
        canvas.drawBitmap(bmp, null, dstRect, paint)
    }

    companion object {
        fun bgResFor(idx: Int): Int = when (idx) {
            1 -> R.drawable.wp_bg_1
            2 -> R.drawable.wp_bg_2
            3 -> R.drawable.wp_bg_3
            4 -> R.drawable.wp_bg_4
            5 -> R.drawable.wp_bg_5
            else -> R.drawable.wp_bg_0
        }

        fun fgResFor(idx: Int): Int = when (idx) {
            1 -> R.drawable.wp_fg_1
            2 -> R.drawable.wp_fg_2
            3 -> R.drawable.wp_fg_3
            4 -> R.drawable.wp_fg_4
            5 -> R.drawable.wp_fg_5
            else -> R.drawable.wp_fg_0
        }
    }
}
