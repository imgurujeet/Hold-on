package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteChoiceTest {

    private fun leg(metres: Double, name: String? = "Main Road") =
        RouteChoice.Leg(metres, name)

    private fun route(
        id: String,
        minutes: Int,
        legs: List<RouteChoice.Leg>
    ) = RouteChoice.Candidate(id, "via something", legs, minutes * 60)

    private val noon = 12 * 60
    private val elevenPm = 23 * 60

    // ---- what it measures ----

    @Test
    fun itKnowsHowMuchOfAWalkIsOnNamedRoads() {
        val r = route("a", 10, listOf(leg(300.0), leg(100.0, null), leg(100.0, "")))
        assertEquals(0.6, r.namedFraction, 0.001)
        assertEquals(500.0, r.distanceMeters, 0.001)
    }

    @Test
    fun itFindsTheLongestUnbrokenUnnamedStretch() {
        // Two short lanes are not the same risk as one long one, and the
        // total would hide that.
        val r = route(
            "a", 10,
            listOf(leg(100.0, null), leg(50.0), leg(200.0, null), leg(150.0, null), leg(80.0))
        )
        assertEquals(350.0, r.longestUnnamedMeters, 0.001)
    }

    @Test
    fun aWalkEntirelyOnNamedRoadsHasNoUnnamedStretch() {
        val r = route("a", 10, listOf(leg(300.0), leg(200.0)))
        assertEquals(0.0, r.longestUnnamedMeters, 0.001)
        assertEquals(1.0, r.namedFraction, 0.001)
    }

    @Test
    fun anEmptyRouteDoesNotDivideByZero() {
        val r = route("a", 0, emptyList())
        assertEquals(0.0, r.namedFraction, 0.001)
        assertEquals(0.0, r.longestUnnamedMeters, 0.001)
    }

    // ---- the ranking ----

    @Test
    fun theWayYouAlreadyWalkWinsEvenWhenItIsSlower() {
        // The only input that comes from the person rather than from a map.
        // An opinion about road classes has no business overruling it.
        val known = route("known", 25, listOf(leg(1200.0), leg(400.0, null)))
        val quicker = route("quick", 15, listOf(leg(1000.0)))

        val ranked = RouteChoice.rank(
            RouteChoice.Input(listOf(quicker, known), elevenPm, setOf("known"))
        )

        assertEquals("known", ranked.first().candidate.id)
        assertTrue(ranked.first().isKnown)
        assertTrue(ranked.first().because.any { it.contains("walked this way before") })
    }

    @Test
    fun withNothingKnownTheQuickerCleanerWayWins() {
        val lanes = route("lanes", 20, listOf(leg(300.0), leg(900.0, null)))
        val roads = route("roads", 14, listOf(leg(1100.0)))

        val ranked = RouteChoice.rank(RouteChoice.Input(listOf(lanes, roads), elevenPm))
        assertEquals("roads", ranked.first().candidate.id)
    }

    @Test
    fun afterDarkALongLaneCountsAgainstARouteHarderThanAtNoon() {
        val lane = route("lane", 15, listOf(leg(200.0), leg(800.0, null)))
        val road = route("road", 16, listOf(leg(1000.0)))

        val byDay = RouteChoice.rank(RouteChoice.Input(listOf(lane, road), noon))
        val byNight = RouteChoice.rank(RouteChoice.Input(listOf(lane, road), elevenPm))

        val dayGap = byDay.first { it.candidate.id == "road" }.score -
                byDay.first { it.candidate.id == "lane" }.score
        val nightGap = byNight.first { it.candidate.id == "road" }.score -
                byNight.first { it.candidate.id == "lane" }.score

        assertTrue("night should widen the gap, was $dayGap then $nightGap", nightGap > dayGap)
    }

    @Test
    fun aLongUnnamedStretchIsAlwaysMentioned() {
        val r = route("a", 10, listOf(leg(100.0), leg(500.0, null)))
        val ranked = RouteChoice.rank(RouteChoice.Input(listOf(r), elevenPm))
        assertTrue(ranked.single().because.any { it.contains("unnamed stretch") })
    }

    @Test
    fun everyRouteGetsAReasonSoNothingIsRankedSilently() {
        val a = route("a", 10, listOf(leg(800.0)))
        val b = route("b", 18, listOf(leg(400.0), leg(600.0, null)))
        RouteChoice.rank(RouteChoice.Input(listOf(a, b), elevenPm)).forEach {
            assertTrue("${it.candidate.id} was ranked with no reason", it.because.isNotEmpty())
        }
    }

    @Test
    fun theOrderIsStableWhenTwoRoutesScoreTheSame() {
        val a = route("a", 10, listOf(leg(800.0)))
        val b = route("b", 10, listOf(leg(800.0)))
        repeat(5) {
            val ranked = RouteChoice.rank(RouteChoice.Input(listOf(b, a), noon))
            assertEquals(listOf("a", "b"), ranked.map { r -> r.candidate.id })
        }
    }

    @Test
    fun nothingToCompareIsNotACrash() {
        assertTrue(RouteChoice.rank(RouteChoice.Input(emptyList(), noon)).isEmpty())
        assertEquals("No ways to compare", RouteChoice.headline(emptyList(), true))
    }

    // ---- routes learned by walking, which carry no road names ----

    @Test
    fun aRecordedTrailIsNotPunishedForHavingNoRoadNames() {
        // "This road has no name" and "we never knew the road's name" look
        // identical in the data and mean opposite things. Scoring the second
        // as the first would mark every route a person actually walked as a
        // dark alley.
        val walked = RouteChoice.Candidate(
            "walked", "your usual way",
            listOf(RouteChoice.Leg(1200.0, null)),
            durationSeconds = 15 * 60,
            roadNamesKnown = false,
            timesWalked = 4
        )
        val ranked = RouteChoice.rank(
            RouteChoice.Input(listOf(walked), elevenPm, setOf("walked"))
        ).single()

        assertFalse(ranked.because.any { it.contains("unnamed") })
        assertTrue(ranked.because.any { it.contains("Walked 4 times") })
        assertTrue(ranked.score > 0)
    }

    @Test
    fun aHabitOutranksAOneOffToTheSamePlace() {
        val habit = RouteChoice.Candidate(
            "habit", "the usual", listOf(RouteChoice.Leg(1300.0, null)),
            15 * 60, roadNamesKnown = false, timesWalked = 6
        )
        val once = RouteChoice.Candidate(
            "once", "the other way", listOf(RouteChoice.Leg(1250.0, null)),
            15 * 60, roadNamesKnown = false, timesWalked = 1
        )
        val ranked = RouteChoice.rank(
            RouteChoice.Input(listOf(once, habit), elevenPm, setOf("habit", "once"))
        )
        assertEquals("habit", ranked.first().candidate.id)
    }

    @Test
    fun oneWalkIsNotAnnouncedAsAHabit() {
        val once = RouteChoice.Candidate(
            "once", "the only time", listOf(RouteChoice.Leg(900.0, null)),
            12 * 60, roadNamesKnown = false, timesWalked = 1
        )
        val ranked = RouteChoice.rank(
            RouteChoice.Input(listOf(once), noon, setOf("once"))
        ).single()
        assertFalse(ranked.because.any { it.contains("times") })
    }

    // ---- the promise it must not break ----

    @Test
    fun itNeverCallsARouteSafe() {
        // The whole point. India has no lighting or crime data to justify the
        // word, and somebody would believe it at 11pm.
        val a = route("a", 10, listOf(leg(800.0)))
        val b = route("b", 20, listOf(leg(300.0), leg(900.0, null)))
        val ranked = RouteChoice.rank(RouteChoice.Input(listOf(a, b), elevenPm, setOf("a")))

        val everything = (
                ranked.flatMap { it.because } +
                        RouteChoice.headline(ranked, true) +
                        RouteChoice.headline(ranked, false) +
                        RouteChoice.DISCLAIMER
                ).joinToString(" ").lowercase()

        listOf("safest", "safe route", "is safe", "secure route").forEach {
            assertFalse("the ranking claimed \"$it\"", everything.contains(it))
        }
    }

    @Test
    fun theDisclaimerSaysWhatIsMissingRatherThanHedging() {
        val text = RouteChoice.DISCLAIMER.lowercase()
        assertTrue(text.contains("lighting"))
        assertTrue(text.contains("your own eyes"))
    }

    @Test
    fun nightIsTheHoursPeopleActuallyMeanByIt() {
        assertTrue(RouteChoice.Input(emptyList(), 23 * 60).isNight)
        assertTrue(RouteChoice.Input(emptyList(), 2 * 60).isNight)
        assertTrue(RouteChoice.Input(emptyList(), 20 * 60).isNight)
        assertFalse(RouteChoice.Input(emptyList(), 12 * 60).isNight)
        assertFalse(RouteChoice.Input(emptyList(), 6 * 60).isNight)
    }
}
