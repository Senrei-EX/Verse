// Interactive live Studio Editor overlay for Verse Signature:
// - 3 tappable dashed zones directly over the live player (Cover & Handle, Info & Lyrics, Controls)
// - 2 floating bottom pills (Backdrop, Gestures)
// - Smart top/bottom floating glass panel placement so the edited part always stays 100% visible live

package com.mochyy.mochymusic.ui.player.studio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.BitChordBackdropMode
import com.mochyy.mochymusic.constants.BitChordBackdropModeKey
import com.mochyy.mochymusic.constants.BitChordBadgeStyle
import com.mochyy.mochymusic.constants.BitChordBadgeStyleKey
import com.mochyy.mochymusic.constants.BitChordCoverMode
import com.mochyy.mochymusic.constants.BitChordCoverModeKey
import com.mochyy.mochymusic.constants.BitChordDoubleTapAction
import com.mochyy.mochymusic.constants.BitChordDoubleTapActionKey
import com.mochyy.mochymusic.constants.BitChordHandleStyle
import com.mochyy.mochymusic.constants.BitChordHandleStyleKey
import com.mochyy.mochymusic.constants.BitChordLikeIcon
import com.mochyy.mochymusic.constants.BitChordLikeIconKey
import com.mochyy.mochymusic.constants.BitChordLyricLines
import com.mochyy.mochymusic.constants.BitChordLyricLinesKey
import com.mochyy.mochymusic.constants.BitChordShowOutputNameKey
import com.mochyy.mochymusic.constants.BitChordShowQualityBadgeKey
import com.mochyy.mochymusic.constants.BitChordShowTotalDurationKey
import com.mochyy.mochymusic.constants.BitChordShowVolumeBarKey
import com.mochyy.mochymusic.constants.BitChordSwipeUpAction
import com.mochyy.mochymusic.constants.BitChordSwipeUpActionKey
import com.mochyy.mochymusic.constants.BitChordVibrantChromeKey
import com.mochyy.mochymusic.constants.CanvasThumbnailAnimationKey
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

private enum class VerseEditPart { COVER, LYRICS, CONTROLS, BACKDROP, GESTURES }

private val PanelSurface = Color(0xEB121215)
private val PanelBorder = Color.White.copy(alpha = 0.14f)

