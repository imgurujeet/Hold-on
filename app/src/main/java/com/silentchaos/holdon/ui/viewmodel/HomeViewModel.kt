package com.silentchaos.holdon.ui.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.audio.AlarmVolume
import com.silentchaos.holdon.auto.AutoRepository
import com.silentchaos.holdon.data.preferences.AppPreferencesImpl
import com.silentchaos.holdon.safety.HealthStatus
import com.silentchaos.holdon.safety.ProtectionHealth
import com.silentchaos.holdon.safety.ProtectionHealthManager
import com.silentchaos.holdon.safety.SafetyMonitorService
import com.silentchaos.holdon.safety.RouteGuardian
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.schedule.ScheduleRepository
import com.silentchaos.holdon.engine.SecurityEngine
import com.silentchaos.holdon.engine.SecurityState
import com.silentchaos.holdon.ui.ProtectionModeUI
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class HomeUiState(
    val selectedMode: ProtectionModeUI = ProtectionModeUI.CHARGER,
    val isCharging: Boolean = false,
    val isMonitoring: Boolean = false,
    val isAlertActive: Boolean = false,
    val isVolumeLow: Boolean = false,
    val volumePercent: Int = 0,
    val batteryPercent: Int = 0,
    val buttonEnabled: Boolean = false,
    val buttonText: String = "Activate",
    val pickPocketMode: String = "normal",
    val motionThreshold: Float = 5f,
    val verificationDelay: Long = 2000L,
    /** Whether each add-on is set up to arm protection without being asked. */
    val scheduleOn: Boolean = false,
    val autoOn: Boolean = false,
    /** Smart Safety, summarised for the home tab. */
    val safetyOn: Boolean = false,
    val safetyMonitoring: Boolean = false,
    val safetyCheckInOpen: Boolean = false,
    val guardianOn: Boolean = false,
    val safePlaces: Int = 0,
    val journeyLabel: String = "",
    val journeyMinutesLeft: Int = 0,
    val safetyContacts: Int = 0,
    val safetyTimeoutMinutes: Int = 5,
    val safetyBlocking: Int = 0,
    val safetyLimited: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val preferences = AppPreferencesImpl(app)

    // Read-only here: the home screen shows whether each add-on is on and
    // links to it. Turning them on stays in Settings, where they are explained.
    private val scheduleRepository = ScheduleRepository(app)
    private val autoRepository = AutoRepository(app)
    private val safetyRepository = SafetyRepository(app)

    private val audioManager =
        app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    fun setMode(mode: ProtectionModeUI) {
        SecurityEngine.setMode(mode)
    }

    private fun updateButtonState() {

        val state = _uiState.value

        val enabled = when (state.selectedMode) {

            ProtectionModeUI.CHARGER -> {
                if (state.isMonitoring) {
                    true
                } else {
                    state.isCharging
                }
            }

            ProtectionModeUI.PICKPOCKET -> {
                if (state.isMonitoring) {
                    true
                } else {
                    !state.isCharging   //  Only disable when charging
                }
            }
        }

        val text = when {
            state.isMonitoring -> "Disarm"
            else -> "Hold On"

        }

        _uiState.value = state.copy(
            buttonEnabled = enabled,
            buttonText = text
        )
    }

    // ---------------------------
    // Battery Receiver
    // ---------------------------

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateChargingState()
        }
    }

    private val volumeObserver = object : ContentObserver(
        Handler(Looper.getMainLooper())
    ) {
        override fun onChange(selfChange: Boolean) {
            updateVolumeOnly()
        }
    }


    init {

        viewModelScope.launch {
            preferences.pickPocketMode.collect { mode ->

                val (finalThreshold, finalDelay) = when (mode) {
                    "high" -> 3f to 1000L
                    "crowded" -> 5f to 3000L
                    "normal" -> 8f to 8000L
                    "custom" -> {
                        val threshold = preferences.motionThreshold.first()
                        val delay = preferences.verificationDelay.first()
                        threshold to delay
                    }
                    else -> 8f to 8000L
                }
                if (mode != "custom") {
                    preferences.setMotionThreshold(finalThreshold)
                    preferences.setVerificationDelay(finalDelay)
                }

                _uiState.value = _uiState.value.copy(
                    pickPocketMode = mode,
                    motionThreshold = finalThreshold,
                    verificationDelay = finalDelay
                )

            }
        }



        viewModelScope.launch {
            scheduleRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(
                    scheduleOn = settings.enabled && settings.schedules.any { it.enabled }
                )
            }
        }

        viewModelScope.launch {
            autoRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(autoOn = settings.enabled)
            }
        }

        viewModelScope.launch {
            safetyRepository.settings.collect { settings ->
                _uiState.value = _uiState.value.copy(
                    safetyOn = settings.masterEnabled,
                    safetyTimeoutMinutes = settings.checkInTimeoutMinutes,
                    guardianOn = settings.masterEnabled && settings.guardianEnabled
                )
            }
        }

        viewModelScope.launch {
            safetyRepository.contacts.collect { contacts ->
                _uiState.value = _uiState.value.copy(safetyContacts = contacts.size)
            }
        }

        viewModelScope.launch {
            SafetyMonitorService.isRunning.collect { running ->
                _uiState.value = _uiState.value.copy(safetyMonitoring = running)
            }
        }

        viewModelScope.launch {
            safetyRepository.journey.collect { journey ->
                val open = journey?.isOpen == true
                _uiState.value = _uiState.value.copy(
                    journeyLabel = if (open) journey.label else "",
                    journeyMinutesLeft = if (open) {
                        RouteGuardian.minutesLeft(journey.dueAt, System.currentTimeMillis())
                    } else 0
                )
            }
        }

        viewModelScope.launch {
            safetyRepository.safePlaces.collect { places ->
                _uiState.value = _uiState.value.copy(safePlaces = places.size)
            }
        }

        viewModelScope.launch {
            safetyRepository.session.collect { session ->
                _uiState.value = _uiState.value.copy(
                    safetyCheckInOpen = session?.isOpen == true
                )
            }
        }

        viewModelScope.launch {
            SecurityEngine.mode.collect { mode ->
                _uiState.value = _uiState.value.copy(
                    selectedMode = mode
                )
                updateButtonState()
            }
        }
        app.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            volumeObserver
        )

        // Observe charging changes
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        app.registerReceiver(batteryReceiver, filter)

        observeEngineState()

        // Initial sync
        updateChargingState()
        updateVolumeOnly()

    }


    /**
     * Takes one reading of Protection Health for the Smart Safety tab.
     *
     * Deliberately a snapshot rather than a subscription: the Smart Safety
     * screen re-reads permissions every second to drive its check-in countdown,
     * and there is nothing on this tab worth paying that for. The home screen
     * asks once, when the tab is opened.
     */
    fun refreshSafetyHealth() {
        viewModelScope.launch {
            val settings = safetyRepository.settings.first()
            val contacts = safetyRepository.contacts.first()
            val lastActivity = safetyRepository.lastActivityAt.first()

            val report = ProtectionHealth.evaluate(
                ProtectionHealthManager.input(
                    context = app,
                    settings = settings,
                    lastActivityAt = lastActivity,
                    trustedContactCount = contacts.size,
                    safePlaceCount = safetyRepository.currentSafePlaces().size
                )
            )

            _uiState.value = _uiState.value.copy(
                safetyBlocking = report.blocking.size,
                safetyLimited = report.overall == HealthStatus.LIMITED
            )
        }
    }

    private fun updateVolumeOnly() {
        val percent = AlarmVolume.percent(app)
        _uiState.value = _uiState.value.copy(
            isVolumeLow = AlarmVolume.isTooQuiet(percent),
            volumePercent = percent
        )
    }

    fun setAlarmVolumeFromPercent(percent: Float) {
        val applied = AlarmVolume.setPercent(app, percent)
        _uiState.value = _uiState.value.copy(
            volumePercent = applied,
            isVolumeLow = AlarmVolume.isTooQuiet(applied)
        )
    }

    // ---------------------------------------
    // Observe SecurityEngine
    // ---------------------------------------

    private fun observeEngineState() {
        viewModelScope.launch {
            SecurityEngine.state.collect { state ->

                when (state) {

                    SecurityState.Idle -> {
                        _uiState.value = _uiState.value.copy(
                            isMonitoring = false,
                            isAlertActive = false
                        )
                    }

                    SecurityState.Monitoring -> {
                        _uiState.value = _uiState.value.copy(
                            isMonitoring = true,
                            isAlertActive = false
                        )
                    }

                    is SecurityState.Alert -> {
                        _uiState.value = _uiState.value.copy(
                            isMonitoring = true,
                            isAlertActive = true
                        )
                    }
                }

                updateButtonState()
            }
        }
    }

    // ---------------------------------------
    // Charging
    // ---------------------------------------

    private fun updateChargingState() {

        val batteryIntent = app.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val status = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            -1
        )

        val charging =
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

        val level = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_LEVEL,
            0
        ) ?: 0

        val scale = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_SCALE,
            100
        ) ?: 100

        val batteryPercent = (level * 100) / scale

        _uiState.value = _uiState.value.copy(
            isCharging = charging,
            batteryPercent = batteryPercent
        )

        updateButtonState()
    }

    private fun isDeviceCharging(): Boolean {
        val batteryIntent = app.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val status = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            -1
        )

        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
    }

    override fun onCleared() {
        app.unregisterReceiver(batteryReceiver)
        app.contentResolver.unregisterContentObserver(volumeObserver)
        super.onCleared()
    }


    //pickpocket sensor value

    fun setPickPocketMode(mode: String) {
        viewModelScope.launch {
            preferences.setPickPocketMode(mode)
        }
    }

    fun setMotionThreshold(value: Float) {
        viewModelScope.launch {
            preferences.setMotionThreshold(value)
        }
    }

    fun setVerificationDelay(value: Long) {
        viewModelScope.launch {
            preferences.setVerificationDelay(value)
        }
    }

}