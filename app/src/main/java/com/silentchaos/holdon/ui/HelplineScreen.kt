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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import com.silentchaos.holdon.safety.HelplineFetcher
import com.silentchaos.holdon.safety.HelplineLookup
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.OpenInNew
import com.silentchaos.holdon.safety.IndiaStates
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.OutlinedTextField
import java.util.Locale
import androidx.compose.material.icons.filled.Info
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
    var detectedRegion by remember { mutableStateOf<String?>(null) }

    // Start from the network so the screen is never blank, then let an actual
    // position fix correct it. Standing in Bangladesh on an Indian SIM should
    // show Bangladesh's numbers.
    val fromNetwork = remember { CountryLocator.current(context) }
    var detected by remember { mutableStateOf(fromNetwork) }
    var chosenIso by rememberSaveable { mutableStateOf(fromNetwork) }
    var pickedByHand by rememberSaveable { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    val country = Helplines.forCountry(chosenIso)
    val lines = Helplines.allFor(country)

    // For a country HoldOn doesn't carry, look the numbers up. Cached, so it
    // keeps answering once the connection goes.
    var lookup by remember { mutableStateOf<HelplineLookup.Result?>(null) }
    var lookingUp by remember { mutableStateOf(false) }
    var lookupNote by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun look(force: Boolean) {
        if (chosenIso.isBlank() || lookingUp) return
        lookingUp = true
        lookupNote = null
        scope.launch {
            when (val outcome = HelplineFetcher.load(context, chosenIso, force)) {
                is HelplineFetcher.Outcome.Found -> lookup = outcome.result
                HelplineFetcher.Outcome.Offline ->
                    lookupNote = "No connection. Nothing to look it up with yet."
                HelplineFetcher.Outcome.Nothing ->
                    lookupNote = "No numbers published for this country."
                is HelplineFetcher.Outcome.Failed -> lookupNote = outcome.because
            }
            lookingUp = false
        }
    }

    LaunchedEffect(chosenIso, country.verified) {
        lookup = null
        lookupNote = null
        // Only for a country we don't carry. Never second-guess a bundled one.
        if (!country.verified && chosenIso.isNotBlank()) look(force = false)
    }

    // Best effort, in the background, and nothing waits for it. The country
    // and the region come from the same fix, so they can never contradict.
    LaunchedEffect(Unit) {
        val located = CountryLocator.locate(context)
        if (located.iso.isBlank()) return@LaunchedEffect
        detected = located.iso
        detectedRegion = located.region
        // A country the person chose by hand is not overruled by a fix.
        if (!pickedByHand) chosenIso = located.iso
    }

    // The region belongs to the detected place, so it is only shown while
    // that is what you are looking at.
    val region = detectedRegion.takeIf { !pickedByHand }
    val showingElsewhere = pickedByHand &&
            detected.isNotBlank() &&
            Helplines.normalise(detected) != Helplines.normalise(chosenIso)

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
                    text = Helplines.heading(country, region, countryLabel(chosenIso)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (pickedByHand) "Change" else "Not here?",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Once a country has been picked by hand, the way back has to be
            // obvious. Otherwise someone who looked up Thailand last week is
            // still being shown Thailand's numbers at home.
            if (showingElsewhere) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable {
                            chosenIso = detected
                            pickedByHand = false
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Back to ${countryLabel(detected)}, where you are",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
                        .padding(12.dp)
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "HoldOn doesn't carry ${countryLabel(chosenIso)}'s own " +
                                "numbers, and 112 isn't guaranteed on every network.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                LookedUpNumbers(
                    lookup = lookup,
                    busy = lookingUp,
                    note = lookupNote,
                    onRetry = { look(force = true) },
                    onDial = ::dial
                )
            }

            // The state you're actually standing in. India's numbers are
            // national by design, so what this adds is the one body that can
            // answer for the state rather than a number nobody can vouch for.
            val state = if (country.iso == "in") IndiaStates.forRegion(region) else null
            if (state != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(state.url))
                                )
                            }
                        }
                        .padding(16.dp)
                ) {
                    Icon(
                        Icons.Default.LocalPolice,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.force,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Your state's own helplines and complaint lines",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // The fallback's generic 911 is a last resort for a country we know
            // nothing about. Once a lookup has produced that country's actual
            // numbers, leaving it on screen under them reads as though 911
            // were one of them.
            val showGenericOthers = country.others.isNotEmpty() &&
                    (country.verified || lookup == null)
            if (showGenericOthers) {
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

            if (showGenericOthers && lines.any { !it.sameEverywhere }) {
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
                pickedByHand = true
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

private val TILE_HEIGHT = 104.dp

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
            // A fixed height, not a square. Squares look right until a row
            // holds two tiles instead of three, and then those two stretch
            // into slabs twice the height of the rest.
            .height(TILE_HEIGHT)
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
 * Numbers fetched for a country HoldOn doesn't bundle.
 *
 * Kept visibly apart from the numbers above, and dated, because the source is
 * community-maintained. Somebody deciding whether to trust a number in an
 * emergency is owed where it came from and when, not a confident-looking tile
 * that hides both.
 */
@Composable
private fun LookedUpNumbers(
    lookup: HelplineLookup.Result?,
    busy: Boolean,
    note: String?,
    onRetry: () -> Unit,
    onDial: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        when {
            busy && lookup == null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    "Looking up local numbers…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            lookup != null -> {
                Text(
                    text = if (lookup.countryName.isNotBlank()) {
                        "Local numbers for ${lookup.countryName}"
                    } else {
                        "Local numbers found"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 3,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    lookup.lines.forEach { line ->
                        HelpTile(
                            icon = iconForService(line.services),
                            label = line.label,
                            number = line.number,
                            // No dot here. The whole section is captioned as
                            // looked-up, and a dot that means "varies by
                            // region" in one place and "community-sourced" in
                            // another means nothing in either.
                            modifier = Modifier.weight(1f),
                            onClick = { onDial(line.number) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Looked up from Wikidata, which anyone can edit. " +
                                "Worth confirming locally if you have a moment.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onRetry, enabled = !busy) {
                        Icon(Icons.Default.Refresh, contentDescription = "Look up again")
                    }
                }
            }

            else -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = note ?: "No local numbers yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRetry, enabled = !busy) { Text("Try again") }
            }
        }
    }
}

private fun iconForService(services: List<String>): ImageVector = when {
    services.size != 1 -> Icons.Default.Call
    services.first() == "Police" -> Icons.Default.LocalPolice
    services.first() == "Fire" -> Icons.Default.LocalFireDepartment
    services.first() == "Ambulance" -> Icons.Default.MedicalServices
    else -> Icons.Default.Call
}

/**
 * Every country, searchable, for when the phone guesses wrong or has no
 * network to guess with.
 *
 * The list comes from [Locale.getISOCountries], already in the platform:
 * about 250 countries for no download and no data file. The ones HoldOn
 * carries show their number, and the rest say they will be looked up, so
 * picking one is never a surprise.
 */
@Composable
private fun CountryPicker(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }

    val all = remember {
        Locale.getISOCountries().map { code ->
            val iso = code.lowercase()
            val bundled = Helplines.forCountry(iso).takeIf { it.verified }
            Triple(iso, countryLabel(iso), bundled?.primary?.number)
        }.sortedBy { it.second }
    }

    val shown = remember(query) {
        if (query.isBlank()) all
        else all.filter { it.second.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Where are you?") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search countries") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                if (shown.isEmpty()) {
                    Text(
                        "No country by that name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(shown, key = { it.first }) { row ->
                            val (iso, name, number) = row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(iso) }
                                    .padding(vertical = 12.dp)
                            ) {
                                Text(
                                    name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                    color = if (iso == current) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = number ?: "look up",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

/** What to call a country on screen: HoldOn's own wording, else the system's. */
private fun countryLabel(iso: String): String {
    val known = Helplines.forCountry(iso)
    if (known.verified) return known.name.replaceFirstChar { it.uppercase() }
    return runCatching {
        Locale.Builder().setRegion(iso.uppercase()).build().displayCountry
    }.getOrNull()?.takeIf { it.isNotBlank() && !it.equals(iso, ignoreCase = true) }
        ?: "this country"
}
