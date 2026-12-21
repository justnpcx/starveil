package com.justnpcx.starveil.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.model.isReliable
import com.justnpcx.starveil.core.model.latencyGrade
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.components.StarveilLatencyPill
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.latencyColor
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilBrand
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.RateParts
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Z7 home: the ring is the core, the data panel is one sunken card of
 * additional information. Three rows — node 64, subscription/source 80,
 * history 52 — share one six-line grid (14 / 62 / 164 / 178 / 226 / 314),
 * zero gap between rows, only hairlines from the text line (x=62) to x=314.
 */
@Composable
internal fun HomeDataPanel(
    // Node row
    name: String?,
    protocol: ProfileType?,
    health: NodeHealth?,
    auto: Boolean,
    connected: Boolean,
    connecting: Boolean,
    exitAddress: String?,
    exitAtEpochMs: Long?,
    exitProbeFailed: Boolean,
    nowMs: Long,
    testing: Boolean,
    onRetest: (() -> Unit)?,
    onNodeClick: () -> Unit,
    onCopy: (String) -> Unit,
    // Subscription / manual source row
    subscriptionName: String?,
    multipleSubscriptions: Boolean,
    subscriptionNameIsHost: Boolean,
    refreshable: Boolean,
    refreshedAt: Long?,
    refreshing: Boolean,
    usage: SubscriptionUserInfo?,
    todayUsed: Long?,
    updating: Boolean,
    onRefresh: () -> Unit,
    editProtocol: ProfileType?,
    onEdit: (() -> Unit)?,
    // History row
    recentNodes: List<RecentNodeUi>,
    onSelect: (Long) -> Unit,
    // Node row rate readout (mirrors the ring arcs)
    downlinkRate: Long,
    uplinkRate: Long,
    /** The first read of the stored target and nodes is still in flight. */
    loading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = StarveilShapes.card
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(StarveilSpacing.homePanelHeight)
            .clip(shape)
            .background(StarveilColors.sunken)
            .border(StarveilSpacing.hairline, StarveilColors.line, shape)
            .padding(
                horizontal = StarveilSpacing.cardInset,
                vertical = StarveilSpacing.homePanelPaddingVertical,
            ),
    ) {
        if (loading) {
            HomeDataPanelSkeleton()
        } else {
            HomeNodeRow(
                name = name,
                protocol = protocol,
                health = health,
                auto = auto,
                connected = connected,
                connecting = connecting,
                exitAddress = exitAddress,
                exitAtEpochMs = exitAtEpochMs,
                exitProbeFailed = exitProbeFailed,
                nowMs = nowMs,
                testing = testing,
                onRetest = onRetest,
                onClick = onNodeClick,
                onCopy = onCopy,
                downlinkRate = downlinkRate,
                uplinkRate = uplinkRate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.homeNodeRowHeight)
                    .panelHairline(),
            )
            HomeSubscriptionRow(
                name = subscriptionName,
                multipleSubscriptions = multipleSubscriptions,
                nameIsHost = subscriptionNameIsHost,
                refreshable = refreshable,
                refreshedAt = refreshedAt,
                refreshing = refreshing,
                usage = usage,
                todayUsed = todayUsed,
                updating = updating,
                nowMs = nowMs,
                onRefresh = onRefresh,
                protocol = editProtocol,
                onEdit = onEdit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.homeSubRowHeight)
                    .panelHairline(),
            )
            HomeHistoryRow(
                nodes = recentNodes,
                onSelect = onSelect,
                nowMs = nowMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.homeHistoryRowHeight),
            )
        }
    }
}

/**
 * First-frame placeholders for the three rows: the same 64/80/52 slots,
 * hairlines and icon/text geometry as the real panel, so nothing jumps when
 * the stored data arrives. Tokens only, and the shared skeleton alpha keeps
 * the pulse static under reduced motion.
 */
@Composable
private fun HomeDataPanelSkeleton() {
    val alpha = rememberSkeletonAlpha()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(StarveilSpacing.homeNodeRowHeight)
            .panelHairline(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarveilSkeletonBlock(
            alpha = alpha,
            color = StarveilColors.line,
            modifier = Modifier.size(StarveilSpacing.homeNodeIcon),
            corner = StarveilSpacing.homeNodeIcon,
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.homeIconTextGap))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StarveilSkeletonBlock(
                    alpha = alpha,
                    color = StarveilColors.line,
                    modifier = Modifier
                        .fillMaxWidth(0.46f)
                        .height(StarveilSpacing.lg),
                    corner = StarveilSpacing.xs,
                )
                Spacer(modifier = Modifier.weight(1f))
                StarveilSkeletonBlock(
                    alpha = alpha,
                    color = StarveilColors.line,
                    modifier = Modifier.size(
                        StarveilSpacing.homeNodePillWidth,
                        StarveilSpacing.homePillHeight,
                    ),
                    corner = StarveilSpacing.homePillHeight,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.homeNodeTextGap))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .fillMaxWidth(0.58f)
                    .height(StarveilSpacing.md),
                corner = StarveilSpacing.xs,
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(StarveilSpacing.homeSubRowHeight)
            .panelHairline()
            .padding(vertical = StarveilSpacing.tileVerticalInset),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeSubHeader),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .fillMaxWidth(0.30f)
                    .height(StarveilSpacing.md),
                corner = StarveilSpacing.xs,
            )
            Spacer(modifier = Modifier.weight(1f))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .width(StarveilSpacing.homeSubTrailingWidth)
                    .height(StarveilSpacing.md),
                corner = StarveilSpacing.xs,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier.size(StarveilSpacing.homeRefreshGlyph),
                corner = StarveilSpacing.xs,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeSubLower)
                .midHairline(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonDimensionHalf(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier.weight(1f),
            )
            SkeletonDimensionHalf(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = StarveilSpacing.cardInset),
            )
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(StarveilSpacing.homeHistoryRowHeight)
            .midHairline(),
    ) {
        SkeletonHistoryColumn(
            alpha = alpha,
            color = StarveilColors.line,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(end = StarveilSpacing.sm),
        )
        SkeletonHistoryColumn(
            alpha = alpha,
            color = StarveilColors.line,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = StarveilSpacing.cardInset, end = StarveilSpacing.cardInset),
        )
    }
}

