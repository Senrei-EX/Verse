// BitChordPlayerStyle.kt
// Apple Music-inspired clean player layout ported and adapted from TeamBitChord/BitChord (GPL-3.0) for Verse.

package com.mochyy.mochymusic.ui.player.styles

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.ui.player.CarouselPictures
import com.mochyy.mochymusic.ui.player.SongCarousel
import com.mochyy.mochymusic.ui.player.StreamFormatBadge
import com.mochyy.mochymusic.ui.player.larpBadgeText
import com.mochyy.mochymusic.ui.player.rememberLarpMode
import com.mochyy.mochymusic.ui.player.streamBadgeText
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.makeTimeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val BitChordAccentHeart = Color(0xFFFF375F)
private val BitChordFallbackPalette = listOf(
    Color(0xFF3A1C71),
    Color(0xFF913E5E),
    Color(0xFF214366),
    Color(0xFF6B3A5B),
)

@Immutable
private data class MeshColors(val slots: List<Color>)

@Composable
internal fun BitChordPlayerStyle(
    actions: StyleActions,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val connection = LocalPlayerConnection.current
    val tones = rememberStyleTones()
    val track = rememberStyleTrack()
    val carousel = rememberStyleCarousel(preview)
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val durationMs = rememberDurationMs()
    val playedSeconds = rememberPlayedSeconds(position)

    val trackInfo = connection?.uiState?.trackInfo?.collectAsState()?.value
    val transport = connection?.uiState?.transportState?.collectAsState()?.value
    val mediaId = trackInfo?.mediaId.orEmpty()
    val liked = trackInfo?.liked == true
    val isPlaying = transport?.isPlaying == true || preview
    val shuffleOn = transport?.shuffleModeEnabled == true
    val repeatMode = transport?.repeatMode ?: Player.REPEAT_MODE_OFF

    val facts = if (connection != null && mediaId.isNotEmpty()) {
        remember(connection, mediaId) { connection.streamFacts(mediaId) }.collectAsState(initial = null).value
    } else null
    val larp = rememberLarpMode()
    val badgeText = remember(facts, larp) {
        when {
            larp != null -> larpBadgeText(larp)
            else -> streamBadgeText(facts, showSampleRate = true)
        }
    }

    val titleText = track.title.ifBlank { if (preview) "Now Playing" else "" }
    val artistText = track.artist.ifBlank { if (preview) "Artist" else "" }

    StyleFrame(
        preview = preview,
        modifier = modifier,
        tones = tones,
        background = {
            BitChordMeshBackdrop(
                artworkUrl = track.artwork,
                trackKey = mediaId.ifEmpty { titleText },
                preview = preview,
            )
        },
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compact = maxWidth < 220.dp
            if (landscape && !compact) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = insets.start + 32.dp,
                            end = insets.end + 32.dp,
                            top = insets.top + 20.dp,
                            bottom = insets.bottom + 20.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        BitChordCoverArt(
                            artworkUrl = track.artwork,
                            carousel = carousel,
                            isPlaying = isPlaying,
                            preview = preview,
                            cornerRadius = 14.dp,
                            modifier = Modifier
                                .fillMaxHeight(0.86f)
                                .aspectRatio(1f),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BitChordSongInfoRow(
                            title = titleText,
                            artist = artistText,
                            liked = liked,
                            preview = preview,
                            onToggleLike = { connection?.toggleLike() },
                            onMoreClick = { actions.onOtherMenu() },
                            onMoreLongClick = { actions.onEditPlayer() },
                        )
                        Spacer(Modifier.height(22.dp))
                        BitChordScrubberSection(
                            position = position,
                            durationMs = durationMs,
                            playedSeconds = playedSeconds,
                            badgeText = badgeText,
                            preview = preview,
                            onSeekCommit = { targetMs -> connection?.seekTo(targetMs) },
                            onBadgeClick = { actions.onOpenSheet?.invoke(SheetKind.StreamInfo) },
                        )
                        Spacer(Modifier.height(26.dp))
                        BitChordTransportRow(
                            isPlaying = isPlaying,
                            preview = preview,
                            onPrevious = { connection?.seekToPrevious() },
                            onTogglePlay = { connection?.togglePlayPause() },
                            onNext = { connection?.seekToNext() },
                        )
                        Spacer(Modifier.height(28.dp))
                        BitChordBottomDock(
                            shuffleOn = shuffleOn,
                            repeatMode = repeatMode,
                            preview = preview,
                            onShuffle = { connection?.toggleShuffle() },
                            onLyrics = { actions.onLyrics?.invoke() },
                            onOutput = { actions.onOpenSheet?.invoke(SheetKind.Output) },
                            onQueue = { actions.onQueue?.invoke() },
                            onRepeat = { connection?.toggleRepeat() },
                        )
                    }
                }
            } else {
                val sidePad = if (compact) 14.dp else 28.dp
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = if (compact) sidePad else insets.start + sidePad,
                            end = if (compact) sidePad else insets.end + sidePad,
                            top = if (compact) 10.dp else insets.top + 10.dp,
                            bottom = if (compact) 12.dp else insets.bottom + 18.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // BottomSheetPlayer already renders the native draggable PlayerHandle at TopCenter when live;
                    // keep the decorative pill only on selector previews and reserve clear room when live.
                    if (preview) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = if (compact) 4.dp else 6.dp)
                                .width(if (compact) 22.dp else 38.dp)
                                .height(if (compact) 3.dp else 5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.34f)),
                        )
                    } else {
                        Spacer(Modifier.height(22.dp))
                    }

                    Spacer(Modifier.weight(1f))

                    BitChordCoverArt(
                        artworkUrl = track.artwork,
                        carousel = carousel,
                        isPlaying = isPlaying,
                        preview = preview,
                        cornerRadius = if (compact) 8.dp else 14.dp,
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )

                    Spacer(Modifier.weight(1.05f))

                    BitChordSongInfoRow(
                        title = titleText,
                        artist = artistText,
                        liked = liked,
                        preview = preview,
                        compact = compact,
                        onToggleLike = { connection?.toggleLike() },
                        onMoreClick = { actions.onOtherMenu() },
                        onMoreLongClick = { actions.onEditPlayer() },
                    )

                    Spacer(Modifier.height(if (compact) 8.dp else 18.dp))

                    BitChordScrubberSection(
                        position = position,
                        durationMs = durationMs,
                        playedSeconds = playedSeconds,
                        badgeText = if (compact) null else badgeText,
                        preview = preview,
                        compact = compact,
                        onSeekCommit = { targetMs -> connection?.seekTo(targetMs) },
                        onBadgeClick = { actions.onOpenSheet?.invoke(SheetKind.StreamInfo) },
                    )

                    Spacer(Modifier.height(if (compact) 10.dp else 26.dp))

                    BitChordTransportRow(
                        isPlaying = isPlaying,
                        preview = preview,
                        compact = compact,
                        onPrevious = { connection?.seekToPrevious() },
                        onTogglePlay = { connection?.togglePlayPause() },
                        onNext = { connection?.seekToNext() },
                    )

                    Spacer(Modifier.height(if (compact) 8.dp else 30.dp))

                    BitChordBottomDock(
                        shuffleOn = shuffleOn,
                        repeatMode = repeatMode,
                        preview = preview,
                        compact = compact,
                        onShuffle = { connection?.toggleShuffle() },
                        onLyrics = { actions.onLyrics?.invoke() },
                        onOutput = { actions.onOpenSheet?.invoke(SheetKind.Output) },
                        onQueue = { actions.onQueue?.invoke() },
                        onRepeat = { connection?.toggleRepeat() },
                    )
                }
            }
        }
    }
}

