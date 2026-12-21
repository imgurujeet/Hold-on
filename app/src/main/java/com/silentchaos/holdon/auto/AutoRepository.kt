package com.silentchaos.holdon.auto

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.silentchaos.holdon.schedule.ScheduleSensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.autoDataStore by preferencesDataStore(name = "auto_prefs")

class AutoRepository(context: Context) {

    private val store = context.applicationContext.autoDataStore

    private companion object {
        // Settings
        val ENABLED = booleanPreferencesKey("enabled")
        val DISCLOSURE = booleanPreferencesKey("disclosure_accepted")
        val USE_CROWD = booleanPreferencesKey("use_crowd")
        val USE_MOTION = booleanPreferencesKey("use_motion")
        val CROWD_SENS = stringPreferencesKey("crowd_sensitivity")
        val INTERVAL = stringPreferencesKey("interval")
        val PAUSE_WIFI = booleanPreferencesKey("pause_wifi")
        val AUTO_OFF = booleanPreferencesKey("auto_off")
        val NOTIFY = booleanPreferencesKey("notify")
        val SNOOZE_MIN = intPreferencesKey("snooze_minutes")
        val DETECT_SENS = stringPreferencesKey("detection_sensitivity")
        val LEARN = booleanPreferencesKey("learn_from_overrides")

        // Runtime
        val MOTION = stringPreferencesKey("rt_motion")
        val MOTION_AT = longPreferencesKey("rt_motion_at")
        val LAST_CHECK = longPreferencesKey("rt_last_check")
        val NEARBY = intPreferencesKey("rt_nearby")
        val TOTAL = intPreferencesKey("rt_total")
        val SCORE = intPreferencesKey("rt_score")
        val HIGH_STREAK = intPreferencesKey("rt_high_streak")
        val LOW_STREAK = intPreferencesKey("rt_low_streak")
        val SESSION = booleanPreferencesKey("rt_session")
        val ARMED_AT = longPreferencesKey("rt_armed_at")
        val SNOOZE_UNTIL = longPreferencesKey("rt_snooze_until")
        val STATUS = stringPreferencesKey("rt_status")

        // Learning
        val BIAS = intPreferencesKey("learn_bias")
        val FALSE_ALARMS = intPreferencesKey("learn_false_alarms")
        val MISSES = intPreferencesKey("learn_misses")
        val LEARNED_AT = longPreferencesKey("learn_at")
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, default: T): T =
        this[key]?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

    private fun Preferences.readSettings(): AutoSettings {
        val d = AutoSettings()
        return AutoSettings(
            enabled = this[ENABLED] ?: d.enabled,
            disclosureAccepted = this[DISCLOSURE] ?: d.disclosureAccepted,
            useCrowd = this[USE_CROWD] ?: d.useCrowd,
            useMotion = this[USE_MOTION] ?: d.useMotion,
            crowdSensitivity = enum(CROWD_SENS, d.crowdSensitivity),
            interval = enum(INTERVAL, d.interval),
            pauseOnWifi = this[PAUSE_WIFI] ?: d.pauseOnWifi,
            autoOff = this[AUTO_OFF] ?: d.autoOff,
            notify = this[NOTIFY] ?: d.notify,
            snoozeMinutes = this[SNOOZE_MIN] ?: d.snoozeMinutes,
            detectionSensitivity = enum(DETECT_SENS, d.detectionSensitivity),
            learnFromOverrides = this[LEARN] ?: d.learnFromOverrides
        )
    }

    private fun Preferences.readRuntime() = AutoRuntime(
        motion = enum(MOTION, MotionState.UNKNOWN),
        motionAt = this[MOTION_AT] ?: 0L,
        lastCheckAt = this[LAST_CHECK] ?: 0L,
        nearbyDevices = this[NEARBY] ?: -1,
        totalDevices = this[TOTAL] ?: -1,
        score = this[SCORE] ?: 0,
        highStreak = this[HIGH_STREAK] ?: 0,
        lowStreak = this[LOW_STREAK] ?: 0,
        sessionActive = this[SESSION] ?: false,
        armedAt = this[ARMED_AT] ?: 0L,
        snoozeUntil = this[SNOOZE_UNTIL] ?: 0L,
        status = this[STATUS] ?: ""
    )

    private fun Preferences.readLearning() = AutoLearning(
        bias = this[BIAS] ?: 0,
        falseAlarms = this[FALSE_ALARMS] ?: 0,
        misses = this[MISSES] ?: 0,
        lastLearnedAt = this[LEARNED_AT] ?: 0L
    )

    val settings: Flow<AutoSettings> = store.data.map { it.readSettings() }

    val runtime: Flow<AutoRuntime> = store.data.map { it.readRuntime() }

