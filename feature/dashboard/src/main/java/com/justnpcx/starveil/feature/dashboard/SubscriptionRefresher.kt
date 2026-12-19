package com.justnpcx.starveil.feature.dashboard

/**
 * Refreshes one subscription by group id.
 *
 * The dashboard only needs "fetch this group again"; keeping it behind a
 * one-method seam means the dashboard module does not have to depend on the
 * subscription module, and a test can record the call without a network.
 */
fun interface SubscriptionRefresher {
    suspend fun refresh(groupId: Long, url: String): Boolean
}
