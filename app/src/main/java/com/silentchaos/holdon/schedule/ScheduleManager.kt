package com.silentchaos.holdon.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.silentchaos.holdon.engine.SecurityEngine
import com.silentchaos.holdon.engine.SecurityEngineService
import com.silentchaos.holdon.engine.SecurityState
import java.time.ZonedDateTime

/**
 * Turns schedule windows into exactly one pending alarm: the next start or end
 * boundary. Nothing runs between boundaries, so scheduling costs no battery.
 *
 * At each boundary [handleBoundary] re-evaluates "should protection be on right
 * now?" instead of trusting the alarm's payload, which keeps it correct after
 * reboots, time-zone changes, edits and late alarms.
 */
object ScheduleManager {

    private const val TAG = "ScheduleManager"
    private const val REQUEST_CODE_BOUNDARY = 4201
    const val ACTION_BOUNDARY = "com.silentchaos.holdon.action.SCHEDULE_BOUNDARY"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        return alarmManager.canScheduleExactAlarms()
    }

    /** Cancel the pending alarm and set one for the next boundary, if any. */
    suspend fun reschedule(context: Context): ScheduleBoundary? {
        val appContext = context.applicationContext
        val settings = ScheduleRepository(appContext).current()
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        val pending = boundaryPendingIntent(appContext)

        alarmManager.cancel(pending)

        val next = settings.nextBoundary(ZonedDateTime.now()) ?: return null
        val triggerAt = next.time.toInstant().toEpochMilli()

        if (canScheduleExactAlarms(appContext)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } else {
            // Without exact-alarm access Android may delay this by several minutes,
            // and may refuse to start protection from the background (handled below).
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
        Log.d(TAG, "Next ${next.type} for '${next.schedule.displayName()}' at ${next.time}")
        return next
    }

    /** Called when a boundary alarm fires. */
    suspend fun handleBoundary(context: Context) {
        val appContext = context.applicationContext
        val repo = ScheduleRepository(appContext)
        val settings = repo.current()
        val window = settings.activeWindow(ZonedDateTime.now())
        val state = SecurityEngine.state.value
        val running = state !is SecurityState.Idle

        if (window != null) {
            // Respect anything already running (manual pickpocket or charger mode)
            if (!running) startScheduledProtection(appContext, window, settings.notifyOnChange)
        } else if (repo.isSessionActive()) {
            when {
                // Never silence an alert in progress just because the window ended
                state is SecurityState.Alert -> Unit

                !running -> repo.setSessionActive(false)

                settings.autoStopAtEnd -> {
                    stopProtection(appContext)
                    if (settings.notifyOnChange) ScheduleNotifier.showEnded(appContext)
                }

                else -> {
                    repo.setSessionActive(false)
                    if (settings.notifyOnChange) ScheduleNotifier.showEndedStillOn(appContext)
                }
            }
        }

        reschedule(appContext)
    }

    /**
     * After boot or an app update we only re-arm the alarm. Android 15 forbids
     * starting a media-playback foreground service from BOOT_COMPLETED, so if
     * a window is active we ask the user with one tap instead.
     */
    suspend fun handleSystemEvent(context: Context, offerResume: Boolean) {
        val appContext = context.applicationContext
        val settings = ScheduleRepository(appContext).current()
        reschedule(appContext)

        if (!offerResume) return
        val window = settings.activeWindow(ZonedDateTime.now()) ?: return
        if (SecurityEngine.state.value is SecurityState.Idle) {
            ScheduleNotifier.showTapToStart(appContext, window)
        }
    }

    private fun startScheduledProtection(
        context: Context,
        window: ScheduleWindow,
        notify: Boolean
    ) {
        if (isCharging(context)) {
            if (notify) ScheduleNotifier.showSkippedCharging(context, window)
            return
        }

        try {
            ContextCompat.startForegroundService(context, startIntent(context, window.schedule))
            if (notify) ScheduleNotifier.showStarted(context, window)
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (Android 12+) extends
            // IllegalStateException: happens when exact alarms aren't allowed.
            Log.w(TAG, "Background start blocked, asking user", e)
            ScheduleNotifier.showTapToStart(context, window)
        }
    }

    private fun stopProtection(context: Context) {
        val intent = Intent(context, SecurityEngineService::class.java).apply {
            action = SecurityEngineService.ACTION_STOP
        }
        // Service is already in the foreground, so a plain startService is allowed
        try {
            context.startService(intent)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not stop service", e)
        }
    }

    fun startIntent(context: Context, schedule: ProtectionSchedule): Intent =
        Intent(context, SecurityEngineService::class.java).apply {
            action = SecurityEngineService.ACTION_START
            putExtra(SecurityEngineService.EXTRA_MODE, SecurityEngineService.MODE_PICKPOCKET)
            putExtra(SecurityEngineService.EXTRA_SOURCE, SecurityEngineService.SOURCE_SCHEDULE)
            schedule.sensitivity.threshold?.let {
                putExtra(SecurityEngineService.EXTRA_THRESHOLD, it)
            }
            schedule.sensitivity.delayMs?.let {
                putExtra(SecurityEngineService.EXTRA_DELAY, it)
            }
        }

    private fun boundaryPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BOUNDARY,
            Intent(context, ScheduleReceiver::class.java).setAction(ACTION_BOUNDARY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun isCharging(context: Context): Boolean {
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
    }
}
