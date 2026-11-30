package com.typeloop.app

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin

internal class KeyboardPanel(
    context: Context,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onSwitch: () -> Unit
) : FrameLayout(context) {
    private var appearance = AppearanceSettings.load(context)
    private var imeVisible = false
    private var phase = KeyboardPhase.IDLE
    private var previousState = TypingState.IDLE
    private var completionVisible = false
    private val clearCompletion = Runnable {
        completionVisible = false
        updatePhaseLabel(phase)
    }
    private var message = ""
    private var lastChunkCount = -1
    private var lastChunkTotal = -1
    private val sidePadding = dp(8)
    private val panelWidth = dp(680)
    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(6), dp(12), dp(2))
    }
    private val card = object : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            // Size the decorative layer from the controls, even in an almost full-height IME window.
            content.measure(widthMeasureSpec, heightMeasureSpec)
            val contentHeight = MeasureSpec.makeMeasureSpec(content.measuredHeight, MeasureSpec.EXACTLY)
            super.onMeasure(widthMeasureSpec, contentHeight)
        }
    }
    private val effects = VisualEffectsView(context, EffectSurface.KEYBOARD)
    private val waveform = KeyboardWaveform(context)
    private val progress = KeyboardProgress(context)
    private val brand = TypeLoopLogoView(context)
    private val title = text("TypeLoop", 18f, "sans-serif-medium")
    private val status = text("", 13f).apply {
        minHeight = dp(34)
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val phaseLabel = text(phase.label, 11f, "sans-serif-medium").apply {
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(5), dp(8), dp(5))
        compoundDrawablePadding = dp(5)
    }
    private val progressLabel = text("", 11f, "monospace")
    private val noSend = text("Never sends messages", 11f)
    private val start = control("Start", LoopSymbol.PLAY, onStart)
    private val pause = control("Pause", LoopSymbol.PAUSE, onPauseResume).apply {
        isEnabled = false
        alpha = .52f
    }
    private val stop = control("Stop", LoopSymbol.STOP, onStop)
    private val switch = control("Switch keyboard", LoopSymbol.KEYBOARD, onSwitch).apply {
        textSize = 12f
    }

    init {
        setPadding(sidePadding, dp(6), sidePadding, dp(6))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                setPadding(sidePadding + bars.left, dp(6), sidePadding + bars.right, dp(6) + bars.bottom)
                insets
            }
        }
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        card.addView(effects, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        card.addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val heading = row().apply { minimumHeight = dp(40) }
        brand.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        heading.addView(brand, LinearLayout.LayoutParams(dp(33), dp(22)).apply { marginEnd = dp(7) })
        heading.addView(title, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        if (resources.configuration.screenWidthDp >= 310 && resources.configuration.fontScale <= 1.55f) {
            heading.addView(waveform, LinearLayout.LayoutParams(dp(46), dp(23)).apply {
                marginEnd = dp(8)
            })
        }
        heading.addView(phaseLabel, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        content.addView(heading)
        content.addView(status, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(3)
        })

        val progressRow = row()
        progressRow.addView(progress, LinearLayout.LayoutParams(0, dp(12), 1f))
        progressRow.addView(progressLabel, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(10)
        })
        content.addView(progressRow)

        val controls = row()
        controls.addView(start, controlLayout())
        controls.addView(pause, controlLayout(dp(6)))
        controls.addView(stop, controlLayout(dp(6)))
        content.addView(controls, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(9)
        })

        val footer = row()
        footer.addView(noSend, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        footer.addView(switch, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        content.addView(footer)
        applyAppearance(appearance)
        setImeVisible(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            panelWidth
        } else {
            (MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight).coerceAtLeast(0)
        }
        card.layoutParams.width = minOf(available, panelWidth)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun show() {
        val saved = AppearanceSettings.load(context)
        if (saved != appearance || start.motion != visualMotionEnabled(context)) applyAppearance(saved)
        setImeVisible(true)
    }

    fun setImeVisible(visible: Boolean) {
        imeVisible = visible
        if (!visible) endCompletion()
        effects.setEffectsVisible(visible)
        waveform.setActive(visible)
        progress.setActive(visible)
        for (button in listOf(start, pause, stop, switch)) button.motionActive = visible
    }

    fun setMessage(text: String) {
        if (text != message) {
            message = text
            status.text = text
        }
    }

    fun render(state: TypingState, completed: Int, total: Int, inserted: Int, length: Int, message: String) {
        setMessage(message)
        val next = when (state) {
            TypingState.TYPING -> KeyboardPhase.TYPING
            TypingState.ERASING -> KeyboardPhase.ERASING
            TypingState.PAUSED -> KeyboardPhase.PAUSED
            TypingState.IDLE -> when {
                message.startsWith("Finished.") -> KeyboardPhase.COMPLETED
                message.startsWith("Stopped.") || previousState != TypingState.IDLE || phase == KeyboardPhase.STOPPED ->
                    KeyboardPhase.STOPPED
                else -> KeyboardPhase.IDLE
            }
        }
        // A direct erase-to-type transition occurs after the verified empty field starts its next cycle.
        val cycleCompleted = previousState == TypingState.ERASING && state == TypingState.TYPING ||
            phase != KeyboardPhase.COMPLETED && next == KeyboardPhase.COMPLETED
        previousState = state
        if (next != phase) {
            phase = next
            endCompletion()
            updatePhase()
        }
        if (cycleCompleted && imeVisible) {
            effects.pulse(KeyboardPhase.COMPLETED.color)
            waveform.flashCompletion()
            if (phase == KeyboardPhase.TYPING && appearance.quality != VisualQuality.BATTERY_SAVER &&
                VisualEffect.ENERGY_RIPPLE in appearance.effects && visualMotionEnabled(context)) {
                completionVisible = true
                updatePhaseLabel(KeyboardPhase.COMPLETED)
                postDelayed(clearCompletion, 540L)
            }
        }

        val fraction = if (state != TypingState.IDLE && length > 0) {
            inserted.toFloat() / length
        } else {
            completed.toFloat() / total
        }
        progress.setFraction(fraction.coerceIn(0f, 1f))
        if (completed != lastChunkCount || total != lastChunkTotal) {
            lastChunkCount = completed
            lastChunkTotal = total
            progressLabel.text = "$completed / $total"
            progressLabel.contentDescription = "$completed of $total chunks typed"
        }
    }

    private fun applyAppearance(settings: AppearanceSettings) {
        appearance = settings
        effects.applyAppearance(settings)
        val movement = visualMotionEnabled(context)
        val backgroundAlpha = (255 * (1f - settings.transparency * .38f)).toInt()
        background = rounded(withAlpha(settings.theme.background, backgroundAlpha), 0f)
        brand.setColors(settings.accent, settings.gradientEnd)
        title.setTextColor(settings.theme.text)
        progressLabel.setTextColor(settings.theme.text)
        status.setTextColor(settings.theme.muted)
        noSend.setTextColor(settings.theme.muted)
        for (button in listOf(start, pause, stop, switch)) {
            button.setTextColor(settings.theme.text)
            button.motion = movement
            button.speed = settings.speed
        }
        waveform.applyAppearance(settings, movement)
        progress.applyAppearance(settings, movement)
        styleButton(switch, settings.accent, .09f, inset = dp(5))
        updatePhase()
    }

    override fun onDetachedFromWindow() {
        endCompletion()
        super.onDetachedFromWindow()
    }

    private fun endCompletion() {
        if (completionVisible) {
            removeCallbacks(clearCompletion)
            clearCompletion.run()
        }
    }

    private fun updatePhaseLabel(displayed: KeyboardPhase) {
        val color = displayed.color
        phaseLabel.text = displayed.label
        phaseLabel.setTextColor(color)
        phaseLabel.background = rounded(withAlpha(color, 24), dp(12).toFloat(),
            withAlpha(color, 58), resources.displayMetrics.density)
        val dotSize = dp(11)
        val glowColor = withAlpha(color, (60 * appearance.glow).toInt())
        val dot = LayerDrawable(arrayOf(
            oval(glowColor), InsetDrawable(oval(color), dp(3))
        )).apply { setBounds(0, 0, dotSize, dotSize) }
        phaseLabel.setCompoundDrawablesRelative(dot, null, null, null)
    }

    private fun updatePhase() {
        effects.setStateColor(phase.color)
        updatePhaseLabel(phase)
        waveform.setPhase(phase)
        progress.setPhase(phase)
        pause.isEnabled = phase == KeyboardPhase.TYPING || phase == KeyboardPhase.ERASING || phase == KeyboardPhase.PAUSED
        pause.alpha = if (pause.isEnabled) 1f else .52f
        val paused = phase == KeyboardPhase.PAUSED
        pause.setAction(if (paused) "Resume" else "Pause", if (paused) LoopSymbol.PLAY else LoopSymbol.PAUSE)
        val typing = phase == KeyboardPhase.TYPING
        styleButton(start, if (typing) phase.color else appearance.accent, if (typing) .31f else .24f)
        styleButton(pause, phase.color, if (paused) .23f else .14f)
        styleButton(stop, KeyboardPhase.STOPPED.color, if (phase == KeyboardPhase.STOPPED) .28f else .18f)
    }

    private fun styleButton(button: KeyboardControl, color: Int, tint: Float, inset: Int = 0) {
        val base = appearance.theme.surface
        val fill = mix(base, color, tint)
        val edge = withAlpha(color, 125)
        val corner = dp(12).toFloat()
        val glass = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
            withAlpha(mix(fill, Color.WHITE, .06f), 232),
            withAlpha(fill, 208)
        )).apply {
            cornerRadius = corner
            setStroke(dp(1), edge)
        }
        val touchRipple = RippleDrawable(
            ColorStateList.valueOf(withAlpha(color, 80)), glass, rounded(Color.WHITE, corner)
        )
        button.background = if (inset > 0) InsetDrawable(touchRipple, 0, inset, 0, inset) else touchRipple
        val horizontalPadding = dp(if (resources.configuration.fontScale > 1.45f) 4 else 8)
        button.setPadding(horizontalPadding, dp(8), horizontalPadding, dp(8))
        button.setIconColor(if (Color.luminance(color) < .20f) mix(color, appearance.theme.text, .5f) else color)
    }

    private fun control(label: String, glyph: LoopSymbol, action: () -> Unit) = KeyboardControl(context).apply {
        textSize = 13f
        minHeight = dp(48)
        minimumHeight = dp(48)
        minWidth = 0
        minimumWidth = 0
        gravity = Gravity.CENTER
        isAllCaps = false
        stateListAnimator = null
        includeFontPadding = false
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        compoundDrawablePadding = dp(5)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        setAction(label, glyph)
        setOnClickListener {
            if (appearance.haptics) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            action()
        }
    }

    private fun controlLayout(gap: Int = 0) = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
        marginStart = gap
    }

    private fun row() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun text(value: String, size: Float, font: String = "sans-serif") = TextView(context).apply {
        text = value
        textSize = size
        typeface = Typeface.create(font, Typeface.NORMAL)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }
}

