package com.glyph.launcher.util

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.domain.model.EmulatorInfo
import com.glyph.launcher.domain.model.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Launches ROMs in emulators using the intent format each emulator understands.
 *
 * Emulators disagree about how they want to receive a game: some need a `content://` URI
 * with a read grant, some a FileProvider URI, some a raw `file://` path, some a specific
 * activity or extra. Each emulator family gets its own ordered list of strategies; the
 * first one the system accepts wins, and generic strategies follow as a fallback.
 *
 * `file://` URIs only work because [com.glyph.launcher.GlyphApplication] relaxes the
 * StrictMode VM policy — the same approach Daijisho and other launchers use.
 */
object EmulatorLauncher {

    private const val TAG = "EmulatorLauncher"
    private const val OCTET = "application/octet-stream"

    enum class LaunchResult {
        /** The emulator accepted the game. */
        LAUNCHED,
        /** Every strategy failed; the emulator was opened without a game. */
        OPENED_EMULATOR_ONLY,
        /** Nothing could be started (emulator missing or broken). */
        FAILED
    }

    data class DetectionResult(
        val platform: Platform,
        val installed: List<EmulatorInfo>,
        val notInstalled: List<EmulatorInfo>
    )

    // ── Detection & download ─────────────────────────────────────────────────

    fun detectInstalledEmulators(context: Context, platform: Platform): DetectionResult {
        val (installed, missing) = platform.defaultEmulators.partition {
            isPackageInstalled(context.packageManager, it.packageName)
        }
        return DetectionResult(platform, installed, missing)
    }

    fun isEmulatorInstalled(context: Context, packageName: String): Boolean =
        isPackageInstalled(context.packageManager, packageName)

