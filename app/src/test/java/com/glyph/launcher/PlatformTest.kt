package com.glyph.launcher

import com.glyph.launcher.domain.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformTest {

    @Test
    fun `common folder names map to the right system`() {
        assertEquals(Platform.SNES, Platform.fromFolderName("Super Nintendo"))
        assertEquals(Platform.N64, Platform.fromFolderName("Nintendo 64"))
        assertEquals(Platform.GBC, Platform.fromFolderName("Game Boy Color"))
        assertEquals(Platform.GBA, Platform.fromFolderName("Game Boy Advance"))
        assertEquals(Platform.PSX, Platform.fromFolderName("PS1"))
        assertEquals(Platform.PS2, Platform.fromFolderName("PlayStation 2"))
        assertEquals(Platform.GENESIS, Platform.fromFolderName("megadrive"))
    }

    @Test
    fun `longest partial alias wins`() {
        // Contains both "nes" and "snes": must be SNES.
        assertEquals(Platform.SNES, Platform.fromFolderName("snes roms"))
        // Contains "playstation" and "playstation2": must be PS2.
        assertEquals(Platform.PS2, Platform.fromFolderName("PlayStation2 Games"))
        assertEquals(Platform.GENESIS, Platform.fromFolderName("Sega Genesis (USA)"))
    }

    @Test
    fun `nintendo 64 folders are not detected as NES`() {
        assertEquals(Platform.N64, Platform.fromFolderName("nintendo64 roms"))
    }

    @Test
    fun `unrelated folders are not guessed`() {
        assertNull(Platform.fromFolderName("Downloads"))
        assertNull(Platform.fromFolderName(""))
    }

    @Test
    fun `tags are unique and round-trip`() {
        val tags = Platform.entries.map { it.tag }
        assertEquals(tags.size, tags.toSet().size)
        Platform.entries.forEach { assertEquals(it, Platform.fromTag(it.tag)) }
    }

    @Test
    fun `extension lookup is case insensitive`() {
        assertTrue(Platform.SNES in Platform.fromExtension(".SFC"))
        assertTrue(Platform.fromExtension(".unknown").isEmpty())
    }
}
