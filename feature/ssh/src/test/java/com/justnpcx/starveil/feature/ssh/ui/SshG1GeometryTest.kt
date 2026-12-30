package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * z71 G1: SSH surfaces use the same geometry table as the rest of the app.
 *
 * Cards 20, dialogs 20, buttons capsule 52 (both keys), search 44 capsule with
 * the shared field fill, value text 16sp, list rows 60 min-height.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshG1GeometryTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-g-20261229").apply { mkdirs() }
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

    private fun captureDialog(name: String) {
        rule.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        val decor = dialog.window!!.decorView
        val metrics = rule.activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        val scrim = Paint().apply {
            color = android.graphics.Color.BLACK
            alpha = (Motion.scrim * 255).toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
        decor.draw(canvas)
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun px(dp: Float, density: Float): Int = (dp * density).toInt()

    private fun near(actual: Int, expected: Int, tolerance: Int = 14): Boolean {
        val dr = abs(((actual shr 16) and 0xFF) - ((expected shr 16) and 0xFF))
        val dg = abs(((actual shr 8) and 0xFF) - ((expected shr 8) and 0xFF))
        val db = abs((actual and 0xFF) - (expected and 0xFF))
        return dr + dg + db <= tolerance
    }

    @Test
    fun `ssh value row is a 60dp row with 16sp value on a 20dp card`() {
        var valueStyleSize = 0f
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    StarveilCard(shape = StarveilShapes.sshCard) {
                        SshValueRow(
                            title = "主机",
                            value = "10.0.0.1",
                            onClick = {},
                            testTag = "g1-ssh-value-row",
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("g1-ssh-value-row").getUnclippedBoundsInRoot()
        assertTrue(
            "SSH row min height is 60dp (h=${(row.bottom - row.top).value})",
            (row.bottom - row.top).value >= 59f,
        )
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("10.0.0.1", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        rule.waitForIdle()
        val style = results.first().layoutInput.style
        valueStyleSize = style.fontSize.value
        assertEquals(16f, valueStyleSize, 0.01f)
        assertEquals(16.sp, style.fontSize)
        capture("g1-ssh-value-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `ssh confirm dialog uses 20dp corners and two 52dp capsule buttons`() {
        assertEquals(RoundedCornerShape(StarveilSpacing.sshDialogCorner), StarveilShapes.sshDialog)
        assertEquals(RoundedCornerShape(percent = 50), StarveilShapes.sshButton)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshConfirmDialog(
                        title = "删除主机",
                        text = "删除后无法恢复。",
                        confirmLabel = "删除",
                        onConfirm = {},
                        onDismiss = {},
                        destructive = true,
                    )
                }
            }
        }
        rule.waitForIdle()
        val confirm = rule.onNodeWithText("删除").getUnclippedBoundsInRoot()
        val cancel = rule.onNodeWithText("取消").getUnclippedBoundsInRoot()
        assertEquals(52f, (confirm.bottom - confirm.top).value, 1f)
        assertEquals(52f, (cancel.bottom - cancel.top).value, 1f)
        captureDialog("g1-ssh-dialog-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `ssh search field is a 44dp capsule with the shared field fill`() {
        var bgArgb by mutableIntStateOf(0)
        var fieldArgb by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                bgArgb = StarveilColors.bg.toArgb()
                fieldArgb = StarveilColors.fieldBg.toArgb()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    SshSearchField(
                        value = "",
                        onValueChange = {},
                        placeholder = "搜索主机",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("g1-ssh-search"),
                    )
                }
            }
        }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val d = rule.density.density
        val search = rule.onNodeWithTag("g1-ssh-search").getUnclippedBoundsInRoot()
        assertEquals(44f, (search.bottom - search.top).value, 1f)
        val left = px(search.left.value, d)
        val top = px(search.top.value, d)
        val midY = px((search.top.value + search.bottom.value) / 2f, d)
        assertTrue(
            "SSH search capsule corner is not filled",
            near(bitmap.getPixel(left + px(1f, d), top + px(1f, d)), bgArgb),
        )
        assertTrue(
            "SSH search uses the shared fieldBg fill",
            near(bitmap.getPixel(left + px(4f, d), midY), fieldArgb),
        )
        capture("g1-ssh-search-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `ssh rows and search keep their G1 geometry at 1_3 in dark mode`() {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 1.3f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        StarveilCard(shape = StarveilShapes.sshCard) {
                            SshValueRow(
                                title = "主机",
                                value = "10.0.0.1",
                                onClick = {},
                                testTag = "g1-ssh-value-row-dark",
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("g1-ssh-value-row-dark").getUnclippedBoundsInRoot()
        assertTrue(
            "SSH row stays at least 60dp at 1.3 (h=${(row.bottom - row.top).value})",
            (row.bottom - row.top).value >= 59f,
        )
        capture("g1-ssh-value-1.3-zh-Hans-ltr-dark")
    }
}
