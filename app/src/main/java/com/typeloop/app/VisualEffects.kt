package com.typeloop.app

import android.animation.ValueAnimator
import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityManager
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal enum class EffectSurface { BACKDROP, PREVIEW, KEYBOARD, STUDIO }

internal fun visualMotionEnabled(context: Context): Boolean = ValueAnimator.areAnimatorsEnabled() &&
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f &&
    context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true

/** Decorative canvas. It has no controls, editor connection, or input-session timing. */
internal class VisualEffectsView(
    context: Context,
    private val surface: EffectSurface = EffectSurface.BACKDROP
) : View(context) {
    private val density = resources.displayMetrics.density
    private val isBackdrop = surface == EffectSurface.BACKDROP
    private val isKeyboard = surface == EffectSurface.KEYBOARD
    private val radius = dp(if (isKeyboard) 20f else 22f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaderMatrix = Matrix()
    private val bounds = RectF()
    private val shape = Path()
    private val wavePath = Path()
    private val electricPath = Path()
    private val borderMeasure = PathMeasure()
    private val visibleRect = Rect()
    private val stars = FloatArray(160)
    private val rain = FloatArray(60)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)

    private var appearance: AppearanceSettings? = null
    private var stateColor: Int? = null
    private var rippleColor: Int? = null
    private var rippleStart = 0L
    private var paletteReady = false
    private var ambientMotion = false
    private var active = true
    private var inViewport = false
    private var visibleInWindow = false
    private var motionEnabled = true
    private var highRefreshBackdrop = false
    private var frameTime = 0L
    private var animationTime = 1.4f

    private lateinit var baseGradient: LinearGradient
    private lateinit var gradientLight: LinearGradient
    private lateinit var chroma: SweepGradient
    private lateinit var borderGradient: LinearGradient
    private lateinit var primaryOrb: RadialGradient
    private lateinit var secondaryOrb: RadialGradient
    private lateinit var pulseOrb: RadialGradient
    private lateinit var hologram: LinearGradient
    private lateinit var aurora: LinearGradient

    private val scrollListener = ViewTreeObserver.OnScrollChangedListener { refreshViewport() }
    private val explorationListener = AccessibilityManager.TouchExplorationStateChangeListener { refreshMotion() }
    private val motionObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refreshMotion()
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val random = Random(731)
        for (i in stars.indices) stars[i] = random.nextFloat()
        for (i in rain.indices) rain[i] = random.nextFloat()
    }

    fun applyAppearance(appearance: AppearanceSettings) {
        val previous = this.appearance
        if (previous == appearance) return
        this.appearance = appearance
        if (previous == null || previous.theme != appearance.theme || previous.accent != appearance.accent ||
            previous.gradientStart != appearance.gradientStart || previous.gradientEnd != appearance.gradientEnd ||
            previous.transparency != appearance.transparency
        ) {
            paletteReady = false
        }
        ambientMotion = hasAmbientMotion(appearance)
        invalidate()
    }

    fun setStateColor(color: Int?) {
        if (stateColor == color) return
        stateColor = color
        invalidatePalette()
    }

    fun setEffectsVisible(visible: Boolean) {
        if (active == visible) return
        active = visible
        frameTime = 0L
        if (visible) {
            refreshViewport()
            invalidate()
        } else {
            rippleStart = 0L
        }
    }

    fun pulse(color: Int? = null) {
        val settings = appearance ?: return
        if (!isAnimating(settings) || VisualEffect.ENERGY_RIPPLE !in settings.effects) return
        rippleColor = color
        rippleStart = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, motionObserver
        )
        accessibility?.addTouchExplorationStateChangeListener(explorationListener)
        if (!isBackdrop) viewTreeObserver.addOnScrollChangedListener(scrollListener)
        refreshMotion()
        refreshViewport()
    }

    override fun onDetachedFromWindow() {
        context.contentResolver.unregisterContentObserver(motionObserver)
        accessibility?.removeTouchExplorationStateChangeListener(explorationListener)
        if (!isBackdrop) viewTreeObserver.removeOnScrollChangedListener(scrollListener)
        inViewport = false
        frameTime = 0L
        rippleStart = 0L
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visibleInWindow = isVisible
        refreshViewport()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (isKeyboard) return
        highRefreshBackdrop = isBackdrop && (display?.refreshRate ?: 60f) >= 110f
        refreshMotion()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inset = if (isBackdrop) 0f else dp(3f)
        bounds.set(inset, inset, w - inset, h - inset)
        shape.reset()
        shape.addRoundRect(bounds, radius, radius, Path.Direction.CW)
        borderMeasure.setPath(shape, true)
        paletteReady = false
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) refreshViewport()
    }

    private fun refreshViewport() {
        val visible = visibleInWindow && (isBackdrop || getLocalVisibleRect(visibleRect))
        if (visible == inViewport) return
        inViewport = visible
        frameTime = 0L
        if (visible) invalidate() else rippleStart = 0L
    }

    private fun invalidatePalette() {
        paletteReady = false
        invalidate()
    }

    private fun refreshMotion() {
        motionEnabled = visualMotionEnabled(context)
        frameTime = 0L
        invalidate()
    }

    private fun isAnimating(settings: AppearanceSettings): Boolean =
        active && inViewport && isAttachedToWindow && motionEnabled && ValueAnimator.areAnimatorsEnabled() &&
            (isKeyboard || hasWindowFocus()) &&
            settings.quality != VisualQuality.BATTERY_SAVER &&
            (ambientMotion || VisualEffect.ENERGY_RIPPLE in settings.effects)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val settings = appearance ?: return
        if (!active || bounds.isEmpty) return
        if (!paletteReady) preparePalette(settings)

        val now = SystemClock.uptimeMillis()
        val animated = isAnimating(settings)
        if (animated && frameTime != 0L) {
            animationTime += (now - frameTime).coerceAtMost(48L) * settings.speed / 1_000f
        }
        frameTime = if (animated) now else 0L
        val time = animationTime
        val checkpoint = canvas.save()
        if (!isBackdrop) canvas.clipPath(shape)
        drawBase(canvas, settings, time)

        val effects = settings.effects
        val accent = stateColor ?: settings.accent
        if (VisualEffect.LIQUID_PLASMA in effects) drawPlasma(canvas, time, settings.glow)
        if (VisualEffect.AURORA_WAVES in effects) drawAurora(canvas, time, settings.glow)
        if (VisualEffect.NEON_PULSE in effects && settings.glow > 0f) drawPulseGlow(canvas, time, settings.glow)
        if (VisualEffect.RGB_CHROMA in effects && isBackdrop) drawChromaLight(canvas, time, settings.glow)
        if (VisualEffect.STARFIELD in effects) drawParticles(canvas, time, settings, scattered = true)
        if (VisualEffect.MATRIX_RAIN in effects) drawRain(canvas, time, settings)
        if (VisualEffect.FLOATING_PARTICLES in effects) drawParticles(canvas, time, settings, scattered = false)
        if (VisualEffect.HOLOGRAPHIC_GLOW in effects && settings.glow > 0f) drawHologram(canvas, time, settings.glow)
        if (VisualEffect.DIGITAL_GLITCH in effects) drawGlitch(canvas, if (animated) time else 0.31f, accent)
        if (VisualEffect.ENERGY_RIPPLE in effects) drawRipple(canvas, now, time, settings, accent, animated)

        canvas.restoreToCount(checkpoint)
        if (!isBackdrop && settings.border > 0f) drawBorder(canvas, settings, time, accent)

        if (animated && (ambientMotion || rippleStart != 0L)) {
            if (highRefreshBackdrop) postInvalidateDelayed(12L) else postInvalidateOnAnimation()
        }
    }

    private fun hasAmbientMotion(settings: AppearanceSettings): Boolean = settings.effects.any { effect ->
        when (effect) {
            VisualEffect.RGB_CHROMA -> isBackdrop || settings.border > 0f
            VisualEffect.ELECTRIC_BORDER -> !isBackdrop && settings.border > 0f
            VisualEffect.FLOATING_PARTICLES, VisualEffect.STARFIELD, VisualEffect.MATRIX_RAIN -> settings.density > 0f
            VisualEffect.NEON_PULSE, VisualEffect.HOLOGRAPHIC_GLOW -> settings.glow > 0f
            VisualEffect.ENERGY_RIPPLE -> surface == EffectSurface.STUDIO
            else -> true
        }
    }

    private fun preparePalette(settings: AppearanceSettings) {
        val w = width.toFloat()
        val h = height.toFloat()
        val accent = stateColor ?: settings.accent
        val first = settings.gradientStart
        val second = settings.gradientEnd
        val base = if (isBackdrop) settings.theme.background else settings.theme.surface
        val opacity = if (isBackdrop) 255 else (250 - 106 * settings.transparency).toInt()
        val tint = if (isBackdrop) 0.085f else 0.12f
        baseGradient = LinearGradient(
            0f, 0f, w * 0.82f, h,
            intArrayOf(alpha(blend(base, first, tint), opacity), alpha(base, opacity),
                alpha(blend(base, second, tint * 0.8f), opacity)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        gradientLight = LinearGradient(
            -w * 0.7f, 0f, w * 0.7f, h * 0.48f,
            intArrayOf(alpha(first, 32), Color.TRANSPARENT, alpha(second, 32)),
            null, Shader.TileMode.MIRROR
        )
        val colors = intArrayOf(first, 0xfffa6b94.toInt(), 0xffffa36a.toInt(), 0xff64f0ac.toInt(),
            second, 0xff637cff.toInt(), 0xffd46bff.toInt(), first)
        if (settings.theme != LoopTheme.RGB_GAMING) {
            for (i in colors.indices) colors[i] = blend(colors[i], if (i in 3..5) second else first, 0.62f)
        }
        if (stateColor != null) {
            for (i in colors.indices) colors[i] = blend(colors[i], accent, 0.64f)
        }
        chroma = SweepGradient(w * 0.5f, h * 0.5f, colors, null)
        borderGradient = LinearGradient(
            0f, h * 0.7f, w, h * 0.25f,
            intArrayOf(blend(first, accent, 0.7f), accent, blend(second, accent, 0.62f)),
            null, Shader.TileMode.CLAMP
        )
        aurora = LinearGradient(0f, 0f, w, h * 0.48f,
            intArrayOf(alpha(first, 0), alpha(first, 74), alpha(second, 74), alpha(second, 0)),
            floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP)
        primaryOrb = orb(first)
        secondaryOrb = orb(second)
        pulseOrb = orb(accent)
        hologram = LinearGradient(-w * 0.32f, 0f, w * 0.32f, 0f,
            intArrayOf(Color.TRANSPARENT, alpha(second, 22), alpha(Color.WHITE, 24),
                alpha(first, 15), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        paletteReady = true
    }

    private fun drawBase(canvas: Canvas, settings: AppearanceSettings, time: Float) {
        val gradientEnabled = VisualEffect.ANIMATED_GRADIENT in settings.effects
        if (isBackdrop) {
            if (gradientEnabled) {
                shaderMatrix.setTranslate(width * 0.26f * sin(time * 0.4f), height * 0.12f * sin(time * 0.37f))
                baseGradient.setLocalMatrix(shaderMatrix)
            } else {
                baseGradient.setLocalMatrix(null)
            }
        }
        fillShader(baseGradient, 255)
        canvas.drawRect(bounds, paint)
        if (!isBackdrop && gradientEnabled) {
            shaderMatrix.setTranslate(width * (0.40f + 0.38f * sin(time * 0.27f)), 0f)
            gradientLight.setLocalMatrix(shaderMatrix)
            fillShader(gradientLight, if (isKeyboard) 170 else 255)
            canvas.drawRect(bounds, paint)
        }
    }

    private fun drawPlasma(canvas: Canvas, time: Float, glow: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val strength = ((0.24f + glow * 0.44f) * if (isKeyboard) 205 else 255).toInt()
        drawOrb(canvas, primaryOrb, w * (0.24f + 0.16f * sin(time * 0.66f)), h * 0.33f,
            w * 0.53f, h * 0.86f, strength)
        drawOrb(canvas, secondaryOrb, w * (0.79f + 0.16f * sin(time * 0.57f)),
            h * (0.71f + 0.13f * sin(time * 0.79f)), w * 0.54f, h * 0.79f, strength)
    }

    private fun drawPulseGlow(canvas: Canvas, time: Float, glow: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val breath = 0.49f + 0.19f * sin(time * 1.55f)
        val strength = (glow * breath * 255).toInt()
        drawOrb(canvas, pulseOrb, w * 0.1f, h * 0.04f, w * 0.82f, h * 0.86f, strength)
    }

    private fun drawChromaLight(canvas: Canvas, time: Float, glow: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val strength = (40 + 74 * glow).toInt()
        drawOrb(canvas, secondaryOrb, w * (0.47f + 0.5f * sin(time * 0.38f)),
            h * 0.08f, w * 0.7f, h * 0.42f, strength)
    }

    private fun drawAurora(canvas: Canvas, time: Float, glow: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val anchor = if (isBackdrop) h * 0.42f else h * 0.55f
        for (layer in 0..1) {
            val advance = time * (0.54f + layer * 0.15f) + layer * 1.5f
            val amplitude = h * (0.16f + layer * 0.05f)
            val offset = anchor + layer * h * 0.12f
            val crest = offset - amplitude * sin(advance)
            val trough = offset + amplitude * sin(advance + 1.2f)
            wavePath.rewind()
            wavePath.moveTo(-w * 0.05f, offset + h * 0.1f)
            wavePath.cubicTo(w * 0.28f, crest - amplitude, w * 0.66f, trough + amplitude, w * 1.05f, offset)
            wavePath.cubicTo(w * 0.73f, trough, w * 0.32f, crest, -w * 0.05f, offset + h * 0.1f)
            wavePath.close()
            fillShader(aurora, ((if (isBackdrop) 135f else 100f) * (0.22f + glow * 0.78f)).toInt())
            canvas.drawPath(wavePath, paint)
        }
    }

    private fun drawParticles(canvas: Canvas, time: Float, settings: AppearanceSettings, scattered: Boolean) {
        val max = when {
            isKeyboard -> 10
            settings.quality == VisualQuality.ULTRA -> 40
            else -> 24
        }
        val count = (max * settings.density).toInt()
        val w = width.toFloat()
        val h = height.toFloat()
        for (i in 0 until count) {
            val seed = i * 4
            val speed = 0.05f + stars[seed + 2] * 0.14f
            val shimmer = 0.65f + 0.31f * sin(time * (2f + speed) + i)
            val x: Float
            val y: Float
            val radius: Float
            if (scattered) {
                x = stars[seed + 3] * w
                y = stars[seed] * h
                radius = dp(0.52f + stars[seed + 1] * 0.95f)
            } else {
                x = (stars[seed] + sin(time * 0.55f + i) * 0.036f) * w
                y = (1f - (stars[seed + 1] + time * speed * 0.20f) % 1f) * h
                radius = dp(0.65f + stars[seed + 3] * 1.25f)
            }
            val tint = if (scattered) Color.WHITE else if (i % 3 == 0) settings.gradientEnd else settings.accent
            val strength = (shimmer * (if (isKeyboard) 86 else 152)).toInt()
            if (scattered && i % 8 == 0) {
                fillColor(alpha(tint, strength / 3))
                canvas.drawCircle(x, y, radius * 2.8f, paint)
            }
            fillColor(alpha(tint, strength))
            canvas.drawCircle(x, y, radius, paint)
        }
    }

    private fun drawRain(canvas: Canvas, time: Float, settings: AppearanceSettings) {
        val w = width.toFloat()
        val h = height.toFloat()
        val columnCount = if (isKeyboard) 6 else if (settings.quality == VisualQuality.ULTRA) 20 else 12
        val columns = (columnCount * settings.density).toInt().coerceAtMost((w / dp(15f)).toInt())
        if (columns == 0) return
        val length = if (isBackdrop) 8 else 5
        val spacing = dp(14f)
        val tint = settings.gradientEnd
        val lifetime = h + spacing * length
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = dp(if (isBackdrop) 11f else 10f)
        for (column in 0 until columns) {
            val seed = column * 3
            val origin = (lifetime * rain[seed] + time * dp(20f + rain[seed + 1] * 29f)) % lifetime
            val x = (column + rain[seed + 2] * 0.54f + 0.24f) * w / columns
            for (i in 0 until length) {
                val y = origin - i * spacing
                if (y < 0f || y > h + spacing) continue
                val glyph = ((column * 13 + i * 7 + (time * 3.7f).toInt()) % MATRIX_GLYPHS.size)
                val opacity = if (isBackdrop) 77 else 90
                fillColor(alpha(tint, opacity * (length - i) / length))
                canvas.drawText(MATRIX_GLYPHS, glyph, 1, x, y, paint)
            }
        }
    }

    private fun drawHologram(canvas: Canvas, time: Float, glow: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val checkpoint = canvas.save()
        canvas.translate(w * (0.5f + 0.62f * sin(time * 0.42f)), h * 0.5f)
        canvas.rotate(-25f)
        fillShader(hologram, (glow * if (isBackdrop) 160 else 234).toInt())
        canvas.drawRect(-w * 0.32f, -h - w, w * 0.32f, h + w, paint)
        canvas.restoreToCount(checkpoint)
    }

    private fun drawGlitch(canvas: Canvas, time: Float, accent: Int) {
        val cycle = time % 4.8f
        if (cycle > 0.62f) return
        val intensity = ((1f - abs(cycle - 0.31f) / 0.31f) * 100).toInt()
        val w = width.toFloat()
        val h = height.toFloat()
        val alternating = (time / 4.8f).toInt() % 2 == 0
        val left = w * if (alternating) 0.13f else 0.55f
        val top = h * if (alternating) 0.28f else 0.69f
        for (i in 0..3) {
            val x = left + w * (0.03f * i + 0.04f * sin(time * 19f + i))
            val y = top + dp(3.3f * i)
            fillColor(alpha(accent, intensity / (i + 1)))
            canvas.drawRect(x, y, x + w * (0.21f - i * 0.038f), y + dp(1.2f), paint)
        }
    }

    private fun drawRipple(canvas: Canvas, now: Long, time: Float, settings: AppearanceSettings,
                           accent: Int, animated: Boolean) {
        val age = when {
            rippleStart != 0L && animated -> (now - rippleStart) * settings.speed / 800f
            surface == EffectSurface.STUDIO -> if (animated) (time % 2.6f) / 1.55f else 0.33f
            else -> 2f
        }
        if (age > 1f) {
            rippleStart = 0L
            return
        }
        val color = if (rippleStart != 0L && animated) rippleColor ?: accent else accent
        val maxRadius = width * 0.57f
        val x = width * 0.5f
        val y = height * 0.54f
        for (ring in 0..1) {
            val progress = age - ring * 0.13f
            if (progress < 0f) continue
            val radius = maxRadius * (0.05f + progress * 0.95f)
            strokeColor(alpha(color, ((1f - progress) * (57 + settings.glow * 90)).toInt()), dp(1.5f))
            canvas.drawOval(x - radius, y - radius * 0.53f, x + radius, y + radius * 0.53f, paint)
        }
    }

    private fun drawBorder(canvas: Canvas, settings: AppearanceSettings, time: Float, accent: Int) {
        val lineWidth = dp(settings.border)
        val rgb = VisualEffect.RGB_CHROMA in settings.effects
        val neon = VisualEffect.NEON_PULSE in settings.effects
        val sharedGlow = 0.72f + if (neon) 0.28f * sin(time * 1.55f) else 0f
        val glow = settings.glow * sharedGlow
        if (glow > 0.06f) {
            strokeColor(alpha(accent, (26 * glow).toInt()), lineWidth + dp(5f))
            canvas.drawPath(shape, paint)
            strokeColor(alpha(accent, (55 * glow).toInt()), lineWidth + dp(2.3f))
            canvas.drawPath(shape, paint)
        }
        if (rgb) {
            shaderMatrix.setRotate((time * 29f) % 360f, width * 0.5f, height * 0.5f)
            chroma.setLocalMatrix(shaderMatrix)
        }
        fillShader(if (rgb) chroma else borderGradient, if (rgb || isKeyboard) 200 else 110)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = lineWidth
        canvas.drawPath(shape, paint)
        if (VisualEffect.ELECTRIC_BORDER in settings.effects) drawElectric(canvas, time, lineWidth, accent)
    }

    private fun drawElectric(canvas: Canvas, time: Float, lineWidth: Float, accent: Int) {
        val length = borderMeasure.length
        if (length <= 0f) return
        paint.strokeCap = Paint.Cap.ROUND
        for (i in 0..2) {
            val start = ((time * (0.18f + i * 0.035f) + 0.38f * i) % 1f) * length
            val end = min(length, start + dp(14f - i * 2f))
            electricPath.rewind()
            if (borderMeasure.getSegment(start, end, electricPath, true)) {
                strokeColor(alpha(accent, 74), lineWidth + dp(3f))
                canvas.drawPath(electricPath, paint)
                strokeColor(alpha(blend(accent, Color.WHITE, 0.7f), 235), lineWidth + dp(0.6f))
                canvas.drawPath(electricPath, paint)
            }
        }
        paint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawOrb(canvas: Canvas, orb: RadialGradient, x: Float, y: Float,
                        rx: Float, ry: Float, opacity: Int) {
        shaderMatrix.setScale(rx, ry)
        shaderMatrix.postTranslate(x, y)
        orb.setLocalMatrix(shaderMatrix)
        fillShader(orb, opacity)
        canvas.drawRect(x - rx, y - ry, x + rx, y + ry, paint)
    }

    private fun orb(color: Int) = RadialGradient(0f, 0f, 1f,
        intArrayOf(alpha(color, 124), alpha(color, 56), alpha(color, 0)),
        floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)

    private fun fillShader(shader: Shader, opacity: Int) {
        paint.shader = shader
        paint.color = Color.WHITE
        paint.alpha = opacity
        paint.style = Paint.Style.FILL
    }

    private fun fillColor(color: Int) {
        paint.shader = null
        paint.color = color
        paint.style = Paint.Style.FILL
    }

    private fun strokeColor(color: Int, width: Float) {
        fillColor(color)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
    }

    private fun dp(value: Float) = value * density

    private companion object {
        val MATRIX_GLYPHS = "0123456789ABCDEF+=<>".toCharArray()

        fun alpha(color: Int, opacity: Int): Int = (color and 0x00ffffff) or (opacity.coerceIn(0, 255) shl 24)

        fun blend(first: Int, second: Int, amount: Float): Int = Color.rgb(
            (Color.red(first) + (Color.red(second) - Color.red(first)) * amount).toInt(),
            (Color.green(first) + (Color.green(second) - Color.green(first)) * amount).toInt(),
            (Color.blue(first) + (Color.blue(second) - Color.blue(first)) * amount).toInt()
        )
    }
}
