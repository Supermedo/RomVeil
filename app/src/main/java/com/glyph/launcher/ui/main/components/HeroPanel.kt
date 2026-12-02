package com.glyph.launcher.ui.main.components

import androidx.compose.runtime.SideEffect
import android.text.format.DateUtils
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.data.local.entity.ScrapeStatus
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.ui.theme.GameMetadata
import com.glyph.launcher.ui.theme.GlassBorder
import com.glyph.launcher.ui.theme.GlassFill
import com.glyph.launcher.ui.theme.GlyphStar
import com.glyph.launcher.ui.theme.GlyphSurface
import com.glyph.launcher.ui.theme.GlyphTypography
import com.glyph.launcher.ui.theme.GlyphWhiteHigh
import com.glyph.launcher.ui.theme.GlyphWhiteLow
import com.glyph.launcher.ui.theme.GlyphWhiteMedium
import com.glyph.launcher.ui.theme.LocalAccent
import com.glyph.launcher.ui.theme.PlatformLabel
import java.io.File

/**
 * Right-hand panel for the selected game: a large cover plus a few details. There are no
 * buttons; the game is started from the list (tap the selected title, or press A), and the
 * cover itself also plays on tap and opens the game menu on long-press.
 */
@Composable
fun HeroPanel(
    game: GameEntity?,
    onPlay: () -> Unit,
    onOptions: () -> Unit,
    compact: Boolean,
    mediaCovers: Boolean,
    modifier: Modifier = Modifier
) {
    // Animate on the game id, not the entity: AnimatedContent keeps maps keyed by every target
    // state it has seen, so entity targets leaked one GameEntity per update/visited game.
    val latest by rememberUpdatedState(game)
    AnimatedContent(
        targetState = game?.gameId,
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220))) togetherWith fadeOut(tween(120))
        },
        label = "hero",
        modifier = modifier
    ) { id ->
        // The selected game shows live data; the one fading out keeps what it last showed.
        val last = remember { arrayOfNulls<GameEntity>(1) }
        val live = latest?.takeIf { it.gameId == id }
        val current = live ?: last[0] ?: return@AnimatedContent
        SideEffect { if (live != null) last[0] = live }
        if (compact) CompactHero(current, mediaCovers, onPlay, onOptions)
        else FullHero(current, mediaCovers, onPlay, onOptions)
    }
}

/** Tablets and TVs: the cover fills the panel, details underneath. */
@Composable
private fun FullHero(game: GameEntity, media: Boolean, onPlay: () -> Unit, onOptions: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = maxWidth
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Cover(
                game, media, onPlay, onOptions,
                maxWidth = maxW,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.height(18.dp))
            Details(game, centered = true, descriptionLines = 3)
        }
    }
}

/** Phones in landscape: details on the left, the cover as tall as the panel on the right. */
@Composable
private fun CompactHero(game: GameEntity, media: Boolean, onPlay: () -> Unit, onOptions: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 18.dp)) {
                Details(game, centered = false, descriptionLines = 5)
            }
            Cover(game, media, onPlay, onOptions, maxWidth = maxW * 0.62f, modifier = Modifier.heightIn(max = maxH))
        }
    }
}

/** Width / height of each cover we have already shown, so the box doesn't jump on revisits. */
private val coverRatios = LruCache<String, Float>(256)
private const val DEFAULT_RATIO = 0.72f

/**
 * Box art in its own shape (portrait for most consoles, landscape for e.g. SNES/N64 PAL boxes),
 * as tall as the space allows.
 */
