package com.hphc.library

data class LyricBlock(val number: Int?, val text: String, val chorus: Boolean)

private val chorusMarker = Regex(
    """^[ \t]*(?:\[(?:chorus|refrain)]|(?:chorus|refrain)[ \t]*:)[ \t]*(?:\n[ \t]*(?=\n))*\n?""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
)
private val stanzaBreak = Regex("\n[ \t]*\n+")

fun lyricBlocks(lyrics: String): List<LyricBlock> {
    val lines = lyrics.replace("\r\n", "\n").replace('\r', '\n')
    val normal = chorusMarker.replace(lines, "\n\n[CHORUS]\n")
    var verses = 0
    val parsed = normal.split(stanzaBreak).mapNotNull { raw ->
        val stanza = raw.trim('\n', '\r')
        if (stanza.isBlank()) return@mapNotNull null
        val chorus = stanza.startsWith("[CHORUS]")
        val body = stanza.removePrefix("[CHORUS]").trim('\n', '\r')
        val text = if (isPlainTextChordChart(body)) body.trimEnd() else body.trim()
        if (text.isEmpty()) return@mapNotNull null
        LyricBlock(if (chorus) null else ++verses, text, chorus)
    }
    var active = parsed.firstOrNull { it.chorus } ?: return parsed
    return buildList {
        parsed.forEachIndexed { index, block ->
            if (block.chorus) active = block
            // Explicit choruses are kept and aren't inserted a second time.
            add(block)
            if (!block.chorus && parsed.getOrNull(index + 1)?.chorus != true) add(active)
        }
    }
}

// Chord rows sit above lyric rows. Require visual spacing, or a clearly
// musical symbol, so ordinary lyric lines such as "A" stay proportional.
private val chordToken = Regex("""[A-G](?:#|b)?(?:(?:maj|min|sus|add|dim|aug|m|M|°|ø)?[0-9]{0,2})?(?:/[A-G](?:#|b)?)?""")
private val chordSeparator = Regex("[ \t]+")
private fun looksLikeChordRow(raw: String): Boolean {
    val text = raw.trim()
    val tokens = text.split(chordSeparator)
    return tokens.all(chordToken::matches) &&
        (tokens.size > 1 || (text.length > 1 && (raw.startsWith(' ') || raw.startsWith('\t'))))
}

internal fun isPlainTextChordChart(lyrics: String): Boolean = lyrics.lines().zipWithNext().any { (row, next) ->
    looksLikeChordRow(row) && next.isNotBlank() && !looksLikeChordRow(next) && next.any(Char::isLetter)
}

internal fun expandChordTabs(lyrics: String): String = lyrics.lines().joinToString("\n") { line ->
    buildString {
        line.forEach { if (it == '\t') repeat(4 - length % 4) { append(' ') } else append(it) }
    }
}
