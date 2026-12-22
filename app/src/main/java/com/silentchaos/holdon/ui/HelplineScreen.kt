package com.silentchaos.holdon.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Woman
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import com.silentchaos.holdon.safety.CountryLocator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.silentchaos.holdon.safety.Helplines
import com.silentchaos.holdon.safety.RegionLocator
import com.silentchaos.holdon.safety.SafetyLocation

/**
 * The screen for being somewhere you don't know.
 *
 * Built to be read in a hurry and mostly without reading: big icons, short
 * words, one tap to the dialler. Everything on it is bundled, so it opens with
 * no signal and no data — the state name at the top is the only part that
 * needs a network, and its absence costs nothing.
 *
 * Nothing dials by itself. Every tile opens the dialler with the number in it
 * and waits for a person to press call.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HelplineScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    var region by remember { mutableStateOf<String?>(null) }

    // The network the phone is registered on, which is the only source that
    // moves with the person when they travel. No permission, no connection.
    val detected = remember { CountryLocator.current(context) }
    var chosenIso by rememberSaveable { mutableStateOf(detected) }
    var showPicker by remember { mutableStateOf(false) }

    val country = Helplines.forCountry(chosenIso)
    val lines = Helplines.allFor(country)

    // Best effort, in the background, and nothing waits for it.
    LaunchedEffect(chosenIso) {
        if (chosenIso != detected) {
            region = null
            return@LaunchedEffect
        }
        val fix = SafetyLocation.lastKnown(context) ?: return@LaunchedEffect
        region = RegionLocator.stateFor(context, fix.latitude, fix.longitude)
    }

    fun dial(number: String) {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    fun searchNearby(query: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}"))
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/search/${Uri.encode(query)}")
                    )
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Help nearby") },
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showPicker = true }
                    .padding(vertical = 4.dp)
            ) {
                Icon(
                    Icons.Default.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = Helplines.heading(country, region),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Change",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // One number, as big as the screen allows. Remembering one under
            // stress is realistic; remembering nine is not.
            PrimaryCall(
                number = country.primary.number,
                detail = country.primary.detail,
                onClick = { dial(country.primary.number) }
            )

            if (!country.verified) {
                // Say it plainly rather than let a fallback read as local.
                Text(
                    text = "HoldOn doesn't carry this country's own numbers. 112 is part of " +
                            "the GSM standard, so phones dial it even when locked and most " +
                            "networks pass it to local emergency services — but it isn't " +
                            "guaranteed everywhere. Check the worldwide list below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (country.others.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 3,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    country.others.forEach { line ->
                        HelpTile(
                            icon = iconFor(line.id, line.category),
                            label = line.label,
                            number = line.number,
                            caution = !line.sameEverywhere,
                            modifier = Modifier.weight(1f),
                            onClick = { dial(line.number) }
                        )
                    }
                }
            }

            if (lines.any { !it.sameEverywhere }) {
                Text(
                    text = "A dot means that number isn't the same everywhere in the country.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Find near me",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 3,
                modifier = Modifier.fillMaxWidth()
            ) {
                Helplines.NearbySearch.entries.forEach { search ->
                    HelpTile(
                        icon = when (search) {
                            Helplines.NearbySearch.HOSPITAL -> Icons.Default.LocalHospital
                            Helplines.NearbySearch.POLICE -> Icons.Default.LocalPolice
                            Helplines.NearbySearch.PHARMACY -> Icons.Default.LocalPharmacy
                        },
                        label = search.label,
                        number = "",
                        modifier = Modifier.weight(1f),
                        onClick = { searchNearby(search.query) }
                    )
                }
            }

            Text(
                text = "These open your map app, so they need a connection. The numbers " +
                        "above don't.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val url = if (country.iso == "in") {
                            Helplines.INDIA_DIRECTORY
                        } else {
                            Helplines.WORLD_DIRECTORY
                        }
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                    .padding(vertical = 8.dp)
            ) {
                Icon(
                    Icons.Default.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.size(12.dp))
                Text(
                    if (country.iso == "in") {
                        "Your state's own helplines — the government directory"
                    } else {
                        "Emergency numbers for every country"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showPicker) {
        CountryPicker(
            current = country.iso,
            onPick = {
                chosenIso = it
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun PrimaryCall(number: String, detail: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .clickable(onClick = onClick)
            .padding(20.dp)
    ) {
        Icon(
            Icons.Default.Call,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(40.dp)
        )
        Spacer(Modifier.size(16.dp))
        Column {
            Text(
                number,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun HelpTile(
    icon: ImageVector,
    label: String,
    number: String,
    modifier: Modifier = Modifier,
    caution: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
            if (caution) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.error)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        if (number.isNotBlank()) {
            Text(
                number,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun iconFor(id: String, category: Helplines.Category): ImageVector = when (id) {
    "women" -> Icons.Default.Woman
    "child" -> Icons.Default.ChildCare
    "police", "nonurgent" -> Icons.Default.LocalPolice
    "fire" -> Icons.Default.LocalFireDepartment
    "ambulance", "nhs" -> Icons.Default.MedicalServices
    "cyber" -> Icons.Default.CreditCard
    "rail" -> Icons.Default.Train
    "road" -> Icons.Default.DirectionsCar
    "crisis", "samaritans" -> Icons.Default.Favorite
    "112", "911" -> Icons.Default.Call
    else -> when (category) {
        Helplines.Category.MEDICAL -> Icons.Default.LocalHospital
        Helplines.Category.MENTAL -> Icons.Default.Favorite
        Helplines.Category.TRAVEL -> Icons.Default.DirectionsCar
        else -> Icons.Default.Call
    }
}

/**
 * For when the phone guesses wrong, or has no network to guess with.
 *
 * A traveller who has just landed, or is holding a phone with no SIM, must be
 * able to say where they are rather than argue with a wrong heading.
 */
@Composable
private fun CountryPicker(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Where are you?") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Helplines.knownCountries().forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(option.iso) }
                            .padding(vertical = 12.dp)
                    ) {
                        Text(
                            option.name.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                            color = if (option.iso == current) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            option.primary.number,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