@Composable
private fun SkeletonDimensionHalf(
    alpha: Float,
    color: Color = StarveilColors.segBg,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StarveilSkeletonBlock(
            alpha = alpha,
            color = StarveilColors.line,
            modifier = Modifier.size(StarveilSpacing.homeRingSize),
            corner = StarveilSpacing.homeRingSize,
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.homeIconTextGap))
        Column(modifier = Modifier.weight(1f)) {
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(StarveilSpacing.lg),
                corner = StarveilSpacing.xs,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .fillMaxWidth(0.48f)
                    .height(StarveilSpacing.sm),
                corner = StarveilSpacing.xs,
            )
        }
    }
}

@Composable
private fun SkeletonHistoryColumn(
    alpha: Float,
    color: Color = StarveilColors.segBg,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StarveilSkeletonBlock(
            alpha = alpha,
            color = StarveilColors.line,
            modifier = Modifier.size(StarveilSpacing.homeHistoryIcon),
            corner = StarveilSpacing.homeHistoryIcon,
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.homeHistoryTextGap))
        Column(modifier = Modifier.weight(1f)) {
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(StarveilSpacing.md),
                corner = StarveilSpacing.xs,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            StarveilSkeletonBlock(
                alpha = alpha,
                color = StarveilColors.line,
                modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .height(StarveilSpacing.sm),
                corner = StarveilSpacing.xs,
            )
        }
    }
}

/** A hairline at the bottom of a panel row, starting on the text line x=62. */
@Composable
private fun Modifier.panelHairline(): Modifier {
    val lineColor = StarveilColors.line
    return drawBehind {
        val stroke = StarveilSpacing.hairline.toPx()
        val y = size.height - stroke / 2f
        drawLine(
            color = lineColor,
            start = Offset(StarveilSpacing.homePanelHairlineInset.toPx(), y),
            end = Offset(size.width, y),
            strokeWidth = stroke,
        )
    }
}

/** A vertical hairline at the six-line grid's divider column (x=164). */
@Composable
private fun Modifier.midHairline(): Modifier {
    val lineColor = StarveilColors.line
    return drawBehind {
        val stroke = StarveilSpacing.hairline.toPx()
        val x = size.width / 2f
        drawLine(
            color = lineColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = stroke,
        )
    }
}

/** Node row: flag 32, name 16 bold, exit subline, rate readout, pill 50. */
@Composable
internal fun HomeNodeRow(
    name: String?,
    protocol: ProfileType?,
    health: NodeHealth?,
    auto: Boolean,
    connected: Boolean,
    connecting: Boolean,
    exitAddress: String?,
    exitAtEpochMs: Long?,
    exitProbeFailed: Boolean,
    nowMs: Long,
    onClick: () -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    testing: Boolean = false,
    onRetest: (() -> Unit)? = null,
    downlinkRate: Long = 0L,
    uplinkRate: Long = 0L,
    pillTouchModifier: Modifier = Modifier,
) {
    val label = nodeTileLabel(
        name = name,
        auto = auto,
        autoLabel = stringResource(R.string.dashboard_picker_auto),
        noneLabel = stringResource(R.string.dashboard_no_node),
    )
    val (flag, rawName) = splitNodeFlag(label)
    val modeText = stringResource(
        if (auto) R.string.dashboard_node_mode_auto else R.string.dashboard_node_mode_manual,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NodeIconCircle(flag = flag, protocol = protocol, size = StarveilSpacing.homeNodeIcon)
        Spacer(modifier = Modifier.width(StarveilSpacing.homeIconTextGap))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiddleEllipsisText(
                    text = rawName,
                    style = StarveilType.tileHero,
                    color = StarveilColors.ink,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                HomeLatencyPill(
                    health = health,
                    connecting = connecting,
                    testing = testing,
                    onRetest = onRetest,
                    touchModifier = pillTouchModifier,
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.homeNodeTextGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExitSubline(
                    modeText = modeText,
                    connected = connected,
                    connecting = connecting,
                    exitAddress = exitAddress,
                    exitAtEpochMs = exitAtEpochMs,
                    exitProbeFailed = exitProbeFailed,
                    nowMs = nowMs,
                    onCopy = onCopy,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                NodeRateReadout(
                    downlinkRate = downlinkRate,
                    uplinkRate = uplinkRate,
                    connected = connected,
                )
            }
        }
    }
}

/** The exit rate readout at the right end of the node subline: ↓ x ↑ y. */
@Composable
private fun NodeRateReadout(
    downlinkRate: Long,
    uplinkRate: Long,
    connected: Boolean,
) {
    val numberColor = if (connected) StarveilColors.ink else StarveilColors.ink2
    val secondary = StarveilColors.ink2
    val down = formatRateParts(downlinkRate)
    val up = formatRateParts(uplinkRate)
    val downWord = stringResource(R.string.dashboard_traffic_down)
    val upWord = stringResource(R.string.dashboard_traffic_up)
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "$downWord ${down.value} ${down.unit} $upWord ${up.value} ${up.unit}"
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RateToken("↓", secondary)
        Spacer(modifier = Modifier.width(StarveilSpacing.xxs))
        RateToken(down.value, numberColor)
        Spacer(modifier = Modifier.width(StarveilSpacing.xxs))
        RateToken(down.unit, secondary)
        Spacer(modifier = Modifier.width(StarveilSpacing.xs))
        RateToken("↑", secondary)
        Spacer(modifier = Modifier.width(StarveilSpacing.xxs))
        RateToken(up.value, numberColor)
        Spacer(modifier = Modifier.width(StarveilSpacing.xxs))
        RateToken(up.unit, secondary)
    }
}

@Composable
private fun RateToken(text: String, color: Color) {
    Text(
        text = text,
        style = StarveilType.tileMono,
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.tileLineHeight(StarveilType.tileMono),
    )
}

