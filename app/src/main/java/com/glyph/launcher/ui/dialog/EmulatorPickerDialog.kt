package com.glyph.launcher.ui.dialog

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.components.GlassDialog
import com.glyph.launcher.ui.components.InitialFocus
import com.glyph.launcher.ui.components.MenuRow
import com.glyph.launcher.ui.theme.GlyphWhiteLow
import com.glyph.launcher.ui.theme.PlatformLabel
import com.glyph.launcher.util.EmulatorLauncher

/**
 * Pick the emulator for a game. Installed emulators launch the game; the others open their
 * download page. "Use for every <system> game" saves the choice as the platform default;
 * otherwise it is remembered for this game only.
 */
@Composable
fun EmulatorPickerDialog(
    game: GameEntity,
    platform: Platform,
    onEmulatorSelected: (GameEntity, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val detected = remember(platform) { EmulatorLauncher.detectInstalledEmulators(context, platform) }
    var alwaysUse by remember { mutableStateOf(true) }
    val firstRow = remember { FocusRequester() }

    GlassDialog(
        eyebrow = "Choose emulator",
        title = game.displayTitle,
        subtitle = platform.displayName,
        onDismiss = onDismiss
    ) {
        if (detected.installed.isNotEmpty()) {
            SectionLabel("Installed")
            detected.installed.forEachIndexed { i, emulator ->
                MenuRow(
                    text = emulator.displayName,
                    icon = Icons.Default.PlayArrow,
                    trailing = "Play",
                    focusRequester = if (i == 0) firstRow else null,
                    onClick = { onEmulatorSelected(game, emulator.packageName, alwaysUse) }
                )
            }
            MenuRow(
                text = "Use for every ${platform.displayName} game",
                supporting = if (alwaysUse) "On: this becomes the default" else "Off: remembered for this game only",
                icon = if (alwaysUse) Icons.Default.Check else null,
                onClick = { alwaysUse = !alwaysUse }
            )
        }

        if (detected.notInstalled.isNotEmpty()) {
            if (detected.installed.isNotEmpty()) Spacer(Modifier.height(12.dp))
            SectionLabel(if (detected.installed.isEmpty()) "No emulator installed — get one" else "Other emulators")
            detected.notInstalled.forEachIndexed { i, emulator ->
                MenuRow(
                    text = emulator.displayName,
                    icon = Icons.Default.ShoppingCart,
                    trailing = if (emulator.downloadUrl != null) "Download" else "Play Store",
                    focusRequester = if (i == 0 && detected.installed.isEmpty()) firstRow else null,
                    onClick = { EmulatorLauncher.openDownloadPage(context, emulator) }
                )
            }
        }

        if (detected.installed.isEmpty() && detected.notInstalled.isEmpty()) {
            SectionLabel("No emulators are known for this system")
        } else {
            InitialFocus(firstRow)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = PlatformLabel.copy(color = GlyphWhiteLow),
        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp)
    )
}
