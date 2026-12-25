package com.justnpcx.starveil.feature.rules

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.model.isolateBidiToken
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.GraphicsMode

/**
 * C1 (R-05): every notation display surface isolates only the notation token
 * (LRI…PDI) at the display layer, leaves the action outside, truncates on the
 * logical string, and keeps TalkBack strings clean.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RtlNotationTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-f-20261225").apply { mkdirs() }
    }

    private val packId = "ads-enhanced"
    private val longDomain = "very-long-subdomain-name-for-truncation-test.example.com"

    private val sampleRules = listOf(
        RoutingRule(
            id = 1L,
            matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com"),
            action = RuleAction.DIRECT,
            order = 0,
        ),
        RoutingRule(
            id = 2L,
            matcher = RuleMatcher(MatcherKind.DOMAIN_KEYWORD, "ads"),
            action = RuleAction.BLOCK,
            order = 1,
            enabled = false,
        ),
        RoutingRule(
            id = 3L,
            matcher = RuleMatcher(MatcherKind.DOMAIN, "exact.test"),
            action = RuleAction.PROXY,
            order = 2,
        ),
        RoutingRule(
            id = 4L,
            matcher = RuleMatcher(MatcherKind.IP_CIDR, "10.0.0.0/24"),
            action = RuleAction.PROXY,
            order = 3,
        ),
        RoutingRule(
            id = 5L,
            matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, longDomain),
            action = RuleAction.PROXY,
            order = 4,
        ),
    )

    private fun rulesViewModel(withPack: Boolean = false): RulesViewModel {
        val repo = FakeRules().apply { sampleRules.forEach { seed(it) } }
        val locks = FakeSiteLocks().apply {
            rows.value = listOf(
                SiteLockEntity(
                    id = 1L,
                    domains = "claude.ai;chatgpt.com",
                    nodeName = "Test-Node-1",
                    nodeServer = "node.example",
                    nodePort = 443,
                ),
            )
        }
        val prefs = FakePreferences(
            perApp = mapOf("com.example.bank" to AppRoute.Direct),
            subscribedPacks = if (withPack) setOf(packId) else emptySet(),
        )
        return RulesViewModel(
            repository = repo,
            flowLog = FakeFlowLog(emptyList()),
            preferences = prefs,
            ruleSets = NoRuleSets,
            packStore = NoRulePacks,
            ruleSetUpdates = NoRuleSetUpdates,
            ruleHits = NoRuleHits,
            undo = RecordingUndo(),
            siteLockRepository = SiteLockRepository(locks),
        )
    }

    private fun captureDialog(name: String) {
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown" }
        val decor = dialog.window!!.decorView
        rule.waitForIdle()
        val metrics = rule.activity.resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        decor.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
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

    private fun isolateSpans(text: String): List<IntRange> {
        val spans = mutableListOf<IntRange>()
        var i = 0
        while (i < text.length) {
            if (text[i] == '\u2066') {
                val end = text.indexOf('\u2069', i)
                require(end >= 0) { "unclosed isolate in $text" }
                spans += (i + 1) until end
                i = end + 1
            } else {
                i++
            }
        }
        return spans
    }

    private fun isInsideIsolation(text: String, index: Int): Boolean =
        isolateSpans(text).any { index in it }

    private fun layoutOf(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun textOf(node: SemanticsNodeInteraction): String =
        node.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun displayNode(fragment: String): SemanticsNodeInteraction =
        rule.onAllNodes(
            hasText(fragment, substring = true) and hasText("→", substring = true),
            useUnmergedTree = true,
        ).onFirst()

    private fun inkSegments(top: Int, bottom: Int): List<Pair<Int, Int>> {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val dark = BooleanArray(width) { x ->
            (top.coerceAtLeast(0) until bottom.coerceAtMost(height)).any { y ->
                val p = pixels[y * width + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                (r + g + b) / 3 < 120
            }
        }
        val segments = mutableListOf<Pair<Int, Int>>()
        var start = -1
        var last = -1
        for (x in 0 until width) {
            if (!dark[x]) continue
            if (start < 0) {
                start = x
                last = x
            } else if (x - last > 10) {
                segments += start to last
                start = x
                last = x
            } else {
                last = x
            }
        }
        if (start >= 0) segments += start to last
        return segments
    }

    private fun assertNoIsolatesInContentDescriptions() {
        val nodes = rule.onAllNodes(
            hasContentDescription("", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        nodes.forEach { node ->
            node.config[SemanticsProperties.ContentDescription].forEach { description ->
                assertFalse("isolate leaked into a11y: $description", description.contains('\u2066'))
                assertFalse("isolate leaked into a11y: $description", description.contains('\u2069'))
            }
        }
    }

    @Test
    fun `string builders isolate only the notation and not-counted suffix`() {
        assertEquals("\u2066*.example.com\u2069 → 直连", notationActionLine("*.example.com", "直连"))
        assertEquals(
            "\u2066*ads*\u2069 → 阻断 \u2066· 未计入\u2069",
            notCountedLine(notationActionLine("*ads*", "阻断"), "未计入"),
        )
    }

    @Test
    fun `custom list isolates four kinds, keeps star and tail, and leaves footnote single-wrapped`() {
        val vm = rulesViewModel()
        var direction by mutableStateOf(LayoutDirection.Rtl)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesCustomScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(
                hasContentDescription("*.example.com"),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        capture("c1-custom-rtl")

        val exact = listOf("*.example.com", "exact.test", "*ads*", "10.0.0.0/24")
        exact.forEach { clean ->
            val nodes = rule.onAllNodes(
                hasContentDescription(clean),
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
            val node = nodes.first { it.config.contains(SemanticsProperties.Text) }
            val displayed = node.config[SemanticsProperties.Text].joinToString("") { it.text }
            assertEquals(isolateBidiToken(clean), displayed)
            val description = node.config[SemanticsProperties.ContentDescription].single()
            assertEquals(clean, description)
        }

        val longClean = "*.$longDomain"
        val longNode = rule.onAllNodes(
            hasContentDescription(longClean),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().first { it.config.contains(SemanticsProperties.Text) }
        val longDisplayed = longNode.config[SemanticsProperties.Text].joinToString("") { it.text }
        assertTrue(longDisplayed.startsWith("\u2066*."))
        assertTrue(longDisplayed.endsWith("\u2069"))
        val longInner = longDisplayed.removePrefix("\u2066").removeSuffix("\u2069")
        assertTrue("truncated with ellipsis: $longInner", longInner.contains("…"))
        assertTrue("keeps the tail: $longInner", longInner.endsWith("com"))
        assertEquals(longClean, longNode.config[SemanticsProperties.ContentDescription].single())

        val footnote = rule.onAllNodes(
            hasText("含本域", substring = true),
            useUnmergedTree = true,
        ).onFirst()
        val footnoteText = textOf(footnote)
        assertEquals("\u2066*.\u2069\u00A0含本域。", footnoteText)
        assertEquals(1, footnoteText.count { it == '\u2066' })
        assertEquals(1, footnoteText.count { it == '\u2069' })

        assertNoIsolatesInContentDescriptions()

        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c1-custom-ltr")
    }

    @Test
    fun `effective screen isolates value, keeps action outside, and value sits right of action in RTL`() {
        val vm = rulesViewModel(withPack = true)
        var direction by mutableStateOf(LayoutDirection.Rtl)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesEffectiveScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasText("example.com", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        capture("c1-effective-rtl")

        val packName = rule.activity.getString(R.string.rules_pack_ads_enhanced)
        val packAction = rule.activity.getString(R.string.rules_pack_action_reject)
        val checks = listOf(
            Triple("*.example.com", "example.com", "直连"),
            Triple("*ads*", "*ads*", "阻断"),
            Triple("exact.test", "exact.test", "代理"),
            Triple("10.0.0.0/24", "10.0.0.0/24", "代理"),
            Triple("*.very-long", "example.com", "代理"),
            Triple("claude.ai", "claude.ai", "Test-Node-1"),
            Triple(packName, packName, packAction),
            Triple("局域网（私网地址）", "局域网（私网地址）", "直连"),
        )
        checks.forEach { (fragment, valueToken, action) ->
            val node = displayNode(fragment)
            val displayed = textOf(node)
            val valueIndex = displayed.indexOf(valueToken)
            assertTrue("$fragment missing in $displayed", valueIndex >= 0)
            assertTrue("$fragment should be isolated: $displayed", isInsideIsolation(displayed, valueIndex))
            val actionIndex = displayed.lastIndexOf(action)
            assertTrue("$action missing in $displayed", actionIndex >= 0)
            assertFalse("$action must stay outside isolation: $displayed", isInsideIsolation(displayed, actionIndex))

            // Robolectric reports layout boxes in logical order under RTL; the
            // paragraph is right-aligned (Start = right) so the visual x is the
            // line box mirrored into the node width. Compare visual left edges:
            // in RTL the value token must sit to the right of the action token.
            val layout = layoutOf(node)
            val nodeWidth = node.fetchSemanticsNode().boundsInRoot.width
            val valueLine = layout.getLineForOffset(valueIndex)
            val actionLine = layout.getLineForOffset(actionIndex)
            assertEquals(
                "value and action of $fragment should share a visual line",
                valueLine,
                actionLine,
            )
            val lineLeft = layout.getLineLeft(valueLine)
            val lineRight = layout.getLineRight(valueLine)
            val lineWidth = lineRight - lineLeft
            val valueVisualLeft = nodeWidth - lineWidth + (lineRight - layout.getBoundingBox(valueIndex).right)
            val actionVisualLeft = nodeWidth - lineWidth + (lineRight - layout.getBoundingBox(actionIndex).right)
            assertTrue(
                "RTL value $fragment visual x=$valueVisualLeft should be right of $action visual x=$actionVisualLeft",
                valueVisualLeft > actionVisualLeft,
            )
        }

        // Rendered-pixel check on the first self rule: the right-aligned line
        // draws action at the left, arrow in the middle, value flush right.
        val firstNode = displayNode("*.example.com")
        val bounds = firstNode.fetchSemanticsNode().boundsInRoot
        val rowSegments = inkSegments(bounds.top.toInt(), bounds.bottom.toInt())
        assertEquals("expected action, arrow and value ink segments", 3, rowSegments.size)
        val actionSeg = rowSegments.first()
        val valueSeg = rowSegments.last()
        assertTrue(
            "value ink ($valueSeg) should be wider than the action ink ($actionSeg)",
            valueSeg.second - valueSeg.first > 2 * (actionSeg.second - actionSeg.first),
        )
        assertTrue(
            "value ink should reach the right edge of the node: $valueSeg vs ${bounds.right}",
            valueSeg.second >= bounds.right - 12f,
        )
        val firstLayout = layoutOf(firstNode)
        val firstLineWidth = firstLayout.getLineRight(0) - firstLayout.getLineLeft(0)
        val expectedActionLeft = bounds.right - firstLineWidth
        assertTrue(
            "action ink $actionSeg should start at the right-aligned line start $expectedActionLeft",
            kotlin.math.abs(actionSeg.first - expectedActionLeft) <= 12f,
        )

        // Disabled self rule: the "· 未计入" suffix rides inside its own isolate.
        val disabled = displayNode("*ads*")
        val disabledText = textOf(disabled)
        assertTrue(disabledText.contains(isolateBidiToken("· 未计入")))
        val disabledAction = disabledText.lastIndexOf("阻断")
        assertFalse(isInsideIsolation(disabledText, disabledAction))

        assertNoIsolatesInContentDescriptions()

        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c1-effective-ltr")
        val ltrNode = displayNode("*.example.com")
        val ltrText = textOf(ltrNode)
        val ltrLayout = layoutOf(ltrNode)
        val ltrValue = ltrLayout.getBoundingBox(ltrText.indexOf("example.com"))
        val ltrAction = ltrLayout.getBoundingBox(ltrText.lastIndexOf("直连"))
        assertTrue("LTR value stays left of action", ltrValue.left < ltrAction.left)
    }

    @Test
    fun `editor preview isolates notation and back button is present`() {
        val vm = rulesViewModel()
        var direction by mutableStateOf(LayoutDirection.Rtl)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleEditorScreen(ruleId = 2L, onDone = {}, viewModel = vm)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasText("预览：", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        capture("c1-editor-preview-rtl")
        capture("c2-back-ruleeditor-rtl")

        val preview = rule.onAllNodes(
            hasText("预览：", substring = true),
            useUnmergedTree = true,
        ).onFirst()
        val previewText = textOf(preview)
        assertEquals("预览：" + isolateBidiToken("*ads*"), previewText)
        assertEquals(1, previewText.count { it == '\u2066' })
        assertEquals(1, previewText.count { it == '\u2069' })

        val back = rule.onAllNodes(
            hasContentDescription(rule.activity.getString(R.string.rules_cancel)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("editor back action exists", back.isNotEmpty())

        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c1-editor-preview-ltr")
        capture("c2-back-ruleeditor-ltr")
    }

    private fun findComposeView(view: android.view.View): android.view.View? {
        if (view.javaClass.name.contains("AndroidComposeView")) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                findComposeView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun showDeleteConfirmDialog(rtl: Boolean) {
        val vm = rulesViewModel()
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    RulesCustomScreen(viewModel = vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(
                hasContentDescription("example.com", substring = true) and hasClickAction(),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        val row = rule.onAllNodes(
            hasContentDescription("example.com", substring = true) and hasClickAction(),
            useUnmergedTree = true,
        ).onFirst()
        row.performTouchInput { longClick() }
        rule.waitForIdle()
        val deleteLabel = rule.activity.getString(R.string.rules_delete)
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(deleteLabel, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodesWithText(deleteLabel, useUnmergedTree = true).onFirst().performClick()

        val isolated = isolateBidiToken("*.example.com")
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasText(isolated), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        // The row behind the dialog also shows the isolated notation; the dialog
        // itself must show it exactly once.
        rule.onAllNodes(hasText(isolated) and hasAnyAncestor(isDialog()), useUnmergedTree = true)
            .assertCountEquals(1)
        // The dialog lives in its own window whose view layout direction is not
        // resolved in Robolectric; drive the Compose root's RTL state directly.
        val dialog = ShadowDialog.getLatestDialog()!!
        val composeView = findComposeView(dialog.window!!.decorView)
        requireNotNull(composeView) { "dialog compose view missing" }
        val dir = if (rtl) {
            android.view.View.LAYOUT_DIRECTION_RTL
        } else {
            android.view.View.LAYOUT_DIRECTION_LTR
        }
        composeView.layoutDirection = dir
        composeView.onRtlPropertiesChanged(dir)
        rule.waitForIdle()
    }

    private fun assertDialogButtonOrder(expectDismissRight: Boolean) {
        val cancelLabel = rule.activity.getString(R.string.rules_cancel)
        val deleteLabel = rule.activity.getString(R.string.rules_delete)
        val cancelLeft = rule.onAllNodes(
            hasText(cancelLabel) and hasClickAction() and hasAnyAncestor(isDialog()),
        ).fetchSemanticsNodes().first().boundsInRoot.left
        val confirmLeft = rule.onAllNodes(
            hasText(deleteLabel) and hasClickAction() and hasAnyAncestor(isDialog()),
        ).fetchSemanticsNodes().first().boundsInRoot.left
        if (expectDismissRight) {
            assertTrue("RTL dialog should place dismiss right of confirm: $cancelLeft vs $confirmLeft", cancelLeft > confirmLeft)
        } else {
            assertTrue("LTR dialog should place dismiss left of confirm: $cancelLeft vs $confirmLeft", cancelLeft < confirmLeft)
        }
    }

    @Test
    @Config(qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
    fun `delete confirm dialog renders right to left with isolated notation`() {
        showDeleteConfirmDialog(rtl = true)
        assertDialogButtonOrder(expectDismissRight = true)
        captureDialog("c1-confirm-dialog-rtl")
    }

    @Test
    fun `delete confirm dialog renders left to right with isolated notation`() {
        showDeleteConfirmDialog(rtl = false)
        assertDialogButtonOrder(expectDismissRight = false)
        captureDialog("c1-confirm-dialog-ltr")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `footnote english embeds isolation and non-breaking space once`() {
        val text = rule.activity.getString(R.string.rules_notation_footnote)
        assertEquals("\u2066*.\u2069\u00A0includes the domain itself.", text)
        assertEquals(1, text.count { it == '\u2066' })
        assertEquals(1, text.count { it == '\u2069' })
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `footnote traditional chinese embeds isolation and non-breaking space once`() {
        val text = rule.activity.getString(R.string.rules_notation_footnote)
        assertEquals("\u2066*.\u2069\u00A0含本域。", text)
        assertEquals(1, text.count { it == '\u2066' })
        assertEquals(1, text.count { it == '\u2069' })
    }
}