/**
 * The one flag circle: the flag fills the clipped circle, a thin `line` edge
 * keeps the shape readable on any background. Without a flag the soft accent
 * bed carries the protocol short name, or the Nodes glyph when there is neither.
 */
@Composable
internal fun NodeIconCircle(
    flag: String?,
    protocol: ProfileType?,
    modifier: Modifier = Modifier,
    size: Dp = StarveilSpacing.homeIcon,
) {
    val flagSize = (size.value * 30f / 36f).sp
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(StarveilColors.accentSoft)
            .border(StarveilSpacing.hairline, StarveilColors.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            flag != null -> Text(
                text = flag,
                fontSize = flagSize,
                lineHeight = flagSize,
                maxLines = 1,
                softWrap = false,
            )
            protocol != null -> Text(
                text = protocolShortName(protocol),
                style = StarveilType.tileLabel.copy(fontWeight = FontWeight.Bold),
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
            )
            else -> Icon(
                imageVector = StarveilIcons.Nodes,
                contentDescription = null,
                tint = StarveilColors.ink2,
                modifier = Modifier.size(StarveilSpacing.homeNodeEmptyGlyph),
            )
        }
    }
}

private enum class ExitFreshness { FRESH, STALE, FAILED, PROBING, UNCONNECTED, CONNECTING }

@Composable
private fun ExitSubline(
    modeText: String,
    connected: Boolean,
    connecting: Boolean,
    exitAddress: String?,
    exitAtEpochMs: Long?,
    exitProbeFailed: Boolean,
    nowMs: Long,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val freshness = when {
        connecting -> ExitFreshness.CONNECTING
        !connected -> ExitFreshness.UNCONNECTED
        exitProbeFailed -> ExitFreshness.FAILED
        exitAddress == null -> ExitFreshness.PROBING
        else -> {
            val age = exitAtEpochMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: Long.MAX_VALUE
            if (age < EXIT_FRESH_MS) ExitFreshness.FRESH else ExitFreshness.STALE
        }
    }
    val dotColor = when (freshness) {
        ExitFreshness.FRESH -> StarveilColors.exitDotConnected
        ExitFreshness.STALE, ExitFreshness.FAILED -> StarveilColors.warn
        ExitFreshness.PROBING, ExitFreshness.CONNECTING -> StarveilColors.exitDotConnecting
        ExitFreshness.UNCONNECTED -> StarveilColors.ink2
    }
    val showMode = freshness == ExitFreshness.FRESH ||
        freshness == ExitFreshness.PROBING ||
        freshness == ExitFreshness.UNCONNECTED ||
        freshness == ExitFreshness.CONNECTING
    val exitWord = stringResource(R.string.dashboard_node_exit)
    val suffix = when (freshness) {
        ExitFreshness.STALE -> exitAtEpochMs?.let { at ->
            relativeAge(nowMs, at)?.let { ageText(it) }
        }?.let { "· $it" }
        ExitFreshness.FAILED -> "· " + stringResource(R.string.dashboard_node_exit_failed)
        else -> null
    }
    val bodyStyle = StarveilType.tileMeta
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth
        val dotPx = with(density) { StarveilSpacing.homeDotSize.toPx() }
        val xsPx = with(density) { StarveilSpacing.xs.toPx() }
        val style13 = StarveilType.tileIp
        val styleFloor = StarveilType.tileMono
        fun textWidthPx(text: String, style: TextStyle): Float =
            measurer.measure(text, style, maxLines = 1, softWrap = false).size.width.toFloat()
        val separator = " · "
        val modeWidth = if (showMode) {
            textWidthPx(modeText, bodyStyle) + textWidthPx(separator, bodyStyle)
        } else {
            0f
        }
        val address = exitAddress
        val hasAddress = address != null &&
            (freshness == ExitFreshness.FRESH ||
                freshness == ExitFreshness.STALE ||
                freshness == ExitFreshness.FAILED)
        val rowWidthPx = (maxWidthPx - modeWidth - dotPx - xsPx).coerceAtLeast(0f)
        val exitWidthPx = textWidthPx(exitWord, bodyStyle) + xsPx
        val addressFloorPx = if (hasAddress) textWidthPx(address!!, styleFloor) else 0f
        val suffixWidthPx = if (suffix != null) textWidthPx(suffix, bodyStyle) else 0f
        val fontScale = density.fontScale
        // The exit word is a luxury: when the IP would lose its ends to keep
        // it, drop the word and give the address the room (IP is compressed
        // only after the word is gone; the rate readout is fixed).
        val showExitWord = freshness == ExitFreshness.FRESH && address != null &&
            exitWidthPx + addressFloorPx <= rowWidthPx
        val leadWidthPx = if (showExitWord) exitWidthPx else 0f
        val naturalSuffixTotal = if (suffix != null) {
            leadWidthPx + textWidthPx(address ?: "", style13) + xsPx + suffixWidthPx
        } else {
            0f
        }
        val suffixAtFloorTotal = if (suffix != null) {
            leadWidthPx + addressFloorPx + xsPx + suffixWidthPx
        } else {
            0f
        }
        val suffixMaxWidth: Dp? = if (suffix != null && address != null &&
            naturalSuffixTotal > rowWidthPx && suffixAtFloorTotal > rowWidthPx
        ) {
            val availablePx = (rowWidthPx - leadWidthPx - xsPx - addressFloorPx - 0.5f)
                .coerceAtLeast(0f)
            with(density) { availablePx.toDp() }
        } else {
            null
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showMode) {
                Text(
                    text = modeText,
                    style = bodyStyle,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.tileLineHeight(bodyStyle),
                )
                Text(
                    text = separator,
                    style = bodyStyle,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.tileLineHeight(bodyStyle),
                )
            }
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.homeDotSize)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            when {
                hasAddress -> {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onCopy(address!!) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showExitWord) {
                            Text(
                                text = exitWord,
                                style = bodyStyle,
                                color = StarveilColors.ink2,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.tileLineHeight(bodyStyle),
                            )
                            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                        }
                        AdaptiveAddressText(
                            address = address!!,
                            modifier = Modifier.weight(1f),
                        )
                        if (suffix != null) {
                            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                            Text(
                                text = suffix,
                                style = bodyStyle,
                                color = StarveilColors.warn,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = (if (suffixMaxWidth != null) {
                                    Modifier.widthIn(max = suffixMaxWidth)
                                } else {
                                    Modifier
                                }).tileLineHeight(bodyStyle),
                            )
                        }
                    }
                }
                freshness == ExitFreshness.FAILED -> Text(
                    text = stringResource(R.string.dashboard_node_exit_failed),
                    style = bodyStyle,
                    color = StarveilColors.warn,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).tileLineHeight(bodyStyle),
                )
                freshness == ExitFreshness.PROBING -> Text(
                    text = stringResource(R.string.dashboard_node_probing),
                    style = bodyStyle,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).tileLineHeight(bodyStyle),
                )
                freshness == ExitFreshness.CONNECTING -> Text(
                    text = stringResource(R.string.dashboard_node_connecting),
                    style = bodyStyle,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).tileLineHeight(bodyStyle),
                )
                else -> Text(
                    text = stringResource(R.string.dashboard_node_unconnected),
                    style = bodyStyle,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).tileLineHeight(bodyStyle),
                )
            }
        }
    }
}

