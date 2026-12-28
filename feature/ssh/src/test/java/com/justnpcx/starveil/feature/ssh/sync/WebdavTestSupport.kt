package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.room.Room
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import java.io.File
import java.net.Socket
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow

internal class WebdavSecretCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

internal class WebdavSubscriptionContract : SubscriptionCredentialContract {
    var blob: ByteArray? = null
    var writes = 0
    override fun read(): ByteArray? = blob?.copyOf()
    override fun write(blob: ByteArray?): Result<Unit> = runCatching {
        writes++
        this.blob = blob?.copyOf()
    }
}

internal class WebdavNotifier : SshSyncSessionNotifier {
    val deletedHosts = mutableListOf<Set<String>>()
    val changedHosts = mutableListOf<Pair<Set<String>, Set<String>>>()
    val deletedKeys = mutableListOf<Set<String>>()
    val clearedSecrets = mutableListOf<Set<String>>()
    val changedKnown = mutableListOf<Set<String>>()
    override suspend fun onHostsDeleted(hostUuids: Set<String>) { deletedHosts += hostUuids }
    override suspend fun onHostsChanged(hostUuids: Set<String>, tmuxChanged: Set<String>) {
        changedHosts += hostUuids to tmuxChanged
    }
    override suspend fun onKeysDeleted(keyUuids: Set<String>) { deletedKeys += keyUuids }
    override suspend fun onSecretsCleared(hostUuids: Set<String>) { clearedSecrets += hostUuids }
    override suspend fun onKnownHostsChanged(uuids: Set<String>) { changedKnown += uuids }
}

internal class FakeWebdavProxy : SshProxyContract {
    val state = MutableStateFlow(SshProxyState.Stopped)
    val ks = MutableStateFlow(SshKsMode.Off)
    override val proxyState: StateFlow<SshProxyState> = state
    override val ksMode: StateFlow<SshKsMode> = ks
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean = true
}

internal class FakeWebdavDial(
    var endpoint: SshInEndpoint? = SshInEndpoint("127.0.0.1", 2222, "ssh-split", "pw"),
) : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = endpoint
}

internal class FakeWebdavServer : WebdavTransport {
    val objects = LinkedHashMap<String, ByteArray>()
    var headBytes: ByteArray? = null
    var etagEnabled = true
    var ifMatchEnabled = true
    var optionsStatus = 200
    var propfindSupported = true
    val requests = mutableListOf<WebdavRequest>()
    val routes = mutableListOf<WebdavRoute>()

    var onBeforeHeadPut: ((WebdavRequest) -> Unit)? = null
    var onAfterHeadPut: ((WebdavRequest) -> Unit)? = null
    var onBeforeObjectPut: ((WebdavRequest) -> Unit)? = null
    var onGetHead: ((WebdavRequest) -> Unit)? = null

    var failHeadPutStatus: Int? = null
    var failHeadPutOnceStatus: Int? = null
    var failObjectPutOnceStatus: Int? = null
    var failGetHeadStatus: Int? = null
    var failGetHeadOnceStatus: Int? = null
    var headPutException: WebdavException? = null
    var objectPutException: WebdavException? = null
    var getHeadException: WebdavException? = null

    var headPutCalls = 0
    var objectPutCalls = 0
    var getHeadCalls = 0

    fun currentEtag(): String? {
        val bytes = headBytes ?: return null
        return "\"h${webdavSha256Hex(bytes).take(12)}\""
    }

    fun currentHead(): WebdavHead? = headBytes?.let { WebdavHead.parse(it) }

    fun installHead(
        pkg: ByteArray,
        rev: Int = SshEnvelope.parse(pkg).header.rev.toInt(),
        deviceId: String = SshEnvelope.parse(pkg).header.deviceId.toString(),
        parentHash: String? = null,
        updatedAt: Long = 100L,
    ): WebdavHead {
        val hash = webdavSha256Hex(pkg)
        objects[WebdavHead.objectPath(rev, hash)] = pkg.copyOf()
        val head = WebdavHead.build(rev, deviceId, hash, parentHash, updatedAt)
        headBytes = head.bytes()
        return head
    }

    fun setHeadOnly(head: WebdavHead) {
        headBytes = head.bytes()
    }

    fun objectHashes(): List<String> = objects.keys.map { it.substringAfterLast('/') }

    fun resetCounters() {
        requests.clear()
        routes.clear()
        headPutCalls = 0
        objectPutCalls = 0
        getHeadCalls = 0
    }

