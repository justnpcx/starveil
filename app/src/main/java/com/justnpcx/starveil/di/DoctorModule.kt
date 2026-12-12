package com.justnpcx.starveil.di

import com.justnpcx.starveil.core.data.diagnostics.doctor.TunnelControl
import com.justnpcx.starveil.core.data.policy.PolicyReapplier
import com.justnpcx.starveil.feature.dashboard.ConnectionController
import com.justnpcx.starveil.feature.dashboard.ConnectionOutcome
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * The doctor's one write action, bound to the thing that owns the tunnel.
 *
 * `core:data` cannot see `feature:dashboard`, and `feature:settings` should
 * not either: the interface is the seam. The implementation is the same
 * down-then-up restart every other caller uses, so a "fix" from the doctor and
 * a retry from the ring cannot mean two different things.
 */
@Module
@InstallIn(SingletonComponent::class)
object DoctorModule {

    @Provides
    @Singleton
    fun tunnelControl(controller: ConnectionController): TunnelControl =
        object : TunnelControl {
            override fun isUp(): Boolean = controller.isTunnelUp

            override suspend fun restart(): Boolean =
                controller.restart() is ConnectionOutcome.Connected
        }

    /**
     * The site-lock page's rebuild, bound to the same controller.
     *
     * Locks are stored outside DataStore, so the dashboard's policy watcher
     * cannot see them; the edit has to ask for the rebuild itself.
     */
    @Provides
    fun policyReapplier(controller: ConnectionController): PolicyReapplier =
        object : PolicyReapplier {
            override suspend fun reapply() {
                controller.reapply()
            }
        }
}
