package ir.netpulse.monitor.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private const val HOUR = 3_600_000L

object Analytics {

    fun hourly(points: List<UsagePoint>, from: Long, to: Long): List<Slot> {
        val start = alignHour(from)
        val count = (((to - start) + HOUR - 1) / HOUR).toInt().coerceIn(1, 24 * 62)
        val sums = LongArray(count)
        for (p in points) {
            val idx = ((p.hourStart - start) / HOUR).toInt()
            if (idx in sums.indices) sums[idx] += p.bytes
        }
        return List(count) { i ->
            Slot(start + i * HOUR, "${((start + i * HOUR) / HOUR) % 24}:00", sums[i])
        }
    }

    fun daily(points: List<UsagePoint>, from: Long, to: Long, zone: ZoneId): List<Slot> {
        val byDay = sortedMapOf<Long, Long>()
        var day = startOfDay(from, zone)
        val end = to
        while (day < end) {
            byDay[day] = 0L
            day = nextDay(day, zone)
        }
        for (p in points) {
            val key = startOfDay(p.hourStart, zone)
            if (byDay.containsKey(key)) byDay[key] = (byDay[key] ?: 0L) + p.bytes
        }
        return byDay.map { (start, bytes) ->
            val date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            Slot(start, "${date.dayOfMonth} ${monthName(date.monthValue)}", bytes)
        }
    }

    fun weekly(points: List<UsagePoint>, from: Long, to: Long, zone: ZoneId): List<Slot> {
        val days = daily(points, from, to, zone)
        if (days.isEmpty()) return emptyList()
        return days.chunked(7).mapIndexed { index, chunk ->
            val first = Instant.ofEpochMilli(chunk.first().start).atZone(zone).toLocalDate()
            Slot(chunk.first().start, "هفته ${index + 1} · ${first.dayOfMonth}/${first.monthValue}", chunk.sumOf { it.bytes })
        }
    }

    fun monthly(points: List<UsagePoint>, from: Long, to: Long, zone: ZoneId): List<Slot> {
        val byMonth = sortedMapOf<Long, Long>()
        for (p in points) {
            val z = Instant.ofEpochMilli(p.hourStart).atZone(zone)
            val key = z.withDayOfMonth(1).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
            byMonth[key] = (byMonth[key] ?: 0L) + p.bytes
        }
        return byMonth.map { (start, bytes) ->
            val date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            Slot(start, "${monthName(date.monthValue)} ${date.year}", bytes)
        }
    }

    fun byNetwork(points: List<UsagePoint>): Map<Int, Long> =
        points.groupingBy { it.network }.fold(0L) { acc, p -> acc + p.bytes }

    fun total(points: List<UsagePoint>): Long = points.sumOf { it.bytes }

    fun peak(points: List<Slot>): Slot? = points.maxByOrNull { it.bytes }?.takeIf { it.bytes > 0 }

    fun average(points: List<Slot>): Long {
        val active = points.filter { it.bytes > 0 }
        if (active.isEmpty()) return 0
        return active.sumOf { it.bytes } / active.size
    }

    fun apps(rows: List<AppSlice>): List<AppSlice> =
        rows.groupBy { it.packageName }
            .map { (pkg, list) -> AppSlice(pkg, list.first().label, list.sumOf { it.bytes }) }
            .sortedByDescending { it.bytes }

    fun alignHour(ts: Long): Long = ts / HOUR * HOUR

    fun startOfDay(ts: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ts).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    fun nextDay(ts: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ts).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun monthName(month: Int): String =
        java.time.Month.of(month).getDisplayName(TextStyle.FULL, Locale("fa"))
}
