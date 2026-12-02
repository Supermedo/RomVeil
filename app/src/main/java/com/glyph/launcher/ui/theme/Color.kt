package com.glyph.launcher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ── RomVeil Palette ──────────────────────────────────────────────────────────
// A dark palette for high-contrast typography on blurred cover art, with one accent
// colour. The accent follows the selected game's cover art on the main screen
// (see LocalAccent); everywhere else it is the brand violet.

val GlyphBlack = Color(0xFF000000)
val GlyphDarkSurface = Color(0xFF0E0C14)        // dialogs, sheets
val GlyphSurface = Color(0xFF17141F)            // cards, rows
val GlyphSurfaceRaised = Color(0xFF221E2D)      // focused / hovered cards
val GlyphOverlay = Color(0x66000000)            // 40% black over background art

val GlyphWhite = Color(0xFFFFFFFF)
val GlyphWhiteHigh = Color(0xFFF4F2FA)          // primary text
val GlyphWhiteMedium = Color(0xB3FFFFFF)        // 70% — secondary text
val GlyphWhiteLow = Color(0x4DFFFFFF)           // 30% — deselected items
val GlyphWhiteDisabled = Color(0x1AFFFFFF)      // 10% — hairlines, idle chips

/** Glass panels: a faint white fill with a hairline border. */
val GlassFill = Color(0x14FFFFFF)
val GlassBorder = Color(0x1FFFFFFF)

/** Brand accent (matches the launcher icon). */
val GlyphBrand = Color(0xFF9D8CFF)
val GlyphAccent = Color(0xFFC4B8FF)             // lighter accent for text on dark
val GlyphDimmed = Color(0xFF8A8597)             // metadata text
val GlyphDanger = Color(0xFFFF6B7A)
val GlyphSuccess = Color(0xFF5EE6A8)
val GlyphStar = Color(0xFFFFC857)

/** Bright focus ring so controller selection is obvious on TV/gamepad. */
val GlyphFocusRing = GlyphBrand

/** Current accent colour. The main screen provides one taken from the selected cover art. */
val LocalAccent = staticCompositionLocalOf { GlyphBrand }
