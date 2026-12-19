package com.hphc.library

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Song(
    val id: String,
    val title: String,
    val number: String?,
    val lyrics: String,
    val artist: String?,
    val album: String?,
    val category: String?,
)

data class PledgeVerse(val number: String, val text: String)

/**
 * Pin the anthem, then sort numbered hymns in book order, then other extras.
 */
const val ANTHEM_ID = "new-cheon-il-guk-anthem"

fun orderedSongs(songs: List<Song>): List<Song> {
    fun rank(song: Song): Int =
        song.number?.takeWhile { it.isDigit() }?.toIntOrNull() ?: Int.MAX_VALUE
    return songs.sortedWith(
        compareBy<Song> { it.id != ANTHEM_ID }.thenBy { rank(it) }.thenBy { it.number ?: "~" }.thenBy { it.title }
    )
}

/** A book on the shelf: bundled (asset != null) or remote (remoteUrl != null). */
data class Book(
    val id: String,
    val title: String,
    val author: String,
    val note: String,
    val asset: String? = null,
    val remoteUrl: String? = null,
    val textAsset: String? = null,
    val pdfSha256: String? = null,
) {
    val remote: Boolean get() = remoteUrl != null

    /** True for books that open as a structured chapter reader, not a PDF. */
    val structured: Boolean get() = textAsset != null
}

data class NewsItem(val title: String, val id: String, val date: String, val views: Long)

object Data {
    private const val BASE_RAW =
        "https://raw.githubusercontent.com/Pumyk/FFWPU-Holy-Songs-/main/"
    private const val NEWS_URL = BASE_RAW + "public/news.json"

    fun readAsset(ctx: Context, path: String): String =
        ctx.assets.open(path).bufferedReader().use { it.readText() }

