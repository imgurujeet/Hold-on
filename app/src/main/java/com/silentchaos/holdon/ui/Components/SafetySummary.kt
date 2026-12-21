package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The few Smart Safety facts worth seeing from home: who would be told, and how
 * long you get to answer before they are. Everything else lives on the Smart
 * Safety screen, which has room to explain itself.
 */
@Composable
fun SafetySummary(
    contactCount: Int,
    maxContacts: Int,
    timeoutMinutes: Int,
    onManageContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {

            Fact(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onManageContacts),
                value = if (contactCount == 0) "Nobody" else "$contactCount of $maxContacts",
                label = if (contactCount == 0) "would be told" else "would be told",
                warn = contactCount == 0
            )

            Fact(
                modifier = Modifier.weight(1f),
                value = "$timeoutMinutes min",
                label = "to answer a check-in",
                warn = false
            )
        }
    }
}

@Composable
private fun Fact(
    value: String,
    label: String,
    warn: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(
                color = if (warn)
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.18f)
                else
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(vertical = 14.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = if (warn)
                MaterialTheme.colorScheme.error
            else
                MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
