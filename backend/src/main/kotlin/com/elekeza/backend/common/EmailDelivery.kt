package com.elekeza.backend.common

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.time.Instant

/** Structured email send record for platform-admin delivery visibility. No body is stored. */
@Entity
@Table(name = "email_deliveries", indexes = [Index(name = "idx_email_deliveries_created", columnList = "created_at")])
data class EmailDelivery(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(name = "institution_id") val institutionId: Long? = null,
    @Column(name = "user_id") val userId: Long? = null,
    @Column(name = "recipient_masked", length = 120, nullable = false) val recipientMasked: String,
    @Column(length = 255, nullable = false) val subject: String,
    @Column(length = 40, nullable = false) val provider: String,
    @Column(length = 20, nullable = false) val status: String,
    @Column(name = "error_message", length = 500) val errorMessage: String? = null,
    @Column(name = "created_at") val createdAt: Instant = Instant.now(),
)

@Repository
interface EmailDeliveryRepository : JpaRepository<EmailDelivery, Long> {
    fun findTop200ByOrderByCreatedAtDesc(): List<EmailDelivery>
    fun findTop100ByStatusOrderByCreatedAtDesc(status: String): List<EmailDelivery>
    fun countByStatus(status: String): Long
}