@Composable
internal fun VerseSignatureEditOverlay(
    studio: PlayerStudioState,
    glassState: GlassState,
) {
    val shown by remember(studio) { derivedStateOf { studio.edit.value > 0.0005f || studio.editing } }
    var openPart by remember { mutableStateOf<VerseEditPart?>(null) }
    LaunchedEffect(shown) { if (!shown) openPart = null }
    if (!shown) return

    val close = {
        if (openPart != null) openPart = null else studio.back()
    }
    BackHandler(enabled = studio.stage >= StudioStage.EDIT && studio.sheet == null) { close() }

    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val editTitle = when (openPart) {
        VerseEditPart.COVER -> stringResource(R.string.ps_verse_zone_cover)
        VerseEditPart.LYRICS -> stringResource(R.string.ps_verse_zone_lyrics)
        VerseEditPart.CONTROLS -> stringResource(R.string.ps_verse_zone_controls)
        VerseEditPart.BACKDROP -> stringResource(R.string.ps_verse_pill_backdrop)
        VerseEditPart.GESTURES -> stringResource(R.string.ps_verse_pill_gestures)
        null -> stringResource(R.string.ps_bitchord_title)
    }
    val editHint = if (openPart == null) stringResource(R.string.ps_verse_edit_hint) else ""
    val showZones = openPart == null && studio.stage == StudioStage.EDIT

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val totalHeight = maxHeight
        // Swallow stray player gestures while editing; tap outside open panel closes it
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(openPart) {
                    if (openPart == null) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                        }
                    }
                }
                .then(
                    if (openPart != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { openPart = null }
                    } else {
                        Modifier
                    },
                ),
        )

        // 3 Tappable Dashed Zones directly over the live player
        AnimatedVisibility(
            visible = showZones,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = studio.edit.value.coerceIn(0f, 1f) },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = statusTop + 68.dp,
                        bottom = navBottom + 74.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VerseEditZone(
                    label = stringResource(R.string.ps_verse_zone_cover),
                    onClick = { openPart = VerseEditPart.COVER },
                    modifier = Modifier.fillMaxWidth().weight(0.50f),
                )
                VerseEditZone(
                    label = stringResource(R.string.ps_verse_zone_lyrics),
                    onClick = { openPart = VerseEditPart.LYRICS },
                    modifier = Modifier.fillMaxWidth().weight(0.25f),
                )
                VerseEditZone(
                    label = stringResource(R.string.ps_verse_zone_controls),
                    onClick = { openPart = VerseEditPart.CONTROLS },
                    modifier = Modifier.fillMaxWidth().weight(0.25f),
                )
            }
        }

        // 2 Floating Bottom Pills (LooseParts style)
        AnimatedVisibility(
            visible = showZones,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp, start = 16.dp, end = 16.dp)
                .graphicsLayer { alpha = studio.edit.value.coerceIn(0f, 1f) },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VerseLoosePill(
                    iconRes = R.drawable.palette,
                    label = stringResource(R.string.ps_verse_pill_backdrop),
                    onClick = { openPart = VerseEditPart.BACKDROP },
                )
                VerseLoosePill(
                    iconRes = R.drawable.swipe,
                    label = stringResource(R.string.ps_verse_pill_gestures),
                    onClick = { openPart = VerseEditPart.GESTURES },
                )
            }
        }

        // Smart floating editor panel: bottom for Cover/Backdrop/Gestures, top for Lyrics/Controls
        VerseSmartPanel(
            openPart = openPart,
            statusTop = statusTop,
            maxHeight = totalHeight * 0.46f,
            onDone = { openPart = null },
        )

        StudioTopBar(
            studio = studio,
            glassState = glassState,
            titleOverride = editTitle,
            subtitleOverride = editHint,
            onBack = close,
        )
    }
}

@Composable
private fun VerseEditZone(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .clickable(onClick = onClick),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.56f),
                cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                ),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.68f))
                .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = label,
                color = Color.White,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun VerseLoosePill(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.64f))
            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = Color.White,
            style = studioText(StudioType.Button),
            maxLines = 1,
        )
    }
}

@Composable
private fun BoxScope.VerseSmartPanel(
    openPart: VerseEditPart?,
    statusTop: Dp,
    maxHeight: Dp,
    onDone: () -> Unit,
) {
    var shownPart by remember { mutableStateOf<VerseEditPart?>(null) }
    if (openPart != null) shownPart = openPart
    val targetPart = openPart ?: shownPart
    val atTop = targetPart == VerseEditPart.LYRICS || targetPart == VerseEditPart.CONTROLS

    AnimatedVisibility(
        visible = openPart != null,
        enter = slideInVertically(tween(280)) { if (atTop) -it else it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(220)) { if (atTop) -it else it } + fadeOut(tween(160)),
        modifier = Modifier
            .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
            .then(
                if (atTop) Modifier.padding(top = statusTop + 64.dp, start = 12.dp, end = 12.dp)
                else Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp),
            ),
    ) {
        val part = shownPart ?: return@AnimatedVisibility
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(PanelSurface)
                .border(0.75.dp, PanelBorder, RoundedCornerShape(26.dp))
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val headingRes = when (part) {
                    VerseEditPart.COVER -> R.string.ps_bitchord_cover_caption
                    VerseEditPart.LYRICS -> R.string.ps_verse_zone_lyrics
                    VerseEditPart.CONTROLS -> R.string.ps_verse_zone_controls
                    VerseEditPart.BACKDROP -> R.string.ps_verse_pill_backdrop
                    VerseEditPart.GESTURES -> R.string.ps_verse_pill_gestures
                }
                Text(
                    text = stringResource(headingRes),
                    color = Color.White,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.done),
                    color = Color.White.copy(alpha = 0.72f),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onDone)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }

            when (part) {
                VerseEditPart.COVER -> VerseCoverPanelContent()
                VerseEditPart.LYRICS -> VerseLyricsPanelContent()
                VerseEditPart.CONTROLS -> VerseControlsPanelContent()
                VerseEditPart.BACKDROP -> VerseBackdropPanelContent()
                VerseEditPart.GESTURES -> VerseGesturesPanelContent()
            }
        }
    }
}

