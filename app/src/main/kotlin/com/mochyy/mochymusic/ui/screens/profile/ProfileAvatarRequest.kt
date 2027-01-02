// ProfileAvatarRequest.kt
// Builds a battery-safe Coil ImageRequest for profile avatars (capped decode resolution + auto-pause for GIF/WebP animations).

package com.mochyy.mochymusic.ui.screens.profile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.gif.repeatCount
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState

@Composable
fun rememberProfileAvatarModel(
    rawPath: String?,
    sizePx: Int = 256,
): Any? {
    val context = LocalContext.current
    val model = remember(rawPath) { ProfileStore.toCoilModel(rawPath) } ?: return null
    val isAnimated = remember(rawPath) { ProfileStore.isAnimatedPath(rawPath) }
    if (!isAnimated) {
        return remember(context, model, sizePx) {
            ImageRequest.Builder(context)
                .data(model)
                .size(sizePx, sizePx)
                .diskCachePolicy(CachePolicy.ENABLED)
                .diskCacheKey(model)
                .build()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    var powerSave by remember(powerManager) { mutableStateOf(powerManager?.isPowerSaveMode == true) }
    DisposableEffect(context, powerManager) {
        if (powerManager == null) return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                powerSave = powerManager.isPowerSaveMode
            }
        }
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val playerExpanded = LocalPlayerBottomSheetState.current?.isExpanded == true
    val shouldAnimate = isResumed && !powerSave && !playerExpanded

    return remember(context, model, sizePx, shouldAnimate) {
        ImageRequest.Builder(context)
            .data(model)
            .size(sizePx, sizePx)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .diskCacheKey(model)
            .crossfade(false)
            .repeatCount(if (shouldAnimate) -1 else 0)
            .build()
    }
}
