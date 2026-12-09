package com.lagradost.cloudstream4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.application
import com.lagradost.cloudstream3.InternalAPI
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.metaproviders.TmdbProvider
import com.lagradost.cloudstream3.utils.ExtractorLink
import java.awt.Desktop
import java.net.URI
import java.net.URL
import java.util.prefs.Preferences
import java.awt.Dimension
import java.awt.Image
import javax.imageio.ImageIO
import javax.swing.ImageIcon
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import com.lagradost.cloudstream4.desktop.DesktopRepositoryManager
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode
import com.lagradost.cloudstream4.viewmodels.ExtensionsAction
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import com.lagradost.cloudstream4.viewmodels.PluginStatus
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.app_name
import com.lagradost.cloudstream4.generated.resources.default_icon
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.playUri
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.compose.rememberMediampPlayer

private enum class DesktopPage { Home, Extensions, Settings }

fun main() {
    application {
    Window(
        onCloseRequest = ::exitApplication,
        title = stringResource(Res.string.app_name),
        icon = painterResource(Res.drawable.default_icon),
        state = WindowState(size = DpSize(1180.dp, 780.dp)),
    ) {
        CloudStreamTheme(mode = CloudStreamThemeMode.Dark) {
            DesktopApplication()
        }
    }
    }
}

@Composable
private fun DesktopApplication() {
    var page by remember { mutableStateOf(DesktopPage.Home) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            NavigationRail {
                NavigationRailItem(
                    selected = page == DesktopPage.Home,
                    onClick = { page = DesktopPage.Home },
                    icon = { Text("⌂") },
                    label = { Text("Home") },
                )
                NavigationRailItem(
                    selected = page == DesktopPage.Extensions,
                    onClick = { page = DesktopPage.Extensions },
                    icon = { Text("▦") },
                    label = { Text("Extensions") },
                )
                NavigationRailItem(
                    selected = page == DesktopPage.Settings,
                    onClick = { page = DesktopPage.Settings },
                    icon = { Text("⚙") },
                    label = { Text("Settings") },
                )
            }
            Surface(
                modifier = Modifier.fillMaxSize().padding(start = 18.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                when (page) {
                    DesktopPage.Home -> HomePage()
                    DesktopPage.Extensions -> ExtensionsPage()
                    DesktopPage.Settings -> SettingsPage()
                }
            }
        }
    }
}

