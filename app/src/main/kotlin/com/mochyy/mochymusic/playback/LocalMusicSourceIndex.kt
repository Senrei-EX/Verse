package com.mochyy.mochymusic.playback

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.constants.LocalSourceQualityTier
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.FormatEntity
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.importer.DeviceMusicScanner
import com.mochyy.mochymusic.importer.LocalFileNames
import com.mochyy.mochymusic.importer.LocalFolderPaths
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.text.Normalizer
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LocalMusicSourceEntryPoint {
    fun localMusicSourceIndex(): LocalMusicSourceIndex
}

@Immutable
data class IndexedLocalTrack(
    val uri: String,
    val displayName: String,
    val relativePath: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val mimeType: String,
    val extension: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int?,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val normalizedTitle: String,
    val versionTags: Set<String>,
) {
    val isAlac: Boolean
        get() = extension in Mp4Extensions && bitrateKbps >= 500

    val isLossless: Boolean
        get() = extension in LosslessExtensions ||
            isAlac ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("wav", ignoreCase = true) ||
            mimeType.contains("alac", ignoreCase = true)

    val qualityLabel: String
        get() {
            val codec = if (isAlac) "ALAC" else extension.uppercase(Locale.US).ifBlank { "AUDIO" }
            return when {
                isLossless && sampleRateHz != null && sampleRateHz > 0 -> {
                    val khz = sampleRateHz / 1000.0
                    val khzText = if (sampleRateHz % 1000 == 0) "${sampleRateHz / 1000} kHz" else String.format(Locale.US, "%.1f kHz", khz)
                    "$codec · $khzText"
                }
                bitrateKbps > 0 -> "$codec · $bitrateKbps kbps"
                else -> codec
            }
        }

    companion object {
        private val LosslessExtensions = setOf("flac", "wav", "alac", "aif", "aiff", "wv", "ape")
        private val Mp4Extensions = setOf("m4a", "mp4")
    }
}

@Immutable
data class LocalIndexStatus(
    val indexedCount: Int = 0,
    val mappedCount: Int = 0,
    val ignoredCount: Int = 0,
    val scanning: Boolean = false,
)

@Immutable
data class LocalMapCandidate(
    val song: Song,
    val track: IndexedLocalTrack,
)

@Immutable
data class LocalMapScanResult(
    val candidates: List<LocalMapCandidate>,
    val eligibleCatalogSongs: Int,
    val skippedDuration: Int,
    val skippedQuality: Int,
    val skippedArtistOrVersion: Int,
    val skippedNoTitle: Int,
)

