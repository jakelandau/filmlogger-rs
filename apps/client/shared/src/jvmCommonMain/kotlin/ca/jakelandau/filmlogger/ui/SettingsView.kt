package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.jakelandau.filmlogger.platform
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.Logger
import uniffi.filmlogger_rs_ffi.LoggerException
import uniffi.filmlogger_rs_ffi.RatingBoard
import uniffi.filmlogger_rs_ffi.Settings
import uniffi.filmlogger_rs_ffi.UpdateChannel
import java.io.File

/**
 * App settings: the certification board shown in the list view, and
 * database export/import (the raw SQLite file).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsView(
    logger: Logger,
    boards: List<RatingBoard>,
    onSettingsChanged: () -> Unit,
    onImported: () -> Unit,
    onUpdateAvailable: (AvailableUpdate) -> Unit,
    onError: (String) -> Unit,
    onErrorCleared: () -> Unit,
) {
    val picker = rememberDatabaseFilePicker()
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<Settings?>(null) }
    var busy by remember { mutableStateOf(false) }
    var boardExpanded by remember { mutableStateOf(false) }
    var channelExpanded by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var updateBusy by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var ioStatus by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<ImportSource?>(null) }

    suspend fun loadSettings() {
        settings = try {
            withContext(Dispatchers.IO) { logger.settings() }
        } catch (e: LoggerException) {
            onError(e.userMessage("settings failed"))
            null
        }
    }

    LaunchedEffect(Unit) {
        loadSettings()
    }

    PlatformBackHandler(enabled = showLicenses) {
        showLicenses = false
    }

    fun exportDatabase() {
        onErrorCleared()
        busy = true
        ioStatus = null
        scope.launch {
            var file: File? = null
            try {
                val destination = picker.chooseExport() ?: return@launch
                file = File(
                    platform().cacheDirectory,
                    "film-logger-export-${java.util.UUID.randomUUID()}.db",
                )
                withContext(Dispatchers.IO) { logger.exportTo(file.absolutePath) }
                destination.write(file)
                ioStatus = "Exported database."
            } catch (e: Exception) {
                onError(e.userMessage("export failed"))
            } finally {
                file?.delete()
                busy = false
            }
        }
    }

    fun chooseImport() {
        onErrorCleared()
        ioStatus = null
        scope.launch {
            try {
                pendingImport = picker.chooseImport()
            } catch (e: Exception) {
                onError(e.userMessage("import failed"))
            }
        }
    }

    fun importFrom(source: ImportSource) {
        onErrorCleared()
        busy = true
        ioStatus = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { logger.importFrom(source.file.absolutePath) }
                ioStatus = "Imported database."
                loadSettings()
                onImported()
            } catch (e: Exception) {
                onError(e.userMessage("import failed"))
            } finally {
                source.close()
                busy = false
            }
        }
    }

    pendingImport?.let { source ->
        AlertDialog(
            onDismissRequest = {
                source.close()
                pendingImport = null
            },
            title = { Text("Import database") },
            text = { Text("Replace all current data?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    importFrom(source)
                }) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    source.close()
                    pendingImport = null
                }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLicenses) {
        LicensesPage(onBack = { showLicenses = false })
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
    ) {
        Text("Rating board", modifier = Modifier.headingSemantics(), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Choose the board shown beside each log.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        val board = settings?.selectedBoard
        val selectedName = board?.let { region ->
            boards.firstOrNull { it.region == region }?.name ?: region
        } ?: "Loading…"
        ExposedDropdownMenuBox(
            expanded = boardExpanded,
            onExpandedChange = {
                if (!busy && boards.isNotEmpty()) boardExpanded = !boardExpanded
            },
        ) {
            OutlinedTextField(
                value = selectedName,
                onValueChange = {},
                readOnly = true,
                label = { Text("Rating board") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = boardExpanded)
                },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = !busy)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = boardExpanded,
                onDismissRequest = { boardExpanded = false },
            ) {
                for (option in boards) {
                    DropdownMenuItem(
                        text = { Text(option.name, style = MaterialTheme.typography.bodyLarge) },
                        leadingIcon = { BoardFlagIcon(option.region) },
                        onClick = {
                            boardExpanded = false
                            if (option.region != board) {
                                onErrorCleared()
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            logger.setSelectedBoard(option.region)
                                        }
                                        onSettingsChanged()
                                        loadSettings()
                                    } catch (e: LoggerException) {
                                        onError(e.userMessage("board change failed"))
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))

        Text("Database", modifier = Modifier.headingSemantics(), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Export a copy of the database, or replace the current log with a backup.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { exportDatabase() },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Export database", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { chooseImport() },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Import database", style = MaterialTheme.typography.labelLarge)
        }
        ioStatus?.let {
            Spacer(Modifier.height(6.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))

        Text("Updates", modifier = Modifier.headingSemantics(), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        if (updateInstaller().management == UpdateManagement.FLATPAK) {
            Text(
                FLATPAK_UPDATE_GUIDANCE,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                "Choose which releases the built-in updater offers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            val channel = settings?.updateChannel ?: UpdateChannel.STABLE
            ExposedDropdownMenuBox(
                expanded = channelExpanded,
                onExpandedChange = {
                    if (!updateBusy && settings != null) channelExpanded = !channelExpanded
                },
            ) {
                OutlinedTextField(
                    value = updateChannelLabel(channel),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Update channel") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = channelExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(
                            ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = !updateBusy && settings != null,
                        )
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = channelExpanded,
                    onDismissRequest = { channelExpanded = false },
                ) {
                    for (option in listOf(UpdateChannel.STABLE, UpdateChannel.PRERELEASE)) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    updateChannelLabel(option),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            },
                            onClick = {
                                channelExpanded = false
                                if (option != channel) {
                                    onErrorCleared()
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                logger.setUpdateChannel(option)
                                            }
                                            onSettingsChanged()
                                            loadSettings()
                                        } catch (e: LoggerException) {
                                            onError(e.userMessage("update channel change failed"))
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Stable follows stable releases only. Pre-release also includes beta and " +
                    "release-candidate builds.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    onErrorCleared()
                    updateBusy = true
                    updateStatus = null
                    val selectedChannel = settings?.updateChannel ?: UpdateChannel.STABLE
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { updateInstaller().checkForUpdate(selectedChannel) }
                                .getOrElse {
                                    UpdateAvailability.Unavailable(
                                        it.userMessage("Update check failed"),
                                    )
                                }
                        }
                        updateBusy = false
                        when (result) {
                            is UpdateAvailability.Available -> onUpdateAvailable(result.update)
                            is UpdateAvailability.UpToDate ->
                                updateStatus = "FilmLogger is up to date (v${result.version})."
                            is UpdateAvailability.Unavailable ->
                                updateStatus = result.message
                        }
                    }
                },
                enabled = !updateBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (updateBusy) "Checking…" else "Check for Updates",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            updateStatus?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("TMDB", modifier = Modifier.headingSemantics(), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(Modifier.padding(16.dp)) {
                AsyncImage(
                    model = assetUrl("tmdb-logo.svg"),
                    contentDescription = "The Movie Database (TMDB)",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(220.dp)
                        .height(18.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    TMDB_ATTRIBUTION,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { platform().openUrl("https://www.themoviedb.org/") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        "themoviedb.org",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showLicenses = true },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Licenses & credits", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Third-party libraries and assets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "›",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The user-facing label for the updater's release channel. */
private fun updateChannelLabel(channel: UpdateChannel): String = when (channel) {
    UpdateChannel.PRERELEASE -> "Pre-release"
    UpdateChannel.STABLE -> "Stable"
}

@Composable
private fun LicensesPage(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
    ) {
        TextButton(onClick = onBack) {
            Text("← Settings", style = MaterialTheme.typography.labelLarge)
        }
        Text(
            "Licenses & credits",
            modifier = Modifier.headingSemantics(),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "FilmLogger is built with these third-party libraries. " +
                "Transitive dependencies retain their own licenses.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))

        for (group in CREDIT_GROUPS) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(group.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    group.items.forEachIndexed { index, credit ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        Text(credit.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            credit.license,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}
