// MochySettingsScreen.kt

package com.mochyy.mochymusic.ui.screens.settings

import com.mochyy.mochymusic.modules.browser.ModuleFeed
import com.mochyy.mochymusic.modules.skin.SettingsFront
import com.mochyy.mochymusic.ui.component.LookSettingsArrow
import com.mochyy.mochymusic.ui.component.LookSettingsCard
import com.mochyy.mochymusic.ui.component.LookSettingsRow
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute
import com.mochyy.mochymusic.ui.component.navigateToTab
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.ui.screens.devices.showDeviceIntegration
import com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationsRoute
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.SettingsGridViewKey
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.SettingsHighlight
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.screens.search.SearchAvatar
import com.mochyy.mochymusic.ui.screens.search.SearchField
import com.mochyy.mochymusic.ui.screens.search.SearchGlassTopBar
import com.mochyy.mochymusic.ui.screens.search.rememberCollapseProgress
import com.mochyy.mochymusic.ui.screens.search.searchTopBarHeight
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.utils.rememberPreference

// wait for an actual search before loading the catalog, then resolve the labels off the keyboard frame
@Composable
internal fun rememberSettingsSearch(query: String): List<SettingsEntry> {
    if (query.isBlank()) return emptyList()
    val context = LocalContext.current
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    return androidx.compose.runtime.produceState<List<SettingsEntry>>(emptyList(), context, locale, query) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { searchSettings(context, query) }
    }.value
}

internal val BubbleColor = Color(0xFF1C1C1E)
private val SelectedBubbleColor = Color(0xFF3A3A3E)

// the header holds the mochy mark with the big "Settings" under it, taller than search's title-only header
private val SettingsTitleBlockHeight = 88.dp
private val SettingsMarkSize = 32.dp
private val LookTitleBlockHeight = 48.dp
internal val IconBgColor = Color(0xFF333338)
private val SearchResultShape by squarable { RoundedCornerShape(20.dp) }
private val CategoryBubbleShape by squarable { RoundedCornerShape(22.dp) }

