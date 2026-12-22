package com.liquidglass.launcher.ui

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.*
import android.os.BatteryManager
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.util.Utils
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders 6 distinct Liquid Glass Depth Clock styles onto a Canvas so the clock
 * can be genuinely layered BEHIND the foreground depth ridge (iOS Depth Effect!)
 * on both the Home Screen and the Depth Lockscreen.
 */
class DepthClockRenderer(private val context: Context, private val prefs: Prefs) {

    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var cachedBatteryPct = 100
    private var lastBatteryRead = 0L

    private fun readBatteryPct(): Int {
        val now = System.currentTimeMillis()
        if (now - lastBatteryRead > 15_000L) {
            lastBatteryRead = now
            try {
                val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (lvl >= 0 && scale > 0) cachedBatteryPct = (lvl * 100) / scale
            } catch (_: Exception) {
            }
        }
        return cachedBatteryPct
    }

    fun draw(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        maxWidth: Float,
        styleIndex: Int,
        scaleFactor: Float,
        darkBg: Boolean,
        isLockscreen: Boolean = false
    ) {
        val cal = Calendar.getInstance()
        val timePattern = when {
            prefs.clock24Hour && prefs.clockShowSeconds -> "HH:mm:ss"
            prefs.clock24Hour -> "HH:mm"
            prefs.clockShowSeconds -> "h:mm:ss"
            else -> "h:mm"
        }
        val timeStr = SimpleDateFormat(timePattern, Locale.getDefault()).format(cal.time)
        val dateStr = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(cal.time)
        val amPm = if (prefs.clock24Hour) "" else SimpleDateFormat("a", Locale.getDefault()).format(cal.time)
        val scale = (prefs.clockSizePercent / 100f) * scaleFactor

        val baseTimeSize = (if (isLockscreen) 108f else 88f) * context.resources.displayMetrics.density * scale * 0.43f
        val textSizePx = baseTimeSize.coerceIn(Utils.sp(context, 42f), Utils.sp(context, 132f))

        // Draw date + battery pill above clock
        val dateY = centerY - textSizePx * 0.92f
        if (prefs.clockShowDate) {
            subPaint.textSize = Utils.sp(context, if (isLockscreen) 16f else 14f) * (0.88f + scale * 0.12f)
            subPaint.color = if (darkBg) Color.argb(232, 240, 248, 255) else Color.argb(215, 24, 38, 68)
            subPaint.setShadowLayer(8f, 0f, 2f, if (darkBg) Color.argb(95, 0, 0, 0) else Color.argb(45, 255, 255, 255))
            val label = if (prefs.clockShowBattery) "$dateStr  •  ${readBatteryPct()}%" else dateStr
            canvas.drawText(label, centerX, dateY, subPaint)
            subPaint.clearShadowLayer()
        }

        val colors = clockGradientColors(darkBg, centerX, centerY, textSizePx)

        when (styleIndex) {
            1 -> { // Glass Outline (hollow frosted stroke + rainbow rim!)
                strokePaint.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                strokePaint.textSize = textSizePx * 1.12f
                strokePaint.strokeWidth = Utils.dp(context, 2.6f)
                strokePaint.shader = colors
                timePaint.typeface = strokePaint.typeface
                timePaint.textSize = strokePaint.textSize
                timePaint.shader = null
                timePaint.color = Color.argb(if (darkBg) 42 else 68, 255, 255, 255)
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.14f, timePaint)
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.14f, strokePaint)
                strokePaint.shader = null
            }
            2 -> { // Analog Crystal Watch Dial!
                drawAnalogCrystal(canvas, centerX, centerY - textSizePx * 0.06f, textSizePx * 0.72f, cal, darkBg)
            }
            3 -> { // Minimal Tall Frosted Digits
                timePaint.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
                timePaint.textSize = textSizePx * 1.24f
                timePaint.shader = colors
                timePaint.setShadowLayer(18f, 0f, 6f, Color.argb(if (darkBg) 90 else 42, 16, 30, 62))
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.20f, timePaint)
                timePaint.clearShadowLayer()
                timePaint.shader = null
            }
            4 -> { // Dual Glass Pill (Hour | Minute inside translucent glass capsules)
                val hr = SimpleDateFormat(if (prefs.clock24Hour) "HH" else "hh", Locale.getDefault()).format(cal.time)
                val mn = SimpleDateFormat("mm", Locale.getDefault()).format(cal.time)
                val pillW = minOf(maxWidth * 0.34f, Utils.dp(context, 122f) * scale)
                val pillH = pillW * 0.88f
                val gap = Utils.dp(context, 16f)
                val cy = centerY - pillH * 0.08f
                val r = pillH * 0.32f
                drawClockPill(canvas, RectF(centerX - pillW - gap / 2f, cy - pillH / 2f, centerX - gap / 2f, cy + pillH / 2f), r, hr, darkBg, colors)
                drawClockPill(canvas, RectF(centerX + gap / 2f, cy - pillH / 2f, centerX + pillW + gap / 2f, cy + pillH / 2f), r, mn, darkBg, colors)
            }
            5 -> { // Neon Prism (glowing rainbow border + luminous core)
                timePaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                timePaint.textSize = textSizePx * 1.06f
                val glowCols = Utils.accentColors(prefs.accentColorIndex)
                timePaint.shader = LinearGradient(
                    centerX - maxWidth * 0.35f, centerY - textSizePx * 0.6f,
                    centerX + maxWidth * 0.35f, centerY + textSizePx * 0.4f,
                    glowCols, null, Shader.TileMode.CLAMP
                )
                timePaint.setShadowLayer(26f, 0f, 0f, Utils.withAlpha(glowCols[0], 175))
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.14f, timePaint)
                timePaint.clearShadowLayer()
                timePaint.shader = null
                timePaint.color = Color.argb(215, 255, 255, 255)
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.14f, timePaint)
            }
            else -> { // 0: Liquid Bold (authentic iOS depth effect glossy bold clock!)
                timePaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                timePaint.textSize = textSizePx * 1.15f
                timePaint.letterSpacing = -0.04f
                // Soft depth shadow behind digits
                timePaint.shader = null
                timePaint.color = Color.argb(if (darkBg) 88 else 36, 15, 28, 60)
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.18f + 7f, timePaint)
                // Main liquid glass gradient fill
                timePaint.shader = colors
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.16f, timePaint)
                // Crisp inner crystal edge stroke
                strokePaint.typeface = timePaint.typeface
                strokePaint.textSize = timePaint.textSize
                strokePaint.letterSpacing = -0.04f
                strokePaint.strokeWidth = Utils.dp(context, 1.3f)
                strokePaint.shader = null
                strokePaint.color = Color.argb(if (darkBg) 130 else 210, 255, 255, 255)
                canvas.drawText(timeStr, centerX, centerY + textSizePx * 0.16f, strokePaint)
                timePaint.letterSpacing = 0f
                strokePaint.letterSpacing = 0f
                timePaint.shader = null
            }
        }

        if (amPm.isNotEmpty() && styleIndex != 2 && styleIndex != 4) {
            subPaint.textSize = Utils.sp(context, 13f)
            subPaint.color = if (darkBg) Color.argb(185, 240, 248, 255) else Color.argb(175, 42, 62, 102)
            canvas.drawText(amPm, centerX, centerY + textSizePx * 0.38f, subPaint)
        }
    }

    private fun drawClockPill(canvas: Canvas, rect: RectF, r: Float, txt: String, darkBg: Boolean, textShader: Shader) {
        pillPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            Color.argb(if (darkBg) 82 else 155, 255, 255, 255),
            Color.argb(if (darkBg) 34 else 72, 210, 228, 255),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, pillPaint)
        pillPaint.shader = null

        pillStroke.strokeWidth = Utils.dp(context, 2.0f)
        pillStroke.shader = if (prefs.rainbowBorder) {
            LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                Utils.accentColors(prefs.accentColorIndex), null, Shader.TileMode.CLAMP)
        } else null
        if (pillStroke.shader == null) pillStroke.color = Color.argb(200, 255, 255, 255)
        canvas.drawRoundRect(rect, r, r, pillStroke)
        pillStroke.shader = null

        timePaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        timePaint.textSize = rect.height() * 0.54f
        timePaint.shader = textShader
        val fm = timePaint.fontMetrics
        canvas.drawText(txt, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, timePaint)
        timePaint.shader = null
    }

    private fun drawAnalogCrystal(canvas: Canvas, cx: Float, cy: Float, radius: Float, cal: Calendar, darkBg: Boolean) {
        // Frosted crystal watch face
        pillPaint.shader = RadialGradient(
            cx - radius * 0.25f, cy - radius * 0.25f, radius * 1.15f,
            Color.argb(if (darkBg) 115 else 195, 255, 255, 255),
            Color.argb(if (darkBg) 36 else 92, 185, 212, 255),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, pillPaint)
        pillPaint.shader = null

        pillStroke.strokeWidth = Utils.dp(context, 3.0f)
        pillStroke.shader = if (prefs.rainbowBorder) {
            SweepGradient(cx, cy, Utils.accentColors(prefs.accentColorIndex), null)
        } else null
        if (pillStroke.shader == null) pillStroke.color = Color.argb(225, 255, 255, 255)
        canvas.drawCircle(cx, cy, radius, pillStroke)
        pillStroke.shader = null

        // Hour ticks
        val tickColor = if (darkBg) Color.argb(210, 255, 255, 255) else Color.argb(185, 36, 52, 88)
        pillStroke.color = tickColor
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0 - 90.0)
            val inner = if (i % 3 == 0) radius * 0.76f else radius * 0.84f
            pillStroke.strokeWidth = Utils.dp(context, if (i % 3 == 0) 2.8f else 1.4f)
            canvas.drawLine(
                cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner,
                cx + cos(a).toFloat() * (radius * 0.92f), cy + sin(a).toFloat() * (radius * 0.92f),
                pillStroke
            )
        }

        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60f
        val hr = (cal.get(Calendar.HOUR) % 12) + min / 60f

        pillStroke.strokeCap = Paint.Cap.ROUND
        // Hour hand
        val ha = Math.toRadians(hr * 30.0 - 90.0)
        pillStroke.strokeWidth = Utils.dp(context, 5f)
        pillStroke.color = tickColor
        canvas.drawLine(cx, cy, cx + cos(ha).toFloat() * radius * 0.48f, cy + sin(ha).toFloat() * radius * 0.48f, pillStroke)
        // Minute hand
        val ma = Math.toRadians(min * 6.0 - 90.0)
        pillStroke.strokeWidth = Utils.dp(context, 3.2f)
        canvas.drawLine(cx, cy, cx + cos(ma).toFloat() * radius * 0.68f, cy + sin(ma).toFloat() * radius * 0.68f, pillStroke)
        // Second hand (accent)
        if (prefs.clockShowSeconds) {
            val sa = Math.toRadians(sec * 6.0 - 90.0)
            pillStroke.strokeWidth = Utils.dp(context, 1.8f)
            pillStroke.color = Color.parseColor("#FF6FA8")
            canvas.drawLine(cx, cy, cx + cos(sa).toFloat() * radius * 0.78f, cy + sin(sa).toFloat() * radius * 0.78f, pillStroke)
        }
        // Center crystal jewel
        pillPaint.color = Color.WHITE
        canvas.drawCircle(cx, cy, Utils.dp(context, 4.5f), pillPaint)
    }

    private fun clockGradientColors(darkBg: Boolean, cx: Float, cy: Float, textSize: Float): Shader {
        val top = cy - textSize * 0.75f
        val bot = cy + textSize * 0.25f
        return when (prefs.clockTint) {
            1 -> LinearGradient(cx - textSize, top, cx + textSize, bot, Utils.accentColors(0), null, Shader.TileMode.CLAMP)
            2 -> LinearGradient(cx, top, cx, bot, Color.parseColor("#E6FCFF"), Color.parseColor("#55C8FF"), Shader.TileMode.CLAMP)
            3 -> LinearGradient(cx, top, cx, bot, Color.parseColor("#FFF0F7"), Color.parseColor("#E586CE"), Shader.TileMode.CLAMP)
            4 -> LinearGradient(cx, top, cx, bot, Color.argb(235, 32, 42, 68), Color.argb(195, 76, 94, 134), Shader.TileMode.CLAMP)
            else -> if (darkBg) {
                LinearGradient(cx, top, cx, bot, Color.argb(248, 255, 255, 255), Color.argb(155, 210, 232, 255), Shader.TileMode.CLAMP)
            } else {
                LinearGradient(cx, top, cx, bot, Color.argb(245, 255, 255, 255), Color.argb(195, 92, 128, 198), Shader.TileMode.CLAMP)
            }
        }
    }
}
