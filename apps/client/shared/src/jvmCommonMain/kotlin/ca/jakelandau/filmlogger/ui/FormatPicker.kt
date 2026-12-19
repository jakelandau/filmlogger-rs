package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uniffi.filmlogger_rs_ffi.Format
import uniffi.filmlogger_rs_ffi.FormatCatalog
import uniffi.filmlogger_rs_ffi.FormatGroup
import uniffi.filmlogger_rs_ffi.FormatLegality
import uniffi.filmlogger_rs_ffi.FormatOption
import uniffi.filmlogger_rs_ffi.FormatParts
import uniffi.filmlogger_rs_ffi.HomeMediumOption
import uniffi.filmlogger_rs_ffi.Venue
import uniffi.filmlogger_rs_ffi.formatFromParts
import uniffi.filmlogger_rs_ffi.formatParts

private fun options(group: FormatGroup?): List<Pair<String, String>> =
    group?.options?.map { it.key to it.label } ?: emptyList()

/**
 * Appends the catalog's Custom escape hatch, showing a stored custom id when
 * one is selected.
 */
private fun withCustomOption(
    options: List<Pair<String, String>>,
    key: String,
    custom: String,
): List<Pair<String, String>> {
    val builtIns = options.filter { it.first != "custom" }
    val label = if (key == "custom" && custom.isNotBlank()) custom else "Custom…"
    return builtIns + ("custom" to label)
}

/**
 * Group the home release mediums for the grouped dropdown, including the
 * Custom escape hatch for legacy or unlisted media.
 */
internal fun groupedMediumOptions(
    mediums: List<HomeMediumOption>,
    groups: List<FormatOption>,
    selectedKey: String,
    selectedCustom: String,
): List<Pair<String, List<Pair<String, String>>>> = buildList {
    for (group in groups) {
        val options = mediums.filter { it.group == group.key }.map { it.key to it.label }
        if (options.isNotEmpty()) add(group.label to options)
    }
    val customLabel = if (selectedKey == "custom" && selectedCustom.isNotBlank()) {
        selectedCustom
    } else {
        "Custom…"
    }
    add("Custom" to listOf("custom" to customLabel))
}

/** Give blank custom fields a visible, non-empty stored id. */
private fun withCustomDefaults(parts: FormatParts, venue: Venue): FormatParts = when (venue) {
    Venue.HOME -> if (parts.medium == "custom" && parts.mediumCustom.isBlank()) {
        parts.copy(mediumCustom = "Custom")
    } else {
        parts
    }
    Venue.THEATRE -> parts.copy(
        technologyCustom = if (parts.technology == "custom" && parts.technologyCustom.isBlank()) {
            "Custom"
        } else {
            parts.technologyCustom
        },
        screenCustom = if (parts.screen == "custom" && parts.screenCustom.isBlank()) {
            "Custom"
        } else {
            parts.screenCustom
        },
    )
}

private fun legalityOf(catalog: FormatCatalog, parts: FormatParts): FormatLegality? =
    catalog.legal.firstOrNull {
        it.family == parts.family && it.technology == parts.technology && it.screen == parts.screen
    }

/** Clamp the presentation flags to those the selected combination allows. */
private fun normalizeFlags(
    parts: FormatParts,
    catalog: FormatCatalog,
    venue: Venue,
): FormatParts {
    val allowedFlags: List<String>
    val forcedFlags: List<String>
    if (venue == Venue.HOME) {
        val entry = catalog.homeLegal.firstOrNull { it.medium == parts.medium }
        allowedFlags = entry?.allowedFlags ?: emptyList()
        forcedFlags = entry?.forcedFlags ?: emptyList()
    } else {
        val entry = legalityOf(catalog, parts)
        allowedFlags = entry?.allowedFlags ?: emptyList()
        forcedFlags = entry?.forcedFlags ?: emptyList()
    }
    fun resolve(forced: Boolean, allowed: Boolean, on: Boolean): Boolean =
        if (forced) true else allowed && on
    return parts.copy(
        threeD = resolve(
            forcedFlags.contains("three_d"),
            allowedFlags.contains("three_d"),
            parts.threeD,
        ),
        hfr = resolve(
            forcedFlags.contains("hfr"),
            allowedFlags.contains("hfr"),
            parts.hfr,
        ),
        dbox = resolve(
            forcedFlags.contains("dbox"),
            allowedFlags.contains("dbox"),
            parts.dbox,
        ),
    )
}

/** The normalized default format for a venue when no usable format is stored. */
internal fun defaultFormatFor(catalog: FormatCatalog, venue: Venue): Format {
    val parts = normalizeFlags(formatParts(null, venue), catalog, venue)
    return formatFromParts(parts, venue)
}

/**
 * A catalog-driven viewing-format selector: family → technology → auditorium
 * for theatre, and a release medium for home. Legality (which auditoria a
 * family runs in, which flags a combination may or must carry) comes from the
 * Rust-generated catalog.
 */
