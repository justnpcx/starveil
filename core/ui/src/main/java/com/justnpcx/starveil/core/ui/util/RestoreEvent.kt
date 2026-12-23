package com.justnpcx.starveil.core.ui.util

/**
 * A1: emitted by a ViewModel when an undo restored a row. [seq] makes repeated
 * restores of the same id distinct so the screen re-requests focus each time.
 */
data class RestoreEvent(val id: Long, val seq: Int)