/**
 * Subscription row, 80dp: quiet 12.5sp secondary title at x=14, fixed
 * `更新于 MM-dd HH:mm` at x=178, transparent refresh at x=314 with a 48dp
 * touch target; below it two 32dp brand-gradient rings with 4dp strokes and
 * 16dp icons, values 14sp bold, sublabels 11.5sp, vertical divider at x=164.
 */
@Composable
internal fun HomeSubscriptionRow(
    name: String?,
    multipleSubscriptions: Boolean = false,
    nameIsHost: Boolean = false,
    refreshable: Boolean,
    refreshedAt: Long?,
    refreshing: Boolean,
    usage: SubscriptionUserInfo?,
    todayUsed: Long?,
    updating: Boolean,
    nowMs: Long,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    protocol: ProfileType? = null,
    onEdit: (() -> Unit)? = null,
) {
    if (name == null) {
        NodeSourceRow(
            protocol = protocol,
            onEdit = onEdit,
            modifier = modifier,
        )
        return
    }

    val total = usage?.totalBytes
    val used = usage?.usedBytes
    val hasQuota = total != null && total > 0L
    val unlimited = total != null && total <= 0L
    val remaining = if (hasQuota) (total!! - (used ?: 0L)).coerceAtLeast(0L) else null
    val fraction = if (hasQuota && remaining != null) {
        (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val usageTitle = stringResource(R.string.dashboard_sub_usage_title)
    val headerTitle = if (multipleSubscriptions && !nameIsHost) name else usageTitle

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = StarveilSpacing.tileVerticalInset),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeSubHeader),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = headerTitle,
                style = StarveilType.tileSection,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).tileLineHeight(StarveilType.tileSection),
            )
            Text(
                text = subscriptionUpdatedText(
                    refreshable = refreshable,
                    refreshedAt = refreshedAt,
                ),
                style = StarveilType.tileMetaMono,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 9.sp,
                    maxFontSize = StarveilType.tileMetaMono.fontSize,
                ),
                modifier = Modifier
                    .width(StarveilSpacing.homeSubTrailingWidth)
                    .tileLineHeight(StarveilType.tileMetaMono),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            RefreshButton(
                enabled = refreshable && !refreshing,
                refreshing = refreshing,
                onRefresh = onRefresh,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeSubLower)
                .midHairline(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DimensionHalf(
                icon = StarveilIcons.Wave,
                progress = if (hasQuota) fraction else null,
                updating = updating,
                modifier = Modifier.weight(1f),
                main = {
                    when {
                        unlimited -> ValueText(stringResource(R.string.dashboard_sub_unlimited))
                        hasQuota && remaining != null -> ValueText(
                            text = stringResource(
                                R.string.dashboard_sub_remaining_value,
                                formatBytes(remaining),
                            ),
                        )
                        else -> ValueText(
                            text = todayUsed?.let { formatBytes(it) }
                                ?: stringResource(R.string.dashboard_usage_today_none),
                            mono = todayUsed != null,
                        )
                    }
                },
                sub = when {
                    unlimited -> null
                    hasQuota -> {
                        { SubLabel(stringResource(R.string.dashboard_sub_remaining)) }
                    }
                    else -> {
                        { SubLabel(stringResource(R.string.dashboard_sub_today)) }
                    }
                },
            )
            DimensionHalf(
                icon = StarveilIcons.Calendar,
                progress = null,
                updating = false,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = StarveilSpacing.cardInset),
                main = { ExpiryValue(usage = usage, refreshedAt = refreshedAt, nowMs = nowMs) },
                sub = { ExpiryLabel(usage = usage, refreshedAt = refreshedAt, nowMs = nowMs) },
            )
        }
    }
}

/** Manual-source state of row 2: same height, grid and rings as the subscription row. */
@Composable
private fun NodeSourceRow(
    protocol: ProfileType?,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val protocolName = protocol?.let(::protocolDisplayName)
    val protocolSubline = if (protocolName != null) {
        stringResource(R.string.dashboard_sub_source_manual_sub, protocolName)
    } else {
        stringResource(R.string.dashboard_sub_source_local_only)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = StarveilSpacing.tileVerticalInset),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeSubHeader),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard_sub_source_title),
                style = StarveilType.tileSection,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).tileLineHeight(StarveilType.tileSection),
            )
            Text(
                text = stringResource(R.string.dashboard_sub_source_local_config),
                style = StarveilType.tileMeta,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .width(StarveilSpacing.homeSubTrailingWidth)
                    .tileLineHeight(StarveilType.tileMeta),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            if (onEdit != null) {
                EditButton(onEdit = onEdit)
            } else {
                Spacer(modifier = Modifier.width(StarveilSpacing.homeSubHeader))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeSubLower)
                .midHairline(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DimensionHalf(
                icon = StarveilIcons.Wrench,
                progress = null,
                updating = false,
                modifier = Modifier.weight(1f),
                main = {
                    ValueText(stringResource(R.string.dashboard_sub_source_manual))
                },
                sub = { SubLabel(protocolSubline) },
            )
            DimensionHalf(
                icon = StarveilIcons.Shield,
                progress = null,
                updating = false,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = StarveilSpacing.cardInset),
                main = {
                    ValueText(stringResource(R.string.dashboard_sub_source_no_quota))
                },
                sub = { SubLabel(stringResource(R.string.dashboard_sub_source_not_updated)) },
            )
        }
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(
        text = text,
        style = StarveilType.tileLabel,
        color = StarveilColors.ink2,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 9.sp,
            maxFontSize = StarveilType.tileLabel.fontSize,
        ),
        modifier = Modifier.tileLineHeight(StarveilType.tileLabel),
    )
}

