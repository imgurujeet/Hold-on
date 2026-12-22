package com.silentchaos.holdon.safety

import kotlin.math.roundToInt

/**
 * Ranks the ways you could walk somewhere, and says why.
 *
 * **It never calls a route safe.** Measuring that would need data India
 * doesn't have. Checked before any of this was written: OpenStreetMap knows
 * the street lighting of 0 of 1,635 roads in central Kolkata and 35 of 1,450
 * in Delhi, against 54% in London; it knows 24 shops in the whole of central
 * Kolkata, where there are hundreds. A route scored on that would rank a busy
 * market as deserted and an unlit lane as fine, which is worse than offering
 * nothing — somebody would believe it at 11pm.
 *
 * So this ranks on things that are actually knowable, and shows its working
 * so a person can overrule it. The ranking is advice from a phone that has
 * never been there. The person walking has eyes.
 */
object RouteChoice {

    /** Said on screen wherever a ranking appears. Not decoration. */
    const val DISCLAIMER =
        "Ranked on distance, road type and what you've walked before — not on crime or " +
                "lighting data, which doesn't exist for most of India. Trust your own eyes first."

    /** Night is when exposure time starts to matter more than convenience. */
    const val NIGHT_FROM_MINUTE = 20 * 60
    const val NIGHT_UNTIL_MINUTE = 5 * 60

    /** A lane this long with no name is the thing worth warning about. */
    const val LONG_UNNAMED_METERS = 300.0

    data class Leg(
        val distanceMeters: Double,
        /** Null or blank when the router gives no road name: an alley or a cut-through. */
        val roadName: String? = null
    ) {
        val isNamed: Boolean get() = !roadName.isNullOrBlank()
    }

    data class Candidate(
        val id: String,
        val summary: String,
        val legs: List<Leg>,
        val durationSeconds: Int,
        /**
         * False for a route learned by walking it: a recorded GPS trail
         * carries no road names.
         *
         * The distinction matters. "This road has no name" and "we never knew
         * the road's name" look identical in the data and mean opposite
         * things, and scoring the second as the first would mark every route
         * a person actually walked as a dark alley.
         */
        val roadNamesKnown: Boolean = true,
        /** Walks that went into a learned route. Zero for a routed suggestion. */
        val timesWalked: Int = 0
    ) {
        val distanceMeters: Double get() = legs.sumOf { it.distanceMeters }
        val minutes: Int get() = (durationSeconds / 60.0).roundToInt()

        /** How much of the walk is on a road somebody bothered to name. */
        val namedFraction: Double
            get() {
                val total = distanceMeters
                if (total <= 0.0) return 0.0
                return legs.filter { it.isNamed }.sumOf { it.distanceMeters } / total
            }

        /** The longest unbroken stretch with no road name. */
        val longestUnnamedMeters: Double
            get() {
                var longest = 0.0
                var running = 0.0
                legs.forEach { leg ->
                    if (leg.isNamed) {
                        running = 0.0
                    } else {
                        running += leg.distanceMeters
                        if (running > longest) longest = running
                    }
                }
                return longest
            }
    }

    data class Input(
        val candidates: List<Candidate>,
        val minuteOfDay: Int,
        /** Ids of candidates matching a route this person has walked and arrived on. */
        val knownRouteIds: Set<String> = emptySet()
    ) {
        val isNight: Boolean
            get() = minuteOfDay >= NIGHT_FROM_MINUTE || minuteOfDay < NIGHT_UNTIL_MINUTE
    }

    data class Ranked(
        val candidate: Candidate,
        val score: Double,
        /** Plain reasons, best first. Shown as-is, so a person can disagree. */
        val because: List<String>,
        val isKnown: Boolean
    )

    /**
     * Best first.
     *
     * Having walked it before outweighs everything else, because it is the
     * only input here that comes from the person rather than from a map. A
     * route somebody already knows has no surprises in it, and the app has no
     * business overruling that with an opinion about road classifications.
     */
    fun rank(input: Input): List<Ranked> {
        if (input.candidates.isEmpty()) return emptyList()

        val shortest = input.candidates.minOf { it.durationSeconds }.coerceAtLeast(1)

        return input.candidates.map { candidate ->
            val reasons = mutableListOf<String>()
            var score = 0.0

            val known = candidate.id in input.knownRouteIds
            if (known) {
                score += 100.0
                reasons += "You've walked this way before"
            }

            // Exposure. Being out longer matters more after dark.
            val overshoot = candidate.durationSeconds.toDouble() / shortest
            val lateness = if (input.isNight) 40.0 else 18.0
            score -= (overshoot - 1.0) * lateness
            if (overshoot > 1.25) {
                val extra = ((candidate.durationSeconds - shortest) / 60.0).roundToInt()
                reasons += "About $extra min longer than the quickest way"
            } else if (candidate.durationSeconds == shortest) {
                reasons += "The quickest way, ${candidate.minutes} min"
            }

            // Walking it repeatedly is a stronger statement than walking it
            // once. It is also the difference between a habit and a one-off,
            // and the screen should not present the two as equal.
            if (candidate.timesWalked > 1) {
                score += minOf(candidate.timesWalked, 8) * 3.0
                reasons += "Walked ${candidate.timesWalked} times"
            }

            // Only when the road names are actually known. A recorded trail
            // has none, and silence is not evidence of an alley.
            if (candidate.roadNamesKnown) {
                val named = candidate.namedFraction
                score += named * if (input.isNight) 30.0 else 15.0
                when {
                    named >= 0.9 -> reasons += "Almost entirely on named roads"
                    named <= 0.5 -> reasons += "Half of it is on unnamed lanes"
                }

                val lane = candidate.longestUnnamedMeters
                if (lane >= LONG_UNNAMED_METERS) {
                    score -= if (input.isNight) 35.0 else 15.0
                    reasons += "One unnamed stretch of about ${lane.roundToInt()} m"
                }
            }

            Ranked(candidate, score, reasons, known)
        }.sortedWith(compareByDescending<Ranked> { it.score }.thenBy { it.candidate.id })
    }

    /**
     * What to say above the list.
     *
     * Deliberately not "safest route". It is the one this ranking puts first,
     * and the wording says no more than that.
     */
    fun headline(ranked: List<Ranked>, isNight: Boolean): String = when {
        ranked.isEmpty() -> "No ways to compare"
        ranked.size == 1 -> "One way to go"
        ranked.first().isKnown -> "Your usual way is still the one to take"
        isNight -> "After dark, this one looks better"
        else -> "This one looks better"
    }
}
