package com.justnpcx.starveil.core.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The shell's one Snackbar host, offered to pages that have no host of their
 * own (About, Settings) so transient failures can use the app's message bar
 * instead of a platform Toast.
 */
val LocalAppSnackbar = staticCompositionLocalOf<SnackbarHostState?> { null }
