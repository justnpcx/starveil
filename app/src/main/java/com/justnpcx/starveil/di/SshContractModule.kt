package com.justnpcx.starveil.di

import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.net.Socket
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App-layer implementations of the SSH contracts (§契约). Segment A ships
 * honest stubs so feature:ssh compiles against the frozen interfaces; B wires
 * the real VPN/protect/dial path, F wires subscription credential storage.
 */
@Module
@InstallIn(SingletonComponent::class)
object SshContractModule {

    @Provides
    @Singleton
    fun provideSshProxyContract(): SshProxyContract = StubSshProxyContract()

    @Provides
    @Singleton
    fun provideSshDialContract(): SshDialContract = StubSshDialContract()

    @Provides
    @Singleton
    fun provideSubscriptionCredentialContract(): SubscriptionCredentialContract =
        StubSubscriptionCredentialContract()
}

private class StubSshProxyContract : SshProxyContract {
    override val proxyState: StateFlow<SshProxyState> = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode: StateFlow<SshKsMode> = MutableStateFlow(SshKsMode.Off)
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean = false
}

private class StubSshDialContract : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = null
}

private class StubSubscriptionCredentialContract : SubscriptionCredentialContract {
    private var blob: ByteArray? = null
    override fun read(): ByteArray? = blob?.copyOf()
    override fun write(blob: ByteArray?): Result<Unit> = runCatching {
        this.blob = blob?.copyOf()
    }
}
