package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule this file exists to hold: never imply an alert went out, and never
 * point someone at a way of sending it that this phone does not have.
 */
class AlertDeliveryTest {

    @Test
    fun aSimWithServiceMeansATextCanGo() {
        assertEquals(
            AlertDelivery.Path.SMS,
            AlertDelivery.pathFor(hasSim = true, hasService = true, hasInternet = true)
        )
    }

    @Test
    fun noSimButOnlineMeansAnotherAppHasToCarryIt() {
        // The case that would otherwise fail silently: the app cheerfully
        // offers "send the text" on a phone that physically cannot.
        assertEquals(
            AlertDelivery.Path.SHARE_ONLY,
            AlertDelivery.pathFor(hasSim = false, hasService = false, hasInternet = true)
        )
    }

    @Test
    fun aSimWithNoServiceIsStillNoText() {
        assertEquals(
            AlertDelivery.Path.SHARE_ONLY,
            AlertDelivery.pathFor(hasSim = true, hasService = false, hasInternet = true)
        )
    }

    @Test
    fun nothingAtAllIsSaidPlainly() {
        assertEquals(
            AlertDelivery.Path.NONE,
            AlertDelivery.pathFor(hasSim = false, hasService = false, hasInternet = false)
        )
    }

    @Test
    fun everyHeadlineAdmitsItHasNotBeenSent() {
        // Asserting the presence of an honest statement, not the absence of
        // banned words: "nothing has been sent yet" is exactly the phrasing
        // wanted, and a blacklist flags it.
        val admissions = listOf(
            "has been sent yet",
            "can't go out",
            "nothing can leave this phone"
        )

        AlertDelivery.Path.entries.forEach { path ->
            val text = AlertDelivery.headline(path) + " " + AlertDelivery.detail(path, 1)
            assertTrue(
                "\"$text\" never says the alert has not gone out",
                admissions.any { text.contains(it, ignoreCase = true) }
            )
            assertFalse(
                "\"$text\" claims delivery",
                text.contains("delivered", ignoreCase = true) ||
                        text.contains("we sent", ignoreCase = true) ||
                        text.contains("alert sent", ignoreCase = true)
            )
        }
    }

    @Test
    fun withNoWayOutItSaysSoAndNamesTheAlternative() {
        val text = AlertDelivery.detail(AlertDelivery.Path.NONE, 2)
        assertTrue(text.contains("nothing can leave this phone"))
        // Emergency numbers are the real answer with no SIM, so say it.
        assertTrue(text.contains("emergency numbers", ignoreCase = true))
    }

    @Test
    fun itStopsNaggingOnceTheAlertHasBeenHandedOff() {
        val now = 1_000_000L
        val handed = PendingAlert("1", "m", composedAt = now, contactCount = 1, handedOffAt = now)
        assertFalse(AlertDelivery.shouldKeepRetrying(handed, now))
    }

    @Test
    fun itStopsNaggingAfterSixHours() {
        val now = 100_000_000L
        val fresh = PendingAlert("1", "m", composedAt = now - 60_000L, contactCount = 1)
        assertTrue(AlertDelivery.shouldKeepRetrying(fresh, now))

        val stale = PendingAlert("1", "m", composedAt = now - 7 * 60 * 60_000L, contactCount = 1)
        assertFalse(AlertDelivery.shouldKeepRetrying(stale, now))
    }

    @Test
    fun nothingPendingIsNothingToDo() {
        assertFalse(AlertDelivery.shouldKeepRetrying(null, 1L))
    }
}
