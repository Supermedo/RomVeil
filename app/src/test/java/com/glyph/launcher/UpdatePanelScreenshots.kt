package com.glyph.launcher

import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.glyph.launcher.data.update.AvailableUpdate
import com.glyph.launcher.data.update.GitHubAsset
import com.glyph.launcher.data.update.UpdateState
import com.glyph.launcher.ui.settings.UpdatePanel
import com.glyph.launcher.ui.theme.GlyphBlack
import com.glyph.launcher.ui.theme.GlyphTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Draws the update card in each of its states. Skipped unless asked for:
 *
 *   ./gradlew testDebugUnitTest --tests '*UpdatePanelScreenshots*' -Pscreenshots=<output folder>
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class UpdatePanelScreenshots {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun states() {
        val out = System.getProperty("romveil.screenshots")
        assumeTrue("Screenshot renders are off; pass -Pscreenshots=<folder>", !out.isNullOrBlank())
        val update = AvailableUpdate(
            version = "1.0.7",
            title = "RomVeil 1.0.7",
            notes = "What's new\n\n• Cartridges drawn after the real ones\n• In-app updates\n• Smoother scrolling on TV boxes",
            pageUrl = "https://github.com/Supermedo/RomVeil/releases/tag/v1.0.7",
            asset = GitHubAsset("RomVeil-v1.0.7.apk", 9_400_000, "https://github.com/Supermedo/RomVeil/releases/download/v1.0.7/RomVeil-v1.0.7.apk")
        )
        val left = listOf(
            UpdateState.Idle,
            UpdateState.UpToDate,
            UpdateState.Available(update),
            UpdateState.Downloading(update, 0.42f)
        )
        val right = listOf(
            UpdateState.Checking,
            UpdateState.Ready(update),
            UpdateState.Installing(update),
            UpdateState.Failed("The download failed. Check the internet connection and try again.", update),
            UpdateState.Available(update.copy(asset = null))
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GlyphTheme {
                Row(Modifier.fillMaxSize().background(GlyphBlack).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (column in listOf(left, right)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            column.forEach { UpdatePanel(it, canInstall = false, onCheck = {}, onDownload = {}, onCancel = {}, onInstall = {}) }
                        }
                    }
                }
            }
        }
        repeat(5) {
            compose.mainClock.advanceTimeBy(100)
            ShadowLooper.idleMainLooper()
        }
        val view = compose.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var copied = false
        PixelCopy.request(compose.activity.window, image, { copied = it == PixelCopy.SUCCESS }, Handler(Looper.getMainLooper()))
        ShadowLooper.idleMainLooper()
        check(copied) { "PixelCopy failed" }
        File(File(out!!).apply { mkdirs() }, "update_panel.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
