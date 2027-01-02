// VerseDownloadManager.kt
// BitChord-style TopBarDownloadButton + DownloadManagerSheet wired to Verse's DownloadUtil & Music/Verse/Downloaded auto-export.

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadService
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AutoExportDownloadsDefault
import com.mochyy.mochymusic.constants.AutoExportDownloadsKey
import com.mochyy.mochymusic.models.TransferBatch
import com.mochyy.mochymusic.models.TransferItem
import com.mochyy.mochymusic.models.TransferState
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.ui.player.menu.MenuSheetSurface
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberPreference

internal object VerseDownloadBadgeTracker {
    var seenSignature by mutableStateOf<String?>(null)
        private set

    fun signatureOf(batch: TransferBatch): String =
        batch.items.joinToString("|") { "${it.key}:${it.state.name}" }

    fun markSeen(batch: TransferBatch) {
        if (!batch.isEmpty && !batch.isRunning) {
            seenSignature = signatureOf(batch)
        }
    }

    fun isVisible(batch: TransferBatch): Boolean {
        if (batch.isEmpty) return false
        if (batch.isRunning) return true
        return seenSignature != signatureOf(batch)
    }
}

private val RingSize = 26.dp
private val GlyphInRing = 14.dp
private val GlyphSize = 20.dp
private val RowArtSize = 44.dp
private val ErrorTint = Color(0xFFFF6B6B)

/** BitChord-style top-bar download ring button for Verse. */
@Composable
fun VerseTopBarDownloadButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val downloadUtil = LocalDownloadUtil.current
    val batch by downloadUtil.batch.collectAsState()
    val allDownloads by downloadUtil.downloads.collectAsState()
    val activeDownloads = remember(allDownloads) {
        allDownloads.values.filter {
            it.state == Download.STATE_QUEUED ||
                it.state == Download.STATE_DOWNLOADING ||
                it.state == Download.STATE_RESTARTING
        }
    }
    val hasActiveInManager = activeDownloads.isNotEmpty()
    val busy = batch.isRunning || hasActiveInManager
    val visible = hasActiveInManager || VerseDownloadBadgeTracker.isVisible(batch)
    val failedCount = batch.items.count { it.state == TransferState.Failed }
    val targetProgress = when {
        batch.isRunning -> batch.fraction
        hasActiveInManager -> activeDownloads.map { (it.percentDownloaded.coerceAtLeast(0f) / 100f).coerceIn(0f, 1f) }.average().toFloat()
        else -> 1f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(300),
        label = "verseDownloadRingProgress",
    )
    val tint by animateColorAsState(
        targetValue = if (failedCount > 0 && !busy) ErrorTint else Color.White,
        animationSpec = tween(220),
        label = "verseDownloadRingTint",
    )

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandHorizontally(tween(260), expandFrom = Alignment.End) + fadeIn(tween(160, delayMillis = 100)),
        exit = fadeOut(tween(120)) + shrinkHorizontally(tween(220, delayMillis = 60), shrinkTowards = Alignment.End),
    ) {
        IconButton(onClick = onClick) {
            Box(contentAlignment = Alignment.Center) {
                if (busy) {
                    CircularProgressIndicator(
                        progress = { animatedProgress.coerceAtLeast(0.04f) },
                        modifier = Modifier.size(RingSize),
                        color = tint,
                        trackColor = tint.copy(alpha = 0.22f),
                        strokeWidth = 2.dp,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                    )
                }
                Icon(
                    imageVector = when {
                        failedCount > 0 && !busy -> Icons.Rounded.ErrorOutline
                        busy -> Icons.Rounded.ArrowDownward
                        else -> Icons.Rounded.DownloadDone
                    },
                    contentDescription = stringResource(R.string.verse_dl_title),
                    tint = tint,
                    modifier = Modifier.size(if (busy) GlyphInRing else GlyphSize),
                )
            }
        }
    }
}

