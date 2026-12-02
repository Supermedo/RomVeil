package com.glyph.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val GlyphDarkColorScheme = darkColorScheme(
    primary = GlyphBrand,
    onPrimary = GlyphBlack,
    primaryContainer = GlyphSurfaceRaised,
    onPrimaryContainer = GlyphWhiteHigh,
    secondary = GlyphAccent,
    onSecondary = GlyphBlack,
    tertiary = GlyphDimmed,
    background = GlyphBlack,
    onBackground = GlyphWhiteHigh,
    surface = GlyphDarkSurface,
    onSurface = GlyphWhiteHigh,
    surfaceVariant = GlyphSurface,
    onSurfaceVariant = GlyphWhiteMedium,
    surfaceContainerHigh = GlyphSurface,
    surfaceContainerHighest = GlyphSurfaceRaised,
    outline = GlyphWhiteLow,
    outlineVariant = GlyphWhiteDisabled,
    error = GlyphDanger,
)

/**
 * App theme. Edge-to-edge and system-bar hiding are set up in MainActivity, so the theme
 * no longer touches the deprecated window bar colours.
 */
@Composable
fun GlyphTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GlyphDarkColorScheme,
        typography = GlyphTypography
    ) {
        CompositionLocalProvider(LocalAccent provides GlyphBrand, content = content)
    }
}
