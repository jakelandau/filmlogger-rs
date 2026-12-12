package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop has no system back gesture. The window's close action is handled
    // by the desktop entry point; in-app back buttons remain visible.
}
