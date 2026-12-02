package com.glyph.launcher.ui.components

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph.launcher.ui.theme.GlassBorder
import com.glyph.launcher.ui.theme.GlassFill
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.LocalAccent
import com.glyph.launcher.ui.theme.PlatformLabel

/** Frosted panel: faint white fill + hairline border. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(GlassFill, shape)
            .border(1.dp, GlassBorder, shape),
        content = content
    )
}

/**
 * A pill-shaped button that works with touch, mouse and D-pad focus. When focused it grows
 * slightly and gets an accent ring, so controller users always see where they are.
 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true
) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val filled = primary || selected
    val bg by animateColorAsState(
        when {
            filled -> accent
            focused -> Color.White.copy(alpha = 0.18f)
            else -> GlassFill
        }, tween(160), label = "pill_bg"
    )
    val fg = if (filled) GlyphBlack else if (enabled) GlyphWhiteHigh else GlyphWhiteMedium
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, tween(160), label = "pill_scale")
    val shape = RoundedCornerShape(50)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(bg, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) accent else if (filled) Color.Transparent else GlassBorder, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (text.isEmpty()) 10.dp else 16.dp, vertical = 9.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = text.ifEmpty { null }, tint = fg, modifier = Modifier.size(18.dp))
            if (text.isNotEmpty()) Spacer(Modifier.width(8.dp))
        }
        if (text.isNotEmpty()) {
            Text(text, style = PlatformLabel.copy(color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp))
        }
    }
}

/** One controller hint, e.g. (A) Play. */
data class ButtonHint(val button: String, val label: String)

/**
 * Bottom bar showing what each controller button does. Shows as many [hints] as fit on one
 * line, in order, and drops the rest: put the least important hints last.
 */
@Composable
fun ButtonHintBar(hints: List<ButtonHint>, modifier: Modifier = Modifier) {
    Layout(content = { hints.forEach { HintItem(it) } }, modifier = modifier) { measurables, constraints ->
        val gap = 18.dp.roundToPx()
        val placeables = measurables.map { it.measure(Constraints(maxHeight = constraints.maxHeight)) }
        var used = 0
        var count = 0
        for (p in placeables) {
            val need = p.width + if (count > 0) gap else 0
            if (constraints.hasBoundedWidth && used + need > constraints.maxWidth) break
            used += need
            count++
        }
        val shown = placeables.take(count)
        val height = shown.maxOfOrNull { it.height } ?: 0
        layout(used.coerceIn(constraints.minWidth, constraints.maxWidth), height) {
            var x = 0
            shown.forEach {
                it.placeRelative(x, (height - it.height) / 2)
                x += it.width + gap
            }
        }
    }
}

@Composable
private fun HintItem(hint: ButtonHint) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val wide = hint.button.length > 1
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(if (wide) Modifier.clip(RoundedCornerShape(6.dp)) else Modifier.clip(CircleShape))
                .background(GlyphWhiteHigh.copy(alpha = 0.9f))
                .padding(horizontal = if (wide) 6.dp else 0.dp)
                .then(if (wide) Modifier else Modifier.size(20.dp))
        ) {
            Text(
                hint.button,
                style = PlatformLabel.copy(color = GlyphBlack, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.5.sp),
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(hint.label.uppercase(), style = PlatformLabel.copy(color = GlyphWhiteMedium, fontSize = 10.sp), maxLines = 1, softWrap = false)
    }
}

/** True while a gamepad or joystick is connected; updates live as controllers come and go. */
@Composable
fun rememberGamepadConnected(): Boolean {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(hasGamepad()) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) { connected = hasGamepad() }
            override fun onInputDeviceRemoved(deviceId: Int) { connected = hasGamepad() }
            override fun onInputDeviceChanged(deviceId: Int) { connected = hasGamepad() }
        }
        manager.registerInputDeviceListener(listener, null)
        onDispose { manager.unregisterInputDeviceListener(listener) }
    }
    return connected
}

private fun hasGamepad(): Boolean = InputDevice.getDeviceIds().any { id ->
    val sources = InputDevice.getDevice(id)?.sources ?: 0
    (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
        (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
}
