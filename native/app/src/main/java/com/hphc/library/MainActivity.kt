package com.hphc.library

import android.os.Bundle
import android.os.Build
import android.animation.ValueAnimator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Section(val label: String, val shortLabel: String, val blurb: String, val icon: ImageVector) {
    Songs("Holy Songs", "Songs", "Hymns, favourites and sets", Icons.Default.Book),
    Pledge("Family Pledge", "Pledge", "Read the eight pledges", Icons.Default.Handshake),
    Books("Books", "Books", "Read and bookmark offline", Icons.Default.MenuBook),
    News("HJ Global News", "News", "Watch the weekly editions", Icons.Default.Newspaper),
}

sealed interface Route {
    data object Home : Route
    data class SectionRoute(val section: Section) : Route
    data class SongRoute(val song: Song) : Route
    data class BookRoute(val book: Book) : Route
    data class VideoRoute(val item: NewsItem) : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        splash.setOnExitAnimationListener { provider ->
            if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
                provider.remove()
            } else {
                val mark = provider.iconView
                mark.scaleX = 0.98f
                mark.scaleY = 0.98f
                mark.animate().scaleX(1.07f).scaleY(1.07f).setDuration(200)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .withEndAction {
                        mark.animate().scaleX(1f).scaleY(1f).setDuration(145).start()
                        provider.view.animate().alpha(0f).setDuration(170)
                            .withEndAction { provider.remove() }.start()
                    }.start()
            }
        }
        val prefs = LibraryPrefs(this)
        setContent {
            var themeMode by remember { mutableStateOf(prefs.themeMode) }
            HphcTheme(themeMode) {
                val light = MaterialTheme.colorScheme.background.luminance() > .5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                App(
                    prefs = prefs,
                    themeMode = themeMode,
                    onThemeMode = {
                        themeMode = it
                        prefs.themeMode = it
                    },
                )
            }
        }
    }
}

