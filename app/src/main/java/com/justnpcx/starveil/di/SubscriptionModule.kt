package com.justnpcx.starveil.di

import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.subscription.SubscriptionUpdateOutcome
import com.justnpcx.starveil.core.subscription.SubscriptionUpdater
import com.justnpcx.starveil.core.subscription.SubscriptionUsageSink
import com.justnpcx.starveil.feature.dashboard.SubscriptionRefresher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * The subscription module's seam to storage.
 *
 * `core:subscription` already knows the repository interface; this binding
 * exists so the updater's dependency is one narrow write, not the whole
 * preference surface, and so a test can record calls without a DataStore.
 */
@Module
@InstallIn(SingletonComponent::class)
object SubscriptionModule {

    @Provides
    @Singleton
    fun subscriptionRefresher(updater: SubscriptionUpdater): SubscriptionRefresher =
        SubscriptionRefresher { groupId, url ->
            updater.update(groupId, url) is SubscriptionUpdateOutcome.Success
        }

    @Provides
    @Singleton
    fun usageSink(preferences: PreferencesRepository): SubscriptionUsageSink =
        object : SubscriptionUsageSink {
            override suspend fun record(
                groupId: Long,
                info: com.justnpcx.starveil.core.model.SubscriptionUserInfo,
            ) {
                preferences.setSubscriptionUsage(groupId, info)
            }
        }
}
