// BitChordPlayerStyle.kt
// Faithful port of TeamBitChord/BitChord's NowPlayingScreen (GPL-3.0) for Verse:
// - Full-bleed top cover art with 42% smoothstep bottom dissolve into ArtworkMeshBackdrop
// - ArtworkMeshBackdrop (6x6 seam-locked bottom-edge mesh, rotatedBelowSeam, 32x32 smoothstep + 3-pass box blur)
// - vibrantChrome / additiveChrome blend modes with BitChord's exact softened ink tokens
// - Exact BitChord vector icons (Star, MoreHoriz, LyricsQuote, Queue, AirPlay/Buds/Speaker, Play/Pause/Prev/Next, Lossless)
// - 1-line live synced lyric strip, ThinSlider scrubber with LosslessLabel, TransportRow, live VolumeRow, 3-icon bottom dock, OutputCaption

package com.mochyy.mochymusic.ui.player.styles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.SizeTransform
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.BitChordBackdropMode
import com.mochyy.mochymusic.constants.BitChordBackdropModeKey
import com.mochyy.mochymusic.constants.BitChordBadgeStyle
import com.mochyy.mochymusic.constants.BitChordBadgeStyleKey
import com.mochyy.mochymusic.constants.BitChordCoverMode
import com.mochyy.mochymusic.constants.BitChordCoverModeKey
import com.mochyy.mochymusic.constants.BitChordDoubleTapAction
import com.mochyy.mochymusic.constants.BitChordDoubleTapActionKey
import com.mochyy.mochymusic.constants.BitChordLikeIcon
import com.mochyy.mochymusic.constants.BitChordLikeIconKey
import com.mochyy.mochymusic.constants.BitChordLyricLines
import com.mochyy.mochymusic.constants.BitChordLyricLinesKey
import com.mochyy.mochymusic.constants.BitChordShowOutputNameKey
import com.mochyy.mochymusic.constants.BitChordShowQualityBadgeKey
import com.mochyy.mochymusic.constants.BitChordShowTotalDurationKey
import com.mochyy.mochymusic.constants.BitChordShowVolumeBarKey
import com.mochyy.mochymusic.constants.BitChordVibrantChromeKey
import com.mochyy.mochymusic.constants.CanvasThumbnailAnimationKey
import com.mochyy.mochymusic.constants.CanvasWifiOnlyKey
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.playback.audio.AudioOutputs
import com.mochyy.mochymusic.playback.audio.BluetoothCodecWatcher
import com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState
import com.mochyy.mochymusic.ui.component.tapOrHold
import com.mochyy.mochymusic.ui.player.CanvasArtworkPlayer
import com.mochyy.mochymusic.ui.player.CarouselPictures
import com.mochyy.mochymusic.ui.player.HoldFastFactor
import com.mochyy.mochymusic.ui.player.HoldSlowFactor
import com.mochyy.mochymusic.ui.player.HoldSpeed
import com.mochyy.mochymusic.ui.player.LikeBurstState
import com.mochyy.mochymusic.ui.player.LikeSlot
import com.mochyy.mochymusic.ui.player.PlayerCanvasPlayback
import com.mochyy.mochymusic.ui.player.SongCarousel
import com.mochyy.mochymusic.ui.player.findPlaybackCanvas
import com.mochyy.mochymusic.ui.player.AudioBadgeIcon
import com.mochyy.mochymusic.ui.player.AudioBadgeUi
import com.mochyy.mochymusic.ui.player.larpBadgeText
import com.mochyy.mochymusic.ui.player.likeButtonTarget
import com.mochyy.mochymusic.ui.player.rememberLarpMode
import com.mochyy.mochymusic.ui.player.resolveAudioBadge
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.makeTimeString
import com.mochyy.mochymusic.utils.rememberDataSaverActive
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ---- Exact BitChord design & geometry tokens -------------------------------------------------

private val PLAYER_GUTTER = 30.dp
private val PLAYER_MAX_WIDTH = 560.dp
private val HEADER_HEIGHT = 60.dp
private val SCRUBBER_LABEL_LIFT = 9.dp
private val PLAYER_SKIP_ICON_SIZE = 53.dp
private val PLAYER_PRESS_CIRCLE_DIAMETER = 60.dp
private const val PLAYER_SKIP_HEIGHT_SCALE = 0.85f
private val BOTTOM_ACTION_SIZE = 44.dp
private val BOTTOM_ICON_SIZE = 26.dp

private const val HERO_FADE_FRACTION = 0.42f
private const val LANDSCAPE_FADE_FRACTION = 0.35f

private const val MESH_CACHE_ENTRIES = 64
private const val MESH_PX = 120
private const val MESH_GRID = 6
private const val MESH_TEX = 32
private const val MESH_BLUR_RADIUS = 1
private const val MESH_BLUR_PASSES = 3
private const val MESH_FADE_MS = 900
private const val MESH_VIBRANCE = 1.12f
private const val MESH_FLOOR = 0.045f

private const val CHROME_ALPHA_DROP = 0.15f
private const val VIBRANT_CHROME_FLOOR = 0.12f
private val SoftenedChromeInk = Color(0xFFA2A2A2)
private val SoftenedSliderInk = Color(0xFFA8A8A8)
private val FallbackBackdrop = Color(0xFF121216)

private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"

private fun chromeWhite(alpha: Float, chrome: Boolean): Color =
    Color.White.copy(alpha = if (chrome) (alpha - CHROME_ALPHA_DROP).coerceAtLeast(0f) else alpha)

/** Adds content onto the backdrop so artwork hues tint secondary text/glyphs. */
private fun Modifier.additiveChrome(enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        drawWithCache {
            val layer = obtainGraphicsLayer().apply { blendMode = BlendMode.Plus }
            onDrawWithContent {
                layer.record { this@onDrawWithContent.drawContent() }
                drawLayer(layer)
            }
        }
    }

/** Colour-dodges neutral ink over the mesh backdrop (BitChord's PlayerChrome.kt). */
private fun Modifier.vibrantChrome(enabled: Boolean): Modifier =
    if (!enabled || !BlendMode.ColorDodge.isSupported()) {
        additiveChrome(enabled)
    } else {
        drawWithCache {
            val floor = obtainGraphicsLayer().apply {
                blendMode = BlendMode.Plus
                alpha = VIBRANT_CHROME_FLOOR
            }
            val dodge = obtainGraphicsLayer().apply { blendMode = BlendMode.ColorDodge }
            onDrawWithContent {
                floor.record { this@onDrawWithContent.drawContent() }
                dodge.record { this@onDrawWithContent.drawContent() }
                drawLayer(floor)
                drawLayer(dodge)
            }
        }
    }

/** Pre-computed smoothstep dissolve stops for the full-bleed cover bottom edge. */
private val SmoothstepFadeStops: Array<Pair<Float, Color>> = Array(17) { i ->
    val t = i / 16f
    val smooth = t * t * (3f - 2f * t)
    t to Color.Black.copy(alpha = 1f - smooth)
}

/** Pre-computed 17-stop smoothstep S-curve stops dissolving both top (0→16%) and bottom (76→100%) edges for 1:1 Square. */
private val SquareDualSmoothstepStops: Array<Pair<Float, Color>> = Array(34) { i ->
    if (i <= 16) {
        val t = i / 16f
        val s = t * t * (3f - 2f * t)
        (t * 0.16f) to Color.Black.copy(alpha = s)
    } else {
        val t = (i - 17) / 16f
        val s = t * t * (3f - 2f * t)
        (0.76f + t * 0.24f) to Color.Black.copy(alpha = 1f - s)
    }
}

private val HorizontalDissolveStops: Array<Pair<Float, Color>> = Array(17) { i ->
    val t = i / 16f
    val smooth = t * t * (3f - 2f * t)
    t to Color.Black.copy(alpha = 1f - smooth)
}

// ---- Exact BitChord procedural vector icons (ported from BitChordIcons.kt) -------------------

private object BitChordGlyphs {
    private val stroke = SolidColor(Color.Black)
    private const val PLAYER_TOP_STROKE = 1.6f
    private const val QUEUE_MODE_STROKE = 2f
    private const val AIRPLAY_RING_STROKE = 0.6f
    private const val AIRPLAY_TRIANGLE_STROKE = 1.6f
    private const val AIRPLAY_INSET = AIRPLAY_TRIANGLE_STROKE / 2f
    private const val AIRPLAY_WIDTH = 25.9668f + AIRPLAY_INSET * 2f
    private const val AIRPLAY_HEIGHT = 25.6348f + AIRPLAY_INSET * 2f

    val Star: ImageVector by lazy { star("bc_star", filled = false) }
    val StarFilled: ImageVector by lazy { star("bc_star_filled", filled = true) }

    private fun star(name: String, filled: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = PLAYER_TOP_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                fill = if (filled) stroke else null,
            ) {
                moveTo(12f, 3.86f)
                lineTo(14.33f, 9.66f)
                lineTo(20.56f, 10.08f)
                lineTo(15.77f, 14.08f)
                lineTo(17.29f, 20.14f)
                lineTo(12f, 16.82f)
                lineTo(6.71f, 20.14f)
                lineTo(8.23f, 14.08f)
                lineTo(3.44f, 10.08f)
                lineTo(9.67f, 9.66f)
                close()
            }
        }.build()

    val LyricsQuote: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_lyrics_quote",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 3.5f)
                lineTo(18f, 3.5f)
                quadTo(21f, 3.5f, 21f, 6.5f)
                lineTo(21f, 15f)
                quadTo(21f, 18f, 18f, 18f)
                lineTo(10f, 18f)
                lineTo(6f, 21f)
                lineTo(6f, 18f)
                quadTo(3f, 18f, 3f, 15f)
                lineTo(3f, 6.5f)
                quadTo(3f, 3.5f, 6f, 3.5f)
                close()
            }
            path(fill = stroke) {
                for (x in listOf(7.6f, 12.8f)) {
                    moveTo(x, 8f)
                    lineTo(x + 3f, 8f)
                    lineTo(x + 3f, 11.1f)
                    quadTo(x + 3f, 13.2f, x + 0.5f, 13.7f)
                    lineTo(x + 0.5f, 12.3f)
                    quadTo(x + 1.7f, 12f, x + 1.7f, 11f)
                    lineTo(x, 11f)
                    close()
                }
            }
        }.build()
    }

    val Queue: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(8f, y)
                    lineTo(21f, y)
                }
            }
            path(fill = stroke) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(4.35f, y)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, -2.5f, 0f)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, 2.5f, 0f)
                    close()
                }
            }
        }.build()
    }

    val QueueShuffle: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue_shuffle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = QUEUE_MODE_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8.4f); lineTo(7.4f, 8.4f); lineTo(15.6f, 15.6f); lineTo(20f, 15.6f)
                moveTo(17.9f, 13.5f); lineTo(20f, 15.6f); lineTo(17.9f, 17.7f)
                moveTo(4f, 15.6f); lineTo(7.4f, 15.6f); lineTo(9.9f, 13.4f)
                moveTo(13.1f, 10.6f); lineTo(15.6f, 8.4f); lineTo(20f, 8.4f)
                moveTo(17.9f, 6.3f); lineTo(20f, 8.4f); lineTo(17.9f, 10.5f)
            }
        }.build()
    }

    val QueueRepeat: ImageVector by lazy { queueRepeatGlyph("bc_queue_repeat", one = false) }
    val QueueRepeatOne: ImageVector by lazy { queueRepeatGlyph("bc_queue_repeat_one", one = true) }

    private fun queueRepeatGlyph(name: String, one: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            val upperTip = if (one) 15.6f else 19.5f
            val upperShoulder = upperTip - 2.2f
            path(
                stroke = stroke,
                strokeLineWidth = QUEUE_MODE_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 11.2f)
                curveTo(4.5f, 9.4f, 5.9f, 8f, 7.7f, 8f)
                lineTo(upperTip, 8f)
                moveTo(upperShoulder, 5.8f); lineTo(upperTip, 8f); lineTo(upperShoulder, 10.2f)
                moveTo(19.5f, 12.8f)
                curveTo(19.5f, 14.6f, 18.1f, 16f, 16.3f, 16f)
                lineTo(4.5f, 16f)
                moveTo(6.7f, 13.8f); lineTo(4.5f, 16f); lineTo(6.7f, 18.2f)
            }
            if (one) {
                path(
                    stroke = stroke,
                    strokeLineWidth = 1.6f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    moveTo(18.1f, 6.6f); lineTo(19.6f, 5.6f); lineTo(19.6f, 10.4f)
                }
            }
        }.build()

    val AirPlay: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_airplay",
            defaultWidth = 24.dp,
            defaultHeight = (24f * AIRPLAY_HEIGHT / AIRPLAY_WIDTH).dp,
            viewportWidth = AIRPLAY_WIDTH,
            viewportHeight = AIRPLAY_HEIGHT,
        ).apply {
            group(translationX = AIRPLAY_INSET, translationY = AIRPLAY_INSET) {
                listOf(
                    "M0 12.8125C0 16.5137 1.5918 19.8535 4.12109 22.1777C4.25781 22.3145 4.41406 22.3047 4.53125 22.168L5.04883 21.6016C5.16602 21.4453 5.15625 21.3086 5.01953 21.1816C2.77344 19.0918 1.33789 16.1035 1.33789 12.8125C1.33789 6.55273 6.52344 1.35742 12.8027 1.35742C19.0918 1.35742 24.2676 6.55273 24.2676 12.8125C24.2676 16.1133 22.8223 19.1113 20.5664 21.1914C20.4297 21.3281 20.4199 21.4648 20.5371 21.6113L21.0547 22.1875C21.1719 22.3242 21.3281 22.334 21.4551 22.1973C24.0039 19.873 25.6055 16.5234 25.6055 12.8125C25.6055 5.79102 19.873 0 12.8027 0C5.74219 0 0 5.79102 0 12.8125Z",
                    "M3.67188 12.8125C3.67188 15.4199 4.77539 17.7637 6.5625 19.4238C6.69922 19.5605 6.85547 19.541 6.97266 19.4043L7.48047 18.8574C7.61719 18.7207 7.59766 18.5645 7.4707 18.418C5.9668 17.0215 5.01953 15.0195 5.01953 12.8125C5.01953 8.55469 8.53516 5.0293 12.8027 5.0293C17.0801 5.0293 20.5859 8.55469 20.5859 12.8125C20.5859 15.0293 19.6387 17.041 18.125 18.4277C17.998 18.5742 17.9785 18.7305 18.1055 18.8672L18.623 19.4336C18.7402 19.5703 18.8965 19.5801 19.0332 19.4434C20.8203 17.7832 21.9434 15.4297 21.9434 12.8125C21.9434 7.80273 17.8418 3.67188 12.8027 3.67188C7.76367 3.67188 3.67188 7.80273 3.67188 12.8125Z",
                    "M7.33398 12.8125C7.33398 14.3164 7.97852 15.6836 8.99414 16.6406C9.12109 16.7773 9.27734 16.7773 9.4043 16.6309L9.92188 16.0938C10.0586 15.9473 10.0488 15.8008 9.93164 15.6543C9.16992 14.9512 8.69141 13.9258 8.69141 12.8125C8.69141 10.5664 10.5566 8.69141 12.8027 8.69141C15.0488 8.69141 16.9238 10.5664 16.9238 12.8125C16.9238 13.9355 16.4355 14.9707 15.6543 15.6738C15.5371 15.8203 15.5273 15.9668 15.6641 16.1133L16.1914 16.6602C16.3184 16.7969 16.4648 16.7969 16.5918 16.6602C17.627 15.7031 18.2715 14.3262 18.2715 12.8125C18.2715 9.81445 15.8203 7.34375 12.8027 7.34375C9.79492 7.34375 7.33398 9.81445 7.33398 12.8125Z",
                ).forEach { data ->
                    addPath(
                        pathData = PathParser().parsePathString(data).toNodes(),
                        fill = stroke,
                        stroke = stroke,
                        strokeLineWidth = AIRPLAY_RING_STROKE,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                }
                addPath(
                    pathData = PathParser().parsePathString(
                        "M5.07812 25.2148L20.4883 25.2148C21.0059 25.2148 21.2012 24.668 20.8789 24.2969L13.2715 15.6934C13.0176 15.4004 12.5586 15.4004 12.3047 15.6934L4.69727 24.2969C4.36523 24.6777 4.57031 25.2148 5.07812 25.2148Z",
                    ).toNodes(),
                    fill = stroke,
                    stroke = stroke,
                    strokeLineWidth = AIRPLAY_TRIANGLE_STROKE,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }
}

// ---- ArtworkMeshBackdrop (authentic BitChord 6x6 seam-locked mesh) ---------------------------

@Immutable
private class ArtworkMesh(
    val image: ImageBitmap,
    val topEdge: ImageBitmap,
)

private val meshCache = object : LinkedHashMap<String, ArtworkMesh>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ArtworkMesh>) = size > MESH_CACHE_ENTRIES
}

