// tapping the id card morphs cleanly into the local profile page: the hub zooms away while the card's photo, name and tag fly right onto your profile

package com.mochyy.mochymusic.ui.screens.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.HomeContentInset
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.screens.recap.Emphasized
import com.mochyy.mochymusic.ui.screens.recap.lerpF
import com.mochyy.mochymusic.ui.screens.recap.recapDots
import com.mochyy.mochymusic.ui.screens.setup.onboarding.IdCardAnchors
import com.mochyy.mochymusic.ui.screens.setup.onboarding.idCardName
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.viewmodels.UserProfileViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow

internal enum class ProfilePhase { Closed, Preparing, Opening, Open, Closing }

// how much the mochy page grows as it fades away behind socials
private const val PageZoom = 0.14f

// longest the page may wait to lay out before the flight starts anyway
private const val PrepareTimeoutMs = 450L

// rows rise in one after another; cards inside a row ripple in a touch after their row
private const val RevealRowStep = 0.08f
private const val RevealCardStep = 0.03f
private const val RevealLength = 0.5f

private val ProfileDots = Color(0xFF181818)

@Stable
internal class ProfileMorphState(private val scope: CoroutineScope, startOpen: Boolean) {
    var phase by mutableStateOf(if (startOpen) ProfilePhase.Open else ProfilePhase.Closed)
        private set

    private val start = if (startOpen) 1f else 0f

    // the mochy page zooming and fading out: 0 untouched, 1 gone
    val pageOut = Animatable(start)

    // black and dots coming up behind everything
    val backdrop = Animatable(start)

    // each flying part's trip: 0 on the id card, 1 landed on the social profile
    val photo = Animatable(start)
    val name = Animatable(start)
    val number = Animatable(start)

    // the rest of the page rising in, row by row
    val content = Animatable(start)

    // 1 means the card leans with finger and phone, 0 holds its takeoff lean
    val cardFollow = Animatable(if (startOpen) 0f else 1f)

    var cardTiltX = 0f
    var cardTiltY = 0f

    var heldTiltX = 0f
        private set
    var heldTiltY = 0f
        private set

    // true when signed in to socials so the card's photo and name fly directly onto the social profile
    var expectFlyingTargets by mutableStateOf(false)

    val card = IdCardAnchors()
    var cardSlot: LayoutCoordinates? = null
    var pageRoot: LayoutCoordinates? = null
    val target = IdCardAnchors()

    var flyingNameLayout: TextLayoutResult? = null
    var flyingNumberLayout: TextLayoutResult? = null
    var flyingPhotoReady by mutableStateOf(false)

    val isActive: Boolean get() = phase != ProfilePhase.Closed
    val isOpen: Boolean get() = phase == ProfilePhase.Open
    val isFlying: Boolean get() = phase == ProfilePhase.Opening || phase == ProfilePhase.Closing

    // only hides the id card's photo and name when flying copies are taking over
    val coversCard: Boolean
        get() = expectFlyingTargets && (phase == ProfilePhase.Opening || phase == ProfilePhase.Open || phase == ProfilePhase.Closing)

    // pauses idle mochy page motion while covered
    val holdsPage: Boolean get() = phase == ProfilePhase.Opening || phase == ProfilePhase.Open

    private var job: Job? = null

