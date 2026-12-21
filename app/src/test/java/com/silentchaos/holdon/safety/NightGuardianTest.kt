package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Night Guardian decides, unprompted, whether to ask someone if they are all
 * right — and if they don't answer, their contacts are told where they are.
 * A rule that fires when it shouldn't gets the feature switched off, and a
 * feature switched off protects nobody. These tests are mostly about refusing.
 */
class NightGuardianTest {

    private val minute = 60_000L

    private fun out(
        minuteOfDay: Int = 23 * 60,
        now: Long = 10_000_000L
    ) = NightGuardian.Input(
        enabled = true,
        minuteOfDay = minuteOfDay,
        safePlaceCount = 1,
        insideSafePlace = false,
        checkInOpen = false,
        lastCheckInAt = 0L,
        now = now,
        checkEveryMinutes = 30
    )

    // ---- the window, which wraps midnight ----

    @Test
    fun anOvernightWindowCoversBothSidesOfMidnight() {
        val start = 21 * 60
        val end = 6 * 60
        assertTrue(NightGuardian.isWithinWindow(22 * 60, start, end))
        assertTrue(NightGuardian.isWithinWindow(2 * 60, start, end))
        assertTrue(NightGuardian.isWithinWindow(start, start, end))
        assertFalse(NightGuardian.isWithinWindow(end, start, end))
        assertFalse(NightGuardian.isWithinWindow(15 * 60, start, end))
    }

    @Test
    fun aDaytimeWindowDoesNotWrap() {
        assertTrue(NightGuardian.isWithinWindow(11 * 60, 9 * 60, 17 * 60))
        assertFalse(NightGuardian.isWithinWindow(20 * 60, 9 * 60, 17 * 60))
    }

    @Test
    fun anEmptyWindowIsNeverOpen() {
        assertFalse(NightGuardian.isWithinWindow(12 * 60, 9 * 60, 9 * 60))
    }

    // ---- the refusals ----

    @Test
    fun itNeverAsksWithoutALocationFix() {
        // Guessing is worse than silence: a check-in nobody can explain is the
        // fastest way to get the feature turned off.
        val decision = NightGuardian.decide(out().copy(insideSafePlace = null))
        assertTrue(decision is NightGuardian.Decision.Wait)
    }

    @Test
    fun itNeverAsksBeforeAnySafePlaceIsSaved() {
        // With nothing saved it cannot tell home from a strange street, so it
        // would fire every single night and be switched off within a week.
        val decision = NightGuardian.decide(out().copy(safePlaceCount = 0))
        assertTrue(decision is NightGuardian.Decision.Wait)
    }

    @Test
    fun itNeverAsksWhileYouAreSomewhereSafe() {
        val decision = NightGuardian.decide(out().copy(insideSafePlace = true))
        assertTrue(decision is NightGuardian.Decision.Wait)
    }

    @Test
    fun itNeverAsksTwiceOverTheSameCheckIn() {
        val decision = NightGuardian.decide(out().copy(checkInOpen = true))
        assertTrue(decision is NightGuardian.Decision.Wait)
    }

    @Test
    fun itNeverAsksOutsideTheHoursYouChose() {
        val decision = NightGuardian.decide(out(minuteOfDay = 14 * 60))
        assertTrue(decision is NightGuardian.Decision.Wait)
    }

    @Test
    fun itWaitsOutTheIntervalBetweenQuestions() {
        val now = 10_000_000L
        val justAsked = out(now = now).copy(lastCheckInAt = now - 5 * minute)
        assertTrue(NightGuardian.decide(justAsked) is NightGuardian.Decision.Wait)

        val longEnough = out(now = now).copy(lastCheckInAt = now - 31 * minute)
        assertTrue(NightGuardian.decide(longEnough) is NightGuardian.Decision.RaiseCheckIn)
    }

    @Test
    fun switchedOffMeansTheChainStops() {
        assertEquals(
            NightGuardian.Decision.Off,
            NightGuardian.decide(out().copy(enabled = false))
        )
    }

    // ---- not spamming ----

    @Test
    fun homeWifiIsEnoughToKnowYouAreHomeWithoutAnyFix() {
        // The case that would otherwise wake someone in their own bed: indoors
        // the fix is stale or missing, so the location rules can't say you're
        // home -- but the Wi-Fi can, and it costs nothing to read.
        val inBed = out().copy(insideSafePlace = null, onSafeNetwork = true)
        assertTrue(NightGuardian.decide(inBed) is NightGuardian.Decision.Wait)
    }

