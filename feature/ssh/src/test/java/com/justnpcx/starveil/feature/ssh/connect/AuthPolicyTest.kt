package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-5] auth preflight, password intent states, passphrase cache, keyboard-interactive, failure limits. */
class AuthPolicyTest {

    private fun host(
        authMethod: String = "password",
        keyUuid: String? = null,
        intent: Int = 0,
        cipher: ByteArray? = null,
        secretRev: String? = null,
        secretRevLocal: String? = null,
    ) = SshHostEntity(
        uuid = "h1",
        name = "Box",
        address = "example.com",
        username = "u",
        authMethod = authMethod,
        keyUuid = keyUuid,
        passwordSaveIntent = intent,
        passwordCiphertext = cipher,
        secretRev = secretRev,
        secretRevLocal = secretRevLocal,
    )

    private fun key(
        uuid: String = "k1",
        cipher: ByteArray? = byteArrayOf(1),
        encrypted: Int = 0,
    ) = SshKeyEntity(
        uuid = uuid,
        name = "key",
        algorithm = "ed25519",
        publicKey = "ssh-ed25519 AAAA",
        fingerprint = "SHA256:x",
        privateCiphertext = cipher,
        privateEncrypted = encrypted,
        createdAt = 1L,
    )

    @Test
    fun `key preflight blocks missing uuid deleted key and public-only key`() {
        assertEquals(KeyBlockReason.KEY_UUID_MISSING, (AuthPreflight.evaluateKey(host(authMethod = "key"), key()) as KeyPreflight.Blocked).reason)
        assertEquals(KeyBlockReason.KEY_DELETED, (AuthPreflight.evaluateKey(host(authMethod = "key", keyUuid = "k1"), null) as KeyPreflight.Blocked).reason)
        assertEquals(KeyBlockReason.KEY_PUBLIC_ONLY, (AuthPreflight.evaluateKey(host(authMethod = "key", keyUuid = "k1"), key(cipher = null)) as KeyPreflight.Blocked).reason)
        val ok = AuthPreflight.evaluateKey(host(authMethod = "key", keyUuid = "k1"), key(encrypted = 1)) as KeyPreflight.Ok
        assertTrue(ok.encrypted)
    }

    @Test
    fun `password auto use only with intent on and ciphertext present`() {
        val auto = AuthPreflight.evaluatePassword(host(intent = 1, cipher = byteArrayOf(1)))
        assertTrue(auto.canAutoUseStored)
        assertFalse(auto.needsManualInput)
        assertEquals(ManualPasswordReason.NONE, auto.manualReason)
        assertFalse(auto.needsKeyboardInteractive)

        val intentOnNoCipher = AuthPreflight.evaluatePassword(host(intent = 1, cipher = null))
        assertFalse(intentOnNoCipher.canAutoUseStored)
        assertTrue(intentOnNoCipher.needsManualInput)
        assertEquals(ManualPasswordReason.INTENT_ON_NO_CIPHERTEXT, intentOnNoCipher.manualReason)

        val intentOffHasCipher = AuthPreflight.evaluatePassword(host(intent = 0, cipher = byteArrayOf(1)))
        assertFalse(intentOffHasCipher.canAutoUseStored)
        assertTrue(intentOffHasCipher.needsManualInput)
        assertEquals(ManualPasswordReason.INTENT_OFF_HAS_CIPHERTEXT, intentOffHasCipher.manualReason)

        val bothMissing = AuthPreflight.evaluatePassword(host(intent = 0, cipher = null))
        assertTrue(bothMissing.needsManualInput)
        assertEquals(ManualPasswordReason.NONE, bothMissing.manualReason)
    }

    @Test
    fun `password 2fa still needs keyboard interactive and key hosts skip password plan`() {
        val twoFa = AuthPreflight.evaluatePassword(host(authMethod = "password_2fa", intent = 1, cipher = byteArrayOf(1)))
        assertTrue(twoFa.needsKeyboardInteractive)
        assertTrue(twoFa.canAutoUseStored)

        val keyHost = AuthPreflight.evaluatePassword(host(authMethod = "key"))
        assertFalse(keyHost.canAutoUseStored)
        assertFalse(keyHost.needsManualInput)
        assertFalse(keyHost.needsKeyboardInteractive)
    }