    fun open() {
        if (phase != ProfilePhase.Closed) return
        target.photo = null
        target.name = null
        target.nameLayout = null
        target.numberLayout = null
        flyingNameLayout = null
        flyingNumberLayout = null
        flyingPhotoReady = false
        phase = ProfilePhase.Preparing
        job = scope.launch {
            withTimeoutOrNull(PrepareTimeoutMs) { while (!partsReady()) withFrameNanos { } }
            withFrameNanos { }
            heldTiltX = cardTiltX
            heldTiltY = cardTiltY
            cardFollow.snapTo(0f)
            phase = ProfilePhase.Opening
            val flightSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 300f, visibilityThreshold = 0.0005f)
            val nameSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 270f, visibilityThreshold = 0.0005f)
            val tagSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 240f, visibilityThreshold = 0.0005f)
            val backdropSpring = spring<Float>(dampingRatio = 0.96f, stiffness = 360f, visibilityThreshold = 0.001f)
            launch { content.animateTo(1f, spring(dampingRatio = 0.96f, stiffness = 210f, visibilityThreshold = 0.001f)) }
            coroutineScope {
                launch { pageOut.animateTo(1f, backdropSpring) }
                launch { backdrop.animateTo(1f, backdropSpring) }
                launch { photo.animateTo(1f, flightSpring) }
                launch { name.animateTo(1f, nameSpring) }
                launch { number.animateTo(1f, tagSpring) }
            }
            phase = ProfilePhase.Open
        }
    }

    fun close() {
        when (phase) {
            ProfilePhase.Closed, ProfilePhase.Closing -> return
            ProfilePhase.Preparing -> {
                job?.cancel()
                phase = ProfilePhase.Closed
                return
            }
            else -> Unit
        }
        job?.cancel()
        phase = ProfilePhase.Closing
        job = scope.launch {
            val closeFast = spring<Float>(dampingRatio = 0.94f, stiffness = 360f, visibilityThreshold = 0.0005f)
            val closeMid = spring<Float>(dampingRatio = 0.92f, stiffness = 310f, visibilityThreshold = 0.0005f)
            val closeTrail = spring<Float>(dampingRatio = 0.92f, stiffness = 280f, visibilityThreshold = 0.0005f)
            launch { cardFollow.animateTo(1f, closeMid) }
            coroutineScope {
                launch { content.animateTo(0f, spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.001f)) }
                launch { number.animateTo(0f, closeFast) }
                launch { name.animateTo(0f, closeMid) }
                launch { photo.animateTo(0f, closeMid) }
                launch { pageOut.animateTo(0f, closeTrail) }
                launch { backdrop.animateTo(0f, closeTrail) }
            }
            phase = ProfilePhase.Closed
        }
    }

    private fun partsReady(): Boolean {
        if (cardSlot?.isAttached != true || pageRoot?.isAttached != true) return false
        if (!expectFlyingTargets) return target.root?.isAttached == true
        val targetReady = target.root?.isAttached == true &&
            target.photo?.isAttached == true &&
            target.name?.isAttached == true &&
            target.nameLayout != null
        return card.isReady && targetReady && flyingNameLayout != null && flyingPhotoReady
    }

    val pageScale: Float get() = 1f + PageZoom * pageOut.value

    fun zoomPivot(): Offset? {
        val slot = cardSlot?.takeIf { it.isAttached } ?: return null
        val page = pageRoot?.takeIf { it.isAttached } ?: return null
        return page.localPositionOf(slot, Offset.Zero) + Offset(slot.size.width / 2f, slot.size.height / 2f)
    }

    fun onCard(part: LayoutCoordinates?, local: Offset = Offset.Zero): Offset? {
        val cardRoot = card.root?.takeIf { it.isAttached } ?: return null
        val inside = part?.takeIf { it.isAttached } ?: return null
        val slot = cardSlot?.takeIf { it.isAttached } ?: return null
        val page = pageRoot?.takeIf { it.isAttached } ?: return null
        val slotTopLeft = page.localPositionOf(slot, Offset.Zero)
        val inPage = slotTopLeft + cardRoot.localPositionOf(inside, local)
        val pivot = slotTopLeft + Offset(slot.size.width / 2f, slot.size.height / 2f)
        return pivot + (inPage - pivot) * pageScale
    }

    fun onPage(part: LayoutCoordinates?, local: Offset = Offset.Zero): Offset? {
        val overlay = target.root?.takeIf { it.isAttached } ?: return null
        val inside = part?.takeIf { it.isAttached } ?: return null
        return overlay.localPositionOf(inside, local)
    }

    fun revealOf(row: Int, order: Int = 0): Float {
        val begin = row * RevealRowStep + order.coerceIn(0, 3) * RevealCardStep
        return Emphasized.transform(((content.value - begin) / RevealLength).coerceIn(0f, 1f))
    }

    companion object {
        fun saver(scope: CoroutineScope) = Saver<ProfileMorphState, Boolean>(
            save = { it.phase == ProfilePhase.Opening || it.phase == ProfilePhase.Open },
            restore = { ProfileMorphState(scope, startOpen = it) },
        )
    }
}

