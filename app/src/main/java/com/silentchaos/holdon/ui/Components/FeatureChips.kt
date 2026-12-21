package com.silentchaos.holdon.ui.Components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.silentchaos.holdon.ui.HomeTab
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One chip per security feature, in a row that scrolls.
 *
 * It used to be a single segmented bar cut into three fixed slices, which only
 * works while there are exactly three features — the fourth would have had to
 * shrink the other three to fit. Separate chips size themselves to their own
 * label and run off the edge when there are too many, so adding a feature means
 * adding a [HomeTab] entry and nothing else here changes.
 *
 * A chip carries a lit dot when that feature is running right now, so the row
 * doubles as the answer to "what is protecting me at this moment" — which only
 * gets more useful as the list grows.
 */
@Composable
fun FeatureChips(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    lockedTabs: Set<HomeTab> = emptySet(),
    liveTabs: Set<HomeTab> = emptySet(),
    modifier: Modifier = Modifier
) {
    var showInfo by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var hideJob by remember { mutableStateOf<Job?>(null) }

    fun explainLock() {
        showInfo = true
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(2000)
            showInfo = false
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {

        // While the features still fit, they share the width evenly and the row
        // reaches both edges of the screen. Past that they size to their own
        // labels and the row scrolls instead of squeezing every chip thinner.
        val fills = HomeTab.entries.size <= FILL_UP_TO

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (fills) Modifier
                    else Modifier.horizontalScroll(rememberScrollState())
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HomeTab.entries.forEach { tab ->
                FeatureChip(
                    modifier = if (fills) Modifier.weight(1f) else Modifier,
                    label = tab.label,
                    selected = tab == selected,
                    live = tab in liveTabs,
                    locked = tab in lockedTabs,
                    fills = fills,
                    onClick = {
                        if (tab in lockedTabs) explainLock() else onSelect(tab)
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showInfo,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Text(
                text = "Stop protection before switching the alarm's job.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp, start = 4.dp)
            )
        }
    }
}

/** How many features can share the width before the row starts scrolling. */
private const val FILL_UP_TO = 3

@Composable
private fun FeatureChip(
    label: String,
    selected: Boolean,
    live: Boolean,
    locked: Boolean,
    fills: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme

    val background by animateColorAsState(
        if (selected) scheme.primary else scheme.surfaceVariant.copy(alpha = 0.35f),
        label = "chipBackground"
    )
    val content by animateColorAsState(
        if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        label = "chipContent"
    )

    // A rounded square, not a pill: it echoes the rows and tiles below it, and
    // the row reads as a set of panels rather than a strip of tags.
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .then(
                if (selected) Modifier
                else Modifier.border(
                    BorderStroke(1.dp, scheme.outline.copy(alpha = 0.25f)),
                    shape
                )
            )
            .clickable(onClick = onClick)
            .alpha(if (locked) 0.4f else 1f)
            .padding(horizontal = if (fills) 8.dp else 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        // The dot's space is always reserved and the weight never changes, so
        // a chip is the same size selected or not. Chips that resize make the
        // row re-lay-out under a finger that is already on its way down, and
        // the tap lands on a neighbour.
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !live -> Color.Transparent
                        selected -> scheme.onPrimary
                        else -> scheme.primary
                    }
                )
        )
        Text(
            text = label,
            style = if (fills)
                MaterialTheme.typography.labelMedium
            else
                MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
