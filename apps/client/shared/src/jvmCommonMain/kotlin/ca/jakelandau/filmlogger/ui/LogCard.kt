package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uniffi.filmlogger_rs_ffi.Rating
import uniffi.filmlogger_rs_ffi.Venue
import uniffi.filmlogger_rs_ffi.WatchLog

// The log-card grammar shared by the Logs tab and a film page's History: one
// tier each for when/where, how it was presented, and the user's signals.

/** The venue in words, with no icon: the card labels it directly. */
fun venueLabel(venue: Venue): String = when (venue) {
    Venue.THEATRE -> "Theatre"
    Venue.HOME -> "Home"
}

/** A small pill for a short state or category label. */
@Composable
fun LogTag(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

/** When the viewing happened, in its own zone, and where. */
@Composable
fun LogContext(log: WatchLog) {
    val zone = log.timezone?.let { TimeUtils.zone(it) } ?: TimeUtils.systemZone()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            TimeUtils.logDate(log.watchedAt, zone),
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LogTag(venueLabel(log.venue))
    }
}

/** The stored presentation: family badge, summary, and flags. */
@Composable
fun LogFormatBlock(log: WatchLog) {
    val summary = if (log.formatSummary.isNotEmpty()) {
        log.formatSummary
    } else if (log.format == null) {
        "Format not recorded"
    } else {
        null
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FormatFamilyBadge(log.format)
            summary?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FormatFlagsRow(log.format)
    }
}

/** Free-form notes for the viewing, when present. */
@Composable
fun LogNotes(notes: String?) {
    val text = notes?.trim().orEmpty()
    if (text.isEmpty()) return
    Text(
        text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The reaction with a word, so the emoji is never the only signal. */
@Composable
fun LogRating(rating: Rating) {
    val up = rating == Rating.UP
    val label = if (up) "Liked" else "Disliked"
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (up) "👍" else "👎",
            fontSize = 18.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (up) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** The certification (or its not-rated placeholder) and the reaction. */
@Composable
fun LogSignals(log: WatchLog, selectedBoard: String) {
    val cert = log.certifications?.values?.firstOrNull { it.region == selectedBoard }?.rating
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CertificationBadge(selectedBoard, cert, height = 24.dp, compact = true)
        log.rating?.let { LogRating(it) }
    }
}
