package com.justnpcx.starveil.widget

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceId
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.model.ThemeMode
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.PureBlackPalette
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.feature.dashboard.ConnectionController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

/**
 * The home-screen widget: connection state, and one tap to toggle it.
 *
 * Deliberately the same job as the tile, not a second information surface. A
 * 2×1 cell holds a state and an action; anything more would be a 4×2 widget
 * pretending to be a dashboard.
 *
 * It cannot observe anything — a widget is RemoteViews, rendered by the
 * launcher — so the process that owns the state pushes to it. See
 * [com.justnpcx.starveil.StarveilApp]: while the tunnel is up this process is
 * alive by definition, because the VPN service runs in it.
 */
class StarveilWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
        val connected = entry.kernelBridge().state.first() == KernelState.Running
        val prefs = entry.preferences()
        val pureBlack = prefs.pureBlack.first()
        val themeMode = prefs.themeMode.first()
        val stateText = context.getString(
            if (connected) R.string.widget_connected else R.string.widget_disconnected,
        )
        val actionText = context.getString(
            if (connected) R.string.widget_tap_disconnect else R.string.widget_tap_connect,
        )

        provideContent {
            WidgetContent(
                connected = connected,
                pureBlack = pureBlack,
                themeMode = themeMode,
                stateText = stateText,
                actionText = actionText,
            )
        }
    }
}

/** J3: resolved widget colours, mirrored from core/ui/theme/Palette.kt. */
internal data class WidgetColors(
    val surface: Long,
    val dotConnected: Long,
    val dotIdle: Long,
    val strong: Long,
    val dim: Long,
)

private fun Color.argbLong(): Long = Integer.toUnsignedLong(toArgb())

/**
 * J3: the widget lives outside Compose's theme, so it resolves the same palette
 * the app uses — including the pure-black surface that mirrors DarkPalette.
 * K: the values are read from the palette tokens, never written as hex here.
 */
internal fun widgetColors(dark: Boolean, pureBlack: Boolean): WidgetColors {
    if (!dark) {
        return WidgetColors(
            surface = LightPalette.card.argbLong(),
            dotConnected = LightPalette.ok.argbLong(),
            dotIdle = LightPalette.ink3.argbLong(),
            strong = LightPalette.ink.argbLong(),
            dim = LightPalette.ink2.argbLong(),
        )
    }
    return WidgetColors(
        surface = (if (pureBlack) PureBlackPalette.bg else DarkPalette.card).argbLong(),
        dotConnected = DarkPalette.ok.argbLong(),
        dotIdle = DarkPalette.ink3.argbLong(),
        strong = LightPalette.bg.argbLong(),
        dim = DarkPalette.ink2.argbLong(),
    )
}

@SuppressLint("LocalContextConfigurationRead")
@Composable
internal fun WidgetContent(
    connected: Boolean,
    pureBlack: Boolean,
    themeMode: ThemeMode,
    stateText: String,
    actionText: String,
) {
    // The glass palette, spelled out: Glance has its own theming, and a widget
    // is a RemoteViews tree that cannot read a CompositionLocal. These are the
    // resolved values from core/ui/theme/Palette.kt — the translucent card
    // material resolved over the page, so the widget stays readable on any
    // wallpaper.
    // The widget lives outside Compose's theme, so it reads the night mode
    // itself. These are the Z13 cool-grey tokens, mirrored from Palette.kt.
    val systemDark = (LocalContext.current.resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val resolved = widgetColors(dark, pureBlack && dark)
    val surface = ColorProvider(Color(resolved.surface))
    val dot = ColorProvider(
        Color(if (connected) resolved.dotConnected else resolved.dotIdle),
    )
    val strong = ColorProvider(Color(resolved.strong))
    val dim = ColorProvider(Color(resolved.dim))

    // B1 P1-2: Glance 1.2.0 Text has no overflow parameter, so the two
    // single-line labels are ellipsized against the real widget width before
    // they are handed to the launcher's TextView (never silently clipped).
    val widgetSize = LocalSize.current
    val metrics = LocalContext.current.resources.displayMetrics
    val contentWidthPx = ((widgetSize.width.value - 24f) * metrics.density).toInt()
    val stateRowWidthPx = contentWidthPx - (16f * metrics.density).toInt()
    val stateShown = ellipsizeWidgetLine(
        text = stateText,
        maxWidthPx = stateRowWidthPx,
        textSizePx = 13f * metrics.scaledDensity,
    )
    val actionShown = ellipsizeWidgetLine(
        text = actionText,
        maxWidthPx = contentWidthPx,
        textSizePx = 11f * metrics.scaledDensity,
    )

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(surface)
            .cornerRadius(StarveilSpacing.lg)
            .padding(StarveilSpacing.md)
            // The whole card is the target, not a small button inside it: a
            // widget cell is already a small thing to hit.
            .clickable(actionRunCallback<ToggleAction>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(StarveilSpacing.sm)
                    .background(dot)
                    .cornerRadius(StarveilSpacing.xs),
            ) {}
            Spacer(modifier = GlanceModifier.width(StarveilSpacing.sm))
            Text(
                text = stateShown,
                style = TextStyle(
                    color = strong,
                    fontSize = com.justnpcx.starveil.core.ui.theme.StarveilType.navLabel.fontSize,
                    fontWeight = FontWeight.Medium,
                    fontFamily = androidx.glance.text.FontFamily.SansSerif,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = GlanceModifier.height(StarveilSpacing.widgetLineGap))
        Text(
            text = actionShown,
            style = TextStyle(
                color = dim,
                fontSize = com.justnpcx.starveil.core.ui.theme.StarveilType.caption.fontSize,
                fontFamily = androidx.glance.text.FontFamily.SansSerif,
            ),
            maxLines = 1,
        )
    }
}

/** B1 P1-2: ellipsize one widget line to the available width in pixels. */
internal fun ellipsizeWidgetLine(text: String, maxWidthPx: Int, textSizePx: Float): String {
    if (maxWidthPx <= 0 || textSizePx <= 0f) return text
    val paint = android.text.TextPaint().apply { textSize = textSizePx }
    val maxWidth = maxWidthPx.toFloat()
    if (paint.measureText(text) <= maxWidth) return text
    val ellipsis = "\u2026"
    val ellipsisWidth = paint.measureText(ellipsis)
    var end = text.length
    while (end > 0 && paint.measureText(text, 0, end) + ellipsisWidth > maxWidth) {
        end--
    }
    return text.substring(0, end).trimEnd() + ellipsis
}

/**
 * Toggle, from the widget.
 *
 * Runs in the app process (started on demand if it was not running), through
 * the same controller the dashboard and the tile use — so the Kill Switch and
 * the per-app rules behave identically no matter which surface was tapped.
 */
class ToggleAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entry = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
        val kernel = entry.kernelBridge()
        if (kernel.state.value == KernelState.Running) {
            entry.connectionController().disconnect()
        } else {
            entry.connectionController().connect()
        }
        StarveilWidget().update(context, glanceId)
    }
}

class StarveilWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StarveilWidget()
}

/** Hilt bridge: a widget receiver is not an injection target here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun kernelBridge(): KernelBridge
    fun connectionController(): ConnectionController
    fun preferences(): PreferencesRepository
}