    fun openDownloadPage(context: Context, emulator: EmulatorInfo) {
        val url = emulator.downloadUrl
        if (url != null && start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).newTask(), "download page")) return
        openPlayStore(context, emulator.packageName)
    }

    fun openPlayStore(context: Context, packageName: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).newTask()
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")).newTask()
        if (!start(context, market, "Play Store") && !start(context, web, "Play Store web")) {
            Toast.makeText(context, "Could not open download page", Toast.LENGTH_SHORT).show()
        }
    }

    // ── Launch ───────────────────────────────────────────────────────────────

    /**
     * Launch [game] in [emulatorPackage]. Suspends because some fallbacks copy the ROM to
     * shared storage, which must not happen on the main thread.
     */
    suspend fun launchGame(context: Context, game: GameEntity, emulatorPackage: String): LaunchResult {
        val safUri = Uri.parse(game.fileUri)
        val realPath = resolveRealPath(safUri)
        val platform = Platform.fromTag(game.platformTag)
        val l = Launch(context, emulatorPackage, safUri, realPath, game.filename, platform)
        Log.d(TAG, "Launching $emulatorPackage with uri=$safUri path=$realPath")

        val launched = when {
            emulatorPackage.startsWith("org.ppsspp") -> l.ppsspp()
            emulatorPackage == "xyz.aethersx2.android" -> l.netherSx2()
            emulatorPackage.startsWith("org.dolphinemu") -> l.dolphin()
            emulatorPackage == "com.explusalpha.NeoEmu" -> l.neoEmu()
            emulatorPackage.startsWith("com.explusalpha") -> l.explusAlpha()
            emulatorPackage.startsWith("it.dbtecno") || emulatorPackage.contains("duckstation") -> l.contentFirst()
            platform == Platform.DREAMCAST && emulatorPackage in DREAMCAST_ACTIVITIES -> l.dreamcast()
            emulatorPackage == "org.mupen64plusae.v3.fzurita" -> l.mupen64()
            emulatorPackage.startsWith("com.retroarch") -> l.retroArch()
            else -> false
        } || l.generic()

        if (launched) return LaunchResult.LAUNCHED

        Log.w(TAG, "All launch strategies failed for $emulatorPackage")
        val launcherIntent = context.packageManager.getLaunchIntentForPackage(emulatorPackage)?.newTask()
        return if (launcherIntent != null && start(context, launcherIntent, "open emulator")) {
            LaunchResult.OPENED_EMULATOR_ONLY
        } else {
            LaunchResult.FAILED
        }
    }

    /** One launch attempt: the game, the emulator, and the URIs we can offer it. */
    private class Launch(
        val context: Context,
        val pkg: String,
        val safUri: Uri,
        val realPath: String?,
        val filename: String,
        val platform: Platform?
    ) {
        val isContent = safUri.scheme == "content"
        val isScopedStorage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        private val extension = filename.substringAfterLast('.', "").lowercase()

        /** FileProvider URI for the real path (lets other apps read the file through us). */
        val fileProviderUri: Uri? by lazy { realPath?.let { fileProviderUriFor(context, it) } }

        /** Send ACTION_VIEW with [data]. Returns true if the system accepted the intent. */
        fun view(
            data: Uri,
            mime: String? = OCTET,
            activity: String? = null,
            clip: Boolean = false,
            clearTop: Boolean = false,
            extras: Intent.() -> Unit = {}
        ): Boolean {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                if (mime != null) setDataAndType(data, mime) else setData(data)
                if (activity != null) component = ComponentName(pkg, activity) else setPackage(pkg)
                if (clip) clipData = ClipData.newRawUri("", data)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (clearTop) addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                extras()
            }
            return start(context, intent, "$pkg ${data.scheme} ${mime ?: "no-mime"}")
        }

        fun fileUri(path: String): Uri = Uri.fromFile(File(path))

        /** Try the ROM's specific MIME type, then generic ones. */
        fun viewWithMimes(data: Uri, clip: Boolean = false, clearTop: Boolean = false, activity: String? = null): Boolean =
            listOf(romMimeType(extension), OCTET, "*/*").distinct()
                .any { view(data, it, activity = activity, clip = clip, clearTop = clearTop) }

        // ── Per-emulator strategies ─────────────────────────────────────────

        /** PPSSPP only loads the game when PpssppActivity receives it (same class for every edition). */
        fun ppsspp(): Boolean {
            val activity = "org.ppsspp.ppsspp.PpssppActivity"
            return (isContent && view(safUri, activity = activity, clearTop = true)) ||
                (isScopedStorage && fileProviderUri?.let { view(it, activity = activity, clearTop = true) } == true) ||
                (!isScopedStorage && realPath != null && view(fileUri(realPath), activity = activity))
        }

        /** NetherSX2/AetherSX2 boots from EmulationActivity with a `bootPath` extra. */
        fun netherSx2(): Boolean {
            val uri = when {
                isContent -> safUri
                isScopedStorage -> fileProviderUri ?: safUri
                else -> safUri
            }
            val intent = Intent().apply {
                component = ComponentName(pkg, "xyz.aethersx2.android.EmulationActivity")
                data = uri
                putExtra("bootPath", uri.toString())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return start(context, intent, "NetherSX2")
        }

        /** Dolphin reads intent.data through ContentResolver; older builds use AutoStartFile. */
        fun dolphin(): Boolean {
            val activity = if (pkg == "org.dolphinemu.mmjr") "org.dolphinemu.mmjr.ui.main.MainActivity"
            else "org.dolphinemu.dolphinemu.ui.main.MainActivity"
            if (isContent && view(safUri, mime = null, activity = activity, clip = true, clearTop = true)) return true
            if (isScopedStorage && fileProviderUri?.let { view(it, mime = null, activity = activity, clip = true, clearTop = true) } == true) return true
            if (!isScopedStorage && realPath != null) {
                val autoStart = Intent().apply {
                    component = ComponentName(pkg, activity)
                    putExtra("AutoStartFile", realPath)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (start(context, autoStart, "Dolphin AutoStartFile")) return true
            }
            return false
        }

        /** Robert Broglia's *.emu apps (Snes9x EX+, MD.emu, GBA.emu…) need a content URI with a grant. */
        fun explusAlpha(): Boolean =
            (isContent && view(safUri)) ||
                (!isScopedStorage && realPath != null && viewWithMimes(fileUri(realPath)))

        /** NEO.emu: like the other *.emu apps, but .zip sets must be sent as application/zip. */
        suspend fun neoEmu(): Boolean {
            val mimes = listOfNotNull(if (extension == "zip") "application/zip" else null, OCTET, "*/*")
            if (isContent && mimes.any { view(safUri, it, clip = true, clearTop = true) }) return true
            if (isScopedStorage && fileProviderUri?.let { fp -> mimes.any { view(fp, it, clip = true, clearTop = true) } } == true) return true
            if (isContent) {
                val copy = copyToSharedStorage(context, safUri, filename) ?: return false
                val fp = fileProviderUriFor(context, copy)
                if (isScopedStorage && fp != null && view(fp, mimes.first(), clip = true, clearTop = true)) return true
                if (!isScopedStorage && viewWithMimes(fileUri(copy))) return true
            }
            return false
        }

        /** DuckStation and Pizza Boy: FileProvider (or SAF) URI with ClipData. */
        fun contentFirst(): Boolean {
            val uri = (if (isScopedStorage) fileProviderUri else null) ?: safUri
            return viewWithMimes(uri, clip = true, clearTop = true)
        }

        /** Redream wants a FileProvider URI; Flycast/Reicast prefer the SAF URI, then raw paths. */
        fun dreamcast(): Boolean {
            val activity = DREAMCAST_ACTIVITIES[pkg]
            if (pkg == "io.recompiled.redream" && fileProviderUri?.let { view(it, "*/*", activity = activity) } == true) return true
            if (pkg != "io.recompiled.redream" && isContent && view(safUri, activity = activity)) return true
            if (realPath != null) {
                // Some builds only accept a bare path ("Cannot stat file://…" otherwise).
                if (view(Uri.parse(realPath), "*/*", activity = activity, clearTop = true) {
                        putExtra("rom", realPath); putExtra("path", realPath)
                    }) return true
                if (view(fileUri(realPath), "*/*", clearTop = true)) return true
            }
            return false
        }

        /** Mupen64Plus FZ loads reliably only through SplashActivity. */
        fun mupen64(): Boolean {
            fun tryUri(uri: Uri) = view(uri, activity = "paulscode.android.mupen64plusae.SplashActivity", clip = true) || view(uri)
            return fileProviderUri?.let(::tryUri) == true ||
                (isContent && tryUri(safUri)) ||
                (realPath != null && tryUri(fileUri(realPath)))
        }

        /**
         * RetroArch usually has All Files Access, so a raw path works best (content URIs often
         * give a black screen). The core comes from the platform's preferred core list.
         */
        suspend fun retroArch(): Boolean {
            val core = platform?.retroArchCoreFiles?.firstOrNull()?.let { "/data/user/0/$pkg/cores/$it" }
            val config = File(Environment.getExternalStorageDirectory(), "Android/data/$pkg/files/retroarch.cfg").absolutePath

            fun future(path: String): Boolean {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture")
                    putExtra("ROM", path)
                    core?.let { putExtra("LIBRETRO", it) }
                    putExtra("CONFIGFILE", config)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                return start(context, intent, "RetroArch future")
            }

            if (realPath != null && (future(realPath) || view(fileUri(realPath), clearTop = true) { putExtra("ROM", realPath) })) return true
            if (isContent) {
                val copy = copyToSharedStorage(context, safUri, filename)
                if (copy != null && future(copy)) return true
            }
            val uri = fileProviderUri ?: safUri.takeIf { isContent } ?: return false
            return view(uri)
        }

        /** Fallbacks for emulators without special handling. */
        fun generic(): Boolean =
            (realPath != null && (viewWithMimes(fileUri(realPath)) || view(fileUri(realPath), mime = null))) ||
                view(safUri) ||
                (isScopedStorage && fileProviderUri?.let { viewWithMimes(it, clip = true, clearTop = true) } == true)
    }

    private val DREAMCAST_ACTIVITIES = mapOf(
        "io.recompiled.redream" to "io.recompiled.redream.MainActivity",
        "com.flycast.emulator" to "com.flycast.emulator.MainActivity",
        "com.reicast.emulator" to "com.reicast.emulator.MainActivity"
    )

    // ── Shared storage copy ──────────────────────────────────────────────────

    /**
     * Copy a ROM that only exists behind a content URI (e.g. from a cloud or USB provider)
     * into `Download/RomVeil`, where emulators with storage access can read it. An existing
     * copy of the same size is reused, and only the most recent copies are kept.
     */
    private suspend fun copyToSharedStorage(context: Context, source: Uri, filename: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "RomVeil")
                if (!dir.exists() && !dir.mkdirs()) return@withContext null
                val target = File(dir, filename.replace(Regex("[\\\\/:*?\"<>|]"), "_"))
                val size = HashUtil.getFileSize(context, source)
                if (target.exists() && size != null && target.length() == size) return@withContext target.absolutePath

                val temp = File(dir, target.name + ".part")
                context.contentResolver.openInputStream(source)?.use { input ->
                    temp.outputStream().use { input.copyTo(it) }
                } ?: return@withContext null
                if (!temp.renameTo(target)) { temp.delete(); return@withContext null }
                target.setLastModified(System.currentTimeMillis())

                dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
                    ?.drop(MAX_SHARED_COPIES)?.forEach { it.delete() }
                target.absolutePath
            } catch (e: Exception) {
                Log.w(TAG, "Copy to shared storage failed: ${e.message}")
                null
            }
        }

    private const val MAX_SHARED_COPIES = 3

    // ── SAF URI to real path ─────────────────────────────────────────────────

    /**
     * Resolve a SAF `content://` URI to a filesystem path. Works for internal storage
     * and SD cards served by the external-storage provider.
     */
    fun resolveRealPath(uri: Uri): String? {
        if (uri.scheme == "file") return uri.path
        if (uri.authority == "com.android.externalstorage.documents") {
            val docId = extractDocumentId(uri) ?: return null
            val type = docId.substringBefore(':', "")
            val relative = docId.substringAfter(':', "")
            if (type.isEmpty()) return null
            return if (type.equals("primary", ignoreCase = true)) {
                "${Environment.getExternalStorageDirectory().absolutePath}/$relative"
            } else {
                "/storage/$type/$relative"
            }
        }
        return uri.path?.takeIf { it.startsWith("/storage/") }
    }

    private fun extractDocumentId(uri: Uri): String? {
        runCatching { if (DocumentsContract.isDocumentUri(null, uri)) return DocumentsContract.getDocumentId(uri) }
        val path = uri.encodedPath ?: return null
        path.lastIndexOf("/document/").takeIf { it >= 0 }?.let { return Uri.decode(path.substring(it + "/document/".length)) }
        path.indexOf("/tree/").takeIf { it >= 0 }?.let { return Uri.decode(path.substring(it + "/tree/".length)) }
        return null
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun fileProviderUriFor(context: Context, path: String): Uri? = try {
        val file = File(path)
        if (file.canRead()) FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) else null
    } catch (e: Exception) {
        Log.d(TAG, "FileProvider URI failed for $path: ${e.message}")
        null
    }

    private fun start(context: Context, intent: Intent, label: String): Boolean = try {
        context.startActivity(intent)
        Log.d(TAG, "Started: $label")
        true
    } catch (e: Exception) {
        Log.d(TAG, "Failed: $label — ${e.javaClass.simpleName}: ${e.message}")
        false
    }

    private fun Intent.newTask(): Intent = addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0)
        }
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun romMimeType(ext: String): String = when (ext) {
        "sfc", "smc" -> "application/x-snes-rom"
        "nes" -> "application/x-nes-rom"
        "gba" -> "application/x-gba-rom"
        "gb", "gbc" -> "application/x-gameboy-rom"
        "n64", "z64", "v64" -> "application/x-n64-rom"
        "nds" -> "application/x-nintendo-ds-rom"
        "gen", "md", "smd" -> "application/x-genesis-rom"
        "zip" -> "application/zip"
        else -> OCTET
    }
}
