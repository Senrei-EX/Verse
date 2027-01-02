package com.mochyy.mochymusic.ui.screens.settings.storage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.constants.LocalSourceQualityTier
import com.mochyy.mochymusic.playback.LocalMapCandidate
import com.mochyy.mochymusic.playback.LocalMapScanResult
import com.mochyy.mochymusic.playback.LocalMusicSourceIndex
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import kotlinx.coroutines.launch

fun PopupSheetState.showLocalMusicMapSheet(
    index: LocalMusicSourceIndex,
    tier: LocalSourceQualityTier,
) {
    val selectedIds = mutableStateListOf<String>()
    var candidates by mutableStateOf<List<LocalMapCandidate>>(emptyList())
    var scanResult by mutableStateOf<LocalMapScanResult?>(null)
    var loading by mutableStateOf(true)
    var applying by mutableStateOf(false)

    show(
        buttonBar = {
            val scope = rememberCoroutineScope()
            val chosen = candidates.filter { it.song.id in selectedIds }
            SheetPillButton(
                text = when {
                    loading -> "Scanning /Music…"
                    applying -> "Mapping…"
                    candidates.isEmpty() -> "Close"
                    else -> "Apply Mapping (${chosen.size})"
                },
                enabled = !loading && !applying,
                onClick = {
                    if (candidates.isEmpty() || chosen.isEmpty()) {
                        dismiss()
                        return@SheetPillButton
                    }
                    applying = true
                    scope.launch {
                        val count = index.applyMappings(chosen)
                        TopToaster.show("Mapped $count song${if (count == 1) "" else "s"} to Offline")
                        applying = false
                        dismiss()
                    }
                },
            )
        },
    ) {
        LaunchedEffect(tier) {
            loading = true
            val result = index.scanCandidateMatchesWithDiagnostics(tier)
            scanResult = result
            candidates = result.candidates
            selectedIds.clear()
            selectedIds.addAll(result.candidates.map { it.song.id })
            loading = false
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            SheetLabel("Map /Music to Offline")
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    loading -> "Checking /Music against your Library with strict ±2s & version-tag matching…"
                    candidates.isEmpty() -> "No new matching local files found for the selected quality tier."
                    else -> "${candidates.size} match${if (candidates.size == 1) "" else "es"} found · ±2s strict match · zero file duplication"
                },
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
            )
            if (!loading) {
                scanResult?.let { r ->
                    val diagParts = buildList {
                        add("Checked ${r.eligibleCatalogSongs} Library songs")
                        if (r.skippedDuration > 0) add("${r.skippedDuration} duration >±2s")
                        if (r.skippedQuality > 0) add("${r.skippedQuality} below quality")
                        if (r.skippedArtistOrVersion > 0) add("${r.skippedArtistOrVersion} artist/version")
                        if (r.skippedNoTitle > 0) add("${r.skippedNoTitle} not in /Music")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = diagParts.joinToString(" · "),
                        color = Color.White.copy(alpha = 0.46f),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            when {
                loading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                candidates.isNotEmpty() -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (selectedIds.size == candidates.size) "Unselect all" else "Select all",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (selectedIds.size == candidates.size) {
                                        selectedIds.clear()
                                    } else {
                                        selectedIds.clear()
                                        selectedIds.addAll(candidates.map { it.song.id })
                                    }
                                }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        candidates.forEach { candidate ->
                            val checked = candidate.song.id in selectedIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MenuRowSurface)
                                    .clickable {
                                        if (checked) selectedIds.remove(candidate.song.id)
                                        else selectedIds.add(candidate.song.id)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (checked) Color.White else Color.White.copy(alpha = 0.14f)),
                                ) {
                                    if (checked) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.song.song.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${candidate.song.artists.joinToString { it.name }} · ${candidate.track.displayName}",
                                        color = Color.White.copy(alpha = 0.56f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = candidate.track.qualityLabel,
                                        color = Color.White.copy(alpha = 0.82f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
