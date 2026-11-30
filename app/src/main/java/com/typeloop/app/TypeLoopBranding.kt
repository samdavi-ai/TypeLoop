package com.typeloop.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.accessibility.AccessibilityManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import kotlin.math.min
import kotlin.random.Random

internal class TypeLoopLogoView(context: Context) : View(context) {
    private val mark = TypeLoopMark()
    private var accentColor: Int? = null
    private var secondaryColor: Int? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setColors(accent: Int, secondary: Int) {
        if (accentColor == accent && secondaryColor == secondary) return
        accentColor = accent
        secondaryColor = secondary
        mark.setColors(accent, secondary)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val contentWidth = width - paddingLeft - paddingRight
        val contentHeight = height - paddingTop - paddingBottom
        val scale = min(contentWidth / 68f, contentHeight / 34f)
        if (scale <= 0f) return
        canvas.save()
        canvas.translate(paddingLeft + contentWidth / 2f, paddingTop + contentHeight / 2f)
        canvas.scale(scale, scale)
        canvas.translate(-53.5f, -54f)
        mark.draw(canvas)
        canvas.restore()
    }
}

internal fun showTypeLoopSplash(host: FrameLayout) {
    val accessibility = host.context.getSystemService(AccessibilityManager::class.java)
    if (!ValueAnimator.areAnimatorsEnabled() || accessibility?.isTouchExplorationEnabled == true) return
    host.addView(TypeLoopSplashView(host.context), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
}

private class TypeLoopSplashView(context: Context) : View(context) {
    private val mark = TypeLoopMark()
    private val density = resources.displayMetrics.density
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val launchGlow = RadialGradient(
        52f, 54f, 65f, intArrayOf(0x574A2488, 0x173A3176, 0x003A3176),
        floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
    )
    private val launchSurface = context.getColor(R.color.typeloop_surface)
    private val glyphs = createGlyphs()
    private var fraction = 0f
    private var animator: ValueAnimator? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        isClickable = false
        isFocusable = false
        ink.textAlign = Paint.Align.CENTER
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (fraction > 0f || windowVisibility != VISIBLE) {
            finish()
            return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 560
            interpolator = LinearInterpolator()
            addUpdateListener {
                fraction = it.animatedValue as Float
                alpha = 1f - progress(0.60f, 1f)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finish()
            })
            start()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) animator?.cancel()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    private fun finish() {
        alpha = 0f
        post { (parent as? FrameLayout)?.removeView(this) }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(launchSurface)
        val scale = min(width / 160f, density * 1.75f)
        canvas.save()
        canvas.translate(width / 2f, height / 2f - density * 10)
        canvas.scale(scale, scale)
        canvas.translate(-53.5f, -54f)

        ink.shader = launchGlow
        ink.alpha = 190
        canvas.drawCircle(52f, 54f, 65f, ink)
        ink.shader = null

        val gathered = progress(0f, .59f)
        val ease = 1f - (1f - gathered) * (1f - gathered)
        ink.typeface = Typeface.MONOSPACE
        for (glyph in glyphs) {
            ink.color = glyph.color
            ink.alpha = ((1f - progress(.22f, .64f)) * glyph.opacity).toInt()
            ink.textSize = 5.6f - 2.2f * ease
            val x = glyph.startX + (glyph.endX - glyph.startX) * ease
            val y = glyph.startY + (glyph.endY - glyph.startY) * ease
            canvas.drawText(glyph.value, x, y, ink)
        }
        mark.draw(canvas, reveal = progress(.10f, .60f), cursor = progress(.34f, .62f))

        ink.typeface = WORDMARK_FACE
        ink.textSize = 10f
        ink.color = 0xFFF4F0FF.toInt()
        ink.alpha = (255 * progress(.31f, .67f)).toInt()
        canvas.drawText("TypeLoop", 53.5f, 81f, ink)
        canvas.restore()
    }

    private fun progress(from: Float, to: Float): Float = ((fraction - from) / (to - from)).coerceIn(0f, 1f)

    private fun createGlyphs(): List<SplashGlyph> {
        val position = FloatArray(2)
        return List(22) { index ->
            mark.positionAt(index / 22f, position)
            SplashGlyph(
                GLYPHS.random().toString(),
                -9f + Random.nextFloat() * 125f,
                13f + Random.nextFloat() * 85f,
                position[0],
                position[1] + 1f,
                if (index % 2 == 0) 0xFF8AFFF1.toInt() else 0xFFC4A0FF.toInt(),
                Random.nextInt(105, 210),
            )
        }
    }

    private data class SplashGlyph(
        val value: String,
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val color: Int,
        val opacity: Int,
    )

    private companion object {
        const val GLYPHS = "0123456789abcdefghijklmnopqrstuvwxyz"
        val WORDMARK_FACE: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}

private class TypeLoopMark {
    private val infinity = Path().apply {
        moveTo(50f, 54f)
        cubicTo(43f, 46f, 39f, 43f, 35f, 43f)
        cubicTo(29f, 43f, 25f, 48f, 25f, 54f)
        cubicTo(25f, 60f, 29f, 65f, 35f, 65f)
        cubicTo(41f, 65f, 45f, 60f, 50f, 54f)
        cubicTo(56f, 47f, 60f, 43f, 65f, 43f)
        cubicTo(71f, 43f, 75f, 48f, 75f, 54f)
        cubicTo(75f, 60f, 71f, 65f, 65f, 65f)
        cubicTo(59f, 65f, 55f, 60f, 50f, 54f)
    }
    private val pathMeasure = PathMeasure(infinity, false)
    private val trace = Path()
    private val cursor = Path().apply {
        moveTo(82f, 46f)
        lineTo(82f, 62f)
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        setColors(0xFFCB9BFF.toInt(), 0xFF6BF7ED.toInt())
    }

    fun setColors(accent: Int, secondary: Int) {
        paint.shader = LinearGradient(25f, 43f, 82f, 64f, accent, secondary, Shader.TileMode.CLAMP)
    }

    fun positionAt(fraction: Float, position: FloatArray) {
        pathMeasure.getPosTan(pathMeasure.length * fraction, position, null)
    }

    fun draw(canvas: Canvas, reveal: Float = 1f, cursor: Float = 1f) {
        if (reveal > 0f) {
            if (reveal < 1f) {
                trace.rewind()
                pathMeasure.getSegment(0f, pathMeasure.length * reveal, trace, true)
            }
            drawStroke(canvas, if (reveal == 1f) infinity else trace, 1f)
        }
        if (cursor > 0f) drawStroke(canvas, this.cursor, cursor)
    }

    private fun drawStroke(canvas: Canvas, path: Path, opacity: Float) {
        paint.strokeWidth = 8.8f
        paint.alpha = (31 * opacity).toInt()
        canvas.drawPath(path, paint)
        paint.strokeWidth = 5.8f
        paint.alpha = (64 * opacity).toInt()
        canvas.drawPath(path, paint)
        paint.strokeWidth = 3.45f
        paint.alpha = (255 * opacity).toInt()
        canvas.drawPath(path, paint)
    }
}
