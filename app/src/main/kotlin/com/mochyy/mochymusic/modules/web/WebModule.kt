// a module added from a link: a service that answers search, stream, lyrics and song facts over plain http, no code of its own runs in mochy

package com.mochyy.mochymusic.modules.web

import android.content.res.Resources
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.LookModule
import com.mochyy.mochymusic.module.LyricsModule
import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.MetadataModule
import com.mochyy.mochymusic.module.ModuleArt
import com.mochyy.mochymusic.module.ModuleIdentity
import com.mochyy.mochymusic.module.ModuleChoice
import com.mochyy.mochymusic.module.ModuleField
import com.mochyy.mochymusic.module.ModuleFields
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.NO_ACCOUNT_LABEL
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.StreamOption
import com.mochyy.mochymusic.module.TrackMatcher
import com.mochyy.mochymusic.module.TrackMetadata
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.modules.DeviceDecoders
import com.mochyy.mochymusic.modules.security.ModuleNetworkAccess
import com.mochyy.mochymusic.modules.security.ModuleSanitizer
import com.mochyy.mochymusic.modules.skin.ModuleSkin
import com.mochyy.mochymusic.modules.skin.SkinGlass
import com.mochyy.mochymusic.modules.skin.SkinParser
import com.mochyy.mochymusic.modules.skin.SkinSource
import com.mochyy.mochymusic.modules.skin.appliedLook
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.net.URI
import java.net.URLEncoder
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.mochyy.mochymusic.modules.security.ModuleTraffic

