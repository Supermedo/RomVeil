package com.glyph.launcher

import com.glyph.launcher.data.scraper.TitleMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleMatcherTest {

    @Test
    fun `trailing article and tags are normalised away`() {
        assertEquals(
            TitleMatcher.normalize("The Legend of Zelda: A Link to the Past"),
            TitleMatcher.normalize("Legend of Zelda, The - A Link to the Past (USA)")
        )
        assertEquals(1f, TitleMatcher.score("Legend of Zelda, The - A Link to the Past (USA)", "The Legend of Zelda: A Link to the Past"))
    }

    @Test
    fun `roman numerals match digits`() {
        assertEquals(1f, TitleMatcher.score("Final Fantasy VII (Disc 1)", "Final Fantasy 7"))
    }

    @Test
    fun `ampersand matches and`() {
        assertEquals(1f, TitleMatcher.score("Ratchet & Clank", "Ratchet and Clank"))
    }

    @Test
    fun `short names only match exactly`() {
        assertEquals(0f, TitleMatcher.score("Doom", "Boom"))
        assertEquals(1f, TitleMatcher.score("Doom (USA)", "DOOM"))
    }

    @Test
    fun `best picks the exact title over sequels`() {
        val candidates = listOf("Sonic the Hedgehog 2", "Sonic the Hedgehog", "Sonic 3D Blast")
        assertEquals("Sonic the Hedgehog", TitleMatcher.best("Sonic The Hedgehog (USA, Europe)", candidates, 0.6f) { it })
    }

    @Test
    fun `best returns null below the threshold`() {
        assertNull(TitleMatcher.best("Chrono Trigger", listOf("Mario Kart 64", "Tetris"), 0.6f) { it })
    }

    @Test
    fun `close titles score higher than unrelated ones`() {
        assertTrue(TitleMatcher.score("Super Mario World", "Super Mario World 2") > TitleMatcher.score("Super Mario World", "Donkey Kong Country"))
    }
}
