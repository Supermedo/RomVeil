package com.glyph.launcher.ui.main.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.theme.GlyphSurface
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.LocalAccent
import java.io.File
import kotlin.math.abs

// ── What each system's game looks like ──────────────────────────────────────

/**
 * The kind of physical media. Each cartridge kind has its own shell, drawn after the real
 * thing's outline, label window and moulding (no logos).
 */
enum class MediaKind {
    DISC, MINI_DISC,
    NES, SNES, N64, MEGA_DRIVE, TALL_CART, NEO_GEO,
    GAME_BOY, GBA, GAME_GEAR, POCKET,
    DS_CARD, N3DS_CARD, SWITCH_CARD, HU_CARD
}

/** [aspect] is width / height of the front of the physical object. */
data class MediaStyle(val kind: MediaKind, val shell: Color, val aspect: Float)

/** The physical media for a system, or null when it has none worth drawing (arcade). */
fun mediaStyleFor(platform: Platform?): MediaStyle? = when (platform) {
    // Sizes are the real front faces: NES 120×133 mm, SNES (PAL/JP) 136×100,
    // N64 116×75, Mega Drive 110×90, Game Boy 57×65, GBA 57×35, DS 35×33 …
    Platform.NES -> MediaStyle(MediaKind.NES, Color(0xFF8D8D93), 0.90f)
    Platform.SNES -> MediaStyle(MediaKind.SNES, Color(0xFFB4B4BA), 1.36f)
    Platform.N64 -> MediaStyle(MediaKind.N64, Color(0xFF5A5A61), 1.55f)
    Platform.ATARI_2600 -> MediaStyle(MediaKind.TALL_CART, Color(0xFF232326), 0.80f)
    Platform.GENESIS, Platform.SEGA32X -> MediaStyle(MediaKind.MEGA_DRIVE, Color(0xFF1C1C20), 1.22f)
    Platform.MASTER_SYSTEM -> MediaStyle(MediaKind.TALL_CART, Color(0xFF202024), 0.78f)
    Platform.NEOGEO -> MediaStyle(MediaKind.NEO_GEO, Color(0xFF18181B), 1.30f)
    Platform.GB -> MediaStyle(MediaKind.GAME_BOY, Color(0xFF9C9CA4), 0.88f)
    Platform.GBC -> MediaStyle(MediaKind.GAME_BOY, Color(0xFF2F2F35), 0.88f)
    Platform.NEOGEO_POCKET -> MediaStyle(MediaKind.POCKET, Color(0xFF36363D), 0.95f)
    Platform.GAME_GEAR -> MediaStyle(MediaKind.GAME_GEAR, Color(0xFF1E1E22), 1.28f)
    Platform.GBA -> MediaStyle(MediaKind.GBA, Color(0xFF45454D), 1.63f)
    Platform.NDS -> MediaStyle(MediaKind.DS_CARD, Color(0xFF303036), 1.06f)
    Platform.N3DS -> MediaStyle(MediaKind.N3DS_CARD, Color(0xFFE4E4E8), 1.06f)
    Platform.SWITCH -> MediaStyle(MediaKind.SWITCH_CARD, Color(0xFF27272B), 0.70f)
    Platform.PC_ENGINE -> MediaStyle(MediaKind.HU_CARD, Color(0xFFEDEDEF), 0.64f)
    Platform.PSX, Platform.PS2, Platform.SATURN, Platform.SEGA_CD, Platform.DREAMCAST, Platform.WII ->
        MediaStyle(MediaKind.DISC, Color(0xFFC9CED6), 1f)
    Platform.GAMECUBE, Platform.PSP -> MediaStyle(MediaKind.MINI_DISC, Color(0xFFC9CED6), 1f)
    Platform.ARCADE, null -> null
}

/** Which part of a (usually portrait) box cover ends up on the label. */
private val CART_ART_ALIGNMENT = BiasAlignment(0f, -0.85f)
private val DISC_ART_ALIGNMENT = BiasAlignment(0f, -0.6f)

/** Extra height below the media for the float travel and the shadow on the "floor". */
private const val FLOAT_ROOM = 1.16f

// ── Floating media ──────────────────────────────────────────────────────────

