package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.CountEntry
import uniffi.filmlogger_rs_ffi.FormatCatalog
import uniffi.filmlogger_rs_ffi.Logger
import uniffi.filmlogger_rs_ffi.Stats
import uniffi.filmlogger_rs_ffi.WatchLog

/**
 * Stats colours. Category colours match the log-card badges where they exist;
 * every coloured bar or segment is still paired with a text label and count.
 */
private object StatsColors {
    val blue = Color(0xFF8FC4E8)
    val green = Color(0xFF8FE3C0)
    val orange = Color(0xFFFFB27A)
    val pink = Color(0xFFD489A4)
    val lavender = Color(0xFFB8C0FF)
    val rose = Color(0xFFF4A6B8)
    val cyan = Color(0xFF7FD7E8)
    val gold = Color(0xFFF2D48A)
    val violet = Color(0xFFD9B8FF)
    val neutral = Color(0xFFA7AAB0)
    val red = Color(0xFFE5484D)
    val unrated = Color(0xFF848A93)

    private val palette = listOf(pink, blue, green, orange, lavender, cyan, rose, gold, violet)

    val theatre = blue
    val home = green
    val firstViewing = blue
    val repeatViewing = pink
    val month = blue
    val weekday = green
    val timeOfDay = orange

    val dci = green
    val imax = blue
    val film = orange
    val disc = lavender
    val tape = rose
    val digitalBroadcast = cyan
    val other = neutral

    val liked = green
    val disliked = red

    val flagColors = mapOf(
        "three_d" to blue,
        "hfr" to green,
        "dbox" to orange,
    )

    fun categorical(index: Int): Color = palette[index % palette.size]

    fun homeGroup(key: String): Color = when (key) {
        "disc" -> disc
        "tape" -> tape
        "digital_broadcast" -> digitalBroadcast
        else -> other
    }
}

/**
 * The Stats tab. Counts, percentages, coverage, and period semantics come
 * from the Rust core; weekday and time-of-day buckets stay client-side in each
 * viewing's own zone, using the logs inside the selected period.
 */
