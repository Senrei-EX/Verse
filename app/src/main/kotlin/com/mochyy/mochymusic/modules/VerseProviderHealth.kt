// VerseProviderHealth.kt
// Lightweight in-memory session tracker for stream provider successes/failures and 1-tap temporary pausing.

package com.mochyy.mochymusic.modules

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object VerseProviderHealth {
    @Immutable
    data class Stat(
        val successes: Int = 0,
        val failures: Int = 0,
        val lastLabel: String? = null,
    )

    private val _stats = MutableStateFlow<Map<String, Stat>>(emptyMap())
    val stats: StateFlow<Map<String, Stat>> = _stats.asStateFlow()

    private val _paused = MutableStateFlow<Set<String>>(emptySet())
    val paused: StateFlow<Set<String>> = _paused.asStateFlow()

    fun isSessionPaused(id: String): Boolean = id in _paused.value

    fun toggleSessionPause(id: String) {
        _paused.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun record(id: String, success: Boolean, label: String? = null) {
        _stats.update { current ->
            val prev = current[id] ?: Stat()
            val next = if (success) {
                prev.copy(successes = prev.successes + 1, lastLabel = label ?: prev.lastLabel)
            } else {
                prev.copy(failures = prev.failures + 1, lastLabel = label ?: prev.lastLabel)
            }
            current + (id to next)
        }
    }

    fun clearSession() {
        _stats.value = emptyMap()
        _paused.value = emptySet()
    }
}
