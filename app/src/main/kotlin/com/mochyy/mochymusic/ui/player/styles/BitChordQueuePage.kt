// BitChordQueuePage.kt
// Fullscreen Queue page for BitChord player style:
// - Smooth cover morph transition from BitChord artwork to Flagship header thumbnail (via PlayerPages + FlyingCover)
// - Mochy Flagship bottom-right 3-button stack (Chevron ^ + Shuffle + Infinite Queue) wired to ExpandMenuOverlay
// - Scroll-down auto-hide into fullscreen queue & scroll-up/tap wake via PageControls(mayHide = true)

package com.mochyy.mochymusic.ui.player.styles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.BitChordBackdropMode
import com.mochyy.mochymusic.constants.BitChordBackdropModeKey
import com.mochyy.mochymusic.constants.InfiniteQueueKey
import com.mochyy.mochymusic.constants.PlayerBackgroundStyle
import com.mochyy.mochymusic.constants.PlayerBackgroundStyleKey
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.player.ButtonFill
import com.mochyy.mochymusic.ui.player.ButtonLit
import com.mochyy.mochymusic.ui.player.LyricsHeaderArtSize
import com.mochyy.mochymusic.ui.player.LyricsHeaderArtTopFromStatusBar
import com.mochyy.mochymusic.ui.player.LyricsHeaderArtX
import com.mochyy.mochymusic.ui.player.PageControls
import com.mochyy.mochymusic.ui.player.PlayerProgressSlider
import com.mochyy.mochymusic.ui.player.PlayerTransportRow
import com.mochyy.mochymusic.ui.player.PressScaleActionButton
import com.mochyy.mochymusic.ui.player.QueueScreen
import com.mochyy.mochymusic.ui.player.customize.PlayerBackgroundPreview
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

