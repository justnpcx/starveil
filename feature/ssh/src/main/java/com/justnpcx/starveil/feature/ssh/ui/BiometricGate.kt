package com.justnpcx.starveil.feature.ssh.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.SystemClock
import android.view.Window
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import java.util.WeakHashMap
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Outcome of a key-vault authentication gate. */
enum class AuthGateResult {
    SUCCESS,
    CANCELLED,
    LOCKED,
    UNAVAILABLE,
    ERROR,
}

/**
 * App-level failure limiter for the key-vault gate. System BiometricPrompt has
 * its own lockout; this adds a deterministic per-process limit for repeated
 * failed biometric attempts (5 failures -> 30 s cooldown).
 */
class AuthGateLimiter(
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val maxFailures: Int = 5,
    private val lockMs: Long = 30_000L,
) {
    private var failures = 0
    private var lockedUntil = 0L

    fun canAttempt(): Boolean = clock() >= lockedUntil

    fun onSuccess() {
        failures = 0
        lockedUntil = 0L
    }

    fun onFailure() {
        failures++
        if (failures >= maxFailures) {
            failures = 0
            lockedUntil = clock() + lockMs
        }
    }

    fun onSystemLockout(permanent: Boolean) {
        failures = 0
        lockedUntil = if (permanent) Long.MAX_VALUE else clock() + lockMs
    }

    fun remainingLockMs(): Long = (lockedUntil - clock()).coerceAtLeast(0L)
}

object SshAuthGate {
    val limiter = AuthGateLimiter()
}

/**
 * Keeps FLAG_SECURE set on an Activity window while at least one secure
 * surface (export page, credential dialog) is composed, so nested dialogs
 * never clear the flag early.
 */
object SshSecureFlag {
    private val counts = WeakHashMap<Window, Int>()

    @Synchronized
    fun acquire(window: Window?) {
        if (window == null) return
        val next = (counts[window] ?: 0) + 1
        counts[window] = next
        if (next == 1) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    @Synchronized
    fun release(window: Window?) {
        if (window == null) return
        val current = counts[window] ?: return
        if (current <= 1) {
            counts.remove(window)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            counts[window] = current - 1
        }
    }
}

@Composable
internal fun SecureScreenEffect() {
    val context = LocalContext.current
    val window = context.findActivity()?.window
    DisposableEffect(window) {
        SshSecureFlag.acquire(window)
        onDispose { SshSecureFlag.release(window) }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

private fun resolveAuthenticators(context: Context): Int {
    val manager = BiometricManager.from(context)
    val strong = BiometricManager.Authenticators.BIOMETRIC_STRONG
    val weak = BiometricManager.Authenticators.BIOMETRIC_WEAK
    val credential = BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val biometric = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) strong else weak
    val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        listOf(strong or credential, strong, credential)
    } else {
        listOf(weak or credential, weak, credential)
    }
    val chosen = candidates.firstOrNull {
        manager.canAuthenticate(it) == BiometricManager.BIOMETRIC_SUCCESS
    } ?: 0
    if (chosen == 0) return 0
    // Some TV builds report DEVICE_CREDENTIAL as available but ship no
    // confirm-credential activity; fail closed instead of hanging forever.
    val hasBiometric = manager.canAuthenticate(biometric) == BiometricManager.BIOMETRIC_SUCCESS
    if (!hasBiometric && chosen and credential != 0) {
        val km = context.getSystemService(KeyguardManager::class.java)
        val intent = km?.createConfirmDeviceCredentialIntent("", "")
        val resolved = intent?.let { context.packageManager.resolveActivity(it, 0) }
        if (resolved == null) return 0
    }
    return chosen
}

/**
 * Show BiometricPrompt with device-credential fallback. When [cipher] is
 * supplied it is bound through CryptoObject (auth-per-use Keystore key).
 */
suspend fun authenticateWithBiometric(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    cipher: Cipher? = null,
): AuthGateResult {
    if (!SshAuthGate.limiter.canAttempt()) return AuthGateResult.LOCKED
    val authenticators = resolveAuthenticators(activity)
    if (authenticators == 0) return AuthGateResult.UNAVAILABLE
    return suspendCancellableCoroutine { cont ->
        var prompt: BiometricPrompt? = null
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                SshAuthGate.limiter.onSuccess()
                if (cont.isActive) cont.resume(AuthGateResult.SUCCESS)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val locked = errorCode == BiometricPrompt.ERROR_LOCKOUT ||
                    errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT
                if (errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT) {
                    SshAuthGate.limiter.onSystemLockout(permanent = true)
                } else if (errorCode == BiometricPrompt.ERROR_LOCKOUT) {
                    SshAuthGate.limiter.onSystemLockout(permanent = false)
                }
                if (cont.isActive) {
                    cont.resume(
                        when {
                            locked -> AuthGateResult.LOCKED
                            errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                                errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                                errorCode == BiometricPrompt.ERROR_CANCELED -> AuthGateResult.CANCELLED
                            else -> AuthGateResult.ERROR
                        },
                    )
                }
            }

            override fun onAuthenticationFailed() {
                SshAuthGate.limiter.onFailure()
                if (!SshAuthGate.limiter.canAttempt()) {
                    prompt?.cancelAuthentication()
                    if (cont.isActive) cont.resume(AuthGateResult.LOCKED)
                }
            }
        }
        prompt = BiometricPrompt(activity, activity.mainExecutor, callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()
        try {
            if (cipher != null) {
                prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
            } else {
                prompt.authenticate(info)
            }
        } catch (e: Exception) {
            if (cont.isActive) cont.resume(AuthGateResult.ERROR)
        }
    }
}
