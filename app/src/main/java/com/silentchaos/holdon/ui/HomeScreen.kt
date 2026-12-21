package com.silentchaos.holdon.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.silentchaos.holdon.R
import com.silentchaos.holdon.biometric.Authenticator
import com.silentchaos.holdon.engine.SecurityEngineService
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.ui.Components.AlarmVolumeRow
import com.silentchaos.holdon.ui.Components.AlarmVolumeSheet
import com.silentchaos.holdon.ui.Components.AutoArmShortcuts
import com.silentchaos.holdon.ui.Components.BetaNote
import com.silentchaos.holdon.ui.Components.GuardHero
import com.silentchaos.holdon.ui.Components.GuardShape
import com.silentchaos.holdon.ui.Components.ModeToggleBar
import com.silentchaos.holdon.ui.Components.PickPocketModeSelector
import com.silentchaos.holdon.ui.Components.PickPocketModeSheet
import com.silentchaos.holdon.ui.Components.SafetySummary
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
    var showSheet by remember { mutableStateOf(false) }
    var showVolumeSheet by remember { mutableStateOf(false) }

    var tab by rememberSaveable { mutableStateOf(HomeTab.of(uiState.selectedMode)) }

    // The engine's mode can change without the user: a schedule or the crowd
    // reader can arm pocket mode on its own. Follow it, unless the user is
    // reading the Smart Safety tab, which is not an alarm mode at all.
    LaunchedEffect(uiState.selectedMode) {
        if (tab != HomeTab.SAFETY) tab = HomeTab.of(uiState.selectedMode)
    }

    // Permissions and the monitor can change while the app is away, so the tab
    // asks for a fresh reading each time it is opened — once, not every second.
    LaunchedEffect(tab) {
        if (tab == HomeTab.SAFETY) viewModel.refreshSafetyHealth()
    }

    // While the alarm is armed its job cannot change, so the other alarm tab is
    // locked. Smart Safety is never locked — looking at it disarms nothing.
    val lockedTabs = remember(uiState.isMonitoring, uiState.selectedMode) {
        if (!uiState.isMonitoring) emptySet()
        else HomeTab.entries
            .filter { it.engineMode != null && it.engineMode != uiState.selectedMode }
            .toSet()
    }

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
                if (tab == HomeTab.SAFETY) {
                    Button(
                        onClick = onSmartSafetyClick,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                    ) {
                        Text(
                            text = if (uiState.safetyOn)
                                "Open Smart Safety"
                            else
                                "Set up Smart Safety",
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Button(
                        onClick = { toggleProtection(uiState, context, activity, authenticator) },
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
                selectedTab = tab,
                onTabSelected = { picked ->
                    tab = picked
                    picked.engineMode?.let { viewModel.setMode(it) }
                },
                lockedTabs = lockedTabs
            )

            Spacer(Modifier.height(32.dp))

            when (tab) {

                HomeTab.CHARGER, HomeTab.PICKPOCKET -> {
                    val mode = tab.engineMode ?: ProtectionModeUI.CHARGER
                    val status = GuardCopy.describe(
                        mode = mode,
                        armed = uiState.isMonitoring,
                        charging = uiState.isCharging
                    )

                    GuardHero(
                        glyph = if (mode == ProtectionModeUI.PICKPOCKET)
                            R.drawable.ic_pickpocket
                        else
                            R.drawable.ic_bolt,
                        live = uiState.isMonitoring,
                        headline = status.headline,
                        support = status.support,
                        shape = GuardShape.PHONE,
                        fillFraction = if (uiState.isCharging)
                            uiState.batteryPercent / 100f
                        else 0f,
                        caption = if (uiState.isCharging) "${uiState.batteryPercent}%" else null
                    )

                    if (tab == HomeTab.PICKPOCKET) {
                        Spacer(Modifier.height(18.dp))
                        PickPocketModeSelector(
                            currentMode = uiState.pickPocketMode,
                            onClick = { showSheet = true }
                        )
                        Spacer(Modifier.height(12.dp))
                        BetaNote("Test it before you rely on it.")
                    }

                    Spacer(Modifier.height(32.dp))

                    AlarmVolumeRow(
                        volumePercent = uiState.volumePercent,
                        onClick = { showVolumeSheet = true }
                    )

                    if (tab == HomeTab.PICKPOCKET) {
                        Spacer(Modifier.height(24.dp))
                        AutoArmShortcuts(
                            scheduleOn = uiState.scheduleOn,
                            autoOn = uiState.autoOn,
                            onScheduleClick = onScheduleClick,
                            onAutoClick = onAutoProtectionClick
                        )
                    }
                }

                HomeTab.SAFETY -> {
                    val status = GuardCopy.describeSafety(
                        enabled = uiState.safetyOn,
                        monitoring = uiState.safetyMonitoring,
                        blockingCount = uiState.safetyBlocking,
                        limited = uiState.safetyLimited
                    )

                    GuardHero(
                        glyph = R.drawable.ic_safety_walk,
                        live = uiState.safetyMonitoring,
                        headline = status.headline,
                        support = status.support,
                        shape = GuardShape.RING
                    )

                    Spacer(Modifier.height(16.dp))

                    BetaNote("Test it before you rely on it.")

                    Spacer(Modifier.height(24.dp))

                    SafetySummary(
                        contactCount = uiState.safetyContacts,
                        maxContacts = SafetyRepository.MAX_CONTACTS,
                        timeoutMinutes = uiState.safetyTimeoutMinutes,
                        onManageContacts = onSmartSafetyClick
                    )

                    if (uiState.isMonitoring) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Your alarm is still armed in the background.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }

        if (showVolumeSheet) {

            ModalBottomSheet(
                onDismissRequest = { showVolumeSheet = false },
                sheetState = rememberModalBottomSheetState()
            ) {
                AlarmVolumeSheet(
                    volumePercent = uiState.volumePercent,
                    onVolumeChange = { viewModel.setAlarmVolumeFromPercent(it) }
                )
            }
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

/**
 * Arms the alarm in the selected mode, or stops it once the person has proved
 * who they are. Disarming always goes through biometrics: an alarm a thief can
 * cancel is not an alarm.
 */
private fun toggleProtection(
    uiState: com.silentchaos.holdon.ui.viewmodel.HomeUiState,
    context: android.content.Context,
    activity: FragmentActivity?,
    authenticator: Authenticator
) {
    if (!uiState.isMonitoring) {
        val intent = Intent(context, SecurityEngineService::class.java).apply {
            action = SecurityEngineService.ACTION_START
            putExtra(
                SecurityEngineService.EXTRA_MODE,
                when (uiState.selectedMode) {
                    ProtectionModeUI.CHARGER -> SecurityEngineService.MODE_CHARGER
                    ProtectionModeUI.PICKPOCKET -> SecurityEngineService.MODE_PICKPOCKET
                }
            )
        }
        ContextCompat.startForegroundService(context, intent)
        return
    }

    activity?.let { act ->
        authenticator.authenticate(
            activity = act,
            onSuccess = {
                val stopIntent = Intent(context, SecurityEngineService::class.java).apply {
                    action = SecurityEngineService.ACTION_STOP
                }
                ContextCompat.startForegroundService(context, stopIntent)
                Toast.makeText(context, "Protection stopped", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
