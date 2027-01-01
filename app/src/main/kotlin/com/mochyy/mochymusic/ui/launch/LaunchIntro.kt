// LaunchIntro.kt

package com.mochyy.mochymusic.ui.launch

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.PathParser
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.utils.AppIcon
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// a cold start in order, the system splash shows the filled mark and the overlay draws the same thing in the same spot, the mark holds still while the player service, theme and home come up, then flies into home's logo, and only then does the heavy work get the main thread

/** process-wide: heavy startup work waits here until the launch intro has landed */
object LaunchGate {
    private val introDone = MutableStateFlow(false)
    private val splashGone = MutableStateFlow(false)

    /** a launch that plays the intro shows Home's skeleton first, even when its data is in already */
    @Volatile
    internal var holdHome = false

    /** a fresh launch from the launcher: the intro will play */
    fun begin() {
        holdHome = true
        splashGone.value = false
        introDone.value = false
    }

    /** no intro this time (a deep link, a recreated activity): nothing waits */
    fun skip() {
        holdHome = false
        introDone.value = true
    }

    /** the system splash has stepped aside; the app's own mark is the one on screen now */
    fun onSplashGone() {
        splashGone.value = true
    }

    internal fun finish() {
        introDone.value = true
    }

    internal suspend fun awaitSplashGone(timeoutMillis: Long) {
        withTimeoutOrNull(timeoutMillis) { splashGone.first { it } }
    }

    // suspends until the intro has landed but nevr longer than the timeout, a process started for the player service alone has no intro and shouldn't wait for one
    suspend fun awaitIntro(timeoutMillis: Long = 8_000L) {
        withTimeoutOrNull(timeoutMillis) { introDone.first { it } }
    }
}

// the flight, still then a gentle start then a long settle into the logo, scale leads the move a little so the big mark has shrunk before it crosses the screen
private const val FlightMillis = 660
private val MoveEasing = CubicBezierEasing(0.55f, 0f, 0.1f, 1f)
private val ScaleEasing = CubicBezierEasing(0.45f, 0f, 0.1f, 1f)

// the skeleton: each piece rises a little after the one above it
private const val RiseDelayMillis = 80
private const val RiseMillis = 520
private const val RiseStaggerMillis = 50
private const val RiseOrders = 4
private const val RiseTotalMillis = RiseMillis + (RiseOrders - 1) * RiseStaggerMillis
private val RiseEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val RiseDistance = 56.dp

// the essentials get this long then the intro plays regardless, generous because home's first real composition is the heaviest frame of the launch and must land while the mark stands still, a debug build can take a couple of seconds
private const val EssentialsTimeoutMillis = 2_500L

// the splash steps aside once the first frame is up; a launch with no splash at all moves on after this
private const val SplashTimeoutMillis = 1_500L

// blur through the middle of the morph, in the mark's own units (it scales with the mark)
private const val BlurPeak = 8f

// the anime icon bouncing out into the mark, ripple and all
private const val PreludeMillis = 1_100

// an adaptive icon on the splash: its 108dp layers drawn at 240dp, shown through a 160dp circle
private const val IconLayerSize = 240f / 288f * 235f
private const val IconCircleRadius = 80f / 288f * 235f

// the system splash draws an icon with no background at 288dp, masked to a 192dp circle
private val SplashIconSize = 288.dp
private const val SplashViewport = 235f
private const val SplashMaskRadius = 96f / 288f * SplashViewport

// ic_splash_mark and ic_mochy_mark are the same shapes; the splash one sits 58,48 further in
private val MarkOffset = Offset(58f, 48f)
private const val MarkViewportWidth = 128f
private const val MarkViewportHeight = 139f

// the splash viewport's centre: the point the flight scales around
private val Pivot = Offset(SplashViewport / 2f, SplashViewport / 2f)

// everything the marks draw, plus room for the blur, in splash units
private val ArtBounds = RectF(44f, 36f, 204f, 200f)

// the layer the blur runs on: the marks, and the anime icon's circle as it winds up
private val LayerBounds = RectF(28f, 28f, 207f, 207f)

