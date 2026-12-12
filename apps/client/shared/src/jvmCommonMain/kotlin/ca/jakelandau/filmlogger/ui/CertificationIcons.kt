package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

// Official rating symbols bundled from Wikimedia Commons. Boards without an
// official symbol for a value render text only; flags remain the board-level
// icon in Settings. The assets are shared resources extracted to a file URL by
// `assetUrl`, so the same code runs on Android and desktop.
fun boardFlagUrl(region: String): String =
    assetUrl("cert-icons/flags/${region.lowercase()}.svg")

fun certificationIconUrl(region: String, rating: String): String? {
    val file = OFFICIAL_RATING_ICONS[region.uppercase()]
        ?.get(rating.trim().uppercase())
        ?: return null
    return assetUrl("cert-icons/official/$file")
}

@Composable
private fun AssetIcon(url: String, height: Dp) {
    // The SVG aspect is unknown until it decodes; start at 2:1 (the widest
    // common board, e.g. MPA PG-13 at 1.97:1) and correct after decode so the
    // image box hugs the symbol instead of padding it with empty space.
    var aspect by remember(url) { mutableStateOf(2f) }
    AsyncImage(
        model = url,
        contentDescription = null,
        modifier = Modifier.height(height).width(height * aspect),
        onState = { state ->
            if (state is AsyncImagePainter.State.Success) {
                val size = state.painter.intrinsicSize
                if (size.height > 0f) {
                    aspect = size.width / size.height
                }
            }
        },
    )
}

@Composable
fun BoardFlagIcon(region: String) {
    AsyncImage(
        model = boardFlagUrl(region),
        contentDescription = null,
        modifier = Modifier.size(18.dp),
    )
}

/**
 * The board symbol, its text fallback when no symbol is bundled, or the
 * "not rated" placeholder when the board has no certification at all, each
 * followed by the board's region code; log rows and the film page share these
 * rules. `compact` is the log-card size; one description covers symbol and code.
 */
@Composable
fun CertificationBadge(region: String, rating: String?, height: Dp = 34.dp, compact: Boolean = false) {
    val iconUrl = rating?.let { certificationIconUrl(region, it) }
    val text = if (rating == null) "Not rated" else "Rated $rating"
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = "$text ($region)" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(if (compact) 4.dp else 6.dp))
                .background(Color.White.copy(alpha = 0.18f))
                .padding(
                    horizontal = if (compact) 4.dp else 6.dp,
                    vertical = if (compact) 1.dp else 2.dp,
                ),
        ) {
            when {
                rating == null -> AssetIcon(
                    // Authored placeholder, not board artwork: a dashed "NR"
                    // mark, so a blank spot never reads as a bug.
                    assetUrl("cert-icons/not_rated.svg"),
                    height,
                )
                iconUrl != null -> AssetIcon(iconUrl, height)
                else -> Text(
                    rating,
                    style = if (compact) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.bodyLarge
                    },
                    color = Color.White,
                )
            }
        }
        Text(
            region,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
