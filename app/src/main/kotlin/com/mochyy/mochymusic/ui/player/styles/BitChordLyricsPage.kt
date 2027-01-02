// BitChordLyricsPage.kt
// Fullscreen Lyrics page for BitChord player style:
// - Smooth cover morph transition from BitChord artwork to Flagship header thumbnail (via PlayerPages + FlyingCover)
// - Mochy Flagship bottom-right action button stack (Chevron + Like/Side action) wired to ExpandMenuOverlay
// - Scroll-down auto-hide into fullscreen lyrics & scroll-up/tap wake via PageControls(mayHide = true)

package com.mochyy.mochymusic.ui.player.styles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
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
import com.mochyy.mochymusic.constants.PlayerBackgroundStyle
import com.mochyy.mochymusic.constants.PlayerBackgroundStyleKey
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.player.ButtonFill
import com.mochyy.mochymusic.ui.player.ButtonLit
import com.mochyy.mochymusic.ui.player.LikeBurstState
import com.mochyy.mochymusic.ui.player.LikeSlot
import com.mochyy.mochymusic.ui.player.LyricsHeaderArtSize
import com.mochyy.mochymusic.ui.player.LyricsHeaderArtTopFromStatusBar
import com.mochyy.mochymusic.ui.player.LyricsHeaderArtX
import com.mochyy.mochymusic.ui.player.LyricsScreen
import com.mochyy.mochymusic.ui.player.PageControls
import com.mochyy.mochymusic.ui.player.PlayerProgressSlider
import com.mochyy.mochymusic.ui.player.PlayerTransportRow
import com.mochyy.mochymusic.ui.player.PressScaleActionButton
import com.mochyy.mochymusic.ui.player.customize.PlayerBackgroundPreview
import com.mochyy.mochymusic.ui.player.likeButtonTarget
import com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction
import com.mochyy.mochymusic.ui.player.studio.PlayerMenuLayout
import com.mochyy.mochymusic.ui.player.takesSoftLight
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.utils.rememberEnumPreference

@Immutable
internal class StyleLyricsOverlayControls(
    val isExpandMenuOpen: () -> Boolean,
    val onToggleExpandMenu: () -> Unit,
    val onChevronPositioned: (Rect) -> Unit,
    val menuLayout: PlayerMenuLayout,
    val isMenuActionActive: (PlayerMenuAction) -> Boolean,
    val onMenuAction: (PlayerMenuAction) -> Unit,
    val likeBurst: LikeBurstState,
)

@Composable
internal fun BitChordLyricsPage(
    open: Boolean,
    onClose: () -> Unit,
    screenHeight: Dp,
    pages: PlayerPages,
    overlayControls: StyleLyricsOverlayControls,
    actions: StyleActions? = null,
    modifier: Modifier = Modifier,
    onCoveredChange: (Boolean) -> Unit = {},
    onSwitchSource: (() -> Unit)? = null,
) {
    val motion = rememberPageMotions(pages, LyricsPageName, open) { pages.big != null }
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
    val pureBlackLyrics = bitChordBackdropMode == BitChordBackdropMode.PURE_BLACK ||
        LookTheme.noCoverTint || LookTheme.noGrey || LookTheme.terminalLyrics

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
            if (pureBlackLyrics) {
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

        // Layer 1: Lyrics page + Flagship controls strip with scroll-down auto-hide
        PageOverControls(
            controls = pageControls,
            page = {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!LookTheme.terminalLyrics) {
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
                                    end = 24.dp,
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
                        LyricsScreen(
                            onClose = onClose,
                            screenHeight = screenHeight,
                            contentBottomInset = nav + 28.dp,
                            onImmersiveChange = { hidden ->
                                pageControls.hidden = hidden && !overlayControls.isExpandMenuOpen()
                            },
                            onSwitchSource = onSwitchSource,
                            onCoverBackdrop = !pureBlackLyrics && backgroundStyle.takesSoftLight,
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
                    // Bottom row: 1-tap lyrics source switcher pill (left) + Flagship action stack (right)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlayerHorizontalPadding),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        if (onSwitchSource != null) {
                            PressScaleActionButton(
                                icon = R.drawable.lyrics,
                                tint = Color.White.copy(alpha = 0.90f),
                                containerColor = ButtonFill,
                                onClick = {
                                    playerHaptics.play(HapticCue.TICK)
                                    onSwitchSource()
                                },
                            )
                        } else {
                            Spacer(Modifier.size(1.dp))
                        }
                        Column(horizontalAlignment = Alignment.End) {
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
                            val sideAction = overlayControls.menuLayout.side
                            val sideActive = overlayControls.isMenuActionActive(sideAction)
                            val sideIsLike = sideAction == PlayerMenuAction.LIKE
                            val liked = track.liked
                            PressScaleActionButton(
                                icon = if (sideIsLike) {
                                    if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill
                                } else {
                                    sideAction.icon
                                },
                                tint = if (sideActive) Color.White else Color.White.copy(alpha = 0.85f),
                                containerColor = if (sideActive) ButtonLit else ButtonFill,
                                onClick = {
                                    if (sideIsLike) {
                                        playerHaptics.play(if (liked) HapticCue.UNLIKE else HapticCue.LIKE)
                                        overlayControls.likeBurst.likeFromButton(
                                            LikeSlot.LYRICS,
                                            liked,
                                            connection::toggleLike,
                                        )
                                    } else {
                                        overlayControls.onMenuAction(sideAction)
                                    }
                                },
                                hasShadow = false,
                                modifier = if (sideIsLike) {
                                    Modifier.likeButtonTarget(overlayControls.likeBurst, LikeSlot.LYRICS)
                                } else {
                                    Modifier
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PlayerProgressSlider(active = open)
                    Spacer(Modifier.height(8.dp))
                    PlayerTransportRow(flagshipGlyph = true)
                }
            },
        )

        // Layer 2: Flying cover morph drawn over player & lyrics header
        FlyingCover(pages, motion)
    }
}

@Composable
internal fun rememberPullDownToCloseConnection(
    thresholdDp: Dp = 84.dp,
    onClose: () -> Unit,
): NestedScrollConnection {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnClose by rememberUpdatedState(onClose)
    return remember(density, thresholdDp) {
        val thresholdPx = with(density) { thresholdDp.toPx() }
        val flingMinPx = with(density) { 28.dp.toPx() }
        object : NestedScrollConnection {
            private var pullPx = 0f
            private var fired = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f) {
                    pullPx = 0f
                    fired = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    if (consumed.y == 0f) {
                        pullPx += available.y
                        if (!fired && pullPx >= thresholdPx) {
                            fired = true
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnClose()
                        }
                    }
                    // Consume downward overscroll so it never collapses the outer player sheet straight to Home.
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!fired && available.y > 900f && pullPx >= flingMinPx) {
                    fired = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnClose()
                    return available
                }
                if (pullPx > 0f) return available
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pullPx = 0f
                fired = false
                return Velocity.Zero
            }
        }
    }
}
