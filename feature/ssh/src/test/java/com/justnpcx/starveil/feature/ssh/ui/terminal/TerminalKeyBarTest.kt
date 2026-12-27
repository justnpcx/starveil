package com.justnpcx.starveil.feature.ssh.ui.terminal

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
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
class TerminalKeyBarTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(
        preset: KeybarPreset = KeybarPreset.STANDARD,
        ctrlB: Boolean = true,
        alt: Boolean = true,
        modifiers: ModifierState = ModifierState(),
        onTapCtrl: () -> Unit = {},
        onLongPressCtrl: () -> Unit = {},
        onTapAlt: () -> Unit = {},
        onSendKey: (KeyId) -> Unit = {},
        initialAnchor: KeyId? = null,
        initialPreviousIds: List<KeyId>? = null,
        onAnchorChanged: (KeyId?, List<KeyId>) -> Unit = { _, _ -> },
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                ProvideTerminalTheme("dark") {
                    Box(modifier = Modifier.fillMaxSize()) {
                        TerminalKeyBar(
                            preset = preset,
                            ctrlB = ctrlB,
                            alt = alt,
                            modifiers = modifiers,
                            onTapCtrl = onTapCtrl,
                            onLongPressCtrl = onLongPressCtrl,
                            onTapAlt = onTapAlt,
                            onSendKey = onSendKey,
                            initialAnchor = initialAnchor,
                            initialPreviousIds = initialPreviousIds,
                            onAnchorChanged = onAnchorChanged,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `minimal double on is five keys across two pages at 360dp`() {
        show(preset = KeybarPreset.MINIMAL, ctrlB = true, alt = true)
        for (tag in listOf(
            "ssh-keybar", "ssh-key-esc", "ssh-key-ctrl", "ssh-key-ctrl_c",
            "ssh-key-tab", "ssh-key-left", "ssh-key-right", "ssh-key-ctrl_b", "ssh-key-alt",
            "ssh-key-up", "ssh-key-down",
        )) {
            rule.onNodeWithTag(tag).assertExists()
        }
        rule.onNodeWithTag("ssh-keybar-dot-0").assertExists()
        rule.onNodeWithTag("ssh-keybar-dot-1").assertExists()
        rule.onNodeWithTag("ssh-keybar-dot-2").assertDoesNotExist()
    }

    @Test
    fun `minimal double off is three keys and one page without dots`() {
        show(preset = KeybarPreset.MINIMAL, ctrlB = false, alt = false)
        rule.onNodeWithTag("ssh-key-tab").assertExists()
        rule.onNodeWithTag("ssh-key-left").assertExists()
        rule.onNodeWithTag("ssh-key-right").assertExists()
        rule.onNodeWithTag("ssh-key-ctrl_b").assertDoesNotExist()
        rule.onNodeWithTag("ssh-key-alt").assertDoesNotExist()
        rule.onNodeWithTag("ssh-keybar-dot-0").assertDoesNotExist()
    }

    @Test
    fun `standard double on is twenty keys across five pages`() {
        show(preset = KeybarPreset.STANDARD, ctrlB = true, alt = true)
        rule.onNodeWithTag("ssh-key-ctrl_b").assertExists()
        rule.onNodeWithTag("ssh-key-alt").assertExists()
        for (i in 0 until 5) {
            rule.onNodeWithTag("ssh-keybar-dot-$i").assertExists()
        }
        rule.onNodeWithTag("ssh-keybar-dot-5").assertDoesNotExist()
    }

    @Test
    fun `tmux double on is twenty keys across five pages`() {
        show(preset = KeybarPreset.TMUX, ctrlB = true, alt = true)
        rule.onNodeWithTag("ssh-key-ctrl_b").assertExists()
        rule.onNodeWithTag("ssh-key-alt").assertExists()
        for (i in 0 until 5) {
            rule.onNodeWithTag("ssh-keybar-dot-$i").assertExists()
        }
        rule.onNodeWithTag("ssh-keybar-dot-5").assertDoesNotExist()
    }

    @Test
    fun `tapping keys emits the right key ids`() {
        val sent = mutableListOf<KeyId>()
        var ctrlTaps = 0
        var altTaps = 0
        show(
            preset = KeybarPreset.STANDARD,
            ctrlB = true,
            alt = true,
            onTapCtrl = { ctrlTaps++ },
            onTapAlt = { altTaps++ },
            onSendKey = { sent += it },
        )
        rule.onNodeWithTag("ssh-key-tab").performClick()
        rule.onNodeWithTag("ssh-key-ctrl_c").performClick()
        rule.onNodeWithTag("ssh-key-ctrl").performClick()
        rule.onNodeWithTag("ssh-key-up").performClick()
        assertEquals(listOf(KeyId.TAB, KeyId.CTRL_C, KeyId.UP), sent)
        assertEquals(1, ctrlTaps)
        assertEquals(0, altTaps)
    }

    @Test
    fun `tapping the middle alt key invokes the alt toggle`() {
        val sent = mutableListOf<KeyId>()
        var altTaps = 0
        show(
            preset = KeybarPreset.MINIMAL,
            ctrlB = false,
            alt = true,
            onTapAlt = { altTaps++ },
            onSendKey = { sent += it },
        )
        rule.onNodeWithTag("ssh-key-alt").performClick()
        assertEquals(1, altTaps)
        assertEquals(emptyList<KeyId>(), sent)
    }

    @Test
    fun `ctrl armed state is announced through state description`() {
        show(preset = KeybarPreset.STANDARD, modifiers = ModifierState().tapCtrl())
        rule.onNodeWithTag("ssh-key-ctrl")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ctrl armed"))
    }

    @Test
    fun `ctrl locked state is announced through state description`() {
        show(preset = KeybarPreset.STANDARD, modifiers = ModifierState().longPressCtrl())
        rule.onNodeWithTag("ssh-key-ctrl")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ctrl locked"))
    }

    @Test
    fun `swiping up on tab sends shift tab`() {
        val sent = mutableListOf<KeyId>()
        show(onSendKey = { sent += it })
        rule.onNodeWithTag("ssh-key-tab").performTouchInput {
            swipeUp(startY = centerY + 10f, endY = centerY - 60f, durationMillis = 80)
        }
        assertEquals(listOf(KeyId.SHIFT_TAB), sent)
    }

    @Test
    fun `swiping up on ctrl sends ctrl b`() {
        val sent = mutableListOf<KeyId>()
        show(onSendKey = { sent += it })
        rule.onNodeWithTag("ssh-key-ctrl").performTouchInput {
            swipeUp(startY = centerY + 10f, endY = centerY - 60f, durationMillis = 80)
        }
        assertEquals(listOf(KeyId.CTRL_B), sent)
    }

    @Test
    fun `long pressing ctrl invokes lock callback`() {
        var locked = 0
        show(onLongPressCtrl = { locked++ })
        rule.onNodeWithTag("ssh-key-ctrl").performTouchInput {
            down(center)
        }
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithTag("ssh-key-ctrl").performTouchInput {
            up()
        }
        assertEquals(1, locked)
    }

    @Test
    fun `long pressing arrow repeats the key`() {
        val sent = mutableListOf<KeyId>()
        show(onSendKey = { sent += it })
        rule.onNodeWithTag("ssh-key-up").performTouchInput {
            down(center)
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithTag("ssh-key-up").performTouchInput {
            up()
        }
        assertEquals(true, sent.size >= 2)
        assertEquals(true, sent.all { it == KeyId.UP })
    }

    @Test
    fun `initial anchor is preserved and reported back`() {
        val anchors = mutableListOf<KeyId?>()
        show(
            preset = KeybarPreset.STANDARD,
            initialAnchor = KeyId.CTRL_E,
            onAnchorChanged = { anchor, _ -> anchors += anchor },
        )
        rule.waitForIdle()
        assertEquals(KeyId.CTRL_E, anchors.lastOrNull())
    }

    @Test
    fun `removed anchor falls back to the next surviving key`() {
        val oldIds = KeybarPresets.middleKeyIds(
            KeybarPreset.STANDARD,
            ctrlB = true,
            alt = true,
        )
        val anchors = mutableListOf<KeyId?>()
        show(
            preset = KeybarPreset.STANDARD,
            ctrlB = true,
            alt = false,
            initialAnchor = KeyId.ALT,
            initialPreviousIds = oldIds,
            onAnchorChanged = { anchor, _ -> anchors += anchor },
        )
        rule.waitForIdle()
        assertEquals(KeyId.CTRL_A, anchors.lastOrNull())
    }
}
