package com.silentchaos.holdon.safety

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

/**
 * One point on a walk that went fine.
 *
 * Stored as plain coordinates with the minute they were reached, because a
 * route is only useful if it can be compared to where you are now, and that
 * comparison is arithmetic.
 */
@Serializable
data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    /** Minutes from the start of the walk, for pacing later. */
    val atMinute: Int
)

/**
 * The way you actually walk somewhere, learned from walking it.
 *
 * No map provider drew this. It is the path HoldOn watched you take on a
 * journey that ended with you arriving — which for the walk home from the
 * station is better than anything a router would give you, because it is
 * *your* way, including the shortcut through the car park and the side of the
 * road you prefer after dark.
 */
@Serializable
data class SavedRoute(
    val id: String,
    val destinationPlaceId: String,
    val label: String,
    val points: List<RoutePoint>,
    val recordedAt: Long,
    /** How many walks have gone into it. Shown so a one-off isn't mistaken for a habit. */
    val walks: Int = 1
) {
    val isUsable: Boolean get() = points.size >= RouteMemory.MIN_POINTS
}

/**
 * Comparing where you are to the way you usually go.
 *
 * The honest limits, which the UI repeats rather than hides:
 *
 *  - The trail is sampled at the journey tick, so a twenty-minute walk leaves
 *    a handful of points, not a drawn line. The corridor is therefore wide
 *    (250 m) and deviation must persist across two checks before it counts.
 *    This catches "you went somewhere else entirely", not "you crossed the
 *    road".
 *  - A route learned once is a guess about a habit. It says how many walks
 *    went into it so nobody treats a single stroll as the rule.
 *  - Being off it is never evidence of trouble. It raises a *question*, the
 *    same one everything else here raises, and silence is what escalates —
 *    never the deviation itself.
 */
object RouteMemory {

    /** Fewer points than this is not a route, it is a line between two places. */
    const val MIN_POINTS = 3

    /** How far from the usual way still counts as on it. */
    const val CORRIDOR_METERS = 250.0

    /** Consecutive off-route checks before it says anything. */
    const val CHECKS_BEFORE_ASKING = 2

    /** Keep a handful. More than this is a map, not a memory. */
    const val MAX_ROUTES = 3

    /**
     * Different ways to the same place, kept side by side.
     *
     * Two is the number that matters: most people have a usual way and one
     * alternative — the long way round that is lit, or the shortcut that
     * isn't. Keeping more turns a comparison into a list nobody reads.
     */
    const val MAX_VARIANTS_PER_DESTINATION = 2

    /**
     * How much of a new walk must fall inside an old route's corridor for the
     * two to count as the same way.
     *
     * Not 100%: the start and end wander, and a sampled trail is coarse. Not
     * 50% either, or two genuinely different ways that share the first street
     * would be merged and one of them lost.
     */
    const val SAME_WAY_FRACTION = 0.75

    /** Points closer together than this add nothing but storage. */
    const val THINNING_METERS = 60.0

    /**
     * Distance from a point to the nearest part of the path — the segments
     * between the samples, not only the samples themselves, so a sparse trail
     * still measures sensibly along its length.
     */
    fun distanceToRoute(points: List<RoutePoint>, latitude: Double, longitude: Double): Double {
        if (points.isEmpty()) return Double.MAX_VALUE
        if (points.size == 1) {
            return NightGuardian.distanceMeters(
                latitude, longitude, points[0].latitude, points[0].longitude
            )
        }

        var best = Double.MAX_VALUE
        for (i in 0 until points.size - 1) {
            val d = distanceToSegment(
                latitude, longitude,
                points[i].latitude, points[i].longitude,
                points[i + 1].latitude, points[i + 1].longitude
            )
            if (d < best) best = d
        }
        return best
    }

    fun isOnRoute(
        points: List<RoutePoint>,
        latitude: Double,
        longitude: Double,
        corridor: Double = CORRIDOR_METERS
    ): Boolean = distanceToRoute(points, latitude, longitude) <= corridor

