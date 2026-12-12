package com.justnpcx.starveil.core.data.entity

import androidx.room.Entity

/**
 * One subscription's used traffic at the end of one day.
 *
 * The provider's counter only grows, so a day's usage is the difference
 * between two snapshots; storing the counter (rather than a delta) means a
 * missed day is recoverable and a provider that resets its counter is visible
 * as a decrease rather than as negative usage.
 *
 * [epochDay] is days since the Unix epoch in the device's zone, not a
 * timestamp: the forecast is about calendar days, and two snapshots on the
 * same day must be one row.
 */
@Entity(tableName = "usage_snapshot", primaryKeys = ["groupId", "epochDay"])
data class UsageSnapshotEntity(
    val groupId: Long,
    val epochDay: Long,
    val usedBytes: Long,
    val recordedAt: Long,
)
