package com.glyph.launcher.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glyph.launcher.BuildConfig
import com.glyph.launcher.KeyHandler
import com.glyph.launcher.data.update.UpdateState
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.components.GlassDialog
import com.glyph.launcher.ui.components.GlassPanel
import com.glyph.launcher.ui.components.InitialFocus
import com.glyph.launcher.ui.components.MenuRow
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlassBorder
import com.glyph.launcher.ui.theme.GlassFill
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphBrand
import com.glyph.launcher.ui.theme.GlyphSuccess
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteLow
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.InterFontFamily
import com.glyph.launcher.ui.theme.PlatformLabel
import com.glyph.launcher.util.EmulatorLauncher
import com.glyph.launcher.util.FolderMapping
import com.glyph.launcher.util.InputHandler
import com.glyph.launcher.util.ScraperIds

private enum class Section(val label: String, val icon: ImageVector) {
    LIBRARY("Library", Icons.Default.Home),
    ARTWORK("Artwork", Icons.Default.Star),
    SYSTEMS("Emulators", Icons.Default.Build),
    APPEARANCE("Appearance", Icons.Default.Face),
    ABOUT("About", Icons.Default.Info),
    PRIVACY("Privacy", Icons.Default.Lock)
}

/**
 * Settings: a section rail on the left and the section's content on the right. Everything
 * is reachable with a D-pad (Compose focus), and L1/R1 jump between sections.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var section by rememberSaveable { mutableStateOf(Section.LIBRARY) }
    var systemDialog by remember { mutableStateOf<Platform?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<FolderMapping?>(null) }
    val railFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderPicked(uri)
    }
    val romPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onRomFilePicked(uri)
    }

    BackHandler(enabled = section == Section.PRIVACY) { section = Section.ABOUT }
    BackHandler(enabled = section != Section.PRIVACY, onBack = onBack)

    // Shoulder buttons switch sections; everything else is normal focus navigation.
    KeyHandler { event ->
        val sections = Section.entries.filter { it != Section.PRIVACY }
        when (InputHandler.mapKeyEvent(event)) {
            InputHandler.Action.TRIGGER_RIGHT -> { section = sections[(sections.indexOf(section).coerceAtLeast(0) + 1) % sections.size]; true }
            InputHandler.Action.TRIGGER_LEFT -> { section = sections[(sections.indexOf(section).coerceAtLeast(0) - 1 + sections.size) % sections.size]; true }
            else -> false
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            .background(GlyphBlack)
            .background(Brush.radialGradient(listOf(GlyphBrand.copy(alpha = 0.14f), GlyphBlack), radius = 1600f))
    ) {
        // ── Rail ──
        Column(
            Modifier
                .width(220.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 20.dp, end = 8.dp, bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillButton(text = "", icon = Icons.AutoMirrored.Filled.ArrowBack, onClick = onBack)
                Spacer(Modifier.width(12.dp))
                Text("Settings", style = GlyphTypography.headlineSmall.copy(color = GlyphWhiteHigh))
            }
            Spacer(Modifier.height(20.dp))
            Section.entries.filter { it != Section.PRIVACY }.forEachIndexed { i, s ->
                val active = s == section || (s == Section.ABOUT && section == Section.PRIVACY)
                MenuRow(
                    text = s.label,
                    icon = s.icon,
                    selected = active,
                    trailing = "Update".takeIf {
                        s == Section.ABOUT && (updateState is UpdateState.Available || updateState is UpdateState.Ready)
                    },
                    focusRequester = if (i == 0) railFocus else null,
                    onClick = { section = s }
                )
            }
        }

        // ── Content ──
        AnimatedContent(
            targetState = section,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "settings_section",
            modifier = Modifier.weight(1f).fillMaxHeight()
        ) { current ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 28.dp, top = 24.dp, bottom = 32.dp)
                    .widthIn(max = 760.dp)
            ) {
                when (current) {
                    Section.LIBRARY -> LibrarySection(
                        state = state,
                        onAddFolder = { folderPicker.launch(null) },
                        onAddRom = { romPicker.launch(arrayOf("*/*")) },
                        onRescan = viewModel::rescanAll,
                        onCancelScan = viewModel::cancelScan,
                        onRemoveFolder = { confirmRemove = it },
                        onClear = { confirmClear = true }
                    )
                    Section.ARTWORK -> ArtworkSection(state, viewModel)
                    Section.SYSTEMS -> SystemsSection(state, onOpen = { systemDialog = it }, onRefresh = viewModel::refreshSystems)
                    Section.APPEARANCE -> AppearanceSection(state, viewModel)
                    Section.ABOUT -> AboutSection(state, updateState, viewModel, onPrivacy = { section = Section.PRIVACY })
                    Section.PRIVACY -> PrivacySection()
                }
            }
        }
    }
    InitialFocus(railFocus)

    // ── Dialogs ──────────────────────────────────────────────────────────────

    when (val pick = state.pendingPick) {
        is SettingsViewModel.PendingPick.Folder -> SystemPickerDialog(
            title = pick.name,
            subtitle = "Which system are the games in this folder for?",
            options = Platform.entries,
            showAutoDetect = true,
            onAutoDetect = { viewModel.onSystemChosenForFolder(AUTO_DETECT_TAG) },
            onPick = { viewModel.onSystemChosenForFolder(it.tag) },
            onDismiss = viewModel::dismissPick
        )
        is SettingsViewModel.PendingPick.Rom -> SystemPickerDialog(
            title = pick.filename,
            subtitle = "This file type is used by several systems. Which one is it?",
            options = pick.candidates,
            showAutoDetect = false,
            onAutoDetect = {},
            onPick = viewModel::onSystemChosenForRom,
            onDismiss = viewModel::dismissPick
        )
        null -> Unit
    }

    systemDialog?.let { platform ->
        val system = state.systems.firstOrNull { it.platform == platform }
        if (system != null) {
            DefaultEmulatorDialog(
                system = system,
                onSelect = { pkg -> viewModel.setDefaultEmulator(platform, pkg); systemDialog = null },
                onDismiss = { systemDialog = null }
            )
        }
    }

    confirmRemove?.let { folder ->
        GlassDialog(
            eyebrow = "Remove folder",
            title = folder.folderName,
            subtitle = "Its games leave the library. The files stay on your device.",
            onDismiss = { confirmRemove = null }
        ) {
            val cancel = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(text = "CANCEL", onClick = { confirmRemove = null }, modifier = Modifier.focusRequester(cancel))
                PillButton(text = "REMOVE", primary = true, onClick = { viewModel.removeFolder(folder); confirmRemove = null })
            }
            InitialFocus(cancel)
        }
    }

    if (confirmClear) {
        GlassDialog(
            eyebrow = "Clear library",
            title = "Remove all ${state.gameCount} games?",
            subtitle = "Your ROM files and folders stay on the device. Rescan to add them back (artwork will be downloaded again).",
            onDismiss = { confirmClear = false }
        ) {
            val cancel = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(text = "CANCEL", onClick = { confirmClear = false }, modifier = Modifier.focusRequester(cancel))
                PillButton(text = "CLEAR", primary = true, onClick = { viewModel.clearLibrary(); confirmClear = false })
            }
            InitialFocus(cancel)
        }
    }
}

