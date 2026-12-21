package com.justnpcx.starveil.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether a full-window overlay is covering the page right now.
 *
 * The home info layer is a translucent half sheet: at 92% the surface behind
 * it still shows through, which means the navigation bar's words would sit
 * faintly under the sheet's bottom band. The bar keeps its height (so the
 * page does not jump) but stops drawing while an overlay is up.
 */
@Stable
class OverlayState {
    /** True while a full-window overlay is showing. */
    var open by mutableStateOf(false)
}

/** The overlay state of the current screen. */
val LocalOverlayState = staticCompositionLocalOf { OverlayState() }

/**
 * Marks the overlay as open for as long as this screen is in the tree.
 *
 * The flag is cleared on the way out, so leaving the screen mid-overlay never
 * leaves the bar hidden.
 */
@Composable
fun OverlayState.markOpenWhilePresent() {
    DisposableEffect(this) {
        open = true
        onDispose { open = false }
    }
}

/**
 * Marks the overlay as open while [visible] is true.
 *
 * Used by the home info layer, whose translucent surface would otherwise let
 * the navigation bar's words ghost through the sheet's bottom band.
 */
@Composable
fun OverlayState.markOpenWhile(visible: Boolean) {
    DisposableEffect(visible) {
        open = visible
        onDispose { open = false }
    }
}