@Composable
internal fun RefreshButton(
    enabled: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    interactionSource: MutableInteractionSource? = null,
) {
    HeaderIconButton(
        enabled = enabled,
        description = stringResource(R.string.dashboard_sub_refresh),
        interactionSource = interactionSource,
        onClick = onRefresh,
    ) {
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(StarveilSpacing.homeRefreshGlyph),
                color = StarveilColors.ink2,
                strokeWidth = StarveilSpacing.hairline,
            )
        } else {
            Icon(
                imageVector = StarveilIcons.Refresh,
                contentDescription = null,
                tint = if (enabled) StarveilColors.ink2 else StarveilColors.ink2.copy(alpha = 0.35f),
                modifier = Modifier.size(StarveilSpacing.homeRefreshGlyph),
            )
        }
    }
}

@Composable
private fun EditButton(
    onEdit: () -> Unit,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    HeaderIconButton(
        enabled = enabled,
        description = stringResource(R.string.dashboard_sub_edit_node),
        interactionSource = interactionSource,
        onClick = onEdit,
    ) {
        Icon(
            imageVector = StarveilIcons.Pencil,
            contentDescription = null,
            tint = if (enabled) StarveilColors.ink2 else StarveilColors.ink2.copy(alpha = 0.35f),
            modifier = Modifier.size(StarveilSpacing.homeRefreshGlyph),
        )
    }
}

@Composable
private fun HeaderIconButton(
    enabled: Boolean,
    description: String,
    interactionSource: MutableInteractionSource?,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val fallbackInteraction = remember { MutableInteractionSource() }
    val interaction = interactionSource ?: fallbackInteraction
    val pressed by interaction.collectIsPressedAsState()
    // The 48dp touch target overflows the 18dp header slot without growing the
    // row or the panel; only the pressed state shows accentSoft.
    Box(
        modifier = Modifier
            .size(StarveilSpacing.homeSubHeader)
            .wrapContentSize(Alignment.Center, unbounded = true),
    ) {
        Box(
            modifier = Modifier
                .size(StarveilSpacing.homeRefreshTouch)
                .clip(CircleShape)
                .background(
                    if (pressed) StarveilColors.accentSoft else Color.Transparent,
                    CircleShape,
                )
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(color = StarveilColors.accentSoft),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun DimensionHalf(
    icon: ImageVector,
    progress: Float?,
    updating: Boolean,
    modifier: Modifier = Modifier,
    main: @Composable () -> Unit,
    sub: (@Composable () -> Unit)?,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SubscriptionRing(progress = progress, icon = icon)
        Spacer(modifier = Modifier.width(StarveilSpacing.homeIconTextGap))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            main()
            if (sub != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    sub()
                    if (updating) {
                        Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                        val updatingDesc = stringResource(R.string.dashboard_usage_updating)
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(StarveilSpacing.homeDotSize + StarveilSpacing.xxs)
                                .semantics { contentDescription = updatingDesc },
                            color = StarveilColors.ink2,
                            strokeWidth = StarveilSpacing.hairline,
                        )
                    }
                }
            }
        }
    }
}

/** The subscription anchor: a 32dp brand-gradient ring, 4dp stroke, 16dp glyph. */
@Composable
internal fun SubscriptionRing(
    progress: Float?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val trackColor = StarveilColors.segBg
    val strokeDp = StarveilSpacing.homeRingStroke
    val gradientColors = StarveilBrand.colors
    Box(
        modifier = modifier.size(StarveilSpacing.homeRingSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeDp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            val gradient = Brush.linearGradient(
                colors = gradientColors,
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            )
            val style = Stroke(width = stroke, cap = StrokeCap.Round)
            if (progress != null && progress < 1f) {
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = style,
                )
                if (progress > 0f) {
                    drawArc(
                        brush = gradient,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = style,
                    )
                }
            } else {
                drawArc(
                    brush = gradient,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = style,
                )
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = StarveilColors.accent,
            modifier = Modifier.size(StarveilSpacing.homeRingIcon),
        )
    }
}

/** 14sp bold main value: digits mono tnum, CJK sans; steps to 12.5 at 1.3 if needed. */
@Composable
private fun ValueText(
    text: String,
    mono: Boolean = false,
    color: Color = StarveilColors.ink,
) {
    val content = if (mono) AnnotatedString(text) else annotateDigits(text)
    AdaptiveValueText(
        content = content,
        candidates = if (mono) valueNumberTiers else valueTiers,
        color = color,
    )
}

@Composable
private fun ExpiryValue(
    usage: SubscriptionUserInfo?,
    refreshedAt: Long?,
    nowMs: Long,
) {
    val expire = usage?.expireEpochSeconds
    when {
        usage?.expireNever == true -> ValueText(stringResource(R.string.dashboard_sub_expire_never))
        expire != null && expire > 0L -> {
            val days = usage.daysLeft(nowMs / 1_000L)
            ValueText(
                text = if (days != null) {
                    stringResource(R.string.dashboard_sub_days_left, days.toInt())
                } else {
                    stringResource(R.string.dashboard_sub_expired)
                },
            )
        }
        usage != null && usage.totalBytes != null -> ValueText(
            stringResource(R.string.dashboard_sub_expire_not_provided),
        )
        else -> {
            val age = relativeAge(nowMs, refreshedAt ?: 0L)
            ValueText(
                text = age?.let { ageText(it) }
                    ?: stringResource(R.string.dashboard_sub_value_missing),
            )
        }
    }
}

