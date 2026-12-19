package com.hphc.library

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.launch

/** An immersive, rotation-safe pager. Each lyric block gets one slide. */
@Composable
internal fun SongPresentation(title: String, blocks: List<LyricBlock>, onClose: () -> Unit) {
    if (blocks.isEmpty()) return
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        val pager = rememberPagerState(pageCount = { blocks.size })
        val scope = rememberCoroutineScope()
        val gold = Color(0xFFF2CC81)
        val cream = Color(0xFFFFF2DC)
        val muted = Color(0xFFD5C6AC)
        val actualPage = pager.currentPage.coerceIn(0, blocks.lastIndex)
        var zoom by rememberSaveable { mutableIntStateOf(100) }
        var jump by remember { mutableStateOf(false) }
        val keyboardFocus = remember { FocusRequester() }
        fun step(offset: Int) {
            val target = actualPage + offset
            if (target in blocks.indices) scope.launch { pager.animateScrollToPage(target) }
        }
        LaunchedEffect(Unit) { keyboardFocus.requestFocus() }

        Column(
            Modifier.fillMaxSize().background(Color(0xFF17181B)).windowInsetsPadding(WindowInsets.safeDrawing)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyUp || jump) false
                    else when (event.key) {
                        Key.DirectionLeft, Key.PageUp -> { step(-1); true }
                        Key.DirectionRight, Key.PageDown -> { step(1); true }
                        else -> false
                    }
                }.focusRequester(keyboardFocus).focusable(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f), color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { zoom = (zoom - 10).coerceAtLeast(80) }, enabled = zoom > 80,
                        modifier = Modifier.semantics { contentDescription = "Zoom out" }) {
                        Text("−", color = if (zoom > 80) cream else muted.copy(alpha = .45f), fontSize = 23.sp)
                    }
                    TextButton(onClick = { zoom = 100 }, contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.semantics { contentDescription = "Reset zoom to fit" },
                        colors = ButtonDefaults.textButtonColors(contentColor = cream)) { Text("${zoom}%") }
                    IconButton(onClick = { zoom = (zoom + 10).coerceAtMost(200) }, enabled = zoom < 200,
                        modifier = Modifier.semantics { contentDescription = "Zoom in" }) {
                        Text("+", color = if (zoom < 200) cream else muted.copy(alpha = .45f), fontSize = 23.sp)
                    }
                }
                TextButton(
                    onClick = onClose,
                    modifier = Modifier.heightIn(min = 54.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = cream),
                ) { Text("Done", style = MaterialTheme.typography.labelLarge) }
            }
            HorizontalPager(
                pager, modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) { page ->
                val block = blocks[page]
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (block.chorus) "CHORUS" else "VERSE ${block.number ?: page + 1}",
                        Modifier.semantics { heading() }.padding(vertical = 4.dp),
                        color = gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
                    )
                    SlideText(block.text, cream, zoom, Modifier.weight(1f).fillMaxWidth())
                }
            }
            HorizontalDivider(color = Color(0xFF37383C))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.widthIn(max = 610.dp).fillMaxWidth().padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    FilledTonalButton(
                        enabled = actualPage > 0,
                        onClick = { step(-1) },
                        modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF303136), contentColor = cream,
                            disabledContainerColor = Color(0xFF222329), disabledContentColor = muted.copy(alpha = .5f),
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, Modifier.size(19.dp))
                        Text("Previous", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box {
                        TextButton(
                            onClick = { jump = true },
                            modifier = Modifier.heightIn(min = 54.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = cream),
                            contentPadding = PaddingValues(horizontal = 7.dp),
                        ) { Text("${actualPage + 1} / ${blocks.size}") }
                        DropdownMenu(expanded = jump, onDismissRequest = { jump = false }) {
                            blocks.forEachIndexed { index, block ->
                                DropdownMenuItem(
                                    text = { Text(if (block.chorus) "${index + 1} · Chorus" else "${index + 1} · Verse ${block.number}") },
                                    onClick = { jump = false; scope.launch { pager.scrollToPage(index) } },
                                )
                            }
                        }
                    }
                    Button(
                        enabled = actualPage < blocks.lastIndex,
                        onClick = { step(1) },
                        modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color(0xFF20180C),
                            disabledContainerColor = Color(0xFF222329), disabledContentColor = muted.copy(alpha = .5f)),
                    ) {
                        Text("Next", maxLines = 1)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideText(lyrics: String, color: Color, zoom: Int, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val chordChart = remember(lyrics) { isPlainTextChordChart(lyrics) }
        val font = if (chordChart) FontFamily.Monospace else Inter
        val display = remember(lyrics, chordChart) { if (chordChart) expandChordTabs(lyrics) else lyrics }
        val width = maxWidth
        val height = maxHeight
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer(cacheSize = 8)
        val w = with(density) { width.roundToPx() }.coerceAtLeast(1)
        val h = with(density) { height.roundToPx() }.coerceAtLeast(1)
        val upper = (width.value * .105f).toInt().coerceIn(27, 52)
        // Fit to the real text metrics; very long verses remain readable and scroll.
        val size = remember(display, chordChart, w, h, upper, density.fontScale, measurer) {
            var lo = 19
            var hi = upper
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                val measured = measurer.measure(
                    AnnotatedString(display),
                    softWrap = !chordChart,
                    style = TextStyle(fontFamily = font, fontSize = mid.sp, lineHeight = (mid * 1.35f).sp),
                    constraints = Constraints(maxWidth = w),
                )
                if (!measured.didOverflowWidth && measured.size.height <= h) lo = mid else hi = mid - 1
            }
            lo
        }
        val zoomed = size * (zoom / 100f)
        Box(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                display,
                modifier = if (chordChart) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(),
                color = color, fontFamily = font, fontSize = zoomed.sp, lineHeight = (zoomed * 1.35f).sp,
                textAlign = if (chordChart) TextAlign.Start else TextAlign.Center,
                softWrap = !chordChart,
            )
        }
    }
}