// ── Library ──────────────────────────────────────────────────────────────────

@Composable
private fun ColumnScope.LibrarySection(
    state: SettingsViewModel.UiState,
    onAddFolder: () -> Unit,
    onAddRom: () -> Unit,
    onRescan: () -> Unit,
    onCancelScan: () -> Unit,
    onRemoveFolder: (FolderMapping) -> Unit,
    onClear: () -> Unit
) {
    SectionHeader("Library", "Folders RomVeil watches for games.")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile("Games", state.gameCount.toString(), Modifier.weight(1f))
        StatTile("Folders", state.folders.size.toString(), Modifier.weight(1f))
        StatTile("Plays", state.totalPlays.toString(), Modifier.weight(1f))
    }
    Spacer(Modifier.height(16.dp))

    state.scan?.let { scan ->
        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = GlyphBrand, strokeWidth = 2.dp, modifier = Modifier.width(18.dp).height(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Scanning… ${scan.scanned} files", style = GlyphTypography.bodyLarge.copy(color = GlyphWhiteHigh), modifier = Modifier.weight(1f))
                    PillButton(text = "STOP", onClick = onCancelScan)
                }
                scan.currentFile?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = GlyphTypography.bodySmall.copy(color = GlyphWhiteLow), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(text = "ADD FOLDER", icon = Icons.Default.Add, primary = true, onClick = onAddFolder, enabled = !state.isScanning)
        PillButton(text = "ADD ONE GAME", icon = Icons.Default.Add, onClick = onAddRom, enabled = !state.isScanning)
        PillButton(text = "RESCAN", icon = Icons.Default.Refresh, onClick = onRescan, enabled = !state.isScanning && state.folders.isNotEmpty())
    }
    Spacer(Modifier.height(18.dp))

    Label("Folders")
    if (state.folders.isEmpty()) {
        Hint("No folders yet. Add the folder that holds your ROMs — one folder with a sub-folder per system works best (choose Auto-detect).")
    }
    state.folders.forEach { folder ->
        val platformName = if (folder.platformTag == AUTO_DETECT_TAG) "Auto-detect by folder names"
        else Platform.fromTag(folder.platformTag)?.displayName ?: folder.platformTag
        MenuRow(
            text = folder.folderName,
            supporting = platformName,
            icon = Icons.Default.Home,
            trailing = "Remove",
            onClick = { onRemoveFolder(folder) }
        )
    }
    Hint("Removing a folder also removes its games from the library. Files are never deleted.")

    Spacer(Modifier.height(18.dp))
    Label("Danger zone")
    MenuRow(text = "Clear library", supporting = "Remove every game and its artwork", icon = Icons.Default.Delete, danger = true, onClick = onClear)
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    GlassPanel(modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(value, style = GlyphTypography.headlineMedium.copy(color = GlyphWhiteHigh))
            Text(label.uppercase(), style = PlatformLabel.copy(color = GlyphWhiteLow, fontSize = 10.sp))
        }
    }
}

