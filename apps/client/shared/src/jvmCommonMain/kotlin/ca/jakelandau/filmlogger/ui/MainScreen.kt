package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ca.jakelandau.filmlogger.platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.Collection
import uniffi.filmlogger_rs_ffi.FilmListEntry
import uniffi.filmlogger_rs_ffi.FilmMetadata
import uniffi.filmlogger_rs_ffi.FilmPage
import uniffi.filmlogger_rs_ffi.FormatCatalog
import uniffi.filmlogger_rs_ffi.Logger
import uniffi.filmlogger_rs_ffi.RatingBoard
import uniffi.filmlogger_rs_ffi.Stats
import uniffi.filmlogger_rs_ffi.UpdateChannel
import uniffi.filmlogger_rs_ffi.WatchLog
import uniffi.filmlogger_rs_ffi.filmIdFromKey
import uniffi.filmlogger_rs_ffi.filmKeyOf

private const val TABS_LOGS = 0
private const val TABS_FILMS = 1
private const val TABS_ADD = 2
private const val TABS_STATS = 3
private const val TABS_SETTINGS = 4

/** Material 3 compact/medium breakpoint for the responsive shell. */
internal val CompactWidth = 600.dp

private data class MainNavItem(val tab: Int, val label: String, val icon: ImageVector)

private val NullableLongSaver = Saver<Long?, Long>(
    save = { it ?: -1L },
    restore = { if (it < 0L) null else it },
)

private val NullableStringSaver = Saver<String?, String>(
    save = { it.orEmpty() },
    restore = { it.ifEmpty { null } },
)

private val MainNavItems = listOf(
    MainNavItem(TABS_LOGS, "Logs", AppIcons.NavList),
    MainNavItem(TABS_FILMS, "Films", AppIcons.FilmStrip),
    MainNavItem(TABS_STATS, "Stats", AppIcons.Info),
    MainNavItem(TABS_SETTINGS, "Settings", AppIcons.Settings),
)

