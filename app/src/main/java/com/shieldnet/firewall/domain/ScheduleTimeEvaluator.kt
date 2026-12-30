package com.shieldnet.firewall.domain

import android.content.Context
import androidx.annotation.StringRes
import com.shieldnet.firewall.R
import com.shieldnet.firewall.data.local.entity.ScheduleEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class DayOption(
    val dayOfWeek: DayOfWeek,
    val bitMask: Int,
    val singleLetter: String,
    val shortName: String,
    @param:StringRes val letterResId: Int,
    @param:StringRes val shortNameResId: Int
)

object ScheduleTimeEvaluator {

    const val BIT_SUNDAY = 1 shl 0      // 1
    const val BIT_MONDAY = 1 shl 1      // 2
    const val BIT_TUESDAY = 1 shl 2     // 4
    const val BIT_WEDNESDAY = 1 shl 3   // 8
    const val BIT_THURSDAY = 1 shl 4    // 16
    const val BIT_FRIDAY = 1 shl 5      // 32
    const val BIT_SATURDAY = 1 shl 6    // 64

    const val MASK_EVERYDAY = 0x7F      // 127
    const val MASK_WEEKDAYS = BIT_MONDAY or BIT_TUESDAY or BIT_WEDNESDAY or BIT_THURSDAY or BIT_FRIDAY
    const val MASK_WEEKENDS = BIT_SUNDAY or BIT_SATURDAY
    const val MASK_SUN_TO_THU = BIT_SUNDAY or BIT_MONDAY or BIT_TUESDAY or BIT_WEDNESDAY or BIT_THURSDAY

    val ORDERED_DAYS: List<DayOption> = listOf(
        DayOption(DayOfWeek.SUNDAY, BIT_SUNDAY, "S", "Sun", R.string.day_letter_sun, R.string.day_short_sun),
        DayOption(DayOfWeek.MONDAY, BIT_MONDAY, "M", "Mon", R.string.day_letter_mon, R.string.day_short_mon),
        DayOption(DayOfWeek.TUESDAY, BIT_TUESDAY, "T", "Tue", R.string.day_letter_tue, R.string.day_short_tue),
        DayOption(DayOfWeek.WEDNESDAY, BIT_WEDNESDAY, "W", "Wed", R.string.day_letter_wed, R.string.day_short_wed),
        DayOption(DayOfWeek.THURSDAY, BIT_THURSDAY, "T", "Thu", R.string.day_letter_thu, R.string.day_short_thu),
        DayOption(DayOfWeek.FRIDAY, BIT_FRIDAY, "F", "Fri", R.string.day_letter_fri, R.string.day_short_fri),
        DayOption(DayOfWeek.SATURDAY, BIT_SATURDAY, "S", "Sat", R.string.day_letter_sat, R.string.day_short_sat)
    )

    private val TIME_FORMATTER_12H: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun bitForDay(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.SUNDAY -> BIT_SUNDAY
        DayOfWeek.MONDAY -> BIT_MONDAY
        DayOfWeek.TUESDAY -> BIT_TUESDAY
        DayOfWeek.WEDNESDAY -> BIT_WEDNESDAY
        DayOfWeek.THURSDAY -> BIT_THURSDAY
        DayOfWeek.FRIDAY -> BIT_FRIDAY
        DayOfWeek.SATURDAY -> BIT_SATURDAY
    }

    fun isDaySelected(daysMask: Int, dayOfWeek: DayOfWeek): Boolean {
        return (daysMask and bitForDay(dayOfWeek)) != 0
    }

    fun toggleDay(daysMask: Int, dayOfWeek: DayOfWeek): Int {
        return daysMask xor bitForDay(dayOfWeek)
    }

    fun isOvernight(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): Boolean {
        val startTotal = startHour * 60 + startMinute
        val endTotal = endHour * 60 + endMinute
        return endTotal < startTotal
    }

    fun isScheduleActiveAt(
        schedule: ScheduleEntity,
        dateTime: LocalDateTime = LocalDateTime.now()
    ): Boolean {
        if (!schedule.isEnabled || schedule.daysOfWeek == 0) return false

        val startMinutes = schedule.startHour * 60 + schedule.startMinute
        val endMinutes = schedule.endHour * 60 + schedule.endMinute
        val nowMinutes = dateTime.hour * 60 + dateTime.minute
        val today = dateTime.dayOfWeek

        return when {
            startMinutes < endMinutes -> {
                isDaySelected(schedule.daysOfWeek, today) &&
                    nowMinutes in startMinutes until endMinutes
            }
            endMinutes < startMinutes -> {
                val activeFromTodayEvening =
                    nowMinutes >= startMinutes && isDaySelected(schedule.daysOfWeek, today)
                val activeFromYesterdayNight =
                    nowMinutes < endMinutes && isDaySelected(schedule.daysOfWeek, today.minus(1))
                activeFromTodayEvening || activeFromYesterdayNight
            }
            else -> {
                isDaySelected(schedule.daysOfWeek, today)
            }
        }
    }

