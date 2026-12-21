package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** Opens the sheet where pocket mode's sensitivity is chosen. */
@Composable
fun PickPocketModeSelector(
    currentMode: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp)
    ) {
        Text("Sensitivity: ${currentMode.replaceFirstChar { it.uppercase() }}")
    }
}
