package com.justnpcx.starveil.feature.ssh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 E1: the four SSH shell-framed secondary pages start their first
 * element 12dp below the 52dp title slot, like every other shell page.
 * (ssh/edit and ssh/edit/{hostUuid} share HostEditContent.)
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshShellPagesETest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun gap(message: String, actual: Float) {
        assertEquals(message, 12f, actual, 1f)
    }

    @Test
    fun `ssh shell pages start 12dp below the title slot`() {
        var page by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Column(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(StarveilSpacing.secondaryTopBarHeight)
                            .testTag("title-slot"),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        when (page) {
                            0 -> HostListContent(
                                hosts = listOf(
                                    SshHostEntity(
                                        uuid = "h1",
                                        name = "prod-web",
                                        address = "10.0.0.10",
                                        username = "root",
                                    ),
                                ),
                                groups = emptyList(),
                                keyCount = 0,
                                query = "",
                                onQueryChange = {},
                                onOpenKeyvault = {},
                                onOpenEdit = {},
                                onConnect = {},
                                onDeleteHost = {},
                                onCreateGroup = { _, _ -> },
                                onRenameGroup = { _, _, _ -> },
                                onDeleteGroup = {},
                            )
                            1, 2 -> HostEditContent(
                                initialHost = null,
                                groups = emptyList(),
                                keys = emptyList(),
                                allHosts = emptyList(),
                                knownHosts = emptyList(),
                                onOpenKeyvault = {},
                                onSave = { _, _ -> },
                                onDelete = {},
                                onCreateGroup = { _, _ -> },
                                onClearKnownHosts = { _, _ -> },
                            )
                            3 -> KeyvaultContent(
                                keys = emptyList(),
                                hosts = emptyList(),
                                onGenerate = { _, _, _ -> },
                                onDelete = { _, _ -> },
                            )
                            else -> SyncScreenContent(ui = SyncViewModel.UiState())
                        }
                    }
                }
            }
        }
        val fixtures = listOf(
            Triple(0, "ssh/hosts", "ssh-hosts-search"),
            Triple(1, "ssh/edit", "ssh-edit-fields-card"),
            Triple(2, "ssh/edit/{hostUuid}", "ssh-edit-fields-card"),
            Triple(3, "ssh/keyvault", "ssh-keyvault-empty"),
            Triple(4, "ssh/sync", "ssh-sync-status-card"),
        )
        for ((index, route, tag) in fixtures) {
            page = index
            rule.waitForIdle()
            val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
            val first = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            gap("$route title→first", (first.top - title.bottom).value)
        }
    }
}
