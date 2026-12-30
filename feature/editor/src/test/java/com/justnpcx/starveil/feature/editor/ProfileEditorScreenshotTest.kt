package com.justnpcx.starveil.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SecurityMode
import com.justnpcx.starveil.core.model.TransportType
import com.justnpcx.starveil.core.model.TuicCongestionControl
import com.justnpcx.starveil.core.model.TuicUdpRelayMode
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Q-round editor screenshots: all seven protocols with the advanced block
 * open, at 360dp width. The page height is fitted to its content so the whole
 * form (quick fill, shared fields, protocol fields, advanced, save bar) is in
 * one frame without a dead strip above the save bar.
 *
 * Placeholder credentials only: the WireGuard private key is a literal
 * PLACEHOLDER string and is masked by the field anyway.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h2000dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileEditorScreenshotTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val baselineDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        File(root, "docs/ui-baselines/q-round/editor").apply { mkdirs() }
    }

    private data class Scene(
        val fileName: String,
        val type: ProfileType,
        val profileId: Long = 0L,
        val form: EditorForm,
    )

    private val vless = EditorForm(
        type = ProfileType.VLESS,
        name = "Tokyo-01",
        server = "node.example.com",
        port = "443",
        security = SecurityMode.TLS,
        sni = "sni.example.com",
        fingerprint = "chrome",
        transport = TransportType.WS,
        transportPath = "/ws",
        transportHost = "cdn.example.com",
        uuid = "11111111-2222-3333-4444-555555555555",
        flow = "xtls-rprx-vision",
    )

    private val scenes = listOf(
        Scene("editor-vless-add.png", ProfileType.VLESS, form = vless),
        Scene(
            "editor-vmess.png",
            ProfileType.VMESS,
            form = EditorForm(
                type = ProfileType.VMESS,
                name = "Osaka-02",
                server = "vmess.example.com",
                port = "8443",
                security = SecurityMode.TLS,
                sni = "sni.example.com",
                fingerprint = "firefox",
                transport = TransportType.GRPC,
                transportServiceName = "grpc-svc",
                uuid = "11111111-2222-3333-4444-555555555555",
                alterId = "0",
                vmessSecurity = "auto",
            ),
        ),
        Scene(
            "editor-trojan.png",
            ProfileType.TROJAN,
            form = EditorForm(
                type = ProfileType.TROJAN,
                name = "Seoul-Edge",
                server = "trojan.example.com",
                port = "443",
                security = SecurityMode.TLS,
                sni = "sni.example.com",
                fingerprint = "chrome",
                transport = TransportType.HTTP,
                transportPath = "/",
                transportHost = "cdn.example.com",
                password = "PLACEHOLDER_PASSWORD",
            ),
        ),
        Scene(
            "editor-shadowsocks.png",
            ProfileType.SHADOWSOCKS,
            form = EditorForm(
                type = ProfileType.SHADOWSOCKS,
                name = "SS-Node",
                server = "ss.example.com",
                port = "8388",
                ssMethod = "aes-256-gcm",
                password = "PLACEHOLDER_PASSWORD",
            ),
        ),
        Scene(
            "editor-hysteria2.png",
            ProfileType.HYSTERIA2,
            form = EditorForm(
                type = ProfileType.HYSTERIA2,
                name = "HY2-Node",
                server = "hy2.example.com",
                port = "443",
                security = SecurityMode.TLS,
                sni = "sni.example.com",
                fingerprint = "chrome",
                password = "PLACEHOLDER_PASSWORD",
                obfsType = "salamander",
                obfsPassword = "PLACEHOLDER_OBFS",
                upMbps = "100",
                downMbps = "500",
            ),
        ),
        Scene(
            "editor-tuic.png",
            ProfileType.TUIC,
            form = EditorForm(
                type = ProfileType.TUIC,
                name = "TUIC-Node",
                server = "tuic.example.com",
                port = "443",
                security = SecurityMode.TLS,
                sni = "sni.example.com",
                fingerprint = "chrome",
                uuid = "11111111-2222-3333-4444-555555555555",
                password = "PLACEHOLDER_PASSWORD",
                tuicCongestion = TuicCongestionControl.BBR,
                tuicUdpRelay = TuicUdpRelayMode.NATIVE,
            ),
        ),
        Scene(
            "editor-wireguard-edit.png",
            ProfileType.WIREGUARD,
            profileId = 7L,
            form = EditorForm(
                id = 7L,
                type = ProfileType.WIREGUARD,
                name = "WG-Exit",
                server = "198.51.100.10",
                port = "51820",
                wgPrivateKey = "PLACEHOLDER_WG_PRIVATE_KEY",
                wgAddress = "2001:db8:1:2::2/64",
                wgDns = "2001:db8:64::1, 2001:db8:64::2, 2001:db8:64::3, 2001:db8:64::4",
                wgMtu = "1420",
                wgPeerPublicKey = "PLACEHOLDER_PEER_PUBLIC_KEY",
                wgPeerEndpoint = "198.51.100.10",
                wgPeerPort = "51820",
                wgAllowedIps = "::/1, 8000::/1",
                wgPreSharedKey = "PLACEHOLDER_PRESHARED_KEY",
                wgPersistentKeepalive = "15",
                wgListenPort = "",
            ),
        ),
    )

    @Composable
    private fun SceneHost(scene: Scene, heightDp: Float) {
        ProfileEditorScreenContent(
            type = scene.type,
            profileId = scene.profileId,
            state = EditorUiState(form = scene.form),
            onDone = {},
            onType = {},
            onUpdate = {},
            onPaste = { false },
            onUndo = {},
            onSave = {},
            initialAdvancedOpen = true,
        )
    }

    @Test
    fun `editor Q round baselines`() {
        var scene by mutableStateOf(scenes.first())
        var heightDp by mutableStateOf(800f)
        rule.setContent {
            val density = LocalDensity.current
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heightDp.dp)
                            .background(StarveilColors.bg),
                    ) {
                        SceneHost(scene = scene, heightDp = heightDp)
                    }
                }
            }
        }
        for (candidate in scenes) {
            scene = candidate
            heightDp = 800f
            rule.waitForIdle()
            val density = rule.activity.resources.displayMetrics.density
            val scrollNode = rule.onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
            ).fetchSemanticsNode()
            val maxScrollPx = scrollNode.config[SemanticsProperties.VerticalScrollAxisRange]
                .maxValue()
            val fitted = 800f + maxScrollPx / density + 1f
            heightDp = fitted
            rule.waitForIdle()
            assertGolden(candidate.fileName, fitted)
        }
    }

    private fun assertGolden(name: String, heightDp: Float) {
        val actual = drawContent(heightDp)
        val file = File(baselineDir, name)
        if (!file.exists()) {
            file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("golden: wrote ${file.absolutePath}")
            return
        }
        val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("cannot read ${file.absolutePath}")
        assertTrue(
            "$name drifted from its baseline: ${differenceRatio(expected, actual)}",
            differenceRatio(expected, actual) < 0.002,
        )
    }

    private fun drawContent(heightDp: Float): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val density = rule.activity.resources.displayMetrics.density
        val crop = (heightDp * density).roundToInt().coerceIn(1, view.height)
        val bmp = Bitmap.createBitmap(width, crop, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        return bmp
    }

    private fun differenceRatio(a: Bitmap, b: Bitmap): Double {
        if (a.width != b.width || a.height != b.height) return 1.0
        val pa = IntArray(a.width * a.height)
        val pb = IntArray(b.width * b.height)
        a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        b.getPixels(pb, 0, b.width, 0, 0, b.width, b.height)
        var different = 0
        for (i in pa.indices) {
            val x = pa[i]
            val y = pb[i]
            val dr = abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF))
            val dg = abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF))
            val db = abs((x and 0xFF) - (y and 0xFF))
            if (dr > 8 || dg > 8 || db > 8) different++
        }
        return different.toDouble() / pa.size
    }
}
