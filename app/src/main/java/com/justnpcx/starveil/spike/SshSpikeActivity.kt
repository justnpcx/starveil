package com.justnpcx.starveil.spike

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.connectbot.sshlib.AuthResult
import org.connectbot.sshlib.ConnectResult
import org.connectbot.sshlib.HostKeyVerifier
import org.connectbot.sshlib.KeyboardInteractiveCallback
import org.connectbot.sshlib.PublicKey
import org.connectbot.sshlib.SshClient
import org.connectbot.sshlib.SshClientConfig
import org.connectbot.terminal.ComposeController
import org.connectbot.terminal.Terminal
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory

/**
 * S0b spike screen (spike branch only, never merged to main).
 *
 * A local echo terminal that exercises termlib's Compose mode and the system
 * IME so the user can fill the per-cell Chinese IME matrix on their device.
 * Every byte the terminal would send to SSH is logged below the terminal.
 */
class SshSpikeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme { SpikeScreen(window) } }
    }
}

private fun findImeInputView(view: View): View? {
    if (view.javaClass.name.endsWith(".ImeInputView")) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            findImeInputView(view.getChildAt(i))?.let { return it }
        }
    }
    return null
}

private fun hexPreview(bytes: ByteArray): String {
    val hex = bytes.joinToString(" ") { "%02x".format(it) }
    val text = buildString {
        for (b in bytes) {
            val c = (b.toInt() and 0xff).toChar()
            append(if (c == '\r') "\\r" else if (c == '\n') "\\n" else if (c == '\t') "\\t" else if (c.code in 32..126) c else '·')
        }
    }
    return "$hex  [$text]"
}

private suspend fun sshlibSelfTest(): String {
    // Real reachable call chain for R8 size measurement (S0 gate 3): exercises
    // the sshlib APIs the production connection layer will use. The target is
    // a closed local port, so it fails fast without touching the network.
    val verifier = object : HostKeyVerifier {
        override suspend fun verify(key: PublicKey): Boolean = true
    }
    val cfg = SshClientConfig {
        host = "127.0.0.1"
        port = 1
        hostKeyVerifier = verifier
        obscureKeystrokeTimingIntervalMs = 0
        kexAlgorithms = "curve25519-sha256"
        encryptionAlgorithms = "chacha20-poly1305@openssh.com,aes256-gcm@openssh.com"
        hostKeyAlgorithms = "ssh-ed25519,ecdsa-sha2-nistp256,rsa-sha2-512"
    }
    val client = SshClient(cfg)
    val connect = client.connect()
    if (connect is ConnectResult.Success) {
        client.authenticatePassword("u", "p")
        client.authenticatePublicKey("u", "-----BEGIN OPENSSH PRIVATE KEY-----\n-----END OPENSSH PRIVATE KEY-----\n", null)
        client.authenticateKeyboardInteractive("u", object : KeyboardInteractiveCallback {
            override suspend fun onInfoRequest(
                name: String,
                instruction: String,
                promptList: List<KeyboardInteractiveCallback.Prompt>,
                respond: suspend (List<String>) -> Unit,
            ) {
                respond(List(promptList.size) { "" })
            }
        })
        val session = client.openSession()
        if (session != null) {
            session.requestPty("xterm-256color", 24, 80, 0, 0, ByteArray(0))
            session.resizeTerminal(80, 24, 0, 0)
            session.requestShell()
            session.write("echo hi\n".toByteArray())
            session.stdout.receiveCatching()
            session.requestExec("true")
            session.close()
        }
        client.ping()
        val sftp = client.openSftp()
        if (sftp is org.connectbot.sshlib.SftpResult.Success) sftp.value.close()
        client.openDirectTcpipTransport("127.0.0.1", 22)
        client.localPortForward(0, "127.0.0.1", 22)?.stop()
        client.dynamicPortForward(0, null)?.stop()
        client.remotePortForward("127.0.0.1", 0, "127.0.0.1", 22)?.stop()
    }
    client.disconnect()
    return connect.toString()
}

