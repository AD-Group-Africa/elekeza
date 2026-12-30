package com.elekeza.backend.common

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.nio.file.Path

class LocalDiskStorageProviderTest {

    @TempDir
    lateinit var tempDir: Path

    private fun provider() = LocalDiskStorageProvider(tempDir.toString())

    @Test
    fun `upload download metadata exists list and delete in tenant prefix`() {
        val storage = provider()
        val key = "institutions/3/content/lesson.txt"
        val saved = storage.uploadAt(key, "text/plain", ByteArrayInputStream("hello storage".toByteArray()))
        assertThat(saved).isEqualTo(key)
        assertThat(storage.exists(key)).isTrue()

        val bytes = storage.download(key)!!.use { it.readBytes() }
        assertThat(String(bytes)).isEqualTo("hello storage")

        val meta = storage.metadata(key)!!
        assertThat(meta.size).isEqualTo(13L)
        assertThat(meta.etag).hasSize(64)
        assertThat(meta.lastModified).isNotNull()

        assertThat(storage.list("institutions/3/").map { it.key }).containsExactly(key)
        assertThat(storage.list("institutions/9/")).isEmpty()

        assertThat(storage.delete(key)).isTrue()
        assertThat(storage.exists(key)).isFalse()
        assertThat(storage.download(key)).isNull()
        assertThat(storage.metadata(key)).isNull()
        assertThat(storage.delete(key)).isFalse()
    }

    @Test
    fun `unsafe keys cannot escape the base directory`() {
        val storage = provider()
        listOf("../escape.txt", "institutions/../../escape.txt", "/absolute.txt", "a\\b.txt").forEach { bad ->
            assertThatThrownBy {
                storage.uploadAt(bad, "text/plain", ByteArrayInputStream("x".toByteArray()))
            }.isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    @Test
    fun `generated upload key sanitizes filename`() {
        val storage = provider()
        val key = storage.upload("../../evil name.pdf", "application/pdf", ByteArrayInputStream("pdf".toByteArray()))
        assertThat(key.split("/")).noneMatch { it == ".." || it == "." }
        assertThat(key).doesNotContain("\\")
        assertThat(key).startsWith("uploads/")
        assertThat(key).endsWith("evil-name.pdf")
        assertThat(storage.exists(key)).isTrue()
        // The stored file is inside the base directory.
        assertThat(tempDir.resolve(key).normalize().startsWith(tempDir)).isTrue()
    }
}
