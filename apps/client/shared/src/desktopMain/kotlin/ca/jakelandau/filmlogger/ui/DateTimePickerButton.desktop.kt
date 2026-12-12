package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun DateTimePickerButton(
    value: String,
    timezone: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    val zone = TimeUtils.zone(timezone)
    val start = TimeUtils.parseLocalInput(value) ?: LocalDateTime.now(zone)
    var stage by remember { mutableStateOf(PickerStage.NONE) }
    var pickedDate by remember { mutableStateOf(start.toLocalDate()) }

    OutlinedButton(
        onClick = { stage = PickerStage.DATE },
        modifier = modifier,
    ) {
        Text(
            value.ifEmpty { "Select date and time" },
            style = MaterialTheme.typography.bodyLarge,
        )
    }

    when (stage) {
        PickerStage.NONE -> Unit

        PickerStage.DATE -> {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = start.toLocalDate()
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { stage = PickerStage.NONE },
                confirmButton = {
                    TextButton(
                        onClick = {
                            state.selectedDateMillis?.let { millis ->
                                pickedDate = Instant.ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                            }
                            stage = PickerStage.TIME
                        },
                    ) { Text("Next") }
                },
                dismissButton = {
                    TextButton(onClick = { stage = PickerStage.NONE }) { Text("Cancel") }
                },
            ) {
                DatePicker(state = state)
            }
        }

        PickerStage.TIME -> {
            val state = rememberTimePickerState(
                initialHour = start.hour,
                initialMinute = start.minute,
                is24Hour = true,
            )
            AlertDialog(
                onDismissRequest = { stage = PickerStage.NONE },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onChange(
                                TimeUtils.formatLocalInput(
                                    LocalDateTime.of(
                                        pickedDate,
                                        LocalTime.of(state.hour, state.minute),
                                    ),
                                ),
                            )
                            stage = PickerStage.NONE
                        },
                    ) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = { stage = PickerStage.NONE }) { Text("Cancel") }
                },
                text = {
                    Column(Modifier.padding(horizontal = 4.dp)) {
                        TimePicker(state = state)
                    }
                },
            )
        }
    }
}

private enum class PickerStage { NONE, DATE, TIME }
