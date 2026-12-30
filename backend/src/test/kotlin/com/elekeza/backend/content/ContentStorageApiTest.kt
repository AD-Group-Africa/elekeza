package com.elekeza.backend.content

import com.elekeza.backend.auth.UserRole
import com.elekeza.backend.common.StorageProvider
import com.elekeza.backend.testutil.ApiTestSupport
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockMultipartFile
import java.util.UUID

/**
 * Content storage via the StorageProvider abstraction: tenant-scoped keys,
 * private download with access control, deletion of object + metadata, and
 * cross-tenant download denial.
 */
class ContentStorageApiTest : ApiTestSupport() {

    @Autowired lateinit var storageProvider: StorageProvider
    @Autowired lateinit var contentRepo: ContentRepository

    private val random = UUID.randomUUID().toString().take(8)

    @Test
    fun `uploaded file is stored under tenant key downloadable by owner and denied to other tenant`() {
        val teacher = login("teacher@elekeza.app", "teacher123")
        val file = MockMultipartFile(
            "file",
            "lesson-notes.txt",
            "text/plain",
            "Tenant storage content $random".toByteArray()
        )
        val upload = multipartPost("/api/content/upload/file", file, teacher)
        assertThat(upload.status).isEqualTo(200)
        val lessonId = upload.body!!["lessonId"].asLong()
        val storageName = upload.body!!["storageName"].asText()
        assertThat(storageName).startsWith("institutions/")
        assertThat(storageName).contains("/content/")
        assertThat(storageName).doesNotContain("..")

        val stored = contentRepo.findById(lessonId).get()
        assertThat(stored.filePath).isEqualTo(storageName)
        assertThat(stored.contentType).isEqualTo("text/plain")
        assertThat(stored.fileSize).isEqualTo(file.size)
        assertThat(storageProvider.exists(storageName)).isTrue()

        // Owner can download the private file.
        val download = get("/api/content/files/$lessonId", teacher)
        assertThat(download.status).isEqualTo(200)
        assertThat(download.bodyText).contains("Tenant storage content $random")

        // A learner from another institution cannot download it.
        val otherEmail = "other-learner-$random@example.com"
        createUser(otherEmail, "OtherPass123", "Other Learner", UserRole.STUDENT, 987654L)
        val other = login(otherEmail, "OtherPass123")
        val denied = get("/api/content/files/$lessonId", other)
        assertThat(denied.status).isIn(403, 404)

        // Owner deletion removes the metadata row and the stored object.
        val delete = delete("/api/content/$lessonId", teacher)
        assertThat(delete.status).isEqualTo(200)
        assertThat(contentRepo.findById(lessonId)).isEmpty
        assertThat(storageProvider.exists(storageName)).isFalse()
        assertThat(get("/api/content/files/$lessonId", teacher).status).isEqualTo(404)
    }

    @Test
    fun `disallowed file type and oversized uploads are rejected without touching storage`() {
        val teacher = login("teacher@elekeza.app", "teacher123")
        val badType = MockMultipartFile("file", "script.exe", "application/octet-stream", "MZ".toByteArray())
        val rejected = multipartPost("/api/content/upload/file", badType, teacher)
        assertThat(rejected.status).isEqualTo(415)

        val oversized = MockMultipartFile("file", "big.txt", "text/plain", ByteArray(11 * 1024 * 1024))
        val tooLarge = multipartPost("/api/content/upload/file", oversized, teacher)
        assertThat(tooLarge.status).isEqualTo(413)
    }
}
