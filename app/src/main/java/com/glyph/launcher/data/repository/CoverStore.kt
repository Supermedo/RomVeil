package com.glyph.launcher.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the cover-art files in `filesDir/backgrounds`.
 *
 * Every file is named `bg_<gameId>_<timestamp>.<ext>`. A new timestamp on every save means
 * the path changes, so image caches never show a stale cover after a rescrape or manual pick.
 *
 * Covers are shrunk to [MAX_EDGE_PX] and re-saved as JPEG (a few hundred KB → ~80 KB), and
 * downloads stop while free space is below [MIN_FREE_BYTES]: a library of thousands of games
 * would otherwise fill small devices such as Android TV boxes.
 */
@Singleton
class CoverStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val dir: File
        get() = File(context.filesDir, "backgrounds").apply { if (!exists()) mkdirs() }

    /**
     * Download [url] as the cover for [gameId]. Returns the saved path, or null if the
     * server returned an error or something that is not an image (e.g. an HTML 404 page).
     */
    suspend fun download(url: String, gameId: Long): String? = withContext(Dispatchers.IO) {
        if (dir.usableSpace < MIN_FREE_BYTES) {
            Log.w(TAG, "Skipping cover download: only ${dir.usableSpace / 1_000_000} MB free")
            return@withContext null
        }
        try {
            val request = Request.Builder().url(url).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                val mime = body.contentType()?.let { "${it.type}/${it.subtype}" }
                if (mime != null && !mime.startsWith("image/")) return@withContext null
                save(gameId, extensionFor(mime, url)) { out -> body.byteStream().copyTo(out) }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Cover download failed for $url: ${e.message}")
            null
        }
    }

    /** Copy a user-picked image (content URI) as the cover for [gameId]. */
    suspend fun import(uri: Uri, gameId: Long): String? = withContext(Dispatchers.IO) {
        try {
            val mime = context.contentResolver.getType(uri)
            context.contentResolver.openInputStream(uri)?.use { input: InputStream ->
                save(gameId, extensionFor(mime, uri.toString())) { out -> input.copyTo(out) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cover import failed: ${e.message}")
            null
        }
    }

    /**
     * Shrink covers saved before covers were resized on save (older versions kept the full
     * download, often 200–500 KB each). Files keep their names, so no database update is
     * needed: the image loader reads the format from the file, not the extension. Cheap once
     * done, since only files above [SMALL_ENOUGH_BYTES] are looked at. Blocking: run off the
     * main thread.
     */
    fun shrinkOversized() {
        val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(".part") && f.length() > SMALL_ENOUGH_BYTES }
            ?: return
        if (files.isEmpty()) return
        val before = files.sumOf { it.length() }
        files.forEach { shrink(it) }
        val after = files.sumOf { if (it.exists()) it.length() else 0L }
        Log.i(TAG, "Shrank ${files.size} covers: ${before / 1_000_000} MB → ${after / 1_000_000} MB")
    }

    fun deleteForGame(gameId: Long) {
        filesFor(gameId).forEach { it.delete() }
    }

    fun deleteAll() {
        File(context.filesDir, "backgrounds").deleteRecursively()
    }

    /** Remove cover files that no longer belong to any game. */
    fun deleteOrphans(validPaths: Set<String>) {
        dir.listFiles()?.filter { it.absolutePath !in validPaths }?.forEach { it.delete() }
    }

    private inline fun save(gameId: Long, extension: String, write: (java.io.OutputStream) -> Unit): String? {
        val stamp = System.currentTimeMillis()
        var target = File(dir, "bg_${gameId}_$stamp.$extension")
        val temp = File(dir, target.name + ".part")
        temp.outputStream().use(write)
        if (temp.length() > 0L && shrink(temp)) target = File(dir, "bg_${gameId}_$stamp.jpg")
        if (temp.length() == 0L || !temp.renameTo(target)) {
            temp.delete()
            return null
        }
        // Old covers for this game only. The trailing "_" matters: without it, cleaning up
        // game 1 would also delete the covers of games 10, 11, 12, …
        filesFor(gameId).filter { it.name != target.name }.forEach { it.delete() }
        return target.absolutePath
    }

    /**
     * Re-encode [file] in place as a JPEG no larger than [MAX_EDGE_PX] on its long edge, when
     * that makes it meaningfully smaller. Returns true if the file is now a JPEG. GIFs are left
     * alone (they may be animated) and so is anything that fails to decode.
     */
    private fun shrink(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0 || bounds.outMimeType == "image/gif") return false
        val longEdge = maxOf(w, h)
        if (longEdge <= MAX_EDGE_PX && file.length() <= SMALL_ENOUGH_BYTES) return false
        return try {
            var sample = 1
            while (longEdge / (sample * 2) >= MAX_EDGE_PX) sample *= 2
            val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return false
            val scale = MAX_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height)
            val sized = if (scale < 1f) {
                Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
                    .also { if (it !== decoded) decoded.recycle() }
            } else decoded
            // JPEG has no alpha: paint transparent PNG areas black (the app's background) rather than grey.
            val opaque = if (sized.hasAlpha()) {
                Bitmap.createBitmap(sized.width, sized.height, Bitmap.Config.RGB_565).also { out ->
                    android.graphics.Canvas(out).apply { drawColor(android.graphics.Color.BLACK); drawBitmap(sized, 0f, 0f, null) }
                    sized.recycle()
                }
            } else sized
            val shrunk = File(file.path + ".jpg")
            shrunk.outputStream().use { opaque.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            opaque.recycle()
            if (shrunk.length() in 1 until file.length()) {
                file.delete()
                shrunk.renameTo(file)
            } else {
                shrunk.delete()
                false
            }
        } catch (e: Exception) {
            Log.d(TAG, "Could not shrink ${file.name}: ${e.message}")
            false
        } catch (e: OutOfMemoryError) {
            false
        }
    }

    private fun filesFor(gameId: Long): List<File> =
        dir.listFiles()?.filter {
            it.name.startsWith("bg_${gameId}_") || it.name.startsWith("bg_${gameId}.") // legacy manual covers
        }.orEmpty()

    private fun extensionFor(mime: String?, url: String): String = when (mime?.lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
            .lowercase().takeIf { it in setOf("png", "jpg", "jpeg", "webp", "gif") } ?: "jpg"
    }

    private companion object {
        const val TAG = "CoverStore"
        /** Long edge of a saved cover: sharp on a 1080p TV, where the hero cover is ~800 px tall. */
        const val MAX_EDGE_PX = 1000
        const val JPEG_QUALITY = 86
        /** Files already this small (and within [MAX_EDGE_PX]) are kept as they are. */
        const val SMALL_ENOUGH_BYTES = 160_000L
        /** Stop downloading covers below this much free space; Android blocks installs near 500 MB. */
        const val MIN_FREE_BYTES = 400L * 1024 * 1024
    }
}
