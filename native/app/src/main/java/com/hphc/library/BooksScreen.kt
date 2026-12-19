package com.hphc.library

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/* ------------------------------------------------------------------ *
 * Shelf
 * ------------------------------------------------------------------ */

@Composable
fun BooksScreen(
    remoteBooks: List<Book>,
    refreshing: Boolean,
    prefs: LibraryPrefs,
    onOpen: (Book) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val shelf = remember(remoteBooks, search) {
        val q = search.trim()
        (Data.bundledBooks + remoteBooks).filter {
            q.isEmpty() || it.title.contains(q, true) || it.author.contains(q, true)
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        item {
            Text("Bookshelf", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Bundled books are available offline",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (refreshing) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        strokeWidth = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search books") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (search.isNotBlank()) {
                    { IconButton(onClick = { search = "" }) { Icon(Icons.Default.Close, "Clear search") } }
                } else null,
                shape = RoundedCornerShape(16.dp),
            )
        }
        if (shelf.isEmpty()) item {
            Text("No matching books.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp))
        }
        items(shelf, key = { it.id }) { book ->
            val total = if (book.structured) 0 else prefs.pdfTotal(book.id)
            val page = (prefs.pdfPage(book.id) + 1).coerceAtMost(total.coerceAtLeast(1))
            val started = total > 0
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(book) },
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    when {
                                        book.structured -> Icons.Default.Description
                                        book.remote -> Icons.Default.Cloud
                                        else -> Icons.Default.Description
                                    },
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(book.title, fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (book.author.isNotBlank()) {
                                Text(
                                    book.author,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                when {
                                    book.structured -> book.note
                                    started -> "Page $page of $total"
                                    book.remote -> "Downloads when opened"
                                    else -> book.note
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (started && total > 0) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (page.toFloat() / total).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ *
 * PDF reading filter
 * ------------------------------------------------------------------ */

private val NightMatrix = ColorMatrix(
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

private val WarmMatrix = ColorMatrix(
    floatArrayOf(
        0.93f, 0f, 0f, 0f, 5f,
        0f, 0.85f, 0f, 0f, 3f,
        0f, 0f, 0.70f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

@Composable
private fun pdfFilter(mode: Int): ColorFilter? = when (mode) {
    1 -> ColorFilter.colorMatrix(NightMatrix)
    2 -> ColorFilter.colorMatrix(WarmMatrix)
    else -> null
}

private fun filterLabel(mode: Int): String = when (mode) {
    1 -> "Night"
    2 -> "Warm"
    else -> "Filter off"
}

/* ------------------------------------------------------------------ *
 * PDF reader
 * ------------------------------------------------------------------ */

/**
 * Native PDF reader: lazy page rendering, per-book reading position,
 * named bookmarks, page jump, a night/warm reading filter and a
 * pinch-to-zoom full-page view.
 */
@Composable
fun PdfBookScreen(book: Book, prefs: LibraryPrefs) {
    key(book.id) { PdfBookReader(book, prefs) }
}

@Composable
private fun PdfBookReader(book: Book, prefs: LibraryPrefs) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadAttempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }

    var document by remember { mutableStateOf<PdfBookDocument?>(null) }
    val pageCount = document?.pageCount ?: 0
    var pageRatios by remember { mutableStateOf<List<Float>>(emptyList()) }
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = prefs.pdfPage(book.id),
    )

    val pageTexts = remember(book.id) { Data.pageText(ctx, book.id) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    var filter by remember { mutableIntStateOf(prefs.pdfFilter) }
    var jumpOpen by remember { mutableStateOf(false) }
    var marksOpen by remember { mutableStateOf(false) }
    var marks by remember { mutableStateOf(prefs.bookmarks(book.id)) }
    var zoomPage by remember { mutableStateOf<Pair<Int, Bitmap>?>(null) }

    LaunchedEffect(book.id, loadAttempt) {
        loading = true
        failed = false
        document = null
        var opened: PdfBookDocument? = null
        try {
            val ratios = withContext(Dispatchers.IO) {
                val file = Data.pdfFile(ctx, book) ?: return@withContext emptyList()
                val pdf = PdfBookDocument(file)
                opened = pdf
                pdf.pageRatios()
            }
            val pdf = opened
            if (pdf != null && ratios.isNotEmpty()) {
                pageRatios = ratios
                prefs.setPdfTotal(book.id, pdf.pageCount)
                document = pdf
                loading = false
                awaitCancellation()
            } else {
                failed = true
                loading = false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            loading = false
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { opened?.close() }
        }
    }

    LaunchedEffect(book.id, loading, failed) {
        if (!loading && !failed) {
            snapshotFlow { state.firstVisibleItemIndex }.collect { idx ->
                prefs.setPdfPage(book.id, idx)
            }
        }
    }

    val results = remember(query, pageTexts, pageCount) {
        if (query.length < 2 || pageTexts == null) emptyList()
        else pageTexts.asSequence().take(pageCount).withIndex()
            .filter { it.value.contains(query, true) }
            .take(40)
            .map { it.index to it.value }
            .toList()
    }

    if (jumpOpen && pageCount > 0) {
        PageJumpDialog(
            pageCount = pageCount,
            current = state.firstVisibleItemIndex + 1,
            onGo = { page ->
                jumpOpen = false
                scope.launch { state.scrollToItem((page - 1).coerceIn(0, pageCount - 1)) }
            },
            onDismiss = { jumpOpen = false },
        )
    }

    if (marksOpen) {
        BookmarksDialog(
            marks = marks,
            currentPage = state.firstVisibleItemIndex + 1,
            onAdd = { label ->
                val next = (marks + Bookmark(state.firstVisibleItemIndex + 1, label))
                    .distinctBy { it.page }
                marks = next
                prefs.saveBookmarks(book.id, next)
            },
            onDelete = { mark ->
                val next = marks - mark
                marks = next
                prefs.saveBookmarks(book.id, next)
            },
            onGo = { page ->
                marksOpen = false
                scope.launch { state.scrollToItem((page - 1).coerceIn(0, pageCount - 1)) }
            },
            onDismiss = { marksOpen = false },
        )
    }

    zoomPage?.let { (index, bitmap) ->
        ZoomPageDialog(
            bitmap = bitmap,
            colorFilter = pdfFilter(filter),
            page = index + 1,
            total = pageCount,
            onClose = { zoomPage = null },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
            ) {
                Text(
                    book.title,
                    fontFamily = Inter,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (loading || failed) {
                    Text(
                        if (loading) "Preparing…" else "Couldn't load this book",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AidChip(filterLabel(filter), filter != 0) {
                filter = (filter + 1) % 3
                prefs.pdfFilter = filter
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { marksOpen = true }, enabled = pageCount > 0) {
                Icon(
                    if (marks.any { it.page == state.firstVisibleItemIndex + 1 }) {
                        Icons.Default.Bookmark
                    } else {
                        Icons.Default.BookmarkBorder
                    },
                    "Bookmarks",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            if (pageTexts != null) {
                IconButton(onClick = { searchOpen = !searchOpen }, enabled = pageCount > 0) {
                    Icon(
                        if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                        "Search in book",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        if (!loading && !failed && pageCount > 0) {
            val current = state.firstVisibleItemIndex.coerceIn(0, pageCount - 1)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    IconButton(
                        onClick = { scope.launch { state.scrollToItem(current - 1) } },
                        enabled = current > 0,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous page")
                    }
                    TextButton(
                        onClick = { jumpOpen = true },
                        modifier = Modifier.semantics {
                            contentDescription = "Page ${current + 1} of $pageCount, jump to page"
                        },
                    ) {
                        Text("Page ${current + 1} / $pageCount", fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(
                        onClick = { scope.launch { state.scrollToItem(current + 1) } },
                        enabled = current < pageCount - 1,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next page")
                    }
                }
            }
        }
        if (searchOpen) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(horizontal = 14.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "Find in book…",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        "${results.size} hits",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (searchOpen && results.isNotEmpty()) {
            LazyColumn(Modifier.height(180.dp)) {
                items(results, key = { it.first }) { (idx, text) ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch { state.animateScrollToItem(idx) }
                                searchOpen = false
                                query = ""
                            }
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                    ) {
                        Text(
                            "Page ${idx + 1}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text.take(110),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (failed) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(
                        if (book.remote) "Couldn't open this book. Check your connection."
                        else "Couldn't open this book.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        fontSize = 13.sp,
                    )
                    TextButton(onClick = {
                        loading = true
                        loadAttempt++
                    }) { Text("Retry") }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val lastRatio = pageRatios.lastOrNull() ?: 0.77f
                val lastPageHeight = (maxWidth - 20.dp).coerceAtLeast(1.dp) / lastRatio
                val bottomPadding = (maxHeight - lastPageHeight).coerceAtLeast(10.dp)
                LazyColumn(
                    state = state,
                    contentPadding = PaddingValues(
                        start = 10.dp, top = 10.dp, end = 10.dp, bottom = bottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(pageCount, key = { it }) { index ->
                        PageCanvas(
                            index = index,
                            ratio = pageRatios.getOrElse(index) { 0.77f },
                            document = document,
                            colorFilter = pdfFilter(filter),
                            onTap = { bitmap -> zoomPage = index to bitmap },
                        )
                    }
                }
            }
        }
    }
}

/** PdfRenderer only permits one open page. A byte-bounded cache avoids keeping
 * every page decoded for an entire reading session. Visible composables and
 * the zoom dialog keep their own references; eviction must not recycle them. */
private class PdfBookDocument(file: File) {
    private val renderer = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        .let { descriptor ->
            try {
                PdfRenderer(descriptor)
            } catch (e: Exception) {
                descriptor.close()
                throw e
            }
        }
    private val lock = Any()
    private var closed = false
    val pageCount = renderer.pageCount
    private val cache = object : LruCache<Int, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }

    fun pageRatios(): List<Float> = synchronized(lock) {
        if (closed) return@synchronized emptyList()
        (0 until pageCount).map { index ->
            try {
                renderer.openPage(index).use { p ->
                    if (p.width > 0 && p.height > 0) p.width.toFloat() / p.height else 0.77f
                }
            } catch (_: Exception) {
                0.77f
            }
        }
    }

    fun bitmap(index: Int): Bitmap? = synchronized(lock) {
        if (closed) return@synchronized null
        cache.get(index)?.let { return@synchronized it }
        try {
            renderer.openPage(index).use { page ->
                val scale = 1400f / maxOf(page.width, page.height)
                val width = (page.width * scale).toInt().coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(android.graphics.Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    cache.put(index, it)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun close() = synchronized(lock) {
        closed = true
        cache.evictAll()
        runCatching { renderer.close() }
        Unit
    }
}

@Composable
private fun PageCanvas(
    index: Int,
    ratio: Float,
    document: PdfBookDocument?,
    colorFilter: ColorFilter?,
    onTap: (Bitmap) -> Unit,
) {
    var bitmap by remember(document, index) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(document, index) { mutableStateOf(false) }
    LaunchedEffect(document, index) {
        if (document != null) {
            bitmap = withContext(Dispatchers.IO) { document.bitmap(index) }
            renderFailed = bitmap == null
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .clickable(enabled = bitmap != null) { bitmap?.let(onTap) },
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(),
                contentDescription = "Page ${index + 1}",
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                if (renderFailed) "Couldn’t render page ${index + 1}" else "Page ${index + 1}",
                color = Color(0xFF9C8E7A),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** Full-screen page with pinch-to-zoom and pan. */
@Composable
private fun ZoomPageDialog(
    bitmap: Bitmap,
    colorFilter: ColorFilter?,
    page: Int,
    total: Int,
    onClose: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = 54.dp, bottom = 70.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale > 1f) offset + pan else Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = "Page $page of $total",
                    colorFilter = colorFilter,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                )
            }
            Surface(
                color = Color(0xDD141110),
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Page $page of $total",
                        color = Color(0xFFF2E7D3),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                    TextButton(onClick = {
                        scale = 1f
                        offset = Offset.Zero
                    }) {
                        Text("Fit page", color = Color(0xFFF2E7D3))
                    }
                }
            }
            Surface(
                color = Color(0xCC141110),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(18.dp)
                    .size(38.dp)
                    .clickable { onClose() },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Close, "Close page", tint = Color(0xFFF2E7D3), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PageJumpDialog(
    pageCount: Int,
    current: Int,
    onGo: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf(current.toString()) }
    val target = input.toIntOrNull()?.takeIf { it in 1..pageCount }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { target?.let(onGo) },
                enabled = target != null,
            ) { Text("Go to page") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Jump to a page", fontFamily = Inter, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { entered ->
                        input = entered.filter { it in '0'..'9' }.take(9)
                    },
                    label = { Text("Page number (1–$pageCount)") },
                    isError = input.isNotEmpty() && target == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (pageCount > 1) {
                    Spacer(Modifier.height(8.dp))
                    Slider(
                        value = (target ?: current).coerceIn(1, pageCount).toFloat(),
                        onValueChange = { input = it.toInt().toString() },
                        valueRange = 1f..pageCount.toFloat(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf(1, (pageCount + 1) / 2, pageCount)
                            .distinct()
                            .forEach { quick ->
                                QuickPageChip("Page $quick", selectedQuick = target == quick) {
                                    input = quick.toString()
                                }
                            }
                    }
                }
            }
        },
    )
}

@Composable
private fun QuickPageChip(label: String, selectedQuick: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selectedQuick) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            label,
            fontFamily = Ui,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selectedQuick) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun BookmarksDialog(
    marks: List<Bookmark>,
    currentPage: Int,
    onAdd: (String) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onGo: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf("") }
    val here = marks.firstOrNull { it.page == currentPage }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = {
            Column {
                Text("Bookmarks", fontFamily = Inter, fontWeight = FontWeight.Bold)
                Text(
                    "Page $currentPage",
                    fontFamily = Ui,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column {
                if (marks.isEmpty()) {
                    Text(
                        "No bookmarks yet. Name this page below and it will be waiting for you next time.",
                        fontFamily = Ui,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                marks.forEach { mark ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onGo(mark.page) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Bookmark,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                mark.label,
                                fontFamily = Ui,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "page ${mark.page}",
                                fontFamily = Ui,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDelete(mark) }, modifier = Modifier.size(26.dp)) {
                            Icon(
                                Icons.Default.Close,
                                "Remove bookmark",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Spacer(Modifier.height(14.dp))
                if (here == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) {
                                if (label.isEmpty()) {
                                    Text(
                                        "Name this page",
                                        fontFamily = Ui,
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                BasicTextField(
                                    value = label,
                                    onValueChange = { label = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            TextButton(
                                onClick = {
                                    onAdd(label.ifBlank { "Page $currentPage" })
                                    label = ""
                                },
                            ) { Text("Save") }
                        }
                    }
                } else {
                    Text(
                        "This page is saved as \"${here.label}\".",
                        fontFamily = Ui,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}
