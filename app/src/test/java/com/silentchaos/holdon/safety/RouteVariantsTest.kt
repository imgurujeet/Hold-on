package com.silentchaos.holdon.safety

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deciding whether a walk strengthens a route or is a second one.
 *
 * Getting it wrong one way merges two real alternatives into a mush and loses
 * one of them. Getting it wrong the other way fills the list with
 * near-duplicates of the same street, and then there is nothing to compare.
 *
 * Coordinates here are invented, laid out so the distances are the point.
 */
class RouteVariantsTest {

    /** Roughly 111 m per 0.001 degree of latitude. */
    private fun line(startLat: Double, lon: Double, steps: Int, gap: Double = 0.002) =
        (0 until steps).map {
            RoutePoint(startLat + it * gap, lon, atMinute = it * 2)
        }

    @Test
    fun walkingTheSameWayAgainIsRecognised() {
        val learned = line(10.0, 20.0, 6)
        // The same street, sampled at slightly different moments.
        val again = line(10.0005, 20.0001, 6)
        assertTrue(RouteMemory.isSameWay(learned, again))
    }

    @Test
    fun aWalkWanderingInsideTheCorridorIsStillTheSameWay() {
        val learned = line(10.0, 20.0, 6)
        // Crossing the road and back: well inside 250 m.
        val again = line(10.0, 20.0, 6).map { it.copy(longitude = it.longitude + 0.0008) }
        assertTrue(RouteMemory.isSameWay(learned, again))
    }

    @Test
    fun aGenuinelyDifferentWayIsNotMergedAway() {
        val learned = line(10.0, 20.0, 6)
        // Two kilometres east: a different street entirely.
        val other = line(10.0, 20.02, 6)
        assertFalse(RouteMemory.isSameWay(learned, other))
    }

    @Test
    fun twoWaysSharingTheirFirstStreetStayTwoWays() {
        // The failure that matters: both leave the same door, then split.
        // Merging these loses the alternative a person wanted compared.
        val learned = line(10.0, 20.0, 8)
        val forksAway = buildList {
            addAll(line(10.0, 20.0, 3))
            addAll(line(10.006, 20.01, 5))
        }
        assertFalse(RouteMemory.isSameWay(learned, forksAway))
    }

    @Test
    fun aRouteTooShortToBeUsefulIsNeverMatchedAgainst() {
        val stub = line(10.0, 20.0, 2)
        assertFalse(RouteMemory.isSameWay(stub, line(10.0, 20.0, 6)))
    }

    @Test
    fun anEmptyWalkMatchesNothing() {
        assertFalse(RouteMemory.isSameWay(line(10.0, 20.0, 6), emptyList()))
        assertFalse(RouteMemory.isSameWay(emptyList(), emptyList()))
    }

    @Test
    fun theLengthOfAWalkFollowsTheTrailRatherThanTheCrowFlies() {
        // 5 gaps of 0.002 degrees latitude, about 222 m each.
        val walked = line(10.0, 20.0, 6)
        val metres = RouteMemory.lengthMeters(walked)
        assertTrue("was $metres", metres in 1050.0..1180.0)
        assertTrue(RouteMemory.lengthMeters(emptyList()) == 0.0)
        assertTrue(RouteMemory.lengthMeters(line(10.0, 20.0, 1)) == 0.0)
    }

    @Test
    fun theUsualTimeComesFromTheWalkNotASpeedModel() {
        // The recorded minutes already include the crossing they wait at.
        val walked = line(10.0, 20.0, 6)
        assertTrue(RouteMemory.typicalSeconds(walked) == 10 * 60)
        assertTrue(RouteMemory.typicalSeconds(emptyList()) == 0)
    }

    @Test
    fun theThresholdIsStrictEnoughToSeparateAndLooseEnoughToMerge() {
        // Documents the actual number, so changing it is a deliberate act.
        assertTrue(RouteMemory.SAME_WAY_FRACTION in 0.6..0.9)
        assertTrue(RouteMemory.MAX_VARIANTS_PER_DESTINATION >= 2)
    }
}