private enum class KeyboardPhase(val label: String, val color: Int, val amplitude: Float, val direction: Float) {
    IDLE("Idle", 0xffb8becc.toInt(), .12f, 0f),
    TYPING("Typing", 0xffbc83ff.toInt(), 1f, 1f),
    ERASING("Erasing", 0xff64edf9.toInt(), .77f, -1f),
    PAUSED("Paused", 0xffffc46a.toInt(), .24f, 0f),
    STOPPED("Stopped", 0xffff808e.toInt(), .12f, 0f),
    COMPLETED("Completed", 0xff61edb2.toInt(), .46f, 0f)
}

private class KeyboardWaveform(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = KeyboardPhase.IDLE
    private var glow = 0f
    private var speed = 1f
    private var motion = false
    private var active = false
    private var completionTime = Long.MIN_VALUE
    private val span = 11

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyAppearance(settings: AppearanceSettings, movement: Boolean) {
        motion = movement && settings.quality != VisualQuality.BATTERY_SAVER
        glow = settings.glow
        speed = settings.speed
        invalidate()
    }

    fun setActive(value: Boolean) {
        active = value
        if (!value) completionTime = Long.MIN_VALUE
        invalidate()
    }

    fun setPhase(value: KeyboardPhase) {
        phase = value
        invalidate()
    }

    fun flashCompletion() {
        if (active && motion) {
            completionTime = SystemClock.uptimeMillis()
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val now = SystemClock.uptimeMillis()
        val animate = motion && active && ValueAnimator.areAnimatorsEnabled()
        val waveMoving = animate && phase.direction != 0f
        val age = if (!animate || completionTime == Long.MIN_VALUE) Float.POSITIVE_INFINITY
            else (now - completionTime) * speed / 620f
        val flash = (1f - age).coerceIn(0f, 1f)
        val tint = mix(phase.color, KeyboardPhase.COMPLETED.color, flash)
        val time = if (waveMoving) (now % 600000L) * .012f * speed * phase.direction else 0f
        val step = width.toFloat() / span
        val lineWidth = step * .38f
        val middle = height / 2f
        for (index in 0 until span) {
            val envelope = sin(index / (span - 1f) * Math.PI).toFloat().coerceAtLeast(.16f)
            val modulation = .40f + abs(sin(index * .95f + time)) * .60f
            val extent = (.10f + phase.amplitude * envelope * modulation * .8f + flash * .11f).coerceAtMost(1f)
            val lineHeight = middle * extent
            val line = (index + .5f) * step
            paint.color = withAlpha(tint, (glow * 46).toInt())
            canvas.drawRoundRect(line - lineWidth, middle - lineHeight - 1f, line + lineWidth, middle + lineHeight + 1f, lineWidth, lineWidth, paint)
            paint.color = withAlpha(tint, (151 + envelope * 102).toInt())
            canvas.drawRoundRect(line - lineWidth / 2f, middle - lineHeight, line + lineWidth / 2f, middle + lineHeight, lineWidth, lineWidth, paint)
        }
        if ((waveMoving || flash > 0f) && active && isShown && windowVisibility == VISIBLE) postInvalidateOnAnimation()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) invalidate()
    }
}

