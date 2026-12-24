package com.justnpcx.starveil.feature.dashboard

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AvailabilityBand
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** G3/E-A5: the picker's tappable latency pill has a 48dp tall hit box. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PickerPillHitZoneTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `picker latency pill is 48dp tall and still retests on tap`() {
        var retests = 0
        val profile = Profile(
            id = 1L,
            name = "Tokyo-01",
            type = ProfileType.VLESS,
            server = "node.example",
            port = 443,
            country = "JP",
        )
        val health = NodeHealth(
            samples = emptyList(),
            emaMs = 142L,
            availabilityPct = 100f,
            band = AvailabilityBand.GOOD,
            collecting = false,
        )
        rule.setContent {
            StarveilTheme {
                CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                    PickerContent(
                        nodes = listOf(PickerNodeUi(profile, health)),
                        groups = emptyList(),
                        recent = emptyList(),
                        selectedId = null,
                        auto = false,
                        autoLabel = null,
                        autoMs = null,
                        onSelect = {},
                        onAuto = {},
                        onManage = {},
                        onRetest = { retests++ },
                    )
                }
            }
        }
        rule.waitForIdle()
        val pill = rule.onNode(hasText("142 ms") and hasClickAction())
            .getUnclippedBoundsInRoot()
        assertEquals(56f, (pill.right - pill.left).value, 0.5f)
        assertEquals(48f, (pill.bottom - pill.top).value, 0.5f)
        rule.onNode(hasText("142 ms") and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals(1, retests)
    }
}