    val learning: Flow<AutoLearning> = store.data.map { it.readLearning() }

    suspend fun currentSettings() = settings.first()
    suspend fun currentRuntime() = runtime.first()
    suspend fun currentLearning() = learning.first()

    suspend fun updateSettings(transform: (AutoSettings) -> AutoSettings) {
        store.edit { p ->
            val n = transform(p.readSettings())
            p[ENABLED] = n.enabled
            p[DISCLOSURE] = n.disclosureAccepted
            p[USE_CROWD] = n.useCrowd
            p[USE_MOTION] = n.useMotion
            p[CROWD_SENS] = n.crowdSensitivity.name
            p[INTERVAL] = n.interval.name
            p[PAUSE_WIFI] = n.pauseOnWifi
            p[AUTO_OFF] = n.autoOff
            p[NOTIFY] = n.notify
            p[SNOOZE_MIN] = n.snoozeMinutes
            p[DETECT_SENS] = n.detectionSensitivity.name
            p[LEARN] = n.learnFromOverrides
        }
    }

    suspend fun updateRuntime(transform: (AutoRuntime) -> AutoRuntime) {
        store.edit { p ->
            p.writeRuntime(transform(p.readRuntime()))
        }
    }

    private fun MutablePreferences.writeRuntime(r: AutoRuntime) {
        this[MOTION] = r.motion.name
        this[MOTION_AT] = r.motionAt
        this[LAST_CHECK] = r.lastCheckAt
        this[NEARBY] = r.nearbyDevices
        this[TOTAL] = r.totalDevices
        this[SCORE] = r.score
        this[HIGH_STREAK] = r.highStreak
        this[LOW_STREAK] = r.lowStreak
        this[SESSION] = r.sessionActive
        this[ARMED_AT] = r.armedAt
        this[SNOOZE_UNTIL] = r.snoozeUntil
        this[STATUS] = r.status
    }

    suspend fun setSessionActive(value: Boolean) = updateRuntime {
        it.copy(
            sessionActive = value,
            armedAt = when {
                !value -> 0L
                it.armedAt == 0L -> System.currentTimeMillis()
                else -> it.armedAt
            }
        )
    }

    /**
     * Called when the user disarms an auto-started session: back off for a while,
     * and — if they allow learning — note that auto mode was too eager.
     */
    suspend fun snoozeAfterManualStop() {
        store.edit { p ->
            val settings = p.readSettings()
            val runtime = p.readRuntime()
            val now = System.currentTimeMillis()

            val armedFor = if (runtime.armedAt > 0L) now - runtime.armedAt else -1L
            val feedback = RiskScorer.feedbackForManualStop(armedFor)
            if (settings.learnFromOverrides && feedback != null) {
                val learning = p.readLearning()
                p[BIAS] = RiskScorer.adjustBias(learning.bias, feedback)
                p[FALSE_ALARMS] = learning.falseAlarms + 1
                p[LEARNED_AT] = now
            }

            p.writeRuntime(
                runtime.copy(
                    sessionActive = false,
                    armedAt = 0L,
                    snoozeUntil = now + settings.snoozeMinutes * 60_000L,
                    highStreak = 0,
                    lowStreak = 0
                )
            )
        }
    }

    /**
     * Called when the user starts protection by hand. If auto mode was watching
     * and had just decided there was no crowd, that is a miss worth learning from.
     */
    suspend fun onManualStart() {
        store.edit { p ->
            val settings = p.readSettings()
            if (!settings.enabled || !settings.learnFromOverrides) return@edit

            val runtime = p.readRuntime()
            val now = System.currentTimeMillis()
            val learning = p.readLearning()

            val checkedRecently = runtime.lastCheckAt > 0L &&
                    now - runtime.lastCheckAt <= settings.interval.millis * RiskScorer.MISS_WINDOW_FACTOR
            val hadSignal = runtime.nearbyDevices >= 0 || runtime.motion != MotionState.UNKNOWN
            val wouldNotHaveArmed = runtime.score < RiskScorer.armThreshold(learning.bias)
            val snoozed = now < runtime.snoozeUntil

            if (!checkedRecently || !hadSignal || !wouldNotHaveArmed || snoozed) return@edit

            p[BIAS] = RiskScorer.adjustBias(learning.bias, RiskScorer.Feedback.MISSED)
            p[MISSES] = learning.misses + 1
            p[LEARNED_AT] = now
        }
    }

    suspend fun resetLearning() {
        store.edit { p ->
            p[BIAS] = 0
            p[FALSE_ALARMS] = 0
            p[MISSES] = 0
            p[LEARNED_AT] = 0L
        }
    }

    suspend fun clearSnooze() = updateRuntime { it.copy(snoozeUntil = 0L) }
}
