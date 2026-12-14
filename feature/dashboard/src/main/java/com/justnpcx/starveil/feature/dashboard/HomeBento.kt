package com.justnpcx.starveil.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.isReliable
import com.justnpcx.starveil.core.model.latencyGrade
import com.justnpcx.starveil.core.model.TrafficForecast
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilLatencyPill
import com.justnpcx.starveil.core.ui.components.latencyColor
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.util.Locale
import kotlinx.coroutines.delay

/** The tile's three rows: every tile is label / value / sub, so a row's tiles
 * share the same content-driven height without a fixed container height. */
private val TILE_LABEL_ROW = StarveilSpacing.lg + StarveilSpacing.xxs
private val TILE_VALUE_ROW = StarveilSpacing.xl + StarveilSpacing.xxs
private val TILE_SUB_ROW = StarveilSpacing.xl

/**
 * The traffic line, compact.
 *
 * It used to be two 34sp columns, which spent about a third of the first
 * screen on two numbers that mostly read zero. The same facts fit on one line
 * at a reading size; the ring keeps the page's scale, and the tiles get the
 * room instead.
 */
@Composable
internal fun CompactTrafficRow(state: DashboardUiState, modifier: Modifier = Modifier) {
    val dim = state.coreState == ConnectionState.DISCONNECTED
    Row(modifier = modifier.fillMaxWidth()) {
        // Two equal halves, each group centred inside its half: a row that
        // centres its two fixed-width columns as one block reads left-heavy
        // whenever the two labels have different widths.
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            CompactTraffic(
                label = stringResource(R.string.dashboard_traffic_down),
                rate = formatRateParts(state.stats.downlinkRate),
                total = state.stats.downlinkBytes,
                dim = dim,
            )
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            CompactTraffic(
                label = stringResource(R.string.dashboard_traffic_up),
                rate = formatRateParts(state.stats.uplinkRate),
                total = state.stats.uplinkBytes,
                dim = dim,
            )
        }
    }
}

/**
 * One direction, in a 148dp column: a label 8dp from the number, a fixed slot
 * for the number and a fixed slot for its unit — so a changing rate cannot
 * move the column — then the cumulative bytes on the same left edge.
 */
@Composable
private fun CompactTraffic(label: String, rate: RateParts, total: Long, dim: Boolean) {
    Column(
        horizontalAlignment = Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = label,
                style = StarveilType.labelSmall,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
            )
            // The label sits tight against its number.
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            Text(
                text = rate.value,
                style = StarveilType.headline.copy(fontFeatureSettings = "tnum"),
                color = if (dim) StarveilColors.ink2 else StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 10.sp,
                    maxFontSize = StarveilType.headline.fontSize,
                ),
                modifier = Modifier.widthIn(max = StarveilSpacing.pillWidth + StarveilSpacing.md),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xxs))
            Text(
                text = rate.unit,
                style = StarveilType.labelSmall,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        Text(
            text = stringResource(R.string.dashboard_traffic_total, formatBytes(total)),
            style = StarveilType.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The tile face: one card, one idea, content-driven height (no fixed tile
 * height), no colour wash. Row mates stretch to the tallest tile in the row.
 */
@Composable
private fun Tile(
    modifier: Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    StarveilCard(modifier = modifier, onClick = onClick, tile = true) {
        // Symmetric 16dp on all four sides; content starts at the top.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = StarveilSpacing.cardInset,
                    vertical = StarveilSpacing.cardInset,
                ),
        ) {
            content()
        }
    }
}

@Composable
private fun TileLabel(text: String, color: Color = StarveilColors.ink2) {
    Text(
        text = text,
        style = StarveilType.label,
        color = color,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 9.sp,
            maxFontSize = StarveilType.label.fontSize,
        ),
    )
}

/**
 * The node tile: the one thing the next connect will use.
 *
 * The name keeps its flag and its two ends — a middle ellipsis is the only
 * shape that still says which node it is when the name is longer than the
 * tile. The latency is the same health reading the picker shows, so the two
 * surfaces cannot disagree.
 */
