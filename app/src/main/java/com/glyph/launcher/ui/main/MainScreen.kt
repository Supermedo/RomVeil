package com.glyph.launcher.ui.main

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import com.glyph.launcher.ui.theme.rememberIsTv
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glyph.launcher.KeyHandler
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.data.repository.ScrapingProgress
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.components.ButtonHint
import com.glyph.launcher.ui.components.ButtonHintBar
import com.glyph.launcher.ui.components.GlassPanel
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.components.rememberGamepadConnected
import com.glyph.launcher.ui.dialog.EmulatorPickerDialog
import com.glyph.launcher.ui.dialog.RomOptionsDialog
import com.glyph.launcher.ui.main.components.BackgroundLayer
import com.glyph.launcher.ui.main.components.FilterBar
import com.glyph.launcher.ui.main.components.GameList
import com.glyph.launcher.ui.main.components.HeroPanel
import com.glyph.launcher.ui.main.components.rememberCoverAccent
import com.glyph.launcher.ui.main.components.rememberSettled
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteLow
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.InterFontFamily
import com.glyph.launcher.ui.theme.LocalAccent
import com.glyph.launcher.ui.theme.PlatformLabel
import com.glyph.launcher.ui.theme.WindowSizeClass
import com.glyph.launcher.ui.theme.rememberWindowSizeClass
import com.glyph.launcher.util.EmulatorLauncher
import com.glyph.launcher.util.EmulatorLauncher.LaunchResult
import com.glyph.launcher.util.InputHandler
import kotlinx.coroutines.launch

private data class PickerRequest(val game: GameEntity, val platform: Platform)

/** How long the selection must rest before the big cover on the right follows it. */
private const val HERO_SETTLE_MS = 90L

/** What the list shows for one filter. */
private class ListSnapshot(val filter: String?, val games: List<GameEntity>, val selectedIndex: Int)

