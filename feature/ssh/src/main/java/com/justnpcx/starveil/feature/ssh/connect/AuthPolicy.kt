package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity

enum class SshAuthMethod(val storage: String) {
    KEY("key"),
    PASSWORD("password"),
    PASSWORD_2FA("password_2fa");

    companion object {
        fun fromStorage(raw: String?): SshAuthMethod = when (raw) {
            "password" -> PASSWORD
            "password_2fa" -> PASSWORD_2FA
            else -> KEY
        }
    }
}

/** Why key login is blocked at preflight (zero dial, never falls back to password). */
enum class KeyBlockReason {
    /** `key_uuid` is null. */
    KEY_UUID_MISSING,

    /** `key_uuid` points to a key that was deleted or is missing. */
    KEY_DELETED,

    /** The key exists but this device has only the public half. */
    KEY_PUBLIC_ONLY,
}

sealed interface KeyPreflight {
    data class Ok(val key: SshKeyEntity, val encrypted: Boolean) : KeyPreflight
    data class Blocked(val reason: KeyBlockReason) : KeyPreflight
}

/** Manual-password dialog variants (sub-line text is pinned by the task book). */
enum class ManualPasswordReason {
    NONE,
    /** Intent on, no ciphertext on this device. */
    INTENT_ON_NO_CIPHERTEXT,
    /** Intent off, ciphertext left on this device. */
    INTENT_OFF_HAS_CIPHERTEXT,
    /** Stored local password is stale (secret_rev_local ≠ secret_rev) and was rejected. */
    STALE_LOCAL_PASSWORD,
}

data class PasswordPlan(
    /** True only when auth is password/password_2fa + intent on + ciphertext present. */
    val canAutoUseStored: Boolean,
    /** Whether the connect dialog must ask for a password (session-only). */
    val needsManualInput: Boolean,
    val manualReason: ManualPasswordReason,
    /** Stored local password belongs to an older secret version than sync. */
    val localStale: Boolean,
    /** `password_2fa` still runs keyboard-interactive after the password step. */
    val needsKeyboardInteractive: Boolean,
)

/**
 * Auth preflight and password-availability rules (task book §认证全链).
 */
object AuthPreflight {

    fun evaluateKey(host: SshHostEntity, key: SshKeyEntity?): KeyPreflight {
        if (host.keyUuid.isNullOrBlank()) {
            return KeyPreflight.Blocked(KeyBlockReason.KEY_UUID_MISSING)
        }
        if (key == null) {
            return KeyPreflight.Blocked(KeyBlockReason.KEY_DELETED)
        }
        if (key.privateCiphertext == null) {
            return KeyPreflight.Blocked(KeyBlockReason.KEY_PUBLIC_ONLY)
        }
        return KeyPreflight.Ok(key, encrypted = key.privateEncrypted != 0)
    }

    /**
     * Password availability. The only automatic case is intent on + ciphertext
     * present; both mismatch states never auto-use and never write anything.
     */
    fun evaluatePassword(host: SshHostEntity): PasswordPlan {
        val method = SshAuthMethod.fromStorage(host.authMethod)
        val isPassword = method == SshAuthMethod.PASSWORD || method == SshAuthMethod.PASSWORD_2FA
        val needsKbd = method == SshAuthMethod.PASSWORD_2FA
        if (!isPassword) {
            return PasswordPlan(
                canAutoUseStored = false,
                needsManualInput = false,
                manualReason = ManualPasswordReason.NONE,
                localStale = false,
                needsKeyboardInteractive = false,
            )
        }
        val intent = host.passwordSaveIntent == 1
        val hasCipher = host.passwordCiphertext != null
        val stale = hasCipher && host.secretRevLocal != null &&
            host.secretRev != null && host.secretRevLocal != host.secretRev
        val auto = intent && hasCipher
        val reason = when {
            auto -> ManualPasswordReason.NONE
            intent && !hasCipher -> ManualPasswordReason.INTENT_ON_NO_CIPHERTEXT
            !intent && hasCipher -> ManualPasswordReason.INTENT_OFF_HAS_CIPHERTEXT
            else -> ManualPasswordReason.NONE
        }
        return PasswordPlan(
            canAutoUseStored = auto,
            needsManualInput = !auto,
            manualReason = reason,
            localStale = auto && stale,
            needsKeyboardInteractive = needsKbd,
        )
    }

