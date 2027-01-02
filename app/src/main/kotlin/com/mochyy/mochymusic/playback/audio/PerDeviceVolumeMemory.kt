// PerDeviceVolumeMemory.kt
// Remembers the last STREAM_MUSIC volume per audio output device and safely restores it on route changes.

package com.mochyy.mochymusic.playback.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

class PerDeviceVolumeMemory(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var enabled: Boolean = false
        set(value) {
            val wasEnabled = field
            field = value
            if (!wasEnabled && value) {
                seedCurrentIfMissing()
            } else if (!value) {
                cancelPendingRestore()
            }
        }

    @Volatile
    private var currentKey: String? = null

    @Volatile
    private var routeSettleUntilMs: Long = 0L

    @Volatile
    private var suppressSaveUntilMs: Long = 0L

    private var receiverRegistered = false
    private var pendingRestore: Runnable? = null

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != VOLUME_CHANGED_ACTION) return
            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                onVolumeChanged()
            }
        }
    }

    fun start() {
        if (receiverRegistered) return
        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        runCatching {
            ContextCompat.registerReceiver(appContext, volumeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    fun release() {
        cancelPendingRestore()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(volumeReceiver) }
            receiverRegistered = false
        }
    }

    fun onVolumeChanged() {
        if (!enabled) return
        val key = currentKey ?: return
        val am = audioManager ?: return
        if (am.mode != AudioManager.MODE_NORMAL) return
        val now = SystemClock.elapsedRealtime()
        if (now < suppressSaveUntilMs || now < routeSettleUntilMs) return
        saveCurrentFor(key, am)
    }

    fun onRouteChanged(active: AudioOutputs.Device?) {
        val newKey = active?.let(::keyOf) ?: return
        if (newKey == currentKey) return
        currentKey = newKey
        routeSettleUntilMs = SystemClock.elapsedRealtime() + ROUTE_SETTLE_MS
        cancelPendingRestore()
        if (!enabled) return

        val saved = if (prefs.contains(newKey)) prefs.getFloat(newKey, -1f).takeIf { it in 0f..1f } else null
            ?: return
        val task = Runnable {
            pendingRestore = null
            if (!enabled || currentKey != newKey) return@Runnable
            val am = audioManager ?: return@Runnable
            if (am.mode != AudioManager.MODE_NORMAL) return@Runnable
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val target = (saved * max).roundToInt().coerceIn(0, max)
            if (target != current) {
                suppressSaveUntilMs = SystemClock.elapsedRealtime() + SUPPRESS_AFTER_RESTORE_MS
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
            }
        }
        pendingRestore = task
        mainHandler.postDelayed(task, RESTORE_DELAY_MS)
    }

    private fun seedCurrentIfMissing() {
        val key = currentKey ?: return
        if (prefs.contains(key)) return
        val am = audioManager ?: return
        if (am.mode != AudioManager.MODE_NORMAL) return
        saveCurrentFor(key, am)
    }

    private fun saveCurrentFor(key: String, am: AudioManager) {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val fraction = (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max).coerceIn(0f, 1f)
        prefs.edit().putFloat(key, fraction).apply()
    }

    private fun cancelPendingRestore() {
        pendingRestore?.let { mainHandler.removeCallbacks(it) }
        pendingRestore = null
    }

    private fun keyOf(device: AudioOutputs.Device): String = when (device.kind) {
        AudioOutputs.Kind.PHONE -> "phone:speaker"
        AudioOutputs.Kind.WIRED -> "wired:headset"
        AudioOutputs.Kind.BLUETOOTH -> "bt:" + device.name.trim().lowercase().ifEmpty { "default" }
        AudioOutputs.Kind.USB -> "usb:" + device.name.trim().lowercase().ifEmpty { "default" }
        AudioOutputs.Kind.HDMI -> "hdmi:" + device.name.trim().lowercase().ifEmpty { "default" }
    }

    companion object {
        private const val PREFS_NAME = "verse_per_device_volume"
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val RESTORE_DELAY_MS = 450L
        private const val ROUTE_SETTLE_MS = 1_200L
        private const val SUPPRESS_AFTER_RESTORE_MS = 900L
    }
}