@Composable
fun MainScreen(
    onNavigateToSettings: () -> Unit,
    onBack: () -> Unit,
    viewModel: MainViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val compact = rememberWindowSizeClass() == WindowSizeClass.COMPACT
    val gamepad = rememberGamepadConnected()

    var picker by remember { mutableStateOf<PickerRequest?>(null) }
    var optionsFor by remember { mutableStateOf<GameEntity?>(null) }
    var pendingCoverGame by remember { mutableStateOf<GameEntity?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    /** Name of the emulator being started, shown as an overlay (also blocks double launches). */
    var launchingWith by remember { mutableStateOf<String?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun closeSearch() {
        viewModel.clearSearch()
        searchOpen = false
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val game = pendingCoverGame
        pendingCoverGame = null
        if (uri != null && game != null) viewModel.importCover(game, uri)
    }

    // ── Input ────────────────────────────────────────────────────────────────

    val dialogOpen = picker != null || optionsFor != null
    KeyHandler(enabled = !dialogOpen && launchingWith == null) { event ->
        // While typing, let the text field have left/right and ordinary keys.
        if (searchFocused) {
            val action = InputHandler.mapKeyEvent(event)
            if (action == InputHandler.Action.NAVIGATE_LEFT || action == InputHandler.Action.NAVIGATE_RIGHT) return@KeyHandler false
            if (event.keyCode == KeyEvent.KEYCODE_ENTER && state.games.isEmpty()) return@KeyHandler false
        }
        viewModel.onKeyEvent(event)
    }
    BackHandler(enabled = searchOpen) { closeSearch() }
    BackHandler(enabled = !searchOpen, onBack = onBack)

    // ── One-shot events ──────────────────────────────────────────────────────

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is MainViewModel.Event.LaunchGame -> {
                    val game = event.game
                    val platform = Platform.fromTag(game.platformTag)
                    if (!EmulatorLauncher.isEmulatorInstalled(context, event.emulatorPackage)) {
                        // The saved emulator was uninstalled: ask again.
                        if (platform != null) picker = PickerRequest(game, platform)
                        return@collect
                    }
                    if (launchingWith != null) return@collect
                    val name = platform?.defaultEmulators?.firstOrNull { it.packageName == event.emulatorPackage }?.displayName
                    launchingWith = name ?: "emulator"
                    scope.launch {
                        try {
                            when (EmulatorLauncher.launchGame(context, game, event.emulatorPackage)) {
                                LaunchResult.LAUNCHED -> viewModel.onGameLaunched(game)
                                LaunchResult.OPENED_EMULATOR_ONLY ->
                                    toast("${name ?: "The emulator"} opened, but didn't accept the game. Load it from the emulator's menu.")
                                LaunchResult.FAILED -> toast("Couldn't start ${name ?: "the emulator"}")
                            }
                        } finally {
                            launchingWith = null
                        }
                    }
                }

                is MainViewModel.Event.ShowEmulatorPicker -> {
                    val installed = EmulatorLauncher.detectInstalledEmulators(context, event.platform).installed
                    if (installed.size == 1) {
                        // Only one choice: use it and remember it for the platform.
                        viewModel.onEmulatorSelected(event.game, installed.first().packageName, alwaysUse = true)
                    } else {
                        picker = PickerRequest(event.game, event.platform)
                    }
                }

                is MainViewModel.Event.ShowRomOptions -> optionsFor = event.game
                MainViewModel.Event.OpenSettings -> onNavigateToSettings()
                MainViewModel.Event.ToggleSearch -> if (searchOpen) closeSearch() else searchOpen = true
                is MainViewModel.Event.Message -> toast(event.text)
            }
        }
    }

    // ── UI ───────────────────────────────────────────────────────────────────

    val accent = rememberCoverAccent(state.selectedGame?.backgroundImagePath, state.dynamicAccent)

    CompositionLocalProvider(LocalAccent provides accent) {
        Box(Modifier.fillMaxSize()) {
            BackgroundLayer(imagePath = state.selectedGame?.backgroundImagePath, accent = accent)

            if (state.isLoading) {
                CircularProgressIndicator(color = accent, modifier = Modifier.align(Alignment.Center))
            } else {
                // TVs can crop the outer ~5% (overscan): keep the bars clear of the edges.
                val tv = rememberIsTv()
                Column(
                    Modifier
                        .fillMaxSize()
                        .then(if (tv) Modifier.padding(horizontal = 20.dp, vertical = 12.dp) else Modifier)
                ) {
                    TopBar(
                        state = state,
                        searchOpen = searchOpen,
                        compact = compact,
                        onSearchQuery = viewModel::setSearchQuery,
                        onOpenSearch = { searchOpen = true },
                        onCloseSearch = ::closeSearch,
                        onSearchFocus = { searchFocused = it },
                        onFilter = { viewModel.setFilter(it) },
                        onSort = viewModel::cycleSortMode,
                        onRandom = viewModel::selectRandom,
                        onSettings = onNavigateToSettings
                    )

                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        LibraryList(
                            state = state,
                            onSelectIndex = viewModel::selectIndex,
                            onConfirm = viewModel::confirmSelection,
                            onOptions = { state.selectedGame?.let { optionsFor = it } },
                            onAddGames = onNavigateToSettings,
                            modifier = Modifier.weight(if (compact) 0.52f else 0.56f).fillMaxHeight()
                        )
                        if (state.games.isNotEmpty()) {
                            // The big cover follows the selection once it rests for a moment. While a
                            // direction is held, the list scrolls past many games a second, and building
                            // and fading in a cover for each one is what made scrolling drop frames.
                            val heroId = rememberSettled(state.selectedGame?.gameId, HERO_SETTLE_MS)
                            val heroGame = state.selectedGame?.takeIf { it.gameId == heroId }
                                ?: remember(heroId, state.games) { state.games.firstOrNull { it.gameId == heroId } }
                                ?: state.selectedGame
                            HeroPanel(
                                game = heroGame,
                                compact = compact,
                                mediaCovers = state.mediaCovers,
                                onPlay = viewModel::confirmSelection,
                                onOptions = { state.selectedGame?.let { optionsFor = it } },
                                modifier = Modifier
                                    .weight(if (compact) 0.48f else 0.44f)
                                    .fillMaxHeight()
                                    .padding(end = 28.dp, bottom = 12.dp, top = 4.dp)
                            )
                        }
                    }

                    BottomBar(state = state, gamepad = gamepad, compact = compact)
                }
            }

            // Launch overlay.
            AnimatedVisibility(visible = launchingWith != null, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier.fillMaxSize().background(GlyphBlack.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accent)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Starting ${launchingWith ?: ""}…",
                            style = GameMetadata.copy(color = GlyphWhiteHigh, letterSpacing = 0.5.sp)
                        )
                    }
                }
            }
        }

        // ── Dialogs ──────────────────────────────────────────────────────────

        picker?.let { request ->
            EmulatorPickerDialog(
                game = request.game,
                platform = request.platform,
                onEmulatorSelected = { game, pkg, alwaysUse ->
                    picker = null
                    viewModel.onEmulatorSelected(game, pkg, alwaysUse)
                },
                onDismiss = { picker = null }
            )
        }

        optionsFor?.let { target ->
            // Show live data (e.g. favourite state) rather than the snapshot taken on open.
            val game = state.games.firstOrNull { it.gameId == target.gameId } ?: target
            RomOptionsDialog(
                game = game,
                onRename = { g, title -> viewModel.updateGameTitle(g.gameId, title) },
                onRescrape = viewModel::rescrapeGame,
                onAddImage = { g ->
                    pendingCoverGame = g
                    coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onDelete = viewModel::deleteGame,
                onChangeEmulator = { g ->
                    Platform.fromTag(g.platformTag)?.let { picker = PickerRequest(g, it) }
                },
                onResetEmulator = viewModel::resetEmulatorForGame,
                onToggleFavorite = viewModel::toggleFavorite,
                onDismiss = { optionsFor = null }
            )
        }
    }
}