@Composable
fun FormatPicker(
    catalog: FormatCatalog,
    venue: Venue,
    initial: Format?,
    onFormat: (Format) -> Unit,
) {
    var parts by remember(initial, venue) {
        mutableStateOf(normalizeFlags(formatParts(initial, venue), catalog, venue))
    }
    var lastReported by remember(initial, venue) {
        mutableStateOf(formatFromParts(formatParts(initial, venue), venue))
    }

    fun update(next: FormatParts) {
        val normalized = normalizeFlags(next, catalog, venue)
        parts = normalized
        val built = formatFromParts(withCustomDefaults(normalized, venue), venue)
        if (built != lastReported) {
            lastReported = built
            onFormat(built)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (venue == Venue.HOME) {
            GroupedOptionField(
                "Release medium",
                parts.medium,
                groupedMediumOptions(
                    catalog.mediums,
                    catalog.mediumGroups,
                    parts.medium,
                    parts.mediumCustom,
                ),
            ) { key ->
                update(
                    parts.copy(
                        medium = key,
                        mediumCustom = if (key == "custom") {
                            parts.mediumCustom.ifBlank { "Custom" }
                        } else {
                            ""
                        },
                    ),
                )
            }
            if (parts.medium == "custom") {
                OutlinedTextField(
                    value = parts.mediumCustom,
                    onValueChange = { update(parts.copy(mediumCustom = it)) },
                    label = { Text("Custom medium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
            }
            val entry = catalog.homeLegal.firstOrNull { it.medium == parts.medium }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry == null) {
                    Text("no presentation options")
                } else {
                    catalog.flagLabels.forEach { flag ->
                        val allowed = entry.allowedFlags.contains(flag.key)
                        val forced = entry.forcedFlags.contains(flag.key)
                        if (allowed) {
                            val checked = when (flag.key) {
                                "three_d" -> parts.threeD
                                "hfr" -> parts.hfr
                                else -> parts.dbox
                            }
                            Checkbox(
                                checked = checked,
                                enabled = !forced,
                                onCheckedChange = { on ->
                                    update(
                                        when (flag.key) {
                                            "three_d" -> parts.copy(threeD = on)
                                            "hfr" -> parts.copy(hfr = on)
                                            else -> parts.copy(dbox = on)
                                        },
                                    )
                                },
                            )
                            Text(flag.label, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        } else {
            val screens = catalog.screens.firstOrNull { it.key == parts.family }
            OptionField(
                "Projection family",
                parts.family,
                catalog.families.map { it.key to it.label },
            ) { key ->
                val nextTech = options(catalog.technologies.firstOrNull { it.key == key }).firstOrNull()?.first ?: ""
                val nextScreen = options(catalog.screens.firstOrNull { it.key == key }).firstOrNull()?.first ?: ""
                update(
                    parts.copy(
                        family = key,
                        technology = nextTech,
                        technologyCustom = "",
                        screen = nextScreen,
                        screenCustom = "",
                        threeD = false,
                        hfr = false,
                        dbox = false,
                    ),
                )
            }
            OptionField(
                "Technology",
                parts.technology,
                withCustomOption(
                    catalog.technologies.firstOrNull { it.key == parts.family }?.options?.map { it.key to it.label }
                        ?: emptyList(),
                    parts.technology,
                    parts.technologyCustom,
                ),
            ) { key ->
                update(
                    parts.copy(
                        technology = key,
                        technologyCustom = if (key == "custom") {
                            parts.technologyCustom.ifBlank { "Custom" }
                        } else {
                            ""
                        },
                    ),
                )
            }
            if (parts.technology == "custom") {
                OutlinedTextField(
                    value = parts.technologyCustom,
                    onValueChange = { update(parts.copy(technologyCustom = it)) },
                    label = { Text("Custom technology") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
            }
            OptionField(
                "Auditorium",
                parts.screen,
                withCustomOption(options(screens), parts.screen, parts.screenCustom),
            ) { key ->
                update(
                    parts.copy(
                        screen = key,
                        screenCustom = if (key == "custom") {
                            parts.screenCustom.ifBlank { "Custom" }
                        } else {
                            ""
                        },
                    ),
                )
            }
            if (parts.screen == "custom") {
                OutlinedTextField(
                    value = parts.screenCustom,
                    onValueChange = { update(parts.copy(screenCustom = it)) },
                    label = { Text("Custom auditorium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
            }
            val entry = legalityOf(catalog, parts)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry == null) {
                    Text("no presentation options")
                } else {
                    catalog.flagLabels.forEach { flag ->
                        val allowed = entry.allowedFlags.contains(flag.key)
                        val forced = entry.forcedFlags.contains(flag.key)
                        if (allowed) {
                            val checked = when (flag.key) {
                                "three_d" -> parts.threeD
                                "hfr" -> parts.hfr
                                else -> parts.dbox
                            }
                            Checkbox(
                                checked = checked,
                                enabled = !forced,
                                onCheckedChange = { on ->
                                    update(
                                        when (flag.key) {
                                            "three_d" -> parts.copy(threeD = on)
                                            "hfr" -> parts.copy(hfr = on)
                                            else -> parts.copy(dbox = on)
                                        },
                                    )
                                },
                            )
                            Text(flag.label, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
