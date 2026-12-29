package com.justnpcx.starveil.feature.ssh.pairing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.sync.SocketWebdavTransport
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavTestOutcome
import java.io.File
import java.net.InetAddress
import javax.net.ssl.SSLContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Live pairing integration tests against a real HTTPS WebDAV fixture and the
 * Fire TV running the debug `.spike` build. Skipped unless the
 * `STARVEIL_PAIRING_LIVE_*` environment variables are set (CI has no device).
 *
 * Two directions are covered:
 *  - `liveJoinerPairs`: Fire TV is the old device (host), this JVM is the new
 *    device (joiner) using the real [SocketWebdavTransport] with strict TLS.
 *  - `liveHostPairs`: this JVM is the old device (host), the Fire TV is the
 *    new device (joiner) entering the manual code in the UI. The test writes
 *    the QR payload / manual code and SAS to `STARVEIL_PAIRING_LIVE_OUT` and
 *    waits for the operator to create the approve/reject trigger file.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class PairingLiveIntegrationTest {

    private fun env(name: String): String? = System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }

    private fun appendLog(line: String) {
        val path = env("STARVEIL_PAIRING_LIVE_LOG") ?: return
        val file = File(path)
        file.parentFile?.mkdirs()
        file.appendText(line + "\n")
    }

    private fun writeOut(name: String, value: String) {
        val path = env("STARVEIL_PAIRING_LIVE_OUT") ?: return
        val file = File(path)
        file.parentFile?.mkdirs()
        file.appendText("$name=$value\n")
    }

    private fun liveDevice(context: Context, name: String): PairingTestDevice {
        val resolveIp = env("STARVEIL_PAIRING_LIVE_RESOLVE_IP")
        val transport = SocketWebdavTransport(
            sslSocketFactory = { SSLContext.getDefault().socketFactory },
            directDialer = DirectDialer(
                resolver = { host ->
                    if (resolveIp != null) {
                        listOf(InetAddress.getByName(resolveIp))
                    } else {
                        InetAddress.getAllByName(host).toList()
                    }
                },
            ),
        )
        return PairingTestDevice(context, name, transport).also { it.now = System.currentTimeMillis() }
    }

    private fun liveCredentials(): PairingCredentials = PairingCredentials(
        url = env("STARVEIL_PAIRING_LIVE_URL") ?: "",
        username = env("STARVEIL_PAIRING_LIVE_USER") ?: "",
        password = env("STARVEIL_PAIRING_LIVE_PASS") ?: "",
    )

    @Test
    fun liveJoinerPairs() = runBlocking {
        val mode = env("STARVEIL_PAIRING_LIVE_MODE")
        val qr = env("STARVEIL_PAIRING_LIVE_QR")
        val code = env("STARVEIL_PAIRING_LIVE_CODE")
        val creds = liveCredentials()
        assumeTrue(
            "live pairing env not set",
            (mode == "qr" && qr != null) || (mode == "manual" && code != null),
        )
        assumeTrue("live URL/user/pass missing", creds.url.isNotEmpty() && creds.username.isNotEmpty())
        val context = ApplicationProvider.getApplicationContext<Context>()
        val timeoutMs = env("STARVEIL_PAIRING_LIVE_TIMEOUT_MS")?.toLongOrNull() ?: 180_000L
        val device = liveDevice(context, env("STARVEIL_PAIRING_LIVE_DEVICE_NAME") ?: "JvmPhone")
        try {
            val tested = device.pairing.testCredentials(creds.url, creds.username, creds.password)
            appendLog("joiner.test_connection=${if (tested is WebdavTestOutcome.Success) "success" else "failure:$tested"}")
            assertTrue("test connection failed: $tested", tested is WebdavTestOutcome.Success)
            device.now = System.currentTimeMillis()
            val expectError = env("STARVEIL_PAIRING_LIVE_EXPECT_ERROR")
            if (expectError != null) {
                val expected = PairingError.entries.firstOrNull { it.wire == expectError }
                    ?: error("unknown expected error: $expectError")
                try {
                    if (mode == "qr") {
                        device.pairing.startQrJoin(qr!!, creds, device.now)
                    } else {
                        device.pairing.startManualJoin(code!!, creds, device.now)
                    }
                    fail("expected PairingException($expected) but start succeeded")
                } catch (e: PairingException) {
                    appendLog("joiner.expected_error=${e.error.wire} detail=${e.detail}")
                    assertEquals(expected, e.error)
                    writeOut("ERROR", e.error.wire)
                    appendLog("joiner.done=negative_ok")
                }
                return@runBlocking
            }
            val session = if (mode == "qr") {
                device.pairing.startQrJoin(qr!!, creds, device.now)
            } else {
                device.pairing.startManualJoin(code!!, creds, device.now)
            }
            appendLog("joiner.mode=$mode")
            appendLog("joiner.host_name=${session.hostDeviceName}")
            appendLog("joiner.sas=${session.sas}")
            writeOut("SAS", session.sas)
            writeOut("HOST_NAME", session.hostDeviceName)
            val deadline = System.currentTimeMillis() + timeoutMs
            var result: JoinPollResult = JoinPollResult.Waiting
            while (System.currentTimeMillis() < deadline) {
                device.now = System.currentTimeMillis()
                result = device.pairing.pollJoin(session, device.now)
                when (result) {
                    is JoinPollResult.Waiting -> delay(PairingLimits.JOIN_POLL_MS)
                    else -> break
                }
            }
            appendLog("joiner.result=$result")
            assertTrue("join did not complete: $result", result is JoinPollResult.Completed)
            result as JoinPollResult.Completed
            appendLog("joiner.sync=${result.syncOutcome}")
            assertTrue("sync not synced: ${result.syncOutcome}", result.syncOutcome is WebdavSyncOutcome.Synced)
            val expectHost = env("STARVEIL_PAIRING_LIVE_EXPECT_HOST")
            val hosts = device.db.hostDao().getAll().map { it.name }
            appendLog("joiner.hosts=$hosts")
            if (expectHost != null) {
                assertTrue("expected host $expectHost in $hosts", hosts.contains(expectHost))
            }
            val expectOldDevice = env("STARVEIL_PAIRING_LIVE_EXPECT_DEVICE")
            val devices = device.db.deviceDao().getAll().map { "${it.name}:${it.isSelf}" }
            appendLog("joiner.devices=$devices")
            if (expectOldDevice != null) {
                assertTrue("expected old device $expectOldDevice in $devices", devices.any { it.startsWith("$expectOldDevice:") })
            }
            assertTrue("key not unlocked", device.keyManager.isUnlocked())
            assertTrue("head not pulled", device.db.syncStateDao().get()!!.webdavHeadRev > 0)
            appendLog("joiner.done=ok")
        } finally {
            device.close()
        }
    }

    @Test
    fun liveHostPairs() = runBlocking {
        val mode = env("STARVEIL_PAIRING_LIVE_MODE")
        val creds = liveCredentials()
        assumeTrue("live host env not set", mode == "qr" || mode == "manual")
        assumeTrue("live URL/user/pass missing", creds.url.isNotEmpty() && creds.username.isNotEmpty())
        val context = ApplicationProvider.getApplicationContext<Context>()
        val timeoutMs = env("STARVEIL_PAIRING_LIVE_TIMEOUT_MS")?.toLongOrNull() ?: 180_000L
        val device = liveDevice(context, env("STARVEIL_PAIRING_LIVE_HOST_NAME") ?: "JvmHost")
        val clockOffset = env("STARVEIL_PAIRING_LIVE_HOST_CLOCK_OFFSET_MS")?.toLongOrNull() ?: 0L
        try {
            device.now = System.currentTimeMillis() + clockOffset
            device.setupSync()
            device.saveSampleHost(env("STARVEIL_PAIRING_LIVE_EXPECT_HOST") ?: "pairhost")
            assertTrue(device.webdav.saveConfig(creds.url, creds.username, creds.password).isSuccess)
            val first = device.sync()
            appendLog("host.initial_sync=$first")
            assertTrue("host initial sync failed: $first", first is WebdavSyncOutcome.Synced)
            val session = if (mode == "qr") {
                device.pairing.startQrSession(device.now)
            } else {
                device.pairing.startManualSession(device.now)
            }
            if (mode == "qr") {
                writeOut("QR", session.qrPayload!!)
                appendLog("host.mode=qr")
            } else {
                writeOut("CODE", session.manualCode!!)
                appendLog("host.mode=manual")
            }
            writeOut("EXPIRES_AT", session.expiresAt.toString())
            appendLog("host.expires_at=${session.expiresAt}")
            if (env("STARVEIL_PAIRING_LIVE_HOST_START_ONLY") == "1") {
                val stopFile = env("STARVEIL_PAIRING_LIVE_HOST_STOP_FILE")
                val stopDeadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < stopDeadline &&
                    (stopFile == null || !File(stopFile).exists())
                ) {
                    delay(1_000)
                }
                appendLog("host.start_only_done")
                return@runBlocking
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            var approved = false
            var sasWritten = false
            val approveFile = env("STARVEIL_PAIRING_LIVE_APPROVE_FILE")
            val rejectFile = env("STARVEIL_PAIRING_LIVE_REJECT_FILE")
            while (System.currentTimeMillis() < deadline) {
                device.now = System.currentTimeMillis() + clockOffset
                val poll = device.pairing.pollHostSession(session, device.now)
                appendLog("host.poll=$poll")
                when (poll) {
                    is HostPollResult.AwaitingApproval -> {
                        if (!sasWritten) {
                            writeOut("DEVICE", poll.deviceName)
                            writeOut("SAS", poll.sas)
                            appendLog("host.awaiting_approval device=${poll.deviceName} sas=${poll.sas}")
                            sasWritten = true
                        }
                        if (rejectFile != null && File(rejectFile).exists()) {
                            device.pairing.rejectHostSession(session)
                            appendLog("host.rejected_by_operator")
                            writeOut("HOST_RESULT", "rejected")
                            appendLog("host.done=rejected")
                            return@runBlocking
                        }
                        if (approveFile != null && File(approveFile).exists()) {
                            val approval = device.pairing.approveHostSession(session, device.now)
                            appendLog("host.approved device=${approval.deviceName} sas=${approval.sas}")
                            approved = true
                            break
                        }
                        delay(PairingLimits.HOST_POLL_MS)
                    }
                    HostPollResult.Waiting -> delay(PairingLimits.HOST_POLL_MS)
                    HostPollResult.Expired -> {
                        appendLog("host.poll_expired")
                        writeOut("HOST_RESULT", "expired")
                        assertTrue("host session should be closed on expiry", session.isClosed())
                        appendLog("host.done=expired")
                        return@runBlocking
                    }
                    else -> {
                        appendLog("host.poll_stop=$poll")
                        break
                    }
                }
            }
            assertTrue("host was not approved before timeout", approved)
            assertTrue("host session not closed", session.isClosed())
            val devices = device.db.deviceDao().getAll().map { "${it.name}:${it.isSelf}" }
            appendLog("host.devices=$devices")
            val expectDevice = env("STARVEIL_PAIRING_LIVE_EXPECT_DEVICE")
            if (expectDevice != null) {
                assertTrue(
                    "expected paired device $expectDevice in $devices",
                    devices.any { it.startsWith("$expectDevice:") },
                )
            }
            assertFalse(device.keyManager.currentVmk() == null)
            appendLog("host.done=ok")
        } finally {
            device.close()
        }
    }
}
