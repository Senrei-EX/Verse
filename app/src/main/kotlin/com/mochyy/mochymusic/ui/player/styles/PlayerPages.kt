// the player's lyrics and queue pages as one place: the big cover shrinks into a page's small one, and from page to page only what's under the header changes ("pageOpen": "cover")

package com.mochyy.mochymusic.ui.player.styles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.lerp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.mochyy.mochymusic.modules.skin.SkinBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** set around a player whose cover flies into its pages, null everywhere else */
internal val LocalPlayerPages = staticCompositionLocalOf<PlayerPages?> { null }

/** the player's big cover: its live picture, where it is, and where it melts away at the foot */
internal class CoverEnd(val layer: GraphicsLayer, val corner: Float, val melts: ClosedFloatingPointRange<Float>?, val squareUrl: String? = null) {
    var place: LayoutCoordinates? = null
}

/** what the player and its pages know about each other */
@Stable
internal class PlayerPages {
    var big: CoverEnd? by mutableStateOf(null)
    private val motions = mutableStateMapOf<String, PageMotions>()

    fun join(name: String, motion: PageMotions) {
        motions[name] = motion
    }

    fun page(name: String): PageMotions? = motions[name]

    fun other(than: String): PageMotions? = motions.entries.firstOrNull { it.key != than }?.value

    /** how far the cover is on its way into a page, 0 when it never left */
    fun flown(): Float = motions.values.maxOfOrNull { if (it.flies) it.shown.value else 0f }?.coerceIn(0f, 1f) ?: 0f

    /** true while any lyrics/queue page transition or drag is running */
    fun isActive(): Boolean = motions.values.any { it.isDragging || it.isFlying || it.shown.isRunning || it.content.isRunning }

    /** the player's own cover is out while a page has it in the air */
    fun hidesCover(): Boolean = motions.values.any { it.hidesBigCover }
}

/** how far one page is in: the page itself, and what's under its header a little behind */
@Stable
internal class PageMotions {
    val shown = Animatable(0f)
    val content = Animatable(0f)
    var isOpen by mutableStateOf(false)
    var isDragging by mutableStateOf(false)
    var isPeeking by mutableStateOf(false)

    /** the cover's way is part of this opening or closing */
    var flies by mutableStateOf(false)
    val isFlying: Boolean get() = flies && (isDragging || shown.isRunning || shown.value in 0.001f..0.999f)
    val hidesSmallCover: Boolean get() = isFlying || shown.value < 0.001f
    val hidesBigCover: Boolean get() = isFlying && small != null

    /** the page took over from the other one, so its header is already there */
    var swaps by mutableStateOf(false)

    var small: LayoutCoordinates? by mutableStateOf(null)
    var smallCorner = 0f

