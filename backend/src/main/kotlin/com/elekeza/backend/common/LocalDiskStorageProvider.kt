package com.elekeza.backend.common

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

/**
 * Local-disk storage for development and single-instance deployments with
 * durable local disk. Files live under `app.upload-dir` (`UPLOAD_DIR`).
 *
 * Keys are relative paths; every key is validated and resolved so it can never
 * escape the base directory. Files are private: there is no public URL.
 * Production selectors are guarded separately by `ProductionSafetyGuard`.
 */
@Service
@ConditionalOnProperty(name = ["storage.provider"], havingValue = "local", matchIfMissing = false)
class LocalDiskStorageProvider(
    @Value("\${app.upload-dir:uploads}") baseDirPath: String,
) : StorageProvider {

    private val log = LoggerFactory.getLogger(javaClass)
    private val baseDir: Path = Paths.get(baseDirPath).toAbsolutePath().normalize()

    override fun upload(filename: String, contentType: String, inputStream: InputStream): String {
        val key = "uploads/${UUID.randomUUID()}-${StorageKeys.sanitizeFilename(filename)}"
        return uploadAt(key, contentType, inputStream)
    }

    override fun uploadAt(key: String, contentType: String, inputStream: InputStream): String {
        val safeKey = StorageKeys.requireSafeKey(key)
        val target = resolve(safeKey)
        return try {
            Files.createDirectories(target.parent)
            val temp = Files.createTempFile(target.parent, ".upload-", ".tmp")
            inputStream.use { input -> Files.copy(input, temp, StandardCopyOption.REPLACE_EXISTING) }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            safeKey
        } catch (e: Exception) {
            throw StorageException("Could not store file in local storage", e)
        }
    }

    override fun download(key: String): InputStream? {
        val file = resolveOrNull(key) ?: return null
        if (!Files.isRegularFile(file)) return null
        return try { FileInputStream(file.toFile()) } catch (e: Exception) { null }
    }

    override fun signedUrl(key: String, ttlSeconds: Int): String? = null

    override fun delete(key: String): Boolean {
        val file = resolveOrNull(key) ?: return false
        return try {
            val deleted = Files.deleteIfExists(file)
            if (deleted) {
                // Remove empty tenant subdirectories (never the base directory).
                var parent = file.parent
                while (parent != null && parent != baseDir && parent.startsWith(baseDir)) {
                    val empty = Files.list(parent).use { it.findAny().isEmpty }
                    if (!empty) break
                    Files.deleteIfExists(parent)
                    parent = parent.parent
                }
            }
            deleted
        } catch (e: Exception) {
            log.warn("Local storage delete failed for key={}: {}", key, e.javaClass.simpleName)
            false
        }
    }

    override fun metadata(key: String): StorageMetadata? {
        val file = resolveOrNull(key) ?: return null
        if (!Files.isRegularFile(file)) return null
        return try {
            val size = Files.size(file)
            val contentType = Files.probeContentType(file)
            val lastModified = Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis())
            StorageMetadata(
                key = key,
                size = size,
                contentType = contentType,
                etag = sha256(file),
                lastModified = lastModified,
            )
        } catch (e: Exception) {
            null
        }
    }

    override fun exists(key: String): Boolean {
        val file = resolveOrNull(key) ?: return false
        return Files.isRegularFile(file)
    }

    override fun list(prefix: String): List<StorageMetadata> {
        if (!Files.isDirectory(baseDir)) return emptyList()
        val cleanPrefix = prefix.trimStart('/')
        return try {
            Files.walk(baseDir).use { stream ->
                stream.filter { Files.isRegularFile(it) }
                    .map { baseDir.relativize(it).toString().replace(File.separatorChar, '/') }
                    .filter { it.startsWith(cleanPrefix) }
                    .toList()
            }.mapNotNull { metadata(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun resolve(safeKey: String): Path = baseDir.resolve(safeKey).normalize().also { path ->
        if (!path.startsWith(baseDir)) throw IllegalArgumentException("Storage key escapes base directory")
    }

    private fun resolveOrNull(key: String): Path? = try {
        val safeKey = StorageKeys.requireSafeKey(key)
        resolve(safeKey)
    } catch (e: Exception) {
        null
    }

    private fun sha256(file: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
