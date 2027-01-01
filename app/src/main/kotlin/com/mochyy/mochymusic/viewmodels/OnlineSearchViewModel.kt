// OnlineSearchViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.HideVideoSongsKey
import com.mochyy.mochymusic.constants.HideYoutubeShortsKey
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.importer.ImportMatches
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.importer.ImportedTrack
import com.mochyy.mochymusic.importer.LinkImporter
import com.mochyy.mochymusic.importer.LinkSource
import com.mochyy.mochymusic.importer.ParsedImport
import com.mochyy.mochymusic.importer.TrackMatcher
import com.mochyy.mochymusic.models.ItemsPage
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.module.IntegrationArtist
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_ALBUM
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_SONG
import com.mochyy.mochymusic.module.catalog.SearchSummaryPage
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.filterExplicit
import com.mochyy.mochymusic.module.catalog.filterVideoSongs
import com.mochyy.mochymusic.module.catalog.filterYoutubeShorts
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.utils.VerseSmartSearch
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.SlotItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class OnlineSearchViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
    private val modules: com.mochyy.mochymusic.modules.SourceModules,
    private val database: com.mochyy.mochymusic.db.MusicDatabase,
) : ViewModel() {
    // navigation already decoded it, decoding again turned a typed + into a space
    val query = savedStateHandle.get<String>("query").orEmpty()
    var effectiveQuery by mutableStateOf(query)
        private set
    var correctedFromQuery by mutableStateOf<String?>(null)
        private set
    private var forceOriginalQuery = false

    val filter = MutableStateFlow<com.mochyy.mochymusic.module.catalog.SearchFilter?>(null)
    var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
    var summaryFailed by mutableStateOf(false)
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()
    val failedFilters = mutableStateMapOf<String, Boolean>()
    var albumsFromPopularSongs by mutableStateOf<List<Pair<AlbumItem, String>>>(emptyList())
        private set
    var lyricMatches by mutableStateOf<List<VerseSmartSearch.LyricSearchMatch>>(emptyList())
        private set

    /** non-null when an installed service module (Spotify, Apple Music, etc.) is replacing Mochy Search */
    var activeServiceId by mutableStateOf<String?>(null)
        private set
    var activeServiceName by mutableStateOf<String?>(null)
        private set
    var serviceResult by mutableStateOf<IntegrationSearchResult?>(null)
        private set
    var serviceSearching by mutableStateOf(false)
        private set
    var serviceFailed by mutableStateOf(false)
        private set
    var serviceBusyTrackKey by mutableStateOf<String?>(null)
        private set

    // Smart music URL detection (Spotify / Apple Music / Tidal / Deezer / SoundCloud / YouTube)
    val detectedLinkSource: LinkSource? = LinkImporter.detect(query)
    var resolvedLink by mutableStateOf<ParsedImport?>(null)
        private set
    var resolvingLink by mutableStateOf(false)
        private set

    /** every source search can switch between, from the app graph's search stack, the first one being where it opens */
    private val audioProviders = modules.searchable()
    val sources = (AppRoutes.searchSources().map { id -> id to sourceName(id) } + audioProviders).distinctBy { it.first }
    val originalProvider = savedStateHandle.get<String>("provider")
    val webProvider get() = audioProviders.firstOrNull { it.first == selectedSource }

    var selectedSource by mutableStateOf(originalProvider?.takeIf { id -> sources.any { it.first == id } } ?: sources.firstOrNull()?.first ?: SlotItems.Catalog)
        private set

    private var searchJob: Job? = null
    private var pageJob: Job? = null
    private var prefetchJob: Job? = null

    init {
        if (detectedLinkSource != null && !OfflineMode.isOn) {
            viewModelScope.launch {
                resolvingLink = true
                resolvedLink = withContext(Dispatchers.IO) {
                    runCatching { LinkImporter.fetch(query) }.getOrNull()
                }
                resolvingLink = false
            }
        } else if (VerseSmartSearch.looksLikeLyricQuery(query)) {
            launchLyricSearch()
        }
        start(selectedSource)
    }

    fun searchOriginalInstead() {
        forceOriginalQuery = true
        correctedFromQuery = null
        effectiveQuery = query
        summaryPage = null
        summaryFailed = false
        viewStateMap.clear()
        failedFilters.clear()
        albumsFromPopularSongs = emptyList()
        start(selectedSource)
    }

    /** runs the same search on another source from the stack, the chips above the results */
    fun selectSource(id: String) {
        if (id == selectedSource) return
        pageJob?.cancel()
        prefetchJob?.cancel()
        filter.value = null
        failedFilters.clear()
        summaryFailed = false
        serviceSearching = false
        serviceFailed = false
        selectedSource = id
        serviceResult = null
        summaryPage = null
        viewStateMap.clear()
        start(id)
    }

    private fun sourceName(id: String): String =
        if (AppRoutes.isService(id)) ServiceIntegrationBackend.module(id)?.info?.name ?: id
        else CatalogBackend.activeProviderName.value ?: "YouTube Music"

    private fun start(source: String) {
        searchJob?.cancel()
        activeServiceId = null
        activeServiceName = null
        if (webProvider != null) return
        searchJob = viewModelScope.launch {
            val activeMod = if (AppRoutes.isService(source)) ServiceIntegrationBackend.module(source) else null
            if (activeMod != null) {
                activeServiceId = activeMod.serviceId
                activeServiceName = activeMod.info.name
                serviceSearching = true
                serviceFailed = false
                var attempt = 0
                var found: IntegrationSearchResult? = null
                while (attempt < 2 && found == null) {
                    found = withContext(Dispatchers.IO) {
                        runCatching { activeMod.search(query, limit = 25) }.getOrNull()
                    }
                    if (found == null && attempt == 0) delay(400)
                    attempt++
                }
                if (found != null) {
                    serviceResult = found
                    serviceFailed = false
                } else {
                    serviceResult = null
                    serviceFailed = true
                }
                serviceSearching = false
                return@launch
            }
            activeServiceId = null
            activeServiceName = null

            filter.collectLatest { activeFilter ->
                loadFilter(activeFilter)
            }
        }
    }

    fun retry() {
        if (activeServiceId != null) {
            serviceFailed = false
            serviceResult = null
            start(selectedSource)
            return
        }
        val activeFilter = filter.value
        if (activeFilter == null) {
            summaryFailed = false
        } else {
            failedFilters[activeFilter.value] = false
        }
        start(selectedSource)
    }

    private suspend fun tryTypoCorrection(): String? {
        if (forceOriginalQuery || detectedLinkSource != null || correctedFromQuery != null || OfflineMode.isOn) return null
        val suggestions = CatalogBackend.searchSuggestions(query).getOrNull()?.queries.orEmpty()
        return suggestions.firstOrNull { VerseSmartSearch.isCloseCorrection(query, it) }
    }

    private fun computeAlbumsFromSongs(songs: List<SongItem>) {
        // Strictly top 3 popular/official tracks only, skipping eponymous 1-track singles
        val found = ArrayList<Pair<AlbumItem, String>>(2)
        val seenIds = HashSet<String>()
        for (song in songs.take(3)) {
            val album = song.album ?: continue
            if (album.id.isBlank() || album.id in seenIds) continue
            if (VerseSmartSearch.fuzzyMatchScore(effectiveQuery, song.title) < 52f) continue
            if (VerseSmartSearch.normalize(album.name) == VerseSmartSearch.normalize(song.title)) continue
            seenIds.add(album.id)
            found.add(
                AlbumItem(
                    browseId = album.id,
                    playlistId = "",
                    title = album.name,
                    artists = song.artists,
                    thumbnail = song.thumbnail,
                    explicit = song.explicit,
                ) to song.title,
            )
            if (found.size >= 2) break
        }
        albumsFromPopularSongs = found
    }

    private fun launchLyricSearch() {
        val q = query.trim()
        viewModelScope.launch(Dispatchers.IO) {
            val merged = ArrayList<VerseSmartSearch.LyricSearchMatch>()
            val seen = HashSet<String>()
            // 1. Instant offline local lyrics & saved translations search
            runCatching {
                val entities = database.searchLyricsEntities(q, 8)
                if (entities.isNotEmpty()) {
                    val byId = entities.associateBy { it.id }
                    val songs = database.songsByIds(entities.map { it.id }).first()
                    for (song in songs) {
                        val ent = byId[song.id] ?: continue
                        val hit = VerseSmartSearch.extractLyricSnippet(ent.lyrics, q)
                            ?: VerseSmartSearch.extractLyricSnippet(ent.translatedLyrics, q)
                            ?: continue
                        val artist = song.artists.joinToString(", ") { it.name }
                        val key = "${song.title.lowercase()}|${artist.lowercase()}"
                        if (key in seen) continue
                        seen.add(key)
                        merged.add(
                            VerseSmartSearch.LyricSearchMatch(
                                trackName = song.title,
                                artistName = artist,
                                albumName = song.album?.title,
                                snippet = hit.first,
                                score = hit.second,
                                localSongId = song.id,
                            ),
                        )
                    }
                    if (merged.isNotEmpty()) {
                        val snapshot = merged.sortedByDescending { it.score }.take(4)
                        withContext(Dispatchers.Main) { lyricMatches = snapshot }
                    }
                }
            }
            // 2. Online LRCLIB lyric phrase match
            if (!OfflineMode.isOn) {
                val online = VerseSmartSearch.searchLrclibByLyrics(q)
                if (online.isNotEmpty()) {
                    for (m in online) {
                        val key = "${m.trackName.lowercase()}|${m.artistName.lowercase()}"
                        if (seen.add(key)) merged.add(m)
                    }
                    val snapshot = merged.sortedByDescending { it.score }.take(4)
                    withContext(Dispatchers.Main) { lyricMatches = snapshot }
                }
            }
        }
    }

    fun playLyricMatch(match: VerseSmartSearch.LyricSearchMatch, playerConnection: PlayerConnection) {
        viewModelScope.launch(Dispatchers.IO) {
            if (match.localSongId != null) {
                val local = database.song(match.localSongId).first()
                if (local != null) {
                    withContext(Dispatchers.Main) {
                        if (local.song.isLocal) {
                            playerConnection.playQueue(ListQueue(title = local.title, items = listOf(local.toMediaItem())))
                        } else {
                            playerConnection.playQueue(YouTubeQueue.radio(local.toMediaMetadata()))
                        }
                    }
                    return@launch
                }
            }
            val found = CatalogBackend.search("${match.trackName} ${match.artistName}".trim(), FILTER_SONG)
                .getOrNull()?.items?.filterIsInstance<SongItem>()?.firstOrNull()
            if (found != null) {
                withContext(Dispatchers.Main) {
                    playerConnection.playQueue(YouTubeQueue.radio(found.toMediaMetadata()))
                }
            } else {
                TopToaster.show(context.getString(R.string.search_no_results))
            }
        }
    }

    private suspend fun loadFilter(activeFilter: com.mochyy.mochymusic.module.catalog.SearchFilter?) {
        if (activeFilter == null) {
            if (summaryPage != null) return
            summaryFailed = false
            var attempt = 0
            var lastError: Throwable? = null
            while (attempt < 2) {
                val res = CatalogBackend.searchSummary(effectiveQuery).also { currentCoroutineContext().ensureActive() }
                if (res.isSuccess) {
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                    val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
                    var page = res.getOrThrow()
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts)
                        .withoutRepeats()
                    val allItems = page.summaries.flatMap { it.items }
                    val topFuzzy = allItems.take(5).maxOfOrNull { item ->
                        val artistText = if (item is SongItem) item.artists.joinToString(" ") { it.name } else ""
                        VerseSmartSearch.fuzzyMatchScore(effectiveQuery, item.title, artistText)
                    } ?: 0f
                    if (allItems.isEmpty() || topFuzzy < 48f) {
                        val corrected = tryTypoCorrection()
                        if (corrected != null) {
                            val rescued = CatalogBackend.searchSummary(corrected).getOrNull()
                                ?.filterExplicit(hideExplicit)
                                ?.filterVideoSongs(hideVideoSongs)
                                ?.filterYoutubeShorts(hideYoutubeShorts)
                                ?.withoutRepeats()
                            if (rescued != null && rescued.summaries.any { it.items.isNotEmpty() }) {
                                correctedFromQuery = query
                                effectiveQuery = corrected
                                viewStateMap.clear()
                                page = rescued
                            }
                        }
                    }
                    // Keep original studio recordings above unsolicited sped-up/karaoke/remix uploads
                    page = page.copy(
                        summaries = page.summaries.map { section ->
                            if (section.items.all { it is SongItem }) {
                                section.copy(items = VerseSmartSearch.rerankSongs(effectiveQuery, section.items))
                            } else {
                                section
                            }
                        },
                    )
                    summaryFailed = false
                    summaryPage = page
                    prefetchMusicFilter()
                    return
                } else {
                    lastError = res.exceptionOrNull()
                    if (attempt == 0) delay(400)
                }
                attempt++
            }
            summaryFailed = true
            lastError?.let { reportException(it) }
        } else {
            val key = activeFilter.value
            if (viewStateMap[key] != null) return
            failedFilters[key] = false
            var attempt = 0
            var lastError: Throwable? = null
            while (attempt < 2) {
                val res = CatalogBackend.search(effectiveQuery, activeFilter).also { currentCoroutineContext().ensureActive() }
                if (res.isSuccess) {
                    var result = res.getOrThrow()
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                    val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
                    if (result.items.isEmpty() && correctedFromQuery == null) {
                        val corrected = tryTypoCorrection()
                        if (corrected != null) {
                            val rescued = CatalogBackend.search(corrected, activeFilter).getOrNull()
                            if (rescued != null && rescued.items.isNotEmpty()) {
                                correctedFromQuery = query
                                effectiveQuery = corrected
                                result = rescued
                            }
                        }
                    }
                    val filtered = result.items
                        .distinctBy { it.id }
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts)
                    val finalItems = if (activeFilter == FILTER_SONG) {
                        VerseSmartSearch.rerankSongs(effectiveQuery, filtered).also { ranked ->
                            computeAlbumsFromSongs(ranked.filterIsInstance<SongItem>())
                        }
                    } else {
                        filtered
                    }
                    failedFilters[key] = false
                    viewStateMap[key] = ItemsPage(finalItems, result.continuation)
                    if (activeFilter == FILTER_ALBUM && albumsFromPopularSongs.isEmpty()) {
                        prefetchMusicFilter()
                    }
                    return
                } else {
                    lastError = res.exceptionOrNull()
                    if (attempt == 0) delay(400)
                }
                attempt++
            }
            failedFilters[key] = true
            lastError?.let { reportException(it) }
        }
    }

    // Quietly warm the Music tab after All loads so switching tabs feels instantaneous
    private fun prefetchMusicFilter() {
        val songKey = FILTER_SONG.value
        if (OfflineMode.isOn || !CatalogBackend.isAvailable.value || viewStateMap[songKey] != null || prefetchJob?.isActive == true) return
        prefetchJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val result = CatalogBackend.search(effectiveQuery, FILTER_SONG).getOrNull() ?: return@runCatching
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
                val ranked = VerseSmartSearch.rerankSongs(
                    effectiveQuery,
                    result.items
                        .distinctBy { it.id }
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts),
                )
                val page = ItemsPage(ranked, result.continuation)
                withContext(Dispatchers.Main) {
                    if (viewStateMap[songKey] == null) viewStateMap[songKey] = page
                    if (albumsFromPopularSongs.isEmpty()) {
                        computeAlbumsFromSongs(ranked.filterIsInstance<SongItem>())
                    }
                }
            }
        }
    }

    fun playResolvedTrack(track: ImportedTrack, playerConnection: PlayerConnection) {
        val ytItem = track.ytItem
        if (ytItem != null) {
            playerConnection.playQueue(YouTubeQueue.radio(ytItem.toMediaMetadata()))
            return
        }
        val videoId = track.videoId
        if (!videoId.isNullOrBlank()) {
            playerConnection.playQueue(YouTubeQueue.radio(videoId))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val found = CatalogBackend.search("${track.title} ${track.artist}".trim(), FILTER_SONG)
                .getOrNull()?.items?.filterIsInstance<SongItem>()?.firstOrNull()
            if (found != null) {
                withContext(Dispatchers.Main) {
                    playerConnection.playQueue(YouTubeQueue.radio(found.toMediaMetadata()))
                }
            } else {
                TopToaster.show(context.getString(R.string.search_no_results))
            }
        }
    }

    // youtube sometimes lists the same song twice in one section, and two rows with one key closed the app
    private fun SearchSummaryPage.withoutRepeats() =
        copy(summaries = summaries.map { section -> section.copy(items = section.items.distinctBy { it.id }) })

    fun loadMore() {
        if (activeServiceId != null || webProvider != null || pageJob?.isActive == true) return
        val filter = filter.value?.value
        pageJob = viewModelScope.launch {
            if (filter == null) return@launch
            val viewState = viewStateMap[filter] ?: return@launch
            val continuation = viewState.continuation
            if (continuation != null) {
                val searchResult =
                    CatalogBackend.searchContinuation(continuation).getOrNull() ?: return@launch
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
                currentCoroutineContext().ensureActive()
                val newItems = searchResult.items
                    .filterExplicit(hideExplicit)
                    .filterVideoSongs(hideVideoSongs)
                    .filterYoutubeShorts(hideYoutubeShorts)
                viewStateMap[filter] = ItemsPage(
                    (viewState.items + newItems).distinctBy { it.id },
                    searchResult.continuation.takeUnless { it == continuation }
                )
            }
        }
    }

    fun playServiceTrack(track: IntegrationTrack, playerConnection: PlayerConnection) {
        val serviceId = activeServiceId ?: return
        val importSource = importSourceOf(serviceId)
        val key = trackKey(track)
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { serviceBusyTrackKey = key }
            try {
                val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), importSource) else null
                val songItem = try {
                    ServiceHomeProvider.toPlayableSongItem(track, serviceId, matcher, context.getString(R.string.unknown))
                } finally {
                    matcher?.flush()
                }
                withContext(Dispatchers.Main) {
                    if (CatalogBackend.isAvailable.value && !songItem.id.startsWith("svc:")) {
                        playerConnection.playQueue(YouTubeQueue.radio(songItem.toMediaMetadata()))
                    } else {
                        playerConnection.playQueue(
                            ListQueue(title = track.title, items = listOf(songItem.toMediaItem())),
                        )
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    if (serviceBusyTrackKey == key) serviceBusyTrackKey = null
                }
            }
        }
    }

    fun startServiceRadio(seed: IntegrationTrack, playerConnection: PlayerConnection) {
        val serviceId = activeServiceId ?: return
        val serviceName = activeServiceName ?: serviceId
        val importSource = importSourceOf(serviceId)
        val key = trackKey(seed)
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { serviceBusyTrackKey = key }
            try {
                val recs = ServiceIntegrationBackend.recommendations(
                    serviceId = serviceId,
                    seedTracks = listOfNotNull(seed.id),
                    limit = 16,
                )
                val candidates = (listOf(seed) + recs).distinctBy { it.id ?: "${it.title}|${it.artist}" }
                val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), importSource) else null
                val gate = Semaphore(4)
                val items = try {
                    coroutineScope {
                        candidates.take(15).map { t ->
                            async { gate.withPermit { ServiceHomeProvider.toPlayableSongItem(t, serviceId, matcher, context.getString(R.string.unknown)) } }
                        }.awaitAll().distinctBy { it.id }
                    }
                } finally {
                    matcher?.flush()
                }
                if (items.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        playerConnection.playQueue(
                            ListQueue(
                                title = context.getString(R.string.radio_queue_title, seed.title),
                                items = items.map { it.toMediaItem() },
                            ),
                        )
                    }
                    TopToaster.show(
                        context.resources.getQuantityString(R.plurals.msg_radio_started_tracks, items.size, serviceName, items.size),
                        thumbnail = seed.artworkUrl,
                    )
                }
            } finally {
                withContext(Dispatchers.Main) {
                    if (serviceBusyTrackKey == key) serviceBusyTrackKey = null
                }
            }
        }
    }

    fun startArtistRadio(artist: IntegrationArtist, playerConnection: PlayerConnection) {
        val serviceId = activeServiceId ?: return
        val serviceName = activeServiceName ?: serviceId
        val importSource = importSourceOf(serviceId)
        val key = "artist:${artist.id}"
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) { serviceBusyTrackKey = key }
            try {
                val recs = ServiceIntegrationBackend.recommendations(
                    serviceId = serviceId,
                    seedArtists = listOf(artist.id),
                    limit = 16,
                )
                val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), importSource) else null
                val gate = Semaphore(4)
                val items = try {
                    coroutineScope {
                        recs.take(15).map { t ->
                            async { gate.withPermit { ServiceHomeProvider.toPlayableSongItem(t, serviceId, matcher, context.getString(R.string.unknown)) } }
                        }.awaitAll().distinctBy { it.id }
                    }
                } finally {
                    matcher?.flush()
                }
                if (items.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        playerConnection.playQueue(
                            ListQueue(
                                title = context.getString(R.string.radio_queue_title, artist.name),
                                items = items.map { it.toMediaItem() },
                            ),
                        )
                    }
                    TopToaster.show(
                        context.getString(R.string.msg_radio_started_artist, artist.name, serviceName),
                        thumbnail = artist.artworkUrl,
                    )
                }
            } finally {
                withContext(Dispatchers.Main) {
                    if (serviceBusyTrackKey == key) serviceBusyTrackKey = null
                }
            }
        }
    }

    fun trackKey(track: IntegrationTrack): String = "${track.id ?: track.title}|${track.artist}"

    private fun importSourceOf(serviceId: String): ImportSource = when (serviceId) {
        ServiceIds.SPOTIFY -> ImportSource.SPOTIFY
        ServiceIds.APPLE_MUSIC -> ImportSource.APPLE_MUSIC
        ServiceIds.NAVIDROME -> ImportSource.NAVIDROME
        else -> ImportSource.OTHER
    }
}