/**
 * The selected game as its disc or cartridge, with the cover art on the label, floating gently
 * up and down above a soft shadow. Tap plays, long-press opens the game menu.
 */
@Composable
fun FloatingMedia(
    game: GameEntity,
    style: MediaStyle,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    maxWidth: Dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "media")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float"
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "sheen"
    )
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)

    Box(
        modifier
            .widthIn(max = maxWidth)
            .aspectRatio(style.aspect / FLOAT_ROOM, matchHeightConstraintsFirst = true)
            .pointerInput(game.gameId) { detectTapGestures(onTap = { tap() }, onLongPress = { longPress() }) }
    ) {
        // Shadow on the floor: smaller and lighter while the media is up high.
        Canvas(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.78f)
                .fillMaxHeight(0.07f)
        ) {
            val scale = 1f - 0.18f * phase
            val w = size.width * scale
            drawOval(
                brush = Brush.radialGradient(
                    listOf(Color.Black.copy(alpha = 0.55f - 0.22f * phase), Color.Transparent),
                    center = center, radius = w / 2
                ),
                topLeft = Offset(center.x - w / 2, 0f),
                size = Size(w, size.height)
            )
        }

        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .aspectRatio(style.aspect)
                .graphicsLayer {
                    translationY = (5f - 13f * phase) * density
                    rotationZ = if (style.kind == MediaKind.DISC || style.kind == MediaKind.MINI_DISC) 0f else (phase - 0.5f) * 2.4f
                }
        ) {
            when (style.kind) {
                MediaKind.DISC -> Disc(game, hub = 0.30f, spin = spin)
                // GameCube / UMD discs are noticeably smaller, with a bigger hub.
                MediaKind.MINI_DISC -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize(0.84f)) { Disc(game, hub = 0.38f, spin = spin) }
                }
                else -> Cartridge(game, style)
            }
        }
    }
}

// ── Disc ────────────────────────────────────────────────────────────────────

/** A circle with a hole in the middle, so the background shows through the spindle hole. */
private class RingShape(private val holeFraction: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(Rect(c, r))
            addOval(Rect(c, r * holeFraction))
        }
        return Outline.Generic(path)
    }
}

@Composable
private fun Disc(game: GameEntity, hub: Float, spin: Float) {
    val ring = remember { RingShape(holeFraction = 0.11f) }
    BoxWithConstraints(Modifier.fillMaxSize().clip(ring)) {
        val rim = maxWidth * 0.025f
        // Silver data side peeking out around the label.
        Box(
            Modifier.fillMaxSize().background(
                Brush.sweepGradient(
                    listOf(
                        Color(0xFFD7DBE2), Color(0xFFA9C4E8), Color(0xFFE8D3F0), Color(0xFFB8BEC8),
                        Color(0xFFF2E3B8), Color(0xFFB9E3D6), Color(0xFFD7DBE2)
                    )
                )
            )
        )
        // The printed label: the cover art.
        // With no art yet, the title goes in the band between the hub and the rim
        // (two smaller lines) so the hub never covers it.
        LabelArt(
            game, DISC_ART_ALIGNMENT, Modifier.fillMaxSize().padding(rim).clip(CircleShape),
            titleAlignment = BiasAlignment(0f, 0.74f), titleWidth = 0.60f, titleScale = 0.075f, titleMaxLines = 2
        )

        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            // Curvature: darker towards the edge.
            drawCircle(
                Brush.radialGradient(
                    0.70f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.32f),
                    center = center, radius = r
                ),
                radius = r
            )
            // Clear plastic hub around the hole.
            drawCircle(Color(0xFFDDE1E7).copy(alpha = 0.94f), radius = r * hub)
            drawCircle(Color(0xFF9EA5AE), radius = r * hub, style = Stroke(r * 0.012f))
            drawCircle(Color.White.copy(alpha = 0.45f), radius = r * (hub * 0.72f), style = Stroke(r * 0.022f))
            drawCircle(Color(0xFF8A919B), radius = r * 0.155f, style = Stroke(r * 0.012f))
            // Bright outer edge.
            drawCircle(Color.White.copy(alpha = 0.35f), radius = r - r * 0.012f, style = Stroke(r * 0.02f))
        }
        // Slowly turning reflection, like light catching a real disc.
        Canvas(Modifier.fillMaxSize()) {
            rotate(spin) {
                drawCircle(
                    Brush.sweepGradient(
                        listOf(
                            Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent, Color.Transparent,
                            Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent, Color.Transparent
                        ),
                        center = center
                    ),
                    radius = size.minDimension / 2
                )
            }
        }
    }
}

