package com.typeloop.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.pow
import kotlin.math.roundToInt

internal class VisualUi(
    private val context: Context,
    initial: AppearanceSettings
) {
    private val bindings = mutableListOf<(AppearanceSettings) -> Unit>()
    var appearance = initial
        private set

    fun refresh(appearance: AppearanceSettings) {
        this.appearance = appearance
        bindings.forEach { it(appearance) }
    }

    fun bind(update: (AppearanceSettings) -> Unit) {
        bindings += update
        update(appearance)
    }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun row() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun card(): LinearLayout = column().apply {
        setPadding(dp(18), dp(17), dp(18), dp(17))
        elevation = dp(2).toFloat()
        bind { background = glass(it) }
    }

    fun glass(settings: AppearanceSettings, radius: Int = 21): GradientDrawable {
        val surface = settings.theme.surface
        val alpha = (242 - 104 * settings.transparency).roundToInt()
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(withAlpha(mix(surface, settings.accent, 0.085f), alpha), withAlpha(surface, alpha))
        ).apply {
            cornerRadius = dp(radius).toFloat()
            if (settings.border > 0f) {
                setStroke(dp(settings.border * 0.60f).coerceAtLeast(1), withAlpha(settings.accent, 54))
            }
        }
    }

    fun label(value: CharSequence, size: Int, role: TextRole = TextRole.BODY): TextView =
        TextView(context).apply {
            text = value
            textSize = size.toFloat()
            gravity = Gravity.START
            includeFontPadding = false
            setLineSpacing(dp(3).toFloat(), 1f)
            when (role) {
                TextRole.TITLE -> typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                TextRole.CAPTION -> {
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    letterSpacing = 0.13f
                }
                TextRole.MONO -> typeface = Typeface.MONOSPACE
                else -> Unit
            }
            bind {
                setTextColor(when (role) {
                    TextRole.MUTED -> it.theme.muted
                    TextRole.MONO, TextRole.CAPTION -> readableAccent(it)
                    else -> it.theme.text
                })
            }
        }

    fun section(title: String, detail: String? = null): LinearLayout = column().apply {
        addView(label(title, 21, TextRole.TITLE).apply { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
        if (detail != null) addView(label(detail, 13, TextRole.MUTED), full(top = 6))
    }

    fun button(
        title: String,
        symbol: LoopSymbol? = null,
        primary: Boolean = false,
        onClick: (Button) -> Unit
    ): Button = Button(context, null, android.R.attr.borderlessButtonStyle).apply {
        text = title
        textSize = 14f
        isAllCaps = false
        minHeight = dp(48)
        minimumHeight = dp(48)
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(12), dp(7), dp(12), dp(7))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        compoundDrawablePadding = dp(7)
        gravity = Gravity.CENTER
        bind {
            val accent = readableAccent(it)
            val fill = if (primary) accent else mix(it.theme.surface, accent, 0.085f)
            val fg = if (primary) bestInk(fill) else it.theme.text
            background = ripple(fill, withAlpha(accent, if (primary) 0 else 69), fg, 14)
            setTextColor(fg)
            if (symbol != null) setCompoundDrawablesRelativeWithIntrinsicBounds(
                icon(symbol, fg, 17), null, null, null
            )
        }
        pressMotion(this)
        setOnClickListener {
            haptic(this)
            onClick(this)
        }
    }

    fun setIcon(button: Button, symbol: LoopSymbol, foreground: Int, size: Int = 17) {
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(symbol, foreground, size), null, null, null)
    }

    fun toggle(title: CharSequence, checked: Boolean, changed: ((Boolean) -> Unit)?): Switch =
        Switch(context).apply {
            text = title
            textSize = 14f
            showText = false
            minHeight = dp(48)
            switchPadding = dp(10)
            isChecked = checked
            isEnabled = changed != null
            bind {
                setTextColor(it.theme.text)
                val accent = readableAccent(it)
                val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                thumbTintList = ColorStateList(states, intArrayOf(accent, it.theme.muted))
                trackTintList = ColorStateList(states, intArrayOf(withAlpha(accent, 125), withAlpha(it.theme.muted, 59)))
            }
            if (changed != null) setOnCheckedChangeListener { view, selected ->
                haptic(view)
                changed(selected)
            }
        }

    fun tintSlider(slider: SeekBar, settings: AppearanceSettings) {
        val color = readableAccent(settings)
        slider.thumbTintList = ColorStateList.valueOf(color)
        slider.progressTintList = ColorStateList.valueOf(color)
        slider.progressBackgroundTintList = ColorStateList.valueOf(withAlpha(color, 53))
    }

    fun divider() = View(context).apply {
        bind { setBackgroundColor(withAlpha(it.theme.text, 26)) }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun ripple(fill: Int, stroke: Int, ink: Int, radius: Int): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(withAlpha(ink, 45)), rounded(fill, radius, stroke), null)

    fun rounded(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (Color.alpha(stroke) != 0) setStroke(dp(1).coerceAtLeast(1), stroke)
    }

    fun icon(symbol: LoopSymbol, color: Int, size: Int = 20): Drawable =
        LoopIcon(symbol, color, dp(size))

    fun pressMotion(view: View) {
        fun scale(target: Float, duration: Long) = AnimatorSet().apply {
            playTogether(ObjectAnimator.ofFloat(view, View.SCALE_X, target),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, target))
            this.duration = duration
        }
        if (visualMotionEnabled(context)) {
            view.stateListAnimator = StateListAnimator().apply {
                addState(intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled), scale(0.96f, 90))
                addState(intArrayOf(), scale(1f, 200).apply {
                    interpolator = android.view.animation.OvershootInterpolator(1.1f)
                })
            }
        }
    }

    fun haptic(view: View) {
        if (appearance.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun dp(value: Int): Int = dp(value.toFloat())
    fun dp(value: Float): Int = (value * context.resources.displayMetrics.density).roundToInt()

    fun full(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    fun weight(top: Int = 0, start: Int = 0) =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { topMargin = dp(top); marginStart = dp(start) }

    companion object {
        fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00ffffff) or (alpha shl 24)

        fun mix(from: Int, to: Int, amount: Float): Int {
            fun channel(a: Int, b: Int): Int = (a + (b - a) * amount).roundToInt()
            return Color.rgb(channel(Color.red(from), Color.red(to)), channel(Color.green(from), Color.green(to)),
                channel(Color.blue(from), Color.blue(to)))
        }

        fun bestInk(color: Int): Int =
            if (luminance(color) > 0.179f) Color.BLACK else Color.WHITE

        fun readableAccent(settings: AppearanceSettings): Int {
            val background = luminance(settings.theme.surface)
            val accent = luminance(settings.accent)
            return if ((accent + 0.05f) / (background + 0.05f) >= 4.5f) settings.accent
            else mix(settings.accent, Color.WHITE, 0.64f)
        }

        private fun luminance(color: Int): Float {
            fun linear(value: Int): Float {
                val channel = value / 255f
                return if (channel <= 0.04045f) channel / 12.92f
                else ((channel + 0.055f) / 1.055f).pow(2.4f)
            }
            return 0.2126f * linear(Color.red(color)) + 0.7152f * linear(Color.green(color)) +
                0.0722f * linear(Color.blue(color))
        }
    }
}

internal enum class TextRole { BODY, TITLE, MUTED, CAPTION, MONO }

internal enum class LoopSymbol { CONSOLE, PALETTE, SPARK, PLAY, PAUSE, STOP, RESET, CHECK, ARROW, KEYBOARD, SHIELD, EYE }

internal class LoopIcon(
    private val symbol: LoopSymbol,
    private val color: Int,
    private val size: Int
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = this@LoopIcon.color
        style = Paint.Style.STROKE
        strokeWidth = 1.65f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    var checkProgress = 1f
        set(value) {
            field = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        when (symbol) {
            LoopSymbol.CONSOLE -> {
                canvas.drawRoundRect(2.8f, 4.5f, 21.2f, 19.5f, 3f, 3f, paint)
                line(canvas, 7f, 9f, 10f, 12f, 7f, 15f)
                canvas.drawLine(12.5f, 15f, 17f, 15f, paint)
            }
            LoopSymbol.PALETTE -> {
                canvas.drawLine(5f, 3f, 5f, 21f, paint)
                canvas.drawLine(12f, 3f, 12f, 21f, paint)
                canvas.drawLine(19f, 3f, 19f, 21f, paint)
                dot(canvas, 5f, 9f, 2.3f)
                dot(canvas, 12f, 15f, 2.3f)
                dot(canvas, 19f, 8f, 2.3f)
            }
            LoopSymbol.SPARK -> {
                line(canvas, 11f, 3f, 13.3f, 9.2f, 19.5f, 11.5f, 13.3f, 13.8f,
                    11f, 20f, 8.7f, 13.8f, 2.5f, 11.5f, 8.7f, 9.2f, 11f, 3f)
                canvas.drawLine(20f, 3f, 20f, 7f, paint)
                canvas.drawLine(18f, 5f, 22f, 5f, paint)
            }
            LoopSymbol.PLAY -> line(canvas, 8f, 4.5f, 19f, 12f, 8f, 19.5f, 8f, 4.5f)
            LoopSymbol.PAUSE -> {
                canvas.drawLine(8f, 5f, 8f, 19f, paint)
                canvas.drawLine(16f, 5f, 16f, 19f, paint)
            }
            LoopSymbol.STOP -> canvas.drawRoundRect(6f, 6f, 18f, 18f, 1.8f, 1.8f, paint)
            LoopSymbol.RESET -> {
                canvas.drawArc(4f, 4f, 20f, 20f, -138f, 307f, false, paint)
                line(canvas, 4f, 4f, 4f, 9f, 9f, 9f)
            }
            LoopSymbol.CHECK -> {
                val firstStroke = (checkProgress * 3f).coerceAtMost(1f)
                val secondStroke = ((checkProgress - 1f / 3f) * 1.5f).coerceIn(0f, 1f)
                if (secondStroke > 0f) {
                    line(canvas, 5f, 12f, 10f, 17f, 10f + 9f * secondStroke, 17f - 10f * secondStroke)
                } else if (firstStroke > 0f) {
                    canvas.drawLine(5f, 12f, 5f + 5f * firstStroke, 12f + 5f * firstStroke, paint)
                }
            }
            LoopSymbol.ARROW -> {
                canvas.drawLine(4f, 12f, 19f, 12f, paint)
                line(canvas, 13f, 6f, 19f, 12f, 13f, 18f)
            }
            LoopSymbol.KEYBOARD -> {
                canvas.drawRoundRect(2.5f, 5.5f, 21.5f, 18.5f, 3f, 3f, paint)
                for (x in 6..18 step 4) dot(canvas, x.toFloat(), 10f, 1f)
                canvas.drawLine(8f, 14.5f, 16f, 14.5f, paint)
            }
            LoopSymbol.SHIELD -> {
                path.reset()
                path.moveTo(12f, 2.8f)
                path.lineTo(20f, 6f)
                path.lineTo(20f, 12f)
                path.quadTo(20f, 18f, 12f, 21.5f)
                path.quadTo(4f, 18f, 4f, 12f)
                path.lineTo(4f, 6f)
                path.close()
                canvas.drawPath(path, paint)
                line(canvas, 8f, 12f, 11f, 15f, 16f, 9f)
            }
            LoopSymbol.EYE -> {
                path.reset()
                path.moveTo(2.5f, 12f)
                path.quadTo(12f, .3f, 21.5f, 12f)
                path.quadTo(12f, 23.7f, 2.5f, 12f)
                canvas.drawPath(path, paint)
                canvas.drawCircle(12f, 12f, 3f, paint)
            }
        }
        canvas.restoreToCount(saved)
    }

    private fun line(canvas: Canvas, vararg points: Float) {
        path.reset()
        path.moveTo(points[0], points[1])
        for (index in 2 until points.size step 2) path.lineTo(points[index], points[index + 1])
        canvas.drawPath(path, paint)
    }

    private fun dot(canvas: Canvas, x: Float, y: Float, radius: Float) {
        paint.style = Paint.Style.FILL
        canvas.drawCircle(x, y, radius, paint)
        paint.style = Paint.Style.STROKE
    }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Drawable")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
