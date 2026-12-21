package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The alarm's volume, which decides whether the alarm is any use at all.
 *
 * This card used to expand and collapse on a three-second timer, which moved
 * everything underneath it while the person was reading or reaching for it.
 * It now holds one shape and one height, and only its colour and its last line
 * change. Nothing on this screen moves unless the person moved it.
 */
@Composable
fun AlarmVolumeSection(
    volumePercent: Int,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {

    val isLow = volumePercent < 50

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLow)
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.18f)
            else
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ),
        border = BorderStroke(
            1.dp,
            if (isLow)
                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            else
                MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Alarm volume",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$volumePercent%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isLow)
                        MaterialTheme.colorScheme.error
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Slider(
                value = volumePercent.toFloat(),
                onValueChange = onVolumeChange,
                valueRange = 0f..100f,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = if (isLow)
                    "Too quiet to turn heads in a crowd. Raise it."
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
}
