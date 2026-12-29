package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import uniffi.filmlogger_rs_ffi.Rating
import uniffi.filmlogger_rs_ffi.Venue
import uniffi.filmlogger_rs_ffi.WatchLog

// Density-independent spacing keeps the card rhythm stable across devices.
private val CardPadding = 16.dp
private val PosterGap = 16.dp
private val InlineGap = 6.dp

/** The log list: every recorded viewing, filterable and sortable. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogsView(
    logs: List<WatchLog>,
    selectedBoard: String,
    onEdit: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    if (logs.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("No films logged yet", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onAdd) { Text("Add your first film") }
        }
        return
    }

    var text by rememberSaveable { mutableStateOf("") }
    var venue by rememberSaveable(stateSaver = NullableVenueSaver) {
        mutableStateOf<Venue?>(null)
    }
    var year by rememberSaveable(stateSaver = NullableIntSaver) {
        mutableStateOf<Int?>(null)
    }
    var rating by rememberSaveable(stateSaver = NullableRatingSaver) {
        mutableStateOf<Rating?>(null)
    }
    var sort by rememberSaveable(stateSaver = LogSortSaver) {
        mutableStateOf(LogSort.RECENT)
    }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    val filtersActive = venue != null || year != null || rating != null

    val years = logs.map { utcYear(it) }.distinct().sortedDescending()
    val visible = filterLogs(logs, text, venue, year, rating, sort)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Search logs") },
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { filtersExpanded = !filtersExpanded }) {
                    Icon(
                        imageVector = AppIcons.Filter,
                        contentDescription = if (filtersExpanded) "Hide filters" else "Show filters",
                        tint = if (filtersActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (filtersExpanded) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = venue == null, onClick = { venue = null }, label = { Text("All venues") })
                    FilterChip(selected = venue == Venue.THEATRE, onClick = { venue = Venue.THEATRE }, label = { Text("Theatre") })
                    FilterChip(selected = venue == Venue.HOME, onClick = { venue = Venue.HOME }, label = { Text("Home") })
                    FilterChip(selected = rating == null, onClick = { rating = null }, label = { Text("Any rating") })
                    FilterChip(selected = rating == Rating.UP, onClick = { rating = Rating.UP }, label = { Text("👍 Up") })
                    FilterChip(selected = rating == Rating.DOWN, onClick = { rating = Rating.DOWN }, label = { Text("👎 Down") })
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OptionField(
                    "Year",
                    year?.toString() ?: "all",
                    listOf("all" to "All years") + years.map { it.toString() to it.toString() },
                    Modifier.weight(1f),
                ) { key -> year = key.toIntOrNull() }
                OptionField(
                    "Sort",
                    when (sort) {
                        LogSort.RECENT -> "recent"
                        LogSort.OLDEST -> "oldest"
                        LogSort.TITLE -> "title"
                        LogSort.RATING -> "rating"
                    },
                    listOf("recent" to "Most recent", "oldest" to "Oldest first", "title" to "Title", "rating" to "Rating"),
                    Modifier.weight(1f),
                ) { key ->
                    sort = when (key) {
                        "oldest" -> LogSort.OLDEST
                        "title" -> LogSort.TITLE
                        "rating" -> LogSort.RATING
                        else -> LogSort.RECENT
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            Text(
                "No viewings match these filters.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = if (maxWidth >= CompactWidth) 2 else 1
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
            ) {
                items(visible, key = { it.id }) { log ->
                    LogRow(
                        log,
                        selectedBoard,
                        onEdit = { onEdit(log.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogRow(
    log: WatchLog,
    selectedBoard: String,
    onEdit: () -> Unit,
) {
    val title = buildAnnotatedString {
        append(log.title)
        log.releaseYear?.let { year ->
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                append(" ($year)")
            }
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.fillMaxWidth().padding(CardPadding)) {
            Row(verticalAlignment = Alignment.Top) {
                val poster = posterUrl(log.posterPath)
                if (poster != null) {
                    AsyncImage(
                        model = poster,
                        contentDescription = null,
                        modifier = Modifier
                            .width(56.dp)
                            .height(84.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(84.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface),
                    )
                }
                Spacer(Modifier.width(PosterGap))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(InlineGap),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (log.rewatch) LogTag("Rewatch")
                    }
                    LogContext(log)
                    LogFormatBlock(log)
                    LogNotes(log.notes)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LogSignals(log, selectedBoard)
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = onEdit,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("Edit", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
