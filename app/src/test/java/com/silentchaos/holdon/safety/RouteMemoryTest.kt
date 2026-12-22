package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The learned route exists to notice "you went somewhere else entirely". It
 * must not notice crossing the road, waiting at a crossing, or a GPS wobble
 * between buildings -- those produce questions nobody can answer, and a
 * question nobody can answer is how people learn to ignore this app.
 *
 * Coordinates here are invented. One degree of latitude is about 111 km, so
 * 0.001 is roughly 111 m, which makes the distances easy to reason about.
 */
class RouteMemoryTest {

    /** A straight walk north, four samples, about 111 m apart. */
    private val walk = listOf(
        RoutePoint(10.0000, 20.0, 0),
        RoutePoint(10.0010, 20.0, 5),
        RoutePoint(10.0020, 20.0, 10),
        RoutePoint(10.0030, 20.0, 15)
    )

    @Test
    fun standingOnThePathIsOnIt() {
        assertTrue(RouteMemory.isOnRoute(walk, 10.0015, 20.0))
    }

    @Test
    fun theCorridorIsMeasuredBetweenSamplesNotJustAtThem() {
        // Exactly halfway between two samples, 55 m from either: on a
        // sample-only comparison this is fine too, but push it sideways and
        // only segment distance gets it right.
        val d = RouteMemory.distanceToRoute(walk, 10.0015, 20.0)
        assertTrue("got $d", d < 5.0)
    }

    @Test
    fun crossingTheRoadIsNotADeviation() {
        // About 22 m to the side of the path.
        assertTrue(RouteMemory.isOnRoute(walk, 10.0015, 20.0002))
    }

    @Test
    fun aGpsWobbleBetweenBuildingsIsNotADeviation() {
        // About 110 m off: well within what a bad urban fix does on its own.
        assertTrue(RouteMemory.isOnRoute(walk, 10.0015, 20.0010))
    }

    @Test
    fun goingSomewhereElseEntirelyIsADeviation() {
        // Roughly 550 m to the east of the whole path.
        assertFalse(RouteMemory.isOnRoute(walk, 10.0015, 20.0050))
    }

    @Test
    fun walkingPastTheEndIsOffTheRoute() {
        // A kilometre beyond the last point, in line with it: the segment
        // maths has to clamp to the ends, or an extended straight line would
        // read as "still on route" forever.
        assertFalse(RouteMemory.isOnRoute(walk, 10.0120, 20.0))
    }

    @Test
    fun anEmptyRouteIsNeverOnRoute() {
        assertFalse(RouteMemory.isOnRoute(emptyList(), 10.0, 20.0))
    }

    @Test
    fun aSinglePointStillMeasuresFromItself() {
        val one = listOf(RoutePoint(10.0, 20.0, 0))
        assertTrue(RouteMemory.isOnRoute(one, 10.0005, 20.0))
        assertFalse(RouteMemory.isOnRoute(one, 10.0100, 20.0))
    }

    @Test
    fun waitingAtACrossingDoesNotWeightTheRoute() {
        // Six samples, four of them the same spot: someone stood at a light.
        val withAPause = listOf(
            RoutePoint(10.0000, 20.0, 0),
            RoutePoint(10.0010, 20.0, 2),
            RoutePoint(10.00101, 20.0, 4),
            RoutePoint(10.00102, 20.0, 6),
            RoutePoint(10.00103, 20.0, 8),
            RoutePoint(10.0030, 20.0, 10)
        )
        val thinned = RouteMemory.thin(withAPause)
        assertEquals(3, thinned.size)
        assertEquals(10.0000, thinned.first().latitude, 1e-9)
        assertEquals(10.0030, thinned.last().latitude, 1e-9)
    }

    @Test
    fun thinningNeverDropsWhereYouStartedOrEnded() {
        val thinned = RouteMemory.thin(walk)
        assertEquals(walk.first(), thinned.first())
        assertEquals(walk.last(), thinned.last())
    }

    @Test
    fun onlyAWalkThatEndedInArrivingIsWorthLearning() {
        // A walk that timed out, or that was called off halfway, is not
        // something to repeat back to someone as "your usual way".
        assertTrue(RouteMemory.worthLearning(JourneyOutcome.ARRIVED, walk))
        assertFalse(RouteMemory.worthLearning(JourneyOutcome.OVERDUE, walk))
        assertFalse(RouteMemory.worthLearning(JourneyOutcome.ENDED, walk))
    }

    @Test
    fun twoPointsAreNotARoute() {
        val tooFew = walk.take(2)
        assertFalse(RouteMemory.worthLearning(JourneyOutcome.ARRIVED, tooFew))
        assertFalse(SavedRoute("1", "p", "Home", tooFew, 0L).isUsable)
        assertTrue(SavedRoute("1", "p", "Home", walk, 0L).isUsable)
    }
}
