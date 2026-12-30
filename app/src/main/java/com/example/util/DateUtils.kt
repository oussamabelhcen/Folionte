package com.example.util

import java.util.Calendar
import java.util.Locale

/**
 * Pure, API-24-compatible civil calendar date with exact epoch-day arithmetic
 * (Howard Hinnant's civil/days algorithm) and zero timezone drift.
 */
data class CalendarDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<CalendarDate> {

    fun toEpochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    /** 0 = Sunday, 1 = Monday, ..., 6 = Saturday */
    fun dayOfWeekSundayZero(): Int {
        val d = toEpochDay()
        return (((d + 4) % 7 + 7) % 7).toInt()
    }

    fun plusDays(days: Long): CalendarDate = fromEpochDay(toEpochDay() + days)

    fun plusMonths(delta: Int): CalendarDate {
        val totalMonths = (year * 12 + (month - 1)) + delta
        val newYear = Math.floorDiv(totalMonths, 12)
        val newMonth = Math.floorMod(totalMonths, 12) + 1
        val clampedDay = day.coerceAtMost(daysInMonth(newYear, newMonth))
        return CalendarDate(newYear, newMonth, clampedDay)
    }

    fun startOfWeekSunday(): CalendarDate = plusDays(-dayOfWeekSundayZero().toLong())

    fun firstDayOfMonth(): CalendarDate = CalendarDate(year, month, 1)

    fun daysInThisMonth(): Int = daysInMonth(year, month)

    fun formatShort(): String {
        val monthShort = MONTH_NAMES_SHORT[month - 1]
        return "$monthShort $day"
    }

    fun formatMedium(): String {
        val monthShort = MONTH_NAMES_SHORT[month - 1]
        return "$monthShort $day, $year"
    }

    fun formatMonthYear(): String {
        val monthFull = MONTH_NAMES_FULL[month - 1]
        return "$monthFull $year"
    }

    fun formatFullDayHeader(): String {
        val dow = DAY_NAMES_FULL[dayOfWeekSundayZero()]
        val monthFull = MONTH_NAMES_FULL[month - 1]
        return "$dow, $monthFull $day"
    }

    fun shortWeekdayLabel(): String = DAY_NAMES_SHORT[dayOfWeekSundayZero()]

    override fun compareTo(other: CalendarDate): Int =
        toEpochDay().compareTo(other.toEpochDay())

    companion object {
        val DAY_NAMES_SINGLE = listOf("S", "M", "T", "W", "T", "F", "S")
        val DAY_NAMES_SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val DAY_NAMES_FULL = listOf(
            "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
        )
        val MONTH_NAMES_SHORT = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        val MONTH_NAMES_FULL = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        fun today(): CalendarDate {
            val cal = Calendar.getInstance()
            return CalendarDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun fromEpochDay(epochDay: Long): CalendarDate {
            val z = epochDay + 719468
            val era = (if (z >= 0) z else z - 146096) / 146097
            val doe = z - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = mp + if (mp < 10) 3 else -9
            val year = (y + if (m <= 2) 1 else 0).toInt()
            return CalendarDate(year, m.toInt(), d.toInt())
        }

        fun fromUtcMillis(utcMillis: Long): CalendarDate {
            val epochDay = Math.floorDiv(utcMillis, 86_400_000L)
            return fromEpochDay(epochDay)
        }

        fun toUtcMillis(epochDay: Long): Long = epochDay * 86_400_000L

        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 30
        }

        fun formatRelativeDate(epochDay: Long, today: CalendarDate = today()): String {
            val diff = epochDay - today.toEpochDay()
            return when (diff) {
                0L -> "Today"
                1L -> "Tomorrow"
                -1L -> "Yesterday"
                else -> fromEpochDay(epochDay).formatShort()
            }
        }

        fun formatTimeMinutes(minutesOfDay: Int?): String {
            if (minutesOfDay == null) return ""
            val clamped = minutesOfDay.coerceIn(0, 1439)
            val hour24 = clamped / 60
            val minute = clamped % 60
            val amPm = if (hour24 < 12) "AM" else "PM"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
        }
    }
}
