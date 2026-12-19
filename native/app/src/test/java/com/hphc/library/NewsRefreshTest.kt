package com.hphc.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsRefreshTest {
    private fun time(value: String) = requireNotNull(Data.newsTimestampMillis(value))

    @Test fun weekStartsSaturdayAtSevenPmNigeriaTime() {
        val thisWeek = time("2026-12-19T19:00:00+01:00")
        val nextWeek = time("2026-12-26T18:00:00Z")
        assertEquals(thisWeek, NewsWeek.nextSlot(thisWeek - 1))
        assertEquals(thisWeek, NewsWeek.latestSlot(thisWeek))
        assertEquals(nextWeek, NewsWeek.nextSlot(thisWeek))
        assertEquals(thisWeek, NewsWeek.latestSlot(time("2026-12-23T04:03:00.125Z")))
        assertFalse(NewsWeek.isFresh(thisWeek, thisWeek - 1))
    }

    @Test fun healthyButUnchangedFeedDoesNotLockTheRestOfTheWeek() {
        val slot = time("2026-12-19T18:00:00Z")
        val fridayEdition = time("2026-12-18T10:00:00Z")
        val priorEdition = time("2026-12-12T09:00:00Z")
        assertTrue(NewsWeek.editionMatchesSlot(slot, fridayEdition))
        assertFalse(NewsWeek.editionMatchesSlot(slot, priorEdition))
        assertTrue(NewsWeek.shouldRetryJob(slot + 2L * 60 * 60 * 1000, slot))
        assertFalse(NewsWeek.shouldRetryJob(slot + 31L * 60 * 60 * 1000, slot))
        assertTrue(NewsWeek.recentlyTried(slot + 60 * 1000, slot, failed = false))
        assertFalse(NewsWeek.recentlyTried(slot + 6L * 60 * 60 * 1000, slot, failed = false))
    }

    @Test fun feedParserKeepsOnlyEnglishEditionsAndRejectsDocumentType() {
        val atom = """
            <feed xmlns="http://www.w3.org/2005/Atom"
                xmlns:yt="http://www.youtube.com/xml/schemas/2015"
                xmlns:media="http://search.yahoo.com/mrss/">
              <entry><title>HJ Global News (12.12.2026)</title><yt:videoId>0uSYzE7hGjc</yt:videoId>
                <published>2026-12-12T00:15:12+00:00</published>
                <media:group><media:community><media:statistics views="33"/></media:community></media:group>
              </entry>
              <entry><title>HJ Global News Español (12.12.2026)</title><yt:videoId>bDWJ2Rrjbfo</yt:videoId>
                <published>2026-12-12T00:15:12+00:00</published>
              </entry>
            </feed>
        """.trimIndent()
        val edition = Data.parseOfficialNews(atom)?.singleOrNull()
        assertEquals("0uSYzE7hGjc", edition?.id)
        assertEquals(33L, edition?.views)
        assertNull(Data.parseOfficialNews("<!DOCTYPE feed>\n" + atom))
    }
}
