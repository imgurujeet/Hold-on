package com.silentchaos.holdon.auto

import kotlin.math.min

/**
 * Turns "how many devices are close" + "how am I moving" into a 0–100 risk
 * score, and decides when to arm/disarm with hysteresis so protection doesn't
 * flicker on and off at a bus stop.
 *
 * Kept pure (no Android types) so it can be unit tested and tuned easily.
 */
object RiskScorer {

    const val ARM_SCORE = 60
    const val CLEAR_SCORE = 35

    /** Consecutive high checks needed to arm (the 2nd is a quick confirm scan). */
    const val ARM_STREAK = 2

    /** Consecutive low checks needed to disarm. */
    const val CLEAR_STREAK = 3

    private const val CROWD_MAX = 70
    private const val MOTION_MAX = 30

    // ---- Learning from the user's own corrections ----

    /** How far corrections may shift the thresholds, in score points. */
    const val MAX_BIAS = 20

    private const val STEP_STRONG = 6
    private const val STEP_SOFT = 3

    /** Turning protection off this soon after it armed reads as a clear false alarm. */
    const val FALSE_ALARM_MS = 2 * 60_000L

    /** Turning it off within this long is a mild "a bit too eager" hint. */
    const val SOFT_STOP_MS = 10 * 60_000L

    /** A manual start only counts as a miss if a check ran this recently. */
    const val MISS_WINDOW_FACTOR = 2

    /** Score needed to arm, after the learned [bias]. */
    fun armThreshold(bias: Int): Int =
        (ARM_SCORE - bias.coerceIn(-MAX_BIAS, MAX_BIAS)).coerceIn(40, 80)

    /** Score below which the crowd counts as cleared, after the learned [bias]. */
    fun clearThreshold(bias: Int): Int =
        (CLEAR_SCORE - bias.coerceIn(-MAX_BIAS, MAX_BIAS)).coerceIn(15, 55)

    /** A correction HoldOn can learn from. */
    enum class Feedback {
        /** Auto armed and the user turned it straight back off. */
        FALSE_ALARM,

        /** Auto armed and the user turned it off fairly soon. */
        SOFT_FALSE_ALARM,

        /** Auto was watching and said "no crowd", but the user armed by hand. */
        MISSED
    }

    /**
     * What to learn when the user disarms an auto-started session after
     * [armedForMs]. Null means "nothing to learn": they simply finished their
     * trip, which says nothing about whether arming was right.
     */
    fun feedbackForManualStop(armedForMs: Long): Feedback? = when {
        armedForMs < 0 -> null
        armedForMs <= FALSE_ALARM_MS -> Feedback.FALSE_ALARM
        armedForMs <= SOFT_STOP_MS -> Feedback.SOFT_FALSE_ALARM
        else -> null
    }

    /** Applies one correction to the learned bias, clamped to [MAX_BIAS]. */
    fun adjustBias(bias: Int, feedback: Feedback): Int = when (feedback) {
        Feedback.FALSE_ALARM -> bias - STEP_STRONG
        Feedback.SOFT_FALSE_ALARM -> bias - STEP_SOFT
        Feedback.MISSED -> bias + STEP_STRONG
    }.coerceIn(-MAX_BIAS, MAX_BIAS)

    /**
     * @param nearbyDevices devices within ~2–3 m, or null when crowd sensing is
     *        off/unavailable (then motion alone decides).
     */
    fun score(
        nearbyDevices: Int?,
        crowdThreshold: Int,
        motion: MotionState,
        useMotion: Boolean
    ): Int {
        val motionPart = if (!useMotion) 0 else when (motion) {
            MotionState.IN_VEHICLE -> 30
            MotionState.WALKING, MotionState.RUNNING -> 25
            MotionState.ON_BICYCLE -> 10
            MotionState.UNKNOWN -> 10
            MotionState.STILL -> 0
        }

        if (nearbyDevices == null) {
            // Motion-only mode: travelling in a vehicle (bus/train) is the
            // strongest crowd proxy we have; walking alone is not enough.
            return if (useMotion && motion == MotionState.IN_VEHICLE) CROWD_MAX else motionPart
        }

        val crowdPart = min(CROWD_MAX, CROWD_MAX * nearbyDevices / crowdThreshold.coerceAtLeast(1))
        return min(100, crowdPart + min(MOTION_MAX, motionPart))
    }

    enum class Action { ARM, DISARM, NONE }

    data class Decision(val action: Action, val highStreak: Int, val lowStreak: Int)

    fun decide(
        score: Int,
        armed: Boolean,
        highStreak: Int,
        lowStreak: Int,
        bias: Int = 0
    ): Decision {
        val high = if (score >= armThreshold(bias)) highStreak + 1 else 0
        val low = if (score < clearThreshold(bias)) lowStreak + 1 else 0

        val action = when {
            !armed && high >= ARM_STREAK -> Action.ARM
            armed && low >= CLEAR_STREAK -> Action.DISARM
            else -> Action.NONE
        }
        return Decision(action, high, low)
    }
}