@Composable
private fun Cover(
    game: GameEntity,
    media: Boolean,
    onPlay: () -> Unit,
    onOptions: () -> Unit,
    maxWidth: Dp,
    modifier: Modifier = Modifier
) {
    val mediaStyle = if (media) mediaStyleFor(Platform.fromTag(game.platformTag)) else null
    if (mediaStyle != null) {
        FloatingMedia(game, mediaStyle, onPlay, onOptions, maxWidth, modifier)
        return
    }
    val shape = RoundedCornerShape(14.dp)
    val accent = LocalAccent.current
    val path = game.backgroundImagePath
    var ratio by remember(path) { mutableFloatStateOf(path?.let(coverRatios::get) ?: DEFAULT_RATIO) }
    val play by rememberUpdatedState(onPlay)
    val options by rememberUpdatedState(onOptions)

    Box(
        modifier = modifier
            .widthIn(max = maxWidth)
            .aspectRatio(ratio, matchHeightConstraintsFirst = true)
            .shadow(28.dp, shape, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(GlyphSurface)
            .border(1.dp, GlassBorder, shape)
            .pointerInput(game.gameId) {
                detectTapGestures(onTap = { play() }, onLongPress = { options() })
            },
        contentAlignment = Alignment.Center
    ) {
        if (path != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(File(path)).crossfade(200).build(),
                contentDescription = "Cover art for ${game.displayTitle}",
                contentScale = ContentScale.Crop,
                onSuccess = { success ->
                    val d = success.result.drawable
                    if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                        val r = (d.intrinsicWidth.toFloat() / d.intrinsicHeight).coerceIn(0.55f, 1.6f)
                        coverRatios.put(path, r)
                        ratio = r
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CoverPlaceholder(game)
        }
    }
}

/** Generated "box" for games without art: platform label and title on an accent gradient. */
@Composable
private fun CoverPlaceholder(game: GameEntity) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), GlyphSurface))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(18.dp)) {
            Text(
                Platform.fromTag(game.platformTag)?.shortLabel ?: game.platformTag.uppercase(),
                style = PlatformLabel.copy(color = GlyphWhiteMedium)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                game.displayTitle,
                style = GlyphTypography.headlineSmall.copy(color = GlyphWhiteHigh, fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (game.scrapeStatus == ScrapeStatus.PENDING) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Finding art…",
                    style = GameMetadata.copy(color = GlyphWhiteLow, fontSize = 11.sp, letterSpacing = 0.5.sp),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(game: GameEntity, centered: Boolean, descriptionLines: Int) {
    val platform = Platform.fromTag(game.platformTag)
    val arrangement = if (centered) Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(6.dp)
    val align = if (centered) TextAlign.Center else TextAlign.Start
    FlowRow(horizontalArrangement = arrangement, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // On phones the list already shows the system under the title, so skip the chip there.
        if (centered) Chip(platform?.displayName ?: game.platformTag.uppercase())
        game.releaseDate?.take(4)?.let { Chip(it) }
        game.developer?.let { Chip(it) }
        game.genre?.let { Chip(it) }
        game.rating?.let { RatingChip(it) }
    }
    game.description?.takeIf { it.isNotBlank() }?.let { text ->
        Spacer(Modifier.height(10.dp))
        Text(
            text,
            style = GlyphTypography.bodySmall.copy(color = GlyphWhiteMedium, lineHeight = 17.sp),
            textAlign = align,
            maxLines = descriptionLines,
            overflow = TextOverflow.Ellipsis
        )
    }
    // Phones show play count in the list row instead, so the panel stays clean when a game has
    // no metadata (the free cover source only provides art).
    if (centered) {
        Spacer(Modifier.height(8.dp))
        Text(
            playStats(game),
            style = GameMetadata.copy(color = GlyphWhiteLow, fontSize = 11.sp, letterSpacing = 0.5.sp),
            textAlign = align
        )
    }
}

@Composable
private fun Chip(text: String) {
    val shape = RoundedCornerShape(50)
    Text(
        text.uppercase(),
        style = PlatformLabel.copy(color = GlyphWhiteHigh, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(shape)
            .background(GlassFill, shape)
            .border(1.dp, GlassBorder, shape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun RatingChip(rating: Float) {
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(GlassFill, shape)
            .border(1.dp, GlassBorder, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(Icons.Default.Star, contentDescription = null, tint = GlyphStar, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            "%.1f".format(rating.coerceIn(0f, 5f)),
            style = PlatformLabel.copy(color = GlyphWhiteHigh, fontSize = 10.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

private fun playStats(game: GameEntity): String {
    val last = game.lastPlayed
    return when {
        game.playCount == 0 || last == null -> "Never played"
        else -> {
            val times = if (game.playCount == 1) "Played once" else "Played ${game.playCount} times"
            val ago = DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            "$times · $ago"
        }
    }
}
