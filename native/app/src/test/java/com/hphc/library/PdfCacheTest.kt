package com.hphc.library

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfCacheTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun bundledPdfsPassTheCacheCheck() {
        val root = File("src/main/assets/books")
        for (name in listOf("mother-of-peace.pdf", "way-of-tradition-vol1.pdf")) {
            assertTrue(name, Data.looksLikeCompletePdf(File(root, name)))
        }
    }

    @Test fun interruptedOrNonPdfDownloadDoesNotPassTheCacheCheck() {
        val file = files.newFile()
        file.writeText("%PDF-1.7\n1 0 obj\n")
        assertFalse(Data.looksLikeCompletePdf(file))
        file.writeText("<html>Temporarily unavailable</html>")
        assertFalse(Data.looksLikeCompletePdf(file))
    }
}
