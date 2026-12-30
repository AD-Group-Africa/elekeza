package com.elekeza.backend.common

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.URLDecoder

/**
 * R2/S3-compatible adapter tests against a local S3-compatible HTTP stub
 * (path-style PUT/GET/HEAD/DELETE/ListObjectsV2). These verify signing,
 * key generation, private uploads, downloads, metadata, deletion, listing,
 * presigned URLs and fail-closed error handling WITHOUT touching Cloudflare.
 */
class CloudflareR2ProviderTest {

    private lateinit var server: HttpServer
    private var port: Int = 0
    private val stored = linkedMapOf<String, Pair<ByteArray, String>>()
    @Volatile private var failAll = false

    private fun startServer() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            try {
                handle(exchange)
            } catch (e: Exception) {
                respond(exchange, 500, "<Error><Code>InternalError</Code><Message>${e.message}</Message></Error>".toByteArray(), "application/xml")
            }
        }
        server.start()
        port = server.address.port
    }

    private fun handle(exchange: HttpExchange) {
        val method = exchange.requestMethod.uppercase()
        val path = exchange.requestURI.path.removePrefix("/test-bucket/").removePrefix("/test-bucket")
        val key = URLDecoder.decode(path, "UTF-8").trimStart('/')
        if (failAll) {
            respond(exchange, 500, "<Error><Code>InternalError</Code><Message>Failure</Message></Error>".toByteArray(), "application/xml")
            return
        }
        when {
            method == "POST" || (method == "GET" && exchange.requestURI.query?.contains("list-type=2") == true) -> {
                val query = exchange.requestURI.rawQuery ?: ""
                val prefix = query.split("&").firstOrNull { it.startsWith("prefix=") }
                    ?.substringAfter("prefix=")?.let { URLDecoder.decode(it, "UTF-8") } ?: ""
                val contents = stored.filterKeys { it.startsWith(prefix) }.entries.joinToString("") { (k, v) ->
                    "<Contents><Key>${escapeXml(k)}</Key><LastModified>2026-01-01T00:00:00.000Z</LastModified>\" + \"<ETag>\"etag-${v.first.size}\"</ETag><Size>${v.first.size}</Size><StorageClass>STANDARD</StorageClass></Contents>"
                }.replace("\" + \"", "")
                val xml = """<?xml version="1.0" encoding="UTF-8"?>""" +
                    """<ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">""" +
                    "<Name>test-bucket</Name><Prefix>${escapeXml(prefix)}</Prefix>" +
                    "<KeyCount>${stored.keys.count { it.startsWith(prefix) }}</KeyCount><MaxKeys>1000</MaxKeys><IsTruncated>false</IsTruncated>" +
                    contents + "</ListBucketResult>"
                respond(exchange, 200, xml.toByteArray(), "application/xml")
            }
            method == "PUT" -> {
                val bytes = decodeAwsChunked(exchange, exchange.requestBody.readBytes())
                assertThat(exchange.requestHeaders.getFirst("Authorization")).startsWith("AWS4-HMAC-SHA256")
                assertThat(exchange.requestHeaders.getFirst("x-amz-acl")).isNull()
                stored[key] = bytes to (exchange.requestHeaders.getFirst("Content-Type") ?: "application/octet-stream")
                val md5 = java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
                exchange.responseHeaders.add("ETag", "\"$md5\"")
                listOf("x-amz-checksum-crc32", "x-amz-checksum-crc32c", "x-amz-checksum-sha1", "x-amz-checksum-sha256").forEach { h ->
                    exchange.requestHeaders.getFirst(h)?.let { exchange.responseHeaders.add(h, it) }
                }
                exchange.sendResponseHeaders(200, -1)
                exchange.close()
            }
            method == "GET" -> {
                val obj = stored[key]
                if (obj == null) {
                    respond(exchange, 404, "<Error><Code>NoSuchKey</Code><Message>Not found</Message></Error>".toByteArray(), "application/xml")
                } else {
                    val md5 = java.security.MessageDigest.getInstance("MD5").digest(obj.first).joinToString("") { "%02x".format(it) }
                    exchange.responseHeaders.add("Content-Type", obj.second)
                    exchange.responseHeaders.add("ETag", "\"$md5\"")
                    respond(exchange, 200, obj.first, obj.second)
                }
            }
            method == "HEAD" -> {
                val obj = stored[key]
                if (obj == null) {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                } else {
                    val md5 = java.security.MessageDigest.getInstance("MD5").digest(obj.first).joinToString("") { "%02x".format(it) }
                    exchange.responseHeaders.add("Content-Type", obj.second)
                    exchange.responseHeaders.add("ETag", "\"$md5\"")
                    exchange.responseHeaders.add("Last-Modified", "Thu, 01 Jan 2026 00:00:00 GMT")
                    exchange.responseHeaders.add("Content-Length", obj.first.size.toString())
                    exchange.sendResponseHeaders(200, -1)
                    exchange.close()
                }
            }
            method == "DELETE" -> {
                stored.remove(key)
                exchange.sendResponseHeaders(204, -1)
                exchange.close()
            }
            else -> respond(exchange, 400, "<Error><Code>BadRequest</Code></Error>".toByteArray(), "application/xml")
        }
    }

    private fun respond(exchange: HttpExchange, status: Int, body: ByteArray, contentType: String) {
        exchange.responseHeaders.add("Content-Type", contentType)
        exchange.responseHeaders.add("x-amz-request-id", "test-request")
        exchange.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) exchange.responseBody.use { it.write(body) }
        exchange.close()
    }

    /** The AWS SDK signs streaming uploads with aws-chunked framing; decode it for storage. */
    private fun decodeAwsChunked(exchange: HttpExchange, raw: ByteArray): ByteArray {
        val sha = exchange.requestHeaders.getFirst("x-amz-content-sha256") ?: ""
        val encoding = exchange.requestHeaders.getFirst("Content-Encoding") ?: ""
        if (!sha.startsWith("STREAMING-") && !encoding.contains("aws-chunked")) return raw
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < raw.size) {
            var lineEnd = i
            while (lineEnd + 1 < raw.size && !(raw[lineEnd] == 13.toByte() && raw[lineEnd + 1] == 10.toByte())) lineEnd++
            if (lineEnd + 1 >= raw.size) break
            val header = String(raw, i, lineEnd - i, Charsets.US_ASCII)
            val size = header.substringBefore(';').trim().toIntOrNull(16) ?: break
            i = lineEnd + 2
            if (size == 0) break
            val n = minOf(size, raw.size - i)
            out.write(raw, i, n)
            i += n
            if (i + 1 < raw.size && raw[i] == 13.toByte() && raw[i + 1] == 10.toByte()) i += 2
        }
        return out.toByteArray()
    }

    private fun escapeXml(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    @BeforeEach
    fun setUp() {
        stored.clear()
        failAll = false
        startServer()
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
    }

    private fun provider(): CloudflareR2Provider = CloudflareR2Provider.configured(
        bucketName = "test-bucket",
        endpoint = "http://127.0.0.1:$port",
        region = "us-east-1",
        accessKeyId = "test-access-key",
        secretAccessKey = "test-secret-key",
    )

    @Test
    fun `upload download metadata exists list and delete round trip`() {
        provider().use { r2 ->
            val key = "institutions/4/content/uuid-lesson.txt"
            val saved = r2.uploadAt(key, "text/plain", ByteArrayInputStream("r2 content".toByteArray()))
            assertThat(saved).isEqualTo(key)
            assertThat(r2.exists(key)).isTrue()

            val downloaded = r2.download(key)!!.use { it.readBytes() }
            assertThat(String(downloaded)).isEqualTo("r2 content")

            val meta = r2.metadata(key)!!
            assertThat(meta.size).isEqualTo(10L)
            assertThat(meta.contentType).isEqualTo("text/plain")
            assertThat(meta.etag).isNotBlank()

            assertThat(r2.list("institutions/4/").map { it.key }).containsExactly(key)
            assertThat(r2.list("institutions/9/")).isEmpty()

            assertThat(r2.delete(key)).isTrue()
            assertThat(r2.exists(key)).isFalse()
            assertThat(r2.download(key)).isNull()
        }
    }

    @Test
    fun `upload keys are sanitized and private`() {
        provider().use { r2 ->
            val key = r2.upload("../../my lesson.pdf", "application/pdf", ByteArrayInputStream("%PDF-1.4".toByteArray()))
            assertThat(key).startsWith("uploads/")
            assertThat(key.split("/")).noneMatch { it == ".." || it == "." }
            assertThat(key).doesNotContain("\\")
            assertThat(key).endsWith("my-lesson.pdf")
            assertThat(r2.exists(key)).isTrue()
        }
    }

    @Test
    fun `signed URLs are short-lived and signed`() {
        provider().use { r2 ->
            val url = r2.signedUrl("institutions/4/content/file.pdf", 120)!!
            assertThat(url).contains("X-Amz-Signature=")
            assertThat(url).contains("X-Amz-Expires=120")
            assertThat(url).doesNotContain("public")
        }
    }

    @Test
    fun `provider errors fail closed`() {
        provider().use { r2 ->
            failAll = true
            assertThatThrownBy {
                r2.uploadAt("institutions/4/content/x.txt", "text/plain", ByteArrayInputStream("x".toByteArray()))
            }.isInstanceOf(StorageException::class.java)
            assertThatThrownBy { r2.download("institutions/4/content/x.txt") }
                .isInstanceOf(StorageException::class.java)
        }
    }

    @Test
    fun `unconfigured adapter fails closed instead of faking success`() {
        val unconfigured = CloudflareR2Provider.unconfigured()
        assertThatThrownBy {
            unconfigured.uploadAt("institutions/1/content/x.txt", "text/plain", ByteArrayInputStream("x".toByteArray()))
        }.isInstanceOf(StorageException::class.java)
        assertThatThrownBy { unconfigured.download("key") }.isInstanceOf(StorageException::class.java)
        assertThatThrownBy { unconfigured.signedUrl("key", 60) }.isInstanceOf(StorageException::class.java)
        assertThatThrownBy { unconfigured.delete("key") }.isInstanceOf(StorageException::class.java)
        assertThatThrownBy { unconfigured.metadata("key") }.isInstanceOf(StorageException::class.java)
        assertThatThrownBy { unconfigured.list("prefix/") }.isInstanceOf(StorageException::class.java)
    }

    @Test
    fun `unsafe keys are rejected`() {
        provider().use { r2 ->
            assertThatThrownBy {
                r2.uploadAt("../escape.txt", "text/plain", ByteArrayInputStream("x".toByteArray()))
            }.isInstanceOf(IllegalArgumentException::class.java)
        }
    }
}
