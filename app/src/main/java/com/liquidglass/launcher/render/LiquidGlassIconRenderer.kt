package com.liquidglass.launcher.render

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import com.liquidglass.launcher.R
import com.liquidglass.launcher.data.HomeItem
import com.liquidglass.launcher.data.Prefs
import com.liquidglass.launcher.util.Utils
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders every installed app icon into a stunning 3D Liquid Glass icon matching
 * the user's reference photos — with LRU caching + background thread rendering
 * for silky smooth zero-lag performance even on older Android phones!
 */
class LiquidGlassIconRenderer(private val context: Context, private val prefs: Prefs) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(2)

    // Keep icon cache compact (~6-10MB) so low-RAM phones never lag or OOM
    private val cache = object : LruCache<String, Bitmap>(160) {}
    private val signatureCache = HashMap<Int, Bitmap>()
    private val domColorCache = HashMap<String, Int>()

    fun clearCache() {
        cache.evictAll()
    }

    fun getAccentColor(key: String): Int = domColorCache[key] ?: Color.parseColor("#6BCBFF")

    fun getCachedIcon(pkg: String, activity: String, sizePx: Int): Bitmap? {
        val ck = cacheKey(pkg, activity, sizePx)
        return cache.get(ck)
    }

    fun loadIconAsync(pkg: String, activity: String, sizePx: Int, callback: (Bitmap) -> Unit) {
        val ck = cacheKey(pkg, activity, sizePx)
        cache.get(ck)?.let {
            callback(it)
            return
        }
        executor.execute {
            val bmp = renderIcon(pkg, activity, sizePx)
            if (bmp != null) {
                cache.put(ck, bmp)
                mainHandler.post { callback(bmp) }
            }
        }
    }

    fun renderIconSync(pkg: String, activity: String, sizePx: Int): Bitmap? {
        val ck = cacheKey(pkg, activity, sizePx)
        cache.get(ck)?.let { return it }
        val bmp = renderIcon(pkg, activity, sizePx)
        if (bmp != null) cache.put(ck, bmp)
        return bmp
    }

    fun renderFolderPreview(folder: HomeItem.FolderItem, sizePx: Int): Bitmap {
        val key = "folder_${folder.id}_${folder.items.size}_${prefs.iconStyle}_${prefs.glassTransparency}_${prefs.rainbowBorder}_$sizePx"
        cache.get(key)?.let { return it }

        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val pad = sizePx * 0.04f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val r = sizePx * (prefs.iconCornerPercent / 100f).coerceIn(0.14f, 0.45f)

        // Frosted liquid glass folder container
        val gd = GlassDrawable(
            cornerRadiusPx = r,
            transparencyPercent = maxOf(48, prefs.glassTransparency),
            rainbowBorder = prefs.rainbowBorder,
            darkMode = prefs.isDarkWallpaperTheme(),
            accentColors = Utils.accentColors(prefs.accentColorIndex),
            strokeWidthPx = maxOf(2.5f, sizePx * 0.022f),
            drawDroplets = prefs.iconStyle == 1,
            shadowEnabled = true
        )
        gd.setBounds(0, 0, sizePx, sizePx)
        gd.draw(c)

        // Draw 2x2 mini glass icons inside
        val innerPad = sizePx * 0.16f
        val gap = sizePx * 0.07f
        val cell = (rect.width() - innerPad * 2f - gap) / 2f
        val miniSize = maxOf(24, cell.toInt())
        for (i in 0 until minOf(4, folder.items.size)) {
            val col = i % 2
            val row = i / 2
            val left = rect.left + innerPad + col * (cell + gap)
            val top = rect.top + innerPad + row * (cell + gap)
            val item = folder.items[i]
            val mini = renderIconSync(item.packageName, item.activityName, miniSize)
            if (mini != null) {
                c.drawBitmap(mini, null, RectF(left, top, left + cell, top + cell), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            }
        }
        cache.put(key, bmp)
        return bmp
    }

    private fun cacheKey(pkg: String, activity: String, sizePx: Int): String =
        "$pkg/$activity|${prefs.iconStyle}|${prefs.useSignatureIcons}|${prefs.iconCornerPercent}|${prefs.glassTransparency}|${prefs.rainbowBorder}|${prefs.accentColorIndex}|${prefs.isDarkWallpaperTheme()}|$sizePx"

    private fun renderIcon(pkg: String, activity: String, sizePx: Int): Bitmap? {
        val sz = maxOf(48, sizePx)
        // 1. Check built-in Signature Liquid Glass Art (matches user's reference photos!)
        if (prefs.useSignatureIcons) {
            val sigRes = findSignatureDrawable(pkg)
            if (sigRes != 0) {
                val base = loadSignatureBitmap(sigRes)
                if (base != null) {
                    val out = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
                    val c = Canvas(out)
                    val pad = sz * 0.045f
                    val dst = RectF(pad, pad, sz - pad, sz - pad)
                    // Soft caustic shadow underneath
                    val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(if (prefs.isDarkWallpaperTheme()) 95 else 52, 20, 32, 65)
                    }
                    c.drawRoundRect(RectF(dst.left + 2f, dst.top + sz * 0.045f, dst.right - 2f, dst.bottom + sz * 0.03f), sz * 0.25f, sz * 0.25f, sp)
                    c.drawBitmap(base, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    domColorCache["$pkg/$activity"] = Utils.extractDominantColor(base)
                    return out
                }
            }
        }

        // 2. Load real device app icon
        val drawable: Drawable = try {
            val pm = context.packageManager
            val cn = android.content.ComponentName(pkg, activity)
            pm.getActivityIcon(cn)
        } catch (_: Exception) {
            try {
                context.packageManager.getApplicationIcon(pkg)
            } catch (_: Exception) {
                return null
            }
        }

        val rawBmp = drawableToBitmap(drawable, (sz * 0.85f).toInt())
        val domColor = Utils.extractDominantColor(rawBmp)
        domColorCache["$pkg/$activity"] = domColor

        return wrapInLiquidGlass(rawBmp, domColor, sz, prefs.iconStyle)
    }

    private fun findSignatureDrawable(pkg: String): Int {
        val p = pkg.lowercase()
        val orb = prefs.iconStyle == 4
        return when {
            p.contains("instagram") -> if (orb) R.drawable.glass_icon_instagram_orb else R.drawable.glass_icon_instagram
            p.contains("youtube") -> R.drawable.glass_icon_youtube
            p.contains("chrome") -> R.drawable.glass_icon_chrome
            p.contains("com.google.android.gm") || p.contains("gmail") -> R.drawable.glass_icon_gmail
            p.contains("photos") || p.contains("gallery") -> if (prefs.iconStyle == 3) R.drawable.glass_icon_photos_petal else R.drawable.glass_icon_photos
            p.contains("calculator") || p.endsWith(".calc") -> R.drawable.glass_icon_calculator
            p.contains("dialer") || p.contains("com.android.phone") || p.contains("incallui") || p.contains("com.samsung.android.dialer") -> R.drawable.glass_icon_phone
            else -> 0
        }
    }

    private fun loadSignatureBitmap(resId: Int): Bitmap? {
        synchronized(signatureCache) {
            signatureCache[resId]?.let { return it }
            val bmp = try {
                BitmapFactory.decodeResource(context.resources, resId)
            } catch (_: Exception) {
                null
            }
            if (bmp != null) signatureCache[resId] = bmp
            return bmp
        }
    }

    private fun drawableToBitmap(d: Drawable, size: Int): Bitmap {
        if (d is BitmapDrawable && d.bitmap != null && !d.bitmap.isRecycled) {
            return Bitmap.createScaledBitmap(d.bitmap, size, size, true)
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        d.setBounds(0, 0, size, size)
        d.draw(c)
        return bmp
    }

    private fun wrapInLiquidGlass(src: Bitmap, domColor: Int, sz: Int, style: Int): Bitmap {
        val out = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val pad = sz * 0.055f
        val rect = RectF(pad, pad, sz - pad, sz - pad)
        val cornerFrac = (prefs.iconCornerPercent / 100f).coerceIn(0.14f, 0.50f)
        val radius = rect.width() * cornerFrac
        val dark = prefs.isDarkWallpaperTheme()

        // 1. Caustic soft colored shadow underneath (matches photos!)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        shadowPaint.color = Utils.withAlpha(domColor, if (dark) 90 else 58)
        val shRect = RectF(rect.left + sz * 0.04f, rect.top + sz * 0.07f, rect.right - sz * 0.04f, rect.bottom + sz * 0.045f)
        if (style == 4) {
            c.drawCircle(shRect.centerX(), shRect.centerY(), shRect.width() * 0.48f, shadowPaint)
        } else {
            c.drawRoundRect(shRect, radius, radius, shadowPaint)
        }

        // Build clip shape
        val clipPath = Path()
        if (style == 4) {
            // Wavy scalloped crystal orb (matches Instagram orb photo 0nu7gi!)
            val cx = rect.centerX()
            val cy = rect.centerY()
            val baseR = rect.width() * 0.475f
            val steps = 72
            for (i in 0..steps) {
                val a = (i.toFloat() / steps) * (Math.PI * 2.0)
                val wave = 1.0f + 0.055f * sin(a * 12.0).toFloat()
                val px = cx + cos(a).toFloat() * baseR * wave
                val py = cy + sin(a).toFloat() * baseR * wave
                if (i == 0) clipPath.moveTo(px, py) else clipPath.lineTo(px, py)
            }
            clipPath.close()
        } else {
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        }

        c.save()
        c.clipPath(clipPath)

        // 2. Translucent liquid glass base tile
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            0 -> { // Crystal Clear (frosted white translucent tinted by app color)
                val topC = if (dark) Color.argb(135, 255, 255, 255) else Color.argb(185, 255, 255, 255)
                val botC = Utils.withAlpha(domColor, 72)
                bgPaint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, topC, botC, Shader.TileMode.CLAMP)
            }
            1 -> { // Aqua Jelly (deep glossy tinted liquid glass)
                val topC = blend(domColor, Color.WHITE, 0.32f, 225)
                val botC = blend(domColor, Color.BLACK, 0.18f, 235)
                bgPaint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, topC, botC, Shader.TileMode.CLAMP)
            }
            2 -> { // Prism Rainbow (iridescent crystal glass square)
                bgPaint.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(
                        Color.argb(175, 255, 255, 255),
                        Utils.withAlpha(domColor, 95),
                        Color.argb(165, 220, 235, 255)
                    ), null, Shader.TileMode.CLAMP
                )
            }
            3 -> { // Frosted Pebble (milky bright soft pebble squircle)
                bgPaint.shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    Color.argb(232, 252, 253, 255),
                    Color.argb(208, 228, 234, 246),
                    Shader.TileMode.CLAMP
                )
            }
            4 -> { // Wavy Orb (rich luminous core)
                bgPaint.shader = RadialGradient(
                    rect.centerX(), rect.centerY() - rect.height() * 0.1f, rect.width() * 0.56f,
                    intArrayOf(blend(domColor, Color.WHITE, 0.38f, 238), domColor, blend(domColor, Color.BLACK, 0.2f, 228)),
                    null, Shader.TileMode.CLAMP
                )
            }
            else -> { // Original + Glass overlay
                bgPaint.color = Color.argb(40, 255, 255, 255)
            }
        }
        c.drawRect(rect, bgPaint)

        // 3. Draw inner app icon scaled nicely inside glass frame
        val iconScale = when (style) {
            5 -> 0.96f
            1, 4 -> 0.68f
            else -> 0.72f
        }
        val iSize = rect.width() * iconScale
        val iLeft = rect.centerX() - iSize / 2f
        val iTop = rect.centerY() - iSize / 2f
        val iconDst = RectF(iLeft, iTop, iLeft + iSize, iTop + iSize)
        val ip = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (style == 0) {
            ip.alpha = 235
        } else if (style == 3) {
            ip.alpha = 242
        }
        c.save()
        val innerClip = Path()
        innerClip.addRoundRect(iconDst, iSize * 0.24f, iSize * 0.24f, Path.Direction.CW)
        c.clipPath(innerClip)
        c.drawBitmap(src, null, iconDst, ip)
        c.restore()

        // 4. Sculpted glossy upper dome specular highlight (3D liquid glass curve!)
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        sheenPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.top + rect.height() * 0.54f,
            Color.argb(if (style == 5) 110 else 165, 255, 255, 255),
            Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
        c.drawOval(RectF(rect.left - rect.width() * 0.1f, rect.top - rect.height() * 0.16f,
            rect.right + rect.width() * 0.1f, rect.top + rect.height() * 0.52f), sheenPaint)

        // Bright pinpoint curved glint top-left
        val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        glintPaint.color = Color.argb(185, 255, 255, 255)
        c.save()
        c.rotate(-28f, rect.left + rect.width() * 0.28f, rect.top + rect.height() * 0.20f)
        c.drawOval(RectF(rect.left + rect.width() * 0.18f, rect.top + rect.height() * 0.15f,
            rect.left + rect.width() * 0.38f, rect.top + rect.height() * 0.23f), glintPaint)
        c.restore()

        // Bottom inner bounce refraction glow
        val bouncePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bouncePaint.shader = LinearGradient(
            rect.left, rect.bottom, rect.left, rect.bottom - rect.height() * 0.26f,
            Utils.withAlpha(if (style == 2) Color.WHITE else blend(domColor, Color.WHITE, 0.55f, 155), 110),
            0, Shader.TileMode.CLAMP
        )
        c.drawRect(RectF(rect.left, rect.bottom - rect.height() * 0.28f, rect.right, rect.bottom), bouncePaint)

        // 5. Real surface water droplets for Aqua Jelly & Prism styles (matches Chrome/Photos!)
        if (style == 1 || style == 2 || style == 4) {
            drawDroplet(c, rect.left + rect.width() * 0.22f, rect.top + rect.height() * 0.72f, sz * 0.042f)
            drawDroplet(c, rect.right - rect.width() * 0.22f, rect.top + rect.height() * 0.28f, sz * 0.032f)
            drawDroplet(c, rect.right - rect.width() * 0.28f, rect.bottom - rect.height() * 0.22f, sz * 0.025f)
        }

        // 6. Sparkle star specular points on Prism Rainbow (matches Gmail photo 3rksu7!)
        if (style == 2) {
            drawSparkle(c, rect.left + rect.width() * 0.20f, rect.top + rect.height() * 0.16f, sz * 0.065f)
            drawSparkle(c, rect.right - rect.width() * 0.16f, rect.bottom - rect.height() * 0.20f, sz * 0.055f)
        }

        c.restore()

        // 7. Outer crisp chromatic / crystal refractive glass rim border
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        rimPaint.style = Paint.Style.STROKE
        rimPaint.strokeWidth = maxOf(2.2f, sz * (if (style == 4) 0.046f else 0.036f))
        val useRainbow = prefs.rainbowBorder || style == 2
        rimPaint.shader = if (useRainbow) {
            LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                Utils.accentColors(prefs.accentColorIndex),
                null, Shader.TileMode.CLAMP
            )
        } else {
            LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(Color.argb(245, 255, 255, 255), Utils.withAlpha(domColor, 180), Color.argb(220, 255, 255, 255)),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawPath(clipPath, rimPaint)

        // Subtle crisp white outer specular edge
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        edgePaint.style = Paint.Style.STROKE
        edgePaint.strokeWidth = maxOf(1.0f, sz * 0.012f)
        edgePaint.color = Color.argb(215, 255, 255, 255)
        c.drawPath(clipPath, edgePaint)

        return out
    }

    private fun drawDroplet(c: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.argb(58, 10, 20, 42)
        c.drawCircle(cx + r * 0.25f, cy + r * 0.38f, r, p)
        p.color = Color.argb(95, 255, 255, 255)
        c.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = maxOf(0.8f, r * 0.22f)
        p.color = Color.argb(175, 255, 255, 255)
        c.drawCircle(cx, cy, r * 0.9f, p)
        p.style = Paint.Style.FILL
        p.color = Color.argb(245, 255, 255, 255)
        c.drawCircle(cx - r * 0.32f, cy - r * 0.32f, r * 0.36f, p)
    }

    private fun drawSparkle(c: Canvas, cx: Float, cy: Float, size: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 255, 255, 255) }
        val path = Path().apply {
            moveTo(cx, cy - size)
            quadTo(cx, cy, cx + size, cy)
            quadTo(cx, cy, cx, cy + size)
            quadTo(cx, cy, cx - size, cy)
            quadTo(cx, cy, cx, cy - size)
            close()
        }
        c.drawPath(path, p)
    }

    private fun blend(c1: Int, c2: Int, ratio: Float, alpha: Int): Int {
        val inv = 1f - ratio
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt().coerceIn(0, 255)
        return Color.argb(alpha, r, g, b)
    }
}
