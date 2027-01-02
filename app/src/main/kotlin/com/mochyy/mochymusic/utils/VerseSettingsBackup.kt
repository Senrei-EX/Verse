// VerseSettingsBackup.kt
// Exports and imports Verse-specific preferences (BitChord style, gestures, provider rotation, auto-export, and allow-all HTTPS flags) as JSON.

package com.mochyy.mochymusic.utils

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.AutoExportDownloadsKey
import com.mochyy.mochymusic.constants.AutoExportFolderLayoutKey
import com.mochyy.mochymusic.constants.AutoExportQualityFilterKey
import com.mochyy.mochymusic.constants.LocalMusicSourceEnabledKey
import com.mochyy.mochymusic.constants.LocalMusicSourceQualityKey
import com.mochyy.mochymusic.constants.BitChordBackdropModeKey
import com.mochyy.mochymusic.constants.BitChordCoverModeKey
import com.mochyy.mochymusic.constants.BitChordDoubleTapActionKey
import com.mochyy.mochymusic.constants.BitChordHandleStyleKey
import com.mochyy.mochymusic.constants.BitChordLikeIconKey
import com.mochyy.mochymusic.constants.BitChordLyricLinesKey
import com.mochyy.mochymusic.constants.BitChordShowOutputNameKey
import com.mochyy.mochymusic.constants.BitChordBadgeStyleKey
import com.mochyy.mochymusic.constants.BitChordShowQualityBadgeKey
import com.mochyy.mochymusic.constants.BitChordShowTotalDurationKey
import com.mochyy.mochymusic.constants.BitChordShowVolumeBarKey
import com.mochyy.mochymusic.constants.BitChordSwipeUpActionKey
import com.mochyy.mochymusic.constants.BitChordVibrantChromeKey
import com.mochyy.mochymusic.constants.FastStartUpgradeKey
import com.mochyy.mochymusic.constants.InfiniteQueueKey
import com.mochyy.mochymusic.constants.OfflineModeKey
import com.mochyy.mochymusic.constants.PerDeviceVolumeKey
import com.mochyy.mochymusic.constants.PlayerStyleKey
import com.mochyy.mochymusic.constants.RotateProvidersKey
import com.mochyy.mochymusic.constants.VerseSmartQueueKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

object VerseSettingsBackup {
    data class Result(val count: Int)

    private val boolKeys = listOf(
        BitChordVibrantChromeKey,
        BitChordShowVolumeBarKey,
        BitChordShowQualityBadgeKey,
        BitChordShowOutputNameKey,
        BitChordShowTotalDurationKey,
        AutoExportDownloadsKey,
        RotateProvidersKey,
        FastStartUpgradeKey,
        OfflineModeKey,
        InfiniteQueueKey,
        VerseSmartQueueKey,
        LocalMusicSourceEnabledKey,
        PerDeviceVolumeKey,
    )

    private val stringKeys = listOf(
        PlayerStyleKey,
        BitChordCoverModeKey,
        BitChordBackdropModeKey,
        BitChordLyricLinesKey,
        BitChordLikeIconKey,
        BitChordSwipeUpActionKey,
        BitChordDoubleTapActionKey,
        BitChordHandleStyleKey,
        BitChordBadgeStyleKey,
        AutoExportQualityFilterKey,
        AutoExportFolderLayoutKey,
        LocalMusicSourceQualityKey,
    )

    suspend fun exportToUri(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val dataObj = JSONObject()
        var count = 0

        boolKeys.forEach { key ->
            prefs[key]?.let {
                dataObj.put(key.name, it)
                count++
            }
        }
        stringKeys.forEach { key ->
            prefs[key]?.let {
                dataObj.put(key.name, it)
                count++
            }
        }

        val allowAllObj = JSONObject()
        val domainPrefs = context.getSharedPreferences("provider_domains", Context.MODE_PRIVATE)
        domainPrefs.all.forEach { (k, v) ->
            if (k.startsWith("allow_all:") && v is Boolean) {
                allowAllObj.put(k, v)
                count++
            }
        }

        val root = JSONObject().apply {
            put("version", 1)
            put("app", "Verse")
            put("datastore", dataObj)
            put("allowAllHttps", allowAllObj)
        }

        val stream = context.contentResolver.openOutputStream(uri, "w")
            ?: throw IllegalStateException("Could not open backup output stream")
        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(root.toString(2))
        }
        Result(count)
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open backup input stream")
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val dataObj = root.optJSONObject("datastore") ?: JSONObject()
        val allowAllObj = root.optJSONObject("allowAllHttps") ?: JSONObject()
        var count = 0

        context.dataStore.edit { prefs ->
            boolKeys.forEach { key ->
                if (dataObj.has(key.name) && dataObj.opt(key.name) is Boolean) {
                    prefs[key] = dataObj.getBoolean(key.name)
                    count++
                }
            }
            stringKeys.forEach { key ->
                if (dataObj.has(key.name) && dataObj.opt(key.name) is String) {
                    prefs[key] = dataObj.getString(key.name)
                    count++
                }
            }
        }

        val domainPrefs = context.getSharedPreferences("provider_domains", Context.MODE_PRIVATE)
        val keysIter = allowAllObj.keys()
        domainPrefs.edit {
            while (keysIter.hasNext()) {
                val k = keysIter.next()
                if (k.startsWith("allow_all:") && allowAllObj.opt(k) is Boolean) {
                    putBoolean(k, allowAllObj.getBoolean(k))
                    count++
                }
            }
        }
        Result(count)
    }
}