@Composable
private fun BitChordMeshBackdrop(
    artworkUrl: String?,
    trackKey: Any?,
    preview: Boolean,
) {
    val context = LocalContext.current
    val seed = LocalArtworkColor.current
    val seedPalette = remember(seed) { seedMeshFromColor(seed) }
    var extracted by remember(artworkUrl) { mutableStateOf<MeshColors?>(null) }

    LaunchedEffect(artworkUrl, preview) {
        if (preview || artworkUrl.isNullOrBlank()) {
            extracted = null
            return@LaunchedEffect
        }
        val colors = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(128)
                    .allowHardware(false)
                    .build()
                val bitmap = SingletonImageLoader.get(context).execute(request).image?.toBitmap()
                    ?: return@runCatching null
                withContext(Dispatchers.Default) {
                    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                    val picks = listOfNotNull(
                        palette.vibrantSwatch?.rgb,
                        palette.darkVibrantSwatch?.rgb,
                        palette.mutedSwatch?.rgb,
                        palette.dominantSwatch?.rgb,
                        palette.lightVibrantSwatch?.rgb,
                        palette.darkMutedSwatch?.rgb,
                    ).map { tuneMeshColor(Color(it)) }.distinct()
                    if (picks.isEmpty()) null else MeshColors(
                        List(4) { idx -> picks[idx % picks.size] }
                    )
                }
            }.getOrNull()
        }
        if (colors != null) extracted = colors
    }

    val target = extracted ?: seedPalette
    val colorSpec = tween<Color>(durationMillis = 1200, easing = FastOutSlowInEasing)
    val c0 by animateColorAsState(target.slots[0], colorSpec, label = "bcMesh0")
    val c1 by animateColorAsState(target.slots[1], colorSpec, label = "bcMesh1")
    val c2 by animateColorAsState(target.slots[2], colorSpec, label = "bcMesh2")
    val c3 by animateColorAsState(target.slots[3], colorSpec, label = "bcMesh3")
    val baseColor by animateColorAsState(darkenColor(target.slots[0], 0.42f), colorSpec, label = "bcMeshBase")

    val phase = remember { Animatable(0f) }
    LaunchedEffect(trackKey, preview) {
        if (preview) {
            phase.snapTo(0f)
        } else {
            phase.animateTo(
                targetValue = phase.value + 1.15f,
                animationSpec = tween(durationMillis = 8_000, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.3f
                    scaleY = 1.3f
                }
                .background(baseColor)
                .blur(64.dp),
        ) {
            val t = phase.value
            val colors = listOf(c0, c1, c2, c3)
            val anchors = listOf(
                Offset(0.20f, 0.24f),
                Offset(0.82f, 0.20f),
                Offset(0.76f, 0.82f),
                Offset(0.22f, 0.78f),
            )
            val speeds = listOf(1.0f, 0.73f, 0.61f, 0.89f)
            val maxDim = size.maxDimension
            colors.forEachIndexed { i, color ->
                val a = anchors[i]
                val ang = t * speeds[i] + i * (PI.toFloat() / 2f)
                val cx = size.width * (a.x + cos(ang) * 0.14f)
                val cy = size.height * (a.y + sin(ang) * 0.14f)
                val radius = maxDim * (0.68f + 0.08f * sin(ang * 0.7f))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = 0.86f), color.copy(alpha = 0f)),
                        center = Offset(cx, cy),
                        radius = radius,
                    ),
                )
            }
        }
        // Subtle dark veil keeps white Apple-Music-style chrome crisp on bright covers
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.16f),
                        0.55f to Color.Black.copy(alpha = 0.20f),
                        1f to Color.Black.copy(alpha = 0.42f),
                    ),
                ),
        )
    }
}

