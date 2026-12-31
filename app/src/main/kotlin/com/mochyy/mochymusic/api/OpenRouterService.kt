// OpenRouterService.kt

package com.mochyy.mochymusic.api

import com.mochyy.mochymusic.App
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.utils.followAppProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

import java.util.concurrent.TimeUnit

object OpenRouterService {
    private val client by lazy {
        OkHttpClient.Builder()
            .followAppProxy()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun translate(
        text: String,
        targetLanguage: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        mode: String,
        maxRetries: Int = 3,
        sourceLanguage: String? = null,
        extraInstructions: String = "",
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        var currentAttempt = 0

        if (text.isBlank()) {
            return@withContext Result.failure(Exception(App.string(R.string.s3_translate_input_empty)))
        }

        val resolvedUrl = baseUrl.trim().ifBlank { "https://openrouter.ai/api/v1/chat/completions" }.toHttpUrlOrNull()
        if (resolvedUrl == null || !TranslationProviders.allowsUrl(resolvedUrl)) {
            return@withContext Result.failure(Exception(App.string(R.string.s3_translate_https_required)))
        }

        val lines = text.lines()
        val lineCount = lines.size

        while (currentAttempt < maxRetries) {
            try {

                val systemPrompt = """You are a precise lyrics translation assistant. Your output must ALWAYS be a valid JSON array of strings.

CRITICAL RULES:
1. Output ONLY a JSON array: ["line1", "line2", "line3"]
2. NO explanations, NO questions, NO additional text
3. Each input line maps to exactly one output line
4. Preserve empty lines as empty strings ""
5. Return EXACTLY $lineCount items in the array
6. If uncertain, provide best approximation but maintain line count"""

                val userPrompt = when (mode) {
                    "Romanized" -> """Romanize/transliterate the following $lineCount lines into simple Latin script using ONLY basic English letters (a-z, A-Z).

CRITICAL REQUIREMENTS:
- Use ONLY simple ASCII characters (a-z, A-Z, 0-9, basic punctuation)
- NO special characters like ā, ī, ū, ñ, ç, etc.
- NO diacritics or accent marks
- If text is already in Latin script, return it UNCHANGED
- For non-Latin scripts (Hindi, Chinese, Japanese, Korean, Cyrillic, etc.), provide simple romanization
- DO NOT translate meaning, only convert script to simple English letters
- Keep all punctuation and formatting
- Preserve line-by-line structure exactly

Examples of correct simple romanization:
- Sanskrit/Hindi "आ" → "aa" (not "ā")
- Japanese "東京" → "toukyou" or "tokyo" (not "tōkyō")
- Korean "서울" → "seoul" (not "sŏul")

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings using ONLY simple ASCII characters."""

                    "Transcribed" -> """Transcribe/transliterate the following $lineCount lines phonetically into $targetLanguage script.

CRITICAL REQUIREMENTS:
- Convert the SOUND/PRONUNCIATION of the original text into $targetLanguage script
- DO NOT translate the meaning - only represent how the original words SOUND
- Use the native script of $targetLanguage (e.g., Devanagari for Hindi, Hangul for Korean, etc.)
- Preserve the original pronunciation as closely as possible in the target script
- Keep punctuation and formatting
- Preserve line-by-line structure exactly
- If text is already in $targetLanguage script, return it UNCHANGED

Examples:
- Japanese "こんにちは" to Hindi → "कोन्निचिवा" (phonetic, not translation)
- English "Hello" to Hindi → "हेलो" (phonetic)
- Korean "안녕하세요" to Hindi → "अन्न्योंग हासेयो" (phonetic)

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings in $targetLanguage script."""

                    else -> """Translate the following $lineCount lines to $targetLanguage.

IMPORTANT:
- Provide natural, accurate translation
- Maintain poetic flow and meaning
- Keep punctuation appropriate for target language
- Preserve line-by-line structure exactly
- For song lyrics, prioritize singability

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings."""
                }

                val messages = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", if (extraInstructions.isBlank()) userPrompt else "$userPrompt\n\nExtra wishes from the listener (follow them, but keep the JSON array and line count rules):\n${extraInstructions.trim()}")
                    })
                }

                val jsonBody = JSONObject().apply {
                    if (model.isNotBlank()) {
                        put("model", model)
                    }
                    put("messages", messages)
                    put("temperature", 0.3)
                    put("max_tokens", (lineCount * 100).coerceIn(2048, 8192))
                }

                val request = Request.Builder()
                    .url(resolvedUrl)
                    .apply {
                        if (apiKey.isNotBlank()) {
                            addHeader("Authorization", "Bearer ${apiKey.trim()}")
                        }
                    }
                    .addHeader("Content-Type", "application/json")
                    .addHeader("HTTP-Referer", "https://github.com/Senrei-EX/Verse")
                    .addHeader("X-Title", "Verse")
                    .post(jsonBody.toString().toRequestBody(JSON))
                    .build()

                val response = client.newCall(request).execute()
                val responseBody = response.body?.string()

                if (!response.isSuccessful) {

                    if (response.code >= 500) {
                        currentAttempt++
                        kotlinx.coroutines.delay(1000L * currentAttempt)
                        continue
                    }

                    val errorMsg = try {
                        JSONObject(responseBody ?: "").optJSONObject("error")?.optString("message")
                            ?: "HTTP ${response.code}: ${response.message}"
                    } catch (e: Exception) {
                        "HTTP ${response.code}: ${response.message}"
                    }
                    return@withContext Result.failure(Exception(App.string(R.string.s3_translate_failed_reason, errorMsg)))
                }

                if (responseBody == null) {
                    currentAttempt++
                    continue
                }

                val jsonResponse = JSONObject(responseBody)
                val choices = jsonResponse.optJSONArray("choices")
                if (choices != null && choices.length() > 0) {
                    val message = choices.getJSONObject(0).optJSONObject("message")
                    val content = message?.optString("content")?.trim()
                    if (!content.isNullOrBlank()) {
                        val translatedLines = parseAiTranslationLines(content, lineCount)
                        if (translatedLines != null) {
                            return@withContext Result.success(translatedLines)
                        }
                    }
                }
            } catch (e: Exception) {
                if (currentAttempt == maxRetries - 1) {
                    return@withContext Result.failure(e)
                }
            }
            currentAttempt++
            kotlinx.coroutines.delay(1000L * currentAttempt)
        }
        return@withContext Result.failure(Exception(App.string(R.string.s3_translate_max_retries)))
    }

    private val thinkTagRegex = Regex("(?is)<think>.*?</think>")
    private val thoughtTokenRegex = Regex("(?is)<\\|thought\\|>.*?<\\|/thought\\|>")
    private val listPrefixRegex = Regex("^\\s*(?:\\d+[.)\\:]|[-*•])\\s+")

    internal fun parseAiTranslationLines(rawContent: String, expectedLineCount: Int): List<String>? {
        val cleaned = rawContent
            .replace(thinkTagRegex, "")
            .replace(thoughtTokenRegex, "")
            .replace("```json", "")
            .replace("```", "")
            .trim()
        if (cleaned.isBlank()) return null

        var parsed: List<String>? = try {
            val jsonArray = JSONArray(cleaned)
            (0 until jsonArray.length()).map { jsonArray.optString(it) }
        } catch (_: Exception) {
            null
        }

        if (parsed == null) {
            val startIdx = cleaned.indexOf('[')
            val endIdx = cleaned.lastIndexOf(']')
            if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                parsed = try {
                    val jsonArray = JSONArray(cleaned.substring(startIdx, endIdx + 1))
                    (0 until jsonArray.length()).map { jsonArray.optString(it) }
                } catch (_: Exception) {
                    null
                }
            }
        }

        // Plain-line fallback for models like Gemma 4 & openrouter/free that skip JSON brackets
        if (parsed == null) {
            val plain = cleaned.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "[" && it != "]" }
                .map { line ->
                    line.replace(listPrefixRegex, "")
                        .trimEnd(',')
                        .trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                        .trim()
                }
                .filter { it.isNotEmpty() }
            if (plain.isNotEmpty() && (expectedLineCount <= 3 || plain.size * 2 >= expectedLineCount)) {
                parsed = plain
            }
        }

        val lines = parsed ?: return null
        return when {
            lines.size == expectedLineCount -> lines
            lines.size > expectedLineCount -> lines.take(expectedLineCount)
            else -> lines.toMutableList().apply {
                while (size < expectedLineCount) add("")
            }
        }
    }
}
