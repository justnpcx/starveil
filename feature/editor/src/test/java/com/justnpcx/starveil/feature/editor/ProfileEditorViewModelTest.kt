package com.justnpcx.starveil.feature.editor

import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.WireGuardPeer
import com.justnpcx.starveil.core.model.WireGuardSettings
import com.justnpcx.starveil.core.subscription.LinkResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class EmptyProfiles : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(emptyList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = null
    override suspend fun upsert(profile: Profile): Long = 0L
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteByGroup(groupId: Long) = Unit
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = Unit
}

private class EmptyGroups : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(emptyList())
    override suspend fun getById(id: Long): ProxyGroup? = null
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = null
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = null
    override suspend fun upsert(group: ProxyGroup): Long = 0L
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = Unit
}

/** Quick fill must hand a whole WireGuard `.conf` to the resolver, not split it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileEditorViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val conf = """
        [Interface]
        PrivateKey = PLACEHOLDER_PRIVATE_KEY_NOT_REAL
        Address = 2001:db8:1:2::3/64
        DNS = 2001:db8::53, 2001:db8:1::53

        [Peer]
        PublicKey = PLACEHOLDER_PUBLIC_KEY_NOT_REAL
        AllowedIPs = ::/1, 8000::/1
        Endpoint = 198.51.100.10:51820
        PersistentKeepalive = 15
    """.trimIndent()

    @Test
    fun `quick fill resolves a whole WireGuard conf and fills every field`() {
        val received = mutableListOf<String>()
        val resolver = LinkResolver { text ->
            received += text
            if (!text.contains("[Interface]", ignoreCase = true)) return@LinkResolver null
            Profile(
                name = "WireGuard 198.51.100.10:51820",
                type = ProfileType.WIREGUARD,
                server = "198.51.100.10",
                port = 51820,
                settings = WireGuardSettings(
                    privateKey = "PLACEHOLDER_PRIVATE_KEY_NOT_REAL",
                    address = listOf("2001:db8:1:2::3/64"),
                    peers = listOf(
                        WireGuardPeer(
                            publicKey = "PLACEHOLDER_PUBLIC_KEY_NOT_REAL",
                            endpointAddress = "198.51.100.10",
                            endpointPort = 51820,
                            allowedIps = listOf("::/1", "8000::/1"),
                            persistentKeepalive = 15,
                        ),
                    ),
                    dns = listOf("2001:db8::53", "2001:db8:1::53"),
                ),
            )
        }
        val viewModel = ProfileEditorViewModel(EmptyProfiles(), EmptyGroups(), resolver)
        viewModel.load(ProfileType.WIREGUARD, 0L)

        val ok = viewModel.pasteLink(conf)

        assertTrue(ok)
        assertEquals(listOf(conf), received)
        val form = viewModel.uiState.value.form!!
        assertEquals(ProfileType.WIREGUARD, form.type)
        assertEquals("198.51.100.10", form.server)
        assertEquals("2001:db8:1:2::3/64", form.wgAddress)
        assertEquals("2001:db8::53, 2001:db8:1::53", form.wgDns)
        assertEquals("15", form.wgPersistentKeepalive)
        assertTrue(viewModel.uiState.value.autofilled)
    }
}
