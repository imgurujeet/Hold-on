package com.silentchaos.holdon.ui.Components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun TopBar(onInfoClick : () -> Unit,
           onSettingClick : () -> Unit,
           onHelplineClick : () -> Unit,
           screenWidth: Int,
           screenHeight: Int,
           centerContent: @Composable () -> Unit

) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .windowInsetsPadding(WindowInsets.systemBars)

    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "info Icon",
            modifier = Modifier
                .width(screenWidth.dp * 0.05f)
                .height(screenHeight.dp * 0.05f)
                .align (Alignment.CenterStart)
                .clickable(
                    onClick = { onInfoClick() }
                ),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))

        // Center toggle
        Box(
            modifier = Modifier.align(Alignment.Center)
        ) {
            centerContent()
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            // Emergency numbers, reachable from the first screen without
            // reading anything. It is the one thing here somebody might need
            // in a hurry in a place they don't know.
            Icon(
                imageVector = Icons.Default.SupportAgent,
                contentDescription = "Helplines",
                modifier = Modifier
                    .width(screenWidth.dp * 0.05f)
                    .height(screenHeight.dp * 0.05f)
                    .clickable { onHelplineClick() },
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )

            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Settings",
                modifier = Modifier
                    .width(screenWidth.dp * 0.05f)
                    .height(screenHeight.dp * 0.05f)
                    .clickable { onSettingClick() },
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
        }
    }
}


@Composable
fun  TopBarSettingScreen(
    onBackClick : () -> Unit,
    screenWidth: Int,
    screenHeight: Int,
    title: String = "Settings"
){
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .windowInsetsPadding(WindowInsets.systemBars)
    ){
        Icon(
            imageVector = Icons.Default.ArrowBack,
            contentDescription = "Back Icon",
            modifier = Modifier
                .width(screenWidth.dp * 0.08f)
                .height(screenHeight.dp * 0.08f)
                .padding(end = 8.dp)
                .clickable(
                    onClick = { onBackClick() } // Replace with your navigation logic
                ),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp)
                .align(Alignment.CenterVertically),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
    }
}