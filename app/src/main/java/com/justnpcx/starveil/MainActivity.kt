package com.justnpcx.starveil

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.rememberNavController
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.model.ThemeMode
import com.justnpcx.starveil.core.model.THEME_SELECTION_CUSTOM
import com.justnpcx.starveil.core.model.ThemeRgb
import com.justnpcx.starveil.core.ui.components.LocalAppSnackbar
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.PureBlackPalette
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.kernel.KernelDiagnostics
import com.justnpcx.starveil.core.probe.LeakCheckRunner
import com.justnpcx.starveil.core.probe.NodeHealthSampler
import com.justnpcx.starveil.core.probe.NodeLatencyTester
import com.justnpcx.starveil.deeplink.DeepLinkInbox
import com.justnpcx.starveil.feature.ssh.session.SshAppForeground
import com.justnpcx.starveil.feature.ssh.sync.WebdavAutoSync
import com.justnpcx.starveil.notification.FailureNotifications
import com.justnpcx.starveil.ui.StarveilNavHost
import com.justnpcx.starveil.ui.StarveilShell
import com.justnpcx.starveil.ui.WelcomeScreen
import com.justnpcx.starveil.core.ui.snackbar.UndoSnackbarHost
import com.justnpcx.starveil.ui.AppUndoBus
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The single Activity. All screens are Compose destinations inside
 * [StarveilNavHost]; this Activity owns only window + navigation chrome.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    /** The Activity is the composition root, so it reads the theme directly. */
    @Inject
    lateinit var preferences: PreferencesRepository

    /**
     * The app's undo channel. The shell owns the Snackbar because it has to
     * outlive the screen that raised it (K2).
     */
    @Inject
    lateinit var undoBus: AppUndoBus

    /**
     * Keeps the node health curve fed. Started and stopped by this Activity's
     * lifecycle rather than by a scheduler: "foreground only" is the design
     * (nothing should wake the radio while the app is closed), and
     * [repeatOnLifecycle] is that policy expressed once.
     */
    @Inject
    lateinit var healthSampler: NodeHealthSampler

    /** The Nodes screen's latency button; injected here so the screen stays free of the kernel. */
    @Inject
    lateinit var latencyTester: NodeLatencyTester

    /** The leak self-check reads the VpnService, which only :app may touch. */
    @Inject
    lateinit var leakCheckRunner: LeakCheckRunner

    /** Holds a share link until a screen can import it. */
    @Inject
    lateinit var deepLinks: DeepLinkInbox

    /** Foreground WebDAV auto sync (no WorkManager; see WebdavAutoSync). */
    @Inject
    lateinit var webdavAutoSync: WebdavAutoSync

    /** A failure notification tap asked for the diagnostics page. */
    private val openDiagnosticsRequest = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // A share link that launched the app. `savedInstanceState == null` is
        // the difference between a fresh launch and a recreation: on a
        // recreation the intent is the same one, and the inbox is what stops it
        // being imported twice, but not re-offering it here keeps the intent
        // from being re-read at all.
        if (savedInstanceState == null) offerDeepLink(intent)
        consumeDiagnosticsIntent(intent)
        webdavAutoSync.start()

        // Sampling stops when the app is not visible and resumes when it is.
        // The sampler loops until its coroutine is cancelled, so there is no
        // job held anywhere to forget to cancel.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                healthSampler.run()
            }
        }

        setContent {
            val themeMode by preferences.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val pureBlack by preferences.pureBlack
                .collectAsStateWithLifecycle(initialValue = false)
            val themeColor by preferences.themeColor
                .collectAsStateWithLifecycle(initialValue = ThemeColor.DEFAULT)
            val themeSelection by preferences.themeSelection
                .collectAsStateWithLifecycle(initialValue = ThemeColor.DEFAULT.name)
            val customHex by preferences.customThemeColor
                .collectAsStateWithLifecycle(initialValue = null)
            val welcomeSeen by preferences.welcomeSeen
                .collectAsStateWithLifecycle(initialValue = false)
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Both bars are transparent over the page. The icon grade flips with
            // the palette: dark glyphs on the light page, light glyphs on the
            // dark one. Leaving it fixed is how a dark theme ends up with
            // invisible status icons.
            LaunchedEffect(dark, pureBlack) {
                val bg = when {
                    dark && pureBlack -> PureBlackPalette.bg.toArgb()
                    dark -> DarkPalette.bg.toArgb()
                    else -> LightPalette.bg.toArgb()
                }
                window.setBackgroundDrawable(ColorDrawable(bg))
            }
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val openDiagnostics by openDiagnosticsRequest.collectAsStateWithLifecycle()
            val customThemeColor = if (themeSelection == THEME_SELECTION_CUSTOM) {
                ThemeRgb.parse(customHex)?.let {
                    Color(it.r / 255f, it.g / 255f, it.b / 255f, 1f)
                }
            } else {
                null
            }
            StarveilTheme(
                darkTheme = dark,
                pureBlack = pureBlack,
                themeColor = themeColor,
                customThemeColor = customThemeColor,
            ) {
                if (!welcomeSeen) {
                    WelcomeScreen(onStart = {
                        scope.launch { preferences.markWelcomeSeen() }
                    })
                } else {
                    CompositionLocalProvider(LocalAppSnackbar provides snackbarHostState) {
                    StarveilShell(
                        navController = navController,
                        snackbarHost = {
                            UndoSnackbarHost(
                                requests = undoBus,
                                hostState = snackbarHostState,
                            )
                        },
                    ) {
                        // The shell applies its own bar insets to the content; a
                        // second padding here would be the bars counted twice.
                        StarveilNavHost(
                            navController = navController,
                            latencyTester = latencyTester,
                            leakCheckRunner = leakCheckRunner,
                            deepLinks = deepLinks,
                            openDiagnostics = openDiagnostics,
                            onOpenDiagnosticsHandled = { openDiagnosticsRequest.value = false },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    }
                }
            }
        }
    }

    /**
     * The app was already running when the link arrived.
     *
     * `singleTask` in the manifest is what makes this happen instead of a second
     * copy of the app being started; without it the tap would open a second
     * Activity whose tunnel belongs to the first.
     */
    override fun onStart() {
        super.onStart()
        SshAppForeground.set(true)
    }

    override fun onStop() {
        SshAppForeground.set(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Replaces the Activity's intent, so a recreation sees this one rather
        // than the launch intent from before the tap.
        setIntent(intent)
        offerDeepLink(intent)
        consumeDiagnosticsIntent(intent)
    }

    private fun consumeDiagnosticsIntent(intent: Intent?) {
        if (intent?.action == FailureNotifications.ACTION_OPEN_DIAGNOSTICS) {
            openDiagnosticsRequest.value = true
            intent.action = null
        }
    }

    /**
     * Hand a `VIEW` intent's link to the inbox.
     *
     * `dataString` rather than `data.toString()`: the latter normalises the
     * URI, and a `vmess://` body is base64 that a normalising round trip can
     * alter — the parser would then fail on a link that was fine.
     *
     * The link itself is never logged. It carries the node's credentials, and
     * the whole point of the redaction rule is that those do not reach a log.
     */
    private fun offerDeepLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val accepted = deepLinks.offer(intent.dataString)
        if (!accepted && intent.dataString != null) {
            KernelDiagnostics.log("ignored a link this app cannot parse")
        }
    }
}
