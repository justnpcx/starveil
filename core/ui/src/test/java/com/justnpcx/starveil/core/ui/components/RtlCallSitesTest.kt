package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-06 call-site screenshots in core/ui: EntryRow's chevron goes through the
 * auto-mirrored helper; the already-mirrored Segmented / NodeRow / SwipeDelete
 * components are captured in RTL to show they were not double-mirrored.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RtlCallSitesTest {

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
    fun `entry row chevron renders in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        StarveilEntryRow(
                            title = "Everything else",
                            value = "Proxy",
                            onClick = {},
                            modifier = Modifier.fillMaxWidth().padding(StarveilSpacing.pageMargin),
                        )
                    }
                }
            }
        }
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-chevron-entryrow-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-entryrow-rtl")
    }

    @Test
    fun `already mirrored segmented node row and swipe delete stay correct in RTL`() {
        var direction by mutableStateOf(LayoutDirection.Rtl)
        var page by mutableStateOf(0)
        val profile = Profile(
            id = 1L,
            name = "HK-HKT-IPv6-Vision-443",
            type = ProfileType.VLESS,
            server = "node.example",
            port = 443,
            country = "JP",
        )
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (page) {
                            0 -> Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(StarveilSpacing.pageMargin),
                            ) {
                                StarveilSegmented(
                                    options = listOf("Direct", "Rule", "Global"),
                                    selectedIndex = 0,
                                    onSelect = {},
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            1 -> StarveilNodeRow(
                                profile = profile,
                                selected = false,
                                onClick = {},
                                modifier = Modifier.padding(StarveilSpacing.pageMargin).testTag("node-row"),
                                favorite = true,
                                onFavorite = {},
                            )
                            else -> Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(StarveilSpacing.pageMargin),
                            ) {
                                SwipeDeleteRow(
                                    onDelete = {},
                                    modifier = Modifier.fillMaxWidth().testTag("swipe-row"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(StarveilSpacing.rowHeight)
                                            .background(StarveilColors.card)
                                            .testTag("row-content"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        capture("c2-regression-segmented-rtl")
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-regression-segmented-ltr")

        // NodeRow in RTL.
        direction = LayoutDirection.Rtl
        page = 1
        rule.waitForIdle()
        capture("c2-regression-noderow-rtl")

        // SwipeDeleteRow dragged part-way in RTL: the red zone is on the start
        // (left) side and the row content moves right.
        page = 2
        rule.waitForIdle()
        rule.onNodeWithTag("row-content").performTouchInput {
            down(center)
            moveBy(Offset(220f, 0f))
        }
        rule.waitForIdle()
        capture("c2-regression-swipedel-rtl")
    }
}
