package com.silentchaos.holdon.auto

import com.silentchaos.holdon.auto.RiskScorer.Action
import com.silentchaos.holdon.auto.RiskScorer.Feedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskScorerTest {

    private fun score(nearby: Int?, motion: MotionState, useMotion: Boolean = true) =
        RiskScorer.score(nearby, crowdThreshold = 10, motion = motion, useMotion = useMotion)

    @Test
    fun fullCrowdAloneIsEnoughEvenWhenStandingStill() {
        assertTrue(score(10, MotionState.STILL) >= RiskScorer.ARM_SCORE)
    }

    @Test
    fun walkingAloneOrSmallGroupDoesNotArm() {
        assertTrue(score(0, MotionState.WALKING) < RiskScorer.ARM_SCORE)
        assertTrue(score(3, MotionState.STILL) < RiskScorer.CLEAR_SCORE)
    }

    @Test
    fun halfCrowdWhileTravellingArms() {
        assertTrue(score(5, MotionState.IN_VEHICLE) >= RiskScorer.ARM_SCORE)
        assertTrue(score(5, MotionState.WALKING) >= RiskScorer.ARM_SCORE)
    }

    @Test
    fun motionOnlyModeArmsInVehicleOnly() {
        assertTrue(score(null, MotionState.IN_VEHICLE) >= RiskScorer.ARM_SCORE)
        assertTrue(score(null, MotionState.WALKING) < RiskScorer.ARM_SCORE)
        assertEquals(0, score(null, MotionState.IN_VEHICLE, useMotion = false))
    }

    @Test
    fun scoreIsCappedAt100() {
        assertEquals(100, score(500, MotionState.IN_VEHICLE))
    }

    @Test
    fun needsTwoHighChecksToArm() {
        val first = RiskScorer.decide(80, armed = false, highStreak = 0, lowStreak = 0)
        assertEquals(Action.NONE, first.action)
        val second = RiskScorer.decide(80, armed = false, highStreak = first.highStreak, lowStreak = 0)
        assertEquals(Action.ARM, second.action)
    }

    @Test
    fun aMiddlingScoreResetsBothStreaks() {
        val d = RiskScorer.decide(50, armed = true, highStreak = 1, lowStreak = 2)
        assertEquals(Action.NONE, d.action)
        assertEquals(0, d.highStreak)
        assertEquals(0, d.lowStreak)
    }

    @Test
    fun needsThreeLowChecksToDisarm() {
        var low = 0
        repeat(2) {
            val d = RiskScorer.decide(10, armed = true, highStreak = 0, lowStreak = low)
            assertEquals(Action.NONE, d.action)
            low = d.lowStreak
        }
        assertEquals(Action.DISARM, RiskScorer.decide(10, armed = true, highStreak = 0, lowStreak = low).action)
    }

    // ---- Learning from the user's own corrections ----

    @Test
    fun aPositiveBiasArmsAtALowerScore() {
        val score = RiskScorer.ARM_SCORE - 5
        assertEquals(0, RiskScorer.decide(score, armed = false, highStreak = 0, lowStreak = 0).highStreak)
        assertEquals(
            1,
            RiskScorer.decide(score, armed = false, highStreak = 0, lowStreak = 0, bias = 10).highStreak
        )
    }

    @Test
    fun aNegativeBiasHoldsBackAtTheDefaultArmScore() {
        val d = RiskScorer.decide(RiskScorer.ARM_SCORE, armed = false, highStreak = 1, lowStreak = 0, bias = -10)
        assertEquals(Action.NONE, d.action)
        assertEquals(0, d.highStreak)
    }

    @Test
    fun theClearThresholdStaysBelowTheArmThreshold() {
        for (bias in -RiskScorer.MAX_BIAS..RiskScorer.MAX_BIAS) {
            assertTrue(
                "bias $bias",
                RiskScorer.clearThreshold(bias) < RiskScorer.armThreshold(bias)
            )
        }
    }

    @Test
    fun biasNeverEscapesItsRange() {
        var bias = 0
        repeat(20) { bias = RiskScorer.adjustBias(bias, Feedback.FALSE_ALARM) }
        assertEquals(-RiskScorer.MAX_BIAS, bias)
        repeat(40) { bias = RiskScorer.adjustBias(bias, Feedback.MISSED) }
        assertEquals(RiskScorer.MAX_BIAS, bias)
    }

    @Test
    fun aFalseAlarmAndAMissCancelOut() {
        val afterFalseAlarm = RiskScorer.adjustBias(0, Feedback.FALSE_ALARM)
        assertTrue(afterFalseAlarm < 0)
        assertEquals(0, RiskScorer.adjustBias(afterFalseAlarm, Feedback.MISSED))
    }

    @Test
    fun aSoftStopMovesTheBiasLessThanAnImmediateOne() {
        val immediate = RiskScorer.adjustBias(0, Feedback.FALSE_ALARM)
        val soft = RiskScorer.adjustBias(0, Feedback.SOFT_FALSE_ALARM)
        assertTrue(immediate < soft)
        assertTrue(soft < 0)
    }

    @Test
    fun stoppingAfterALongSessionTeachesNothing() {
        assertEquals(Feedback.FALSE_ALARM, RiskScorer.feedbackForManualStop(30_000L))
        assertEquals(
            Feedback.SOFT_FALSE_ALARM,
            RiskScorer.feedbackForManualStop(RiskScorer.FALSE_ALARM_MS + 1_000L)
        )
        assertNull(RiskScorer.feedbackForManualStop(RiskScorer.SOFT_STOP_MS + 1_000L))
        assertNull(RiskScorer.feedbackForManualStop(-1L))
    }
}
