package com.glyph.launcher.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.glyph.launcher.BuildConfig
import com.glyph.launcher.util.PreferencesManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Where the updater is; the Settings screen draws itself from this. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AvailableUpdate) : UpdateState
    /** [fraction] is 0..1, or null while the size is unknown. */
    data class Downloading(val update: AvailableUpdate, val fraction: Float?) : UpdateState
    /** Downloaded and checked; [note] says why an earlier install attempt stopped, if one did. */
    data class Ready(val update: AvailableUpdate, val note: String? = null) : UpdateState
    data class Installing(val update: AvailableUpdate) : UpdateState
    /** [update] is the release this was about; it keeps its file only when trying again makes sense. */
    data class Failed(val message: String, val update: AvailableUpdate? = null) : UpdateState
}

/**
 * Self-update from GitHub releases.
 *
 * Checks the repository's latest release, and when its tag is a higher version than this app,
 * downloads the release's APK (or the APK inside its zip), checks it really is a newer build of
 * this app signed with the same key, and hands it to Android's installer, which asks the user
 * to confirm. Nothing is installed without that confirmation.
 *
 * To publish an update: raise versionCode and versionName, build a signed release APK, and
 * create a GitHub release tagged with the version ("v1.0.7") with the APK attached.
 */
@Singleton
class UpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val json: Json,
    private val preferences: PreferencesManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null
    private var readyApk: File? = null
    private val updateDir get() = File(context.cacheDir, "update")

    /**
     * False for copies installed by Google Play: the store updates those itself (and does not
     * allow apps to update themselves).
     */
    val supported: Boolean by lazy { installerPackage() != PLAY_STORE }

    /** True when Android will let this app start an install (the "unknown apps" setting). */
    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    // ── Check ────────────────────────────────────────────────────────────────

    /** Quiet check at start-up: at most twice a day, and failures are not shown. */
    fun checkIfDue() {
        if (!supported || busy()) return
        scope.launch {
            if (!preferences.autoUpdateCheck.first()) return@launch
            val last = preferences.lastUpdateCheck.first()
            if (System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return@launch
            check(quiet = true)
        }
    }

    /** Check now, because the user asked. */
    fun check() = check(quiet = false)

    private fun check(quiet: Boolean) {
        if (!supported || busy()) return
        job = scope.launch {
            val before = _state.value
            _state.value = UpdateState.Checking
            try {
                val update = debugLocalUpdate() ?: fetchUpdate()
                if (update == null) {
                    // Only remember a check that found nothing: a pending update is offered
                    // again at the next start instead of waiting out the interval.
                    preferences.setLastUpdateCheck(System.currentTimeMillis())
                    clearDownloads()
                    _state.value = UpdateState.UpToDate
                } else {
                    _state.value = UpdateState.Available(update)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
                _state.value = if (quiet) before.takeUnless { it is UpdateState.Checking } ?: UpdateState.Idle
                else UpdateState.Failed(e.userMessage("Couldn't check for updates."))
            }
        }
    }

    private fun fetchUpdate(): AvailableUpdate? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> return null // the repository has no releases yet
                response.code == 403 || response.code == 429 ->
                    throw UpdateException("GitHub is limiting requests right now. Try again in a while.")
                !response.isSuccessful -> throw UpdateException("GitHub answered with error ${response.code}.")
            }
            val body = response.body?.string() ?: throw UpdateException("GitHub sent an empty answer.")
            val release = json.decodeFromString<GitHubRelease>(body)
            return ReleasePicker.updateFrom(release, installedVersionName())
        }
    }

    // ── Download ─────────────────────────────────────────────────────────────

    /** Download the update that [state] offers (also "try again" after a failed download). */
    fun download() {
        val update = when (val s = _state.value) {
            is UpdateState.Available -> s.update
            is UpdateState.Failed -> s.update ?: return
            else -> return
        }
        val asset = update.asset ?: return
        job = scope.launch {
            _state.value = UpdateState.Downloading(update, 0f.takeIf { asset.size > 0 })
            try {
                clearDownloads()
                val apk = if (asset.downloadUrl.startsWith(LOCAL_SCHEME)) {
                    File(asset.downloadUrl.removePrefix(LOCAL_SCHEME))
                } else {
                    fetchApk(update, asset)
                }
                verify(apk)
                readyApk = apk
                _state.value = UpdateState.Ready(update)
            } catch (e: CancellationException) {
                clearDownloads()
                _state.value = UpdateState.Available(update)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Update download failed", e)
                clearDownloads()
                // A wrong signature or version will not fix itself: drop the file so "try again"
                // is not offered, but keep the release so its page can still be opened.
                val retry = if (e is RejectedUpdateException) update.copy(asset = null) else update
                _state.value = UpdateState.Failed(e.userMessage("The download failed."), retry)
            }
        }
    }

    fun cancelDownload() {
        if (_state.value is UpdateState.Downloading) job?.cancel()
    }

    private suspend fun fetchApk(update: AvailableUpdate, asset: GitHubAsset): File {
        val dir = updateDir.apply { mkdirs() }
        // The download, the unpacked APK and the installer's own copy all need room.
        val needed = asset.size * 3 + SPARE_BYTES
        if (dir.usableSpace < needed) {
            throw UpdateException("Not enough free space: the update needs about ${needed / MB} MB free.")
        }
        val isZip = asset.name.endsWith(".zip", ignoreCase = true)
        val download = File(dir, if (isZip) "download.zip" else "RomVeil-${update.version}.apk")
        client.newCall(Request.Builder().url(asset.downloadUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw UpdateException("The download server answered with error ${response.code}.")
            val body = response.body ?: throw UpdateException("The download was empty.")
            val total = body.contentLength().takeIf { it > 0 } ?: asset.size
            if (total > MAX_DOWNLOAD_BYTES) throw UpdateException("The release file is unexpectedly large.")
            body.byteStream().use { input ->
                download.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = -1
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (done > MAX_DOWNLOAD_BYTES) throw UpdateException("The release file is unexpectedly large.")
                        if (total > 0) {
                            val percent = (done * 100 / total).toInt().coerceIn(0, 100)
                            if (percent != shown) {
                                shown = percent
                                _state.value = UpdateState.Downloading(update, percent / 100f)
                            }
                        }
                    }
                }
            }
        }
        if (!isZip) return download
        val apk = File(dir, "RomVeil-${update.version}.apk")
        try {
            unpackApk(download, apk)
        } finally {
            download.delete()
        }
        return apk
    }

    /** Releases may be a zip with the APK inside; take the (largest) APK out of it. */
    private fun unpackApk(zip: File, target: File) {
        ZipFile(zip).use { archive ->
            val entry = archive.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                .maxByOrNull { it.size }
                ?: throw RejectedUpdateException("The release's zip file has no APK inside.")
            if (entry.size > MAX_DOWNLOAD_BYTES) throw RejectedUpdateException("The APK in the release is unexpectedly large.")
            archive.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
        }
    }

    /** Refuse anything that is not a newer build of this very app, signed like the installed one. */
    private fun verify(apk: File) {
        val pm = context.packageManager
        val archive = archiveInfo(apk) ?: throw RejectedUpdateException("The downloaded file isn't a valid Android app.")
        if (archive.packageName != context.packageName) {
            throw RejectedUpdateException("The downloaded file is a different app (${archive.packageName}).")
        }
        val installed = pm.getPackageInfo(context.packageName, signatureFlags())
        val newCode = PackageInfoCompat.getLongVersionCode(archive)
        val oldCode = PackageInfoCompat.getLongVersionCode(installed)
        if (newCode < oldCode && debugPretendVersion() == null) {
            throw RejectedUpdateException(
                "The release's APK is build $newCode, older than the one installed ($oldCode). " +
                    "The release needs a higher versionCode."
            )
        }
        val newKeys = signers(archive)
        val oldKeys = signers(installed)
        if (newKeys.isNotEmpty() && oldKeys.isNotEmpty() && newKeys.none { it in oldKeys }) {
            throw RejectedUpdateException(
                "This update is signed with a different key than the copy installed here, so Android " +
                    "won't install it over this one. Uninstall RomVeil, then install the new version from the release page."
            )
        }
    }

    // ── Install ──────────────────────────────────────────────────────────────

    /** Hand the downloaded APK to Android's installer; the system then asks the user to confirm. */
    fun install() {
        val update = (_state.value as? UpdateState.Ready)?.update ?: return
        val apk = readyApk?.takeIf { it.exists() } ?: run {
            _state.value = UpdateState.Failed("The downloaded update is gone. Download it again.", update)
            return
        }
        job = scope.launch {
            _state.value = UpdateState.Installing(update)
            try {
                val installer = context.packageManager.packageInstaller
                // Sessions left over from an earlier attempt would pile up otherwise.
                installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(apk.length())
                }
                val sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    session.openWrite("base.apk", 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    val callback = Intent(context, UpdateInstallReceiver::class.java).setAction(UpdateInstallReceiver.ACTION)
                    // Mutable: the system adds the result to the intent.
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                    session.commit(PendingIntent.getBroadcast(context, sessionId, callback, flags).intentSender)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't start the install", e)
                _state.value = UpdateState.Failed(e.userMessage("Android wouldn't start the install."), update)
            }
        }
    }

    /** Result of the install, reported by [UpdateInstallReceiver]. */
    internal fun onInstallResult(status: Int, message: String?) {
        val update = when (val s = _state.value) {
            is UpdateState.Installing -> s.update
            is UpdateState.Ready -> s.update
            else -> null
        }
        Log.i(TAG, "Install result $status: $message")
        when (status) {
            // Normally Android has already restarted the app by now.
            PackageInstaller.STATUS_SUCCESS -> {
                clearDownloads()
                _state.value = UpdateState.UpToDate
            }
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                _state.value = update?.let { UpdateState.Ready(it, "The install was cancelled. Press Install to try again.") } ?: UpdateState.Idle
            else -> _state.value = UpdateState.Failed(
                when (status) {
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough free space to install the update."
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "Android refused the update: it doesn't match the copy installed here. " +
                            "Uninstall RomVeil, then install the new version from the release page."
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installing was blocked on this device."
                    else -> "The install failed" + (message?.let { ": $it" } ?: ".")
                },
                update
            )
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun busy(): Boolean = when (_state.value) {
        is UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Installing -> true
        // Keep a finished download; checking again would throw it away.
        is UpdateState.Ready -> true
        else -> false
    }

    private fun clearDownloads() {
        readyApk = null
        runCatching { updateDir.deleteRecursively() }
    }

    private fun installedVersionName(): String = debugPretendVersion() ?: BuildConfig.VERSION_NAME

    private fun installerPackage(): String? = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(context.packageName).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun archiveInfo(apk: File): PackageInfo? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(apk.path, signatureFlags())
        // Some Android versions leave out the new-style signing info for files; ask the old way.
        if (info != null && signers(info).isEmpty()) {
            pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES)?.let { return it }
        }
        return info
    }

    /** SHA-256 of each signing certificate; empty when Android gave none. */
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.signingInfo != null) {
            val signing = info.signingInfo!!
            if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        } else {
            info.signatures
        }
        return signatures.orEmpty().filterNotNull().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun Exception.userMessage(fallback: String): String = when (this) {
        is UpdateException -> message ?: fallback
        is IOException -> "$fallback Check the internet connection and try again."
        else -> fallback
    }

    // ── Debug builds only: try the update flow without publishing a release ──
    // Files in Android/data/<package>/files:
    //   update_pretend_version.txt  compare releases against this version instead of the real one
    //   update_test.apk             offer this file as the update, skipping GitHub

    private fun debugFile(name: String): File? =
        if (BuildConfig.DEBUG) context.getExternalFilesDir(null)?.let { File(it, name) }?.takeIf { it.isFile } else null

    private fun debugPretendVersion(): String? =
        debugFile("update_pretend_version.txt")?.readText()?.trim()?.takeIf { AppVersion.parse(it) != null }

    private fun debugLocalUpdate(): AvailableUpdate? {
        val apk = debugFile("update_test.apk") ?: return null
        return AvailableUpdate(
            version = "test", title = "Local test build", notes = "From ${apk.name} (debug builds only).",
            pageUrl = "", asset = GitHubAsset(apk.name, apk.length(), LOCAL_SCHEME + apk.path)
        )
    }

    /** A problem worth telling the user about in its own words. */
    private open class UpdateException(message: String) : Exception(message)

    /** The release itself is wrong; downloading it again will not help. */
    private class RejectedUpdateException(message: String) : UpdateException(message)

    private companion object {
        const val TAG = "UpdateManager"
        const val PLAY_STORE = "com.android.vending"
        const val LOCAL_SCHEME = "local-file:"
        const val CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
        const val MB = 1024L * 1024L
        const val SPARE_BYTES = 50 * MB
        const val MAX_DOWNLOAD_BYTES = 300 * MB
    }
}
