package com.typeloop.app

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager

/**
 * A small control-only IME. It inserts generated text into a compatible empty
 * text field and only deletes the characters that this service inserted.
 * It intentionally has no Send/Enter action and no normal text-entry keys.
 */
class TypeLoopImeService : InputMethodService() {
    private val handler = Handler(Looper.getMainLooper())
    private var scheduledTask: Runnable? = null
    private val sessionState = TypingSessionState()
    private val state: TypingState get() = sessionState.current
    private var keyboardPanel: KeyboardPanel? = null

    private var config = TypeLoopConfig()
    private var characterIndex = 0
    private val automaticCycle = AutomaticCycle()
    private val insertedCharacters: Int get() = automaticCycle.insertedCharacters
    private val completedChunks: Int get() = automaticCycle.completedChunks
    private var expectedCursor = 0
    private var safeToDelete = false
    private var continueAfterErase = false
    private var eraseAfterStop = false
    private var lastMessage = "Open a compatible app and tap an empty text field."

    private val typingDelay: Int get() = config.typingDelayMs.coerceIn(100, 2000)
    private val eraseDelay: Int get() = config.eraseDelayMs.coerceIn(50, 1000)

    override fun onCreateInputView(): View {
        keyboardPanel?.setImeVisible(false)
        val panel = KeyboardPanel(
            context = this,
            onStart = ::startSession,
            onPauseResume = ::togglePauseResume,
            onStop = ::stopSessionAndErase,
            onSwitch = {
                val manager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                manager.showInputMethodPicker()
            }
        )
        keyboardPanel = panel
        updateUi()
        return panel
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (state != TypingState.IDLE) {
            abortWithoutDeleting("Input field changed. Automation stopped; existing text was left untouched.")
        }
        updateUi()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardPanel?.show()
        updateUi()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardPanel?.setImeVisible(false)
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        if (state != TypingState.IDLE) {
            // When Android changes or closes the editor, its InputConnection may no longer
            // point at the same field. Stop safely rather than risk deleting unrelated text.
            abortWithoutDeleting("Typing stopped because the input field closed. No send action was performed.")
        }
        super.onFinishInput()
    }

    override fun onWindowHidden() {
        keyboardPanel?.setImeVisible(false)
        if (state != TypingState.IDLE) {
            abortWithoutDeleting("Keyboard hidden. Automation stopped and the current draft was left untouched.")
        }
        super.onWindowHidden()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        if (state == TypingState.IDLE) return
        if (newSelStart < 0 || newSelEnd < 0) {
            abortWithoutDeleting("Input focus was lost. Automation stopped; remaining text was left untouched.")
            return
        }
        if (newSelStart != expectedCursor || newSelEnd != expectedCursor) {
            safeToDelete = false
            abortWithoutDeleting("Cursor changed. TypeLoop stopped and left the draft untouched.")
        }
    }

    private fun startSession() {
        if (!isSupportedTextField()) {
            setMessage("TypeLoop needs a compatible, non-sensitive text field.")
            return
        }
        if (state != TypingState.IDLE) {
            setMessage("A session is already active. Pause or stop it first.")
            return
        }

        val connection = currentInputConnection
        if (connection == null) {
            setMessage("The active text field is unavailable. Tap the message field again.")
            return
        }

        val before = connection.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val after = connection.getTextAfterCursor(1, 0)?.toString().orEmpty()
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        if (before.isNotEmpty() || after.isNotEmpty() || selected.isNotEmpty()) {
            setMessage("For safety, clear the message field completely before starting.")
            return
        }

        config = TypeLoopSettings.load(this)
        expectedCursor = 0
        automaticCycle.reset()
        safeToDelete = true
        eraseAfterStop = false
        beginNewCycle()
    }

