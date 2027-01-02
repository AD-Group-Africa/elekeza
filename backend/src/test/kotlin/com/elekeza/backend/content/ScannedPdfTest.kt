package com.elekeza.backend.content

import com.elekeza.backend.testutil.FakeAiClient
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockMultipartFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** A scanned PDF holds pictures of pages, so its text has to be read from them. */
class ScannedPdfTest {

    private fun scan(pages: Int): MockMultipartFile {
        val out = ByteArrayOutputStream()
        PDDocument().use { doc -> repeat(pages) { doc.addPage(PDPage()) }; doc.save(out) }
        return MockMultipartFile("file", "scan.pdf", "application/pdf", out.toByteArray())
    }

    @Test
    fun `every page is read in order as a picture`() {
        val texts = ArrayDeque(listOf("Page one.", "", "Page three."))
        val ai = FakeAiClient(page = { image ->
            assertThat(ImageIO.read(ByteArrayInputStream(image)).width).isGreaterThan(1000)
            texts.removeFirst()
        })
        assertThat(TextExtractor(ai).extract(scan(3), "pdf")).isEqualTo("Page one.\n\nPage three.")
    }

    @Test
    fun `an unreadable page or too long a scan gives no text`() {
        val texts = ArrayDeque(listOf("Page one.", null))
        assertThat(TextExtractor(FakeAiClient(page = { texts.removeFirst() })).extract(scan(2), "pdf")).isNull()

        var read = 0
        val ai = FakeAiClient(page = { read++; "text" })
        assertThat(TextExtractor(ai).extract(scan(TextExtractor.MAX_SCANNED_PAGES + 1), "pdf")).isNull()
        assertThat(read).isZero()
    }
}
