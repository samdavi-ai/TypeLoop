package com.typeloop.app

import kotlin.random.Random

/** Tracks completed chunks and inserted characters for one generated cycle. */
internal class CycleProgress {
    var completedChunks: Int = 0
        private set
    var insertedCharacters: Int = 0
        private set

    fun start(totalChunks: Int) {
        require(totalChunks >= 1)
        total = totalChunks
        completedChunks = 0
        insertedCharacters = 0
    }

    fun recordTyped(character: Char, isLastCharacter: Boolean) {
        if (character == ' ' || isLastCharacter) {
            completedChunks = (completedChunks + 1).coerceAtMost(total)
        }
        insertedCharacters++
    }

    fun recordErased() {
        insertedCharacters = (insertedCharacters - 1).coerceAtLeast(0)
    }

    fun reset() {
        completedChunks = 0
        insertedCharacters = 0
        total = 1
    }

    private var total: Int = 1
}

/** Owns one cycle at a time and only starts its successor after a complete erase. */
internal class AutomaticCycle {
    private val progress = CycleProgress()
    var text: String = ""
        private set
    val completedChunks: Int get() = progress.completedChunks
    val insertedCharacters: Int get() = progress.insertedCharacters

    fun reset() {
        text = ""
        progress.reset()
    }

    fun start(
        count: Int,
        minLength: Int,
        maxLength: Int,
        random: Random = Random.Default
    ): String {
        check(insertedCharacters == 0) { "The previous cycle must be erased before starting another." }
        text = RandomTextGenerator.createCycleText(count, minLength, maxLength, random)
        progress.start(count)
        return text
    }

    fun recordTyped(character: Char, isLastCharacter: Boolean) {
        progress.recordTyped(character, isLastCharacter)
    }

    fun recordErased() = progress.recordErased()

    /** Returns fresh text only when repeat is enabled and the prior draft is fully erased. */
    fun finishErase(
        repeat: Boolean,
        count: Int,
        minLength: Int,
        maxLength: Int,
        random: Random = Random.Default
    ): String? {
        check(insertedCharacters == 0) { "Cannot start a new cycle while old text remains." }
        text = ""
        progress.reset()
        return if (repeat) start(count, minLength, maxLength, random) else null
    }
}

/** Creates fresh, non-linguistic text chunks using lowercase ASCII letters and digits. */
object RandomTextGenerator {
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"

    fun createChunks(
        count: Int,
        minLength: Int = 18,
        maxLength: Int = 22,
        random: Random = Random.Default
    ): List<String> {
        require(count >= 1) { "count must be at least 1" }
        require(minLength >= 1) { "minLength must be at least 1" }
        require(maxLength >= minLength) { "maxLength must be greater than or equal to minLength" }

        return List(count) {
            val length = random.nextInt(minLength, maxLength + 1)
            buildString(length) {
                repeat(length) {
                    append(ALPHABET[random.nextInt(ALPHABET.length)])
                }
            }
        }
    }

    fun createCycleText(
        count: Int,
        minLength: Int = 18,
        maxLength: Int = 22,
        random: Random = Random.Default
    ): String = createChunks(count, minLength, maxLength, random).joinToString(" ")
}
