package com.justnpcx.starveil.core.data.repository

import com.justnpcx.starveil.core.data.dao.SiteLockDao
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import com.justnpcx.starveil.core.model.SiteLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Reads and writes the site locks; the only place the `;` encoding lives. */
@Singleton
class SiteLockRepository @Inject constructor(
    private val dao: SiteLockDao,
) {

    fun observeAll(): Flow<List<SiteLock>> = dao.observeAll().map { rows -> rows.map(::toModel) }

    suspend fun all(): List<SiteLock> = dao.all().map(::toModel)

    suspend fun add(lock: SiteLock): Long = dao.insert(
        SiteLockEntity(
            domains = encodeDomains(lock.domains),
            nodeName = lock.nodeName,
            nodeServer = lock.nodeServer,
            nodePort = lock.nodePort,
        ),
    )

    suspend fun remove(id: Long) = dao.delete(id)

    /** Rewrites one lock in place; its id (and therefore its order) stays. */
    suspend fun update(id: Long, lock: SiteLock) = dao.update(
        id = id,
        domains = encodeDomains(lock.domains),
        name = lock.nodeName,
        server = lock.nodeServer,
        port = lock.nodePort,
    )

    private fun toModel(row: SiteLockEntity) = SiteLock(
        id = row.id,
        domains = decodeDomains(row.domains),
        nodeName = row.nodeName,
        nodeServer = row.nodeServer,
        nodePort = row.nodePort,
    )

    companion object {
        fun encodeDomains(domains: List<String>): String =
            domains.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(";")

        fun decodeDomains(value: String): List<String> =
            value.split(';').map { it.trim() }.filter { it.isNotEmpty() }
    }
}
