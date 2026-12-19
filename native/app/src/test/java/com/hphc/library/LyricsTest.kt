package com.hphc.library

import org.junit.Assert.*
import org.junit.Test

class LyricsTest {
    @Test fun repeatsAfterEveryVerseIncludingTheLast() {
        val blocks = lyricBlocks("One\n\nChorus:\n\nOur song\n\nTwo\n\nThree")
        assertEquals(listOf("One","Our song","Two","Our song","Three","Our song"), blocks.map { it.text })
        assertEquals(listOf(1,null,2,null,3,null), blocks.map { it.number })
    }
    @Test fun noChorusMeansNoInventedLines() {
        val blocks = lyricBlocks("One\n\nTwo with the word chorus: in the middle.")
        assertEquals(2, blocks.size)
        assertFalse(blocks.any { it.chorus })
    }
    @Test fun usesTheFirstMarkedChorusEvenIfWrittenAtTheEnd() {
        val blocks = lyricBlocks("One\r\n\r\nTwo\r\n\r\n[Chorus]\r\nSing together")
        assertEquals(listOf("One","Sing together","Two","Sing together"), blocks.map { it.text })
    }
    @Test fun respectsExplicitVariantsAndDoesNotDuplicateThem() {
        val blocks = lyricBlocks("One\n\nChorus: A\n\nTwo\n\nRefrain: B\n\nThree")
        assertEquals(listOf("One","A","Two","B","Three","B"), blocks.map { it.text })
    }
    @Test fun keepsPlainTextChordColumnsWhenSplittingVerses() {
        val chart = "   C\tG/B\n   Sing together\n\nOther verse"
        val (first, second) = lyricBlocks(chart)
        assertTrue(isPlainTextChordChart(first.text))
        assertEquals("   C    G/B\n   Sing together", expandChordTabs(first.text))
        assertFalse(isPlainTextChordChart(second.text))
    }
    @Test fun keepsChordIndentationAfterChorusMarker() {
        val blocks = lyricBlocks("First verse\n\nChorus:\n    D   A\nSing along")
        assertTrue(blocks.last().chorus)
        assertEquals("    D   A\nSing along", blocks.last().text)
    }
    @Test fun ordinaryLyricTextDoesNotBecomeMonospace() {
        assertFalse(isPlainTextChordChart("A\nSong about our home"))
        assertFalse(isPlainTextChordChart("Father of life\nBless our home"))
    }
}
