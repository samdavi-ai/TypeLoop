package com.typeloop.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TypeLoopCycleTest {
    @Test
    fun pauseAndResumeReturnToTypingOrErasingPhase() {
        val state = TypingSessionState()
        state.transitionTo(TypingState.TYPING)
        assertTrue(state.pause())
        assertEquals(TypingState.PAUSED, state.current)
        assertEquals(TypingState.TYPING, state.resume())

        state.transitionTo(TypingState.ERASING)
        assertTrue(state.pause())
        assertEquals(TypingState.ERASING, state.resume())
    }

    @Test
    fun stoppedSessionIsIdleAndCannotPause() {
        val state = TypingSessionState()
        state.transitionTo(TypingState.TYPING)
        state.transitionTo(TypingState.IDLE)

        assertEquals(TypingState.IDLE, state.current)
        assertTrue(!state.pause())
    }

    @Test
    fun defaultCycleCreatesExactlyFifteenRandomChunks() {
        val chunks = RandomTextGenerator.createChunks(15, 18, 22, Random(10))

        assertEquals(15, chunks.size)
        chunks.forEach { chunk ->
            assertTrue(chunk.length in 18..22)
            assertTrue(chunk.all { it in 'a'..'z' || it in '0'..'9' })
        }
    }

    @Test
    fun progressReachesFifteenAndDoesNotExceedIt() {
        val chunks = RandomTextGenerator.createChunks(15, 18, 22, Random(11))
        val text = chunks.joinToString(" ")
        val progress = CycleProgress().apply { start(15) }

        text.forEachIndexed { index, char ->
            progress.recordTyped(char, isLastCharacter = index == text.lastIndex)
        }

        assertEquals(15, progress.completedChunks)
        assertEquals(text.length, progress.insertedCharacters)
        progress.recordTyped('x', isLastCharacter = true)
        assertEquals(15, progress.completedChunks)
    }

    @Test
    fun completeGeneratedDraftCanBeErasedCharacterByCharacter() {
        val text = RandomTextGenerator.createCycleText(15, 18, 22, Random(12))
        val progress = CycleProgress().apply { start(15) }
        text.forEachIndexed { index, char ->
            progress.recordTyped(char, isLastCharacter = index == text.lastIndex)
        }

        repeat(text.length) { progress.recordErased() }

        assertEquals(0, progress.insertedCharacters)
    }

    @Test
    fun nextCycleUsesFreshRandomTextAndResetsProgress() {
        val first = RandomTextGenerator.createChunks(15, 18, 22, Random(13))
        val second = RandomTextGenerator.createChunks(15, 18, 22, Random(14))
        val progress = CycleProgress().apply { start(15) }
        first.joinToString(" ").forEachIndexed { index, char ->
            progress.recordTyped(char, isLastCharacter = index == first.joinToString(" ").lastIndex)
        }

        progress.start(15)

        assertNotEquals(first, second)
        assertEquals(0, progress.completedChunks)
        assertEquals(0, progress.insertedCharacters)
    }

    @Test
    fun threeConsecutiveCyclesTypeFifteenChunksEraseFullyAndUseFreshText() {
        val cycle = AutomaticCycle()
        val generatedCycles = mutableListOf<String>()
        var text = cycle.start(15, 18, 22, Random(21))

        repeat(3) { cycleIndex ->
            generatedCycles += text
            assertEquals(15, text.split(' ').size)
            text.forEachIndexed { index, character ->
                cycle.recordTyped(character, isLastCharacter = index == text.lastIndex)
            }
            assertEquals(15, cycle.completedChunks)
            assertEquals(text.length, cycle.insertedCharacters)

            repeat(text.length) { cycle.recordErased() }
            assertEquals(0, cycle.insertedCharacters)

            val nextText = cycle.finishErase(
                repeat = cycleIndex < 2,
                count = 15,
                minLength = 18,
                maxLength = 22,
                random = Random(22 + cycleIndex)
            )
            if (cycleIndex < 2) {
                assertEquals(0, cycle.completedChunks)
                text = requireNotNull(nextText)
            } else {
                assertEquals(null, nextText)
                assertEquals("", cycle.text)
            }
        }

        assertEquals(3, generatedCycles.toSet().size)
    }

    @Test
    fun nextCycleCannotStartUntilEveryPreviousCharacterIsErased() {
        val cycle = AutomaticCycle()
        val firstText = cycle.start(15, 18, 22, Random(31))
        firstText.forEachIndexed { index, character ->
            cycle.recordTyped(character, isLastCharacter = index == firstText.lastIndex)
        }

        try {
            cycle.finishErase(true, 15, 18, 22, Random(32))
            throw AssertionError("A new cycle started before the previous text was erased")
        } catch (_: IllegalStateException) {
            // The production cycle runner rejects overlapping drafts.
        }
    }
}
