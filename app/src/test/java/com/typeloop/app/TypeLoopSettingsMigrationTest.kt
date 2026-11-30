package com.typeloop.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TypeLoopSettingsMigrationTest {
    @Test
    fun legacySavedDefault150MigratesTo15() {
        assertEquals(
            15,
            TypeLoopSettings.migrateChunkLimit(
                storedValue = 150,
                hasStoredValue = true,
                explicitlyConfigured = false
            )
        )
    }

    @Test
    fun explicitCustom150IsPreserved() {
        assertEquals(
            150,
            TypeLoopSettings.migrateChunkLimit(
                storedValue = 150,
                hasStoredValue = true,
                explicitlyConfigured = true
            )
        )
    }

    @Test
    fun otherCustomLimitsArePreserved() {
        assertEquals(
            27,
            TypeLoopSettings.migrateChunkLimit(
                storedValue = 27,
                hasStoredValue = true,
                explicitlyConfigured = false
            )
        )
    }
}