private fun meshOfBitmap(bitmap: Bitmap, seed: Int): ArtworkMesh? {
    val safe = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
        ?: return null
    val width = safe.width
    val height = safe.height
    if (width < 1 || height < 1) return null

    val cols = MESH_GRID.coerceAtMost(width)
    val rows = MESH_GRID.coerceAtMost(height)
    val cells = rows * cols
    val red = LongArray(cells)
    val green = LongArray(cells)
    val blue = LongArray(cells)
    val count = IntArray(cells)

    val line = IntArray(width)
    for (y in 0 until height) {
        safe.getPixels(line, 0, width, 0, y, width, 1)
        // Row 0 = artwork's bottom edge so the seam behind the full-bleed cover vanishes.
        val rowBase = ((height - 1 - y) * rows / height) * cols
        for (x in 0 until width) {
            val cell = rowBase + x * cols / width
            val pixel = line[x]
            red[cell] += (pixel shr 16) and 0xFF
            green[cell] += (pixel shr 8) and 0xFF
            blue[cell] += pixel and 0xFF
            count[cell]++
        }
    }

    val grid = IntArray(cells) { cell ->
        val n = count[cell].coerceAtLeast(1)
        meshArgb((red[cell] / n).toInt(), (green[cell] / n).toInt(), (blue[cell] / n).toInt()).meshLifted()
    }
    // Extract un-mirrored, un-shifted top row (artwork's top edge) so 1:1 Square melts seamlessly upward.
    val topRow = IntArray(cols) { x -> grid[(rows - 1) * cols + x] }
    val topTexels = IntArray(MESH_TEX) { tx ->
        val fx = (tx + 0.5f) / MESH_TEX * cols - 0.5f
        val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
        val x1 = (x0 + 1).coerceAtMost(cols - 1)
        lerpArgb(topRow[x0], topRow[x1], smoothstep(fx - x0))
    }
    val topScratch = IntArray(MESH_TEX)
    repeat(MESH_BLUR_PASSES) {
        boxBlurPass(topTexels, topScratch, MESH_TEX, 1, MESH_BLUR_RADIUS, horizontal = true)
        System.arraycopy(topScratch, 0, topTexels, 0, MESH_TEX)
    }
    val topEdge = Bitmap.createBitmap(topTexels, MESH_TEX, 1, Bitmap.Config.ARGB_8888).asImageBitmap()

    val texels = grid.rotatedBelowSeam(cols, rows, seed).resampled(cols, rows, MESH_TEX)
    val scratch = IntArray(texels.size)
    repeat(MESH_BLUR_PASSES) {
        boxBlurPass(texels, scratch, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = true)
        boxBlurPass(scratch, texels, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = false)
    }
    return ArtworkMesh(
        image = Bitmap.createBitmap(texels, MESH_TEX, MESH_TEX, Bitmap.Config.ARGB_8888).asImageBitmap(),
        topEdge = topEdge,
    )
}

private fun IntArray.rotatedBelowSeam(cols: Int, rows: Int, seed: Int): IntArray {
    if (rows <= 1) return this
    val random = Random(seed)
    val mirror = random.nextBoolean()
    val shift = random.nextInt(cols)
    val out = copyOf()
    for (row in 1 until rows) {
        val base = row * cols
        for (x in 0 until cols) {
            val src = if (mirror) cols - 1 - x else x
            out[base + x] = this[base + (src + shift) % cols]
        }
    }
    return out
}

private fun IntArray.resampled(cols: Int, rows: Int, size: Int): IntArray {
    val out = IntArray(size * size)
    for (ty in 0 until size) {
        val fy = (ty + 0.5f) / size * rows - 0.5f
        val y0 = floor(fy).toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val wy = smoothstep(fy - y0)
        for (tx in 0 until size) {
            val fx = (tx + 0.5f) / size * cols - 0.5f
            val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
            val x1 = (x0 + 1).coerceAtMost(cols - 1)
            val wx = smoothstep(fx - x0)
            val top = lerpArgb(this[y0 * cols + x0], this[y0 * cols + x1], wx)
            val bottom = lerpArgb(this[y1 * cols + x0], this[y1 * cols + x1], wx)
            out[ty * size + tx] = lerpArgb(top, bottom, wy)
        }
    }
    return out
}

private fun boxBlurPass(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val window = radius * 2 + 1
    val lines = if (horizontal) height else width
    val span = if (horizontal) width else height
    for (line in 0 until lines) {
        fun pixel(at: Int): Int {
            val clamped = at.coerceIn(0, span - 1)
            return if (horizontal) source[line * width + clamped] else source[clamped * width + line]
        }
        var red = 0
        var green = 0
        var blue = 0
        for (offset in -radius..radius) {
            val p = pixel(offset)
            red += (p shr 16) and 0xFF
            green += (p shr 8) and 0xFF
            blue += p and 0xFF
        }
        for (moving in 0 until span) {
            val index = if (horizontal) line * width + moving else moving * width + line
            target[index] = meshArgb(
                (red + window / 2) / window,
                (green + window / 2) / window,
                (blue + window / 2) / window,
            )
            val leaving = pixel(moving - radius)
            val entering = pixel(moving + radius + 1)
            red += ((entering shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
            green += ((entering shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun lerpArgb(from: Int, to: Int, t: Float): Int {
    if (t <= 0f) return from
    if (t >= 1f) return to
    fun ch(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + ((b - a) * t)).roundToInt().coerceIn(0, 255)
    }
    return meshArgb(ch(16), ch(8), ch(0))
}

private fun meshArgb(r: Int, g: Int, b: Int): Int =
    (0xFF shl 24) or (r shl 16) or (g shl 8) or b

private fun Int.meshLifted(): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(this, hsl)
    hsl[1] = (hsl[1] * MESH_VIBRANCE).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceAtLeast(MESH_FLOOR)
    return ColorUtils.HSLToColor(hsl)
}

private fun DrawScope.drawMesh(mesh: ArtworkMesh, seamY: Float, topSeamY: Float = 0f, alpha: Float) {
    if (alpha <= 0.001f) return
    val image = mesh.image
    val width = size.width.roundToInt()
    val height = size.height.roundToInt()
    if (topSeamY > 1f && seamY > topSeamY) {
        val topPx = topSeamY.roundToInt().coerceIn(0, height)
        val botPx = seamY.roundToInt().coerceIn(topPx, height)
        val midPx = (topPx + ((botPx - topPx) * 0.45f).roundToInt()).coerceIn(topPx, botPx)
        if (midPx > 0) {
            drawImage(
                image = mesh.topEdge,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(mesh.topEdge.width, 1),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(width, midPx),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
        }
        val lowerBand = botPx - midPx
        if (lowerBand > 0) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, 1),
                dstOffset = IntOffset(0, midPx),
                dstSize = IntSize(width, lowerBand),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
        }
        val remain = height - botPx
        if (remain > 0) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset(0, botPx),
                dstSize = IntSize(width, remain),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
        }
        return
    }
    val seamPx = seamY.roundToInt().coerceIn(0, height)
    if (seamPx > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, 1),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(width, seamPx),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }
    val remain = (size.height - seamPx).roundToInt()
    if (remain > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(0, seamPx),
            dstSize = IntSize(width, remain),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }
}

@Composable
private fun rememberArtworkMesh(artworkUrl: String?, preview: Boolean): ArtworkMesh? {
    val context = LocalContext.current
    var loaded by remember(artworkUrl) { mutableStateOf(artworkUrl?.let { meshCache[it] }) }

    LaunchedEffect(artworkUrl, preview) {
        if (preview || artworkUrl.isNullOrBlank()) {
            loaded = null
            return@LaunchedEffect
        }
        meshCache[artworkUrl]?.let {
            loaded = it
            return@LaunchedEffect
        }
        val built = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(MESH_PX)
                    .allowHardware(false)
                    .build()
                val bitmap = SingletonImageLoader.get(context).execute(request).image?.toBitmap()
                    ?: return@runCatching null
                withContext(Dispatchers.Default) {
                    meshOfBitmap(bitmap, artworkUrl.hashCode())
                }
            }.getOrNull()
        }
        if (built != null) {
            meshCache[artworkUrl] = built
            loaded = built
        }
    }
    return loaded
}

@Composable
private fun BitChordArtworkMeshBackdrop(
    mesh: ArtworkMesh?,
    seamDp: Dp,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    topSeamPx: Float = 0f,
    bottomSeamPx: Float = 0f,
) {
    var shown by remember { mutableStateOf(mesh) }
    var incoming by remember { mutableStateOf<ArtworkMesh?>(null) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(mesh) {
        if (mesh === shown) return@LaunchedEffect
        if (shown == null || mesh == null) {
            shown = mesh
            incoming = null
            fade.snapTo(0f)
            return@LaunchedEffect
        }
        incoming = mesh
        fade.snapTo(0f)
        fade.animateTo(1f, tween(durationMillis = MESH_FADE_MS, easing = FastOutSlowInEasing))
        shown = mesh
        incoming = null
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackColor),
    ) {
        val seamY = if (bottomSeamPx > 1f && bottomSeamPx > topSeamPx) {
            bottomSeamPx.coerceIn(0f, size.height)
        } else {
            seamDp.toPx().coerceIn(0f, size.height)
        }
        val topY = if (topSeamPx > 1f && seamY > topSeamPx) topSeamPx else 0f
        shown?.let { drawMesh(it, seamY = seamY, topSeamY = topY, alpha = 1f) }
        incoming?.let { drawMesh(it, seamY = seamY, topSeamY = topY, alpha = fade.value) }
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.06f),
                    Color.Black.copy(alpha = 0.30f),
                ),
            ),
        )
    }
}

// ---- Live Android STREAM_MUSIC volume & output route ----------------------------------------

private enum class CoverBurstKind { PLAY, PAUSE, LIKED, UNLIKED }

private data class OutputRouteInfo(
    val name: String,
    @DrawableRes val iconRes: Int?, // null = use BitChordGlyphs.AirPlay
    val kind: AudioOutputs.Kind = AudioOutputs.Kind.PHONE,
)

private fun formatSampleRateKhz(sr: Int): String =
    if (sr % 1000 == 0) "${sr / 1000} kHz"
    else String.format(java.util.Locale.US, "%.1f kHz", sr / 1000f)

