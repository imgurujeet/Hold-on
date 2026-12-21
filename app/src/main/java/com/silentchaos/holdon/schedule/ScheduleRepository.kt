package com.silentchaos.holdon.schedule

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.scheduleDataStore by preferencesDataStore(name = "schedule_prefs")

class ScheduleRepository(context: Context) {

    private val store = context.applicationContext.scheduleDataStore

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("schedule_enabled")
        val KEY_NOTIFY = booleanPreferencesKey("schedule_notify")
        val KEY_AUTO_STOP = booleanPreferencesKey("schedule_auto_stop")
        val KEY_SCHEDULES = stringPreferencesKey("schedules_json")

        /** True while protection is running because a schedule started it. */
        val KEY_SESSION_ACTIVE = booleanPreferencesKey("schedule_session_active")

        val json = Json { ignoreUnknownKeys = true }
        val listSerializer = ListSerializer(ProtectionSchedule.serializer())
    }

    val settings: Flow<ScheduleSettings> = store.data.map { prefs ->
        ScheduleSettings(
            enabled = prefs[KEY_ENABLED] ?: false,
            notifyOnChange = prefs[KEY_NOTIFY] ?: true,
            autoStopAtEnd = prefs[KEY_AUTO_STOP] ?: true,
            schedules = prefs[KEY_SCHEDULES]?.let {
                runCatching { json.decodeFromString(listSerializer, it) }.getOrNull()
            } ?: emptyList()
        )
    }

    val sessionActive: Flow<Boolean> = store.data.map { it[KEY_SESSION_ACTIVE] ?: false }

    suspend fun current(): ScheduleSettings = settings.first()

    suspend fun isSessionActive(): Boolean = sessionActive.first()

    suspend fun setEnabled(value: Boolean) = store.edit { it[KEY_ENABLED] = value }

    suspend fun setNotify(value: Boolean) = store.edit { it[KEY_NOTIFY] = value }

    suspend fun setAutoStop(value: Boolean) = store.edit { it[KEY_AUTO_STOP] = value }

    suspend fun setSessionActive(value: Boolean) = store.edit { it[KEY_SESSION_ACTIVE] = value }

    suspend fun upsert(schedule: ProtectionSchedule) = updateList { list ->
        val index = list.indexOfFirst { it.id == schedule.id }
        if (index >= 0) list.toMutableList().apply { set(index, schedule) }
        else list + schedule
    }

    suspend fun delete(id: String) = updateList { list -> list.filterNot { it.id == id } }

    private suspend fun updateList(
        transform: (List<ProtectionSchedule>) -> List<ProtectionSchedule>
    ) {
        store.edit { prefs ->
            val current = prefs[KEY_SCHEDULES]?.let {
                runCatching { json.decodeFromString(listSerializer, it) }.getOrNull()
            } ?: emptyList()
            prefs[KEY_SCHEDULES] = json.encodeToString(listSerializer, transform(current))
        }
    }
}
