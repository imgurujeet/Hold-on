package com.silentchaos.holdon.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.biometric.Authenticator
import com.silentchaos.holdon.engine.SecurityEngineService
import com.silentchaos.holdon.ui.Components.AddOnShortcuts
import com.silentchaos.holdon.ui.Components.AlarmVolumeSection
import com.silentchaos.holdon.ui.Components.GuardHero
import com.silentchaos.holdon.ui.Components.ModeToggleBar
import com.silentchaos.holdon.ui.Components.PickPocketModeSelector
import com.silentchaos.holdon.ui.Components.PickPocketModeSheet
import com.silentchaos.holdon.ui.Components.TopBar
import com.silentchaos.holdon.ui.viewmodel.HomeViewModel

enum class ProtectionModeUI {
    CHARGER,
    PICKPOCKET
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onInfoClick: () -> Unit,
    onSettingClick: () -> Unit,
    onScheduleClick: () -> Unit,
    onAutoProtectionClick: () -> Unit,
    onSmartSafetyClick: () -> Unit
) {

    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val screenHeight = configuration.screenHeightDp

    val context = LocalContext.current
    val activity = context as? FragmentActivity

    val viewModel: HomeViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsState()

    val authenticator = remember { Authenticator() }

    val selectedMode = uiState.selectedMode
    var showSheet by remember { mutableStateOf(false) }

    val status = GuardCopy.describe(
        mode = selectedMode,
        armed = uiState.isMonitoring,
        charging = uiState.isCharging
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopBar(
                onInfoClick = onInfoClick,
                onSettingClick = onSettingClick,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                centerContent = {
                    Text(
                        text = "Hold On",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Button(
                    onClick = {

                        if (!uiState.isMonitoring) {

                            // START with selected mode
                            val intent = Intent(
                                context,
                                SecurityEngineService::class.java
                            ).apply {
                                action = SecurityEngineService.ACTION_START
                                putExtra(
                                    SecurityEngineService.EXTRA_MODE,
                                    when (uiState.selectedMode) {
                                        ProtectionModeUI.CHARGER ->
                                            SecurityEngineService.MODE_CHARGER

                                        ProtectionModeUI.PICKPOCKET ->
                                            SecurityEngineService.MODE_PICKPOCKET
                                    }
                                )
                            }

                            ContextCompat.startForegroundService(context, intent)

                        } else {

                            // STOP with authentication
                            activity?.let { act ->
                                authenticator.authenticate(
                                    activity = act,
                                    onSuccess = {

                                        val stopIntent = Intent(
                                            context,
                                            SecurityEngineService::class.java
                                        ).apply {
                                            action = SecurityEngineService.ACTION_STOP
                                        }

                                        ContextCompat.startForegroundService(context, stopIntent)

                                        Toast.makeText(
                                            context,
                                            "Protection stopped",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    },
                    enabled = uiState.buttonEnabled,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                ) {
                    Text(
                        text = uiState.buttonText,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            ModeToggleBar(
                selectedMode = selectedMode,
                onModeSelected = {
                    if (!uiState.isMonitoring) viewModel.setMode(it)
                },
                isChargerEnabled =
                    !uiState.isMonitoring || selectedMode == ProtectionModeUI.CHARGER,
                isPickPocketEnabled =
                    !uiState.isMonitoring || selectedMode == ProtectionModeUI.PICKPOCKET
            )

            Spacer(Modifier.height(36.dp))

            GuardHero(
                mode = selectedMode,
                armed = uiState.isMonitoring,
                charging = uiState.isCharging,
                batteryPercent = uiState.batteryPercent,
                headline = status.headline,
                support = status.support
            )

            if (selectedMode == ProtectionModeUI.PICKPOCKET) {
                Spacer(Modifier.height(20.dp))
                PickPocketModeSelector(
                    currentMode = uiState.pickPocketMode,
                    onClick = { showSheet = true }
                )
            }

            Spacer(Modifier.height(36.dp))

            AlarmVolumeSection(
                volumePercent = uiState.volumePercent,
                onVolumeChange = { viewModel.setAlarmVolumeFromPercent(it) }
            )

            Spacer(Modifier.height(20.dp))

            AddOnShortcuts(
                scheduleOn = uiState.scheduleOn,
                autoOn = uiState.autoOn,
                safetyOn = uiState.safetyOn,
                onScheduleClick = onScheduleClick,
                onAutoClick = onAutoProtectionClick,
                onSafetyClick = onSmartSafetyClick
            )

            Spacer(Modifier.height(24.dp))
        }

        if (showSheet) {

            ModalBottomSheet(
                onDismissRequest = { showSheet = false },
                sheetState = rememberModalBottomSheetState()
            ) {
                PickPocketModeSheet(
                    currentMode = uiState.pickPocketMode,
                    motionThreshold = uiState.motionThreshold,
                    verificationDelay = uiState.verificationDelay,
                    onModeSelected = { viewModel.setPickPocketMode(it) },
                    onThresholdChange = { viewModel.setMotionThreshold(it) },
                    onDelayChange = { viewModel.setVerificationDelay(it) }
                )
            }
        }
    }
}