@Composable
private fun rememberBluetoothCodecState(
    preview: Boolean,
    isBluetoothActive: Boolean,
): BluetoothCodecWatcher.State {
    if (preview || !isBluetoothActive) return BluetoothCodecWatcher.State.None
    val context = LocalContext.current
    val watcher = remember(context) { BluetoothCodecWatcher(context) }
    DisposableEffect(watcher) {
        watcher.start()
        onDispose { watcher.stop() }
    }
    val state by watcher.state.collectAsState()
    return state
}

@Composable
private fun rememberSystemVolume(preview: Boolean): Pair<Float, (Float) -> Unit> {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    fun readFraction(): Float {
        if (preview || audioManager == null) return 0.62f
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max).coerceIn(0f, 1f)
    }

    var level by remember { mutableFloatStateOf(readFraction()) }

    DisposableEffect(context, audioManager, preview) {
        if (preview || audioManager == null) return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                level = readFraction()
            }
        }
        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val setLevel: (Float) -> Unit = remember(audioManager, preview) {
        { frac ->
            val clamped = frac.coerceIn(0f, 1f)
            level = clamped
            if (!preview && audioManager != null) {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val target = (clamped * max).roundToInt().coerceIn(0, max)
                runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
            }
        }
    }
    return level to setLevel
}

@Composable
private fun rememberOutputRoute(
    preview: Boolean,
    connection: com.mochyy.mochymusic.playback.PlayerConnection?,
    refreshKey: Any?,
): OutputRouteInfo {
    val context = LocalContext.current
    val serviceDevices by remember(connection) {
        connection?.service?.audioOutputs?.devices ?: MutableStateFlow(emptyList())
    }.collectAsState()
    var routeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(context, connection, preview) {
        if (preview) return@DisposableEffect onDispose { }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val delayedTick = Runnable {
            connection?.service?.audioOutputs?.refresh()
            routeTick++
        }
        fun bumpRoute() {
            connection?.service?.audioOutputs?.refresh()
            routeTick++
            mainHandler.removeCallbacks(delayedTick)
            mainHandler.postDelayed(delayedTick, 350L)
        }
        val deviceCallback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = bumpRoute()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = bumpRoute()
        }
        val routeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: android.content.Intent?) = bumpRoute()
        }
        runCatching { audioManager?.registerAudioDeviceCallback(deviceCallback, mainHandler) }
        val filter = IntentFilter().apply {
            addAction("android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED")
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                routeReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
            )
        }
        onDispose {
            mainHandler.removeCallbacks(delayedTick)
            runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
            runCatching { context.unregisterReceiver(routeReceiver) }
        }
    }

    return remember(context, preview, refreshKey, serviceDevices, routeTick) {
        if (preview) return@remember OutputRouteInfo("Phone Speaker", null, AudioOutputs.Kind.PHONE)
        val activeFromService = serviceDevices.firstOrNull { it.isActive }
        if (activeFromService != null) {
            return@remember when (activeFromService.kind) {
                AudioOutputs.Kind.BLUETOOTH -> {
                    val label = activeFromService.name.ifBlank { "Bluetooth" }
                    val icon = if (activeFromService.type == AudioDeviceInfo.TYPE_BLE_SPEAKER || label.contains("speaker", ignoreCase = true)) {
                        R.drawable.ic_bitchord_output_speaker
                    } else {
                        R.drawable.ic_bitchord_output_buds
                    }
                    OutputRouteInfo(label, icon, AudioOutputs.Kind.BLUETOOTH)
                }
                AudioOutputs.Kind.USB -> OutputRouteInfo(
                    activeFromService.name.ifBlank { "USB DAC" },
                    R.drawable.ic_bitchord_output_buds,
                    AudioOutputs.Kind.USB,
                )
                AudioOutputs.Kind.WIRED ->
                    OutputRouteInfo("Wired Headphones", R.drawable.ic_bitchord_output_buds, AudioOutputs.Kind.WIRED)
                AudioOutputs.Kind.HDMI -> OutputRouteInfo(
                    activeFromService.name.ifBlank { "HDMI" },
                    R.drawable.ic_bitchord_output_speaker,
                    AudioOutputs.Kind.HDMI,
                )
                AudioOutputs.Kind.PHONE ->
                    OutputRouteInfo("Phone Speaker", null, AudioOutputs.Kind.PHONE)
            }
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return@remember OutputRouteInfo("Phone Speaker", null, AudioOutputs.Kind.PHONE)
        val preferred = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                audioManager.getAudioDevicesForAttributes(AudioOutputs.MediaAttributes).firstOrNull()
            }.getOrNull()
        } else null
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
        val chosen = preferred ?: outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        } ?: outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        } ?: outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        when (chosen?.let { AudioOutputs.kindOf(it.type) }) {
            AudioOutputs.Kind.BLUETOOTH -> {
                val label = chosen.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                val icon = if (chosen.type == AudioDeviceInfo.TYPE_BLE_SPEAKER || label.contains("speaker", ignoreCase = true)) {
                    R.drawable.ic_bitchord_output_speaker
                } else {
                    R.drawable.ic_bitchord_output_buds
                }
                OutputRouteInfo(label, icon, AudioOutputs.Kind.BLUETOOTH)
            }
            AudioOutputs.Kind.USB -> OutputRouteInfo(
                chosen.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC",
                R.drawable.ic_bitchord_output_buds,
                AudioOutputs.Kind.USB,
            )
            AudioOutputs.Kind.WIRED ->
                OutputRouteInfo("Wired Headphones", R.drawable.ic_bitchord_output_buds, AudioOutputs.Kind.WIRED)
            AudioOutputs.Kind.HDMI -> OutputRouteInfo(
                chosen.productName?.toString()?.takeIf { it.isNotBlank() } ?: "HDMI",
                R.drawable.ic_bitchord_output_speaker,
                AudioOutputs.Kind.HDMI,
            )
            else -> OutputRouteInfo("Phone Speaker", null, AudioOutputs.Kind.PHONE)
        }
    }
}

// ---- Main Entry Point ------------------------------------------------------------------------

