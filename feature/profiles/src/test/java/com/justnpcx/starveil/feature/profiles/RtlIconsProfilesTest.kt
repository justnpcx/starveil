package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.subscription.LinkPreview
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-06 call sites in feature/profiles: the add panel's Back action and the
 * sheet rows' External/Swap glyphs go through the auto-mirrored helper.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RtlIconsProfilesTest {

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
    fun `add panel back action and sheet external and swap rows render in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var page by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (page) {
                            0 -> ProfilesAddPanel(
                                clipboard = null,
                                previewOf = { LinkPreview(emptyList(), null) },
                                subscriptionImport = null,
                                linkImport = null,
                                importing = false,
                                startWithSubscription = true,
                                onScan = {},
                                onClipboard = {},
                                onManual = {},
                                onImportLinks = {},
                                onImportSubscription = { _, _ -> },
                                onViewSubscription = {},
                                onViewNode = {},
                                onCreateGroup = {},
                            )
                            else -> Column(modifier = Modifier.fillMaxSize()) {
                                StarveilSheetRow(
                                    text = "Share node",
                                    icon = StarveilIcons.External,
                                    onClick = {},
                                )
                                StarveilSheetRow(
                                    text = "Move to group",
                                    icon = StarveilIcons.Swap,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val back = rule.onAllNodes(
            hasContentDescription(rule.activity.getString(R.string.add_back)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("add panel back action exists", back.isNotEmpty())
        capture("c2-back-addpanel-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-back-addpanel-rtl")

        page = 1
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-external-swap-sheetrow-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-external-swap-sheetrow-rtl")
    }
}
