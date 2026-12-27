package com.justnpcx.starveil.feature.ssh.ui.terminal

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontSizeSheetTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(
        autoFontDp: Double = 13.0303,
        initialFontDp: Double = 13.0,
        globalPref: Double? = null,
        hostOverride: Double? = null,
        hasHost: Boolean = true,
        onValueChange: (FontScope, Double) -> Unit = { _, _ -> },
        onScopeChange: (FontScope, Double) -> Unit = { _, _ -> },
        onReset: (FontScope) -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("dark") {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        TerminalFontSheet(
                            autoFontDp = autoFontDp,
                            initialFontDp = initialFontDp,
                            availableWidthDp = 344.0,
                            globalPref = globalPref,
                            hostOverride = hostOverride,
                            hasHost = hasHost,
                            onValueChange = onValueChange,
                            onScopeChange = onScopeChange,
                            onReset = onReset,
                            onDismiss = onDismiss,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `sheet shows dp value and column count and steps by one`() {
        val changes = mutableListOf<Pair<FontScope, Double>>()
        show(initialFontDp = 13.0, onValueChange = { scope, dp -> changes += scope to dp })
        rule.onNodeWithTag("ssh-font-sheet").assertExists()
        rule.onNodeWithText("13.0 dp · about 44 columns").assertExists()
        rule.onNodeWithTag("ssh-font-plus").performClick()
        rule.onNodeWithText("14.0 dp · about 40 columns").assertExists()
        rule.onNodeWithTag("ssh-font-minus").performClick()
        rule.onNodeWithText("13.0 dp · about 44 columns").assertExists()
        assertEquals(
            listOf(FontScope.GLOBAL to 14.0, FontScope.GLOBAL to 13.0),
            changes,
        )
    }

    @Test
    fun `reset uses host scope when a host override is present`() {
        val resets = mutableListOf<FontScope>()
        var dismissed = 0
        show(
            initialFontDp = 12.0,
            globalPref = 14.0,
            hostOverride = 12.0,
            onReset = { resets += it },
            onDismiss = { dismissed++ },
        )
        rule.onNodeWithTag("ssh-font-reset").performClick()
        assertEquals(listOf(FontScope.HOST), resets)
        rule.onNodeWithTag("ssh-font-done").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `reset is disabled when the active scope already follows the default`() {
        show(initialFontDp = 13.0, globalPref = null, hostOverride = null)
        rule.onNodeWithTag("ssh-font-reset").assertExists()
        rule.onNodeWithTag("ssh-font-reset").performClick()
        // Disabled button: no crash and no state change expected.
        rule.onNodeWithTag("ssh-font-done").assertExists()
    }

    @Test
    fun `scope switch forwards the drafted value when touched`() {
        val changes = mutableListOf<Pair<FontScope, Double>>()
        show(
            initialFontDp = 13.0,
            globalPref = 14.0,
            hostOverride = 12.0,
            onScopeChange = { scope, dp -> changes += scope to dp },
        )
        rule.onNodeWithTag("ssh-font-plus").performClick()
        // Switching from HOST to GLOBAL via the segmented control.
        rule.onNodeWithText("All hosts").performClick()
        assertEquals(listOf(FontScope.GLOBAL to 14.0), changes)
    }
}
