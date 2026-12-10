package ca.jakelandau.filmlogger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.Logger

/** Phase 0 skeleton: the shared entry point both apps render. */
@Composable
fun App() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("FilmLogger", style = MaterialTheme.typography.headlineMedium)
                Text("Compose Multiplatform spike on ${platformName()}")
                DatabaseStatus()
                var clicks by remember { mutableIntStateOf(0) }
                Button(onClick = { clicks += 1 }) {
                    Text("Clicked $clicks")
                }
            }
        }
    }
}

@Composable
private fun DatabaseStatus() {
    val status by produceState(initialValue = "Opening database…") {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val logger = Logger.open(databasePath())
                val logs = logger.list()
                "Database OK: ${logs.size} log(s)"
            }.getOrElse { error ->
                "Database failed: ${error.message ?: error::class.simpleName}"
            }
        }
    }
    Text(status, style = MaterialTheme.typography.bodyMedium)
}

expect fun platformName(): String

expect fun databasePath(): String