@Composable
private fun ExpiryLabel(
    usage: SubscriptionUserInfo?,
    refreshedAt: Long?,
    nowMs: Long,
) {
    val expire = usage?.expireEpochSeconds
    when {
        usage?.expireNever == true -> Unit
        expire != null && expire > 0L -> Text(
            text = annotateDigits(
                stringResource(
                    R.string.dashboard_sub_expires_on,
                    formatExpiryDate(expire),
                ),
            ),
            style = StarveilType.tileLabel,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 9.sp,
                maxFontSize = StarveilType.tileLabel.fontSize,
            ),
            modifier = Modifier.tileLineHeight(StarveilType.tileLabel),
        )
        usage != null && usage.totalBytes != null -> Unit
        else -> {
            val label = if (relativeAge(nowMs, refreshedAt ?: 0L) != null) {
                stringResource(R.string.dashboard_sub_last_updated)
            } else {
                stringResource(R.string.dashboard_sub_never_refreshed)
            }
            Text(
                text = label,
                style = StarveilType.tileLabel,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 9.sp,
                    maxFontSize = StarveilType.tileLabel.fontSize,
                ),
                modifier = Modifier.tileLineHeight(StarveilType.tileLabel),
            )
        }
    }
}

@Composable
private fun subscriptionUpdatedText(
    refreshable: Boolean,
    refreshedAt: Long?,
): String {
    if (!refreshable) return stringResource(R.string.dashboard_sub_not_subscription)
    if (refreshedAt == null || refreshedAt <= 0L) {
        return stringResource(R.string.dashboard_sub_never_refreshed)
    }
    return stringResource(
        R.string.dashboard_sub_updated_at,
        formatUpdatedAt(refreshedAt),
    )
}

/** Absolute update stamp: `MM-dd HH:mm` in the device's own zone. */
internal fun formatUpdatedAt(epochMs: Long): String =
    UPDATED_AT_PATTERN.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMs))

private val UPDATED_AT_PATTERN: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)

@Composable
private fun ageText(age: RelativeAge): String = when (age.bucket) {
    RelativeBucket.JUST_NOW -> stringResource(R.string.dashboard_fresh_now)
    RelativeBucket.MINUTES -> stringResource(R.string.dashboard_fresh_minutes, age.value.toInt())
    RelativeBucket.HOURS -> stringResource(R.string.dashboard_fresh_hours, age.value.toInt())
    RelativeBucket.YESTERDAY -> stringResource(R.string.dashboard_fresh_days, 1)
    RelativeBucket.DAYS -> stringResource(R.string.dashboard_fresh_days, age.value.toInt())
}

private val valueTiers: List<TextStyle>
    get() = listOf(
        StarveilType.tileValue,
        StarveilType.tileValue.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
    )

private val valueNumberTiers: List<TextStyle>
    get() = listOf(
        StarveilType.tileValueNumber,
        StarveilType.tileValueNumber.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
    )

/** Picks the largest tier that fits the width; falls back to the last tier with an ellipsis. */
@Composable
private fun AdaptiveValueText(
    content: AnnotatedString,
    candidates: List<TextStyle>,
    modifier: Modifier = Modifier,
    color: Color = StarveilColors.ink,
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth
        val style = remember(content, maxWidthPx, density.fontScale, candidates) {
            if (!constraints.hasBoundedWidth || maxWidthPx <= 0) {
                candidates.first()
            } else {
                candidates.firstOrNull { candidate ->
                    measurer.measure(content, candidate, maxLines = 1, softWrap = false).size.width <= maxWidthPx
                } ?: candidates.last()
            }
        }
        Text(
            text = content,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.tileLineHeight(style),
        )
    }
}

/**
 * History row, 52dp: two compact columns on the six-line grid. Left flag 28 at
 * x=14, text x=50; right flag x=178, text x=214. Name 14sp middle-ellipsized,
 * subline 11.5sp `protocol · last use` with the graded latency as coloured text
 * at the subline's right end (no separate pill, no "in use" marker).
 */
