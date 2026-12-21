package com.silentchaos.holdon.safety

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.Calendar

/**
 * The Android half of [NightGuardian]: wakes up, asks the one question, acts,
 * and schedules the next wake-up.
 *
 * Deliberately the same shape as auto protection. There is no service, no
 * tracking and no loop — one AlarmManager alarm at a time, each one booking the
 * next. Between two decisions HoldOn is not running at all, which is the only
 * honest way to offer this without eating a night's battery. Outside the hours
 * the user chose, the next alarm is set for when the window opens rather than
 * ticking through the afternoon for nothing.
 */
object NightGuardianManager {

    private const val TAG = "NightGuardian"
    const val ACTION_TICK = "com.silentchaos.holdon.action.GUARDIAN_TICK"
    private const val REQUEST_CODE = 3301

    /** Make the alarm chain match the stored settings. Safe to call often. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        val settings = SafetyRepository(app).current()

        if (!settings.masterEnabled || !settings.guardianEnabled) {
            cancel(app)
            return
        }

        scheduleNext(app, NightGuardian.nextCheckAt(inputFor(app, settings, insideSafePlace = null)))
    }

    /** Called by the alarm. One decision, then book the next one. */
    suspend fun onTick(context: Context) {
        val app = context.applicationContext
        val repository = SafetyRepository(app)
        val settings = repository.current()

        if (!settings.masterEnabled || !settings.guardianEnabled) {
            cancel(app)
            return
        }

        val places = repository.currentSafePlaces()

        // Cheapest certain signal first: being on the home Wi-Fi settles it
        // without waking the GPS, and settles it correctly indoors, where a
        // location fix is least trustworthy.
        val onSafeNetwork = SafetyWifi.onSafeNetwork(app, places)
        val inside = if (onSafeNetwork) true else whereAmI(app, places)

        val input = inputFor(app, settings, inside).copy(
            safePlaceCount = places.size,
            checkInOpen = repository.currentSession()?.isOpen == true,
            lastCheckInAt = repository.currentGuardianLastAsk(),
            onSafeNetwork = onSafeNetwork,
            mutedUntil = repository.currentGuardianMutedUntil(),
            answeredStreak = repository.currentGuardianStreak()
        )

        // Home again: the quiet bought by earlier answers is spent, so tomorrow
        // night starts from the plain interval.
        if (onSafeNetwork || inside == true) repository.resetGuardianStreak()

        when (val decision = NightGuardian.decide(input)) {

            is NightGuardian.Decision.Off -> {
                cancel(app)
                return
            }

            is NightGuardian.Decision.Wait ->
                Log.d(TAG, "No check-in: ${decision.because}")

            is NightGuardian.Decision.RaiseCheckIn -> {
                Log.d(TAG, "Raising a check-in: out, after hours, away from safe places")
                repository.markGuardianAsked(input.now)
                CheckInManager.requestCheckIn(app, decision.reason)
            }
        }

        scheduleNext(app, NightGuardian.nextCheckAt(input))
    }

    /**
     * Null when there is no fix to judge by, which the rules treat as a reason
     * to stay quiet rather than a reason to ask.
     *
     * Reading location from an alarm, with the app closed, needs "Allow all the
     * time". Without it this returns null all night and Night Guardian never
     * fires — so Protection Health reports the gap rather than letting someone
     * believe they are covered.
     */
    private suspend fun whereAmI(context: Context, places: List<SafePlace>): Boolean? {
        if (places.isEmpty()) return null
        // A current fix, not the last known one: a four-hour-old reading taken
        // at home would say you are still at home from across the city.
        val fix = SafetyLocation.currentFix(context) ?: return null
        return NightGuardian.insideAny(places, fix.latitude, fix.longitude)
    }

    /**
     * "Not tonight": quiet until the window closes, and no longer. Silence that
     * outlives the night it was asked for is a safety feature that quietly
     * stopped being one.
     */
    suspend fun muteForTonight(context: Context) {
        val app = context.applicationContext
        val repository = SafetyRepository(app)
        val settings = repository.current()
        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance()
        val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)

        repository.muteGuardianUntil(
            NightGuardian.mutedUntilWindowEnd(now, minuteOfDay, settings.guardianEndMinutes)
        )
    }

    private fun inputFor(
        context: Context,
        settings: SafetySettings,
        insideSafePlace: Boolean?
    ): NightGuardian.Input {
        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance()
        val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)

        return NightGuardian.Input(
            enabled = settings.guardianEnabled,
            minuteOfDay = minuteOfDay,
            startMinutes = settings.guardianStartMinutes,
            endMinutes = settings.guardianEndMinutes,
            insideSafePlace = insideSafePlace,
            now = now,
            checkEveryMinutes = settings.guardianIntervalMinutes
        )
    }

    @SuppressLint("MissingPermission")
    private fun scheduleNext(context: Context, atMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = tickIntent(context)
        try {
            if (canScheduleExact(alarmManager)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
            } else {
                // Without exact alarms a check may land a few minutes late.
                // Late is survivable here; silent would not be.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not schedule the next check", e)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(context))
    }

    private fun canScheduleExact(alarmManager: AlarmManager): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, NightGuardianReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
