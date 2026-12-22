package com.silentchaos.holdon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.silentchaos.holdon.R
import com.silentchaos.holdon.audio.AlarmVolume
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.ui.Components.AutoArmShortcuts
import com.silentchaos.holdon.ui.Components.AutoTile
import com.silentchaos.holdon.ui.Components.BetaNote
import com.silentchaos.holdon.ui.Components.GuardHero
import com.silentchaos.holdon.ui.Components.GuardShape
import com.silentchaos.holdon.ui.Components.PanelRow
import com.silentchaos.holdon.ui.Components.SafetySummary
import com.silentchaos.holdon.ui.viewmodel.HomeUiState

/*
 * One panel per security feature.
 *
 * Adding a feature to the home screen is four small steps and touches nothing
 * that already works:
 *   1. add an entry to [HomeTab] — the chip row is built from that list, so the
 *      chip appears on its own;
 *   2. write its panel here: a GuardHero, then full-width rows beneath it;
 *   3. add its branch to the `when` in HomeScreen;
 *   4. give it an action in `actionFor`, which fills the button at the bottom.
 *
 * Every panel has the same spine — a centred hero, then a stack of full-width
 * rows at one width and one alignment — so a new feature inherits the layout
 * instead of inventing its own.
 */

/** The gap between rows beneath a hero. One number, so panels cannot drift apart. */
private val ROW_GAP = 10.dp

@Composable
private fun PanelStack(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ROW_GAP),
        horizontalAlignment = Alignment.Start
    ) { content() }
}

/**
 * The charger alarm and the pocket alarm. They share a panel because they are
 * one engine doing one of two jobs — only the glyph, the copy and the rows
 * below the hero differ.
 */
@Composable
fun AlarmPanel(
    mode: ProtectionModeUI,
    state: HomeUiState,
    onSensitivityClick: () -> Unit,
    onVolumeClick: () -> Unit,
    onScheduleClick: () -> Unit,
    onAutoClick: () -> Unit
) {
    val status = GuardCopy.describe(
        mode = mode,
        armed = state.isMonitoring,
        charging = state.isCharging
    )
    val quiet = AlarmVolume.isTooQuiet(state.volumePercent)

    GuardHero(
        glyph = if (mode == ProtectionModeUI.PICKPOCKET)
            R.drawable.ic_pickpocket
        else
            R.drawable.ic_bolt,
        live = state.isMonitoring,
        headline = status.headline,
        support = status.support,
        shape = GuardShape.PHONE,
        fillFraction = if (state.isCharging) state.batteryPercent / 100f else 0f,
        caption = if (state.isCharging) "${state.batteryPercent}%" else null
    )

    Spacer(Modifier.height(28.dp))

    PanelStack {

        // One line, always here, so the alarm's loudness is never a surprise --
        // but it is a line, not a card with a headline and a slider in the way.
        // It turns and names the consequence when it drops too low to be heard.
        PanelRow(
            label = if (quiet) "Alarm is too quiet to turn heads" else "Alarm volume",
            value = "${state.volumePercent}%",
            icon = R.drawable.ic_volume,
            warn = quiet,
            onClick = onVolumeClick
        )

        if (mode == ProtectionModeUI.PICKPOCKET) {

            PanelRow(
                label = "Sensitivity",
                value = state.pickPocketMode.replaceFirstChar { it.uppercase() },
                onClick = onSensitivityClick
            )

            BetaNote("Test it before you rely on it.")

            Spacer(Modifier.height(6.dp))

            AutoArmShortcuts(
                title = "Arm it without asking",
                tiles = listOf(
                    AutoTile(
                        name = "On a schedule",
                        state = if (state.scheduleOn) "On" else "Off",
                        on = state.scheduleOn,
                        onClick = onScheduleClick
                    ),
                    AutoTile(
                        name = "When it reads a crowd",
                        state = if (state.autoOn) "On" else "Off",
                        on = state.autoOn,
                        onClick = onAutoClick
                    )
                )
            )
        }
    }
}

/**
 * Smart Safety: the one feature that guards the person rather than the phone,
 * which is why it is drawn inside a ring instead of a handset.
 *
 * Nothing of it runs in the background. The ring is lit while it is armed and
 * the light only walks it while a check-in is actually open — which is also
 * exactly when its foreground service is running, and at no other time.
 */
@Composable
fun SafetyPanel(
    state: HomeUiState,
    alarmArmed: Boolean,
    onManageContacts: () -> Unit,
    onNightGuardianClick: () -> Unit,
    onJourneyClick: () -> Unit
) {
    val status = GuardCopy.describeSafety(
        enabled = state.safetyOn,
        checkInOpen = state.safetyCheckInOpen,
        blockingCount = state.safetyBlocking,
        limited = state.safetyLimited
    )

    GuardHero(
        glyph = R.drawable.ic_safety_walk,
        live = state.safetyOn && state.safetyBlocking == 0,
        sweeping = state.safetyCheckInOpen,
        headline = status.headline,
        support = status.support,
        shape = GuardShape.RING
    )

    Spacer(Modifier.height(20.dp))

    Text(
        text = "For the walk home after dark, a cab on your own, a street you " +
                "don't know. Miss a check-in and the people you chose are told " +
                "where you are.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    Spacer(Modifier.height(24.dp))

    PanelStack {

        SafetySummary(
            contactCount = state.safetyContacts,
            maxContacts = SafetyRepository.MAX_CONTACTS,
            timeoutMinutes = state.safetyTimeoutMinutes,
            onManageContacts = onManageContacts
        )

        BetaNote("Test it before you rely on it.")

        Spacer(Modifier.height(6.dp))

        PanelRow(
            label = "Walk with me",
            value = if (state.journeyLabel.isNotBlank()) {
                "${state.journeyMinutesLeft} min left"
            } else "Off",
            onClick = onJourneyClick
        )

        AutoArmShortcuts(
            title = "Check on me without asking",
            tiles = listOf(
                AutoTile(
                    name = "Night Guardian",
                    state = when {
                        !state.guardianOn -> "Off"
                        state.safePlaces == 0 -> "Needs a safe place"
                        else -> "On"
                    },
                    on = state.guardianOn && state.safePlaces > 0,
                    onClick = onNightGuardianClick
                )
            )
        )

        if (alarmArmed) {
            Text(
                text = "Your alarm is still armed in the background.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }
}
