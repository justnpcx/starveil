package com.justnpcx.starveil.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ThemeMode
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.PureBlackPalette
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** z71 J3: the widget resolves the same palettes as the app, including pure black. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class J3WidgetPureBlackTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-j-20261230").apply { mkdirs() }
    }

    private fun captureDecor(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun renderWidget(
        name: String,
        connected: Boolean,
        pureBlack: Boolean,
        themeMode: ThemeMode,
    ): Bitmap {
        val result = runBlocking {
            GlanceRemoteViews().compose(
                context = context,
                size = DpSize(160.dp, 72.dp),
            ) {
                WidgetContent(
                    connected = connected,
                    pureBlack = pureBlack,
                    themeMode = themeMode,
                    stateText = "已连接",
                    actionText = "点按断开",
                )
            }
        }
        val parent = FrameLayout(context)
        val view = result.remoteViews.apply(context, parent)
        val density = context.resources.displayMetrics.density
        val width = (160f * density).toInt()
        val height = (72f * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    @Test
    fun `widget colours mirror the app palettes including pure black`() {
        val light = widgetColors(dark = false, pureBlack = false)
        val dark = widgetColors(dark = true, pureBlack = false)
        val black = widgetColors(dark = true, pureBlack = true)

        assertEquals(LightPalette.card.toArgbLong(), light.surface)
        assertEquals(LightPalette.ok.toArgbLong(), light.dotConnected)
        assertEquals(LightPalette.ink3.toArgbLong(), light.dotIdle)
        assertEquals(LightPalette.ink.toArgbLong(), light.strong)
        assertEquals(LightPalette.ink2.toArgbLong(), light.dim)

        assertEquals(DarkPalette.card.toArgbLong(), dark.surface)
        assertEquals(DarkPalette.ok.toArgbLong(), dark.dotConnected)
        assertEquals(DarkPalette.ink3.toArgbLong(), dark.dotIdle)
        assertEquals(DarkPalette.ink2.toArgbLong(), dark.dim)

        assertEquals("pure black widget surface is #000000", 0xFF000000L, black.surface)
        assertEquals("pure black matches App PureBlackPalette.bg", PureBlackPalette.bg.toArgbLong(), black.surface)
        assertEquals("pure black keeps dark dot", dark.dotConnected, black.dotConnected)
        assertEquals("pure black keeps dark strong ink", dark.strong, black.strong)
        assertEquals("pure black keeps dark dim ink", dark.dim, black.dim)
    }

    @Test
    fun `pure black widget surface matches the app pure black first frame`() {
        rule.setContent {
            StarveilTheme(darkTheme = true, pureBlack = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg))
            }
        }
        captureDecor("j3-app-pureblack-bg-1.0-zh-Hans-ltr-pureblack")
        val appBitmap = rule.activity.window.decorView.let { view ->
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            bmp
        }
        val appPixel = appBitmap.getPixel(appBitmap.width / 2, appBitmap.height / 2)

        val widget = renderWidget(
            name = "j3-widget-pureblack-1.0-zh-Hans-ltr-pureblack",
            connected = true,
            pureBlack = true,
            themeMode = ThemeMode.DARK,
        )
        val widgetPixel = widget.getPixel(widget.width / 2, widget.height / 2)
        assertEquals("widget pure black == app pure black", appPixel, widgetPixel)
        assertEquals("widget pure black == #000000", 0xFF000000.toInt(), widgetPixel)
    }

    @Test
    fun `dark and light widget surfaces follow the palette`() {
        val dark = renderWidget(
            name = "j3-widget-dark-1.0-zh-Hans-ltr-dark",
            connected = false,
            pureBlack = false,
            themeMode = ThemeMode.DARK,
        )
        val light = renderWidget(
            name = "j3-widget-light-1.0-zh-Hans-ltr-light",
            connected = true,
            pureBlack = false,
            themeMode = ThemeMode.LIGHT,
        )
        assertEquals(
            DarkPalette.card.toArgbLong().toInt(),
            dark.getPixel(dark.width / 2, dark.height / 2),
        )
        assertEquals(
            LightPalette.card.toArgbLong().toInt(),
            light.getPixel(light.width / 2, light.height / 2),
        )
    }

    private fun androidx.compose.ui.graphics.Color.toArgbLong(): Long =
        this.toArgb().toLong() and 0xFFFFFFFFL
}
