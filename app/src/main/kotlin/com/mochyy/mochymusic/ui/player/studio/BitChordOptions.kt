package com.mochyy.mochymusic.ui.player.studio

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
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
import com.mochyy.mochymusic.ui.player.customize.CoverOption
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

// Studio Editor sheet for the BitChord player style
@Composable
internal fun ColumnScope.BitChordOptions() {
    var coverMode by rememberEnumPreference(BitChordCoverModeKey, BitChordCoverMode.FULL_BLEED)
    var handleStyle by rememberEnumPreference(BitChordHandleStyleKey, BitChordHandleStyle.HIDDEN)
    var backdropMode by rememberEnumPreference(BitChordBackdropModeKey, BitChordBackdropMode.ARTWORK_MESH)
    var lyricLines by rememberEnumPreference(BitChordLyricLinesKey, BitChordLyricLines.TWO_LINES)
    var likeIcon by rememberEnumPreference(BitChordLikeIconKey, BitChordLikeIcon.STAR)
    var badgeStyle by rememberEnumPreference(BitChordBadgeStyleKey, BitChordBadgeStyle.APPLE)
    var swipeUpAction by rememberEnumPreference(BitChordSwipeUpActionKey, BitChordSwipeUpAction.LYRICS)
    var doubleTapAction by rememberEnumPreference(BitChordDoubleTapActionKey, BitChordDoubleTapAction.LIKE)
    var vibrantChrome by rememberPreference(BitChordVibrantChromeKey, defaultValue = true)
    val oledPresetOn = backdropMode == BitChordBackdropMode.PURE_BLACK && !vibrantChrome

    OptionSheet(title = stringResource(R.string.ps_bitchord_title)) {
        OptionRow(
            selected = oledPresetOn,
            onClick = {
                if (oledPresetOn) {
                    backdropMode = BitChordBackdropMode.ARTWORK_MESH
                    vibrantChrome = true
                } else {
                    backdropMode = BitChordBackdropMode.PURE_BLACK
                    vibrantChrome = false
                }
            },
            compact = true,
        ) {
            TwoLines(
                stringResource(R.string.ps_bitchord_oled_preset),
                stringResource(R.string.ps_bitchord_oled_preset_desc),
            )
        }
        BitChordCoverMode.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = coverMode == option,
                onClick = { coverMode = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_cover_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        BitChordHandleStyle.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = handleStyle == option,
                onClick = { handleStyle = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_handle_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        BitChordBackdropMode.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = backdropMode == option,
                onClick = { backdropMode = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_bg_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        BitChordLyricLines.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = lyricLines == option,
                onClick = { lyricLines = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_lyrics_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        BitChordLikeIcon.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = likeIcon == option,
                onClick = { likeIcon = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_like_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        BitChordSwipeUpAction.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = swipeUpAction == option,
                onClick = { swipeUpAction = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_swipe_up_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        BitChordDoubleTapAction.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = doubleTapAction == option,
                onClick = { doubleTapAction = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_dtap_caption) else null,
                compact = true,
            ) {
                TwoLines(stringResource(option.titleRes), stringResource(option.descRes))
            }
        }
        SwitchRow(
            CoverOption.Switch(
                title = stringResource(R.string.ps_bitchord_vibrant),
                description = stringResource(R.string.ps_bitchord_vibrant_desc),
                icon = R.drawable.palette,
                key = BitChordVibrantChromeKey,
                default = true,
            ),
        )
        SwitchRow(
            CoverOption.Switch(
                title = stringResource(R.string.ps_bitchord_volume),
                description = stringResource(R.string.ps_bitchord_volume_desc),
                icon = R.drawable.volume_up,
                key = BitChordShowVolumeBarKey,
                default = false,
            ),
        )
        SwitchRow(
            CoverOption.Switch(
                title = stringResource(R.string.ps_bitchord_badge),
                description = stringResource(R.string.ps_bitchord_badge_desc),
                icon = R.drawable.graphic_eq,
                key = BitChordShowQualityBadgeKey,
                default = true,
            ),
        )
        BitChordBadgeStyle.entries.forEachIndexed { index, option ->
            OptionRow(
                selected = badgeStyle == option,
                onClick = { badgeStyle = option },
                caption = if (index == 0) stringResource(R.string.ps_bitchord_badge_style) else null,
                compact = true,
            ) {
                TwoLines(
                    stringResource(
                        if (option == BitChordBadgeStyle.APPLE) R.string.ps_bitchord_badge_style_apple
                        else R.string.ps_bitchord_badge_style_technical,
                    ),
                    stringResource(R.string.ps_bitchord_badge_style_desc),
                )
            }
        }
        SwitchRow(
            CoverOption.Switch(
                title = stringResource(R.string.ps_bitchord_output),
                description = stringResource(R.string.ps_bitchord_output_desc),
                icon = R.drawable.speaker_apple,
                key = BitChordShowOutputNameKey,
                default = true,
            ),
        )
        SwitchRow(
            CoverOption.Switch(
                title = stringResource(R.string.ps_bitchord_total_time),
                description = stringResource(R.string.ps_bitchord_total_time_desc),
                icon = R.drawable.timer,
                key = BitChordShowTotalDurationKey,
                default = false,
            ),
        )
    }
}

private val BitChordCoverMode.titleRes: Int
    get() = when (this) {
        BitChordCoverMode.FULL_BLEED -> R.string.ps_bitchord_cover_fullbleed
        BitChordCoverMode.FULL_BLEED_SQUARE -> R.string.ps_bitchord_cover_fullbleed_square
        BitChordCoverMode.ROUNDED_CARD -> R.string.ps_bitchord_cover_card
    }

private val BitChordCoverMode.descRes: Int
    get() = when (this) {
        BitChordCoverMode.FULL_BLEED -> R.string.ps_bitchord_cover_fullbleed_desc
        BitChordCoverMode.FULL_BLEED_SQUARE -> R.string.ps_bitchord_cover_fullbleed_square_desc
        BitChordCoverMode.ROUNDED_CARD -> R.string.ps_bitchord_cover_card_desc
    }

private val BitChordBackdropMode.titleRes: Int
    get() = when (this) {
        BitChordBackdropMode.ARTWORK_MESH -> R.string.ps_bitchord_bg_mesh
        BitChordBackdropMode.BLURRED_COVER -> R.string.ps_bitchord_bg_blur
        BitChordBackdropMode.PURE_BLACK -> R.string.ps_bitchord_bg_black
    }

private val BitChordBackdropMode.descRes: Int
    get() = when (this) {
        BitChordBackdropMode.ARTWORK_MESH -> R.string.ps_bitchord_bg_mesh_desc
        BitChordBackdropMode.BLURRED_COVER -> R.string.ps_bitchord_bg_blur_desc
        BitChordBackdropMode.PURE_BLACK -> R.string.ps_bitchord_bg_black_desc
    }

private val BitChordLyricLines.titleRes: Int
    get() = when (this) {
        BitChordLyricLines.TWO_LINES -> R.string.ps_bitchord_lyrics_two
        BitChordLyricLines.ONE_LINE -> R.string.ps_bitchord_lyrics_one
        BitChordLyricLines.OFF -> R.string.ps_bitchord_lyrics_off
    }

private val BitChordLyricLines.descRes: Int
    get() = when (this) {
        BitChordLyricLines.TWO_LINES -> R.string.ps_bitchord_lyrics_two_desc
        BitChordLyricLines.ONE_LINE -> R.string.ps_bitchord_lyrics_one_desc
        BitChordLyricLines.OFF -> R.string.ps_bitchord_lyrics_off_desc
    }

private val BitChordLikeIcon.titleRes: Int
    get() = when (this) {
        BitChordLikeIcon.STAR -> R.string.ps_bitchord_like_star
        BitChordLikeIcon.HEART -> R.string.ps_bitchord_like_heart
    }

private val BitChordLikeIcon.descRes: Int
    get() = when (this) {
        BitChordLikeIcon.STAR -> R.string.ps_bitchord_like_star_desc
        BitChordLikeIcon.HEART -> R.string.ps_bitchord_like_heart_desc
    }

private val BitChordSwipeUpAction.titleRes: Int
    get() = when (this) {
        BitChordSwipeUpAction.LYRICS -> R.string.ps_bitchord_swipe_up_lyrics
        BitChordSwipeUpAction.QUEUE -> R.string.ps_bitchord_swipe_up_queue
        BitChordSwipeUpAction.STREAM_INFO -> R.string.ps_bitchord_swipe_up_stream
        BitChordSwipeUpAction.OFF -> R.string.ps_bitchord_swipe_up_off
    }

private val BitChordSwipeUpAction.descRes: Int
    get() = when (this) {
        BitChordSwipeUpAction.LYRICS -> R.string.ps_bitchord_swipe_up_lyrics_desc
        BitChordSwipeUpAction.QUEUE -> R.string.ps_bitchord_swipe_up_queue_desc
        BitChordSwipeUpAction.STREAM_INFO -> R.string.ps_bitchord_swipe_up_stream_desc
        BitChordSwipeUpAction.OFF -> R.string.ps_bitchord_swipe_up_off_desc
    }

private val BitChordDoubleTapAction.titleRes: Int
    get() = when (this) {
        BitChordDoubleTapAction.LIKE -> R.string.ps_bitchord_dtap_like
        BitChordDoubleTapAction.PLAY_PAUSE -> R.string.ps_bitchord_dtap_play
        BitChordDoubleTapAction.OFF -> R.string.ps_bitchord_dtap_off
    }

private val BitChordDoubleTapAction.descRes: Int
    get() = when (this) {
        BitChordDoubleTapAction.LIKE -> R.string.ps_bitchord_dtap_like_desc
        BitChordDoubleTapAction.PLAY_PAUSE -> R.string.ps_bitchord_dtap_play_desc
        BitChordDoubleTapAction.OFF -> R.string.ps_bitchord_dtap_off_desc
    }

private val BitChordHandleStyle.titleRes: Int
    get() = when (this) {
        BitChordHandleStyle.COMPACT -> R.string.ps_bitchord_handle_compact
        BitChordHandleStyle.HIDDEN -> R.string.ps_bitchord_handle_hidden
        BitChordHandleStyle.CLASSIC -> R.string.ps_bitchord_handle_classic
    }

private val BitChordHandleStyle.descRes: Int
    get() = when (this) {
        BitChordHandleStyle.COMPACT -> R.string.ps_bitchord_handle_compact_desc
        BitChordHandleStyle.HIDDEN -> R.string.ps_bitchord_handle_hidden_desc
        BitChordHandleStyle.CLASSIC -> R.string.ps_bitchord_handle_classic_desc
    }