@Composable
internal fun rememberProfileMorphState(): ProfileMorphState {
    val scope = rememberCoroutineScope()
    return rememberSaveable(saver = ProfileMorphState.saver(scope)) { ProfileMorphState(scope, startOpen = false) }
}

// zooms and fades the mochy page around the id card as socials opens out of it
internal fun Modifier.zoomsAwayFor(state: ProfileMorphState): Modifier = graphicsLayer {
    val out = state.pageOut.value
    if (out <= 0f) return@graphicsLayer
    val scale = state.pageScale
    scaleX = scale
    scaleY = scale
    state.zoomPivot()?.let { transformOrigin = TransformOrigin(it.x / size.width, it.y / size.height) }
    alpha = (1f - out * 1.15f).coerceIn(0f, 1f)
    compositingStrategy = if (out < 0.999f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.onPlaced { state.pageRoot = it }

// fades a row in and lifts it into place as the morph settles
internal fun Modifier.reveal(state: ProfileMorphState, row: Int, order: Int = 0): Modifier = graphicsLayer {
    val shown = state.revealOf(row, order)
    alpha = shown
    translationY = (1f - shown) * 44f * density
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

// hides the real avatar and name until their flying copies land on them
internal fun Modifier.landedOnly(state: ProfileMorphState): Modifier = graphicsLayer {
    alpha = if (state.isOpen) 1f else 0f
}

// hosts the local profile page directly over Open Hub with the exact id card morph animation
@Composable
internal fun ProfileMorphHost(
    state: ProfileMorphState,
    username: String,
    photo: Any?,
    cardNumber: String,
    navController: NavController,
    viewModel: UserProfileViewModel,
) {
    SideEffect { state.expectFlyingTargets = true }

    val active by remember(state) { derivedStateOf { state.isActive } }
    if (!active) return

    val statusBarTop = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    ProfileBackHandler(state)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPlaced { state.target.root = it }
            .pointerInput(Unit) {},
    ) {
        val displayName = idCardName(username)
        val nameStyle = ProfileNameStyle
        val nameMaxWidth = maxWidth - HomeContentInset * 2

        ProfileBackdrop(state, dots = true)
        UserProfilePage(
            state = state,
            username = username,
            photo = photo,
            cardNumber = cardNumber,
            nameStyle = nameStyle,
            navController = navController,
            viewModel = viewModel,
        )
        // Subtle top-left back circle so users can dismiss by tap in addition to system back
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = HomeContentInset, top = statusBarTop + 12.dp)
                .size(38.dp)
                .graphicsLayer { alpha = state.content.value }
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable { state.close() },
        ) {
            Icon(
                painter = painterResource(R.drawable.arrow_back),
                contentDescription = stringResource(R.string.back_button_desc),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        FlyingParts(state, displayName, photo, cardNumber, nameStyle, nameMaxWidth)
    }
}

@Composable
private fun ProfileBackHandler(state: ProfileMorphState) {
    BackHandler(enabled = state.phase == ProfilePhase.Opening || state.phase == ProfilePhase.Open) { state.close() }
}

@Composable
private fun ProfileBackdrop(state: ProfileMorphState, dots: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = state.backdrop.value) }
            .then(
                if (dots) Modifier.recapDots(color = { ProfileDots }, alpha = { state.backdrop.value * state.backdrop.value })
                else Modifier,
            ),
    )
}