// ── Cartridges and cards ────────────────────────────────────────────────────

/**
 * The front face of one kind of cartridge. Everything is in fractions of the face's width (x)
 * and height (y): [label] is the window the cover art sits in, [outline] the shell's silhouette
 * and [details] the moulding on the plastic (grip ridges, screws, slots). [labelCorner] is a
 * fraction of the width, [labelArch] how far the label's top bulges up, as a fraction of its height.
 */
private class CartModel(
    val label: Rect,
    val labelCorner: Float = 0.02f,
    val labelArch: Float = 0f,
    val outline: (Size) -> Path,
    val details: DrawScope.(shell: Color) -> Unit = {}
)

private fun cartModel(kind: MediaKind): CartModel = when (kind) {
    // Grey and nearly square: a ribbed grip strip down the left, the label at the top right.
    MediaKind.NES -> CartModel(
        label = Rect(0.31f, 0.045f, 0.955f, 0.64f), labelCorner = 0.008f,
        outline = { rounded(it, 0.02f) },
        details = { shell ->
            recess(shell, Rect(0.045f, 0.04f, 0.245f, 0.96f), depth = 0.07f)
            ridges(shell, Rect(0.06f, 0.06f, 0.23f, 0.94f), 22, horizontal = true)
            recess(shell, Rect(0.31f, 0.72f, 0.955f, 0.955f), depth = 0.05f)
        }
    )
    // Wide, rounded top corners with finger grips in the sides, a slot under the label and
    // two screws at the bottom.
    MediaKind.SNES -> CartModel(
        label = Rect(0.075f, 0.09f, 0.925f, 0.57f), labelCorner = 0.01f,
        outline = ::snesOutline,
        details = { shell ->
            recess(shell, Rect(0.22f, 0.675f, 0.78f, 0.735f), corner = 0.02f, depth = 0.25f)
            screw(shell, 0.065f, 0.885f, 0.018f)
            screw(shell, 0.935f, 0.885f, 0.018f)
        }
    )
    // Wide with a gently arched top and shoulders near the bottom; grooved side panels around a
    // tall label whose top follows the arch.
    MediaKind.N64 -> CartModel(
        label = Rect(0.215f, 0.10f, 0.785f, 0.90f), labelCorner = 0.015f, labelArch = 0.07f,
        outline = ::n64Outline,
        details = { shell ->
            ridges(shell, Rect(0.055f, 0.22f, 0.17f, 0.72f), 5, horizontal = false)
            ridges(shell, Rect(0.83f, 0.22f, 0.945f, 0.72f), 5, horizontal = false)
        }
    )
    // Black, the top curving away, a big label and a lip along the bottom with a small grip.
    MediaKind.MEGA_DRIVE -> CartModel(
        label = Rect(0.07f, 0.08f, 0.93f, 0.74f), labelCorner = 0.015f,
        outline = { roundedTopBottom(it, 0.11f, 0.025f) },
        details = { shell ->
            seam(shell, Path().apply {
                moveTo(size.width * 0.03f, size.height * 0.81f); lineTo(size.width * 0.97f, size.height * 0.81f)
            })
            ridges(shell, Rect(0.38f, 0.85f, 0.62f, 0.95f), 9, horizontal = false)
        }
    )
    // Master System, Atari 2600: label on top, ribbed grip below.
    MediaKind.TALL_CART -> CartModel(
        label = Rect(0.09f, 0.06f, 0.91f, 0.62f),
        outline = { roundedTopBottom(it, 0.06f, 0.03f) },
        details = { shell ->
            recess(shell, Rect(0.12f, 0.70f, 0.88f, 0.95f), depth = 0.07f)
            ridges(shell, Rect(0.14f, 0.72f, 0.86f, 0.93f), 6, horizontal = true)
        }
    )
    // A big black box with a ribbed handle across the top.
    MediaKind.NEO_GEO -> CartModel(
        label = Rect(0.06f, 0.20f, 0.94f, 0.93f), labelCorner = 0.012f,
        outline = { rounded(it, 0.035f) },
        details = { shell ->
            recess(shell, Rect(0.22f, 0.04f, 0.78f, 0.15f), corner = 0.03f, depth = 0.10f)
            ridges(shell, Rect(0.25f, 0.055f, 0.75f, 0.135f), 4, horizontal = true)
        }
    )
    // Cut top-right corner, an embossed strip and an arrow above a big rounded label recess.
    MediaKind.GAME_BOY -> CartModel(
        label = Rect(0.105f, 0.26f, 0.895f, 0.945f), labelCorner = 0.05f,
        outline = ::gameBoyOutline,
        details = { shell ->
            recess(shell, Rect(0.10f, 0.065f, 0.64f, 0.165f), corner = 0.03f, depth = 0.06f)
            val c = Offset(size.width * 0.79f, size.height * 0.16f)
            val a = size.width * 0.035f
            drawPath(
                Path().apply { moveTo(c.x - a, c.y - a * 0.6f); lineTo(c.x + a, c.y - a * 0.6f); lineTo(c.x, c.y + a * 0.6f); close() },
                shell.shade(-0.30f)
            )
        }
    )
    // Small and wide, stepped top corners, a raised band whose lower edge arches over the label.
    MediaKind.GBA -> CartModel(
        label = Rect(0.075f, 0.36f, 0.925f, 0.93f), labelCorner = 0.035f,
        outline = ::gbaOutline,
        details = { shell ->
            val w = size.width
            val h = size.height
            drawPath(
                Path().apply {
                    moveTo(0f, h * 0.31f); lineTo(w * 0.02f, h * 0.31f)
                    quadraticBezierTo(w * 0.5f, h * 0.17f, w * 0.98f, h * 0.31f)
                    lineTo(w, h * 0.31f); lineTo(w, 0f); lineTo(0f, 0f); close()
                },
                shell.shade(0.07f)
            )
            seam(shell, Path().apply {
                moveTo(w * 0.02f, h * 0.31f); quadraticBezierTo(w * 0.5f, h * 0.17f, w * 0.98f, h * 0.31f)
            })
        }
    )
    MediaKind.GAME_GEAR -> CartModel(
        label = Rect(0.07f, 0.22f, 0.93f, 0.93f), labelCorner = 0.02f,
        outline = { roundedTopBottom(it, 0.07f, 0.04f) },
        details = { shell -> ridges(shell, Rect(0.12f, 0.05f, 0.88f, 0.16f), 3, horizontal = true) }
    )
    MediaKind.POCKET -> CartModel(
        label = Rect(0.10f, 0.20f, 0.90f, 0.93f), labelCorner = 0.04f,
        outline = { roundedTopBottom(it, 0.12f, 0.06f) },
        details = { shell -> ridges(shell, Rect(0.28f, 0.05f, 0.72f, 0.14f), 3, horizontal = true) }
    )
    MediaKind.DS_CARD -> CartModel(
        label = Rect(0.08f, 0.17f, 0.92f, 0.93f), labelCorner = 0.03f,
        outline = { dsOutline(it, tab = false) },
        details = { shell -> ridges(shell, Rect(0.30f, 0.045f, 0.70f, 0.115f), 2, horizontal = true) }
    )
    // Like a DS card, plus the little tab on top.
    MediaKind.N3DS_CARD -> CartModel(
        label = Rect(0.08f, 0.22f, 0.92f, 0.94f), labelCorner = 0.03f,
        outline = { dsOutline(it, tab = true) },
        details = { shell -> ridges(shell, Rect(0.12f, 0.11f, 0.56f, 0.17f), 2, horizontal = true) }
    )
    MediaKind.SWITCH_CARD -> CartModel(
        label = Rect(0.10f, 0.20f, 0.90f, 0.94f), labelCorner = 0.04f,
        outline = { rounded(it, 0.08f) },
        details = { shell -> ridges(shell, Rect(0.30f, 0.05f, 0.70f, 0.12f), 2, horizontal = true) }
    )
    // HuCard: a thin card the size of a credit card, gold contacts along the bottom.
    else -> CartModel(
        label = Rect(0.07f, 0.05f, 0.93f, 0.82f), labelCorner = 0.03f,
        outline = { rounded(it, 0.07f) },
        details = {
            val gold = Color(0xFFC9A54A)
            for (i in 0 until 8) {
                drawRoundRect(
                    gold,
                    topLeft = Offset(size.width * (0.13f + i * 0.0975f), size.height * 0.87f),
                    size = Size(size.width * 0.06f, size.height * 0.09f),
                    cornerRadius = CornerRadius(size.width * 0.01f)
                )
            }
        }
    )
}

