package com.silentchaos.holdon.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silentchaos.holdon.schedule.BoundaryType
import com.silentchaos.holdon.schedule.ProtectionSchedule
import com.silentchaos.holdon.schedule.ScheduleManager
import com.silentchaos.holdon.schedule.ScheduleRepository
import com.silentchaos.holdon.schedule.ScheduleSettings
import com.silentchaos.holdon.schedule.formatBoundary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class ScheduleUiState(
    val settings: ScheduleSettings = ScheduleSettings(),
    val statusText: String = "",
    val isWindowActive: Boolean = false,
    val exactAlarmsAllowed: Boolean = true,
    val notificationsAllowed: Boolean = true,
    val loaded: Boolean = false
)

private data class Permissions(val exactAlarms: Boolean, val notifications: Boolean)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repository = ScheduleRepository(app)

    private val permissions = MutableStateFlow(readPermissions())

    /** Ticks every 30s so "Active now / Next start" stays current on screen. */
    private val clock = flow {
        while (true) {
            emit(ZonedDateTime.now())
            delay(30_000)
        }
    }

    val uiState: StateFlow<ScheduleUiState> =
        combine(repository.settings, permissions, clock) { settings, perms, now ->
            val active = settings.activeWindow(now)
            val next = settings.nextBoundary(now)
            val status = when {
                !settings.enabled -> "Off"
                settings.schedules.none { it.enabled } -> "On · no active windows"
                active != null ->
                    "Active now · ${active.schedule.displayName()} until " +
                            active.end.format(DateTimeFormatter.ofPattern("HH:mm"))
                next != null && next.type == BoundaryType.START ->
                    "Next start · ${formatBoundary(next.time, now)}"
                else -> "On"
            }
            ScheduleUiState(
                settings = settings,
                statusText = status,
                isWindowActive = active != null,
                exactAlarmsAllowed = perms.exactAlarms,
                notificationsAllowed = perms.notifications,
                loaded = true
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleUiState())

    /** Call when the screen resumes: the user may have changed permissions in system settings. */
    fun refreshPermissions() {
        permissions.value = readPermissions()
        reschedule()
    }

    fun setEnabled(value: Boolean) = update { repository.setEnabled(value) }

    fun setNotify(value: Boolean) = update { repository.setNotify(value) }

    fun setAutoStop(value: Boolean) = update { repository.setAutoStop(value) }

    fun save(schedule: ProtectionSchedule) = update {
        repository.upsert(schedule)
        // Adding the first window is a clear signal the user wants the feature on
        if (!repository.current().enabled && repository.current().schedules.size == 1) {
            repository.setEnabled(true)
        }
    }

    fun toggle(schedule: ProtectionSchedule, enabled: Boolean) =
        update { repository.upsert(schedule.copy(enabled = enabled)) }

    fun delete(id: String) = update { repository.delete(id) }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            ScheduleManager.reschedule(app)
        }
    }

    private fun reschedule() {
        viewModelScope.launch { ScheduleManager.reschedule(app) }
    }

    private fun readPermissions() = Permissions(
        exactAlarms = ScheduleManager.canScheduleExactAlarms(app),
        notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
    )
}
