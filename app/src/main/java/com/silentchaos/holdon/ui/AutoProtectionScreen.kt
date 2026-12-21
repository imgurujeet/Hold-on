package com.silentchaos.holdon.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.auto.CheckInterval
import com.silentchaos.holdon.auto.CrowdSensitivity
import com.silentchaos.holdon.auto.RiskScorer
import com.silentchaos.holdon.schedule.ScheduleSensitivity
import com.silentchaos.holdon.ui.Components.ChoiceChips
import com.silentchaos.holdon.ui.Components.SectionTitle
import com.silentchaos.holdon.ui.Components.SettingsCard
import com.silentchaos.holdon.ui.Components.SwitchRow
import com.silentchaos.holdon.ui.Components.TopBarSettingScreen
import com.silentchaos.holdon.ui.Components.WarningCard
import com.silentchaos.holdon.ui.viewmodel.AutoProtectionViewModel
import com.silentchaos.holdon.ui.viewmodel.TestScanState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AutoProtectionScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val viewModel: AutoProtectionViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val s = state.settings
    val rt = state.runtime
    val learning = state.learning
    val perms = state.permissions

    var showDisclosure by remember { mutableStateOf(false) }
    var askedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        askedOnce = true
        viewModel.refresh()
    }

    fun requestMissing() {
        val missing = viewModel.missingPermissions()
        if (missing.isEmpty()) return
        if (askedOnce) {
            // Android stops showing the dialog after repeated denials: go to app settings
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:${context.packageName}"))
            )
        } else {
            permissionLauncher.launch(missing)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopBarSettingScreen(
                onBackClick = onBackClick,
                screenWidth = configuration.screenWidthDp,
                screenHeight = configuration.screenHeightDp,
                title = "Auto protection"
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
                    Icon(Icons.Default.Groups, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto protection", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    "BETA",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            if (s.enabled) rt.status.ifBlank { "Starting…" } else "Off",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (rt.sessionActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    Switch(
                        checked = s.enabled,
                        onCheckedChange = { on ->
                            if (on && !s.disclosureAccepted) showDisclosure = true
                            else {
                                viewModel.setEnabled(on)
                                if (on) requestMissing()
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Turns pickpocket protection on by itself when you're somewhere crowded, " +
                            "like a packed bus, train or market, and off again when it clears.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            // ---------- Permissions & warnings ----------
            if (s.enabled) {
                val needBt = s.useCrowd && perms.bleSupported && !perms.bluetooth
                val needActivity = s.useMotion && !perms.activity
                if (needBt || needActivity) {
                    WarningCard(
                        text = listOfNotNull(
                            "\"Nearby devices\" (to count devices around you)".takeIf { needBt },
                            "\"Physical activity\" (to know when you're travelling)".takeIf { needActivity }
                        ).joinToString(" and ", prefix = "Allow ") + ".",
                        action = "Allow"
                    ) { requestMissing() }
                }
                if (s.useCrowd && perms.bleSupported && perms.bluetooth && !perms.bluetoothOn) {
                    WarningCard(
                        text = "Bluetooth is off. Auto protection will use movement only until you turn it on.",
                        action = "Settings"
                    ) { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                }
                if (!perms.exactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    WarningCard(
                        text = "Allow \"Alarms & reminders\" so checks run on time and protection " +
                                "can turn on by itself.",
                        action = "Allow"
                    ) {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                }
                if (!perms.notifications) {
                    WarningCard(
                        text = "Notifications are off. You won't be told when auto protection turns on.",
                        action = "Turn on"
                    ) {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        )
                    }
                }
            }

            // ---------- Live view ----------
            SectionTitle("Right now")
            SettingsCard {
                Text("Crowd score", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (rt.score / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${rt.score}/100 · turns on at ${RiskScorer.armThreshold(learning.bias)}, " +
                            "off below ${RiskScorer.clearThreshold(learning.bias)}" +
                            if (learning.bias != 0) " (tuned by your corrections)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(12.dp))
                InfoRow(
                    "Nearby devices",
                    if (rt.nearbyDevices >= 0) "${rt.nearbyDevices} (${rt.totalDevices} seen)" else "–"
                )
                InfoRow("Movement", if (s.useMotion) rt.motion.label else "Not used")
                InfoRow("Last check", if (rt.lastCheckAt > 0) ago(state.now - rt.lastCheckAt) else "Not yet")

                if (rt.snoozeUntil > state.now) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Paused until ${clock(rt.snoozeUntil)}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::resumeFromSnooze) { Text("Resume now") }
                    }
                }

                if (perms.bleSupported) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                if (!perms.bluetooth) requestMissing() else viewModel.runTestScan()
                            },
                            enabled = state.testScan != TestScanState.Running
                        ) {
                            if (state.testScan == TestScanState.Running) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Scanning…")
                            } else Text("Test scan now")
                        }
                    }
                    (state.testScan as? TestScanState.Done)?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // ---------- Signals ----------
            SectionTitle("What to watch")
            SettingsCard {
                SwitchRow(
                    title = "Crowd detection (Bluetooth)",
                    subtitle = if (perms.bleSupported)
                        "Counts phones, earbuds and watches within about 2–3 m. Nothing is stored."
                    else "Needs Android 12 or newer on a phone with Bluetooth LE.",
                    checked = s.useCrowd && perms.bleSupported,
                    enabled = perms.bleSupported,
                    onCheckedChange = { on ->
                        viewModel.update { it.copy(useCrowd = on) }
                    }
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Movement detection",
                    subtitle = "Knows when you're walking or on a bus or train, using Google Play " +
                            "services' low-power activity detection.",
                    checked = s.useMotion,
                    onCheckedChange = { on -> viewModel.update { it.copy(useMotion = on) } }
                )
                if (!s.useCrowd || !perms.bleSupported) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Without crowd detection, protection turns on when you're travelling in a vehicle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SectionTitle("Crowd sensitivity")
            SettingsCard {
                ChoiceChips(
                    options = CrowdSensitivity.entries,
                    selected = s.crowdSensitivity,
                    label = { it.label },
                    onSelect = { v -> viewModel.update { it.copy(crowdSensitivity = v) } },
                    enabled = s.useCrowd && perms.bleSupported,
                    hint = "${s.crowdSensitivity.hint} · ${s.crowdSensitivity.deviceThreshold}+ devices nearby"
                )
            }

            SectionTitle("How often to check")
            SettingsCard {
                ChoiceChips(
                    options = CheckInterval.entries,
                    selected = s.interval,
                    label = { it.label },
                    onSelect = { v -> viewModel.update { it.copy(interval = v) } },
                    hint = "${s.interval.hint}. Each check is one 5-second Bluetooth scan. Checks slow " +
                            "down while you're still, stop on Wi-Fi or while charging, and a quick " +
                            "second check confirms a crowd before turning on."
                )
            }

            // ---------- Behaviour ----------
            SectionTitle("Behaviour")
            SettingsCard {
                SwitchRow(
                    title = "Pause while on Wi-Fi",
                    subtitle = "Most people only join Wi-Fi at home, work or trusted places. " +
                            "Turn off if you use public Wi-Fi on the go.",
                    checked = s.pauseOnWifi,
                    onCheckedChange = { on -> viewModel.update { it.copy(pauseOnWifi = on) } }
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Turn off when the crowd clears",
                    subtitle = "After ${RiskScorer.CLEAR_STREAK} quiet checks in a row. Never during an " +
                            "active alert or a scheduled window.",
                    checked = s.autoOff,
                    onCheckedChange = { on -> viewModel.update { it.copy(autoOff = on) } }
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Notify me",
                    subtitle = "Show a notification when auto protection turns on or off",
                    checked = s.notify,
                    onCheckedChange = { on -> viewModel.update { it.copy(notify = on) } }
                )
            }

            SectionTitle("After you turn it off yourself, pause auto mode for")
            SettingsCard {
                ChoiceChips(
                    options = listOf(30, 60, 120, 240),
                    selected = s.snoozeMinutes,
                    label = { if (it < 60) "$it min" else "${it / 60} h" },
                    onSelect = { v -> viewModel.update { it.copy(snoozeMinutes = v) } },
                    hint = "So it doesn't turn straight back on while you're still in the crowd."
                )
            }

            SectionTitle("Detection sensitivity while auto protection is on")
            SettingsCard {
                ChoiceChips(
                    options = ScheduleSensitivity.entries,
                    selected = s.detectionSensitivity,
                    label = { it.label },
                    onSelect = { v -> viewModel.update { it.copy(detectionSensitivity = v) } },
                    hint = "How easily a pull from your pocket triggers the alarm."
                )
            }

            // ---------- Learning ----------
            SectionTitle("Learning from you")
            SettingsCard {
                SwitchRow(
                    title = "Learn from my corrections",
                    subtitle = "If you turn protection straight back off, auto mode waits for a " +
                            "bigger crowd next time. If you arm it by hand while auto mode saw no " +
                            "crowd, it turns on sooner. All on your phone, no accounts, no uploads.",
                    checked = s.learnFromOverrides,
                    onCheckedChange = { on -> viewModel.update { it.copy(learnFromOverrides = on) } }
                )
                if (learning.corrections > 0) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                    InfoRow("Tuning", learning.label)
                    InfoRow(
                        "Turned off too soon",
                        "${learning.falseAlarms} time${if (learning.falseAlarms == 1) "" else "s"}"
                    )
                    InfoRow(
                        "Armed by hand",
                        "${learning.misses} time${if (learning.misses == 1) "" else "s"}"
                    )
                    if (learning.lastLearnedAt > 0L) {
                        InfoRow("Last learned", ago(state.now - learning.lastLearnedAt))
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.resetLearning() }) {
                        Text("Reset learning")
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Nothing learned yet. HoldOn only adjusts after you correct it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }

            // ---------- Privacy ----------
            SectionTitle("Privacy & battery")
            SettingsCard {
                listOf(
                    "Everything happens on your phone. Nothing is uploaded.",
                    "Learning is a single number tuned by your own corrections. No profiles, no history of where you've been.",
                    "Bluetooth scans only count devices. Names and addresses are thrown away after each scan.",
                    "HoldOn never uses Bluetooth scans to find your location.",
                    "Between checks nothing runs. A background service starts only once protection turns on."
                ).forEach {
                    Text(
                        "• $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text("Before you turn this on") },
            text = {
                Text(
                    "Auto protection checks your surroundings every few minutes:\n\n" +
                            "• Bluetooth: counts nearby phones, earbuds and watches to tell if " +
                            "you're in a crowd. It doesn't identify or store them.\n\n" +
                            "• Physical activity: knows if you're walking or on a bus or train, " +
                            "using Google Play services.\n\n" +
                            "This runs in the background even when the app is closed. " +
                            "Everything stays on your phone. You can turn it off at any time."
                )
            },
            confirmButton = {
                FilledTonalButton(onClick = {
                    showDisclosure = false
                    viewModel.acceptDisclosureAndEnable()
                    requestMissing()
                }) { Text("Agree and turn on") }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosure = false }) { Text("Not now") }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
    }
}

private fun ago(ms: Long): String = when {
    ms < 60_000 -> "Just now"
    ms < 3_600_000 -> "${ms / 60_000} min ago"
    else -> "${ms / 3_600_000} h ago"
}

private fun clock(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
