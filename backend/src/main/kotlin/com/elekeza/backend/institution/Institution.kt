package com.elekeza.backend.institution

import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "institutions")
data class Institution(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    val name: String,
    val type: String = "SCHOOL",
    val subCounty: String? = null,
    val county: String? = null,
    val country: String = "Kenya",
    val plan: String = "STARTER",
    val planExpiresAt: Instant? = null,
    val maxStudents: Int = 50,
    val maxTeachers: Int = 5,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val isActive: Boolean = true,
    /** PENDING_APPROVAL | APPROVED | SUSPENDED — platform-admin school lifecycle. */
    @Column(length = 30, nullable = false)
    var status: String = "APPROVED",
    @Column(name = "suspended_reason", length = 255)
    var suspendedReason: String? = null,
    @Column(name = "approved_at")
    var approvedAt: Instant? = null,
    @Column(name = "approved_by")
    var approvedBy: Long? = null,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now()
)