private class KeyboardProgress(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaderMatrix = Matrix()
    private val animation = ValueAnimator.ofFloat(0f, 0f).apply {
        interpolator = DecelerateInterpolator()
        addUpdateListener {
            current = it.animatedValue as Float
            invalidate()
        }
    }
    private var shader: LinearGradient? = null
    private var appearance: AppearanceSettings? = null
    private var phase = KeyboardPhase.IDLE
    private var current = 0f
    private var target = 0f
    private var active = false
    private var motion = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyAppearance(settings: AppearanceSettings, movement: Boolean) {
        appearance = settings
        motion = movement && settings.quality != VisualQuality.BATTERY_SAVER
        if (!motion) settle()
        rebuildShader()
    }

    fun setActive(value: Boolean) {
        active = value
        if (!value) settle()
    }

    fun setPhase(value: KeyboardPhase) {
        phase = value
        rebuildShader()
    }

    fun setFraction(value: Float) {
        if (value == target) return
        target = value
        if (!active || !motion || !isAttachedToWindow || windowVisibility != VISIBLE) {
            settle()
            return
        }
        animation.cancel()
        animation.setFloatValues(current, value)
        animation.duration = (145f / (appearance?.speed ?: 1f)).toLong()
        animation.start()
    }

    private fun settle() {
        animation.cancel()
        current = target
        invalidate()
    }

    private fun rebuildShader() {
        if (width <= 0) return
        val color = appearance?.gradientStart ?: phase.color
        shader = LinearGradient(0f, 0f, width * .74f, 0f, intArrayOf(
            phase.color, mix(phase.color, color, .45f), phase.color
        ), null, Shader.TileMode.REPEAT)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShader()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) settle()
    }

    override fun onDetachedFromWindow() {
        settle()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = resources.displayMetrics.density * 2.5f
        val middle = height / 2f
        paint.shader = null
        paint.color = withAlpha(appearance?.theme?.text ?: Color.WHITE, 38)
        canvas.drawRoundRect(0f, middle - radius, width.toFloat(), middle + radius, radius, radius, paint)
        if (current <= 0f) return
        shaderMatrix.setTranslate(current * width * .45f, 0f)
        shader?.setLocalMatrix(shaderMatrix)
        paint.color = phase.color
        paint.shader = shader
        canvas.drawRoundRect(0f, middle - radius, current * width, middle + radius, radius, radius, paint)
        paint.shader = null
    }
}

