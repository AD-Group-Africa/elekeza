package com.elekeza.backend.content

import com.elekeza.backend.common.ai.AiClient
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.multipart.MultipartFile
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * Extracts plain text from supported upload formats so file-based content can
 * flow through the same AI adaptation pipeline as pasted text. Unsupported or
 * unreadable files return null — the upload still succeeds, it simply cannot
 * be adapted until the file is re-uploaded in a supported format.
 */
@Component
class TextExtractor(private val aiClient: AiClient) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun extract(file: MultipartFile, extension: String): String? = try {
        when (extension.lowercase()) {
            "txt" -> file.inputStream.bufferedReader().use { it.readText() }
            "pdf" -> extractPdf(file)
            "docx" -> extractDocx(file)
            "doc" -> extractDoc(file)
            else -> null
        }?.trim()?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        log.warn("Text extraction failed for {}: {}", file.originalFilename, e.message)
        null
    }

    companion object {
        /** Reading a page takes a few seconds and the teacher is waiting. */
        const val MAX_SCANNED_PAGES = 20
        private const val SCAN_DPI = 200f
    }

    private fun extractPdf(file: MultipartFile): String? {
        val doc = org.apache.pdfbox.Loader.loadPDF(file.bytes)
        return doc.use { pdf -> org.apache.pdfbox.text.PDFTextStripper().getText(pdf).ifBlank { readScan(pdf) } }
    }

    /** A PDF with no text is a scan. All pages or none: a lesson with a page missing would look complete. */
    private fun readScan(pdf: PDDocument): String? {
        if (pdf.numberOfPages > MAX_SCANNED_PAGES) return null
        val renderer = PDFRenderer(pdf)
        val pages = (0 until pdf.numberOfPages).map { index ->
            val png = ByteArrayOutputStream()
            ImageIO.write(renderer.renderImageWithDPI(index, SCAN_DPI, ImageType.GRAY), "png", png)
            aiClient.readImage(png.toByteArray(), "image/png") ?: return null
        }
        return pages.filter { it.isNotBlank() }.joinToString("\n\n")
    }

    private fun extractDocx(file: MultipartFile): String {
        val doc = org.apache.poi.xwpf.usermodel.XWPFDocument(file.inputStream)
        return org.apache.poi.xwpf.extractor.XWPFWordExtractor(doc).use { it.text }
    }

    private fun extractDoc(file: MultipartFile): String {
        val doc = org.apache.poi.hwpf.HWPFDocument(file.inputStream)
        return org.apache.poi.hwpf.extractor.WordExtractor(doc).use { it.text }
    }
}