@Composable
internal fun NodeTile(
    name: String?,
    health: NodeHealth?,
    auto: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = nodeTileLabel(
        name = name,
        auto = auto,
        autoLabel = stringResource(R.string.dashboard_picker_auto),
        noneLabel = stringResource(R.string.dashboard_no_node),
    )
    Tile(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            Row(
                modifier = Modifier.height(TILE_LABEL_ROW),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TileLabel(stringResource(R.string.dashboard_current_node))
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.dashboard_tile_switch),
                    style = StarveilType.labelSmall,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().height(TILE_VALUE_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                val fontScale = LocalDensity.current.fontScale
                val maxChars = (maxWidth.value / (8.6f * fontScale)).toInt().coerceAtLeast(4)
                Text(
                    text = middleEllipsis(label, maxChars),
                    style = StarveilType.headline,
                    color = StarveilColors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(TILE_SUB_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                LatencyPill(health)
            }
        }
    }
}

/**
 * The tile's name, with the two blanks that are not a node.
 *
 * A display name is a flag plus a name; a profile whose name is empty renders
 * as the flag alone, which is how the tile came to show "flag + latency" and
 * no node. In auto mode the honest label is the mode, not an empty string.
 */
internal fun nodeTileLabel(
    name: String?,
    auto: Boolean,
    autoLabel: String,
    noneLabel: String,
): String {
    val text = name?.trim().orEmpty()
    val hasWord = text.codePoints().anyMatch { Character.isLetterOrDigit(it) }
    return when {
        hasWord -> text
        auto -> autoLabel
        else -> noneLabel
    }
}

@Composable
private fun LatencyPill(health: NodeHealth?) {
    val emaMs = health?.emaMs
    val tone = latencyColor(
        latencyGrade(emaMs, health?.isReliable() ?: true),
    )
    StarveilLatencyPill(
        label = emaMs?.let { "$it ms" } ?: stringResource(R.string.dashboard_chip_untested),
        tone = tone,
    )
}

/**
 * The quota tile, in the three states a provider can leave it in: a real
 * quota (what is left, and what the readings say it will do), no quota at
 * all (`total=0`, unlimited), and no quota *stated* (today's usage from the
 * local daily readings, and the small line that says why there is no
 * remainder). A missing header is never a zero balance.
 */
@Composable
internal fun UsageTile(
    info: com.justnpcx.starveil.core.model.SubscriptionUserInfo?,
    forecast: TrafficForecast?,
    todayUsed: Long?,
    modifier: Modifier = Modifier,
) {
    val total = info?.totalBytes
    val used = info?.usedBytes
    val hasQuota = total != null && total > 0L
    val unlimited = total != null && total <= 0L
    val remaining = if (hasQuota && used != null) (total - used).coerceAtLeast(0L) else null
    val parts = remaining?.let { formatBytesParts(it) }
    val progress = if (hasQuota && used != null) {
        (used.toDouble() / total.toDouble()).coerceIn(0.0, 1.0).toFloat()
    } else {
        0f
    }
    Tile(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            Box(
                modifier = Modifier.height(TILE_LABEL_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                TileLabel(stringResource(R.string.dashboard_tile_usage))
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(TILE_VALUE_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                when {
                    parts != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = parts.first,
                            style = StarveilType.numInline,
                            color = StarveilColors.ink,
                            maxLines = 1,
                            softWrap = false,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 10.sp,
                                maxFontSize = StarveilType.numInline.fontSize,
                            ),
                        )
                        Text(
                            text = " " + parts.second,
                            style = StarveilType.techSmall,
                            color = StarveilColors.ink2,
                            maxLines = 1,
                        )
                    }
                    unlimited -> Text(
                        text = stringResource(R.string.dashboard_usage_unlimited),
                        style = StarveilType.numInline.copy(
                            fontSize = StarveilType.numHero.fontSize,
                            lineHeight = StarveilType.numInline.lineHeight,
                        ),
                        color = StarveilColors.ink,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 10.sp,
                            maxFontSize = StarveilType.numHero.fontSize,
                        ),
                    )
                    else -> Text(
                        text = todayUsed?.let {
                            stringResource(R.string.dashboard_usage_today, formatBytes(it))
                        } ?: stringResource(R.string.dashboard_usage_today_none),
                        style = StarveilType.numInline,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 10.sp,
                            maxFontSize = StarveilType.numInline.fontSize,
                        ),
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().height(TILE_SUB_ROW),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = when {
                        hasQuota -> forecastLine(info, forecast)
                        unlimited -> stringResource(R.string.dashboard_usage_unlimited_sub)
                        else -> stringResource(R.string.dashboard_usage_no_quota)
                    },
                    style = StarveilType.labelSmall,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasQuota) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(StarveilColors.sunken),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(StarveilColors.accent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun forecastLine(
    info: com.justnpcx.starveil.core.model.SubscriptionUserInfo,
    forecast: TrafficForecast?,
): String {
    return when (forecast) {
        null, TrafficForecast.Gathering -> stringResource(R.string.dashboard_usage_gathering)
        TrafficForecast.Depleted -> stringResource(R.string.dashboard_usage_depleted)
        TrafficForecast.Plenty -> stringResource(R.string.dashboard_usage_plenty)
        TrafficForecast.Lasts -> {
            val days = info.daysLeft(System.currentTimeMillis() / 1_000L)
            if (days != null) {
                stringResource(R.string.dashboard_usage_lasts, days.toInt())
            } else {
                stringResource(R.string.dashboard_usage_plenty)
            }
        }
        is TrafficForecast.Until -> {
            val days = (forecast.day - java.time.LocalDate.now().toEpochDay())
                .coerceAtLeast(0L)
            stringResource(R.string.dashboard_usage_days, days.toInt())
        }
        is TrafficForecast.Early ->
            stringResource(R.string.dashboard_usage_early, forecast.days)
    }
}

/** Bytes split so the value can be large and the unit small on one baseline. */
internal fun formatBytesParts(bytes: Long): Pair<String, String> {
    val parts = formatScaledParts(bytes.toDouble(), listOf("B", "KB", "MB", "GB", "TB"))
    return parts.value to parts.unit
}

/**
 * The session tile: how long this tunnel has been up, and what it carried.
 *
 * The clock is local — no probe, no poll — and it stops when the tunnel does;
 * a disconnected page shows the zero it had before the first connect, greyed,
 * rather than a remembered duration that would read as live.
 */
@Composable
internal fun SessionTile(
    connected: Boolean,
    startedAt: Long?,
    downlinkBytes: Long,
    uplinkBytes: Long,
    modifier: Modifier = Modifier,
) {
    val elapsed = if (connected && startedAt != null) {
        val now = rememberOneSecondNow(startedAt, connected)
        (now - startedAt).coerceAtLeast(0L)
    } else {
        0L
    }
    val traffic = downlinkBytes + uplinkBytes
    Tile(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            Box(
                modifier = Modifier.height(TILE_LABEL_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                TileLabel(stringResource(R.string.dashboard_tile_session))
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(TILE_VALUE_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = formatSessionDuration(elapsed),
                    style = StarveilType.numInline.copy(fontFeatureSettings = "tnum"),
                    color = if (connected) StarveilColors.ink else StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 10.sp,
                        maxFontSize = StarveilType.numInline.fontSize,
                    ),
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(TILE_SUB_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(
                        R.string.dashboard_session_traffic,
                        formatBytes(if (connected) traffic else 0L),
                    ),
                    style = StarveilType.labelSmall,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One second, only while the tunnel is up: the clock is the only ticker here. */
@Composable
private fun rememberOneSecondNow(startedAt: Long, ticking: Boolean): Long {
    var now by remember(startedAt) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt, ticking) {
        if (!ticking) return@LaunchedEffect
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

internal fun formatSessionDuration(elapsedMs: Long): String {
    val seconds = (elapsedMs / 1_000L).coerceAtLeast(0L)
    val h = seconds / 3_600L
    val m = (seconds % 3_600L) / 60L
    val s = seconds % 60L
    return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
}

/**
 * The exit tile: one address, one line, five states.
 *
 * The address is the page's proof that traffic leaves where it should, but it
 * is no longer the hero: it is a tile. The size gives way before the line
 * does — 17sp down to 12sp, then a middle ellipsis — because a wrapped
 * address breaks the grid and an end ellipsis hides the last groups that
 * identify an IPv6 endpoint.
 */
@Composable
internal fun ExitTile(
    state: DashboardUiState,
    verified: Boolean,
    region: String?,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val connected = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.WARNING
    val mode = exitCardMode(
        connected = connected,
        hasLive = state.exit != null,
        probeFailed = state.exitProbeFailed,
        hasLast = state.lastExit != null,
    )
    val address = when (mode) {
        ExitCardMode.LIVE -> state.exit?.address
        ExitCardMode.LAST -> state.lastExit?.address
        else -> null
    }
    // The region is a GeoIP fact about the exit address. When there is none,
    // there is no region: the device's locale is not a property of the exit,
    // and using it here labelled a US address "China" on a Chinese phone.
    val regionLabel = region
    val freshness = when (mode) {
        ExitCardMode.LIVE -> freshnessOf(state.exit?.atEpochMs)
        ExitCardMode.NOT_MEASURED -> stringResource(R.string.dashboard_exit_measuring)
        ExitCardMode.FAILED -> stringResource(R.string.dashboard_exit_failed_short)
        ExitCardMode.LAST -> stringResource(R.string.dashboard_exit_last_short)
        ExitCardMode.NONE -> stringResource(R.string.dashboard_exit_offline_short)
    }
    Tile(
        modifier = modifier,
        onClick = address?.let { full -> { onCopy(full) } },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            Row(
                modifier = Modifier.height(TILE_LABEL_ROW),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TileLabel(
                    text = stringResource(R.string.dashboard_exit_address),
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (mode == ExitCardMode.LIVE && verified) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(StarveilColors.ok),
                    )
                }
            }
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().height(TILE_VALUE_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                val full = address ?: "—"
                val font = ipFontSizeSp(full)
                val charWidth = font * 0.62f * LocalDensity.current.fontScale
                val maxChars = (maxWidth.value / charWidth).toInt().coerceAtLeast(4)
                Text(
                    text = if (address == null) full else middleEllipsis(compressIpv6(full), maxChars),
                    style = StarveilType.numInline.copy(fontSize = font.sp),
                    color = if (address == null) StarveilColors.ink2 else StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(TILE_SUB_ROW),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = if (regionLabel == null) {
                        freshness
                    } else {
                        stringResource(R.string.dashboard_exit_meta, regionLabel, freshness)
                    },
                    style = StarveilType.labelSmall,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun freshnessOf(atEpochMs: Long?): String {
    if (atEpochMs == null || atEpochMs <= 0L) {
        return stringResource(R.string.dashboard_exit_measuring)
    }
    val seconds = ((System.currentTimeMillis() - atEpochMs).coerceAtLeast(0L)) / 1_000L
    return when {
        seconds < 5L -> stringResource(R.string.dashboard_fresh_now)
        seconds < 60L -> stringResource(R.string.dashboard_fresh_seconds, seconds.toInt())
        else -> stringResource(R.string.dashboard_fresh_minutes, (seconds / 60L).toInt())
    }
}

/** The IP's size: the largest step that still leaves room for the groups. */
internal fun ipFontSizeSp(address: String): Float = when (address.length) {
    in 0..15 -> 17f
    in 16..20 -> 15f
    in 21..28 -> 13f
    else -> 12f
}

/**
 * The recent nodes, as chips: at most two, one line, no header.
 *
 * History is still kept in full — this is a display cut, not a retention rule.
 * The full list lives in the switch sheet.
 */
@Composable
internal fun RecentChips(
    nodes: List<RecentNodeUi>,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (nodes.isEmpty()) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
    ) {
        // One recent node takes the whole row; two split it. Both are 48dp
        // tall, which is the step below the 92/104dp tiles.
        nodes.take(2).forEach { node ->
            RecentChip(
                node = node,
                onClick = { onSelect(node.profile.id) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RecentChip(node: RecentNodeUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(StarveilShapes.chip)
            .background(StarveilColors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            // The name is cut to the space it actually has, in the middle:
            // both ends of a node name identify it, the middle repeats.
            val fontScale = LocalDensity.current.fontScale
            val maxChars = (maxWidth.value / (7.6f * fontScale)).toInt().coerceAtLeast(4)
            Text(
                text = middleEllipsis(node.profile.displayName(), maxChars),
                style = StarveilType.label,
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = node.health?.emaMs?.let { "$it ms" }
                ?: stringResource(R.string.dashboard_chip_untested),
            style = StarveilType.techSmall,
            color = StarveilColors.ink2,
            maxLines = 1,
        )
    }
}

/**
 * A string cut in the middle, by code points.
 *
 * The head keeps a little more than the tail: a node name's protocol prefix
 * and its endpoint are both identifying, while the middle is usually a city
 * repeated. A surrogate pair is never split.
 */
internal fun middleEllipsis(text: String, maxCodePoints: Int): String =
    com.justnpcx.starveil.core.ui.components.middleEllipsis(text, maxCodePoints)

/**
 * IPv6 in its compressed form, so the longest addresses still fit.
 *
 * Only a literal IPv6 is touched: an IPv4 address, a host name or something
 * already compressed is returned unchanged.
 */
internal fun compressIpv6(address: String): String {
    if (!address.contains(':')) return address
    if (address.contains("::")) return address
    val groups = address.split(':')
    if (groups.size != 8) return address
    var bestStart = -1
    var bestLength = 0
    var i = 0
    while (i < groups.size) {
        if (groups[i] == "0") {
            var j = i
            while (j < groups.size && groups[j] == "0") j++
            if (j - i > bestLength) {
                bestStart = i
                bestLength = j - i
            }
            i = j
        } else {
            i++
        }
    }
    if (bestLength < 2) return address
    val head = groups.take(bestStart).joinToString(":")
    val tail = groups.drop(bestStart + bestLength).joinToString(":")
    return "$head::$tail"
}
