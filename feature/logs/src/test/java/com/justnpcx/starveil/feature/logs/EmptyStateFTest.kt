package com.justnpcx.starveil.feature.logs

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 F3: the whole app has one empty-state component.
 *
 * The old EmptyState.kt is deleted, every screen that shows an empty list
 * renders StarveilEmptyState (its card carries starveil-empty-state), and the
 * logs empty/no-match states are measured as the representative app screen:
 * one card on the content column, title + body, at most one action.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmptyStateFTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-f-20261229").apply { mkdirs() }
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

    private fun renderLogs(state: LogsUiState, dark: Boolean = false, scale: Float = 1f) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        LogsContent(
                            state = state,
                            onQueryChange = {},
                            onToggleLevel = {},
                            onRefresh = {},
                            onClearFilters = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `logs empty state is the shared card with one action`() {
        renderLogs(LogsUiState(loading = false, totalLines = 0))
        rule.onNodeWithTag("logs-empty").assertExists()
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        rule.onNodeWithText("还没有日志").assertExists()
        rule.onAllNodes(
            hasClickAction() and hasAnyAncestor(hasTestTag("starveil-empty-state")),
        ).assertCountEquals(1)
        val card = rule.onNodeWithTag("starveil-empty-state").getUnclippedBoundsInRoot()
        assertEquals("card left 16dp", 16f, card.left.value, 1f)
        assertEquals("card right 344dp", 344f, card.right.value, 1f)
        capture("logs-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `logs no-match state is the shared card with one action and dark capture`() {
        var dark by mutableStateOf(false)
        rule.setContent {
            StarveilTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    LogsContent(
                        state = LogsUiState(
                            lines = emptyList(),
                            query = "zzz",
                            totalLines = 4,
                            loading = false,
                        ),
                        onQueryChange = {},
                        onToggleLevel = {},
                        onRefresh = {},
                        onClearFilters = {},
                    )
                }
            }
        }
        rule.onNodeWithTag("logs-nomatch").assertExists()
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        rule.onAllNodes(
            hasClickAction() and hasAnyAncestor(hasTestTag("starveil-empty-state")),
        ).assertCountEquals(1)
        val card = rule.onNodeWithTag("starveil-empty-state").getUnclippedBoundsInRoot()
        assertEquals("card left 16dp", 16f, card.left.value, 1f)
        assertEquals("card right 344dp", 344f, card.right.value, 1f)
        capture("logs-nomatch-1.0-zh-Hans-ltr-light")
        dark = true
        rule.waitForIdle()
        capture("logs-nomatch-1.0-zh-Hans-ltr-dark")
    }

    @Test
    fun `logs empty en copy and 2_0 scale`() {
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        LogsContent(
                            state = LogsUiState(loading = false, totalLines = 0),
                            onQueryChange = {},
                            onToggleLevel = {},
                            onRefresh = {},
                            onClearFilters = {},
                        )
                    }
                }
            }
        }
        rule.onNodeWithText("No logs yet").assertExists()
        capture("logs-empty-1.0-en-ltr-light")
        scale = 2f
        rule.waitForIdle()
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        capture("logs-empty-2.0-en-ltr-light")
    }

    @Test
    fun `only one shared empty state component exists and every consumer uses it`() {
        val root = File(System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set"))
        val old = File(root, "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/EmptyState.kt")
        assertTrue("EmptyState.kt is deleted", !old.exists())

        val mainDirs = listOf(File(root, "core/ui/src/main"), File(root, "app/src/main")) +
            File(root, "feature").listFiles().orEmpty().map { File(it, "src/main") }
        val mainKt = mainDirs
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
        var sharedDefs = 0
        mainKt.forEach { file ->
            val text = file.readText()
            if (Regex("""fun\s+EmptyState\s*\(""").containsMatchIn(text)) {
                throw AssertionError("hand-written EmptyState in ${file.relativeTo(root)}")
            }
            sharedDefs += Regex("""fun\s+StarveilEmptyState\s*\(""").findAll(text).count()
        }
        assertEquals("exactly one StarveilEmptyState definition", 1, sharedDefs)

        val consumers = listOf(
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/HostListScreen.kt",
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/KeyvaultScreen.kt",
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SshCommandsSheet.kt",
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/SftpScreen.kt",
            "feature/ssh/src/main/java/com/justnpcx/starveil/feature/ssh/ui/ForwardScreen.kt",
            "feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/DnsLogScreen.kt",
            "feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/ConnectionsScreen.kt",
            "feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/SettingsScreen.kt",
            "feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/PerAppScreen.kt",
            "feature/settings/src/main/java/com/justnpcx/starveil/feature/settings/RuleTestScreen.kt",
            "feature/logs/src/main/java/com/justnpcx/starveil/feature/logs/LogsScreen.kt",
            "feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/RulesSecondaryScreens.kt",
            "feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/FlowScreen.kt",
            "feature/rules/src/main/java/com/justnpcx/starveil/feature/rules/ScenesScreen.kt",
            "feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesScreen.kt",
            "feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/ProfilesAddPanel.kt",
            "feature/dashboard/src/main/java/com/justnpcx/starveil/feature/dashboard/NodePickerSheet.kt",
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/NodeChoiceList.kt",
        )
        consumers.forEach { rel ->
            val text = File(root, rel).readText()
            assertTrue("$rel uses StarveilEmptyState", text.contains("StarveilEmptyState("))
            if (!rel.endsWith("NodeChoiceList.kt")) {
                assertTrue("$rel imports the shared component", text.contains("import com.justnpcx.starveil.core.ui.components.StarveilEmptyState"))
            }
        }
    }
}