/** The whole app: logger lifetime, bottom navigation, and the active view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val scope = rememberCoroutineScope()
    val tabStateHolder = rememberSaveableStateHolder()
    val collectionCache = remember { mutableStateMapOf<Long, Collection>() }
    var logger by remember { mutableStateOf<Logger?>(null) }
    var catalog by remember { mutableStateOf<FormatCatalog?>(null) }
    var logs by remember { mutableStateOf<List<WatchLog>>(emptyList()) }
    var films by remember { mutableStateOf<List<FilmListEntry>>(emptyList()) }
    var stats by remember { mutableStateOf<Stats?>(null) }
    var board by remember { mutableStateOf("US") }
    var updateChannel by remember { mutableStateOf(UpdateChannel.STABLE) }
    var boards by remember { mutableStateOf<List<RatingBoard>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var skippedLogs by remember { mutableStateOf(0) }
    var tab by rememberSaveable { mutableStateOf(TABS_LOGS) }
    var editingId by rememberSaveable(stateSaver = NullableLongSaver) {
        mutableStateOf<Long?>(null)
    }
    var filmId by rememberSaveable(stateSaver = NullableStringSaver) {
        mutableStateOf<String?>(null)
    }
    var filmPage by remember { mutableStateOf<FilmPage?>(null) }
    var preselected by remember { mutableStateOf<FilmMetadata?>(null) }
    // Bumped when the database is replaced by an import, so per-tab caches
    // (resolved collections) are rebuilt from the new data.
    var dataEpoch by remember { mutableStateOf(0) }
    var pendingUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
    var updateInstalling by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var updateDone by remember { mutableStateOf<String?>(null) }

    suspend fun refresh(l: Logger): UpdateChannel {
        val snapshot = withContext(Dispatchers.IO) { l.snapshot() }
        logs = snapshot.logs
        films = snapshot.films
        stats = snapshot.stats
        skippedLogs = snapshot.skippedLogs.toInt()
        board = snapshot.settings.selectedBoard
        updateChannel = snapshot.settings.updateChannel
        boards = snapshot.ratingBoards
        return snapshot.settings.updateChannel
    }

    fun refresh() {
        val l = logger ?: return
        status = null
        scope.launch {
            try {
                refresh(l)
            } catch (t: Throwable) {
                status = t.userMessage("Couldn't refresh the library.")
            }
        }
    }

    fun openFilm(key: String) {
        val l = logger ?: return
        filmId = key
        filmPage = null
        status = null
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) { l.filmPage(filmIdFromKey(key)) }
                if (filmId == key) filmPage = page
            } catch (t: Throwable) {
                status = t.userMessage("Couldn't open the film.")
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            val opened = withContext(Dispatchers.IO) { Logger.open(platform().databasePath) }
            val loadedCatalog = withContext(Dispatchers.IO) { opened.formatCatalog() }
            logger = opened
            catalog = loadedCatalog
            val channel = refresh(opened)
            // Restore an open film page after process recreation.
            filmId?.let { openFilm(it) }
            // The startup check only looks for a newer release; installing
            // waits for the user to confirm in the update dialog. Flatpak
            // installs update through their remote instead.
            if (updateInstaller().management == UpdateManagement.BUILT_IN) {
                val availability = withContext(Dispatchers.IO) {
                    runCatching { updateInstaller().checkForUpdate(channel) }.getOrNull()
                }
                if (availability is UpdateAvailability.Available) {
                    pendingUpdate = availability.update
                }
            }
        } catch (t: Throwable) {
            // `LoggerException` carries the domain error; anything else (a
            // JNA `UnsatisfiedLinkError`, a Rust panic surfaced as
            // `InternalException`, …) would otherwise vanish with the
            // `logger` still `null`.
            System.err.println("FilmLogger: failed to open logger: $t")
            status = t.userMessage("Couldn't open FilmLogger.")
        }
    }

    val l = logger
    val cat = catalog
    val editingLog = editingId?.let { id -> logs.firstOrNull { it.id == id } }

    val screenTitle = when {
        l == null || cat == null -> "FilmLogger"
        editingLog != null -> "Edit viewing"
        filmId != null -> "Film"
        tab == TABS_ADD -> "Add film"
        tab == TABS_LOGS -> "FilmLogger"
        tab == TABS_FILMS -> "Films"
        tab == TABS_STATS -> "Stats"
        else -> "Settings"
    }
    val showBack = editingLog != null || filmId != null || tab == TABS_ADD
    val showBottomBar = editingLog == null && filmId == null && tab != TABS_ADD

    fun selectTab(next: Int) {
        if (tab != next) status = null
        tab = next
        editingId = null
        filmId = null
        filmPage = null
        preselected = null
    }

    fun goBack() {
        status = null
        when {
            editingLog != null -> editingId = null
            filmId != null -> {
                filmId = null
                filmPage = null
            }
            tab != TABS_LOGS -> selectTab(TABS_LOGS)
        }
    }

    fun installPendingUpdate(update: AvailableUpdate) {
        if (updateInstalling) return
        updateInstalling = true
        updateError = null
        updateDone = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { updateInstaller().installUpdate(update) }
            }
            updateInstalling = false
            result.onSuccess { updateDone = it }
                .onFailure { updateError = it.userMessage("Update failed") }
        }
    }

    fun dismissUpdateDialog() {
        if (updateInstalling) return
        pendingUpdate = null
        updateError = null
        updateDone = null
    }

    PlatformBackHandler(enabled = editingLog != null || filmId != null || tab != TABS_LOGS) {
        goBack()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= CompactWidth

        Row(Modifier.fillMaxSize()) {
            if (expanded && showBottomBar) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    Spacer(Modifier.weight(1f))
                    for (item in MainNavItems) {
                        NavigationRailItem(
                            selected = tab == item.tab,
                            onClick = { selectTab(item.tab) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                            alwaysShowLabel = true,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                screenTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                maxLines = 1,
                            )
                        },
                        navigationIcon = {
                            if (showBack) {
                                IconButton(onClick = { goBack() }) {
                                    Icon(
                                        AppIcons.ArrowBack,
                                        contentDescription = "Back",
                                    )
                                }
                            }
                        },
                    )
                },
                bottomBar = {
                    if (!expanded && showBottomBar) {
                        NavigationBar {
                            for (item in MainNavItems) {
                                NavigationBarItem(
                                    selected = tab == item.tab,
                                    onClick = { selectTab(item.tab) },
                                    icon = { Icon(item.icon, contentDescription = null) },
                                    label = { Text(item.label) },
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (l != null && cat != null && tab == TABS_LOGS &&
                        filmId == null && editingLog == null
                    ) {
                        FloatingActionButton(
                            onClick = {
                                preselected = null
                                editingId = null
                                filmId = null
                                filmPage = null
                                tab = TABS_ADD
                            },
                        ) {
                            Icon(AppIcons.Add, contentDescription = "Add a film")
                        }
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    status?.let {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Text(
                                it,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    if (skippedLogs > 0) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Text(
                                "$skippedLogs stored viewing${if (skippedLogs == 1) "" else "s"} " +
                                    "could not be read and ${if (skippedLogs == 1) "was" else "were"} " +
                                    "skipped. Export the database to preserve the remaining data.",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            // `Logger.open` is still running (or failed: the status
                            // line above shows why) — no view may touch the logger
                            // while it is null.
                            l == null || cat == null ->
                                Text(
                                    if (status == null) "Loading…" else "Failed to open logger",
                                    modifier = Modifier.padding(24.dp),
                                    style = MaterialTheme.typography.titleMedium,
                                )

                            editingLog != null ->
                                EditView(
                                    logger = l,
                                    catalog = cat,
                                    log = editingLog,
                                    onDone = {
                                        editingId = null
                                        refresh()
                                    },
                                    onDeleted = {
                                        editingId = null
                                        refresh()
                                    },
                                    onError = { status = it },
                                    onErrorCleared = { status = null },
                                )

                            filmId != null ->
                                FilmView(
                                    logger = l,
                                    page = filmPage,
                                    selectedBoard = board,
                                    onLogAnother = { film ->
                                        preselected = film
                                        filmId = null
                                        filmPage = null
                                        tab = TABS_ADD
                                    },
                                    onChanged = { refresh() },
                                    onReload = { filmId?.let { openFilm(it) } },
                                    onError = { status = it },
                                    onErrorCleared = { status = null },
                                )

                            else ->
                                tabStateHolder.SaveableStateProvider(tab) {
                                when (tab) {
                                    TABS_LOGS ->
                                        LogsView(
                                            logs = logs,
                                            selectedBoard = board,
                                            onEdit = { id ->
                                                tab = TABS_LOGS
                                                editingId = id
                                            },
                                            onAdd = { tab = TABS_ADD },
                                        )

                                    TABS_FILMS ->
                                        FilmsView(
                                            logger = l,
                                            films = films,
                                            collectionCache = collectionCache,
                                            dataEpoch = dataEpoch,
                                            onOpen = { entry -> openFilm(filmKeyOf(entry.film.filmId)) },
                                            onAdd = {
                                                preselected = null
                                                editingId = null
                                                filmId = null
                                                filmPage = null
                                                tab = TABS_ADD
                                            },
                                            onOpenTmdb = { tmdbId ->
                                                status = null
                                                scope.launch {
                                                    try {
                                                        val film = withContext(Dispatchers.IO) {
                                                            l.ensureFilm(tmdbId)
                                                        }
                                                        refresh()
                                                        openFilm(filmKeyOf(film.filmId))
                                                    } catch (t: Throwable) {
                                                        status = t.userMessage(
                                                            "Couldn't open the film.",
                                                        )
                                                    }
                                                }
                                            },
                                            onRefresh = { refresh() },
                                            onError = { status = it },
                                            onErrorCleared = { status = null },
                                        )

                                    TABS_ADD ->
                                        AddView(
                                            logger = l,
                                            catalog = cat,
                                            preselected = preselected,
                                            onSaved = {
                                                preselected = null
                                                tab = TABS_LOGS
                                                refresh()
                                            },
                                            onError = { status = it },
                                            onErrorCleared = { status = null },
                                        )

                                    TABS_STATS -> StatsView(
                                        logger = l,
                                        allTimeStats = stats,
                                        catalog = cat,
                                        logs = logs,
                                        selectedBoard = board,
                                        boardName = boards.firstOrNull { it.region == board }?.name
                                            ?: board,
                                        onAdd = {
                                            preselected = null
                                            editingId = null
                                            filmId = null
                                            filmPage = null
                                            tab = TABS_ADD
                                        },
                                    )

                                    TABS_SETTINGS ->
                                        SettingsView(
                                            logger = l,
                                            boards = boards,
                                            onSettingsChanged = { refresh() },
                                            onImported = {
                                                collectionCache.clear()
                                                dataEpoch += 1
                                                refresh()
                                            },
                                            onUpdateAvailable = { update ->
                                                updateError = null
                                                updateDone = null
                                                pendingUpdate = update
                                            },
                                            onError = { status = it },
                                            onErrorCleared = { status = null },
                                        )
                                }
                                }
                        }
                    }
                }
            }
        }

        pendingUpdate?.let { update ->
            val done = updateDone
            AlertDialog(
                onDismissRequest = {
                    if (done == null) dismissUpdateDialog()
                },
                title = { Text("Update available") },
                text = {
                    Column {
                        Text("FilmLogger v${update.version} is available.")
                        when {
                            done != null -> {
                                Spacer(Modifier.height(8.dp))
                                Text(done)
                            }
                            updateInstalling -> {
                                Spacer(Modifier.height(8.dp))
                                Text("Preparing update…")
                            }
                            updateError != null -> {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    updateError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    if (done != null) {
                        TextButton(onClick = { dismissUpdateDialog() }) { Text("Close") }
                    } else {
                        TextButton(
                            onClick = { installPendingUpdate(update) },
                            enabled = !updateInstalling,
                        ) {
                            Text(if (updateInstalling) "Working…" else "Download update")
                        }
                    }
                },
                dismissButton = {
                    if (done == null) {
                        TextButton(
                            onClick = { dismissUpdateDialog() },
                            enabled = !updateInstalling,
                        ) {
                            Text("Not now")
                        }
                    }
                },
            )
        }
    }
}