@Composable
internal fun BitChordPlayerStyle(
    actions: StyleActions,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val connection = LocalPlayerConnection.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val tones = rememberStyleTones()
    val track = rememberStyleTrack()
    val carousel = rememberStyleCarousel(preview)
    val position = rememberLivePosition(animated = !preview, preview = preview)
    val durationMs = rememberDurationMs()
    val playedSeconds = rememberPlayedSeconds(position)
    val lyrics = rememberStyleLyrics(readings = false, loadLyrics = !preview, includeBackground = true)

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
    val badgeStyle by rememberEnumPreference(BitChordBadgeStyleKey, BitChordBadgeStyle.APPLE)
    val badgeUi = remember(facts, larp, badgeStyle) {
        val larpText = larp?.let { larpBadgeText(it) }
        when {
            larpText != null -> AudioBadgeUi(
                label = larpText,
                icon = AudioBadgeIcon.APPLE_LOSSLESS,
            )
            else -> resolveAudioBadge(
                facts = facts,
                technical = badgeStyle == BitChordBadgeStyle.TECHNICAL,
            )
        }
    }

    val coverMode by rememberEnumPreference(BitChordCoverModeKey, BitChordCoverMode.FULL_BLEED)
    val handleStyle by rememberEnumPreference(
        com.mochyy.mochymusic.constants.BitChordHandleStyleKey,
        com.mochyy.mochymusic.constants.BitChordHandleStyle.HIDDEN,
    )
    val backdropMode by rememberEnumPreference(BitChordBackdropModeKey, BitChordBackdropMode.ARTWORK_MESH)
    val lyricLinesMode by rememberEnumPreference(BitChordLyricLinesKey, BitChordLyricLines.TWO_LINES)
    val likeIconStyle by rememberEnumPreference(BitChordLikeIconKey, BitChordLikeIcon.STAR)
    val vibrantChromePref by rememberPreference(BitChordVibrantChromeKey, defaultValue = true)
    val showVolumeBar by rememberPreference(BitChordShowVolumeBarKey, defaultValue = false)
    val showQualityBadge by rememberPreference(BitChordShowQualityBadgeKey, defaultValue = true)
    val showOutputName by rememberPreference(BitChordShowOutputNameKey, defaultValue = true)
    val showTotalDuration by rememberPreference(BitChordShowTotalDurationKey, defaultValue = false)
    val doubleTapAction by rememberEnumPreference(BitChordDoubleTapActionKey, BitChordDoubleTapAction.LIKE)
    val holdSpeed = remember(connection) { connection?.let { HoldSpeed { it.player } } }
    DisposableEffect(holdSpeed) { onDispose { holdSpeed?.end() } }
    var holdSpeedLabel by remember { mutableStateOf<String?>(null) }
    var rootTopLeft by remember { mutableStateOf(Offset.Zero) }

    val mesh = if (backdropMode == BitChordBackdropMode.ARTWORK_MESH) {
        rememberArtworkMesh(track.artwork, preview = preview)
    } else null
    val seedColor = LocalArtworkColor.current
    val targetArtworkTint = remember(seedColor, backdropMode) {
        if (backdropMode == BitChordBackdropMode.PURE_BLACK) Color.White
        else lerpColor(Color.White, seedColor, 0.34f).copy(alpha = 1f)
    }
    val artworkTint by animateColorAsState(
        targetValue = targetArtworkTint,
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "bcArtworkTint",
    )
    val playingMeta by remember(connection) {
        connection?.mediaMetadata ?: MutableStateFlow<com.mochyy.mochymusic.models.MediaMetadata?>(null)
    }.collectAsState()
    val queueSnapshot by remember(connection) {
        connection?.queueSnapshot ?: MutableStateFlow(com.mochyy.mochymusic.ui.player.models.QueueState())
    }.collectAsState()
    val abLoopStartMs by remember(connection) {
        connection?.abLoopStartMs ?: MutableStateFlow<Long?>(null)
    }.collectAsState()
    val abLoopEndMs by remember(connection) {
        connection?.abLoopEndMs ?: MutableStateFlow<Long?>(null)
    }.collectAsState()
    val onOpenTitleTarget: () -> Unit = {
        val albumId = playingMeta?.album?.id?.takeIf { it.isNotBlank() }
        if (albumId != null) actions.onOpenAlbum(albumId)
        else actions.onOpenSheet?.invoke(SheetKind.SongDetails)
    }
    val onOpenArtistTarget: () -> Unit = {
        val validArtists = playingMeta?.artists?.filter { !it.id.isNullOrBlank() }.orEmpty()
        if (validArtists.size == 1) actions.onOpenArtist(validArtists.first().id!!)
        else actions.onOpenSheet?.invoke(SheetKind.SongDetails)
    }
    val nextQueueSong = queueSnapshot.items.getOrNull(queueSnapshot.currentIndex + 1)
    val showUpNextPreview = !preview && nextQueueSong != null &&
        durationMs >= 30_000L &&
        playedSeconds * 1_000L >= (durationMs * 3L) / 4L &&
        playedSeconds * 1_000L < durationMs
    val backdropBreathDim by animateFloatAsState(
        targetValue = if (isPlaying || preview) 0f else 0.08f,
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "bcBackdropBreath",
    )
    val abLoopPillLabel = remember(abLoopStartMs, abLoopEndMs) {
        val s = abLoopStartMs ?: return@remember null
        val e = abLoopEndMs
        if (e != null) context.getString(R.string.verse_ab_loop_active, makeTimeString(s), makeTimeString(e))
        else context.getString(R.string.verse_ab_loop_point_a, makeTimeString(s))
    }
    val targetFallbackColor = remember(seedColor, backdropMode) {
        if (backdropMode == BitChordBackdropMode.PURE_BLACK) return@remember Color.Black
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seedColor.toArgb(), hsl)
        if (hsl[1] < 0.05f) FallbackBackdrop
        else {
            hsl[1] = hsl[1].coerceAtMost(0.45f)
            hsl[2] = hsl[2].coerceIn(0.08f, 0.16f)
            Color(ColorUtils.HSLToColor(hsl))
        }
    }
    val fallbackColor by animateColorAsState(
        targetValue = targetFallbackColor,
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "bcFallbackColor",
    )

    val titleText = track.title.ifBlank { if (preview) "Now Playing" else "" }
    val artistText = track.artist.ifBlank { if (preview) "Artist" else "" }
    val (volume, setVolume) = rememberSystemVolume(preview = preview)
    val outputRoute = rememberOutputRoute(preview = preview, connection = connection, refreshKey = mediaId)
    val btCodecState = rememberBluetoothCodecState(
        preview = preview,
        isBluetoothActive = outputRoute.kind == AudioOutputs.Kind.BLUETOOTH,
    )
    val usbMixer by remember(connection) {
        connection?.service?.audioOutputs?.mixer ?: MutableStateFlow(null)
    }.collectAsState()
    val smartOutputCaption = remember(outputRoute, btCodecState, usbMixer, facts?.sampleRate) {
        val streamRate = facts?.sampleRate?.takeIf { it > 0 }
        when (outputRoute.kind) {
            AudioOutputs.Kind.BLUETOOTH -> when (btCodecState) {
                is BluetoothCodecWatcher.State.Known -> {
                    val rate = btCodecState.codec.sampleRate?.takeIf { it > 0 } ?: streamRate
                    buildString {
                        append(outputRoute.name)
                        append(" \u2022 ")
                        append(btCodecState.codec.name)
                        if (rate != null) {
                            append(" \u2022 ")
                            append(formatSampleRateKhz(rate))
                        }
                    }
                }
                is BluetoothCodecWatcher.State.LeAudio -> {
                    buildString {
                        append(outputRoute.name)
                        append(" \u2022 LC3")
                        if (streamRate != null) {
                            append(" \u2022 ")
                            append(formatSampleRateKhz(streamRate))
                        }
                    }
                }
                else -> if (streamRate != null) "${outputRoute.name} \u2022 ${formatSampleRateKhz(streamRate)}" else outputRoute.name
            }
            AudioOutputs.Kind.USB -> {
                val rate = usbMixer?.sampleRate?.takeIf { it > 0 } ?: streamRate
                if (rate != null) "${outputRoute.name} \u2022 ${formatSampleRateKhz(rate)}" else outputRoute.name
            }
            else -> if (streamRate != null) "${outputRoute.name} \u2022 ${formatSampleRateKhz(streamRate)}" else outputRoute.name
        }
    }
    var coverBurstKind by remember { mutableStateOf<CoverBurstKind?>(null) }
    var coverBurstSeq by remember { mutableIntStateOf(0) }
    val sleepTimer = connection?.service?.sleepTimer
    var sleepTimerLabel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(
        sleepTimer,
        sleepTimer?.isActive,
        sleepTimer?.isRunning,
        sleepTimer?.triggerTime,
        sleepTimer?.isPaused,
        sleepTimer?.pauseWhenSongEnd,
        preview,
    ) {
        if (preview || sleepTimer == null || !sleepTimer.isActive) {
            sleepTimerLabel = null
            return@LaunchedEffect
        }
        when {
            sleepTimer.pauseWhenSongEnd -> sleepTimerLabel = context.getString(R.string.verse_sleep_end_of_track)
            sleepTimer.isPaused -> sleepTimerLabel = makeTimeString(sleepTimer.remainingMillisWhenPaused)
            else -> {
                while (sleepTimer.isRunning) {
                    val left = (sleepTimer.triggerTime - System.currentTimeMillis()).coerceAtLeast(0L)
                    sleepTimerLabel = makeTimeString(left)
                    delay(1_000L)
                }
                sleepTimerLabel = null
            }
        }
    }
    val chrome = !preview && vibrantChromePref && backdropMode != BitChordBackdropMode.PURE_BLACK

    val lyricsPosition = position.withLyricsOffset()
    val allLines = lyrics.lines
    val mainLines = remember(allLines) { allLines.filter { !it.isBackground } }
    var lyricPair by remember(allLines) { mutableStateOf<Pair<BitChordLyricRow1?, String?>>(null to null) }
    LaunchedEffect(allLines, mainLines, isPlaying, preview, durationMs) {
        if (preview || allLines.none { !isInterludeMarker(it.text) }) {
            lyricPair = null to null
            return@LaunchedEffect
        }
        val hasTimedLines = allLines.any { it.time > 0L }
        if (!hasTimedLines) {
            val sung = allLines.filter { !isInterludeMarker(it.text) }
            val first = sung.firstOrNull()
            lyricPair = first?.let { BitChordLyricRow1.Text(it.text, it.isBackground) } to sung.getOrNull(1)?.text
            return@LaunchedEffect
        }
        while (true) {
            val posMs = lyricsPosition.positionMs()
            val allIdx = com.mochyy.mochymusic.lyrics.LyricsUtils.findCurrentLineIndex(allLines, posMs)
            val mainIdx = com.mochyy.mochymusic.lyrics.LyricsUtils.findCurrentLineIndex(mainLines, posMs)
            val computed: Pair<BitChordLyricRow1?, String?> = when {
                allIdx < 0 -> {
                    val firstSung = allLines.firstOrNull { !isInterludeMarker(it.text) }
                    if (firstSung == null) {
                        null to null
                    } else if (firstSung.time >= 4_000L) {
                        BitChordLyricRow1.Interlude(0L, firstSung.time) to firstSung.text
                    } else {
                        val secondSung = allLines.dropWhile { it !== firstSung }.drop(1).firstOrNull { !isInterludeMarker(it.text) }
                        BitChordLyricRow1.Text(firstSung.text, firstSung.isBackground) to secondSung?.text
                    }
                }
                allIdx >= allLines.size -> {
                    val lastSung = allLines.lastOrNull { !isInterludeMarker(it.text) }
                    lastSung?.let { BitChordLyricRow1.Text(it.text, it.isBackground) } to null
                }
                else -> {
                    val candidate = allLines[allIdx]
                    val (active, activeIdxInAll) = if (!candidate.isBackground) {
                        candidate to allIdx
                    } else {
                        val mainActive = mainLines.getOrNull(mainIdx)
                        val mainWordEndMs = mainActive?.words?.lastOrNull()?.endTime?.let { (it * 1000.0).toLong() }
                        val mainStillSinging = mainActive != null && (
                            (mainWordEndMs != null && posMs < mainWordEndMs + 250L) ||
                                (mainWordEndMs == null && (candidate.time - mainActive.time) in 0L..1_199L)
                            )
                        if (mainStillSinging && mainActive != null) {
                            val resolvedIdx = allLines.indexOfFirst { it === mainActive }.takeIf { it >= 0 } ?: allIdx
                            mainActive to resolvedIdx
                        } else {
                            candidate to allIdx
                        }
                    }
                    val activeEndMs = active.words?.lastOrNull()?.endTime?.let { (it * 1000.0).toLong() }
                    val nextSungIdx = ((activeIdxInAll + 1) until allLines.size).firstOrNull { idx ->
                        val entry = allLines[idx]
                        if (isInterludeMarker(entry.text)) return@firstOrNull false
                        if (!active.isBackground && entry.isBackground && activeEndMs != null && entry.time <= activeEndMs + 250L) {
                            return@firstOrNull false
                        }
                        true
                    }
                    val nextSung = nextSungIdx?.let { allLines[it] }
                    when {
                        isInterludeMarker(active.text) -> {
                            val startMs = active.time
                            val endMs = nextSung?.time ?: durationMs.coerceAtLeast(startMs + 4_000L)
                            BitChordLyricRow1.Interlude(startMs, endMs) to nextSung?.text
                        }
                        activeEndMs != null && nextSung != null && (nextSung.time - activeEndMs) >= 4_000L && posMs >= activeEndMs + 400L -> {
                            BitChordLyricRow1.Interlude(activeEndMs, nextSung.time) to nextSung.text
                        }
                        else -> {
                            BitChordLyricRow1.Text(active.text, active.isBackground) to nextSung?.text
                        }
                    }
                }
            }
            if (computed != lyricPair) lyricPair = computed
            delay(if (isPlaying) 100L else 350L)
        }
    }
    val activeLyricRow1 = lyricPair.first
    val nextLyricLine = lyricPair.second

    val effectiveBadge = if (showQualityBadge) badgeUi else null

    StyleFrame(
        preview = preview,
        modifier = modifier.then(
            if (!preview) Modifier.onGloballyPositioned { rootTopLeft = it.positionInRoot() } else Modifier
        ),
        tones = tones,
        background = { Box(Modifier.fillMaxSize().background(fallbackColor)) },
        onLongPress = if (!preview) ({ (actions.onHoldToStudio ?: actions.onEditPlayer).invoke() }) else null,
        onDoubleTap = if (!preview) ({ localOffset ->
            when (doubleTapAction) {
                BitChordDoubleTapAction.LIKE -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val rootPos = rootTopLeft + localOffset
                    if (actions.onDoubleTapLike != null) {
                        actions.onDoubleTapLike.invoke(rootPos)
                    } else {
                        coverBurstKind = if (liked) CoverBurstKind.UNLIKED else CoverBurstKind.LIKED
                        coverBurstSeq++
                        connection?.toggleLike()
                    }
                }
                BitChordDoubleTapAction.PLAY_PAUSE -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coverBurstKind = if (isPlaying) CoverBurstKind.PAUSE else CoverBurstKind.PLAY
                    coverBurstSeq++
                    connection?.togglePlayPause()
                }
                BitChordDoubleTapAction.OFF -> Unit
            }
        }) else null,
    ) { landscape, _, _ ->
        val insets = styleInsets(landscape)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compact = maxWidth < 220.dp
            val morphPages = LocalPlayerPages.current.takeIf { !preview && !compact }
            val coverFlyLayer = if (morphPages != null) rememberGraphicsLayer() else null
            val heroMelts = remember { (1f - HERO_FADE_FRACTION)..1f }

            if (landscape && !compact) {
                BitChordBackdropLayer(
                    mode = backdropMode,
                    mesh = mesh,
                    artworkUrl = track.artwork,
                    seamDp = 0.dp,
                    fallbackColor = fallbackColor,
                    preview = preview,
                )
                if (backdropBreathDim > 0.001f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdropBreathDim)))
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left half: full-bleed dissolving cover OR floating rounded card
                    Box(modifier = Modifier.weight(0.46f).fillMaxHeight()) {
                        if (coverMode != BitChordCoverMode.ROUNDED_CARD) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .playerCoverEnd(morphPages, coverFlyLayer, corner = 0f, melts = null)
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        val fadeStart = size.width * (1f - LANDSCAPE_FADE_FRACTION)
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colorStops = HorizontalDissolveStops,
                                                startX = fadeStart,
                                                endX = size.width,
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (coverFlyLayer == null) Modifier
                                            else Modifier.drawWithContent {
                                                coverFlyLayer.record { this@drawWithContent.drawContent() }
                                                drawLayer(coverFlyLayer)
                                            },
                                        ),
                                ) {
                                    BitChordCoverLayer(
                                        carousel = carousel,
                                        artworkUrl = track.artwork,
                                        preview = preview,
                                    )
                                }
                                BitChordAnimatedCanvasOverlay(
                                    carousel = carousel,
                                    preview = preview,
                                    morphPages = morphPages,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = insets.start + 24.dp, top = insets.top + 20.dp, bottom = insets.bottom + 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BitChordRoundedCoverCard(
                                    carousel = carousel,
                                    artworkUrl = track.artwork,
                                    isPlaying = isPlaying,
                                    preview = preview,
                                    pages = morphPages,
                                    flyLayer = coverFlyLayer,
                                    modifier = Modifier
                                        .fillMaxHeight(0.86f)
                                        .aspectRatio(1f),
                                )
                            }
                        }
                        if (!preview) {
                            BitChordDoubleTapBurstOverlay(
                                kind = coverBurstKind,
                                seq = coverBurstSeq,
                                likeIconStyle = likeIconStyle,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val f = morphPages?.flown() ?: 0f
                                if (f > 0.001f) {
                                    alpha = (1f - f * 1.35f).coerceIn(0f, 1f)
                                    translationY = f * 24.dp.toPx()
                                }
                            }
                            .padding(
                                start = 20.dp,
                                end = insets.end + 32.dp,
                                top = insets.top + 16.dp,
                                bottom = insets.bottom + 14.dp,
                            ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = PLAYER_MAX_WIDTH)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BitChordSongInfoRow(
                                title = titleText,
                                artist = artistText,
                                liked = liked,
                                likeIconStyle = likeIconStyle,
                                preview = preview,
                                chrome = chrome,
                                likeBurst = actions.likeBurst,
                                onToggleLike = { connection?.toggleLike() },
                                onLikeLongClick = { actions.onOpenSheet?.invoke(SheetKind.AddToPlaylist) },
                                onTitleClick = onOpenTitleTarget,
                                onArtistClick = onOpenArtistTarget,
                                onTitleLongClick = { actions.onOpenSheet?.invoke(SheetKind.SongDetails) },
                                onMoreClick = { actions.onOtherMenu() },
                                onMoreLongClick = { actions.onEditPlayer() },
                            )
                            BitChordLyricStrip(
                                currentRow1 = activeLyricRow1,
                                nextLine = nextLyricLine,
                                positionProvider = { lyricsPosition.positionMs() },
                                isPlaying = isPlaying,
                                mode = lyricLinesMode,
                                chrome = chrome,
                                onClick = { actions.onLyrics?.invoke() },
                            )
                            BitChordScrubberSection(
                                position = position,
                                durationMs = durationMs,
                                playedSeconds = playedSeconds,
                                badgeUi = effectiveBadge,
                                showTotalDuration = showTotalDuration,
                                preview = preview,
                                chrome = chrome,
                                accentColor = artworkTint,
                                abLoopStartMs = abLoopStartMs,
                                abLoopEndMs = abLoopEndMs,
                                onSeekCommit = { connection?.seekTo(it) },
                                onBadgeClick = { actions.onOpenSheet?.invoke(SheetKind.StreamInfo) },
                                onBadgeLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (com.mochyy.mochymusic.utils.OfflineMode.isOn && connection?.service?.isSongDownloaded(playingMeta?.id) == true) {
                                        com.mochyy.mochymusic.ui.component.TopToaster.show(
                                            context.getString(R.string.verse_playing_downloaded_copy),
                                        )
                                    } else {
                                        val nextName = connection?.service?.switchToNextProvider()
                                        if (nextName != null) {
                                            com.mochyy.mochymusic.ui.component.TopToaster.show(
                                                context.getString(R.string.verse_switching_provider, nextName),
                                            )
                                        } else {
                                            com.mochyy.mochymusic.ui.component.TopToaster.show(
                                                context.getString(R.string.verse_no_other_provider),
                                            )
                                        }
                                    }
                                },
                            )
                            if (showVolumeBar) {
                                Spacer(Modifier.height(8.dp))
                                BitChordTransportRow(
                                    isPlaying = isPlaying,
                                    preview = preview,
                                    compact = true,
                                    shuffleOn = shuffleOn,
                                    repeatMode = repeatMode,
                                    accentColor = artworkTint,
                                    showModeButtons = true,
                                    holdSpeedLabel = holdSpeedLabel,
                                    onPrevious = { connection?.seekToPrevious() },
                                    onTogglePlay = { connection?.togglePlayPause() },
                                    onNext = { connection?.seekToNext() },
                                    onToggleShuffle = { connection?.toggleShuffle() },
                                    onToggleRepeat = { connection?.toggleRepeat() },
                                    onPreviousHoldStart = { holdSpeed?.start(HoldSlowFactor); holdSpeedLabel = "0.5\u00D7" },
                                    onNextHoldStart = { holdSpeed?.start(HoldFastFactor); holdSpeedLabel = "2\u00D7" },
                                    onHoldEnd = { holdSpeed?.end(); holdSpeedLabel = null },
                                )
                                Spacer(Modifier.height(10.dp))
                                BitChordVolumeRow(
                                    value = volume,
                                    chrome = chrome,
                                    interactive = !preview,
                                    onValueChange = setVolume,
                                )
                                Spacer(Modifier.height(4.dp))
                            } else {
                                Spacer(Modifier.height(10.dp))
                                BitChordTransportRow(
                                    isPlaying = isPlaying,
                                    preview = preview,
                                    compact = true,
                                    shuffleOn = shuffleOn,
                                    repeatMode = repeatMode,
                                    accentColor = artworkTint,
                                    showModeButtons = true,
                                    holdSpeedLabel = holdSpeedLabel,
                                    onPrevious = { connection?.seekToPrevious() },
                                    onTogglePlay = { connection?.togglePlayPause() },
                                    onNext = { connection?.seekToNext() },
                                    onToggleShuffle = { connection?.toggleShuffle() },
                                    onToggleRepeat = { connection?.toggleRepeat() },
                                    onPreviousHoldStart = { holdSpeed?.start(HoldSlowFactor); holdSpeedLabel = "0.5\u00D7" },
                                    onNextHoldStart = { holdSpeed?.start(HoldFastFactor); holdSpeedLabel = "2\u00D7" },
                                    onHoldEnd = { holdSpeed?.end(); holdSpeedLabel = null },
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                            BitChordActionRow(
                                shuffleOn = shuffleOn,
                                repeatMode = repeatMode,
                                outputRoute = outputRoute,
                                chrome = chrome,
                                interactive = !preview,
                                onLyrics = { actions.onLyrics?.invoke() },
                                onOutput = { actions.onOpenSheet?.invoke(SheetKind.Output) },
                                onQueue = { actions.onQueue?.invoke() },
                            )
                            if (showOutputName || showUpNextPreview) {
                                Spacer(Modifier.height(2.dp))
                                AnimatedContent(
                                    targetState = if (showUpNextPreview) nextQueueSong else null,
                                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
                                    label = "bcLandCaption",
                                ) { upNext ->
                                    if (upNext != null) {
                                        BitChordUpNextPill(
                                            text = context.getString(R.string.verse_up_next_prefix, "${upNext.title} — ${upNext.artist}".trimEnd(' ', '—')),
                                            onClick = { actions.onQueue?.invoke() },
                                        )
                                    } else if (showOutputName) {
                                        BitChordOutputCaption(
                                            text = smartOutputCaption,
                                            chrome = chrome,
                                            onClick = { actions.onOpenSheet?.invoke(SheetKind.Output) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (!compact && (sleepTimerLabel != null || abLoopPillLabel != null)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = insets.top + 14.dp, end = insets.end + 18.dp)
                            .graphicsLayer {
                                val f = morphPages?.flown() ?: 0f
                                alpha = (1f - f * 2f).coerceIn(0f, 1f)
                            },
                    ) {
                        if (abLoopPillLabel != null) {
                            BitChordAbLoopPill(
                                label = abLoopPillLabel,
                                accentColor = artworkTint,
                                onClick = {
                                    if (abLoopEndMs == null) connection?.setAbLoopB()
                                    else connection?.clearAbLoop()
                                },
                            )
                        }
                        if (sleepTimerLabel != null) {
                            BitChordSleepTimerPill(
                                label = sleepTimerLabel.orEmpty(),
                                onClick = { actions.onOpenSheet?.invoke(SheetKind.SleepTimer) },
                            )
                        }
                    }
                }
            } else {
                // Portrait: BitChord's authentic full-bleed dissolving cover, Full-Bleed Square (1:1), OR floating rounded card
                val isClassicFullBleed = coverMode == BitChordCoverMode.FULL_BLEED
                val isSquareBleed = coverMode == BitChordCoverMode.FULL_BLEED_SQUARE
                val portraitHeroMelts = remember { (1f - HERO_FADE_FRACTION)..1f }
                val heroHeight = if (compact) {
                    maxHeight * 0.50f
                } else if (isSquareBleed) {
                    maxWidth.coerceAtMost(maxHeight * 0.54f)
                } else if (showVolumeBar) {
                    (maxHeight * 0.52f).coerceIn(maxWidth * 0.72f, maxWidth * 1.15f)
                } else {
                    (maxHeight * 0.56f).coerceIn(maxWidth * 0.78f, maxWidth * 1.22f)
                }

                // Layer 0: backdrop (ArtworkMesh / Blurred Cover / Pure Black)
                var squareSeamTopPx by remember { mutableFloatStateOf(0f) }
                var squareSeamBottomPx by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(isSquareBleed) {
                    if (!isSquareBleed) {
                        squareSeamTopPx = 0f
                        squareSeamBottomPx = 0f
                    }
                }
                BitChordBackdropLayer(
                    mode = backdropMode,
                    mesh = mesh,
                    artworkUrl = track.artwork,
                    seamDp = if (isClassicFullBleed) heroHeight else 0.dp,
                    fallbackColor = fallbackColor,
                    preview = preview,
                    topSeamPx = if (isSquareBleed) squareSeamTopPx else 0f,
                    bottomSeamPx = if (isSquareBleed) squareSeamBottomPx else 0f,
                )
                if (backdropBreathDim > 0.001f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdropBreathDim)))
                }

                // Layer 2 builder shared across cover modes so bottom controls stay at exact same Y position
                val bottomSection: @Composable (Modifier) -> Unit = { colMod ->
                    Column(
                        modifier = colMod
                            .widthIn(max = PLAYER_MAX_WIDTH)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val f = morphPages?.flown() ?: 0f
                                if (f > 0.001f) {
                                    alpha = (1f - f * 1.35f).coerceIn(0f, 1f)
                                    translationY = f * 28.dp.toPx()
                                }
                            }
                            .padding(
                                horizontal = if (compact) 12.dp else PLAYER_GUTTER,
                            )
                            .padding(
                                bottom = if (compact) 8.dp else insets.bottom + 10.dp,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BitChordSongInfoRow(
                            title = titleText,
                            artist = artistText,
                            liked = liked,
                            likeIconStyle = likeIconStyle,
                            preview = preview,
                            chrome = chrome,
                            compact = compact,
                            likeBurst = actions.likeBurst,
                            onToggleLike = { connection?.toggleLike() },
                            onLikeLongClick = { actions.onOpenSheet?.invoke(SheetKind.AddToPlaylist) },
                            onTitleClick = onOpenTitleTarget,
                            onArtistClick = onOpenArtistTarget,
                            onTitleLongClick = { actions.onOpenSheet?.invoke(SheetKind.SongDetails) },
                            onMoreClick = { actions.onOtherMenu() },
                            onMoreLongClick = { actions.onEditPlayer() },
                        )

                        if (!compact) {
                            BitChordLyricStrip(
                                currentRow1 = activeLyricRow1,
                                nextLine = nextLyricLine,
                                positionProvider = { lyricsPosition.positionMs() },
                                isPlaying = isPlaying,
                                mode = lyricLinesMode,
                                chrome = chrome,
                                onClick = { actions.onLyrics?.invoke() },
                            )
                        }

                        BitChordScrubberSection(
                            position = position,
                            durationMs = durationMs,
                            playedSeconds = playedSeconds,
                            badgeUi = if (compact) null else effectiveBadge,
                            showTotalDuration = showTotalDuration,
                            preview = preview,
                            chrome = chrome,
                            compact = compact,
                            accentColor = artworkTint,
                            abLoopStartMs = abLoopStartMs,
                            abLoopEndMs = abLoopEndMs,
                            onSeekCommit = { connection?.seekTo(it) },
                            onBadgeClick = { actions.onOpenSheet?.invoke(SheetKind.StreamInfo) },
                            onBadgeLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (com.mochyy.mochymusic.utils.OfflineMode.isOn && connection?.service?.isSongDownloaded(playingMeta?.id) == true) {
                                    com.mochyy.mochymusic.ui.component.TopToaster.show(
                                        context.getString(R.string.verse_playing_downloaded_copy),
                                    )
                                } else {
                                    val nextName = connection?.service?.switchToNextProvider()
                                    if (nextName != null) {
                                        com.mochyy.mochymusic.ui.component.TopToaster.show(
                                            context.getString(R.string.verse_switching_provider, nextName),
                                        )
                                    } else {
                                        com.mochyy.mochymusic.ui.component.TopToaster.show(
                                            context.getString(R.string.verse_no_other_provider),
                                        )
                                    }
                                }
                            },
                        )

                        if (!compact && showVolumeBar) {
                            Spacer(Modifier.height(8.dp))
                            BitChordTransportRow(
                                isPlaying = isPlaying,
                                preview = preview,
                                compact = false,
                                shuffleOn = shuffleOn,
                                repeatMode = repeatMode,
                                accentColor = artworkTint,
                                showModeButtons = true,
                                holdSpeedLabel = holdSpeedLabel,
                                onPrevious = { connection?.seekToPrevious() },
                                onTogglePlay = { connection?.togglePlayPause() },
                                onNext = { connection?.seekToNext() },
                                onToggleShuffle = { connection?.toggleShuffle() },
                                onToggleRepeat = { connection?.toggleRepeat() },
                                onPreviousHoldStart = { holdSpeed?.start(HoldSlowFactor); holdSpeedLabel = "0.5\u00D7" },
                                onNextHoldStart = { holdSpeed?.start(HoldFastFactor); holdSpeedLabel = "2\u00D7" },
                                onHoldEnd = { holdSpeed?.end(); holdSpeedLabel = null },
                            )
                            Spacer(Modifier.height(12.dp))
                            BitChordVolumeRow(
                                value = volume,
                                chrome = chrome,
                                interactive = !preview,
                                onValueChange = setVolume,
                            )
                            Spacer(Modifier.height(6.dp))
                        } else if (!compact) {
                            Spacer(Modifier.height(14.dp))
                            BitChordTransportRow(
                                isPlaying = isPlaying,
                                preview = preview,
                                compact = false,
                                shuffleOn = shuffleOn,
                                repeatMode = repeatMode,
                                accentColor = artworkTint,
                                showModeButtons = true,
                                holdSpeedLabel = holdSpeedLabel,
                                onPrevious = { connection?.seekToPrevious() },
                                onTogglePlay = { connection?.togglePlayPause() },
                                onNext = { connection?.seekToNext() },
                                onToggleShuffle = { connection?.toggleShuffle() },
                                onToggleRepeat = { connection?.toggleRepeat() },
                                onPreviousHoldStart = { holdSpeed?.start(HoldSlowFactor); holdSpeedLabel = "0.5\u00D7" },
                                onNextHoldStart = { holdSpeed?.start(HoldFastFactor); holdSpeedLabel = "2\u00D7" },
                                onHoldEnd = { holdSpeed?.end(); holdSpeedLabel = null },
                            )
                            Spacer(Modifier.height(14.dp))
                        } else {
                            Spacer(Modifier.height(6.dp))
                            BitChordTransportRow(
                                isPlaying = isPlaying,
                                preview = preview,
                                compact = true,
                                onPrevious = { connection?.seekToPrevious() },
                                onTogglePlay = { connection?.togglePlayPause() },
                                onNext = { connection?.seekToNext() },
                            )
                            Spacer(Modifier.height(6.dp))
                        }

                        BitChordActionRow(
                            shuffleOn = shuffleOn,
                            repeatMode = repeatMode,
                            outputRoute = outputRoute,
                            chrome = chrome,
                            interactive = !preview,
                            compact = compact,
                            onLyrics = { actions.onLyrics?.invoke() },
                            onOutput = { actions.onOpenSheet?.invoke(SheetKind.Output) },
                            onQueue = { actions.onQueue?.invoke() },
                        )

                        if (!compact && (showOutputName || showUpNextPreview)) {
                            Spacer(Modifier.height(2.dp))
                            AnimatedContent(
                                targetState = if (showUpNextPreview) nextQueueSong else null,
                                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
                                label = "bcPortCaption",
                            ) { upNext ->
                                if (upNext != null) {
                                    BitChordUpNextPill(
                                        text = context.getString(R.string.verse_up_next_prefix, "${upNext.title} — ${upNext.artist}".trimEnd(' ', '—')),
                                        onClick = { actions.onQueue?.invoke() },
                                    )
                                } else if (showOutputName) {
                                    BitChordOutputCaption(
                                        text = smartOutputCaption,
                                        chrome = chrome,
                                        onClick = { actions.onOpenSheet?.invoke(SheetKind.Output) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (isClassicFullBleed) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight)
                            .align(Alignment.TopCenter)
                            .playerCoverEnd(
                                morphPages,
                                coverFlyLayer,
                                corner = 0f,
                                melts = portraitHeroMelts,
                                squareUrl = track.artwork,
                            )
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val fadeStart = size.height * (1f - HERO_FADE_FRACTION)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = SmoothstepFadeStops,
                                        startY = fadeStart,
                                        endY = size.height,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (coverFlyLayer == null) Modifier
                                    else Modifier.drawWithContent {
                                        coverFlyLayer.record { this@drawWithContent.drawContent() }
                                        drawLayer(coverFlyLayer)
                                    },
                                ),
                        ) {
                            BitChordCoverLayer(
                                carousel = carousel,
                                artworkUrl = track.artwork,
                                preview = preview,
                            )
                        }
                        BitChordAnimatedCanvasOverlay(
                            carousel = carousel,
                            preview = preview,
                            morphPages = morphPages,
                        )
                    }
                    // Subtle top scrim kept outside playerCoverEnd so it fades smoothly during return instead of snapping on handoff
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compact) 18.dp else insets.top + 48.dp)
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                val f = morphPages?.flown() ?: 0f
                                alpha = (1f - f * 2f).coerceIn(0f, 1f)
                            }
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.28f),
                                    1f to Color.Transparent,
                                ),
                            ),
                    )
                    if (!preview && !compact) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .align(Alignment.TopCenter),
                            contentAlignment = Alignment.Center,
                        ) {
                            BitChordDoubleTapBurstOverlay(
                                kind = coverBurstKind,
                                seq = coverBurstSeq,
                                likeIconStyle = likeIconStyle,
                            )
                        }
                    }
                    bottomSection(Modifier.align(Alignment.BottomCenter))
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = BiasAlignment(0f, 0.18f),
                        ) {
                            if (isSquareBleed) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            top = if (compact) 8.dp else if (handleStyle == com.mochyy.mochymusic.constants.BitChordHandleStyle.HIDDEN) insets.top + 8.dp else insets.top + 26.dp,
                                            bottom = if (compact) 6.dp else 10.dp,
                                        ),
                                    contentAlignment = BiasAlignment(0f, 0.18f),
                                ) {
                                    val squareSize = minOf(maxWidth, maxHeight)
                                    Box(
                                        modifier = Modifier
                                            .size(squareSize)
                                            .onGloballyPositioned { coords ->
                                                val topY = coords.positionInRoot().y - rootTopLeft.y
                                                val botY = topY + coords.size.height
                                                if (abs(squareSeamTopPx - topY) > 1f) squareSeamTopPx = topY
                                                if (abs(squareSeamBottomPx - botY) > 1f) squareSeamBottomPx = botY
                                            }
                                            .playerCoverEnd(
                                                morphPages,
                                                coverFlyLayer,
                                                corner = 0f,
                                                melts = 0.76f..1f,
                                                squareUrl = null,
                                            )
                                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                            .drawWithContent {
                                                drawContent()
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        colorStops = SquareDualSmoothstepStops,
                                                    ),
                                                    blendMode = BlendMode.DstIn,
                                                )
                                            },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(
                                                    if (coverFlyLayer == null) Modifier
                                                    else Modifier.drawWithContent {
                                                        coverFlyLayer.record { this@drawWithContent.drawContent() }
                                                        drawLayer(coverFlyLayer)
                                                    },
                                                ),
                                        ) {
                                            BitChordCoverLayer(
                                                carousel = carousel,
                                                artworkUrl = track.artwork,
                                                preview = preview,
                                            )
                                        }
                                        BitChordAnimatedCanvasOverlay(
                                            carousel = carousel,
                                            preview = preview,
                                            morphPages = morphPages,
                                        )
                                    }
                                }
                            } else {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            top = if (compact) 10.dp else if (handleStyle == com.mochyy.mochymusic.constants.BitChordHandleStyle.HIDDEN) insets.top + 12.dp else insets.top + 32.dp,
                                            bottom = if (compact) 8.dp else 14.dp,
                                            start = if (compact) 14.dp else 22.dp,
                                            end = if (compact) 14.dp else 22.dp,
                                        ),
                                    contentAlignment = BiasAlignment(0f, 0.18f),
                                ) {
                                    val cardSize = minOf(maxWidth, maxHeight, 400.dp)
                                    BitChordRoundedCoverCard(
                                        carousel = carousel,
                                        artworkUrl = track.artwork,
                                        isPlaying = isPlaying,
                                        preview = preview,
                                        cornerRadius = if (compact) 8.dp else 14.dp,
                                        pages = morphPages,
                                        flyLayer = coverFlyLayer,
                                        modifier = Modifier.size(cardSize),
                                    )
                                }
                            }
                            if (!preview && !compact) {
                                BitChordDoubleTapBurstOverlay(
                                    kind = coverBurstKind,
                                    seq = coverBurstSeq,
                                    likeIconStyle = likeIconStyle,
                                    modifier = Modifier.align(BiasAlignment(0f, 0.18f)),
                                )
                            }
                        }
                        bottomSection(Modifier)
                    }
                }

                if (!compact && (sleepTimerLabel != null || abLoopPillLabel != null)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = insets.top + 14.dp, end = 18.dp)
                            .graphicsLayer {
                                val f = morphPages?.flown() ?: 0f
                                alpha = (1f - f * 2f).coerceIn(0f, 1f)
                            },
                    ) {
                        if (abLoopPillLabel != null) {
                            BitChordAbLoopPill(
                                label = abLoopPillLabel,
                                accentColor = artworkTint,
                                onClick = {
                                    if (abLoopEndMs == null) connection?.setAbLoopB()
                                    else connection?.clearAbLoop()
                                },
                            )
                        }
                        if (sleepTimerLabel != null) {
                            BitChordSleepTimerPill(
                                label = sleepTimerLabel.orEmpty(),
                                onClick = { actions.onOpenSheet?.invoke(SheetKind.SleepTimer) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BitChordAbLoopPill(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .specularRim(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun BitChordUpNextPill(
    text: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .widthIn(max = 280.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .specularRim(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.86f),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun Modifier.specularRim(shape: androidx.compose.ui.graphics.Shape): Modifier =
    border(
        width = 0.75.dp,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.04f),
            ),
        ),
        shape = shape,
    )

internal fun Modifier.softMarqueeEndFade(fadeWidth: Dp = 18.dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val w = fadeWidth.toPx().coerceAtMost(size.width * 0.4f)
            if (w > 1f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black,
                        1f to Color.Transparent,
                        startX = size.width - w,
                        endX = size.width,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

@Composable
private fun BitChordSleepTimerPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.timer),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = Color.White,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun BitChordBackdropLayer(
    mode: BitChordBackdropMode,
    mesh: ArtworkMesh?,
    artworkUrl: String?,
    seamDp: Dp,
    fallbackColor: Color,
    preview: Boolean,
    topSeamPx: Float = 0f,
    bottomSeamPx: Float = 0f,
) {
    when (mode) {
        BitChordBackdropMode.ARTWORK_MESH -> BitChordArtworkMeshBackdrop(
            mesh = mesh,
            seamDp = seamDp,
            fallbackColor = fallbackColor,
            topSeamPx = topSeamPx,
            bottomSeamPx = bottomSeamPx,
        )
        BitChordBackdropMode.BLURRED_COVER -> {
            val context = LocalContext.current
            Box(modifier = Modifier.fillMaxSize().background(fallbackColor)) {
                if (!artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artworkUrl)
                            .crossfade(!preview)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.18f
                                scaleY = 1.18f
                            }
                            .blur(40.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.38f)),
                )
            }
        }
        BitChordBackdropMode.PURE_BLACK -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        )
    }
}

@Composable
private fun BitChordRoundedCoverCard(
    carousel: SongCarousel?,
    artworkUrl: String?,
    isPlaying: Boolean,
    preview: Boolean,
    cornerRadius: Dp = 14.dp,
    pages: PlayerPages? = null,
    flyLayer: GraphicsLayer? = null,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (isPlaying || preview) 1f else 0.86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "bcRoundedCardScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (isPlaying || preview) 24.dp else 10.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 320f),
        label = "bcRoundedCardShadow",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val cornerPx = with(LocalDensity.current) { cornerRadius.toPx() }
    Box(
        modifier = modifier
            .playerCoverEnd(pages, flyLayer, corner = cornerPx, melts = null)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (flyLayer == null) Modifier
                    else Modifier.drawWithContent {
                        flyLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(flyLayer)
                    },
                ),
        ) {
            BitChordCoverLayer(carousel = carousel, artworkUrl = artworkUrl, preview = preview)
        }
        BitChordAnimatedCanvasOverlay(
            carousel = carousel,
            preview = preview,
            morphPages = pages,
        )
    }
}

