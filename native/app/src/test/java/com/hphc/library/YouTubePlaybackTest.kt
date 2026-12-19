package com.hphc.library

import org.junit.Assert.*
import org.junit.Test

class YouTubePlaybackTest {
    @Test fun publisherFallbackMatchesOnlyVerifiedEditions() {
        assertEquals("https://www.ipeacetv.com/vod_view/16504", peaceTvEdition("0uSYzE7hGjc"))
        assertEquals("https://www.ipeacetv.com/vod_view/16510", peaceTvEdition("RFPB5VoPg4E"))
        assertNull(peaceTvEdition("bDWJ2Rrjbfo"))
    }

    @Test fun publisherArchiveMatchRequiresExactEnglishDate() {
        val page = """
            <li title="HJ Global News (12.12.2026)"><a href="./vod_view.asp?vId=16504&mId=B04">Earlier</a></li>
            <li title="HJ Global News (12.19.2026)"><a href="./vod_view.asp?vId=16510&amp;mId=B04">Actual</a></li>
            <li title="HJ Global News (12.26.2026)"><a href="https://other.invalid/">Wrong host</a></li>
        """.trimIndent()
        assertEquals("https://www.ipeacetv.com/vod_view/16510", matchPeaceTvEdition("HJ Global News (12.19.2026)", page))
        assertNull(matchPeaceTvEdition("HJ Global News (12.26.2026)", page))
        assertNull(matchPeaceTvEdition("Other edition (12.19.2026)", page))
        val ambiguous = page + page.replace("16510", "16511")
        assertNull(matchPeaceTvEdition("HJ Global News (12.19.2026)", ambiguous))
    }

    @Test fun anthemLeadsTheHymnListEvenWithNoNumber() {
        fun song(id: String, number: String?) = Song(id,id,number,"words",null,null,null)
        val names = orderedSongs(listOf(song("second", "2"), song(ANTHEM_ID,null), song("first","1"))).map { it.id }
        assertEquals(listOf(ANTHEM_ID,"first","second"), names)
    }
}
