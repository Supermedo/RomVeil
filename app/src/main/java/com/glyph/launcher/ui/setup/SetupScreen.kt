package com.glyph.launcher.ui.setup

import com.glyph.launcher.ui.theme.TvSafeHorizontal
import com.glyph.launcher.ui.theme.TvSafeVertical
import com.glyph.launcher.ui.theme.rememberIsTv
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.components.GlassDialog
import com.glyph.launcher.ui.components.GlassPanel
import com.glyph.launcher.ui.components.AppLogo
import com.glyph.launcher.ui.components.InitialFocus
import com.glyph.launcher.ui.components.MenuRow
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.setup.SetupViewModel.Step
import com.glyph.launcher.ui.theme.GlassFill
import com.glyph.launcher.ui.theme.GlassBorder
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphBrand
import com.glyph.launcher.ui.theme.GlyphDanger
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteLow
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.PlatformLabel
import com.glyph.launcher.util.EmulatorLauncher
import com.glyph.launcher.util.FolderMapping

@Composable
fun SetupScreen(
    onSetupComplete: () -> Unit,
    onBack: () -> Unit,
    viewModel: SetupViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderPicked(uri)
    }

    BackHandler { if (!viewModel.back()) onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(GlyphBlack)
            .background(Brush.radialGradient(listOf(GlyphBrand.copy(alpha = 0.20f), GlyphBlack), radius = 1500f))
    ) {
        val tv = rememberIsTv()
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(
                horizontal = if (tv) TvSafeHorizontal else 24.dp,
                vertical = if (tv) TvSafeVertical else 16.dp
            )
        ) {
            StepDots(state.step)
            Spacer(Modifier.height(8.dp))
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(200)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(200)))
                },
                label = "setup_step",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { step ->
                when (step) {
                    Step.WELCOME -> Welcome(onNext = { viewModel.goTo(Step.FOLDERS) })
                    Step.FOLDERS -> Folders(
                        state = state,
                        onAdd = { folderPicker.launch(null) },
                        onRemove = viewModel::removeFolder,
                        onScan = viewModel::startScan
                    )
                    Step.SCANNING -> Scanning(state.scan)
                    Step.EMULATORS -> Emulators(
                        state = state,
                        onSelect = viewModel::selectEmulator,
                        onRefresh = viewModel::refreshSystems,
                        onNext = { viewModel.goTo(Step.DONE) }
                    )
                    Step.DONE -> Done(
                        state = state,
                        onAutoScrape = viewModel::setAutoScrape,
                        onFinish = { viewModel.finish(onSetupComplete) }
                    )
                }
            }
        }
    }

    state.pendingFolder?.let { (_, name) ->
        val first = remember { FocusRequester() }
        GlassDialog(
            eyebrow = "Choose system",
            title = name,
            subtitle = "Which system are the games in this folder for?",
            onDismiss = viewModel::dismissSystemPicker
        ) {
            MenuRow(
                text = "Auto-detect",
                supporting = "One folder with a sub-folder per system (\"snes\", \"psx\", \"Game Boy Advance\"…)",
                icon = Icons.Default.Star,
                focusRequester = first,
                onClick = { viewModel.onSystemChosen(SetupViewModel.AUTO) }
            )
            Spacer(Modifier.height(8.dp))
            Platform.entries.forEach { platform ->
                MenuRow(text = platform.displayName, trailing = platform.shortLabel, onClick = { viewModel.onSystemChosen(platform.tag) })
            }
            InitialFocus(first)
        }
    }
}

@Composable
private fun StepDots(step: Step) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Step.entries.forEach { s ->
            val active = s == step
            val width by animateDpAsState(if (active) 22.dp else 6.dp, tween(220), label = "dot")
            val color by animateColorAsState(if (s.ordinal <= step.ordinal) GlyphBrand else GlyphWhiteLow, tween(220), label = "dot_c")
            Box(Modifier.size(width = width, height = 6.dp).background(color, RoundedCornerShape(50)))
        }
    }
}

