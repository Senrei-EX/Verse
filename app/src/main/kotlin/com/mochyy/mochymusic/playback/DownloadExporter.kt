// DownloadExporter.kt

package com.mochyy.mochymusic.playback

import android.content.ContentValues
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.exoplayer.offline.DownloadService
import com.mochyy.mochymusic.importer.LocalFolderPaths
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.offline.Download
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.songedit.LyricsFileReader
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.DocumentTree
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
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.SequenceInputStream
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

// the folder everything goes into, wherever the user points the export
private const val RootFolder = "verse-preserve"

/** public Music subfolder where Verse saves directly playable audio files */
const val VerseMusicSubfolder = "Verse/Downloaded"

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DownloadExporterEntryPoint {
    fun downloadExporter(): DownloadExporter
}

private const val CoverPx = 1200

private val SyncedLine = Regex("^\\s*\\[\\d+:\\d", RegexOption.MULTILINE)

// how the exported songs are sorted into folders
enum class ExportLayout { Playlists, Albums }

data class ExportChoice(val layout: ExportLayout, val covers: Boolean, val lyrics: Boolean)

sealed interface ExportStep {
    data object Idle : ExportStep
    data class Working(val done: Int, val total: Int) : ExportStep
    data class Done(val songs: Int, val skipped: Int, val moved: Boolean = false) : ExportStep
    data class Failed(val message: String) : ExportStep
}

// abstracts writing exported songs to either a SAF DocumentTree (any user-picked folder) or a direct File folder (e.g. SD card)
private interface ExportSink {
    fun folder(path: List<String>): String
    fun write(folderKey: String, name: String, block: (OutputStream) -> Unit): Uri
}

private class TreeExportSink(private val documents: DocumentTree) : ExportSink {
    private val root = documents.folder(documents.rootId, RootFolder)
    private val folders = HashMap<List<String>, String>()

    override fun folder(path: List<String>): String = folders.getOrPut(path) {
        path.fold(root) { parent, name -> documents.folder(parent, name) }
    }

    override fun write(folderKey: String, name: String, block: (OutputStream) -> Unit): Uri =
        documents.write(folderKey, name, block)
}

private class FileExportSink(baseDir: File) : ExportSink {
    private val root = File(baseDir, RootFolder).apply {
        if (!exists() && !mkdirs()) throw IOException("couldn't create $path")
    }
    private val folders = HashMap<String, File>()

    override fun folder(path: List<String>): String {
        val dir = path.fold(root) { parent, name -> File(parent, name) }
        if (!dir.exists() && !dir.mkdirs()) throw IOException("couldn't create ${dir.path}")
        folders[dir.path] = dir
        return dir.path
    }