@Composable
private fun App(
    prefs: LibraryPrefs,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    val ctx = LocalContext.current
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val sectionState = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<Route>(Route.Home) }
    var favorites by remember { mutableStateOf(prefs.favorites) }
    var lyricZoom by remember { mutableFloatStateOf(prefs.lyricZoom) }
    var keepAwake by remember { mutableStateOf(prefs.keepAwake) }
    var autoSpeed by remember { mutableIntStateOf(prefs.autoScrollSpeed) }
    var recents by remember { mutableStateOf(prefs.recents()) }
    var playlists by remember { mutableStateOf(prefs.playlists()) }
    var watched by remember { mutableStateOf(prefs.watchedNews) }
    var wideSong by remember { mutableStateOf<Song?>(null) }

    var bundledSongs by remember { mutableStateOf(emptyList<Song>()) }
    var content by remember { mutableStateOf<ContentUpdates.Snapshot?>(null) }
    var contentBusy by remember { mutableStateOf(false) }
    val songs = remember(bundledSongs, content) {
        orderedSongs(Data.mergedSongs(bundledSongs, content?.songs.orEmpty()))
    }
    fun adoptContent(candidate: ContentUpdates.Snapshot?) {
        if (candidate != null && candidate.revision >= (content?.revision ?: 0L)) content = candidate
    }
    var lastContentCheckMs by remember { mutableStateOf<Long?>(null) }
    val libraryUpdate by ContentUpdates.updates.collectAsStateWithLifecycle()
    LaunchedEffect(libraryUpdate) { adoptContent(libraryUpdate) }
    fun syncLibraryContent() {
        LibrarySync.schedule(ctx.applicationContext)
        if (contentBusy) return
        val now = android.os.SystemClock.elapsedRealtime()
        val last = lastContentCheckMs
        if (last != null && now - last < 15 * 60_000L) return
        contentBusy = true
        lastContentCheckMs = now
        scope.launch {
            try {
                adoptContent(withContext(Dispatchers.IO) { ContentUpdates.refresh(ctx.applicationContext).snapshot })
            } finally {
                contentBusy = false
            }
        }
    }
    var pledge by remember { mutableStateOf<List<PledgeVerse>>(emptyList()) }
    var bundledNews by remember { mutableStateOf(emptyList<NewsItem>() to "") }
    var cachedNews by remember { mutableStateOf<NewsSnapshot?>(null) }
    val updatedNews by NewsRefresh.updates.collectAsStateWithLifecycle()
    val currentNews = updatedNews ?: cachedNews
    val news = currentNews?.items ?: bundledNews.first
    val channel = currentNews?.channel ?: bundledNews.second
    var newsRefreshing by remember { mutableStateOf(false) }

    fun refreshNews(force: Boolean = false) {
        if (newsRefreshing) return
        newsRefreshing = true
        scope.launch {
            try {
                cachedNews = NewsRefresh.refresh(ctx.applicationContext, force = force)
            } finally {
                newsRefreshing = false
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) syncLibraryContent()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val newsVisible = (route as? Route.SectionRoute)?.section == Section.News
    DisposableEffect(lifecycle, newsVisible) {
        val observer = LifecycleEventObserver { _, event ->
            if (newsVisible && event == Lifecycle.Event.ON_RESUME) refreshNews()
        }
        if (newsVisible) lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val initial = withContext(Dispatchers.IO) {
            Data.bundledSongs(ctx) to ContentUpdates.read(ctx.applicationContext)
        }
        bundledSongs = initial.first
        adoptContent(initial.second)
        syncLibraryContent()
    }
    LaunchedEffect(Unit) {
        val (localPledge, localNews, localCache) = withContext(Dispatchers.IO) {
            Triple(Data.bundledPledge(ctx), Data.bundledNews(ctx), NewsRefresh.cached(ctx.applicationContext))
        }
        pledge = localPledge
        bundledNews = localNews
        cachedNews = localCache
        withContext(Dispatchers.IO) { NewsRefresh.schedule(ctx.applicationContext) }
    }
    BoxWithConstraints {
        val wide = maxWidth >= 720.dp

        /** Opens a song: remembers it and routes to it (or the wide side pane). */
        val choose: (Song) -> Unit = { song ->
            prefs.pushRecent(song.id)
            recents = prefs.recents()
            if (wide) wideSong = song else route = Route.SongRoute(song)
        }

        BackHandler(enabled = route !is Route.Home) {
            route = when (val r = route) {
                is Route.SongRoute -> Route.SectionRoute(Section.Songs)
                is Route.BookRoute -> Route.SectionRoute(Section.Books)
                is Route.VideoRoute -> Route.SectionRoute(Section.News)
                else -> Route.Home
            }
        }

        if (settingsOpen) {
            val version = remember {
                runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }
                    .getOrNull().orEmpty()
            }
            AlertDialog(
                onDismissRequest = { settingsOpen = false },
                title = { Text("Library settings") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        ThemeMode.entries.forEach { mode ->
                            Surface(
                                color = if (mode == themeMode) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                onClick = { onThemeMode(mode) },
                            ) {
                                Text(
                                    mode.label + if (mode == themeMode) "  ✓" else "",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        if (version.isNotBlank()) Text("HPHC Library · $version", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done") } },
            )
        }
        val currentSection = when (val selected = route) {
            is Route.SectionRoute -> selected.section
            is Route.SongRoute -> Section.Songs
            is Route.BookRoute -> Section.Books
            is Route.VideoRoute -> Section.News
            else -> null
        }
        val isDetail = route is Route.SongRoute || route is Route.BookRoute || route is Route.VideoRoute
        val openSection: (Section?) -> Unit = { selected ->
            route = selected?.let { Route.SectionRoute(it) } ?: Route.Home
        }
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            IconButton(onClick = { route = Route.Home }) {
                                LibraryBrandIcon(38.dp, "HPHC Library home")
                            }
                        },
                    ) {
                        Spacer(Modifier.height(6.dp))
                        NavigationRailItem(
                            selected = route is Route.Home,
                            onClick = { route = Route.Home },
                            icon = { Icon(Icons.Default.Home, "Home") },
                            label = { Text("Home", fontSize = 9.sp) },
                        )
                        Section.entries.forEach { s ->
                            NavigationRailItem(
                                selected = currentSection == s,
                                onClick = { route = Route.SectionRoute(s) },
                                icon = { Icon(s.icon, s.label) },
                                label = {
                                    Text(
                                        s.shortLabel,
                                        fontSize = 9.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                },
                            )
                        }
                    }
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    bottomBar = {
                        if (!wide && !isDetail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                            ) {
                                NavigationBarItem(
                                    selected = route is Route.Home,
                                    onClick = { openSection(null) },
                                    icon = { Icon(Icons.Default.Home, null) },
                                    label = { Text("Home", fontSize = 11.sp) },
                                )
                                Section.entries.forEach { destination ->
                                    NavigationBarItem(
                                        selected = currentSection == destination,
                                        onClick = { openSection(destination) },
                                        icon = { Icon(destination.icon, null) },
                                        label = { Text(destination.shortLabel, fontSize = 11.sp, maxLines = 1) },
                                    )
                                }
                            }
                        }
                    },
                    topBar = {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.statusBars)
                                    .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isDetail) {
                                    IconButton(onClick = { openSection(currentSection) }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                                    }
                                } else {
                                    Spacer(Modifier.width(12.dp))
                                    if (route is Route.Home) {
                                        LibraryBrandIcon(31.dp)
                                        Spacer(Modifier.width(10.dp))
                                    }
                                }
                                Text(
                                    when (val r = route) {
                                        is Route.Home -> "HPHC Library"
                                        is Route.SectionRoute -> "HPHC Library"
                                        is Route.SongRoute -> "Holy Songs"
                                        is Route.BookRoute -> "Books"
                                        is Route.VideoRoute -> "HJ Global News"
                                    },
                                    fontFamily = Ui,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!isDetail) IconButton(onClick = { settingsOpen = true }) {
                                    Icon(Icons.Default.Settings, "Library settings")
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        // Do not keep two heavy screens (especially WebView/PDF) alive to animate a route.
                        val r = route
                        Box(Modifier.fillMaxSize()) {
                            when (r) {
                                is Route.Home -> HomeScreen(
                                    latest = news.firstOrNull(),
                                    anthem = songs.firstOrNull { it.id == ANTHEM_ID },
                                    unity = songs.firstOrNull { it.id == "holy-urie-so-wonun-tongil" }
                                        ?: songs.firstOrNull { it.number == "40" },
                                    recent = recents.firstNotNullOfOrNull { id -> songs.firstOrNull { it.id == id } },
                                    onPick = { openSection(it) },
                                    onPlayNews = {
                                        prefs.markWatched(it.id)
                                        watched = prefs.watchedNews
                                        route = Route.VideoRoute(it)
                                    },
                                    onResumeSong = { song ->
                                        if (wide) openSection(Section.Songs)
                                        choose(song)
                                    },
                                )
                                is Route.SectionRoute -> sectionState.SaveableStateProvider(r.section.name) {
                                    when (r.section) {
                                    Section.Songs -> {
                                        val list: @Composable (Modifier) -> Unit = { m ->
                                            SongsScreen(
                                                songs = songs,
                                                favorites = favorites,
                                                recentIds = recents,
                                                playlists = playlists,
                                                onToggleFavorite = { favorites = prefs.toggleFavorite(it) },
                                                onOpen = choose,
                                                onRemoveFromSet = { name, id ->
                                                    prefs.removeFromPlaylist(name, id)
                                                    playlists = prefs.playlists()
                                                },
                                                selectedId = if (wide) wideSong?.id else null,
                                                modifier = m,
                                            )
                                        }
                                        if (wide) {
                                            Row(Modifier.fillMaxSize()) {
                                                list(Modifier.weight(0.44f))
                                                Box(Modifier.weight(0.56f)) {
                                                    val song = wideSong?.let { opened -> songs.find { it.id == opened.id } ?: opened }
                                                    if (song == null) {
                                                        Box(
                                                            Modifier
                                                                .fillMaxSize()
                                                                .padding(30.dp),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                "Pick a hymn to read it here.",
                                                                fontFamily = Inter,
                                                                fontSize = 15.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                textAlign = TextAlign.Center,
                                                            )
                                                        }
                                                    } else {
                                                        SongPage(
                                                            song = song,
                                                            songs = songs,
                                                            isFavorite = favorites.contains(song.id),
                                                            onToggleFavorite = {
                                                                favorites = prefs.toggleFavorite(song.id)
                                                            },
                                                            zoom = lyricZoom,
                                                            onZoom = {
                                                                lyricZoom = it
                                                                prefs.lyricZoom = it
                                                            },

                                                            keepAwake = keepAwake,
                                                            onToggleKeepAwake = {
                                                                keepAwake = !keepAwake
                                                                prefs.keepAwake = keepAwake
                                                            },
                                                            autoSpeed = autoSpeed,
                                                            onAutoSpeed = {
                                                                autoSpeed = it
                                                                prefs.autoScrollSpeed = it
                                                            },
                                                            playlists = playlists,
                                                            onAddToSet = { name, id ->
                                                                prefs.addToPlaylist(name, id)
                                                                playlists = prefs.playlists()
                                                            },
                                                            onCreateSet = { name, id ->
                                                                prefs.createPlaylist(name)
                                                                prefs.addToPlaylist(name.trim(), id)
                                                                playlists = prefs.playlists()
                                                            },
                                                            onOpenSong = choose,
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            list(Modifier)
                                        }
                                    }
                                    Section.Pledge -> PledgeScreen(
                                        verses = pledge,
                                        zoom = lyricZoom,
                                        onZoom = {
                                            lyricZoom = it
                                            prefs.lyricZoom = it
                                        },

                                        keepAwake = keepAwake,
                                        onToggleKeepAwake = {
                                            keepAwake = !keepAwake
                                            prefs.keepAwake = keepAwake
                                        },
                                        autoSpeed = autoSpeed,
                                        onAutoSpeed = {
                                            autoSpeed = it
                                            prefs.autoScrollSpeed = it
                                        },
                                    )
                                    Section.Books -> BooksScreen(
                                        remoteBooks = content?.books.orEmpty(),
                                        refreshing = contentBusy && content == null,
                                        prefs = prefs,
                                        onOpen = { route = Route.BookRoute(it) },
                                    )
                                    Section.News -> NewsScreen(
                                        items = news,
                                        channel = channel,
                                        refreshing = newsRefreshing,
                                        watched = watched,
                                        onRefresh = { refreshNews(force = true) },
                                        refreshFailed = currentNews?.refreshFailed == true,
                                        onPlay = {
                                            prefs.markWatched(it.id)
                                            watched = prefs.watchedNews
                                            route = Route.VideoRoute(it)
                                        },
                                    )
                                    }
                                }
                                is Route.SongRoute -> SongPage(
                                    song = songs.find { it.id == r.song.id } ?: r.song,
                                    songs = songs,
                                    isFavorite = favorites.contains(r.song.id),
                                    onToggleFavorite = {
                                        favorites = prefs.toggleFavorite(r.song.id)
                                    },
                                    zoom = lyricZoom,
                                    onZoom = {
                                        lyricZoom = it
                                        prefs.lyricZoom = it
                                    },

                                    keepAwake = keepAwake,
                                    onToggleKeepAwake = {
                                        keepAwake = !keepAwake
                                        prefs.keepAwake = keepAwake
                                    },
                                    autoSpeed = autoSpeed,
                                    onAutoSpeed = {
                                        autoSpeed = it
                                        prefs.autoScrollSpeed = it
                                    },
                                    playlists = playlists,
                                    onAddToSet = { name, id ->
                                        prefs.addToPlaylist(name, id)
                                        playlists = prefs.playlists()
                                    },
                                    onCreateSet = { name, id ->
                                        prefs.createPlaylist(name)
                                        prefs.addToPlaylist(name.trim(), id)
                                        playlists = prefs.playlists()
                                    },
                                    onOpenSong = choose,
                                )
                                is Route.BookRoute -> if (r.book.structured) {
                                    ExpositionScreen(r.book)
                                } else {
                                    PdfBookScreen(r.book, prefs)
                                }
                                is Route.VideoRoute -> YouTubeScreen(r.item)
                            }
                        }
                    }
                }
            }
    }
}

/**
 * One song page, wired for whichever list it was opened from: position and
 * prev/next come from the current song list, so stepping through the hymn
 * book works from the normal list and the wide side pane alike.
 */
@Composable
private fun SongPage(
    song: Song,
    songs: List<Song>,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    zoom: Float,
    onZoom: (Float) -> Unit,
    keepAwake: Boolean,
    onToggleKeepAwake: () -> Unit,
    autoSpeed: Int,
    onAutoSpeed: (Int) -> Unit,
    playlists: Map<String, Set<String>>,
    onAddToSet: (String, String) -> Unit,
    onCreateSet: (String, String) -> Unit,
    onOpenSong: (Song) -> Unit,
) {
    val index = songs.indexOfFirst { it.id == song.id }
    val hymns = remember(songs) { songs.filter { it.number != null } }
    val hymnIndex = hymns.indexOfFirst { it.id == song.id }
    SongDetailScreen(
        song = song,
        position = if (hymnIndex >= 0) hymnIndex else 0,
        total = hymns.size,
        isFavorite = isFavorite,
        onToggleFavorite = onToggleFavorite,
        zoom = zoom,
        onZoom = onZoom,
        keepAwake = keepAwake,
        onToggleKeepAwake = onToggleKeepAwake,
        autoSpeed = autoSpeed,
        onAutoSpeed = onAutoSpeed,
        playlists = playlists,
        onAddToSet = onAddToSet,
        onCreateSet = onCreateSet,
        onPrev = if (index > 0) {
            { onOpenSong(songs[index - 1]) }
        } else null,
        onNext = if (index in 0 until songs.size - 1) {
            { onOpenSong(songs[index + 1]) }
        } else null,
    )
}

