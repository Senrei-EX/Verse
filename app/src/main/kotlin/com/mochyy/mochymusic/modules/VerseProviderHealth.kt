// VerseProviderHealth.kt
// Lightweight in-memory session tracker for stream provider successes/failures and 1-tap temporary pausing.

package com.mochyy.mochymusic.modules

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object VerseProviderHealth {
    private const val AutoCooldownFailures = 3
    private const val AutoCooldownMs = 180_000L

    @Immutable
    data class Stat(
        val successes: Int = 0,
        val failures: Int = 0,
        val consecutiveFailures: Int = 0,
        val cooldownUntilMs: Long = 0L,
        val lastLabel: String? = null,
    )

    private val _stats = MutableStateFlow<Map<String, Stat>>(emptyMap())
    val stats: StateFlow<Map<String, Stat>> = _stats.asStateFlow()

    private val _paused = MutableStateFlow<Set<String>>(emptySet())
    val paused: StateFlow<Set<String>> = _paused.asStateFlow()

    fun isSessionPaused(id: String): Boolean = id in _paused.value

    fun isAutoCoolingDown(id: String, now: Long = System.currentTimeMillis()): Boolean =
        (_stats.value[id]?.cooldownUntilMs ?: 0L) > now

    fun cooldownRemainingSec(id: String, now: Long = System.currentTimeMillis()): Int =
        (((_stats.value[id]?.cooldownUntilMs ?: 0L) - now).coerceAtLeast(0L) / 1000L).toInt()

    fun isSkippedForStream(id: String): Boolean =
        isSessionPaused(id) || isAutoCoolingDown(id)

    fun toggleSessionPause(id: String) {
        if (isAutoCoolingDown(id) && !isSessionPaused(id)) {
            // 1-tap wakes a cooling provider immediately instead of manually pausing it
            _stats.update { current ->
                val prev = current[id] ?: return@update current
                current + (id to prev.copy(consecutiveFailures = 0, cooldownUntilMs = 0L))
            }
            return
        }
        _paused.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun record(id: String, success: Boolean, label: String? = null) {
        _stats.update { current ->
            val prev = current[id] ?: Stat()
            val next = if (success) {
                prev.copy(
                    successes = prev.successes + 1,
                    consecutiveFailures = 0,
                    cooldownUntilMs = 0L,
                    lastLabel = label ?: prev.lastLabel,
                )
            } else {
                val nextConsec = prev.consecutiveFailures + 1
                val cooldownUntil = if (id != SourceModules.YouTubeId && nextConsec >= AutoCooldownFailures) {
                    System.currentTimeMillis() + AutoCooldownMs
                } else {
                    prev.cooldownUntilMs
                }
                prev.copy(
                    failures = prev.failures + 1,
                    consecutiveFailures = nextConsec,
                    cooldownUntilMs = cooldownUntil,
                    lastLabel = label ?: prev.lastLabel,
                )
            }
            current + (id to next)
        }
    }

    fun clearSession() {
        _stats.value = emptyMap()
        _paused.value = emptySet()
    }
}
