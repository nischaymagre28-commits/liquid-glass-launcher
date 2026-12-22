package com.liquidglass.launcher.ui

import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Scroller
import com.liquidglass.launcher.data.Prefs
import kotlin.math.abs
import kotlin.math.sin

/**
 * Lightweight, zero-lag horizontal paged workspace powering all 9 scrolling effects:
 * 0=Parallax Glass, 1=Depth Scale, 2=Liquid Wave, 3=Cube 3D, 4=Stack Card,
 * 5=Accordion, 6=Zoom Out, 7=Rotate Glass, 8=Classic Slide
 * Plus vertical swipe-up / swipe-down gesture detection.
 */
class GlassPagerView(context: Context, private val prefs: Prefs) : ViewGroup(context) {

    var onPageScroll: ((normalizedOffset: Float, continuousPage: Float, page0Alpha: Float) -> Unit)? = null
    var onPageSettled: ((newPage: Int, prevPage: Int) -> Unit)? = null
    var onSwipeDown: ((startX: Float) -> Unit)? = null
    var onSwipeUp: (() -> Unit)? = null
    var onDoubleTap: (() -> Unit)? = null

    private val scroller = Scroller(context, DecelerateInterpolator(1.6f))
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var velocityTracker: VelocityTracker? = null

    private var currentPage = 0
    private var lastX = 0f
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var verticalHandled = false
    private var lastTapTime = 0L

    init {
        clipChildren = false
        clipToPadding = false
    }

    fun getCurrentPage(): Int = currentPage