private fun seedMeshFromColor(seed: Color): MeshColors {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    if (hsl[1] < 0.04f) return MeshColors(BitChordFallbackPalette)
    val s = hsl[1].coerceIn(0.38f, 0.74f)
    fun shifted(dh: Float, l: Float) = Color(
        ColorUtils.HSLToColor(floatArrayOf((hsl[0] + dh + 360f) % 360f, s, l.coerceIn(0.18f, 0.44f)))
    )
    return MeshColors(
        listOf(
            shifted(0f, 0.34f),
            shifted(28f, 0.38f),
            shifted(-32f, 0.24f),
            shifted(12f, 0.28f),
        )
    )
}

private fun tuneMeshColor(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceIn(0.32f, 0.78f)
    hsl[2] = hsl[2].coerceIn(0.18f, 0.44f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun darkenColor(color: Color, factor: Float): Color =
    Color(
        red = color.red * factor,
        green = color.green * factor,
        blue = color.blue * factor,
        alpha = 1f,
    )

@Composable
private fun BitChordCoverArt(
    artworkUrl: String?,
    carousel: SongCarousel?,
    isPlaying: Boolean,
    preview: Boolean,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scale by animateFloatAsState(
        targetValue = if (isPlaying || preview) 1f else 0.85f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "bcCoverScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (isPlaying || preview) 26.dp else 10.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "bcCoverShadow",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (preview) 8.dp else elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = Color.Black.copy(alpha = 0.65f),
            )
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        CarouselPictures(
            carousel = carousel,
            fallbackUrl = artworkUrl,
            modifier = Modifier.fillMaxSize(),
            parallax = 0.18f,
        ) { url, picModifier ->
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(!preview)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = picModifier,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BitChordSongInfoRow(
    title: String,
    artist: String,
    liked: Boolean,
    preview: Boolean,
    compact: Boolean = false,
    onToggleLike: () -> Unit,
    onMoreClick: () -> Unit,
    onMoreLongClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 11.sp else 21.sp,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (!preview) Modifier.basicMarquee() else Modifier,
            )
            Spacer(Modifier.height(if (compact) 1.dp else 2.dp))
            Text(
                text = artist,
                color = Color.White.copy(alpha = 0.72f),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = if (compact) 9.sp else 16.sp,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (!preview) Modifier.basicMarquee() else Modifier,
            )
        }
        Spacer(Modifier.width(if (compact) 6.dp else 12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val btnSize = if (compact) 18.dp else 36.dp
            val iconSize = if (compact) 10.dp else 19.dp
            Box(
                modifier = Modifier
                    .size(btnSize)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .then(
                        if (!preview) Modifier.clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleLike()
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (liked) R.drawable.favorite else R.drawable.favorite_border),
                    contentDescription = null,
                    tint = if (liked) BitChordAccentHeart else Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(iconSize),
                )
            }
            Box(
                modifier = Modifier
                    .size(btnSize)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .then(
                        if (!preview) Modifier.combinedClickable(
                            onClick = onMoreClick,
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onMoreLongClick()
                            },
                        ) else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.more_horiz),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(if (compact) 11.dp else 20.dp),
                )
            }
        }
    }
}

