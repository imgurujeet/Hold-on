package com.silentchaos.holdon.safety

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.silentchaos.holdon.schedule.ScheduleManager
import java.util.UUID

/**
 * The escalation engine: the three levels from the spec, and the rules that keep
 * them from misfiring.
 *
 * Level 1 (awareness) is a line in the history and nothing else.
 * Level 2 (verification) is a discreet check-in the user can answer.
 * Level 3 (escalation) prepares an alert for the trusted contacts.
 *
 * Two invariants hold everywhere in here:
 *
 *  - **One open check-in at a time.** A second feature raising the same concern
 *    must not reset the deadline, or a user could be kept waiting forever.
 *  - **Escalate at most once per check-in.** `escalatedAt` is stamped inside the
 *    same DataStore edit that reads it, so the timeout alarm and a notification
 *    tap can't both escalate the same session.
 */
object CheckInManager {

    private const val TAG = "SafetyCheckIn"
    private const val REQUEST_TIMEOUT = 4701
    const val ACTION_TIMEOUT = "com.silentchaos.holdon.action.CHECK_IN_TIMEOUT"

    // ------------------------------------------------------------------
    // Level 1 — awareness
    // ------------------------------------------------------------------

    /** Records something worth remembering without bothering anyone. */
    suspend fun note(context: Context, reason: CheckInReason, detail: String) {
        log(context, EscalationLevel.AWARENESS, reason, detail)
    }

    // ------------------------------------------------------------------
    // Level 2 — verification
    // ------------------------------------------------------------------

    /**
     * Raises a discreet check-in. Returns the session, or null when one is
     * already open (see the invariants above) or Smart Safety is off.
     */
    suspend fun requestCheckIn(
        context: Context,
        reason: CheckInReason,
        isTest: Boolean = false
    ): CheckInSession? {
        val app = context.applicationContext
        val repo = SafetyRepository(app)
        val settings = repo.current()

        if (!settings.masterEnabled) {
            Log.d(TAG, "Check-in ignored: Smart Safety is off")
            return null
        }

        val now = System.currentTimeMillis()
        val started = repo.updateSession { current ->
            if (!CheckInPolicy.canStart(current, now)) return@updateSession current
            CheckInSession(
                id = UUID.randomUUID().toString(),
                reason = reason.name,
                startedAt = now,
                deadlineAt = CheckInPolicy.deadlineFor(now, settings.checkInTimeoutMinutes)
            )
        }

        if (started == null || started.startedAt != now) {
            Log.d(TAG, "Check-in ignored: one is already open")
            return null
        }

        scheduleTimeout(app, started.deadlineAt)
        CheckInNotifier.showCheckIn(app, started, settings, isTest)
        // Now there is someone to watch over, so the monitor starts. It was not
        // running a moment ago and will stop again as soon as this is answered.
        SmartSafetyController.sync(app)
        repo.markActivity(now)
        log(
            app, EscalationLevel.VERIFICATION, reason,
            if (isTest) "Test check-in started" else "Check-in started, waiting for an answer"
        )
        return started
    }

    /** "I am safe" — closes the check-in and cancels the escalation. */
    suspend fun markSafe(context: Context) {
        val app = context.applicationContext
        val repo = SafetyRepository(app)
        val now = System.currentTimeMillis()

        val closed = repo.updateSession { current ->
            if (current == null || !current.isOpen) return@updateSession current
            current.copy(answeredAt = now)
        }
        cancelTimeout(app)
        CheckInNotifier.cancelCheckIn(app)
        // Safe: nothing is pending any more, and the lock-screen card comes
        // down with it rather than sitting there showing strangers a location.
        DeliveryManager.clear(app)
        CheckInNotifier.cancelEscalation(app)
        // Answered, so nothing needs watching: the monitor stops here.
        SmartSafetyController.sync(app)

        if (closed?.answeredAt == now) {
            // Each answered night question buys more quiet before the next one,
            // so a long evening out does not turn into an interrogation.
            if (closed.checkInReason == CheckInReason.LEFT_SAFE_AREA) {
                repo.bumpGuardianStreak()
            }
            log(
                app, EscalationLevel.AWARENESS, closed.checkInReason,
                "You answered: you're safe"
            )
        }
    }

