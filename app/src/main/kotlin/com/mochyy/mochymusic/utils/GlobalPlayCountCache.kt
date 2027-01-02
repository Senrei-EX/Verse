package com.mochyy.mochymusic.utils

import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.backend.CatalogBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class PersonalListeningSummary(
    val plays: Int = 0,
    val timeListenedMs: Long = 0L,
)

/**
 * In-memory session cache for YouTube Music global view counts fetched lazily via [CatalogBackend.getMediaInfo].
 * Stores positive counts for valid responses and `-1` for unavailable responses so the same track is not retried
 * repeatedly within one app session.
 */
object GlobalPlayCountCache {
    private const val UNAVAILABLE = -1
    private val cache = ConcurrentHashMap<String, Int>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    suspend fun prefetch(
        videoIds: List<String>,
        maxCount: Int = 12,
        concurrency: Int = 4,
    ) {
        if (CatalogBackend.offline || !CatalogBackend.isAvailable.value) return
        val targets = videoIds
            .asSequence()
            .filter { it.isNotBlank() && !it.startsWith("LOCAL_") && !cache.containsKey(it) }
            .distinct()
            .take(maxCount)
            .toList()
        if (targets.isEmpty()) return

        withContext(Dispatchers.IO) {
            val semaphore = Semaphore(concurrency.coerceAtLeast(1))
            coroutineScope {
                for (id in targets) {
                    if (!inFlight.add(id)) continue
                    launch {
                        try {
                            semaphore.withPermit {
                                val count = withTimeoutOrNull(6_000L) {
                                    CatalogBackend.getMediaInfo(id).getOrNull()?.viewCount?.takeIf { it > 0 }
                                }
                                cache[id] = count ?: UNAVAILABLE
                                if (count != null) {
                                    _counts.value = cache.entries
                                        .mapNotNull { (k, v) -> if (v > 0) k to v else null }
                                        .toMap()
                                }
                            }
                        } finally {
                            inFlight.remove(id)
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactDecimal(value: Double): String {
    val formatted = String.format(Locale.US, "%.1f", value)
    return formatted.removeSuffix(".0")
}

fun formatGlobalPlays(count: Int): String = when {
    count < 1_000 -> "$count plays"
    count < 1_000_000 -> "${formatCompactDecimal(count / 1_000.0)}K plays"
    count < 1_000_000_000 -> "${formatCompactDecimal(count / 1_000_000.0)}M plays"
    else -> "${formatCompactDecimal(count / 1_000_000_000.0)}B plays"
}

fun formatListeningDuration(durationMs: Long): String {
    val totalMinutes = (durationMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        minutes > 0 -> "${minutes}m"
        else -> ""
    }
}
