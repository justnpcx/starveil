package com.justnpcx.starveil.feature.ssh.session

import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.BlockAction
import com.justnpcx.starveil.feature.ssh.connect.HostKeyPin
import com.justnpcx.starveil.feature.ssh.connect.JumpReason
import com.justnpcx.starveil.feature.ssh.connect.KbdAnswer
import com.justnpcx.starveil.feature.ssh.connect.KbdRound
import com.justnpcx.starveil.feature.ssh.connect.KeyBlockReason
import com.justnpcx.starveil.feature.ssh.connect.ManualPasswordReason
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.PassphraseCacheTier
import com.justnpcx.starveil.feature.ssh.connect.ReconnectChangeReason
import com.justnpcx.starveil.feature.ssh.connect.RouteDecision
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.connect.SuspendReason
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostHistoryEntity

/** The five connection steps shown while connecting (task book §连接状态机全态). */
enum class ConnectStep {
    PREFLIGHT,
    DIAL,
    HOST_KEY,
    AUTH,
    SESSION_RESTORE,
}

/** Runtime phase of a session row (mapped from the four DB states plus UI detail). */
enum class SessionPhase {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    SUSPENDED,
    RETAINED,
    FAILED,
    RESTORED,
}

/** Five-class error frames (task book §连接状态机全态). */
sealed interface SessionError {
    data object Dns : SessionError
    data object TimeoutOrPort : SessionError
    data class Auth(val failure: AuthFailure) : SessionError
    data class Fingerprint(
        val oldPin: HostKeyPin,
        val presentedFingerprint: String,
    ) : SessionError

    data class KeyBlocked(val reason: KeyBlockReason) : SessionError
    data object ProtectFailed : SessionError
    data class RouteBlocked(val decision: RouteDecision.Blocked) : SessionError
    data class SessionLimit(val perHost: Boolean) : SessionError
    data class AddressInvalid(val reason: String) : SessionError
    data class Protocol(val message: String) : SessionError
    data object HostMissing : SessionError

    /** Jump chain blocked before dial (missing/cycle/too long/etc). */
    data class JumpBlocked(
        val reason: JumpReason,
        val hopIndex: Int? = null,
        val hopName: String? = null,
        val missingUuid: String? = null,
    ) : SessionError

    /** Failure localized to one hop and one connection step. */
    data class HopFailure(
        val hopIndex: Int,
        val hopName: String,
        val step: ConnectStep,
        val cause: SessionError,
    ) : SessionError
}

enum class RetainReason {
    KS_ALWAYS_BLOCK,
    PROXY_STOPPED,
    USER_DISCONNECT,
    HOST_DELETED_BY_SYNC,
}

sealed interface SessionBanner {
    /** No tmux and no screen: degraded to a plain shell. */
    data object NoMultiplexer : SessionBanner
    data class Retained(val reason: RetainReason) : SessionBanner
    /** Host tmux session name changed by sync; applies on the next attach. */
    data class TmuxNameChanged(val newName: String) : SessionBanner
}

/** Everything the connection UI renders for one session. */
data class SessionUi(
    val uuid: String,
    val hostUuid: String,
    val hostName: String,
    val hostAddress: String,
    val username: String,
    val authMethod: String,
    val tmuxName: String,
    val ordinal: Int,
    val route: SshRoute,
    val routeSnapshot: RouteSnapshot,
    val jumpHostNames: List<String> = emptyList(),
    val hopRoute: RouteSnapshot? = null,
    val phase: SessionPhase,
    val step: ConnectStep? = null,
    val suspendReason: SuspendReason? = null,
    val reconnectAttempt: Int = 0,
    val nextRetryAt: Long? = null,
    val isCurrent: Boolean = false,
    val error: SessionError? = null,
    val banner: SessionBanner? = null,
    val multiplexer: Multiplexer? = null,
    val attachCommand: String? = null,
    val output: String = "",
    val outputVersion: Long = 0L,
    val pendingInteractionId: String? = null,
    val interactionVisible: Boolean = false,
    val restored: Boolean = false,
    val permanent: Boolean = false,
    val createdAt: Long = 0L,
    val lastActiveAt: Long = 0L,
)

