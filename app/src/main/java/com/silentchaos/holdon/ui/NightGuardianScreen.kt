package com.silentchaos.holdon.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.safety.NightGuardian
import com.silentchaos.holdon.safety.SafePlace
import com.silentchaos.holdon.ui.Components.BetaNote
import com.silentchaos.holdon.ui.Components.ChoiceChips
import com.silentchaos.holdon.ui.Components.SectionTitle
import com.silentchaos.holdon.ui.Components.SettingsCard
import com.silentchaos.holdon.ui.Components.SwitchRow
import com.silentchaos.holdon.ui.Components.WarningCard
import com.silentchaos.holdon.ui.viewmodel.NightGuardianViewModel

/**
 * Night Guardian: the first thing in HoldOn that speaks up without being asked.
 *
 * The screen's job is to make the rule obvious before it is switched on, so
 * nobody is surprised at one in the morning: after these hours, away from these
 * places, it asks if you're all right, and if you don't answer, the people you
 * chose are told where you are.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightGuardianScreen(
    onBackClick: () -> Unit,
    onContactsClick: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: NightGuardianViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings

    var showAddPlace by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Night Guardian") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // Above the switch, not below it: a greyed-out toggle with the
            // reason underneath reads as a broken switch, and that is exactly
            // how it was reported.
            if (!settings.masterEnabled) {
                WarningCard(
                    text = "Smart Safety is off, so this can't be turned on yet.",
                    action = "Go back and turn it on",
                    onAction = onBackClick
                )
            }

            SettingsCard {
                SwitchRow(
                    title = "Check on me at night",
                    subtitle = if (settings.masterEnabled) {
                        "After the hours below, when you're away from every safe place, " +
                                "HoldOn asks if you're all right."
                    } else {
                        "Turn Smart Safety on first — this runs on top of it."
                    },
                    checked = settings.guardianEnabled,
                    onCheckedChange = { viewModel.setEnabled(it) },
                    enabled = settings.masterEnabled
                )
            }

            SettingsCard {
                Text(
                    text = "What happens",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "A notification asks if you're all right. Answer it and nothing " +
                            "happens — nobody is told you were asked. Ignore it for " +
                            "${settings.checkInTimeoutMinutes} minutes and your trusted " +
                            "contacts get a message with where you are.\n\n" +
                            "It won't badger you. Every time you answer, the next question " +
                            "waits twice as long — half an hour, then an hour, then two — and " +
                            "\"Not tonight\" stops them until morning. On the Wi-Fi of a safe " +
                            "place it never asks at all.\n\n" +
                            "Nothing runs in between. HoldOn wakes up, looks once, and goes " +
                            "back to sleep.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            BetaNote("Test it before you rely on it.")

            SectionTitle("Hours")

            SettingsCard {
                Text(
                    text = NightGuardian.windowText(
                        settings.guardianStartMinutes, settings.guardianEndMinutes
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Starts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChoiceChips(
                    options = listOf(19, 20, 21, 22, 23),
                    selected = settings.guardianStartMinutes / 60,
                    label = { "%02d:00".format(it) },
                    onSelect = { viewModel.setWindow(it * 60, settings.guardianEndMinutes) },
                    enabled = settings.guardianEnabled
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Ends",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChoiceChips(
                    options = listOf(4, 5, 6, 7, 8),
                    selected = settings.guardianEndMinutes / 60,
                    label = { "%02d:00".format(it) },
                    onSelect = { viewModel.setWindow(settings.guardianStartMinutes, it * 60) },
                    enabled = settings.guardianEnabled
                )
            }

            SectionTitle("How often it asks")

            SettingsCard {
                ChoiceChips(
                    options = NightGuardian.INTERVAL_CHOICES,
                    selected = settings.guardianIntervalMinutes,
                    label = { "$it min" },
                    onSelect = { viewModel.setInterval(it) },
                    enabled = settings.guardianEnabled,
                    hint = "Longer means fewer interruptions and a longer gap before anyone " +
                            "notices something is wrong."
                )
            }

            SectionTitle("Safe places")

            if (state.places.isEmpty()) {
                WarningCard(
                    text = "No safe places saved. Until there is one, HoldOn can't tell home " +
                            "from a street you don't know — so it will never ask.",
                    action = "Save where I am now",
                    onAction = { showAddPlace = true }
                )
            }

            state.places.forEach { place ->
                SafePlaceRow(
                    place = place,
                    onAddWifi = { viewModel.attachWifi(place) },
                    onRemove = { viewModel.removePlace(place.id) }
                )
            }

            if (state.canAddPlace) {
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Add this place", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Saves where the phone is standing, and nothing else.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showAddPlace = true }) { Text("Save") }
                    }
                }
            }

            if (!viewModel.hasBackgroundLocation()) {
                WarningCard(
                    text = "HoldOn can only read your location while it's open. Night Guardian " +
                            "runs with the app closed, so without \"Allow all the time\" it " +
                            "will never ask.",
                    action = "Open location settings",
                    onAction = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    }
                )
            }

            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Who gets told", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "An unanswered check-in goes to your trusted contacts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onContactsClick) { Text("Manage") }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAddPlace) {
        AddSafePlaceDialog(
            currentWifi = viewModel.currentWifi(),
            onDismiss = { showAddPlace = false },
            onSave = { label, radius, includeWifi ->
                viewModel.addPlaceHere(label, radius, includeWifi)
                showAddPlace = false
            }
        )
    }

    state.problem?.let { problem ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissProblem() },
            title = { Text("Couldn't save this place") },
            text = { Text(problem) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissProblem() }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun SafePlaceRow(
    place: SafePlace,
    onAddWifi: () -> Unit,
    onRemove: () -> Unit
) {
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(place.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        place.wifiSsid.isNotBlank() && place.radiusMeters > 0 ->
                            "On ${place.wifiSsid}, or within ${place.radiusMeters} m"
                        place.wifiSsid.isNotBlank() -> "Recognised by Wi-Fi: ${place.wifiSsid}"
                        else -> "Anywhere within ${place.radiusMeters} m counts as here"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (place.wifiSsid.isBlank()) {
                TextButton(onClick = onAddWifi) { Text("Add Wi-Fi") }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = "Remove ${place.label}")
            }
        }
    }
}

@Composable
private fun AddSafePlaceDialog(
    currentWifi: String,
    onDismiss: () -> Unit,
    onSave: (String, Int, Boolean) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var radius by remember { mutableIntStateOf(SafePlace.DEFAULT_RADIUS) }
    var includeWifi by remember { mutableStateOf(currentWifi.isNotBlank()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save this place") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "HoldOn saves the spot the phone is standing in right now. No address, " +
                            "no map, nothing leaves the phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(24) },
                    label = { Text("Name it") },
                    placeholder = { Text("Home") },
                    singleLine = true
                )
                Text("How far around it still counts", style = MaterialTheme.typography.bodySmall)
                ChoiceChips(
                    options = SafePlace.RADIUS_CHOICES,
                    selected = radius,
                    label = { "$it m" },
                    onSelect = { radius = it }
                )

                if (currentWifi.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { includeWifi = !includeWifi }
                    ) {
                        Checkbox(checked = includeWifi, onCheckedChange = { includeWifi = it })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Also recognise $currentWifi",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Being on this Wi-Fi proves you're here even when the phone " +
                                        "can't get a location indoors. It's the main reason " +
                                        "this won't wake you at home.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(label, radius, includeWifi) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
