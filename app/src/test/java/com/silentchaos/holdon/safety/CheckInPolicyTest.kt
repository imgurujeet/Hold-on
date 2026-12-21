package com.silentchaos.holdon.safety

import com.silentchaos.holdon.safety.CheckInPolicy.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckInPolicyTest {

    private val start = 1_000_000L

    private fun session(
        deadline: Long = start + 5 * 60_000L,
        escalatedAt: Long = 0L,
        answeredAt: Long = 0L
    ) = CheckInSession(
        id = "s1",
        reason = CheckInReason.SCHEDULE.name,
        startedAt = start,
        deadlineAt = deadline,
        escalatedAt = escalatedAt,
        answeredAt = answeredAt
    )

    @Test
    fun beforeTheDeadlineItWaits() {
        assertEquals(
            Outcome.WAIT,
            CheckInPolicy.evaluate(session(), start + 60_000L, hasContacts = true)
        )
    }

    @Test
    fun afterTheDeadlineItEscalates() {
        assertEquals(
            Outcome.ESCALATE,
            CheckInPolicy.evaluate(session(), start + 6 * 60_000L, hasContacts = true)
        )
    }

    // ---- The two invariants ----

    @Test
    fun anAnsweredCheckInNeverEscalates() {
        val answered = session(answeredAt = start + 30_000L)
        assertEquals(
            Outcome.NOTHING,
            CheckInPolicy.evaluate(answered, start + 10 * 60_000L, hasContacts = true)
        )
    }

    @Test
    fun aCheckInEscalatesAtMostOnce() {
        val already = session(escalatedAt = start + 5 * 60_000L)
        assertEquals(
            Outcome.NOTHING,
            CheckInPolicy.evaluate(already, start + 20 * 60_000L, hasContacts = true)
        )
    }

    @Test
    fun withoutContactsThereIsNothingToEscalateTo() {
        assertEquals(
            Outcome.NOTHING,
            CheckInPolicy.evaluate(session(), start + 6 * 60_000L, hasContacts = false)
        )
    }

    @Test
    fun noSessionMeansNothingToDo() {
        assertEquals(Outcome.NOTHING, CheckInPolicy.evaluate(null, start, hasContacts = true))
    }

    @Test
    fun theDeadlineIsExclusiveSoTheUserGetsTheFullTimeout() {
        val s = session(deadline = start + 5 * 60_000L)
        assertEquals(Outcome.WAIT, CheckInPolicy.evaluate(s, s.deadlineAt - 1, hasContacts = true))
        assertEquals(Outcome.ESCALATE, CheckInPolicy.evaluate(s, s.deadlineAt, hasContacts = true))
    }

    // ---- Only one check-in at a time ----

    @Test
    fun aSecondCheckInCannotResetAnOpenOne() {
        assertFalse(CheckInPolicy.canStart(session(), start + 60_000L))
    }

    @Test
    fun aNewCheckInCanStartWhenNoneIsOpen() {
        assertTrue(CheckInPolicy.canStart(null, start))
        assertTrue(CheckInPolicy.canStart(session(answeredAt = start + 10L), start + 60_000L))
    }

    @Test
    fun anEscalatedCheckInIsFinishedSoANewOneMayStart() {
        assertTrue(CheckInPolicy.canStart(session(escalatedAt = start + 5 * 60_000L), start + 60_000L))
    }

    // ---- Deadlines and countdown ----

    @Test
    fun aTimeoutOfZeroStillGivesTheUserAMinute() {
        assertEquals(start + 60_000L, CheckInPolicy.deadlineFor(start, 0))
        assertEquals(start + 60_000L, CheckInPolicy.deadlineFor(start, -5))
    }

    @Test
    fun everyOfferedTimeoutProducesAFutureDeadline() {
        for (minutes in CheckInPolicy.TIMEOUT_CHOICES) {
            assertTrue(CheckInPolicy.deadlineFor(start, minutes) > start)
        }
    }

    @Test
    fun theCountdownNeverGoesNegative() {
        val s = session()
        assertEquals(0, CheckInPolicy.secondsLeft(s, s.deadlineAt + 60_000L))
        assertEquals(300, CheckInPolicy.secondsLeft(s, start))
    }
}
