package com.shieldnet.firewall.domain

import com.shieldnet.firewall.data.local.entity.ScheduleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTimeEvaluatorTest {

    @Test
    fun sameDaySchedule_activeWithinWindowAndSelectedDaysOnly() {
        val studySchedule = ScheduleEntity(
            id = 1L,
            name = "Study Hours",
            startHour = 18,
            startMinute = 0,
            endHour = 21,
            endMinute = 0,
            daysOfWeek = ScheduleTimeEvaluator.MASK_SUN_TO_THU,
            isEnabled = true
        )

        // Monday 18:00 -> active
        assertTrue(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                studySchedule,
                LocalDateTime.of(2026, 12, 28, 18, 0)
            )
        )
        // Monday 20:59 -> active
        assertTrue(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                studySchedule,
                LocalDateTime.of(2026, 12, 28, 20, 59)
            )
        )
        // Monday 21:00 -> end boundary exclusive -> inactive
        assertFalse(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                studySchedule,
                LocalDateTime.of(2026, 12, 28, 21, 0)
            )
        )
        // Friday 19:00 -> Friday not in Sun-Thu -> inactive
        assertFalse(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                studySchedule,
                LocalDateTime.of(2027, 1, 1, 19, 0)
            )
        )
    }

    @Test
    fun overnightSchedule_handlesMidnightCrossingAndDayBoundariesCorrectly() {
        // School-night bedtime: Sun-Thu 22:30 -> 06:30 next morning
        val bedtimeSchedule = ScheduleEntity(
            id = 2L,
            name = "School Night Bedtime",
            startHour = 22,
            startMinute = 30,
            endHour = 6,
            endMinute = 30,
            daysOfWeek = ScheduleTimeEvaluator.MASK_SUN_TO_THU,
            isEnabled = true
        )

        // Sunday 02:00 AM (early morning from Saturday night, Saturday disabled) -> inactive
        assertFalse(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                bedtimeSchedule,
                LocalDateTime.of(2026, 12, 27, 2, 0)
            )
        )
        // Sunday 22:30 PM -> active
        assertTrue(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                bedtimeSchedule,
                LocalDateTime.of(2026, 12, 27, 22, 30)
            )
        )
        // Friday 02:15 AM (early morning from Thursday night, Thursday enabled!) -> active
        assertTrue(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                bedtimeSchedule,
                LocalDateTime.of(2027, 1, 1, 2, 15)
            )
        )
        // Friday 06:30 AM -> session ended -> inactive
        assertFalse(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                bedtimeSchedule,
                LocalDateTime.of(2027, 1, 1, 6, 30)
            )
        )
        // Friday 23:00 PM (Friday night disabled) -> inactive
        assertFalse(
            ScheduleTimeEvaluator.isScheduleActiveAt(
                bedtimeSchedule,
                LocalDateTime.of(2027, 1, 1, 23, 0)
            )
        )
    }

    @Test
    fun computeNextTransitionInstant_returnsEarliestBoundary() {
        val bedtime = ScheduleEntity(
            id = 3L,
            name = "Bedtime",
            startHour = 22,
            startMinute = 30,
            endHour = 6,
            endMinute = 30,
            daysOfWeek = ScheduleTimeEvaluator.MASK_EVERYDAY,
            isEnabled = true
        )

        val zone = ZoneId.of("UTC")
        // At 23:00, currently inside overnight window -> next transition is 06:30 tomorrow
        val now = ZonedDateTime.of(2026, 12, 30, 23, 0, 15, 0, zone)
        val next = ScheduleTimeEvaluator.computeNextTransitionInstant(listOf(bedtime), now)
        assertNotNull(next)
        assertEquals(ZonedDateTime.of(2026, 12, 31, 6, 30, 0, 0, zone), next)
    }
}
