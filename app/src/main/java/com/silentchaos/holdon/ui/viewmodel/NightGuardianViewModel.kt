package com.silentchaos.holdon.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.safety.NightGuardianManager
import com.silentchaos.holdon.safety.SafePlace
import com.silentchaos.holdon.safety.SafetyLocation
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.SafetySettings
import com.silentchaos.holdon.safety.SafetyWifi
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
    /** The network the phone is on right now, so it can be saved alongside the place. */
    fun currentWifi(): String = SafetyWifi.currentSsid(app)

    fun addPlaceHere(label: String, radiusMeters: Int, includeWifi: Boolean) {
        viewModelScope.launch {
            transient.value = transient.value.copy(saving = true, problem = null)

            val wifi = if (includeWifi) SafetyWifi.currentSsid(app) else ""
            val fix = SafetyLocation.currentFix(app)

            // Indoors there is often no fix at all, which is exactly where the
            // Wi-Fi name is the better answer -- so a network alone is enough
            // to save the place rather than a dead end.
            if (fix == null && wifi.isBlank()) {
                transient.value = transient.value.copy(
                    saving = false,
                    problem = "No location fix and no Wi-Fi to go on. Open a map app for a " +
                            "moment so the phone gets a fix, or try again on your home Wi-Fi."
                )
                return@launch
            }

            repository.saveSafePlace(
                SafePlace(
                    id = UUID.randomUUID().toString(),
                    label = label.ifBlank { "Safe place" },
                    latitude = fix?.latitude ?: 0.0,
                    longitude = fix?.longitude ?: 0.0,
                    // A place with no fix is recognised by its Wi-Fi only, and
                    // a zero radius says so rather than pretending to a spot.
                    radiusMeters = if (fix == null) 0 else radiusMeters,
                    wifiSsid = wifi
                )
            )
            transient.value = transient.value.copy(saving = false)
            NightGuardianManager.sync(app)
        }
    }

    /** Attach the Wi-Fi the phone is on now to a place saved before (or without) it. */
    fun attachWifi(place: SafePlace) {
        viewModelScope.launch {
            val wifi = SafetyWifi.currentSsid(app)
            if (wifi.isBlank()) {
                transient.value = transient.value.copy(
                    problem = "Not on a Wi-Fi network right now, so there's no name to save. " +
                            "Try this while you're on the network you want recognised."
                )
                return@launch
            }
            repository.saveSafePlace(place.copy(wifiSsid = wifi))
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