    private fun beginNewCycle() {
        cancelScheduledTask()
        config = TypeLoopSettings.load(this)
        automaticCycle.start(
            count = config.chunksPerCycle,
            minLength = config.minChunkLength,
            maxLength = config.maxChunkLength
        )
        activateCycle()
    }

    private fun activateCycle() {
        characterIndex = 0
        expectedCursor = 0
        safeToDelete = true
        sessionState.transitionTo(TypingState.TYPING)
        setMessage("Typing a new random sequence…")
        updateUi()
        schedule(typingDelay) { typeNextCharacter() }
    }

    private fun typeNextCharacter() {
        if (state != TypingState.TYPING) return
        if (!canSafelyEditCurrentField()) {
            abortWithoutDeleting("The active text field is unavailable. Automation stopped safely.")
            return
        }
        if (characterIndex >= automaticCycle.text.length) {
            beginErase(continueRepeating = true, causedByStop = false)
            return
        }

        val character = automaticCycle.text[characterIndex]
        val connection = currentInputConnection ?: run {
            abortWithoutDeleting("Input connection lost. Draft left untouched.")
            return
        }

        // Expected cursor is advanced before commitText because selection callbacks can
        // arrive as part of the editor update.
        expectedCursor += 1
        if (!connection.commitText(character.toString(), 1)) {
            expectedCursor -= 1
            abortWithoutDeleting("The active app rejected the text update. Automation stopped.")
            return
        }

        characterIndex += 1
        automaticCycle.recordTyped(character, isLastCharacter = characterIndex >= automaticCycle.text.length)
        updateUi()
        schedule(typingDelay) { typeNextCharacter() }
    }

    private fun beginErase(continueRepeating: Boolean, causedByStop: Boolean) {
        cancelScheduledTask()
        continueAfterErase = continueRepeating
        eraseAfterStop = causedByStop
        sessionState.transitionTo(TypingState.ERASING)
        setMessage(if (causedByStop) "Stopping: erasing TypeLoop's own text…" else "Cycle complete: erasing text…")
        updateUi()
        schedule(eraseDelay) { eraseNextCharacter() }
    }

    private fun eraseNextCharacter() {
        if (state != TypingState.ERASING) return
        if (!canSafelyEditCurrentField()) {
            abortWithoutDeleting("The cursor or input field changed. Remaining text was left untouched.")
            return
        }
        if (insertedCharacters <= 0) {
            if (!isCurrentFieldEmpty()) {
                abortWithoutDeleting("Cycle text could not be verified as cleared. Automation stopped safely.")
                return
            }
            finishErase()
            return
        }

        val connection = currentInputConnection ?: run {
            abortWithoutDeleting("Input connection lost during erase. Remaining text was left untouched.")
            return
        }

        expectedCursor = (expectedCursor - 1).coerceAtLeast(0)
        val deleted = connection.deleteSurroundingTextInCodePoints(1, 0) ||
            connection.deleteSurroundingText(1, 0)
        if (!deleted) {
            expectedCursor += 1
            abortWithoutDeleting("The text field rejected deletion. Automation stopped safely.")
            return
        }

        automaticCycle.recordErased()
        characterIndex = (characterIndex - 1).coerceAtLeast(0)
        updateUi()
        schedule(eraseDelay) { eraseNextCharacter() }
    }

    private fun finishErase() {
        val nextText = automaticCycle.finishErase(
            repeat = continueAfterErase && !eraseAfterStop,
            count = config.chunksPerCycle,
            minLength = config.minChunkLength,
            maxLength = config.maxChunkLength
        )
        expectedCursor = 0
        characterIndex = 0
        safeToDelete = false

        if (eraseAfterStop) {
            sessionState.transitionTo(TypingState.IDLE)
            eraseAfterStop = false
            setMessage("Stopped. TypeLoop's text has been erased; nothing was sent.")
            updateUi()
        } else if (nextText != null) {
            continueAfterErase = false
            activateCycle()
        } else {
            sessionState.transitionTo(TypingState.IDLE)
            setMessage("Finished. The generated draft has been erased; nothing was sent.")
            updateUi()
        }
    }

