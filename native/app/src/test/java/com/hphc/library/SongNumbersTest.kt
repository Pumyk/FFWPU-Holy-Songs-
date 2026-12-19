package com.hphc.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongNumbersTest {
    private fun song(id: String, number: String?) = Song(id, id, number, "words", null, null, null)
    private val songs = listOf(song(ANTHEM_ID, null), song("a", "21a"), song("b", "21b"),
        song("unity", "40"), song("4", "4"))

    @Test fun prioritisesExactNumberAndKeepsPrefixOptions() {
        assertEquals(listOf("4","unity"), findNumberedSongs(songs,"# 4").map { it.id })
        assertEquals(listOf("unity"),findNumberedSongs(songs,"40").map { it.id })
    }

    @Test fun retainsVariantsWithoutGuessingANumber() {
        assertEquals(listOf("21a","21b"), hymnSuffixes(songs,"21"))
        assertEquals(listOf("a"),findNumberedSongs(songs,"21A").map { it.id })
        assertTrue(findNumberedSongs(songs,"").isEmpty())
    }
}