    /**
     * "Not tonight" — safe, and stop asking until the window closes.
     *
     * The honest alternative to being ignored. Someone out late who is fine
     * will otherwise swipe the third question away without reading it, which
     * looks exactly like someone in trouble; this lets them say so instead.
     */
    suspend fun notTonight(context: Context) {
        val app = context.applicationContext
        markSafe(app)
        NightGuardianManager.muteForTonight(app)
        log(
            app, EscalationLevel.AWARENESS, CheckInReason.LEFT_SAFE_AREA,
            "You answered: you're safe, and asked for quiet until morning"
        )
    }

    /** "Cancel alert" — the same as [markSafe] but says so in the history. */
    suspend fun cancel(context: Context) {
        val app = context.applicationContext
        val repo = SafetyRepository(app)
        val now = System.currentTimeMillis()
        val closed = repo.updateSession { current ->
            if (current == null || !current.isOpen) return@updateSession current
            current.copy(answeredAt = now)
        }
        cancelTimeout(app)
        CheckInNotifier.cancelCheckIn(app)
        SmartSafetyController.sync(app)
        if (closed?.answeredAt == now) {
            log(app, EscalationLevel.AWARENESS, closed.checkInReason, "You cancelled the check-in")
        }
    }

    // ------------------------------------------------------------------
    // Level 3 — escalation
    // ------------------------------------------------------------------

    /**
     * "I need help" — skips the wait entirely. The user has said what the
     * timeout was only guessing at, so there is nothing left to verify.
     */
    suspend fun requestHelp(context: Context) {
        val app = context.applicationContext
        val repo = SafetyRepository(app)
        val contacts = repo.currentContacts()
        val now = System.currentTimeMillis()

        val session = repo.updateSession { current ->
            current?.copy(escalatedAt = if (current.escalatedAt == 0L) now else current.escalatedAt)
        }
        cancelTimeout(app)
        CheckInNotifier.cancelCheckIn(app)

        val reason = session?.checkInReason ?: CheckInReason.MANUAL_TEST
        if (contacts.isEmpty()) {
            CheckInNotifier.showNoContacts(app)
            log(
                app, EscalationLevel.ESCALATION, reason,
                "You asked for help, but there's no trusted contact to alert",
                DeliveryState.IMPOSSIBLE
            )
            return
        }

        raiseAlert(app, contacts, reason, userTriggered = true)
        log(
            app, EscalationLevel.ESCALATION, reason,
            "You asked for help. " + AlertComposer.summary(contacts, DeliveryState.PREPARED),
            DeliveryState.PREPARED
        )
    }


    /**
     * Everything that happens the moment an alert exists: compose it once,
     * keep it so a dead zone can't swallow it, tell the user what this phone
     * can actually do about it, and put the card on the lock screen for
     * whoever might pick the phone up.
     */
    private suspend fun raiseAlert(
        app: Context,
        contacts: List<TrustedContact>,
        reason: CheckInReason,
        userTriggered: Boolean
    ) {
        val repo = SafetyRepository(app)
        val settings = repo.current()
        val now = System.currentTimeMillis()

        val location =
            if (settings.shareLocationInAlerts) SafetyLocation.currentFix(app) else null
        val locationText = SafetyLocation.describe(location, now)

        val message = AlertComposer.compose(
            AlertComposer.AlertInput(
                displayName = settings.displayName,
                reason = reason,
                locationText = locationText,
                locationLink = if (settings.shareLocationInAlerts) {
                    SafetyLocation.mapsLink(location)
                } else "",
                timeText = SafetyLocation.formatTime(now),
                userTriggered = userTriggered
            )
        )

        DeliveryManager.hold(
            app,
            PendingAlert(
                id = UUID.randomUUID().toString(),
                message = message,
                composedAt = now,
                contactCount = contacts.size
            )
        )

        CheckInNotifier.showEscalation(
            app, contacts, reason, DeliveryManager.currentPath(app), message
        )
        EmergencyCard.show(app, contacts, locationText, now)
    }