// ── Artwork ──────────────────────────────────────────────────────────────────

@Composable
private fun ColumnScope.ArtworkSection(state: SettingsViewModel.UiState, viewModel: SettingsViewModel) {
    SectionHeader(
        "Artwork & info",
        "Covers, release years, developers and descriptions. LibRetro thumbnails work without an account; the other services need a free key."
    )

    if (state.isScraping) {
        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                val p = state.scraping
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (p != null) "Finding artwork ${p.current} of ${p.total}" else "Starting…",
                        style = GlyphTypography.bodyLarge.copy(color = GlyphWhiteHigh),
                        modifier = Modifier.weight(1f)
                    )
                    PillButton(text = "STOP", onClick = viewModel::stopScraping)
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { p?.fraction ?: 0f },
                    color = GlyphBrand,
                    trackColor = GlassFill,
                    modifier = Modifier.fillMaxWidth()
                )
                p?.currentTitle?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = GlyphTypography.bodySmall.copy(color = GlyphWhiteLow), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(text = "FIND MISSING", icon = Icons.Default.PlayArrow, primary = true, onClick = viewModel::scrapeMissing)
            PillButton(text = "REDO ALL", icon = Icons.Default.Refresh, onClick = viewModel::rescrapeEverything)
        }
        Spacer(Modifier.height(18.dp))
    }

    ToggleRow(
        title = "Find artwork automatically",
        supporting = "After adding or rescanning games",
        checked = state.autoScrape,
        onToggle = viewModel::setAutoScrape
    )
    Spacer(Modifier.height(14.dp))

    Label("Try first")
    ScraperChoice(state.defaultScraper, viewModel::setDefaultScraper)
    Spacer(Modifier.height(18.dp))

    val c = state.credentials
    Label("ScreenScraper")
    Hint(
        "Best match quality. A free screenscraper.fr account is optional but raises your daily limit. " +
            "ScreenScraper's API also needs developer credentials: official builds include them, otherwise enter your own."
    )
    KeyField("Username", c.ssUser) { v -> viewModel.editCredentials { it.copy(ssUser = v) } }
    KeyField("Password", c.ssPass, secret = true) { v -> viewModel.editCredentials { it.copy(ssPass = v) } }
    KeyField("Developer ID (optional)", c.ssDevId) { v -> viewModel.editCredentials { it.copy(ssDevId = v) } }
    KeyField("Developer password (optional)", c.ssDevPass, secret = true) { v -> viewModel.editCredentials { it.copy(ssDevPass = v) } }
    Spacer(Modifier.height(10.dp))

    Label("API keys")
    KeyField("TheGamesDB key", c.theGamesDb, secret = true) { v -> viewModel.editCredentials { it.copy(theGamesDb = v) } }
    KeyField("RAWG key", c.rawg, secret = true) { v -> viewModel.editCredentials { it.copy(rawg = v) } }
    KeyField("MobyGames key", c.mobyGames, secret = true) { v -> viewModel.editCredentials { it.copy(mobyGames = v) } }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        PillButton(text = "SAVE", icon = Icons.Default.Check, primary = state.credentialsDirty, enabled = state.credentialsDirty, onClick = viewModel::saveCredentials)
        Spacer(Modifier.width(12.dp))
        if (!state.credentialsDirty) Text("All changes saved", style = GlyphTypography.bodySmall.copy(color = GlyphSuccess))
    }
    Hint("Keys are stored only on this device and sent only to the service they belong to.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScraperChoice(selected: String, onSelect: (String) -> Unit) {
    val names = mapOf(
        ScraperIds.DEFAULT to "Automatic",
        ScraperIds.SCREENSCRAPER to "ScreenScraper",
        ScraperIds.THEGAMESDB to "TheGamesDB",
        ScraperIds.RAWG to "RAWG",
        ScraperIds.MOBYGAMES to "MobyGames"
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScraperIds.ALL.forEach { id ->
            PillButton(text = names[id] ?: id, selected = id == selected, onClick = { onSelect(id) })
        }
    }
}

