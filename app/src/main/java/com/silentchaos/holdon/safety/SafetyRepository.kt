package com.silentchaos.holdon.safety

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.safetyDataStore by preferencesDataStore(name = "safety_prefs")

/**
 * Smart Safety's own DataStore. Separate from `auto_prefs` and `schedule_prefs`
 * on purpose — see [SafetySettings].
 */
class SafetyRepository(context: Context) {

    private val store = context.applicationContext.safetyDataStore

    private companion object {
        val MASTER = booleanPreferencesKey("master_enabled")
        val SETUP_DONE = booleanPreferencesKey("setup_complete")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val KEEP_ALIVE = booleanPreferencesKey("keep_alive")

        /** Last time monitoring actually did something. Protection Health reads it. */
        val LAST_ACTIVITY = longPreferencesKey("last_activity_at")
    }

    private fun Preferences.read(): SafetySettings {
        val d = SafetySettings()
        return SafetySettings(
            masterEnabled = this[MASTER] ?: d.masterEnabled,
            setupComplete = this[SETUP_DONE] ?: d.setupComplete,
            displayName = this[DISPLAY_NAME] ?: d.displayName,
            keepAliveRequested = this[KEEP_ALIVE] ?: d.keepAliveRequested
        )
    }

    val settings: Flow<SafetySettings> = store.data.map { it.read() }

    val lastActivityAt: Flow<Long> = store.data.map { it[LAST_ACTIVITY] ?: 0L }

    suspend fun current(): SafetySettings = settings.first()

    suspend fun currentLastActivity(): Long = lastActivityAt.first()

    suspend fun update(transform: (SafetySettings) -> SafetySettings) {
        store.edit { p ->
            val n = transform(p.read())
            p[MASTER] = n.masterEnabled
            p[SETUP_DONE] = n.setupComplete
            p[DISPLAY_NAME] = n.displayName
            p[KEEP_ALIVE] = n.keepAliveRequested
        }
    }

    suspend fun markActivity(at: Long = System.currentTimeMillis()) {
        store.edit { it[LAST_ACTIVITY] = at }
    }
}
