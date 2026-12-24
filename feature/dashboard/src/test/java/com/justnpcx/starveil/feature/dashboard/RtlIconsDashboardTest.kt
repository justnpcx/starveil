package com.justnpcx.starveil.feature.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-06 call site in the dashboard: the picker's Manage row chevron mirrors in
 * RTL through the auto-mirrored helper.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RtlIconsDashboardTest {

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
    fun `picker manage chevron renders in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        val profile = Profile(
            id = 1L,
            name = "Tokyo-01",
            type = ProfileType.VLESS,
            server = "node.example",
            port = 443,
            country = "JP",
        )
        val health = NodeHealth(
            samples = emptyList(),
            emaMs = 142L,
            availabilityPct = 100f,
            band = AvailabilityBand.GOOD,
            collecting = false,
        )
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        PickerContent(
                            nodes = listOf(PickerNodeUi(profile, health)),
                            groups = emptyList(),
                            recent = emptyList(),
                            selectedId = null,
                            auto = false,
                            autoLabel = null,
                            autoMs = null,
                            onSelect = {},
                            onAuto = {},
                            onManage = {},
                            onRetest = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        capture("c2-chevron-picker-manage-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-picker-manage-rtl")
    }
}
