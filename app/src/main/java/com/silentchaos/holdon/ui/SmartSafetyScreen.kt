package com.silentchaos.holdon.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.safety.HealthArea
import com.silentchaos.holdon.safety.HealthItem
import com.silentchaos.holdon.safety.HealthStatus
import com.silentchaos.holdon.safety.CheckInPolicy
import com.silentchaos.holdon.safety.SafetyEvent
import com.silentchaos.holdon.safety.SafetyLocation
import com.silentchaos.holdon.safety.SendAlertActivity
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.SmartSafetyController
import com.silentchaos.holdon.ui.Components.ChoiceChips
import com.silentchaos.holdon.ui.Components.SectionTitle
import com.silentchaos.holdon.ui.Components.SwitchRow
import com.silentchaos.holdon.ui.Components.WarningCard
import com.silentchaos.holdon.ui.Components.SettingsCard
import com.silentchaos.holdon.ui.Components.TopBarSettingScreen
import com.silentchaos.holdon.ui.viewmodel.SmartSafetyViewModel

/**
 * The Smart Safety dashboard: the master switch, what is actually running, and
 * Protection Health.
 *
 * Night Guardian, Route Guardian, trusted contacts and the rest arrive in later
 * phases as their own cards on this screen — the layout is built to grow.
 */