@Composable
private fun HomePage() {
    var query by remember { mutableStateOf("") }
    var selectedProviderName by remember { mutableStateOf<String?>(null) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var homeLoading by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Install a compatible JVM extension from Extensions to enable provider search.") }
    var selected by remember { mutableStateOf<SearchResponse?>(null) }
    var detail by remember { mutableStateOf<LoadResponse?>(null) }
    var detailProvider by remember { mutableStateOf<MainAPI?>(null) }
    var extracting by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<SearchResponse>() }
    val homeRows = remember { mutableStateListOf<Triple<String, SearchResponse, MainAPI>>() }
    val sourceMatches = remember { mutableStateListOf<Pair<MainAPI, SearchResponse>>() }
    var findingSources by remember { mutableStateOf(false) }
    val tmdbProvider = remember { object : TmdbProvider() { override val useMetaLoadResponse = true } }
    val streams = remember { mutableStateListOf<ExtractorLink>() }
    val scope = rememberCoroutineScope()
    val providers = APIHolder.apis.distinctBy { it.name }.sortedBy { it.name.lowercase() }
    val selectedProvider = providers.firstOrNull { it.name == selectedProviderName } ?: providers.firstOrNull()

    LaunchedEffect(providers.map { it.name }) {
        if (selectedProviderName == null || providers.none { it.name == selectedProviderName }) {
            selectedProviderName = providers.firstOrNull()?.name
        }
    }

    LaunchedEffect(providers.map { it.name }) {
        homeRows.clear()
        homeError = null
        homeLoading = true
        var failures = 0
        try {
            val providerRows = coroutineScope {
                providers.filter { it.hasMainPage && it.mainPage.isNotEmpty() }.map { provider ->
                    async {
                        runCatching {
                            provider.mainPage.filter { it.name.isNotBlank() }.flatMap { page ->
                                provider.getMainPage(1, MainPageRequest(page.name, page.data, page.horizontalImages))
                                    ?.items.orEmpty().flatMap { row ->
                                        row.list.map { item -> Triple("${provider.name} · ${row.name}", item, provider) }
                                    }
                            }
                        }.onFailure { failures++ }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
            homeRows.addAll(providerRows.distinctBy { it.second.url })
            runCatching {
                tmdbProvider.getMainPage(1, MainPageRequest("Discover", "", true)).items.orEmpty()
                    .flatMap { row -> row.list.map { item -> Triple("TMDB · ${row.name}", item, tmdbProvider) } }
            }.onSuccess { rows ->
                homeRows.addAll(rows.filterNot { candidate -> homeRows.any { it.second.url == candidate.second.url } })
            }.onFailure { failures++ }
            if (homeRows.isEmpty()) {
                homeError = if (failures > 0) "Recommendations could not be loaded. Check your connection and installed providers." else "No recommendations are available yet."
            }
        } finally {
            homeLoading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("CLOUDSTREAM  /  DISCOVER", style = MaterialTheme.typography.labelLarge, color = Color(0xFFE50914))
                Text(if (detail == null) "Discover something to watch" else detail?.name ?: "Title details", style = MaterialTheme.typography.headlineLarge)
                Text("Movies, series and anime from your installed sources", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (detail != null && playingUrl == null) {
                TextButton(onClick = {
                    detail = null
                    selected = null
                    playingUrl = null
                    streams.clear()
                    status = "Choose a title from search results."
                }) { Text("Back to results") }
            }
        }

        if (detail == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { providerMenuExpanded = true }, enabled = providers.isNotEmpty()) {
                    Text(selectedProvider?.name ?: "Choose provider")
                }
                DropdownMenu(expanded = providerMenuExpanded, onDismissRequest = { providerMenuExpanded = false }) {
                    providers.forEach { provider ->
                        DropdownMenuItem(text = { Text(provider.name) }, onClick = {
                            selectedProviderName = provider.name
                            providerMenuExpanded = false
                            results.clear()
                            query = ""
                        })
                    }
                }
                Text("${providers.size} provider(s) installed", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; if (it.isBlank()) results.clear() },
                    modifier = Modifier.weight(1f),
                    label = { Text("Search movies and shows") },
                    singleLine = true,
                )
                Button(
                    enabled = query.isNotBlank() && !searching && providers.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            searching = true
                            results.clear()
                            status = "Searching providers…"
                            val provider = selectedProvider
                            var failed = 0
                            if (provider != null) {
                                try { results.addAll(provider.search(query.trim(), 1)?.items.orEmpty()) }
                                catch (_: Throwable) { failed++ }
                            }
                            status = "Search complete: ${if (provider != null && failed == 0) 1 else 0} provider(s) responded, $failed failed, ${results.size} result(s)."
                            searching = false
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text(if (searching) "Searching…" else "Search") }
            }
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (query.isBlank() && homeLoading) {
                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(); Text("Loading provider suggestions…") } }
                }
                if (query.isBlank() && !homeLoading && homeRows.isEmpty()) {
                    item { Text(homeError ?: "No home suggestions available.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (query.isBlank() && homeRows.isNotEmpty()) {
                    item {
                        val featured = homeRows.first()
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                PosterThumbnail(featured.second.posterUrl, Modifier.width(148.dp).height(208.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Text("FEATURED  ·  ${featured.third.name.uppercase()}", color = Color(0xFFE50914), style = MaterialTheme.typography.labelLarge)
                                    Text(featured.second.name, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
                                    Text("Discover this title and find a playable source from your installed providers.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Button(enabled = !detailLoading, onClick = {
                                        selected = featured.second
                                        detailLoading = true
                                        scope.launch {
                                            try {
                                                val loaded = featured.third.load(featured.second.url)
                                                if (loaded != null) {
                                                    detailProvider = featured.third
                                                    detail = loaded
                                                    sourceMatches.clear()
                                                    status = "Title details loaded."
                                                } else status = "No title details were returned."
                                            } catch (error: Throwable) {
                                                status = "Could not load title: ${error.message ?: error::class.simpleName}"
                                            } finally { detailLoading = false }
                                        }
                                    }) { Text("More information") }
                                }
                            }
                        }
                    }
                    item { Text("Recommended for you", style = MaterialTheme.typography.headlineMedium) }
                    homeRows.groupBy { it.first }.forEach { (section, entries) ->
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(section.substringAfter(" · "), style = MaterialTheme.typography.titleLarge)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(entries, key = { it.second.url }) { entry ->
                                        val result = entry.second
                                        val sourceProvider = entry.third
                                        HomeCatalogCard(result = result, section = section, provider = sourceProvider, enabled = !detailLoading) {
                                            selected = result
                                            detailLoading = true
                                            scope.launch {
                                                try {
                                                    val loaded = sourceProvider.load(result.url)
                                                    if (loaded != null) { detailProvider = sourceProvider; detail = loaded; status = "Title details loaded." }
                                                    else status = "The metadata/source provider returned no title details."
                                                } catch (error: Throwable) { status = "Could not load title: ${error.message ?: error::class.simpleName}" }
                                                finally { detailLoading = false }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                items(results) { result ->
                    Card(Modifier.fillMaxWidth().clickable(enabled = !detailLoading) {
                        selected = result
                        detailLoading = true
                        detail = null
                        playingUrl = null
                        streams.clear()
                        status = "Loading title details…"
                        scope.launch {
                            val provider = APIHolder.getApiFromNameNull(result.apiName)
                            try {
                                val loaded = provider?.load(result.url)
                                if (loaded == null) {
                                    status = "The provider returned no title details."
                                } else {
                                    detailProvider = provider
                                    detail = loaded
                                    status = "Title details loaded."
                                }
                            } catch (error: Throwable) {
                                status = "Could not load title: ${error.message ?: error::class.simpleName}"
                            } finally {
                                detailLoading = false
                            }
                        }
                    }) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            PosterThumbnail(result.posterUrl, Modifier.width(104.dp).height(150.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(result.name, style = MaterialTheme.typography.titleMedium)
                                Text(result.apiName, color = MaterialTheme.colorScheme.primary)
                                Text(listOfNotNull(result.type?.name, result.quality?.name).joinToString(" · "))
                            }
                        }
                    }
                }
            }
        } else {
            val loaded = detail!!
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                PosterThumbnail(loaded.posterUrl, Modifier.width(170.dp).height(245.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(loaded.name, style = MaterialTheme.typography.headlineMedium)
                    Text("${loaded.type.name} · ${loaded.year ?: "Year unknown"} · ${loaded.apiName}")
                    loaded.plot?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    loaded.tags?.takeIf { it.isNotEmpty() }?.let { Text("Genres: ${it.joinToString()}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    loaded.contentRating?.let { Text("Content rating: $it") }
                }
            }
            if (detailProvider is TmdbProvider) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !findingSources, onClick = {
                        scope.launch {
                            findingSources = true
                            sourceMatches.clear()
                            val found = coroutineScope {
                                providers.filterNot { it is TmdbProvider }.map { source ->
                                    async {
                                        runCatching {
                                            source.search(loaded.name, 1)?.items.orEmpty().map { result -> source to result }
                                        }.getOrDefault(emptyList())
                                    }
                                }.awaitAll().flatten()
                            }
                            sourceMatches.addAll(found.distinctBy { it.second.url }.take(30))
                            findingSources = false
                        }
                    }) { Text(if (findingSources) "Searching installed providers…" else "Find playable sources") }
                    sourceMatches.forEach { (source, result) ->
                        TextButton(enabled = !detailLoading, onClick = {
                            detailLoading = true
                            scope.launch {
                                try {
                                    val sourceDetail = source.load(result.url)
                                    if (sourceDetail != null) {
                                        detailProvider = source
                                        detail = sourceDetail
                                        sourceMatches.clear()
                                        status = "Opened source match from ${source.name}."
                                    }
                                } catch (error: Throwable) {
                                    status = "Could not open source match: ${error.message ?: error::class.simpleName}"
                                } finally { detailLoading = false }
                            }
                        }) { Text("${result.name}  ·  ${source.name}") }
                    }
                }
            }

            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)

            val episodes: List<Episode> = when (loaded) {
                is TvSeriesLoadResponse -> loaded.episodes
                is AnimeLoadResponse -> loaded.episodes.values.flatten()
                else -> emptyList()
            }
            val movieData = when (loaded) {
                is MovieLoadResponse -> loaded.dataUrl
                is LiveStreamLoadResponse -> loaded.dataUrl
                else -> null
            }

            if (movieData != null) {
                Button(enabled = !extracting, onClick = {
                    scope.launch {
                        extractLinks(detailProvider, movieData, streams, { extracting = it }, { status = it })
                        val best = chooseBestStream(streams.toList())
                        if (best != null) playingUrl = best.url
                    }
                }) { Text(if (extracting) "Preparing playback…" else "Play movie") }
            }

            if (episodes.isNotEmpty()) {
                Text("Episodes", style = MaterialTheme.typography.titleLarge)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(episodes) { episode ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(episode.name ?: "Episode ${episode.episode ?: ""}", style = MaterialTheme.typography.titleMedium)
                                    Text(listOfNotNull(episode.season?.let { "Season $it" }, episode.episode?.let { "Episode $it" }).joinToString(" · "))
                                }
                                Button(enabled = !extracting, onClick = {
                                    scope.launch {
                                        extractLinks(detailProvider, episode.data, streams, { extracting = it }, { status = it })
                                        val best = chooseBestStream(streams.toList())
                                        if (best != null) playingUrl = best.url
                                    }
                                }) { Text(if (extracting) "Preparing…" else "Play") }
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            // Stream selection stays automatic: the highest available quality is selected
            // unless the user chooses a quality cap in Settings.
            playingUrl?.let { url ->
                val playerWindowState = rememberWindowState(placement = WindowPlacement.Fullscreen)
                Window(
                    onCloseRequest = { playingUrl = null },
                    title = loaded.name,
                    state = playerWindowState,
                    undecorated = true,
                    resizable = true,
                ) {
                    NetflixDesktopPlayer(
                        url = url,
                        title = loaded.name,
                        onClose = { playingUrl = null },
                        onToggleFullscreen = {
                            playerWindowState.placement = if (playerWindowState.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
                        },
                        onOpenExternally = {
                            runCatching { Desktop.getDesktop().browse(URI(url)) }
                                .onFailure { status = "Could not open stream URL: ${it.message}" }
                        },
                    )
                }
            }
        }

        if (detailLoading) CircularProgressIndicator()
    }
}


@Composable
private fun HomeCatalogCard(
    result: SearchResponse,
    section: String,
    provider: MainAPI?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(Modifier.width(176.dp).clickable(enabled = enabled, onClick = onClick)) {
        Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            PosterThumbnail(result.posterUrl, Modifier.fillMaxWidth().height(224.dp))
            Text(result.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            Text(provider?.name ?: section.substringBefore(" · "), color = MaterialTheme.colorScheme.primary, maxLines = 1)
            Text(listOfNotNull(result.type?.name, result.year?.toString(), result.quality?.name).joinToString(" · "),
                maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PosterThumbnail(url: String?, modifier: Modifier = Modifier) {
    SwingPanel(
        modifier = modifier,
        factory = {
            val label = JLabel("No poster").apply {
                horizontalAlignment = JLabel.CENTER
                verticalAlignment = JLabel.CENTER
                preferredSize = Dimension(104, 150)
            }
            if (!url.isNullOrBlank()) {
                Thread({
                    runCatching {
                        val connection = URL(url).openConnection()
                        connection.connectTimeout = 10000
                        connection.readTimeout = 15000
                        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36")
                        connection.getInputStream().use { ImageIO.read(it) }
                    }.getOrNull()?.let { image ->
                        val scaled = image.getScaledInstance(104, 150, Image.SCALE_SMOOTH)
                        SwingUtilities.invokeLater {
                            label.icon = ImageIcon(scaled)
                            label.text = ""
                        }
                    }
                }, "cloudstream-poster-loader").apply { isDaemon = true }.start()
            }
            JPanel(java.awt.BorderLayout()).apply { add(label, java.awt.BorderLayout.CENTER) }
        },
        update = {},
    )
}

@Composable
private fun NetflixDesktopPlayer(
    url: String,
    title: String,
    onClose: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenExternally: () -> Unit,
) {
    val player = rememberMediampPlayer()
    val state by player.state.collectAsState()
    val positionMs by player.currentPositionMillis.collectAsState()
    val mediaProperties by player.mediaProperties.collectAsState()
    val durationMs = mediaProperties?.durationMillis ?: 0L
    var seekValue by remember { mutableStateOf(0f) }
    var isSeeking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }

    LaunchedEffect(controlsVisible, isSeeking) {
        if (controlsVisible && !isSeeking) {
            delay(3500)
            controlsVisible = false
        }
    }

    DisposableEffect(player) {
        onDispose { player.close() }
    }

    LaunchedEffect(url) {
        error = null
        try {
            player.playUri(url, playWhenReady = true)
        } catch (failure: Throwable) {
            error = failure.message ?: failure::class.simpleName ?: "Unknown playback error"
        }
    }

    LaunchedEffect(positionMs, durationMs, isSeeking) {
        if (!isSeeking && durationMs > 0L) {
            seekValue = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF080808))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Move || event.type == PointerEventType.Enter) {
                            controlsVisible = true
                        }
                    }
                }
            }
    ) {
        MediampPlayerSurface(player, Modifier.fillMaxSize())

        if (controlsVisible) Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xB8000000)).padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("CLOUDSTREAM", color = Color(0xFFE50914), style = MaterialTheme.typography.labelLarge)
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onToggleFullscreen) { Text("⛶  Fullscreen", color = Color.White) }
                    TextButton(onClick = onClose) { Text("✕  Close", color = Color.White) }
                }
            }

            Spacer(Modifier.weight(1f))

            Column(
                Modifier.fillMaxWidth().background(Color(0xCC080808)).padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Slider(
                    value = seekValue,
                    onValueChange = {
                        seekValue = it
                        isSeeking = true
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0L) player.seekTo((durationMs * seekValue).toLong())
                        isSeeking = false
                    },
                    enabled = durationMs > 0L,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(formatDesktopPlayerTime(positionMs), color = Color.LightGray)
                        TextButton(onClick = { player.skip(-10_000L) }) { Text("−10s", color = Color.White) }
                        Button(onClick = {
                            if (state.playWhenReady) player.pause() else player.play()
                        }) {
                            Text(if (state.playWhenReady) "Pause" else "Play")
                        }
                        TextButton(onClick = { player.skip(30_000L) }) { Text("+30s", color = Color.White) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(formatDesktopPlayerTime(durationMs), color = Color.LightGray)
                        TextButton(onClick = onOpenExternally) { Text("Open externally", color = Color.White) }
                    }
                }
            }
        }

        if (state.mediaStatus == MediaStatus.Opening || state.isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                color = Color.White,
            )
        }

        val playerError = (state.mediaStatus as? MediaStatus.Error)?.error?.toString()
        (error ?: playerError)?.let { message ->
            Text(
                "Playback failed: $message",
                color = Color.White,
                modifier = Modifier.align(androidx.compose.ui.Alignment.Center).padding(28.dp),
            )
        }
    }
}

