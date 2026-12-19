package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.saveable.Saver
import uniffi.filmlogger_rs_ffi.Rating
import uniffi.filmlogger_rs_ffi.Venue

internal val NullableIntSaver = Saver<Int?, Int>(
    save = { it ?: Int.MIN_VALUE },
    restore = { if (it == Int.MIN_VALUE) null else it },
)

internal val NullableVenueSaver = Saver<Venue?, String>(
    save = { it?.name.orEmpty() },
    restore = { value ->
        value.takeIf { it.isNotEmpty() }?.let { runCatching { Venue.valueOf(it) }.getOrNull() }
    },
)

internal val NullableRatingSaver = Saver<Rating?, String>(
    save = { it?.name.orEmpty() },
    restore = { value ->
        value.takeIf { it.isNotEmpty() }?.let { runCatching { Rating.valueOf(it) }.getOrNull() }
    },
)

internal val LogSortSaver = Saver<LogSort, String>(
    save = { it.name },
    restore = { runCatching { LogSort.valueOf(it) }.getOrDefault(LogSort.RECENT) },
)

internal val FilmTabSaver = Saver<FilmTab, String>(
    save = { it.name },
    restore = { runCatching { FilmTab.valueOf(it) }.getOrDefault(FilmTab.SEEN) },
)

internal val StatsPeriodSaver = Saver<StatsPeriod, String>(
    save = { period ->
        when (period) {
            StatsPeriod.AllTime -> "all"
            StatsPeriod.ThisYear -> "this_year"
            StatsPeriod.Last12Months -> "last_12_months"
            is StatsPeriod.Year -> "year:${period.year}"
        }
    },
    restore = { value ->
        when {
            value == "this_year" -> StatsPeriod.ThisYear
            value == "last_12_months" -> StatsPeriod.Last12Months
            value.startsWith("year:") -> {
                value.removePrefix("year:").toIntOrNull()?.let(StatsPeriod::Year)
                    ?: StatsPeriod.AllTime
            }
            else -> StatsPeriod.AllTime
        }
    },
)
