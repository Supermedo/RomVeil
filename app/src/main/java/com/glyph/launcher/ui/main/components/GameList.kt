package com.glyph.launcher.ui.main.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import kotlin.math.abs

private val SELECTED_HEIGHT = 96.dp
private val NEAR_HEIGHT = 54.dp
private val FAR_HEIGHT = 46.dp

private fun heightForDistance(distance: Int): Dp = when (distance) {
    0 -> SELECTED_HEIGHT
    1 -> NEAR_HEIGHT
    else -> FAR_HEIGHT
}

/**
 * The "dial" list: the selected game sits near the vertical centre in large type, neighbours
 * shrink and fade with distance, and the top/bottom edges fade out.
 *
 * Touch: drag to move the selection, tap a title to select it (tap the selected one to
 * play), long-press for options. Controllers drive the selection through the view model.
 */
@Composable
fun GameList(
    games: List<GameEntity>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onConfirm: () -> Unit,
    onRomOptions: () -> Unit,
    emptyTitle: String,
    emptyHint: String,
    modifier: Modifier = Modifier
) {
    if (games.isEmpty()) {
        EmptyState(emptyTitle, emptyHint, modifier)
        return
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceIn(games.indices))
    val density = LocalDensity.current
    val stepPx = with(density) { NEAR_HEIGHT.toPx() * 0.6f }
    val currentIndex by rememberUpdatedState(selectedIndex)
    val count by rememberUpdatedState(games.size)
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }
    var appliedSteps by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Padding that lets the first/last games reach the centre line.
        val edge = ((maxHeight - SELECTED_HEIGHT) / 2).coerceAtLeast(0.dp)

        LaunchedEffect(selectedIndex, games.size) {
            listState.animateScrollToItem(selectedIndex.coerceIn(games.indices))
        }

        LazyColumn(
            state = listState,
            userScrollEnabled = false,
            contentPadding = PaddingValues(top = edge * 0.6f, bottom = edge * 1.4f),
            verticalArrangement = Arrangement.Top,
            modifier = Modifier
                .fillMaxSize()
                .fadingEdges()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { accumulatedDrag = 0f; appliedSteps = 0 },
                        onDragEnd = { accumulatedDrag = 0f; appliedSteps = 0 },
                        onDragCancel = { accumulatedDrag = 0f; appliedSteps = 0 },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedDrag += dragAmount
                            val steps = -(accumulatedDrag / stepPx).toInt()
                            if (steps != appliedSteps) {
                                val delta = steps - appliedSteps
                                appliedSteps = steps
                                onSelectIndex((currentIndex + delta).coerceIn(0, count - 1))
                            }
                        }
                    )
                }
        ) {
            itemsIndexed(items = games, key = { _, game -> game.gameId }) { index, game ->
                val distance = abs(index - selectedIndex)
                val proximity = when (distance) {
                    0 -> ItemProximity.SELECTED
                    1 -> ItemProximity.NEAR
                    else -> ItemProximity.FAR
                }
                // Items are keyed by id, so the gesture block must read the latest index.
                val itemIndex by rememberUpdatedState(index)
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heightForDistance(distance))
                        .pointerInput(game.gameId) {
                            detectTapGestures(
                                onTap = { if (itemIndex == currentIndex) onConfirm() else onSelectIndex(itemIndex) },
                                onLongPress = { onSelectIndex(itemIndex); onRomOptions() }
                            )
                        }
                ) {
                    // Rows 3 or more away all look the same; passing the same value lets them
                    // skip redrawing when the selection moves.
                    GameListItem(game = game, proximity = proximity, distance = minOf(distance, 3))
                }
            }
        }
    }
}

/** Fades the list out towards the top and bottom edges. */
private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.18f to Color.Black,
                0.82f to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
private fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = GlyphTypography.headlineSmall.copy(color = GlyphWhiteHigh), textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(hint, style = GameMetadata.copy(color = GlyphWhiteMedium, letterSpacing = 0.5.sp), textAlign = TextAlign.Center)
        }
    }
}
