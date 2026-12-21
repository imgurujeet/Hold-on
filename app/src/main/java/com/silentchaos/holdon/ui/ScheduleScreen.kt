package com.silentchaos.holdon.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.schedule.ProtectionSchedule
import com.silentchaos.holdon.schedule.ScheduleSensitivity
import com.silentchaos.holdon.schedule.formatMinutes
import com.silentchaos.holdon.ui.Components.SectionTitle
import com.silentchaos.holdon.ui.Components.SettingsCard
import com.silentchaos.holdon.ui.Components.SwitchRow
import com.silentchaos.holdon.ui.Components.TopBarSettingScreen
import com.silentchaos.holdon.ui.Components.WarningCard
import com.silentchaos.holdon.ui.viewmodel.ScheduleViewModel
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ScheduleScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val viewModel: ScheduleViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings

    // null = closed, otherwise the schedule being edited (new or existing)
    var editing by remember { mutableStateOf<ProtectionSchedule?>(null) }
    var isNew by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopBarSettingScreen(
                onBackClick = onBackClick,
                screenWidth = configuration.screenWidthDp,
                screenHeight = configuration.screenHeightDp,
                title = "Scheduled protection"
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

            // ---------- Master switch + live status ----------
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Scheduled protection",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            state.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.isWindowActive)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = viewModel::setEnabled
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Pickpocket protection turns on automatically during the times you choose. " +
                            "Nothing runs between windows, so it uses no extra battery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            // ---------- Permission warnings ----------
            if (settings.enabled && !state.exactAlarmsAllowed &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            ) {
                WarningCard(
                    text = "Allow \"Alarms & reminders\" so protection starts exactly on time. " +
                            "Without it, Android may delay it or ask you to start it with a tap.",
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

            if (settings.enabled && !state.notificationsAllowed) {
                WarningCard(
                    text = "Notifications are off. You won't see when scheduled protection " +
                            "starts, ends or needs a tap.",
                    action = "Turn on"
                ) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
            }

            // ---------- Windows ----------
            SectionTitle("Protection windows")

            if (state.loaded && settings.schedules.isEmpty()) {
                Text(
                    "No windows yet. Add your commute, a market trip or a night out.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            settings.schedules.forEach { schedule ->
                ScheduleRow(
                    schedule = schedule,
                    masterEnabled = settings.enabled,
                    onToggle = { viewModel.toggle(schedule, it) },
                    onClick = {
                        isNew = false
                        editing = schedule
                    }
                )
            }

            OutlinedButton(
                onClick = {
                    isNew = true
                    editing = ProtectionSchedule()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add window")
            }

            // ---------- Behaviour ----------
            SectionTitle("Behaviour")

            SettingsCard {
                SwitchRow(
                    title = "Notify on start and end",
                    subtitle = "Show a notification when a window turns protection on or off",
                    checked = settings.notifyOnChange,
                    onCheckedChange = viewModel::setNotify
                )
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Turn off when the window ends",
                    subtitle = "If off, protection stays on until you disarm it yourself. " +
                            "An alarm that is already ringing is never stopped automatically.",
                    checked = settings.autoStopAtEnd,
                    onCheckedChange = viewModel::setAutoStop
                )
            }

            // ---------- Good to know ----------
            SectionTitle("Good to know")
            SettingsCard {
                listOf(
                    "If you start or disarm protection yourself, your choice wins until the next window.",
                    "Pickpocket protection can't run while charging. If a window starts while " +
                            "you're plugged in, you'll get a notification instead.",
                    "If charger protection is already on, a window won't replace it.",
                    "After a restart, HoldOn asks you to resume a window that's in progress."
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

    editing?.let { schedule ->
        ScheduleEditorDialog(
            initial = schedule,
            isNew = isNew,
            onDismiss = { editing = null },
            onSave = {
                viewModel.save(it)
                editing = null
            },
            onDelete = {
                viewModel.delete(schedule.id)
                editing = null
            }
        )
    }
}

// ------------------------------------------------------------------
// Rows & cards
// ------------------------------------------------------------------

@Composable
private fun ScheduleRow(
    schedule: ProtectionSchedule,
    masterEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val dim = if (masterEnabled && schedule.enabled) 1f else 0.5f
    SettingsCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    schedule.timeRangeText(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim)
                )
                Text(
                    "${schedule.displayName()} · ${schedule.daysText()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f * dim)
                )
                if (schedule.sensitivity != ScheduleSensitivity.APP_DEFAULT) {
                    Text(
                        "Sensitivity: ${schedule.sensitivity.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = dim)
                    )
                }
            }
            Switch(checked = schedule.enabled, onCheckedChange = onToggle)
        }
    }
}

// ------------------------------------------------------------------
// Editor
// ------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorDialog(
    initial: ProtectionSchedule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProtectionSchedule) -> Unit,
    onDelete: () -> Unit
) {
    var label by remember { mutableStateOf(initial.label) }
    var start by remember { mutableIntStateOf(initial.startMinutes) }
    var end by remember { mutableIntStateOf(initial.endMinutes) }
    var days by remember { mutableStateOf(initial.days) }
    var sensitivity by remember { mutableStateOf(initial.sensitivity) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    val error = when {
        start == end -> "Start and end can't be the same time"
        days.isEmpty() -> "Pick at least one day"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New window" else "Edit window") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(30) },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("Morning commute") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField("Starts", start, Modifier.weight(1f)) { pickingStart = true }
                    TimeField("Ends", end, Modifier.weight(1f)) { pickingStart = false }
                }
                if (end < start) {
                    Text(
                        "Ends the next day",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text("Repeat on", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DayOfWeek.entries.forEach { day ->
                        val selected = day.value in days
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    days = if (selected) days - day.value else days + day.value
                                }
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { days = setOf(1, 2, 3, 4, 5) }) { Text("Weekdays") }
                    TextButton(onClick = { days = setOf(6, 7) }) { Text("Weekends") }
                    TextButton(onClick = { days = (1..7).toSet() }) { Text("Every day") }
                }

                Text("Sensitivity", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScheduleSensitivity.entries.forEach { option ->
                        FilterChip(
                            selected = sensitivity == option,
                            onClick = { sensitivity = option },
                            label = { Text(option.label) }
                        )
                    }
                }
                Text(
                    when (sensitivity) {
                        ScheduleSensitivity.APP_DEFAULT -> "Uses the mode chosen on the home screen."
                        ScheduleSensitivity.NORMAL -> "Fewer false alarms. Good for calm places."
                        ScheduleSensitivity.CROWDED -> "Balanced for buses, trains and markets."
                        ScheduleSensitivity.HIGH -> "Reacts to small movements, with a short time to unlock."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                if (!isNew) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Delete window", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                enabled = error == null,
                onClick = {
                    onSave(
                        initial.copy(
                            label = label.trim(),
                            startMinutes = start,
                            endMinutes = end,
                            days = days,
                            sensitivity = sensitivity
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    pickingStart?.let { isStart ->
        TimePickerDialog(
            initialMinutes = if (isStart) start else end,
            onDismiss = { pickingStart = null },
            onConfirm = { minutes ->
                if (isStart) start = minutes else end = minutes
                pickingStart = null
            }
        )
    }
}

@Composable
private fun TimeField(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(formatMinutes(minutes), style = MaterialTheme.typography.headlineSmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val context = LocalContext.current
    val pickerState = rememberTimePickerState(
        initialHour = initialMinutes / 60,
        initialMinute = initialMinutes % 60,
        is24Hour = DateFormat.is24HourFormat(context)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) {
                Text("OK")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
