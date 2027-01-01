// VerseSmartSearch.kt
// On-device Smart Searcher utilities:
// - Accent-folding normalization & Damerau-Levenshtein fuzzy matching for Library & typo rescue
// - Original-track ranking boost (prevents sped-up / karaoke / remix from outranking studio originals)
// - Lyric query detection, snippet extraction & LRCLIB search-by-lyrics fallback

package com.mochyy.mochymusic.utils

import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.SongItem
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min

object VerseSmartSearch {
    data class LyricSearchMatch(
        val trackName: String,
        val artistName: String,
        val albumName: String?,
        val snippet: String,
        val score: Float,
        val localSongId: String? = null,
    )

    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")
    private val LRC_TIMESTAMP = Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?\\]")
    private val DERIVATIVE_TERMS = listOf(
        "remix", "sped up", "speed up", "slowed", "reverb",
        "nightcore", "karaoke", "instrumental", "8d", "mashup",
        "bass boosted", "acapella", "cover",
    )

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return DIACRITICS.replace(decomposed, "")
            .lowercase()
            .replace(NON_ALNUM, " ")
            .trim()
    }

    fun tokens(text: String): List<String> =
        normalize(text).split(' ').filter { it.isNotBlank() }

    /** Bounded Damerau-Levenshtein distance with adjacent transposition support. */
    fun damerauLevenshtein(a: String, b: String, maxDist: Int = 2): Int {
        if (a == b) return 0
        val la = a.length
        val lb = b.length
        if (abs(la - lb) > maxDist) return maxDist + 1
        if (la == 0) return lb
        if (lb == 0) return la

        val d = Array(la + 1) { IntArray(lb + 1) }
        for (i in 0..la) d[i][0] = i
        for (j in 0..lb) d[0][j] = j

        for (i in 1..la) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..lb) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, d[i - 2][j - 2] + 1)
                }
                d[i][j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxDist) return maxDist + 1
        }
        return d[la][lb]
    }

    /**
     * Scores how well [query] matches [fields], where the first non-null field is treated as primary (e.g. title).
     * Returns 0f when no meaningful match exists, up to 100f for an exact normalized primary match.
     */
    fun fuzzyMatchScore(query: String, vararg fields: String?): Float {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return 0f

        val primary = normalize(fields.firstOrNull().orEmpty())
        var best = when {
            primary == normQuery -> 100f
            primary.isNotEmpty() && primary.startsWith(normQuery) -> 86f
            primary.isNotEmpty() && normQuery.length >= 2 && normQuery in primary -> 74f
            else -> 0f
        }

        val qTokens = normQuery.split(' ').filter { it.isNotBlank() }
        if (qTokens.isEmpty()) return best

        val candidateTokens = fields
            .filterNotNull()
            .flatMap { tokens(it) }
            .distinct()
        if (candidateTokens.isEmpty()) return best

        var matched = 0
        var sumScore = 0f
        for (qt in qTokens) {
            var tokenBest = 0f
            for (ct in candidateTokens) {
                val s = when {
                    ct == qt -> 1.0f
                    ct.startsWith(qt) || (qt.length >= 3 && qt in ct) -> 0.86f
                    qt.length >= 4 -> {
                        val maxAllowed = if (qt.length >= 7) 2 else 1
                        val dist = damerauLevenshtein(qt, ct, maxAllowed)
                        when {
                            dist == 1 -> 0.72f
                            dist == 2 && maxAllowed == 2 -> 0.62f
                            else -> 0f
                        }
                    }
                    else -> 0f
                }
                if (s > tokenBest) tokenBest = s
                if (tokenBest >= 1.0f) break
            }
            if (tokenBest > 0f) {
                matched++
                sumScore += tokenBest
            }
        }

        val fraction = matched.toFloat() / qTokens.size
        val mean = sumScore / qTokens.size
        if (fraction >= 0.66f && mean >= 0.60f) {
            val tokenScore = (30f + mean * 40f).coerceIn(30f, 70f)
            if (tokenScore > best) best = tokenScore
        }
        return best
    }

    /** Returns true when [candidate] is a plausible typo correction of [original]. */
    fun isCloseCorrection(original: String, candidate: String): Boolean {
        val normOrig = normalize(original)
        val normCand = normalize(candidate)
        if (normOrig.isBlank() || normCand.isBlank() || normOrig == normCand) return false
        if (normCand.startsWith(normOrig)) return true
        val maxDist = maxOf(2, normOrig.length / 3)
        if (damerauLevenshtein(normOrig, normCand, maxDist) <= maxDist) return true
        val origTokens = normOrig.split(' ').filter { it.isNotBlank() }
        if (origTokens.isEmpty()) return false
        val candTokens = normCand.split(' ').filter { it.isNotBlank() }
        val covered = origTokens.count { ot ->
            candTokens.any { ct ->
                ct == ot || ct.startsWith(ot) || (ot.length >= 3 && damerauLevenshtein(ot, ct, 2) <= 2)
            }
        }
        return covered.toFloat() / origTokens.size >= 0.55f
    }

    /** Boosts studio originals over sped-up/karaoke/remix uploads unless the user explicitly asked for one. */
    fun originalTrackBoost(query: String, title: String): Float {
        val normQuery = normalize(query)
        val normTitle = normalize(title)
        if (DERIVATIVE_TERMS.any { it in normQuery }) return 0f
        return if (DERIVATIVE_TERMS.any { it in normTitle }) -14f else 3f
    }

    /** Light stable reranking preserving provider popularity order while demoting unsolicited derivative versions. */
    fun rerankSongs(query: String, items: List<CatalogItem>): List<CatalogItem> {
        if (items.size <= 1) return items
        val size = items.size
        return items.withIndex().sortedByDescending { (index, item) ->
            val popularityWeight = (size - index) * 0.6f
            val boost = if (item is SongItem) originalTrackBoost(query, item.title) else 0f
            popularityWeight + boost
        }.map { it.value }
    }

    fun looksLikeLyricQuery(query: String): Boolean {
        val trimmed = query.trim().lowercase()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || ".com/" in trimmed || ".co/" in trimmed) {
            return false
        }
        val norm = normalize(trimmed)
        val words = norm.split(' ').filter { it.isNotBlank() }
        return words.size >= 3 || (norm.length >= 18 && words.size >= 2)
    }

    /** Finds the best matching lyric line (or adjacent 2-line pair) and returns a clean snippet with score. */
    fun extractLyricSnippet(rawLyrics: String, query: String): Pair<String, Float>? {
        val normQuery = normalize(query)
        if (normQuery.length < 6 || rawLyrics.isBlank()) return null

        val lines = rawLyrics.lineSequence()
            .map { LRC_TIMESTAMP.replace(it, "").trim() }
            .filter { it.isNotBlank() }
            .toList()
        if (lines.isEmpty()) return null

        var bestLine: String? = null
        var bestScore = 0f

        for (i in lines.indices) {
            val single = lines[i]
            val normSingle = normalize(single)
            val singleScore = if (normQuery in normSingle) 95f else fuzzyMatchScore(query, single)
            if (singleScore > bestScore) {
                bestScore = singleScore
                bestLine = single
            }
            if (i + 1 < lines.size && bestScore < 95f) {
                val pair = "$single / ${lines[i + 1]}"
                val normPair = normalize("$single ${lines[i + 1]}")
                val pairScore = if (normQuery in normPair) 92f else fuzzyMatchScore(query, "$single ${lines[i + 1]}")
                if (pairScore > bestScore) {
                    bestScore = pairScore
                    bestLine = pair
                }
            }
        }
        if (bestLine == null || bestScore < 58f) return null
        val clipped = bestLine.trim().let { if (it.length > 110) it.take(107) + "…" else it }
        return "… $clipped …" to bestScore
    }

    /** Searches LRCLIB public API for songs whose lyrics genuinely contain [query]. */
    fun searchLrclibByLyrics(query: String): List<LyricSearchMatch> {
        val encoded = runCatching { URLEncoder.encode(query.trim(), "UTF-8") }.getOrNull() ?: return emptyList()
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$encoded")
            .header("User-Agent", "Verse/1.2.0 (https://github.com/Senrei-EX/Verse)")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body.string()
                val arr = JSONArray(body)
                val matches = ArrayList<LyricSearchMatch>()
                val seen = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trackName = obj.optString("trackName").trim()
                    val artistName = obj.optString("artistName").trim()
                    if (trackName.isBlank() || artistName.isBlank()) continue
                    val dedupKey = "${trackName.lowercase()}|${artistName.lowercase()}"
                    if (dedupKey in seen) continue
                    val rawLyrics = obj.optString("plainLyrics").takeIf { it.isNotBlank() }
                        ?: obj.optString("syncedLyrics").takeIf { it.isNotBlank() }
                        ?: continue
                    val hit = extractLyricSnippet(rawLyrics, query) ?: continue
                    seen.add(dedupKey)
                    matches.add(
                        LyricSearchMatch(
                            trackName = trackName,
                            artistName = artistName,
                            albumName = obj.optString("albumName").takeIf { it.isNotBlank() },
                            snippet = hit.first,
                            score = hit.second,
                        ),
                    )
                }
                matches.sortedByDescending { it.score }.take(4)
            }
        }.getOrDefault(emptyList())
    }
}