// ── Top bar ──────────────────────────────────────────────────────────────────

@Composable
private fun TopBar(
    state: MainViewModel.UiState,
    searchOpen: Boolean,
    compact: Boolean,
    onSearchQuery: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchFocus: (Boolean) -> Unit,
    onFilter: (String?) -> Unit,
    onSort: () -> Unit,
    onRandom: () -> Unit,
    onSettings: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 24.dp, top = if (compact) 12.dp else 20.dp, bottom = 4.dp)
    ) {
        if (!compact) {
            Text(
                "RomVeil",
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    letterSpacing = (-0.3).sp,
                    color = GlyphWhiteHigh
                )
            )
            Spacer(Modifier.width(20.dp))
        }

        Box(Modifier.weight(1f)) {
            if (searchOpen) {
                SearchField(query = state.searchQuery, onQuery = onSearchQuery, onClose = onCloseSearch, onFocus = onSearchFocus)
            } else if (!state.libraryIsEmpty) {
                FilterBar(filters = state.filters, activeFilter = state.activeFilter, onSelect = onFilter)
            }
        }

        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            state.scraping?.let { ScrapePill(it) }
            if (!state.libraryIsEmpty) {
                PillButton(
                    text = if (compact) "" else state.sortMode.label.uppercase(),
                    icon = Icons.AutoMirrored.Filled.List,
                    onClick = onSort
                )
                PillButton(text = "", icon = Icons.Default.Refresh, onClick = onRandom)
                if (!searchOpen) PillButton(text = "", icon = Icons.Default.Search, onClick = onOpenSearch)
            }
            PillButton(text = "", icon = Icons.Default.Settings, onClick = onSettings)
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onClose: () -> Unit, onFocus: (Boolean) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val accent = LocalAccent.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    GlassPanel(shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = GlyphWhiteMedium, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(fontFamily = InterFontFamily, color = GlyphWhiteHigh, fontSize = 15.sp),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.clearFocus() }),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text("Search title, genre, developer, system…", style = TextStyle(fontFamily = InterFontFamily, color = GlyphWhiteLow, fontSize = 15.sp))
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp)
                    .focusRequester(focus)
                    .onFocusChanged { onFocus(it.isFocused) }
            )
            PillButton(text = "", icon = Icons.Default.Close, onClick = { keyboard?.hide(); onClose() })
        }
    }
}

