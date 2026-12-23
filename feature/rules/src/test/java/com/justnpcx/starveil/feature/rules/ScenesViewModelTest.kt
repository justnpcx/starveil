package com.justnpcx.starveil.feature.rules

import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.scene.SceneApplyState
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTrigger
import com.justnpcx.starveil.core.ui.snackbar.UndoBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** P1: a failed scene write shows the sentence + retry, and retry completes it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScenesViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a failed scene save shows the inline error and retry saves it`() = runBlocking {
        val preferences = FakeScenesPreferences()
        val viewModel = ScenesViewModel(
            preferences,
            NoProfiles,
            NoGroups,
            SceneApplyState(),
            NoUndo,
        )
        val job = launch { viewModel.uiState.collect {} }
        yield()

        preferences.failWrites = true
        viewModel.save(
            Scene(
                id = 1L,
                name = "Home",
                trigger = SceneTrigger.Wifi(),
                preset = RoutePreset.BYPASS_MAINLAND,
            ),
        )
        yield()

        assertNotNull(viewModel.lastError.value)
        assertEquals(emptyList<Scene>(), preferences.scenes.first())

        preferences.failWrites = false
        viewModel.retryFailed()
        yield()

        assertNull(viewModel.lastError.value)
        assertEquals(listOf("Home"), preferences.scenes.first().map { it.name })
        job.cancel()
    }
}

private object NoUndo : UndoBus {
    override fun show(messageRes: Int, args: List<Any>, onUndo: () -> Unit) = Unit
}

private object NoProfiles : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(emptyList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = null
    override suspend fun upsert(profile: Profile): Long = error("not used")
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteByGroup(groupId: Long) = Unit
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = Unit
}

private object NoGroups : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(emptyList())
    override suspend fun getById(id: Long): ProxyGroup? = null
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = null
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = null
    override suspend fun upsert(group: ProxyGroup): Long = error("not used")
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = Unit
}

private class FakeScenesPreferences : PreferencesRepository {
    private val scenesFlow = MutableStateFlow<List<Scene>>(emptyList())
    var failWrites = false

    override val scenes: Flow<List<Scene>> = scenesFlow
    override suspend fun setScenes(scenes: List<Scene>) {
        if (failWrites) error("disk full")
        scenesFlow.value = scenes
    }

    override val bypassMainland: Flow<Boolean> = flowOf(false)
    override val routePreset: Flow<RoutePreset> = flowOf(RoutePreset.GLOBAL_PROXY)
    override val blockAds: Flow<Boolean> = flowOf(false)
    override val subscribedRulePacks: Flow<Set<String>> = flowOf(emptySet())
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    override val autoReconnect: Flow<Boolean> = flowOf(false)
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(false)
    override val killSwitchMode: Flow<KillSwitchMode> = flowOf(KillSwitchMode.OFF)
    override val selectedProfileId: Flow<Long> = flowOf(0L)
    override val selectedGroupId: Flow<Long> = flowOf(0L)
    override val connectionTarget: Flow<ConnectionTarget> = flowOf(ConnectionTarget.None)
    override val lastLeakCheck: Flow<LeakCheckRecord> = flowOf(LeakCheckRecord())
    override val subscriptionViaProxy: Flow<Boolean> = flowOf(false)
    override val ruleSetsCheckedAt: Flow<Long> = flowOf(0L)
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override val lastHealthProbeAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastSuccessAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastFailureAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastError: Flow<String?> = flowOf(null)
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(emptyMap())

    override suspend fun setBypassMainland(enabled: Boolean) = Unit
    override suspend fun setRoutePreset(preset: RoutePreset) = Unit
    override suspend fun setBlockAds(enabled: Boolean) = Unit
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) = Unit
    override suspend fun setLocalApiEnabled(enabled: Boolean) = Unit
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) = Unit
    override suspend fun setAutoReconnect(enabled: Boolean) = Unit
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) = Unit
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) = Unit
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) = Unit
    override suspend fun recordLeakCheck(record: LeakCheckRecord) = Unit
    override suspend fun setSelectedProfileId(id: Long) = Unit
    override suspend fun setSelectedGroupId(id: Long) = Unit
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = Unit
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) = Unit
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) = Unit
    override suspend fun recordManualPresetChange(atEpochMs: Long) = Unit
    override suspend fun recordHealthProbe(atEpochMs: Long) = Unit
}
