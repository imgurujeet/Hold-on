package com.silentchaos.holdon.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ProtectionScheduleTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    // 2026-12-21 is a Monday
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)

    private val weekdayMorning = ProtectionSchedule(
        id = "a", startMinutes = 8 * 60 + 30, endMinutes = 10 * 60, days = setOf(1, 2, 3, 4, 5)
    )

    @Test
    fun activeInsideWindowOnly() {
        assertNotNull(weekdayMorning.activeWindow(at(21, 9)))
        assertNull(weekdayMorning.activeWindow(at(21, 8, 29)))
        assertNull(weekdayMorning.activeWindow(at(21, 10)))   // end is exclusive
        assertNull(weekdayMorning.activeWindow(at(26, 9)))    // Saturday
    }

    @Test
    fun overnightWindowCoversNextMorning() {
        val friNight = ProtectionSchedule(id = "n", startMinutes = 22 * 60, endMinutes = 2 * 60, days = setOf(5))
        assertNotNull(friNight.activeWindow(at(25, 23)))      // Friday 23:00
        assertNotNull(friNight.activeWindow(at(26, 1)))       // Saturday 01:00
        assertNull(friNight.activeWindow(at(26, 2, 30)))
        assertNull(friNight.activeWindow(at(24, 23)))         // Thursday
    }

    @Test
    fun nextBoundaryPicksEarliestStartOrEnd() {
        val settings = ScheduleSettings(enabled = true, schedules = listOf(weekdayMorning))

        val beforeStart = settings.nextBoundary(at(21, 7))!!
        assertEquals(BoundaryType.START, beforeStart.type)
        assertEquals(at(21, 8, 30), beforeStart.time)

        val during = settings.nextBoundary(at(21, 9))!!
        assertEquals(BoundaryType.END, during.type)
        assertEquals(at(21, 10), during.time)

        // Friday after the window -> Monday morning
        val weekend = settings.nextBoundary(at(25, 11))!!
        assertEquals(at(28, 8, 30), weekend.time)
    }

    @Test
    fun disabledScheduleOrMasterSwitchIsIgnored() {
        assertNull(ScheduleSettings(enabled = false, schedules = listOf(weekdayMorning)).nextBoundary(at(21, 7)))
        assertNull(
            ScheduleSettings(enabled = true, schedules = listOf(weekdayMorning.copy(enabled = false)))
                .activeWindow(at(21, 9))
        )
    }
}
