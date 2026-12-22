package com.silentchaos.holdon.ui

import android.content.Context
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
import com.silentchaos.holdon.biometric.Authenticator
import com.silentchaos.holdon.engine.SecurityEngineService
import com.silentchaos.holdon.ui.Components.AlarmVolumeSheet
import com.silentchaos.holdon.ui.Components.FeatureChips
import com.silentchaos.holdon.ui.Components.PickPocketModeSheet
import com.silentchaos.holdon.ui.Components.TopBar
import com.silentchaos.holdon.ui.viewmodel.HomeUiState
import com.silentchaos.holdon.ui.viewmodel.HomeViewModel

enum class ProtectionModeUI {
    CHARGER,
    PICKPOCKET
}

/** What the button at the bottom of the home screen does for the open feature. */
private data class HomeAction(
    val label: String,
    val enabled: Boolean,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onInfoClick: () -> Unit,
    onSettingClick: () -> Unit,
    onScheduleClick: () -> Unit,
    onAutoProtectionClick: () -> Unit,
    onSmartSafetyClick: () -> Unit,
    onNightGuardianClick: () -> Unit,
    onJourneyClick: () -> Unit,
    onHelplineClick: () -> Unit
) {

    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val screenHeight = configuration.screenHeightDp

    val context = LocalContext.current
    val activity = context as? FragmentActivity

    val viewModel: HomeViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsState()

    val authenticator = remember { Authenticator() }
    var showSensitivitySheet by remember { mutableStateOf(false) }
    var showVolumeSheet by remember { mutableStateOf(false) }

    var tab by rememberSaveable { mutableStateOf(HomeTab.of(uiState.selectedMode)) }

    // SecurityEngine keeps its mode in memory only, so a restarted process
    // comes back on the charger alarm whatever the person last chose. The tab
    // survives in saved state, so on arrival it is the authority and tells the
    // engine, rather than the other way round.
    var followedMode by remember { mutableStateOf(uiState.selectedMode) }
    LaunchedEffect(Unit) {
        tab.engineMode?.let {
            viewModel.setMode(it)
            followedMode = it
        }
    }

    // After that the traffic runs the other way: the engine's mode can change
    // without the person touching anything -- a schedule or the crowd reader
    // can arm pocket mode on its own -- so the screen follows real changes.
    // Features that are not alarm modes are left where they are.
    LaunchedEffect(uiState.selectedMode) {
        if (uiState.selectedMode != followedMode) {
            followedMode = uiState.selectedMode
            if (tab.engineMode != null) tab = HomeTab.of(uiState.selectedMode)
        }
    }

    // Permissions and the monitor can change while the app is away, so Smart
    // Safety asks for a fresh reading each time it is opened -- once, not every
    // second like its own screen does to drive the check-in countdown.
    LaunchedEffect(tab) {
        if (tab == HomeTab.SAFETY) viewModel.refreshSafetyHealth()
    }

    // While the alarm is armed its job cannot change, so the other alarm
    // feature is locked. Features that are not alarm modes are never locked:
    // opening one disarms nothing.
    val lockedTabs = remember(uiState.isMonitoring, uiState.selectedMode) {
        if (!uiState.isMonitoring) emptySet()
        else HomeTab.entries
            .filter { it.engineMode != null && it.engineMode != uiState.selectedMode }
            .toSet()
    }

    val liveTabs = remember(uiState.isMonitoring, uiState.selectedMode, uiState.safetyMonitoring) {
        buildSet {
            if (uiState.isMonitoring) add(HomeTab.of(uiState.selectedMode))
            if (uiState.safetyMonitoring) add(HomeTab.SAFETY)
        }
    }

    val action = actionFor(
        tab = tab,
        state = uiState,
        onArmToggle = { toggleProtection(uiState, context, activity, authenticator) },
        onOpenSafety = onSmartSafetyClick
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopBar(
                onInfoClick = onInfoClick,
                onSettingClick = onSettingClick,
                onHelplineClick = onHelplineClick,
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
                    onClick = action.onClick,
                    enabled = action.enabled,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                ) {
                    Text(
                        text = action.label,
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
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            FeatureChips(
                selected = tab,
                onSelect = { picked ->
                    tab = picked
                    picked.engineMode?.let { viewModel.setMode(it) }
                },
                lockedTabs = lockedTabs,
                liveTabs = liveTabs
            )

            // The chips stay put; the panel takes the rest of the screen and
            // sits in the middle of it. Panels differ in height -- pocket mode
            // carries sensitivity and its auto-arm tiles, the charger alarm
            // carries almost nothing once the volume is right -- and centring
            // keeps the short ones from leaving a hole above the button.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {

                Spacer(Modifier.height(24.dp))

                when (tab) {

                    HomeTab.CHARGER, HomeTab.PICKPOCKET -> AlarmPanel(
                        mode = tab.engineMode ?: ProtectionModeUI.CHARGER,
                        state = uiState,
                        onSensitivityClick = { showSensitivitySheet = true },
                        onVolumeClick = { showVolumeSheet = true },
                        onScheduleClick = onScheduleClick,
                        onAutoClick = onAutoProtectionClick
                    )

                    HomeTab.SAFETY -> SafetyPanel(
                        state = uiState,
                        alarmArmed = uiState.isMonitoring,
                        onManageContacts = onSmartSafetyClick,
                        onNightGuardianClick = onNightGuardianClick,
                        onJourneyClick = onJourneyClick
                    )
                }

                Spacer(Modifier.height(24.dp))
            }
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

        if (showSensitivitySheet) {
            ModalBottomSheet(
                onDismissRequest = { showSensitivitySheet = false },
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
 * The bottom button, per feature. A new feature adds one branch here and
 * inherits the button, its placement and its styling.
 */
private fun actionFor(
    tab: HomeTab,
    state: HomeUiState,
    onArmToggle: () -> Unit,
    onOpenSafety: () -> Unit
): HomeAction = when (tab) {

    HomeTab.CHARGER, HomeTab.PICKPOCKET -> HomeAction(
        label = state.buttonText,
        enabled = state.buttonEnabled,
        onClick = onArmToggle
    )

    HomeTab.SAFETY -> HomeAction(
        label = if (state.safetyOn) "Open Smart Safety" else "Set up Smart Safety",
        enabled = true,
        onClick = onOpenSafety
    )
}

/**
 * Arms the alarm in the selected mode, or stops it once the person has proved
 * who they are. Disarming always goes through biometrics: an alarm a thief can
 * cancel is not an alarm.
 */
private fun toggleProtection(
    uiState: HomeUiState,
    context: Context,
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
