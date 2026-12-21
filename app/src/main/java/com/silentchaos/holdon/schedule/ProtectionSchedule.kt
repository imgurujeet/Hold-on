package com.silentchaos.holdon.schedule

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/**
 * Sensitivity applied while a scheduled session is running.
 * Values match the presets used on the Home screen.
 */
@Serializable
enum class ScheduleSensitivity(
    val label: String,
    val threshold: Float?,
    val delayMs: Long?
) {
    APP_DEFAULT("Use app setting", null, null),
    NORMAL("Normal", 8f, 8000L),
    CROWDED("Crowded", 5f, 3000L),
    HIGH("High alert", 3f, 1000L)
}

/**
 * One repeating protection window, e.g. "Mon–Fri 08:30–10:00".
 *
 * [days] are [DayOfWeek.getValue] numbers (1 = Monday … 7 = Sunday) and refer to
 * the day the window *starts*. If [endMinutes] <= [startMinutes] the window
 * runs past midnight into the next day.
 */
@Serializable
data class ProtectionSchedule(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "",
    val startMinutes: Int = 8 * 60,
    val endMinutes: Int = 10 * 60,
    val days: Set<Int> = setOf(1, 2, 3, 4, 5),
    val enabled: Boolean = true,
    val sensitivity: ScheduleSensitivity = ScheduleSensitivity.APP_DEFAULT
) {
    val isOvernight: Boolean get() = endMinutes <= startMinutes

    /** Windows starting from yesterday up to [daysAhead] days ahead. */
    fun windows(
        now: ZonedDateTime,
        daysAhead: Int = 8
    ): List<ScheduleWindow> {
        if (days.isEmpty() || startMinutes == endMinutes) return emptyList()

        val zone: ZoneId = now.zone
        val today = now.toLocalDate()
        val startTime = LocalTime.of(startMinutes / 60, startMinutes % 60)
        val endTime = LocalTime.of(endMinutes / 60, endMinutes % 60)

        return (-1L..daysAhead.toLong()).mapNotNull { offset ->
            val date = today.plusDays(offset)
            if (date.dayOfWeek.value !in days) return@mapNotNull null
            val start = date.atTime(startTime).atZone(zone)
            val endDate = if (isOvernight) date.plusDays(1) else date
            val end = endDate.atTime(endTime).atZone(zone)
            ScheduleWindow(this, start, end)
        }
    }

    fun activeWindow(now: ZonedDateTime): ScheduleWindow? =
        windows(now).firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }

    fun timeRangeText(): String = "${formatMinutes(startMinutes)} – ${formatMinutes(endMinutes)}" +
            if (isOvernight) " (next day)" else ""

    fun daysText(): String = when {
        days.size == 7 -> "Every day"
        days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
        days == setOf(6, 7) -> "Weekends"
        days.isEmpty() -> "No days selected"
        else -> days.sorted().joinToString(", ") {
            DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault())
        }
    }

    fun displayName(): String = label.ifBlank { "Protection window" }
}

data class ScheduleWindow(
    val schedule: ProtectionSchedule,
    val start: ZonedDateTime,
    val end: ZonedDateTime
)

enum class BoundaryType { START, END }

data class ScheduleBoundary(
    val time: ZonedDateTime,
    val type: BoundaryType,
    val schedule: ProtectionSchedule
)

/** All schedule state persisted by [ScheduleRepository]. */
data class ScheduleSettings(
    val enabled: Boolean = false,
    val notifyOnChange: Boolean = true,
    val autoStopAtEnd: Boolean = true,
    val schedules: List<ProtectionSchedule> = emptyList()
) {
    private val activeSchedules: List<ProtectionSchedule>
        get() = if (enabled) schedules.filter { it.enabled } else emptyList()

    fun activeWindow(now: ZonedDateTime): ScheduleWindow? =
        activeSchedules.mapNotNull { it.activeWindow(now) }.maxByOrNull { it.end }

    fun nextBoundary(now: ZonedDateTime): ScheduleBoundary? =
        activeSchedules.flatMap { s ->
            s.windows(now).flatMap { w ->
                listOf(
                    ScheduleBoundary(w.start, BoundaryType.START, s),
                    ScheduleBoundary(w.end, BoundaryType.END, s)
                )
            }
        }
            .filter { it.time.isAfter(now) }
            .minByOrNull { it.time }
}

fun formatMinutes(minutes: Int): String =
    LocalTime.of(minutes / 60, minutes % 60)
        .format(DateTimeFormatter.ofPattern("HH:mm"))

fun formatBoundary(time: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now()): String {
    val clock = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    val days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), time.toLocalDate())
    return when (days) {
        0L -> "Today $clock"
        1L -> "Tomorrow $clock"
        else -> "${time.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} $clock"
    }
}