    fun httpGet(url: String): String? = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 12000
        conn.setRequestProperty("User-Agent", "HPHCLibrary")
        try {
            if (conn.responseCode == 200) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    private fun JSONObject.textOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key)
        return if (v.isBlank() || v == "null") null else v
    }

    fun bundledSongs(ctx: Context): List<Song> = parseSongs(JSONArray(readAsset(ctx, "songs.json")))

    fun parseSongs(arr: JSONArray): List<Song> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title")
            val lyrics = o.optString("lyrics")
            if (title.isBlank() || lyrics.isBlank()) continue
            add(
                Song(
                    id = o.optString("id", title.lowercase().replace(' ', '-')),
                    title = title,
                    number = o.textOrNull("number"),
                    lyrics = lyrics,
                    artist = o.textOrNull("artist"),
                    album = o.textOrNull("album"),
                    category = o.textOrNull("category"),
                )
            )
        }
    }

    fun mergedSongs(bundled: List<Song>, remote: List<Song>): List<Song> {
        if (remote.isEmpty()) return bundled
        val remoteIds = remote.map { it.id }.toSet()
        val local = bundled.filter { it.id !in remoteIds }
        return local + remote
    }

    fun bundledPledge(ctx: Context): List<PledgeVerse> {
        val arr = JSONArray(readAsset(ctx, "pledge.json"))
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(PledgeVerse(o.optString("number"), o.optString("text")))
            }
        }
    }

    /** Books bundled with the app (offline from first launch). */
    val bundledBooks = listOf(
        Book(
            id = "mother-of-peace",
            title = "Mother of Peace",
            author = "Dr. Hak Ja Han Moon",
            note = "Memoir · 369 pages",
            asset = "books/mother-of-peace.pdf",
        ),
        Book(
            id = "way-of-tradition",
            title = "The Way of Tradition, Vol. I",
            author = "Rev. Sun Myung Moon",
            note = "Selected passages · 315 pages",
            asset = "books/way-of-tradition-vol1.pdf",
        ),
        Book(
            id = "exposition",
            title = "Exposition of the Divine Principle",
            author = "Hyo Won Eu",
            note = "17 chapters · searchable text",
            textAsset = "books/exposition.json",
        ),
    )

    internal const val MAX_PDF_BYTES = 32L * 1024 * 1024
    private val pdfLocks = Array(32) { Any() }

    internal fun cachedRemotePdf(ctx: Context, book: Book): File? {
        val file = remotePdfTarget(ctx, book) ?: return null
        return file.takeIf { it.isFile && runCatching { looksLikeCompletePdf(it) }.getOrDefault(false) }
    }

    private fun remotePdfTarget(ctx: Context, book: Book): File? {
        val remote = book.remoteUrl ?: return null
        val version = java.security.MessageDigest.getInstance("SHA-256").digest(
            (if (book.pdfSha256 == null) remote else remote + "#" + book.pdfSha256).toByteArray(Charsets.UTF_8),
        ).take(12).joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(File(ctx.filesDir, "books"), android.net.Uri.encode(book.id) + "-" + version + ".pdf")
    }

    /** One on-disk PDF shared by the reader and unmetered background sync. */
    fun pdfFile(
        ctx: Context,
        book: Book,
        network: android.net.Network? = null,
        stillAllowed: (() -> Boolean)? = null,
    ): File? {
        val remote = book.remoteUrl
        if (remote == null) {
            val asset = book.asset ?: return null
            val out = File(ctx.cacheDir, asset.replace('/', '_'))
            if (!out.exists() || out.length() == 0L) {
                ctx.assets.open(asset).use { input -> out.outputStream().use { input.copyTo(it) } }
            }
            return out
        }
        val out = remotePdfTarget(ctx, book) ?: return null
        val lock = pdfLocks[(out.name.hashCode() and Int.MAX_VALUE) % pdfLocks.size]
        return synchronized(lock) {
            cachedRemotePdf(ctx, book) ?: downloadPdf(out, remote, network, stillAllowed, book.pdfSha256)
        }
    }

    private fun downloadPdf(
        out: File,
        remote: String,
        network: android.net.Network?,
        stillAllowed: (() -> Boolean)?,
        expectedHash: String?,
    ): File? {
        return try {
        if (stillAllowed?.invoke() == false) return null
        val dir = out.parentFile ?: return null
        dir.mkdirs()
        val url = URL(remote)
        val conn = (network?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 10000
        conn.readTimeout = if (stillAllowed == null) 60000 else 12000
        conn.setRequestProperty("User-Agent", "HPHCLibrary")
        try {
            if (conn.responseCode != 200 || conn.contentLengthLong > MAX_PDF_BYTES) return null
            val part = File.createTempFile("download-", ".part", dir)
            try {
                val digest = expectedHash?.let { java.security.MessageDigest.getInstance("SHA-256") }
                val size = conn.inputStream.use { input ->
                    part.outputStream().use { output ->
                        var used = 0L
                        var nextCheck = 0L
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            if (used >= nextCheck) {
                                if (stillAllowed?.invoke() == false) return null
                                nextCheck = used + 512 * 1024
                            }
                            val count = input.read(buffer)
                            if (count < 0) break
                            used += count
                            if (used > MAX_PDF_BYTES) return null
                            digest?.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                        used
                    }
                }
                if (stillAllowed?.invoke() == false) return null
                val expected = conn.contentLengthLong
                if (expected >= 0 && expected != size) return null
                if (!looksLikeCompletePdf(part)) return null
                if (expectedHash != null) {
                    val actual = digest?.digest()?.joinToString("") { "%02x".format(it.toInt() and 255) }
                    if (actual != expectedHash) return null
                }
                if (part.renameTo(out)) out else null
            } finally {
                part.delete()
            }
        } finally {
            conn.disconnect()
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    }

    internal fun looksLikeCompletePdf(file: File): Boolean =
        java.io.RandomAccessFile(file, "r").use { reader ->
            val length = reader.length()
            if (length < 10) return@use false
            val head = ByteArray(minOf(length, 1024L).toInt())
            reader.readFully(head)
            val tail = ByteArray(minOf(length, 4096L).toInt())
            reader.seek(length - tail.size)
            reader.readFully(tail)
            head.toString(Charsets.US_ASCII).contains("%PDF-") &&
                tail.toString(Charsets.US_ASCII).trimEnd().endsWith("%%EOF")
        }

    /** Per-page text for in-book search (bundled books only). */
    fun pageText(ctx: Context, bookId: String): List<String>? = try {
        val arr = JSONArray(readAsset(ctx, "books/$bookId.text.json"))
        List(arr.length()) { arr.optString(it, "") }
    } catch (e: Exception) {
        null
    }

    fun youtubeUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    /** True when the device currently has a usable internet connection. */
    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Cached thumbnail for a news edition. Fetched once while online, then
     * reused so an offline tap still shows a recognisable cover.
     */
    fun thumbFile(ctx: Context, videoId: String): File? {
        if (videoId.isBlank()) return null
        val dir = File(ctx.filesDir, "thumbs").apply { mkdirs() }
        val out = File(dir, "$videoId.jpg")
        if (out.exists() && out.length() > 0) return out
        if (!isOnline(ctx)) return null
        return try {
            val conn = URL("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "HPHCLibrary")
            try {
                if (conn.responseCode != 200) return null
                conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
                out.takeIf { it.length() > 0 }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    fun bundledNews(ctx: Context): Pair<List<NewsItem>, String> =
        decodeNews(readAsset(ctx, "news.json"))?.let { it.items to it.channel }
            ?: (emptyList<NewsItem>() to "HJ PeaceTV")

    // Compatibility until the view switches to the persisted NewsRefresh repository.
    fun remoteNews(): Pair<List<NewsItem>, String>? =
        fetchNewsDigest()?.let { it.items to it.channel }

    internal fun fetchNewsDigest(): NewsDigest? =
        readNewsSource(NEWS_URL)?.let(::decodeNews)?.takeIf { it.items.isNotEmpty() }

    internal fun fetchOfficialNews(): List<NewsItem>? =
        readNewsSource(
            "https://www.youtube.com/feeds/videos.xml?channel_id=UCKBcbApQ73-PJJfF77Dz4EQ",
        )?.let(::parseOfficialNews)?.takeIf { it.isNotEmpty() }

    /** Limit response size; a broken server must not exhaust the app's memory. */
    private fun readNewsSource(url: String): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 9000
        conn.setRequestProperty("Accept", "application/atom+xml, application/json, text/xml")
        try {
            if (conn.responseCode != 200) return null
            conn.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (output.size() + n > 1024 * 1024) return null
                    output.write(buffer, 0, n)
                }
                output.toString("UTF-8")
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    internal data class NewsDigest(
        val items: List<NewsItem>, val channel: String, val updatedAtMillis: Long?,
    )

    internal fun decodeNews(raw: String): NewsDigest? = runCatching {
        val root = JSONObject(raw)
        val channel = root.optJSONObject("channel")?.optString("title")
            .orEmpty().ifBlank { "HJ PeaceTV" }
        val arr = root.optJSONArray("items") ?: JSONArray()
        val items = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val title = o.optString("title")
                val date = o.optString("date")
                if (!isEnglishEdition(title, id) || date.isBlank()) continue
                add(NewsItem(title, id, date, o.optLong("views", 0)))
            }
        }
        val updatedAt = newsTimestampMillis(root.optString("updated"))
        NewsDigest(items, channel, updatedAt)
    }.getOrNull()

    internal fun newsTimestampMillis(value: String): Long? = runCatching {
        // Both sources emit ISO 8601 UTC, optionally with fractions. Keep offset support, too.
        val timestamp = value.replace(Regex("""\.\d+(?=Z|[+-]\d{2}:\d{2}$)"""), "")
        if (!Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:Z|[+-]\d{2}:\d{2})$""").matches(timestamp)) return null
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
            isLenient = false
        }.parse(timestamp)?.time
    }.getOrNull()

    private val newsTitlePattern = Regex(
        """^HJ Global News[\s\d.,()/–—-]+$""", RegexOption.IGNORE_CASE,
    )
    private val newsVideoIdPattern = Regex("[A-Za-z0-9_-]{11}")
    private fun isEnglishEdition(title: String, id: String): Boolean =
        newsVideoIdPattern.matches(id) && newsTitlePattern.matches(title.trim())

    internal fun parseOfficialNews(xml: String): List<NewsItem>? = runCatching {
        // Atom never declares a DTD. Reject it before constructing the document.
        if (xml.contains("<!DOCTYPE", ignoreCase = true)) return null
        val atom = "http://www.w3.org/2005/Atom"
        val yt = "http://www.youtube.com/xml/schemas/2015"
        val media = "http://search.yahoo.com/mrss/"
        val root = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> org.xml.sax.InputSource(java.io.StringReader("")) }
        }.parse(org.xml.sax.InputSource(java.io.StringReader(xml))).documentElement
        if (root.localName != "feed" || root.namespaceURI != atom) return null
        val entries = root.getElementsByTagNameNS(atom, "entry")
        buildList {
            for (i in 0 until entries.length) {
                val entry = entries.item(i) as? org.w3c.dom.Element ?: continue
                fun value(ns: String, tag: String): String =
                    entry.getElementsByTagNameNS(ns, tag).item(0)?.textContent.orEmpty().trim()
                val title = value(atom, "title")
                val id = value(yt, "videoId")
                val date = value(atom, "published")
                if (!isEnglishEdition(title, id) || date.isBlank()) continue
                val stats = entry.getElementsByTagNameNS(media, "statistics").item(0) as? org.w3c.dom.Element
                val views = stats?.getAttribute("views")?.toLongOrNull() ?: 0
                add(NewsItem(title, id, date, views))
            }
        }
    }.getOrNull()

    /** Structured, searchable text book (currently the Divine Principle). */
    fun structuredBook(ctx: Context, asset: String): StructuredBook? = try {
        val root = JSONObject(readAsset(ctx, asset))
        val chapters = root.optJSONArray("chapters") ?: JSONArray()
        val list = buildList {
            for (i in 0 until chapters.length()) {
                val c = chapters.optJSONObject(i) ?: continue
                val blocks = c.optJSONArray("blocks") ?: JSONArray()
                add(
                    Chapter(
                        id = c.optString("id", "ch-$i"),
                        title = c.optString("title", "Chapter ${i + 1}"),
                        blocks = buildList {
                            for (j in 0 until blocks.length()) {
                                val b = blocks.optJSONObject(j) ?: continue
                                val text = b.optString("text").trim()
                                if (text.isNotEmpty()) {
                                    add(DocBlock(b.optString("type", "p"), text))
                                }
                            }
                        },
                    )
                )
            }
        }
        StructuredBook(
            title = root.optString("title", "Exposition of the Divine Principle"),
            author = root.optString("author", ""),
            source = root.optString("source", ""),
            chapters = list,
        )
    } catch (e: Exception) {
        null
    }
}

data class DocBlock(val type: String, val text: String)

data class Chapter(val id: String, val title: String, val blocks: List<DocBlock>) {
    val wordCount: Int get() = blocks.sumOf { it.text.split(' ').size }
}

data class StructuredBook(
    val title: String,
    val author: String,
    val source: String,
    val chapters: List<Chapter>,
)
