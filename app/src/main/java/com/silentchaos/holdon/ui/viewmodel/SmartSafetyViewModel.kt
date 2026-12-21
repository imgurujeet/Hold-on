package com.silentchaos.holdon.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.safety.HealthReport
import com.silentchaos.holdon.safety.HealthStatus
import com.silentchaos.holdon.safety.ProtectionHealth
import com.silentchaos.holdon.safety.ProtectionHealthManager
import com.silentchaos.holdon.safety.SafetyMonitorService
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.SafetySettings
import com.silentchaos.holdon.safety.SmartSafetyController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SmartSafetyUiState(
    val settings: SafetySettings = SafetySettings(),
    val health: HealthReport = HealthReport(HealthStatus.NOT_CONFIGURED, emptyList()),
    val monitoring: Boolean = false,
    val antiTheftRunning: Boolean = false,
    val lastActivation: SmartSafetyController.Activation? = null
)

class SmartSafetyViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repository = SafetyRepository(app)
    private val lastActivation = MutableStateFlow<SmartSafetyController.Activation?>(null)

    /** Re-reads permissions periodically: the user can change them in system settings. */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(10_000)
        }
    }

    val uiState: StateFlow<SmartSafetyUiState> = combine(
        repository.settings,
        repository.lastActivityAt,
        SafetyMonitorService.isRunning,
        lastActivation,
        ticker
    ) { settings, lastActivity, monitoring, activation, now ->
        val input = ProtectionHealthManager.input(
            context = app,
            settings = settings,
            lastActivityAt = lastActivity,
            now = now
        )
        SmartSafetyUiState(
            settings = settings,
            health = ProtectionHealth.evaluate(input),
            monitoring = monitoring,
            antiTheftRunning = SmartSafetyController.antiTheftRunning(),
            lastActivation = activation
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SmartSafetyUiState())

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            lastActivation.value = SmartSafetyController.setEnabled(app, enabled)
        }
    }

    /** Called when returning to the screen, e.g. from the system permission dialog. */
    fun refresh() {
        viewModelScope.launch {
            val settings = repository.current()
            if (settings.masterEnabled) {
                lastActivation.value = SmartSafetyController.sync(app)
            }
        }
    }

    fun setDisplayName(name: String) {
        viewModelScope.launch { repository.update { it.copy(displayName = name.trim()) } }
    }

    fun missingLocationPermissions(): Array<String> =
        if (SmartSafetyController.hasLocationPermission(app)) emptyArray()
        else SmartSafetyController.foregroundLocationPermissions()
}
