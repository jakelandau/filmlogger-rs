package ca.jakelandau.filmlogger.ui

import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import uniffi.filmlogger_rs_ffi.Stats
import uniffi.filmlogger_rs_ffi.StatsScope
import uniffi.filmlogger_rs_ffi.WatchLog

/** The time range shown on the Stats tab. */
internal sealed interface StatsPeriod {
    data object AllTime : StatsPeriod
    data object ThisYear : StatsPeriod
    data object Last12Months : StatsPeriod
    data class Year(val year: Int) : StatsPeriod
}

internal fun StatsPeriod.label(): String = when (this) {
    StatsPeriod.AllTime -> "All time"
    StatsPeriod.ThisYear -> "This year"
    StatsPeriod.Last12Months -> "Last 12 months"
    is StatsPeriod.Year -> year.toString()
}

/** The core statistics scope matching this UI period. */
internal fun StatsPeriod.toScope(): StatsScope = when (this) {
    StatsPeriod.AllTime -> StatsScope.AllTime
    StatsPeriod.ThisYear -> StatsScope.ThisYear
    StatsPeriod.Last12Months -> StatsScope.Last12Months
    is StatsPeriod.Year -> StatsScope.Year(year)
}

/** One column in a Stats column chart. `repeatViewings` is the stacked part. */
internal data class StatsChartColumn(
    val label: String,
    val description: String,
    val total: Int,
    val repeatViewings: Int = 0,
) {
    val firstViewings: Int get() = (total - repeatViewings).coerceAtLeast(0)
}

private val MONTH_ABBREVIATIONS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

private val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

private val TIME_OF_DAY_SHORT = listOf("00–06", "06–12", "12–18", "18–24")

private fun utcYear(instant: Instant): Int = instant.atZone(ZoneOffset.UTC).year

private fun utcMonth(instant: Instant): Int = instant.atZone(ZoneOffset.UTC).monthValue

private fun yearStart(year: Int): Instant =
    ZonedDateTime.of(year, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).toInstant()

/** UTC half-open bounds matching the core `StatsScope` definitions. */
internal fun periodBounds(period: StatsPeriod, now: Instant): Pair<Instant?, Instant?> {
    val currentYear = utcYear(now)
    return when (period) {
        StatsPeriod.AllTime -> null to null
        StatsPeriod.ThisYear -> yearStart(currentYear) to yearStart(currentYear + 1)
        StatsPeriod.Last12Months ->
            now.atZone(ZoneOffset.UTC).minusMonths(12).toInstant() to now
        is StatsPeriod.Year -> yearStart(period.year) to yearStart(period.year + 1)
    }
}

/** Logs inside the period's UTC bounds; unparseable timestamps are skipped. */
internal fun logsInPeriod(logs: List<WatchLog>, period: StatsPeriod, now: Instant): List<WatchLog> {
    if (period == StatsPeriod.AllTime) return logs
    val (start, end) = periodBounds(period, now)
    return logs.filter { log ->
        val at = runCatching { Instant.parse(log.watchedAt) }.getOrNull() ?: return@filter false
        (start == null || !at.isBefore(start)) && (end == null || at.isBefore(end))
    }
}

/** Selectable earlier years, newest first, excluding the current year ("This year"). */
internal fun availableStatYears(logs: List<WatchLog>, now: Instant): List<Int> {
    val currentYear = utcYear(now)
    return logs
        .mapNotNull { log -> runCatching { utcYear(Instant.parse(log.watchedAt)) }.getOrNull() }
        .filter { it < currentYear }
        .distinct()
        .sortedDescending()
}

/** Every year in the trend, including empty years through the current year. */
internal fun yearColumns(stats: Stats, period: StatsPeriod, now: Instant): List<StatsChartColumn> {
    val allTotals = stats.viewingsByYear.associate { it.year to it.count.toInt() }
    val totals = if (period is StatsPeriod.Year) {
        allTotals.filterKeys { it == period.year }
    } else {
        allTotals
    }
    if (totals.isEmpty()) return emptyList()
    val repeats = stats.rewatchesByYear.associate { it.year to it.count.toInt() }
    val currentYear = utcYear(now)
    val last = if (period is StatsPeriod.Year) totals.keys.max() else maxOf(totals.keys.max(), currentYear)
    val first = totals.keys.min()
    return (first..last).map { year ->
        val total = totals[year] ?: 0
        val repeat = (repeats[year] ?: 0).coerceAtMost(total)
        StatsChartColumn(
            label = year.toString(),
            description = year.toString(),
            total = total,
            repeatViewings = repeat,
        )
    }
}

/** All twelve calendar months in order, with zero months included. */
internal fun monthColumns(stats: Stats): List<StatsChartColumn> {
    if (stats.viewingsByMonth.isEmpty()) return emptyList()
    val byName = stats.viewingsByMonth.associate { it.key to it.count.toInt() }
    return MONTH_NAMES.mapIndexed { index, name ->
        StatsChartColumn(
            label = MONTH_ABBREVIATIONS[index],
            description = name,
            total = byName[name] ?: 0,
        )
    }
}

/** Seven Monday-first weekdays, with zero days included. */
internal fun weekdayColumns(logs: List<WatchLog>): List<StatsChartColumn> =
    weekdayCounts(logs).map { (name, count) ->
        StatsChartColumn(label = name.take(3), description = name, total = count)
    }

