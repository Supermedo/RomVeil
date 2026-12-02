package com.glyph.launcher

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.ui.main.components.BackgroundLayer
import com.glyph.launcher.ui.main.components.GameList
import com.glyph.launcher.ui.main.components.HeroPanel
import com.glyph.launcher.ui.theme.GlyphTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Draws the library screen with each kind of disc / cartridge so the media covers can be
 * checked without a device. Skipped unless asked for:
 *
 *   ./gradlew testDebugUnitTest --tests '*MediaCoverScreenshots*' -Pscreenshots=<output folder>
 *
 * The cover art is generated (a fake box with a "logo" at the top), so what to look at is the
 * shape, size and label crop, not the art itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class MediaCoverScreenshots {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var outDir: File
    private lateinit var artDir: File
    private lateinit var loader: ImageLoader

    @Before
    fun setUp() {
        val out = System.getProperty("romveil.screenshots")
        assumeTrue("Screenshot renders are off; pass -Pscreenshots=<folder>", !out.isNullOrBlank())
        outDir = File(out!!).apply { mkdirs() }
        artDir = File(outDir, "art").apply { mkdirs() }
        val context = ApplicationProvider.getApplicationContext<Application>()
        loader = ImageLoader.Builder(context).dispatcher(Dispatchers.Unconfined).allowHardware(false)
            // Big enough to hold every fake cover at once, so none is evicted before its shot.
            .memoryCache { coil.memory.MemoryCache.Builder(context).maxSizeBytes(512 * 1024 * 1024).build() }
            .build()
        Coil.setImageLoader(loader)
    }

    private data class Shot(val name: String, val game: GameEntity)

    private var nextId = 1L

    private fun game(title: String, tag: String, art: Pair<Int, Int>?, portrait: Boolean = true): GameEntity {
        val id = nextId++
        val path = art?.let { (top, bottom) -> fakeBoxArt("art_$id", title, top, bottom, portrait) }
        return GameEntity(
            gameId = id,
            fileUri = "file:///roms/$tag/$id",
            filename = "$title.rom",
            displayTitle = title,
            platformTag = tag,
            releaseDate = "1996",
            developer = "Studio",
            genre = "Action",
            backgroundImagePath = path,
            playCount = 3,
            lastPlayed = System.currentTimeMillis() - 86_400_000L
        )
    }

    /** A fake box: two-colour gradient, a big bold "logo" across the top, a shape in the middle. */
    private fun fakeBoxArt(name: String, title: String, top: Int, bottom: Int, portrait: Boolean): String {
        val w = if (portrait) 600 else 840
        val h = if (portrait) 840 else 600
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val figure = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFD34D.toInt() }
        c.drawCircle(w * 0.5f, h * 0.62f, w * 0.22f, figure)
        figure.color = 0xFF1B1B2A.toInt()
        c.drawCircle(w * 0.44f, h * 0.58f, w * 0.03f, figure)
        c.drawCircle(w * 0.56f, h * 0.58f, w * 0.03f, figure)
        val logo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = w * 0.11f
            textAlign = Paint.Align.CENTER
            setShadowLayer(8f, 0f, 4f, 0xAA000000.toInt())
        }
        val words = title.uppercase().split(" ")
        val half = (words.size + 1) / 2
        c.drawText(words.take(half).joinToString(" "), w / 2f, h * 0.13f, logo)
        if (words.size > 1) c.drawText(words.drop(half).joinToString(" "), w / 2f, h * 0.13f + logo.textSize * 1.1f, logo)
        val band = Paint().apply { color = 0xCC000000.toInt() }
        c.drawRect(0f, h * 0.92f, w.toFloat(), h.toFloat(), band)
        val file = File(artDir, "$name.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Put it in Coil's memory cache now: a memory hit is shown at once, without the
        // cross-fade (which runs on a clock the test doesn't drive).
        kotlinx.coroutines.runBlocking {
            loader.execute(
                coil.request.ImageRequest.Builder(ApplicationProvider.getApplicationContext())
                    .data(file).size(coil.size.Size.ORIGINAL).build()
            )
        }
        return file.absolutePath
    }

    @Test
    @Config(qualifiers = "w914dp-h411dp-land-420dpi")
    fun phone() = render(
        "phone",
        compact = true,
        shots = listOf(
            Shot("cart_nes", game("Castle Climber", "nes", 0xFFEA580C.toInt() to 0xFF3A1505.toInt())),
            Shot("cart_snes", game("Super Star Quest", "snes", 0xFFDC2626.toInt() to 0xFF3B0A0A.toInt(), portrait = false)),
            Shot("cart_n64", game("Kart Rally 64", "n64", 0xFF059669.toInt() to 0xFF042F24.toInt())),
            Shot("cart_genesis", game("Hyper Hedgehog", "genesis", 0xFF2563EB.toInt() to 0xFF0A1A40.toInt())),
            Shot("cart_sms", game("Alex Adventure", "mastersystem", 0xFFF59E0B.toInt() to 0xFF3A2505.toInt())),
            Shot("cart_neogeo", game("Metal Squad", "neogeo", 0xFF64748B.toInt() to 0xFF0F172A.toInt())),
            Shot("cart_gb", game("Block Drop", "gb", 0xFF65A30D.toInt() to 0xFF1A2E05.toInt())),
            Shot("cart_gba", game("Monster Trainer Emerald", "gba", 0xFF0D9488.toInt() to 0xFF042F2B.toInt())),
            Shot("cart_gamegear", game("Ninja Shadow", "gamegear", 0xFF7C3AED.toInt() to 0xFF1E0B3A.toInt())),
            Shot("cart_ngp", game("Pocket Fighter", "ngp", 0xFFE11D48.toInt() to 0xFF3B0712.toInt())),
            Shot("card_nds", game("Plumber Bros DS", "nds", 0xFFDB2777.toInt() to 0xFF3B0A21.toInt())),
            Shot("card_3ds", game("Sky Kingdom 3D", "3ds", 0xFF0EA5E9.toInt() to 0xFF082F49.toInt())),
            Shot("card_switch", game("Island Life", "switch", 0xFF22C55E.toInt() to 0xFF052E16.toInt())),
            Shot("card_pce", game("Bonk Head", "pcengine", 0xFFF97316.toInt() to 0xFF431407.toInt())),
            Shot("cart_no_art", game("The Legend of the Lost Crystal Kingdom", "n64", null)),
            Shot("disc_ps1", game("Midnight Racer", "psx", 0xFF1E3A8A.toInt() to 0xFF0B1026.toInt())),
        )
    )

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tablet() = render(
        "tablet",
        compact = false,
        shots = listOf(
            Shot("disc_ps1", game("Midnight Racer", "psx", 0xFF1E3A8A.toInt() to 0xFF0B1026.toInt())),
            Shot("cart_snes", game("Super Star Quest", "snes", 0xFFDC2626.toInt() to 0xFF3B0A0A.toInt(), portrait = false)),
            Shot("cart_gba", game("Monster Trainer Emerald", "gba", 0xFF0D9488.toInt() to 0xFF042F2B.toInt()))
        )
    )

    private fun render(prefix: String, compact: Boolean, shots: List<Shot>) {
        val games = shots.map { it.game }
        var selected by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GlyphTheme {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF1A1626), Color(0xFF07060B))))
                ) {
                    BackgroundLayer(imagePath = games[selected].backgroundImagePath, accent = Color(0xFF9B8CFF))
                    Column(Modifier.fillMaxSize()) {
                        Spacer(Modifier.height(if (compact) 56.dp else 72.dp)) // top bar
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            GameList(
                                games = games,
                                selectedIndex = selected,
                                onSelectIndex = {},
                                onConfirm = {},
                                onRomOptions = {},
                                emptyTitle = "",
                                emptyHint = "",
                                modifier = Modifier.weight(if (compact) 0.52f else 0.56f).fillMaxHeight()
                            )
                            HeroPanel(
                                game = games[selected],
                                compact = compact,
                                mediaCovers = true,
                                onPlay = {},
                                onOptions = {},
                                modifier = Modifier
                                    .weight(if (compact) 0.48f else 0.44f)
                                    .fillMaxHeight()
                                    .padding(end = 28.dp, bottom = 12.dp, top = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(if (compact) 40.dp else 52.dp)) // bottom bar
                    }
                }
            }
        }
        shots.forEachIndexed { index, shot ->
            selected = index
            settle()
            val view = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            // Hardware-rendered copy (see robolectric.pixelCopyRenderMode in build.gradle), so
            // layers, blend modes and the list fade draw like on a device.
            var copied = false
            PixelCopy.request(compose.activity.window, image, { copied = it == PixelCopy.SUCCESS }, Handler(Looper.getMainLooper()))
            ShadowLooper.idleMainLooper()
            check(copied) { "PixelCopy failed for ${shot.name}" }
            File(outDir, "${prefix}_${index.toString().padStart(2, '0')}_${shot.name}.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    /** Let the list scroll, the hero cross-fade and the art load. */
    private fun settle() {
        repeat(30) {
            compose.mainClock.advanceTimeBy(100)
            // Coil's cross-fade runs on the system clock, which Robolectric only moves when told to.
            ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS)
            Thread.sleep(60)
        }
    }
}
