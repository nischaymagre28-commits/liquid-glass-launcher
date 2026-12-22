package com.liquidglass.launcher.util

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import com.liquidglass.launcher.data.Prefs
import kotlin.math.abs

object Utils {
    fun dp(context: Context, value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    fun dpInt(context: Context, value: Float): Int = dp(context, value).toInt()

    fun sp(context: Context, value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, context.resources.displayMetrics)

    fun applyEdgeToEdge(activity: Activity, darkIcons: Boolean = false) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            val ctrl = window.insetsController
            if (ctrl != null) {
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                ctrl.setSystemBarsAppearance(if (darkIcons) mask else 0, mask)
            }
        } else {
            @Suppress("DEPRECATION")
            var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (darkIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                @Suppress("DEPRECATION")
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
            if (darkIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = flags
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
    }

    fun getStatusBarHeight(context: Context): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dpInt(context, 28f)
    }

    fun getNavBarHeight(context: Context): Int {
        val resId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dpInt(context, 24f)
    }

    fun haptic(context: Context, prefs: Prefs, strong: Boolean = false) {
        if (!prefs.hapticFeedback) return
        try {
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vib ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ms = if (strong) 22L else 11L
                val amp = if (strong) 130 else 65
                vib.vibrate(VibrationEffect.createOneShot(ms, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(if (strong) 20L else 10L)
            }
        } catch (_: Exception) {
        }
    }

    fun accentColors(index: Int): IntArray = when (index) {
        1 -> intArrayOf(Color.parseColor("#6CF2FF"), Color.parseColor("#47B8FF"), Color.parseColor("#A6FFFF"))
        2 -> intArrayOf(Color.parseColor("#FF87C9"), Color.parseColor("#FFB2E2"), Color.parseColor("#C28FFF"))
        3 -> intArrayOf(Color.parseColor("#48E59B"), Color.parseColor("#7FFFD4"), Color.parseColor("#2EC4B6"))
        4 -> intArrayOf(Color.parseColor("#A78BFA"), Color.parseColor("#72A5FF"), Color.parseColor("#E08AFF"))
        5 -> intArrayOf(Color.parseColor("#FFD166"), Color.parseColor("#FF9F68"), Color.parseColor("#FFF0A6"))
        else -> intArrayOf(
            Color.parseColor("#FF8BA7"),
            Color.parseColor("#FFE285"),
            Color.parseColor("#6FF0B6"),
            Color.parseColor("#6BD5FF"),
            Color.parseColor("#C591FF"),
            Color.parseColor("#FF8BA7")
        )
    }

    fun extractDominantColor(bmp: Bitmap?): Int {
        if (bmp == null || bmp.isRecycled) return Color.parseColor("#5EC8FF")
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
        val step = maxOf(1, minOf(bmp.width, bmp.height) / 10)
        var y = step
        while (y < bmp.height - step) {
            var x = step
            while (x < bmp.width - step) {
                val c = bmp.getPixel(x, y)
                if (Color.alpha(c) > 150) {
                    val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
                    val max = maxOf(r, g, b); val min = minOf(r, g, b)
                    if (max - min > 25) { // prefer saturated accent pixels
                        rSum += r; gSum += g; bSum += b; count++
                    }
                }
                x += step
            }
            y += step
        }
        return if (count > 0) {
            Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        } else {
            Color.parseColor("#6BBFFF")
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    /** Fast lightweight arithmetic evaluator for instant search bar calculator. */
    fun tryEvalMath(raw: String): String? {
        val expr = raw.replace(" ", "").replace("×", "*").replace("÷", "/")
        if (expr.length < 3 || !expr.any { it in "+-*/" }) return null
        if (!expr.all { it.isDigit() || it in "+-*/.()" }) return null
        return try {
            val res = MathParser(expr).parse()
            if (res.isNaN() || res.isInfinite()) null
            else if (abs(res - res.toLong()) < 1e-9) res.toLong().toString()
            else String.format("%.4f", res).trimEnd('0').trimEnd('.')
        } catch (_: Exception) {
            null
        }
    }

    private class MathParser(val s: String) {
        var pos = -1; var ch = 0
        fun nextChar() { ch = if (++pos < s.length) s[pos].code else -1 }
        fun eat(c: Int): Boolean { if (ch == c) { nextChar(); return true }; return false }
        fun parse(): Double { nextChar(); val x = parseExpr(); if (pos < s.length) throw RuntimeException(); return x }
        fun parseExpr(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }
        fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> x / parseFactor()
                    else -> return x
                }
            }
        }
        fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            val start = pos
            val x = when {
                eat('('.code) -> { val v = parseExpr(); if (!eat(')'.code)) throw RuntimeException(); v }
                ch in '0'.code..'9'.code || ch == '.'.code -> {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    s.substring(start, pos).toDouble()
                }
                else -> throw RuntimeException()
            }
            return x
        }
    }
}
