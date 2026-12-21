package com.silentchaos.holdon.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.safety.NightGuardianManager
import com.silentchaos.holdon.safety.SafePlace
import com.silentchaos.holdon.safety.SafetyLocation
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.SafetySettings
import com.silentchaos.holdon.safety.SmartSafetyController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class NightGuardianUiState(
    val settings: SafetySettings = SafetySettings(),
    val places: List<SafePlace> = emptyList(),
    val saving: Boolean = false,
    /** Set when saving a place failed, with the reason in the user's words. */
    val problem: String? = null
) {
    val canAddPlace: Boolean get() = places.size < SafetyRepository.MAX_SAFE_PLACES
}

class NightGuardianViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repository = SafetyRepository(app)

    private val transient = MutableStateFlow(NightGuardianUiState())

    val uiState: StateFlow<NightGuardianUiState> = combine(
        repository.settings, repository.safePlaces, transient
    ) { settings, places, local ->
        local.copy(settings = settings, places = places)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NightGuardianUiState())

    fun setEnabled(enabled: Boolean) = edit { it.copy(guardianEnabled = enabled) }

    fun setWindow(startMinutes: Int, endMinutes: Int) = edit {
        it.copy(guardianStartMinutes = startMinutes, guardianEndMinutes = endMinutes)
    }

    fun setInterval(minutes: Int) = edit { it.copy(guardianIntervalMinutes = minutes) }

    /**
     * Saves wherever the phone is standing as somewhere nobody needs to check
     * on you. One read of the last known fix — no tracking, no map provider,
     * no address lookup.
     */
    fun addPlaceHere(label: String, radiusMeters: Int) {
        viewModelScope.launch {
            transient.value = transient.value.copy(saving = true, problem = null)

            val fix = SafetyLocation.lastKnown(app)
            if (fix == null) {
                transient.value = transient.value.copy(
                    saving = false,
                    problem = "No location fix yet. Open a map app for a moment so the phone " +
                            "gets one, then try again."
                )
                return@launch
            }

            repository.saveSafePlace(
                SafePlace(
                    id = UUID.randomUUID().toString(),
                    label = label.ifBlank { "Safe place" },
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    radiusMeters = radiusMeters
                )
            )
            transient.value = transient.value.copy(saving = false)
            NightGuardianManager.sync(app)
        }
    }

    fun removePlace(id: String) {
        viewModelScope.launch {
            repository.removeSafePlace(id)
            NightGuardianManager.sync(app)
        }
    }

    fun dismissProblem() {
        transient.value = transient.value.copy(problem = null)
    }

    fun hasBackgroundLocation(): Boolean = SmartSafetyController.hasBackgroundLocation(app)

    private fun edit(transform: (SafetySettings) -> SafetySettings) {
        viewModelScope.launch {
            repository.update(transform)
            // One place decides what should be running; this just asks it again.
            NightGuardianManager.sync(app)
        }
    }
}
