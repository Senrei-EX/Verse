// VerseSmartQueue.kt
// Session-aware Smart Queue ranking engine: avoids back-to-back artists, suppresses recent/quick-skipped tracks,
// boosts liked and completed artists, and applies across Search, Radio, Mood Chips, and Infinite Queue.

package com.mochyy.mochymusic.playback.queues

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.mochyy.mochymusic.extensions.metadata
import kotlin.random.Random

object VerseSmartQueue {
    @Volatile
    var enabled: Boolean = true

    private const val MAX_RECENT = 80
    private const val MAX_AFFINITY = 6
    private const val MAX_SKIP_SCORE = 8
    private const val ARTIST_SPACING_WINDOW = 2

    private val lock = Any()
    private val recentPlayedIds = LinkedHashMap<String, Long>(128, 0.75f, true)
    private val quickSkippedSongIds = HashSet<String>()
    private val artistSkipScore = HashMap<String, Int>()
    private val artistAffinityScore = HashMap<String, Int>()

    private fun primaryArtistKey(item: MediaItem): String =
        item.metadata?.artists?.firstOrNull()?.name?.trim()?.lowercase().orEmpty()
            .ifBlank { item.mediaMetadata.artist?.toString()?.trim()?.lowercase().orEmpty() }

    fun onTrackTransition(
        prevItem: MediaItem?,
        playedMs: Long,
        durationMs: Long,
        reason: Int,
    ) {
        if (prevItem == null) return
        val id = prevItem.mediaId
        val artist = primaryArtistKey(prevItem)
        synchronized(lock) {
            recentPlayedIds[id] = System.currentTimeMillis()
            while (recentPlayedIds.size > MAX_RECENT) {
                val eldest = recentPlayedIds.entries.firstOrNull()?.key ?: break
                recentPlayedIds.remove(eldest)
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && playedMs in 1_000L..15_000L) {
                quickSkippedSongIds.add(id)
                if (artist.isNotBlank()) {
                    artistSkipScore[artist] = ((artistSkipScore[artist] ?: 0) + 1).coerceAtMost(MAX_SKIP_SCORE)
                }
            } else if ((durationMs > 0L && playedMs >= (durationMs * 60L) / 100L) || playedMs >= 45_000L) {
                quickSkippedSongIds.remove(id)
                if (artist.isNotBlank()) {
                    artistAffinityScore[artist] = ((artistAffinityScore[artist] ?: 0) + 1).coerceAtMost(MAX_AFFINITY)
                }
            }
        }
    }

    fun onQueueItemDismissed(item: MediaItem) {
        val artist = primaryArtistKey(item)
        synchronized(lock) {
            quickSkippedSongIds.add(item.mediaId)
            if (artist.isNotBlank()) {
                artistSkipScore[artist] = ((artistSkipScore[artist] ?: 0) + 2).coerceAtMost(MAX_SKIP_SCORE)
            }
        }
    }

    fun onArtistLiked(artistName: String?, liked: Boolean) {
        val artist = artistName?.trim()?.lowercase().orEmpty()
        if (artist.isBlank()) return
        synchronized(lock) {
            val delta = if (liked) 2 else -1
            val next = ((artistAffinityScore[artist] ?: 0) + delta).coerceIn(0, MAX_AFFINITY)
            if (next == 0) artistAffinityScore.remove(artist) else artistAffinityScore[artist] = next
        }
    }

    fun resetSession() {
        synchronized(lock) {
            recentPlayedIds.clear()
            quickSkippedSongIds.clear()
            artistSkipScore.clear()
            artistAffinityScore.clear()
        }
    }

    internal enum class ScriptFamily {
        LATIN,
        HANGUL,
        JAPANESE,
        CJK,
        CYRILLIC,
        ARABIC,
    }

    internal fun scriptFamilyOf(title: String?, artist: String?): ScriptFamily {
        val text = "${title.orEmpty()} ${artist.orEmpty()}"
        var hasCjk = false
        for (ch in text) {
            val code = ch.code
            when {
                code in 0xAC00..0xD7A3 || code in 0x1100..0x11FF || code in 0x3130..0x318F -> return ScriptFamily.HANGUL
                code in 0x3040..0x30FF -> return ScriptFamily.JAPANESE
                code in 0x0400..0x04FF -> return ScriptFamily.CYRILLIC
                code in 0x0600..0x06FF -> return ScriptFamily.ARABIC
                code in 0x4E00..0x9FFF -> hasCjk = true
            }
        }
        return if (hasCjk) ScriptFamily.CJK else ScriptFamily.LATIN
    }