@Stable
class LaunchIntroState internal constructor(
    val plays: Boolean,
    // the anime icon the splash showed (android 13+); null starts from the filled mark as always
    internal val icon: AppIcon? = null,
) {
    internal val prelude = Animatable(if (plays && icon != null) 0f else 1f)
    internal val flight = Animatable(if (plays) 0f else 1f)
    internal val rise = Animatable(if (plays) 0f else 1f)

    /** Home's logo in root coordinates: where the mark lands */
    internal var markBounds by mutableStateOf<Rect?>(null)

    /** the real Home (not its shell) has composed once */
    internal var homeComposed by mutableStateOf(false)

    /** the mark has reached the logo; the real logo shows from this frame on */
    internal var landed by mutableStateOf(!plays)

    /** everything has settled; the overlay and every launch modifier step out of the way */
    var done by mutableStateOf(!plays)
        internal set

    internal fun riseAt(order: Int): Float {
        val millis = rise.value * RiseTotalMillis - order * RiseStaggerMillis
        return RiseEasing.transform((millis / RiseMillis).coerceIn(0f, 1f))
    }
}

val LocalLaunchIntro = staticCompositionLocalOf<LaunchIntroState?> { null }

@Composable
fun rememberLaunchIntroState(plays: Boolean): LaunchIntroState = remember { LaunchIntroState(plays) }

// home's logo is the spot the launch mark lands on, it reports where it is and stays hidden until the flying mark gets there and then takes over in the same frame
@Composable
fun Modifier.launchMarkTarget(): Modifier {
    val state = LocalLaunchIntro.current ?: return this
    if (state.done) return this
    return this
        .onGloballyPositioned { state.markBounds = it.boundsInRoot() }
        .graphicsLayer { alpha = if (state.landed) 1f else 0f }
}

