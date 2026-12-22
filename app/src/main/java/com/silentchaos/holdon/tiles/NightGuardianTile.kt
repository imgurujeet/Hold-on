package com.silentchaos.holdon.tiles

import com.silentchaos.holdon.safety.NightGuardian
import com.silentchaos.holdon.safety.NightGuardianManager
import com.silentchaos.holdon.safety.SafetyRepository

/**
 * Night Guardian as a switch in the shade, the way Do Not Disturb is.
 *
 * It is the same kind of control: a standing mode you want on some nights and
 * not others, decided at the door rather than in a settings screen. Turning it
 * off is the important half — someone staying out deliberately should be able
 * to stop the questions in one tap, because the alternative is ignoring them,
 * and ignored questions are indistinguishable from unanswered ones.
 */
class NightGuardianTile : SafetyTile() {

    override suspend fun describe(): TileState {
        val settings = SafetyRepository(applicationContext).current()

        return TileState(
            active = settings.masterEnabled && settings.guardianEnabled,
            subtitle = when {
                !settings.masterEnabled -> "Set up first"
                !settings.guardianEnabled -> "Off"
                else -> NightGuardian.windowText(
                    settings.guardianStartMinutes, settings.guardianEndMinutes
                )
            }
        )
    }

    override suspend fun onTap(): Boolean {
        val app = applicationContext
        val repository = SafetyRepository(app)
        val settings = repository.current()

        // Smart Safety itself is a bigger decision than a tile tap, with
        // permissions behind it, so that one goes to the app.
        if (!settings.masterEnabled) return true

        repository.update { it.copy(guardianEnabled = !it.guardianEnabled) }
        NightGuardianManager.sync(app)
        return false
    }
}
