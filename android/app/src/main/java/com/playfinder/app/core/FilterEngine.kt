package com.playfinder.app.core

import com.playfinder.app.data.local.entity.SlotEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

enum class SortMode { TIME, AVAILABILITY, DISTANCE }

data class SlotFilter(
    val district: String = "",
    val date: String = "",
    val fromMinute: Int = 0,
    val toMinute: Int = 24 * 60,
    val onlyAvailable: Boolean = false,
    val search: String = ""
)

/**
 * Pure filter, sort and bucket logic for court sessions.
 *
 * It lives outside the `ui` package because two layers need it: the Compose
 * screens (to show the filtered list) and the background poller (to decide
 * whether a session matches the user's watchlist).
 */
object FilterEngine {

    /**
     * Returns -1 for malformed timestamps so they never satisfy a time filter.
     * Accepts "H:MM" / "HH:MM" (surrounding whitespace tolerated) and the
     * end-of-day boundary "24:00"; rejects out-of-range values such as
     * "25:99" or "24:01" instead of silently producing a bogus minute.
     */
    fun minuteOf(time: String): Int {
        val parts = time.trim().split(":")
        if (parts.size != 2) return -1
        val hour = parts[0].trim().toIntOrNull() ?: return -1
        val minute = parts[1].trim().toIntOrNull() ?: return -1
        if (minute !in 0..59) return -1
        if (hour == 24 && minute == 0) return 24 * 60
        if (hour !in 0..23) return -1
        return hour * 60 + minute
    }

    /**
     * True when [minute] falls in the [fromMinute, toMinute) window.
     * A window whose start is after its end wraps past midnight
     * (for example 23:00 to 01:00). Equal bounds mean the whole day.
     * Malformed minutes (negative) never match.
     */
    fun inWindow(minute: Int, fromMinute: Int, toMinute: Int): Boolean {
        if (minute < 0) return false
        val from = fromMinute.coerceIn(0, 24 * 60)
        val to = toMinute.coerceIn(0, 24 * 60)
        return when {
            from == to -> true
            from < to -> minute >= from && minute < to
            else -> minute >= from || minute < to
        }
    }

    fun apply(slots: List<SlotEntity>, f: SlotFilter): List<SlotEntity> {
        val district = f.district.trim()
        val date = f.date.trim()
        val search = f.search.trim()
        return slots.filter { s ->
            (district.isEmpty() || s.district.trim().equals(district, ignoreCase = true)) &&
                (date.isEmpty() || s.date.trim() == date) &&
                inWindow(minuteOf(s.startTime), f.fromMinute, f.toMinute) &&
                (!f.onlyAvailable || s.available > 0) &&
                (search.isEmpty() ||
                    s.venue.contains(search, true) ||
                    s.facility.contains(search, true))
        }
    }

    fun sort(slots: List<SlotEntity>, mode: SortMode, userLat: Double?, userLon: Double?): List<SlotEntity> =
        when (mode) {
            SortMode.TIME -> slots.sortedWith(compareBy({ it.date }, { minuteOf(it.startTime) }))
            SortMode.AVAILABILITY -> slots.sortedWith(
                compareByDescending<SlotEntity> { it.available }.thenBy { it.date }.thenBy { minuteOf(it.startTime) }
            )
            SortMode.DISTANCE -> {
                if (userLat == null || userLon == null) slots.sortedBy { it.venue }
                else slots.sortedBy { distanceMeters(it.lat, it.lon, userLat, userLon) }
            }
        }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    }

    /** Mon-Fri 19:00-22:00 prime time (spec). */
    fun isPrimeTime(date: String, startTime: String): Boolean {
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return false
        if (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) return false
        val m = minuteOf(startTime)
        return m >= 19 * 60 && m < 22 * 60
    }

    /** 24 buckets: count of available slots per start hour. */
    fun heatmap(slots: List<SlotEntity>): IntArray {
        val out = IntArray(24)
        slots.forEach {
            val minute = minuteOf(it.startTime)
            if (it.available > 0 && minute >= 0) {
                val bucket = minute / 60
                if (bucket in 0..23) out[bucket]++
            }
        }
        return out
    }
}