// a piece of the skeleton that rises into place during the intro, order staggers it after the pieces above, read in the draw phase only so the rise never recomposes anything
@Composable
fun Modifier.launchRise(order: Int, distance: Dp = RiseDistance): Modifier {
    val state = LocalLaunchIntro.current ?: return this
    if (state.done) return this
    return graphicsLayer {
        val e = state.riseAt(order)
        alpha = e
        translationY = (1f - e) * distance.toPx()
        // faded per draw rather than through a buffer: some of these pieces are screen-sized
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/** the real Home calls this once it has composed; the mark doesn't take off before then */
@Composable
fun ReportLaunchHomeComposed() {
    val state = LocalLaunchIntro.current ?: return
    if (state.done || state.homeComposed) return
    LaunchedEffect(state) { state.homeComposed = true }
}

// home holds its skeleton while this is true, the first home after a launch starts from bones so its content always arrives with its reveal instead of popping in under the intro
@Composable
fun rememberLaunchHold(): Boolean {
    var held by remember { mutableStateOf(LaunchGate.holdHome) }
    if (held) {
        LaunchedEffect(Unit) {
            // the intro always ends (its waits all time out), so this is only a backstop
            LaunchGate.awaitIntro(timeoutMillis = 15_000L)
            LaunchGate.holdHome = false
            held = false
        }
    }
    return held
}

/** where the mark is and how big, at one point of its flight */
private class MarkPlacement(val origin: Offset, val unit: Float)

// sits on top of the whole app for the intro, the black of the splash and the mark flying from the splash's spot into home's logo, the mark waits for the essentials before it moves
@Composable
internal fun LaunchIntroOverlay(
    state: LaunchIntroState,
    essentialsReady: Boolean,
    hold: Boolean = false,
    animationPreload: kotlinx.coroutines.Job? = null,
    // a pack's own scene, played around the mark before it flies; whether there is one is only known once the hold is over
    scene: PackOpeningState? = null,
    sceneDue: () -> Boolean = { false },
) {
    if (state.done) return
    com.mochyy.mochymusic.ui.utils.HighRefreshWhile { !state.done }
    val ready by rememberUpdatedState(essentialsReady)
    val currentHold by rememberUpdatedState(hold)
    val currentSceneDue by rememberUpdatedState(sceneDue)
    val art = remember { LaunchMarkArt() }
    val context = LocalContext.current
    // read once for the first frame: it has to match what the splash showed
    val iconArt = remember { state.icon?.let { LaunchIconArt(context, it) } }
    val wordmark = remember { Animatable(0f) }

    LaunchedEffect(state) {
        // while Who's Listening is on screen, hold the mark still instead of letting the essentials timeout fly underneath it
        if (currentHold) snapshotFlow { !currentHold }.first { it }
        val sceneReady = scene?.takeIf { currentSceneDue() }?.let { async { it.load(context, context.resources.displayMetrics.widthPixels) } }
        val shownAt = SystemClock.uptimeMillis()
        val inTime = withTimeoutOrNull(EssentialsTimeoutMillis) {
            snapshotFlow { ready && state.homeComposed && state.markBounds != null }.first { it }
        } != null
        // the system splash still covers us until the first frame is up, and flying unnder it would spend the start of the flight where nobody can see it
        LaunchGate.awaitSplashGone(SplashTimeoutMillis)
        // a slow driver must never hold the mark still indefinitely
        if (animationPreload?.isActive == true) withTimeoutOrNull(80L) { animationPreload.join() }
        Timber.tag("LaunchIntro").d(
            "take-off after %dms, essentials %s (player+theme=%b home=%b logo=%b)",
            SystemClock.uptimeMillis() - shownAt, if (inTime) "ready" else "timed out",
            ready, state.homeComposed, state.markBounds != null,
        )
        // whatever just came up draws its first (heavy) frame while the mark is still standing
        withFrameNanos { }
        withFrameNanos { }
        if (state.prelude.value < 1f) {
            state.prelude.animateTo(1f, tween(PreludeMillis, easing = LinearEasing))
        }
        // Verse Concept D (Sonic Reveal): reveal the tracked VERSE wordmark smoothly beneath the centered logo
        wordmark.animateTo(1f, tween(420, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        kotlinx.coroutines.delay(260L)
        // mochy's own mark first, then the pack's scene builds up around it
        if (sceneReady?.await() == true) scene?.play(context)
        val flightAt = SystemClock.uptimeMillis()
        var worstFrame = 0L
        // Keep Home's top-left Verse logo visible immediately as the centered Sonic Reveal fades cleanly away
        state.landed = true
        coroutineScope {
            val watch = if (com.mochyy.mochymusic.BuildConfig.DEBUG) launch {
                var last = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    worstFrame = maxOf(worstFrame, (now - last) / 1_000_000L)
                    last = now
                }
            } else null
            launch { state.rise.animateTo(1f, tween(RiseTotalMillis, RiseDelayMillis, LinearEasing)) }
            state.flight.animateTo(1f, tween(440, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
            watch?.cancel()
        }
        Timber.tag("LaunchIntro").d(
            "landed %dms after take-off, worst frame %dms", SystemClock.uptimeMillis() - flightAt, worstFrame,
        )
        LaunchGate.finish()
        state.done = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // the splash's black, fading off the skeleton; it also keeps taps off the skeleton
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            // a tap means get on with it
                            if (event.changes.any { it.pressed && !it.previousPressed }) scene?.skip()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .drawBehind {
                    val backdrop = 1f - smoothstep(0.18f, 0.7f, state.flight.value)
                    if (backdrop > 0f) drawRect(Color.Black.copy(alpha = backdrop))
                }
        )

        if (scene != null) PackOpeningLayers(scene, front = false, flight = { state.flight.value })

        // Subtle Sonic Reveal radial glow + single acoustic halo ring behind the centered mark
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val inP = wordmark.value
                    val outP = 1f - smoothstep(0f, 0.65f, state.flight.value)
                    val glowAlpha = 0.055f * inP * outP
                    if (glowAlpha > 0.001f) {
                        val r = 140.dp.toPx()
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = glowAlpha), Color.Transparent),
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    }
                    val ringAlpha = 0.14f * (1f - inP) * outP
                    if (inP > 0.005f && ringAlpha > 0.001f) {
                        val ringRadius = androidx.compose.ui.util.lerp(44.dp.toPx(), 118.dp.toPx(), inP)
                        drawCircle(
                            color = Color.White.copy(alpha = ringAlpha),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
        )

        // the anime icon's ripple, running out from under the mark as it bounces in; drawn flat, never blurred
        if (iconArt != null) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val ripple = rippleAt(state.prelude.value) ?: return@drawBehind
                        drawCircle(
                            color = Color.White.copy(alpha = 0.32f * (1f - ripple)),
                            radius = IconCircleRadius * (0.9f + 1.3f * ripple) * SplashIconSize.toPx() / SplashViewport,
                            center = center,
                            style = Stroke(width = (7f * (1f - ripple) + 1.5f) * SplashIconSize.toPx() / SplashViewport),
                        )
                    }
            )
        }

        // fixed-size layer scaled by graphicsLayer so skia reuses one fbo instead of allocating ~50 scratch render targets across the flight
        Spacer(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val windowSize = IntSize(constraints.maxWidth, constraints.maxHeight)
                    val baseUnit = SplashIconSize.toPx() / SplashViewport
                    val baseW = ceil(LayerBounds.width() * baseUnit).toInt().coerceAtLeast(1)
                    val baseH = ceil(LayerBounds.height() * baseUnit).toInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(baseW, baseH))
                    layout(windowSize.width, windowSize.height) {
                        // the mark keeps its size in layout so flying across the screen only moves its layer
                        placeable.placeWithLayer(0, 0) {
                            val placement = placementAt(state, windowSize)
                            val ratio = placement.unit / baseUnit
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            translationX = placement.origin.x + LayerBounds.left * placement.unit
                            translationY = placement.origin.y + LayerBounds.top * placement.unit
                            scaleX = ratio
                            scaleY = ratio
                            val p = state.prelude.value
                            val exitT = state.flight.value
                            val blur = if (p < 1f) preludeLook(p).blur else 0f
                            alpha = if (p < 1f) 1f else 1f - smoothstep(0.05f, 0.82f, exitT)
                            renderEffect = if (blur > 0.01f) BlurEffectCache.element(blur * baseUnit) else null
                        }
                    }
                }
                .drawBehind {
                    val t = state.flight.value
                    val baseUnit = SplashIconSize.toPx() / SplashViewport
                    val p = state.prelude.value
                    if (p < 1f && iconArt != null) {
                        val look = preludeLook(p)
                        drawIntoCanvas { canvas ->
                            val native = canvas.nativeCanvas
                            native.save()
                            native.translate(-LayerBounds.left * baseUnit, -LayerBounds.top * baseUnit)
                            native.scale(baseUnit, baseUnit)
                            iconArt.draw(native, look.iconAlpha, look.iconScale)
                            art.draw(native, look.markAlpha, 0f, look.markScale)
                            native.restore()
                        }
                        return@drawBehind
                    }
                    val exitAlpha = 1f - smoothstep(0.05f, 0.82f, t)
                    if (exitAlpha <= 0.002f) return@drawBehind
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        native.save()
                        native.translate(-LayerBounds.left * baseUnit, -LayerBounds.top * baseUnit)
                        native.scale(baseUnit, baseUnit)
                        art.draw(native, exitAlpha, 0f)
                        native.restore()
                    }
                }
        )

        // Tracked VERSE wordmark revealed smoothly beneath the centered logo (Concept D: Sonic Reveal)
        Text(
            text = "VERSE",
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                letterSpacing = (0.34f + 0.18f * wordmark.value).em,
                color = Color.White.copy(alpha = 0.84f),
            ),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = 3.dp, y = 84.dp)
                .graphicsLayer {
                    val inP = wordmark.value
                    val outP = 1f - smoothstep(0f, 0.65f, state.flight.value)
                    val s = 1f + 0.05f * state.flight.value
                    alpha = inP * outP
                    translationY = (1f - inP) * 8.dp.toPx()
                    scaleX = s
                    scaleY = s
                },
        )

        if (scene != null) PackOpeningLayers(scene, front = true, flight = { state.flight.value })
    }
}

