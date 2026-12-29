package com.justnpcx.starveil.feature.ssh.pairing

import android.content.Context
import androidx.room.Room
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.sync.FakeWebdavDial
import com.justnpcx.starveil.feature.ssh.sync.FakeWebdavProxy
import com.justnpcx.starveil.feature.ssh.sync.SshEnvelope
import com.justnpcx.starveil.feature.ssh.sync.SshSyncKeyManager
import com.justnpcx.starveil.feature.ssh.sync.SshSyncService
import com.justnpcx.starveil.feature.ssh.sync.WebdavConnectionConfig
import com.justnpcx.starveil.feature.ssh.sync.WebdavRequest
import com.justnpcx.starveil.feature.ssh.sync.WebdavResponse
import com.justnpcx.starveil.feature.ssh.sync.WebdavRoute
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncService
import com.justnpcx.starveil.feature.ssh.sync.WebdavTestOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavTransport
import com.justnpcx.starveil.feature.ssh.sync.WebdavSecretCipher
import com.justnpcx.starveil.feature.ssh.sync.WebdavSubscriptionContract
import com.justnpcx.starveil.feature.ssh.sync.WebdavNotifier
import com.justnpcx.starveil.feature.ssh.sync.webdavHostReq
import com.justnpcx.starveil.feature.ssh.sync.webdavSha256Hex
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** In-memory WebDAV endpoint for pairing tests; supports conditional PUT and object replacement. */
internal class PairingTestServer : WebdavTransport {
    val objects = LinkedHashMap<String, ByteArray>()
    val requests = mutableListOf<WebdavRequest>()
    var optionsStatus = 200

    override suspend fun execute(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        request: WebdavRequest,
    ): WebdavResponse {
        requests += request
        val path = request.relativePath
        return when (request.method) {
            "OPTIONS" -> WebdavResponse(optionsStatus, emptyMap(), ByteArray(0))
            "GET" -> {
                val bytes = objects[path]
                if (bytes == null) {
                    WebdavResponse(404, emptyMap(), ByteArray(0))
                } else {
                    WebdavResponse(200, mapOf("ETag" to etag(bytes)), bytes.copyOf())
                }
            }
            "HEAD" -> {
                val bytes = objects[path]
                if (bytes == null) {
                    WebdavResponse(404, emptyMap(), ByteArray(0))
                } else {
                    WebdavResponse(200, mapOf("Content-Length" to bytes.size.toString()), ByteArray(0))
                }
            }
            "PUT" -> {
                val ifNone = request.headers.entries
                    .firstOrNull { it.key.equals("If-None-Match", true) }?.value
                if (ifNone == "*" && objects.containsKey(path)) {
                    return WebdavResponse(412, emptyMap(), ByteArray(0))
                }
                val body = request.body?.copyOf() ?: ByteArray(0)
                objects[path] = body
                WebdavResponse(201, mapOf("ETag" to etag(body)), ByteArray(0))
            }
            "DELETE" -> {
                val existed = objects.remove(path) != null
                WebdavResponse(if (existed) 204 else 404, emptyMap(), ByteArray(0))
            }
            else -> WebdavResponse(405, emptyMap(), ByteArray(0))
        }
    }

    fun etag(bytes: ByteArray): String = "\"${webdavSha256Hex(bytes).take(12)}\""

    fun pairingPaths(): List<String> = objects.keys.filter { it.startsWith(PairingPaths.ROOT) }
}

internal class PairingTestDevice(
    val context: Context,
    val name: String,
    val transport: WebdavTransport,
    private val fast: SshEnvelope.KdfParams = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1),
) {
    val db: SshDatabase = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
        .addCallback(SshDatabase.seedCallback(name, { 1_000L }))
        .allowMainThreadQueries()
        .build()
    val cipher = WebdavSecretCipher()
    val keystore = InMemoryKeystoreAesGcm()
    val keyCipher: KeyMaterialCipher = EnvelopeKeyMaterialCipher(keystore)
    val prefs = TerminalPrefsStore(
        File(context.cacheDir, "pairing-prefs-${UUID.randomUUID()}.preferences_pb"),
    )
    val sub = WebdavSubscriptionContract()
    val notifier = WebdavNotifier()
    var now = 1_000_000L
    val store = SshStore(db, cipher, clock = { now }, keyCipher = keyCipher)
    val keyManager = SshSyncKeyManager(db = db, keystore = keystore, clock = { now })
    val proxy = FakeWebdavProxy()
    val dial = FakeWebdavDial()
    val syncService = SshSyncService(
        db = db,
        store = store,
        prefsStore = prefs,
        subscriptionContract = sub,
        keyManager = keyManager,
        cipher = cipher,
        keyCipher = keyCipher,
        notifier = notifier,
        clock = { now },
        aead = SshEnvelope.BcChaCha20Poly1305,
    )
    val webdav = WebdavSyncService(
        db = db,
        store = store,
        syncService = syncService,
        keyManager = keyManager,
        cipher = cipher,
        proxy = proxy,
        dial = dial,
        transport = transport,
        clock = { now },
    )
    val pairing = SshPairingService(
        db = db,
        webdav = webdav,
        keyManager = keyManager,
        transport = transport,
        clock = { now },
    )

    suspend fun setupSync(passphrase: String = "passphrase123") {
        keyManager.setupSync(passphrase, fast, now)
    }

    suspend fun configureWebdav(
        url: String = TEST_URL,
        username: String = TEST_USER,
        password: String = TEST_PASS,
    ) {
        webdav.saveConfig(url, username, password)
    }

    suspend fun sync(): com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome =
        webdav.syncNow(now)

    fun close() {
        runCatching { db.close() }
    }

    companion object {
        const val TEST_URL = "https://dav.example.com/dav"
        const val TEST_USER = "user"
        const val TEST_PASS = "pass"
        val credentials = PairingCredentials(TEST_URL, TEST_USER, TEST_PASS)
    }
}

internal fun pairingDevice(
    context: Context,
    name: String,
    server: PairingTestServer,
): PairingTestDevice = PairingTestDevice(context, name, server)

internal suspend fun PairingTestDevice.assertConnectionOk() {
    val outcome = pairing.testCredentials(
        PairingTestDevice.TEST_URL,
        PairingTestDevice.TEST_USER,
        PairingTestDevice.TEST_PASS,
    )
    check(outcome is WebdavTestOutcome.Success) { "test connection failed: $outcome" }
}

internal suspend fun PairingTestDevice.saveSampleHost(hostName: String = "boxA") {
    store.saveHost(webdavHostReq(hostName, address = "10.1.2.${hostAddr.incrementAndGet()}"))
}

private val hostAddr = AtomicInteger(3)
