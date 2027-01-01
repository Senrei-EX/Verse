// VerseSmartQueue.kt
// Session-aware Smart Queue ranking engine: avoids back-to-back artists, suppresses recent/quick-skipped tracks,
// boosts liked and completed artists, and applies across Search, Radio, Mood Chips, and Infinite Queue.

package com.mochyy.mochymusic.playback.queues

import android.content.Context
import android.content.SharedPreferences
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.extensions.metadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.pow
import kotlin.random.Random

object VerseSmartQueue {
    @Volatile
    var enabled: Boolean = true

    private const val PREFS_NAME = "verse_smart_queue_memory"
    private const val KEY_STATE = "taste_state_v1"
    private const val MAX_RECENT = 80
    private const val MAX_TRACKED_ARTISTS = 240
    private const val MAX_AFFINITY = 6f
    private const val MAX_SKIP_SCORE = 8f
    private const val AFFINITY_HALF_LIFE_DAYS = 21.0
    private const val SKIP_HALF_LIFE_DAYS = 14.0
    private const val RECENT_TTL_MS = 3L * 24L * 60L * 60L * 1000L
    private const val MIN_KEEP_SCORE = 0.25f
    private const val ARTIST_SPACING_WINDOW = 2
    private const val SAVE_DEBOUNCE_MS = 1500L

    private data class TasteEntry(val score: Float, val updatedAt: Long)

    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var appPrefs: SharedPreferences? = null
    @Volatile
    private var initialized: Boolean = false
    private var saveJob: Job? = null

    private val recentPlayedIds = LinkedHashMap<String, Long>(128, 0.75f, true)
    private val quickSkippedSongIds = HashSet<String>()
    private val artistSkipScore = HashMap<String, TasteEntry>()
    private val artistAffinityScore = HashMap<String, TasteEntry>()

    private fun decayed(entry: TasteEntry?, now: Long, halfLifeDays: Double): Float {
        if (entry == null) return 0f
        val ageMs = (now - entry.updatedAt).coerceAtLeast(0L)
        val ageDays = ageMs.toDouble() / 86_400_000.0
        return entry.score * 0.5.pow(ageDays / halfLifeDays).toFloat()
    }

    private fun pruneLocked(now: Long) {
        val recentIter = recentPlayedIds.entries.iterator()
        while (recentIter.hasNext()) {
            val e = recentIter.next()
            if (now - e.value > RECENT_TTL_MS) recentIter.remove()
        }
        while (recentPlayedIds.size > MAX_RECENT) {
            val eldest = recentPlayedIds.entries.firstOrNull()?.key ?: break
            recentPlayedIds.remove(eldest)
        }
        artistAffinityScore.entries.removeAll { decayed(it.value, now, AFFINITY_HALF_LIFE_DAYS) < MIN_KEEP_SCORE }
        artistSkipScore.entries.removeAll { decayed(it.value, now, SKIP_HALF_LIFE_DAYS) < MIN_KEEP_SCORE }
        if (artistAffinityScore.size > MAX_TRACKED_ARTISTS) {
            val keep = artistAffinityScore.entries
                .sortedByDescending { decayed(it.value, now, AFFINITY_HALF_LIFE_DAYS) }
                .take(MAX_TRACKED_ARTISTS)
                .map { it.key }
                .toHashSet()
            artistAffinityScore.keys.retainAll(keep)
        }
        if (artistSkipScore.size > MAX_TRACKED_ARTISTS) {
            val keep = artistSkipScore.entries
                .sortedByDescending { decayed(it.value, now, SKIP_HALF_LIFE_DAYS) }
                .take(MAX_TRACKED_ARTISTS)
                .map { it.key }
                .toHashSet()
            artistSkipScore.keys.retainAll(keep)
        }
    }