/** the mark's place for Concept D (Sonic Reveal): centered, gently breathing outward as it dissolves */
private fun Density.placementAt(state: LaunchIntroState, size: IntSize): MarkPlacement {
    val t = state.flight.value
    val splashSize = SplashIconSize.toPx()
    val startUnit = splashSize / SplashViewport
    val startOrigin = Offset(size.width / 2f - splashSize / 2f, size.height / 2f - splashSize / 2f)
    val unit = startUnit * (1f + 0.05f * t)
    val origin = startOrigin + Pivot * (startUnit - unit)
    return MarkPlacement(origin = origin, unit = unit)
}

/** Verse Concept 5 play-wave mark, matching ic_splash_mark.xml pixel-for-pixel in the 235x235 splash viewport */
private class LaunchMarkArt {
    private val topHalf = path(
        "M32.5,44.04 L32.5,39.66 A7.6,7.6 0 0,1 43.9,33.08 L68.73,47.42 A7.6,7.6 0 0,1 72.46,52.99 " +
            "L70.98,53.26 L69.4,53.59 L67.95,53.95 L66.61,54.34 L65.37,54.76 L64.22,55.19 L63.17,55.64 " +
            "L62.2,56.1 L61.3,56.56 L60.48,57.03 L59.72,57.48 L59.01,57.93 L58.36,58.36 L57.75,58.76 " +
            "L57.18,59.14 L56.64,59.48 L56.12,59.79 L55.63,60.05 L55.21,60.24 L54.88,60.35 L54.59,60.41 " +
            "L54.35,60.43 L54.14,60.41 L53.94,60.36 L53.72,60.27 L53.47,60.14 L53.2,59.95 L52.9,59.7 " +
            "L52.58,59.38 L52.24,58.99 L51.89,58.53 L51.52,58.01 L51.15,57.44 L50.76,56.8 L50.37,56.12 " +
            "L49.96,55.38 L49.54,54.6 L49.11,53.78 L48.66,52.91 L48.2,52.01 L47.73,51.08 L47.22,50.08 " +
            "L46.65,49.06 L46.02,48.09 L45.33,47.21 L44.6,46.41 L43.81,45.7 L42.98,45.08 L42.11,44.56 " +
            "L41.2,44.12 L40.25,43.78 L39.29,43.54 L38.3,43.38 L37.3,43.31 L36.29,43.33 L35.27,43.42 " +
            "L34.25,43.59 L32.5,44.04 Z"
    )
    private val bottomHalf = path(
        "M32.5,48.16 L33.4,47.84 L34.22,47.6 L35.01,47.41 L35.77,47.29 L36.5,47.22 L37.2,47.21 " +
            "L37.87,47.26 L38.5,47.36 L39.11,47.51 L39.69,47.72 L40.26,47.99 L40.8,48.32 L41.33,48.71 " +
            "L41.85,49.18 L42.35,49.73 L42.84,50.36 L43.31,51.08 L43.78,51.92 L44.25,52.85 L44.73,53.78 " +
            "L45.19,54.69 L45.65,55.57 L46.09,56.43 L46.53,57.25 L46.97,58.04 L47.41,58.8 L47.85,59.52 " +
            "L48.3,60.2 L48.76,60.85 L49.23,61.46 L49.73,62.03 L50.25,62.56 L50.82,63.04 L51.42,63.46 " +
            "L52.08,63.81 L52.79,64.09 L53.53,64.26 L54.31,64.32 L55.09,64.28 L55.87,64.13 L56.63,63.88 " +
            "L57.37,63.55 L58.05,63.18 L58.68,62.8 L59.29,62.41 L59.9,62.02 L60.51,61.61 L61.12,61.21 " +
            "L61.77,60.8 L62.44,60.4 L63.16,59.99 L63.93,59.59 L64.76,59.2 L65.68,58.81 L66.67,58.43 " +
            "L67.77,58.07 L68.96,57.72 L70.28,57.39 L71.72,57.08 L71.89,57.05 A7.6,7.6 0 0,1 68.73,60.58 " +
            "L43.9,74.92 A7.6,7.6 0 0,1 32.5,68.34 Z"
    )
    private val mask = Path().apply { addCircle(Pivot.x, Pivot.y, SplashMaskRadius, Path.Direction.CW) }
    private val fill = paint(android.graphics.Color.WHITE) { style = Paint.Style.FILL }

