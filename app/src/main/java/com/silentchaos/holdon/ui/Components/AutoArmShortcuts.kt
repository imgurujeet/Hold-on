package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** One way a feature can act without being asked. */
data class AutoTile(
    val name: String,
    val state: String,
    val on: Boolean,
    val onClick: () -> Unit
)

/**
 * The ways a feature can act without being asked, under a heading that says so.
 *
 * Pocket protection has two — a schedule and the crowd reader, both of which
 * start the engine in MODE_PICKPOCKET and belong to that mode and nowhere else.
 * Smart Safety has Night Guardian. They are still set up on their own screens;
 * the dot here says whether they are live, and the tile is the way in.
 *
 * Any feature can use this, and a new entry is one more [AutoTile].
 */
@Composable
fun AutoArmShortcuts(
    title: String,
    tiles: List<AutoTile>,
    modifier: Modifier = Modifier
) {
    if (tiles.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {

        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.forEach { tile ->
                Tile(
                    name = tile.name,
                    state = tile.state,
                    on = tile.on,
                    onClick = tile.onClick
                )
            }
        }
    }
}

@Composable
private fun RowScope.Tile(
    name: String,
    state: String,
    on: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(
                    if (on) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                )
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = state,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
