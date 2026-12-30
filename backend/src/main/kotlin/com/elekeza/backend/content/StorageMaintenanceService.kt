package com.elekeza.backend.content

import com.elekeza.backend.common.StorageProvider
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant

/**
 * Finds stored objects that no content row references (orphans left by a
 * crash between storage write and metadata save). Cleanup is dry-run by
 * default and only deletes objects older than a grace period.
 */
@Service
class StorageMaintenanceService(
    private val storageProvider: StorageProvider,
    private val contentRepository: ContentRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    data class OrphanReport(
        val dryRun: Boolean,
        val scanned: Int,
        val referenced: Int,
        val orphans: List<Map<String, Any?>>,
        val deleted: Int,
    )

    fun findOrphans(olderThanHours: Long = 24): List<com.elekeza.backend.common.StorageMetadata> {
        val cutoff = Instant.now().minus(Duration.ofHours(olderThanHours.coerceAtLeast(1)))
        val referenced = contentRepository.findAll().mapNotNull { it.filePath }.toSet()
        val prefixes = listOf("institutions/", "users/", "uploads/")
        return prefixes
            .flatMap { prefix -> runCatching { storageProvider.list(prefix) }.getOrElse { emptyList() } }
            .distinctBy { it.key }
            .filter { it.key !in referenced }
            .filter { (it.lastModified ?: Instant.EPOCH).isBefore(cutoff) }
    }

    fun cleanupOrphans(dryRun: Boolean = true, olderThanHours: Long = 24): OrphanReport {
        val referenced = contentRepository.findAll().count { it.filePath != null }
        val orphans = findOrphans(olderThanHours)
        var deleted = 0
        if (!dryRun) {
            orphans.forEach { meta ->
                if (runCatching { storageProvider.delete(meta.key) }.getOrDefault(false)) deleted++
            }
            log.info("Storage orphan cleanup deleted {} objects", deleted)
        }
        val totalListed = listOf("institutions/", "users/", "uploads/")
            .sumOf { prefix -> runCatching { storageProvider.list(prefix).size }.getOrDefault(0) }
        return OrphanReport(
            dryRun = dryRun,
            scanned = totalListed,
            referenced = referenced,
            orphans = orphans.map {
                mapOf(
                    "key" to it.key,
                    "size" to it.size,
                    "lastModified" to it.lastModified?.toString(),
                )
            },
            deleted = deleted,
        )
    }

    /** Daily detection only (dry-run): logs orphan count without deleting user data. */
    @Scheduled(cron = "0 30 2 * * *")
    fun detectOrphansDaily() {
        runCatching {
            val report = cleanupOrphans(dryRun = true)
            if (report.orphans.isNotEmpty()) {
                log.warn("Storage orphan scan found {} unreferenced objects (dry run)", report.orphans.size)
            }
        }.onFailure { log.warn("Storage orphan scan failed: {}", it.message) }
    }
}
