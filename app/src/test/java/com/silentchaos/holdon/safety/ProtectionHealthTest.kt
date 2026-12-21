package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionHealthTest {

    /** Everything granted, two contacts, monitor running, just checked. */
    private fun healthy(now: Long = 1_000_000L) = HealthInput(
        masterEnabled = true,
        setupComplete = true,
        coarseLocation = true,
        preciseLocation = true,
        backgroundLocation = true,
        locationServicesOn = true,
        notifications = true,
        batteryUnrestricted = true,
        exactAlarmsAllowed = true,
        guardianEnabled = true,
        safePlaceCount = 1,
        trustedContactCount = 2,
        hasMessagingPath = true,
        monitoringRunning = true,
        lastActivityAt = now - 60_000L,
        now = now
    )

    private fun statusOf(report: HealthReport, area: HealthArea) =
        report.items.first { it.area == area }.status

    @Test
    fun aFullyConfiguredSystemIsReady() {
        val report = ProtectionHealth.evaluate(healthy())
        assertEquals(HealthStatus.READY, report.overall)
        assertTrue(report.blocking.isEmpty())
    }

    @Test
    fun theMasterSwitchBeingOffIsNotAFault() {
        val report = ProtectionHealth.evaluate(healthy().copy(masterEnabled = false))
        assertEquals(HealthStatus.NOT_CONFIGURED, report.overall)
    }

    // ---- The rule that matters: never claim READY when it isn't ----

    @Test
    fun noCriticalAreaCanBeBrokenWhileOverallIsReady() {
        val breakers: List<Pair<String, HealthInput>> = listOf(
            "no location permission" to healthy().copy(coarseLocation = false, preciseLocation = false),
            "device location off" to healthy().copy(locationServicesOn = false),
            "notifications blocked" to healthy().copy(notifications = false),
            "no trusted contacts" to healthy().copy(trustedContactCount = 0),
            "no messaging path" to healthy().copy(hasMessagingPath = false)
        )
        for ((reason, input) in breakers) {
            assertNotEquals(reason, HealthStatus.READY, ProtectionHealth.evaluate(input).overall)
        }
    }

    @Test
    fun aMissingPermissionOutranksAMissingContact() {
        val report = ProtectionHealth.evaluate(
            healthy().copy(notifications = false, trustedContactCount = 0)
        )
        // Permissions first: it's the thing the user can fix in one tap.
        assertEquals(HealthStatus.PERMISSION_REQUIRED, report.overall)
    }

    @Test
    fun locationSwitchedOffOnThePhoneReadsAsOffline() {
        val report = ProtectionHealth.evaluate(healthy().copy(locationServicesOn = false))
        assertEquals(HealthStatus.OFFLINE, report.overall)
        assertEquals(HealthStatus.OFFLINE, statusOf(report, HealthArea.LOCATION_SERVICES))
    }

    // ---- Individual areas ----

    @Test
    fun approximateLocationIsLimitedNotBroken() {
        val report = ProtectionHealth.evaluate(
            healthy().copy(preciseLocation = false, coarseLocation = true)
        )
        assertEquals(HealthStatus.LIMITED, report.overall)
        assertEquals(HealthStatus.LIMITED, statusOf(report, HealthArea.LOCATION))
    }

    @Test
    fun missingBackgroundLocationLimitsButDoesNotBlock() {
        // With nothing relying on it -- Night Guardian off -- "only while the
        // app is open" costs a convenience, not a promise.
        val report = ProtectionHealth.evaluate(
            healthy().copy(backgroundLocation = false, guardianEnabled = false)
        )
        assertEquals(HealthStatus.LIMITED, report.overall)
        assertTrue(report.blocking.isEmpty())
    }

    @Test
    fun backgroundLocationNeedsForegroundLocationFirst() {
        val report = ProtectionHealth.evaluate(
            healthy().copy(coarseLocation = false, preciseLocation = false, backgroundLocation = false)
        )
        assertEquals(
            HealthStatus.PERMISSION_REQUIRED,
            statusOf(report, HealthArea.BACKGROUND_LOCATION)
        )
    }

    @Test
    fun oneContactIsLimitedAndNoneIsNotConfigured() {
        assertEquals(
            HealthStatus.LIMITED,
            statusOf(ProtectionHealth.evaluate(healthy().copy(trustedContactCount = 1)),
                HealthArea.TRUSTED_CONTACTS)
        )
        assertEquals(
            HealthStatus.NOT_CONFIGURED,
            statusOf(ProtectionHealth.evaluate(healthy().copy(trustedContactCount = 0)),
                HealthArea.TRUSTED_CONTACTS)
        )
    }

    @Test
    fun guardianOnWithNowhereSavedSaysItWillNeverAsk() {
        // The quiet failure this is here to prevent: Night Guardian switched
        // on, no safe place saved, so every rule refuses and it never fires --
        // while the screen looks perfectly healthy.
        val report = ProtectionHealth.evaluate(healthy().copy(safePlaceCount = 0))
        assertEquals(HealthStatus.LIMITED, statusOf(report, HealthArea.NIGHT_GUARDIAN))
        assertNotEquals(HealthStatus.READY, report.overall)
    }

    @Test
    fun guardianOnWithoutBackgroundLocationIsAPermissionProblemNotAShrug() {
        // Without "all the time", the alarm wakes, cannot read a fix, and goes
        // back to sleep -- every night, in silence.
        val report = ProtectionHealth.evaluate(healthy().copy(backgroundLocation = false))
        assertEquals(
            HealthStatus.PERMISSION_REQUIRED,
            statusOf(report, HealthArea.BACKGROUND_LOCATION)
        )
    }

    @Test
    fun guardianOffIsNotAFault() {
        val report = ProtectionHealth.evaluate(healthy().copy(guardianEnabled = false))
        assertEquals(HealthStatus.NOT_CONFIGURED, statusOf(report, HealthArea.NIGHT_GUARDIAN))
        assertTrue(report.blocking.isEmpty())
    }

    @Test
    fun losingExactAlarmsLimitsButDoesNotBlock() {
        val report = ProtectionHealth.evaluate(healthy().copy(exactAlarmsAllowed = false))
        assertEquals(HealthStatus.LIMITED, report.overall)
        assertEquals(HealthStatus.LIMITED, statusOf(report, HealthArea.ALARMS))
        assertTrue(report.blocking.isEmpty())
    }

    @Test
    fun theMasterSwitchIsNeverShownAsSomethingToFix() {
        // Its own card already says "off" — repeating it as a warning is noise.
        val report = ProtectionHealth.evaluate(healthy().copy(masterEnabled = false))
        assertTrue(report.blocking.none { it.area == HealthArea.MASTER_SWITCH })
    }

    @Test
    fun batteryOptimisationIsAWarningNotABlocker() {
        val report = ProtectionHealth.evaluate(healthy().copy(batteryUnrestricted = false))
        assertEquals(HealthStatus.LIMITED, report.overall)
        assertFalse(report.blocking.any { it.area == HealthArea.BATTERY })
    }

    @Test
    fun aStaleLastCheckIsFlagged() {
        val now = 10_000_000L
        val stale = healthy(now).copy(lastActivityAt = now - ProtectionHealth.STALE_ACTIVITY_MS - 1)
        assertEquals(HealthStatus.LIMITED, statusOf(ProtectionHealth.evaluate(stale), HealthArea.LAST_ACTIVITY))
    }

    @Test
    fun monitoringIsNotBlamedWhileSmartSafetyIsOff() {
        val report = ProtectionHealth.evaluate(
            healthy().copy(masterEnabled = false, monitoringRunning = false)
        )
        assertEquals(HealthStatus.NOT_CONFIGURED, statusOf(report, HealthArea.MONITORING))
    }

    @Test
    fun anIdleMonitorIsHealthyBecauseItOnlyRunsForACheckIn() {
        // The monitor is a foreground service that runs while a check-in is
        // open and at no other time. Idle is the normal state, so it must not
        // read as something to fix, and it must not hold the overall verdict
        // below READY.
        val report = ProtectionHealth.evaluate(healthy().copy(monitoringRunning = false))
        assertEquals(HealthStatus.READY, statusOf(report, HealthArea.MONITORING))
        assertEquals(HealthStatus.READY, report.overall)
        assertTrue(report.blocking.isEmpty())
    }

    @Test
    fun everyAreaIsReportedExactlyOnce() {
        val report = ProtectionHealth.evaluate(healthy())
        assertEquals(HealthArea.entries.size, report.items.size)
        assertEquals(HealthArea.entries.toSet(), report.items.map { it.area }.toSet())
    }

    @Test
    fun everyBlockingItemTellsTheUserWhatToDo() {
        val broken = HealthInput(masterEnabled = true, now = 1_000L)
        val report = ProtectionHealth.evaluate(broken)
        assertTrue(report.blocking.isNotEmpty())
        assertTrue(report.blocking.all { !it.detail.isBlank() })
    }
}