@Composable
private fun VerseCoverPanelContent() {
    var coverMode by rememberEnumPreference(BitChordCoverModeKey, BitChordCoverMode.FULL_BLEED)
    var handleStyle by rememberEnumPreference(BitChordHandleStyleKey, BitChordHandleStyle.HIDDEN)
    var animatedCanvas by rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        CoverModeDiagramCard(
            mode = BitChordCoverMode.FULL_BLEED,
            label = stringResource(R.string.ps_bitchord_cover_fullbleed),
            selected = coverMode == BitChordCoverMode.FULL_BLEED,
            onClick = { coverMode = BitChordCoverMode.FULL_BLEED },
            modifier = Modifier.weight(1f),
        )
        CoverModeDiagramCard(
            mode = BitChordCoverMode.FULL_BLEED_SQUARE,
            label = stringResource(R.string.ps_verse_cover_square_short),
            selected = coverMode == BitChordCoverMode.FULL_BLEED_SQUARE,
            onClick = { coverMode = BitChordCoverMode.FULL_BLEED_SQUARE },
            modifier = Modifier.weight(1f),
        )
        CoverModeDiagramCard(
            mode = BitChordCoverMode.ROUNDED_CARD,
            label = stringResource(R.string.ps_verse_cover_card_short),
            selected = coverMode == BitChordCoverMode.ROUNDED_CARD,
            onClick = { coverMode = BitChordCoverMode.ROUNDED_CARD },
            modifier = Modifier.weight(1f),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.ps_bitchord_handle_caption),
            color = Color.White.copy(alpha = 0.58f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_handle_hidden),
                selected = handleStyle == BitChordHandleStyle.HIDDEN,
                onClick = { handleStyle = BitChordHandleStyle.HIDDEN },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_handle_compact).substringBefore(" "),
                selected = handleStyle == BitChordHandleStyle.COMPACT,
                onClick = { handleStyle = BitChordHandleStyle.COMPACT },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_handle_classic),
                selected = handleStyle == BitChordHandleStyle.CLASSIC,
                onClick = { handleStyle = BitChordHandleStyle.CLASSIC },
                modifier = Modifier.weight(1f),
            )
        }
    }

    VerseSwitchRow(
        title = stringResource(R.string.ps_verse_canvas),
        subtitle = stringResource(R.string.ps_verse_canvas_desc),
        checked = animatedCanvas,
        onCheckedChange = { animatedCanvas = it },
    )
}

@Composable
private fun CoverModeDiagramCard(
    mode: BitChordCoverMode,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (selected) 1.25.dp else 0.75.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF1F1B1B)),
        ) {
            when (mode) {
                BitChordCoverMode.FULL_BLEED -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFA98772), Color(0xFF6B4C3F), Color.Transparent),
                                ),
                            ),
                    )
                }
                BitChordCoverMode.FULL_BLEED_SQUARE -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(27.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFA98772), Color(0xFF7B5A4C), Color.Transparent),
                                ),
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 8.dp, vertical = 9.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f)),
                    )
                }
                BitChordCoverMode.ROUNDED_CARD -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize().padding(top = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFC49D83), Color(0xFF6E4B3C)),
                                    ),
                                ),
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VerseLyricsPanelContent() {
    var lyricLines by rememberEnumPreference(BitChordLyricLinesKey, BitChordLyricLines.TWO_LINES)
    var likeIcon by rememberEnumPreference(BitChordLikeIconKey, BitChordLikeIcon.STAR)
    var vibrantChrome by rememberPreference(BitChordVibrantChromeKey, defaultValue = true)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.ps_bitchord_lyrics_caption),
            color = Color.White.copy(alpha = 0.58f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_lyrics_two),
                selected = lyricLines == BitChordLyricLines.TWO_LINES,
                onClick = { lyricLines = BitChordLyricLines.TWO_LINES },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_lyrics_one),
                selected = lyricLines == BitChordLyricLines.ONE_LINE,
                onClick = { lyricLines = BitChordLyricLines.ONE_LINE },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_lyrics_off),
                selected = lyricLines == BitChordLyricLines.OFF,
                onClick = { lyricLines = BitChordLyricLines.OFF },
                modifier = Modifier.weight(1f),
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.ps_bitchord_like_caption),
            color = Color.White.copy(alpha = 0.58f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VerseIconSegmentPill(
                iconRes = R.drawable.star,
                label = stringResource(R.string.ps_bitchord_like_star),
                selected = likeIcon == BitChordLikeIcon.STAR,
                onClick = { likeIcon = BitChordLikeIcon.STAR },
                modifier = Modifier.weight(1f),
            )
            VerseIconSegmentPill(
                iconRes = R.drawable.heart,
                label = stringResource(R.string.ps_bitchord_like_heart),
                selected = likeIcon == BitChordLikeIcon.HEART,
                onClick = { likeIcon = BitChordLikeIcon.HEART },
                modifier = Modifier.weight(1f),
            )
        }
    }

    VerseSwitchRow(
        title = stringResource(R.string.ps_bitchord_vibrant),
        subtitle = stringResource(R.string.ps_bitchord_vibrant_desc),
        checked = vibrantChrome,
        onCheckedChange = { vibrantChrome = it },
    )
}

