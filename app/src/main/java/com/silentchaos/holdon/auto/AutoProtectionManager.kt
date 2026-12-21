package com.silentchaos.holdon.auto

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.silentchaos.holdon.engine.SecurityEngine
import com.silentchaos.holdon.engine.SecurityEngineService
import com.silentchaos.holdon.engine.SecurityState
import com.silentchaos.holdon.schedule.ScheduleManager
import com.silentchaos.holdon.schedule.ScheduleRepository
import java.text.SimpleDateFormat
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale

/**
 * Automatic, crowd-aware pickpocket protection.
 *
 * Runs as a chain of single alarms ("checks"). Each check:
 *  1. Skips cheaply if snoozed, charging, on Wi-Fi or protection is already on.
 *  2. Does one 5 s filtered Bluetooth scan (if enabled) and reads the last
 *     activity from Play Services Activity Recognition.
 *  3. Scores the situation ([RiskScorer]) and arms/disarms with hysteresis.
 *  4. Schedules the next check: sooner to confirm a crowd, slower when still.
 *
 * Nothing runs between checks, and no service stays alive until protection
 * actually turns on.
 */
object AutoProtectionManager {

    private const val TAG = "AutoProtection"
    private const val REQUEST_CODE_TICK = 4402
    const val ACTION_TICK = "com.silentchaos.holdon.action.AUTO_TICK"

    private const val QUICK_CONFIRM_MS = 30_000L
    private const val MOTION_KICK_MS = 15_000L
    private const val MIN_DELAY_MS = 5_000L
    private const val STILL_SLOWDOWN = 3

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /** Apply current settings: (un)register activity updates and (re)arm the check alarm. */
    suspend fun sync(context: Context, checkSoon: Boolean = false) {
        val app = context.applicationContext
        val repo = AutoRepository(app)
        val settings = repo.currentSettings()

        if (!settings.enabled) {
            cancelTick(app)
            ActivityTracker.unregister(app)
            repo.updateRuntime { it.copy(status = "Off", highStreak = 0, lowStreak = 0) }
            return
        }

        if (settings.useMotion && ActivityTracker.hasPermission(app)) {
            ActivityTracker.register(app)
        } else {
            ActivityTracker.unregister(app)
        }

        val now = System.currentTimeMillis()
        val runtime = repo.currentRuntime()
        val at = if (checkSoon) now + MIN_DELAY_MS
        else maxOf(now + MIN_DELAY_MS, runtime.lastCheckAt + settings.interval.millis)
        scheduleTick(app, at)
    }

    suspend fun onMotionChanged(context: Context, motion: MotionState) {
        val app = context.applicationContext
        val repo = AutoRepository(app)
        val previous = repo.currentRuntime().motion
        repo.updateRuntime { it.copy(motion = motion, motionAt = System.currentTimeMillis()) }

        // Just started moving: check soon instead of waiting a full interval
        if (repo.currentSettings().enabled && motion.isMoving && !previous.isMoving) {
            scheduleTick(app, System.currentTimeMillis() + MOTION_KICK_MS)
        }
    }

    // ------------------------------------------------------------------
    // One check
    // ------------------------------------------------------------------

