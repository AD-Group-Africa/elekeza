package com.elekeza.backend.content

import jakarta.persistence.*
import java.time.LocalDateTime

enum class ContentStatus { UPLOADING, PROCESSING, READY, FAILED }

@Entity
@Table(
    name = "content",
    indexes = [
        Index(name = "idx_content_user_id", columnList = "user_id"),
        Index(name = "idx_content_status",  columnList = "status")
    ]
)
data class Content(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(length = 255)
    val title: String? = null,

    @Column(name = "original_filename", length = 255)
    val originalFilename: String? = null,

    @Column(name = "file_path", columnDefinition = "TEXT")
    val filePath: String? = null,

    @Column(name = "content_type", length = 150)
    val contentType: String? = null,

    @Column(name = "file_size")
    val fileSize: Long? = null,

    @Column(name = "sne_type", length = 50)
    val sneType: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    val status: ContentStatus = ContentStatus.UPLOADING,

    @Column(name = "simplified_text", columnDefinition = "TEXT")
    val simplifiedText: String? = null,

    @Column(name = "raw_text", columnDefinition = "TEXT")
    val rawText: String? = null,

    @Column(name = "word_count")
    val wordCount: Int? = null,

    /** Curriculum mapping: the learning objective this lesson serves (nullable until mapped). */
    @Column(name = "objective_id")
    val objectiveId: Long? = null,

    /** Checked by Elekeza's team and offered to children who have no school here. */
    @Column(name = "family_library", nullable = false)
    val familyLibrary: Boolean = false,

    /** When a teacher confirmed the lesson is correct. Null = not checked, so it cannot be assigned. */
    @Column(name = "reviewed_at")
    val reviewedAt: LocalDateTime? = null,

    @Column(name = "reviewed_by")
    val reviewedBy: Long? = null,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    fun toDto() = ContentDto(
        id             = id,
        title          = title,
        sneType        = sneType,
        status         = status.name,
        simplifiedText = simplifiedText,
        wordCount      = wordCount,
        createdAt      = createdAt
    )

    fun toListDto() = ContentListDto(
        id               = id,
        title            = title,
        originalFilename = originalFilename,
        sneType          = sneType,
        status           = status.name,
        wordCount        = wordCount,
        createdAt        = createdAt
    )

    /** Full-field copy for updating an immutable row without losing columns. */
    fun withSimplified(
        newSimplifiedText: String?,
        newRawText: String? = rawText,
        newTitle: String? = title,
        newStatus: ContentStatus = status,
        newWordCount: Int? = wordCount
    ) = copy(
        title = newTitle,
        status = newStatus,
        simplifiedText = newSimplifiedText,
        rawText = newRawText,
        wordCount = newWordCount,
        updatedAt = LocalDateTime.now()
    )
}

data class ContentDto(
    val id:             Long,
    val title:          String?,
    val sneType:        String?,
    val status:         String,
    val simplifiedText: String?,
    val wordCount:      Int?,
    val createdAt:      LocalDateTime
)

data class ContentListDto(
    val id:               Long,
    val title:            String?,
    val originalFilename: String?,
    val sneType:          String?,
    val status:           String,
    val wordCount:        Int?,
    val createdAt:        LocalDateTime
)