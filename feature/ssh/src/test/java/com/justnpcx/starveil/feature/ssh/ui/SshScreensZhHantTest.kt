package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshScreensZhHantTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/ssh/A/screenshots").apply { mkdirs() }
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

    private val hosts = listOf(
        SshHostEntity(
            uuid = "h1",
            name = "prod-web",
            address = "10.0.0.10",
            username = "root",
            groupUuid = "g1",
            lastConnectedAt = 300L,
        ),
        SshHostEntity(
            uuid = "h2",
            name = "nas",
            address = "10.0.0.12",
            username = "admin",
        ),
    )

    @Test
    fun `host list zh-Hant shows traditional strings and unit counts`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    HostListContent(
                        hosts = hosts,
                        groups = listOf(SshGroupEntity(uuid = "g1", name = "工作")),
                        keyCount = 1,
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
                }
            }
        }
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.ssh_group_header, "最近連線", 1)).assertExists()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.ssh_group_header, "工作", 1)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_keyvault_entry, 1)).assertExists()
        capture("host-list-zh-Hant-360dp")
    }

    @Test
    fun `host edit zh-Hant shows traditional labels`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    HostEditContent(
                        initialHost = null,
                        groups = emptyList(),
                        keys = emptyList(),
                        allHosts = emptyList(),
                        knownHosts = emptyList(),
                        onOpenKeyvault = {},
                        onSave = { _, done -> done(Result.success(com.justnpcx.starveil.feature.ssh.data.SaveOutcome("new", true, false))) },
                        onDelete = {},
                        onCreateGroup = { _, done -> done(true, null) },
                        onClearKnownHosts = { _, done -> done(true) },
                    )
                }
            }
        }
        rule.onNodeWithTag("ssh-edit-name").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_field_name)).assertExists()
        capture("host-edit-zh-Hant-360dp")
    }
}