// Outlines ─────────────

private fun rounded(s: Size, corner: Float) = Path().apply {
    val r = s.width * corner
    addRoundRect(RoundRect(0f, 0f, s.width, s.height, CornerRadius(r, r)))
}

/** Rounded rectangle with one radius for the top corners and another for the bottom ones. */
private fun roundedTopBottom(s: Size, top: Float, bottom: Float) = Path().apply {
    val t = CornerRadius(s.width * top)
    val b = CornerRadius(s.width * bottom)
    addRoundRect(RoundRect(Rect(Offset.Zero, s), topLeft = t, topRight = t, bottomRight = b, bottomLeft = b))
}

private fun snesOutline(s: Size) = Path().apply {
    val w = s.width
    val h = s.height
    val top = w * 0.09f
    val bot = w * 0.02f
    val gx = w * 0.022f // finger grips cut into both sides
    val g0 = h * 0.14f
    val g1 = h * 0.34f
    moveTo(top, 0f); lineTo(w - top, 0f); quadraticBezierTo(w, 0f, w, top)
    lineTo(w, g0); quadraticBezierTo(w - gx, g0, w - gx, g0 + gx)
    lineTo(w - gx, g1 - gx); quadraticBezierTo(w - gx, g1, w, g1)
    lineTo(w, h - bot); quadraticBezierTo(w, h, w - bot, h)
    lineTo(bot, h); quadraticBezierTo(0f, h, 0f, h - bot)
    lineTo(0f, g1); quadraticBezierTo(gx, g1, gx, g1 - gx)
    lineTo(gx, g0 + gx); quadraticBezierTo(gx, g0, 0f, g0)
    lineTo(0f, top); quadraticBezierTo(0f, 0f, top, 0f)
    close()
}

