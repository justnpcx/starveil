package com.justnpcx.starveil.feature.ssh.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.ssh.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.justnpcx.starveil.feature.ssh.connect.HostKeyPin
import com.justnpcx.starveil.feature.ssh.connect.ManualPasswordReason
import com.justnpcx.starveil.feature.ssh.connect.TrustSource
import com.justnpcx.starveil.feature.ssh.session.InteractionRequest
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SshHostKeyFramesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/ssh/B/screenshots").apply { mkdirs() }
    }

    private val fingerprint = "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    private val newFingerprint = "SHA256:BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB"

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

    private fun firstUse() = InteractionRequest.HostKeyFirstUse(
        id = "i1",
        sessionUuid = "s1",
        hostName = "example.com",
        address = "example.com",
        port = 22,
        algorithm = "ssh-ed25519",
        fingerprint = fingerprint,
        weakAlgorithm = false,
        algorithmChanged = false,
        previousAlgorithms = emptyList(),
    )

    private fun syncConfirm() = InteractionRequest.HostKeySyncConfirm(
        id = "i2",
        sessionUuid = "s1",
        hostName = "example.com",
        address = "example.com",
        port = 22,
        algorithm = "ssh-ed25519",
        fingerprint = fingerprint,
        sourceDeviceName = "Pixel 9",
        trustedAt = 1_700_000_000_000L,
    )

    private fun mismatch() = InteractionRequest.HostKeyMismatch(
        id = "i3",
        sessionUuid = "s1",
        hostName = "example.com",
        address = "example.com",
        port = 22,
        algorithm = "ssh-ed25519",
        oldPin = HostKeyPin(
            uuid = "kh1",
            address = "example.com",
            port = 22,
            algorithm = "ssh-ed25519",
            fingerprint = fingerprint,
            trustSource = TrustSource.LOCAL,
            trustedAt = 1_700_000_000_000L,
            sourceDevice = null,
        ),
        presentedFingerprint = newFingerprint,
        history = emptyList(),
    )

    @Test
    fun `host key first use dialog shows full fingerprint algorithm and verify hint`() {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshInteractionDialog(firstUse(), onResolve = {}, onDismiss = {})
                }
            }
        }
        rule.onNodeWithTag("ssh-hostkey-first-use-dialog").assertExists()
        rule.onNodeWithText(fingerprint).assertExists()
        rule.onNodeWithText("ssh-ed25519", substring = true).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_hostkey_guide)).assertExists()
        captureDialog("hostkey-first-use-en-360dp")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `host key first use dialog renders traditional chinese`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshInteractionDialog(firstUse(), onResolve = {}, onDismiss = {})
                }
            }
        }
        rule.onNodeWithTag("ssh-hostkey-first-use-dialog").assertExists()
        rule.onNodeWithText(fingerprint).assertExists()
        captureDialog("hostkey-first-use-zh-Hant-360dp")
    }

    @Test
    fun `host key sync confirm dialog names the source device and time`() {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshInteractionDialog(syncConfirm(), onResolve = {}, onDismiss = {})
                }
            }
        }
        rule.onNodeWithTag("ssh-hostkey-sync-dialog").assertExists()
        rule.onNodeWithText(fingerprint).assertExists()
        rule.onNodeWithText("Pixel 9", substring = true).assertExists()
        captureDialog("hostkey-sync-confirm-en-360dp")
    }

    @Test
    fun `manual password dialog shows the two inconsistent save-intent sublines`() {
        var reason by mutableStateOf(ManualPasswordReason.INTENT_ON_NO_CIPHERTEXT)
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    SshInteractionDialog(
                        InteractionRequest.ManualPassword(
                            id = "mp1",
                            sessionUuid = "s1",
                            hostName = "example.com",
                            username = "u",
                            reason = reason,
                        ),
                        onResolve = {},
                        onDismiss = {},
                    )
                }
            }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_manual_password_reason_intent_on_no_cipher)).assertExists()
        captureDialog("manual-password-intent-on-no-cipher-en-360dp")
        reason = ManualPasswordReason.INTENT_OFF_HAS_CIPHERTEXT
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_manual_password_reason_intent_off_has_cipher)).assertExists()
        reason = ManualPasswordReason.STALE_LOCAL_PASSWORD
        rule.waitForIdle()
        rule.onNodeWithText(rule.activity.getString(R.string.ssh_manual_password_reason_stale)).assertExists()
    }

    @Test
    fun `host key mismatch page blocks and shows both fingerprints`() {
        rule.setContent {
            StarveilTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    HostKeyMismatchPage(mismatch(), onResolve = {}, onDismiss = {})
                }
            }
        }
        rule.onNodeWithTag("ssh-hostkey-mismatch-page").assertExists()
        rule.onNodeWithText(fingerprint, substring = true).assertExists()
        rule.onNodeWithText(newFingerprint, substring = true).assertExists()
        capture("hostkey-mismatch-en-360dp")
    }
}