@Composable
private fun VerseControlsPanelContent() {
    var showQualityBadge by rememberPreference(BitChordShowQualityBadgeKey, defaultValue = true)
    var badgeStyle by rememberEnumPreference(BitChordBadgeStyleKey, BitChordBadgeStyle.APPLE)
    var showTotalDuration by rememberPreference(BitChordShowTotalDurationKey, defaultValue = false)
    var showOutputName by rememberPreference(BitChordShowOutputNameKey, defaultValue = true)
    var showVolumeBar by rememberPreference(BitChordShowVolumeBarKey, defaultValue = false)

    VerseSwitchRow(
        title = stringResource(R.string.ps_bitchord_badge),
        subtitle = stringResource(R.string.ps_bitchord_badge_desc),
        checked = showQualityBadge,
        onCheckedChange = { showQualityBadge = it },
    )
    if (showQualityBadge) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.ps_bitchord_badge_style),
                color = Color.White.copy(alpha = 0.78f),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            BitChordBadgeStyle.entries.forEach { option ->
                val selected = badgeStyle == option
                val label = stringResource(
                    if (option == BitChordBadgeStyle.APPLE) R.string.ps_bitchord_badge_style_apple
                    else R.string.ps_bitchord_badge_style_technical,
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                        .clickable { badgeStyle = option }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.85f),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
    VerseSwitchRow(
        title = stringResource(R.string.ps_bitchord_total_time),
        subtitle = stringResource(R.string.ps_bitchord_total_time_desc),
        checked = showTotalDuration,
        onCheckedChange = { showTotalDuration = it },
    )
    VerseSwitchRow(
        title = stringResource(R.string.ps_bitchord_output),
        subtitle = stringResource(R.string.ps_bitchord_output_desc),
        checked = showOutputName,
        onCheckedChange = { showOutputName = it },
    )
    VerseSwitchRow(
        title = stringResource(R.string.ps_bitchord_volume),
        subtitle = stringResource(R.string.ps_bitchord_volume_desc),
        checked = showVolumeBar,
        onCheckedChange = { showVolumeBar = it },
    )
}

