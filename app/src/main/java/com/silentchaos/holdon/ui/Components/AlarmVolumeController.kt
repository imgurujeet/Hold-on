package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.silentchaos.holdon.audio.AlarmVolume

/**
 * The slider itself, in a sheet. Shown only when the person asks for it, so it
 * never takes space from the one thing the home screen is for.
 */
@Composable
fun AlarmVolumeSheet(
    volumePercent: Int,
    onVolumeChange: (Float) -> Unit
) {
    val isLow = AlarmVolume.isTooQuiet(volumePercent)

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
