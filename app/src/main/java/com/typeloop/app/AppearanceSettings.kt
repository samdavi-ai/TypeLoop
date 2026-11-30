package com.typeloop.app

import android.content.Context

internal enum class VisualEffect(val title: String, val description: String) {
    RGB_CHROMA("RGB Chroma", "Rainbow highlights sweep around the frame."),
    NEON_PULSE("Neon Pulse", "A soft glow slowly brightens and fades."),
    MATRIX_RAIN("Matrix Rain", "Streams of terminal characters fall in the background."),
    AURORA_WAVES("Aurora Waves", "Ribbons of colored light drift across the surface."),
    FLOATING_PARTICLES("Floating Particles", "Small points of light float through the scene."),
    DIGITAL_GLITCH("Digital Glitch", "Thin, displaced scan lines cross the display."),
    LIQUID_PLASMA("Liquid Plasma", "Pools of colored light move beneath the glass."),
    ELECTRIC_BORDER("Electric Border", "Bright tracers travel along the edge."),
    STARFIELD("Starfield", "Distant stars shimmer in the background."),
    HOLOGRAPHIC_GLOW("Holographic Glow", "An angled band of light passes over the glass."),
    ENERGY_RIPPLE("Energy Ripple", "A ring expands when a typing cycle completes."),
    ANIMATED_GRADIENT("Animated Gradient", "The two gradient colors drift over time.")
}

internal enum class VisualQuality(val title: String, val description: String) {
    BATTERY_SAVER("Battery Saver", "Static surfaces with lightweight preview motion."),
    BALANCED("Balanced", "Selected effects with a moderate frame budget."),
    ULTRA("Ultra Visual", "All effects enabled with adaptive detail.")
}

internal enum class LoopTheme(
    val title: String,
    val background: Int,
    val surface: Int,
    val accent: Int,
    val gradientStart: Int,
    val gradientEnd: Int,
    val effects: Set<VisualEffect>,
    val text: Int = 0xFFF3F0FB.toInt(),
    val muted: Int = 0xFFB6AFC9.toInt()
) {
    CYBERPUNK_NEON(
        "Cyberpunk Neon", 0xFF08070D.toInt(), 0xFF161224.toInt(), 0xFFB597FF.toInt(),
        0xFFB065FF.toInt(), 0xFF52DDFD.toInt(),
        setOf(VisualEffect.RGB_CHROMA, VisualEffect.AURORA_WAVES, VisualEffect.NEON_PULSE, VisualEffect.FLOATING_PARTICLES,
            VisualEffect.ANIMATED_GRADIENT, VisualEffect.ENERGY_RIPPLE)
    ),
    MATRIX(
        "Matrix", 0xFF020906.toInt(), 0xFF0C2017.toInt(), 0xFF6AFCA6.toInt(),
        0xFF22E886.toInt(), 0xFF68E6CD.toInt(),
        setOf(VisualEffect.MATRIX_RAIN, VisualEffect.NEON_PULSE, VisualEffect.ENERGY_RIPPLE),
        muted = 0xFFA3C6B3.toInt()
    ),
    AMOLED(
        "AMOLED", 0xFF000000.toInt(), 0xFF131313.toInt(), 0xFFF4F4F4.toInt(),
        0xFFEBEBEB.toInt(), 0xFF9C9C9C.toInt(),
        setOf(VisualEffect.NEON_PULSE, VisualEffect.ENERGY_RIPPLE),
        muted = 0xFFBEBEBE.toInt()
    ),
    OCEAN(
        "Ocean", 0xFF030B15.toInt(), 0xFF0B2136.toInt(), 0xFF75E4F6.toInt(),
        0xFF6F9AFF.toInt(), 0xFF3EE7CF.toInt(),
        setOf(VisualEffect.AURORA_WAVES, VisualEffect.FLOATING_PARTICLES,
            VisualEffect.ANIMATED_GRADIENT, VisualEffect.ENERGY_RIPPLE),
        muted = 0xFFA9C4DC.toInt()
    ),
    SUNSET(
        "Sunset", 0xFF110810.toInt(), 0xFF25142B.toInt(), 0xFFFFA5C9.toInt(),
        0xFFF375D9.toInt(), 0xFFFFA862.toInt(),
        setOf(VisualEffect.LIQUID_PLASMA, VisualEffect.ANIMATED_GRADIENT, VisualEffect.ENERGY_RIPPLE),
        muted = 0xFFD0AFCA.toInt()
    ),
    LIQUID_GLASS(
        "Liquid Glass", 0xFF080D18.toInt(), 0xFF192739.toInt(), 0xFFBED6FF.toInt(),
        0xFF8CAFFF.toInt(), 0xFF8DFCE7.toInt(),
        setOf(VisualEffect.AURORA_WAVES, VisualEffect.LIQUID_PLASMA, VisualEffect.HOLOGRAPHIC_GLOW,
            VisualEffect.ENERGY_RIPPLE),
        muted = 0xFFB1C2D8.toInt()
    ),
    RGB_GAMING(
        "RGB Gaming", 0xFF09070F.toInt(), 0xFF181021.toInt(), 0xFFF28BFF.toInt(),
        0xFFE36AFF.toInt(), 0xFF54FCDE.toInt(),
        setOf(VisualEffect.RGB_CHROMA, VisualEffect.ELECTRIC_BORDER,
            VisualEffect.FLOATING_PARTICLES, VisualEffect.ENERGY_RIPPLE)
    ),
    MINIMAL_PREMIUM(
        "Minimal Premium", 0xFF0A0A0D.toInt(), 0xFF19191F.toInt(), 0xFFD7C5AF.toInt(),
        0xFFDCC8AE.toInt(), 0xFFB2A4C4.toInt(),
        emptySet(), muted = 0xFFBAB7C0.toInt()
    )
}

