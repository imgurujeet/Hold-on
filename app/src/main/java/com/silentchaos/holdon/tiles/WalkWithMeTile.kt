package com.silentchaos.holdon.tiles

import com.silentchaos.holdon.safety.JourneyOutcome
import com.silentchaos.holdon.safety.RouteGuardian
import com.silentchaos.holdon.safety.RouteGuardianManager
import com.silentchaos.holdon.safety.SafetyRepository

/**
 * One tap to be watched on the way somewhere, one tap to say you arrived.
 *
 * This is the tile that earns its place. "Walk with me" is worth most in the
 * ninety seconds before you set off, when the phone is already in your hand
 * and you are not going to unlock it and navigate two screens. From the shade
 * it is: swipe, tap, walk.
 *
 * It uses the destination and the length you used last, because asking those
 * questions here would defeat the point. Everything else — adding time,
 * changing where you're going — is a tap away in the app.
 */
class WalkWithMeTile : SafetyTile() {

    override suspend fun describe(): TileState {
        val repository = SafetyRepository(applicationContext)
        val journey = repository.currentJourney()

        if (journey?.isOpen == true) {
            val left = RouteGuardian.minutesLeft(journey.dueAt, System.currentTimeMillis())
            return TileState(
                active = true,
                subtitle = if (left > 0) "$left min left" else "Overdue"
            )
        }

        val settings = repository.current()
        return TileState(
            active = false,
            subtitle = if (settings.masterEnabled) {
                "${settings.journeyDefaultMinutes} min"
            } else {
                "Set up first"
            }
        )
    }

    override suspend fun onTap(): Boolean {
        val app = applicationContext
        val repository = SafetyRepository(app)

        // Already walking: the tap means "I'm here". Ending a watch is always
        // allowed and never needs the app.
        if (repository.currentJourney()?.isOpen == true) {
            RouteGuardianManager.end(app, JourneyOutcome.ARRIVED)
            return false
        }

        val settings = repository.current()
        // Nothing to watch with: send them to the app rather than fail quietly.
        if (!settings.masterEnabled) return true

        val destination = repository.currentSafePlaces().firstOrNull()
        val started = RouteGuardianManager.start(
            context = app,
            label = destination?.label ?: "where you're going",
            minutes = settings.journeyDefaultMinutes,
            destinationPlaceId = destination?.id.orEmpty()
        )
        return started == null
    }
}