    fun draw(canvas: android.graphics.Canvas, filledAlpha: Float, @Suppress("UNUSED_PARAMETER") outlineAlpha: Float, filledScale: Float = 1f) {
        if (filledAlpha <= 0.002f) return
        canvas.saveLayerAlpha(LayerBounds, (filledAlpha * 255f).toInt())
        canvas.scale(filledScale, filledScale, Pivot.x, Pivot.y)
        canvas.clipPath(mask)
        canvas.translate(70.23f, 69.34f)
        canvas.scale(1.72f, 1.72f)
        canvas.translate(-25f, -26f)
        canvas.drawPath(topHalf, fill)
        canvas.drawPath(bottomHalf, fill)
        canvas.restore()
    }

    private fun path(data: String): Path = PathParser.createPathFromPathData(data)

    private inline fun paint(color: Int, setup: Paint.() -> Unit) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            setup()
        }
}

/** the launcher icon as the splash drew it: its background and art through a circle, in splash units */
private class LaunchIconArt(context: Context, icon: AppIcon) {
    private val fill = icon.background?.let { color -> Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = context.getColor(color) } }
    // drawn into a fixed box and scaled, so a vector renders sharp at whatever size the canvas asks
    private val art = ContextCompat.getDrawable(context, icon.foreground)?.mutate()?.apply { setBounds(0, 0, ArtBox, ArtBox) }
    private val circle = Path().apply { addCircle(Pivot.x, Pivot.y, IconCircleRadius, Path.Direction.CW) }

    fun draw(canvas: android.graphics.Canvas, alpha: Float, scale: Float) {
        if (alpha <= 0.002f) return
        canvas.saveLayerAlpha(LayerBounds, (alpha * 255f).toInt())
        canvas.scale(scale, scale, Pivot.x, Pivot.y)
        canvas.clipPath(circle)
        fill?.let { canvas.drawPath(circle, it) }
        art?.let {
            canvas.translate(Pivot.x - IconLayerSize / 2f, Pivot.y - IconLayerSize / 2f)
            canvas.scale(IconLayerSize / ArtBox, IconLayerSize / ArtBox)
            it.draw(canvas)
        }
        canvas.restore()
    }

    private companion object {
        const val ArtBox = 1024
    }
}

