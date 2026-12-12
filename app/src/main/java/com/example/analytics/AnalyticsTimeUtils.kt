package com.example.analytics

import com.example.data.database.entity.ListeningSessionEntity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class LocalHourSlice(
    val localDayKey: String,
    val weekdayMon0: Int, // 0 = Mon .. 6 = Sun
    val hourOfDay: Int,   // 0 .. 23
    val durationMs: Long
)

object AnalyticsTimeUtils {

    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L

    fun utcOffsetMinutesFor(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
        return timeZone.getOffset(epochMs) / 60_000
    }

    fun formatLocalDayKey(epochMs: Long, utcOffsetMinutes: Int): String {
        val shiftedMs = epochMs + utcOffsetMinutes * 60_000L
        val epochDay = floorDiv(shiftedMs, ONE_DAY_MS)
        return dateKeyFromEpochDay(epochDay)
    }

    fun localHourFor(epochMs: Long, utcOffsetMinutes: Int): Int {
        val shiftedMs = epochMs + utcOffsetMinutes * 60_000L
        val modDay = floorMod(shiftedMs, ONE_DAY_MS)
        return (modDay / ONE_HOUR_MS).toInt().coerceIn(0, 23)
    }

    fun weekdayMon0For(epochMs: Long, utcOffsetMinutes: Int): Int {
        val shiftedMs = epochMs + utcOffsetMinutes * 60_000L
        val epochDay = floorDiv(shiftedMs, ONE_DAY_MS)
        return weekdayMon0FromEpochDay(epochDay)
    }

    fun resolvedIsQualifiedPlay(session: ListeningSessionEntity): Boolean {
        return session.isQualifiedPlay ||
            session.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
            session.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
    }

    fun effectiveUtcOffsetMinutes(
        session: ListeningSessionEntity,
        fallbackTimeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        return if (session.localDayKey.isNotBlank() || session.utcOffsetMinutes != 0) {
            session.utcOffsetMinutes
        } else {
            utcOffsetMinutesFor(session.sessionStart, fallbackTimeZone)
        }
    }

    fun resolvedLocalDayKey(
        session: ListeningSessionEntity,
        fallbackTimeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (parseEpochDay(session.localDayKey) != null) {
            return session.localDayKey
        }
        val offsetMin = effectiveUtcOffsetMinutes(session, fallbackTimeZone)
        return formatLocalDayKey(session.sessionStart, offsetMin)
    }

    fun resolvedYearMonthKey(
        session: ListeningSessionEntity,
        fallbackTimeZone: TimeZone = TimeZone.getDefault()
    ): String {
        return resolvedLocalDayKey(session, fallbackTimeZone).take(7)
    }

    fun resolvedYear(
        session: ListeningSessionEntity,
        fallbackTimeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        return resolvedLocalDayKey(session, fallbackTimeZone).take(4).toIntOrNull() ?: 1970
    }

    fun parseEpochDay(dateKey: String): Long? {
        if (dateKey.length != 10 || dateKey[4] != '-' || dateKey[7] != '-') return null
        val year = dateKey.substring(0, 4).toIntOrNull() ?: return null
        val month = dateKey.substring(5, 7).toIntOrNull() ?: return null
        val day = dateKey.substring(8, 10).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        val maxDay = daysInMonth(year, month)
        if (day > maxDay) return null
        return epochDayFromYmd(year, month, day)
    }

