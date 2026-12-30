package com.elekeza.backend.common

import java.io.InputStream

interface StorageProvider {
    /** Upload a file and return the generated storage key. */
    fun upload(
        filename: String,
        contentType: String,
        inputStream: InputStream
    ): String

    /**
     * Upload at a caller-chosen, already validated key (for example a
     * tenant-scoped key such as `institutions/3/content/<uuid>-file.pdf`).
     * Implementations must reject unsafe keys.
     */
    fun uploadAt(key: String, contentType: String, inputStream: InputStream): String {
        throw UnsupportedOperationException("uploadAt is not supported by ${javaClass.simpleName}")
    }

    /** Download a file as an InputStream, or null when it does not exist. */
    fun download(key: String): InputStream?

    /** Generate a short-lived signed URL, or null when the backend serves files privately via the API. */
    fun signedUrl(key: String, ttlSeconds: Int): String?

    /** Delete a file. Returns true when an object was removed. */
    fun delete(key: String): Boolean

    /** Get metadata about a file, or null when it does not exist. */
    fun metadata(key: String): StorageMetadata?

    /** Check if a file exists. */
    fun exists(key: String): Boolean

    /** List files under a prefix. */
    fun list(prefix: String): List<StorageMetadata>
}

data class StorageMetadata(
    val key: String,
    val size: Long,
    val contentType: String?,
    val etag: String?,
    val lastModified: java.time.Instant?
)

/** Shared key hygiene for every storage backend. */
object StorageKeys {
    private val safeSegment = Regex("[^A-Za-z0-9._-]")

    fun sanitizeFilename(original: String): String {
        val flattened = original
            .replace(safeSegment, "-")
            .replace(Regex("-+"), "-")
            .trim('-')
        return flattened.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "file"
    }

    fun requireSafeKey(key: String): String {
        val trimmed = key.trim()
        require(trimmed.isNotEmpty()) { "Storage key is required" }
        require(!trimmed.startsWith("/")) { "Storage key must be relative" }
        require(!trimmed.contains("\\")) { "Storage key must not contain backslashes" }
        require(trimmed.split("/").none { it == ".." || it == "." || it.isBlank() }) { "Storage key contains an unsafe segment" }
        require(trimmed.none { it.isISOControl() }) { "Storage key contains control characters" }
        return trimmed
    }
}

class StorageException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