    suspend fun onTick(context: Context) {
        val app = context.applicationContext
        val repo = AutoRepository(app)
        val settings = repo.currentSettings()
        if (!settings.enabled) {
            cancelTick(app)
            return
        }

        val runtime = repo.currentRuntime()
        val learning = repo.currentLearning()
        val now = System.currentTimeMillis()
        val engineState = SecurityEngine.state.value
        // Ask the service, don't infer from the alert state: the state goes Idle
        // the moment a user authenticates, while the service is still running.
        val running = SecurityEngine.isRunning.value
        val armedByAuto = runtime.sessionActive && running
        val interval = settings.interval.millis

        // Clear a stale flag (e.g. service was killed)
        if (runtime.sessionActive && !running) repo.setSessionActive(false)

        // ---- Cheap gates: no scan at all ----
        val gate: String? = when {
            now < runtime.snoozeUntil ->
                "Paused until ${clock(runtime.snoozeUntil)} because you turned protection off"
            running && !armedByAuto -> "Protection is already on. Auto mode is standing by"
            !armedByAuto && isCharging(app) -> "Paused while charging"
            !armedByAuto && settings.pauseOnWifi && isOnWifi(app) -> "Paused while connected to Wi-Fi"
            !settings.useCrowd && !settings.useMotion -> "Turn on at least one signal"
            else -> null
        }
        if (gate != null) {
            repo.updateRuntime {
                it.copy(lastCheckAt = now, status = gate, highStreak = 0, lowStreak = 0)
            }
            val next = if (now < runtime.snoozeUntil) runtime.snoozeUntil + MIN_DELAY_MS
            else now + interval
            scheduleTick(app, next)
            return
        }

        // ---- Gather signals ----
        var nearby: Int? = null
        var total = -1
        var crowdNote: String? = null
        val leftForHome = armedByAuto && settings.pauseOnWifi && isOnWifi(app)

        if (settings.useCrowd && !leftForHome) {
            when (val outcome = BleCrowdScanner.scan(app)) {
                is BleCrowdScanner.Outcome.Success -> {
                    nearby = outcome.nearby; total = outcome.total
                }
                BleCrowdScanner.Outcome.Unsupported -> crowdNote = "Crowd detection needs Android 12+"
                BleCrowdScanner.Outcome.NoPermission -> crowdNote = "Nearby devices permission is off"
                BleCrowdScanner.Outcome.BluetoothOff -> crowdNote = "Bluetooth is off, using movement only"
                is BleCrowdScanner.Outcome.Failed -> crowdNote = "Bluetooth scan failed (${outcome.code})"
            }
        }

        val motion = if (settings.useMotion && ActivityTracker.hasPermission(app))
            runtime.motion else MotionState.UNKNOWN

        val score = if (leftForHome) 0 else RiskScorer.score(
            nearbyDevices = nearby,
            crowdThreshold = settings.crowdSensitivity.deviceThreshold,
            motion = motion,
            useMotion = settings.useMotion
        )
        val decision = RiskScorer.decide(
            score = score,
            armed = armedByAuto,
            highStreak = runtime.highStreak,
            lowStreak = runtime.lowStreak,
            bias = learning.bias
        )

        // ---- Act ----
        var armedNow = armedByAuto
        var actionNote: String? = null
        when (decision.action) {
            RiskScorer.Action.ARM -> {
                if (startProtection(app, settings, nearby, motion)) {
                    armedNow = true
                    actionNote = "Turned on: busy place detected"
                }
            }
            RiskScorer.Action.DISARM -> {
                val scheduleWindowOpen = ScheduleRepository(app).current()
                    .activeWindow(ZonedDateTime.now()) != null
                when {
                    !settings.autoOff -> actionNote = "Crowd cleared. Protection stays on until you disarm"
                    engineState is SecurityState.Alert -> actionNote = "Crowd cleared, but an alert is active"
                    scheduleWindowOpen -> actionNote = "Crowd cleared. Staying on for your schedule"
                    else -> {
                        stopProtection(app)
                        armedNow = false
                        actionNote = "Turned off: crowd cleared"
                        if (settings.notify) AutoNotifier.showDisarmed(app)
                    }
                }
            }
            RiskScorer.Action.NONE -> Unit
        }

        val signalText = buildList {
            nearby?.let { add("$it device${if (it == 1) "" else "s"} nearby") }
            if (settings.useMotion) add(motion.label)
            if (leftForHome) add("on Wi-Fi")
        }.joinToString(" · ")

        val status = listOfNotNull(
            actionNote ?: if (armedNow) "On (auto)" else "Watching",
            signalText.ifBlank { null },
            crowdNote
        ).joinToString(" · ")

        val armedAt = when {
            decision.action == RiskScorer.Action.ARM && armedNow -> now
            !armedNow -> 0L
            else -> runtime.armedAt
        }

        repo.updateRuntime {
            it.copy(
                lastCheckAt = now,
                nearbyDevices = nearby ?: -1,
                totalDevices = total,
                score = score,
                highStreak = if (decision.action == RiskScorer.Action.ARM) 0 else decision.highStreak,
                lowStreak = if (decision.action == RiskScorer.Action.DISARM) 0 else decision.lowStreak,
                sessionActive = armedNow,
                armedAt = armedAt,
                status = status
            )
        }

        val nextDelay = when {
            !armedNow && decision.highStreak == 1 -> QUICK_CONFIRM_MS
            !armedNow && settings.useMotion && motion == MotionState.STILL -> interval * STILL_SLOWDOWN
            else -> interval
        }
        scheduleTick(app, now + nextDelay)
    }

    // ------------------------------------------------------------------
    // Start / stop
    // ------------------------------------------------------------------

    private fun startProtection(
        context: Context,
        settings: AutoSettings,
        nearby: Int?,
        motion: MotionState
    ): Boolean {
        val intent = startIntent(context, settings)
        val reason = listOfNotNull(
            nearby?.let { "$it devices nearby" },
            motion.takeIf { it.isMoving }?.label
        ).joinToString(" · ").ifBlank { "Busy place detected" }

        return try {
            ContextCompat.startForegroundService(context, intent)
            if (settings.notify) AutoNotifier.showArmed(context, reason)
            true
        } catch (e: IllegalStateException) {
            // Background start blocked (no exact-alarm access): ask with one tap
            Log.w(TAG, "Background start blocked", e)
            AutoNotifier.showTapToStart(context, intent, reason)
            false
        }
    }

    fun startIntent(context: Context, settings: AutoSettings): Intent =
        Intent(context, SecurityEngineService::class.java).apply {
            action = SecurityEngineService.ACTION_START
            putExtra(SecurityEngineService.EXTRA_MODE, SecurityEngineService.MODE_PICKPOCKET)
            putExtra(SecurityEngineService.EXTRA_SOURCE, SecurityEngineService.SOURCE_AUTO)
            settings.detectionSensitivity.threshold?.let {
                putExtra(SecurityEngineService.EXTRA_THRESHOLD, it)
            }
            settings.detectionSensitivity.delayMs?.let {
                putExtra(SecurityEngineService.EXTRA_DELAY, it)
            }
        }

    private fun stopProtection(context: Context) {
        val intent = Intent(context, SecurityEngineService::class.java).apply {
            action = SecurityEngineService.ACTION_STOP
            putExtra(SecurityEngineService.EXTRA_STOP_REASON, SecurityEngineService.STOP_REASON_AUTO)
        }
        try {
            context.startService(intent)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not stop service", e)
        }
    }

    // ------------------------------------------------------------------
    // Alarm + helpers
    // ------------------------------------------------------------------

    private fun scheduleTick(context: Context, atMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = tickPendingIntent(context)
        if (ScheduleManager.canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        }
    }

    private fun cancelTick(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tickPendingIntent(context))
    }

    private fun tickPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_TICK,
            Intent(context, AutoProtectionReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun isCharging(context: Context): Boolean {
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun clock(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}
