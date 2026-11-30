package com.typeloop.app

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var backdrop: VisualEffectsView
    private lateinit var chrome: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var ui: VisualUi
    private lateinit var chromeUi: VisualUi
    private lateinit var draft: TypeLoopConfig
    private lateinit var appearance: AppearanceSettings
    private var current = Page.CONSOLE
    private var console: ConsolePage? = null
    private var appearancePages: AppearancePages? = null
    private var feedback: View? = null
    private var checkAnimation: ValueAnimator? = null
    private var activeDialog: AlertDialog? = null
    private var paletteFade: View? = null
    private var feedbackTimeout: Runnable? = null
    private var bottomInset = 0
    private val positions = IntArray(Page.entries.size)

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        appearance = AppearanceSettings.load(this)
        val config = TypeLoopSettings.load(this)
        draft = if (savedInstanceState == null) config else config.copy(
            chunksPerCycle = savedInstanceState.getInt("draft_chunks", config.chunksPerCycle),
            typingDelayMs = savedInstanceState.getInt("draft_typing", config.typingDelayMs),
            eraseDelayMs = savedInstanceState.getInt("draft_erase", config.eraseDelayMs),
            minChunkLength = savedInstanceState.getInt("draft_min", config.minChunkLength),
            maxChunkLength = savedInstanceState.getInt("draft_max", config.maxChunkLength)
        )
        current = Page.entries.getOrElse(savedInstanceState?.getInt("page") ?: 0) { Page.CONSOLE }
        savedInstanceState?.getIntArray("scroll")?.let {
            it.copyInto(positions, endIndex = minOf(it.size, positions.size))
        }

        chromeUi = VisualUi(this, appearance)
        root = FrameLayout(this)
        backdrop = VisualEffectsView(this, EffectSurface.BACKDROP).apply { applyAppearance(appearance) }
        root.addView(backdrop, FrameLayout.LayoutParams(-1, -1))
        chrome = chromeUi.column()
        root.addView(chrome, FrameLayout.LayoutParams(-1, -1))
        chrome.addView(header(), LinearLayout.LayoutParams(-1, -2))
        scroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(chromeUi.dp(6), chromeUi.dp(4), chromeUi.dp(6), chromeUi.dp(22))
            setOnScrollChangeListener { _, _, _, _, _ -> console?.updateViewport(this) }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> console?.updateViewport(this) }
        }
        chrome.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        chrome.addView(navigation(), LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        applyEdgeToEdge()
        root.requestApplyInsets()
        buildPage(animate = savedInstanceState == null)
        if (savedInstanceState == null && visualMotionEnabled(this)) showTypeLoopSplash(root)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        capturePage()
        outState.putInt("page", current.ordinal)
        outState.putIntArray("scroll", positions)
        outState.putInt("draft_chunks", draft.chunksPerCycle)
        outState.putInt("draft_typing", draft.typingDelayMs)
        outState.putInt("draft_erase", draft.eraseDelayMs)
        outState.putInt("draft_min", draft.minChunkLength)
        outState.putInt("draft_max", draft.maxChunkLength)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (::ui.isInitialized && hasFocus) ui.refresh(appearance)
    }

    override fun onDestroy() {
        feedbackTimeout?.let(root::removeCallbacks)
        checkAnimation?.cancel()
        activeDialog?.dismiss()
        super.onDestroy()
    }

    private fun header() = FrameLayout(this).apply {
        val compactHeight = resources.configuration.screenHeightDp < 430
        val inset = if (compactHeight) 8 else 12
        val bar = chromeUi.row().apply {
            setPadding(chromeUi.dp(20), chromeUi.dp(inset), chromeUi.dp(20), chromeUi.dp(inset + 2))
        }
        val badge = FrameLayout(this@MainActivity)
        val logo = TypeLoopLogoView(this@MainActivity)
        chromeUi.bind {
            val tint = VisualUi.mix(it.theme.surface, it.accent, .12f)
            badge.background = chromeUi.rounded(tint, 15, VisualUi.withAlpha(it.accent, 95))
            logo.setColors(it.accent, it.gradientEnd)
        }
        badge.addView(logo, FrameLayout.LayoutParams(chromeUi.dp(35), chromeUi.dp(30), Gravity.CENTER))
        val badgeSize = chromeUi.dp(if (compactHeight) 40 else 49)
        bar.addView(badge, LinearLayout.LayoutParams(badgeSize, badgeSize))

        val name = chromeUi.column()
        name.addView(chromeUi.label("TypeLoop", 24, TextRole.TITLE))
        if (!compactHeight) {
            name.addView(chromeUi.label("Typing console", 12, TextRole.MUTED), chromeUi.full(top = 3))
        }
        bar.addView(name, chromeUi.weight(start = 11))
        if (!needsFlexibleTabs()) {
            val activeTheme = chromeUi.label("", 10, TextRole.CAPTION).apply {
                gravity = Gravity.END
                maxWidth = chromeUi.dp(120)
            }
            chromeUi.bind { activeTheme.text = it.theme.title.uppercase(java.util.Locale.getDefault()) }
            bar.addView(activeTheme, LinearLayout.LayoutParams(-2, -2).apply { marginStart = chromeUi.dp(8) })
        }
        val capped = CappedColumn(this@MainActivity, chromeUi.dp(720))
        capped.addView(bar, LinearLayout.LayoutParams(-1, -2))
        addView(capped, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL))
    }

    private fun navigation() = FrameLayout(this).apply {
        val capped = CappedColumn(this@MainActivity, chromeUi.dp(720))
        val menu = chromeUi.row().apply {
            setPadding(chromeUi.dp(7), chromeUi.dp(5), chromeUi.dp(7), chromeUi.dp(5))
            chromeUi.bind { background = chromeUi.glass(it.copy(transparency = 0.13f), radius = 20) }
        }
        Page.entries.forEachIndexed { i, page ->
            val tab = chromeUi.button(page.title) { openPage(page) }.apply {
                textSize = 12f
                compoundDrawablePadding = chromeUi.dp(4)
                setPadding(chromeUi.dp(4), chromeUi.dp(6), chromeUi.dp(4), chromeUi.dp(6))
            }
            chromeUi.bind { styleTab(tab, page, it) }
            val params = chromeUi.weight(start = if (i == 0) 0 else 3)
            if (needsFlexibleTabs()) params.width = LinearLayout.LayoutParams.WRAP_CONTENT
            menu.addView(tab, params)
        }
        capped.addView(menu, LinearLayout.LayoutParams(-1, -2).apply {
            val inset = chromeUi.dp(if (needsFlexibleTabs()) 10 else 17)
            marginStart = inset
            marginEnd = inset
            bottomMargin = chromeUi.dp(8)
        })
        addView(capped, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL))
    }

    private fun needsFlexibleTabs(): Boolean {
        val configuration = resources.configuration
        return configuration.screenWidthDp <= 360 && configuration.fontScale >= 1.30f
    }

    private fun styleTab(tab: Button, page: Page, settings: AppearanceSettings) {
        val selected = page == current
        val accent = VisualUi.readableAccent(settings)
        val fill = if (selected) VisualUi.mix(settings.theme.surface, accent, 0.17f) else Color.TRANSPARENT
        val fg = if (selected) accent else settings.theme.muted
        tab.isSelected = selected
        tab.background = chromeUi.ripple(fill, if (selected) VisualUi.withAlpha(accent, 90) else 0, fg, 13)
        tab.setTextColor(fg)
        tab.setCompoundDrawablesRelativeWithIntrinsicBounds(null, chromeUi.icon(page.symbol, fg, 19), null, null)
    }

    private fun openPage(page: Page) {
        if (page == current) return
        capturePage()
        current = page
        chromeUi.refresh(appearance)
        buildPage(animate = true)
    }

    private fun capturePage() {
        positions[current.ordinal] = scroll.scrollY
        console?.let { draft = it.readDraft() }
    }

    private fun buildPage(animate: Boolean) {
        console = null
        appearancePages = null
        scroll.removeAllViews()
        ui = VisualUi(this, appearance)
        val view = when (current) {
            Page.CONSOLE -> ConsolePage(this, ui, draft) { showFeedback("Settings saved") }.let {
                console = it
                it.content
            }
            Page.APPEARANCE -> AppearancePages(this, ui, ::updateAppearance).let {
                appearancePages = it
                it.appearancePage()
            }
            Page.EFFECTS -> AppearancePages(this, ui, ::updateAppearance).let {
                appearancePages = it
                it.effectsPage()
            }
        }
        val capped = CappedColumn(this, ui.dp(720)).apply {
            setPadding(ui.dp(13), 0, ui.dp(13), 0)
            addView(view, LinearLayout.LayoutParams(-1, -2))
        }
        scroll.addView(capped, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL))
        val page = current
        scroll.post {
            if (capped.parent === scroll) {
                scroll.scrollTo(0, positions[page.ordinal])
                console?.updateViewport(scroll)
                if (animate && positions[page.ordinal] == 0 && visualMotionEnabled(this)) animatePage(view)
            }
        }
    }

    private fun animatePage(page: LinearLayout) {
        val viewport = Rect()
        val visibleChildren = (0 until minOf(page.childCount, 4))
            .map(page::getChildAt).filter { it.getLocalVisibleRect(viewport) }
        visibleChildren.forEachIndexed { index, child ->
            child.alpha = 0.65f
            child.translationY = ui.dp(9 + index * 2).toFloat()
            child.animate().alpha(1f).translationY(0f).setDuration(240L)
                .setStartDelay(index * 36L).setInterpolator(DecelerateInterpolator(1.5f)).start()
        }
    }

    private fun updateAppearance(value: AppearanceSettings, persist: Boolean) {
        val previousTheme = appearance.theme
        appearance = value
        backdrop.applyAppearance(value)
        appearancePages?.previewChange(value)
        if (persist) {
            value.save(this)
            chromeUi.refresh(value)
            ui.refresh(value)
            if (previousTheme != value.theme && visualMotionEnabled(this)) {
                blendTheme(previousTheme.surface)
            }
        }
    }

    private fun blendTheme(previousColor: Int) {
        paletteFade?.let(root::removeView)
        val overlay = View(this).apply {
            alpha = 0.26f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setBackgroundColor(previousColor)
        }
        paletteFade = overlay
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        overlay.animate().alpha(0f).setDuration(230L).withEndAction {
            root.removeView(overlay)
            if (paletteFade === overlay) paletteFade = null
        }.start()
    }

    internal fun presentDialog(dialog: AlertDialog) {
        activeDialog = dialog
        dialog.window?.setWindowAnimations(if (visualMotionEnabled(this)) R.style.TypeLoopDialogMotion else 0)
        dialog.setOnDismissListener { if (activeDialog === dialog) activeDialog = null }
        dialog.setOnShowListener {
            val color = VisualUi.readableAccent(appearance)
            val tint = VisualUi.mix(appearance.theme.surface, color, 0.035f)
            dialog.window?.setBackgroundDrawable(InsetDrawable(
                ui.rounded(tint, 22, VisualUi.withAlpha(color, 75)), ui.dp(8)
            ))
            listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE).forEach {
                dialog.getButton(it)?.setTextColor(color)
            }
        }
        dialog.show()
    }

    internal fun showFeedback(message: String) {
        feedbackTimeout?.let(root::removeCallbacks)
        feedback?.let(root::removeView)
        checkAnimation?.cancel()
        val transientUi = VisualUi(this, appearance)
        val check = LoopIcon(LoopSymbol.CHECK, VisualUi.readableAccent(appearance), transientUi.dp(20))
        val toast = transientUi.label(message, 14, TextRole.TITLE).apply {
            minHeight = transientUi.dp(48)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(transientUi.dp(14), transientUi.dp(9), transientUi.dp(17), transientUi.dp(9))
            background = transientUi.glass(appearance.copy(transparency = 0f), radius = 15)
            setCompoundDrawablesRelativeWithIntrinsicBounds(check, null, null, null)
            compoundDrawablePadding = transientUi.dp(9)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(toast, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
            bottomMargin = bottomInset + transientUi.dp(88)
        })
        feedback = toast
        if (visualMotionEnabled(this)) {
            check.checkProgress = 0f
            checkAnimation = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = 60L
                duration = 210L
                addUpdateListener { check.checkProgress = it.animatedValue as Float }
                start()
            }
            toast.alpha = 0f
            toast.translationY = transientUi.dp(9).toFloat()
            toast.scaleX = .96f
            toast.scaleY = .96f
            toast.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(190).start()
        }
        val remove = Runnable {
            val finish = {
                root.removeView(toast)
                if (feedback === toast) feedback = null
            }
            if (visualMotionEnabled(this)) toast.animate().alpha(0f).setDuration(140).withEndAction(finish).start()
            else finish()
        }
        feedbackTimeout = remove
        val accessibility = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val stay = if (Build.VERSION.SDK_INT >= 29) accessibility.getRecommendedTimeoutMillis(2500,
            android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT).toLong() else 2500L
        root.postDelayed(remove, stay)
    }

    @Suppress("DEPRECATION")
    private fun applyEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.decorView.windowInsetsController?.setSystemBarsAppearance(0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                bottomInset = maxOf(bars.bottom, ime.bottom)
                chrome.setPadding(bars.left, bars.top, bars.right, bottomInset)
            } else {
                bottomInset = insets.systemWindowInsetBottom
                chrome.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, bottomInset)
            }
            insets
        }
    }

    private enum class Page(val title: String, val symbol: LoopSymbol) {
        CONSOLE("Console", LoopSymbol.CONSOLE),
        APPEARANCE("Appearance", LoopSymbol.PALETTE),
        EFFECTS("Effects", LoopSymbol.SPARK)
    }
}

private class CappedColumn(context: Context, private val maxWidth: Int) : LinearLayout(context) {
    init { orientation = VERTICAL }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec).coerceAtMost(maxWidth)
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
    }
}