@Composable
private fun ScrapePill(progress: ScrapingProgress) {
    val accent = LocalAccent.current
    GlassPanel(shape = RoundedCornerShape(50)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            CircularProgressIndicator(
                progress = { progress.fraction },
                color = accent,
                trackColor = GlyphWhiteLow,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("${progress.current}/${progress.total}", style = PlatformLabel.copy(color = GlyphWhiteMedium, fontSize = 11.sp, letterSpacing = 0.5.sp))
        }
    }
}

// ── List ─────────────────────────────────────────────────────────────────────

@Composable
private fun LibraryList(
    state: MainViewModel.UiState,
    onSelectIndex: (Int) -> Unit,
    onConfirm: () -> Unit,
    onOptions: () -> Unit,
    onAddGames: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.libraryIsEmpty) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text("Your library is empty", style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = GlyphWhiteHigh))
                Spacer(Modifier.height(8.dp))
                Text("Add a ROM folder and RomVeil will find your games and their artwork.", style = GameMetadata.copy(color = GlyphWhiteMedium, letterSpacing = 0.3.sp))
                Spacer(Modifier.height(20.dp))
                PillButton(text = "ADD GAMES", primary = true, onClick = onAddGames)
            }
        }
        return
    }

    // Animate on the filter alone. AnimatedContent keeps internal maps keyed by every target
    // state it has seen, so a target holding the game list kept a full copy of the library per
    // database update (hundreds while artwork downloads) and ran small devices out of memory.
    val latest by rememberUpdatedState(ListSnapshot(state.activeFilter, state.games, state.selectedIndex))
    AnimatedContent(
        targetState = state.activeFilter,
        transitionSpec = {
            val dir = state.transitionDirection
            when {
                dir > 0 -> (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(200)))
                dir < 0 -> (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(200)))
                else -> fadeIn(tween(200)) togetherWith fadeOut(tween(150))
            }
        },
        label = "library_list",
        modifier = modifier
    ) { filter ->
        // The current filter shows live data; the one animating out keeps its last list.
        val last = remember { arrayOfNulls<ListSnapshot>(1) }
        val current = latest
        val snap = if (filter == current.filter) current else last[0] ?: current
        SideEffect { if (filter == current.filter) last[0] = current }
        val (title, hint) = when {
            state.searchQuery.isNotBlank() -> "No matches" to "Nothing matches \"${state.searchQuery}\"."
            snap.filter == FILTER_FAVORITES -> "No favourites yet" to "Press SELECT or tap the heart to add one."
            else -> "No games here" to "Try another system."
        }
        GameList(
            games = snap.games,
            selectedIndex = snap.selectedIndex,
            onSelectIndex = onSelectIndex,
            onConfirm = onConfirm,
            onRomOptions = onOptions,
            emptyTitle = title,
            emptyHint = hint
        )
    }
}

// ── Bottom bar ───────────────────────────────────────────────────────────────

@Composable
private fun BottomBar(state: MainViewModel.UiState, gamepad: Boolean, compact: Boolean) {
    if (state.games.isEmpty() && !gamepad) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 28.dp, bottom = if (compact) 10.dp else 18.dp)
    ) {
        if (gamepad) {
            ButtonHintBar(
                // Most important first: the bar drops hints from the end when they don't fit.
                hints = buildList {
                    add(ButtonHint("A", "Play"))
                    add(ButtonHint("Y", "Options"))
                    add(ButtonHint("X", "Search"))
                    add(ButtonHint("L1/R1", "System"))
                    add(ButtonHint("START", "Settings"))
                    if (!compact) {
                        add(ButtonHint("SELECT", "Favourite"))
                        add(ButtonHint("L2", "Sort"))
                        add(ButtonHint("R2", "Random"))
                    }
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (state.games.isNotEmpty()) {
            Spacer(Modifier.width(16.dp))
            Text(
                "${state.selectedIndex + 1} / ${state.games.size}",
                maxLines = 1,
                softWrap = false,
                style = GameMetadata.copy(color = GlyphWhiteLow, fontSize = 12.sp, letterSpacing = 1.sp)
            )
        }
    }
}
