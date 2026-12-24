package com.justnpcx.starveil.feature.dashboard

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** G2/E-A2: the info layer scrim is an accessible Close button and the focus order. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeInfoSheetScrimTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun state(
        loading: Boolean = false,
        subscription: Boolean = true,
    ) = DashboardUiState(
        connectionState = ConnectionState.CONNECTED,
        initialLoading = loading,
        selectedNodeName = "Tokyo-01",
        subscriptionName = if (subscription) "Sub" else null,
        subscriptionGroupId = if (subscription) 1L else null,
        subscriptionRefreshable = subscription,
    )

    private fun setSheet(
        state: DashboardUiState,
        onDismiss: () -> Unit = {},
    ) {
        rule.setContent {
            CompositionLocalProvider(LocalAnimationsEnabled provides false) {
                StarveilTheme {
                    HomeInfoSheet(
                        visible = true,
                        state = state,
                        connected = true,
                        nowMs = 1_700_000_000_000L,
                        onDismiss = onDismiss,
                        onSelectRecent = {},
                        onRefresh = {},
                        onCopyIp = {},
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `scrim is a Close button with the last traversal index and dismisses`() {
        var dismissed = 0
        setSheet(state(), onDismiss = { dismissed++ })

        rule.onNodeWithTag("home-info-scrim")
            .assertContentDescriptionEquals("关闭")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f))

        rule.onNodeWithTag("home-info-scrim").performClick()
        rule.waitForIdle()
        assertEquals(1, dismissed)
    }

}