    @Test
    fun `stale local password is flagged and rejection maps to stale manual reason`() {
        val stale = AuthPreflight.evaluatePassword(
            host(intent = 1, cipher = byteArrayOf(1), secretRev = "r2", secretRevLocal = "r1"),
        )
        assertTrue(stale.canAutoUseStored)
        assertTrue(stale.localStale)
        assertEquals(ManualPasswordReason.STALE_LOCAL_PASSWORD, AuthPreflight.manualReasonAfterRejection(stale))
        assertTrue(AuthPreflight.manualInputMustNotPersist(stale))

        val fresh = AuthPreflight.evaluatePassword(
            host(intent = 1, cipher = byteArrayOf(1), secretRev = "r2", secretRevLocal = "r2"),
        )
        assertFalse(fresh.localStale)
    }

    @Test
    fun `session password memory holds one value and clears`() {
        val mem = SessionPasswordMemory()
        assertNull(mem.peek())
        mem.set("pw")
        assertEquals("pw", mem.peek())
        assertEquals("pw", mem.take())
        assertNull(mem.peek())
        mem.set("pw2")
        mem.clear()
        assertNull(mem.peek())
    }

    @Test
    fun `session password memory isolates scopes per hop`() {
        val mem = SessionPasswordMemory()
        mem.set("hop-a", "pa")
        mem.set("hop-b", "pb")
        assertEquals("pa", mem.peek("hop-a"))
        assertEquals("pb", mem.peek("hop-b"))
        assertNull(mem.peek("target"))
        mem.clear("hop-b")
        assertNull(mem.peek("hop-b"))
        assertEquals("pa", mem.peek("hop-a"))
        mem.clear()
        assertNull(mem.peek("hop-a"))
    }

    @Test
    fun `passphrase cache honours once fifteen minute and until-close tiers`() {
        var now = 1_000L
        val cache = PassphraseCache(clock = { now })
        cache.put("once", "p1", PassphraseCacheTier.ONCE)
        assertEquals("p1", cache.get("once"))
        assertNull(cache.get("once"))

        cache.put("15m", "p2", PassphraseCacheTier.FIFTEEN_MINUTES)
        now += 14 * 60_000L
        assertEquals("p2", cache.get("15m"))
        now += 60_000L // exactly 15 minutes -> expired
        assertNull(cache.get("15m"))
        assertEquals(0, cache.size())

        cache.put("app", "p3", PassphraseCacheTier.UNTIL_APP_CLOSE)
        now += 365L * 24 * 3600 * 1000
        assertEquals("p3", cache.get("app"))
        cache.remove("app")
        assertNull(cache.get("app"))
    }

    @Test
    fun `passphrase cache clearExpired drops only expired fifteen minute entries`() {
        var now = 0L
        val cache = PassphraseCache(clock = { now })
        cache.put("a", "pa", PassphraseCacheTier.FIFTEEN_MINUTES)
        cache.put("b", "pb", PassphraseCacheTier.UNTIL_APP_CLOSE)
        cache.put("c", "pc", PassphraseCacheTier.ONCE)
        now = 15 * 60_000L
        cache.clearExpired()
        assertNull(cache.get("a"))
        assertEquals("pb", cache.get("b"))
        assertEquals("pc", cache.get("c"))
    }

    @Test
    fun `keyboard interactive driver passes multi-round multi-prompt answers fresh`() = runBlocking {
        val driver = KeyboardInteractiveDriver { round ->
            when (round.name) {
                "round-1" -> KbdAnswer.Submitted(round.prompts.map { "a-${it.text}" })
                else -> KbdAnswer.Submitted(round.prompts.map { "b-${it.text}" })
            }
        }
        val r1 = KbdRound("round-1", "info", listOf(KbdPrompt("User code: ", true), KbdPrompt("PIN: ", false)))
        val r2 = KbdRound("round-2", "", listOf(KbdPrompt("OTP: ", false)))
        assertEquals(listOf("a-User code: ", "a-PIN: "), driver.onRound(r1))
        assertEquals(listOf("b-OTP: "), driver.onRound(r2))
        assertEquals(2, driver.rounds.size)
        assertFalse(driver.cancelled)
    }

