package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Marks a section title for screen-reader heading navigation. */
fun Modifier.headingSemantics(): Modifier = semantics { heading() }

/**
 * A labelled dropdown selector backed by `options` of `(key, label)` pairs.
 * Selecting an option reports its key.
 */
@Composable
fun OptionField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == value }?.second ?: value
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { expanded = true }
                .semantics { role = Role.Button }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = current,
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "▾",
                modifier = Modifier.padding(horizontal = 14.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            for ((key, text) in options) {
                DropdownMenuItem(
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        expanded = false
                        if (key != value) onSelect(key)
                    },
                )
            }
        }
    }
}

/**
 * A labelled dropdown selector with non-selectable section headers. `groups`
 * holds `(group label, options)` in display order, and each option is a
 * `(key, label)` pair.
 */
@Composable
fun GroupedOptionField(
    label: String,
    value: String,
    groups: List<Pair<String, List<Pair<String, String>>>>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = groups.asSequence()
        .flatMap { it.second.asSequence() }
        .firstOrNull { it.first == value }
        ?.second
        ?: value
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { expanded = true }
                .semantics { role = Role.Button }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = current,
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "▾",
                modifier = Modifier.padding(horizontal = 14.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            for ((groupLabel, options) in groups) {
                Text(
                    groupLabel,
                    modifier = Modifier
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
                        .semantics { heading() },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                for ((key, text) in options) {
                    DropdownMenuItem(
                        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
                        onClick = {
                            expanded = false
                            if (key != value) onSelect(key)
                        },
                    )
                }
            }
        }
    }
}