/**
 * A setup step: the body scrolls (centred when it fits) and the [actions] stay pinned at the
 * bottom, so the next button is always on screen, even on a landscape phone.
 */
@Composable
private fun StepLayout(
    actions: (@Composable RowScope.() -> Unit)? = null,
    centerActions: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(vertical = 8.dp), content = content)
        }
        if (actions != null) {
            Row(
                horizontalArrangement = if (centerActions) Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                else Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 12.dp),
                content = actions
            )
        }
    }
}

// ── Steps ────────────────────────────────────────────────────────────────────

@Composable
private fun Welcome(onNext: () -> Unit) {
    val start = remember { FocusRequester() }
    StepLayout(
        centerActions = true,
        actions = {
            PillButton(
                text = "GET STARTED",
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                primary = true,
                onClick = onNext,
                modifier = Modifier.focusRequester(start)
            )
        }
    ) {
    AppLogo(Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(16.dp))
    Text("Welcome to RomVeil", style = GlyphTypography.headlineLarge.copy(color = GlyphWhiteHigh), modifier = Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(8.dp))
    Text(
        "Your retro library, beautifully organised. Point RomVeil at your ROMs and it finds the games, their covers and the right emulator.",
        style = GlyphTypography.bodyLarge.copy(color = GlyphWhiteMedium),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(24.dp))
    Feature(Icons.Default.Home, "Add your ROM folders", "One folder per system, or one folder with sub-folders")
    Feature(Icons.Default.Star, "Artwork appears automatically", "Covers, years, developers and descriptions")
    Feature(Icons.Default.PlayArrow, "Play with one button", "Works with touch, gamepads and TV remotes")
    }
    InitialFocus(start)
}

@Composable
private fun Feature(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box(
            Modifier.size(40.dp).background(GlyphBrand.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = GlyphBrand, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = GlyphTypography.titleMedium.copy(color = GlyphWhiteHigh))
            Text(body, style = GlyphTypography.bodySmall.copy(color = GlyphWhiteMedium))
        }
    }
}

@Composable
private fun Folders(
    state: SetupViewModel.UiState,
    onAdd: () -> Unit,
    onRemove: (FolderMapping) -> Unit,
    onScan: () -> Unit
) {
    val add = remember { FocusRequester() }
    StepLayout(
        actions = {
            PillButton(text = "ADD FOLDER", icon = Icons.Default.Add, primary = state.folders.isEmpty(), onClick = onAdd, modifier = Modifier.focusRequester(add))
            if (state.folders.isNotEmpty()) {
                PillButton(text = "SCAN", icon = Icons.AutoMirrored.Filled.ArrowForward, primary = true, onClick = onScan)
            }
        }
    ) {
    Title("Add your ROM folders", "Pick a folder, then tell RomVeil which system it's for — or choose Auto-detect for a folder with a sub-folder per system.")
    if (state.folders.isEmpty()) {
        GlassPanel(Modifier.fillMaxWidth()) {
            Text(
                "No folders yet",
                style = GlyphTypography.bodyLarge.copy(color = GlyphWhiteLow),
                modifier = Modifier.padding(20.dp)
            )
        }
    } else {
        state.folders.forEach { folder ->
            MenuRow(
                text = folder.folderName,
                supporting = if (folder.platformTag == SetupViewModel.AUTO) "Auto-detect by folder names"
                else Platform.fromTag(folder.platformTag)?.displayName ?: folder.platformTag,
                icon = Icons.Default.Home,
                trailing = "Remove",
                onClick = { onRemove(folder) }
            )
        }
    }
    state.error?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, style = GlyphTypography.bodySmall.copy(color = GlyphDanger))
    }
    }
    InitialFocus(add)
}