    /**
     * Drops points that sit almost on top of the previous one.
     *
     * A phone standing still at a crossing produces a cluster that says
     * nothing about the way you went, and keeping it would weight the corridor
     * towards wherever you happened to wait.
     */
    fun thin(points: List<RoutePoint>, minGap: Double = THINNING_METERS): List<RoutePoint> {
        if (points.size <= 2) return points
        val kept = mutableListOf(points.first())
        points.drop(1).dropLast(1).forEach { candidate ->
            val last = kept.last()
            val gap = NightGuardian.distanceMeters(
                last.latitude, last.longitude, candidate.latitude, candidate.longitude
            )
            if (gap >= minGap) kept.add(candidate)
        }
        kept.add(points.last())
        return kept
    }

    /**
     * Whether a finished walk is worth remembering.
     *
     * Only walks that ended in arriving: a journey that timed out, or that the
     * user cancelled halfway, is not a route anyone wants repeated back to
     * them as "your usual way".
     */
    /**
     * Is this new walk the same way as one already learned?
     *
     * Decides whether a walk strengthens a route or is a second route. Getting
     * it wrong in one direction merges two real alternatives into a mush; in
     * the other, it fills the list with near-duplicates of the same street.
     */
    /** How far the walk actually was, following the trail. */
    fun lengthMeters(points: List<RoutePoint>): Double {
        if (points.size < 2) return 0.0
        return points.zipWithNext().sumOf { (a, b) ->
            metresBetween(a.latitude, a.longitude, b.latitude, b.longitude)
        }
    }

    /**
     * How long this way usually takes, from the walk itself.
     *
     * Not an estimate from a speed model: it is the time the person took,
     * which already includes the crossing they always wait at.
     */
    fun typicalSeconds(points: List<RoutePoint>): Int {
        val minutes = points.lastOrNull()?.atMinute ?: 0
        return minutes * 60
    }

    fun isSameWay(existing: List<RoutePoint>, fresh: List<RoutePoint>): Boolean {
        if (existing.size < MIN_POINTS || fresh.isEmpty()) return false

        val inside = fresh.count { point ->
            distanceToRoute(existing, point.latitude, point.longitude) <= CORRIDOR_METERS
        }
        return inside.toDouble() / fresh.size >= SAME_WAY_FRACTION
    }

    fun worthLearning(outcome: JourneyOutcome, points: List<RoutePoint>): Boolean =
        outcome == JourneyOutcome.ARRIVED && thin(points).size >= MIN_POINTS

    /**
     * Distance in metres from a point to a line segment, done in a local flat
     * approximation.
     *
     * Over the few hundred metres between two samples the curvature of the
     * Earth is far smaller than the 250 m corridor, so projecting onto a flat
     * plane and scaling longitude by the latitude is accurate enough, and it
     * keeps the whole thing testable arithmetic with no geo library.
     */
    /** Flat-earth distance, which is exact enough over the length of a street. */
    private fun metresBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val metresPerDegreeLat = 111_320.0
        val metresPerDegreeLon = metresPerDegreeLat *
                kotlin.math.cos(Math.toRadians((lat1 + lat2) / 2))
        return kotlin.math.hypot(
            (lon2 - lon1) * metresPerDegreeLon,
            (lat2 - lat1) * metresPerDegreeLat
        )
    }

    private fun distanceToSegment(
        latitude: Double, longitude: Double,
        lat1: Double, lon1: Double,
        lat2: Double, lon2: Double
    ): Double {
        val metresPerDegreeLat = 111_320.0
        val metresPerDegreeLon = metresPerDegreeLat *
                kotlin.math.cos(Math.toRadians((lat1 + lat2) / 2))

        val px = (longitude - lon1) * metresPerDegreeLon
        val py = (latitude - lat1) * metresPerDegreeLat
        val vx = (lon2 - lon1) * metresPerDegreeLon
        val vy = (lat2 - lat1) * metresPerDegreeLat

        val lengthSquared = vx * vx + vy * vy
        if (lengthSquared == 0.0) return kotlin.math.hypot(px, py)

        // How far along the segment the nearest point lies, clamped to its ends.
        val t = max(0.0, min(1.0, (px * vx + py * vy) / lengthSquared))
        return kotlin.math.hypot(px - t * vx, py - t * vy)
    }
}