    override fun write(folderKey: String, name: String, block: (OutputStream) -> Unit): Uri {
        val dir = folders[folderKey] ?: File(folderKey)
        val target = File(dir, name)
        val tmp = File(dir, ".$name.tmp")
        try {
            FileOutputStream(tmp).use { raw ->
                BufferedOutputStream(raw, 256 * 1024).use { out ->
                    block(out)
                    out.flush()
                    runCatching { raw.fd.sync() }
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (error: Throwable) {
            tmp.delete()
            throw error
        }
        return Uri.fromFile(target)
    }
}

// writes directly into Music/Verse/Downloaded via MediaStore (API 29+) or public Music dir + media scan (API 24-28), adapted from BitChord's DownloadStore
private class MediaStoreExportSink(private val context: Context) : ExportSink {
    override fun folder(path: List<String>): String = VerseMusicSubfolder

    override fun write(folderKey: String, name: String, block: (OutputStream) -> Unit): Uri {
        val mime = mimeTypeFor(name)
        val reserved = reserveUniqueName(name)
        try {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeMediaStore(reserved, mime, block)
            } else {
                writeLegacy(reserved, mime, block)
            }
        } finally {
            synchronized(nameLock) { reservedNames.remove(reserved.lowercase()) }
        }
    }

    @Suppress("NewApi")
    private fun writeMediaStore(name: String, mime: String, block: (OutputStream) -> Unit): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$VerseMusicSubfolder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("couldn't create MediaStore entry for $name")
        try {
            val stream = resolver.openOutputStream(uri, "w")
                ?: throw IOException("couldn't open MediaStore stream for $name")
            stream.use { raw ->
                BufferedOutputStream(raw, 256 * 1024).use { out ->
                    block(out)
                    out.flush()
                }
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            return uri
        } catch (error: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }

    @Suppress("DEPRECATION")
    private fun writeLegacy(name: String, mime: String, block: (OutputStream) -> Unit): Uri {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), VerseMusicSubfolder)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("couldn't create ${dir.path}")
        val target = File(dir, name)
        val part = File(dir, ".$name.part")
        try {
            FileOutputStream(part).use { raw ->
                BufferedOutputStream(raw, 256 * 1024).use { out ->
                    block(out)
                    out.flush()
                    runCatching { raw.fd.sync() }
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
        } catch (error: Throwable) {
            part.delete()
            throw error
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
        return Uri.fromFile(target)
    }

    private fun reserveUniqueName(desired: String): String = synchronized(nameLock) {
        val dot = desired.lastIndexOf('.')
        val stem = if (dot > 0) desired.substring(0, dot) else desired
        val ext = if (dot > 0) desired.substring(dot) else ""
        var candidate = desired
        var n = 2
        while (candidate.lowercase() in reservedNames || existsInDestination(candidate)) {
            candidate = "$stem ($n)$ext"
            n++
        }
        reservedNames.add(candidate.lowercase())
        candidate
    }

    private fun existsInDestination(name: String): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                    arrayOf(name, "%$VerseMusicSubfolder%"),
                    null,
                )?.use { it.moveToFirst() } == true
            }.getOrDefault(false)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), VerseMusicSubfolder)
            File(dir, name).exists()
        }
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/x-wav"
        "opus", "ogg" -> "audio/ogg"
        "webm" -> "audio/webm"
        else -> "audio/mp4"
    }

    companion object {
        private val nameLock = Any()
        private val reservedNames = HashSet<String>()
    }
}

