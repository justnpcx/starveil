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
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.scene.SceneApplyState
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTrigger
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.snackbar.UndoBus
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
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

private fun h3OutDir(): File {
    val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
    return File(root, "docs/recordings/1.0.22-h-20261229").apply { mkdirs() }
}

private fun i1OutDir(): File {
    val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
    return File(root, "docs/recordings/1.0.22-i-20261229").apply { mkdirs() }
}

/**
 * z71 H3: the scene delete action uses the app's own 24-viewport 1.5-stroke
 * line icon in a 20dp box with the semantic red token, and no Material filled
 * icon remains anywhere in the app.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScenesDeleteIconH3Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun capture(name: String, dir: File = h3OutDir()) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(dir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun scenesVm(name: String = "Home"): ScenesViewModel = ScenesViewModel(
        preferences = H3ScenesPrefs(
            listOf(
                Scene(
                    id = 1L,
                    name = name,
                    trigger = SceneTrigger.Wifi(),
                    preset = RoutePreset.GLOBAL_PROXY,
                ),
            ),
        ),
        profiles = H3EmptyProfiles,
        groups = H3EmptyGroups,
        applyState = SceneApplyState(),
        undo = object : UndoBus {
            override fun show(messageRes: Int, args: List<Any>, onUndo: () -> Unit) = Unit
        },
    )

    private fun render(
        dark: Boolean = false,
        black: Boolean = false,
        theme: ThemeColor = ThemeColor.INK_BLUE,
        rtl: Boolean = false,
        sceneName: String = "Home",
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = dark, pureBlack = black, themeColor = theme) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ScenesScreen(viewModel = scenesVm(sceneName))
                    }
                }
            }
        }
    }

    @Test
    fun `scene name stays one line with middle ellipsis and delete pinned`() {
        val longName = "出门-公司-回家-超长场景名称用于验证单行省略与删除按钮固定"
        render(sceneName = longName)
        rule.waitUntil(5_000) { onAllNodesWithTagCount("scene-name-text-1") > 0 }
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        rule.onNodeWithTag("scene-name-text-1", useUnmergedTree = true)
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) {
                it(results)
            }
        val layout = results.first()
        assertEquals("scene name one line", 1, layout.lineCount)
        val shown = layout.layoutInput.text.text
        assertTrue("scene name middle ellipsis: $shown", shown.contains("…"))
        assertTrue("scene name keeps its head", shown.startsWith("出门"))
        assertTrue("scene name keeps its tail", shown.endsWith("固定"))
        val delete = rule.onNodeWithTag("scene-delete-1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val card = rule.onNodeWithTag("scene-name-1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("delete stays to the right of the name", delete.left.value >= card.right.value - 0.6f)
        capture("i1-scenes-1.0-zh-Hans-ltr-light-inkblue", i1OutDir())
    }

    @Test
    fun `no material filled icon remains in the app`() {
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        val hits = mutableListOf<String>()
        for (rootName in listOf("app/src/main", "feature", "core/ui/src/main")) {
            val dir = File(root, rootName)
            if (!dir.exists()) continue
            dir.walkTopDown()
                .filter {
                    it.isFile && it.extension == "kt" &&
                        !it.path.contains("/build/") &&
                        it.path.replace('\\', '/').contains("/src/main/")
                }
                .forEach { file ->
                    val text = file.readText()
                    if (text.contains("androidx.compose.material.icons")) {
                        hits += "${file.relativeTo(root)}: material.icons import"
                    }
                    Regex("""\bIcons\.(Filled|Rounded|Default|Outlined|TwoTone|Sharp|AutoMirrored)\b""")
                        .findAll(text)
                        .forEach { match ->
                            val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                            hits += "${file.relativeTo(root)}:$line: ${match.value}"
                        }
                }
        }
        assertTrue("Material filled icons must be gone (only bottom-bar selected is exempt): $hits", hits.isEmpty())
    }

    @Test
    fun `scene delete icon is the line icon at 20dp with semantic red`() {
        val source = File(
            System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"),
            "feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/ScenesScreen.kt",
        ).readText()
        assertTrue(source.contains("imageVector = StarveilIcons.Delete"))
        assertTrue(source.contains("tint = StarveilColors.err"))
        assertTrue(source.contains("StarveilSpacing.glyph20"))
        assertTrue(!source.contains("Icons.Filled.Delete"))

        assertEquals(24f, StarveilIcons.Delete.viewportWidth, 0.01f)
        assertEquals(24f, StarveilIcons.Delete.viewportHeight, 0.01f)
        val paths = StarveilIcons.Delete.root.filterIsInstance<VectorPath>()
        assertTrue("Delete icon must have stroke paths", paths.isNotEmpty())
        paths.forEach { path ->
            assertEquals(1.5f, path.strokeLineWidth, 0.01f)
        }

        render()
        rule.waitUntil(5_000) {
            onAllNodesWithTagCount("scene-delete-icon-1") > 0
        }
        val bounds = rule.onNodeWithTag("scene-delete-icon-1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(20f, (bounds.right - bounds.left).value, 0.5f)
        assertEquals(20f, (bounds.bottom - bounds.top).value, 0.5f)
        capture("h3-scenes-delete-icon-1.0-zh-Hans-ltr-light-inkblue")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `captures dark english scenes delete icon`() {
        render(dark = true, theme = ThemeColor.INK_BLUE)
        rule.waitUntil(5_000) { onAllNodesWithTagCount("scene-delete-icon-1") > 0 }
        capture("h3-scenes-delete-icon-1.0-en-ltr-dark-inkblue")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `captures zh-Hant pure black scenes delete icon`() {
        render(dark = true, black = true, theme = ThemeColor.CLAY)
        rule.waitUntil(5_000) { onAllNodesWithTagCount("scene-delete-icon-1") > 0 }
        capture("h3-scenes-delete-icon-1.0-zh-Hant-ltr-black-clay")
    }

    @Test
    fun `captures forced RTL scenes delete icon`() {
        render(theme = ThemeColor.MOSS_GREEN, rtl = true)
        rule.waitUntil(5_000) { onAllNodesWithTagCount("scene-delete-icon-1") > 0 }
        capture("h3-scenes-delete-icon-1.0-zh-Hans-rtl-light-mossgreen")
    }

    private fun onAllNodesWithTagCount(tag: String): Int =
        rule.onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true)
            .fetchSemanticsNodes().size
}

private class H3ScenesPrefs(initialScenes: List<Scene>) : PreferencesRepository {
    private val scenesFlow = MutableStateFlow(initialScenes)
    override val autoReconnect: Flow<Boolean> = flowOf(true)
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(true)
    override val bypassMainland: Flow<Boolean> = flowOf(false)
    override val routePreset: Flow<RoutePreset> = flowOf(RoutePreset.GLOBAL_PROXY)
    override val blockAds: Flow<Boolean> = flowOf(false)
    override val subscribedRulePacks: Flow<Set<String>> = flowOf(emptySet())
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    override val killSwitchMode: Flow<KillSwitchMode> = flowOf(KillSwitchMode.OFF)
    override val lastLeakCheck: Flow<LeakCheckRecord> = flowOf(LeakCheckRecord())
    override val subscriptionViaProxy: Flow<Boolean> = flowOf(false)
    override val ruleSetsCheckedAt: Flow<Long> = flowOf(0L)
    override val selectedProfileId: Flow<Long> = flowOf(0L)
    override val selectedGroupId: Flow<Long> = flowOf(0L)
    override val connectionTarget: Flow<ConnectionTarget> = flowOf(ConnectionTarget.None)
    override val scenes: Flow<List<Scene>> = scenesFlow
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override val lastHealthProbeAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastSuccessAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastFailureAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastError: Flow<String?> = flowOf(null)
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(emptyMap())
    override val subscriptionUsage: Flow<Map<Long, SubscriptionUserInfo>> = flowOf(emptyMap())
    override suspend fun setScenes(scenes: List<Scene>) { scenesFlow.value = scenes }
    override suspend fun setBypassMainland(enabled: Boolean) = Unit
    override suspend fun setRoutePreset(preset: RoutePreset) = Unit
    override suspend fun setBlockAds(enabled: Boolean) = Unit
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) = Unit
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) = Unit
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) = Unit
    override suspend fun setLocalApiEnabled(enabled: Boolean) = Unit
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) = Unit
    override suspend fun setAutoReconnect(enabled: Boolean) = Unit
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) = Unit
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) = Unit
    override suspend fun recordLeakCheck(record: LeakCheckRecord) = Unit
    override suspend fun recordManualPresetChange(atEpochMs: Long) = Unit
    override suspend fun recordHealthProbe(atEpochMs: Long) = Unit
    override suspend fun setSelectedProfileId(id: Long) = Unit
    override suspend fun setSelectedGroupId(id: Long) = Unit
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = Unit
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) = Unit
    override suspend fun setSubscriptionUsage(groupId: Long, info: SubscriptionUserInfo?) = Unit
}

private object H3EmptyProfiles : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(emptyList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = null
    override suspend fun upsert(profile: Profile): Long = profile.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteByGroup(groupId: Long) = Unit
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = Unit
}

private object H3EmptyGroups : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(emptyList())
    override suspend fun getById(id: Long): ProxyGroup? = null
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = null
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = null
    override suspend fun upsert(group: ProxyGroup): Long = group.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = Unit
}