@Composable
private fun SpikeScreen(window: Window) {
    val view = LocalView.current
    val imm = remember(view) {
        view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val logs = remember { mutableStateListOf<String>() }
    var composeActive by remember { mutableStateOf(false) }
    var composedText by remember { mutableStateOf("") }
    var imeVisible by remember { mutableStateOf(false) }
    var altScreen by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var composeController by remember { mutableStateOf<ComposeController?>(null) }
    var composeInitialized by remember { mutableStateOf(false) }
    var emulator by remember { mutableStateOf<TerminalEmulator?>(null) }

    fun addLog(line: String) {
        android.util.Log.d("SshSpike", line)
        mainHandler.post {
            logs.add(line)
            if (logs.size > 200) logs.removeAt(0)
        }
    }

    // termlib 0.1.0 calls showSoftInput once right after composition and never
    // retries; on a cold start the window often has no focus yet, so the IME
    // never appears and taps cannot bring it back. Drive it from the host:
    // wait for attach/size/window focus, focus the ImeInputView, then show.
    fun showKeyboard(attempt: Int = 0) {
        val root = view.rootView
        val imeView = findImeInputView(root)
        val ready = imeView != null && imeView.isAttachedToWindow &&
            imeView.width > 0 && imeView.height > 0 && root.hasWindowFocus()
        if (!ready) {
            if (attempt < 30) {
                mainHandler.postDelayed({ showKeyboard(attempt + 1) }, 100)
            } else if (attempt == 30) {
                addLog("SHOW IME give-up attached=${imeView?.isAttachedToWindow} size=${imeView?.width}x${imeView?.height} winFocus=${root.hasWindowFocus()}")
            }
            return
        }
        val alreadyFocused = imeView!!.isFocused
        if (!alreadyFocused) imeView.requestFocus()
        mainHandler.postDelayed({
            val immShown = runCatching {
                imm.showSoftInput(imeView, InputMethodManager.SHOW_IMPLICIT)
            }.getOrDefault(false)
            val ctrlOk = runCatching {
                WindowCompat.getInsetsController(window, imeView).show(WindowInsetsCompat.Type.ime())
            }.isSuccess
            addLog("SHOW IME #$attempt focus=${imeView.isFocused} imm=$immShown ctrl=$ctrlOk winFocus=${root.hasWindowFocus()}")
        }, if (alreadyFocused) 0L else 80L)
    }

    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                addLog("window focus gained")
                mainHandler.postDelayed({ showKeyboard() }, 350)
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }

    val createdEmulator = remember {
        lateinit var ref: TerminalEmulator
        TerminalEmulatorFactory.create(
            onKeyboardInput = { bytes ->
                val cc = composeController
                addLog("TX ${bytes.size}B compose=${cc?.isComposeModeActive == true} buf=\"${cc?.getComposedText() ?: ""}\" ${hexPreview(bytes)}")
                // Local echo, posted asynchronously like a remote pty would.
                mainHandler.post { runCatching { ref.writeInput(bytes, 0, bytes.size) } }
            },
        ).also { ref = it; emulator = it }
    }

    LaunchedEffect(createdEmulator) {
        val welcome = "\u001b[2J\u001b[H" +
            "Starveil SSH S0b termlib IME spike\r\n" +
            "------------------------------------\r\n" +
            "1) 用系统输入法在此终端输入（拼音/中文/emoji）。\r\n" +
            "2) 下方日志显示终端实际发送的字节（TX）。\r\n" +
            "   红线：拼音组合期间不应出现 TX；选词上屏才出现最终中文。\r\n" +
            "3) 点按钮切换 Compose 模式；测组合退格、取消组合、中英双宽。\r\n" +
            "4) Alt 按钮模拟 tmux/vim 备用屏。\r\n" +
            "5) 切后台/切输入法后回来继续输入，观察是否丢字或重复。\r\n" +
            "\r\nspike$ "
        createdEmulator.writeInput(welcome.toByteArray(Charsets.UTF_8), 0, welcome.toByteArray(Charsets.UTF_8).size)
        // Fallback trigger in case the window was already focused before the listener attached.
        mainHandler.postDelayed({ showKeyboard() }, 500)
    }

    LaunchedEffect(Unit) {
        while (true) {
            val cc = composeController
            composeActive = cc?.isComposeModeActive == true
            composedText = cc?.getComposedText() ?: ""
            val insets = view.rootWindowInsets
            val visible = insets != null &&
                WindowInsetsCompat.toWindowInsetsCompat(insets, view)
                    .isVisible(WindowInsetsCompat.Type.ime())
            if (visible != imeVisible) {
                imeVisible = visible
                addLog("IME visible=$visible")
            }
            delay(200)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101418)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    "SSH 终端 Spike (S0b)  Compose=${if (composeActive) "ON" else "OFF"}  IME=${if (imeVisible) "ON" else "OFF"}",
                    color = Color.White,
                    fontSize = 13.sp,
                )
                if (composedText.isNotEmpty()) {
                    Text("组合中: $composedText", color = Color(0xFFFFD54F), fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = { showKeyboard() }) { Text("显示键盘", fontSize = 12.sp) }
                    Button(onClick = {
                        val cc = composeController
                        cc?.toggleComposeMode()
                        addLog("TOGGLE compose -> ${cc?.isComposeModeActive == true}")
                    }) { Text(if (composeActive) "Compose: ON" else "Compose: OFF", fontSize = 12.sp) }
                    Button(onClick = {
                        altScreen = !altScreen
                        val seq = if (altScreen) "\u001b[?1049h\u001b[2J\u001b[H~ fake vim / tmux alt screen ~\r\n"
                        else "\u001b[?1049l"
                        val b = seq.toByteArray(Charsets.UTF_8)
                        createdEmulator.writeInput(b, 0, b.size)
                        addLog("ALT screen -> $altScreen")
                    }) { Text(if (altScreen) "Alt: ON" else "Alt: OFF", fontSize = 12.sp) }
                    Button(onClick = { logs.clear() }) { Text("清空日志", fontSize = 12.sp) }
                    Button(onClick = {
                        addLog("sshlib self-test start")
                        scope.launch {
                            val result = withTimeoutOrNull(4000) { sshlibSelfTest() } ?: "timeout"
                            addLog("sshlib self-test: $result")
                        }
                    }) { Text("SSH 自检", fontSize = 12.sp) }
                }
            }
            Terminal(
                terminalEmulator = createdEmulator,
                modifier = Modifier.fillMaxWidth().weight(1f),
                typeface = Typeface.MONOSPACE,
                initialFontSize = 13.sp,
                backgroundColor = Color.Black,
                foregroundColor = Color(0xFFE6E6E6),
                selectionBackgroundColor = Color(0xFF3A4A5A),
                selectionForegroundColor = Color.White,
                keyboardEnabled = true,
                // Disable termlib's one-shot auto-show (it races window focus and
                // calls hideIme once); the host drives the IME instead.
                showSoftKeyboard = false,
                focusRequester = focusRequester,
                onTerminalTap = { showKeyboard() },
                onImeVisibilityChanged = { visible ->
                    imeVisible = visible
                    addLog("IME visible=$visible")
                },
                onComposeControllerAvailable = { controller ->
                    composeController = controller
                    if (!composeInitialized) {
                        composeInitialized = true
                        controller.startComposeMode()
                        addLog("ComposeController available; compose started ON")
                    }
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.35f)
                    .background(Color(0xFF1B2027))
                    .padding(6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("TX / 事件日志（${logs.size}）", color = Color(0xFF9FB3C8), fontSize = 11.sp)
                for (line in logs.takeLast(80)) {
                    Text(line, color = Color(0xFFD8DEE9), fontSize = 10.sp)
                }
            }
        }
    }
}