private fun n64Outline(s: Size) = Path().apply {
    val w = s.width
    val h = s.height
    val r = w * 0.05f
    val y0 = h * 0.035f // the sides of the arched top; its middle is at 0
    val step = w * 0.035f
    val shoulder = h * 0.80f
    val bot = w * 0.02f
    moveTo(0f, y0 + r)
    quadraticBezierTo(0f, y0, r, y0)
    quadraticBezierTo(w / 2, -y0, w - r, y0)
    quadraticBezierTo(w, y0, w, y0 + r)
    lineTo(w, shoulder); lineTo(w - step, shoulder + step * 0.8f)
    lineTo(w - step, h - bot); quadraticBezierTo(w - step, h, w - step - bot, h)
    lineTo(step + bot, h); quadraticBezierTo(step, h, step, h - bot)
    lineTo(step, shoulder + step * 0.8f); lineTo(0f, shoulder)
    close()
}

private fun gameBoyOutline(s: Size) = Path().apply {
    val w = s.width
    val h = s.height
    val r = w * 0.045f
    val cut = w * 0.12f
    moveTo(r, 0f); lineTo(w - cut, 0f); lineTo(w, cut)
    lineTo(w, h - r); quadraticBezierTo(w, h, w - r, h)
    lineTo(r, h); quadraticBezierTo(0f, h, 0f, h - r)
    lineTo(0f, r); quadraticBezierTo(0f, 0f, r, 0f)
    close()
}

