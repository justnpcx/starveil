package com.justnpcx.starveil.di

import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.ssh.RealSshDialContract
import com.justnpcx.starveil.ssh.RealSshProxyContract
import com.justnpcx.starveil.ssh.RealSubscriptionCredentialContract
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * App-layer implementations of the SSH contracts (§契约).
 *
 * B wires the real VPN/protect/dial path and the per-kernel-session ssh-in
 * credential; F wires subscription credential storage (the stub below stays
 * until then).
 */
@Module
@InstallIn(SingletonComponent::class)
object SshContractModule {

    @Provides
    @Singleton
    fun provideSshInSession(): SshInSession = SshInSession()

    @Provides
    @Singleton
    fun provideSshProxyContract(impl: RealSshProxyContract): SshProxyContract = impl

    @Provides
    @Singleton
    fun provideSshDialContract(
        kernel: KernelBridge,
        sshInSession: SshInSession,
    ): SshDialContract = RealSshDialContract(kernel, sshInSession)

    @Provides
    @Singleton
    fun provideSubscriptionCredentialContract(
        impl: RealSubscriptionCredentialContract,
    ): SubscriptionCredentialContract = impl
}