/** BitChord-style Download Manager Sheet showing live per-track progress, retry, and cancel controls. */
@Composable
fun VerseDownloadManagerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val downloadUtil = LocalDownloadUtil.current
    val batch by downloadUtil.batch.collectAsState()
    val (autoExport) = rememberPreference(AutoExportDownloadsKey, defaultValue = AutoExportDownloadsDefault)

    val busy = batch.isRunning
    val failedCount = batch.items.count { it.state == TransferState.Failed }
    val doneCount = batch.doneCount
    val runningCount = batch.items.count { it.state == TransferState.Running }
    val queuedCount = batch.items.count { it.state == TransferState.Waiting }

    DisposableEffect(batch) {
        onDispose {
            if (!batch.isRunning && !batch.isEmpty) {
                VerseDownloadBadgeTracker.markSeen(batch)
            }
        }
    }

    val summary = when {
        batch.isEmpty -> stringResource(R.string.verse_dl_empty)
        busy -> listOfNotNull(
            if (runningCount > 0) "$runningCount downloading" else null,
            if (queuedCount > 0) "$queuedCount queued" else null,
            if (doneCount > 0) "$doneCount saved" else null,
            if (failedCount > 0) "$failedCount failed" else null,
        ).joinToString(" · ")
        failedCount > 0 -> "$doneCount saved · $failedCount failed"
        else -> "$doneCount saved"
    }

    MenuSheetSurface(onDismiss = onDismiss, halfDetent = 0.65f, fullDetent = 0.92f) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetHandleRoom())
                .navigationBarsPadding(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.verse_dl_title),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = summary,
                        color = if (failedCount > 0 && !busy) ErrorTint else Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!busy && failedCount > 0) {
                        SheetActionPill(
                            label = stringResource(R.string.verse_dl_retry_failed),
                            onClick = { downloadUtil.retryFailures(batch) },
                        )
                    }
                    if (busy) {
                        SheetActionPill(
                            label = stringResource(R.string.verse_dl_cancel_all),
                            onClick = {
                                downloadUtil.cancelPendingRetries()
                                batch.items
                                    .filter { it.state == TransferState.Waiting || it.state == TransferState.Running }
                                    .forEach { item ->
                                        runCatching {
                                            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, item.key, false)
                                        }
                                    }
                            },
                        )
                    } else if (!batch.isEmpty) {
                        SheetActionPill(
                            label = stringResource(R.string.verse_dl_clear),
                            onClick = {
                                VerseDownloadBadgeTracker.markSeen(batch)
                                onDismiss()
                            },
                        )
                    }
                }
            }

            if (busy) {
                LinearProgressIndicator(
                    progress = { batch.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .height(3.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.12f),
                modifier = Modifier.padding(top = 6.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
            ) {
                if (batch.isEmpty) {
                    Text(
                        text = stringResource(R.string.verse_dl_empty),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                } else {
                    batch.items.forEach { item ->
                        VerseDownloadRow(
                            item = item,
                            autoExport = autoExport,
                            onCancel = {
                                runCatching {
                                    DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, item.key, false)
                                }
                            },
                            onRetry = {
                                downloadUtil.retryFailures(TransferBatch(listOf(item)))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerseDownloadRow(
    item: TransferItem,
    autoExport: Boolean,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val settled = item.state == TransferState.Done || item.state == TransferState.Failed
    val failed = item.state == TransferState.Failed

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Box(modifier = Modifier.size(RowArtSize), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = item.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(RowArtSize)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.1f)),
            )
            if (settled) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(RowArtSize)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.48f)),
                ) {
                    Icon(
                        imageVector = if (failed) Icons.Rounded.ErrorOutline else Icons.Rounded.DownloadDone,
                        contentDescription = null,
                        tint = if (failed) ErrorTint else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Text(
                    text = item.subtitle,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            when (item.state) {
                TransferState.Waiting -> Text(
                    text = stringResource(R.string.verse_dl_queued),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
                TransferState.Running -> {
                    LinearProgressIndicator(
                        progress = { item.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (item.progress > 0f) {
                            stringResource(R.string.verse_dl_progress, (item.progress * 100).toInt())
                        } else {
                            stringResource(R.string.verse_dl_starting)
                        },
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                    )
                }
                TransferState.Done -> Text(
                    text = stringResource(if (autoExport) R.string.verse_dl_saved_folder else R.string.verse_dl_saved_cache),
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                )
                TransferState.Failed -> Text(
                    text = item.error?.takeIf { it.isNotBlank() } ?: stringResource(R.string.lib_transfer_failed),
                    color = ErrorTint,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        when {
            failed -> RowIconAction(Icons.Rounded.Refresh, stringResource(R.string.verse_dl_retry_failed), onRetry)
            !settled -> RowIconAction(Icons.Rounded.Close, stringResource(android.R.string.cancel), onCancel)
            else -> Spacer(Modifier.width(36.dp))
        }
    }
}

@Composable
private fun SheetActionPill(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text = label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RowIconAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp),
        )
    }
}
