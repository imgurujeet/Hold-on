package com.silentchaos.holdon.safety

/**
 * Everything Protection Health needs to judge the system, gathered by
 * [ProtectionHealthManager] from the real device. Kept as plain data so the
 * judgement itself stays pure and testable.
 */
data class HealthInput(
    val masterEnabled: Boolean = false,
    val setupComplete: Boolean = false,
    val coarseLocation: Boolean = false,
    val preciseLocation: Boolean = false,
    val backgroundLocation: Boolean = false,
    val locationServicesOn: Boolean = false,
    val notifications: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    /** Whether Android lets HoldOn schedule exact alarms. */
    val exactAlarmsAllowed: Boolean = false,
    /** Night Guardian's state, because it changes what the gaps above cost. */
    val guardianEnabled: Boolean = false,
    val safePlaceCount: Int = 0,
    val trustedContactCount: Int = 0,
    /** The phone can send an SMS at all (has telephony hardware). */
    val hasMessagingPath: Boolean = false,
    val monitoringRunning: Boolean = false,
    val lastActivityAt: Long = 0L,
    val now: Long = 0L
)

/**
 * Turns [HealthInput] into an honest report.
 *
 * Pure Kotlin, no Android types — the same discipline as
 * [com.silentchaos.holdon.auto.RiskScorer], for the same reason: this is the
 * logic that must never quietly go wrong, so it has to be cheap to unit test.
 *
 * The one rule that outranks everything else: **never report READY while a
 * critical area is blocking.**
 */
object ProtectionHealth {

    /** How stale the last monitoring activity may be before we flag it. */
    const val STALE_ACTIVITY_MS = 2 * 60 * 60 * 1000L

    fun evaluate(input: HealthInput): HealthReport {
        val items = buildList {
            add(master(input))
            add(location(input))
            add(backgroundLocation(input))
            add(locationServices(input))
            add(notifications(input))
            add(battery(input))
            add(alarms(input))
            add(guardian(input))
            add(trustedContacts(input))
            add(messaging(input))
            add(monitoring(input))
            add(lastActivity(input))
        }
        return HealthReport(overall(input, items), items)
    }

    private fun overall(input: HealthInput, items: List<HealthItem>): HealthStatus {
        // Off is a state the user chose, not a fault.
        if (!input.masterEnabled) return HealthStatus.NOT_CONFIGURED

        val critical = items.filter { it.area.critical && it.area != HealthArea.MASTER_SWITCH }
        critical.firstOrNull { it.status == HealthStatus.PERMISSION_REQUIRED }
            ?.let { return HealthStatus.PERMISSION_REQUIRED }
        critical.firstOrNull { it.status == HealthStatus.OFFLINE }
            ?.let { return HealthStatus.OFFLINE }
        critical.firstOrNull { it.status == HealthStatus.NOT_CONFIGURED }
            ?.let { return HealthStatus.NOT_CONFIGURED }

        return if (items.any { it.status == HealthStatus.LIMITED }) HealthStatus.LIMITED
        else HealthStatus.READY
    }

    // ------------------------------------------------------------------
    // Individual areas
    // ------------------------------------------------------------------

    private fun master(i: HealthInput) = when {
        !i.masterEnabled -> HealthItem(
            HealthArea.MASTER_SWITCH, HealthStatus.NOT_CONFIGURED,
            "Smart Safety is off", "Turn on the switch above"
        )
        !i.setupComplete -> HealthItem(
            HealthArea.MASTER_SWITCH, HealthStatus.LIMITED,
            "On, but setup isn't finished", "Finish setup"
        )
        else -> HealthItem(HealthArea.MASTER_SWITCH, HealthStatus.READY, "On")
    }

    private fun location(i: HealthInput) = when {
        !i.coarseLocation && !i.preciseLocation -> HealthItem(
            HealthArea.LOCATION, HealthStatus.PERMISSION_REQUIRED,
            "HoldOn can't read your location, so it can't tell when you leave a safe place " +
                    "or share where you are in an emergency",
            "Allow location access"
        )
        !i.preciseLocation -> HealthItem(
            HealthArea.LOCATION, HealthStatus.LIMITED,
            "Approximate location only. Safe-place and journey checks will be rough, " +
                    "and a shared location may be off by a block or more",
            "Allow precise location"
        )
        else -> HealthItem(HealthArea.LOCATION, HealthStatus.READY, "Precise location allowed")
    }

    private fun backgroundLocation(i: HealthInput) = when {
        !i.coarseLocation && !i.preciseLocation -> HealthItem(
            HealthArea.BACKGROUND_LOCATION, HealthStatus.PERMISSION_REQUIRED,
            "Needs location access first", "Allow location access"
        )
        // What this gap costs depends on whether anything relies on it. With
        // Night Guardian on, "only while the app is open" means it never fires
        // at all, which is worth more than a shrug.
        !i.backgroundLocation && i.guardianEnabled -> HealthItem(
            HealthArea.BACKGROUND_LOCATION, HealthStatus.PERMISSION_REQUIRED,
            "Night Guardian can't tell where you are while HoldOn is closed, which is every " +
                    "time it would matter. Allow location \"all the time\"",
            "Allow all the time"
        )
        !i.backgroundLocation -> HealthItem(
            HealthArea.BACKGROUND_LOCATION, HealthStatus.LIMITED,
            "Safe-place checks only work while HoldOn is open. Allow location \"all the time\" " +
                    "for them to work with the app closed",
            "Allow all the time"
        )
        else -> HealthItem(HealthArea.BACKGROUND_LOCATION, HealthStatus.READY, "Allowed all the time")
    }

