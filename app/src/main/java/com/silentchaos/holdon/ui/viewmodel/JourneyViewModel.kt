package com.silentchaos.holdon.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.safety.Journey
import com.silentchaos.holdon.safety.JourneyOutcome
import com.silentchaos.holdon.safety.RouteGuardian
import com.silentchaos.holdon.safety.RouteGuardianManager
import com.silentchaos.holdon.safety.SafePlace
import com.silentchaos.holdon.safety.SavedRoute
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.SafetySettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JourneyUiState(
    val settings: SafetySettings = SafetySettings(),
    val places: List<SafePlace> = emptyList(),
    val journey: Journey? = null,
    val routes: List<SavedRoute> = emptyList(),
    val now: Long = System.currentTimeMillis()
) {
    /** The learned way to a place, if one has been walked enough to be usable. */
    fun routeTo(placeId: String): SavedRoute? =
        routes.firstOrNull { it.destinationPlaceId == placeId && it.isUsable }

    val walking: Boolean get() = journey?.isOpen == true

    val minutesLeft: Int
        get() = journey?.let { RouteGuardian.minutesLeft(it.dueAt, now) } ?: 0
}

class JourneyViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repository = SafetyRepository(app)

    /** Only to count down the minutes on screen; nothing in the engine uses it. */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000)
        }
    }

    val uiState: StateFlow<JourneyUiState> = combine(
        repository.settings, repository.safePlaces, repository.journey,
        repository.savedRoutes, ticker
    ) { settings, places, journey, routes, now ->
        JourneyUiState(
            settings = settings,
            places = places,
            journey = journey,
            routes = routes,
            now = now
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JourneyUiState())

    fun start(
        label: String,
        minutes: Int,
        destinationPlaceId: String,
        watchForStops: Boolean,
        watchRoute: Boolean
    ) {
        viewModelScope.launch {
            RouteGuardianManager.start(
                context = app,
                label = label,
                minutes = minutes,
                destinationPlaceId = destinationPlaceId,
                watchForStops = watchForStops,
                watchRoute = watchRoute
            )
        }
    }

    fun forgetRoute(destinationPlaceId: String) {
        viewModelScope.launch { repository.forgetRoute(destinationPlaceId) }
    }

    fun arrived() {
        viewModelScope.launch { RouteGuardianManager.end(app, JourneyOutcome.ARRIVED) }
    }

    fun cancel() {
        viewModelScope.launch { RouteGuardianManager.end(app, JourneyOutcome.ENDED) }
    }

    /** Add time without restarting the watch — the walk just took longer. */
    fun addMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateJourney { existing ->
                if (existing?.isOpen != true) return@updateJourney existing
                existing.copy(
                    dueAt = existing.dueAt + minutes * 60_000L,
                    // Giving it more time also clears the question it already
                    // asked, so being late twice can still be noticed.
                    askedAt = 0L,
                    outcome = ""
                )
            }
            RouteGuardianManager.sync(app)
        }
    }
}
