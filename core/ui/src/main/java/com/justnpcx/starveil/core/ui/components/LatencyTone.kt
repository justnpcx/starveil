package com.justnpcx.starveil.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.justnpcx.starveil.core.model.LatencyGrade
import com.justnpcx.starveil.core.ui.theme.StarveilColors

/**
 * The one colour for a latency grade.
 *
 * Green / amber / red / neutral, keyed to [LatencyGrade] rather than to a
 * number, so the node card, the picker and the home tile cannot disagree about
 * the same reading.
 */
@Composable
fun latencyColor(grade: LatencyGrade): Color = when (grade) {
    LatencyGrade.GOOD -> StarveilColors.ok
    LatencyGrade.FAIR -> StarveilColors.warn
    LatencyGrade.POOR -> StarveilColors.err
    LatencyGrade.UNKNOWN -> StarveilColors.ink2
}