@Composable
private fun VerseBackdropPanelContent() {
    var backdropMode by rememberEnumPreference(BitChordBackdropModeKey, BitChordBackdropMode.ARTWORK_MESH)
    var vibrantChrome by rememberPreference(BitChordVibrantChromeKey, defaultValue = true)
    var handleStyle by rememberEnumPreference(BitChordHandleStyleKey, BitChordHandleStyle.HIDDEN)
    val oledOn = backdropMode == BitChordBackdropMode.PURE_BLACK && !vibrantChrome

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BackdropSwatchCard(
            label = stringResource(R.string.ps_verse_bg_mesh_short),
            brush = Brush.linearGradient(listOf(Color(0xFFA2806C), Color(0xFF687C8E), Color(0xFF483E44))),
            selected = backdropMode == BitChordBackdropMode.ARTWORK_MESH,
            onClick = { backdropMode = BitChordBackdropMode.ARTWORK_MESH },
            modifier = Modifier.weight(1f),
        )
        BackdropSwatchCard(
            label = stringResource(R.string.ps_verse_bg_blur_short),
            brush = Brush.verticalGradient(listOf(Color(0xFF7D6257), Color(0xFF282020))),
            selected = backdropMode == BitChordBackdropMode.BLURRED_COVER,
            onClick = { backdropMode = BitChordBackdropMode.BLURRED_COVER },
            modifier = Modifier.weight(1f),
        )
        BackdropSwatchCard(
            label = stringResource(R.string.ps_verse_bg_black_short),
            brush = Brush.verticalGradient(listOf(Color.Black, Color.Black)),
            selected = backdropMode == BitChordBackdropMode.PURE_BLACK,
            onClick = { backdropMode = BitChordBackdropMode.PURE_BLACK },
            modifier = Modifier.weight(1f),
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (oledOn) Color.White else Color.White.copy(alpha = 0.08f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
            .clickable {
                if (oledOn) {
                    backdropMode = BitChordBackdropMode.ARTWORK_MESH
                    vibrantChrome = true
                } else {
                    backdropMode = BitChordBackdropMode.PURE_BLACK
                    vibrantChrome = false
                    handleStyle = BitChordHandleStyle.HIDDEN
                }
            }
            .padding(vertical = 11.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.bedtime),
            contentDescription = null,
            tint = if (oledOn) Color.Black else Color.White,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.ps_bitchord_oled_preset),
            color = if (oledOn) Color.Black else Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
        )
    }
}

@Composable
private fun BackdropSwatchCard(
    label: String,
    brush: Brush,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (selected) 1.25.dp else 0.75.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brush)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerseGesturesPanelContent() {
    var swipeUpAction by rememberEnumPreference(BitChordSwipeUpActionKey, BitChordSwipeUpAction.LYRICS)
    var doubleTapAction by rememberEnumPreference(BitChordDoubleTapActionKey, BitChordDoubleTapAction.LIKE)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.ps_bitchord_swipe_up_caption),
            color = Color.White.copy(alpha = 0.58f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_swipe_up_lyrics),
                selected = swipeUpAction == BitChordSwipeUpAction.LYRICS,
                onClick = { swipeUpAction = BitChordSwipeUpAction.LYRICS },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_swipe_up_queue),
                selected = swipeUpAction == BitChordSwipeUpAction.QUEUE,
                onClick = { swipeUpAction = BitChordSwipeUpAction.QUEUE },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_swipe_up_stream),
                selected = swipeUpAction == BitChordSwipeUpAction.STREAM_INFO,
                onClick = { swipeUpAction = BitChordSwipeUpAction.STREAM_INFO },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_swipe_up_off),
                selected = swipeUpAction == BitChordSwipeUpAction.OFF,
                onClick = { swipeUpAction = BitChordSwipeUpAction.OFF },
                modifier = Modifier.weight(1f),
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.ps_bitchord_dtap_caption),
            color = Color.White.copy(alpha = 0.58f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_dtap_like),
                selected = doubleTapAction == BitChordDoubleTapAction.LIKE,
                onClick = { doubleTapAction = BitChordDoubleTapAction.LIKE },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_dtap_play),
                selected = doubleTapAction == BitChordDoubleTapAction.PLAY_PAUSE,
                onClick = { doubleTapAction = BitChordDoubleTapAction.PLAY_PAUSE },
                modifier = Modifier.weight(1f),
            )
            VerseSegmentPill(
                label = stringResource(R.string.ps_bitchord_dtap_off),
                selected = doubleTapAction == BitChordDoubleTapAction.OFF,
                onClick = { doubleTapAction = BitChordDoubleTapAction.OFF },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VerseSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VerseIconSegmentPill(
    iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerseSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.52f),
                fontFamily = InterFontFamily,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