    fun rank(
        candidates: List<MediaItem>,
        existingTail: List<MediaItem> = emptyList(),
        seedId: String? = null,
        seedItem: MediaItem? = null,
        randomizeTies: Boolean = false,
        deprioritizeIds: Set<String> = emptySet(),
    ): List<MediaItem> {
        if (!enabled || candidates.size <= 1) return candidates
        val deduped = candidates
            .filter { seedId == null || it.mediaId != seedId }
            .distinctBy { it.mediaId }
        if (deduped.size <= 1) return deduped

        val recentSnapshot: Set<String>
        val skippedSnapshot: Set<String>
        val skipScoreSnapshot: Map<String, Int>
        val affinitySnapshot: Map<String, Int>
        synchronized(lock) {
            recentSnapshot = recentPlayedIds.keys.toHashSet()
            skippedSnapshot = quickSkippedSongIds.toHashSet()
            skipScoreSnapshot = HashMap(artistSkipScore)
            affinitySnapshot = HashMap(artistAffinityScore)
        }

        val withoutHardSkips = deduped.filterNot { it.mediaId in skippedSnapshot }
        val baseList = if (withoutHardSkips.size >= 4) withoutHardSkips else deduped

        val seedScript = seedItem?.let {
            scriptFamilyOf(it.mediaMetadata.title?.toString(), primaryArtistKey(it))
        }

        class ScoredItem(val item: MediaItem, val artist: String, val score: Float)
        val total = baseList.size
        val rng = if (randomizeTies) Random(System.nanoTime()) else null
        val remaining = baseList.mapIndexed { index, item ->
            val artist = primaryArtistKey(item)
            val id = item.mediaId
            val candScript = scriptFamilyOf(item.mediaMetadata.title?.toString(), artist)
            val suppressCrossSessionAffinity =
                seedScript != null &&
                    seedScript != ScriptFamily.LATIN &&
                    candScript == ScriptFamily.LATIN &&
                    index >= total / 2
            val affinityBoost = if (suppressCrossSessionAffinity) 0f else (affinitySnapshot[artist] ?: 0) * 0.8f
            val sameScriptBonus = if (seedScript != null && seedScript != ScriptFamily.LATIN && candScript == seedScript) 2.0f else 0f
            val baseScore = affinityBoost +
                sameScriptBonus -
                (skipScoreSnapshot[artist] ?: 0) * 3f -
                (if (id in recentSnapshot) 8f else 0f) -
                (if (id in skippedSnapshot) 12f else 0f) -
                (if (id in deprioritizeIds) 4.5f else 0f) +
                (total - index) * 0.45f +
                (rng?.let { it.nextFloat() * 6.5f } ?: 0f)
            ScoredItem(item, artist, baseScore)
        }.toMutableList()

        val recentArtists = ArrayDeque<String>(ARTIST_SPACING_WINDOW + 1)
        existingTail.takeLast(ARTIST_SPACING_WINDOW).forEach { item ->
            val artist = primaryArtistKey(item)
            if (artist.isNotBlank()) recentArtists.addLast(artist)
        }

        val result = ArrayList<MediaItem>(remaining.size)
        while (remaining.isNotEmpty()) {
            var bestIdx = -1
            var bestScore = Float.NEGATIVE_INFINITY
            // Pass 1: avoid artists in the full spacing window
            for (i in remaining.indices) {
                val entry = remaining[i]
                if ((entry.artist.isBlank() || entry.artist !in recentArtists) && entry.score > bestScore) {
                    bestScore = entry.score
                    bestIdx = i
                }
            }
            // Pass 2: relax to avoiding only the immediately previous artist
            if (bestIdx < 0) {
                val lastArtist = recentArtists.lastOrNull()
                for (i in remaining.indices) {
                    val entry = remaining[i]
                    if ((entry.artist.isBlank() || entry.artist != lastArtist) && entry.score > bestScore) {
                        bestScore = entry.score
                        bestIdx = i
                    }
                }
            }
            // Pass 3: pick highest remaining score
            if (bestIdx < 0) {
                for (i in remaining.indices) {
                    if (remaining[i].score > bestScore) {
                        bestScore = remaining[i].score
                        bestIdx = i
                    }
                }
            }
            val picked = remaining.removeAt(bestIdx)
            result.add(picked.item)
            if (picked.artist.isNotBlank()) {
                recentArtists.addLast(picked.artist)
                while (recentArtists.size > ARTIST_SPACING_WINDOW) {
                    recentArtists.removeFirst()
                }
            }
        }
        return result
    }
}
