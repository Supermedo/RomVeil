package com.glyph.launcher.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glyph.launcher.data.repository.GameRepository
import com.glyph.launcher.data.repository.ScrapingController
import com.glyph.launcher.data.repository.ScrapingProgress
import com.glyph.launcher.data.scanner.RomScanner
import com.glyph.launcher.data.update.UpdateManager
import com.glyph.launcher.data.update.UpdateState
import com.glyph.launcher.domain.model.EmulatorInfo
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.util.EmulatorLauncher
import com.glyph.launcher.util.FolderMapping
import com.glyph.launcher.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: GameRepository,
    private val preferencesManager: PreferencesManager,
    private val scrapingController: ScrapingController,
    private val updateManager: UpdateManager
) : ViewModel() {

    /** Emulator status for one system. */
    data class SystemEmulators(
        val platform: Platform,
        val installed: List<EmulatorInfo>,
        val notInstalled: List<EmulatorInfo>,
        /** Package of the default emulator, or null to ask each time. */
        val defaultPackage: String?
    ) {
        val defaultName: String?
            get() = defaultPackage?.let { pkg -> (installed + notInstalled).firstOrNull { it.packageName == pkg }?.displayName ?: pkg }
    }

    data class ScanState(val scanned: Int = 0, val currentFile: String? = null)

    /** A folder or file waiting for the user to choose its system. */
    sealed interface PendingPick {
        data class Folder(val uri: String, val name: String) : PendingPick
        data class Rom(val uri: String, val filename: String, val candidates: List<Platform>) : PendingPick
    }

    data class Credentials(
        val theGamesDb: String = "",
        val rawg: String = "",
        val mobyGames: String = "",
        val ssDevId: String = "",
        val ssDevPass: String = "",
        val ssUser: String = "",
        val ssPass: String = ""
    )

    data class UiState(
        val gameCount: Int = 0,
        val totalPlays: Int = 0,
        val folders: List<FolderMapping> = emptyList(),
        val systems: List<SystemEmulators> = emptyList(),
        val systemsLoading: Boolean = true,
        val scan: ScanState? = null,
        val scraping: ScrapingProgress? = null,
        val isScraping: Boolean = false,
        val pendingPick: PendingPick? = null,
        val credentials: Credentials = Credentials(),
        /** Credentials as last saved, to show whether the form has unsaved changes. */
        val savedCredentials: Credentials = Credentials(),
        val defaultScraper: String = "default",
        val autoScrape: Boolean = true,
        val dynamicAccent: Boolean = true,
        val mediaCovers: Boolean = true,
        val autoUpdateCheck: Boolean = true
    ) {
        val credentialsDirty: Boolean get() = credentials != savedCredentials
        val isScanning: Boolean get() = scan != null
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            combine(repository.observeGameCount(), repository.observeTotalPlays()) { games, plays -> games to plays }
                .collect { (games, plays) -> _uiState.update { it.copy(gameCount = games, totalPlays = plays) } }
        }
        viewModelScope.launch {
            preferencesManager.folderMappings.collect { folders -> _uiState.update { it.copy(folders = folders) } }
        }
        viewModelScope.launch {
            scrapingController.state.collect { s -> _uiState.update { it.copy(isScraping = s.isScraping, scraping = s.progress) } }
        }
        viewModelScope.launch {
            preferencesManager.autoScrape.collect { on -> _uiState.update { it.copy(autoScrape = on) } }
        }
        viewModelScope.launch {
            preferencesManager.dynamicAccent.collect { on -> _uiState.update { it.copy(dynamicAccent = on) } }
        }
        viewModelScope.launch {
            preferencesManager.mediaCovers.collect { on -> _uiState.update { it.copy(mediaCovers = on) } }
        }
        viewModelScope.launch {
            preferencesManager.defaultScraper.collect { id -> _uiState.update { it.copy(defaultScraper = id) } }
        }
        viewModelScope.launch {
            preferencesManager.autoUpdateCheck.collect { on -> _uiState.update { it.copy(autoUpdateCheck = on) } }
        }
        viewModelScope.launch { loadCredentials() }
        refreshSystems()
    }

    private fun message(text: String) {
        _messages.trySend(text)
    }

    // ── Systems & emulators ──────────────────────────────────────────────────

    /** Re-detect installed emulators (package manager calls run off the main thread). */
    fun refreshSystems() {
        viewModelScope.launch {
            val systems = withContext(Dispatchers.IO) {
                Platform.entries.map { platform ->
                    val detection = EmulatorLauncher.detectInstalledEmulators(context, platform)
                    SystemEmulators(
                        platform = platform,
                        installed = detection.installed,
                        notInstalled = detection.notInstalled,
                        defaultPackage = preferencesManager.getEmulatorPreference(platform.tag).first()
                    )
                }
            }
            _uiState.update { it.copy(systems = systems, systemsLoading = false) }
        }
    }

    /** Set the default emulator for a system; null means "ask every time". */
    fun setDefaultEmulator(platform: Platform, packageName: String?) {
        viewModelScope.launch {
            preferencesManager.setEmulatorPreference(platform.tag, packageName)
            _uiState.update { state ->
                state.copy(systems = state.systems.map { if (it.platform == platform) it.copy(defaultPackage = packageName) else it })
            }
        }
    }

    // ── Folders & scanning ───────────────────────────────────────────────────

    fun onFolderPicked(uri: Uri) {
        // Keep access across reboots. Some providers don't support persistable grants.
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure { Log.w(TAG, "No persistable permission for $uri", it) }
        val name = folderName(uri)
        if (_uiState.value.folders.any { it.uri == uri.toString() }) {
            message("$name is already in your library — rescanning it")
            rescanFolder(uri.toString())
            return
        }
        _uiState.update { it.copy(pendingPick = PendingPick.Folder(uri.toString(), name)) }
    }

    /** System chosen for the pending folder ([RomScanner.AUTO_DETECT_TAG] = detect by sub-folder names). */
    fun onSystemChosenForFolder(tag: String) {
        val pick = _uiState.value.pendingPick as? PendingPick.Folder ?: return
        _uiState.update { it.copy(pendingPick = null) }
        viewModelScope.launch {
            preferencesManager.addFolderMapping(FolderMapping(pick.uri, tag, pick.name))
            val found = scan(listOf(FolderMapping(pick.uri, tag, pick.name)))
            message(if (found > 0) "Added $found games from ${pick.name}" else "No new games found in ${pick.name}")
            if (found > 0) maybeAutoScrape()
        }
    }

    fun dismissPick() {
        _uiState.update { it.copy(pendingPick = null) }
    }

    /** Remove a folder and every game that came from it. */
    fun removeFolder(mapping: FolderMapping) {
        viewModelScope.launch {
            preferencesManager.removeFolderMapping(mapping.uri)
            val removed = repository.removeGamesInFolder(Uri.parse(mapping.uri))
            runCatching {
                context.contentResolver.releasePersistableUriPermission(Uri.parse(mapping.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            message("Removed ${mapping.folderName}" + if (removed > 0) " and $removed games" else "")
        }
    }

    fun rescanAll() {
        val folders = _uiState.value.folders
        if (folders.isEmpty()) {
            message("Add a ROM folder first")
            return
        }
        viewModelScope.launch {
            val found = scan(folders)
            message(if (found > 0) "Found $found new games" else "Library is up to date")
            if (found > 0) maybeAutoScrape()
        }
    }

    private fun rescanFolder(uri: String) {
        val mapping = _uiState.value.folders.firstOrNull { it.uri == uri } ?: return
        viewModelScope.launch {
            val found = scan(listOf(mapping))
            if (found > 0) maybeAutoScrape()
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
    }

    /** Scan [folders] one after another; returns how many new games were added. */
    private suspend fun scan(folders: List<FolderMapping>): Int {
        if (_uiState.value.isScanning) return 0
        var found = 0
        val job = viewModelScope.launch {
            _uiState.update { it.copy(scan = ScanState()) }
            var offset = 0
            for (folder in folders) {
                val platform = Platform.fromTag(folder.platformTag) // null for auto-detect
                try {
                    val result = repository.scanDirectory(Uri.parse(folder.uri), platform) { scanned, file ->
                        // StateFlow updates are thread-safe; no coroutine per file needed.
                        _uiState.update { it.copy(scan = ScanState(offset + scanned, file)) }
                    }
                    offset += result.totalScanned
                    found += result.discovered.size
                    if (!result.completed) message("Couldn't read all of ${folder.folderName}. Try removing and re-adding it.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Scan failed for ${folder.uri}", e)
                    message("Couldn't scan ${folder.folderName}")
                }
            }
        }
        scanJob = job
        try {
            job.join()
        } finally {
            _uiState.update { it.copy(scan = null) }
            scanJob = null
        }
        return found
    }

    private suspend fun maybeAutoScrape() {
        if (preferencesManager.autoScrape.first()) scrapingController.startScraping()
    }

    fun onRomFilePicked(uri: Uri) {
        viewModelScope.launch {
            val filename = withContext(Dispatchers.IO) { repository.displayName(uri) }
            if (filename == null) {
                message("Couldn't read that file")
                return@launch
            }
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val candidates = Platform.fromExtension("." + filename.substringAfterLast('.', "").lowercase())
            when (candidates.size) {
                0 -> message("RomVeil doesn't recognise .${filename.substringAfterLast('.', "?")} files")
                1 -> addSingleRom(uri.toString(), candidates.first())
                else -> _uiState.update { it.copy(pendingPick = PendingPick.Rom(uri.toString(), filename, candidates)) }
            }
        }
    }

    fun onSystemChosenForRom(platform: Platform) {
        val pick = _uiState.value.pendingPick as? PendingPick.Rom ?: return
        _uiState.update { it.copy(pendingPick = null) }
        addSingleRom(pick.uri, platform)
    }

    private fun addSingleRom(uri: String, platform: Platform) {
        viewModelScope.launch {
            val game = repository.addSingleRom(Uri.parse(uri), platform.tag)
            if (game == null) {
                message("That game is already in your library")
            } else {
                message("Added ${game.displayTitle}")
                maybeAutoScrape()
            }
        }
    }

    fun clearLibrary() {
        viewModelScope.launch {
            scrapingController.stopScraping()
            repository.deleteAllGames()
            message("Library cleared. Rescan to add your games again.")
        }
    }

    // ── Artwork ──────────────────────────────────────────────────────────────

    fun scrapeMissing() {
        scrapingController.startScraping()
    }

    fun rescrapeEverything() {
        scrapingController.resetAndStartScraping()
    }

    fun stopScraping() = scrapingController.stopScraping()

    fun setDefaultScraper(id: String) {
        viewModelScope.launch { preferencesManager.setDefaultScraper(id) }
    }

    fun editCredentials(transform: (Credentials) -> Credentials) {
        _uiState.update { it.copy(credentials = transform(it.credentials)) }
    }

    fun saveCredentials() {
        viewModelScope.launch {
            val c = _uiState.value.credentials.trimmed()
            preferencesManager.setTheGamesDbApiKey(c.theGamesDb)
            preferencesManager.setRawgApiKey(c.rawg)
            preferencesManager.setMobyGamesApiKey(c.mobyGames)
            preferencesManager.setSsDevId(c.ssDevId)
            preferencesManager.setSsDevPass(c.ssDevPass)
            preferencesManager.setSsUser(c.ssUser)
            preferencesManager.setSsPass(c.ssPass)
            // New ScreenScraper credentials deserve a fresh try even if it was disabled this session.
            repository.resetScraperBackoff()
            _uiState.update { it.copy(credentials = c, savedCredentials = c) }
            message("Saved")
        }
    }

    private suspend fun loadCredentials() {
        val c = Credentials(
            theGamesDb = preferencesManager.theGamesDbApiKey.first(),
            rawg = preferencesManager.rawgApiKey.first(),
            mobyGames = preferencesManager.mobyGamesApiKey.first(),
            ssDevId = preferencesManager.ssDevId.first(),
            ssDevPass = preferencesManager.ssDevPass.first(),
            ssUser = preferencesManager.ssUser.first(),
            ssPass = preferencesManager.ssPass.first()
        )
        _uiState.update { it.copy(credentials = c, savedCredentials = c) }
    }

    private fun Credentials.trimmed() = Credentials(
        theGamesDb.trim(), rawg.trim(), mobyGames.trim(), ssDevId.trim(), ssDevPass.trim(), ssUser.trim(), ssPass.trim()
    )

    // ── Preferences ──────────────────────────────────────────────────────────

    fun setAutoScrape(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoScrape(enabled) }
    }

    fun setDynamicAccent(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setDynamicAccent(enabled) }
    }

    // ── Updates ──────────────────────────────────────────────────────────────

    val updateState: StateFlow<UpdateState> = updateManager.state

    /** False for copies installed by Google Play, which updates them itself. */
    val updatesSupported: Boolean get() = updateManager.supported

    fun canInstallUpdates(): Boolean = updateManager.canInstallPackages()

    fun checkForUpdate() = updateManager.check()
    fun downloadUpdate() = updateManager.download()
    fun cancelUpdateDownload() = updateManager.cancelDownload()
    fun installUpdate() = updateManager.install()

    fun setAutoUpdateCheck(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoUpdateCheck(enabled) }
    }

    fun setMediaCovers(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setMediaCovers(enabled) }
    }

    private fun folderName(uri: Uri): String {
        val docId = runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return "Folder"
        return docId.substringAfterLast(':').substringAfterLast('/').ifBlank { docId.substringBefore(':').ifBlank { "Folder" } }
    }

    private companion object {
        const val TAG = "SettingsViewModel"
    }
}

/** Tag used when the user picks "Auto-detect" for a folder. */
val AUTO_DETECT_TAG: String get() = RomScanner.AUTO_DETECT_TAG