/** the icon and the mark at one point of the prelude, and the blur over both */
private class PreludeLook(val iconAlpha: Float, val iconScale: Float, val markAlpha: Float, val markScale: Float, val blur: Float)

// mochy winds up a little and zooms out, then the mark pops in past its size and settles while the ripple runs out
private fun preludeLook(t: Float): PreludeLook {
    val out = (t / 0.5f).coerceIn(0f, 1f)
    val pop = ((t - 0.38f) / 0.62f).coerceIn(0f, 1f)
    return PreludeLook(
        iconAlpha = 1f - smoothstep(0.55f, 1f, out),
        iconScale = 1f - 0.7f * backIn(out),
        markAlpha = smoothstep(0f, 0.25f, pop),
        markScale = 0.35f + 0.65f * springOut(pop),
        blur = BlurPeak * 1.4f * bell((t - 0.12f) / 0.5f),
    )
}

/** how far the ripple has run, 0 to 1, or null while there's none */
private fun rippleAt(t: Float): Float? = ((t - 0.5f) / 0.5f).takeIf { it in 0f..1f }

// starts by pulling back a little before it goes, the wind-up of a zoom out
private fun backIn(x: Float): Float = x * x * (2.70158f * x - 1.70158f)

// a spring let go: past 1 by about a sixth, back under, then still, landing on exactly 1
private fun springOut(x: Float): Float = (1f - exp(-6f * x) * cos(10f * x)) / (1f - exp(-6f) * cos(10f))

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 0 at both ends, 1 in the middle, soft all the way */
private fun bell(x: Float): Float {
    if (x <= 0f || x >= 1f) return 0f
    val s = sin(PI.toFloat() * x)
    return s * s
}
