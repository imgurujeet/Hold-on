package com.silentchaos.holdon.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Recommend
import com.silentchaos.holdon.safety.RouteChoice
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.safety.RouteGuardian
import com.silentchaos.holdon.safety.SafePlace
import com.silentchaos.holdon.safety.SavedRoute
import com.silentchaos.holdon.ui.Components.BetaNote
import com.silentchaos.holdon.ui.Components.ChoiceChips
import com.silentchaos.holdon.ui.Components.SectionTitle
import com.silentchaos.holdon.ui.Components.SettingsCard
import com.silentchaos.holdon.ui.Components.SwitchRow
import com.silentchaos.holdon.ui.Components.WarningCard
import com.silentchaos.holdon.ui.viewmodel.JourneyViewModel

/**
 * Walk with me: the watched journey.
 *
 * Two screens in one. Before you set off it asks three questions — where to,
 * how long, and whether to watch for long stops. While you are walking it
 * shows the time left and one large way out, because the easiest thing to do
 * should always be the thing that means "I'm fine".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyScreen(
    onBackClick: () -> Unit,
    onContactsClick: () -> Unit
) {
    val viewModel: JourneyViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Walk with me") },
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
            // The way you actually walked last time, drawn. It explains the
            // deviation warnings better than any sentence could: this is the
            // line HoldOn is measuring you against.
            val drawn = state.journey?.destinationPlaceId?.let(state::routeTo)
                ?: state.routes.firstOrNull { it.isUsable }
            if (drawn != null || state.places.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RouteMap(
                        route = drawn,
                        places = state.places,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Text(
                        text = if (drawn != null) {
                            "Your usual way, as you walked it. © OpenStreetMap contributors"
                        } else {
                            "Your safe places. © OpenStreetMap contributors"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.walking) {
                WalkingNow(
                    label = state.journey?.label.orEmpty(),
                    minutesLeft = state.minutesLeft,
                    onArrived = viewModel::arrived,
                    onAddTime = { viewModel.addMinutes(10) },
                    onCancel = viewModel::cancel
                )
            } else {
                StartAJourney(
                    enabled = state.settings.masterEnabled,
                    places = state.places,
                    timeoutMinutes = state.settings.checkInTimeoutMinutes,
                    routeFor = state::routeTo,
                    waysFor = state::waysTo,
                    minuteOfDay = state.minuteOfDay,
                    onStart = viewModel::start,
                    onForgetRoute = viewModel::forgetRoute,
                    onBackClick = onBackClick,
                    onContactsClick = onContactsClick
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun WalkingNow(
    label: String,
    minutesLeft: Int,
    onArrived: () -> Unit,
    onAddTime: () -> Unit,
    onCancel: () -> Unit
) {
    SettingsCard {
        Text(
            text = if (minutesLeft > 0) "$minutesLeft min left" else "Past your time",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (minutesLeft > 0) {
                "Walking to $label. Arrive and this ends itself — nobody is told about a " +
                        "journey that went fine."
            } else {
                "You're past the time you set, so HoldOn has asked whether you're all right."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Button(
        onClick = onArrived,
        modifier = Modifier.fillMaxWidth()
    ) { Text("I'm here") }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onAddTime, modifier = Modifier.weight(1f)) {
            Text("+10 min")
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text("Stop watching")
        }
    }
}

@Composable
private fun StartAJourney(
    enabled: Boolean,
    places: List<SafePlace>,
    timeoutMinutes: Int,
    routeFor: (String) -> SavedRoute?,
    waysFor: (String, Int) -> List<RouteChoice.Ranked>,
    minuteOfDay: Int,
    onStart: (String, Int, String, Boolean, Boolean) -> Unit,
    onForgetRoute: (String) -> Unit,
    onBackClick: () -> Unit,
    onContactsClick: () -> Unit
) {
    var destinationId by remember(places) { mutableStateOf(places.firstOrNull()?.id.orEmpty()) }
    var freeLabel by remember { mutableStateOf("") }
    var minutes by remember { mutableIntStateOf(RouteGuardian.DEFAULT_DURATION) }
    var watchForStops by remember { mutableStateOf(false) }
    var watchRoute by remember { mutableStateOf(true) }

    val destination = places.firstOrNull { it.id == destinationId }
    val label = destination?.label ?: freeLabel.ifBlank { "your journey" }

    SettingsCard {
        Text(
            "Tell HoldOn where you're going and how long it should take. Arrive and it ends " +
                    "itself. Run out of time and it asks whether you're all right — and if " +
                    "you don't answer within $timeoutMinutes minutes, your trusted contacts " +
                    "are told where you are.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (!enabled) {
        WarningCard(
            text = "Smart Safety is off, so nothing here can run.",
            action = "Go back and turn it on",
            onAction = onBackClick
        )
    }

    BetaNote("Test it on a short walk before you rely on it.")

    SectionTitle("Where to")

    SettingsCard {
        if (places.isEmpty()) {
            Text(
                "No safe places saved yet. You can still set off — the clock will watch you — " +
                        "but saving where you're heading lets the journey end by itself when " +
                        "you arrive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = freeLabel,
                onValueChange = { freeLabel = it.take(24) },
                label = { Text("Where are you going?") },
                placeholder = { Text("A friend's place") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            ChoiceChips(
                options = places.map { it.id } + "",
                selected = destinationId,
                label = { id -> places.firstOrNull { it.id == id }?.label ?: "Somewhere else" },
                onSelect = { destinationId = it },
                hint = if (destination == null) {
                    "Without a saved destination only the clock can end the journey, so " +
                            "remember to tap \"I'm here\"."
                } else {
                    "Arriving at ${destination.label} ends the journey by itself."
                }
            )
            // Two ways to the same door is the only time a comparison is
            // worth showing. One way is not a choice, and a list of five is
            // not one either.
            val ways = remember(destinationId, minuteOfDay) {
                if (destinationId.isBlank()) emptyList() else waysFor(destinationId, minuteOfDay)
            }
            if (ways.size >= 2) {
                Spacer(Modifier.height(8.dp))
                WaysToGo(ways = ways, isNight = RouteChoice.Input(emptyList(), minuteOfDay).isNight)
            }

            if (destination == null) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = freeLabel,
                    onValueChange = { freeLabel = it.take(24) },
                    label = { Text("Where are you going?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    SectionTitle("How long it should take")

    SettingsCard {
        ChoiceChips(
            options = RouteGuardian.DURATION_CHOICES,
            selected = minutes,
            label = { "$it min" },
            onSelect = { minutes = it },
            hint = "Give yourself more than you need. You can add ten minutes at any point " +
                    "while you're walking."
        )
    }

    val usualWay = destination?.let { routeFor(it.id) }

    SectionTitle("Your usual way")

    SettingsCard {
        if (destination == null) {
            Text(
                "Pick a saved destination and HoldOn can learn the way you walk there.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (usualWay == null) {
            Text(
                "Nothing learned yet. Walk there once with this on and arrive, and HoldOn " +
                        "keeps the way you went — no map, no download, nothing leaves the " +
                        "phone. Next time it can tell you if you've gone a different way.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            SwitchRow(
                title = "Tell me if I leave my usual way",
                subtitle = "Learned from ${usualWay.walks} " +
                        (if (usualWay.walks == 1) "walk" else "walks") +
                        " to ${usualWay.label}. It only notices a different street, not " +
                        "crossing the road — and one walk is a guess, not a habit.",
                checked = watchRoute,
                onCheckedChange = { watchRoute = it }
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onForgetRoute(destination.id) }) {
                Text("Forget this route")
            }
        }
    }

    SettingsCard {
        SwitchRow(
            title = "Tell me if I stop for a long time",
            subtitle = "Asks if the phone hasn't moved for ${RouteGuardian.STOP_MINUTES} " +
                    "minutes. Off by default — waiting for a bus or sitting in traffic looks " +
                    "exactly the same.",
            checked = watchForStops,
            onCheckedChange = { watchForStops = it }
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "Who gets told if you don't answer",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onContactsClick) { Text("Contacts") }
    }

    Button(
        onClick = {
            onStart(label, minutes, destinationId, watchForStops, watchRoute)
        },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) { Text("Start watching") }
}

/**
 * The ways you've walked to one place, ranked, showing why.
 *
 * The reasons are the feature, not the order. A phone that has never been
 * there is in no position to tell somebody which way to walk home; what it
 * can do is lay out what it knows — how often each way was walked, how long
 * each took — and let them decide. Hence the disclaimer, which is not
 * boilerplate: it names the data that does not exist.
 */
@Composable
private fun WaysToGo(ways: List<RouteChoice.Ranked>, isNight: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = RouteChoice.headline(ways, isNight),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        ways.forEachIndexed { index, way ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (index == 0) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                    .padding(12.dp)
            ) {
                Icon(
                    if (index == 0) Icons.Default.Recommend else Icons.Default.AltRoute,
                    contentDescription = null,
                    tint = if (index == 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${way.candidate.minutes} min",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    way.because.forEach {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Text(
            text = RouteChoice.DISCLAIMER,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
