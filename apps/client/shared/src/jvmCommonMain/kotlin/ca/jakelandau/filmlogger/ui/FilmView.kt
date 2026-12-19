package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.CastMember
import uniffi.filmlogger_rs_ffi.Certifications
import uniffi.filmlogger_rs_ffi.FilmMetadata
import uniffi.filmlogger_rs_ffi.FilmPage
import uniffi.filmlogger_rs_ffi.Logger
import uniffi.filmlogger_rs_ffi.LoggerException

/** One film's page: metadata, user state, statistics, and history. */
@Composable
fun FilmView(
    logger: Logger,
    page: FilmPage?,
    selectedBoard: String,
    onReload: () -> Unit,
    onLogAnother: (FilmMetadata) -> Unit,
    onChanged: () -> Unit,
    onError: (String) -> Unit,
    onErrorCleared: () -> Unit,
) {
    if (page == null) {
        Text("Loading…", modifier = Modifier.padding(16.dp))
        return
    }
    val film = page.film
    val scope = rememberCoroutineScope()

    fun mutate(action: suspend () -> Unit) {
        onErrorCleared()
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                onChanged()
                onReload()
            } catch (e: LoggerException) {
                onError(e.userMessage("action failed"))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Row {
                    val poster = posterUrl(film.posterPath)
                    if (poster != null) {
                        AsyncImage(
                            model = poster,
                            contentDescription = null,
                            modifier = Modifier
                                .width(112.dp)
                                .height(168.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        val year = film.releaseYear
                        Text(
                            film.title,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        val meta = buildList {
                            year?.let { add("$it") }
                            film.runtimeMinutes?.let { add("$it min") }
                            if (film.genres.isNotEmpty()) add(film.genres.joinToString { it.name })
                        }
                        if (meta.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                meta.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        CertificationLine(film.certifications, selectedBoard)
                    }
                }
                Spacer(Modifier.height(16.dp))
                val seen = page.stats.viewings > 0u
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (seen) {
                        OutlinedButton(
                            onClick = {
                                mutate { logger.setFavorite(film.filmId, !film.favorite) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            Text(
                                if (film.favorite) "★ Favorite" else "☆ Favorite",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                mutate {
                                    logger.setWatchlisted(film.filmId, !film.watchlisted)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            Text(
                                if (film.watchlisted) {
                                    "Remove from Bucket List"
                                } else {
                                    "Add to Bucket List"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    Button(
                        onClick = { onLogAnother(film) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Text(
                            if (seen) "Log another viewing" else "Log a viewing",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                film.tagline?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                film.overview?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                film.collection?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Collection: ${it.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (film.cast.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Cast",
                        modifier = Modifier.headingSemantics(),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(film.cast.take(10)) { member -> CastCard(member) }
                    }
                }

                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { mutate { logger.refreshFilm(film.filmId) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Refresh metadata", style = MaterialTheme.typography.labelLarge) }
                Spacer(Modifier.height(18.dp))
                val stats = page.stats
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Viewings",
                            modifier = Modifier.headingSemantics(),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${stats.viewings.toInt()} total · ${stats.theatre.toInt()} theatre · " +
                                "${stats.home.toInt()} home",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val bounds = buildList {
                            stats.firstWatchedAt?.let { add("First ${TimeUtils.display(it)}") }
                            stats.lastWatchedAt?.let { add("Last ${TimeUtils.display(it)}") }
                        }
                        if (bounds.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                bounds.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (stats.formats.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stats.formats.joinToString(" · ") { "${it.key} × ${it.count.toInt()}" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("History", modifier = Modifier.headingSemantics(), style = MaterialTheme.typography.titleLarge)
            }
        }

        items(page.logs) { log ->
            val zone = log.timezone?.let { TimeUtils.zone(it) } ?: TimeUtils.systemZone()
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            TimeUtils.logDate(log.watchedAt, zone),
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        LogTag(venueLabel(log.venue))
                        if (log.rewatch) LogTag("Rewatch")
                    }
                    LogFormatBlock(log)
                    LogNotes(log.notes)
                    log.rating?.let { LogRating(it) }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun CertificationLine(certs: Certifications?, region: String) {
    val value = certs?.values?.firstOrNull { it.region == region }
    Spacer(Modifier.height(6.dp))
    CertificationBadge(value?.region ?: region, value?.rating)
}

@Composable
private fun CastCard(member: CastMember) {
    Surface(
        modifier = Modifier.width(104.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column {
            val photo = profileUrl(member.profilePath)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (photo != null) {
                    AsyncImage(
                        model = photo,
                        contentDescription = member.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        member.name.take(1).ifBlank { "?" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.padding(8.dp)) {
                Text(
                    member.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                member.character?.takeIf { it.isNotBlank() }?.let { character ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        character,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A full TMDB profile URL, or null when the path is unknown. */
private fun profileUrl(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let {
    if (it.startsWith("http")) it else "https://image.tmdb.org/t/p/w185$it"
}
