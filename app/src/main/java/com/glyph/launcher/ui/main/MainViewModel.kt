package com.glyph.launcher.ui.main

import android.net.Uri
import android.view.KeyEvent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.data.repository.GameRepository
import com.glyph.launcher.data.repository.ScrapingController
import com.glyph.launcher.data.repository.ScrapingProgress
import com.glyph.launcher.data.update.UpdateManager
import com.glyph.launcher.data.update.UpdateState
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.util.InputHandler
import com.glyph.launcher.util.PreferencesManager
import com.glyph.launcher.util.SortMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

const val FILTER_FAVORITES = "FILTER_FAVORITES"

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: GameRepository,
    private val preferencesManager: PreferencesManager,
    private val scrapingController: ScrapingController,
    private val updateManager: UpdateManager
) : ViewModel() {

    // ── UI State ─────────────────────────────────────────────────────────────

    data class UiState(
        val games: List<GameEntity> = emptyList(),
        val selectedIndex: Int = 0,
        /** Platform tags that have at least one game. */
        val platforms: List<String> = emptyList(),
        /** null = all games, [FILTER_FAVORITES], or a platform tag. */
        val activeFilter: String? = null,
        val sortMode: SortMode = SortMode.TITLE,
        val searchQuery: String = "",
        val isLoading: Boolean = true,
        val libraryIsEmpty: Boolean = false,
        /** +1 = moved forward through the filter bar, -1 = backwards (drives the slide animation). */
        val transitionDirection: Int = 0,
        val scraping: ScrapingProgress? = null,
        /** Tint the UI with a colour taken from the selected cover (Settings → Appearance). */
        val dynamicAccent: Boolean = true,
        /** Show the selected game as its disc/cartridge instead of the box (Settings → Appearance). */
        val mediaCovers: Boolean = true
    ) {
        val selectedGame: GameEntity? get() = games.getOrNull(selectedIndex)

        /** Filter bar entries in order: ALL, FAVORITES, then each platform. */
        val filters: List<String?> get() = listOf(null, FILTER_FAVORITES) + platforms
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    // ── Events (one-shot) ────────────────────────────────────────────────────

    sealed interface Event {
        data class LaunchGame(val game: GameEntity, val emulatorPackage: String) : Event
        data class ShowEmulatorPicker(val game: GameEntity, val platform: Platform) : Event
        data class ShowRomOptions(val game: GameEntity) : Event
        data object OpenSettings : Event
        data object ToggleSearch : Event
        data class Message(val text: String) : Event
    }

    // A Channel (not a SharedFlow) so events sent while the screen is briefly away are not lost.
    private val _events = Channel<Event>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // ── Internal State ───────────────────────────────────────────────────────

    private val filter = MutableStateFlow<String?>(null)
    private val query = MutableStateFlow("")
    /** Game the user is on; kept across list updates so the selection doesn't jump. */
    private var selectedGameId: Long? = null

    init {
        viewModelScope.launch {
            filter.value = preferencesManager.lastPlatformFilter.first()
            observeGames()
        }
        viewModelScope.launch {
            scrapingController.state.collect { s -> _uiState.update { it.copy(scraping = s.progress?.takeIf { s.isScraping }) } }
        }
        viewModelScope.launch {
            preferencesManager.dynamicAccent.collect { on -> _uiState.update { it.copy(dynamicAccent = on) } }
        }
        viewModelScope.launch {
            preferencesManager.mediaCovers.collect { on -> _uiState.update { it.copy(mediaCovers = on) } }
        }
        // Artwork that was still downloading when the app was last closed would otherwise stay
        // "Looking for artwork…" forever.
        viewModelScope.launch {
            if (preferencesManager.autoScrape.first()) scrapingController.resumeInterrupted()
        }
        // Look for a new version (at most twice a day) and mention it once when there is one.
        updateManager.checkIfDue()
        viewModelScope.launch {
            val found = updateManager.state.first { it is UpdateState.Available } as UpdateState.Available
            _events.send(Event.Message("RomVeil ${found.update.version} is available · Settings › About"))
        }
    }

    private suspend fun observeGames() {
        combine(
            repository.getAllGames(),
            filter,
            query,
            preferencesManager.sortMode
        ) { all, f, q, sort -> Snapshot(all, f, q, sort) }
            .collect { snap ->
                val platforms = snap.all.map { it.platformTag }.distinct()
                    .sortedBy { tag -> Platform.fromTag(tag)?.ordinal ?: Int.MAX_VALUE }
                // A filter for a platform that no longer has games falls back to ALL.
                val activeFilter = snap.filter?.takeIf { it == FILTER_FAVORITES || it in platforms }
                val visible = snap.all
                    .filter { g ->
                        when (activeFilter) {
                            null -> true
                            FILTER_FAVORITES -> g.isFavorite
                            else -> g.platformTag == activeFilter
                        }
                    }
                    .filter { g -> snap.query.isBlank() || matchesQuery(g, snap.query) }
                    .let { sort(it, snap.sort) }

                _uiState.update { current ->
                    val keepIndex = selectedGameId?.let { id -> visible.indexOfFirst { it.gameId == id } } ?: -1
                    val index = if (keepIndex >= 0) keepIndex else current.selectedIndex.coerceIn(0, (visible.size - 1).coerceAtLeast(0))
                    selectedGameId = visible.getOrNull(index)?.gameId
                    current.copy(
                        games = visible,
                        selectedIndex = index,
                        platforms = platforms,
                        activeFilter = activeFilter,
                        sortMode = snap.sort,
                        searchQuery = snap.query,
                        isLoading = false,
                        libraryIsEmpty = snap.all.isEmpty()
                    )
                }
            }
    }

    private data class Snapshot(val all: List<GameEntity>, val filter: String?, val query: String, val sort: SortMode)

    private fun matchesQuery(game: GameEntity, q: String): Boolean {
        val platform = Platform.fromTag(game.platformTag)
        return game.displayTitle.contains(q, ignoreCase = true) ||
            game.filename.contains(q, ignoreCase = true) ||
            game.genre?.contains(q, ignoreCase = true) == true ||
            game.developer?.contains(q, ignoreCase = true) == true ||
            platform?.shortLabel.equals(q, ignoreCase = true) ||
            platform?.displayName?.contains(q, ignoreCase = true) == true
    }

    private fun sort(games: List<GameEntity>, mode: SortMode): List<GameEntity> {
        val byTitle = compareBy<GameEntity, String>(String.CASE_INSENSITIVE_ORDER) { it.displayTitle }
        return when (mode) {
            SortMode.TITLE -> games.sortedWith(byTitle)
            SortMode.RECENTLY_PLAYED -> games.sortedWith(compareByDescending<GameEntity> { it.lastPlayed ?: 0L }.then(byTitle))
            SortMode.MOST_PLAYED -> games.sortedWith(compareByDescending<GameEntity> { it.playCount }.then(byTitle))
            SortMode.RECENTLY_ADDED -> games.sortedWith(compareByDescending<GameEntity> { it.addedAt }.then(byTitle))
            SortMode.RATING -> games.sortedWith(compareByDescending<GameEntity> { it.rating ?: -1f }.then(byTitle))
        }
    }

    // ── Search & sort ────────────────────────────────────────────────────────

    fun setSearchQuery(text: String) {
        query.value = text
        resetSelection()
    }

    fun clearSearch() = setSearchQuery("")

    fun cycleSortMode() {
        viewModelScope.launch {
            preferencesManager.setSortMode(_uiState.value.sortMode.next())
            resetSelection()
        }
    }

    // ── Input Handling ───────────────────────────────────────────────────────

    /** Handle a hardware key event from the controller. Returns true if the event was consumed. */
    fun onKeyEvent(event: KeyEvent): Boolean {
        val action = InputHandler.mapKeyEvent(event)
        if (action == InputHandler.Action.NONE || action == InputHandler.Action.BACK) return false
        // Swallow auto-repeat of held buttons so holding A doesn't launch twice.
        if (event.repeatCount > 0 && !InputHandler.isRepeatable(action)) return true
        when (action) {
            InputHandler.Action.NAVIGATE_DOWN -> moveSelection(1)
            InputHandler.Action.NAVIGATE_UP -> moveSelection(-1)
            InputHandler.Action.NAVIGATE_RIGHT -> jumpLetter(forward = true)
            InputHandler.Action.NAVIGATE_LEFT -> jumpLetter(forward = false)
            InputHandler.Action.CONFIRM -> confirmSelection()
            InputHandler.Action.OPTIONS -> _uiState.value.selectedGame?.let { _events.trySend(Event.ShowRomOptions(it)) }
            InputHandler.Action.TRIGGER_RIGHT -> cycleFilter(forward = true)
            InputHandler.Action.TRIGGER_LEFT -> cycleFilter(forward = false)
            InputHandler.Action.MENU -> _events.trySend(Event.OpenSettings)
            InputHandler.Action.SEARCH -> _events.trySend(Event.ToggleSearch)
            InputHandler.Action.TOGGLE_FAVORITE -> _uiState.value.selectedGame?.let(::toggleFavorite)
            InputHandler.Action.CYCLE_SORT -> cycleSortMode()
            InputHandler.Action.RANDOM -> selectRandom()
            // Back is left to the system (closes search, dialogs, or the app).
            InputHandler.Action.BACK, InputHandler.Action.NONE -> return false
        }
        return true
    }

    fun moveSelection(delta: Int) {
        val games = _uiState.value.games
        if (games.isEmpty()) return
        selectIndex((_uiState.value.selectedIndex + delta).coerceIn(0, games.size - 1))
    }

    fun selectIndex(index: Int) {
        _uiState.update { current ->
            if (index !in current.games.indices) return@update current
            selectedGameId = current.games[index].gameId
            current.copy(selectedIndex = index)
        }
    }

    /** "Surprise me": jump to a random game. */
    fun selectRandom() {
        val size = _uiState.value.games.size
        if (size < 2) return
        var next: Int
        do { next = Random.nextInt(size) } while (next == _uiState.value.selectedIndex)
        selectIndex(next)
    }

    /** Jump to the first game of the next/previous starting letter (A–Z sort), else by a page. */
    private fun jumpLetter(forward: Boolean) {
        val state = _uiState.value
        if (state.games.isEmpty()) return
        if (state.sortMode != SortMode.TITLE) {
            moveSelection(if (forward) PAGE_SIZE else -PAGE_SIZE)
            return
        }
        fun letter(i: Int) = state.games[i].displayTitle.firstOrNull()?.uppercaseChar() ?: ' '
        val currentLetter = letter(state.selectedIndex)
        val target = if (forward) {
            (state.selectedIndex + 1 until state.games.size).firstOrNull { letter(it) != currentLetter }
        } else {
            // Go to the start of the current letter group; if already there, the previous group.
            val groupStart = (state.selectedIndex downTo 0).takeWhile { letter(it) == currentLetter }.lastOrNull() ?: state.selectedIndex
            if (groupStart < state.selectedIndex) groupStart
            else (groupStart - 1 downTo 0).firstOrNull()?.let { prev ->
                val prevLetter = letter(prev)
                (prev downTo 0).takeWhile { letter(it) == prevLetter }.last()
            }
        }
        target?.let(::selectIndex)
    }

    /** Launch the selected game, or ask which emulator to use. */
    fun confirmSelection() {
        val game = _uiState.value.selectedGame ?: return
        val platform = Platform.fromTag(game.platformTag) ?: return
        viewModelScope.launch {
            val preferred = game.preferredEmulatorPackage
                ?: preferencesManager.getEmulatorPreference(game.platformTag).first()
            _events.send(
                if (preferred != null) Event.LaunchGame(game, preferred)
                else Event.ShowEmulatorPicker(game, platform)
            )
        }
    }

    /**
     * Emulator chosen in the picker. With [alwaysUse] it becomes the platform default;
     * otherwise it is remembered for this game only.
     */
    fun onEmulatorSelected(game: GameEntity, emulatorPackage: String, alwaysUse: Boolean) {
        viewModelScope.launch {
            if (alwaysUse) {
                preferencesManager.setEmulatorPreference(game.platformTag, emulatorPackage)
                repository.setPreferredEmulator(game.gameId, null)
            } else {
                repository.setPreferredEmulator(game.gameId, emulatorPackage)
            }
            _events.send(Event.LaunchGame(game, emulatorPackage))
        }
    }

    /** Called after the emulator actually accepted the game. */
    fun onGameLaunched(game: GameEntity) {
        viewModelScope.launch { repository.recordPlay(game.gameId) }
    }

    // ── Filter bar ───────────────────────────────────────────────────────────

    fun cycleFilter(forward: Boolean) {
        val filters = _uiState.value.filters
        val i = filters.indexOf(_uiState.value.activeFilter).coerceAtLeast(0)
        val next = filters[(i + (if (forward) 1 else -1) + filters.size) % filters.size]
        setFilter(next, direction = if (forward) 1 else -1)
    }

    fun setFilter(tag: String?, direction: Int = 0) {
        if (tag == _uiState.value.activeFilter) return
        _uiState.update { it.copy(transitionDirection = direction) }
        resetSelection()
        filter.value = tag
        viewModelScope.launch { preferencesManager.setLastPlatformFilter(tag) }
    }

    private fun resetSelection() {
        selectedGameId = null
        _uiState.update { it.copy(selectedIndex = 0) }
    }

    // ── ROM options ──────────────────────────────────────────────────────────

    fun rescrapeGame(game: GameEntity) {
        scrapingController.scrapeOne(game.gameId)
        _events.trySend(Event.Message("Looking for artwork…"))
    }

    fun deleteGame(game: GameEntity) {
        viewModelScope.launch { repository.deleteGame(game.gameId) }
    }

    fun updateGameTitle(gameId: Long, newTitle: String) {
        viewModelScope.launch { repository.updateGameTitle(gameId, newTitle) }
    }

    fun importCover(game: GameEntity, imageUri: Uri) {
        viewModelScope.launch {
            if (!repository.importCover(game.gameId, imageUri)) _events.send(Event.Message("Couldn't use that image"))
        }
    }

    fun toggleFavorite(game: GameEntity) {
        viewModelScope.launch { repository.updateFavorite(game.gameId, !game.isFavorite) }
    }

    fun resetEmulatorForGame(game: GameEntity) {
        viewModelScope.launch { repository.setPreferredEmulator(game.gameId, null) }
    }

    private companion object {
        const val PAGE_SIZE = 10
    }
}
