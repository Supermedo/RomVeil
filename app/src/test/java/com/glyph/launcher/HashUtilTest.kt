package com.glyph.launcher

import com.glyph.launcher.util.HashUtil
import org.junit.Assert.assertEquals
import org.junit.Test

class HashUtilTest {

    @Test
    fun `underscores and tags are removed`() {
        assertEquals("Super Mario World", HashUtil.cleanFilename("Super_Mario_World_(USA)_[!].sfc"))
    }

    @Test
    fun `hyphenated names keep their hyphen`() {
        assertEquals("Spider-Man", HashUtil.cleanFilename("Spider-Man (USA).gba"))
        assertEquals("F-Zero", HashUtil.cleanFilename("F-Zero (Japan).sfc"))
    }

    @Test
    fun `scene style dots become spaces`() {
        assertEquals("Super Mario World", HashUtil.cleanFilename("Super.Mario.World.sfc"))
    }

    @Test
    fun `disc number is kept in the display title`() {
        assertEquals("Final Fantasy VII · Disc 2", HashUtil.displayTitle("Final Fantasy VII (USA) (Disc 2).cue"))
        assertEquals("Metal Gear Solid · Disc 1", HashUtil.displayTitle("Metal Gear Solid (USA) (Disc 1 of 2).chd"))
        assertEquals("Super Mario World", HashUtil.displayTitle("Super Mario World (USA).sfc"))
    }

    @Test
    fun `scraped titles get the disc label once`() {
        assertEquals("Final Fantasy VII · Disc 1", HashUtil.withDisc("Final Fantasy VII", "FF7 (Disc 1).cue"))
        assertEquals("Final Fantasy VII Disc 1", HashUtil.withDisc("Final Fantasy VII Disc 1", "FF7 (Disc 1).cue"))
    }

    @Test
    fun `spaced dash separator is dropped`() {
        assertEquals("Castlevania Symphony of the Night", HashUtil.cleanFilename("Castlevania - Symphony of the Night (USA).cue"))
    }

    @Test
    fun `crc32 of a stream`() {
        // Well-known CRC32 of the ASCII string "123456789".
        assertEquals("cbf43926", HashUtil.computeCrc32("123456789".byteInputStream()))
    }
}