@Composable
fun MochySettingsScreen(navController: NavController, pane: SettingsPane? = null) {
    val focusManager = LocalFocusManager.current
    val sheets = com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState.current
    val devices = com.mochyy.mochymusic.ui.screens.devices.rememberDevicesLink()
    // on a wide screen the list stays put and its pages open beside it; device integration is a sheet over either
    val open: (String) -> Unit = remember(navController, pane, sheets, devices) {
        { route ->
            SettingsGridTransition.clearPending()
            when {
                route == com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute -> sheets.showDeviceIntegration(devices)
                pane != null -> navController.openSettingsPage(route)
                else -> navController.navigate(route)
            }
        }
    }
    val openFromGridCard: (String) -> Unit = remember(navController, pane, sheets, devices) {
        { route ->
            when {
                route == com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute -> {
                    SettingsGridTransition.clearPending()
                    sheets.showDeviceIntegration(devices)
                }
                pane != null -> {
                    SettingsGridTransition.clearPending()
                    navController.openSettingsPage(route)
                }
                else -> {
                    SettingsGridTransition.arm(route)
                    navController.navigate(route)
                }
            }
        }
    }
    val selected = pane?.selectedRoute
    val listState = rememberLazyListState()
    val glassState = remember { GlassState() }
    val obscured = com.mochyy.mochymusic.LocalAppContentObscured.current

    val (profilePicUri) = rememberPreference(ProfilePicUriKey, "")
    val (gridPicked, setGridView) = rememberPreference(SettingsGridViewKey, true)
    // a look can settle on one of the two, and the switch at the foot of the page goes away
    val front = LookControls.settings?.front ?: SettingsFront.Keep
    val isGridView = if (front == SettingsFront.Keep) gridPicked else front == SettingsFront.Grid

    var query by remember { mutableStateOf(TextFieldValue()) }
    var isSearchFocused by remember { mutableStateOf(false) }

    val isSearching = isSearchFocused || query.text.isNotBlank()

    BackHandler(enabled = isSearching) {
        query = TextFieldValue()
        isSearchFocused = false
        focusManager.clearFocus()
    }

    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(context) { refreshPlaybackBatteryStatus(context) }
    // keep phone link dormant when nothing is paired so opening settings never spins up its server
    val linkLive by com.mochyy.mochymusic.link.phone.PhoneLinkHost.instantiated.collectAsState()
    val linkActive = remember(context, linkLive) {
        linkLive || com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(context)
    }
    val steeredDevice by remember(linkActive, devices) {
        if (linkActive) devices.remote.target else kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsState()
    val steeredSections = steeredDevice?.let { com.mochyy.mochymusic.ui.screens.devices.rememberSteeredSections(it) } ?: emptyList()
    // picked off the main thread so opening settings never stalls on system ipc
    val recommendations = rememberRecommendations(context)
    val results = if (steeredDevice == null) rememberSettingsSearch(query.text) else emptyList()
    val steeredResults = remember(query.text, steeredSections, steeredDevice) {
        val q = query.text.trim()
        if (steeredDevice == null || q.isEmpty()) emptyList()
        else steeredSections.flatMap { section ->
            section.items
                .filter { it.title.contains(q, ignoreCase = true) || section.title.contains(q, ignoreCase = true) }
                .map { section to it }
        }
    }

    // hold the state handle so collapsing the header never recomposes the settings list
    val collapseProgress = rememberCollapseProgress(listState)

    // keep the fade handle deferred to graphics layers so tapping search skips full page recomposition
    val contentAlpha = animateFloatAsState(
        targetValue = if (isSearching) 0f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "contentAlpha"
    )
    // flips only at the ends of the fade, so the page isn't recomposed on every frame of it
    val showContent by remember { derivedStateOf { contentAlpha.value > 0.001f } }

    val customBg = ActiveSkin.appBackground?.let { bg ->
        bg.background.screens.isEmpty() || "mochy_settings" in bg.background.screens || "settings" in bg.background.screens
    } == true

    // a look's settings drop the mochy mark, so the header is only as tall as the title
    val look = LookControls.settings
    val titleBlockHeight = if (look == null) SettingsTitleBlockHeight else LookTitleBlockHeight
    val topSpacerHeight = searchTopBarHeight(titleBlockHeight = titleBlockHeight)
    val bottomInset = com.mochyy.mochymusic.LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val bottomPadding = bottomInset.calculateBottomPadding()
    val bottomSpacerHeight = if (isSearching) {
        maxOf(340.dp, bottomPadding + 160.dp)
    } else {
        bottomPadding + 128.dp
    }

    val sharedScope = com.mochyy.mochymusic.ui.component.LocalSharedTransitionScope.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (customBg) Color.Transparent else Color.Black),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassRoot(glassState, isActive = { collapseProgress.value > 0f && !obscured.value && sharedScope?.isTransitionActive != true }),
        ) {
            val contentItemModifier = Modifier.graphicsLayer { alpha = contentAlpha.value }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "top_spacer") {
                    Spacer(modifier = Modifier.height(topSpacerHeight))
                }

                if (query.text.isNotBlank()) {
                    if (steeredDevice != null) {
                        if (steeredResults.isEmpty()) {
                            item(key = "steered_empty") {
                                Text(
                                    text = stringResource(R.string.settings_nothing_matches, query.text),
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    color = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                                )
                            }
                        } else {
                            items(
                                items = steeredResults,
                                key = { (section, item) -> "steered_${section.id}_${item.key}" },
                            ) { (section, item) ->
                                Box(
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = tween(160, easing = FastOutSlowInEasing),
                                            fadeOutSpec = tween(120, easing = FastOutSlowInEasing),
                                        )
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 5.dp)
                                        .clip(SearchResultShape)
                                        .background(BubbleColor)
                                        .clickable {
                                            SettingsHighlight.pending = item.key
                                            open(com.mochyy.mochymusic.ui.screens.devices.steeredSettingsRoute(section.id))
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(IconBgColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(section.iconRes),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(11.dp))
                                        Column {
                                            Text(
                                                text = item.title,
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp,
                                                color = Color.White
                                            )
                                            Text(
                                                text = section.title,
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.55f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (results.isEmpty()) {
                        item(key = "search_empty") {
                            Text(
                                text = stringResource(R.string.settings_nothing_matches, query.text),
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                            )
                        }
                    } else {
                        items(
                            items = results,
                            key = { entry -> "res_${entry.route}_${entry.highlightKey}_${entry.title}" },
                        ) { entry ->
                            Box(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = tween(160, easing = FastOutSlowInEasing),
                                        fadeOutSpec = tween(120, easing = FastOutSlowInEasing),
                                    )
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 5.dp)
                                    .clip(SearchResultShape)
                                    .background(BubbleColor)
                                    .clickable {
                                        SettingsHighlight.pending = entry.highlightKey
                                        open(entry.route)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(IconBgColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.settings),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(11.dp))
                                    Column {
                                        Text(
                                            text = (entry.titleRes ?: LocalizedSettingsTitles[entry.title])?.let { stringResource(it) } ?: entry.title,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = (entry.pageRes ?: LocalizedSettingsPages[entry.page])?.let { stringResource(it) } ?: entry.page,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showContent) {
                    val steered = steeredDevice
                    if (steered != null) {
                        item(key = "steered_categories") {
                            Column(modifier = contentItemModifier.fillMaxWidth()) {
                                SteeringNote(devices)
                                com.mochyy.mochymusic.ui.screens.devices.SteeredSettingsCategories(
                                    sections = steeredSections,
                                    selected = selected,
                                    open = open,
                                    onStop = devices.remote::stop,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    } else if (look != null) {
                        item(key = "look_front") { LookSettingsFront(look, open, contentItemModifier) }
                    } else {
                        item(key = "verse_quick_controls") {
                            VerseSettingsQuickControls(
                                modifier = contentItemModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            )
                        }
                        item(key = "verse_recommendations") {
                            Column(modifier = contentItemModifier.fillMaxWidth()) {
                                if (recommendations.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    RecommendedCard(recommendations = recommendations, open = open)
                                }
                                if (ModuleFeed.FeedUrl.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    ModuleStoreCard(
                                        onClick = { open(ModuleBrowserRoute) },
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                }
                            }
                        }
                        item(key = "verse_grouped_categories") {
                            VerseGroupedSettingsContent(
                                selected = selected,
                                open = open,
                                modifier = contentItemModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(bottomSpacerHeight))
                }
            }
        }

        // top bar, the mochy mark and settings title slide away on scroll with a progressive glass blur behind the gradient like library and search while the search field glides up to sit beside the profile avatar
        SearchGlassTopBar(
            glassState = glassState,
            progressProvider = { collapseProgress.value },
            pureBlack = true,
            title = stringResource(R.string.settings),
            titleBlockHeight = titleBlockHeight,
            titleContent = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (look == null) Icon(
                        painter = painterResource(R.drawable.ic_mochy_mark),
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color.White,
                        modifier = Modifier.size(SettingsMarkSize),
                    )
                    Text(
                        text = stringResource(R.string.settings),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            },
            trailing = {
                // at rest it sits beside the mark like the design, and drops to the search field's middle as the header folds
                SearchAvatar(
                    modifier = Modifier.graphicsLayer {
                        val lift = if (look == null) (SettingsTitleBlockHeight / 2 - SettingsMarkSize / 2).toPx() else 0f
                        translationY = -(1f - collapseProgress.value) * lift
                    },
                    imageUrl = profilePicUri.ifBlank { null },
                    onClick = {
                        // back to the profile page these were opened from, not a second copy of it on top
                        if (!navController.popBackStack("settings", inclusive = false)) navController.navigateToTab("settings")
                    },
                )
            },
        ) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                onSearch = {},
                placeholder = stringResource(R.string.settings_search_placeholder),
                focused = isSearchFocused,
                onFocusChanged = { isSearchFocused = it },
                trailing = if (query.text.isNotEmpty()) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.settings_clear_search),
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { query = TextFieldValue() },
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
internal fun CategoryBubble(
    title: String,
    iconRes: Int,
    onClick: () -> Unit,
    // lit while its page is open beside the list on a wide screen
    selected: Boolean = false,
) {
    LookControls.settings?.let { look ->
        LookSettingsCard(look) {
            val item = SettingsItem(icon = painterResource(iconRes), title = { Text(title) }, onClick = onClick, trailingContent = { LookSettingsArrow(look) })
            LookSettingsRow(look, item, line = false, place = iconRes)
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(CategoryBubbleShape)
            .background(if (selected) SelectedBubbleColor else BubbleColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(IconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = Color.White,
            )
        }
    }
}

// while this phone steers a device, the settings here win there too, so a line up top says so
@Composable
private fun SteeringNote(link: com.mochyy.mochymusic.ui.screens.devices.DevicesLink) {
    val context = LocalContext.current
    val linkLive by com.mochyy.mochymusic.link.phone.PhoneLinkHost.instantiated.collectAsState()
    val linkActive = remember(context, linkLive) {
        linkLive || com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(context)
    }
    if (!linkActive) return
    val target by link.remote.target.collectAsState()
    val steered = target ?: return
    Text(
        stringResource(R.string.remote_settings_follow, steered.name),
        fontFamily = InterFontFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp),
    )
}

private val VerseSettingsCardBg = Color(0xFF141417)
private val VerseSettingsCardBorder = Color.White.copy(alpha = 0.06f)
private val VerseSettingsDivider = Color.White.copy(alpha = 0.07f)
private val VerseSettingsCardShape by squarable { RoundedCornerShape(22.dp) }

private data class VerseSettingRowSpec(
    val route: String,
    val titleRes: Int,
    val subtitleRes: Int,
    val iconRes: Int,
    val iconTint: Color,
)

@Composable
private fun VerseSettingsQuickControls(modifier: Modifier = Modifier) {
    val (offlineOn, setOfflineOn) = rememberPreference(com.mochyy.mochymusic.constants.OfflineModeKey, false)
    val (smartQueueOn, setSmartQueueOn) = rememberPreference(com.mochyy.mochymusic.constants.VerseSmartQueueKey, true)
    val (autoExportOn, setAutoExportOn) = rememberPreference(
        com.mochyy.mochymusic.constants.AutoExportDownloadsKey,
        com.mochyy.mochymusic.constants.AutoExportDownloadsDefault,
    )
    val (rotateOn, setRotateOn) = rememberPreference(com.mochyy.mochymusic.constants.RotateProvidersKey, true)
    val haptics = com.mochyy.mochymusic.ui.component.LocalMochyHaptics.current

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.verse_settings_quick_controls),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em),
            color = Color.White.copy(alpha = 0.48f),
            modifier = Modifier.padding(start = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(VerseSettingsCardShape)
                .background(VerseSettingsCardBg)
                .border(0.75.dp, VerseSettingsCardBorder, VerseSettingsCardShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerseQuickPillToggle(
                    iconRes = R.drawable.offline,
                    label = stringResource(R.string.verse_settings_qc_offline),
                    checked = offlineOn,
                    activeColor = Color(0xFFF59E0B),
                    onClick = {
                        haptics.play(if (!offlineOn) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF)
                        setOfflineOn(!offlineOn)
                    },
                    modifier = Modifier.weight(1f),
                )
                VerseQuickPillToggle(
                    iconRes = R.drawable.sparks,
                    label = stringResource(R.string.verse_settings_qc_smart_queue),
                    checked = smartQueueOn,
                    activeColor = Color(0xFF38BDF8),
                    onClick = {
                        haptics.play(if (!smartQueueOn) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF)
                        setSmartQueueOn(!smartQueueOn)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerseQuickPillToggle(
                    iconRes = R.drawable.download,
                    label = stringResource(R.string.verse_settings_qc_auto_export),
                    checked = autoExportOn,
                    activeColor = Color(0xFF34D399),
                    onClick = {
                        haptics.play(if (!autoExportOn) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF)
                        setAutoExportOn(!autoExportOn)
                    },
                    modifier = Modifier.weight(1f),
                )
                VerseQuickPillToggle(
                    iconRes = R.drawable.sync,
                    label = stringResource(R.string.verse_settings_qc_rotate),
                    checked = rotateOn,
                    activeColor = Color(0xFFA78BFA),
                    onClick = {
                        haptics.play(if (!rotateOn) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF)
                        setRotateOn(!rotateOn)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun VerseQuickPillToggle(
    iconRes: Int,
    label: String,
    checked: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (checked) activeColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f)
    val border = if (checked) activeColor.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.06f)
    val content = if (checked) activeColor else Color.White.copy(alpha = 0.72f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = if (checked) Color.White else Color.White.copy(alpha = 0.80f),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (checked) activeColor else Color.White.copy(alpha = 0.22f)),
        )
    }
}

@Composable
private fun VerseGroupedSettingsContent(
    selected: String?,
    open: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val soundRows = remember {
        listOf(
            VerseSettingRowSpec("audio_quality", R.string.lab_audio_quality, R.string.verse_settings_sub_audio_quality, R.drawable.graphic_eq, Color(0xFF38BDF8)),
            VerseSettingRowSpec("audio_lab", R.string.settings_audio_lab_category, R.string.verse_settings_sub_audio_lab, R.drawable.equalizer, Color(0xFFA78BFA)),
            VerseSettingRowSpec(PlaybackSettingsRoute, R.string.settings_playback_category, R.string.verse_settings_sub_playback, R.drawable.play, Color(0xFF34D399)),
        )
    }
    val lookRows = remember {
        listOf(
            VerseSettingRowSpec("customisation_settings", R.string.settings_customisation_category, R.string.verse_settings_sub_customisation, R.drawable.palette, Color(0xFFF472B6)),
            VerseSettingRowSpec(NowPlayingSettingsRoute, R.string.settings_now_playing, R.string.verse_settings_sub_now_playing, R.drawable.lyrics, Color(0xFFFB923C)),
        )
    }
    val systemRows = remember {
        listOf(
            VerseSettingRowSpec("storage_settings", R.string.storage, R.string.verse_settings_sub_storage, R.drawable.storage, Color(0xFF2DD4BF)),
            VerseSettingRowSpec("general_settings", R.string.settings_app_behaviour, R.string.verse_settings_sub_behaviour, R.drawable.settings, Color(0xFF94A3B8)),
            VerseSettingRowSpec(SecuritySettingsRoute, R.string.security_settings, R.string.verse_settings_sub_security, R.drawable.security, Color(0xFFF87171)),
        )
    }
    val extensionRows = remember {
        listOf(
            VerseSettingRowSpec("modules", R.string.settings_modules_category, R.string.verse_settings_sub_modules, R.drawable.library_add, Color(0xFF60A5FA)),
            VerseSettingRowSpec(com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerRoute, R.string.app_nodes, R.string.verse_settings_sub_nodes, R.drawable.network_node, Color(0xFFC084FC)),
            VerseSettingRowSpec(IntegrationsRoute, R.string.integrations, R.string.verse_settings_sub_integrations, R.drawable.integration, Color(0xFFFBBF24)),
            VerseSettingRowSpec(com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute, R.string.devices_title, R.string.verse_settings_sub_devices, R.drawable.cast_connected, Color(0xFF94A3B8)),
        )
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(0.dp))
        VerseSettingsGroup(R.string.verse_settings_group_sound, soundRows, selected, open)
        VerseSettingsGroup(R.string.verse_settings_group_look, lookRows, selected, open)
        VerseSettingsGroup(R.string.verse_settings_group_system, systemRows, selected, open)
        VerseSettingsGroup(R.string.verse_settings_group_extensions, extensionRows, selected, open)
        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleSettingsPages(open = open, selected = selected)
    }
}

@Composable
private fun VerseSettingsGroup(
    titleRes: Int,
    rows: List<VerseSettingRowSpec>,
    selected: String?,
    open: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(titleRes),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em),
            color = Color.White.copy(alpha = 0.48f),
            modifier = Modifier.padding(start = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(VerseSettingsCardShape)
                .background(VerseSettingsCardBg)
                .border(0.75.dp, VerseSettingsCardBorder, VerseSettingsCardShape),
        ) {
            rows.forEachIndexed { idx, row ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = VerseSettingsDivider,
                        thickness = 0.6.dp,
                        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                    )
                }
                val isSelected = selected == row.route
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                        .clickable { open(row.route) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(row.iconTint.copy(alpha = 0.14f)),
                    ) {
                        Icon(
                            painter = painterResource(row.iconRes),
                            contentDescription = null,
                            tint = row.iconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(row.titleRes),
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = Color.White,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(row.subtitleRes),
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.50f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.30f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
