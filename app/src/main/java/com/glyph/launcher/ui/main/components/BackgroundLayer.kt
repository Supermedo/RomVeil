package com.glyph.launcher.ui.main.components

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import coil.transform.Transformation
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphBrand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Full-screen backdrop: the selected game's art, heavily blurred, under gradient scrims
 * so the list (left) and the bottom bar stay readable. A soft glow in the accent colour
 * ties the backdrop to the cover. Cross-fades when the selection changes.
 *
 * The blur is done once per cover on a thumbnail ([BackdropBlur]) and the result is stretched
 * over the screen. Blurring the full-size picture on the GPU instead meant a full-screen blur
 * on every frame (the floating cover keeps the screen animating), which is what made 4K TV
 * boxes stutter; it also needed Android 12, so older devices had no blur at all.
 */
@Composable
fun BackgroundLayer(
    imagePath: String?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    // Follow the selection only once it rests: holding a direction scrolls past many games a
    // second, and each one would start its own load and cross-fade.
    val settledPath = rememberSettled(imagePath, BACKDROP_SETTLE_MS)
    Box(modifier = modifier.fillMaxSize().background(GlyphBlack)) {
        Crossfade(targetState = settledPath, animationSpec = tween(450), label = "bg_crossfade") { path ->
            if (path != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(File(path))
                        .size(BACKDROP_PX)
                        .transformations(BackdropBlur)
                        .crossfade(false)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.85f)
                )
            }
        }

        // Accent glow from the top-right corner.
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(Float.POSITIVE_INFINITY, 0f),
                    radius = 1400f
                )
            )
        )
        // Left-to-right scrim: dark behind the list, lighter behind the cover.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.82f),
                    0.55f to Color.Black.copy(alpha = 0.45f),
                    1f to Color.Black.copy(alpha = 0.25f)
                )
            )
        )
        // Bottom scrim for the hint bar.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.7f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))
            )
        )
    }
}

/** Longest edge of the thumbnail the backdrop is made from. */
private const val BACKDROP_PX = 256
private const val BACKDROP_SETTLE_MS = 140L
private const val ACCENT_SETTLE_MS = 220L

/**
 * [value] once it has stayed the same for [delayMillis]; until then, the previous settled value.
 * For expensive reactions to the selection (loading art, animating colours) that should wait
 * for the user to stop scrolling.
 */
@Composable
fun <T> rememberSettled(value: T, delayMillis: Long): T {
    var settled by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != settled) {
            delay(delayMillis)
            settled = value
        }
    }
    return settled
}

/**
 * Blurs a (small) bitmap in software: three box-blur passes, which is very close to a Gaussian.
 * The radius follows the bitmap's size, so the look is the same whatever size Coil decoded.
 */
internal object BackdropBlur : Transformation {
    override val cacheKey: String = "backdrop-blur-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 2 || h < 2) return input
        val radius = (maxOf(w, h) * 0.022f).roundToInt().coerceIn(2, 24)
        val pixels = IntArray(w * h)
        val scratch = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(3) {
            for (y in 0 until h) blurLine(pixels, scratch, start = y * w, step = 1, count = w, radius = radius)
            for (x in 0 until w) blurLine(scratch, pixels, start = x, step = w, count = h, radius = radius)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(pixels, 0, w, 0, 0, w, h) }
    }

    /** Box-blurs one row or column (a running average; edges repeat the border pixel). */
    private fun blurLine(src: IntArray, dst: IntArray, start: Int, step: Int, count: Int, radius: Int) {
        val window = 2 * radius + 1
        val last = count - 1
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (i in -radius..radius) {
            val p = src[start + step * i.coerceIn(0, last)]
            a += p ushr 24; r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
        }
        for (i in 0 until count) {
            dst[start + step * i] = ((a / window) shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
            val leaving = src[start + step * (i - radius).coerceIn(0, last)]
            val entering = src[start + step * (i + radius + 1).coerceIn(0, last)]
            a += (entering ushr 24) - (leaving ushr 24)
            r += ((entering shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
            g += ((entering shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
            b += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

/**
 * Accent colour taken from a cover image (vibrant swatch, lifted so it reads on black).
 * Results are cached, and the colour only changes once the selection rests, so covers the
 * user scrolls past are neither analysed nor animated to.
 */
@Composable
fun rememberCoverAccent(imagePath: String?, enabled: Boolean): Color {
    val context = LocalContext.current
    var target by remember { mutableStateOf(GlyphBrand) }
    LaunchedEffect(imagePath, enabled) {
        if (!enabled) {
            target = GlyphBrand
            return@LaunchedEffect
        }
        // While the accent animates, everything tinted with it is redrawn every frame, so
        // only start once the selection rests instead of on every game scrolled past.
        delay(ACCENT_SETTLE_MS)
        if (imagePath == null) {
            target = GlyphBrand
            return@LaunchedEffect
        }
        AccentCache.get(imagePath)?.let { target = Color(it); return@LaunchedEffect }
        val argb = withContext(Dispatchers.Default) { extractAccent(context, imagePath) }
        if (argb != null) AccentCache.put(imagePath, argb)
        target = argb?.let { Color(it) } ?: GlyphBrand
    }
    return animateColorAsState(target, tween(600), label = "accent").value
}

private object AccentCache : LruCache<String, Int>(128)

private suspend fun extractAccent(context: Context, path: String): Int? = runCatching {
    val request = ImageRequest.Builder(context).data(File(path)).size(96).allowHardware(false).build()
    val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable ?: return null
    val palette = Palette.from(drawable.toBitmap()).generate()
    val swatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch ?: return null
    val hsl = swatch.hsl.copyOf()
    hsl[1] = hsl[1].coerceIn(0.40f, 0.85f)   // avoid grey or neon
    hsl[2] = hsl[2].coerceIn(0.60f, 0.75f)   // light enough for dark backgrounds
    ColorUtils.HSLToColor(hsl)
}.getOrNull()