internal class WebModule(
    val base: String,
    val manifest: WebModuleManifest,
    private val resources: Resources,
    // the pictures and fonts a zip brought, when it came as one
    files: File? = null,
) : SourceModule, LyricsModule, LookModule, MetadataModule, ModuleArt, ModuleFields, ModuleIdentity, SkinSource, FieldRanges {

    private val siteName = runCatching { URI(base).host }.getOrNull().orEmpty()

    val allowedHosts = com.mochyy.mochymusic.modules.security.ModuleTraffic.domains(manifest.domains) + siteName.lowercase()

    override val info = ModuleInfo(
        id = WebModuleManifest.idFor(base, manifest),
        name = manifest.name.ifBlank { siteName },
        version = manifest.version.ifBlank { "1" },
        description = manifest.description.ifBlank { resources.getString(R.string.s3_web_module_added_from, siteName) },
        author = manifest.author,
    )

    override val skin: ModuleSkin? = SkinParser.parse(
        info.id, info.name, manifest.player, manifest.font, manifest.pages, files, base,
        manifest.actions, manifest.glass, manifest.players, manifest.bar, manifest.mini,
        floating = manifest.floating, background = manifest.background, appBackground = manifest.appBackground,
        sheet = manifest.sheet, menu = manifest.menu, sheets = manifest.sheets, theme = manifest.theme,
        lockScreen = manifest.lockScreen, lockScreens = manifest.lockScreens,
        overlay = manifest.overlay, opening = manifest.opening,
    )

    override val icon: String? = resolveModuleArt(manifest.icon, files, base)

    override val banner: String? = resolveModuleArt(manifest.banner, files, base)

    override val category: String? = manifest.categoryName

    override val subcategory: String? = manifest.subcategoryName

    override val flairs: List<String> = manifest.flairNames

    override val adds: Set<ModuleFeature> = buildSet {
        if (manifest.playsSongs) add(ModuleFeature.AudioSource)
        if (manifest.hasLyrics) add(ModuleFeature.Lyrics)
        if (manifest.hasMetadata) add(ModuleFeature.Metadata)
        if (manifest.look.isNotEmpty() || skin != null || manifest.settings.any { it.changesLook }) add(ModuleFeature.Look)
    }

    // quality and atmos are the stream and mix choices for a module that plays songs, everything else is a field on its page
    private val settings = ManifestSettings(manifest, skip = if (manifest.playsSongs) setOf(QualityKey, AtmosKey) else emptySet())

    override val fields: List<ModuleField> get() = settings.fields

    override val ranges: Map<String, FieldRange> get() = settings.ranges

    override fun onFields(values: Map<String, String>) {
        if (settings.values != values) {
            matches.clear()
            misses.clear()
            directStreams.clear()
            atmosRows.clear()
        }
        settings.values = values
    }

    // the base look with whatever the picked settings lay over it, worked out again each time since a pick can change it
    override val look: Map<String, String> get() = appliedLook(settings.look(manifest.lookValues), skin)

    override val glass: SkinGlass? get() = settings.glass(skin?.glass)

    // read from resources each time so the chips follow the app's language
    override val choices: List<ModuleChoice>
        get() = if (ModuleFeature.AudioSource !in adds) emptyList() else listOf(
            ModuleChoice(
                ChoiceQuality, resources.getString(R.string.quality_module_stream),
                listOf(
                    option(OptionLossless, R.string.web_quality_lossless, R.string.web_quality_lossless_detail),
                    option(OptionHiRes, R.string.web_quality_hires, R.string.web_quality_hires_detail),
                    option(OptionHigh, R.string.web_quality_high, R.string.web_quality_high_detail),
                    option(OptionLow, R.string.web_quality_low, R.string.web_quality_low_detail),
                ),
            ),
            ModuleChoice(
                ChoiceMix, resources.getString(R.string.web_mix),
                listOf(
                    option(OptionStereo, R.string.web_mix_stereo, R.string.web_mix_stereo_detail),
                    option(OptionAtmos, R.string.web_mix_atmos, R.string.web_mix_atmos_detail),
                ),
            ),
        )

    private fun option(id: String, label: Int, detail: Int) = StreamOption(id, resources.getString(label), resources.getString(detail))

    private lateinit var host: ModuleHost
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val matches = providerCache<CatalogTrack>()
    private val misses = providerCache<Long>()

    // a search answer may already carry each song's stream, then there's no second request; keyed by what was asked too
    private val directStreams = providerCache<Pair<Long, JsonObject>>(80)

    // the songs that are an atmos mix, tidal lists those as songs of their own
    private val atmosRows = providerCache<Boolean>()

    override fun attach(host: ModuleHost) {
        this.host = host
        com.mochyy.mochymusic.modules.security.ModuleTraffic.restrict(info.id, allowedHosts, owner = base, legacy = manifest.domains.isEmpty())
    }

    fun supportIcon(url: String): ByteArray? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps || !ModuleTraffic.permits(info.id, parsed)) return null
        val response = host.http(HttpRequest(url))
        return response.body.takeIf { response.ok && it.size <= 512 * 1024 }
    }

    override fun accountState(): AccountState {
        if (httpOff) return AccountState.Expired(resources.getString(R.string.module_http_off))
        val reason = host.storage.get("unreachable") ?: return AccountState.SignedIn(NO_ACCOUNT_LABEL)
        val markedAt = host.storage.get("unreachable_at")?.toLongOrNull() ?: 0L
        // a server on this phone is usually just asleep (termux in the background), so it's tried again much sooner
        val retryMs = if (ModuleNetworkAccess.isOnThisPhone(info.id)) PhoneRetryMs else UnreachableRetryMs
        return if (System.currentTimeMillis() - markedAt < retryMs) AccountState.Expired(reason) else AccountState.SignedIn(NO_ACCOUNT_LABEL)
    }

    // a module on this phone, or one on the home network over plain http, while allow http is off in security & privacy
    private val httpOff: Boolean
        get() = !ModuleNetworkAccess.httpAllowed &&
            (ModuleNetworkAccess.isOnThisPhone(info.id) || (ModuleNetworkAccess.allows(info.id) && base.startsWith("http://", ignoreCase = true)))

    override suspend fun verifyAccount(): AccountState {
        if (httpOff) return AccountState.Expired(resources.getString(R.string.module_http_off))
        val url = WebModuleManifest.endpointUrl(base, "manifest.json")
        val response = runCatching { requests.get(url) { host.http(HttpRequest(url, headers = headers)) } }.getOrNull()
        return if (response?.ok == true) {
            host.storage.set("unreachable", null)
            AccountState.SignedIn(resources.getString(R.string.s3_web_account_answers, NO_ACCOUNT_LABEL, siteName))
        } else {
            val reason = resources.getString(R.string.s3_web_didnt_answer, siteName) +
                " (${response?.code ?: resources.getString(R.string.s3_web_offline)})"
            markUnreachable(reason)
            AccountState.Expired(reason)
        }
    }

    override fun signOut() {
        matches.clear()
        misses.clear()
        directStreams.clear()
        atmosRows.clear()
    }

    // ---- songs ----------------------------------------------------------------------------------

    override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult = diagnose(track, picks) {}

    override suspend fun diagnose(track: TrackQuery, picks: Map<String, String>, report: (DiagnosticStep) -> Unit): ResolveResult {
        if (ModuleFeature.AudioSource !in adds) return ResolveResult.Unavailable(resources.getString(R.string.s3_web_doesnt_play, info.name))
        if (httpOff) {
            report(DiagnosticStep(resources.getString(R.string.s3_web_step_find), false, resources.getString(R.string.module_http_off)))
            return ResolveResult.Unavailable(resources.getString(R.string.module_http_off))
        }
        val tier = picks[ChoiceQuality]?.takeIf { it in TidalNames } ?: OptionLossless
        // the atmos mix only when this phone can decode it, otherwise the stereo one plays instead of silence
        val atmos = picks[ChoiceMix] == OptionAtmos && DeviceDecoders.canPlay(AtmosCodec)
        val asked = "$tier|$atmos"
        val key = listOf(track.title, track.artists, track.durationMs, track.album, track.isrc, asked, settings.current()).toString()
        if (System.currentTimeMillis() - (misses[key] ?: 0L) < MissMemoryMs) {
            return ResolveResult.NotFound(resources.getString(R.string.s3_web_not_on, info.name))
        }
        val findStep = resources.getString(R.string.s3_web_step_find)
        report(DiagnosticStep(findStep, null, resources.getString(R.string.s3_web_searching, info.name)))
        val tried = mutableSetOf<String>()
        var best: SourceStream? = null
        var failure: String? = null
        suspend fun probe(row: CatalogTrack, confidence: Float) {
            if (tried.size >= 4 || !tried.add(row.id)) return
            val stream = try {
                val first = streamFor(row, tier, atmos)
                if (tier == OptionHiRes && (first == null || !DeviceDecoders.canPlay(first))) {
                    streamFor(row, OptionLossless, atmos)
                } else first
            } catch (e: java.io.IOException) {
                failure = e.message
                null
            }
            if (stream == null) {
                // forget a dead search id (they expire), or every next play keeps asking for it and fails the same way
                matches.remove(key, row)
                directStreams.remove("$asked|${row.id}")
                return
            }
            if (!DeviceDecoders.canPlay(stream)) return
            val found = stream.copy(matched = MatchedTrack(row.id, row.title, row.artist, row.album, row.durationMs, confidence))
            if (best == null || qualityRank(found) > qualityRank(requireNotNull(best))) best = found
        }
        val wanted = when {
            atmos -> 4
            tier == OptionHiRes -> 3
            tier == OptionLossless -> 2
            else -> 1
        }
        matches[key]?.let { probe(it, TrackMatcher.score(track, it)) }
        if ((best?.let(::qualityRank) ?: 0) < wanted) {
            for ((query, variant) in ProviderCatalog.variants(track)) {
                val rows = try {
                    catalog(query, tier, atmos, variant).map { it.track }
                } catch (e: java.io.IOException) {
                    failure = e.message
                    break
                }
                val ranked = TrackMatcher.ranked(variant, rows)
                val threshold = maxOf(0.72f, (ranked.firstOrNull()?.score ?: 0f) - 0.08f)
                val candidates = ranked.filter { candidate ->
                    val duration = candidate.track.durationMs
                    candidate.score >= threshold && (duration == null || track.durationMs == null ||
                        kotlin.math.abs(duration - requireNotNull(track.durationMs)) <= 5000L)
                }.sortedByDescending { (it.track.id in atmosRows) == atmos }
                for (item in candidates) {
                    probe(item.track, item.score)
                    if (tried.size >= 4 || (best?.let(::qualityRank) ?: 0) >= wanted) break
                }
                if (best != null || tried.size >= 4) break
            }
        }
        val stream = best
        if (stream == null) {
            val reason = failure ?: if (tried.isEmpty()) {
                resources.getString(R.string.s3_web_no_match, info.name)
            } else {
                resources.getString(R.string.s3_web_no_stream)
            }
            report(DiagnosticStep(findStep, false, reason))
            if (failure != null || tried.isNotEmpty()) return ResolveResult.Unavailable(reason)
            misses[key] = System.currentTimeMillis()
            return ResolveResult.NotFound(reason)
        }
        val found = stream.matched
        matches[key] = CatalogTrack(found.id, found.title, found.artist, found.album, found.durationMs, explicit = found.explicit)
        report(DiagnosticStep(findStep, true, "${found.title} · ${found.artist}"))
        report(DiagnosticStep(resources.getString(R.string.s3_web_step_stream), true, stream.qualityLabel))
        return ResolveResult.Found(stream)
    }

    private fun qualityRank(stream: SourceStream) = when {
        stream.codec == AtmosCodec -> 4
        HiResWords.containsMatchIn(stream.qualityLabel) || (stream.sampleRateHz ?: 0) > 48000 -> 3
        stream.codec in setOf("FLAC", "ALAC") || LosslessWords.containsMatchIn(stream.qualityLabel) -> 2
        else -> 1
    }

    private val requests = ProviderRequests()

    private suspend fun fetch(url: String): JsonObject {
        val response = try {
            requests.get(url) { host.http(HttpRequest(url, headers = headers)) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw java.io.IOException(resources.getString(R.string.s3_web_didnt_answer, siteName))
        }
        val root = runCatching { json.parseToJsonElement(response.text) as? JsonObject }.getOrNull()
        val error = (root?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: (root?.get("error") as? JsonObject)?.string("message")
        if (!response.ok || root == null || !error.isNullOrBlank()) {
            val message = (error ?: root?.string("message"))?.take(200)?.filterNot(Char::isISOControl)
            throw java.io.IOException(message?.takeIf { it.isNotBlank() } ?: "$siteName · HTTP ${response.code}")
        }
        return root
    }

    suspend fun search(query: String, picks: Map<String, String>, page: Pair<String, String>? = null): List<ProviderRow> =
        catalog(query, picks[ChoiceQuality] ?: OptionLossless, picks[ChoiceMix] == OptionAtmos && DeviceDecoders.canPlay(AtmosCodec), page = page)

    private suspend fun catalog(query: String, tier: String, atmos: Boolean, variant: TrackQuery? = null, page: Pair<String, String>? = null): List<ProviderRow> {
        val url = if (page != null) {
            require(page.first in setOf("album", "artist") && page.first in manifest.resourceNames)
            WebModuleManifest.endpointUrl(base, page.first, "id=${enc(page.second)}&${paramsFor(tier, atmos)}")
        } else {
            val fields = if (variant == null) "" else "&title=${enc(variant.title)}&artist=${enc(variant.artists.firstOrNull().orEmpty())}"
            WebModuleManifest.endpointUrl(base, "search", "q=${enc(query)}$fields&${paramsFor(tier, atmos)}")
        }
        val root = fetch(url)
        return tracksIn(root, "$tier|$atmos")
    }

    suspend fun exact(id: String, track: TrackQuery, picks: Map<String, String>): SourceStream? {
        val tier = picks[ChoiceQuality] ?: OptionLossless
        val atmos = picks[ChoiceMix] == OptionAtmos && DeviceDecoders.canPlay(AtmosCodec)
        val row = CatalogTrack(id, track.title, track.artists.joinToString(), track.album, track.durationMs)
        val found = streamFor(row, tier, atmos) ?: return null
        return found.copy(matched = MatchedTrack(id, row.title, row.artist, row.album, row.durationMs, 1f))
    }

    // the service's own settings as people set them (or their defaults), then the picked quality and mix in the words the service declared for them
    private fun paramsFor(tier: String, atmos: Boolean): String {
        val params = LinkedHashMap<String, String>()
        manifest.settings.forEach { setting -> setting.defaultValue?.takeIf { setting.key.isNotBlank() }?.let { params[setting.key] = it } }
        params.putAll(settings.current().filterValues { it.isNotEmpty() })
        params[manifest.setting(QualityKey)?.key ?: QualityKey] = qualityValue(tier)
        val atmosKey = manifest.setting(AtmosKey)?.key ?: AtmosKey
        val mix = atmosValue(atmos)
        if (mix != null) params[atmosKey] = mix else params.remove(atmosKey)
        return params.entries.joinToString("&") { (key, value) -> "${enc(key)}=${enc(value)}" }
    }

    // the declared option nearest the picked quality; a service that declares none gets tidal's names, which most of them use
    private fun qualityValue(tier: String): String {
        val setting = manifest.setting(QualityKey)
        val offered = setting?.values.orEmpty()
        if (offered.isEmpty()) return TidalNames.getValue(tier)
        val hiRes = offered.filter { HiResWords.containsMatchIn(it) }
        val lossless = offered.filter { LosslessWords.containsMatchIn(it) && it !in hiRes }
        val exactLossless = lossless.filterNot { it.contains("auto", ignoreCase = true) }
        val lossy = offered.filter { it !in hiRes && it !in lossless }
        val high = lossy.firstOrNull { HighWords.containsMatchIn(it) }
        return when (tier) {
            OptionHiRes -> hiRes.firstOrNull() ?: exactLossless.firstOrNull() ?: lossless.firstOrNull()
            OptionLossless -> exactLossless.firstOrNull() ?: lossless.firstOrNull() ?: hiRes.firstOrNull()
            OptionLow -> lossy.firstOrNull { LowWords.containsMatchIn(it) } ?: high
            else -> high ?: lossy.firstOrNull()
        } ?: setting?.defaultValue ?: offered.first()
    }

    // the atmos switch in the service's own words; a service with no such switch only hears about atmos when it's wanted
    private fun atmosValue(atmos: Boolean): String? {
        val setting = manifest.setting(AtmosKey)
        val offered = setting?.values.orEmpty()
        return when {
            atmos -> offered.firstOrNull { AtmosOnWords.matches(it) } ?: "auto"
            setting != null -> offered.firstOrNull { AtmosOffWords.matches(it) } ?: "0"
            else -> null
        }
    }

    private fun tracksIn(root: JsonObject, asked: String): List<ProviderRow> {
        val tracks = (root["tracks"] as? JsonArray)
            ?: (root["results"] as? JsonArray)
            ?: (root["items"] as? JsonArray)
            ?: (root["songs"] as? JsonArray)
            ?: (root["data"] as? JsonArray)
            ?: ((root["data"] as? JsonObject)?.get("tracks") as? JsonArray)
            ?: ((root["data"] as? JsonObject)?.get("items") as? JsonArray)
            ?: ((root["data"] as? JsonObject)?.get("results") as? JsonArray)
            ?: return emptyList()
        val basePath = WebModuleManifest.basePathOf(base)
        return tracks.take(80).mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            val id = t.string("id")?.takeIf { it.isNotBlank() && it.length <= 512 && it !in setOf(".", "..") } ?: return@mapNotNull null
            val duration = (t["duration"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 && it.isFinite() }
                ?.let { if (it > 10_000) it.toLong() else (it * 1000).toLong() }
            val thumbnail = permittedWebImageUrl(
                info.id, t, "artworkURL", "albumArtworkURL", "artwork", "coverUrl", "cover", "thumbnail", "image",
                relativeBase = basePath,
            )
            val artistText = t.string("artist")?.takeIf { it.isNotBlank() }
                ?: (t["artists"] as? JsonArray)?.mapNotNull { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull?.takeIf { it.isNotBlank() }
                        is JsonObject -> item.string("name")?.takeIf { it.isNotBlank() }
                        else -> null
                    }
                }?.joinToString(", ")
                ?: ""
            val track = CatalogTrack(
                id,
                (t.string("title") ?: t.string("name"))?.take(300)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                artistText.take(300),
                (t.string("album") ?: (t["album"] as? JsonObject)?.string("title") ?: (t["album"] as? JsonObject)?.string("name"))?.take(300),
                duration,
                t.string("isrc"),
                thumbnail,
                explicit = (t["explicit"] as? JsonPrimitive)?.booleanOrNull,
            )
            val directStreamUrl = extractStreamUrl(t, basePath)
            if (directStreamUrl != null) directStreams["$asked|$id"] = System.currentTimeMillis() to t
            if (t.marksAtmos()) atmosRows[id] = true else atmosRows.remove(id)
            val stream = streamOf(directStreamUrl.orEmpty(), t, id in atmosRows)
            val badge = when (if ((t["bitDepth"] as? JsonPrimitive)?.doubleOrNull == 24.0) 3 else qualityRank(stream)) {
                4 -> "Atmos"
                3 -> "Hi-Res"
                2 -> stream.codec?.takeIf { it in setOf("FLAC", "ALAC") } ?: "Lossless"
                else -> stream.codec
            }
            ProviderRow(track, badge, t.string("albumId")?.takeIf { "album" in manifest.resourceNames },
                t.string("artistId")?.takeIf { "artist" in manifest.resourceNames }, (t["explicit"] as? JsonPrimitive)?.booleanOrNull == true)
        }.distinctBy { it.track.id }
    }

    private suspend fun streamFor(track: CatalogTrack, tier: String, atmos: Boolean): SourceStream? {
        val rowIsAtmos = track.id in atmosRows
        val basePath = WebModuleManifest.basePathOf(base)
        val direct = directStreams["$tier|$atmos|${track.id}"]?.takeIf { System.currentTimeMillis() - it.first in 0..60000 }?.second
        if (direct != null) {
            if ((direct["encrypted"] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull !in setOf(null, "", "false", "none")) } == true) return null
            val url = extractStreamUrl(direct, basePath)?.toHttpUrlOrNull()
                ?.takeIf { ModuleTraffic.permits(info.id, it) }?.toString()
            if (url != null) return streamOf(url, direct, rowIsAtmos)
        }
        val endpoint = WebModuleManifest.endpointUrl(base, "stream/${enc(track.id)}", paramsFor(tier, atmos))
        // Probe with Range so direct audio/FLAC proxies return only a tiny slice while JSON APIs ignore Range and return full JSON
        val response = try {
            requests.get(endpoint) { host.http(HttpRequest(endpoint, headers = headers + ("Range" to "bytes=0-65535"))) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw java.io.IOException(resources.getString(R.string.s3_web_didnt_answer, siteName))
        }
        if (!response.ok) return null
        val contentType = response.headers["content-type"]?.lowercase().orEmpty()
        val isDirectAudio = contentType.startsWith("audio/") ||
            "mpegurl" in contentType ||
            "dash+xml" in contentType ||
            ("octet-stream" in contentType && looksLikeAudio(response.body)) ||
            looksLikeAudio(response.body)
        if (isDirectAudio) {
            val parsed = endpoint.toHttpUrlOrNull()?.takeIf { ModuleTraffic.permits(info.id, it) } ?: return null
            val format = when {
                "mpegurl" in contentType || ".m3u8" in endpoint -> StreamFormat.Hls
                "dash+xml" in contentType || ".mpd" in endpoint -> StreamFormat.Dash
                else -> StreamFormat.Progressive
            }
            val codec = sniffAudioCodec(contentType, response.body)
            val label = codec ?: resources.getString(R.string.s3_web_stream_fallback)
            return SourceStream(
                url = parsed.toString(),
                format = format,
                sourceLabel = info.name,
                qualityLabel = label,
                codec = codec,
                matched = MatchedTrack("", "", "", null, null, 0f),
            )
        }
        val answer = runCatching { json.parseToJsonElement(response.text) as? JsonObject }.getOrNull() ?: return null
        val error = (answer["error"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: (answer["error"] as? JsonObject)?.string("message")
        if (!error.isNullOrBlank()) throw java.io.IOException(error.take(200).filterNot(Char::isISOControl))
        if ((answer["encrypted"] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull !in setOf(null, "", "false", "none")) } == true) return null
        val nestedStream = ((answer["streams"] as? JsonArray)?.firstOrNull() as? JsonObject) ?: (answer["data"] as? JsonObject) ?: answer
        val url = (extractStreamUrl(answer, basePath) ?: extractStreamUrl(nestedStream, basePath))
            ?.toHttpUrlOrNull()
            ?.takeIf { ModuleTraffic.permits(info.id, it) }?.toString() ?: return null
        val streamHeaders = extractStreamHeaders(nestedStream) + extractStreamHeaders(answer)
        return streamOf(url, nestedStream, rowIsAtmos, streamHeaders)
    }

    private fun extractStreamUrl(obj: JsonObject, basePath: String): String? {
        val raw = listOf("streamURL", "url", "streamUrl", "stream_url", "audioUrl", "directUrl")
            .firstNotNullOfOrNull { obj.string(it)?.takeIf { v -> v.isNotBlank() } }
            ?: return null
        return resolveRelativeUrl(basePath, raw)
    }

    private fun extractStreamHeaders(obj: JsonObject): Map<String, String> {
        val raw = obj["headers"] as? JsonObject ?: return emptyMap()
        val mapped = raw.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap()
        return ModuleSanitizer.sanitizeHeaders(mapped)
    }

    private fun resolveRelativeUrl(basePath: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        if (trimmed.startsWith("/")) {
            val origin = runCatching {
                val u = URI(basePath)
                URI(u.scheme, u.userInfo, u.host, u.port, null, null, null).toString().trimEnd('/')
            }.getOrNull() ?: basePath
            return "$origin$trimmed"
        }
        return "$basePath/$trimmed"
    }

    private fun looksLikeAudio(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // FLAC ("fLaC"), OGG ("OggS"), ID3 ("ID3"), MPEG sync (0xFF 0xE0+), MP4/M4A ("ftyp" at offset 4)
        return (b0 == 'f'.code && b1 == 'L'.code && b2 == 'a'.code && b3 == 'C'.code) ||
            (b0 == 'O'.code && b1 == 'g'.code && b2 == 'g'.code && b3 == 'S'.code) ||
            (b0 == 'I'.code && b1 == 'D'.code && b2 == '3'.code) ||
            (b0 == 0xFF && (b1 and 0xE0) == 0xE0) ||
            (bytes.size >= 8 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() && bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte())
    }

    private fun sniffAudioCodec(contentType: String, bytes: ByteArray): String? = when {
        "flac" in contentType || (bytes.size >= 4 && bytes[0] == 'f'.code.toByte() && bytes[1] == 'L'.code.toByte()) -> "FLAC"
        "alac" in contentType -> "ALAC"
        "opus" in contentType -> "Opus"
        "ogg" in contentType -> "Opus"
        "mpeg" in contentType || "mp3" in contentType || (bytes.size >= 3 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) -> "MP3"
        "mp4" in contentType || "aac" in contentType || "m4a" in contentType -> "AAC"
        else -> null
    }

    private fun streamOf(url: String, answer: JsonObject, rowIsAtmos: Boolean, extraHeaders: Map<String, String> = emptyMap()): SourceStream {
        val stated = listOfNotNull(answer.string("manifest"), answer.string("mediaType"), answer.string("format")).joinToString(" ").lowercase()
        val format = when {
            "hls" in stated || "m3u8" in stated || ".m3u8" in url -> StreamFormat.Hls
            "dash" in stated || "mpd" in stated || ".mpd" in url -> StreamFormat.Dash
            else -> StreamFormat.Progressive
        }
        val named = codecName(answer.string("codec") ?: answer.string("fileCodec") ?: answer.string("format") ?: url.substringBefore('?').substringAfterLast('.', ""))
        // an atmos dash stream often names no codec at all, only its mix says what it is
        val codec = if ((rowIsAtmos || answer.marksAtmos()) && (named == null || named == "E-AC-3")) AtmosCodec else named
        // some services only write "24-bit 96 kHz" in their quality text, and the decoder check needs the rate
        val qualityText = listOfNotNull(answer.string("quality"), answer.string("streamQuality"), answer.string("audioQuality")).joinToString(" ")
        val rate = (answer["sampleRate"] as? JsonPrimitive)?.doubleOrNull?.let { if (it < 1000) (it * 1000).toInt() else it.toInt() }
            ?: KhzLabel.find(qualityText)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000).toInt() }
        val bits = (answer["bitDepth"] as? JsonPrimitive)?.doubleOrNull?.toInt()
            ?: BitsLabel.find(qualityText)?.groupValues?.get(1)?.toIntOrNull()
        val quality = listOfNotNull(answer.string("quality"), answer.string("audioQuality")).firstOrNull { it.isNotBlank() }
        val label = quality ?: listOfNotNull(codec, bits?.let { "$it-bit" }, rate?.let { "${it / 1000.0} kHz".replace(".0 ", " ") }).joinToString(" · ").ifEmpty { resources.getString(R.string.s3_web_stream_fallback) }
        return SourceStream(
            url = url,
            format = format,
            headers = extraHeaders,
            sourceLabel = info.name,
            qualityLabel = label,
            codec = codec,
            sampleRateHz = rate,
            matched = MatchedTrack("", "", "", null, null, 0f),
        )
    }

    private fun codecName(raw: String): String? = when (raw.lowercase().trim()) {
        "flac" -> "FLAC"
        "alac" -> "ALAC"
        "aac", "mp4a", "m4a", "mp4" -> "AAC"
        "opus", "webm" -> "Opus"
        "mp3", "mpeg" -> "MP3"
        // the player's badge names, so the decoder check and the badge read the same word
        "eac3-joc", "eac3_joc", "ec3-joc", "ec+3", "atmos" -> AtmosCodec
        "eac3", "ec-3", "e-ac-3" -> "E-AC-3"
        "ac3", "ac-3" -> "AC-3"
        else -> null
    }

    // atmos shows up in a flag, a mix list, or a quality name, depending on the service and on row or stream
    private fun JsonObject.marksAtmos(): Boolean {
        if ((this["atmos"] as? JsonPrimitive)?.booleanOrNull == true) return true
        val modes = (this["audioModes"] as? JsonArray)?.joinToString(" ") { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
        val text = listOfNotNull(string("audioMode"), modes, string("audioQuality"), string("quality"), string("streamQuality"), string("codec"), string("format"))
        return AtmosWords.containsMatchIn(text.joinToString(" "))
    }

    // ---- lyrics ---------------------------------------------------------------------------------

    override suspend fun lyrics(track: TrackQuery): String? {
        if (ModuleFeature.Lyrics !in adds) return null
        val url = WebModuleManifest.endpointUrl(base, "lyrics", songParams(track))
        val response = runCatching { requests.get(url) { host.http(HttpRequest(url, headers = headers)) } }.getOrNull()
        if (response == null || !response.ok) return null
        val answer = runCatching { json.parseToJsonElement(response.text) as? JsonObject }.getOrNull()
            ?: return response.text.takeIf { it.isNotBlank() && !it.trimStart().startsWith("{") }
        // timed lyrics first, plain ones when that's all there is
        return listOf("syncedLyrics", "lrc", "lyrics", "plainLyrics").firstNotNullOfOrNull { answer.string(it)?.takeIf(String::isNotBlank) }
    }

    // ---- song facts -----------------------------------------------------------------------------

    override suspend fun metadata(track: TrackQuery): TrackMetadata? {
        if (ModuleFeature.Metadata !in adds) return null
        val url = WebModuleManifest.endpointUrl(base, "metadata", songParams(track))
        val response = runCatching { requests.get(url) { host.http(HttpRequest(url, headers = headers)) } }.getOrNull()
        if (response == null || !response.ok) return null
        val o = runCatching { json.parseToJsonElement(response.text) as? JsonObject }.getOrNull() ?: return null
        val found = TrackMetadata(
            album = o.string("album"),
            releaseDate = o.string("releaseDate") ?: o.string("released") ?: o.string("year"),
            genres = o.list("genres").ifEmpty { listOfNotNull(o.string("genre")) },
            writers = o.list("writers"),
            producers = o.list("producers"),
            label = o.string("label"),
            about = o.string("about") ?: o.string("description"),
            coverUrl = permittedWebImageUrl(info.id, o, "coverUrl", "cover", "artwork", "artworkURL", "albumArtworkURL"),
            isrc = o.string("isrc"),
        )
        // an answer with nothing in it is the same as not knowing the song
        return found.takeIf { it != TrackMetadata() }
    }

    // what the song is, the way the lyrics and facts calls send it, followed by the module's own settings
    private fun songParams(track: TrackQuery): String = buildList {
        add("title=${enc(track.title)}")
        add("artist=${enc(track.artists.joinToString(", "))}")
        track.album?.let { add("album=${enc(it)}") }
        track.durationMs?.let { add("duration=${it / 1000}") }
        track.isrc?.let { add("isrc=${enc(it)}") }
        settings.current().forEach { (key, value) -> if (value.isNotEmpty()) add("${enc(key)}=${enc(value)}") }
    }.joinToString("&")

    // a list of names, or one string with commas in it, the way services write them
    private fun JsonObject.list(name: String): List<String> = when (val value = this[name]) {
        is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        is JsonPrimitive -> value.contentOrNull?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        else -> emptyList()
    }

    private fun markUnreachable(reason: String) {
        host.storage.set("unreachable", reason)
        host.storage.set("unreachable_at", System.currentTimeMillis().toString())
    }

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private companion object {
        const val MissMemoryMs = 30L * 60 * 1000
        const val UnreachableRetryMs = 10L * 60 * 1000
        const val PhoneRetryMs = 15_000L
        val headers = mapOf("Accept" to "application/json", "User-Agent" to "Mochy")

        // the id the audio quality page looks for to list a module's qualities
        const val ChoiceQuality = "quality"
        const val OptionLossless = "lossless"
        const val OptionHiRes = "hires"
        const val OptionHigh = "high"
        const val OptionLow = "low"
        const val ChoiceMix = "mix"
        const val OptionStereo = "stereo"
        const val OptionAtmos = "atmos"

        const val QualityKey = "quality"
        const val AtmosKey = "atmos"
        const val AtmosCodec = "DOLBY ATMOS"

        val TidalNames = mapOf(OptionLossless to "LOSSLESS", OptionHiRes to "HI_RES_LOSSLESS", OptionHigh to "HIGH", OptionLow to "LOW")
        val HiResWords = Regex("""hi[-_ ]?res|24[-_ ]?bit|max|\buhd\b""", RegexOption.IGNORE_CASE)
        val LosslessWords = Regex("""lossless|flac|alac|hi[-_ ]?fi|\bcd\b|\bhd\b|16[-_ ]?bit""", RegexOption.IGNORE_CASE)
        val HighWords = Regex("""high|320|256|normal|standard""", RegexOption.IGNORE_CASE)
        val LowWords = Regex("""low|96|128|min""", RegexOption.IGNORE_CASE)
        val AtmosOnWords = Regex("""auto|on|1|true|yes|always""", RegexOption.IGNORE_CASE)
        val AtmosOffWords = Regex("""off|0|false|no|none|never|stereo""", RegexOption.IGNORE_CASE)
        val AtmosWords = Regex("""atmos|joc|ec\+3""", RegexOption.IGNORE_CASE)
        val KhzLabel = Regex("""([\d.]+)\s*kHz""", RegexOption.IGNORE_CASE)
        val BitsLabel = Regex("""(\d{2})\s*-?\s*bit""", RegexOption.IGNORE_CASE)
    }
}

internal fun permittedWebImageUrl(moduleId: String, obj: JsonObject, vararg keys: String, relativeBase: String? = null): String? =
    keys.firstNotNullOfOrNull { key ->
        val raw = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@firstNotNullOfOrNull null
        val resolved = when {
            raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
            raw.startsWith("//") -> "https:$raw"
            relativeBase != null && raw.startsWith("/") -> {
                val origin = runCatching {
                    val u = URI(relativeBase)
                    URI(u.scheme, u.userInfo, u.host, u.port, null, null, null).toString().trimEnd('/')
                }.getOrNull() ?: relativeBase
                "$origin$raw"
            }
            else -> raw
        }
        resolved.toHttpUrlOrNull()
            ?.takeIf { it.isHttps && ModuleTraffic.permits(moduleId, it) }
            ?.toString()
    }