    fun snapToPage(page: Int, smooth: Boolean = true) {
        if (childCount == 0) return
        val target = page.coerceIn(0, childCount - 1)
        val prev = currentPage
        currentPage = target
        val targetX = target * width
        if (smooth && width > 0) {
            val dx = targetX - scrollX
            val dur = (280 + minOf(180, abs(dx) / 5)).coerceIn(220, 460)
            scroller.startScroll(scrollX, 0, dx, 0, dur)
            postInvalidateOnAnimation()
        } else {
            scroller.abortAnimation()
            scrollTo(targetX, 0)
            applyPageTransforms()
        }
        if (prev != target) onPageSettled?.invoke(target, prev)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) getChildAt(i).measure(cw, ch)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        for (i in 0 until childCount) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, h)
        }
        if (changed && w > 0) {
            currentPage = currentPage.coerceIn(0, maxOf(0, childCount - 1))
            scrollTo(currentPage * w, 0)
            applyPageTransforms()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; lastX = ev.x
                dragging = !scroller.isFinished
                verticalHandled = false
                if (!scroller.isFinished) scroller.abortAnimation()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - downX)
                val dy = abs(ev.y - downY)
                if (dx > touchSlop && dx > dy * 1.1f) {
                    dragging = true
                    return true
                }
                if (dy > touchSlop * 2.2f && dy > dx * 1.5f) {
                    return true
                }
            }
        }
        return dragging
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
        velocityTracker?.addMovement(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; lastX = ev.x
                verticalHandled = false
                if (!scroller.isFinished) scroller.abortAnimation()
                val now = System.currentTimeMillis()
                if (now - lastTapTime < 280L) {
                    onDoubleTap?.invoke()
                    lastTapTime = 0L
                } else {
                    lastTapTime = now
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val totalDx = ev.x - downX
                val totalDy = ev.y - downY
                if (!dragging && !verticalHandled && abs(totalDy) > touchSlop * 2.6f && abs(totalDy) > abs(totalDx) * 1.4f) {
                    verticalHandled = true
                    if (totalDy > 0) onSwipeDown?.invoke(downX) else onSwipeUp?.invoke()
                    return true
                }
                if (!verticalHandled && (dragging || abs(totalDx) > touchSlop)) {
                    dragging = true
                    val delta = (lastX - ev.x).toInt()
                    val maxScroll = maxOf(0, (childCount - 1) * width)
                    val target = scrollX + delta
                    // Elastic liquid rubber-band overscroll
                    val clamped = when {
                        target < 0 -> (target * 0.35f).toInt().coerceAtLeast(-width / 4)
                        target > maxScroll -> maxScroll + ((target - maxScroll) * 0.35f).toInt().coerceAtMost(width / 4)
                        else -> target
                    }
                    scrollTo(clamped, 0)
                    applyPageTransforms()
                }
                lastX = ev.x
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging && width > 0) {
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    val target = when {
                        vx < -480f -> currentPage + 1
                        vx > 480f -> currentPage - 1
                        else -> ((scrollX + width / 2f) / width).toInt()
                    }
                    snapToPage(target, smooth = true)
                }
                dragging = false
                verticalHandled = false
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return true
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.currX, scroller.currY)
            applyPageTransforms()
            postInvalidateOnAnimation()
        }
    }

    fun applyPageTransforms() {
        val w = width.toFloat()
        if (w <= 0f || childCount == 0) return

        val maxScroll = maxOf(1f, (childCount - 1) * w)
        val normalized = (scrollX / maxScroll).coerceIn(0f, 1f)
        val contPage = (scrollX / w).coerceIn(0f, (childCount - 1).toFloat())
        val page0Alpha = (1f - contPage * 1.15f).coerceIn(0f, 1f)
        onPageScroll?.invoke(normalized, contPage, page0Alpha)

        val effect = if (prefs.performanceMode == 2) 8 else prefs.scrollEffect
        val density = resources.displayMetrics.density
        cameraDistanceSafe(density)

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val offset = (i * w - scrollX) / w // -1 (left), 0 (center), +1 (right)
            val absOff = abs(offset).coerceIn(0f, 1.5f)

            // Reset baseline
            child.rotationY = 0f
            child.rotation = 0f
            child.scaleX = 1f
            child.scaleY = 1f
            child.translationX = 0f
            child.translationY = 0f
            child.alpha = 1f
            child.pivotX = w / 2f
            child.pivotY = height / 2f

            when (effect) {
                0 -> { // Parallax Glass
                    child.translationX = offset * w * 0.14f
                    val s = 1f - absOff * 0.08f
                    child.scaleX = s; child.scaleY = s
                    child.alpha = (1f - absOff * 0.35f).coerceIn(0.45f, 1f)
                }
                1 -> { // Depth Scale
                    val s = (1f - absOff * 0.24f).coerceIn(0.72f, 1f)
                    child.scaleX = s; child.scaleY = s
                    child.alpha = (1f - absOff * 0.55f).coerceIn(0.25f, 1f)
                    child.translationY = absOff * 26f * density
                }
                2 -> { // Liquid Wave
                    child.translationY = sin(offset * Math.PI.toFloat()) * 42f * density
                    val s = 1f - absOff * 0.06f
                    child.scaleX = s; child.scaleY = s
                    child.rotation = offset * 4.5f
                }
                3 -> { // Cube 3D
                    child.pivotX = if (offset < 0f) w else 0f
                    child.rotationY = offset * 38f
                    child.alpha = (1f - absOff * 0.25f).coerceIn(0.55f, 1f)
                }
                4 -> { // Stack Card
                    if (offset < 0f) {
                        child.translationX = -offset * w * 0.65f
                        val s = (1f + offset * 0.16f).coerceIn(0.8f, 1f)
                        child.scaleX = s; child.scaleY = s
                        child.alpha = (1f + offset * 0.6f).coerceIn(0.3f, 1f)
                    }
                }
                5 -> { // Accordion
                    child.pivotX = if (offset < 0f) w else 0f
                    child.scaleX = (1f - absOff * 0.65f).coerceIn(0.35f, 1f)
                    child.alpha = (1f - absOff * 0.4f).coerceIn(0.4f, 1f)
                }
                6 -> { // Zoom Out
                    val s = (1f - absOff * 0.35f).coerceIn(0.6f, 1f)
                    child.scaleX = s; child.scaleY = s
                    child.alpha = (1f - absOff * 0.7f).coerceIn(0.2f, 1f)
                }
                7 -> { // Rotate Glass
                    child.pivotY = height * 1.4f
                    child.rotation = offset * 14f
                    child.alpha = (1f - absOff * 0.35f).coerceIn(0.4f, 1f)
                }
                else -> { /* 8: Classic Slide — pure hardware scroll */ }
            }
        }
    }

    private fun cameraDistanceSafe(density: Float) {
        val dist = 12000f * density
        for (i in 0 until childCount) {
            getChildAt(i).cameraDistance = dist
        }
    }
}
