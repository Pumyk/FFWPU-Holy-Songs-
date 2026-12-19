package com.hphc.library

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

private fun newsDate(iso: String): String = runCatching {
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
    val date = parser.parse(iso) ?: return@runCatching iso.take(10)
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(date)
}.getOrDefault(iso.take(10))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    items: List<NewsItem>,
    channel: String,
    refreshing: Boolean,
    watched: Set<String>,
    onRefresh: () -> Unit,
    onPlay: (NewsItem) -> Unit,
    refreshFailed: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("HJ Global News", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                        Text(channel, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = onRefresh, enabled = !refreshing) {
                        Icon(Icons.Default.Refresh, "Check for new editions")
                    }
                }
            }
            if (refreshFailed && !refreshing) item {
                Text(
                    if (items.isEmpty()) "Couldn’t check for editions. Check your connection and try again."
                    else "Couldn’t check for updates. Showing saved editions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            val latest = items.firstOrNull()
            if (latest == null) {
                if (!refreshing && !refreshFailed) item {
                    Text("No editions available yet.", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                item(key = "featured-${latest.id}") {
                    FeaturedEdition(latest, watched.contains(latest.id), onClick = { onPlay(latest) })
                }
                if (items.size > 1) item {
                    Text("Previous editions", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                }
                items(items.drop(1), key = { it.id }) { edition ->
                    Surface(
                        onClick = { onPlay(edition) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        color = colors.surface,
                    ) {
                        Row(
                            Modifier.padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(42.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, null, tint = colors.onPrimaryContainer)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(edition.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOf(newsDate(edition.date), if (edition.id in watched) "Opened" else "").filter(String::isNotBlank).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedEdition(edition: NewsItem, seen: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val cover by produceState<ImageBitmap?>(null, edition.id) {
        value = withContext(Dispatchers.IO) {
            Data.thumbFile(context, edition.id)?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }
        }
    }
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, colors.outlineVariant),
        onClick = onClick,
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 8f).background(
                    Brush.linearGradient(listOf(Color(0xFF57422E), Color(0xFF241B14))),
                ),
                contentAlignment = Alignment.Center,
            ) {
                cover?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
                Box(Modifier.size(56.dp).background(Color(0xEF211A14), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(30.dp), tint = Color.White)
                }
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("LATEST EDITION", style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.Bold)
                Text(edition.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(newsDate(edition.date), if (seen) "Opened" else "").filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