@Composable
private fun BitChordScrubberSection(
    position: LivePosition,
    durationMs: Long,
    playedSeconds: Long,
    badgeText: String?,
    preview: Boolean,
    compact: Boolean = false,
    onSeekCommit: (Long) -> Unit,
    onBadgeClick: () -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val shownMs = if (dragging) {
        (dragFraction * safeDuration).toLong()
    } else if (preview) {
        safeDuration / 3L
    } else {
        (playedSeconds * 1_000L).coerceIn(0L, safeDuration)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        BitChordThinSlider(
            fractionProvider = {
                when {
                    dragging -> dragFraction
                    preview -> 0.36f
                    else -> (position.positionMs().toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                }
            },
            dragging = dragging,
            interactive = !preview,
            idleHeight = if (compact) 3.dp else 6.dp,
            activeHeight = if (compact) 5.dp else 11.dp,
            onDragStart = { f ->
                dragging = true
                dragFraction = f
            },
            onDrag = { f -> dragFraction = f },
            onDragEnd = {
                onSeekCommit((dragFraction * safeDuration).toLong())
                dragging = false
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 0.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val timeStyle = TextStyle(
                color = Color.White.copy(alpha = 0.62f),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (compact) 7.sp else 11.5.sp,
                fontFeatureSettings = "tnum",
            )
            Text(
                text = makeTimeString(shownMs),
                style = timeStyle,
                maxLines = 1,
            )
            if (badgeText != null) {
                StreamFormatBadge(
                    text = badgeText,
                    height = 18.dp,
                    color = Color.White.copy(alpha = 0.64f),
                    morph = !preview,
                    modifier = if (!preview) Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onBadgeClick() } else Modifier,
                )
            }
            Text(
                text = "-${makeTimeString((safeDuration - shownMs).coerceAtLeast(0L))}",
                style = timeStyle,
                maxLines = 1,
            )
        }
    }
}

/**
 * Apple Music / BitChord hairline capsule scrubber with no thumb knob;
 * thickens smoothly under touch while keeping 120Hz draw-phase progress reads.
 */
@Composable
private fun BitChordThinSlider(
    fractionProvider: () -> Float,
    dragging: Boolean,
    interactive: Boolean,
    idleHeight: Dp,
    activeHeight: Dp,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val barHeight by animateDpAsState(
        targetValue = if (dragging) activeHeight else idleHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bcSliderHeight",
    )
    val activeColor = Color.White.copy(alpha = 0.92f)
    val inactiveColor = Color.White.copy(alpha = 0.26f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(activeHeight + if (interactive) 20.dp else 4.dp)
            .then(
                if (interactive) Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startFrac = (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onDragStart(startFrac)
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!pointer.pressed) {
                                pointer.consume()
                                break
                            }
                            if (pointer.positionChanged()) {
                                val frac = (pointer.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onDrag(frac)
                                pointer.consume()
                            }
                        }
                        onDragEnd()
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
        ) {
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(color = inactiveColor, cornerRadius = radius)
            val fraction = fractionProvider().coerceIn(0f, 1f)
            val filled = (size.width * fraction).coerceAtLeast(if (fraction > 0f) size.height else 0f).coerceAtMost(size.width)
            if (filled > 0f) {
                drawRoundRect(
                    color = activeColor,
                    size = Size(filled, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
}

@Composable
private fun BitChordTransportRow(
    isPlaying: Boolean,
    preview: Boolean,
    compact: Boolean = false,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 38.dp, Alignment.CenterHorizontally),
    ) {
        BitChordBounceIconButton(
            icon = R.drawable.skip_previous,
            hitSize = if (compact) 24.dp else 52.dp,
            iconSize = if (compact) 16.dp else 36.dp,
            pressedScale = 0.86f,
            interactive = !preview,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPrevious()
            },
        )
        val playInteraction = remember { MutableInteractionSource() }
        val playPressed by playInteraction.collectIsPressedAsState()
        val playScale by animateFloatAsState(
            targetValue = if (playPressed) 0.84f else 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
            label = "bcPlayScale",
        )
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 66.dp)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                }
                .then(
                    if (!preview) Modifier.clickable(
                        interactionSource = playInteraction,
                        indication = null,
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePlay()
                    } else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.78f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(tween(150), targetScale = 0.78f))
                },
                label = "bcPlayGlyph",
            ) { playing ->
                Icon(
                    painter = painterResource(if (playing) R.drawable.pause_applemusic else R.drawable.play_applemusic),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (compact) 22.dp else 46.dp),
                )
            }
        }
        BitChordBounceIconButton(
            icon = R.drawable.skip_next,
            hitSize = if (compact) 24.dp else 52.dp,
            iconSize = if (compact) 16.dp else 36.dp,
            pressedScale = 0.86f,
            interactive = !preview,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNext()
            },
        )
    }
}