@Composable
private fun KeyField(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = GlyphTypography.bodySmall.copy(color = GlyphWhiteMedium))
        Spacer(Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = InterFontFamily, color = GlyphWhiteHigh, fontSize = 15.sp),
            cursorBrush = SolidColor(GlyphBrand),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text, autoCorrect = false),
            modifier = Modifier
                .fillMaxWidth()
                .background(GlassFill, shape)
                .border(1.dp, GlassBorder, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

// ── Systems ──────────────────────────────────────────────────────────────────

@Composable
private fun ColumnScope.SystemsSection(
    state: SettingsViewModel.UiState,
    onOpen: (Platform) -> Unit,
    onRefresh: () -> Unit
) {
    SectionHeader("Emulators", "Choose the default emulator for each system, or get one you don't have yet.")
    PillButton(text = "REFRESH", icon = Icons.Default.Refresh, onClick = onRefresh)
    Spacer(Modifier.height(12.dp))
    if (state.systemsLoading) {
        CircularProgressIndicator(color = GlyphBrand)
        return
    }
    // Systems with an installed emulator first, then the rest.
    state.systems.sortedByDescending { it.installed.isNotEmpty() }.forEach { system ->
        val supporting = when {
            system.defaultName != null -> "Default: ${system.defaultName}"
            system.installed.isEmpty() -> "No emulator installed"
            else -> "Ask each time · ${system.installed.size} installed"
        }
        MenuRow(
            text = system.platform.displayName,
            supporting = supporting,
            trailing = system.platform.shortLabel,
            onClick = { onOpen(system.platform) }
        )
    }
}

@Composable
private fun DefaultEmulatorDialog(
    system: SettingsViewModel.SystemEmulators,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    GlassDialog(eyebrow = "Default emulator", title = system.platform.displayName, onDismiss = onDismiss) {
        MenuRow(
            text = "Ask each time",
            icon = if (system.defaultPackage == null) Icons.Default.Check else null,
            focusRequester = first,
            onClick = { onSelect(null) }
        )
        system.installed.forEach { emulator ->
            MenuRow(
                text = emulator.displayName,
                icon = if (system.defaultPackage == emulator.packageName) Icons.Default.Check else null,
                trailing = "Installed",
                onClick = { onSelect(emulator.packageName) }
            )
        }
        if (system.notInstalled.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Label("Get another")
            system.notInstalled.forEach { emulator ->
                MenuRow(
                    text = emulator.displayName,
                    icon = Icons.Default.ShoppingCart,
                    trailing = if (emulator.downloadUrl != null) "Download" else "Play Store",
                    onClick = { EmulatorLauncher.openDownloadPage(context, emulator) }
                )
            }
        }
        InitialFocus(first)
    }
}

@Composable
private fun SystemPickerDialog(
    title: String,
    subtitle: String,
    options: List<Platform>,
    showAutoDetect: Boolean,
    onAutoDetect: () -> Unit,
    onPick: (Platform) -> Unit,
    onDismiss: () -> Unit
) {
    val first = remember { FocusRequester() }
    GlassDialog(eyebrow = "Choose system", title = title, subtitle = subtitle, onDismiss = onDismiss) {
        if (showAutoDetect) {
            MenuRow(
                text = "Auto-detect",
                supporting = "Use sub-folder names like \"snes\", \"psx\" or \"Game Boy Advance\"",
                icon = Icons.Default.Star,
                focusRequester = first,
                onClick = onAutoDetect
            )
            Spacer(Modifier.height(8.dp))
        }
        options.forEachIndexed { i, platform ->
            MenuRow(
                text = platform.displayName,
                trailing = platform.shortLabel,
                focusRequester = if (!showAutoDetect && i == 0) first else null,
                onClick = { onPick(platform) }
            )
        }
        InitialFocus(first)
    }
}

// ── Appearance ───────────────────────────────────────────────────────────────

@Composable
private fun ColumnScope.AppearanceSection(state: SettingsViewModel.UiState, viewModel: SettingsViewModel) {
    SectionHeader("Appearance", "How the library looks.")
    ToggleRow(
        title = "Colour from cover art",
        supporting = "Tint highlights and the background glow with the selected game's colours",
        checked = state.dynamicAccent,
        onToggle = viewModel::setDynamicAccent
    )
    ToggleRow(
        title = "Show discs and cartridges",
        supporting = "Show the selected game as a floating disc or cartridge with its cover on the label. Off shows the box cover.",
        checked = state.mediaCovers,
        onToggle = viewModel::setMediaCovers
    )
}

@Composable
private fun ToggleRow(title: String, supporting: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    // The whole row is the focus/click target; the switch only shows the state.
    MenuRow(text = title, supporting = supporting, onClick = { onToggle(!checked) }) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GlyphBlack,
                checkedTrackColor = GlyphBrand,
                uncheckedThumbColor = GlyphWhiteMedium,
                uncheckedTrackColor = GlassFill,
                uncheckedBorderColor = GlassBorder
            )
        )
    }
}

