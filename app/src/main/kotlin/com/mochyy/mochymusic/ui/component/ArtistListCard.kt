// ArtistListCard.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.resize

private val ArtistCardOuterShape by squarable { RoundedCornerShape(20.dp) }
private val ArtistCardItemClipShape by squarable { RoundedCornerShape(14.dp) }
private val ArtistCardFallbackShape by squarable { RoundedCornerShape(14.dp) }

@Composable
fun ArtistListCard(
    group: ArtistGroup,
    onClick: () -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val similarArtists = remember(group.items) {
        group.items.filterIsInstance<ArtistItem>().distinctBy { it.id }.take(4)
    }
    val displayItems = remember(group.items, similarArtists) {
        similarArtists.ifEmpty { group.items.take(4) }
    }
    val playlistCount = remember(group.items) {
        group.items.count { it is PlaylistItem }
    }
    val tintCovers = remember(group) {
        listOfNotNull(group.artistThumbnailUrl) + displayItems.take(2).mapNotNull { it.thumbnail }
    }
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant
    val rows = remember(displayItems) { displayItems.chunked(2) }

    Column(
        modifier = modifier
            .width(272.dp)
            .wrapContentHeight()
            .clip(ArtistCardOuterShape)
            .coverTintBackground(tintCovers, seed = group.artistName),
    ) {
        // Seed artist header -> navigates to artist/{id}/similar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(placeholderColor),
            ) {
                if (group.artistThumbnailUrl != null) {
                    AsyncImage(
                        model = group.artistThumbnailUrl.resize(256, 256),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.lookCover().fillMaxSize(),
                    )
                } else {
                    AlbumGradient(thumbnailUrl = null, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pc_hero_similar_to),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.58f),
                    maxLines = 1,
                )
                Text(
                    text = group.artistName,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.size(16.dp),
            )
        }

        // Borderless 2x2 grid of similar artists directly on the card tint
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
        ) {
            rows.forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    rowItems.forEach { item ->
                        val isArtist = item is ArtistItem
                        val avatarShape = if (isArtist) CircleShape else ArtistCardFallbackShape
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(ArtistCardItemClipShape)
                                .clickable { onItemClick(item) }
                                .padding(vertical = 2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(avatarShape)
                                    .background(placeholderColor),
                            ) {
                                val url = item.thumbnail
                                if (url != null) {
                                    AsyncImage(
                                        model = url.resize(256, 256),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.lookCover().fillMaxSize(),
                                    )
                                } else {
                                    AlbumGradient(thumbnailUrl = null, modifier = Modifier.fillMaxSize())
                                }
                            }
                            Spacer(modifier = Modifier.height(7.dp))
                            Text(
                                text = item.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.90f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (playlistCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(start = 20.dp, end = 18.dp, top = 14.dp, bottom = 16.dp),
            ) {
                Text(
                    text = pluralStringResource(R.plurals.home_featured_in_playlists, playlistCount, playlistCount),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(14.dp),
                )
            }
        } else {
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