private fun gbaOutline(s: Size) = Path().apply {
    val w = s.width
    val h = s.height
    val step = w * 0.035f // the top is a little narrower than the body
    val notch = h * 0.11f
    val r = w * 0.05f
    val t = w * 0.012f
    moveTo(step + t, 0f); lineTo(w - step - t, 0f); quadraticBezierTo(w - step, 0f, w - step, t)
    lineTo(w - step, notch); lineTo(w - t, notch); quadraticBezierTo(w, notch, w, notch + t)
    lineTo(w, h - r); quadraticBezierTo(w, h, w - r, h)
    lineTo(r, h); quadraticBezierTo(0f, h, 0f, h - r)
    lineTo(0f, notch + t); quadraticBezierTo(0f, notch, t, notch); lineTo(step, notch)
    lineTo(step, t); quadraticBezierTo(step, 0f, step + t, 0f)
    close()
}

private fun dsOutline(s: Size, tab: Boolean): Path {
    val w = s.width
    val h = s.height
    val r = CornerRadius(w * 0.06f)
    val top = if (tab) h * 0.07f else 0f
    val body = Path().apply { addRoundRect(RoundRect(0f, top, w, h, r)) }
    if (!tab) return body
    val nub = Path().apply { addRoundRect(RoundRect(w * 0.66f, 0f, w * 0.88f, top + w * 0.06f, CornerRadius(w * 0.02f))) }
    return Path.combine(PathOperation.Union, body, nub)
}

// Moulding ─────────────

private fun Size.px(r: Rect) = Rect(r.left * width, r.top * height, r.right * width, r.bottom * height)

private fun Color.shade(amount: Float): Color =
    lerp(this, if (amount > 0) Color.White else Color.Black, abs(amount))

/** A shallow dip in the plastic: darker inside, lit along its lower edge. */
private fun DrawScope.recess(shell: Color, zone: Rect, corner: Float = 0.01f, depth: Float = 0.10f) {
    val r = size.px(zone)
    val c = CornerRadius(size.width * corner)
    drawRoundRect(shell.shade(-depth), r.topLeft, r.size, c)
    drawRoundRect(Color.Black.copy(alpha = 0.22f), r.topLeft, r.size, c, style = Stroke(size.width * 0.004f))
    drawLine(
        shell.shade(0.25f).copy(alpha = 0.6f),
        Offset(r.left + c.x, r.bottom + size.width * 0.003f), Offset(r.right - c.x, r.bottom + size.width * 0.003f),
        size.width * 0.003f
    )
}

/** Grip ridges: dark grooves, each with a lit lip. */
private fun DrawScope.ridges(shell: Color, zone: Rect, count: Int, horizontal: Boolean) {
    val z = size.px(zone)
    val dark = shell.shade(-0.32f)
    val light = shell.shade(0.22f)
    val pitch = (if (horizontal) z.height else z.width) / count
    val stroke = pitch * 0.32f
    for (i in 0 until count) {
        val t = pitch * (i + 0.5f)
        if (horizontal) {
            val y = z.top + t
            drawLine(dark, Offset(z.left, y), Offset(z.right, y), stroke)
            drawLine(light, Offset(z.left, y + stroke), Offset(z.right, y + stroke), stroke * 0.55f)
        } else {
            val x = z.left + t
            drawLine(dark, Offset(x, z.top), Offset(x, z.bottom), stroke)
            drawLine(light, Offset(x + stroke, z.top), Offset(x + stroke, z.bottom), stroke * 0.55f)
        }
    }
}

/** A line moulded into the shell. */
private fun DrawScope.seam(shell: Color, path: Path) {
    drawPath(path, shell.shade(-0.35f), style = Stroke(size.width * 0.006f))
    translate(top = size.width * 0.005f) {
        drawPath(path, shell.shade(0.22f).copy(alpha = 0.7f), style = Stroke(size.width * 0.003f))
    }
}

private fun DrawScope.screw(shell: Color, x: Float, y: Float, radius: Float) {
    val c = Offset(size.width * x, size.height * y)
    val r = size.width * radius
    drawCircle(shell.shade(-0.40f), r, c)
    drawCircle(shell.shade(-0.18f), r * 0.70f, c)
    drawLine(shell.shade(-0.55f), c - Offset(r * 0.45f, 0f), c + Offset(r * 0.45f, 0f), r * 0.22f)
    drawLine(shell.shade(-0.55f), c - Offset(0f, r * 0.45f), c + Offset(0f, r * 0.45f), r * 0.22f)
}

