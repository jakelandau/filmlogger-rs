package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable

/**
 * Route the host's back gesture/key to the shared navigation state.
 *
 * Android maps this to `BackHandler`; desktop has no system back action and
 * treats it as a no-op for now.
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