    fun dateKeyFromEpochDay(epochDay: Long): String {
        val (y, m, d) = ymdFromEpochDay(epochDay)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun epochDayFromYmd(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = if (y >= 0L) y / 400L else (y - 399L) / 400L
        val yoe = y - era * 400L
        val doy = (153L * (month + if (month > 2) -3 else 9) + 2L) / 5L + day - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146_097L + doe - 719_468L
    }

    fun ymdFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719_468L
        val era = if (z >= 0L) z / 146_097L else (z - 146_096L) / 146_097L
        val doe = z - era * 146_097L
        val yoe = (doe - doe / 1460L + doe / 36_524L - doe / 146_096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt()
        val m = (mp + if (mp < 10L) 3L else -9L).toInt()
        val year = (y + if (m <= 2) 1L else 0L).toInt()
        return Triple(year, m, d)
    }

    /** Returns 0 = Monday .. 6 = Sunday for the given civil epoch day. */
    fun weekdayMon0FromEpochDay(epochDay: Long): Int {
        // 1970-01-01 (epochDay = 0) was a Thursday -> index 3 in Mon=0..Sun=6
        return (((epochDay + 3L) % 7L + 7L) % 7L).toInt()
    }

    fun weekdayMon0ForKey(dateKey: String): Int? {
        val day = parseEpochDay(dateKey) ?: return null
        return weekdayMon0FromEpochDay(day)
    }

    fun isLeapYear(year: Int): Boolean {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
    }

    fun daysInYear(year: Int): Int = if (isLeapYear(year)) 366 else 365

    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 30
    }

    fun shortDayLabel(dateKey: String): String {
        val wd = weekdayMon0ForKey(dateKey) ?: return dateKey.takeLast(2)
        return when (wd) {
            0 -> "Mon"
            1 -> "Tue"
            2 -> "Wed"
            3 -> "Thu"
            4 -> "Fri"
            5 -> "Sat"
            6 -> "Sun"
            else -> dateKey.takeLast(2)
        }
    }

    fun startOfDaysAgoMillis(
        daysAgo: Int,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun localYearBoundsMillis(year: Int, timeZone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        cal.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0)
        val endMs = cal.timeInMillis
        return startMs to endMs
    }

    fun localMonthBoundsMillis(
        year: Int,
        month: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val clampedMonth = month.coerceIn(1, 12)
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, clampedMonth - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val endMs = cal.timeInMillis
        return startMs to endMs
    }