    /** Called by the timeout alarm. Escalates only if the policy still says so. */
    suspend fun onTimeout(context: Context) {
        val app = context.applicationContext
        val repo = SafetyRepository(app)
        val settings = repo.current()
        val contacts = repo.currentContacts()
        val now = System.currentTimeMillis()

        if (!settings.escalationEnabled) {
            repo.updateSession { it?.copy(answeredAt = now) }
            CheckInNotifier.cancelCheckIn(app)
            log(
                app, EscalationLevel.AWARENESS, reasonOf(repo.currentSession()),
                "Check-in went unanswered. Escalation is switched off, so nobody was contacted"
            )
            return
        }

        // Read and stamp in one edit: whoever gets here first escalates, and
        // only once.
        var outcome = CheckInPolicy.Outcome.NOTHING
        val session = repo.updateSession { current ->
            outcome = CheckInPolicy.evaluate(current, now, contacts.isNotEmpty())
            when (outcome) {
                CheckInPolicy.Outcome.ESCALATE -> current?.copy(escalatedAt = now)
                else -> current
            }
        }

        when (outcome) {
            CheckInPolicy.Outcome.WAIT -> {
                // The deadline moved (the user changed the timeout mid-session).
                session?.let { scheduleTimeout(app, it.deadlineAt) }
            }

            CheckInPolicy.Outcome.NOTHING -> {
                CheckInNotifier.cancelCheckIn(app)
                if (contacts.isEmpty() && session?.isOpen == true) {
                    repo.updateSession { it?.copy(answeredAt = now) }
                    log(
                        app, EscalationLevel.AWARENESS, session.checkInReason,
                        "Check-in went unanswered, but there's no trusted contact to alert"
                    )
                    CheckInNotifier.showNoContacts(app)
                }
            }

            CheckInPolicy.Outcome.ESCALATE -> {
                val reason = session?.checkInReason ?: CheckInReason.MANUAL_TEST
                CheckInNotifier.cancelCheckIn(app)
                raiseAlert(app, contacts, reason, userTriggered = false)
                log(
                    app, EscalationLevel.ESCALATION, reason,
                    AlertComposer.summary(contacts, DeliveryState.PREPARED),
                    DeliveryState.PREPARED
                )
            }
        }
    }

    /** Called once the user has actually handed the message to their SMS app. */
    suspend fun recordHandoff(context: Context, contacts: List<TrustedContact>, sent: Boolean) {
        val state = if (sent) DeliveryState.HANDED_OFF else DeliveryState.CANCELLED
        val app = context.applicationContext
        log(
            app, EscalationLevel.ESCALATION,
            reasonOf(SafetyRepository(app).currentSession()),
            AlertComposer.summary(contacts, state),
            state
        )
    }

    // ------------------------------------------------------------------
    // Plumbing
    // ------------------------------------------------------------------

    private fun reasonOf(session: CheckInSession?) =
        session?.checkInReason ?: CheckInReason.MANUAL_TEST

    private suspend fun log(
        context: Context,
        level: EscalationLevel,
        reason: CheckInReason,
        detail: String,
        delivery: DeliveryState? = null
    ) {
        SafetyRepository(context.applicationContext).addEvent(
            SafetyEvent(
                id = UUID.randomUUID().toString(),
                at = System.currentTimeMillis(),
                level = level.name,
                reason = reason.name,
                detail = detail,
                delivery = delivery?.name
            )
        )
    }

    private fun scheduleTimeout(context: Context, atMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = timeoutIntent(context)
        if (ScheduleManager.canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        } else {
            // Without exact alarms the escalation may be a few minutes late.
            // Protection Health warns about this; it is never silently ignored.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        }
    }

    private fun cancelTimeout(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(timeoutIntent(context))
    }

    private fun timeoutIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_TIMEOUT,
        Intent(context, CheckInReceiver::class.java).setAction(ACTION_TIMEOUT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
