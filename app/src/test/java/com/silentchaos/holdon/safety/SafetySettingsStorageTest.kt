package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A tripwire, not a feature test.
 *
 * `SafetyRepository.update()` copies each setting into DataStore **by hand**.
 * A field added to [SafetySettings] and to its reader, but forgotten in that
 * writer, compiles cleanly, passes every other test, and then behaves on the
 * phone exactly like a switch that refuses to stay on: you tap it, the new
 * value is computed, only the old keys are written, the flow re-emits the old
 * value and the switch snaps back. That shipped once already.
 *
 * So the count is pinned here. If this fails, the fix is not to change the
 * number first -- it is to open `update()` and make sure the new field is
 * written there, and read back in `Preferences.read()`.
 */
class SafetySettingsStorageTest {

    @Test
    fun everySettingHasSomewhereToBeSaved() {
        val fields = SafetySettings::class.java.declaredFields
            .count { !it.isSynthetic && !it.name.contains('$') }

        assertEquals(
            "SafetySettings has gained or lost a field. SafetyRepository.update() writes " +
                    "each one by hand: add it there and in read() before changing this " +
                    "number. A field that is never written looks exactly like a setting " +
                    "that won't stay on.",
            13,
            fields
        )
    }
}
