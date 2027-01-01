// saving the profile's name and picture, the picture is copied into the app's own files because the one the picker hands over can vanish like a cropped copy in the cache or a deleted gallery photo

package com.mochyy.mochymusic.ui.screens.profile

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

object ProfileStore {

    private const val PhotoPrefix = "profile_pic_"
    const val MaxAnimatedPhotoBytes = 10L * 1024 * 1024

    /** Returns "gif" or "webp" if [uri] is an animated image, otherwise null. */
    fun detectAnimatedExtension(context: Context, uri: Uri): String? = runCatching {
        val mime = context.contentResolver.getType(uri)?.lowercase()
        if (mime == "image/gif") return@runCatching "gif"
        val header = ByteArray(128)
        val read = context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: 0
        if (read >= 6) {
            val sig6 = String(header, 0, 6, Charsets.US_ASCII)
            if (sig6 == "GIF87a" || sig6 == "GIF89a") return@runCatching "gif"
        }
        if (read >= 12) {
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val webp = String(header, 8, 4, Charsets.US_ASCII)
            if (riff == "RIFF" && webp == "WEBP") {
                val chunk = String(header, 12, read - 12, Charsets.ISO_8859_1)
                if (chunk.contains("ANIM")) return@runCatching "webp"
            }
        }
        null
    }.getOrNull()

    fun isAnimatedImage(context: Context, uri: Uri): Boolean = detectAnimatedExtension(context, uri) != null

    fun isAnimatedPath(path: String?): Boolean {
        val clean = path?.substringBefore('?')?.lowercase().orEmpty()
        return clean.endsWith(".gif") || clean.endsWith(".webp")
    }

    /** True if the image fits under [MaxAnimatedPhotoBytes], or if the provider does not report a size. */
    fun isWithinAnimatedLimit(context: Context, uri: Uri): Boolean {
        val size = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                } else null
            } ?: context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { len -> len >= 0L } }
        }.getOrNull()
        return size == null || size <= MaxAnimatedPhotoBytes
    }

    /** Copies [uri] into the app's files and returns the new file's path, or null if it couldn't be read or exceeded the animated limit. */
    fun copyPhoto(context: Context, uri: Uri): String? = runCatching {
        val ext = detectAnimatedExtension(context, uri) ?: "jpg"
        // a fresh name each time, so image caches never hand back the old picture
        val file = File(context.filesDir, "$PhotoPrefix${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (ext != "jpg" && total > MaxAnimatedPhotoBytes) {
                        out.close()
                        file.delete()
                        return@runCatching null
                    }
                    out.write(buf, 0, n)
                }
            }
        }
        file.absolutePath
    }.onFailure { Timber.w(it, "Couldn't copy the profile picture") }.getOrNull()

    // saves the name and the photo if a new one was picked, it finishes even if the screen that asked goes away halfway so a closed sheet never leaves a picture copied but not saved
    suspend fun save(context: Context, name: String, photo: Uri?) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        val newPath = photo?.let { copyPhoto(app, it) }
        var oldPath: String? = null
        app.dataStore.edit { prefs ->
            prefs[UsernameKey] = name
            if (newPath != null) {
                oldPath = prefs[ProfilePicUriKey]
                prefs[ProfilePicUriKey] = newPath
            }
        }
        oldPath?.let { deleteOldPhoto(app, it) }
    }

    /** Drops the local picture, so socials show the discord one again. */
    suspend fun removePhoto(context: Context) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        var oldPath: String? = null
        app.dataStore.edit { prefs ->
            oldPath = prefs[ProfilePicUriKey]
            prefs.remove(ProfilePicUriKey)
        }
        oldPath?.let { deleteOldPhoto(app, it) }
    }

    /** Removes a picture this class copied earlier; anything else (a content uri, someone else's file) stays. */
    private fun deleteOldPhoto(context: Context, path: String) {
        val file = File(path)
        if (file.parentFile == context.filesDir && file.name.startsWith(PhotoPrefix)) file.delete()
    }

    // true when the stored picture is a web url like a discord avatar rather than a local file
    fun isRemotePhoto(path: String?): Boolean =
        !path.isNullOrBlank() && (path.startsWith("https://") || path.startsWith("http://"))

    // true when the user picked a local picture on this phone
    fun isLocalPhoto(path: String?): Boolean =
        !path.isNullOrBlank() && !isRemotePhoto(path)

    // normalizes any local path or remote url into a model coil can load directly
    fun toCoilModel(path: String?): String? {
        val raw = path?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return if (raw.contains("://")) raw else "file://$raw"
    }

    // switches the whole app's profile picture to a remote url such as discord's avatar and cleans up any old local copy
    suspend fun setRemotePhoto(context: Context, url: String) = withContext(NonCancellable + Dispatchers.IO) {
        val clean = url.trim()
        if (!isRemotePhoto(clean)) return@withContext
        val app = context.applicationContext
        var oldPath: String? = null
        app.dataStore.edit { prefs ->
            oldPath = prefs[ProfilePicUriKey]
            prefs[ProfilePicUriKey] = clean
        }
        oldPath?.takeIf { isLocalPhoto(it) }?.let { deleteOldPhoto(app, it) }
    }

    // clears a synced remote avatar on sign-out while leaving a user's own local picture untouched
    suspend fun clearRemotePhoto(context: Context) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        app.dataStore.edit { prefs ->
            if (isRemotePhoto(prefs[ProfilePicUriKey])) prefs.remove(ProfilePicUriKey)
        }
    }
}