@Composable
fun StatsView(
    logger: Logger,
    allTimeStats: Stats?,
    catalog: FormatCatalog,
    logs: List<WatchLog>,
    selectedBoard: String,
    boardName: String,
    onAdd: () -> Unit,
) {
    if (allTimeStats == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Loading…", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    var period by rememberSaveable(stateSaver = StatsPeriodSaver) {
        mutableStateOf<StatsPeriod>(StatsPeriod.AllTime)
    }
    var loadedPeriod by remember { mutableStateOf<StatsPeriod>(StatsPeriod.AllTime) }
    var scopedStats by remember { mutableStateOf<Stats?>(allTimeStats) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    // Keep UTC period bounds and cadence denominators fresh while the screen
    // stays open across a midnight/month/year boundary.
    val now by produceState(initialValue = Instant.now(), period) {
        while (true) {
            value = Instant.now()
            kotlinx.coroutines.delay(60_000)
        }
    }
    val options = remember(logs, now) {
        buildList {
            add(StatsPeriod.AllTime)
            add(StatsPeriod.ThisYear)
            add(StatsPeriod.Last12Months)
            addAll(availableStatYears(logs, now).map { StatsPeriod.Year(it) })
        }
    }

    LaunchedEffect(period, allTimeStats, retry) {
        loadError = null
        if (period == StatsPeriod.AllTime) {
            loadedPeriod = StatsPeriod.AllTime
            scopedStats = allTimeStats
            return@LaunchedEffect
        }
        val target = period
        try {
            val loaded = withContext(Dispatchers.IO) { logger.statsFor(target.toScope()) }
            if (period == target) {
                scopedStats = loaded
                loadedPeriod = target
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (period == target) {
                loadError = t.userMessage("Couldn't load statistics for this period.")
            }
        }
    }

    val shownStats = scopedStats?.takeIf { loadedPeriod == period }
    val scopedLogs = remember(logs, period, now) { logsInPeriod(logs, period, now) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= CompactWidth
        val horizontalPadding = if (expanded) 24.dp else 16.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1200.dp)
                    .align(Alignment.CenterHorizontally),
            ) {
                ScopeChips(options, period) { period = it }
                Spacer(Modifier.height(12.dp))
                when {
                    loadError != null -> StatusCard(
                        title = "Couldn't load statistics",
                        body = loadError ?: "",
                        actionLabel = "Try again",
                        onAction = { retry += 1 },
                    )

                    shownStats == null -> Box(
                        Modifier.fillMaxWidth().height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Loading…", style = MaterialTheme.typography.bodyMedium)
                    }

                    shownStats.totalViewings == 0u -> EmptyStats(
                        period = period,
                        onAdd = onAdd,
                        onShowAll = { period = StatsPeriod.AllTime },
                    )

                    else -> StatsContent(
                        stats = shownStats,
                        scopedLogs = scopedLogs,
                        period = period,
                        now = now,
                        catalog = catalog,
                        selectedBoard = selectedBoard,
                        boardName = boardName,
                        expanded = expanded,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopeChips(
    options: List<StatsPeriod>,
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (option in options) {
            FilterChip(
                selected = option == selected,
                onClick = { if (option != selected) onSelect(option) },
                label = { Text(option.label(), maxLines = 1) },
            )
        }
    }
}

@Composable
private fun EmptyStats(period: StatsPeriod, onAdd: () -> Unit, onShowAll: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (period == StatsPeriod.AllTime) "No viewings yet" else "No viewings in this period",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                if (period == StatsPeriod.AllTime) {
                    "Log a viewing to start building your statistics."
                } else {
                    "Try another year or choose All time."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (period == StatsPeriod.AllTime) {
                Button(onClick = onAdd) { Text("Log a viewing") }
            } else {
                TextButton(onClick = onShowAll) { Text("Show all time") }
            }
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            TextButton(
                onClick = onAction,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) { Text(actionLabel) }
        }
    }
}

@Composable
private fun StatsContent(
    stats: Stats,
    scopedLogs: List<WatchLog>,
    period: StatsPeriod,
    now: Instant,
    catalog: FormatCatalog,
    selectedBoard: String,
    boardName: String,
    expanded: Boolean,
) {
    val total = stats.totalViewings.toInt()
    val rewatches = stats.rewatches.toInt()
    val runtimeKnown = stats.runtimeKnownViewings.toInt()

    val kpis = listOf(
        Kpi(
            value = stats.totalViewings.toString(),
            label = "Viewings",
            detail = cadencePerMonth(total, period, stats.firstViewedAt, now)
                ?.let(::cadenceLabel)
                .orEmpty(),
        ),
        Kpi(
            value = stats.distinctFilms.toString(),
            label = "Seen films",
            detail = when {
                stats.rewatchedFilms == 0u -> "Each seen once"
                else -> "${stats.rewatchedFilms} seen again"
            },
        ),
        Kpi(
            value = formatWatchTime(stats.totalRuntimeMinutes),
            label = "Watch time",
            detail = when {
                runtimeKnown == 0 -> "No runtime information"
                runtimeKnown == total -> "Runtime known for every viewing"
                else -> "Runtime for $runtimeKnown of $total viewings"
            },
        ),
        Kpi(
            value = rewatches.toString(),
            label = "Repeat viewings",
            detail = "${percentOf(rewatches, total)}% of viewings",
        ),
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatsCard("At a glance") {
            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (kpi in kpis) {
                        StatTile(kpi, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatTile(kpis[0], Modifier.weight(1f).fillMaxHeight())
                        StatTile(kpis[1], Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatTile(kpis[2], Modifier.weight(1f).fillMaxHeight())
                        StatTile(kpis[3], Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            val span = statsSpanLabel(period, stats.firstViewedAt, stats.lastViewedAt)
            if (span != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    span,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val whenCard: @Composable () -> Unit = {
            WhenCard(stats, scopedLogs, period, now, expanded)
        }
        val howCard: @Composable () -> Unit = {
            HowCard(stats, catalog)
        }
        val whatCard: @Composable () -> Unit = {
            WhatCard(stats, selectedBoard, boardName)
        }
        val moreCard: @Composable () -> Unit = {
            MoreCard(stats)
        }

        if (expanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    whenCard()
                    whatCard()
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    howCard()
                    moreCard()
                }
            }
        } else {
            whenCard()
            howCard()
            whatCard()
            moreCard()
        }
    }
}

private data class Kpi(val value: String, val label: String, val detail: String)

@Composable
private fun StatTile(kpi: Kpi, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(kpi.value, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(kpi.label, style = MaterialTheme.typography.labelLarge)
            if (kpi.detail.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    kpi.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, modifier = Modifier.headingSemantics(), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun GroupTitle(title: String, caption: String? = null) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    if (!caption.isNullOrEmpty()) {
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WhenCard(
    stats: Stats,
    scopedLogs: List<WatchLog>,
    period: StatsPeriod,
    now: Instant,
    expanded: Boolean,
) {
    val years = remember(stats, period, now) { yearColumns(stats, period, now) }
    val months = remember(stats) { monthColumns(stats) }
    val weekdays = remember(scopedLogs) { weekdayColumns(scopedLogs) }
    val times = remember(scopedLogs) { timeOfDayColumns(scopedLogs) }

    StatsCard("When you watch") {
        var firstGroup = true
        if (years.size >= 2) {
            GroupTitle("By year", "First and repeat viewings")
            Spacer(Modifier.height(6.dp))
            ChartLegend(
                listOf(
                    "First viewings" to StatsColors.firstViewing,
                    "Repeat viewings" to StatsColors.repeatViewing,
                ),
            )
            Spacer(Modifier.height(8.dp))
            ColumnChart(years, stacked = true)
            firstGroup = false
        }
        if (months.isNotEmpty()) {
            if (!firstGroup) Spacer(Modifier.height(16.dp))
            val monthTitle = if (
                period == StatsPeriod.AllTime || period == StatsPeriod.Last12Months
            ) {
                "By calendar month (all years)"
            } else {
                "By calendar month"
            }
            GroupTitle(monthTitle)
            Spacer(Modifier.height(8.dp))
            ColumnChart(months, color = StatsColors.month)
            firstGroup = false
        }
        val hasWeekdays = weekdays.any { it.total > 0 }
        val hasTimes = times.any { it.total > 0 }
        if (hasWeekdays || hasTimes) {
            if (!firstGroup) Spacer(Modifier.height(16.dp))
            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        GroupTitle("Weekday")
                        Spacer(Modifier.height(8.dp))
                        ColumnChart(weekdays, color = StatsColors.weekday)
                    }
                    Column(Modifier.weight(1f)) {
                        GroupTitle("Time of day")
                        Spacer(Modifier.height(8.dp))
                        ColumnChart(times, color = StatsColors.timeOfDay)
                    }
                }
            } else {
                GroupTitle("Weekday")
                Spacer(Modifier.height(8.dp))
                ColumnChart(weekdays, color = StatsColors.weekday)
                Spacer(Modifier.height(16.dp))
                GroupTitle("Time of day")
                Spacer(Modifier.height(8.dp))
                ColumnChart(times, color = StatsColors.timeOfDay)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Weekdays and times use each viewing's local time zone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ColumnChart(
    columns: List<StatsChartColumn>,
    stacked: Boolean = false,
    color: Color = StatsColors.blue,
) {
    if (columns.isEmpty()) return
    val max = columns.maxOf { it.total }
    val firstColor = if (stacked) StatsColors.firstViewing else color
    val repeatColor = StatsColors.repeatViewing
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val scrollable = columns.size > 12
    val spacing = if (columns.size > 7) 2.dp else 4.dp
    val rowModifier = if (scrollable) {
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    } else {
        Modifier.fillMaxWidth()
    }
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (column in columns) {
            val description = if (stacked) {
                "${column.description}: ${column.total} viewings, " +
                    "${column.firstViewings} first, ${column.repeatViewings} repeat"
            } else {
                "${column.description}: ${column.total} viewings"
            }
            Column(
                modifier = (if (scrollable) Modifier.width(32.dp) else Modifier.weight(1f))
                    .clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    column.total.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().height(84.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (column.total > 0 && max > 0) {
                        val fraction = column.total.toFloat() / max.toFloat()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.56f)
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                        ) {
                            if (stacked) {
                                val repeat = column.repeatViewings.coerceIn(0, column.total)
                                val first = column.total - repeat
                                if (repeat > 0) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(repeat.toFloat())
                                            .background(repeatColor),
                                    )
                                }
                                if (first > 0) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(first.toFloat())
                                            .background(firstColor),
                                    )
                                }
                            } else {
                                Box(Modifier.fillMaxSize().background(firstColor))
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(track),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    column.label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun ChartLegend(items: List<Pair<String, Color>>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((label, color) in items) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class SplitSegment(val label: String, val count: Int, val color: Color)

@Composable
private fun SplitBar(segments: List<SplitSegment>, total: Int) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(track),
    ) {
        for (segment in segments) {
            if (segment.count > 0) {
                Box(
                    Modifier
                        .weight(segment.count.toFloat())
                        .fillMaxHeight()
                        .background(segment.color),
                )
            }
        }
    }
    if (total <= 0) return
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (segment in segments) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(segment.color),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    segment.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    shareLabel(segment.count, total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BarRow(
    label: String,
    value: String,
    fraction: Float,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                label,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(track),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(color),
            )
        }
    }
}

@Composable
private fun ShareBarRows(
    entries: List<Pair<String, Int>>,
    total: Int,
    colorFor: (Int, String) -> Color = { _, _ -> StatsColors.categorical(0) },
) {
    val max = entries.maxOfOrNull { it.second } ?: 0
    Column {
        for ((index, entry) in entries.withIndex()) {
            val (label, count) = entry
            BarRow(
                label = label,
                value = shareLabel(count, total),
                fraction = if (max == 0) 0f else count.toFloat() / max.toFloat(),
                color = colorFor(index, label),
            )
        }
    }
}

@Composable
private fun HowCard(stats: Stats, catalog: FormatCatalog) {
    val mediumLabels = catalog.mediums.associate { it.key to it.label }
    val mediumGroups = catalog.mediums.associate { it.key to it.group }
    val groupLabels = catalog.mediumGroups.map { it.key to it.label }
    val flagLabels = catalog.flagLabels.associate { it.key to it.label }
    val total = stats.totalViewings.toInt()
    val theatre = stats.viewingsByVenue.theatre.toInt()
    val home = stats.viewingsByVenue.home.toInt()
    val theatreFormats = sortedCounts(stats.viewingsByProjectionFamily) { familyLabel(it) }
    val homeGroups = groupHomeFormats(
        media = stats.viewingsByMedium.map { it.key to it.count.toInt() },
        mediumGroups = mediumGroups,
        groupLabels = groupLabels,
        groupTotals = stats.viewingsByHomeGroup.associate { it.key to it.count.toInt() },
        mediumLabels = mediumLabels,
    ).sortedWith(
        compareByDescending<HomeFormatGroupRow> { it.total }
            .thenBy { it.label.lowercase() }
            .thenBy { it.label },
    )
    val flags = sortedCounts(stats.viewingsByFlag) { flagLabels[it] ?: it }
    val theatreColors = mapOf(
        familyLabel("dci") to StatsColors.dci,
        familyLabel("imax") to StatsColors.imax,
        familyLabel("film") to StatsColors.film,
    )
    val homeGroupColors = homeGroups.associate { it.label to StatsColors.homeGroup(it.key) }
    val flagColors = catalog.flagLabels.associate {
        it.label to (StatsColors.flagColors[it.key] ?: StatsColors.other)
    }

    StatsCard("How you watch") {
        GroupTitle("Venue")
        Spacer(Modifier.height(8.dp))
        SplitBar(
            segments = listOf(
                SplitSegment("Theatre", theatre, StatsColors.theatre),
                SplitSegment("Home", home, StatsColors.home),
            ),
            total = total,
        )

        if (theatre > 0 && theatreFormats.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            GroupTitle("Theatre formats", "$theatre theatre viewings")
            ShareBarRows(theatreFormats, theatre) { _, label ->
                theatreColors[label] ?: StatsColors.other
            }
        }
        if (home > 0 && homeGroups.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            GroupTitle("Home formats", "$home home viewings")
            ShareBarRows(homeGroups.map { it.label to it.total }, home) { _, label ->
                homeGroupColors[label] ?: StatsColors.other
            }

            Spacer(Modifier.height(16.dp))
            GroupTitle("Home media", "Exact format · share of home viewings")
            for (group in homeGroups) {
                if (group.entries.isEmpty()) continue
                val groupColor = StatsColors.homeGroup(group.key)
                Spacer(Modifier.height(8.dp))
                Text(
                    group.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = groupColor,
                )
                Spacer(Modifier.height(2.dp))
                ShareBarRows(group.entries, home) { _, _ -> groupColor }
            }
        }
        if (flags.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            GroupTitle(
                "Special formats",
                "Share of all viewings; one viewing can have more than one.",
            )
            ShareBarRows(flags, total) { _, label ->
                flagColors[label] ?: StatsColors.other
            }
        }
    }
}

@Composable
private fun WhatCard(stats: Stats, selectedBoard: String, boardName: String) {
    val total = stats.totalViewings.toInt()
    val up = stats.ratings.up.toInt()
    val down = stats.ratings.down.toInt()
    val unrated = stats.ratings.unrated.toInt()
    val rated = up + down
    val liked = StatsColors.liked
    val disliked = StatsColors.disliked
    val unmarked = StatsColors.unrated

    StatsCard("What you watch") {
        GroupTitle(
            "Ratings",
            if (rated == 0) {
                "No viewings rated yet."
            } else {
                "${percentOf(up, rated)}% of rated viewings were liked · " +
                    "$rated of $total viewings rated"
            },
        )
        Spacer(Modifier.height(8.dp))
        SplitBar(
            segments = listOf(
                SplitSegment("Liked", up, liked),
                SplitSegment("Disliked", down, disliked),
                SplitSegment("Not rated", unrated, unmarked),
            ),
            total = total,
        )

        val genres = sortedCounts(stats.viewingsByGenre).take(8)
        val genreKnown = stats.viewingsWithGenreData.toInt()
        Spacer(Modifier.height(16.dp))
        GroupTitle(
            "Top genres",
            when {
                genreKnown == 0 -> "Genre information isn't available for these viewings."
                genreKnown < total ->
                    "A film can have several genres, so shares can add to more than 100%. " +
                        "Film details cover $genreKnown of $total viewings."
                else -> "A film can have several genres, so shares can add to more than 100%."
            },
        )
        if (genres.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            ShareBarRows(genres, total) { index, _ -> StatsColors.categorical(index) }
        }

        val certifications = sortedCounts(stats.filmsByCertification, notRatedLast = true)
        val films = stats.distinctFilms.toInt()
        val board = boardName.ifBlank { selectedBoard }
        Spacer(Modifier.height(16.dp))
        GroupTitle(
            "Seen films by age rating",
            "Using the $board board · each seen film counts once",
        )
        if (certifications.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            ShareBarRows(certifications, films) { index, label ->
                if (label == "Not rated") StatsColors.unrated else StatsColors.categorical(index)
            }
        }
    }
}

@Composable
private fun MoreCard(stats: Stats) {
    val total = stats.totalViewings.toInt()
    val decades = stats.viewingsByDecade.sortedBy { it.key }
    val decadeKnown = stats.viewingsWithReleaseYear.toInt()
    val topRewatched = stats.topRewatchedFilms
    if (decades.isEmpty() && topRewatched.isEmpty()) return

    StatsCard("More about your viewing") {
        if (decades.isNotEmpty()) {
            GroupTitle(
                "Release decades",
                if (decadeKnown < total) {
                    "Share of viewings with a known release year · " +
                        "$decadeKnown of $total viewings"
                } else {
                    "Share of viewings with a known release year"
                },
            )
            Spacer(Modifier.height(4.dp))
            ShareBarRows(decades.map { it.key to it.count.toInt() }, decadeKnown) { index, _ ->
                StatsColors.categorical(index)
            }
        }
        if (topRewatched.isNotEmpty()) {
            if (decades.isNotEmpty()) Spacer(Modifier.height(16.dp))
            GroupTitle(
                "Most rewatched",
                "Films with repeat viewings in this period",
            )
            val max = topRewatched.maxOf { it.repeatViewings.toInt() }
            Column {
                for ((index, film) in topRewatched.withIndex()) {
                    val repeatViewings = film.repeatViewings.toInt()
                    BarRow(
                        label = film.title,
                        value = if (repeatViewings == 1) {
                            "1 repeat viewing"
                        } else {
                            "$repeatViewings repeat viewings"
                        },
                        fraction = if (max == 0) 0f else repeatViewings.toFloat() / max.toFloat(),
                        color = StatsColors.categorical(index),
                    )
                }
            }
        }
    }
}

/** Count-descending, key-ascending entries; optionally keep "Not rated" last. */
private fun sortedCounts(
    entries: List<CountEntry>,
    notRatedLast: Boolean = false,
    label: (String) -> String = { it },
): List<Pair<String, Int>> = entries
    .sortedWith(
        compareBy<CountEntry> { if (notRatedLast && it.key == "Not rated") 1 else 0 }
            .thenByDescending { it.count }
            .thenBy { it.key },
    )
    .map { label(it.key) to it.count.toInt() }

private fun familyLabel(key: String): String = when (key) {
    "dci" -> "Digital (DCI)"
    "imax" -> "IMAX"
    "film" -> "Film"
    else -> key
}
