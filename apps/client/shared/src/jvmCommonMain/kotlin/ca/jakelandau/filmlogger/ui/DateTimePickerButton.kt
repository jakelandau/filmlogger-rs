package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A button that edits the `yyyy-MM-dd HH:mm` wall-clock input in [timezone].
 *
 * Android keeps its native date and time dialogs; desktop uses Material 3
 * pickers. Both write back the same edit-string format.
 */
@Composable
expect fun DateTimePickerButton(
    value: String,
    timezone: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
)