    override suspend fun execute(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        request: WebdavRequest,
    ): WebdavResponse {
        requests += request
        routes += route
        val path = request.relativePath
        return when (request.method) {
            "OPTIONS" -> WebdavResponse(optionsStatus, emptyMap(), ByteArray(0))
            "GET" -> when {
                path == WebdavHead.HEAD_FILE -> {
                    getHeadCalls++
                    onGetHead?.invoke(request)
                    failGetHeadOnceStatus?.let {
                        failGetHeadOnceStatus = null
                        return WebdavResponse(it, emptyMap(), ByteArray(0))
                    }
                    failGetHeadStatus?.let { return WebdavResponse(it, emptyMap(), ByteArray(0)) }
                    getHeadException?.let { throw it }
                    val bytes = headBytes
                    if (bytes == null) {
                        WebdavResponse(404, emptyMap(), ByteArray(0))
                    } else {
                        val headers = if (etagEnabled) {
                            mapOf("ETag" to currentEtag()!!)
                        } else {
                            emptyMap()
                        }
                        WebdavResponse(200, headers, bytes.copyOf())
                    }
                }
                else -> {
                    val bytes = objects[path]
                    if (bytes == null) {
                        WebdavResponse(404, emptyMap(), ByteArray(0))
                    } else {
                        WebdavResponse(200, emptyMap(), bytes.copyOf())
                    }
                }
            }
            "HEAD" -> {
                if (path == WebdavHead.HEAD_FILE) {
                    val bytes = headBytes
                    if (bytes == null) WebdavResponse(404, emptyMap(), ByteArray(0))
                    else WebdavResponse(200, mapOf("Content-Length" to bytes.size.toString()), ByteArray(0))
                } else {
                    val bytes = objects[path]
                    if (bytes == null) WebdavResponse(404, emptyMap(), ByteArray(0))
                    else WebdavResponse(200, mapOf("Content-Length" to bytes.size.toString()), ByteArray(0))
                }
            }
            "PUT" -> {
                if (path == WebdavHead.HEAD_FILE) {
                    headPutCalls++
                    onBeforeHeadPut?.invoke(request)
                    headPutException?.let { throw it }
                    failHeadPutOnceStatus?.let {
                        failHeadPutOnceStatus = null
                        return WebdavResponse(it, emptyMap(), ByteArray(0))
                    }
                    failHeadPutStatus?.let { return WebdavResponse(it, emptyMap(), ByteArray(0)) }
                    if (ifMatchEnabled) {
                        val ifMatch = request.headers.entries
                            .firstOrNull { it.key.equals("If-Match", true) }?.value
                        if (ifMatch != null && ifMatch != currentEtag()) {
                            return WebdavResponse(412, emptyMap(), ByteArray(0))
                        }
                    }
                    headBytes = request.body?.copyOf() ?: ByteArray(0)
                    onAfterHeadPut?.invoke(request)
                    val headers = if (etagEnabled) mapOf("ETag" to currentEtag()!!) else emptyMap()
                    WebdavResponse(201, headers, ByteArray(0))
                } else {
                    objectPutCalls++
                    onBeforeObjectPut?.invoke(request)
                    objectPutException?.let { throw it }
                    failObjectPutOnceStatus?.let {
                        failObjectPutOnceStatus = null
                        return WebdavResponse(it, emptyMap(), ByteArray(0))
                    }
                    val existing = objects[path]
                    val body = request.body ?: ByteArray(0)
                    when {
                        existing == null -> {
                            objects[path] = body.copyOf()
                            WebdavResponse(201, emptyMap(), ByteArray(0))
                        }
                        existing.contentEquals(body) -> WebdavResponse(200, emptyMap(), ByteArray(0))
                        else -> WebdavResponse(409, emptyMap(), ByteArray(0))
                    }
                }
            }
            "PROPFIND" -> {
                if (!propfindSupported) {
                    WebdavResponse(405, emptyMap(), ByteArray(0))
                } else {
                    val xml = buildString {
                        append("<?xml version=\"1.0\" encoding=\"utf-8\"?><d:multistatus xmlns:d=\"DAV:\">")
                        for (key in objects.keys) {
                            append("<d:response><d:href>/dav/")
                            append(key)
                            append("</d:href><d:propstat><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>")
                        }
                        append("</d:multistatus>")
                    }
                    WebdavResponse(207, emptyMap(), xml.toByteArray(Charsets.UTF_8))
                }
            }
            "DELETE" -> {
                val existed = objects.remove(path) != null
                WebdavResponse(if (existed) 204 else 404, emptyMap(), ByteArray(0))
            }
            else -> WebdavResponse(405, emptyMap(), ByteArray(0))
        }
    }
}

