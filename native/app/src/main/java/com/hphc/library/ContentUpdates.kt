package com.hphc.library

import android.content.Context
import android.net.Network
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Data only. A library update cannot change the APK, load code, or bring its own host. */
internal object ContentUpdates {
    private const val BASE = "https://raw.githubusercontent.com/Pumyk/FFWPU-Holy-Songs-/main/"
    private const val LIMIT = 2 * 1024 * 1024
    private val idPattern = Regex("[a-z0-9][a-z0-9_-]{0,95}")
    private val pdfPath = Regex("content/books/[A-Za-z0-9][A-Za-z0-9_.-]{0,119}\\.pdf", RegexOption.IGNORE_CASE)

    data class Snapshot(val revision: Long, val songs: List<Song>, val books: List<Book>)
    data class Refresh(val snapshot: Snapshot?, val checked: Boolean, val applied: Boolean)
    private val state = MutableStateFlow<Snapshot?>(null)
    val updates = state.asStateFlow()

    private fun store(ctx: Context) = AtomicFile(File(ctx.filesDir, "content-server-v2.json"))

    @Synchronized fun read(ctx: Context): Snapshot? = runCatching {
        store(ctx).openRead().use { parse(readBytes(it)) }
    }.getOrNull()

    fun refresh(ctx: Context, network: Network? = null): Refresh = try {
        val url = URL(BASE + "content/manifest.json")
        val conn = (network?.openConnection(url) ?: url.openConnection()) as HttpsURLConnection
        conn.instanceFollowRedirects = false
        conn.useCaches = false
        conn.connectTimeout = 6000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode == 200) accept(ctx, conn.inputStream.use { readBytes(it) })
            else Refresh(read(ctx), checked = false, applied = false)
        } finally { conn.disconnect() }
    } catch (_: Exception) {
        Refresh(read(ctx), checked = false, applied = false)
    }

    @Synchronized private fun accept(ctx: Context, raw: ByteArray): Refresh {
        val candidate = parse(raw)
        val old = read(ctx)
        if (old != null && candidate.revision <= old.revision) {
            return Refresh(old, checked = true, applied = false)
        }
        val atomic = store(ctx)
        val output = atomic.startWrite()
        try {
            output.write(raw)
            atomic.finishWrite(output)
        } catch (e: Exception) {
            atomic.failWrite(output)
            throw e
        }
        state.value = candidate
        return Refresh(candidate, checked = true, applied = true)
    }

    private fun readBytes(stream: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var size = 0
        while (true) {
            val length = stream.read(buf)
            if (length < 0) break
            size += length
            require(size <= LIMIT) { "The update file is larger than 2 MB." }
            output.write(buf, 0, length)
        }
        return output.toByteArray()
    }

    internal fun parse(raw: ByteArray): Snapshot {
        val tokener = JSONTokener(raw.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
        val root = tokener.nextValue() as? JSONObject ?: error("Expected a library update.")
        require(tokener.nextClean() == '\u0000') { "Unexpected text after the update." }
        require(root.opt("version") == 1) { "Unsupported content format." }
        val revision = when (val value = root.opt("revision")) {
            null -> 1L
            is Int -> value.toLong()
            is Long -> value
            else -> error("Revision must be a whole number.")
        }
        require(revision in 1..9_007_199_254_740_991L) { "Invalid revision." }
        val songs = root.getJSONArray("songs").rows(1000) { row ->
            Song(id(row), row.required("title", 240), row.optional("number", 32),
                row.required("lyrics", 60_000), row.optional("artist", 240),
                row.optional("album", 240), row.optional("category", 96))
        }
        val bundledIds = Data.bundledBooks.map { it.id }.toSet()
        val books = root.getJSONArray("books").rows(400) { row ->
            val id = id(row)
            require(id !in bundledIds) { "This book ID is already built in." }
            val path = row.required("url", 2048).removePrefix(BASE)
            require(pdfPath.matches(path)) { "Use a PDF in content/books/." }
            val revisionHash = row.optional("sha256", 64)
            require(revisionHash == null || Regex("[0-9a-f]{64}").matches(revisionHash)) { "Invalid PDF digest." }
            Book(id, row.required("title", 240), row.optional("author", 240).orEmpty(),
                row.optional("note", 1000).orEmpty(), remoteUrl = BASE + path,
                pdfSha256 = revisionHash)
        }
        require(songs.map { it.id }.toSet().size == songs.size) { "Duplicate song ID." }
        require(books.map { it.id }.toSet().size == books.size) { "Duplicate book ID." }
        return Snapshot(revision, songs, books)
    }

    private fun id(row: JSONObject) = row.required("id", 96).also {
        require(idPattern.matches(it)) { "A content ID contains unsupported characters." }
    }
    private fun JSONObject.optional(key: String, limit: Int): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key) as? String ?: error("$key must be text.")
        require(value.length <= limit && '\u0000' !in value) { "Invalid $key." }
        return value.takeIf { it.isNotBlank() }
    }
    private fun JSONObject.required(key: String, limit: Int): String = optional(key, limit) ?: error("Missing $key.")
    private fun <T> JSONArray.rows(limit: Int, convert: (JSONObject) -> T): List<T> {
        require(length() <= limit) { "Too many entries in the update." }
        return List(length()) { convert(getJSONObject(it)) }
    }
}
