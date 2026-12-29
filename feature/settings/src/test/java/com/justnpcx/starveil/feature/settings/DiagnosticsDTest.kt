package com.justnpcx.starveil.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.diagnostics.doctor.Severity
import com.justnpcx.starveil.core.data.diagnostics.doctor.TunnelControl
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockResult
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockVerdict
import com.justnpcx.starveil.core.data.diagnostics.probes.EnvironmentScanner
import com.justnpcx.starveil.core.data.diagnostics.probes.PathVerification
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalResult
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalVerdict
import com.justnpcx.starveil.core.data.diagnostics.services.ServiceChecker
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import com.justnpcx.starveil.core.data.log.AppLogSink
import com.justnpcx.starveil.core.data.network.ExitProbe
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.RuleHitRepository
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.protocol.StarveilProtocols
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.RuleHitDelta
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 D1/D2: diagnostics page four fixes and the shared field grammar.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DiagnosticsDTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-d-20261229").apply { mkdirs() }
    }

    private fun ruleTestVm(): RuleTestViewModel {
        val exitProbe = ExitProbe(AppLogSink())
        val context = rule.activity.applicationContext
        return RuleTestViewModel(
            store = object : com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore {
                override suspend fun ensure(): com.justnpcx.starveil.core.model.MainlandRuleSets? = null
                override suspend fun ensureAds(): String? = null
                override val failure: kotlinx.coroutines.flow.StateFlow<com.justnpcx.starveil.core.data.ruleset.RuleSetFailure?> =
                    MutableStateFlow(null)
            },
            builder = ConfigBuilder(
                ProtocolRegistry(mapOf(ProfileType.VLESS to StarveilProtocols.Vless)),
            ),
            preferences = ScaffoldPrefs(),
            ruleRepository = B2Rules(),
            metrics = DnsMetrics(),
            profiles = B2Profiles(),
            nodeHealth = object : NodeHealthRepository {
                override fun observeAll(): Flow<Map<Long, List<LatencySample>>> = flowOf(emptyMap())
                override suspend fun record(profileId: Long, latencyMs: Long, atMs: Long, weightTenths: Int) = Unit
                override suspend fun forget(profileId: Long) = Unit
            },
            exitProbe = exitProbe,
            ruleHits = object : RuleHitRepository {
                override fun observeAll() = flowOf(emptyList<com.justnpcx.starveil.core.model.RuleHit>())
                override fun observeWindowStart(): Flow<Long?> = flowOf(null)
                override suspend fun record(deltas: List<RuleHitDelta>, atMs: Long) = Unit
                override suspend fun reset(atMs: Long) = Unit
                override suspend fun ensureWindow(atMs: Long) = Unit
            },
            clockProbe = object : ClockProbe() {
                override suspend fun probe(): ClockResult = ClockResult(ClockVerdict.UNKNOWN)
            },
            portalProbe = object : PortalProbe() {
                override suspend fun probe(): PortalResult = PortalResult(PortalVerdict.FAILED)
            },
            environment = EnvironmentScanner(context),
            tunnelControl = object : TunnelControl {
                override fun isUp(): Boolean = false
                override suspend fun restart(): Boolean = false
            },
            pathVerification = PathVerification(exitProbe),
            serviceChecker = ServiceChecker(),
            kernel = B2Kernel(),
        )
    }

    private fun decorBitmap(): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun capture(name: String) {
        val bitmap = decorBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun near(a: Int, b: Int, tolerance: Int = 18): Boolean {
        return abs(Color.red(a) - Color.red(b)) <= tolerance &&
            abs(Color.green(a) - Color.green(b)) <= tolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= tolerance
    }

    private fun renderDiagnostics(
        vm: RuleTestViewModel,
        scale: Float = 1f,
        dark: Boolean = false,
        black: Boolean = false,
        rtl: Boolean = false,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = black) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleTestScreen(
                            onRunLeakCheck = {},
                            onOpenDnsLog = {},
                            onOpenRuleHits = {},
                            viewModel = vm,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `D1 input matches chips, light fill hairline, no session row or paste button`() {
        var scale by mutableFloatStateOf(1f)
        var theme by mutableIntStateOf(0)
        var rtl by mutableStateOf(false)
        val colors = IntArray(4)
        val vm = ruleTestVm()
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = theme != 0, pureBlack = theme == 2) {
                colors[0] = StarveilColors.fieldBg.toArgb()
                colors[1] = StarveilColors.line.toArgb()
                colors[2] = StarveilColors.ink.toArgb()
                colors[3] = StarveilColors.warn.toArgb()
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleTestScreen(
                            onRunLeakCheck = {},
                            onOpenDnsLog = {},
                            onOpenRuleHits = {},
                            viewModel = vm,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()

        // No session-traffic row and no paste button anywhere in the tree.
        rule.onAllNodesWithText("本次会话").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("从剪贴板粘贴").assertCountEquals(0)

        val input = rule.onNodeWithTag("rule-test-input").getUnclippedBoundsInRoot()
        val chips = rule.onNodeWithTag("example-chips").getUnclippedBoundsInRoot()
        assertTrue(
            "input left ${input.left} aligns with chips left ${chips.left}",
            abs(input.left.value - chips.left.value) <= 1f,
        )
        assertTrue(
            "input right ${input.right} aligns with chips right ${chips.right}",
            abs(input.right.value - chips.right.value) <= 1f,
        )
        assertTrue(
            "input min height 52dp: ${input.bottom - input.top}",
            (input.bottom - input.top).value >= 52f - 0.5f,
        )

        // Resting fill is the new light field token and the border is the
        // hairline divider colour, not a hard ink edge.
        val density = rule.activity.resources.displayMetrics.density
        val bitmap = decorBitmap()
        val left = (input.left.value * density).toInt()
        val right = (input.right.value * density).toInt()
        val top = (input.top.value * density).toInt()
        val bottom = (input.bottom.value * density).toInt()
        val midY = ((top + bottom) / 2)
        val interior = bitmap.getPixel(right - (24 * density).toInt(), midY)
        val fieldFill = colors[0]
        assertTrue(
            "input interior is the field fill (#E9E9EA): ${Integer.toHexString(interior)}",
            near(interior, fieldFill),
        )
        val borderPx = bitmap.getPixel(left + 1, midY)
        val lineColor = colors[1]
        val inkColor = colors[2]
        assertTrue(
            "input border is the hairline divider, not ink: ${Integer.toHexString(borderPx)}",
            near(borderPx, lineColor, 40) || !near(borderPx, inkColor, 40),
        )
        assertTrue(
            "input border is not a hard ink edge",
            !near(borderPx, inkColor, 30),
        )
        capture("d1-diagnostics-top-1.0-zh-Hans-ltr-light")

        // Bottom of the page: the session block is gone, DNS is the last group.
        rule.onNodeWithTag("diagnostics-dns-row").performScrollTo()
        rule.waitForIdle()
        rule.onAllNodesWithText("本次会话").assertCountEquals(0)
        capture("d1-diagnostics-bottom-1.0-zh-Hans-ltr-light")

        // Warning triangle evidence in light, dark and pure black.
        rule.onNodeWithTag("doctor-problem-icon", useUnmergedTree = true).performScrollTo()
        rule.waitForIdle()
        capture("d1-diagnostics-warning-1.0-zh-Hans-ltr-light")
        theme = 1
        rule.waitForIdle()
        rule.onNodeWithTag("doctor-problem-icon", useUnmergedTree = true).performScrollTo()
        rule.waitForIdle()
        capture("d1-diagnostics-warning-1.0-zh-Hans-ltr-dark")
        theme = 2
        rule.waitForIdle()
        rule.onNodeWithTag("doctor-problem-icon", useUnmergedTree = true).performScrollTo()
        rule.waitForIdle()
        capture("d1-diagnostics-warning-1.0-zh-Hans-ltr-black")

        // Font scale 1.3/1.5/2.0: the field grows with its placeholder and typed
        // text is not clipped.
        theme = 0
        listOf(1.3f, 1.5f, 2.0f).forEach { s ->
            scale = s
            rule.onNodeWithTag("rule-test-input").performScrollTo()
            rule.waitForIdle()
            val bounds = rule.onNodeWithTag("rule-test-input").getUnclippedBoundsInRoot()
            assertTrue(
                "input keeps at least 52dp at $s: ${bounds.bottom - bounds.top}",
                (bounds.bottom - bounds.top).value >= 52f - 0.5f,
            )
            if (s == 2.0f) {
                assertTrue(
                    "input grows past 52dp at 2.0: ${bounds.bottom - bounds.top}",
                    (bounds.bottom - bounds.top).value > 52f,
                )
            }
            capture("d1-diagnostics-top-${String.format(java.util.Locale.US, "%.1f", s)}-zh-Hans-ltr-light")
        }
        val fieldAt2 = rule.onNodeWithTag("rule-test-input").getUnclippedBoundsInRoot()
        assertTrue("field grew at 2.0", (fieldAt2.bottom - fieldAt2.top).value > 52f)
        rule.onNode(hasSetTextAction()).performTextInput("example.com")
        rule.waitForIdle()
        val fieldWithText = rule.onNodeWithTag("rule-test-input").getUnclippedBoundsInRoot()
        val results = mutableListOf<TextLayoutResult>()
        rule.onNode(hasSetTextAction())
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.first()
        val textHeightDp = layout.size.height / density
        assertTrue(
            "typed text height $textHeightDp fits field ${fieldWithText.bottom - fieldWithText.top}",
            textHeightDp <= (fieldWithText.bottom - fieldWithText.top).value + 0.5f,
        )
        capture("d1-diagnostics-typed-2.0-zh-Hans-ltr-light")

        // RTL keeps the input and chip row aligned.
        scale = 1f
        rtl = true
        rule.waitForIdle()
        val rtlInput = rule.onNodeWithTag("rule-test-input").getUnclippedBoundsInRoot()
        val rtlChips = rule.onNodeWithTag("example-chips").getUnclippedBoundsInRoot()
        assertTrue(
            "rtl input left ${rtlInput.left} aligns with chips left ${rtlChips.left}",
            abs(rtlInput.left.value - rtlChips.left.value) <= 1f,
        )
        capture("d1-diagnostics-top-1.0-zh-Hans-rtl-light")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `D1 en evidence`() {
        renderDiagnostics(ruleTestVm())
        capture("d1-diagnostics-top-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `D1 zh-Hant evidence`() {
        renderDiagnostics(ruleTestVm())
        capture("d1-diagnostics-top-1.0-zh-Hant-ltr-light")
    }

    @Test
    fun `D1 long press exposes the system paste action and pastes`() {
        val context = rule.activity.applicationContext
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("test", "example.com"))
        renderDiagnostics(ruleTestVm())
        val field = rule.onNode(hasSetTextAction())
        val actions = field.fetchSemanticsNode().config
        assertTrue(
            "field exposes the long-press menu entry point",
            actions.contains(SemanticsActions.OnLongClick),
        )
        assertTrue(
            "field exposes the system paste action",
            actions.contains(SemanticsActions.PasteText),
        )
        field.performTouchInput { longClick() }
        rule.waitForIdle()
        field.performSemanticsAction(SemanticsActions.PasteText) { it() }
        rule.waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals("example.com", results.first().layoutInput.text.text)
    }

    @Test
    fun `D1 warning triangle is the 20dp line icon in the semantic amber`() {
        val title = rule.activity.getString(R.string.doctor_finding_battery_title)
        val cause = rule.activity.getString(R.string.doctor_finding_battery_cause)
        var theme by mutableIntStateOf(0)
        val colors = IntArray(2)
        rule.setContent {
            StarveilTheme(darkTheme = theme != 0, pureBlack = theme == 2) {
                colors[0] = StarveilColors.warn.toArgb()
                colors[1] = StarveilColors.ink.toArgb()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    StarveilCard(modifier = Modifier.fillMaxWidth()) {
                        DoctorProblemRow(
                            title = title,
                            cause = cause,
                            severity = Severity.WARNING,
                            action = {
                                StarveilPillAction(
                                    text = rule.activity.getString(R.string.doctor_action_open),
                                    onClick = {},
                                )
                            },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val bounds = rule.onNodeWithTag("doctor-problem-icon", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "warning icon container is 20dp: ${bounds.right - bounds.left} x ${bounds.bottom - bounds.top}",
            abs((bounds.right - bounds.left).value - 20f) <= 0.5f &&
                abs((bounds.bottom - bounds.top).value - 20f) <= 0.5f,
        )
        // Vector contract: 24 viewport, stroke 1.5, line-only (no fill).
        assertEquals(24f, StarveilIcons.Warning.viewportWidth, 0.01f)
        val path = StarveilIcons.Warning.root[0] as androidx.compose.ui.graphics.vector.VectorPath
        assertEquals(1.5f, path.strokeLineWidth, 0.01f)
        assertEquals(null, path.fill)

        listOf(0, 1, 2).forEach { mode ->
            theme = mode
            rule.waitForIdle()
            val bitmap = decorBitmap()
            val density = rule.activity.resources.displayMetrics.density
            val x0 = (bounds.left.value * density).toInt().coerceAtLeast(0)
            val x1 = (bounds.right.value * density).toInt().coerceAtMost(bitmap.width - 1)
            val y0 = (bounds.top.value * density).toInt().coerceAtLeast(0)
            val y1 = (bounds.bottom.value * density).toInt().coerceAtMost(bitmap.height - 1)
            val warn = colors[0]
            var amber = 0
            var darkInk = 0
            for (y in y0..y1) {
                for (x in x0..x1) {
                    val p = bitmap.getPixel(x, y)
                    if (near(p, warn, 40)) amber++
                    if (near(p, colors[1], 20)) darkInk++
                }
            }
            assertTrue("mode $mode: amber warning pixels present ($amber)", amber > 10)
            assertEquals("mode $mode: triangle is line-only, no solid ink fill", 0, darkInk)
            capture("d1-warning-1.0-zh-Hans-ltr-" + when (mode) { 0 -> "light"; 1 -> "dark"; else -> "black" })
        }
    }
}