    /**
     * After the server rejected the auto-used local password: if the local
     * secret is stale, the manual dialog explains it; success must not
     * overwrite the ciphertext/secret_rev (the user changes it in edit).
     */
    fun manualReasonAfterRejection(plan: PasswordPlan): ManualPasswordReason =
        if (plan.localStale) ManualPasswordReason.STALE_LOCAL_PASSWORD else ManualPasswordReason.NONE

    /** True when a successful manual auth must leave stored ciphertext/secret_rev alone. */
    fun manualInputMustNotPersist(plan: PasswordPlan): Boolean = true
}

/** In-memory-only manual password for the current session; cleared on auth success. */
class SessionPasswordMemory {
    private val passwords = HashMap<String, String>()

    fun set(value: String) {
        passwords[UNSCOPED] = value
    }

    fun set(scope: String, value: String) {
        passwords[scope] = value
    }

    fun peek(): String? = passwords[UNSCOPED]

    fun peek(scope: String): String? = passwords[scope]

    fun clear() {
        passwords.clear()
    }

    fun clear(scope: String) {
        passwords.remove(scope)
    }

    fun take(): String? = passwords.remove(UNSCOPED)

    fun take(scope: String): String? = passwords.remove(scope)

    private companion object {
        const val UNSCOPED = ""
    }
}

/** Local private-key passphrase cache tiers (task book §带口令私钥解锁). */
enum class PassphraseCacheTier {
    /** Use once; cleared as soon as it is read. */
    ONCE,

    /** Valid for 15 minutes from caching. */
    FIFTEEN_MINUTES,

    /** Kept until the app process is closed. */
    UNTIL_APP_CLOSE,
}