    @Test
    fun `keyboard interactive driver treats cancel and wrong arity as cancelled`() = runBlocking {
        val cancelling = KeyboardInteractiveDriver { KbdAnswer.Cancelled }
        assertNull(cancelling.onRound(KbdRound("r", "", listOf(KbdPrompt("OTP: ", false)))))
        assertTrue(cancelling.cancelled)

        val wrongArity = KeyboardInteractiveDriver { KbdAnswer.Submitted(listOf("only-one")) }
        assertNull(wrongArity.onRound(KbdRound("r", "", listOf(KbdPrompt("a", true), KbdPrompt("b", true)))))
        assertTrue(wrongArity.cancelled)
        wrongArity.reset()
        assertFalse(wrongArity.cancelled)
        assertTrue(wrongArity.rounds.isEmpty())
    }

    @Test
    fun `auth attempts stop after three consecutive failures and manual retry resets`() {
        val tracker = AuthAttemptTracker(maxFailures = 3)
        tracker.recordFailure(); tracker.recordFailure()
        assertFalse(tracker.isStopped())
        tracker.recordFailure()
        assertTrue(tracker.isStopped())
        tracker.manualRetry()
        assertFalse(tracker.isStopped())
        assertEquals(0, tracker.consecutiveFailures)
        tracker.recordFailure(); tracker.recordSuccess()
        assertEquals(0, tracker.consecutiveFailures)
    }

    @Test
    fun `reconnect interaction policy maps needs to suspend reasons and permanent failures`() {
        assertEquals(SuspendReason.AUTH, ReconnectInteractionPolicy.reasonFor(InteractionNeed.MANUAL_PASSWORD))
        assertEquals(SuspendReason.AUTH, ReconnectInteractionPolicy.reasonFor(InteractionNeed.KEYBOARD_INTERACTIVE))
        assertEquals(SuspendReason.AUTH, ReconnectInteractionPolicy.reasonFor(InteractionNeed.PASSPHRASE_UNLOCK))
        assertEquals(SuspendReason.AUTH, ReconnectInteractionPolicy.reasonFor(InteractionNeed.PER_KEY_BIOMETRIC))
        assertEquals(SuspendReason.HOSTKEY, ReconnectInteractionPolicy.reasonFor(InteractionNeed.HOST_KEY_FIRST_USE))
        assertEquals(SuspendReason.HOSTKEY, ReconnectInteractionPolicy.reasonFor(InteractionNeed.HOST_KEY_SYNC_CONFIRM))
        assertEquals(SuspendReason.HOSTKEY, ReconnectInteractionPolicy.reasonFor(InteractionNeed.HOST_KEY_MISMATCH))
        assertEquals(SuspendReason.ROUTE, ReconnectInteractionPolicy.reasonFor(InteractionNeed.ROUTE_CHANGED))
        assertEquals(SuspendReason.KS, ReconnectInteractionPolicy.reasonFor(InteractionNeed.KS_CHANGED))

        assertEquals(ReconnectGate.Dial, ReconnectInteractionPolicy.gate(null))
        assertEquals(ReconnectGate.Suspend(SuspendReason.AUTH), ReconnectInteractionPolicy.gate(InteractionNeed.MANUAL_PASSWORD))
        assertEquals(
            ReconnectGate.StopPermanent(AuthFailure.RsaSha1Only),
            ReconnectInteractionPolicy.gate(InteractionNeed.MANUAL_PASSWORD, AuthFailure.RsaSha1Only),
        )
        assertEquals(
            ReconnectGate.Suspend(SuspendReason.AUTH),
            ReconnectInteractionPolicy.afterPromptDismissed(SuspendReason.AUTH),
        )
        assertNotNull(SuspendReason.fromStorage("auth"))
        assertNull(SuspendReason.fromStorage("bogus"))
        assertEquals("hostkey", SuspendReason.HOSTKEY.storage)
    }
}
