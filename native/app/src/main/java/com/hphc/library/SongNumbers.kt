package com.hphc.library

internal fun hymnNumberKey(value: String): String = value.trim().removePrefix("#")
    .filterNot(Char::isWhitespace).lowercase()

internal fun findNumberedSongs(songs: List<Song>, input: String): List<Song> {
    val query = hymnNumberKey(input)
    if (query.isEmpty()) return emptyList()
    return orderedSongs(songs).filter { song ->
        song.number?.let { hymnNumberKey(it).startsWith(query) } == true
    }.sortedBy { hymnNumberKey(it.number.orEmpty()) != query }
}

internal fun hymnSuffixes(songs: List<Song>, input: String): List<String> {
    val query = hymnNumberKey(input)
    if (query.isEmpty() || !query.all(Char::isDigit)) return emptyList()
    return songs.mapNotNull { it.number?.let(::hymnNumberKey) }
        .filter { it.startsWith(query) && it.getOrNull(query.length)?.isLetter() == true }
        .distinct().sorted().take(4)
}
