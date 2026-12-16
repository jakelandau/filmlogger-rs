package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uniffi.filmlogger_rs_ffi.Format
import uniffi.filmlogger_rs_ffi.formatBadge

/**
 * The short badge shown before the format summary: projection family for
 * theatre, home-medium category for home. `null` when no format is stored.
 */
fun formatFamily(format: Format?): String? = formatBadge(format)

/** A prominent format-category badge shown before the format summary. */
@Composable
fun FormatFamilyBadge(format: Format?) {
    val family = remember(format) { formatFamily(format) } ?: return
    val background = when (family) {
        "IMAX" -> Color(0xFF243642)
        "DCI" -> Color(0xFF1F3B31)
        "FILM" -> Color(0xFF4A2A16)
        "DISC" -> Color(0xFF2E2A4A)
        "TAPE" -> Color(0xFF4A2A2E)
        "DIGITAL" -> Color(0xFF17343A)
        "BROADCAST" -> Color(0xFF4A3A1A)
        "TELECINE" -> Color(0xFF3A3A3A)
        else -> Color(0xFF35254A)
    }
    val foreground = when (family) {
        "IMAX" -> Color(0xFF8FC4E8)
        "DCI" -> Color(0xFF8FE3C0)
        "FILM" -> Color(0xFFFFB27A)
        "DISC" -> Color(0xFFB8C0FF)
        "TAPE" -> Color(0xFFF4A6B8)
        "DIGITAL" -> Color(0xFF7FD7E8)
        "BROADCAST" -> Color(0xFFFFD48A)
        "TELECINE" -> Color(0xFFD0D0D0)
        else -> Color(0xFFD9B8FF)
    }
    Text(
        family,
        modifier = Modifier
            .background(background, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall,
        color = foreground,
        fontWeight = FontWeight.Bold,
    )
}
