package com.typeloop.app

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker

internal class ConsolePage(
    private val activity: MainActivity,
    private val ui: VisualUi,
    private val draft: TypeLoopConfig,
    private val saved: () -> Unit
) {
    val content = ui.column()
    private val preview = LocalPreview(activity)
    private val terminal = FrameLayout(activity)
    private val pickers = mutableListOf<NumberPicker>()
    private var playing = true

    init {
        content.addView(previewCard(), ui.full(bottom = 22))
        content.addView(setupCard(), ui.full(bottom = 14))
        content.addView(typingCard(), ui.full(bottom = 14))
        content.addView(safetyCard())
    }

    fun updateViewport(scroll: android.widget.ScrollView) {
        val bounds = android.graphics.Rect(0, 0, terminal.width, terminal.height)
        scroll.offsetDescendantRectToMyCoords(terminal, bounds)
        preview.setPreviewVisible(bounds.bottom > scroll.scrollY && bounds.top < scroll.scrollY + scroll.height)
    }

    fun readDraft(): TypeLoopConfig = TypeLoopConfig(
        chunksPerCycle = pickers[0].value,
        typingDelayMs = pickerValue(pickers[1]),
        eraseDelayMs = pickerValue(pickers[2]),
        minChunkLength = pickers[3].value,
        maxChunkLength = pickers[4].value,
        repeat = true
    )

    private fun previewCard() = ui.card().apply {
        val badge = ui.row()
        val indicator = View(activity)
        ui.bind { indicator.background = ui.rounded(VisualUi.readableAccent(it), 8) }
        badge.addView(indicator, LinearLayout.LayoutParams(ui.dp(7), ui.dp(7)).apply { marginEnd = ui.dp(8) })
        badge.addView(ui.label("LIVE PREVIEW", 10, TextRole.CAPTION))
        addView(badge)
        addView(ui.label("Type. Erase. Repeat.", 30, TextRole.TITLE), ui.full(top = 10))
        val configuration = activity.resources.configuration
        val shortWindow = configuration.screenHeightDp < 430
        if (!shortWindow) {
            addView(ui.label("Random letters and digits cycle in a private preview.", 14, TextRole.MUTED),
                ui.full(top = 6))
        }
        val effect = VisualEffectsView(activity, EffectSurface.PREVIEW)
        ui.bind(effect::applyAppearance)
        terminal.addView(effect, FrameLayout.LayoutParams(-1, -1))
        terminal.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val terminalHeight = ui.dp(if (shortWindow) 82 else 106)
        addView(terminal, LinearLayout.LayoutParams(-1, terminalHeight).apply { topMargin = ui.dp(17) })

        val footer = ui.row()
        val stage = ui.label("Typing", 12, TextRole.MONO).apply { minHeight = ui.dp(18) }
        footer.addView(stage, ui.weight())
        footer.addView(ui.label("Local demo", 12, TextRole.MUTED))
        addView(footer, ui.full(top = 9, bottom = 12))
        preview.onStageChange = { stage.text = it.title }
        preview.onCycleComplete = { effect.pulse() }
        ui.bind(preview::applyAppearance)

        val stackControls = configuration.screenWidthDp <= 360 && configuration.fontScale >= 1.30f
        val controls = if (stackControls) ui.column() else ui.row()
        val pause = ui.button("Pause demo", LoopSymbol.PAUSE, primary = true) { button ->
            playing = !playing
            preview.setPlaying(playing)
            button.text = if (playing) "Pause demo" else "Play demo"
            ui.setIcon(button, if (playing) LoopSymbol.PAUSE else LoopSymbol.PLAY,
                VisualUi.bestInk(VisualUi.readableAccent(ui.appearance)))
        }
        ui.bind {
            pause.isEnabled = visualMotionEnabled(activity)
            pause.alpha = if (pause.isEnabled) 1f else 0.50f
            ui.setIcon(pause, if (playing) LoopSymbol.PAUSE else LoopSymbol.PLAY,
                VisualUi.bestInk(VisualUi.readableAccent(it)))
        }
        controls.addView(pause, if (stackControls) ui.full() else ui.weight())
        controls.addView(ui.button("Restart", LoopSymbol.RESET) { preview.restart() },
            if (stackControls) ui.full(top = 8) else ui.weight(start = 8))
        addView(controls)
    }

    private fun setupCard() = ui.card().apply {
        addView(ui.section("Set up the keyboard", "Enable TypeLoop, then select it as your keyboard."))
        addView(ui.button("Enable TypeLoop keyboard", LoopSymbol.KEYBOARD) {
            activity.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }, ui.full(top = 14))
        addView(ui.button("Choose TypeLoop keyboard", LoopSymbol.ARROW) {
            activity.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        }, ui.full(top = 8))
        addView(ui.label("Open a compatible app, tap an empty text field, then press Start on the keyboard.",
            13, TextRole.MUTED), ui.full(top = 12))
    }

    private fun typingCard() = ui.card().apply {
        addView(ui.section("Typing settings", "Configure the keyboard’s random text cycle."))
        val chunks = numberPicker(1, 500, draft.chunksPerCycle)
        val typing = numberPicker(100, 2000, draft.typingDelayMs, 50)
        val erase = numberPicker(50, 1000, draft.eraseDelayMs, 25)
        val minLength = numberPicker(4, 60, draft.minChunkLength)
        val maxLength = numberPicker(4, 80, draft.maxChunkLength)
        val rows = listOf(
            Triple("Random chunks per cycle", "15 by default", chunks),
            Triple("Typing delay per character", "300 ms by default", typing),
            Triple("Erase delay per character", "150 ms by default", erase),
            Triple("Minimum chunk length", "Randomized", minLength),
            Triple("Maximum chunk length", "Randomized", maxLength)
        )
        rows.forEachIndexed { index, (title, subtitle, picker) ->
            if (index != 0) addView(ui.divider(), LinearLayout.LayoutParams(-1, ui.dp(1)))
            addView(settingRow(title, subtitle, picker), ui.full(top = if (index == 0) 8 else 0))
        }
        addView(ui.toggle("Automatic repeat until Stop", checked = true, changed = null), ui.full(top = 8))
        addView(ui.button("Save settings", LoopSymbol.CHECK, primary = true) {
            val config = readDraft()
            val min = config.minChunkLength.coerceIn(4, 60)
            val max = config.maxChunkLength.coerceAtLeast(min).coerceAtMost(80)
            maxLength.value = max
            TypeLoopSettings.save(activity, config.copy(minChunkLength = min, maxChunkLength = max))
            saved()
        }, ui.full(top = 8))
    }

    private fun safetyCard() = ui.card().apply {
        addView(ui.section("Field requirements"))
        addView(ui.label("• TypeLoop never sends a message.\n" +
            "• Use an empty field in a compatible app. Apps can restrict third-party keyboards.\n" +
            "• Passwords and fields marked sensitive are excluded.", 13, TextRole.MUTED),
            ui.full(top = 9))
    }

    private fun settingRow(title: String, subtitle: String, picker: NumberPicker) = ui.row().apply {
        val details = ui.column()
        details.addView(ui.label(title, 14, TextRole.TITLE).apply { labelFor = picker.id })
        details.addView(ui.label(subtitle, 12, TextRole.MUTED), ui.full(top = 4))
        addView(details, ui.weight())
        addView(picker, LinearLayout.LayoutParams(ui.dp(87), ui.dp(68)).apply { marginStart = ui.dp(8) })
    }

    private fun numberPicker(min: Int, max: Int, value: Int, step: Int = 1): NumberPicker =
        NumberPicker(activity).apply {
            id = View.generateViewId()
            if (step == 1) {
                minValue = min
                maxValue = max
                this.value = value.coerceIn(min, max)
            } else {
                val values = (min..max step step).toList()
                minValue = 0
                maxValue = values.lastIndex
                displayedValues = values.map { it.toString() }.toTypedArray()
                this.value = values.indices.minByOrNull { kotlin.math.abs(values[it] - value) } ?: 0
                tag = values
            }
            wrapSelectorWheel = false
            descendantFocusability = NumberPicker.FOCUS_AFTER_DESCENDANTS
            if (Build.VERSION.SDK_INT >= 29) ui.bind { textColor = it.theme.text }
            pickers += this
        }

    private fun pickerValue(picker: NumberPicker): Int {
        @Suppress("UNCHECKED_CAST")
        val values = picker.tag as? List<Int>
        return values?.getOrNull(picker.value) ?: picker.value
    }
}
