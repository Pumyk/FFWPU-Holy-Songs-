package com.hphc.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun HomeScreen(
    latest: NewsItem?,
    recent: Song?,
    anthem: Song?,
    unity: Song?,
    onPick: (Section) -> Unit,
    onPlayNews: (NewsItem) -> Unit,
    onResumeSong: (Song) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val featured = remember(anthem, unity) { listOfNotNull(anthem, unity).distinctBy { it.id } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 760.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (featured.isNotEmpty()) FeaturedSongs(featured, onResumeSong)
            Text("Library", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column {
                    Section.entries.forEachIndexed { i, section ->
                        if (i != 0) HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.outlineVariant)
                        Surface(onClick = { onPick(section) }, color = colors.surface) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 15.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(section.icon, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                                Text(section.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (recent != null && featured.none { it.id == recent.id }) {
                HomeShortcut("Continue singing", recent.title) { onResumeSong(recent) }
            }
            if (latest != null) HomeShortcut("Latest news", latest.title) { onPlayNews(latest) }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun FeaturedSongs(songs: List<Song>, open: (Song) -> Unit) {
    val pager = rememberPagerState(pageCount = { songs.size })
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        HorizontalPager(
            state = pager, pageSpacing = 10.dp,
            key = { songs[it].id },
            verticalAlignment = Alignment.Top,
        ) { page ->
            val song = songs[page]
            val anthem = song.id == ANTHEM_ID
            Surface(
                onClick = { open(song) }, modifier = Modifier.fillMaxWidth().heightIn(min = 138.dp),
                color = Color(0xFF252629), contentColor = Color(0xFFF5F2EC), shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    Modifier.padding(17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(if (anthem) "Anthem" else "Holy Song 40",
                            color = Color(0xFFE6C88F), style = MaterialTheme.typography.labelMedium)
                        Text(
                            if (anthem) song.title else "Unity Song",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        if (!anthem) Text(song.title, color = Color(0xFFC9C6C0), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (anthem) LibraryBrandIcon(53.dp)
                    else Icon(Icons.Default.MusicNote, null, tint = Color(0xFFE6C88F), modifier = Modifier.size(36.dp))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFE6C88F))
                }
            }
        }
        if (songs.size > 1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                songs.forEachIndexed { i, song ->
                    val active = pager.currentPage == i
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(i) } }) {
                        Text(
                            if (song.id == ANTHEM_ID) "Anthem" else "Unity Song",
                            color = if (active) colors.primary else colors.onSurfaceVariant,
                            style = if (active) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeShortcut(label: String, title: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), color = colors.surface,
        shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun LibraryBrandIcon(size: Dp, description: String? = null) {
    Image(painterResource(R.drawable.hphc_ffwpu_library), description, Modifier.size(size).clip(RoundedCornerShape(percent = 24)))
}
