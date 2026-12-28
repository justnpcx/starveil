package com.justnpcx.starveil.ssh

import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.feature.dashboard.SubscriptionRefresher
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeGroupRepository : GroupRepository {
    private val state = MutableStateFlow<List<ProxyGroup>>(emptyList())
    private val nextId = AtomicLong(1)

    override fun observeAll(): Flow<List<ProxyGroup>> = state

    override suspend fun getById(id: Long): ProxyGroup? = state.value.firstOrNull { it.id == id }

    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? =
        state.value.firstOrNull { it.subscriptionUrl == url }

    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? =
        state.value.firstOrNull { it.region == region }

    override suspend fun upsert(group: ProxyGroup): Long {
        val id = if (group.id == 0L) nextId.getAndIncrement() else group.id
        val stored = group.copy(id = id)
        state.value = state.value.filterNot { it.id == id } + stored
        return id
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) {
        deleteById(id)
    }
}

class SubscriptionCredentialContractTest {

    @Test
    fun `codec canonicalizes entries sorts by url and validates shape`() {
        val entries = listOf(
            CredentialEntry("B", "https://b.example/sub"),
            CredentialEntry("A", "https://a.example/sub"),
        )
        val text = SubscriptionCredentialCodec.encode(entries)
        assertEquals(
            "{\"v\":1,\"subscriptions\":[{\"name\":\"A\",\"url\":\"https://a.example/sub\"},{\"name\":\"B\",\"url\":\"https://b.example/sub\"}]}",
            text,
        )
        val decoded = SubscriptionCredentialCodec.decode(text)
        assertEquals(listOf("https://a.example/sub", "https://b.example/sub"), decoded.map { it.url })
        assertEquals("A", decoded.first().name)
        val deduped = SubscriptionCredentialCodec.decode(
            "{\"v\":1,\"subscriptions\":[{\"name\":\"B\",\"url\":\"https://b.example/sub\"},{\"name\":\"B-dup\",\"url\":\"https://b.example/sub\"}]}",
        )
        assertEquals(1, deduped.size)

        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionCredentialCodec.decode("{\"v\":2,\"subscriptions\":[]}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionCredentialCodec.decode("{\"v\":1,\"subscriptions\":[{\"name\":\"x\",\"url\":\"ftp://x\"}]}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionCredentialCodec.decode("{\"v\":1,\"subscriptions\":[{\"name\":\"x\",\"url\":\"https://x/a\\u0001b\"}]}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionCredentialCodec.decode("not-json")
        }
    }

    @Test
    fun `write restores subscriptions refreshes second device and read round trips`() = runBlocking {
        val repo = FakeGroupRepository()
        val refreshed = CopyOnWriteArrayList<Pair<Long, String>>()
        val latch = CountDownLatch(1)
        val refresher = SubscriptionRefresher { groupId, url ->
            refreshed += groupId to url
            latch.countDown()
            true
        }
        val contract = RealSubscriptionCredentialContract(repo, refresher)

        val blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"Main\",\"url\":\"https://sub.example/a\"}]}"
            .toByteArray(Charsets.UTF_8)
        assertTrue(contract.write(blob).isSuccess)
        assertTrue("subscription refresh hint fired", latch.await(3, TimeUnit.SECONDS))
        val created = repo.observeAll().first().single()
        assertEquals("Main", created.name)
        assertEquals("https://sub.example/a", created.subscriptionUrl)
        assertEquals(created.id, refreshed.single().first)
        assertEquals("https://sub.example/a", refreshed.single().second)

        // Read returns the canonical opaque blob.
        assertEquals(blob.toString(Charsets.UTF_8), contract.read()!!.toString(Charsets.UTF_8))

        // Writing again with an already known URL does not duplicate groups.
        assertTrue(contract.write(blob).isSuccess)
        assertEquals(1, repo.observeAll().first().size)

        // Null clears subscription URLs but keeps the groups/nodes.
        assertTrue(contract.write(null).isSuccess)
        val cleared = repo.observeAll().first().single()
        assertNull(cleared.subscriptionUrl)
        assertNull(contract.read())

        // Invalid blob is rejected without touching stored groups.
        val bad = "{\"v\":9,\"subscriptions\":[]}".toByteArray(Charsets.UTF_8)
        assertTrue(contract.write(bad).isFailure)
        assertFalse(repo.observeAll().first().isEmpty())
    }

    @Test
    fun `write rejects malformed blob and read ignores blank urls`() = runBlocking {
        val repo = FakeGroupRepository()
        repo.upsert(ProxyGroup(name = "Plain"))
        repo.upsert(ProxyGroup(name = "Blank", subscriptionUrl = "   "))
        val contract = RealSubscriptionCredentialContract(repo) { _, _ -> true }
        assertNull(contract.read())
        val bad = "{\"v\":1,\"subscriptions\":[{\"name\":\"x\",\"url\":\"https://x/a\"},]}"
            .toByteArray(Charsets.UTF_8)
        assertTrue(contract.write(bad).isFailure)
    }
}