    fun dayKeyBoundsMillis(
        startDayKey: String,
        endDayKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val sEpoch = parseEpochDay(startDayKey) ?: 0L
        val eEpoch = (parseEpochDay(endDayKey) ?: sEpoch).coerceAtLeast(sEpoch)
        val (sy, sm, sd) = ymdFromEpochDay(sEpoch)
        val (ey, em, ed) = ymdFromEpochDay(eEpoch + 1L)
        val cal = Calendar.getInstance(timeZone)
        cal.clear()
        cal.set(sy, sm - 1, sd, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startMs = cal.timeInMillis
        cal.clear()
        cal.set(ey, em - 1, ed, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val endMs = cal.timeInMillis
        return startMs to endMs
    }

    /**
     * Calendar-date streak engine immune to DST 23h/25h transitions and timezone offsets.
     */
    fun computeLongestStreakDays(dayKeys: Collection<String>): Int {
        if (dayKeys.isEmpty()) return 0
        val sortedDays = dayKeys.mapNotNull(::parseEpochDay).distinct().sorted()
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var current = 1
        for (i in 1 until sortedDays.size) {
            if (sortedDays[i] == sortedDays[i - 1] + 1L) {
                current++
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    fun computeCurrentStreakDays(
        activeDateKeys: Set<String>,
        todayKey: String = formatLocalDayKey(System.currentTimeMillis(), utcOffsetMinutesFor(System.currentTimeMillis()))
    ): Int {
        if (activeDateKeys.isEmpty()) return 0
        val activeEpochDays = activeDateKeys.mapNotNull(::parseEpochDay).toHashSet()
        val todayEpoch = parseEpochDay(todayKey) ?: return 0
        var cursor = if (todayEpoch in activeEpochDays) todayEpoch else todayEpoch - 1L
        var streak = 0
        while (cursor in activeEpochDays) {
            streak++
            cursor--
        }
        return streak
    }

    /**
     * Proportionally distributes a session's [ListeningSessionEntity.actualListenedMs] across local hour
     * and weekday boundaries using the session's stored [ListeningSessionEntity.utcOffsetMinutes].
     * Guarantees exact conservation of total duration across slices and zero NaN/negative values.
     */
    fun splitSessionAcrossLocalHours(
        session: ListeningSessionEntity,
        fallbackTimeZone: TimeZone = TimeZone.getDefault()
    ): List<LocalHourSlice> {
        val totalListenedMs = session.actualListenedMs.coerceAtLeast(0L)
        if (totalListenedMs == 0L) return emptyList()

        val offsetMinutes = effectiveUtcOffsetMinutes(session, fallbackTimeZone)
        val offsetMs = offsetMinutes * 60_000L
        val localStartMs = session.sessionStart + offsetMs
        val rawSpanEnd = max(session.sessionEnd, session.sessionStart + totalListenedMs)
        val localEndMs = session.sessionStart + offsetMs + max(0L, rawSpanEnd - session.sessionStart)
        val spanMs = localEndMs - localStartMs

        if (spanMs <= 0L) {
            val epochDay = floorDiv(localStartMs, ONE_DAY_MS)
            val hour = floorMod(localStartMs, ONE_DAY_MS).toInt() / ONE_HOUR_MS.toInt()
            return listOf(
                LocalHourSlice(
                    localDayKey = dateKeyFromEpochDay(epochDay),
                    weekdayMon0 = weekdayMon0FromEpochDay(epochDay),
                    hourOfDay = hour.coerceIn(0, 23),
                    durationMs = totalListenedMs
                )
            )
        }

        val startHourIndex = floorDiv(localStartMs, ONE_HOUR_MS)
        val endHourIndex = floorDiv(localEndMs - 1L, ONE_HOUR_MS)

        if (startHourIndex == endHourIndex) {
            val epochDay = floorDiv(startHourIndex, 24L)
            val hour = floorMod(startHourIndex, 24L).toInt()
            return listOf(
                LocalHourSlice(
                    localDayKey = dateKeyFromEpochDay(epochDay),
                    weekdayMon0 = weekdayMon0FromEpochDay(epochDay),
                    hourOfDay = hour.coerceIn(0, 23),
                    durationMs = totalListenedMs
                )
            )
        }

        val slices = ArrayList<LocalHourSlice>((endHourIndex - startHourIndex + 1L).toInt().coerceIn(1, 48))
        var allocatedMs = 0L
        var hIdx = startHourIndex
        while (hIdx <= endHourIndex) {
            val bucketStart = hIdx * ONE_HOUR_MS
            val bucketEnd = bucketStart + ONE_HOUR_MS
            val overlapMs = max(0L, min(localEndMs, bucketEnd) - max(localStartMs, bucketStart))
            val sliceDuration = if (hIdx == endHourIndex) {
                (totalListenedMs - allocatedMs).coerceAtLeast(0L)
            } else {
                val proportional = ((totalListenedMs.toDouble() * overlapMs.toDouble()) / spanMs.toDouble()).roundToLong()
                proportional.coerceIn(0L, (totalListenedMs - allocatedMs).coerceAtLeast(0L))
            }
            allocatedMs += sliceDuration
            if (sliceDuration > 0L) {
                val epochDay = floorDiv(hIdx, 24L)
                val hour = floorMod(hIdx, 24L).toInt()
                slices += LocalHourSlice(
                    localDayKey = dateKeyFromEpochDay(epochDay),
                    weekdayMon0 = weekdayMon0FromEpochDay(epochDay),
                    hourOfDay = hour.coerceIn(0, 23),
                    durationMs = sliceDuration
                )
            }
            hIdx++
        }
        return slices
    }

    private fun floorDiv(a: Long, b: Long): Long {
        var r = a / b
        if ((a xor b) < 0L && r * b != a) r--
        return r
    }

    private fun floorMod(a: Long, b: Long): Long {
        return a - floorDiv(a, b) * b
    }
}