@Composable
fun SmartSafetyScreen(
    onBackClick: () -> Unit,
    onContactsClick: () -> Unit,
    onNightGuardianClick: () -> Unit,
    onJourneyClick: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val viewModel: SmartSafetyViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val health = state.health

    var nameDraft by remember(state.settings.displayName) {
        mutableStateOf(state.settings.displayName)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refresh() }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    // Turning the switch on without location access can't start monitoring, so
    // ask for it immediately rather than leaving the user on a broken screen.
    LaunchedEffect(state.lastActivation) {
        if (state.lastActivation == SmartSafetyController.Activation.NEEDS_LOCATION_PERMISSION) {
            viewModel.missingLocationPermissions()
                .takeIf { it.isNotEmpty() }
                ?.let { permissionLauncher.launch(it) }
        }
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        )
    }

    Scaffold(
        topBar = {
            TopBarSettingScreen(
                onBackClick = onBackClick,
                screenWidth = configuration.screenWidthDp,
                screenHeight = configuration.screenHeightDp,
                title = "Smart Safety"
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // ---------- Master switch ----------
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Smart Safety", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    "Beta",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            if (state.settings.masterEnabled) health.summary else "Off",
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor(health.overall, state.settings.masterEnabled)
                        )
                    }
                    Switch(
                        checked = state.settings.masterEnabled,
                        onCheckedChange = { viewModel.setEnabled(it) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Personal safety for night walks, solo journeys and unfamiliar places. " +
                            "Separate from your anti-theft protection — turning this off never " +
                            "disarms charger or pickpocket protection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
            }

            // ---------- A check-in waiting for an answer ----------
            state.openSession?.let { session ->
                val secondsLeft = CheckInPolicy.secondsLeft(session, state.now)
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Are you OK?", style = MaterialTheme.typography.titleMedium)
                            Text(
                                session.checkInReason.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.settings.escalationEnabled && state.contacts.isNotEmpty())
                            "Answer within ${secondsLeft / 60}:${"%02d".format(secondsLeft % 60)} " +
                                    "or an alert will be prepared for " +
                                    state.contacts.joinToString(" and ") { it.displayName } + "."
                        else if (state.contacts.isEmpty())
                            "Nobody will be contacted: you haven't added a trusted contact."
                        else
                            "Escalation is switched off, so nobody will be contacted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.markSafe() },
                            modifier = Modifier.weight(1f)
                        ) { Text("I'm safe") }
                        OutlinedButton(
                            onClick = { viewModel.requestHelp() },
                            modifier = Modifier.weight(1f)
                        ) { Text("I need help") }
                    }
                }
            }

            // ---------- Honest statement of what this build can do ----------
            SettingsCard {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Info,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("What works today", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Trusted contacts, check-ins and escalation work now — try them " +
                                    "with the test button below. Night Guardian can raise a " +
                                    "check-in on its own, late at night, when you're away from " +
                                    "your safe places. Journey monitoring is the next phase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                    }
                }
            }

            // ---------- Things to fix first ----------
            if (state.settings.masterEnabled && health.blocking.isNotEmpty()) {
                SectionTitle("Needs your attention")
                health.blocking.forEach { item ->
                    com.silentchaos.holdon.ui.Components.WarningCard(
                        text = "${item.area.title}: ${item.detail}",
                        action = item.fix ?: "Open settings"
                    ) { openAppSettings() }
                }
            }

            // ---------- Journeys ----------
            SectionTitle("While you're out")
            SettingsCard(modifier = Modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.DirectionsWalk, null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Walk with me", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            state.journey?.takeIf { it.isOpen }?.let {
                                "Watching your journey to ${it.label}"
                            } ?: "Say where you're going and by when. Arrive and it ends itself.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    TextButton(onClick = onJourneyClick) {
                        Text(if (state.journey?.isOpen == true) "Open" else "Start")
                    }
                }
            }

            // ---------- Night Guardian ----------
            SectionTitle("Check on me without asking")
            SettingsCard(modifier = Modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Night Guardian", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            when {
                                !state.settings.guardianEnabled ->
                                    "Off — nothing raises a check-in by itself"
                                state.safePlaces.isEmpty() ->
                                    "On, but it needs a safe place before it can ever ask"
                                else -> "On, " + com.silentchaos.holdon.safety.NightGuardian
                                    .windowText(
                                        state.settings.guardianStartMinutes,
                                        state.settings.guardianEndMinutes
                                    ) + ", away from your safe places"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    TextButton(onClick = onNightGuardianClick) { Text("Open") }
                }
            }

            // ---------- Trusted contacts ----------
            SectionTitle("Trusted contacts")
            SettingsCard(modifier = Modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.People, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when (state.contacts.size) {
                                0 -> "Nobody added yet"
                                else -> state.contacts.joinToString(", ") { it.displayName }
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            if (state.contacts.isEmpty())
                                "An escalation would have nowhere to go"
                            else "${state.contacts.size} of ${SafetyRepository.MAX_CONTACTS} added",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    TextButton(onClick = onContactsClick) {
                        Text(if (state.contacts.isEmpty()) "Add" else "Manage")
                    }
                }
            }

            // ---------- Check-in settings ----------
            SectionTitle("Safety check-ins")
            SettingsCard {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Your name in alerts") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Used as \"<name> has not answered a safety check-in\". Left blank, the " +
                            "message says \"someone who added you as their trusted contact\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                if (nameDraft.trim() != state.settings.displayName) {
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { viewModel.setDisplayName(nameDraft) }) {
                        Text("Save name")
                    }
                }
            }

            SettingsCard {
                Text("Time to answer a check-in", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                ChoiceChips(
                    options = CheckInPolicy.TIMEOUT_CHOICES,
                    selected = state.settings.checkInTimeoutMinutes,
                    label = { "$it min" },
                    onSelect = { v -> viewModel.update { it.copy(checkInTimeoutMinutes = v) } },
                    hint = "How long you get before your contacts are alerted. Shorter is safer " +
                            "but more likely to go off when you simply didn't see the phone."
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Alert my contacts if I don't answer",
                    subtitle = "Off means check-ins still appear and are recorded, but nobody " +
                            "is ever contacted automatically.",
                    checked = state.settings.escalationEnabled,
                    onCheckedChange = { on -> viewModel.update { it.copy(escalationEnabled = on) } }
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Include my location in alerts",
                    subtitle = "Adds the last known position and a map link. Off, the message " +
                            "says the location isn't available.",
                    checked = state.settings.shareLocationInAlerts,
                    onCheckedChange = { on ->
                        viewModel.update { it.copy(shareLocationInAlerts = on) }
                    }
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Show a card on the lock screen during an alert",
                    subtitle = "So someone who finds your phone can see where you are and who " +
                            "to call, with no signal and no unlocking. It appears only while " +
                            "an alert is live, never the rest of the time.",
                    checked = state.settings.emergencyCardEnabled,
                    onCheckedChange = { on ->
                        viewModel.update { it.copy(emergencyCardEnabled = on) }
                    }
                )
            }

            // ---------- The phone's own emergency features ----------
            SettingsCard(modifier = Modifier) {
                Text("Your phone can do this too", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Android has Emergency SOS and an emergency card of its own, and they " +
                            "reach services HoldOn can't: emergency calls work on most " +
                            "networks even with no SIM, and your medical details and " +
                            "emergency contacts can show on the lock screen permanently. " +
                            "Worth setting up alongside this.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = {
                    // Not every phone has this screen, so a failure here is
                    // normal rather than a bug: fall back to settings.
                    val intent = android.content.Intent("android.settings.EMERGENCY_SETTINGS")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }.onFailure {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_SETTINGS)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }) { Text("Open emergency settings") }
            }

            // ---------- An alert that never got out ----------
            state.pendingAlert?.takeIf { it.isWaiting }?.let { pending ->
                WarningCard(
                    text = "An alert from ${SafetyLocation.formatTime(pending.composedAt)} " +
                            "still hasn't gone out. HoldOn keeps checking for a way to send " +
                            "it and will tell you the moment there is one.",
                    action = "Send it now"
                ) {
                    context.startActivity(
                        android.content.Intent(context, SendAlertActivity::class.java)
                    )
                }
            }

            // ---------- Try it ----------
            SettingsCard {
                Text("Try a check-in", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Runs the real flow, labelled as a test the whole way through: a check-in " +
                            "notification now, and if you ignore it, a test alert ready to send " +
                            "after ${state.settings.checkInTimeoutMinutes} minutes. Your contacts " +
                            "are told it's a test.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { viewModel.runTestCheckIn() },
                    enabled = state.settings.masterEnabled && state.openSession == null
                ) {
                    Text(
                        if (!state.settings.masterEnabled) "Turn Smart Safety on first"
                        else if (state.openSession != null) "A check-in is already open"
                        else "Run a test check-in"
                    )
                }
            }

            // ---------- Protection Health ----------
            SectionTitle("Protection Health")
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        statusIcon(health.overall),
                        null,
                        tint = statusColor(health.overall, state.settings.masterEnabled)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(health.overall.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            health.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                health.items.forEach { item ->
                    HealthRow(item) { openAppSettings() }
                }
            }

            // ---------- History ----------
            SectionTitle("Safety history")
            SettingsCard {
                if (state.events.isEmpty()) {
                    Text(
                        "Nothing yet. Check-ins, answers and alerts are recorded here, on this " +
                                "phone only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                } else {
                    state.events.take(8).forEach { event ->
                        EventRow(event)
                    }
                    if (state.events.size > 8) {
                        Text(
                            "+ ${state.events.size - 8} older",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.clearHistory() }) { Text("Clear history") }
                }
            }

            // ---------- Anti-theft, for context ----------
            SectionTitle("Anti-theft protection")
            SettingsCard {
                Text(
                    if (state.antiTheftRunning) "Running now" else "Not running",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Charger, pickpocket, schedules and auto protection are controlled from the " +
                            "home screen and their own settings. Smart Safety never changes them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EventRow(event: SafetyEvent) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                event.escalationLevel?.label ?: event.level,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
            Text(
                SafetyLocation.formatTime(event.at),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        Text(
            event.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun HealthRow(item: HealthItem, onFix: () -> Unit) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Icon(
            statusIcon(item.status),
            contentDescription = item.status.label,
            tint = statusColor(item.status, true),
            modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.area.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
            )
            Text(
                item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            if (item.status.isBlocking && item.fix != null && item.area != HealthArea.MASTER_SWITCH) {
                TextButton(onClick = onFix, contentPadding = androidx.compose.foundation.layout
                    .PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                    Text(item.fix)
                }
            }
        }
    }
}

private fun statusIcon(status: HealthStatus): ImageVector = when (status) {
    HealthStatus.READY -> Icons.Default.CheckCircle
    HealthStatus.LIMITED -> Icons.Default.Warning
    else -> Icons.Default.Error
}

@Composable
private fun statusColor(status: HealthStatus, enabled: Boolean): Color = when {
    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    status == HealthStatus.READY -> MaterialTheme.colorScheme.primary
    status == HealthStatus.LIMITED -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.error
}