// copies that fly between the id card and the local profile page while sharing the card's takeoff tilt
@Composable
private fun FlyingParts(
    state: ProfileMorphState,
    name: String,
    photo: Any?,
    cardNumber: String,
    nameStyle: TextStyle,
    nameMaxWidth: Dp,
) {
    LaunchedEffect(photo) { if (photo == null) state.flyingPhotoReady = true }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = if (state.isFlying) 1f else 0f
                val pivot = state.zoomPivot() ?: return@graphicsLayer
                val lean = 1f - state.photo.value
                rotationX = state.cardTiltX * lean
                rotationY = state.cardTiltY * lean
                transformOrigin = TransformOrigin(pivot.x / size.width, pivot.y / size.height)
                cameraDistance = 14f * density
            },
    ) {
        Box(
            modifier = Modifier
                .size(ProfilePhotoSize)
                .graphicsLayer { flyPhoto(state) }
                .background(ProfilePhotoGrey),
        ) {
            if (photo != null) {
                AsyncImage(
                    model = photo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { state.flyingPhotoReady = true },
                    onError = { state.flyingPhotoReady = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = name,
            style = nameStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { state.flyingNameLayout = it },
            modifier = Modifier
                .widthIn(max = nameMaxWidth)
                .graphicsLayer {
                    flyText(state, state.name.value, state.card.name, state.card.nameLayout, state.target.name, state.target.nameLayout, state.flyingNameLayout, leadX = true)
                },
        )
        Text(
            text = profileTag(cardNumber),
            style = ProfileTagStyle,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { state.flyingNumberLayout = it },
            modifier = Modifier.graphicsLayer {
                flyText(state, state.number.value, state.card.number, state.card.numberLayout, state.target.number, state.target.numberLayout, state.flyingNumberLayout, leadX = false)
            },
        )
    }
}

private fun lead(t: Float): Float = 1f - (1f - t).pow(1.35f)

private fun GraphicsLayerScope.flyPhoto(state: ProfileMorphState) {
    val fromPart = state.card.photo
    val toPart = state.target.photo
    val from = state.onCard(fromPart)
    val to = state.onPage(toPart)
    if (from == null || to == null || fromPart == null || toPart == null || size.width <= 0f) {
        alpha = 0f
        return
    }
    val t = state.photo.value
    val width = lerpF(fromPart.size.width * state.pageScale, toPart.size.width.toFloat(), t)
    val scale = width / size.width
    translationX = lerpF(from.x, to.x, t)
    translationY = lerpF(from.y, to.y, lead(t))
    scaleX = scale
    scaleY = scale
    transformOrigin = TransformOrigin(0f, 0f)
    shape = CircleShape
    clip = true
}

private fun GraphicsLayerScope.flyText(
    state: ProfileMorphState,
    t: Float,
    fromPart: LayoutCoordinates?,
    fromLayout: TextLayoutResult?,
    toPart: LayoutCoordinates?,
    toLayout: TextLayoutResult?,
    ownLayout: TextLayoutResult?,
    leadX: Boolean,
) {
    if (fromLayout == null || toLayout == null || ownLayout == null) {
        alpha = 0f
        return
    }
    val from = state.onCard(fromPart, Offset(0f, fromLayout.firstBaseline))
    val to = state.onPage(toPart, Offset(0f, toLayout.firstBaseline))
    val fromSize = fromLayout.layoutInput.style.fontSize
    val toSize = toLayout.layoutInput.style.fontSize
    if (from == null || to == null || !fromSize.isSp || !toSize.isSp) {
        alpha = 0f
        return
    }
    val startScale = fromSize.toPx() * state.pageScale / toSize.toPx()
    val scale = lerpF(startScale, 1f, t)
    translationX = lerpF(from.x, to.x, if (leadX) lead(t) else t)
    translationY = lerpF(from.y, to.y, t) - ownLayout.firstBaseline * scale
    scaleX = scale
    scaleY = scale
    transformOrigin = TransformOrigin(0f, 0f)
}

private fun GraphicsLayerScope.dissolveCardNumber(
    state: ProfileMorphState,
    fromPart: LayoutCoordinates?,
    fromLayout: TextLayoutResult?,
    ownLayout: TextLayoutResult?,
) {
    if (fromLayout == null || ownLayout == null) {
        alpha = 0f
        return
    }
    val from = state.onCard(fromPart, Offset(0f, fromLayout.firstBaseline))
    val fromSize = fromLayout.layoutInput.style.fontSize
    val ownSize = ownLayout.layoutInput.style.fontSize
    if (from == null || !fromSize.isSp || !ownSize.isSp) {
        alpha = 0f
        return
    }
    val t = state.number.value
    val scale = fromSize.toPx() * state.pageScale / ownSize.toPx()
    translationX = from.x
    translationY = from.y - ownLayout.firstBaseline * scale - t * 18f * density
    scaleX = scale
    scaleY = scale
    transformOrigin = TransformOrigin(0f, 0f)
    alpha = (1f - t * 2.4f).coerceIn(0f, 1f)
}