class PassphraseCache(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val fifteenMinutesMs: Long = 15 * 60_000L,
) {
    private data class Entry(
        val passphrase: String,
        val tier: PassphraseCacheTier,
        val storedAt: Long,
    )

    private val entries = LinkedHashMap<String, Entry>()

    @Synchronized
    fun put(keyUuid: String, passphrase: String, tier: PassphraseCacheTier) {
        entries[keyUuid] = Entry(passphrase, tier, clock())
    }

    @Synchronized
    fun get(keyUuid: String): String? {
        val now = clock()
        val entry = entries[keyUuid] ?: return null
        when (entry.tier) {
            PassphraseCacheTier.ONCE -> {
                entries.remove(keyUuid)
                return entry.passphrase
            }

            PassphraseCacheTier.FIFTEEN_MINUTES -> {
                if (now - entry.storedAt >= fifteenMinutesMs) {
                    entries.remove(keyUuid)
                    return null
                }
                return entry.passphrase
            }

            PassphraseCacheTier.UNTIL_APP_CLOSE -> return entry.passphrase
        }
    }

    @Synchronized
    fun remove(keyUuid: String) {
        entries.remove(keyUuid)
    }

    @Synchronized
    fun clearExpired() {
        val now = clock()
        val it = entries.entries.iterator()
        while (it.hasNext()) {
            val e = it.next().value
            if (e.tier == PassphraseCacheTier.FIFTEEN_MINUTES && now - e.storedAt >= fifteenMinutesMs) {
                it.remove()
            }
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size
}

/** One keyboard-interactive round as the server sent it. */
data class KbdPrompt(val text: String, val echo: Boolean)

data class KbdRound(
    val name: String,
    val instruction: String,
    val prompts: List<KbdPrompt>,
)

/** Result of asking the user one keyboard-interactive round. */
sealed interface KbdAnswer {
    data class Submitted(val answers: List<String>) : KbdAnswer
    /** Dismissed/cancelled: the auth is suspended, never retried with old answers. */
    data object Cancelled : KbdAnswer
}

/**
 * Stateful keyboard-interactive driver: every round's prompts are asked fresh
 * and answers are never replayed (a one-time code is consumed once). A cancel
 * leaves the auth suspended and does not count as an auth failure.
 */
class KeyboardInteractiveDriver(
    private val prompter: suspend (KbdRound) -> KbdAnswer,
) {
    val rounds = mutableListOf<KbdRound>()
    var cancelled = false
        private set

    suspend fun onRound(round: KbdRound): List<String>? {
        rounds += round
        return when (val answer = prompter(round)) {
            is KbdAnswer.Submitted -> {
                if (answer.answers.size != round.prompts.size) {
                    // Wrong arity: treat as cancelled rather than guessing.
                    cancelled = true
                    null
                } else {
                    answer.answers
                }
            }

            KbdAnswer.Cancelled -> {
                cancelled = true
                null
            }
        }
    }

    fun reset() {
        rounds.clear()
        cancelled = false
    }
}

/** Failure classification with separate copy (task book §失败文案按协议现实分开). */
sealed interface AuthFailure {
    /** Local decryption of an encrypted private key failed (wrong passphrase). */
    data object PrivateKeyPassphraseWrong : AuthFailure

    /** Server rejected the authentication. */
    data object ServerRejected : AuthFailure

    /** Server only accepts ssh-rsa (SHA-1); never downgraded. */
    data object RsaSha1Only : AuthFailure

    /** Host key did not pass verification. */
    data class HostKeyRejected(val mismatch: Boolean) : AuthFailure

    /** Keyboard-interactive was cancelled by the user (not a failure). */
    data object Cancelled : AuthFailure
}

/**
 * Consecutive auth failures stop automatic retries after three (fail2ban
 * protection). Cancelling or suspending does not count; only the explicit
 * "I am sure, retry manually" action resets the counter.
 */
class AuthAttemptTracker(val maxFailures: Int = 3) {
    var consecutiveFailures: Int = 0
        private set

    fun recordFailure() {
        consecutiveFailures += 1
    }

    fun recordSuccess() {
        consecutiveFailures = 0
    }

    fun isStopped(): Boolean = consecutiveFailures >= maxFailures

    /** "我确认无误，手动重试" */
    fun manualRetry() {
        consecutiveFailures = 0
    }
}

/** The four interaction classes that suspend an automatic reconnect. */
enum class InteractionNeed {
    MANUAL_PASSWORD,
    KEYBOARD_INTERACTIVE,
    PASSPHRASE_UNLOCK,
    PER_KEY_BIOMETRIC,
    HOST_KEY_FIRST_USE,
    HOST_KEY_SYNC_CONFIRM,
    HOST_KEY_MISMATCH,
    ROUTE_CHANGED,
    KS_CHANGED,
}

enum class SuspendReason(val storage: String) {
    AUTH("auth"),
    HOSTKEY("hostkey"),
    ROUTE("route"),
    KS("ks");

    companion object {
        fun fromStorage(raw: String?): SuspendReason? = when (raw) {
            "auth" -> AUTH
            "hostkey" -> HOSTKEY
            "route" -> ROUTE
            "ks" -> KS
            else -> null
        }
    }
}

/** The result of asking the reconnect loop whether it may dial right now. */
sealed interface ReconnectGate {
    /** Dial now (no interaction needed, or the user just confirmed in foreground). */
    data object Dial : ReconnectGate

    /**
     * Stop backoff and dialling; show banner + notification, no background
     * dialog. Tapping the banner shows the dialog once.
     */
    data class Suspend(val reason: SuspendReason) : ReconnectGate

    /** Permanent error: stop retrying, present separately from suspension. */
    data class StopPermanent(val failure: AuthFailure) : ReconnectGate
}

/**
 * Reconnect interaction suspension rules (task book §重连交互认证挂起律).
 */
object ReconnectInteractionPolicy {

    fun reasonFor(need: InteractionNeed): SuspendReason = when (need) {
        InteractionNeed.MANUAL_PASSWORD,
        InteractionNeed.KEYBOARD_INTERACTIVE,
        InteractionNeed.PASSPHRASE_UNLOCK,
        InteractionNeed.PER_KEY_BIOMETRIC,
        -> SuspendReason.AUTH

        InteractionNeed.HOST_KEY_FIRST_USE,
        InteractionNeed.HOST_KEY_SYNC_CONFIRM,
        InteractionNeed.HOST_KEY_MISMATCH,
        -> SuspendReason.HOSTKEY

        InteractionNeed.ROUTE_CHANGED -> SuspendReason.ROUTE
        InteractionNeed.KS_CHANGED -> SuspendReason.KS
    }

    /**
     * During an automatic reconnect, any interaction need suspends instead of
     * dialling or popping a dialog in the background.
     */
    fun gate(
        need: InteractionNeed?,
        permanentFailure: AuthFailure? = null,
    ): ReconnectGate {
        if (permanentFailure != null) return ReconnectGate.StopPermanent(permanentFailure)
        if (need != null) return ReconnectGate.Suspend(reasonFor(need))
        return ReconnectGate.Dial
    }

    /**
     * A user tap on the banner may show the prompt once; a cancelled prompt
     * keeps the session suspended and is not an auth failure.
     */
    fun afterPromptDismissed(reason: SuspendReason): ReconnectGate = ReconnectGate.Suspend(reason)
}
