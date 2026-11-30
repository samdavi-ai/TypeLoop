package com.typeloop.app

import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityManager
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** Local artwork with its own timeline and generated characters. */
internal class LocalPreview(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = RectF()
    private val density = resources.displayMetrics.density
    private val characters = CharArray(36)
    private val random = Random(SystemClock.elapsedRealtimeNanos())
    private var appearance = AppearanceSettings()
    private var textAccent = VisualUi.readableAccent(appearance)
    private var elapsed = 0f
    private var lastFrame = 0L
    private var inViewport = false
    private var motion = false
    private var playing = true
    private var framePending = false
    private var stage = Stage.TYPING
    private var ringShader: LinearGradient? = null
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)
    private val touchListener = AccessibilityManager.TouchExplorationStateChangeListener { syncAnimation() }
    private val animationObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = syncAnimation()
    }
    var onStageChange: ((Stage) -> Unit)? = null
    var onCycleComplete: (() -> Unit)? = null

    enum class Stage(val title: String) {
        TYPING("Typing"), HOLD("Complete"), ERASING("Erasing"), PAUSED("Paused"), STILL("Preview")
    }

    private val frame = Runnable {
        framePending = false
        val now = SystemClock.uptimeMillis()
        elapsed += (now - lastFrame).coerceIn(0L, 100L) * appearance.speed
        lastFrame = now
        if (elapsed >= CYCLE_DURATION) {
            elapsed %= CYCLE_DURATION
            fillCharacters()
        }
        updateStage()
        invalidate()
        queueFrame()
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "Local demonstration of random letters and digits appearing, then erasing"
        fillCharacters()
    }

    fun applyAppearance(settings: AppearanceSettings) {
        appearance = settings
        textAccent = VisualUi.readableAccent(settings)
        rebuildGradient()
        syncAnimation()
        invalidate()
    }

    fun setPreviewVisible(visible: Boolean) {
        if (inViewport == visible) return
        inViewport = visible
        syncAnimation()
    }

    fun setPlaying(playing: Boolean) {
        this.playing = playing
        syncAnimation()
        invalidate()
    }

    fun restart() {
        elapsed = 0f
        fillCharacters()
        lastFrame = SystemClock.uptimeMillis()
        updateStage()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        accessibility?.addTouchExplorationStateChangeListener(touchListener)
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, animationObserver
        )
        syncAnimation()
    }

    override fun onDetachedFromWindow() {
        accessibility?.removeTouchExplorationStateChangeListener(touchListener)
        context.contentResolver.unregisterContentObserver(animationObserver)
        cancelFrame()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        syncAnimation()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        syncAnimation()
    }

    private fun syncAnimation() {
        motion = visualMotionEnabled(context)
        if (isAttachedToWindow && isShown && hasWindowFocus() && inViewport && motion && playing) {
            if (!framePending) {
                lastFrame = SystemClock.uptimeMillis()
                queueFrame()
            }
        } else {
            cancelFrame()
        }
        updateStage()
        invalidate()
    }

    private fun cancelFrame() {
        removeCallbacks(frame)
        framePending = false
    }

    private fun queueFrame() {
        framePending = true
        postDelayed(frame, if (appearance.quality == VisualQuality.BATTERY_SAVER) 75L else 33L)
    }

    private fun updateStage() {
        val next = when {
            !motion -> Stage.STILL
            !playing -> Stage.PAUSED
            elapsed < TYPE_END -> Stage.TYPING
            elapsed < HOLD_END -> Stage.HOLD
            else -> Stage.ERASING
        }
        if (next == stage) return
        stage = next
        onStageChange?.invoke(stage)
        if (stage == Stage.HOLD) onCycleComplete?.invoke()
    }

    private fun fillCharacters() {
        for (index in characters.indices) {
            characters[index] = ALPHABET[random.nextInt(ALPHABET.length)]
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val side = (w * 0.22f).coerceIn(dp(36f), dp(62f)).coerceAtMost(h - dp(12f))
        val right = w - dp(15f)
        val top = (h - side) / 2f
        ring.set(right - side, top, right, top + side)
        rebuildGradient()
    }

    private fun rebuildGradient() {
        if (ring.width() <= 0) return
        ringShader = LinearGradient(ring.left, ring.bottom, ring.right, ring.top,
            appearance.gradientStart, appearance.gradientEnd, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        if (ring.width() <= 0f) return
        val progress = if (motion) (elapsed / CYCLE_DURATION).coerceIn(0f, 1f) else 0.67f
        drawRing(canvas, progress)
        drawText(canvas, textAccent)
    }

    private fun drawRing(canvas: Canvas, progress: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = dp(2.5f)
        paint.color = VisualUi.withAlpha(appearance.theme.text, 49)
        canvas.drawOval(ring, paint)
        paint.shader = ringShader
        paint.color = android.graphics.Color.WHITE
        canvas.drawArc(ring, -90f, progress * 360f, false, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = dp(9f)
        paint.color = appearance.theme.muted
        canvas.drawText(PERCENTAGES[(progress * 100).roundToInt()], ring.centerX(),
            ring.centerY() - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    private fun drawText(canvas: Canvas, accent: Int) {
        val x = dp(16f)
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = dp(if (width < dp(300f)) 12f else 15f)
        val characterWidth = paint.measureText("x")
        val columns = ((ring.left - x - dp(15f)) / characterWidth).toInt().coerceIn(1, 18)
        val total = min(characters.size, columns * 2)
        val count = when {
            !motion -> total.toFloat()
            elapsed < TYPE_END -> elapsed / TYPE_END * total
            elapsed < HOLD_END -> total.toFloat()
            else -> ((CYCLE_DURATION - elapsed) / (CYCLE_DURATION - HOLD_END) * total).coerceAtLeast(0f)
        }
        val rowHeight = dp(23f)
        val baseline = height / 2f - rowHeight / 2f - (paint.ascent() + paint.descent()) / 2f

        for (row in 0..1) {
            val first = row * columns
            val visible = (count - first).coerceIn(0f, columns.toFloat())
            val complete = visible.toInt()
            val y = baseline + row * rowHeight
            paint.color = VisualUi.withAlpha(accent, 27)
            canvas.drawText(characters, first, columns, x, y, paint)
            if (complete > 0) {
                paint.color = accent
                if (appearance.quality != VisualQuality.BATTERY_SAVER && appearance.glow > 0f) {
                    paint.setShadowLayer(dp(2.5f) * appearance.glow, 0f, 0f, VisualUi.withAlpha(accent, 110))
                }
                canvas.drawText(characters, first, complete, x, y, paint)
                paint.clearShadowLayer()
            }
            if (complete < columns && visible > complete) {
                paint.color = VisualUi.withAlpha(accent, ((visible - complete) * 255f).roundToInt())
                canvas.drawText(characters, first + complete, 1, x + complete * characterWidth, y, paint)
            }
        }

        if (!motion || !playing || elapsed.toInt() % 960 < 620) {
            val index = count.toInt().coerceIn(0, total)
            val row = (index / columns).coerceAtMost(1)
            val left = x + (index - row * columns) * characterWidth
            val y = baseline + row * rowHeight
            paint.color = accent
            canvas.drawRoundRect(left, y - dp(12f), left + dp(2f), y + dp(2f), dp(1f), dp(1f), paint)
        }
    }

    private fun dp(value: Float) = value * density

    private companion object {
        const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
        const val TYPE_END = 2500f
        const val HOLD_END = 4050f
        const val CYCLE_DURATION = 5650f
        val PERCENTAGES = Array(101) { "$it%" }
    }
}
