package com.silentchaos.holdon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun onlyAnArmedGuardSaysItIsOnGuard() {
        ProtectionModeUI.entries.forEach { mode ->
            listOf(true, false).forEach { charging ->
                val idle = GuardCopy.describe(mode, armed = false, charging = charging)
                assertNotEquals(
                    "$mode (charging=$charging) claims to be on guard while disarmed",
                    GuardCopy.ON_GUARD,
                    idle.headline
                )
                val armed = GuardCopy.describe(mode, armed = true, charging = charging)
                assertEquals(
                    "$mode (charging=$charging) does not say it is on guard while armed",
                    GuardCopy.ON_GUARD,
                    armed.headline
                )
            }
        }
    }

    @Test
    fun chargerModeAsksForAChargerWhenThereIsNone() {
        val status = GuardCopy.describe(
            ProtectionModeUI.CHARGER, armed = false, charging = false
        )
        assertEquals("Needs a charger", status.headline)
        assertTrue(status.support.contains("Plug one in"))
    }

    @Test
    fun pocketModeAsksForTheChargerToComeOut() {
        val status = GuardCopy.describe(
            ProtectionModeUI.PICKPOCKET, armed = false, charging = true
        )
        assertEquals("Unplug first", status.headline)
        assertTrue(status.support.contains("needs the phone loose"))
    }

    @Test
    fun smartSafetyOnlyClaimsCoverWhileACheckInIsOpen() {
        listOf(true, false).forEach { enabled ->
            listOf(0, 1, 3).forEach { blocking ->
                listOf(true, false).forEach { limited ->
                    val idle = GuardCopy.describeSafety(enabled, false, blocking, limited)
                    assertNotEquals(
                        "Smart Safety claims to be looking out with no check-in open",
                        GuardCopy.LOOKING_OUT,
                        idle.headline
                    )
                }
            }
        }

        val live = GuardCopy.describeSafety(
            enabled = true, checkInOpen = true, blockingCount = 0, limited = false
        )
        assertEquals(GuardCopy.LOOKING_OUT, live.headline)
    }

    @Test
    fun aRunningMonitorStillCannotClaimCoverWithNobodyToAlert() {
        // Monitoring is running, but something critical is missing -- most
        // often no trusted contact. An alert would have nowhere to go, and the
        // screen has to say so rather than look reassuring.
        val status = GuardCopy.describeSafety(
            enabled = true, checkInOpen = true, blockingCount = 1, limited = false
        )
        assertEquals("Can't alert anyone", status.headline)
        assertTrue(status.support.startsWith("One thing"))

        val several = GuardCopy.describeSafety(
            enabled = true, checkInOpen = true, blockingCount = 3, limited = false
        )
        assertTrue(several.support.startsWith("3 things"))
    }

    @Test
    fun beingArmedIsNotTheSameAsRunning() {
        // Nothing of Smart Safety runs in the background: the monitor starts
        // when a check-in opens. The screen has to say that plainly rather
        // than imply someone is watching a feed.
        val armed = GuardCopy.describeSafety(
            enabled = true, checkInOpen = false, blockingCount = 0, limited = false
        )
        assertEquals("Armed and waiting", armed.headline)
        assertTrue(armed.support.contains("wakes up"))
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