// Drawing ─────────────

/** The label window's shape; [arch] makes its top edge bulge up in the middle (N64). */
private class LabelShape(private val corner: Dp, private val arch: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { corner.toPx() }.coerceAtMost(size.minDimension / 2)
        if (arch <= 0f) return Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(c)))
        val w = size.width
        val h = size.height
        val a = h * arch
        return Outline.Generic(Path().apply {
            moveTo(0f, a + c); quadraticBezierTo(0f, a, c, a)
            quadraticBezierTo(w / 2, -a, w - c, a)
            quadraticBezierTo(w, a, w, a + c)
            lineTo(w, h - c); quadraticBezierTo(w, h, w - c, h)
            lineTo(c, h); quadraticBezierTo(0f, h, 0f, h - c)
            close()
        })
    }
}

@Composable
private fun Cartridge(game: GameEntity, style: MediaStyle) {
    val model = remember(style.kind) { cartModel(style.kind) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) { drawShell(style.shell, model) }

        // Label window, then the art inside it.
        val l = model.label
        val labelShape = remember(model, w) { LabelShape(w * model.labelCorner, model.labelArch) }
        Box(
            Modifier
                .offset(x = w * l.left, y = h * l.top)
                .size(w * l.width, h * l.height)
                .clip(labelShape)
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(w * 0.008f)
                .clip(labelShape)
        ) {
            // Show the top of the box art: that's where the logo is. Wide labels (GBA, N64, DS)
            // only fit a strip of a portrait box, so the strip has to start near the top.
            LabelArt(game, CART_ART_ALIGNMENT, Modifier.fillMaxSize())
        }

        // Glossy plastic.
        Canvas(Modifier.fillMaxSize()) {
            drawPath(
                model.outline(size),
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.16f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.10f),
                    start = Offset.Zero, end = Offset(size.width, size.height)
                )
            )
        }
    }
}

private fun DrawScope.drawShell(shell: Color, model: CartModel) {
    val path = model.outline(size)
    // The shell's thickness, peeking out under the front face.
    translate(top = size.height * 0.022f) { drawPath(path, shell.shade(-0.55f)) }
    drawPath(path, Brush.verticalGradient(listOf(shell.shade(0.14f), shell, shell.shade(-0.18f))))
    clipPath(path) { model.details(this, shell) }
    // Edges: light bevel inside, dark outline outside.
    drawPath(path, Color.Black.copy(alpha = 0.45f), style = Stroke(size.width * 0.012f))
    drawPath(path, Color.White.copy(alpha = 0.18f), style = Stroke(size.width * 0.005f))
}

// ── Label ───────────────────────────────────────────────────────────────────

/** Cover art cropped to the label, or the title on an accent gradient when there is no art yet. */
@Composable
private fun LabelArt(
    game: GameEntity,
    alignment: Alignment,
    modifier: Modifier,
    titleAlignment: Alignment = Alignment.Center,
    titleWidth: Float = 0.76f,
    titleScale: Float = 0.11f,
    titleMaxLines: Int = 3
) {
    val path = game.backgroundImagePath
    if (path != null) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(File(path)).crossfade(200).build(),
            contentDescription = "Cover art for ${game.displayTitle}",
            contentScale = ContentScale.Crop,
            alignment = alignment,
            modifier = modifier
        )
    } else {
        val accent = LocalAccent.current
        BoxWithConstraints(
            modifier.background(Brush.linearGradient(listOf(accent.copy(alpha = 0.75f), GlyphSurface))),
            contentAlignment = titleAlignment
        ) {
            val fontSize = (maxHeight.value * titleScale).coerceIn(9f, 26f)
            Text(
                game.displayTitle,
                style = GlyphTypography.titleLarge.copy(
                    color = GlyphWhiteHigh, fontWeight = FontWeight.Bold,
                    fontSize = fontSize.sp, lineHeight = (fontSize * 1.15f).sp
                ),
                textAlign = TextAlign.Center,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = maxWidth * titleWidth)
            )
        }
    }
}