    /** Loads persistent taste memory from disk and warms baseline affinity from local play history. */
    fun initialize(context: Context, database: MusicDatabase) {
        if (initialized) return
        initialized = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        appPrefs = prefs
        ioScope.launch {
            val now = System.currentTimeMillis()
            val raw = prefs.getString(KEY_STATE, null)
            if (!raw.isNullOrBlank()) {
                runCatching {
                    val root = JSONObject(raw)
                    synchronized(lock) {
                        root.optJSONObject("recent")?.let { obj ->
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val ts = obj.optLong(k, 0L)
                                if (now - ts <= RECENT_TTL_MS) recentPlayedIds[k] = ts
                            }
                        }
                        root.optJSONObject("affinity")?.let { obj ->
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val item = obj.optJSONObject(k) ?: continue
                                val entry = TasteEntry(
                                    item.optDouble("s", 0.0).toFloat(),
                                    item.optLong("t", now),
                                )
                                if (decayed(entry, now, AFFINITY_HALF_LIFE_DAYS) >= MIN_KEEP_SCORE) {
                                    artistAffinityScore[k] = entry
                                }
                            }
                        }
                        root.optJSONObject("skips")?.let { obj ->
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val item = obj.optJSONObject(k) ?: continue
                                val entry = TasteEntry(
                                    item.optDouble("s", 0.0).toFloat(),
                                    item.optLong("t", now),
                                )
                                if (decayed(entry, now, SKIP_HALF_LIFE_DAYS) >= MIN_KEEP_SCORE) {
                                    artistSkipScore[k] = entry
                                }
                            }
                        }
                        pruneLocked(now)
                    }
                }
            }
            // Gently warm baseline affinity from top local artists without overriding learned scores
            runCatching {
                val topArtists = database.mostPlayedArtists(fromTimeStamp = 0L, limit = 20).first()
                if (topArtists.isNotEmpty()) {
                    var changed = false
                    synchronized(lock) {
                        topArtists.forEachIndexed { index, artist ->
                            val key = artist.title.trim().lowercase()
                            if (key.isBlank()) return@forEachIndexed
                            val baseline = (2.8f - index * 0.08f).coerceIn(1.2f, 2.8f)
                            val current = decayed(artistAffinityScore[key], now, AFFINITY_HALF_LIFE_DAYS)
                            if (baseline > current) {
                                artistAffinityScore[key] = TasteEntry(baseline, now)
                                changed = true
                            }
                        }
                        if (changed) pruneLocked(now)
                    }
                    if (changed) scheduleSave()
                }
            }
        }
    }

    private fun scheduleSave() {
        val prefs = appPrefs ?: return
        saveJob?.cancel()
        saveJob = ioScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            val now = System.currentTimeMillis()
            val payload = synchronized(lock) {
                pruneLocked(now)
                JSONObject().apply {
                    put("recent", JSONObject().apply {
                        recentPlayedIds.forEach { (k, v) -> put(k, v) }
                    })
                    put("affinity", JSONObject().apply {
                        artistAffinityScore.forEach { (k, v) ->
                            put(k, JSONObject().put("s", v.score.toDouble()).put("t", v.updatedAt))
                        }
                    })
                    put("skips", JSONObject().apply {
                        artistSkipScore.forEach { (k, v) ->
                            put(k, JSONObject().put("s", v.score.toDouble()).put("t", v.updatedAt))
                        }
                    })
                }.toString()
            }
            prefs.edit().putString(KEY_STATE, payload).apply()
        }
    }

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
        val now = System.currentTimeMillis()
        var dirty = false
        synchronized(lock) {
            recentPlayedIds[id] = now
            while (recentPlayedIds.size > MAX_RECENT) {
                val eldest = recentPlayedIds.entries.firstOrNull()?.key ?: break
                recentPlayedIds.remove(eldest)
            }
            dirty = true
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && playedMs in 1_000L..15_000L) {
                quickSkippedSongIds.add(id)
                if (artist.isNotBlank()) {
                    val prev = decayed(artistSkipScore[artist], now, SKIP_HALF_LIFE_DAYS)
                    artistSkipScore[artist] = TasteEntry((prev + 1f).coerceAtMost(MAX_SKIP_SCORE), now)
                }
            } else if ((durationMs > 0L && playedMs >= (durationMs * 60L) / 100L) || playedMs >= 45_000L) {
                quickSkippedSongIds.remove(id)
                if (artist.isNotBlank()) {
                    val prev = decayed(artistAffinityScore[artist], now, AFFINITY_HALF_LIFE_DAYS)
                    artistAffinityScore[artist] = TasteEntry((prev + 1f).coerceAtMost(MAX_AFFINITY), now)
                }
            }
        }
        if (dirty) scheduleSave()
    }

    fun onQueueItemDismissed(item: MediaItem) {
        val artist = primaryArtistKey(item)
        val now = System.currentTimeMillis()
        synchronized(lock) {
            quickSkippedSongIds.add(item.mediaId)
            if (artist.isNotBlank()) {
                val prev = decayed(artistSkipScore[artist], now, SKIP_HALF_LIFE_DAYS)
                artistSkipScore[artist] = TasteEntry((prev + 2f).coerceAtMost(MAX_SKIP_SCORE), now)
            }
        }
        scheduleSave()
    }

    fun onArtistLiked(artistName: String?, liked: Boolean) {
        val artist = artistName?.trim()?.lowercase().orEmpty()
        if (artist.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val delta = if (liked) 2f else -1f
            val prev = decayed(artistAffinityScore[artist], now, AFFINITY_HALF_LIFE_DAYS)
            val next = (prev + delta).coerceIn(0f, MAX_AFFINITY)
            if (next < MIN_KEEP_SCORE) artistAffinityScore.remove(artist)
            else artistAffinityScore[artist] = TasteEntry(next, now)
        }
        scheduleSave()
    }

    fun resetSession() {
        saveJob?.cancel()
        synchronized(lock) {
            recentPlayedIds.clear()
            quickSkippedSongIds.clear()
            artistSkipScore.clear()
            artistAffinityScore.clear()
        }
        appPrefs?.edit()?.clear()?.apply()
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

        val now = System.currentTimeMillis()
        val recentSnapshot: Set<String>
        val skippedSnapshot: Set<String>
        val skipScoreSnapshot: Map<String, Float>
        val affinitySnapshot: Map<String, Float>
        synchronized(lock) {
            recentSnapshot = recentPlayedIds.filterValues { now - it <= RECENT_TTL_MS }.keys.toHashSet()
            skippedSnapshot = quickSkippedSongIds.toHashSet()
            skipScoreSnapshot = artistSkipScore.mapValues { decayed(it.value, now, SKIP_HALF_LIFE_DAYS) }
            affinitySnapshot = artistAffinityScore.mapValues { decayed(it.value, now, AFFINITY_HALF_LIFE_DAYS) }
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
            val affinityBoost = if (suppressCrossSessionAffinity) 0f else (affinitySnapshot[artist] ?: 0f) * 0.8f
            val sameScriptBonus = if (seedScript != null && seedScript != ScriptFamily.LATIN && candScript == seedScript) 2.0f else 0f
            val baseScore = affinityBoost +
                sameScriptBonus -
                (skipScoreSnapshot[artist] ?: 0f) * 3f -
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
