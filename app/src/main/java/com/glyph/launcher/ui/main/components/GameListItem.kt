package com.glyph.launcher.ui.main.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.InterFontFamily
import com.glyph.launcher.ui.theme.LocalAccent

/** How far an item is from the selected one; drives size and opacity. */
enum class ItemProximity { SELECTED, NEAR, FAR }

private const val LONG_TITLE_CHARS = 22
private const val ANIM_MS = 180

/**
 * One title in the dial list. The selected game is large and bold with an accent bar and a
 * one-line summary; neighbours are smaller and fade out with distance.
 *
 * [distance] is how many rows away the selection is; pass 3 for "3 or more" so rows far from
 * the selection are not redrawn every time it moves.
 *
 * The size, fade and bar animations only change how the finished row is drawn (scale and
 * alpha on a layer). Animating the font size itself would measure and lay out the text again
 * on every frame, for several rows at once, each time the selection moves.
 */
@Composable
fun GameListItem(
    game: GameEntity,
    proximity: ItemProximity,
    distance: Int,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccent.current
    val selected = proximity == ItemProximity.SELECTED

    // Long titles ("The Legend of Zelda - A Link to the Past") wrap onto two slightly smaller
    // lines when selected instead of being cut off; both still fit the 96dp row.
    val longTitle = game.displayTitle.length > LONG_TITLE_CHARS
    val fontSize = when (proximity) {
        ItemProximity.SELECTED -> if (longTitle) 28f else 36f
        ItemProximity.NEAR -> 21f
        ItemProximity.FAR -> 17f
    }
    // Fade further for items far from the selection.
    val alpha = when (distance) {
        0 -> 1f
        1 -> 0.55f
        2 -> 0.38f
        else -> 0.26f
    }
    // Kept as State objects and read only inside graphicsLayer blocks: a new animation value
    // then updates the layer without recomposing or re-measuring anything.
    val shownSize = animateFloatAsState(fontSize, tween(ANIM_MS), label = "item_font_size")
    val shownAlpha = animateFloatAsState(alpha, tween(ANIM_MS), label = "item_alpha")
    val bar = animateFloatAsState(if (selected) 1f else 0f, tween(ANIM_MS), label = "bar")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp)
    ) {
        Box(
            Modifier
                .width(if (selected) 4.dp else 0.dp)
                .height(44.dp)
                .graphicsLayer {
                    scaleY = bar.value
                    this.alpha = bar.value
                }
                .background(accent, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(if (selected) 16.dp else 0.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    // The text is already laid out at its final size; grow or shrink into it.
                    val scale = shownSize.value / fontSize
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    this.alpha = shownAlpha.value
                    // Nothing in the row overlaps, so no off-screen buffer is needed to fade it.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            ) {
                if (game.isFavorite) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Favourite",
                        tint = if (selected) accent else Color.White,
                        modifier = Modifier.padding(end = 8.dp).size(if (selected) 20.dp else 12.dp)
                    )
                }
                Text(
                    text = game.displayTitle,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = fontSize.sp,
                        letterSpacing = if (selected) (-0.5).sp else 0.sp,
                        lineHeight = (fontSize * 1.12f).sp,
                        color = Color.White
                    ),
                    maxLines = if (selected && longTitle) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(200)) + expandVertically(),
                exit = fadeOut(tween(100)) + shrinkVertically()
            ) {
                Text(
                    text = summaryLine(game),
                    style = GameMetadata.copy(color = GlyphWhiteHigh.copy(alpha = 0.7f), fontSize = 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

private fun summaryLine(game: GameEntity): String = buildList {
    add(Platform.fromTag(game.platformTag)?.shortLabel ?: game.platformTag.uppercase())
    game.releaseDate?.take(4)?.let(::add)
    game.genre?.let(::add)
    if (game.playCount > 0) add("Played ${game.playCount}×")
}.joinToString("  ·  ").uppercase()