// copies downloaded songs out as plain files into a folder the user picked, an SD card, or Music/Verse/Downloaded
@Singleton
class DownloadExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val downloadUtil: DownloadUtil,
) {
    // one song headed for one folder; [folderCover] is the picture that folder shares, when it has one
    private class Entry(val path: List<String>, val song: Song, val folderCover: String?)

    // app-wide so leaving the storage page doesn't stop an export halfway
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _step = MutableStateFlow<ExportStep>(ExportStep.Idle)
    val step: StateFlow<ExportStep> = _step.asStateFlow()
    private val inFlightSingleExports = ConcurrentHashMap.newKeySet<String>()

    fun start(tree: Uri, choice: ExportChoice) = launchExport(choice, move = false) { TreeExportSink(DocumentTree(context.contentResolver, tree)) }

    /** move to local: the same export into a picked folder, then each song plays from its new file and its download is removed */
    fun startMove(tree: Uri, choice: ExportChoice) = launchExport(choice, move = true) {
        // the songs will play from this folder for good, so access to it has to outlive the app restarting
        context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        TreeExportSink(DocumentTree(context.contentResolver, tree))
    }

    /** exports directly into [root]/mochy-preserve using plain file I/O (used for one-tap SD card export) */
    fun startToFolder(root: File, choice: ExportChoice) = launchExport(choice, move = false) { FileExportSink(root) }

    /** exports a single completed download straight into Music/Verse/Downloaded, switches playback to it, and drops the cache copy */
    suspend fun autoExportDownloadedSong(songId: String): Boolean = withContext(Dispatchers.IO) {
        if (!inFlightSingleExports.add(songId)) return@withContext false
        try {
            runCatching {
                val song = database.song(songId).first() ?: return@runCatching false
                if (song.song.isLocal) return@runCatching true
                val audio = audioOf(songId) ?: return@runCatching false
                val lyrics = lyricsOf(songId)
                val cover = song.song.thumbnailUrl?.let { CoverMemo().get(it) }
                val sink = MediaStoreExportSink(context)
                val folder = sink.folder(emptyList())
                val base = baseName(song)
                val written = writeAudio(sink, folder, base, audio, tagsOf(song, lyrics?.first, cover), ByteArray(256 * 1024))
                makeLocal(mapOf(songId to written), defaultFolder = "primary:Music/$VerseMusicSubfolder")
                true
            }.onFailure {
                Log.w("DownloadExporter", "Auto-export failed for $songId", it)
            }.getOrDefault(false)
        } finally {
            inFlightSingleExports.remove(songId)
        }
    }

    /** one-tap per-song export from a song menu */
    fun exportSingleToMusic(songId: String, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = autoExportDownloadedSong(songId)
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }

    /** moves every completed download flat into Music/Verse/Downloaded with embedded cover, tags & lyrics */
    fun startMoveToMusicFolder(covers: Boolean = true, lyrics: Boolean = true) {
        if (_step.value is ExportStep.Working) return
        _step.value = ExportStep.Working(0, 0)
        scope.launch {
            runCatching {
                val ids = downloadUtil.downloads.value.values
                    .filter { it.state == Download.STATE_COMPLETED }
                    .map { it.request.id }
                val songs = if (ids.isEmpty()) emptyList() else database.getSongsByIds(ids).filter { !it.song.isLocal }
                val sink = MediaStoreExportSink(context)
                val folder = sink.folder(emptyList())
                val coverMemo = CoverMemo()
                val copyBuffer = ByteArray(256 * 1024)
                val moved = HashMap<String, Uri>()
                var skipped = 0

                songs.forEachIndexed { index, song ->
                    _step.value = ExportStep.Working(index, songs.size)
                    val audio = audioOf(song.id)
                    if (audio == null) {
                        skipped++
                        return@forEachIndexed
                    }
                    val base = baseName(song)
                    val songLyrics = if (lyrics) lyricsOf(song.id) else null
                    val cover = if (covers) song.song.thumbnailUrl?.let { coverMemo.get(it) } else null
                    val written = writeAudio(sink, folder, base, audio, tagsOf(song, songLyrics?.first, cover), copyBuffer)
                    moved[song.id] = written
                }
                makeLocal(moved, defaultFolder = "primary:Music/$VerseMusicSubfolder")
                ExportStep.Done(songs = moved.size, skipped = skipped, moved = true)
            }
                .onSuccess { _step.value = it }
                .onFailure {
                    Log.e("DownloadExporter", "Music folder move stopped", it)
                    _step.value = ExportStep.Failed(context.getString(R.string.storage_export_failed))
                }
        }
    }

    private fun launchExport(choice: ExportChoice, move: Boolean, makeSink: () -> ExportSink) {
        if (_step.value is ExportStep.Working) return
        _step.value = ExportStep.Working(0, 0)
        scope.launch {
            runCatching { export(makeSink(), choice, move) }
                .onSuccess { _step.value = it }
                .onFailure {
                    Log.e("DownloadExporter", "Export stopped", it)
                    _step.value = ExportStep.Failed(context.getString(R.string.storage_export_failed))
                }
        }
    }

    fun clear() {
        if (_step.value !is ExportStep.Working) _step.value = ExportStep.Idle
    }

    private suspend fun export(sink: ExportSink, choice: ExportChoice, move: Boolean): ExportStep.Done {
        val ids = downloadUtil.downloads.value.values.filter { it.state == Download.STATE_COMPLETED }.map { it.request.id }
        val songs = if (ids.isEmpty()) emptyList() else database.getSongsByIds(ids)
        val laidOut = when (choice.layout) {
            ExportLayout.Playlists -> byPlaylist(songs)
            ExportLayout.Albums -> byAlbum(songs)
        }
        // a moved song becomes one file, in the first folder it would have gone to, so it never shows up twice in local
        val entries = if (move) laidOut.distinctBy { it.song.id } else laidOut
        val moved = HashMap<String, Uri>()
        val usedNames = HashMap<List<String>, MutableSet<String>>()
        val coveredFolders = HashSet<List<String>>()
        val covers = CoverMemo()
        val copyBuffer = ByteArray(256 * 1024)
        var skipped = 0

        entries.forEachIndexed { index, entry ->
            _step.value = ExportStep.Working(index, entries.size)
            val folder = sink.folder(entry.path)
            val audio = audioOf(entry.song.id)
            if (audio == null) {
                skipped++
                return@forEachIndexed
            }
            val base = uniqueName(usedNames.getOrPut(entry.path) { HashSet() }, baseName(entry.song))
            val lyrics = if (choice.lyrics) lyricsOf(entry.song.id) else null
            val cover = if (choice.covers) (entry.folderCover ?: entry.song.song.thumbnailUrl)?.let { covers.get(it) } else null
            val written = writeAudio(sink, folder, base, audio, tagsOf(entry.song, lyrics?.first, cover), copyBuffer)
            if (move) moved[entry.song.id] = written

            lyrics?.let { (text, ext) ->
                sink.write(folder, "$base.$ext") { it.write(text.toByteArray()) }
            }
            if (cover != null) {
                // an album folder shares one cover.jpg, a mixed folder gets a picture per song; a missing cover never stops the songs
                val name = if (entry.folderCover != null) "cover.jpg".takeIf { coveredFolders.add(entry.path) } else "$base.jpg"
                if (name != null) runCatching { sink.write(folder, name) { it.write(cover.jpeg) } }
            }
        }
        if (move) makeLocal(moved)
        return ExportStep.Done(songs = entries.size - skipped, skipped = skipped, moved = move)
    }

    // each moved song keeps its id, likes, history and playlists, plays from its new file on the local tab, and its download goes
    private suspend fun makeLocal(moved: Map<String, Uri>, defaultFolder: String = "") {
        if (moved.isEmpty()) return
        val folders = LocalFolderPaths.resolve(context, moved.values.map { it.toString() })
        val songs = database.getSongsByIds(moved.keys.toList())
        database.transaction {
            songs.forEach { song ->
                val uri = moved[song.id]?.toString() ?: return@forEach
                val resolvedFolder = folders[uri]?.takeIf { it.isNotBlank() } ?: defaultFolder
                update(song.song.copy(isLocal = true, localUri = uri, localFolder = resolvedFolder))
            }
        }
        moved.keys.forEach { DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, it, false) }
    }

    // liked songs and each playlist get a folder under Playlist, everything in neither goes in Music
    private suspend fun byPlaylist(songs: List<Song>): List<Entry> {
        val byId = songs.associateBy { it.id }
        val out = ArrayList<Entry>()
        val placed = HashSet<String>()
        val playlistFolder = context.getString(R.string.storage_export_folder_playlists)

        val liked = songs.filter { it.song.liked }.sortedByDescending { it.song.likedDate }
        liked.forEach { out += Entry(listOf(playlistFolder, context.getString(R.string.storage_export_folder_liked)), it, null) }
        placed += liked.map { it.id }

        val playlistIds = if (byId.isEmpty()) emptyList() else database.playlistIdsContainingSongs(byId.keys.toList())
        val takenNames = HashSet<String>()
        for (playlistId in playlistIds) {
            val playlist = database.playlist(playlistId).first() ?: continue
            val name = uniqueName(takenNames, DocumentTree.safeName(playlist.playlist.name, playlistId))
            database.playlistSongs(playlistId).first()
                .mapNotNull { byId[it.map.songId] }
                .distinctBy { it.id }
                .forEach { song ->
                    out += Entry(listOf(playlistFolder, name), song, null)
                    placed += song.id
                }
        }

        val musicFolder = context.getString(R.string.storage_export_folder_music)
        songs.filter { it.id !in placed }.sortedBy { it.song.title.lowercase() }
            .forEach { out += Entry(listOf(musicFolder), it, null) }
        return out
    }

    // a folder per album under Albums with the album's cover, songs from no album go in Music
    private fun byAlbum(songs: List<Song>): List<Entry> {
        val albumsFolder = context.getString(R.string.storage_export_folder_albums)
        val musicFolder = context.getString(R.string.storage_export_folder_music)
        val (withAlbum, loose) = songs.partition { albumTitle(it) != null }
        val out = ArrayList<Entry>()
        withAlbum.groupBy { it.album?.id ?: albumTitle(it)!! }.values
            .sortedBy { albumTitle(it.first())!!.lowercase() }
            .forEach { albumSongs ->
                val first = albumSongs.first()
                val name = DocumentTree.safeName(albumTitle(first)!!, first.id)
                val cover = first.album?.thumbnailUrl ?: first.song.thumbnailUrl
                albumSongs.forEach { out += Entry(listOf(albumsFolder, name), it, cover) }
            }
        loose.sortedBy { it.song.title.lowercase() }.forEach { out += Entry(listOf(musicFolder), it, null) }
        return out
    }

    private fun albumTitle(song: Song): String? = (song.album?.title ?: song.song.albumName)?.takeIf { it.isNotBlank() }

    // "artist - title", the way most music players and file browsers expect a loose song
    private fun baseName(song: Song): String {
        val artist = song.artists.joinToString(", ") { it.name }
        val raw = if (artist.isBlank()) song.song.title else "$artist - ${song.song.title}"
        return DocumentTree.safeName(raw, song.id)
    }

    private fun uniqueName(taken: MutableSet<String>, name: String): String {
        var candidate = name
        var n = 2
        while (!taken.add(candidate.lowercase())) candidate = "$name ($n)".also { n++ }
        return candidate
    }

    // the song's own audio, only youtube's webm opus moves into an .opus file since players skip .webm; opus and flac carry the song's tags
    private fun writeAudio(sink: ExportSink, folder: String, base: String, audio: CachedAudio, tags: ExportTags, buffer: ByteArray): Uri {
        if (audio.extension == "webm" && Build.VERSION.SDK_INT >= 29) {
            val temp = File.createTempFile("export", ".opus", context.cacheDir)
            try {
                if (OggOpusRemux.remux(audio.spans, temp)) {
                    return sink.write(folder, "$base.opus") { out -> temp.inputStream().buffered(256 * 1024).use { ExportTagWriter.copyOpus(it, out, tags) } }
                }
            } finally {
                temp.delete()
            }
        }
        // lossless sources often send flac inside an mp4, which goes out as a real .flac instead of an .m4a
        if (audio.extension == "m4a") {
            Mp4FlacRemux.flacHeader(audio.spans)?.let { header ->
                val tagged = ExportTagWriter.retagFlacHeader(header, tags) ?: header
                return sink.write(folder, "$base.flac") { out -> Mp4FlacRemux.write(audio.spans, tagged, out) }
            }
            // standard AAC/ALAC m4a gets iTunes atoms (title, artist, album, year, lyrics, cover, mochy_id)
            val totalBytes = audio.spans.sumOf { it.length() }
            if (totalBytes in 1L..(80L * 1024L * 1024L)) {
                val raw = runCatching { audio.open().use { it.readBytes() } }.getOrNull()
                if (raw != null) {
                    val tagged = Mp4Tagger.tag(
                        bytes = raw,
                        title = tags.title,
                        artist = tags.artist,
                        album = tags.album,
                        albumArtist = tags.albumArtist,
                        year = tags.year,
                        lyrics = tags.lyrics,
                        cover = tags.cover?.jpeg,
                        coverIsPng = false,
                        mochyId = tags.mochyId,
                    )
                    return sink.write(folder, "$base.m4a") { out -> out.write(tagged) }
                }
            }
        }
        return sink.write(folder, "$base.${audio.extension}") { out ->
            when (audio.extension) {
                "opus" -> audio.open().use { ExportTagWriter.copyOpus(it, out, tags) }
                "flac" -> audio.open().use { ExportTagWriter.copyFlac(it, out, tags) }
                else -> audio.copyTo(out, buffer)
            }
        }
    }

    // a downloaded song's bytes, straight from the pieces in the download cache, and what kind of file they make
    private class CachedAudio(val spans: List<File>, val extension: String) {
        fun copyTo(out: OutputStream, buffer: ByteArray) = spans.forEach { span ->
            span.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
            }
        }

        fun open() = SequenceInputStream(Collections.enumeration(spans.map { it.inputStream() })).buffered(256 * 1024)
    }

    // what goes into the file's own tags; ttml lyrics go in as lrc so other players can read them too
    private fun tagsOf(song: Song, lyrics: String?, cover: ExportCover?) = ExportTags(
        title = song.song.title,
        artist = song.artists.joinToString(", ") { it.name }.ifBlank { null },
        album = albumTitle(song),
        // an album sorts under its lead artist, so a guest on one song doesn't split it when it comes back in
        albumArtist = albumTitle(song)?.let { song.artists.firstOrNull()?.name },
        year = song.song.year ?: song.album?.year,
        lyrics = lyrics?.let { LyricsFileReader.parse(it.toByteArray()) ?: it },
        cover = cover,
        mochyId = song.id,
    )

    // null when the download isn't whole, so a broken song is skipped rather than written out short
    private fun audioOf(mediaId: String): CachedAudio? {
        val cache = downloadUtil.downloadCache
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(mediaId))
        val spans = cache.getCachedSpans(mediaId).filter { it.isCached }.sortedBy { it.position }
        var expected = 0L
        for (span in spans) {
            if (span.position != expected) return null
            expected += span.length
        }
        if (spans.isEmpty() || (length > 0 && expected != length)) return null
        val files = spans.mapNotNull { it.file }
        if (files.size != spans.size) return null
        return CachedAudio(files, extensionOf(files.first()))
    }

    // read off the file's first bytes rather than the saved format, since a module download can carry any container
    private fun extensionOf(first: File): String {
        val head = ByteArray(64)
        val read = runCatching { first.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (read < 4) return "m4a"
        fun at(offset: Int, text: String) = text.indices.all { head[offset + it] == text[it].code.toByte() }
        return when {
            at(0, "fLaC") -> "flac"
            // ogg holding opus is an .opus file, anything else in ogg stays .ogg
            at(0, "OggS") -> if (read >= 36 && (28..read - 8).any { at(it, "OpusHead") }) "opus" else "ogg"
            at(0, "ID3") || (head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0) -> "mp3"
            at(0, "RIFF") -> "wav"
            head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> "webm"
            read >= 8 && at(4, "ftyp") -> "m4a"
            else -> "m4a"
        }
    }

    // timed lyrics go out as .lrc next to the song, which most players pick up; apple-style ones as .ttml and plain ones as .txt
    private suspend fun lyricsOf(songId: String): Pair<String, String>? {
        val text = database.lyrics(songId).first()?.lyrics ?: return null
        if (text.isBlank() || text == LyricsEntity.LYRICS_NOT_FOUND) return null
        val trimmed = text.trimStart()
        val ext = when {
            trimmed.startsWith("<") -> "ttml"
            SyncedLine.containsMatchIn(text) -> "lrc"
            else -> "txt"
        }
        return text to ext
    }

    // an album's songs share one cover, so the last one loaded is kept instead of compressed again for every song
    private inner class CoverMemo {
        private var url: String? = null
        private var cover: ExportCover? = null

        suspend fun get(url: String): ExportCover? {
            if (url != this.url) {
                this.url = url
                cover = load(url)
            }
            return cover
        }

        private suspend fun load(url: String): ExportCover? {
            val request = ImageRequest.Builder(context)
                .data(url.resize(CoverPx, CoverPx))
                .allowHardware(false)
                .build()
            val bitmap = runCatching { context.imageLoader.execute(request).image?.toBitmap() }.getOrNull() ?: return null
            val out = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) return null
            return ExportCover(out.toByteArray(), bitmap.width, bitmap.height)
        }
    }
}