@Composable
internal fun BitChordQueuePage(
    open: Boolean,
    onClose: () -> Unit,
    pages: PlayerPages,
    overlayControls: StyleLyricsOverlayControls,
    actions: StyleActions? = null,
    modifier: Modifier = Modifier,
    onCoveredChange: (Boolean) -> Unit = {},
) {
    val motion = rememberPageMotions(pages, QueuePageName, open) { pages.big != null }
    if (open) BackHandler(onBack = {
        if (overlayControls.isExpandMenuOpen()) overlayControls.onToggleExpandMenu() else onClose()
    })
    val currentOnCovered by rememberUpdatedState(onCoveredChange)
    LaunchedEffect(motion) {
        snapshotFlow { motion.shown.value >= 0.999f && !motion.isFlying }
            .collect { currentOnCovered(it) }
    }
    val visible by remember(open, motion) {
        derivedStateOf { open || motion.isPeeking || motion.isDragging || motion.isFlying || motion.shown.value >= 0.001f }
    }
    if (!visible) return
    val pageScope = rememberCoroutineScope()

    val connection = LocalPlayerConnection.current ?: return
    val track by connection.uiState.trackInfo.collectAsState()
    val playingMeta by connection.mediaMetadata.collectAsState()
    val transport by connection.uiState.transportState.collectAsState()
    val (infiniteQueue) = rememberPreference(InfiniteQueueKey, defaultValue = true)
    val context = LocalContext.current
    val density = LocalDensity.current
    val headerArtRequest = remember(context, track.thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(track.thumbnailUrl)
            .crossfade(false)
            .build()
    }
    val playerHaptics = LocalMochyHaptics.current
    val nav = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()

    val backgroundStyle by rememberEnumPreference(
        PlayerBackgroundStyleKey,
        PlayerBackgroundStyle.COVER_GRADIENT,
    )
    val bitChordBackdropMode by rememberEnumPreference(
        BitChordBackdropModeKey,
        BitChordBackdropMode.ARTWORK_MESH,
    )
    val pureBlackQueue = bitChordBackdropMode == BitChordBackdropMode.PURE_BLACK ||
        LookTheme.noCoverTint || LookTheme.noGrey || LookTheme.treeQueue

    val pageControls = remember { PageControls(mayHide = true) }
    LaunchedEffect(open) {
        if (open) {
            pageControls.hidden = false
            pageControls.wake()
        }
    }
    val expandMenuOpen = overlayControls.isExpandMenuOpen()
    LaunchedEffect(expandMenuOpen) {
        if (expandMenuOpen) {
            pageControls.hidden = false
            pageControls.wake()
        }
    }

    val smallCornerPx = with(density) { 12.dp.toPx() }
    val pullDownToClose = rememberPullDownToCloseConnection(onClose = onClose)
    val currentOnClose by rememberUpdatedState(onClose)
    val headerClosePx = with(density) { 42.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(pullDownToClose),
    ) {
        val pageWidth = maxWidth
        val pageHeight = maxHeight

        // Layer 0: Backdrop fades smoothly as cover morphs in/out
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = motion.shown.value.coerceIn(0f, 1f) },
        ) {
            if (pureBlackQueue) {
                Box(Modifier.fillMaxSize().background(LookTheme.background ?: Color.Black))
            } else {
                PlayerBackgroundPreview(
                    style = backgroundStyle,
                    thumbnailUrl = track.thumbnailUrl,
                    width = pageWidth,
                    height = pageHeight,
                    animate = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Layer 1: Queue list + Flagship 3-button controls strip with scroll-down auto-hide
        PageOverControls(
            controls = pageControls,
            page = {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!LookTheme.treeQueue) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(open) {
                                    if (!open) return@pointerInput
                                    val velocityTracker = VelocityTracker()
                                    val startSlopPx = 6.dp.toPx()
                                    val scrubDistancePx = 220.dp.toPx()
                                    val releaseSpeedPx = 300.dp.toPx()
                                    var pulled = 0f
                                    var dragging = false
                                    fun finishHeaderDrag(cancelled: Boolean) {
                                        if (dragging) {
                                            val velocityY = if (cancelled) 0f else velocityTracker.calculateVelocity().y
                                            val shouldClose = !cancelled && (velocityY > releaseSpeedPx || (velocityY >= -releaseSpeedPx && pulled / scrubDistancePx >= 0.28f))
                                            motion.endInteractiveDrag(
                                                scope = pageScope,
                                                commitOpen = !shouldClose,
                                                canFly = { pages.big != null },
                                                initialVelocity = if (cancelled) 0f else (-velocityY / scrubDistancePx),
                                            ) { stayedOpen ->
                                                if (!stayedOpen) currentOnClose()
                                            }
                                        }
                                        velocityTracker.resetTracking()
                                        pulled = 0f
                                        dragging = false
                                    }
                                    try {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                velocityTracker.resetTracking()
                                                pulled = 0f
                                                dragging = false
                                            },
                                            onDragEnd = { finishHeaderDrag(cancelled = false) },
                                            onDragCancel = { finishHeaderDrag(cancelled = true) },
                                        ) { change, dy ->
                                            velocityTracker.addPointerInputChange(change)
                                            pulled = (pulled + dy).coerceAtLeast(0f)
                                            if (!dragging && pulled > startSlopPx) {
                                                dragging = true
                                                motion.beginInteractiveDrag(pageScope) { pages.big != null }
                                            }
                                            if (dragging) {
                                                motion.scrubTo(pageScope, (1f - pulled / scrubDistancePx).coerceIn(0f, 1f))
                                                change.consume()
                                            }
                                        }
                                    } finally {
                                        if (dragging) finishHeaderDrag(cancelled = true)
                                    }
                                }
                                .stableStatusBarsPadding()
                                .padding(
                                    start = LyricsHeaderArtX,
                                    top = LyricsHeaderArtTopFromStatusBar,
                                    end = 136.dp,
                                    bottom = 10.dp,
                                ),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = headerArtRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(LyricsHeaderArtSize)
                                        .pageCoverEnd(motion, smallCornerPx)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(LookTheme.placeholderFill(Color.White.copy(alpha = 0.08f)))
                                        .clickable(enabled = open) {
                                            if (pageControls.hidden) {
                                                pageControls.hidden = false
                                                pageControls.wake()
                                            } else {
                                                currentOnClose()
                                            }
                                        },
                                )
                                Spacer(Modifier.size(18.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .graphicsLayer {
                                            val p = motion.shown.value
                                            alpha = smooth((p - 0.28f) / 0.52f)
                                            translationY = (1f - smooth((p - 0.20f) / 0.65f)) * 12.dp.toPx()
                                            compositingStrategy = CompositingStrategy.ModulateAlpha
                                        },
                                ) {
                                    Text(
                                        text = track.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp,
                                            letterSpacing = (-0.03).em,
                                            color = LookTheme.ink ?: Color.White,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (actions != null) Modifier.clickable(enabled = open) {
                                                    val albumId = playingMeta?.album?.id?.takeIf { it.isNotBlank() }
                                                    if (albumId != null) {
                                                        onClose()
                                                        actions.onOpenAlbum(albumId)
                                                    } else {
                                                        actions.onOpenSheet?.invoke(SheetKind.SongDetails)
                                                    }
                                                } else Modifier
                                            )
                                            .softMarqueeEndFade()
                                            .basicMarquee(),
                                    )
                                    if (track.artist.isNotBlank()) {
                                        Text(
                                            text = track.artist,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 15.sp,
                                                letterSpacing = (-0.02).em,
                                                color = LookTheme.muted ?: Color.White.copy(alpha = 0.6f),
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (actions != null) Modifier.clickable(enabled = open) {
                                                        val validArtists = playingMeta?.artists?.filter { !it.id.isNullOrBlank() }.orEmpty()
                                                        if (validArtists.size == 1) {
                                                            onClose()
                                                            actions.onOpenArtist(validArtists.first().id!!)
                                                        } else {
                                                            actions.onOpenSheet?.invoke(SheetKind.SongDetails)
                                                        }
                                                    } else Modifier
                                                )
                                                .softMarqueeEndFade()
                                                .basicMarquee(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val c = motion.content.value
                                alpha = smooth(c / 0.85f)
                                translationY = (1f - c) * 56.dp.toPx()
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                    ) {
                        QueueScreen(
                            onClose = onClose,
                            contentBottomInset = nav + 28.dp,
                            controlsClearance = 0.dp,
                            likeBurst = overlayControls.likeBurst,
                            onImmersiveChange = { hidden ->
                                pageControls.hidden = hidden && !overlayControls.isExpandMenuOpen()
                            },
                            headerCoverClickable = false,
                            controls = pageControls,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            },
            strip = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = nav + 14.dp)
                        .graphicsLayer {
                            val p = motion.shown.value.coerceIn(0f, 1f)
                            alpha = smooth((p - 0.15f) / 0.65f)
                            translationY = (1f - p) * 40.dp.toPx()
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                ) {
                    // Bottom-right Flagship Queue 3-button stack (Chevron ^ + Shuffle + Infinite Queue)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlayerHorizontalPadding),
                        horizontalAlignment = Alignment.End,
                    ) {
                        PressScaleActionButton(
                            icon = R.drawable.expand_less,
                            tint = Color.White.copy(alpha = 0.90f),
                            containerColor = ButtonFill,
                            onClick = overlayControls.onToggleExpandMenu,
                            hasShadow = false,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    overlayControls.onChevronPositioned(coords.boundsInRoot())
                                }
                                .graphicsLayer {
                                    if (overlayControls.isExpandMenuOpen()) alpha = 0f
                                },
                        )
                        Spacer(Modifier.height(7.dp))
                        val shuffleOn = transport.shuffleModeEnabled
                        PressScaleActionButton(
                            icon = R.drawable.shuffle,
                            tint = if (shuffleOn) Color.White else Color.White.copy(alpha = 0.85f),
                            containerColor = if (shuffleOn) ButtonLit else ButtonFill,
                            onClick = {
                                playerHaptics.play(if (shuffleOn) HapticCue.TOGGLE_OFF else HapticCue.TOGGLE_ON)
                                connection.toggleShuffle()
                            },
                            hasShadow = false,
                        )
                        Spacer(Modifier.height(7.dp))
                        PressScaleActionButton(
                            icon = R.drawable.all_inclusive,
                            tint = if (infiniteQueue) Color.White else Color.White.copy(alpha = 0.85f),
                            containerColor = if (infiniteQueue) ButtonLit else ButtonFill,
                            onClick = {
                                playerHaptics.play(if (infiniteQueue) HapticCue.TOGGLE_OFF else HapticCue.TOGGLE_ON)
                                connection.setInfiniteQueueEnabled(!infiniteQueue)
                            },
                            hasShadow = false,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PlayerProgressSlider(active = open)
                    Spacer(Modifier.height(8.dp))
                    PlayerTransportRow(flagshipGlyph = true)
                }
            },
        )

        // Layer 2: Flying cover morph drawn over player & queue header
        FlyingCover(pages, motion)
    }
}