    private fun locationServices(i: HealthInput) = when {
        i.locationServicesOn -> HealthItem(HealthArea.LOCATION_SERVICES, HealthStatus.READY, "On")
        else -> HealthItem(
            HealthArea.LOCATION_SERVICES, HealthStatus.OFFLINE,
            "Location is switched off on this phone, so nothing can read where you are",
            "Turn on location"
        )
    }

    private fun notifications(i: HealthInput) = when {
        i.notifications -> HealthItem(HealthArea.NOTIFICATIONS, HealthStatus.READY, "Allowed")
        else -> HealthItem(
            HealthArea.NOTIFICATIONS, HealthStatus.PERMISSION_REQUIRED,
            "Safety check-ins are shown as notifications. Without them you won't see a " +
                    "check-in, and a missed check-in is what starts an escalation",
            "Allow notifications"
        )
    }

    private fun battery(i: HealthInput) = when {
        i.batteryUnrestricted -> HealthItem(
            HealthArea.BATTERY, HealthStatus.READY, "HoldOn is allowed to run in the background"
        )
        else -> HealthItem(
            HealthArea.BATTERY, HealthStatus.LIMITED,
            "Battery optimisation is on. Android may delay checks, and some phones " +
                    "(Xiaomi, Oppo, Vivo, Samsung) stop background work entirely",
            "Allow unrestricted battery use"
        )
    }

    private fun alarms(i: HealthInput) = when {
        i.exactAlarmsAllowed -> HealthItem(
            HealthArea.ALARMS, HealthStatus.READY, "Check-in timers run on time"
        )
        else -> HealthItem(
            HealthArea.ALARMS, HealthStatus.LIMITED,
            "HoldOn can't set exact alarms, so a check-in deadline — and the alert that " +
                    "follows it — may be several minutes late",
            "Allow alarms & reminders"
        )
    }

    /**
     * Night Guardian, which is the one thing here that can speak up on its own.
     * Off is a choice, not a fault. On with nothing saved is the trap: it would
     * never fire, and without saying so the screen would imply it might.
     */
    private fun guardian(i: HealthInput) = when {
        !i.guardianEnabled -> HealthItem(
            HealthArea.NIGHT_GUARDIAN, HealthStatus.NOT_CONFIGURED,
            "Off — nothing raises a check-in by itself"
        )
        i.safePlaceCount == 0 -> HealthItem(
            HealthArea.NIGHT_GUARDIAN, HealthStatus.LIMITED,
            "On, but it can't tell home from anywhere else until you save a safe place, so it " +
                    "will never ask",
            "Save a safe place"
        )
        else -> HealthItem(
            HealthArea.NIGHT_GUARDIAN, HealthStatus.READY,
            "On — it checks on you after hours, away from your safe places"
        )
    }

    private fun trustedContacts(i: HealthInput) = when (i.trustedContactCount) {
        0 -> HealthItem(
            HealthArea.TRUSTED_CONTACTS, HealthStatus.NOT_CONFIGURED,
            "No one to alert. An escalation would have nowhere to go",
            "Add a trusted contact"
        )
        1 -> HealthItem(
            HealthArea.TRUSTED_CONTACTS, HealthStatus.LIMITED,
            "One contact. A second is worth adding in case the first can't answer",
            "Add another contact"
        )
        else -> HealthItem(
            HealthArea.TRUSTED_CONTACTS, HealthStatus.READY, "${i.trustedContactCount} contacts"
        )
    }

    private fun messaging(i: HealthInput) = when {
        i.hasMessagingPath -> HealthItem(
            HealthArea.MESSAGING, HealthStatus.READY, "Can hand an alert to your messaging app"
        )
        else -> HealthItem(
            HealthArea.MESSAGING, HealthStatus.OFFLINE,
            "This device can't send SMS, so an alert can only be shown on screen",
            null
        )
    }

    /**
     * Whether the monitor is running, which is deliberately not the same
     * question as whether Smart Safety is working.
     *
     * The monitor is a foreground service, and it runs only while a check-in is
     * open. Idle is the normal, healthy state — holding a service open all day
     * would cost battery and prove nothing — so an idle monitor is READY, not a
     * fault to fix.
     */
    private fun monitoring(i: HealthInput) = when {
        !i.masterEnabled -> HealthItem(
            HealthArea.MONITORING, HealthStatus.NOT_CONFIGURED, "Off — Smart Safety is off"
        )
        i.monitoringRunning -> HealthItem(
            HealthArea.MONITORING, HealthStatus.READY, "Watching now — a check-in is open"
        )
        else -> HealthItem(
            HealthArea.MONITORING, HealthStatus.READY,
            "Armed. It starts when a check-in opens, and nothing runs in between"
        )
    }

    private fun lastActivity(i: HealthInput): HealthItem {
        val age = i.now - i.lastActivityAt
        return when {
            i.lastActivityAt <= 0L -> HealthItem(
                HealthArea.LAST_ACTIVITY, HealthStatus.NOT_CONFIGURED, "Nothing checked yet"
            )
            age > STALE_ACTIVITY_MS -> HealthItem(
                HealthArea.LAST_ACTIVITY, HealthStatus.LIMITED,
                "Last check was over ${age / (60 * 60 * 1000L)} h ago, which is longer than " +
                        "expected. Battery optimisation is the usual cause",
                "Allow unrestricted battery use"
            )
            else -> HealthItem(
                HealthArea.LAST_ACTIVITY, HealthStatus.READY, "${age / 60_000L} min ago"
            )
        }
    }
}
