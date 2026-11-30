package com.typeloop.app

internal enum class TypingState { IDLE, TYPING, PAUSED, ERASING }

/** Small state holder shared by the IME and unit tests for session controls. */
internal class TypingSessionState {
    var current: TypingState = TypingState.IDLE
        private set
    private var pausedFrom: TypingState = TypingState.TYPING

    fun transitionTo(next: TypingState) {
        current = next
    }

    fun pause(): Boolean {
        if (current != TypingState.TYPING && current != TypingState.ERASING) return false
        pausedFrom = current
        current = TypingState.PAUSED
        return true
    }

    fun resume(): TypingState? {
        if (current != TypingState.PAUSED) return null
        current = pausedFrom
        return current
    }
}