internal class WebdavTestDevice(
    val context: Context,
    val name: String,
    val server: FakeWebdavServer,
    private val fast: SshEnvelope.KdfParams,
) {
    val db: SshDatabase = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
        .addCallback(SshDatabase.seedCallback(name, { 1_000L }))
        .allowMainThreadQueries()
        .build()
    val cipher = WebdavSecretCipher()
    val keystore = InMemoryKeystoreAesGcm()
    val keyCipher: KeyMaterialCipher = EnvelopeKeyMaterialCipher(keystore)
    val prefsFile = File(context.cacheDir, "webdav-prefs-${UUID.randomUUID()}.preferences_pb")
    val prefs = TerminalPrefsStore(prefsFile)
    val sub = WebdavSubscriptionContract()
    val notifier = WebdavNotifier()
    var now = 5_000L
    val store = SshStore(db, cipher, clock = { now }, keyCipher = keyCipher)
    val keyManager = SshSyncKeyManager(
        db = db,
        keystore = keystore,
        clock = { now },
        autoLockMillis = 30 * 60 * 1000L,
    )
    val proxy = FakeWebdavProxy()
    val dial = FakeWebdavDial()
    var webdavFault: ((String) -> Unit)? = null
    val service = SshSyncService(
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
    var webdav: WebdavSyncService = newWebdavService()

    fun newWebdavService(): WebdavSyncService = WebdavSyncService(
        db = db,
        store = store,
        syncService = service,
        keyManager = keyManager,
        cipher = cipher,
        proxy = proxy,
        dial = dial,
        transport = server,
        clock = { now },
        fault = { tag -> webdavFault?.invoke(tag) },
    )

    suspend fun setup(passphrase: String = "passphrase123"): String =
        keyManager.setupSync(passphrase, fast, now).recoveryKeyText

    suspend fun configure(
        url: String = "https://dav.example.com/dav",
        username: String = "user",
        password: String? = "pass",
        autoSync: Boolean = false,
    ): Result<Unit> = webdav.saveConfig(url, username, password, autoSync)

    suspend fun sync(now: Long = this.now): WebdavSyncOutcome = webdav.syncNow(now)

    suspend fun exportFile(): PreparedFileExport {
        val prepared = service.prepareFileExport(now)
        service.completeFileExport(prepared, true)
        return prepared
    }

    suspend fun importFile(
        bytes: ByteArray,
        passphrase: String? = null,
        newPassphrase: String? = null,
        forceOldRev: Boolean = false,
        decisions: Map<ConflictKey, ConflictChoice> = emptyMap(),
    ): SyncImportOutcome = service.importPackage(
        bytes = bytes,
        passphrase = passphrase,
        newPassphrase = newPassphrase,
        forceOldRev = forceOldRev,
        decisions = decisions,
        now = now,
    )

    suspend fun state() = db.syncStateDao().get()!!

    suspend fun unpack(bytes: ByteArray, passphrase: String = "passphrase123"): String {
        val parsed = SshEnvelope.parse(bytes)
        val vmk = SshEnvelope.openPassSlot(
            parsed.header.passWrappedVmk,
            passphrase,
            parsed.header.kdfSalt,
            parsed.header.passWrapNonce,
            parsed.header.kdfParams,
        ) ?: error("wrong passphrase")
        try {
            return String(SshEnvelope.openPayload(parsed, vmk, SshEnvelope.BcChaCha20Poly1305), Charsets.UTF_8)
        } finally {
            vmk.fill(0)
        }
    }

    /**
     * Seals the device's current records as a valid envelope at an arbitrary
     * head rev (used to install fork/rollback heads on the fake server).
     */
    suspend fun sealCurrentAs(rev: Int, deviceId: String? = null): ByteArray {
        val prepared = service.prepareFileExport(now)
        val parsed = SshEnvelope.parse(prepared.bytes)
        val vmk = keyManager.currentVmk() ?: error("locked")
        try {
            val payloadBytes = SshEnvelope.openPayload(parsed, vmk, SshEnvelope.BcChaCha20Poly1305)
            val payload = SshSyncPayloadCodec.decode(payloadBytes)
            val dev = deviceId ?: store.selfDevice().deviceId
            val updated = payload.copy(rev = rev.toLong(), deviceId = dev)
            val state = state()
            return SshEnvelope.seal(
                rev = rev.toLong(),
                deviceId = UUID.fromString(dev),
                createdAt = now,
                payloadPlaintext = SshSyncPayloadCodec.encode(updated),
                vmk = vmk,
                passSlotBlob = state.wrappedVmkPassphrase!!,
                recoverySlotBlob = state.wrappedVmkRecovery ?: ByteArray(SshEnvelope.SLOT_LEN),
                kdfSalt = state.kdfSalt!!,
                recoverySalt = state.recoverySalt ?: ByteArray(SshEnvelope.SALT_LEN),
                kdfParams = SshEnvelope.KdfParams.parseJson(state.kdfParams),
                aead = SshEnvelope.BcChaCha20Poly1305,
            )
        } finally {
            vmk.fill(0)
        }
    }

    suspend fun hostNames(): List<String> = store.observeHosts().first().map { it.name }.sorted()

    fun close() {
        db.close()
        prefsFile.delete()
    }
}

private val webdavHostAddrSeq = java.util.concurrent.atomic.AtomicInteger(0)

internal fun webdavHostReq(
    name: String,
    address: String? = null,
    port: Int = 22,
    username: String = "root",
    newPassword: String = "s3cret",
    syncIntent: Boolean = false,
    syncEffective: Boolean = false,
): HostSaveRequest = HostSaveRequest(
    name = name,
    address = address ?: "10.0.0.${webdavHostAddrSeq.incrementAndGet()}",
    port = port,
    username = username,
    authMethod = "password",
    passwordSaveIntent = true,
    passwordSyncIntent = syncIntent,
    passwordSyncEffective = syncEffective,
    newPassword = newPassword,
    tmuxEnabled = true,
    tmuxSession = "starveil",
)
