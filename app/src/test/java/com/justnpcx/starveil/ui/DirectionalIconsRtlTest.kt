package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-06 call sites in the app module: the shell Back action (both small and
 * large-font branches), the Hub/About chevrons, the External hub icon, plus
 * the already-mirrored nav bar regression capture.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DirectionalIconsRtlTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-c-2026-12-24").apply { mkdirs() }
    }

    private fun capture(name: String) {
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

    @Test
    fun `shell back, hub and about chevrons, external icon and nav bar render in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var page by mutableStateOf(0)
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalDensity provides Density(base.density, scale),
            ) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (page) {
                            0 -> StarveilTopBar(
                                title = "Custom rules",
                                topLevelTitle = false,
                                showBack = true,
                                onBack = {},
                                actions = null,
                            )
                            1 -> HubRow(
                                icon = StarveilIcons.Activity,
                                title = "Diagnostics",
                                subtitle = "Run the built-in checks",
                                onClick = {},
                            )
                            2 -> HubAboutRow(
                                title = "About",
                                subtitle = "Version, licence and source",
                                onClick = {},
                            )
                            3 -> AboutRow(
                                icon = StarveilIcons.Activity,
                                title = "Check for updates",
                                value = "Up to date",
                                onClick = {},
                            )
                            4 -> HubRow(
                                icon = StarveilIcons.External,
                                title = "Export full bundle",
                                subtitle = "Build a diagnostics file",
                                onClick = {},
                            )
                            else -> Column(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.weight(1f))
                                StarveilNavBar(currentRoute = "dashboard", onSelect = {})
                            }
                        }
                    }
                }
            }
        }

        // Shell Back: small font (1.0) and large font (2.0) both branches.
        page = 0
        scale = 1.0f
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-back-shell-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-back-shell-rtl")
        scale = 2.0f
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-back-shell-2.0-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-back-shell-2.0-rtl")
        scale = 1.0f

        // HubRow chevron.
        page = 1
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-chevron-hubrow-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-hubrow-rtl")

        // HubAboutRow chevron.
        page = 2
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-chevron-hubabout-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-hubabout-rtl")

        // AboutRow chevron.
        page = 3
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-chevron-about-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-about-rtl")

        // HubRow External icon.
        page = 4
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-external-hubrow-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-external-hubrow-rtl")

        // Already-mirrored nav bar regression.
        page = 5
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-regression-navbar-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-regression-navbar-rtl")
    }
}