private fun chooseBestStream(streams: List<ExtractorLink>): ExtractorLink? {
    if (streams.isEmpty()) return null
    val cap = DesktopPlaybackPreferences.maxQuality
    val eligible = if (cap <= 0) streams else streams.filter { it.quality <= cap }.ifEmpty { streams }
    return eligible.maxByOrNull { it.quality }
}

private object DesktopPlaybackPreferences {
    private val preferences = Preferences.userNodeForPackage(DesktopPlaybackPreferences::class.java)
    var maxQuality: Int
        get() = preferences.getInt("maxPlaybackQuality", 0)
        set(value) { preferences.putInt("maxPlaybackQuality", value) }
}

private suspend fun extractLinks(
    provider: MainAPI?,
    data: String,
    streams: MutableList<ExtractorLink>,
    setExtracting: (Boolean) -> Unit,
    setStatus: (String) -> Unit,
) {
    if (provider == null) {
        setStatus("The provider for this title is no longer loaded.")
        return
    }
    setExtracting(true)
    streams.clear()
    setStatus("Extracting available streams…")
    try {
        val success = provider.loadLinks(
            data,
            false,
            subtitleCallback = {},
            callback = { link -> streams.add(link) },
        )
        setStatus(if (success && streams.isNotEmpty()) "Found ${streams.size} stream(s)." else "The provider did not return any playable streams.")
    } catch (error: Throwable) {
        setStatus("Stream extraction failed: ${error.message ?: error::class.simpleName}")
    } finally {
        setExtracting(false)
    }
}
@OptIn(InternalAPI::class)
@Composable
private fun ExtensionsPage() {
    val viewModel = remember {
        ExtensionsViewModel2(
            settings = AppSettings(),
            manager = DesktopRepositoryManager(),
        )
    }
    val state by viewModel.state.collectAsState()
    var repositoryUrl by remember { mutableStateOf("") }

    LaunchedEffect(viewModel) {
        viewModel.onAction(ExtensionsAction.Init)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Extensions", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Browse extension repositories and install packages supported by the desktop JVM runtime.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = repositoryUrl,
                onValueChange = { repositoryUrl = it },
                modifier = Modifier.weight(1f),
                label = { Text("Repository URL") },
                placeholder = { Text("https://…/repo.json") },
                singleLine = true,
            )
            Button(
                onClick = {
                    viewModel.onAction(ExtensionsAction.DownloadRepositoryWithDialog(repositoryUrl))
                },
                enabled = repositoryUrl.isNotBlank(),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text("Add repository")
            }
        }

        state.addDialog?.let { dialog ->
            Text(
                text = if (dialog.loading) "Loading repository…" else dialog.error?.message ?: "Repository loaded.",
                color = if (dialog.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text("Repositories", style = MaterialTheme.typography.titleLarge)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.repositories.data.values.toList(), key = { it.uuid.toString() }) { repository ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(repository.info.name, style = MaterialTheme.typography.titleMedium)
                        Text(repository.info.url, style = MaterialTheme.typography.bodySmall)
                        repository.info.description?.let { Text(it) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                viewModel.onAction(ExtensionsAction.SelectRepository(repository.uuid))
                            }) { Text("Show extensions") }
                            TextButton(onClick = {
                                viewModel.onAction(ExtensionsAction.ReloadRepository(repository.uuid))
                            }) { Text("Refresh") }
                            TextButton(onClick = {
                                viewModel.onAction(ExtensionsAction.DeleteRepository(repository.uuid))
                            }) { Text("Remove") }
                        }
                    }
                }
            }

            item {
                Text("Available extensions", style = MaterialTheme.typography.titleLarge)
            }
            items(state.plugins.data.values.toList(), key = { it.uuid.toString() }) { plugin ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(plugin.info.name, style = MaterialTheme.typography.titleMedium)
                            Text("Version ${plugin.info.version} · ${plugin.info.language ?: "Language unspecified"}")
                            plugin.info.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            val status = when (plugin.status) {
                                is PluginStatus.Downloading -> "Downloading…"
                                is PluginStatus.Failed -> "Failed: ${(plugin.status as PluginStatus.Failed).cause.message ?: "unknown error"}"
                                PluginStatus.Idle -> if (plugin.downloadLocation != null) "Installed" else "Available"
                            }
                            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (plugin.downloadLocation == null && plugin.source != null) {
                            Button(onClick = {
                                viewModel.onAction(ExtensionsAction.DownloadPlugin(plugin.uuid))
                            }) { Text("Install") }
                        } else if (plugin.downloadLocation != null) {
                            TextButton(onClick = {
                                viewModel.onAction(ExtensionsAction.DeletePlugin(plugin.uuid))
                            }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage() {
    val settings = rememberAppSettings()
    var autoPlay by remember { mutableStateOf(settings.player.autoPlayEnabled.get()) }
    var skipOpening by remember { mutableStateOf(settings.player.skipOpEnabled.get()) }
    var suggestions by remember { mutableStateOf(settings.ui.searchSuggestions.get()) }
    var proxy by remember { mutableStateOf(settings.general.jsdelivrProxy.get()) }
    var downloadPath by remember { mutableStateOf(settings.general.downloadPath.get()) }
    var qualityMenuExpanded by remember { mutableStateOf(false) }
    var maxQuality by remember { mutableStateOf(DesktopPlaybackPreferences.maxQuality) }

    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge)
        Text("Preferences are saved to your Windows profile and restored after restarting CloudStream.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Automatically play next episode", style = MaterialTheme.typography.titleMedium)
                Text("Continue to the next episode when available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = autoPlay, onCheckedChange = {
                autoPlay = it
                settings.player.autoPlayEnabled.set(it)
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Skip opening sequences", style = MaterialTheme.typography.titleMedium)
                Text("Use opening-skip metadata when a provider supplies it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = skipOpening, onCheckedChange = {
                skipOpening = it
                settings.player.skipOpEnabled.set(it)
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Search suggestions", style = MaterialTheme.typography.titleMedium)
                Text("Enable suggestions where supported by providers.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = suggestions, onCheckedChange = {
                suggestions = it
                settings.ui.searchSuggestions.set(it)
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Use jsDelivr proxy", style = MaterialTheme.typography.titleMedium)
                Text("Use the CDN proxy option for supported resources.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = proxy, onCheckedChange = {
                proxy = it
                settings.general.jsdelivrProxy.set(it)
            })
        }
        Text("Playback quality", style = MaterialTheme.typography.titleMedium)
        Text("Auto chooses the highest quality returned by the provider. You can set a maximum here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            Button(onClick = { qualityMenuExpanded = true }) {
                Text(if (maxQuality == 0) "Auto (best quality)" else "Up to ${maxQuality}p")
            }
            DropdownMenu(expanded = qualityMenuExpanded, onDismissRequest = { qualityMenuExpanded = false }) {
                listOf(0, 480, 720, 1080, 1440, 2160).forEach { quality ->
                    DropdownMenuItem(
                        text = { Text(if (quality == 0) "Auto (best quality)" else "Up to ${quality}p") },
                        onClick = { maxQuality = quality; DesktopPlaybackPreferences.maxQuality = quality; qualityMenuExpanded = false },
                    )
                }
            }
        }
        Text("Download folder", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = downloadPath,
            onValueChange = { downloadPath = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Folder path (blank uses the default)") },
            singleLine = true,
        )
        Button(onClick = { settings.general.downloadPath.set(downloadPath.trim()) }) {
            Text("Save download folder")
        }
    }
}

private fun formatDesktopPlayerTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}