@Singleton
class LocalMusicSourceIndex @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()
    private val stateLock = Any()

    private val indexFile get() = File(context.filesDir, "local_music_source_index.json")
    private val ignoredFile get() = File(context.filesDir, "local_music_source_ignored.json")
    private val mappedFile get() = File(context.filesDir, "local_music_source_mapped.json")

    @Volatile
    private var loadedFromDisk = false

    @Volatile
    private var byTitle: Map<String, List<IndexedLocalTrack>> = emptyMap()

    @Volatile
    private var indexedCount: Int = 0

    @Volatile
    private var ignoredIds: Set<String> = emptySet()

    @Volatile
    private var mappedIds: Set<String> = emptySet()

    private val _status = MutableStateFlow(LocalIndexStatus())
    val status: StateFlow<LocalIndexStatus> = _status.asStateFlow()

    fun warmUpAsync() {
        scope.launch {
            ensureLoaded()
            refreshIndex(force = false)
        }
    }

    fun isMapped(songId: String): Boolean = songId in mappedIds
    fun isIgnored(songId: String): Boolean = songId in ignoredIds

    suspend fun refreshIndex(force: Boolean = false): Int = withContext(Dispatchers.IO) {
        ensureLoaded()
        if (!DeviceMusicScanner.hasAccess(context)) {
            emitStatus(scanning = false)
            return@withContext indexedCount
        }
        if (!force && scanMutex.isLocked) return@withContext indexedCount
        scanMutex.withLock {
            emitStatus(scanning = true)
            try {
                val cachedByKey = HashMap<String, IndexedLocalTrack>(indexedCount * 2 + 16)
                byTitle.values.forEach { list ->
                    list.forEach { track -> cachedByKey[track.uri] = track }
                }

                val collections: List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val volumes = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrNull().orEmpty()
                    if (volumes.isNotEmpty()) {
                        volumes.sortedBy { if (it == MediaStore.VOLUME_EXTERNAL_PRIMARY) 0 else 1 }
                            .map { MediaStore.Audio.Media.getContentUri(it) }
                    } else {
                        listOf(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
                    }
                } else {
                    listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
                }

                val projectionList = mutableListOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.MIME_TYPE,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    projectionList += MediaStore.Audio.Media.RELATIVE_PATH
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    projectionList += MediaStore.Audio.Media.BITRATE
                }
                val projection = projectionList.toTypedArray()

                val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR (" +
                    "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
                    "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
                    "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0)) AND " +
                    "${MediaStore.Audio.Media.DURATION} >= 15000"

                val verseExportMarker = VerseMusicSubfolder.lowercase(Locale.US)
                val seenUris = HashSet<String>()
                val tracks = ArrayList<IndexedLocalTrack>()
                var changed = false

                for (collection in collections) {
                    try {
                        context.contentResolver.query(
                            collection,
                            projection,
                            selection,
                            null,
                            "${MediaStore.Audio.Media.DATE_MODIFIED} DESC",
                        )?.use { cursor ->
                            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                            val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                            } else -1
                            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                            } else -1

                            while (cursor.moveToNext()) {
                                val displayName = cursor.getString(nameCol).orEmpty()
                                val mimeType = cursor.getString(mimeCol).orEmpty()
                                if (!LocalFileNames.canPlay(displayName, mimeType.ifBlank { null })) continue

                                val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                                val relLower = relPath.lowercase(Locale.US)
                                // Strictly restrict indexing to /Music (+ all subfolders inside /Music), excluding Verse's own auto-export folder
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isInsideMusicFolder(relPath)) continue
                                if (relLower.contains(verseExportMarker)) continue

                                val id = cursor.getLong(idCol)
                                val uri = ContentUris.withAppendedId(collection, id).toString()
                                if (!seenUris.add(uri)) continue

                                val durationMs = cursor.getLong(durationCol)
                                if (durationMs < 15_000L) continue
                                val sizeBytes = cursor.getLong(sizeCol)
                                val dateModified = cursor.getLong(modifiedCol)

                                val existing = cachedByKey[uri]
                                if (!force && existing != null && existing.dateModifiedSec == dateModified && existing.sizeBytes == sizeBytes) {
                                    tracks += existing
                                    continue
                                }

                                changed = true
                                val extension = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                                val guessed = LocalFileNames.guess(displayName)
                                val rawTitle = cursor.getString(titleCol)
                                    ?.trim()
                                    ?.takeIf { it.isNotEmpty() && !it.equals(MediaStore.UNKNOWN_STRING, ignoreCase = true) }
                                    ?: guessed.title
                                val rawArtist = cursor.getString(artistCol)
                                    ?.trim()
                                    ?.takeIf { it.isNotEmpty() && !it.equals(MediaStore.UNKNOWN_STRING, ignoreCase = true) }
                                    ?: guessed.artist.orEmpty()

                                val normalizedTitle = normalizeTitle(rawTitle)
                                if (normalizedTitle.isBlank()) continue
                                val versionTags = extractVersionTags(rawTitle)

                                val isLossless = extension in setOf("flac", "wav", "alac", "aif", "aiff", "wv", "ape") ||
                                    mimeType.contains("flac", ignoreCase = true) ||
                                    mimeType.contains("wav", ignoreCase = true) ||
                                    mimeType.contains("alac", ignoreCase = true)

                                var bitrateBps = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0
                                var sampleRateHz: Int? = null
                                // Only open the file when MediaStore has no bitrate for a lossy track
                                if (!isLossless && bitrateBps <= 0) {
                                    val probed = probeAudioMetrics(Uri.parse(uri))
                                    if (probed.first > 0) bitrateBps = probed.first
                                    sampleRateHz = probed.second
                                }
                                if (bitrateBps <= 0 && sizeBytes > 0 && durationMs > 0) {
                                    bitrateBps = ((sizeBytes * 8_000L) / durationMs).toInt()
                                }
                                val bitrateKbps = (bitrateBps + 500) / 1000

                                tracks += IndexedLocalTrack(
                                    uri = uri,
                                    displayName = displayName,
                                    relativePath = relPath,
                                    title = rawTitle,
                                    artist = rawArtist,
                                    durationSec = ((durationMs + 500L) / 1000L).toInt(),
                                    mimeType = mimeType.ifBlank { mimeFallback(extension) },
                                    extension = extension,
                                    bitrateKbps = bitrateKbps,
                                    sampleRateHz = sampleRateHz,
                                    sizeBytes = sizeBytes,
                                    dateModifiedSec = dateModified,
                                    normalizedTitle = normalizedTitle,
                                    versionTags = versionTags,
                                )
                            }
                        }
                    } catch (e: Exception) {
                        Timber.w(e, "LocalMusicSourceIndex scan failed for $collection")
                    }
                }

                val rebuilt = tracks.groupBy { it.normalizedTitle }
                synchronized(stateLock) {
                    byTitle = rebuilt
                    indexedCount = tracks.size
                }
                if (changed || tracks.size != cachedByKey.size || !indexFile.exists()) {
                    saveIndex(tracks)
                }
                // Reconcile mappedIds with Room so songs mapped before the withTransaction fix are recovered automatically
                runCatching {
                    val indexedUris = tracks.mapTo(HashSet(tracks.size * 2 + 1)) { it.uri }
                    val dbSongs = database.allSongs().first()
                    val activeLocalMapped = dbSongs
                        .filter { !it.id.startsWith("LOCAL_") && it.song.isLocal && it.song.isDownloaded && it.song.localUri in indexedUris }
                        .mapTo(HashSet()) { it.id }
                    val stillLinked = dbSongs
                        .filter { it.song.isLocal && it.song.isDownloaded }
                        .mapTo(HashSet()) { it.id }
                    synchronized(stateLock) {
                        val reconciled = (mappedIds.intersect(stillLinked)) + activeLocalMapped
                        if (reconciled != mappedIds) {
                            mappedIds = reconciled
                            saveStringSet(mappedFile, mappedIds)
                        }
                    }
                }
                emitStatus(scanning = false)
                tracks.size
            } catch (e: Exception) {
                Timber.w(e, "LocalMusicSourceIndex refresh failed")
                emitStatus(scanning = false)
                indexedCount
            }
        }
    }

    /**
     * Non-blocking O(1) lookup from the pre-indexed RAM map.
     * Strict 4-rule match: normalized title, version-tag guard, artist overlap, and ±2s duration.
     */
    fun findBestMatch(
        songId: String,
        title: String,
        artists: List<String>,
        durationSec: Int,
        tier: LocalSourceQualityTier,
    ): IndexedLocalTrack? {
        if (songId in ignoredIds || durationSec <= 0 || title.isBlank()) return null
        val normTitle = normalizeTitle(title)
        if (normTitle.isBlank()) return null
        val candidates = byTitle[normTitle] ?: return null
        val targetVersions = extractVersionTags(title)
        val targetArtists = artists
            .flatMap { splitArtists(it) }
            .filter { it.isNotEmpty() }
            .toSet()

        var best: IndexedLocalTrack? = null
        var bestRank = Int.MIN_VALUE
        for (track in candidates) {
            // Rule 2: Version-tag guard (live/remix/acoustic/instrumental must match identically)
            if (track.versionTags != targetVersions) continue
            // Rule 4: Strict ±2 second duration tolerance
            if (abs(track.durationSec - durationSec) > MAX_DURATION_DELTA_SEC) continue
            // Quality tier check
            if (!passesTier(track, tier)) continue
            // Rule 3: Artist overlap check
            if (targetArtists.isNotEmpty() && !artistsMatch(targetArtists, track)) continue

            val rank = qualityRank(track)
            if (rank > bestRank) {
                bestRank = rank
                best = track
            }
        }
        return best
    }

    suspend fun scanCandidateMatches(tier: LocalSourceQualityTier): List<LocalMapCandidate> =
        scanCandidateMatchesWithDiagnostics(tier).candidates

    suspend fun scanCandidateMatchesWithDiagnostics(tier: LocalSourceQualityTier): LocalMapScanResult = withContext(Dispatchers.IO) {
        ensureLoaded()
        refreshIndex(force = false)
        val all = database.allSongs().first()
        val ignored = ignoredIds
        val candidates = ArrayList<LocalMapCandidate>()
        var eligible = 0
        var skippedDuration = 0
        var skippedQuality = 0
        var skippedArtistOrVersion = 0
        var skippedNoTitle = 0

        for (song in all) {
            val entity = song.song
            if (entity.id.startsWith("LOCAL_")) continue
            if (entity.isLocal || entity.isDownloaded) continue
            if (entity.id in ignored || entity.duration <= 0) continue
            eligible++
            val artistNames = song.artists.map { it.name }
            val match = findBestMatch(
                songId = entity.id,
                title = entity.title,
                artists = artistNames,
                durationSec = entity.duration,
                tier = tier,
            )
            if (match != null) {
                candidates += LocalMapCandidate(song = song, track = match)
                continue
            }
            val normTitle = normalizeTitle(entity.title)
            val titleMatches = if (normTitle.isBlank()) null else byTitle[normTitle]
            if (titleMatches.isNullOrEmpty()) {
                skippedNoTitle++
                continue
            }
            val targetVersions = extractVersionTags(entity.title)
            val targetArtists = artistNames
                .flatMap { splitArtists(it) }
                .filter { it.isNotEmpty() }
                .toSet()
            val byArtistAndVersion = titleMatches.filter { track ->
                track.versionTags == targetVersions &&
                    (targetArtists.isEmpty() || artistsMatch(targetArtists, track))
            }
            if (byArtistAndVersion.isEmpty()) {
                skippedArtistOrVersion++
                continue
            }
            val byDuration = byArtistAndVersion.filter { track ->
                abs(track.durationSec - entity.duration) <= MAX_DURATION_DELTA_SEC
            }
            if (byDuration.isEmpty()) {
                skippedDuration++
            } else {
                skippedQuality++
            }
        }
        LocalMapScanResult(
            candidates = candidates.sortedBy { it.song.song.title.lowercase(Locale.getDefault()) },
            eligibleCatalogSongs = eligible,
            skippedDuration = skippedDuration,
            skippedQuality = skippedQuality,
            skippedArtistOrVersion = skippedArtistOrVersion,
            skippedNoTitle = skippedNoTitle,
        )
    }

    suspend fun applyMappings(candidates: List<LocalMapCandidate>): Int = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext 0
        ensureLoaded()
        val folders = LocalFolderPaths.resolve(context, candidates.map { it.track.uri })
        val now = LocalDateTime.now()
        val addedIds = HashSet<String>(candidates.size)
        database.withTransaction {
            candidates.forEach { (song, track) ->
                val resolvedFolder = folders[track.uri]?.takeIf { it.isNotBlank() }
                    ?: if (track.relativePath.isNotBlank()) "primary:${track.relativePath.trimEnd('/')}" else ""
                update(
                    song.song.copy(
                        isLocal = true,
                        localUri = track.uri,
                        localFolder = resolvedFolder,
                        isDownloaded = true,
                        dateDownload = now,
                    ),
                )
                upsert(
                    FormatEntity(
                        id = song.id,
                        itag = 0,
                        mimeType = track.mimeType,
                        codecs = track.extension.uppercase(Locale.US),
                        bitrate = track.bitrateKbps * 1000,
                        sampleRate = track.sampleRateHz,
                        contentLength = track.sizeBytes,
                        loudnessDb = null,
                        playbackUrl = null,
                    ),
                )
                addedIds += song.id
            }
        }
        synchronized(stateLock) {
            mappedIds = mappedIds + addedIds
            saveStringSet(mappedFile, mappedIds)
        }
        emitStatus(scanning = false)
        addedIds.size
    }

    suspend fun ignoreAndUnmap(songId: String): Boolean = withContext(Dispatchers.IO) {
        ensureLoaded()
        var wasMapped: Boolean
        synchronized(stateLock) {
            ignoredIds = ignoredIds + songId
            saveStringSet(ignoredFile, ignoredIds)
            wasMapped = songId in mappedIds
            if (wasMapped) {
                mappedIds = mappedIds - songId
                saveStringSet(mappedFile, mappedIds)
            }
        }
        if (wasMapped) {
            database.song(songId).first()?.let { song ->
                database.withTransaction {
                    update(
                        song.song.copy(
                            isLocal = false,
                            localUri = null,
                            localFolder = null,
                            isDownloaded = false,
                            dateDownload = null,
                        ),
                    )
                }
            }
        }
        emitStatus(scanning = false)
        wasMapped
    }

    suspend fun unmapAll(): Int = withContext(Dispatchers.IO) {
        ensureLoaded()
        val ids = synchronized(stateLock) { mappedIds.toList() }
        if (ids.isEmpty()) return@withContext 0
        val songs = database.getSongsByIds(ids)
        database.withTransaction {
            songs.forEach { song ->
                update(
                    song.song.copy(
                        isLocal = false,
                        localUri = null,
                        localFolder = null,
                        isDownloaded = false,
                        dateDownload = null,
                    ),
                )
            }
        }
        synchronized(stateLock) {
            mappedIds = emptySet()
            saveStringSet(mappedFile, mappedIds)
        }
        emitStatus(scanning = false)
        songs.size
    }

    suspend fun clearIgnored() = withContext(Dispatchers.IO) {
        ensureLoaded()
        synchronized(stateLock) {
            ignoredIds = emptySet()
            saveStringSet(ignoredFile, ignoredIds)
        }
        emitStatus(scanning = false)
    }

    private fun ensureLoaded() {
        if (loadedFromDisk) return
        synchronized(stateLock) {
            if (loadedFromDisk) return
            ignoredIds = loadStringSet(ignoredFile)
            mappedIds = loadStringSet(mappedFile)
            val tracks = loadIndex()
            byTitle = tracks.groupBy { it.normalizedTitle }
            indexedCount = tracks.size
            loadedFromDisk = true
        }
        emitStatus(scanning = false)
    }

    private fun emitStatus(scanning: Boolean) {
        _status.value = LocalIndexStatus(
            indexedCount = indexedCount,
            mappedCount = mappedIds.size,
            ignoredCount = ignoredIds.size,
            scanning = scanning,
        )
    }

    private fun probeAudioMetrics(uri: Uri): Pair<Int, Int?> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            val sampleRate = if (Build.VERSION.SDK_INT >= 31) {
                runCatching {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                }.getOrNull()
            } else null
            bitrate to sampleRate
        } catch (_: Exception) {
            0 to null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun passesTier(track: IndexedLocalTrack, tier: LocalSourceQualityTier): Boolean = when (tier) {
        LocalSourceQualityTier.LOSSLESS_ONLY -> track.isLossless
        LocalSourceQualityTier.STRICT_320 -> track.isLossless || track.bitrateKbps >= 310
        LocalSourceQualityTier.SMART_HIGH -> when {
            track.isLossless -> true
            track.extension in setOf("opus", "ogg") || track.mimeType.contains("opus", ignoreCase = true) ->
                track.bitrateKbps >= 160
            track.extension in setOf("m4a", "aac", "mp4") ||
                track.mimeType.contains("mp4", ignoreCase = true) ||
                track.mimeType.contains("aac", ignoreCase = true) ->
                track.bitrateKbps >= 250
            track.extension == "mp3" || track.mimeType.contains("mpeg", ignoreCase = true) ->
                track.bitrateKbps >= 310
            else -> track.bitrateKbps >= 310
        }
    }

    private fun qualityRank(track: IndexedLocalTrack): Int = when {
        track.isLossless -> 10_000 + track.bitrateKbps
        track.extension in setOf("m4a", "aac", "mp4") -> 3_000 + track.bitrateKbps
        track.extension == "mp3" -> 2_000 + track.bitrateKbps
        track.extension in setOf("opus", "ogg") -> 1_500 + track.bitrateKbps
        else -> 1_000 + track.bitrateKbps
    }

    private fun artistsMatch(targetArtists: Set<String>, track: IndexedLocalTrack): Boolean {
        val localRaw = track.artist.ifBlank {
            track.displayName.substringBeforeLast('.').substringBefore(" - ", "")
        }
        val localArtists = splitArtists(localRaw)
        if (localArtists.isEmpty()) return false
        return localArtists.any { local ->
            val localCompact = local.replace(" ", "")
            targetArtists.any { target ->
                val targetCompact = target.replace(" ", "")
                local == target ||
                    (localCompact.length >= 2 && localCompact == targetCompact) ||
                    (local.length >= 4 && target.contains(local)) ||
                    (target.length >= 4 && local.contains(target))
            }
        }
    }

    private fun splitArtists(raw: String): List<String> =
        normalizeUnicode(raw.lowercase(Locale.ROOT))
            .replace(ArtistNoiseSuffixRegex, " ")
            .replace(ApostropheRegex, "")
            .replace(AbbrevDotsRegex) { it.value.replace(".", "") }
            .split(ArtistSplitRegex)
            .map { it.replace(NonWordRegex, " ").trim().replace(MultiSpaceRegex, " ") }
            .filter { it.isNotBlank() && it != "unknown artist" && it != "unknown" }

    private fun normalizeTitle(raw: String): String {
        var s = normalizeUnicode(raw.lowercase(Locale.ROOT))
        s = s.replace(TrackPrefixRegex, "")
        s = s.replace(NoiseParensRegex, " ")
        s = s.replace(DashNoiseSuffixRegex, " ")
        s = s.replace(FeatSuffixRegex, " ")
        s = s.replace("&", " and ")
        s = s.replace(ApostropheRegex, "")
        s = s.replace(AbbrevDotsRegex) { it.value.replace(".", "") }
        s = s.replace(NonWordRegex, " ")
        return s.replace(MultiSpaceRegex, " ").trim()
    }

    private fun extractVersionTags(raw: String): Set<String> {
        val lower = normalizeUnicode(raw.lowercase(Locale.ROOT))
        val found = HashSet<String>()
        for ((key, regex) in VersionTagPatterns) {
            if (regex.containsMatchIn(lower)) found += key
        }
        return found
    }

    // NFKC normalizes full-width CJK forms; stripping only Latin combining marks preserves Japanese dakuten, Hangul, Arabic, Thai, Cyrillic, etc.; NFC recomposes cleanly
    private fun normalizeUnicode(input: String): String {
        val compat = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val stripped = Normalizer.normalize(compat, Normalizer.Form.NFD).replace(CombiningMarksRegex, "")
        return Normalizer.normalize(stripped, Normalizer.Form.NFC)
    }

    private fun mimeFallback(ext: String): String = when (ext) {
        "flac" -> "audio/flac"
        "m4a", "mp4", "alac" -> "audio/mp4"
        "aac" -> "audio/aac"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/x-wav"
        "opus", "ogg" -> "audio/ogg"
        else -> "audio/*"
    }

    private fun isInsideMusicFolder(relativePath: String): Boolean {
        val lower = relativePath.trim().replace('\\', '/').trimStart('/').lowercase(Locale.US)
        return lower == "music" || lower == "music/" || lower.startsWith("music/")
    }

    private fun loadIndex(): List<IndexedLocalTrack> = runCatching {
        if (!indexFile.exists()) return emptyList()
        val raw = indexFile.readText().trimStart()
        val arr = if (raw.startsWith("{")) {
            JSONObject(raw).optJSONArray("tracks") ?: return emptyList()
        } else {
            JSONArray(raw)
        }
        val verseExportMarker = VerseMusicSubfolder.lowercase(Locale.US)
        val out = ArrayList<IndexedLocalTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val relPath = o.optString("p")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isInsideMusicFolder(relPath)) continue
            if (relPath.lowercase(Locale.US).contains(verseExportMarker)) continue
            val rawTitle = o.optString("t")
            // Always recompute normalizedTitle & versionTags from rawTitle so matcher upgrades take effect with zero re-probing
            val normalized = normalizeTitle(rawTitle)
            if (normalized.isBlank()) continue
            out += IndexedLocalTrack(
                uri = o.getString("u"),
                displayName = o.optString("d"),
                relativePath = relPath,
                title = rawTitle,
                artist = o.optString("a"),
                durationSec = o.optInt("s"),
                mimeType = o.optString("m"),
                extension = o.optString("e"),
                bitrateKbps = o.optInt("b"),
                sampleRateHz = o.optInt("r").takeIf { it > 0 },
                sizeBytes = o.optLong("z"),
                dateModifiedSec = o.optLong("dm"),
                normalizedTitle = normalized,
                versionTags = extractVersionTags(rawTitle),
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun saveIndex(tracks: List<IndexedLocalTrack>) = runCatching {
        val arr = JSONArray()
        tracks.forEach { t ->
            arr.put(
                JSONObject()
                    .put("u", t.uri)
                    .put("d", t.displayName)
                    .put("p", t.relativePath)
                    .put("t", t.title)
                    .put("a", t.artist)
                    .put("s", t.durationSec)
                    .put("m", t.mimeType)
                    .put("e", t.extension)
                    .put("b", t.bitrateKbps)
                    .put("r", t.sampleRateHz ?: 0)
                    .put("z", t.sizeBytes)
                    .put("dm", t.dateModifiedSec)
                    .put("nt", t.normalizedTitle)
                    .put("v", JSONArray(t.versionTags.toList())),
            )
        }
        val root = JSONObject()
            .put("ver", INDEX_CACHE_VERSION)
            .put("tracks", arr)
        indexFile.writeText(root.toString())
    }

    private fun loadStringSet(file: File): Set<String> = runCatching {
        if (!file.exists()) return emptySet()
        val arr = JSONArray(file.readText())
        val out = HashSet<String>(arr.length())
        for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { out += it }
        out
    }.getOrDefault(emptySet())

    private fun saveStringSet(file: File, set: Set<String>) = runCatching {
        file.writeText(JSONArray(set.toList()).toString())
    }

    companion object {
        const val MAX_DURATION_DELTA_SEC = 2
        private const val INDEX_CACHE_VERSION = 3
        private val CombiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
        // Preserves letters and digits across ALL Unicode scripts (Japanese, Korean, Chinese, Cyrillic, Arabic, Thai, Greek, Devanagari, Latin, etc.)
        private val NonWordRegex = Regex("[^\\p{L}\\p{Nd}\\s]+")
        private val MultiSpaceRegex = Regex("\\s+")
        private val ApostropheRegex = Regex("['’`]")
        private val AbbrevDotsRegex = Regex("(?:[a-z]\\.){2,}[a-z]?")
        private val TrackPrefixRegex = Regex("^\\s*(?:\\d{1,2}-)?\\d{1,2}\\s*[.\\-)]\\s+")
        private val ArtistNoiseSuffixRegex = Regex("\\s*-\\s*topic$|\\b(?:vevo|official)\\b")
        private val ArtistSplitRegex = Regex("[,;&/、・／]+|\\b(?:feat\\.?|ft\\.?|with|x|and)\\b")
        private val NoiseParensRegex = Regex(
            "[\\(\\[【「]\\s*(?:official\\s*(?:audio|video|music\\s*video|lyric\\s*video|visualizer)|lyrics?|audio|video|hd|hq|4k|explicit|clean|remaster(?:ed)?(?:\\s*\\d{4})?|\\d{4}\\s*remaster(?:ed)?|deluxe(?:\\s*edition)?|single\\s*version|album\\s*version|radio\\s*edit|bonus\\s*track|(?:feat|ft|with|from)\\.?[^\\)\\]】」]*)\\s*[\\)\\]】」]",
        )
        private val DashNoiseSuffixRegex = Regex(
            "\\s+-\\s+(?:remaster(?:ed)?(?:\\s+\\d{4})?|\\d{4}\\s+remaster(?:ed)?|single\\s+version|album\\s+version|radio\\s+edit|bonus\\s+track|deluxe(?:\\s+edition)?|explicit|clean|from\\s+.*)$",
        )
        private val FeatSuffixRegex = Regex("\\s+(?:feat|ft)\\.?\\s+.*$")
        private val VersionTagPatterns: List<Pair<String, Regex>> = listOf(
            "live" to Regex("\\blive\\b"),
            "remix" to Regex("\\bremix\\b"),
            "acoustic" to Regex("\\bacoustic\\b"),
            "instrumental" to Regex("\\binstrumental\\b"),
            "karaoke" to Regex("\\bkaraoke\\b"),
            "slowed" to Regex("\\bslowed\\b"),
            "sped_up" to Regex("\\bsped\\s*up\\b|\\bspeed\\s*up\\b"),
            "demo" to Regex("\\bdemo\\b"),
            "cover" to Regex("\\bcover\\b"),
            "mashup" to Regex("\\bmashup\\b"),
            "nightcore" to Regex("\\bnightcore\\b"),
            "reverb" to Regex("\\breverb\\b"),
            "unplugged" to Regex("\\bunplugged\\b"),
            "orchestral" to Regex("\\borchestral\\b"),
            "acapella" to Regex("\\ba\\s*cap+ella\\b"),
            "8d" to Regex("\\b8d\\b"),
            "dub" to Regex("\\bdub\\b"),
            "vip" to Regex("\\bvip\\b"),
        )
    }
}