internal data class AppearanceSettings(
    val theme: LoopTheme = LoopTheme.CYBERPUNK_NEON,
    val quality: VisualQuality = VisualQuality.BALANCED,
    val accent: Int = theme.accent,
    val gradientStart: Int = theme.gradientStart,
    val gradientEnd: Int = theme.gradientEnd,
    val glow: Float = 0.65f,
    val speed: Float = 1f,
    val density: Float = 0.40f,
    val border: Float = 1.4f,
    val transparency: Float = 0.20f,
    val haptics: Boolean = false,
    val effects: Set<VisualEffect> = theme.effects
) {
    fun chooseTheme(theme: LoopTheme): AppearanceSettings = copy(
        theme = theme,
        accent = theme.accent,
        gradientStart = theme.gradientStart,
        gradientEnd = theme.gradientEnd,
        transparency = if (theme == LoopTheme.LIQUID_GLASS) 0.52f else 0.20f,
        effects = effectsFor(quality, theme)
    )

    fun chooseQuality(quality: VisualQuality): AppearanceSettings = copy(
        quality = quality,
        effects = effectsFor(quality, theme)
    )

    fun save(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString("theme", theme.name)
            .putString("quality", quality.name)
            .putInt("accent", accent)
            .putInt("gradient_start", gradientStart)
            .putInt("gradient_end", gradientEnd)
            .putFloat("glow", glow)
            .putFloat("speed", speed)
            .putFloat("density", density)
            .putFloat("border", border)
            .putFloat("transparency", transparency)
            .putBoolean("haptics", haptics)
            .putStringSet("effects", effects.mapTo(mutableSetOf()) { it.name })
            .apply()
    }

    companion object {
        private const val PREFERENCES = "typeloop_appearance"

        fun load(context: Context): AppearanceSettings {
            val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            val theme = LoopTheme.entries.find { it.name == prefs.getString("theme", null) }
                ?: LoopTheme.CYBERPUNK_NEON
            val quality = VisualQuality.entries.find { it.name == prefs.getString("quality", null) }
                ?: VisualQuality.BALANCED
            val savedEffects = prefs.getStringSet("effects", null)
            return AppearanceSettings(
                theme = theme,
                quality = quality,
                accent = prefs.getInt("accent", theme.accent),
                gradientStart = prefs.getInt("gradient_start", theme.gradientStart),
                gradientEnd = prefs.getInt("gradient_end", theme.gradientEnd),
                glow = prefs.getFloat("glow", 0.65f).coerceIn(0f, 1f),
                speed = prefs.getFloat("speed", 1f).coerceIn(0.5f, 2f),
                density = prefs.getFloat("density", 0.40f).coerceIn(0f, 1f),
                border = prefs.getFloat("border", 1.4f).coerceIn(0f, 4f),
                transparency = prefs.getFloat("transparency", 0.20f).coerceIn(0f, 1f),
                haptics = prefs.getBoolean("haptics", false),
                effects = if (savedEffects == null) effectsFor(quality, theme) else {
                    VisualEffect.entries.filterTo(mutableSetOf()) { it.name in savedEffects }
                }
            )
        }

        private fun effectsFor(quality: VisualQuality, theme: LoopTheme): Set<VisualEffect> =
            when (quality) {
                VisualQuality.BATTERY_SAVER -> emptySet()
                VisualQuality.BALANCED -> theme.effects
                VisualQuality.ULTRA -> VisualEffect.entries.toSet()
            }
    }
}
