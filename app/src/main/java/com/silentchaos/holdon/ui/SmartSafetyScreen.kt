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
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.silentchaos.holdon.safety.SmartSafetyController
import com.silentchaos.holdon.ui.Components.SectionTitle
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
fun SmartSafetyScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val viewModel: SmartSafetyViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val health = state.health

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
                                    "EARLY",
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
                        Text(
                            "What works today",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "This is the foundation: the switch, the monitor and this health " +
                                    "check. Trusted contacts, safety check-ins, Night Guardian and " +
                                    "journey monitoring are being added one at a time. Nothing here " +
                                    "will contact anyone yet — when it can, this card will say so.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )
                    }
                }
            }

            // ---------- Things to fix first ----------
            if (health.blocking.isNotEmpty()) {
                SectionTitle("Needs your attention")
                health.blocking.forEach { item ->
                    com.silentchaos.holdon.ui.Components.WarningCard(
                        text = "${item.area.title}: ${item.detail}",
                        action = item.fix ?: "Open settings"
                    ) { openAppSettings() }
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
