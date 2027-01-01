package com.mochyy.mochymusic.ui.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.modules.web.ProviderCatalog
import com.mochyy.mochymusic.modules.web.ProviderRow
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.SongSwipeBox
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.playNextSwipeAction
import com.mochyy.mochymusic.ui.component.queueSwipeAction
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun ProviderResults(
    provider: String,
    query: String,
    top: Dp,
    bottom: Dp,
    typing: Boolean = false,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    extra: Dp = 0.dp,
) {
    val connection = LocalPlayerConnection.current ?: return
    val modules = connection.service.sourceModules
    val entries by modules.entries.collectAsState()
    val source = remember(entries, provider) { entries.find { it.id == provider && it.enabled }?.module }
    val hideExplicit by rememberPreference(HideExplicitKey, false)
    var page by remember(provider, query) { mutableStateOf<Pair<String, String>?>(null) }
    var title by remember(provider, query) { mutableStateOf(query) }
    var retry by remember { mutableIntStateOf(0) }
    var rows by remember(source, query, page, retry, hideExplicit) { mutableStateOf<List<ProviderRow>?>(null) }
    var rescuedQuery by remember(source, query, page, retry) { mutableStateOf<String?>(null) }
    var error by remember(source, query, page, retry) { mutableStateOf(false) }
    val target = page
    LaunchedEffect(source, query, target, retry, hideExplicit) {
        listState.scrollToItem(0)
        if (query.isBlank() || source == null) return@LaunchedEffect
        if (typing && target == null) delay(220)
        try {
            val outcome = withContext(Dispatchers.IO) {
                var usedCorrection: String? = null
                var matches = modules.searchCatalog(provider, query.trim(), target)
                    .filterNot { hideExplicit && it.explicit }.distinctBy { it.track.id }
                if (matches.isEmpty() && target == null && !com.mochyy.mochymusic.utils.OfflineMode.isOn) {
                    val corrected = com.mochyy.mochymusic.backend.CatalogBackend.searchSuggestions(query.trim())
                        .getOrNull()?.queries
                        ?.firstOrNull { com.mochyy.mochymusic.utils.VerseSmartSearch.isCloseCorrection(query.trim(), it) }
                    if (corrected != null) {
                        val retryMatches = modules.searchCatalog(provider, corrected, null)
                            .filterNot { hideExplicit && it.explicit }.distinctBy { it.track.id }
                        if (retryMatches.isNotEmpty()) {
                            matches = retryMatches
                            usedCorrection = corrected
                        }
                    }
                }
                val sorted = if (target != null) matches else {
                    val matchQuery = usedCorrection ?: query
                    matches.sortedByDescending { item ->
                        com.mochyy.mochymusic.utils.VerseSmartSearch.fuzzyMatchScore(
                            matchQuery,
                            item.track.title,
                            item.track.artist,
                        )
                    }
                }
                sorted to usedCorrection
            }
            rows = outcome.first
            rescuedQuery = outcome.second
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            error = true
        }
    }
    BackHandler(enabled = page != null) { page = null }
    val results = rows
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = top + extra, bottom = bottom + 24.dp),
    ) {
        if (target != null) item {
            Text("‹  $title", color = SearchColors.Primary, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().clickable { page = null }.padding(18.dp))
        }
        val rescued = rescuedQuery
        if (target == null && rescued != null) item(key = "provider_typo_pill") {
            Box(
                modifier = Modifier
                    .padding(horizontal = SearchHorizontalPadding, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_showing_results_for, rescued),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        when {
            source == null || error -> item {
                SearchStatusMessage(stringResource(R.string.module_search_failed), stringResource(R.string.aa_try_again)) { retry++ }
            }
            query.isBlank() -> item { SearchStatusMessage(stringResource(R.string.search_service_placeholder, source.info.name)) }
            results == null -> item { SearchPillLoader() }
            results.isEmpty() -> item { SearchStatusMessage(stringResource(R.string.search_no_results)) }
            else -> {
                val artist = results.firstOrNull { !it.artistId.isNullOrBlank() &&
                    it.track.artist.equals(query.trim(), ignoreCase = true) }.takeIf { target == null }
                if (target == null) item {
                    SearchSectionHeader(title = stringResource(R.string.search_top_result), ruleAbove = false)
                }
                if (artist != null) item {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            title = artist.track.artist
                            page = "artist" to requireNotNull(artist.artistId)
                        }.padding(SearchHorizontalPadding, 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.artist), null, tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(50)).background(SearchColors.TileHigh).padding(12.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(artist.track.artist, color = SearchColors.Primary, style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.artist) + " ›", color = SearchColors.Secondary)
                    }
                    SearchSectionHeader(title = stringResource(R.string.songs), ruleAbove = true)
                }
                itemsIndexed(results, key = { _, row -> row.track.id }) { index, row ->
                    val track = row.track
                    val hero = target == null && index == 0 && artist == null
                    val menuState = LocalMenuState.current
                    val playNextLabel = stringResource(R.string.provider_added_play_next)
                    val addQueueLabel = stringResource(R.string.provider_added_queue)
                    val mediaItem = remember(provider, row) { providerRowToMediaItem(provider, row) }
                    val surface = if (hero) Modifier.padding(horizontal = SearchHorizontalPadding)
                        .clip(RoundedCornerShape(22.dp)).background(Brush.horizontalGradient(listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), SearchColors.TileHigh,
                        ))) else Modifier
                    SongSwipeBox(
                        library = { playNextSwipeAction { mediaItem } },
                        queue = { queueSwipeAction { mediaItem } },
                    ) {
                        Row(
                            surface.fillMaxWidth().clickable {
                                val songs = results.map { item -> providerRowToMediaItem(provider, item) }
                                connection.playQueue(ListQueue(title = if (target == null) query else title, items = songs, startIndex = index))
                            }.padding(horizontal = SearchHorizontalPadding, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!track.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = track.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(if (hero) 72.dp else 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SearchColors.TileHigh),
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(if (hero) 72.dp else 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SearchColors.TileHigh),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.music_note),
                                        contentDescription = null,
                                        tint = SearchColors.Secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = SearchColors.Primary, fontWeight = FontWeight.SemiBold,
                                    style = if (hero) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                    maxLines = if (hero) 2 else 1, overflow = TextOverflow.Ellipsis)
                                Credit(track.artist, row.artistId) { title = track.artist; page = "artist" to it }
                                if (hero || !row.albumId.isNullOrBlank()) track.album?.let { album -> Credit(album, row.albumId) { title = album; page = "album" to it } }
                            }
                            row.badge?.let { badge ->
                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        badge,
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        menuState.show {
                                            Column(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    track.title,
                                                    color = SearchColors.Primary,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    track.artist,
                                                    color = SearchColors.Secondary,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(SearchColors.TileHigh)
                                                        .clickable {
                                                            menuState.dismiss()
                                                            connection.playNext(mediaItem)
                                                            TopToaster.show(playNextLabel, thumbnail = track.thumbnailUrl)
                                                        }
                                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(painterResource(R.drawable.swipe_play_next), null, tint = SearchColors.Primary, modifier = Modifier.size(20.dp))
                                                    Spacer(Modifier.width(12.dp))
                                                    Text(stringResource(R.string.play_next), color = SearchColors.Primary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(SearchColors.TileHigh)
                                                        .clickable {
                                                            menuState.dismiss()
                                                            connection.addToQueue(mediaItem)
                                                            TopToaster.show(addQueueLabel, thumbnail = track.thumbnailUrl)
                                                        }
                                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(painterResource(R.drawable.queue_music), null, tint = SearchColors.Primary, modifier = Modifier.size(20.dp))
                                                    Spacer(Modifier.width(12.dp))
                                                    Text(stringResource(R.string.add_to_queue), color = SearchColors.Primary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.more_vert),
                                    contentDescription = null,
                                    tint = SearchColors.Secondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (hero && results.size > 1) {
                        SearchSectionHeader(title = stringResource(R.string.songs), ruleAbove = false)
                    } else if (!hero) SearchRule(horizontalPadding = SearchHorizontalPadding)
                }
            }
        }
    }
}

private fun providerRowToMediaItem(provider: String, row: ProviderRow) =
    MediaMetadata(
        id = ProviderCatalog.mediaId(provider, row.track.id),
        title = row.track.title,
        artists = listOf(MediaMetadata.Artist(null, row.track.artist)),
        duration = row.track.durationMs?.div(1000)?.toInt() ?: -1,
        thumbnailUrl = row.track.thumbnailUrl,
        explicit = row.explicit,
    ).toMediaItem()

@Composable
private fun Credit(text: String, id: String?, open: (String) -> Unit) {
    if (text.isBlank()) return
    val linked = !id.isNullOrBlank()
    Text(if (linked) "$text  ›" else text, color = SearchColors.Secondary, maxLines = 1,
        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
        modifier = if (linked) Modifier.clickable { open(requireNotNull(id)) }.padding(vertical = 5.dp) else Modifier)
}