    private fun togglePauseResume() {
        when (state) {
            TypingState.TYPING, TypingState.ERASING -> {
                cancelScheduledTask()
                sessionState.pause()
                setMessage("Paused. The current draft is still in the text field.")
                updateUi()
            }
            TypingState.PAUSED -> {
                if (!canSafelyEditCurrentField()) {
                    abortWithoutDeleting("The input field changed. Draft left untouched.")
                    return
                }
                val resumedState = sessionState.resume() ?: return
                setMessage(if (resumedState == TypingState.TYPING) "Resumed typing…" else "Resumed erasing…")
                updateUi()
                schedule(if (resumedState == TypingState.TYPING) typingDelay else eraseDelay) {
                    if (state == TypingState.TYPING) typeNextCharacter() else eraseNextCharacter()
                }
            }
            TypingState.IDLE -> setMessage("Nothing is running.")
        }
    }

    private fun stopSessionAndErase() {
        cancelScheduledTask()
        if (state == TypingState.IDLE || insertedCharacters == 0) {
            sessionState.transitionTo(TypingState.IDLE)
            setMessage("Stopped. No text was sent.")
            updateUi()
            return
        }
        if (!canSafelyEditCurrentField()) {
            abortWithoutDeleting("Stopped. Cursor changed, so the current draft was left untouched.")
            return
        }
        beginErase(continueRepeating = false, causedByStop = true)
    }

    private fun canSafelyEditCurrentField(): Boolean {
        if (!isSupportedTextField() || currentInputConnection == null || !safeToDelete) return false
        val connection = currentInputConnection ?: return false
        val before = connection.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val after = connection.getTextAfterCursor(1, 0)?.toString().orEmpty()
        // The automation started with an empty field and always keeps the cursor at its end.
        // Any text after the cursor means the user/editor moved the cursor or changed the field.
        val cursorMatchesTrackedText = if (insertedCharacters == 0) {
            before.isEmpty()
        } else {
            before.isNotEmpty()
        }
        return after.isEmpty() && cursorMatchesTrackedText
    }

    private fun isCurrentFieldEmpty(): Boolean {
        val connection = currentInputConnection ?: return false
        val before = connection.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val after = connection.getTextAfterCursor(1, 0)?.toString().orEmpty()
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        return before.isEmpty() && after.isEmpty() && selected.isEmpty()
    }

    private fun isSupportedTextField(): Boolean {
        val info = currentInputEditorInfo ?: return false
        return EditorFieldPolicy.isSupported(info.inputType, info.imeOptions)
    }

    private fun abortWithoutDeleting(message: String) {
        cancelScheduledTask()
        safeToDelete = false
        sessionState.transitionTo(TypingState.IDLE)
        continueAfterErase = false
        eraseAfterStop = false
        setMessage(message)
        updateUi()
    }

    private fun setMessage(message: String) {
        lastMessage = message
        keyboardPanel?.setMessage(message)
    }

    private fun updateUi() {
        keyboardPanel?.render(
            state = state,
            completed = completedChunks,
            total = config.chunksPerCycle.coerceAtLeast(1),
            inserted = insertedCharacters,
            length = automaticCycle.text.length,
            message = lastMessage
        )
    }

    private fun schedule(delayMs: Int, action: () -> Unit) {
        cancelScheduledTask()
        val task = Runnable {
            scheduledTask = null
            action()
        }
        scheduledTask = task
        handler.postDelayed(task, delayMs.toLong())
    }

    private fun cancelScheduledTask() {
        scheduledTask?.let(handler::removeCallbacks)
        scheduledTask = null
    }

    override fun onDestroy() {
        cancelScheduledTask()
        keyboardPanel?.setImeVisible(false)
        keyboardPanel = null
        super.onDestroy()
    }
}