// ── About & privacy ──────────────────────────────────────────────────────────

@Composable
private fun ColumnScope.AboutSection(
    state: SettingsViewModel.UiState,
    updateState: UpdateState,
    viewModel: SettingsViewModel,
    onPrivacy: () -> Unit
) {
    val context = LocalContext.current
    SectionHeader("RomVeil", "Version ${BuildConfig.VERSION_NAME} · A typography-first retro game launcher.")
    Label("Updates")
    if (viewModel.updatesSupported) {
        UpdatePanel(
            state = updateState,
            canInstall = viewModel.canInstallUpdates(),
            onCheck = viewModel::checkForUpdate,
            onDownload = viewModel::downloadUpdate,
            onCancel = viewModel::cancelUpdateDownload,
            onInstall = viewModel::installUpdate
        )
        Spacer(Modifier.height(6.dp))
        ToggleRow(
            title = "Check automatically",
            supporting = "Look for a new version on GitHub when RomVeil starts",
            checked = state.autoUpdateCheck,
            onToggle = viewModel::setAutoUpdateCheck
        )
    } else {
        Hint("This copy came from Google Play, which keeps it up to date.")
    }
    Spacer(Modifier.height(12.dp))
    Label("Developer")
    MenuRow(
        text = "Mohammed Albarghouthi",
        supporting = "Support development: buymeacoffee.com/mohmmadpodt",
        trailing = "Open",
        onClick = {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://buymeacoffee.com/mohmmadpodt")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    )
    Spacer(Modifier.height(12.dp))
    Label("Metadata from")
    Hint("ScreenScraper · TheGamesDB · RAWG · MobyGames · LibRetro thumbnails")
    Label("Built with")
    Hint("Kotlin · Jetpack Compose · Room · Hilt · Retrofit · Coil")
    Spacer(Modifier.height(12.dp))
    MenuRow(text = "Privacy policy", icon = Icons.Default.Lock, trailing = "Read", onClick = onPrivacy)
    Spacer(Modifier.height(18.dp))
    Text("© 2025 Mohammed Albarghouthi", style = GlyphTypography.bodySmall.copy(color = GlyphWhiteLow))
}

@Composable
private fun ColumnScope.PrivacySection() {
    SectionHeader("Privacy policy", "Last updated: December 2026")
    PolicyBlock(
        "Summary",
        "RomVeil has no accounts, analytics, ads or crash reporting. Your library, settings, artwork and keys stay on this device."
    )
    PolicyBlock(
        "What leaves your device",
        "Only when finding artwork, RomVeil asks the metadata services you use for information about a game. " +
            "A request contains the game's file name, the system, and for ScreenScraper the file size and checksum (CRC32) " +
            "— never the file itself — plus the username or key you entered for that service.\n\n" +
            "Services: ScreenScraper (screenscraper.fr), TheGamesDB (thegamesdb.net), RAWG (rawg.io), MobyGames (mobygames.com), " +
            "LibRetro thumbnails (thumbnails.libretro.com). Each has its own privacy policy.\n\n" +
            "To look for a new version, RomVeil asks GitHub (api.github.com) for the latest release. The request carries nothing " +
            "about you or your library, and an update is downloaded from GitHub only when you choose to.\n\n" +
            "Turn off automatic artwork and automatic update checks, and never press Find or Check, to make no network requests at all."
    )
    PolicyBlock(
        "Permissions",
        "• Storage (All files access on Android 11+): to find ROMs and let emulators open them by path. " +
            "Some emulators can't read private folders, so RomVeil may place a temporary copy of a game in Download/RomVeil; " +
            "it keeps only the last few copies.\n" +
            "• Internet: to download artwork and game info, and to check for updates.\n" +
            "• Install apps: so Android's installer can be asked to install an update you chose to download; you confirm each install.\n" +
            "• Installed apps (package visibility): to see which emulators are installed."
    )
    PolicyBlock(
        "Storage on your device",
        "Data is kept in the app's private storage (a Room database, preferences and an image folder) and is removed when you uninstall RomVeil. " +
            "It is protected by Android's app sandbox and your device's own encryption; RomVeil does not add its own encryption."
    )
    PolicyBlock(
        "ROM files",
        "RomVeil does not include or download games. You are responsible for having the right to use the ROMs on your device. " +
            "RomVeil never modifies or deletes your ROM files."
    )
    PolicyBlock("Children", "RomVeil collects no personal data from anyone, including children.")
    PolicyBlock("Contact", "Mohammed Albarghouthi — mohmmad.pod@gmail.com")
}

@Composable
private fun PolicyBlock(title: String, body: String) {
    Text(title.uppercase(), style = PlatformLabel.copy(color = GlyphBrand))
    Spacer(Modifier.height(6.dp))
    Text(body, style = GlyphTypography.bodyMedium.copy(color = GlyphWhiteMedium, lineHeight = 21.sp))
    Spacer(Modifier.height(18.dp))
}

// ── Shared bits ──────────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Text(title, style = GlyphTypography.headlineMedium.copy(color = GlyphWhiteHigh))
    Spacer(Modifier.height(4.dp))
    Text(subtitle, style = GlyphTypography.bodyMedium.copy(color = GlyphWhiteMedium))
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = PlatformLabel.copy(color = GlyphWhiteLow), modifier = Modifier.padding(bottom = 6.dp, top = 2.dp))
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = GameMetadata.copy(color = GlyphWhiteLow, fontSize = 12.sp, letterSpacing = 0.2.sp, lineHeight = 17.sp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
    )
}