    fun computeNextTransitionInstant(
        schedules: List<ScheduleEntity>,
        now: ZonedDateTime = ZonedDateTime.now()
    ): ZonedDateTime? {
        val enabledSchedules = schedules.filter { it.isEnabled && it.daysOfWeek != 0 }
        if (enabledSchedules.isEmpty()) return null

        val minimumTrigger = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
        val baseToday: LocalDate = now.toLocalDate()
        val zone = now.zone

        var earliest: ZonedDateTime? = null

        for (schedule in enabledSchedules) {
            val startMinutes = schedule.startHour * 60 + schedule.startMinute
            val endMinutes = schedule.endHour * 60 + schedule.endMinute

            for (dayOffset in -1L..8L) {
                val sessionStartDate = baseToday.plusDays(dayOffset)
                if (!isDaySelected(schedule.daysOfWeek, sessionStartDate.dayOfWeek)) {
                    continue
                }

                val (startLocal, endLocal) = when {
                    startMinutes < endMinutes -> {
                        val s = LocalDateTime.of(
                            sessionStartDate,
                            LocalTime.of(schedule.startHour, schedule.startMinute)
                        )
                        val e = LocalDateTime.of(
                            sessionStartDate,
                            LocalTime.of(schedule.endHour, schedule.endMinute)
                        )
                        s to e
                    }
                    endMinutes < startMinutes -> {
                        val s = LocalDateTime.of(
                            sessionStartDate,
                            LocalTime.of(schedule.startHour, schedule.startMinute)
                        )
                        val e = LocalDateTime.of(
                            sessionStartDate.plusDays(1),
                            LocalTime.of(schedule.endHour, schedule.endMinute)
                        )
                        s to e
                    }
                    else -> {
                        val s = LocalDateTime.of(sessionStartDate, LocalTime.MIDNIGHT)
                        val e = LocalDateTime.of(sessionStartDate.plusDays(1), LocalTime.MIDNIGHT)
                        s to e
                    }
                }

                val startZoned = startLocal.atZone(zone)
                if (!startZoned.isBefore(minimumTrigger)) {
                    if (earliest == null || startZoned.isBefore(earliest)) {
                        earliest = startZoned
                    }
                }

                val endZoned = endLocal.atZone(zone)
                if (!endZoned.isBefore(minimumTrigger)) {
                    if (earliest == null || endZoned.isBefore(earliest)) {
                        earliest = endZoned
                    }
                }
            }
        }

        return earliest
    }

    fun formatTime(hour: Int, minute: Int): String {
        return LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).format(TIME_FORMATTER_12H)
    }

    fun formatTimeRange(schedule: ScheduleEntity): String {
        return "${formatTime(schedule.startHour, schedule.startMinute)} - ${formatTime(schedule.endHour, schedule.endMinute)}"
    }

    fun formatDaysSummary(daysMask: Int): String {
        val cleanMask = daysMask and MASK_EVERYDAY
        return when (cleanMask) {
            0 -> "No days selected"
            MASK_EVERYDAY -> "Everyday"
            MASK_WEEKDAYS -> "Mon – Fri"
            MASK_WEEKENDS -> "Weekends"
            MASK_SUN_TO_THU -> "Sun – Thu"
            else -> ORDERED_DAYS
                .filter { (cleanMask and it.bitMask) != 0 }
                .joinToString(", ") { it.shortName }
        }
    }

    fun formatDaysSummaryLocalized(context: Context, daysMask: Int): String {
        val cleanMask = daysMask and MASK_EVERYDAY
        return when (cleanMask) {
            0 -> context.getString(R.string.days_none)
            MASK_EVERYDAY -> context.getString(R.string.days_everyday)
            MASK_WEEKDAYS -> context.getString(R.string.days_weekdays)
            MASK_WEEKENDS -> context.getString(R.string.days_weekends)
            MASK_SUN_TO_THU -> context.getString(R.string.days_sun_thu)
            else -> ORDERED_DAYS
                .filter { (cleanMask and it.bitMask) != 0 }
                .joinToString(", ") { context.getString(it.shortNameResId) }
        }
    }
}
