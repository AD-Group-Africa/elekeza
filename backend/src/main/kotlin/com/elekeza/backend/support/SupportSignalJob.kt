package com.elekeza.backend.support

import com.elekeza.backend.institution.InstitutionRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** Works out support signals every morning, so a teacher hears about them without opening the page. */
@Component
class SupportSignalJob(
    private val institutions: InstitutionRepository,
    private val service: SupportService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(cron = "0 0 6 * * *", zone = "Africa/Nairobi")
    fun run() {
        institutions.findAll().filter { it.isActive }.forEach { school ->
            // One school's failure must not stop the others.
            runCatching { service.evaluate(school.id) }
                .onFailure { log.warn("Support signals for institution {} failed: {}", school.id, it.javaClass.simpleName) }
        }
    }
}
