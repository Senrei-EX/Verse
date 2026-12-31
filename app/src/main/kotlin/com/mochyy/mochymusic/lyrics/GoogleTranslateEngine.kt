// translation that needs no api key and no account, using the endpoint the google translate web widget calls, it's undocumented so every failure degrades to no translation, the response is a nested array parsed by position and long requests get truncated so lines are sent in batches

package com.mochyy.mochymusic.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

object GoogleTranslateEngine {

    data class TranslateResult(
        val lines: List<String>?,
        val rateLimited: Boolean = false,
    )

    private sealed class BatchResult {
        data class Ok(val lines: List<String>) : BatchResult()
        data object MarkerMismatch : BatchResult()
        data object RateLimited : BatchResult()
        data object Failed : BatchResult()
    }

    // lines are joined with this before being sent so one request covers many lines, a plain newline isn't safe because the translator re-flows it and every translation lands on the wrong lyric, this marker reads as ordinary punctuation and survives the round trip
    private const val LineMarker = "\n@@@\n"

    /** Kept well under the point where the endpoint starts truncating. */
    private const val BatchCharBudget = 1_500

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client by lazy {
        HttpClient(OkHttp) {
            engine { preconfigured = com.mochyy.mochymusic.utils.AppProxy.sharedClient }
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 15_000
            }
        }
    }

    // translates the lines into the target language keeping order and count, null if anything goes wrong so the caller leaves lyrics untranslated, since a misaligned translation puts the wrong words under the wrong line
    suspend fun translate(
        lines: List<String>,
        targetLanguage: String,
        sourceLanguage: String = "auto",
    ): List<String>? = translateWithStatus(lines, targetLanguage, sourceLanguage).lines

    suspend fun translateWithStatus(
        lines: List<String>,
        targetLanguage: String,
        sourceLanguage: String = "auto",
    ): TranslateResult = withContext(Dispatchers.IO) {
        if (lines.isEmpty() || targetLanguage.isBlank()) return@withContext TranslateResult(null)

        val out = ArrayList<String>(lines.size)
        var batch = ArrayList<String>()
        var budget = 0

        suspend fun flush(): TranslateResult? {
            if (batch.isEmpty()) return null
            val currentBatch = batch
            batch = ArrayList()
            budget = 0
            // fall back to line-by-line ONLY when HTTP 200 parsed cleanly but markers got mangled; never amplify HTTP 429 or network errors
            val res = when (val batchResult = translateBatch(currentBatch, targetLanguage, sourceLanguage)) {
                is BatchResult.Ok -> TranslateResult(batchResult.lines)
                BatchResult.MarkerMismatch -> translateLineByLine(currentBatch, targetLanguage, sourceLanguage)
                BatchResult.RateLimited -> TranslateResult(null, rateLimited = true)
                BatchResult.Failed -> TranslateResult(null, rateLimited = false)
            }
            val translated = res.lines ?: return res
            out += translated
            return null
        }

        for (line in lines) {
            if (budget + line.length > BatchCharBudget && batch.isNotEmpty()) {
                flush()?.let { return@withContext it }
            }
            batch.add(line)
            budget += line.length + LineMarker.length
        }
        flush()?.let { return@withContext it }

        // only hand back a result that lines up one for one with what went in, anything else would put translations under the wrong lyrics
        TranslateResult(if (out.size == lines.size) out else null)
    }

    private suspend fun translateLineByLine(
        lines: List<String>,
        targetLanguage: String,
        sourceLanguage: String,
    ): TranslateResult = coroutineScope {
        val gate = Semaphore(LineByLineParallelism)
        val rateLimited = AtomicBoolean(false)
        val results = lines.map { line ->
            async {
                gate.withPermit {
                    if (rateLimited.get()) return@withPermit null
                    when (val res = translateBatch(listOf(line), targetLanguage, sourceLanguage)) {
                        is BatchResult.Ok -> res.lines.single()
                        BatchResult.RateLimited -> {
                            rateLimited.set(true)
                            null
                        }
                        BatchResult.MarkerMismatch, BatchResult.Failed -> null
                    }
                }
            }
        }.awaitAll()
        if (rateLimited.get()) {
            return@coroutineScope TranslateResult(null, rateLimited = true)
        }
        // A single line that still fails keeps its original text rather than sinking the rest.
        val mapped = results.mapIndexed { index, translated -> translated ?: lines[index] }
            .takeIf { results.any { it != null } }
        TranslateResult(mapped, rateLimited = false)
    }

    private const val LineByLineParallelism = 2

    private suspend fun translateBatch(
        lines: List<String>,
        targetLanguage: String,
        sourceLanguage: String,
    ): BatchResult {
        val payload = lines.joinToString(LineMarker)
        val encodedBody = "q=" + URLEncoder.encode(payload, "UTF-8")
        val body = try {
            val response = client.post("https://translate.googleapis.com/translate_a/single") {
                parameter("client", "gtx")
                parameter("sl", sourceLanguage)
                parameter("tl", targetLanguage)
                parameter("dt", "t")
                header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setBody(encodedBody)
            }
            when (response.status.value) {
                200 -> response.bodyAsText()
                429 -> return BatchResult.RateLimited
                else -> return BatchResult.Failed
            }
        } catch (_: Exception) {
            return BatchResult.Failed
        }

        // the pieces of the translation are split arbitrarily so they're joined back together before being re-split on the marker, not assumed to be one segment per line
        val joined = runCatching {
            val root = json.parseToJsonElement(body).jsonArray
            val segments = root.getOrNull(0) as? JsonArray ?: return BatchResult.Failed
            buildString {
                for (segment in segments) {
                    val piece = (segment as? JsonArray)?.getOrNull(0) as? JsonPrimitive ?: continue
                    append(piece.content)
                }
            }
        }.getOrNull() ?: return BatchResult.Failed

        val parts = joined.split(Regex("\\s*@@@\\s*")).map { it.trim() }
        return if (parts.size == lines.size) BatchResult.Ok(parts) else BatchResult.MarkerMismatch
    }
}
