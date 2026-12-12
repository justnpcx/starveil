package com.justnpcx.starveil.core.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.justnpcx.starveil.core.data.entity.UsageSnapshotEntity

@Dao
interface UsageSnapshotDao {

    /** Same day, same group: the later reading wins, and one day stays one row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: UsageSnapshotEntity)

    @Query(
        "SELECT * FROM usage_snapshot WHERE groupId = :groupId AND epochDay >= :fromDay " +
            "ORDER BY epochDay ASC",
    )
    suspend fun since(groupId: Long, fromDay: Long): List<UsageSnapshotEntity>

    /** Keeps the window bounded: 60 days is what the forecast reads. */
    @Query("DELETE FROM usage_snapshot WHERE epochDay < :beforeDay")
    suspend fun prune(beforeDay: Long)
}
