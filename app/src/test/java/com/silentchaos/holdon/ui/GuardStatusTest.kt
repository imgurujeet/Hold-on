package com.silentchaos.holdon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The home screen's two lines of copy. The rule being defended here is simple:
 * the screen may never read as though something is watching when nothing is.
 */
class GuardStatusTest {

    private fun all(): List<GuardStatus> =
        ProtectionModeUI.entries.flatMap { mode ->
            listOf(true, false).flatMap { armed ->
                listOf(true, false).map { charging ->
                    GuardCopy.describe(mode, armed, charging)
                }
            }
        }

    @Test
    fun onlyAnArmedGuardSaysItIsWatching() {
        ProtectionModeUI.entries.forEach { mode ->
            listOf(true, false).forEach { charging ->
                val idle = GuardCopy.describe(mode, armed = false, charging = charging)
                assertFalse(
                    "$mode (charging=$charging) claims to be watching while disarmed",
                    idle.headline.startsWith("Watching")
                )
                val armed = GuardCopy.describe(mode, armed = true, charging = charging)
                assertTrue(
                    "$mode (charging=$charging) does not say it is watching while armed",
                    armed.headline.startsWith("Watching")
                )
            }
        }
    }

    @Test
    fun chargerModeAsksForAChargerWhenThereIsNone() {
        val status = GuardCopy.describe(
            ProtectionModeUI.CHARGER, armed = false, charging = false
        )
        assertEquals("Not watching", status.headline)
        assertTrue(status.support.contains("Plug in a charger"))
    }

    @Test
    fun pocketModeAsksForTheChargerToComeOut() {
        val status = GuardCopy.describe(
            ProtectionModeUI.PICKPOCKET, armed = false, charging = true
        )
        assertTrue(status.support.contains("Unplug the charger"))
    }

    @Test
    fun everyStateSaysSomethingAndKeepsTheHeadlineShort() {
        all().forEach { status ->
            assertTrue(status.headline.isNotBlank())
            assertTrue(status.support.isNotBlank())
            assertTrue(
                "Headline too long to read at a glance: ${status.headline}",
                status.headline.length <= 24
            )
        }
    }
}