    fun beginInteractiveDrag(scope: CoroutineScope, canFly: () -> Boolean) {
        swaps = false
        isPeeking = true
        isDragging = true
        flies = canFly()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            shown.stop()
            content.stop()
        }
    }

    fun scrubTo(scope: CoroutineScope, progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        val c = ((p - 0.32f) / 0.68f).coerceIn(0f, 1f)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            shown.snapTo(p)
            content.snapTo(c)
        }
    }

    fun endInteractiveDrag(
        scope: CoroutineScope,
        commitOpen: Boolean,
        canFly: () -> Boolean,
        initialVelocity: Float = 0f,
        onCommitState: (Boolean) -> Unit,
    ) {
        val v = initialVelocity.coerceIn(-12f, 12f)
        isDragging = false
        onCommitState(commitOpen)
        scope.launch {
            if (commitOpen) {
                flies = canFly()
                coroutineScope {
                    launch {
                        try {
                            shown.animateTo(1f, Lands, initialVelocity = v)
                        } finally {
                            if (isOpen && shown.value >= 0.999f) {
                                flies = false
                                isPeeking = false
                            }
                        }
                    }
                    launch { content.animateTo(1f, Rises) }
                }
            } else {
                flies = canFly()
                coroutineScope {
                    launch { content.animateTo(0f, Sinks) }
                    launch {
                        try {
                            shown.animateTo(0f, Returns, initialVelocity = v)
                        } finally {
                            if (!isOpen && shown.value < 0.001f) {
                                flies = false
                                isPeeking = false
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun open(other: PageMotions?, isOnTop: Boolean, canFly: () -> Boolean) = coroutineScope {
        val fromDrag = shown.value > 0.001f
        swaps = !fromDrag && other != null && other.shown.value > 0.5f && shown.value < 0.5f
        // warm one frame before moving so the cover flight starts crisply on 120Hz displays
        if (!fromDrag) withFrameNanos { }
        flies = !swaps && canFly()
        // under the other page it's simply there, and that one fades away over it
        if (swaps && !isOnTop) {
            shown.snapTo(1f)
        } else {
            launch {
                try {
                    shown.animateTo(1f, if (swaps) Crossfade else Lands)
                } finally {
                    if (isOpen && shown.value >= 0.999f) {
                        flies = false
                        isPeeking = false
                    }
                }
            }
        }
        if (!swaps && !fromDrag) delay(ContentLag)
        content.animateTo(1f, Rises)
    }

    suspend fun close(other: PageMotions?, isOnTop: Boolean, canFly: () -> Boolean) = coroutineScope {
        launch { content.animateTo(0f, Sinks) }
        if (other?.isOpen == true) {
            flies = false
            if (isOnTop) {
                shown.animateTo(0f, Crossfade)
                isPeeking = false
                return@coroutineScope
            }
            // it stays under the other until that one covers it, unless that one goes away too
            snapshotFlow { other.shown.value >= 0.999f || !other.isOpen }.first { it }
            if (other.isOpen) {
                shown.snapTo(0f)
                isPeeking = false
                return@coroutineScope
            }
        }
        swaps = false
        flies = canFly()
        try {
            shown.animateTo(0f, Returns)
        } finally {
            if (!isOpen && shown.value < 0.001f) {
                flies = false
                isPeeking = false
            }
        }
    }
}

@Composable
internal fun rememberPageMotions(pages: PlayerPages, name: String, open: Boolean, canFly: () -> Boolean): PageMotions {
    val motion = remember(pages, name) { PageMotions() }
    SideEffect {
        pages.join(name, motion)
        motion.isOpen = open
    }
    LaunchedEffect(motion, open) {
        if (motion.isDragging) return@LaunchedEffect
        // the queue is drawn over the lyrics
        val isOnTop = name == QueuePageName
        val other = pages.other(name)
        if (open) motion.open(other, isOnTop, canFly) else if (motion.shown.value > 0f) motion.close(other, isOnTop, canFly)
    }
    return motion
}

/** the player's cover tells the pages where it is and stays out while its picture is on the way */
@Composable
internal fun Modifier.playerCoverEnd(pages: PlayerPages?, layer: GraphicsLayer?, corner: Float, melts: ClosedFloatingPointRange<Float>?, squareUrl: String? = null): Modifier {
    if (pages == null || layer == null) return this
    val end = remember(layer, corner, melts, squareUrl) { CoverEnd(layer, corner, melts, squareUrl) }
    DisposableEffect(pages, end) {
        pages.big = end
        onDispose { if (pages.big === end) pages.big = null }
    }
    return graphicsLayer { alpha = if (pages.hidesCover()) 0f else 1f }.onPlaced { end.place = it }
}

/** a page's small cover, empty until the big one has landed in it */
internal fun Modifier.pageCoverEnd(motion: PageMotions?, corner: Float): Modifier {
    if (motion == null) return this
    return graphicsLayer { alpha = if (motion.hidesSmallCover) 0f else 1f }.onPlaced {
        motion.smallCorner = corner
        motion.small = it
    }
}

/** the cover on its way, over the player and the page alike */
@Composable
internal fun FlyingCover(pages: PlayerPages, motion: PageMotions) {
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val context = LocalContext.current
    val squareUrl = pages.big?.squareUrl
    val squareRequest = remember(context, squareUrl) {
        if (squareUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(squareUrl)
            .crossfade(false)
            .build()
    }
    val squarePainter = if (squareRequest != null) {
        rememberAsyncImagePainter(model = squareRequest, contentScale = ContentScale.Crop)
    } else null
    fun boxes(): Pair<Rect, Rect>? {
        val ground = root[0]?.takeIf { it.isAttached } ?: return null
        val from = pages.big?.place?.takeIf { it.isAttached } ?: return null
        val to = motion.small?.takeIf { it.isAttached } ?: return null
        return ground.localBoundingBoxOf(from, clipBounds = false) to ground.localBoundingBoxOf(to, clipBounds = false)
    }
    Spacer(
        Modifier
            .fillMaxSize()
            .onPlaced { root[0] = it }
            .graphicsLayer {
                if (!motion.isFlying) return@graphicsLayer
                val (from, to) = boxes() ?: return@graphicsLayer
                val big = pages.big ?: return@graphicsLayer
                val p = motion.shown.value
                val box = lerp(from, to, p)
                shape = TravelClip(box, lerp(big.corner, motion.smallCorner, p.coerceIn(0f, 1f)).coerceIn(0f, box.minDimension / 2f))
                clip = true
                // only the foot needs a buffer of its own, and only until it's a whole picture
                if (big.melts != null && p < WholeBy) compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawBehind {
                if (!motion.isFlying) return@drawBehind
                val (from, to) = boxes() ?: return@drawBehind
                val big = pages.big ?: return@drawBehind
                val own = big.layer.size
                if (own.width <= 0 || own.height <= 0) return@drawBehind
                val p = motion.shown.value
                val box = lerp(from, to, p)
                val s = maxOf(box.width / own.width, box.height / own.height)
                val dx = box.left + (box.width - own.width * s) * 0.5f
                val dy = box.top + (box.height - own.height * s) * 0.5f
                withTransform({
                    translate(dx, dy)
                    scale(s, s, Offset.Zero)
                }) { drawLayer(big.layer) }
                val melts = big.melts
                if (melts != null && p < WholeBy) {
                    val footAlpha = smooth(p / WholeBy)
                    val stops = Array(17) { i ->
                        val t = i / 16f
                        val pos = lerp(melts.start, melts.endInclusive, t)
                        val a = lerp(1f, footAlpha, t * t * (3f - 2f * t))
                        pos to Color.Black.copy(alpha = a)
                    }
                    drawRect(
                        Brush.verticalGradient(colorStops = stops, startY = box.top, endY = box.bottom),
                        blendMode = BlendMode.DstIn,
                    )
                }
                // Cross-blend portrait Full-Bleed cover into square 1:1 artwork mid-flight (after WholeBy) so landing at 60dp has zero zoom shift
                if (squarePainter != null && melts != null && p > WholeBy) {
                    val src = squarePainter.intrinsicSize
                    if (src.isSpecified && src.width > 0f && src.height > 0f) {
                        val blend = smooth(((p - WholeBy) / 0.42f).coerceIn(0f, 1f))
                        val ps = maxOf(box.width / src.width, box.height / src.height)
                        val pdx = box.left + (box.width - src.width * ps) * 0.5f
                        val pdy = box.top + (box.height - src.height * ps) * 0.5f
                        withTransform({
                            translate(pdx, pdy)
                        }) {
                            with(squarePainter) {
                                draw(size = Size(src.width * ps, src.height * ps), alpha = blend)
                            }
                        }
                    }
                }
            },
    )
}

/** splits a page after the block its cover is in: the header, and what comes up from the bottom */
internal fun splitAtCover(blocks: List<SkinBlock>): Pair<List<SkinBlock>, List<SkinBlock>>? {
    val at = blocks.indexOfFirst { it.holdsCover() }
    return if (at < 0) null else blocks.take(at + 1) to blocks.drop(at + 1)
}

private fun SkinBlock.holdsCover(): Boolean = when (this) {
    is SkinBlock.Styled -> inner.holdsCover()
    is SkinBlock.Row -> blocks.any { it.holdsCover() }
    is SkinBlock.Column -> blocks.any { it.holdsCover() }
    is SkinBlock.Box -> blocks.any { it.holdsCover() }
    else -> this is SkinBlock.Cover
}

private const val WholeBy = 0.45f
private const val ContentLag = 20L
private val Lands = spring<Float>(dampingRatio = 0.98f, stiffness = 420f, visibilityThreshold = 0.0008f)
private val Returns = spring<Float>(dampingRatio = 0.96f, stiffness = 380f, visibilityThreshold = 0.005f)
private val Rises = spring<Float>(dampingRatio = 0.86f, stiffness = 280f, visibilityThreshold = 0.0005f)
private val Sinks = spring<Float>(dampingRatio = 1f, stiffness = 900f)
private val Crossfade = spring<Float>(dampingRatio = 1f, stiffness = 420f)