@Composable
private fun Scanning(scan: SetupViewModel.ScanProgress) = StepLayout {
    CircularProgressIndicator(color = GlyphBrand, modifier = Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(20.dp))
    Text("Looking for games…", style = GlyphTypography.headlineSmall.copy(color = GlyphWhiteHigh), modifier = Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(6.dp))
    Text(
        "${scan.scanned} files checked" + if (scan.folder.isNotBlank()) " in ${scan.folder}" else "",
        style = GlyphTypography.bodyMedium.copy(color = GlyphWhiteMedium),
        modifier = Modifier.align(Alignment.CenterHorizontally)
    )
    if (scan.file.isNotBlank()) {
        Text(
            scan.file,
            style = GlyphTypography.bodySmall.copy(color = GlyphWhiteLow),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Emulators(
    state: SetupViewModel.UiState,
    onSelect: (Platform, String?) -> Unit,
    onRefresh: () -> Unit,
    onNext: () -> Unit
) {
    val context = LocalContext.current
    val next = remember { FocusRequester() }
    StepLayout(
        actions = {
            PillButton(text = "NEXT", icon = Icons.AutoMirrored.Filled.ArrowForward, primary = true, onClick = onNext, modifier = Modifier.focusRequester(next))
            PillButton(text = "I INSTALLED ONE", icon = Icons.Default.Refresh, onClick = onRefresh)
        }
    ) {
    Title("Choose your emulators", "Found ${state.discovered} games. Pick an emulator for each system — you can change this any time in Settings.")
    state.systems.forEach { system ->
        GlassPanel(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(system.platform.displayName, style = GlyphTypography.titleMedium.copy(color = GlyphWhiteHigh), modifier = Modifier.weight(1f))
                    Text("${system.gameCount} GAMES", style = PlatformLabel.copy(color = GlyphWhiteLow, fontSize = 10.sp))
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (system.installed.isEmpty()) {
                        system.notInstalled.take(3).forEach { emulator ->
                            PillButton(
                                text = "GET ${emulator.displayName.uppercase()}",
                                icon = Icons.Default.ShoppingCart,
                                onClick = { EmulatorLauncher.openDownloadPage(context, emulator) }
                            )
                        }
                    } else {
                        system.installed.forEach { emulator ->
                            PillButton(
                                text = emulator.displayName.uppercase(),
                                icon = if (system.selected == emulator.packageName) Icons.Default.Check else null,
                                selected = system.selected == emulator.packageName,
                                onClick = { onSelect(system.platform, emulator.packageName) }
                            )
                        }
                        PillButton(text = "ASK EACH TIME", selected = system.selected == null, onClick = { onSelect(system.platform, null) })
                    }
                }
            }
        }
    }
    }
    InitialFocus(next)
}

@Composable
private fun Done(
    state: SetupViewModel.UiState,
    onAutoScrape: (Boolean) -> Unit,
    onFinish: () -> Unit
) {
    val start = remember { FocusRequester() }
    StepLayout(
        actions = {
            PillButton(
                text = "START PLAYING",
                icon = Icons.Default.PlayArrow,
                primary = true,
                onClick = onFinish,
                modifier = Modifier.focusRequester(start)
            )
        }
    ) {
    Title(
        if (state.discovered > 0) "You're all set" else "No games found yet",
        if (state.discovered > 0) "${state.discovered} games are ready to play."
        else "You can add folders later in Settings → Library. Make sure the files use a supported extension."
    )
    MenuRow(
        text = "Find artwork automatically",
        supporting = "Covers download in the background from free sources. Add accounts or keys in Settings → Artwork for better results.",
        onClick = { onAutoScrape(!state.autoScrape) }
    ) {
        Switch(
            checked = state.autoScrape,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GlyphBlack,
                checkedTrackColor = GlyphBrand,
                uncheckedTrackColor = GlassFill,
                uncheckedBorderColor = GlassBorder
            )
        )
    }
    }
    InitialFocus(start)
}

@Composable
private fun Title(title: String, subtitle: String) {
    Text(title, style = GlyphTypography.headlineMedium.copy(color = GlyphWhiteHigh))
    Spacer(Modifier.height(6.dp))
    Text(subtitle, style = GlyphTypography.bodyMedium.copy(color = GlyphWhiteMedium))
    Spacer(Modifier.height(20.dp))
}
