package com.silentchaos.holdon.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.safety.CheckInManager
import com.silentchaos.holdon.safety.CheckInReason
import com.silentchaos.holdon.safety.CheckInSession
import com.silentchaos.holdon.safety.HealthReport
import com.silentchaos.holdon.safety.HealthStatus
import com.silentchaos.holdon.safety.ProtectionHealth
import com.silentchaos.holdon.safety.ProtectionHealthManager
import com.silentchaos.holdon.safety.Journey
import com.silentchaos.holdon.safety.PendingAlert
import com.silentchaos.holdon.safety.SafePlace
import com.silentchaos.holdon.safety.SafetyEvent
import com.silentchaos.holdon.safety.SafetyMonitorService
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.SafetySettings
import com.silentchaos.holdon.safety.SmartSafetyController
import com.silentchaos.holdon.safety.TrustedContact
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class SmartSafetyUiState(
    val settings: SafetySettings = SafetySettings(),
    val health: HealthReport = HealthReport(HealthStatus.NOT_CONFIGURED, emptyList()),
    val contacts: List<TrustedContact> = emptyList(),
    val safePlaces: List<SafePlace> = emptyList(),
    val journey: Journey? = null,
    val pendingAlert: PendingAlert? = null,
    val session: CheckInSession? = null,
    val events: List<SafetyEvent> = emptyList(),
    val monitoring: Boolean = false,
    val antiTheftRunning: Boolean = false,
    val now: Long = System.currentTimeMillis(),
    val lastActivation: SmartSafetyController.Activation? = null
) {
    /** The check-in the user still has to answer, if any. */
    val openSession: CheckInSession? get() = session?.takeIf { it.isOpen && it.escalatedAt == 0L }

    val canAddContact: Boolean get() = contacts.size < SafetyRepository.MAX_CONTACTS
}

class SmartSafetyViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repository = SafetyRepository(app)
    private val lastActivation = MutableStateFlow<SmartSafetyController.Activation?>(null)

    /** Drives the check-in countdown and re-reads permissions the user may change. */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }

    private val config = combine(
        repository.settings, repository.contacts, repository.session
    ) { settings, contacts, session -> Triple(settings, contacts, session) }

    private val places = combine(
        repository.safePlaces, repository.journey, repository.pendingAlert
    ) { places, journey, pending -> Triple(places, journey, pending) }

    private val history = combine(
        repository.events, repository.lastActivityAt, SafetyMonitorService.isRunning
    ) { events, lastActivity, monitoring -> Triple(events, lastActivity, monitoring) }

    val uiState: StateFlow<SmartSafetyUiState> = combine(
        config, history, lastActivation, ticker, places
    ) { (settings, contacts, session), (events, lastActivity, monitoring), activation, now, (safePlaces, journey, pendingAlert) ->
        val input = ProtectionHealthManager.input(
            context = app,
            settings = settings,
            lastActivityAt = lastActivity,
            trustedContactCount = contacts.size,
            safePlaceCount = safePlaces.size,
            now = now
        )
        SmartSafetyUiState(
            settings = settings,
            health = ProtectionHealth.evaluate(input),
            contacts = contacts,
            safePlaces = safePlaces,
            journey = journey,
            pendingAlert = pendingAlert,
            session = session,
            events = events,
            monitoring = monitoring,
            antiTheftRunning = SmartSafetyController.antiTheftRunning(),
            now = now,
            lastActivation = activation
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SmartSafetyUiState())

    // ------------------------------------------------------------------
    // Master switch
    // ------------------------------------------------------------------

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            lastActivation.value = SmartSafetyController.setEnabled(app, enabled)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (repository.current().masterEnabled) {
                lastActivation.value = SmartSafetyController.sync(app)
            }
        }
    }

    fun missingLocationPermissions(): Array<String> =
        if (SmartSafetyController.hasLocationPermission(app)) emptyArray()
        else SmartSafetyController.foregroundLocationPermissions()

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    fun update(transform: (SafetySettings) -> SafetySettings) {
        viewModelScope.launch { repository.update(transform) }
    }

    fun setDisplayName(name: String) = update { it.copy(displayName = name.trim()) }

    // ------------------------------------------------------------------
    // Contacts
    // ------------------------------------------------------------------

    fun saveContact(existingId: String?, name: String, phone: String, relationship: String) {
        viewModelScope.launch {
            repository.saveContact(
                TrustedContact(
                    id = existingId ?: UUID.randomUUID().toString(),
                    name = name.trim(),
                    phoneNumber = phone.trim(),
                    relationship = relationship.trim()
                )
            )
        }
    }

    fun removeContact(id: String) {
        viewModelScope.launch { repository.removeContact(id) }
    }

    // ------------------------------------------------------------------
    // Check-ins
    // ------------------------------------------------------------------

    /** The "try it now" button: runs the real flow, labelled as a test throughout. */
    fun runTestCheckIn() {
        viewModelScope.launch {
            CheckInManager.requestCheckIn(app, CheckInReason.MANUAL_TEST, isTest = true)
        }
    }

    fun markSafe() {
        viewModelScope.launch { CheckInManager.markSafe(app) }
    }

    fun requestHelp() {
        viewModelScope.launch { CheckInManager.requestHelp(app) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearEvents() }
    }
}
