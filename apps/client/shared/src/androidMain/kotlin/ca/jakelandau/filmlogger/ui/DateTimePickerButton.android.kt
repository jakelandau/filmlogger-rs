package ca.jakelandau.filmlogger.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDateTime

@Composable
actual fun DateTimePickerButton(
    value: String,
    timezone: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val zone = TimeUtils.zone(timezone)
    val start = TimeUtils.parseLocalInput(value) ?: LocalDateTime.now(zone)
    OutlinedButton(
        onClick = {
            DatePickerDialog(
                context,
                { _, year, month, day ->
                    TimePickerDialog(
                        context,
                        { _, hour, minute ->
                            onChange(
                                TimeUtils.formatLocalInput(
                                    LocalDateTime.of(year, month + 1, day, hour, minute),
                                )
                            )
                        },
                        start.hour,
                        start.minute,
                        DateFormat.is24HourFormat(context),
                    ).show()
                },
                start.year,
                start.monthValue - 1,
                start.dayOfMonth,
            ).show()
        },
        modifier = modifier,
    ) {
        Text(
            value.ifEmpty { "Select date and time" },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
