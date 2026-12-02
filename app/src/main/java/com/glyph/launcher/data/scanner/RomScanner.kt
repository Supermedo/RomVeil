package com.glyph.launcher.data.scanner

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.util.HashUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scans a user-selected folder tree (Storage Access Framework) for ROM files.
 *
 * Uses one `DocumentsContract` query per folder instead of `DocumentFile.listFiles()`
 * (which makes several IPC calls per file), so large libraries scan much faster.
 *
 * Two modes:
 *  - forced platform: every file with one of that platform's extensions belongs to it
 *  - auto-detect: the platform comes from the extension, or from the nearest folder name
 *    ("SNES", "PS1", "Mega Drive"…) when the extension is shared (.zip, .iso, .cue…)
 */
@Singleton
class RomScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class ScanResult(
        val discovered: List<GameEntity>,
        val skippedCount: Int,
        val totalScanned: Int,
        /** URIs of every file that is present on disk (added or not). */
        val seenUris: Set<String>,
        /** False if some folder could not be read; callers must not prune missing games then. */
        val completed: Boolean
    )

    private class Entry(val docId: String, val name: String, val isDir: Boolean)

    suspend fun scan(
        rootUri: Uri,
        forcePlatform: Platform? = null,
        existingUris: Set<String> = emptySet(),
        onProgress: ((scanned: Int, currentFile: String) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(rootUri) }.getOrNull()
            ?: return@withContext ScanResult(emptyList(), 0, 0, emptySet(), completed = false)

        val discovered = mutableListOf<GameEntity>()
        val seen = HashSet<String>()
        var scanned = 0
        var skipped = 0
        var completed = true

        // Breadth-first walk. Each queue item carries the folder names from the root down,
        // so the platform can be inferred from any ancestor ("Roms/PS1/Final Fantasy VII/").
        val queue = ArrayDeque<Pair<String, List<String>>>()
        queue.add(rootDocId to listOfNotNull(rootDocId.substringAfterLast('/').substringAfterLast(':')))

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (dirId, path) = queue.removeFirst()
            val children = listChildren(rootUri, dirId)
            if (children == null) {
                completed = false
                continue
            }

            val (dirs, files) = children.filterNot { it.name.startsWith(".") }.partition { it.isDir }
            dirs.filterNot { it.name.lowercase() in IGNORED_FOLDERS }
                .forEach { queue.add(it.docId to (path + it.name)) }

            val extensionsHere = files.map { extensionOf(it.name) }.toSet()
            val hasPlaylist = ".m3u" in extensionsHere
            val hasCueOrGdi = ".cue" in extensionsHere || ".gdi" in extensionsHere

            for (file in files) {
                val uri = DocumentsContract.buildDocumentUriUsingTree(rootUri, file.docId).toString()
                seen += uri
                scanned++
                onProgress?.invoke(scanned, file.name)

                if (uri in existingUris) { skipped++; continue }

                val ext = extensionOf(file.name)
                // Track files belong to their .cue/.gdi sheet; discs belong to their .m3u playlist.
                if ((ext == ".bin" || ext == ".raw") && hasCueOrGdi) { skipped++; continue }
                if (hasPlaylist && ext in MULTI_DISC_EXTENSIONS) { skipped++; continue }

                val platform = when {
                    forcePlatform != null -> forcePlatform.takeIf { ext in it.extensions }
                    else -> detectPlatform(ext, path)
                }
                if (platform == null) { skipped++; continue }

                discovered += GameEntity(
                    fileUri = uri,
                    filename = file.name,
                    displayTitle = HashUtil.displayTitle(file.name),
                    platformTag = platform.tag
                )
            }
        }

        Log.d(TAG, "Scan of $rootUri: $scanned files, ${discovered.size} new, $skipped skipped, completed=$completed")
        ScanResult(discovered, skipped, scanned, seen, completed)
    }

    private fun detectPlatform(ext: String, folderPath: List<String>): Platform? {
        val candidates = Platform.fromExtension(ext)
        if (candidates.isEmpty()) return null
        // Nearest folder that names a console wins.
        for (folder in folderPath.asReversed()) {
            Platform.fromFolderName(folder, candidates)?.let { return it }
        }
        // Unambiguous extensions (.sfc, .gba…) need no folder hint. Ambiguous ones (.zip, .iso)
        // are skipped rather than guessed: a wrong console is worse than a missing game.
        return candidates.singleOrNull()
    }

    private fun listChildren(treeUri: Uri, parentDocId: String): List<Entry>? = try {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    add(Entry(id, name, c.getString(2) == Document.MIME_TYPE_DIR))
                }
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not list $parentDocId: ${e.message}")
        null
    }

    private fun extensionOf(name: String) = "." + name.substringAfterLast('.', "").lowercase()

    companion object {
        private const val TAG = "RomScanner"
        const val AUTO_DETECT_TAG = "auto"

        private val MULTI_DISC_EXTENSIONS = setOf(".cue", ".chd", ".iso", ".pbp", ".gdi", ".cdi", ".ecm", ".ccd")
        private val IGNORED_FOLDERS = setOf(
            "bios", "media", "images", "downloaded_images", "downloaded_media",
            "screenshots", "videos", "manuals", "snaps", "boxart", "covers", "saves", "states"
        )

        /**
         * Prefix shared by the document URIs of every file inside [treeUri], e.g.
         * `content://…/tree/primary%3ARoms/document/primary%3ARoms`.
         */
        fun documentUriPrefix(treeUri: Uri): String {
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
            return DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId).toString()
        }
    }
}