    @Test
    fun safeWifiBeatsAFixThatSaysOtherwise() {
        val drifted = out().copy(insideSafePlace = false, onSafeNetwork = true)
        assertTrue(NightGuardian.decide(drifted) is NightGuardian.Decision.Wait)
    }

    @Test
    fun eachAnswerBuysMoreQuiet() {
        val now = 10_000_000L
        // Answered nothing yet: the plain interval applies.
        assertEquals(30 * minute, NightGuardian.gapFor(out(now = now)))
        assertEquals(60 * minute, NightGuardian.gapFor(out(now = now).copy(answeredStreak = 1)))
        assertEquals(120 * minute, NightGuardian.gapFor(out(now = now).copy(answeredStreak = 2)))
        // Capped, so it can never drift into never asking again.
        assertEquals(120 * minute, NightGuardian.gapFor(out(now = now).copy(answeredStreak = 9)))
    }

    @Test
    fun afterOneAnswerItHoldsOffForLongerThanTheInterval() {
        val now = 10_000_000L
        val answeredOnce = out(now = now).copy(
            answeredStreak = 1,
            lastCheckInAt = now - 40 * minute   // past the 30 min interval...
        )
        // ...but not past the hour that the first answer bought.
        assertTrue(NightGuardian.decide(answeredOnce) is NightGuardian.Decision.Wait)

        val later = answeredOnce.copy(lastCheckInAt = now - 61 * minute)
        assertTrue(NightGuardian.decide(later) is NightGuardian.Decision.RaiseCheckIn)
    }

    @Test
    fun notTonightSilencesItUntilTheWindowEnds() {
        val now = 10_000_000L
        val muted = out(now = now).copy(mutedUntil = now + 60 * minute)
        assertTrue(NightGuardian.decide(muted) is NightGuardian.Decision.Wait)

        val expired = out(now = now).copy(mutedUntil = now - 1)
        assertTrue(NightGuardian.decide(expired) is NightGuardian.Decision.RaiseCheckIn)
    }

    @Test
    fun notTonightNeverOutlivesTheNightItWasAskedFor() {
        val now = 10_000_000L
        // 23:00, window ends 06:00 -> seven hours, not forever.
        val until = NightGuardian.mutedUntilWindowEnd(now, 23 * 60, 6 * 60)
        assertEquals(now + 7 * 60 * minute, until)
    }

    // ---- the one case where it does act ----

    @Test
    fun outAtNightAwayFromAnywhereSafeItAsks() {
        val decision = NightGuardian.decide(out())
        assertTrue(decision is NightGuardian.Decision.RaiseCheckIn)
        assertEquals(
            CheckInReason.LEFT_SAFE_AREA,
            (decision as NightGuardian.Decision.RaiseCheckIn).reason
        )
    }

    // ---- sleeping through the day ----

    @Test
    fun outsideTheWindowItSleepsUntilTheWindowOpens() {
        val now = 10_000_000L
        val afternoon = out(minuteOfDay = 15 * 60, now = now)   // window opens at 21:00
        val expected = now + 6 * 60 * minute
        assertEquals(expected, NightGuardian.nextCheckAt(afternoon))
    }

    @Test
    fun insideTheWindowItComesBackOnTheInterval() {
        val now = 10_000_000L
        assertEquals(now + 30 * minute, NightGuardian.nextCheckAt(out(now = now)))
    }

    // ---- geometry ----

    @Test
    fun aFixInsideTheRadiusCountsAsSafe() {
        val home = SafePlace("1", "Home", 28.6139, 77.2090, radiusMeters = 150)
        assertTrue(NightGuardian.insideAny(listOf(home), 28.6140, 77.2091))
        // Roughly 1.5 km north: well outside.
        assertFalse(NightGuardian.insideAny(listOf(home), 28.6274, 77.2090))
    }

    @Test
    fun distanceIsRightToWithinAFewMetres() {
        // One degree of latitude is about 111 km anywhere on Earth.
        val d = NightGuardian.distanceMeters(0.0, 0.0, 1.0, 0.0)
        assertTrue("got $d", d > 110_000 && d < 112_000)
    }
}
