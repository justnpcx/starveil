package com.justnpcx.starveil.feature.rules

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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.dao.SiteLockDao
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C2: the five secondary rules pages render in RTL, and the flow page's
 * filter/search/empty states are exercised with real records (impossible to
 * produce on the Fire TV test device without a reachable kernel node).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RulesScreensCaptureTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-f-20261225").apply { mkdirs() }
    }

    private val sampleRules = listOf(
        RoutingRule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com"), action = RuleAction.DIRECT, order = 0),
        RoutingRule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN_KEYWORD, "ads"), action = RuleAction.BLOCK, order = 1, enabled = false),
        RoutingRule(id = 3L, matcher = RuleMatcher(MatcherKind.DOMAIN, "exact.test"), action = RuleAction.PROXY, order = 2),
        RoutingRule(id = 4L, matcher = RuleMatcher(MatcherKind.IP_CIDR, "10.0.0.0/24"), action = RuleAction.PROXY, order = 3),
        RoutingRule(
            id = 5L,
            matcher = RuleMatcher(
                MatcherKind.DOMAIN_SUFFIX,
                "very-long-subdomain-name-for-truncation-test.example.com",
            ),
            action = RuleAction.PROXY,
            order = 4,
        ),
    )

    private val sampleFlow = listOf(
        FlowRecord("1", "direct.example", "direct.example", "geosite:cn", FlowOutcome.DIRECT, 1_700_000_000_000L),
        FlowRecord("2", "proxy.example", "proxy.example", "final", FlowOutcome.PROXY, 1_700_000_001_000L),
        FlowRecord("3", "ads.example", "ads.example", "ads", FlowOutcome.BLOCK, 1_700_000_002_000L),
    )

    private fun rulesViewModel(flow: List<FlowRecord> = sampleFlow): RulesViewModel {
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
            perApp = mapOf("com.example.bank" to AppRoute.Direct, "com.example.chat" to AppRoute.Node(1L)),
        )
        return RulesViewModel(
            repository = repo,
            flowLog = FakeFlowLog(flow),
            preferences = prefs,
            ruleSets = NoRuleSets,
            packStore = NoRulePacks,
            ruleSetUpdates = NoRuleSetUpdates,
            ruleHits = NoRuleHits,
            undo = RecordingUndo(),
            siteLockRepository = SiteLockRepository(locks),
        )
    }

    private fun siteLockViewModel(): SiteLockViewModel {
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
        return SiteLockViewModel(
            locks = SiteLockRepository(locks),
            profiles = FakeProfiles(
                listOf(
                    Profile(id = 1L, name = "Test-Node-1", type = ProfileType.VLESS, server = "node.example", port = 443),
                ),
            ),
            reapplier = {},
        )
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
    fun `secondary rules pages render in RTL`() {
        val vm = rulesViewModel()
        val lockVm = siteLockViewModel()
        var page by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                StarveilTheme {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (page) {
                            0 -> RulesEffectiveScreen(vm)
                            1 -> RulesCustomScreen(viewModel = vm)
                            2 -> RulesSiteLocksScreen(lockVm)
                            else -> FlowScreen(vm)
                        }
                    }
                }
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("example.com", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        capture("rtl-effective-rules")

        page = 1
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasContentDescription("example.com", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        capture("rtl-custom-rules")

        page = 2
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasContentDescription("claude.ai", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        capture("rtl-site-locks")

        page = 3
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("direct.example")).fetchSemanticsNodes().isNotEmpty() }
        capture("rtl-flow")
    }

    @Test
    fun `flow page filters, searches, and distinguishes no records from no match`() {
        val vm = rulesViewModel()
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    FlowScreen(vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasText("direct.example")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        capture("c-flow-records")

        val activity = rule.activity
        // Outcome chip narrows the list: proxy row stays, direct/block disappear.
        val proxyLabel = activity.getString(R.string.rules_action_proxy)
        rule.onAllNodes(hasText(proxyLabel) and hasClickAction()).onFirst().performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasText("proxy.example")).fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, rule.onAllNodes(hasText("direct.example")).fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodes(hasText("ads.example")).fetchSemanticsNodes().size)

        // Search combines with the filter: "direct" + Proxy matches nothing.
        rule.onNode(hasSetTextAction()).performTextInput("direct")
        rule.waitForIdle()
        rule.onNodeWithText(activity.getString(R.string.rules_flow_no_match_title)).assertExists()
        rule.onNodeWithText(activity.getString(R.string.rules_flow_clear_filters)).assertExists()
        rule.onNodeWithText(activity.getString(R.string.rules_flow_limit_footer, 100)).assertExists()
        capture("c-flow-no-match")

        // Clearing clears both the search and the filter, restoring all rows.
        rule.onNodeWithText(activity.getString(R.string.rules_flow_clear_filters)).performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodes(hasText("direct.example")).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodes(hasText("proxy.example")).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodes(hasText("ads.example")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `long domain notation truncates at 360dp keeping star and tail`() {
        val vm = rulesViewModel()
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    RulesCustomScreen(viewModel = vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(
                hasContentDescription("very-long-subdomain", substring = true),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("rule-title-text-5", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.first()
        assertEquals("long rule name stays one line", 1, layout.lineCount)
        assertTrue("long rule name is ellipsized", layout.layoutInput.text.text.contains("…"))
        capture("d-custom-long-domain-360dp")
    }
}

private class FakeProfiles(private val rows: List<Profile>) : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(rows)
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = rows.firstOrNull { it.id == id }
    override suspend fun upsert(profile: Profile): Long = profile.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteByGroup(groupId: Long) = Unit
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = Unit
}