/** Four time-of-day quadrants, with zero quadrants included. */
internal fun timeOfDayColumns(logs: List<WatchLog>): List<StatsChartColumn> =
    timeOfDayCounts(logs).mapIndexed { index, (name, count) ->
        StatsChartColumn(label = TIME_OF_DAY_SHORT[index], description = name, total = count)
    }

/** Whole-number percentage of `total`, or zero when the denominator is empty. */
internal fun percentOf(count: Int, total: Int): Int =
    if (total <= 0) 0 else (count.toDouble() / total.toDouble() * 100).roundToInt()

/** `count · percent%`, the standard count-plus-share label on the Stats tab. */
internal fun shareLabel(count: Int, total: Int): String = "$count · ${percentOf(count, total)}%"

/** `Xh Ym` / `Xd Yh`, or an em dash when no runtime is known. */
internal fun formatWatchTime(minutes: UInt): String {
    val total = minutes.toLong()
    if (total == 0L) return "—"
    val hours = total / 60
    val rest = total % 60
    return when {
        hours >= 24 -> {
            val days = hours / 24
            val leftoverHours = hours % 24
            if (leftoverHours == 0L) "${days}d" else "${days}d ${leftoverHours}h"
        }
        hours == 0L -> "${rest}m"
        rest == 0L -> "${hours}h"
        else -> "${hours}h ${rest}m"
    }
}

/** Whole months used as the cadence denominator for a period. */
internal fun cadenceMonths(period: StatsPeriod, firstViewedAt: String?, now: Instant): Int? {
    val currentYear = utcYear(now)
    val currentMonth = utcMonth(now)
    return when (period) {
        StatsPeriod.AllTime -> {
            val first = firstViewedAt
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
                ?: return null
            val months = (currentYear - utcYear(first)) * 12 + (currentMonth - utcMonth(first)) + 1
            months.coerceAtLeast(1)
        }
        StatsPeriod.ThisYear -> currentMonth
        StatsPeriod.Last12Months -> 12
        is StatsPeriod.Year -> if (period.year == currentYear) currentMonth else 12
    }
}

/** Average viewings per month, or null when no denominator is available. */
internal fun cadencePerMonth(
    totalViewings: Int,
    period: StatsPeriod,
    firstViewedAt: String?,
    now: Instant,
): Double? {
    if (totalViewings <= 0) return null
    val months = cadenceMonths(period, firstViewedAt, now) ?: return null
    return totalViewings.toDouble() / months.toDouble()
}

/** `2.6 per month`, using a fixed decimal point regardless of device locale. */
internal fun cadenceLabel(perMonth: Double): String =
    String.format(Locale.US, "%.1f per month", perMonth)

private val MONTH_YEAR_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH).withZone(ZoneOffset.UTC)

/** `Jun 2020` from an RFC 3339 timestamp, or null when unparseable. */
internal fun formatMonthYear(timestamp: String?): String? =
    timestamp?.let { runCatching { MONTH_YEAR_FORMAT.format(Instant.parse(it)) }.getOrNull() }

/** The active span shown under the At a glance tiles. */
internal fun statsSpanLabel(
    period: StatsPeriod,
    firstViewedAt: String?,
    lastViewedAt: String?,
): String? {
    val first = formatMonthYear(firstViewedAt) ?: return null
    if (period == StatsPeriod.AllTime) return "Tracking since $first"
    val last = formatMonthYear(lastViewedAt) ?: return first
    return if (first == last) first else "$first – $last"
}

/** One catalog group of home media shown in the Stats "Home media" section. */
internal data class HomeFormatGroupRow(
    val key: String,
    val label: String,
    val total: Int,
    val entries: List<Pair<String, Int>>,
)

/**
 * Group home medium counts by their catalog group. Group totals come from the
 * core when available; unknown legacy custom media fall under Other.
 */
internal fun groupHomeFormats(
    media: List<Pair<String, Int>>,
    mediumGroups: Map<String, String>,
    groupLabels: List<Pair<String, String>>,
    groupTotals: Map<String, Int>,
    mediumLabels: Map<String, String>,
): List<HomeFormatGroupRow> {
    val entriesByGroup = mutableMapOf<String, MutableList<Pair<String, Int>>>()
    for ((key, count) in media) {
        if (count <= 0) continue
        val group = mediumGroups[key] ?: "other"
        entriesByGroup.getOrPut(group) { mutableListOf() }
            .add((mediumLabels[key] ?: key) to count)
    }
    val definitions = groupLabels.toMutableList()
    for (key in entriesByGroup.keys + groupTotals.keys) {
        if (definitions.none { it.first == key }) {
            definitions.add(key to if (key == "other") "Other" else key)
        }
    }
    return definitions.mapNotNull { (key, label) ->
        val entries = entriesByGroup[key].orEmpty()
            .sortedWith(
                compareByDescending<Pair<String, Int>> { it.second }
                    .thenBy { it.first.lowercase() }
                    .thenBy { it.first },
            )
        val total = groupTotals[key] ?: entries.sumOf { it.second }
        if (total <= 0 && entries.isEmpty()) {
            null
        } else {
            HomeFormatGroupRow(key, label, total, entries)
        }
    }
}
