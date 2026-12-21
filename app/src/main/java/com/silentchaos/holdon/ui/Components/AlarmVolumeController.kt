package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.silentchaos.holdon.R

/** Below this, the alarm is unlikely to be heard over a street or a train. */
private const val TOO_QUIET = 50

/**
 * The alarm's volume, as a single line on the home screen.
 *
 * It used to be a large card with a headline, a sub-headline, a big percentage
 * and a slider, sitting between the person and everything else — and it
 * expanded and collapsed on a timer, moving the screen under their hands. But
 * volume only matters when it is wrong. At a usable level this is one quiet
 * line; below it, the line turns and says what the consequence is. The slider
 * moved into a sheet, one tap away, where it has room and costs nothing.
 */
@Composable
fun AlarmVolumeRow(
    volumePercent: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLow = volumePercent < TOO_QUIET
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isLow) scheme.errorContainer.copy(alpha = 0.22f)
                else scheme.surfaceVariant.copy(alpha = 0.22f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_volume),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (isLow) scheme.error else scheme.onSurfaceVariant
        )

        Text(
            text = if (isLow)
                "Alarm is at $volumePercent% — too quiet to turn heads"
            else
                "Alarm volume $volumePercent%",
            style = MaterialTheme.typography.bodyMedium,
            color = if (isLow) scheme.error else scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )

        Text(
            text = if (isLow) "Raise it" else "Change",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (isLow) scheme.error else scheme.primary
        )
    }
}

/**
 * The slider itself, in a sheet. Shown only when the person asks for it, so it
 * never takes space from the one thing the home screen is for.
 */
@Composable
fun AlarmVolumeSheet(
    volumePercent: Int,
    onVolumeChange: (Float) -> Unit
) {
    val isLow = volumePercent < TOO_QUIET

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp)
    ) {
        Text(
            text = "Alarm volume",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = "This is the volume the alarm will scream at. It uses the alarm " +
                    "stream, so silent mode and Do Not Disturb don't quiet it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(20.dp))

        Text(
            text = "$volumePercent%",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isLow)
                MaterialTheme.colorScheme.error
            else
                MaterialTheme.colorScheme.primary
        )

        Slider(
            value = volumePercent.toFloat(),
            onValueChange = onVolumeChange,
            valueRange = 0f..100f,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = if (isLow)
                "Too quiet to be heard across a street or over a train."
            else
                "Loud enough to be heard across a room.",
            style = MaterialTheme.typography.bodySmall,
            color = if (isLow)
                MaterialTheme.colorScheme.error
            else
                MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
