package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyvaultScreenTest {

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

    private fun captureDialog(name: String) {
        rule.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        requireNotNull(dialog) { "no dialog shown for $name" }
        val base = rule.activity.window.decorView
        val width = base.width.takeIf { it > 0 } ?: 1080
        val height = base.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        base.draw(canvas)
        val decor = dialog.window!!.decorView
        val metrics = rule.activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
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

    private val key = SshKeyEntity(
        uuid = "k1",
        name = "laptop",
        algorithm = "ed25519",
        publicKey = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAITestKeyMaterial",
        fingerprint = "SHA256:abcdef123456",
        createdAt = 100,
    )

    private fun setVault(
        keys: List<SshKeyEntity> = listOf(key),
        hosts: List<SshHostEntity> = emptyList(),
        onGenerate: (String, com.justnpcx.starveil.feature.ssh.crypto.SshKeyAlgorithm, (Boolean) -> Unit) -> Unit =
            { _, _, done -> done(true) },
        onDelete: (String, (Boolean) -> Unit) -> Unit = { _, done -> done(true) },
    ) {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    KeyvaultContent(
                        keys = keys,
                        hosts = hosts,
                        onGenerate = onGenerate,
                        onDelete = onDelete,
                    )
                }
            }
        }
    }

    @Test
    fun `empty keyvault shows empty state and generate button`() {
        setVault(keys = emptyList())
        rule.onNodeWithTag("ssh-keyvault-empty").assertExists()
        rule.onNodeWithTag("ssh-keyvault-generate").assertExists()
        capture("keyvault-empty-en-360dp")
    }

    @Test
    fun `key list shows name algorithm fingerprint and detail dialog`() {
        setVault()
        rule.onNodeWithTag("ssh-keyvault-list").assertExists()
        rule.onNodeWithTag("ssh-key-row-k1").assertExists()
        rule.onNodeWithText("laptop").assertExists()
        rule.onNodeWithText("ed25519 · SHA256:abcdef123456").assertExists()
        capture("keyvault-list-en-360dp")

        rule.onNodeWithTag("ssh-key-row-k1").performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_key_detail_title)).assertExists()
        rule.onNodeWithText(key.publicKey).assertExists()
        rule.onNodeWithTag("ssh-key-copy-public").assertExists()
        rule.onNodeWithTag("ssh-key-delete").assertExists()
        captureDialog("keyvault-detail-en-360dp")
    }

    @Test
    fun `generate key button opens the prompt dialog`() {
        setVault(keys = emptyList())
        // A text field inside AlertDialog never idles under Robolectric, so
        // assert the dialog window without Compose queries after it opens.
        rule.onNodeWithTag("ssh-keyvault-generate").performClick()
        rule.mainClock.autoAdvance = false
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        org.junit.Assert.assertNotNull(ShadowDialog.getLatestDialog())
    }

    @Test
    fun `delete key shows referencing host count and calls back`() {
        val host = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "key",
            keyUuid = "k1",
        )
        var deleted: String? = null
        setVault(hosts = listOf(host), onDelete = { uuid, done ->
            deleted = uuid
            done(true)
        })
        rule.onNodeWithTag("ssh-key-row-k1").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-key-delete").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete_key_confirm, 1)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete)).performClick()
        rule.waitForIdle()
        assertEquals("k1", deleted)
    }

    @Test
    fun `delete key without references shows the zero copy`() {
        setVault()
        rule.onNodeWithTag("ssh-key-row-k1").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-key-delete").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_delete_key_confirm_zero)).assertExists()
    }
    @Test
    fun `imported key row shows source and sync and detail lists references`() {
        val imported = key.copy(
            source = "imported",
            syncOptIn = 1,
            syncOptInEffective = 1,
            privateEncrypted = 1,
        )
        val host = SshHostEntity(
            uuid = "h1",
            name = "prod",
            address = "10.0.0.10",
            username = "root",
            authMethod = "key",
            keyUuid = "k1",
        )
        setVault(keys = listOf(imported), hosts = listOf(host))
        rule.onNodeWithText("Imported · Sync on").assertExists()
        rule.onNodeWithTag("ssh-key-row-k1").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("prod · 10.0.0.10").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_key_copy_authorized)).assertExists()
        rule.onNodeWithTag("ssh-key-copy-authorized").assertExists()
    }

    @Test
    fun `require auth switch asks for confirmation before enabling`() {
        setVault()
        rule.onNodeWithTag("ssh-key-row-k1").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-key-require-auth-switch").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_key_auth_enable_title)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_key_auth_enable_body)).assertExists()
    }

    @Test
    fun `export screen shows warning and sets flag secure`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg),
                ) {
                    KeyExportScreen(
                        key = key.copy(privateEncrypted = 1),
                        onBack = {},
                        onExport = { _, _ -> Result.failure(IllegalStateException("no")) },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("ssh-key-export-warning").assertExists()
        val flags = rule.activity.window.attributes.flags
        assertTrue(flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
    }

}
