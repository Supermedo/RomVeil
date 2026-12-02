package com.glyph.launcher

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.glyph.launcher.ui.GlyphApp
import com.glyph.launcher.ui.theme.GlyphTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Routes hardware key events (gamepad, D-pad, remote) to whichever screen is on top.
 *
 * Screens register a handler with [KeyHandler]; the most recently registered handler gets
 * events first, and disposing a screen removes only its own handler. This replaces the old
 * "last writer wins" listener, which needed timing hacks when navigating between screens.
 */
class KeyEventDispatcher {
    private val handlers = ArrayList<(KeyEvent) -> Boolean>()

    fun push(handler: (KeyEvent) -> Boolean) {
        handlers.add(handler)
    }

    fun remove(handler: (KeyEvent) -> Boolean) {
        handlers.remove(handler)
    }

    fun dispatch(event: KeyEvent): Boolean = handlers.lastOrNull()?.invoke(event) == true
}

val LocalKeyEventDispatcher = staticCompositionLocalOf<KeyEventDispatcher?> { null }

/** Receive hardware key events while this composable is on screen. Return true to consume. */
@Composable
fun KeyHandler(enabled: Boolean = true, onKey: (KeyEvent) -> Boolean) {
    val dispatcher = LocalKeyEventDispatcher.current ?: return
    val current = rememberUpdatedState(onKey)
    DisposableEffect(dispatcher, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val handler: (KeyEvent) -> Boolean = { current.value(it) }
        dispatcher.push(handler)
        onDispose { dispatcher.remove(handler) }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val keyDispatcher = KeyEventDispatcher()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()

        setContent {
            CompositionLocalProvider(LocalKeyEventDispatcher provides keyDispatcher) {
                GlyphTheme {
                    GlyphApp()
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Coming back from an emulator restores the bars; hide them again for the full-screen look.
        if (hasFocus) hideSystemBars()
    }

    // Lint wrongly flags this override as a restricted androidx.core API (a known false positive
    // for ComponentActivity); overriding Activity.dispatchKeyEvent is public, supported API.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        keyDispatcher.dispatch(event) || super.dispatchKeyEvent(event)

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
