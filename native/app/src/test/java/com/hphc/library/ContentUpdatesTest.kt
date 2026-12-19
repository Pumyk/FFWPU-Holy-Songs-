package com.hphc.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentUpdatesTest {
    private fun parse(s: String) = ContentUpdates.parse(s.toByteArray())
    @Test fun parsesLegacyAndNewRevisions() {
        assertEquals(1L, parse("""{"version":1,"songs":[],"books":[]}""").revision)
        val update = parse("""{"version":1,"revision":2,"songs":[{"id":"greeting","title":"Greeting","lyrics":"A corrected line"}],"books":[{"id":"extra-book","title":"New book","url":"content/books/new-book.pdf"}]}""")
        assertEquals(2L, update.revision)
        assertEquals("A corrected line", update.songs.single().lyrics)
        assertTrue(update.books.single().remoteUrl.orEmpty().endsWith("content/books/new-book.pdf"))
    }
    @Test fun rejectsInvalidRevisionsAndPayloads() {
        for (s in listOf(
            """{"version":2,"songs":[],"books":[]}""",
            """{"version":1,"revision":0,"songs":[],"books":[]}""",
            """{"version":1,"songs":[],"books":[]} trailing""",
            """{"version":1,"songs":[],"books":[{"id":"x","title":"X","url":"https://elsewhere.invalid/book.pdf"}]}""",
            """{"version":1,"songs":[],"books":[{"id":"x","title":"X","url":"content/books/../book.pdf"}]}""",
            """{"version":1,"songs":[],"books":[{"id":"mother-of-peace","title":"X","url":"content/books/book.pdf"}]}""",
            """{"version":1,"songs":[{"id":"x","title":"A","lyrics":"1"},{"id":"x","title":"B","lyrics":"2"}],"books":[]}""",
        )) assertTrue(runCatching { parse(s) }.isFailure)
    }
}
