package com.glyph.launcher.util

import android.content.Context
import android.net.Uri
import java.io.InputStream
import java.util.zip.CRC32

/**
 * Utility for cleaning ROM filenames and computing file hashes.
 */
object HashUtil {

    private val PAREN_TAGS = Regex("\\(.*?\\)")
    private val BRACKET_TAGS = Regex("\\[.*?]")
    private val SEPARATORS = Regex("[_]+|\\s-\\s|(?<=\\S)-(?=\\s)|(?<=\\s)-(?=\\S)")
    private val WHITESPACE = Regex("\\s+")
    private val SCENE_DOTS = Regex("(?<=[A-Za-z])\\.(?=[A-Za-z])")
    private val DISC_TAG = Regex("[(\\[]\\s*(?:disc|disk|cd)\\s*([0-9]+|[a-d])(?:\\s*of\\s*\\d+)?\\s*[)\\]]", RegexOption.IGNORE_CASE)

    /** "Disc 2" for "Final Fantasy VII (USA) (Disc 2).cue", or null for single-disc games. */
    fun discLabel(filename: String): String? =
        DISC_TAG.find(filename)?.groupValues?.get(1)?.let { "Disc ${it.uppercase()}" }

    /** Title shown in the library: the clean name plus the disc number, so discs can be told apart. */
    fun displayTitle(filename: String): String = withDisc(cleanFilename(filename).ifBlank { filename }, filename)

    /** Adds the disc label of [filename] to [title] unless the title already mentions it. */
    fun withDisc(title: String, filename: String): String {
        val disc = discLabel(filename) ?: return title
        return if (title.contains(disc, ignoreCase = true)) title else "$title · $disc"
    }

    /** Remove (region), [!] and similar tags, keeping all other punctuation. */
    fun stripTags(name: String): String = name
        .replace(PAREN_TAGS, "")
        .replace(BRACKET_TAGS, "")
        .replace(WHITESPACE, " ")
        .trim()

    /**
     * Turn a ROM filename into a human-readable title, e.g.
     * "Super_Mario_World_(USA)_[!].sfc" -> "Super Mario World".
     * Keeps meaningful punctuation such as "Spider-Man" or "F-Zero".
     */
    fun cleanFilename(filename: String): String {
        val base = if (filename.contains('.')) filename.substringBeforeLast('.') else filename
        return stripTags(
            base.replace(SCENE_DOTS, " ")   // "Super.Mario.World" scene-style names
                .replace(SEPARATORS, " ")
        ).trim(' ', '-', '.', ',')
    }

    /** CRC32 of a content URI as 8 lowercase hex chars, or null on error. */
    fun computeCrc32(context: Context, uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.use(::computeCrc32)
    } catch (e: Exception) {
        null
    }

    fun computeCrc32(inputStream: InputStream): String {
        val crc = CRC32()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            crc.update(buffer, 0, read)
        }
        return "%08x".format(crc.value)
    }

    /** Size in bytes of a content URI, or null if unknown. */
    fun getFileSize(context: Context, uri: Uri): Long? = try {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { len -> len >= 0 } }
    } catch (e: Exception) {
        null
    }
}
