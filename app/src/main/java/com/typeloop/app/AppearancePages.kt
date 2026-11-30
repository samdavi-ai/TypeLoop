package com.typeloop.app

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import kotlin.math.roundToInt

internal class AppearancePages(
    private val activity: MainActivity,
    private val ui: VisualUi,
    private val update: (AppearanceSettings, Boolean) -> Unit
) {
    private var sample: VisualEffectsView? = null

    fun previewChange(settings: AppearanceSettings) {
        sample?.applyAppearance(settings)
    }

    fun appearancePage() = ui.column().apply {
        addView(ui.section("Appearance", "Customize the console and the TypeLoop keyboard."), ui.full(bottom = 16))
        addView(ui.card().apply {
            addView(sampleCard("Theme preview", "The current palette and effects update here."))
            addView(ui.label("Themes", 17, TextRole.TITLE), ui.full(top = 16, bottom = 8))
            LoopTheme.entries.chunked(2).forEach { themes ->
                val row = ui.row().apply { gravity = Gravity.TOP }
                for ((index, theme) in themes.withIndex()) {
                    row.addView(themeSwatch(theme), ui.weight(start = if (index == 0) 0 else 8))
                }
                addView(row, ui.full(top = 7))
            }
        }, ui.full(bottom = 14))

        addView(ui.card().apply {
            addView(ui.section("Colors"))
            addView(colorButton("Accent", { it.accent }) { settings, color -> settings.copy(accent = color) },
                ui.full(top = 12))
            addView(colorButton("Gradient start", { it.gradientStart }) { settings, color ->
                settings.copy(gradientStart = color)
            }, ui.full(top = 8))
            addView(colorButton("Gradient end", { it.gradientEnd }) { settings, color ->
                settings.copy(gradientEnd = color)
            }, ui.full(top = 8))
        }, ui.full(bottom = 14))

        addView(ui.card().apply {
            addView(ui.section("Light and motion"))
            addView(slider("Glow intensity", 0f, 1f, 100, { it.glow }, ::percent) { s, v -> s.copy(glow = v) },
                ui.full(top = 12))
            addView(slider("Animation speed", 0.5f, 2f, 30, { it.speed },
                { java.lang.String.format(java.util.Locale.getDefault(), "%.2f×", it) }) { s, v -> s.copy(speed = v) })
            addView(slider("Particle density", 0f, 1f, 100, { it.density }, ::percent) { s, v ->
                s.copy(density = v)
            })
            addView(slider("Border thickness", 0f, 4f, 40, { it.border },
                { java.lang.String.format(java.util.Locale.getDefault(), "%.1f dp", it) }) { s, v -> s.copy(border = v) })
            addView(slider("Background transparency", 0f, 1f, 100, { it.transparency }, ::percent) { s, v ->
                s.copy(transparency = v)
            })
            val haptics = ui.toggle("Subtle haptics", ui.appearance.haptics) { checked ->
                if (checked != ui.appearance.haptics) update(ui.appearance.copy(haptics = checked), true)
            }
            ui.bind { haptics.isChecked = it.haptics }
            addView(haptics, ui.full(top = 3))
        }, ui.full(bottom = 14))

        addView(ui.card().apply {
            addView(ui.section("Visual quality", "Choosing a preset loads its default effects."))
            for (quality in VisualQuality.entries) {
                val choice = ui.button(quality.title) {
                    if (ui.appearance.quality != quality) update(ui.appearance.chooseQuality(quality), true)
                }
                ui.bind { styleChoice(choice, it.quality == quality, it) }
                addView(choice, ui.full(top = 10))
                addView(ui.label(quality.description, 12, TextRole.MUTED), ui.full(top = 5))
            }
        }, ui.full(bottom = 14))

        addView(ui.button("Reset appearance", LoopSymbol.RESET) {
            activity.presentDialog(AlertDialog.Builder(activity)
                .setTitle("Reset appearance?")
                .setMessage("The default colors, effects and motion settings will be restored.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset") { _, _ ->
                    update(AppearanceSettings(), true)
                    activity.showFeedback("Appearance reset")
                }.create())
        })
    }

    fun effectsPage() = ui.column().apply {
        addView(ui.section("Effects Studio", "Combine effects or preview each one on its own."), ui.full(bottom = 16))
        addView(ui.card().apply {
            addView(sampleCard("Active effects", null))
            val status = ui.label("", 12, TextRole.MUTED)
            ui.bind {
                status.text = when (it.quality) {
                    VisualQuality.BATTERY_SAVER -> "${it.effects.size} selected · Animation suspended in Battery Saver"
                    else -> "${it.effects.size} of ${VisualEffect.entries.size} enabled · ${it.quality.title}"
                }
            }
            addView(status, ui.full(top = 9))
        }, ui.full(bottom = 14))

        for (effect in VisualEffect.entries) {
            addView(ui.card().apply {
                addView(ui.toggle(effect.title, effect in ui.appearance.effects) { checked ->
                    val settings = ui.appearance
                    val effects = if (checked) settings.effects + effect else settings.effects - effect
                    update(settings.copy(effects = effects), true)
                }.apply {
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    textSize = 16f
                })
                addView(ui.label(effect.description, 13, TextRole.MUTED))
                addView(ui.button("Preview", LoopSymbol.EYE) { showEffect(effect) }.apply {
                    contentDescription = "Preview ${effect.title}"
                }, ui.full(top = 10))
            }, ui.full(bottom = 10))
        }
    }

    private fun sampleCard(title: String, detail: String?) = ui.column().apply {
        addView(ui.section(title, detail))
        val effect = VisualEffectsView(activity, EffectSurface.STUDIO)
        ui.bind(effect::applyAppearance)
        sample = effect
        val art = FrameLayout(activity)
        art.addView(effect, FrameLayout.LayoutParams(-1, -1))
        val logo = TypeLoopLogoView(activity)
        ui.bind { logo.setColors(it.accent, it.gradientEnd) }
        art.addView(logo, FrameLayout.LayoutParams(ui.dp(86), ui.dp(51), Gravity.CENTER))
        addView(art, LinearLayout.LayoutParams(-1, ui.dp(118)).apply { topMargin = ui.dp(12) })
    }

    private fun themeSwatch(theme: LoopTheme) = ui.button(theme.title) {
        if (ui.appearance.theme != theme) update(ui.appearance.chooseTheme(theme), true)
    }.apply {
        minHeight = ui.dp(68)
        minimumHeight = ui.dp(68)
        ui.bind {
            val selected = it.theme == theme
            isSelected = selected
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(VisualUi.withAlpha(theme.accent, 50)),
                GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(VisualUi.mix(theme.surface, theme.gradientStart, 0.17f), theme.background)).apply {
                    cornerRadius = ui.dp(14).toFloat()
                    setStroke(ui.dp(if (selected) 2 else 1), VisualUi.withAlpha(theme.accent, if (selected) 230 else 70))
                }, null
            )
            setTextColor(theme.text)
            val icon = if (selected) ui.icon(LoopSymbol.CHECK, theme.accent, 16) else null
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        }
    }

    private fun styleChoice(button: Button, selected: Boolean, settings: AppearanceSettings) {
        val accent = VisualUi.readableAccent(settings)
        button.isSelected = selected
        button.background = ui.ripple(
            VisualUi.mix(settings.theme.surface, accent, if (selected) 0.21f else 0.055f),
            VisualUi.withAlpha(accent, if (selected) 178 else 55), settings.theme.text, 14
        )
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (selected) ui.icon(LoopSymbol.CHECK, accent, 16) else null, null, null, null
        )
    }

    private fun colorButton(
        title: String,
        value: (AppearanceSettings) -> Int,
        change: (AppearanceSettings, Int) -> AppearanceSettings
    ): Button = ui.button(title) {
        showColorPicker(title, value(ui.appearance)) { color -> update(change(ui.appearance, color), true) }
    }.apply {
        ui.bind {
            val color = value(it)
            text = "$title  ·  ${hex(color)}"
            val swatch = ui.rounded(color, 8, VisualUi.withAlpha(it.theme.text, 110)).apply {
                setBounds(0, 0, ui.dp(19), ui.dp(19))
            }
            setCompoundDrawablesRelative(swatch, null, null, null)
        }
    }

    private fun showColorPicker(title: String, initial: Int, chosen: (Int) -> Unit) {
        val dialogUi = VisualUi(activity, ui.appearance)
        val body = dialogUi.column().apply { setPadding(ui.dp(22), ui.dp(10), ui.dp(22), 0) }
        val channels = intArrayOf(Color.red(initial), Color.green(initial), Color.blue(initial))
        val swatch = dialogUi.label("", 16, TextRole.TITLE).apply {
            minHeight = ui.dp(50)
            gravity = Gravity.CENTER
        }
        fun color() = Color.rgb(channels[0], channels[1], channels[2])
        fun paintSwatch() {
            val color = color()
            swatch.background = dialogUi.rounded(color, 13)
            swatch.setTextColor(VisualUi.bestInk(color))
            swatch.text = hex(color)
        }
        paintSwatch()
        body.addView(swatch, dialogUi.full(bottom = 12))
        listOf("Red", "Green", "Blue").forEachIndexed { index, name ->
            val label = dialogUi.label("$name · ${channels[index]}", 14, TextRole.MUTED)
            val slider = SeekBar(activity).apply {
                id = View.generateViewId()
                contentDescription = name
                max = 255
                progress = channels[index]
                dialogUi.tintSlider(this, ui.appearance)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        channels[index] = value
                        label.text = "$name · $value"
                        paintSwatch()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            }
            label.labelFor = slider.id
            body.addView(label)
            body.addView(slider, LinearLayout.LayoutParams(-1, ui.dp(48)))
        }
        activity.presentDialog(AlertDialog.Builder(activity).setTitle(title).setView(dialogScroll(body))
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply color") { _, _ -> chosen(color()) }.create())
    }

    private fun slider(
        title: String,
        low: Float,
        high: Float,
        steps: Int,
        get: (AppearanceSettings) -> Float,
        format: (Float) -> String,
        change: (AppearanceSettings, Float) -> AppearanceSettings
    ) = ui.column().apply {
        val header = ui.row()
        val name = ui.label(title, 14)
        val current = ui.label("", 12, TextRole.MONO)
        header.addView(name, ui.weight())
        header.addView(current)
        addView(header)
        val slider = SeekBar(activity).apply {
            id = View.generateViewId()
            contentDescription = title
            max = steps
        }
        name.labelFor = slider.id
        ui.bind {
            val value = get(it)
            slider.progress = ((value - low) / (high - low) * steps).roundToInt()
            current.text = format(value)
            ui.tintSlider(slider, it)
        }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            private var tracking = false
            private var pending: AppearanceSettings? = null

            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = low + (high - low) * progress / steps
                current.text = format(value)
                val settings = change(ui.appearance, value)
                pending = settings
                update(settings, !tracking)
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                tracking = true
                pending = null
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                tracking = false
                pending?.let { update(it, true) }
                pending = null
            }
        })
        addView(slider, LinearLayout.LayoutParams(-1, ui.dp(48)))
    }

    private fun showEffect(effect: VisualEffect) {
        val sampleUi = VisualUi(activity, ui.appearance)
        val body = sampleUi.column().apply { setPadding(ui.dp(20), ui.dp(9), ui.dp(20), ui.dp(4)) }
        body.addView(sampleUi.label(effect.description, 14, TextRole.MUTED))
        val preview = VisualEffectsView(activity, EffectSurface.STUDIO).apply {
            applyAppearance(ui.appearance.copy(quality = VisualQuality.BALANCED, effects = setOf(effect),
                density = ui.appearance.density.coerceAtLeast(0.36f), glow = ui.appearance.glow.coerceAtLeast(0.55f),
                border = ui.appearance.border.coerceAtLeast(1.4f)))
        }
        body.addView(preview, LinearLayout.LayoutParams(-1, ui.dp(168)).apply { topMargin = ui.dp(12) })
        activity.presentDialog(AlertDialog.Builder(activity)
            .setTitle(effect.title).setView(dialogScroll(body)).setPositiveButton("Close", null).create())
    }

    private fun dialogScroll(content: LinearLayout) = ScrollView(activity).apply { addView(content) }

    private fun percent(value: Float) = "${(value * 100).roundToInt()}%"
    private fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)
}
