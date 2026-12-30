package com.elekeza.backend.common

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** In-memory storage for unit tests. Never used in production (guard rejects `mock`). */
@Service
@ConditionalOnProperty(name = ["storage.provider"], havingValue = "mock", matchIfMissing = false)
class MockStorageProvider : StorageProvider {

    private val log = LoggerFactory.getLogger(javaClass)

    private data class StoredObject(
        val bytes: ByteArray,
        val contentType: String,
        val lastModified: Instant,
    ) {
        val etag: String
            get() = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private val storage = ConcurrentHashMap<String, StoredObject>()

    override fun upload(filename: String, contentType: String, inputStream: InputStream): String {
        val key = "uploads/${UUID.randomUUID()}-${StorageKeys.sanitizeFilename(filename)}"
        return uploadAt(key, contentType, inputStream)
    }

    override fun uploadAt(key: String, contentType: String, inputStream: InputStream): String {
        val safeKey = StorageKeys.requireSafeKey(key)
        val bytes = inputStream.use { it.readBytes() }
        storage[safeKey] = StoredObject(bytes, contentType, Instant.now())
        log.info("MockStorage: uploaded key='{}' size={}", safeKey, bytes.size)
        return safeKey
    }

    override fun download(key: String): InputStream? =
        storage[key]?.let { ByteArrayInputStream(it.bytes) }

    override fun signedUrl(key: String, ttlSeconds: Int): String? =
        if (storage.containsKey(key)) "https://mock-storage.invalid/$key?expires=$ttlSeconds" else null

    override fun delete(key: String): Boolean = storage.remove(key) != null

    override fun metadata(key: String): StorageMetadata? {
        val obj = storage[key] ?: return null
        return StorageMetadata(
            key = key,
            size = obj.bytes.size.toLong(),
            contentType = obj.contentType,
            etag = obj.etag,
            lastModified = obj.lastModified,
        )
    }

    override fun exists(key: String): Boolean = storage.containsKey(key)

    override fun list(prefix: String): List<StorageMetadata> =
        storage.keys.filter { it.startsWith(prefix) }.sorted().mapNotNull { metadata(it) }

    /** Returns all stored keys for test verification. */
    fun getStoredKeys(): List<String> = storage.keys.toList()
}
