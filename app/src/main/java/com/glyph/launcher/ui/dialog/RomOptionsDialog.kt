package com.glyph.launcher.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.components.GlassDialog
import com.glyph.launcher.ui.components.InitialFocus
import com.glyph.launcher.ui.components.MenuRow
import com.glyph.launcher.ui.components.PillButton
import com.glyph.launcher.ui.theme.GlassBorder
import com.glyph.launcher.ui.theme.GlassFill
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.InterFontFamily
import com.glyph.launcher.ui.theme.LocalAccent

private enum class Page { MENU, RENAME, CONFIRM_DELETE }

/** Per-game menu, opened with Y or a long press. */
@Composable
fun RomOptionsDialog(
    game: GameEntity,
    onRename: (GameEntity, String) -> Unit,
    onRescrape: (GameEntity) -> Unit,
    onAddImage: (GameEntity) -> Unit,
    onDelete: (GameEntity) -> Unit,
    onChangeEmulator: (GameEntity) -> Unit,
    onResetEmulator: (GameEntity) -> Unit,
    onToggleFavorite: (GameEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var page by remember { mutableStateOf(Page.MENU) }
    val platformName = Platform.fromTag(game.platformTag)?.displayName ?: game.platformTag.uppercase()

    when (page) {
        Page.MENU -> GlassDialog(eyebrow = "Game options", title = game.displayTitle, subtitle = platformName, onDismiss = onDismiss) {
            val first = remember { FocusRequester() }
            MenuRow(
                text = if (game.isFavorite) "Remove from favourites" else "Add to favourites",
                icon = if (game.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                focusRequester = first,
                onClick = { onToggleFavorite(game); onDismiss() }
            )
            MenuRow(text = "Rename", icon = Icons.Default.Edit, onClick = { page = Page.RENAME })
            MenuRow(
                text = "Find artwork again",
                supporting = "Search the online databases for this game",
                icon = Icons.Default.Refresh,
                onClick = { onRescrape(game); onDismiss() }
            )
            MenuRow(text = "Choose cover image…", icon = Icons.Default.Add, onClick = { onAddImage(game); onDismiss() })
            MenuRow(text = "Change emulator", icon = Icons.Default.Build, onClick = { onChangeEmulator(game); onDismiss() })
            if (game.preferredEmulatorPackage != null) {
                MenuRow(
                    text = "Use the system default emulator",
                    supporting = "Forget the emulator chosen for this game",
                    icon = Icons.Default.Build,
                    onClick = { onResetEmulator(game); onDismiss() }
                )
            }
            MenuRow(text = "Remove from library", icon = Icons.Default.Delete, danger = true, onClick = { page = Page.CONFIRM_DELETE })
            InitialFocus(first)
        }

        Page.RENAME -> RenamePage(
            game = game,
            onSave = { onRename(game, it); onDismiss() },
            onCancel = { page = Page.MENU }
        )

        Page.CONFIRM_DELETE -> GlassDialog(
            eyebrow = "Remove game",
            title = game.displayTitle,
            subtitle = "The ROM file stays on your device. Rescanning the folder adds it back.",
            onDismiss = { page = Page.MENU }
        ) {
            val cancel = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(text = "CANCEL", onClick = { page = Page.MENU }, modifier = Modifier.focusRequester(cancel))
                PillButton(text = "REMOVE", primary = true, onClick = { onDelete(game); onDismiss() })
            }
            InitialFocus(cancel)
        }
    }
}

@Composable
private fun RenamePage(game: GameEntity, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var value by remember {
        mutableStateOf(TextFieldValue(game.displayTitle, selection = TextRange(0, game.displayTitle.length)))
    }
    val field = remember { FocusRequester() }
    val accent = LocalAccent.current
    val canSave = value.text.isNotBlank()
    val shape = RoundedCornerShape(14.dp)

    GlassDialog(eyebrow = "Rename", title = game.displayTitle, subtitle = "File: ${game.filename}", onDismiss = onCancel) {
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = TextStyle(fontFamily = InterFontFamily, color = GlyphWhiteHigh, fontSize = 17.sp),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSave) onSave(value.text) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(field)
                .background(GlassFill, shape)
                .border(1.dp, GlassBorder, shape)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(text = "CANCEL", onClick = onCancel)
            PillButton(text = "SAVE", primary = true, enabled = canSave, onClick = { onSave(value.text) })
        }
        InitialFocus(field)
    }
}