@Composable
private fun BitChordBounceIconButton(
    @DrawableRes icon: Int,
    hitSize: Dp,
    iconSize: Dp,
    pressedScale: Float,
    interactive: Boolean,
    active: Boolean = false,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "bcBtnScale",
    )
    Box(
        modifier = Modifier
            .size(hitSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .then(
                if (interactive) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun BitChordBottomDock(
    shuffleOn: Boolean,
    repeatMode: Int,
    preview: Boolean,
    compact: Boolean = false,
    onShuffle: () -> Unit,
    onLyrics: () -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onRepeat: () -> Unit,
) {
    val hitSize = if (compact) 20.dp else 42.dp
    val iconSize = if (compact) 11.dp else 21.dp
    val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BitChordBounceIconButton(
            icon = R.drawable.shuffle,
            hitSize = hitSize,
            iconSize = iconSize,
            pressedScale = 0.88f,
            interactive = !preview,
            active = shuffleOn,
            tint = if (shuffleOn) Color.White else Color.White.copy(alpha = 0.70f),
            onClick = onShuffle,
        )
        BitChordBounceIconButton(
            icon = R.drawable.lyrics,
            hitSize = hitSize,
            iconSize = iconSize,
            pressedScale = 0.88f,
            interactive = !preview,
            tint = Color.White.copy(alpha = 0.74f),
            onClick = onLyrics,
        )
        BitChordBounceIconButton(
            icon = R.drawable.speaker_apple,
            hitSize = hitSize,
            iconSize = iconSize,
            pressedScale = 0.88f,
            interactive = !preview,
            tint = Color.White.copy(alpha = 0.74f),
            onClick = onOutput,
        )
        BitChordBounceIconButton(
            icon = R.drawable.queue_music,
            hitSize = hitSize,
            iconSize = iconSize,
            pressedScale = 0.88f,
            interactive = !preview,
            tint = Color.White.copy(alpha = 0.74f),
            onClick = onQueue,
        )
        BitChordBounceIconButton(
            icon = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat,
            hitSize = hitSize,
            iconSize = iconSize,
            pressedScale = 0.88f,
            interactive = !preview,
            active = repeatActive,
            tint = if (repeatActive) Color.White else Color.White.copy(alpha = 0.70f),
            onClick = onRepeat,
        )
    }
}