@Composable
private fun BitChordAnimatedCanvasOverlay(
    carousel: SongCarousel?,
    preview: Boolean,
    morphPages: PlayerPages?,
    modifier: Modifier = Modifier,
) {
    if (preview) return
    val sheet = LocalPlayerBottomSheetState.current
    val obscured = LocalAppContentObscured.current
    // Keep TextureView mounted while the player sheet is open (pause + fade instead of destroying/recreating on Lyrics open)
    val mounted by remember(sheet) { derivedStateOf { (sheet == null || sheet.progress > 0f) && !obscured.value } }
    val animatedCovers by rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true)
    val wifiOnly by rememberPreference(CanvasWifiOnlyKey, defaultValue = true)
    val dataSaving = rememberDataSaverActive()
    if (!mounted || !animatedCovers || dataSaving) return

    val context = LocalContext.current
    val connection = LocalPlayerConnection.current ?: return
    val trackInfo by connection.uiState.trackInfo.collectAsState()
    val metadata by connection.mediaMetadata.collectAsState()
    val durationSec = metadata?.takeIf { it.id == trackInfo.mediaId }?.duration?.takeIf { it > 0 }

    var canvasUrl by remember(trackInfo.mediaId, wifiOnly) { mutableStateOf<String?>(null) }
    LaunchedEffect(trackInfo.mediaId, trackInfo.title, trackInfo.artist, wifiOnly) {
        val mediaId = trackInfo.mediaId
        if (mediaId.isBlank() || trackInfo.title.isBlank() || trackInfo.artist.isBlank()) {
            canvasUrl = null
            return@LaunchedEffect
        }
        canvasUrl = findPlaybackCanvas(
            context = context,
            mediaId = mediaId,
            title = trackInfo.title,
            artist = trackInfo.artist,
            wifiOnly = wifiOnly,
            durationSec = durationSec,
            settleMillis = 400L,
        )?.preferredAnimationUrl
    }

    val sizeOwner = remember { Any() }
    var playingSide by remember { mutableIntStateOf(0) }
    LaunchedEffect(playingSide) { PlayerCanvasPlayback.report(sizeOwner, playingSide) }
    DisposableEffect(Unit) { onDispose { PlayerCanvasPlayback.report(sizeOwner, 0) } }

    val url = canvasUrl
    if (url.isNullOrBlank()) return

    val showing = rememberStyleShowing()
    val isOpen by remember(morphPages, showing) {
        derivedStateOf { showing() && (morphPages?.flown() ?: 0f) < 0.08f }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val f = morphPages?.flown() ?: 0f
                val pageFade = (1f - f * 4f).coerceIn(0f, 1f)
                if (carousel != null) {
                    val offset = carousel.offsetOfSong(trackInfo.mediaId)
                    val swipeFade = if (offset == null || abs(offset) >= 1f) 0f else 1f
                    alpha = pageFade * swipeFade
                    translationX = (offset ?: 0f) * size.width
                } else {
                    alpha = pageFade
                }
            },
    ) {
        CanvasArtworkPlayer(
            primaryUrl = url,
            fallbackUrl = null,
            isPlaying = isOpen,
            onPlayingSize = { playingSide = it },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun BitChordCoverLayer(
    carousel: SongCarousel?,
    artworkUrl: String?,
    preview: Boolean,
) {
    val context = LocalContext.current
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
        } else {
            Box(
                modifier = picModifier.background(
                    Brush.verticalGradient(listOf(Color(0xFF3A1C71), Color(0xFF214366))),
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BitChordSongInfoRow(
    title: String,
    artist: String,
    liked: Boolean,
    likeIconStyle: BitChordLikeIcon,
    preview: Boolean,
    chrome: Boolean,
    compact: Boolean = false,
    likeBurst: LikeBurstState? = null,
    onToggleLike: () -> Unit,
    onLikeLongClick: () -> Unit = {},
    onTitleClick: () -> Unit = {},
    onArtistClick: () -> Unit = {},
    onTitleLongClick: () -> Unit = {},
    onMoreClick: () -> Unit,
    onMoreLongClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val titleInteraction = remember { MutableInteractionSource() }
    val titlePressed by titleInteraction.collectIsPressedAsState()
    val titleScale by animateFloatAsState(
        targetValue = if (titlePressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
        label = "bcTitleScale",
    )
    val artistInteraction = remember { MutableInteractionSource() }
    val artistPressed by artistInteraction.collectIsPressedAsState()
    val artistScale by animateFloatAsState(
        targetValue = if (artistPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
        label = "bcArtistScale",
    )
    val likeInteraction = remember { MutableInteractionSource() }
    val likePressed by likeInteraction.collectIsPressedAsState()
    val likeScale by animateFloatAsState(
        targetValue = if (likePressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
        label = "bcLikeScale",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 30.dp else HEADER_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .additiveChrome(chrome),
        ) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 10.sp else 20.sp,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = titleScale
                        scaleY = titleScale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .then(
                        if (!preview) Modifier
                            .combinedClickable(
                                interactionSource = titleInteraction,
                                indication = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTitleClick()
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTitleLongClick()
                                },
                            )
                            .softMarqueeEndFade()
                            .basicMarquee()
                        else Modifier
                    ),
            )
            Text(
                text = artist,
                color = chromeWhite(0.55f, chrome),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.W500,
                fontSize = if (compact) 9.sp else 20.sp,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = artistScale
                        scaleY = artistScale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .then(
                        if (!preview) Modifier
                            .combinedClickable(
                                interactionSource = artistInteraction,
                                indication = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onArtistClick()
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTitleLongClick()
                                },
                            )
                            .softMarqueeEndFade()
                            .basicMarquee()
                        else Modifier
                    ),
            )
        }
        Spacer(Modifier.width(if (compact) 6.dp else 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val hitSize = if (compact) 18.dp else 34.dp
            val iconSize = if (compact) 13.dp else 25.dp
            Box(
                modifier = Modifier
                    .size(hitSize)
                    .graphicsLayer {
                        scaleX = likeScale
                        scaleY = likeScale
                    }
                    .then(
                        if (!preview) Modifier.likeButtonTarget(likeBurst, LikeSlot.PLAYER) else Modifier
                    )
                    .clip(CircleShape)
                    .then(
                        if (!preview) Modifier.combinedClickable(
                            interactionSource = likeInteraction,
                            indication = null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleLike()
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLikeLongClick()
                            },
                        ) else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Crossfade(targetState = liked, animationSpec = tween(180), label = "bcLikeGlyph") { isLiked ->
                    if (likeIconStyle == BitChordLikeIcon.STAR) {
                        Icon(
                            imageVector = if (isLiked) BitChordGlyphs.StarFilled else BitChordGlyphs.Star,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(iconSize),
                        )
                    } else {
                        Icon(
                            painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                            contentDescription = null,
                            tint = if (isLiked) Color(0xFFFF375F) else Color.White,
                            modifier = Modifier.size(iconSize),
                        )
                    }
                }
            }
            Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
            Box(
                modifier = Modifier
                    .size(hitSize)
                    .clip(CircleShape)
                    .then(
                        if (!preview) Modifier.combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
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
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

private sealed interface BitChordLyricRow1 {
    data class Text(val text: String, val isBackground: Boolean = false) : BitChordLyricRow1
    data class Interlude(val startMs: Long, val endMs: Long) : BitChordLyricRow1
}

private fun isInterludeMarker(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return true
    return trimmed.all { it == '.' || it == '…' || it == '•' || it == '·' || it == '♪' || it == '♫' || it == ' ' }
}

@Composable
private fun BitChordLyricStrip(
    currentRow1: BitChordLyricRow1?,
    nextLine: String?,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    mode: BitChordLyricLines,
    chrome: Boolean,
    onClick: () -> Unit,
) {
    val hasAny = currentRow1 != null || !nextLine.isNullOrBlank()
    val targetHeight = when {
        mode == BitChordLyricLines.OFF || !hasAny -> 0.dp
        mode == BitChordLyricLines.TWO_LINES -> 68.dp
        else -> 46.dp
    }
    val slotHeight by animateDpAsState(targetValue = targetHeight, label = "bcLyricSlot")
    val stripInteraction = remember { MutableInteractionSource() }
    val stripPressed by stripInteraction.collectIsPressedAsState()
    val stripScale by animateFloatAsState(
        targetValue = if (stripPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
        label = "bcLyricStripScale",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(slotHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (mode != BitChordLyricLines.OFF && hasAny) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .graphicsLayer {
                        scaleX = stripScale
                        scaleY = stripScale
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .specularRim(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = stripInteraction,
                        indication = null,
                        onClick = onClick,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    AnimatedContent(
                        targetState = currentRow1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds(),
                        contentKey = { row ->
                            when (row) {
                                is BitChordLyricRow1.Text -> "t:${row.text}"
                                is BitChordLyricRow1.Interlude -> "i:${row.startMs}:${row.endMs}"
                                null -> "n"
                            }
                        },
                        transitionSpec = {
                            (slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } +
                                fadeIn(tween(260))) togetherWith
                                (slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { -it } +
                                    fadeOut(tween(200))) using SizeTransform(clip = true)
                        },
                        label = "bcLyricLine1",
                    ) { row1 ->
                        when (row1) {
                            is BitChordLyricRow1.Interlude -> BitChordInterludeDots(
                                startMs = row1.startMs,
                                endMs = row1.endMs,
                                positionProvider = positionProvider,
                                isPlaying = isPlaying,
                            )
                            is BitChordLyricRow1.Text -> Text(
                                text = row1.text,
                                color = Color.White.copy(alpha = if (row1.isBackground) 0.84f else 0.94f),
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontStyle = if (row1.isBackground) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                                fontSize = 14.5.sp,
                                lineHeight = 19.sp,
                                letterSpacing = (-0.2).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            null -> Spacer(Modifier.height(19.dp))
                        }
                    }
                    if (mode == BitChordLyricLines.TWO_LINES) {
                        AnimatedContent(
                            targetState = nextLine.orEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds(),
                            transitionSpec = {
                                (slideInVertically(tween(320, delayMillis = 35, easing = FastOutSlowInEasing)) { it } +
                                    fadeIn(tween(280, delayMillis = 35))) togetherWith
                                    (slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { -it } +
                                        fadeOut(tween(180))) using SizeTransform(clip = true)
                            },
                            label = "bcLyricLine2",
                        ) { line ->
                            if (line.isNotBlank()) {
                                Text(
                                    text = line,
                                    color = Color.White.copy(alpha = 0.24f),
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    letterSpacing = (-0.15).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Spacer(Modifier.height(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BitChordInterludeDots(
    startMs: Long,
    endMs: Long,
    positionProvider: () -> Long,
    isPlaying: Boolean,
) {
    val frameMs = remember { mutableLongStateOf(0L) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(isPlaying, isStarted) {
        if (!isPlaying || !isStarted) {
            withFrameMillis { frameMs.longValue = it }
            return@LaunchedEffect
        }
        while (true) {
            withFrameMillis { frameMs.longValue = it }
        }
    }
    Canvas(
        modifier = Modifier
            .width(38.dp)
            .height(19.dp),
    ) {
        val nowMs = frameMs.longValue
        val span = (endMs - startMs).coerceAtLeast(1L).toFloat()
        val progress = ((positionProvider() - startMs).toFloat() / span).coerceIn(0f, 1f)
        val dotRadius = 3.2.dp.toPx()
        val dotGap = 6.dp.toPx()
        val bobAmp = 1.4.dp.toPx()
        val centerY = size.height / 2f
        val slice = 1f / 3f
        for (i in 0 until 3) {
            val local = ((progress - i * slice) / (slice * 0.55f)).coerceIn(0f, 1f)
            val smooth = local * local * (3f - 2f * local)
            val alpha = 0.28f + 0.72f * smooth
            val scale = 0.86f + 0.14f * smooth
            val phase = (nowMs / 2_600f) * (2f * PI.toFloat()) - i * 0.9f
            val bobY = if (isPlaying) sin(phase) * bobAmp else 0f
            val cx = dotRadius + i * (dotRadius * 2f + dotGap)
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = dotRadius * scale,
                center = Offset(cx, centerY + bobY),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BitChordScrubberSection(
    position: LivePosition,
    durationMs: Long,
    playedSeconds: Long,
    badgeUi: AudioBadgeUi?,
    showTotalDuration: Boolean,
    preview: Boolean,
    chrome: Boolean,
    compact: Boolean = false,
    accentColor: Color = Color.White,
    abLoopStartMs: Long? = null,
    abLoopEndMs: Long? = null,
    onSeekCommit: (Long) -> Unit,
    onBadgeClick: () -> Unit,
    onBadgeLongClick: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(durationMs) {
        pendingSeekMs = null
    }
    LaunchedEffect(pendingSeekMs) {
        if (pendingSeekMs != null) {
            delay(600L)
            pendingSeekMs = null
        }
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveMs = position.positionMs()
    val activePendingMs = pendingSeekMs?.takeIf { abs(liveMs - it) > 1_500L }
    val shownMs = when {
        dragging -> (dragFraction * safeDuration).toLong()
        preview -> safeDuration / 3L
        activePendingMs != null -> activePendingMs.coerceIn(0L, safeDuration)
        else -> (playedSeconds * 1_000L).coerceIn(0L, safeDuration)
    }

    val activeColor = if (chrome) SoftenedSliderInk else lerpColor(Color.White, accentColor, 0.30f).copy(alpha = 0.94f)
    val inactiveColor = if (chrome) SoftenedSliderInk.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.26f)
    val labelColor = if (chrome) SoftenedChromeInk else Color.White.copy(alpha = 0.55f)
    val abStartFrac = abLoopStartMs?.let { (it.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) }
    val abEndFrac = abLoopEndMs?.let { (it.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) }

    Column(modifier = Modifier.fillMaxWidth()) {
        BitChordThinSlider(
            fractionProvider = {
                val pending = pendingSeekMs?.takeIf { abs(position.positionMs() - it) > 1_500L }
                when {
                    dragging -> dragFraction
                    preview -> 0.36f
                    pending != null -> (pending.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    else -> (position.positionMs().toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                }
            },
            dragging = dragging,
            interactive = !preview,
            vibrant = chrome,
            idleHeight = if (compact) 4.dp else 7.dp,
            activeHeight = if (compact) 6.dp else 12.dp,
            activeColor = activeColor,
            inactiveColor = inactiveColor,
            accentColor = accentColor,
            abStartFrac = abStartFrac,
            abEndFrac = abEndFrac,
            onDragStart = { f ->
                pendingSeekMs = null
                dragging = true
                dragFraction = f
            },
            onDrag = { f -> dragFraction = f },
            onDragEnd = {
                val targetMs = (dragFraction * safeDuration).toLong().coerceIn(0L, safeDuration)
                pendingSeekMs = targetMs
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSeekCommit(targetMs)
                dragging = false
            },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = if (compact) (-2).dp else -SCRUBBER_LABEL_LIFT),
        ) {
            val timeScale by animateFloatAsState(
                targetValue = if (dragging) 1.07f else 1f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
                label = "bcTimePop",
            )
            val timeAlpha by animateFloatAsState(
                targetValue = if (dragging) 1f else 0.55f,
                animationSpec = tween(160),
                label = "bcTimeAlpha",
            )
            val timeColor = if (chrome) SoftenedChromeInk.copy(alpha = timeAlpha.coerceAtLeast(0.55f)) else Color.White.copy(alpha = timeAlpha)
            val timeStyle = TextStyle(
                color = timeColor,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (compact) 6.5.sp else 12.sp,
                fontFeatureSettings = "tnum",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .vibrantChrome(chrome),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = makeTimeString(shownMs),
                    style = timeStyle,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        scaleX = timeScale
                        scaleY = timeScale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    },
                )
                Text(
                    text = if (showTotalDuration) makeTimeString(safeDuration) else "-${makeTimeString((safeDuration - shownMs).coerceAtLeast(0L))}",
                    style = timeStyle,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        scaleX = timeScale
                        scaleY = timeScale
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    },
                )
            }
            if (badgeUi != null && badgeUi.label.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .vibrantChrome(chrome)
                        .then(
                            if (!preview) Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .combinedClickable(
                                    onClick = onBadgeClick,
                                    onLongClick = onBadgeLongClick,
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp) else Modifier
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    when (badgeUi.icon) {
                        AudioBadgeIcon.APPLE_LOSSLESS -> {
                            Icon(
                                painter = painterResource(R.drawable.ic_bitchord_lossless),
                                contentDescription = null,
                                tint = labelColor,
                                modifier = Modifier.size(width = 14.dp, height = 8.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        AudioBadgeIcon.DOLBY -> {
                            Icon(
                                painter = painterResource(R.drawable.ic_dolby_double_d),
                                contentDescription = null,
                                tint = labelColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        AudioBadgeIcon.NONE -> Unit
                    }
                    Text(
                        text = badgeUi.label,
                        color = labelColor,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BitChordThinSlider(
    fractionProvider: () -> Float,
    dragging: Boolean,
    interactive: Boolean,
    vibrant: Boolean,
    idleHeight: Dp,
    activeHeight: Dp,
    activeColor: Color,
    inactiveColor: Color,
    accentColor: Color = Color.White,
    abStartFrac: Float? = null,
    abEndFrac: Float? = null,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val haptics = LocalHapticFeedback.current
    var edgeDetent by remember { mutableIntStateOf(0) }
    var overscroll by remember { mutableFloatStateOf(0f) }
    val stretch by animateFloatAsState(
        targetValue = overscroll,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f),
        label = "bcSliderStretch",
    )
    val barHeight by animateDpAsState(
        targetValue = if (dragging) activeHeight else idleHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bcSliderHeight",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(activeHeight + if (interactive) 22.dp else 4.dp)
            .then(
                if (interactive) Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startFrac = (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        edgeDetent = when {
                            startFrac <= 0.005f -> -1
                            startFrac >= 0.995f -> 1
                            else -> 0
                        }
                        currentOnDragStart(startFrac)
                        overscroll = 0f
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!pointer.pressed) {
                                pointer.consume()
                                break
                            }
                            if (pointer.positionChanged()) {
                                val rawFrac = pointer.position.x / size.width.coerceAtLeast(1)
                                val clamped = rawFrac.coerceIn(0f, 1f)
                                if (clamped <= 0.002f && edgeDetent != -1) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    edgeDetent = -1
                                } else if (clamped >= 0.998f && edgeDetent != 1) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    edgeDetent = 1
                                } else if (clamped in 0.03f..0.97f) {
                                    edgeDetent = 0
                                }
                                overscroll = when {
                                    rawFrac < 0f -> rawFrac.coerceAtLeast(-0.18f)
                                    rawFrac > 1f -> (rawFrac - 1f).coerceAtMost(0.18f)
                                    else -> 0f
                                }
                                currentOnDrag(clamped)
                                pointer.consume()
                            }
                        }
                        overscroll = 0f
                        edgeDetent = 0
                        currentOnDragEnd()
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .graphicsLayer {
                    scaleX = 1f + abs(stretch) * 0.18f
                    translationX = stretch * 14.dp.toPx()
                    transformOrigin = TransformOrigin(if (stretch < 0f) 0f else 1f, 0.5f)
                }
                .vibrantChrome(vibrant),
        ) {
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(color = inactiveColor, cornerRadius = radius)
            if (abStartFrac != null && abEndFrac != null && abEndFrac > abStartFrac) {
                val ax = size.width * abStartFrac
                val bx = size.width * abEndFrac
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.42f),
                    topLeft = Offset(ax, 0f),
                    size = Size((bx - ax).coerceAtLeast(2.dp.toPx()), size.height),
                    cornerRadius = radius,
                )
            }
            val frac = fractionProvider().coerceIn(0f, 1f)
            val filled = (size.width * frac).coerceAtLeast(if (frac > 0f) size.height else 0f).coerceAtMost(size.width)
            if (filled > 0f) {
                drawRoundRect(
                    color = activeColor,
                    size = Size(filled, size.height),
                    cornerRadius = radius,
                )
            }
            val pinW = 2.dp.toPx()
            val pinH = size.height + 6.dp.toPx()
            val pinTop = -3.dp.toPx()
            if (abStartFrac != null) {
                val ax = (size.width * abStartFrac - pinW / 2f).coerceIn(0f, size.width - pinW)
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(ax, pinTop),
                    size = Size(pinW, pinH),
                    cornerRadius = CornerRadius(pinW / 2f),
                )
            }
            if (abEndFrac != null) {
                val bx = (size.width * abEndFrac - pinW / 2f).coerceIn(0f, size.width - pinW)
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(bx, pinTop),
                    size = Size(pinW, pinH),
                    cornerRadius = CornerRadius(pinW / 2f),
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
    shuffleOn: Boolean = false,
    repeatMode: Int = Player.REPEAT_MODE_OFF,
    accentColor: Color = Color.White,
    showModeButtons: Boolean = false,
    holdSpeedLabel: String? = null,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit = {},
    onToggleRepeat: () -> Unit = {},
    onPreviousHoldStart: (() -> Unit)? = null,
    onNextHoldStart: (() -> Unit)? = null,
    onHoldEnd: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val playSize = if (showModeButtons) {
        if (compact) 44.dp else 64.dp
    } else {
        if (compact) 46.dp else 74.dp
    }
    val playTouch = if (showModeButtons) {
        if (compact) 52.dp else 76.dp
    } else {
        if (compact) 56.dp else 92.dp
    }
    val skipSize = if (showModeButtons) {
        if (compact) 28.dp else 44.dp
    } else {
        if (compact) 30.dp else PLAYER_SKIP_ICON_SIZE
    }
    val skipTouch = if (showModeButtons) {
        if (compact) 34.dp else 48.dp
    } else {
        if (compact) 36.dp else PLAYER_SKIP_ICON_SIZE
    }
    val circleDiameter = if (compact) 34.dp else PLAYER_PRESS_CIRCLE_DIAMETER

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (showModeButtons) Arrangement.SpaceBetween else Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showModeButtons) {
                BitChordModeButton(
                    icon = BitChordGlyphs.QueueShuffle,
                    active = shuffleOn,
                    accentColor = accentColor,
                    bounceOnToggle = true,
                    interactive = !preview,
                    onClick = onToggleShuffle,
                )
            }
            BitChordTransportButton(
                iconRes = R.drawable.ic_bitchord_previous,
                iconSize = skipSize,
                touchSize = skipTouch,
                circleDiameter = circleDiameter,
                heightScale = PLAYER_SKIP_HEIGHT_SCALE,
                kickDir = -1f,
                interactive = !preview,
                onHoldStart = onPreviousHoldStart,
                onHoldEnd = onHoldEnd,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPrevious()
                },
            )
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.86f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
                label = "bcPlayScale",
            )
            val circleAlpha by animateFloatAsState(
                targetValue = if (pressed) 0.14f else 0f,
                animationSpec = tween(if (pressed) 80 else 220),
                label = "bcPlayCircle",
            )
            Box(
                modifier = Modifier
                    .size(playTouch)
                    .then(
                        if (!preview) Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (circleAlpha > 0.005f) {
                    Box(
                        Modifier
                            .size(circleDiameter * 1.18f)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = circleAlpha)),
                    )
                }
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.78f)) togetherWith
                            (fadeOut(tween(110)) + scaleOut(tween(140), targetScale = 0.78f))
                    },
                    label = "bcPlayGlyph",
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                ) { playing ->
                    Icon(
                        painter = painterResource(if (playing) R.drawable.ic_bitchord_pause else R.drawable.ic_bitchord_play),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(playSize),
                    )
                }
            }
            BitChordTransportButton(
                iconRes = R.drawable.ic_bitchord_next,
                iconSize = skipSize,
                touchSize = skipTouch,
                circleDiameter = circleDiameter,
                heightScale = PLAYER_SKIP_HEIGHT_SCALE,
                kickDir = 1f,
                interactive = !preview,
                onHoldStart = onNextHoldStart,
                onHoldEnd = onHoldEnd,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNext()
                },
            )
            if (showModeButtons) {
                BitChordModeButton(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) BitChordGlyphs.QueueRepeatOne else BitChordGlyphs.QueueRepeat,
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    accentColor = accentColor,
                    rotateOnChange = true,
                    interactive = !preview,
                    onClick = onToggleRepeat,
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = holdSpeedLabel != null,
            enter = fadeIn(tween(120)) + scaleIn(tween(140), initialScale = 0.85f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-24).dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = holdSpeedLabel.orEmpty(),
                    color = Color.Black,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun BitChordModeButton(
    icon: ImageVector,
    active: Boolean,
    accentColor: Color = Color.White,
    rotateOnChange: Boolean = false,
    bounceOnToggle: Boolean = false,
    interactive: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var spinSteps by remember { mutableIntStateOf(0) }
    val popScale = remember { Animatable(1f) }
    val spinDeg by animateFloatAsState(
        targetValue = spinSteps * 180f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "bcModeSpin",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "bcModeScale",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(
                if (interactive) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (rotateOnChange) spinSteps++
                    if (bounceOnToggle) scope.launch {
                        popScale.snapTo(1.16f)
                        popScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f))
                    }
                    onClick()
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                val s = scale * popScale.value
                scaleX = s
                scaleY = s
            },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) Color.White else Color.White.copy(alpha = 0.45f),
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { if (rotateOnChange) rotationZ = spinDeg },
            )
            if (active) {
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .size(3.5.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
            } else {
                Spacer(Modifier.height(6.5.dp))
            }
        }
    }
}

@Composable
private fun BitChordTransportButton(
    @DrawableRes iconRes: Int,
    iconSize: Dp,
    touchSize: Dp,
    circleDiameter: Dp,
    heightScale: Float,
    kickDir: Float = 0f,
    interactive: Boolean,
    onHoldStart: (() -> Unit)? = null,
    onHoldEnd: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val kickX = remember { Animatable(0f) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "bcSkipScale",
    )
    val circleAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.14f else 0f,
        animationSpec = tween(if (pressed) 80 else 220),
        label = "bcSkipCircle",
    )
    Box(
        modifier = Modifier
            .size(touchSize)
            .tapOrHold(
                enabled = interactive,
                onTap = {
                    if (kickDir != 0f) scope.launch {
                        kickX.snapTo(kickDir * 4.5f)
                        kickX.animateTo(0f, spring(dampingRatio = 0.50f, stiffness = 700f))
                    }
                    onClick()
                },
                onHoldStart = onHoldStart,
                onHoldEnd = onHoldEnd,
                interactionSource = interaction,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (circleAlpha > 0.005f) {
            Box(
                Modifier
                    .size(circleDiameter)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = circleAlpha)),
            )
        }
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale * heightScale
                    translationX = kickX.value.dp.toPx()
                },
        )
    }
}

@Composable
private fun BitChordVolumeRow(
    value: Float,
    chrome: Boolean,
    interactive: Boolean,
    onValueChange: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    val iconColor = if (chrome) SoftenedChromeInk else Color.White.copy(alpha = 0.50f)
    val activeColor = if (chrome) SoftenedSliderInk else Color.White.copy(alpha = 0.92f)
    val inactiveColor = if (chrome) SoftenedSliderInk.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.26f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .size(20.dp)
                .vibrantChrome(chrome),
        )
        Spacer(Modifier.width(10.dp))
        BitChordThinSlider(
            fractionProvider = { value },
            dragging = dragging,
            interactive = interactive,
            vibrant = chrome,
            idleHeight = 6.dp,
            activeHeight = 10.dp,
            activeColor = activeColor,
            inactiveColor = inactiveColor,
            onDragStart = { f ->
                dragging = true
                onValueChange(f)
            },
            onDrag = { f -> onValueChange(f) },
            onDragEnd = { dragging = false },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .size(20.dp)
                .vibrantChrome(chrome),
        )
    }
}

@Composable
private fun BitChordActionRow(
    shuffleOn: Boolean,
    repeatMode: Int,
    outputRoute: OutputRouteInfo,
    chrome: Boolean,
    interactive: Boolean,
    compact: Boolean = false,
    onLyrics: () -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
) {
    val tint = if (chrome) SoftenedChromeInk else Color.White.copy(alpha = 0.75f)
    val hitSize = if (compact) 22.dp else BOTTOM_ACTION_SIZE
    val iconSize = if (compact) 13.dp else BOTTOM_ICON_SIZE

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 8.dp else 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Left: Lyrics quote bubble
        val lyricsInt = remember { MutableInteractionSource() }
        val lyricsPressed by lyricsInt.collectIsPressedAsState()
        val lyricsScale by animateFloatAsState(if (lyricsPressed) 0.90f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f), label = "bcActL")
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(hitSize)
                .graphicsLayer { scaleX = lyricsScale; scaleY = lyricsScale }
                .clip(CircleShape)
                .then(
                    if (interactive) Modifier.clickable(
                        interactionSource = lyricsInt,
                        indication = null,
                        onClick = onLyrics,
                    ) else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = BitChordGlyphs.LyricsQuote,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .vibrantChrome(chrome),
            )
        }

        // Center: Audio Output (buds / speaker / AirPlay mark)
        val outInt = remember { MutableInteractionSource() }
        val outPressed by outInt.collectIsPressedAsState()
        val outScale by animateFloatAsState(if (outPressed) 0.90f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f), label = "bcActO")
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(hitSize)
                .graphicsLayer { scaleX = outScale; scaleY = outScale }
                .clip(CircleShape)
                .then(
                    if (interactive) Modifier.clickable(
                        interactionSource = outInt,
                        indication = null,
                        onClick = onOutput,
                    ) else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (outputRoute.iconRes != null) {
                Icon(
                    painter = painterResource(outputRoute.iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .size(iconSize)
                        .vibrantChrome(chrome),
                )
            } else {
                Icon(
                    imageVector = BitChordGlyphs.AirPlay,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .size(iconSize)
                        .vibrantChrome(chrome),
                )
            }
        }

        // Right: Queue
        val queueInt = remember { MutableInteractionSource() }
        val queuePressed by queueInt.collectIsPressedAsState()
        val queueScale by animateFloatAsState(if (queuePressed) 0.90f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f), label = "bcActQ")
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(hitSize)
                .graphicsLayer { scaleX = queueScale; scaleY = queueScale }
                .clip(CircleShape)
                .then(
                    if (interactive) Modifier.clickable(
                        interactionSource = queueInt,
                        indication = null,
                        onClick = onQueue,
                    ) else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = BitChordGlyphs.Queue,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .vibrantChrome(chrome),
            )
        }
    }
}

@Composable
private fun BitChordDoubleTapBurstOverlay(
    kind: CoverBurstKind?,
    seq: Int,
    likeIconStyle: BitChordLikeIcon,
    modifier: Modifier = Modifier,
) {
    if (kind == null || seq <= 0) return
    val scale = remember { Animatable(0.68f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(seq) {
        scale.snapTo(0.68f)
        alpha.snapTo(0f)
        kotlinx.coroutines.coroutineScope {
            val scaleJob = launch {
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
                )
            }
            val alphaJob = launch {
                alpha.animateTo(1f, tween(durationMillis = 90, easing = FastOutSlowInEasing))
                delay(220L)
                alpha.animateTo(0f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
            }
            scaleJob.join()
            alphaJob.join()
        }
    }

    if (alpha.value <= 0.01f) return
    Box(
        modifier = modifier
            .size(70.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.44f))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            CoverBurstKind.PLAY -> Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(34.dp),
            )
            CoverBurstKind.PAUSE -> Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
            CoverBurstKind.LIKED -> if (likeIconStyle == BitChordLikeIcon.STAR) {
                Icon(
                    imageVector = BitChordGlyphs.StarFilled,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.favorite),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            CoverBurstKind.UNLIKED -> if (likeIconStyle == BitChordLikeIcon.STAR) {
                Icon(
                    imageVector = BitChordGlyphs.Star,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.favorite_border),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun BitChordOutputCaption(
    text: String,
    chrome: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        color = chromeWhite(0.55f, chrome),
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth(0.65f)
            .additiveChrome(chrome)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    )
}
