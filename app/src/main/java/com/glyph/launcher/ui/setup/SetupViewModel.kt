package com.glyph.launcher.ui.setup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glyph.launcher.data.repository.GameRepository
import com.glyph.launcher.data.repository.ScrapingController
import com.glyph.launcher.data.scanner.RomScanner
import com.glyph.launcher.domain.model.EmulatorInfo
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.util.EmulatorLauncher
import com.glyph.launcher.util.FolderMapping
import com.glyph.launcher.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * First-run setup: add folders → scan → pick emulators for the systems that were found → done.
 *
 * Artwork is fetched in the background once setup finishes (if enabled), so setup never waits on
 * the network. The old flow blocked on a "scraping" step that could hang forever if the
 * scrape finished before the screen started watching it.
 */
@HiltViewModel
class SetupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesManager: PreferencesManager,
    private val repository: GameRepository,
    private val scrapingController: ScrapingController
) : ViewModel() {

    enum class Step { WELCOME, FOLDERS, SCANNING, EMULATORS, DONE }

    data class SystemChoice(
        val platform: Platform,
        val gameCount: Int,
        val installed: List<EmulatorInfo>,
        val notInstalled: List<EmulatorInfo>,
        val selected: String?
    )

    data class ScanProgress(val folder: String = "", val file: String = "", val scanned: Int = 0)

    data class UiState(
        val step: Step = Step.WELCOME,
        val folders: List<FolderMapping> = emptyList(),
        val pendingFolder: Pair<String, String>? = null, // uri to name
        val scan: ScanProgress = ScanProgress(),
        val discovered: Int = 0,
        val systems: List<SystemChoice> = emptyList(),
        val autoScrape: Boolean = true,
        val error: String? = null
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesManager.folderMappings.collect { f -> _uiState.update { it.copy(folders = f) } }
        }
        viewModelScope.launch {
            preferencesManager.autoScrape.collect { on -> _uiState.update { it.copy(autoScrape = on) } }
        }
    }

    fun goTo(step: Step) {
        _uiState.update { it.copy(step = step, error = null) }
    }

    /** Back button: previous step, or false when already on the first one. */
    fun back(): Boolean {
        val previous = when (_uiState.value.step) {
            Step.WELCOME -> return false
            Step.FOLDERS -> Step.WELCOME
            Step.SCANNING -> return true // can't go back mid-scan
            Step.EMULATORS -> Step.FOLDERS
            Step.DONE -> Step.EMULATORS
        }
        goTo(previous)
        return true
    }

    // ── Folders ──────────────────────────────────────────────────────────────

    fun onFolderPicked(uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            .onFailure { Log.w(TAG, "No persistable permission for $uri", it) }
        if (_uiState.value.folders.any { it.uri == uri.toString() }) {
            _uiState.update { it.copy(error = "That folder is already added") }
            return
        }
        _uiState.update { it.copy(pendingFolder = uri.toString() to folderName(uri), error = null) }
    }

    fun onSystemChosen(tag: String) {
        val (uri, name) = _uiState.value.pendingFolder ?: return
        _uiState.update { it.copy(pendingFolder = null) }
        viewModelScope.launch { preferencesManager.addFolderMapping(FolderMapping(uri, tag, name)) }
    }

    fun dismissSystemPicker() {
        _uiState.update { it.copy(pendingFolder = null) }
    }

    fun removeFolder(mapping: FolderMapping) {
        viewModelScope.launch { preferencesManager.removeFolderMapping(mapping.uri) }
    }

    // ── Scan ─────────────────────────────────────────────────────────────────

    fun startScan() {
        val folders = _uiState.value.folders
        if (folders.isEmpty()) {
            _uiState.update { it.copy(error = "Add at least one folder first") }
            return
        }
        _uiState.update { it.copy(step = Step.SCANNING, scan = ScanProgress(), error = null) }
        viewModelScope.launch {
            var scannedBefore = 0
            var discovered = 0
            for (folder in folders) {
                try {
                    val result = repository.scanDirectory(Uri.parse(folder.uri), Platform.fromTag(folder.platformTag)) { scanned, file ->
                        _uiState.update { it.copy(scan = ScanProgress(folder.folderName, file, scannedBefore + scanned)) }
                    }
                    scannedBefore += result.totalScanned
                    discovered += result.discovered.size
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Scan failed for ${folder.uri}", e)
                }
            }
            val total = repository.getGameCount()
            _uiState.update { it.copy(discovered = total) }
            loadSystems()
            _uiState.update { it.copy(step = if (it.systems.isEmpty()) Step.DONE else Step.EMULATORS) }
        }
    }

    /** Emulator choices for the systems that actually have games. */
    private suspend fun loadSystems() {
        val counts = repository.getAllGames().first().groupingBy { it.platformTag }.eachCount()
        val systems = withContext(Dispatchers.IO) {
            counts.keys.mapNotNull(Platform::fromTag).sortedBy { it.ordinal }.map { platform ->
                val detection = EmulatorLauncher.detectInstalledEmulators(context, platform)
                val saved = preferencesManager.getEmulatorPreference(platform.tag).first()
                // Pre-select the only installed emulator so most users can just press Next.
                val selected = saved ?: detection.installed.singleOrNull()?.packageName
                SystemChoice(platform, counts[platform.tag] ?: 0, detection.installed, detection.notInstalled, selected)
            }
        }
        _uiState.update { it.copy(systems = systems) }
    }

    fun refreshSystems() {
        viewModelScope.launch { loadSystems() }
    }

    fun selectEmulator(platform: Platform, packageName: String?) {
        _uiState.update { state ->
            state.copy(systems = state.systems.map { if (it.platform == platform) it.copy(selected = packageName) else it })
        }
    }

    fun setAutoScrape(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoScrape(enabled) }
    }

    /** Save emulator choices and finish. */
    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            _uiState.value.systems.forEach { preferencesManager.setEmulatorPreference(it.platform.tag, it.selected) }
            preferencesManager.setSetupComplete(true)
            // Artwork downloads in the background (app scope), so the library opens right away.
            if (_uiState.value.discovered > 0 && preferencesManager.autoScrape.first()) scrapingController.startScraping()
            onDone()
        }
    }

    private fun folderName(uri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return "Folder"
        return docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Storage root" }
    }

    companion object {
        private const val TAG = "SetupViewModel"
        val AUTO = RomScanner.AUTO_DETECT_TAG
    }
}
