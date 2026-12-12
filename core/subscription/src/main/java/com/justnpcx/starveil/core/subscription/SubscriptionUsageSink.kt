package com.justnpcx.starveil.core.subscription

import com.justnpcx.starveil.core.model.SubscriptionUserInfo

/**
 * Where a refresh's quota header is stored.
 *
 * The header only arrives with a response, so every path that fetches — the
 * periodic worker, an import, a manual refresh — is the only chance to record
 * it. Doing that inside [SubscriptionUpdater] means one call site covers all
 * three; before, only the manual refresh stored it and the forecast sat at
 * "gathering" forever unless the user opened the page and pulled.
 */
fun interface SubscriptionUsageSink {
    suspend fun record(groupId: Long, info: SubscriptionUserInfo)
}
