package com.glyph.launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlassBorder
import com.glyph.launcher.ui.theme.GlyphDanger
import com.glyph.launcher.ui.theme.GlyphDarkSurface
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteLow
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.LocalAccent
import com.glyph.launcher.ui.theme.PlatformLabel

/**
 * Dialog shell used across the app: dark rounded sheet, eyebrow label, title and a
 * scrollable body. Works with D-pad focus because Compose dialogs get their own window.
 */
@Composable
fun GlassDialog(
    eyebrow: String,
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(GlyphDarkSurface, shape)
                .border(1.dp, GlassBorder, shape)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Text(eyebrow.uppercase(), style = PlatformLabel.copy(color = LocalAccent.current))
            Spacer(Modifier.height(6.dp))
            Text(title, style = GlyphTypography.headlineSmall.copy(color = GlyphWhiteHigh), maxLines = 2, overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = GameMetadata.copy(color = GlyphWhiteMedium, letterSpacing = 0.3.sp, fontSize = 13.sp))
            }
            Spacer(Modifier.height(18.dp))
            content()
        }
    }
}

/**
 * A focusable row for menus. Focused rows get a raised background and an accent ring, so
 * controller users always see the cursor. Pass [focusRequester] to give a row initial focus.
 */
@Composable
fun MenuRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: String? = null,
    supporting: String? = null,
    danger: Boolean = false,
    selected: Boolean = false,
    focusRequester: FocusRequester? = null,
    end: (@Composable () -> Unit)? = null
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg by animateColorAsState(
        when {
            focused -> Color.White.copy(alpha = 0.10f)
            selected -> accent.copy(alpha = 0.16f)
            else -> Color.Transparent
        }, tween(140), label = "row_bg"
    )
    val shape = RoundedCornerShape(14.dp)
    val fg = if (danger) GlyphDanger else GlyphWhiteHigh

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(bg, shape)
            .border(if (focused) 2.dp else 0.dp, if (focused) accent else Color.Transparent, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = when {
                    danger -> GlyphDanger
                    selected -> accent
                    else -> GlyphWhiteMedium
                },
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = GlyphTypography.bodyLarge.copy(color = fg))
            supporting?.let { Text(it, style = GlyphTypography.bodySmall.copy(color = GlyphWhiteLow)) }
        }
        trailing?.let {
            Spacer(Modifier.width(12.dp))
            Text(it.uppercase(), style = PlatformLabel.copy(color = if (focused) accent else GlyphWhiteMedium, fontSize = 10.sp))
        }
        end?.let {
            Spacer(Modifier.width(12.dp))
            it()
        }
    }
}

/**
 * Gives [requester] focus once. Call it inside the dialog content, after the row that uses
 * the requester. Retries for a few frames because the dialog window may not be attached yet.
 */
@Composable
fun InitialFocus(requester: FocusRequester) {
    LaunchedEffect(requester) {
        repeat(5) {
            if (runCatching { requester.requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }
}
