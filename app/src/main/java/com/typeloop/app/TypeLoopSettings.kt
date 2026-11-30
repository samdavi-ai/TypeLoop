package com.typeloop.app

import android.content.Context

/** User-adjustable settings shared by the dashboard and the keyboard service. */
data class TypeLoopConfig(
    val chunksPerCycle: Int = 15,
    val typingDelayMs: Int = 300,
    val eraseDelayMs: Int = 150,
    val minChunkLength: Int = 18,
    val maxChunkLength: Int = 22,
    val repeat: Boolean = true
)

object TypeLoopSettings {
    private const val PREFS = "typeloop_settings"
    private const val KEY_CHUNKS = "chunks_per_cycle"
    private const val KEY_TYPING_DELAY = "typing_delay_ms"
    private const val KEY_ERASE_DELAY = "erase_delay_ms"
    private const val KEY_MIN_LENGTH = "min_chunk_length"
    private const val KEY_MAX_LENGTH = "max_chunk_length"
    private const val KEY_REPEAT = "repeat"
    private const val KEY_CHUNKS_EXPLICIT = "chunks_per_cycle_explicit"

    fun load(context: Context): TypeLoopConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedChunks = prefs.getInt(KEY_CHUNKS, DEFAULT_CHUNKS_PER_CYCLE)
        // Older builds did not record whether the saved value was user-selected.
        // Migrate the known old default once, while retaining other custom values.
        val chunks = migrateChunkLimit(
            storedValue = storedChunks,
            hasStoredValue = prefs.contains(KEY_CHUNKS),
            explicitlyConfigured = prefs.getBoolean(KEY_CHUNKS_EXPLICIT, false)
        )
        if (prefs.contains(KEY_CHUNKS) && chunks != storedChunks) {
            prefs.edit()
                .putInt(KEY_CHUNKS, chunks)
                .putBoolean(KEY_CHUNKS_EXPLICIT, true)
                .apply()
        }
        val minLength = prefs.getInt(KEY_MIN_LENGTH, 18).coerceIn(4, 60)
        val maxLength = prefs.getInt(KEY_MAX_LENGTH, 22).coerceIn(minLength, 80)
        return TypeLoopConfig(
            chunksPerCycle = chunks.coerceIn(1, MAX_CHUNKS_PER_CYCLE),
            typingDelayMs = prefs.getInt(KEY_TYPING_DELAY, 300).coerceIn(100, 2000),
            eraseDelayMs = prefs.getInt(KEY_ERASE_DELAY, 150).coerceIn(50, 1000),
            minChunkLength = minLength,
            maxChunkLength = maxLength,
            repeat = true
        )
    }

    fun save(context: Context, config: TypeLoopConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CHUNKS, config.chunksPerCycle.coerceIn(1, 500))
            .putBoolean(KEY_CHUNKS_EXPLICIT, true)
            .putInt(KEY_TYPING_DELAY, config.typingDelayMs.coerceIn(100, 2000))
            .putInt(KEY_ERASE_DELAY, config.eraseDelayMs.coerceIn(50, 1000))
            .putInt(KEY_MIN_LENGTH, config.minChunkLength.coerceIn(4, 60))
            .putInt(KEY_MAX_LENGTH, config.maxChunkLength.coerceIn(config.minChunkLength.coerceIn(4, 60), 80))
            .putBoolean(KEY_REPEAT, true)
            .apply()
    }

    internal fun migrateChunkLimit(
        storedValue: Int,
        hasStoredValue: Boolean,
        explicitlyConfigured: Boolean
    ): Int = if (
        hasStoredValue && storedValue == LEGACY_DEFAULT_CHUNKS_PER_CYCLE && !explicitlyConfigured
    ) DEFAULT_CHUNKS_PER_CYCLE else storedValue

    private const val DEFAULT_CHUNKS_PER_CYCLE = 15
    private const val LEGACY_DEFAULT_CHUNKS_PER_CYCLE = 150
    private const val MAX_CHUNKS_PER_CYCLE = 500
}