/** Requests that may need the user while dialling or reconnecting. */
sealed interface InteractionRequest {
    val id: String
    val sessionUuid: String

    data class RouteBlocked(
        override val id: String,
        override val sessionUuid: String,
        val hostUuid: String = "",
        val hostName: String,
        val hostAddress: String,
        val username: String,
        val decision: RouteDecision.Blocked,
        val route: SshRoute,
        val loginKind: String,
        val nodeName: String? = null,
        val nodeServer: String? = null,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    data class RouteOrKsChanged(
        override val id: String,
        override val sessionUuid: String,
        val hostName: String,
        val reasons: Set<ReconnectChangeReason>,
        val oldRoute: RouteSnapshot,
        val newRoute: RouteSnapshot,
        val oldKs: SshKsMode?,
        val newKs: SshKsMode,
    ) : InteractionRequest

    data class ManualPassword(
        override val id: String,
        override val sessionUuid: String,
        val hostName: String,
        val username: String,
        val reason: ManualPasswordReason,
        val wrongPassword: Boolean = false,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    data class PassphraseUnlock(
        override val id: String,
        override val sessionUuid: String,
        val keyName: String,
        val algorithm: String,
        val wrongPassphrase: Boolean = false,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    /**
     * Per-connection biometric/device-credential gate for a key whose data
     * key is bound to an auth-required Keystore key. [cipher] must be passed
     * through BiometricPrompt.CryptoObject; on success the same Cipher
     * instance is unlocked in place for the manager to decrypt the DEK.
     */
    data class KeyBiometric(
        override val id: String,
        override val sessionUuid: String,
        val keyName: String,
        val algorithm: String,
        val cipher: javax.crypto.Cipher,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    data class KeyboardInteractive(
        override val id: String,
        override val sessionUuid: String,
        val hostName: String,
        val round: KbdRound,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    data class HostKeyFirstUse(
        override val id: String,
        override val sessionUuid: String,
        val hostName: String,
        val address: String,
        val port: Int,
        val algorithm: String,
        val fingerprint: String,
        val weakAlgorithm: Boolean,
        val algorithmChanged: Boolean,
        val previousAlgorithms: List<String>,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    data class HostKeySyncConfirm(
        override val id: String,
        override val sessionUuid: String,
        val hostName: String,
        val address: String,
        val port: Int,
        val algorithm: String,
        val fingerprint: String,
        val sourceDeviceName: String?,
        val trustedAt: Long,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest

    data class HostKeyMismatch(
        override val id: String,
        override val sessionUuid: String,
        val hostName: String,
        val address: String,
        val port: Int,
        val algorithm: String,
        val oldPin: HostKeyPin,
        val presentedFingerprint: String,
        val history: List<SshKnownHostHistoryEntity>,
        val hopIndex: Int? = null,
        val hopName: String? = null,
    ) : InteractionRequest
}

/** Typed responses sent back by the UI. */
sealed interface InteractionResponse {
    data class Confirm(val value: Boolean) : InteractionResponse
    data class Block(val action: BlockAction) : InteractionResponse
    data class Password(val value: String) : InteractionResponse
    data class Passphrase(val value: String, val tier: PassphraseCacheTier) : InteractionResponse
    data object BiometricUnlocked : InteractionResponse
    data class Kbd(val answer: KbdAnswer) : InteractionResponse
    data class HostKeyUpdate(
        val externalVerified: Boolean,
        val lastFour: String,
        val credentialVerified: Boolean,
    ) : InteractionResponse

    data class HostKeyRollback(
        val targetFingerprint: String,
        val externalVerified: Boolean,
        val lastFour: String,
        val credentialVerified: Boolean,
    ) : InteractionResponse

    data object Cancelled : InteractionResponse
}

/** A pending interaction plus whether its dialog is currently shown. */
data class PendingInteraction(
    val request: InteractionRequest,
    val visible: Boolean,
)

/** Raw bytes read from a session's stdout/stderr, for the terminal emulator. */
class RawOutput(
    val sessionUuid: String,
    val bytes: ByteArray,
)

/** OSC 52 clipboard write requested by the remote, with its source session. */
class Osc52Copy(
    val sessionUuid: String,
    val text: String,
)