private class KeyboardControl(context: Context) : Button(context) {
    private var action = ""
    private var icon: LoopSymbol = LoopSymbol.PLAY
    private var iconColor = Color.WHITE
    private val showIcons = resources.configuration.screenWidthDp >= 324 && resources.configuration.fontScale <= 1.35f
    private val spring = OvershootInterpolator(1.8f)
    private val pressEase = DecelerateInterpolator()
    var motion = false
    var motionActive = false
        set(value) {
            field = value
            if (!value) {
                animate().cancel()
                scaleX = 1f
                scaleY = 1f
            }
        }
    var speed = 1f

    fun setAction(value: String, glyph: LoopSymbol) {
        if (action == value && icon == glyph) return
        val changed = action.isNotEmpty()
        action = value
        text = value
        icon = glyph
        updateIcon()
        if (changed && motion && motionActive && isShown) {
            animate().cancel()
            scaleX = .95f
            scaleY = .95f
            scaleTo(1f, 190, spring)
        }
    }

    fun setIconColor(color: Int) {
        if (iconColor == color) return
        iconColor = color
        updateIcon()
    }

    private fun updateIcon() {
        if (!showIcons) return
        val size = dp(15)
        setCompoundDrawablesRelativeWithIntrinsicBounds(LoopIcon(icon, iconColor, size), null, null, null)
    }

    override fun setPressed(pressed: Boolean) {
        val changed = isPressed != pressed
        super.setPressed(pressed)
        if (changed && motion && motionActive && isAttachedToWindow) {
            scaleTo(if (pressed) .955f else 1f, if (pressed) 95 else 180, if (pressed) pressEase else spring)
        }
    }

    private fun scaleTo(target: Float, durationMs: Int, interpolator: TimeInterpolator) {
        animate().scaleX(target).scaleY(target)
            .setDuration((durationMs / speed).toLong())
            .setInterpolator(interpolator).start()
    }
}

private fun View.dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

private fun rounded(color: Int, radius: Float, outline: Int = Color.TRANSPARENT, width: Float = 0f) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        if (width > 0f) setStroke(width.toInt().coerceAtLeast(1), outline)
    }

private fun oval(color: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00ffffff) or (alpha.coerceIn(0, 255) shl 24)

private fun mix(from: Int, to: Int, fraction: Float): Int = Color.rgb(
    (Color.red(from) + (Color.red(to) - Color.red(from)) * fraction).toInt(),
    (Color.green(from) + (Color.green(to) - Color.green(from)) * fraction).toInt(),
    (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * fraction).toInt()
)