@Composable
internal fun HomeHistoryRow(
    nodes: List<RecentNodeUi>,
    onSelect: (Long) -> Unit,
    nowMs: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier,
) {
    if (nodes.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = stringResource(R.string.dashboard_recent_empty),
                style = StarveilType.tileMeta,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.tileLineHeight(StarveilType.tileMeta),
            )
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .midHairline(),
    ) {
        nodes.take(2).forEachIndexed { index, node ->
            HistoryColumn(
                node = node,
                nowMs = nowMs,
                onClick = { onSelect(node.profile.id) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(
                        // The left column starts on the panel's text line
                        // (x=14 already); the right column starts on the
                        // divider's line, x=164 + 14.
                        start = if (index == 0) StarveilSpacing.none else StarveilSpacing.cardInset,
                        end = if (index == 0) StarveilSpacing.sm else StarveilSpacing.cardInset,
                    ),
            )
        }
        if (nodes.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HistoryColumn(
    node: RecentNodeUi,
    nowMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = node.profile.displayName().ifBlank { node.profile.name }
    val (flag, rawName) = splitNodeFlag(label)
    Column(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NodeIconCircle(
                flag = flag,
                protocol = node.profile.type,
                size = StarveilSpacing.homeHistoryIcon,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.homeHistoryTextGap))
            MiddleEllipsisText(
                text = rawName,
                style = StarveilType.tileTitle,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HistorySubline(
                protocol = protocolShortName(node.profile.type),
                age = relativeAge(nowMs, node.atEpochMs),
                subscriptionName = node.subscriptionName,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            HistoryLatencyText(health = node.health)
        }
    }
}

/**
 * The history subline, never truncated: protocol and separator stay whole.
 *
 * A relative age keeps the whole `protocol · time` line and only steps its
 * type down if font scale 1.3 leaves it no room. Without a timestamp the
 * subscription name gives way first, middle-ellipsized so both ends stay.
 */
@Composable
internal fun HistorySubline(
    protocol: String,
    age: RelativeAge?,
    subscriptionName: String?,
    modifier: Modifier = Modifier,
) {
    val separator = " · "
    if (age != null) {
        Text(
            text = annotateDigits(protocol + separator + historyAgeText(age)),
            style = StarveilType.tileMeta,
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 9.sp,
                maxFontSize = StarveilType.tileMeta.fontSize,
            ),
            modifier = modifier.tileLineHeight(StarveilType.tileMeta),
        )
    } else {
        val fallback = subscriptionName ?: stringResource(R.string.dashboard_history_manual)
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$protocol$separator",
                style = StarveilType.tileMeta,
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.tileLineHeight(StarveilType.tileMeta),
            )
            MiddleEllipsisText(
                text = fallback,
                style = StarveilType.tileMeta,
                color = StarveilColors.ink2,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun historyAgeText(age: RelativeAge): String = when (age.bucket) {
    RelativeBucket.JUST_NOW -> stringResource(R.string.dashboard_history_just_now)
    RelativeBucket.MINUTES -> stringResource(R.string.dashboard_history_minutes, age.value.toInt())
    RelativeBucket.HOURS -> stringResource(R.string.dashboard_history_hours, age.value.toInt())
    RelativeBucket.YESTERDAY -> stringResource(R.string.dashboard_history_yesterday)
    RelativeBucket.DAYS -> stringResource(R.string.dashboard_history_days, age.value.toInt())
}

/** The history latency as graded coloured text at the subline's right end. */
@Composable
private fun HistoryLatencyText(health: NodeHealth?) {
    val emaMs = health?.emaMs
    val failure = emaMs == null
    val tone = if (failure) {
        StarveilColors.err
    } else {
        latencyColor(latencyGrade(emaMs, health.isReliable()))
    }
    Text(
        text = emaMs?.let { "$it ms" } ?: stringResource(R.string.dashboard_recent_untested),
        style = StarveilType.tileMetaMono,
        color = tone,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.tileLineHeight(StarveilType.tileMetaMono),
    )
}

/**
 * The node row's latency pill: fixed 50dp visual width, 20dp visual height,
 * with a 50×48dp touch target overflowing the row without changing its height.
 */
@Composable
internal fun HomeLatencyPill(
    health: NodeHealth?,
    connecting: Boolean = false,
    testing: Boolean = false,
    onRetest: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    touchModifier: Modifier = Modifier,
) {
    val measuring = connecting || testing
    val emaMs = health?.emaMs
    val failure = !measuring && emaMs == null
    val tone = when {
        measuring -> StarveilColors.ink2
        failure -> StarveilColors.err
        else -> latencyColor(latencyGrade(emaMs, health?.isReliable() ?: true))
    }
    val label = when {
        measuring -> stringResource(R.string.dashboard_latency_testing)
        emaMs != null -> "$emaMs ms"
        else -> stringResource(R.string.dashboard_latency_retest)
    }
    val clickable = !measuring && onRetest != null
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(StarveilSpacing.homeNodePillWidth, StarveilSpacing.homePillHeight)
            .wrapContentSize(Alignment.Center, unbounded = true),
    ) {
        Box(
            modifier = touchModifier
                .size(StarveilSpacing.homeNodePillWidth, StarveilSpacing.touchTarget)
                .clip(CircleShape)
                .then(
                    if (clickable) {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = onRetest!!,
                        )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            StarveilLatencyPill(
                label = label,
                tone = tone,
                failure = failure,
                width = StarveilSpacing.homeNodePillWidth,
                measuring = measuring,
                onClick = null,
            )
        }
    }
}

/** The picker / list pill (56dp): unchanged from the R round. */
@Composable
internal fun LatencyPill(
    health: NodeHealth?,
    connecting: Boolean = false,
    testing: Boolean = false,
    onRetest: (() -> Unit)? = null,
) {
    val measuring = connecting || testing
    val emaMs = health?.emaMs
    val failure = !measuring && emaMs == null
    val tone = when {
        measuring -> StarveilColors.ink2
        failure -> StarveilColors.err
        else -> latencyColor(latencyGrade(emaMs, health?.isReliable() ?: true))
    }
    StarveilLatencyPill(
        label = when {
            measuring -> stringResource(R.string.dashboard_latency_testing)
            emaMs != null -> "$emaMs ms"
            else -> stringResource(R.string.dashboard_latency_retest)
        },
        tone = tone,
        failure = failure,
        width = StarveilSpacing.nodePillWidth,
        measuring = measuring,
        onClick = if (measuring) null else onRetest,
    )
}

/**
 * Keeps a tile line's layout height at its style's line height even when the
 * font's fallback metrics are taller (CJK runs at font scale 1.3 measure about
 * 1.45em). The glyphs are still measured unbounded and centred, so their ink
 * draws inside the line box instead of being clipped by a tight parent.
 */
@Composable
private fun Modifier.tileLineHeight(style: TextStyle): Modifier {
    if (!style.lineHeight.isSp) return this
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    if (lineHeight.value <= 0f) return this
    return this
        .height(lineHeight)
        .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
}

/**
 * A name that keeps both ends, measured against the space it actually has.
 *
 * The tail is favoured: a node name's suffix (city, port) identifies it more
 * often than the repeated middle does. Width is measured with the real style
 * and font scale, so the ellipsis is decided by pixels, not by a guess at
 * characters per dp.
 */
@Composable
internal fun MiddleEllipsisText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth
        val shown = remember(text, maxWidthPx, style, density.fontScale) {
            if (!constraints.hasBoundedWidth || maxWidthPx <= 0) {
                text
            } else {
                val full = measurer.measure(text, style, maxLines = 1, softWrap = false)
                if (full.size.width <= maxWidthPx) {
                    text
                } else {
                    val count = text.codePointCount(0, text.length)
                    var result = "…"
                    for (keep in count downTo 2) {
                        val candidate = middleEllipsis(text, keep)
                        val width = measurer.measure(candidate, style, maxLines = 1, softWrap = false).size.width
                        if (width <= maxWidthPx) {
                            result = candidate
                            break
                        }
                    }
                    result
                }
            }
        }
        Text(
            text = shown,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.tileLineHeight(style),
        )
    }
}

/**
 * The exit address subline: 13.5sp down to a 12.5sp floor, then a middle
 * ellipsis that keeps both head and tail. Never wraps, never tail-clips.
 */
@Composable
private fun AdaptiveAddressText(
    address: String,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth
        val style13 = StarveilType.tileIp
        val style12 = StarveilType.tileMono
        val (shown, style) = remember(address, maxWidthPx, density.fontScale) {
            if (!constraints.hasBoundedWidth || maxWidthPx <= 0) {
                address to style13
            } else {
                val full13 = measurer.measure(address, style13, maxLines = 1, softWrap = false)
                if (full13.size.width <= maxWidthPx) {
                    address to style13
                } else {
                    val full12 = measurer.measure(address, style12, maxLines = 1, softWrap = false)
                    if (full12.size.width <= maxWidthPx) {
                        address to style12
                    } else {
                        val count = address.codePointCount(0, address.length)
                        var result = "…"
                        for (keep in count downTo 2) {
                            val candidate = middleEllipsis(address, keep)
                            val width = measurer.measure(
                                candidate,
                                style12,
                                maxLines = 1,
                                softWrap = false,
                            ).size.width
                            if (width <= maxWidthPx) {
                                result = candidate
                                break
                            }
                        }
                        result to style12
                    }
                }
            }
        }
        Text(
            text = shown,
            style = style,
            color = StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.tileLineHeight(style),
        )
    }
}

/** Splits a leading flag token from the node name; the flag is laid out as an icon. */
internal fun splitNodeFlag(label: String): Pair<String?, String> {
    val trimmed = label.trim()
    val space = trimmed.indexOf(' ')
    if (space > 0) {
        val first = trimmed.substring(0, space)
        val hasFlag = first.codePoints().anyMatch { it in 0x1F1E6..0x1F1FF }
        if (hasFlag) return first to trimmed.substring(space + 1).trimStart()
    }
    return null to trimmed
}

/**
 * Splits the name into a shrinkable head and an unshrunk tail: a port suffix
 * like "-443" stays whole while the head takes all remaining width and shows
 * as much as it can before the ellipsis.
 */
internal fun splitNodeNameTail(name: String): Pair<String, String> {
    val trimmed = name.trimEnd()
    val portMatch = Regex("^(.*?)([-:][0-9]{2,5})$").matchEntire(trimmed)
    if (portMatch != null && portMatch.groupValues[1].isNotEmpty()) {
        return portMatch.groupValues[1] to portMatch.groupValues[2]
    }
    val space = trimmed.lastIndexOf(' ')
    if (space > 0 && space < trimmed.lastIndex) {
        return trimmed.substring(0, space) to trimmed.substring(space)
    }
    return trimmed to ""
}

/**
 * The tile's name, with the two blanks that are not a node.
 *
 * A display name is a flag plus a name; a profile whose name is empty renders
 * as the flag alone. In auto mode the honest label is the mode, not an empty
 * string.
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

internal fun protocolShortName(type: ProfileType): String = when (type) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "SS"
    ProfileType.HYSTERIA2 -> "HY2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WG"
    ProfileType.OTHER -> "?"
}

/** Full protocol name for the manual-source subline; null when unknown. */
internal fun protocolDisplayName(type: ProfileType): String? = when (type) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "Shadowsocks"
    ProfileType.HYSTERIA2 -> "Hysteria2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WireGuard"
    ProfileType.OTHER -> null
}

