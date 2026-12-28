package com.justnpcx.starveil.ssh

import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.dashboard.SubscriptionRefresher
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * App-layer implementation of [SubscriptionCredentialContract].
 *
 * The opaque blob is an app-owned canonical JSON document:
 *
 * `{"v":1,"subscriptions":[{"name":"…","url":"…"}]}`
 *
 * Only subscription groups (those with a non-null `subscriptionUrl`) take part;
 * entries are sorted by URL so the blob is deterministic and its content hash
 * only changes when the set of subscription credentials actually changes. The
 * blob is never parsed by `:feature:ssh`; it travels through the encrypted
 * sync envelope and this class is the only writer/reader.
 *
 * Applying a non-null blob restores the subscription groups (creating a group
 * for any URL this device does not know yet) and triggers a refresh hint via
 * [SubscriptionRefresher]. `null` clears the stored subscription credentials
 * while keeping already-imported nodes in their (now plain) groups.
 */
@Singleton
class RealSubscriptionCredentialContract @Inject constructor(
    private val groups: GroupRepository,
    private val refresher: SubscriptionRefresher,
) : SubscriptionCredentialContract {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun read(): ByteArray? = runBlocking(Dispatchers.IO) {
        val entries = groups.observeAll().first()
            .mapNotNull { group ->
                val url = group.subscriptionUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                CredentialEntry(name = group.name, url = url)
            }
            .distinctBy { it.url }
            .sortedWith(compareBy({ it.url }, { it.name }))
        if (entries.isEmpty()) null else SubscriptionCredentialCodec.encode(entries).toByteArray(Charsets.UTF_8)
    }

    override fun write(blob: ByteArray?): Result<Unit> = runCatching {
        val entries = if (blob == null) {
            emptyList()
        } else {
            SubscriptionCredentialCodec.decode(String(blob, Charsets.UTF_8))
        }
        runBlocking(Dispatchers.IO) {
            if (blob == null) {
                for (group in groups.observeAll().first()) {
                    if (group.subscriptionUrl != null) {
                        groups.upsert(group.copy(subscriptionUrl = null))
                    }
                }
            } else {
                for (entry in entries) {
                    val existing = groups.findBySubscriptionUrl(entry.url)
                    if (existing == null) {
                        groups.upsert(
                            ProxyGroup(
                                name = entry.name.ifBlank { defaultName(entry.url) },
                                subscriptionUrl = entry.url,
                            ),
                        )
                    }
                }
            }
        }
        if (blob != null) {
            // Refresh hint after the values are applied: the caller's Room
            // commit may still be in flight, so the refresh runs on our own
            // scope and never blocks the sync transaction.
            for (entry in entries) {
                scope.launch {
                    val group = runCatching { groups.findBySubscriptionUrl(entry.url) }.getOrNull()
                        ?: return@launch
                    runCatching { refresher.refresh(group.id, entry.url) }
                }
            }
        }
    }

    private fun defaultName(url: String): String =
        runCatching { java.net.URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Subscription"
}

data class CredentialEntry(
    val name: String,
    val url: String,
)

/** Canonical codec for the app-owned subscription credential blob. */
object SubscriptionCredentialCodec {
    const val VERSION = 1
    const val MAX_ENTRIES = 32
    const val MAX_NAME = 200
    const val MAX_URL = 4096

    fun encode(entries: List<CredentialEntry>): String {
        val sorted = entries.sortedWith(compareBy({ it.url }, { it.name }))
        val list = sorted.map { entry ->
            linkedMapOf<String, Any?>(
                "name" to entry.name,
                "url" to entry.url,
            )
        }
        return Json.write(
            linkedMapOf(
                "v" to VERSION,
                "subscriptions" to list,
            ),
        )
    }

    fun decode(text: String): List<CredentialEntry> {
        val root = Json.parse(text) as? Map<*, *> ?: throw IllegalArgumentException("blob_not_object")
        val version = (root["v"] as? Number)?.toInt() ?: throw IllegalArgumentException("blob_version_missing")
        if (version != VERSION) throw IllegalArgumentException("blob_version_unsupported")
        val subs = root["subscriptions"] as? List<*> ?: throw IllegalArgumentException("subscriptions_missing")
        if (subs.size > MAX_ENTRIES) throw IllegalArgumentException("too_many_subscriptions")
        val entries = ArrayList<CredentialEntry>()
        for (raw in subs) {
            val obj = raw as? Map<*, *> ?: throw IllegalArgumentException("entry_not_object")
            val name = (obj["name"] as? String)?.trim()
                ?: throw IllegalArgumentException("entry_name_missing")
            val url = (obj["url"] as? String)?.trim()
                ?: throw IllegalArgumentException("entry_url_missing")
            if (name.length > MAX_NAME) throw IllegalArgumentException("entry_name_too_long")
            if (url.length > MAX_URL) throw IllegalArgumentException("entry_url_too_long")
            val lower = url.lowercase(Locale.ROOT)
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                throw IllegalArgumentException("entry_url_scheme")
            }
            if (url.any { it.code < 0x20 || it.code == 0x7F }) {
                throw IllegalArgumentException("entry_url_control")
            }
            entries += CredentialEntry(name = name, url = url)
        }
        return entries.distinctBy { it.url }.sortedWith(compareBy({ it.url }, { it.name }))
    }
}
