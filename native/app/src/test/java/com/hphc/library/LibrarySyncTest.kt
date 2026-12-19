package com.hphc.library

import org.junit.Assert.*
import org.junit.Test

class LibrarySyncTest {
    private val books = listOf("e", "c", "a", "d", "b").map { Book(it, it, "", "") }

    @Test fun limitsBatchesAndWrapsAfterLastAttempt() {
        assertEquals(listOf("a","b","c"), LibrarySync.nextBooks(books, null).map { it.id })
        assertEquals(listOf("d","e","a"), LibrarySync.nextBooks(books, "c").map { it.id })
        assertEquals(listOf("a","b","c"), LibrarySync.nextBooks(books, "e").map { it.id })
    }

    @Test fun snapshotsAcceptOnlyWellFormedOptionalDigests() {
        fun payload(hash: String) = """{"version":1,"revision":2,"songs":[],"books":[{"id":"test-book","title":"Book","url":"content/books/Book.pdf","sha256":"$hash"}]}""".toByteArray()
        val hash = "a".repeat(64)
        assertEquals(hash, ContentUpdates.parse(payload(hash)).books.single().pdfSha256)
        assertTrue(runCatching { ContentUpdates.parse(payload("invalid")) }.isFailure)
    }
}