/** One second, only while the tunnel is up: the clock is the only ticker here. */
@Composable
internal fun rememberOneSecondNow(startedAt: Long, ticking: Boolean): Long {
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

internal enum class RelativeBucket { JUST_NOW, MINUTES, HOURS, YESTERDAY, DAYS }

internal data class RelativeAge(val bucket: RelativeBucket, val value: Long)

/** Age of [atMs] relative to [nowMs]; null when there is no timestamp. */
internal fun relativeAge(nowMs: Long, atMs: Long): RelativeAge? {
    if (atMs <= 0L) return null
    val seconds = ((nowMs - atMs).coerceAtLeast(0L)) / 1_000L
    return when {
        seconds < 60L -> RelativeAge(RelativeBucket.JUST_NOW, 0L)
        seconds < 3_600L -> RelativeAge(RelativeBucket.MINUTES, seconds / 60L)
        seconds < 86_400L -> RelativeAge(RelativeBucket.HOURS, seconds / 3_600L)
        seconds < 172_800L -> RelativeAge(RelativeBucket.YESTERDAY, 1L)
        else -> RelativeAge(RelativeBucket.DAYS, seconds / 86_400L)
    }
}

/** Marks every numeric run with the mono face and tabular digits. */
internal fun annotateDigits(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    var i = 0
    while (i < text.length) {
        if (text[i].isDigit()) {
            val start = i
            while (i < text.length && (text[i].isDigit() || text[i] == '.' || text[i] == ',')) i++
            addStyle(
                SpanStyle(
                    fontFamily = MonoFamily,
                    fontFeatureSettings = "tnum",
                ),
                start,
                i,
            )
        } else {
            i++
        }
    }
}

/** Expiry date as yyyy-MM-dd in the device's zone. */
internal fun formatExpiryDate(epochSeconds: Long): String =
    Instant.ofEpochSecond(epochSeconds)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .toString()

/**
 * A string cut in the middle, by code points.
 *
 * The head keeps a little more than the tail: a node name's protocol prefix
 * and its endpoint are both identifying, while the middle is usually a city
 * repeated. A surrogate pair is never split.
 */
internal fun middleEllipsis(text: String, maxCodePoints: Int): String =
    com.justnpcx.starveil.core.ui.components.middleEllipsis(text, maxCodePoints)

private const val EXIT_FRESH_MS = 60_000L
