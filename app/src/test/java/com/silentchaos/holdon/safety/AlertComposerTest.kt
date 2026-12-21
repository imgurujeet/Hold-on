package com.silentchaos.holdon.safety

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertComposerTest {

    private val full = AlertComposer.AlertInput(
        displayName = "Gurujeet",
        reason = CheckInReason.LEFT_SAFE_AREA,
        locationText = "28.613900, 77.209000",
        locationLink = "https://maps.google.com/?q=28.613900,77.209000",
        timeText = "22 Dec 2026, 23:14"
    )

    @Test
    fun aFullAlertNamesThePersonTheTimeAndThePlace() {
        val message = AlertComposer.compose(full)
        assertTrue(message.contains("SMART SAFETY ALERT"))
        assertTrue(message.contains("Gurujeet"))
        assertTrue(message.contains("28.613900, 77.209000"))
        assertTrue(message.contains("https://maps.google.com/?q=28.613900,77.209000"))
        assertTrue(message.contains("22 Dec 2026, 23:14"))
        assertTrue(message.contains("Sent by HoldOn."))
    }

    @Test
    fun withoutALocationItSaysSoRatherThanGuessing() {
        val message = AlertComposer.compose(full.copy(locationText = "", locationLink = ""))
        assertTrue(message.contains("Location: not available."))
        assertFalse(message.contains("maps.google.com"))
        assertFalse(message.contains("Last known location"))
    }

    @Test
    fun aLinkIsNeverIncludedWithoutALocation() {
        // Sharing switched off: link cleared, text cleared, no stray URL.
        val message = AlertComposer.compose(full.copy(locationText = "", locationLink = "ignored"))
        assertFalse(message.contains("ignored"))
    }

    @Test
    fun withoutANameItDoesNotInventOne() {
        val message = AlertComposer.compose(full.copy(displayName = ""))
        assertTrue(message.contains("Someone who added you as their trusted contact"))
        assertFalse(message.contains("null"))
    }

    @Test
    fun aTestAlertCannotBeMistakenForARealOne() {
        val message = AlertComposer.compose(full.copy(isTest = true))
        assertTrue(message.contains("SMART SAFETY TEST"))
        assertTrue(message.contains("No help is needed"))
        assertFalse(message.contains("has not answered"))
    }

    @Test
    fun aUserTriggeredAlertSaysTheyAskedForHelp() {
        val message = AlertComposer.compose(full.copy(userTriggered = true))
        assertTrue(message.contains("has asked for help"))
        assertFalse(message.contains("has not answered"))
    }

    @Test
    fun aMissedCheckInExplainsWhyItWasRaised() {
        val message = AlertComposer.compose(full)
        assertTrue(message.contains("has not answered a safety check-in"))
        assertTrue(message.contains("Why: you've left a safe place."))
    }

    @Test
    fun aManualReasonAddsNoWhyLine() {
        val message = AlertComposer.compose(full.copy(reason = CheckInReason.MANUAL_TEST))
        assertFalse(message.contains("Why:"))
    }

    @Test
    fun everyReasonProducesAReadableMessage() {
        for (reason in CheckInReason.entries) {
            val message = AlertComposer.compose(full.copy(reason = reason))
            assertTrue(reason.name, message.isNotBlank())
            assertFalse(reason.name, message.contains("  "))
        }
    }

    @Test
    fun aRealAlertStaysNearOneOrTwoSmsParts() {
        val message = AlertComposer.compose(full)
        assertTrue("was ${message.length}", message.length <= AlertComposer.SOFT_LIMIT)
    }

    @Test
    fun theSummaryNeverClaimsDeliveryItCannotKnow() {
        val contacts = listOf(TrustedContact("1", "Mum", "+911234567890"))
        val handed = AlertComposer.summary(contacts, DeliveryState.HANDED_OFF)
        assertTrue(handed.contains("handed to your messaging app"))
        assertFalse(handed.contains("delivered"))
        assertFalse(handed.contains("sent to Mum"))
    }

    @Test
    fun theSummaryExplainsWhyNothingCouldBeSent() {
        assertTrue(
            AlertComposer.summary(emptyList(), DeliveryState.IMPOSSIBLE)
                .contains("No trusted contact")
        )
    }
}
