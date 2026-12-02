package com.glyph.launcher

import com.glyph.launcher.data.update.AppVersion
import com.glyph.launcher.data.update.GitHubAsset
import com.glyph.launcher.data.update.GitHubRelease
import com.glyph.launcher.data.update.ReleasePicker
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasePickerTest {

    private fun version(text: String) = AppVersion.parse(text)!!

    private fun release(tag: String, vararg assets: String, draft: Boolean = false, prerelease: Boolean = false) = GitHubRelease(
        tagName = tag,
        htmlUrl = "https://github.com/Supermedo/RomVeil/releases/tag/$tag",
        draft = draft,
        prerelease = prerelease,
        assets = assets.map { GitHubAsset(it, 9_000_000, "https://github.com/Supermedo/RomVeil/releases/download/$tag/$it") }
    )

    @Test
    fun `versions compare by number, not by text`() {
        assertTrue(version("1.0.10") > version("1.0.9"))
        assertTrue(version("v1.1") > version("1.0.6"))
        assertTrue(version("2.0") > version("1.9.9"))
        assertEquals(0, version("1.1").compareTo(version("1.1.0")))
        assertEquals(0, version("v1.0.6-beta2").compareTo(version("1.0.6")))
    }

    @Test
    fun `text without a number is not a version`() {
        assertNull(AppVersion.parse("latest"))
        assertNull(AppVersion.parse(""))
    }

    @Test
    fun `a newer tag is offered`() {
        val update = ReleasePicker.updateFrom(release("v1.0.7", "RomVeil-v1.0.7.apk"), "1.0.6")
        assertNotNull(update)
        assertEquals("1.0.7", update!!.version)
        assertEquals("RomVeil-v1.0.7.apk", update.asset?.name)
    }

    @Test
    fun `the same or an older tag is not offered`() {
        assertNull(ReleasePicker.updateFrom(release("v1.0.6", "RomVeil.apk"), "1.0.6"))
        assertNull(ReleasePicker.updateFrom(release("v1.0.0", "RomVeil-v1.0.0.zip"), "1.0.6"))
    }

    @Test
    fun `drafts and pre-releases are not offered`() {
        assertNull(ReleasePicker.updateFrom(release("v2.0.0", "RomVeil.apk", draft = true), "1.0.6"))
        assertNull(ReleasePicker.updateFrom(release("v2.0.0", "RomVeil.apk", prerelease = true), "1.0.6"))
    }

    @Test
    fun `an apk is preferred over a zip, a zip over nothing`() {
        assertEquals("b.apk", ReleasePicker.updateFrom(release("v2.0", "a.zip", "b.apk", "notes.txt"), "1.0")!!.asset?.name)
        assertEquals("a.zip", ReleasePicker.updateFrom(release("v2.0", "notes.txt", "a.zip"), "1.0")!!.asset?.name)
        assertNull(ReleasePicker.updateFrom(release("v2.0", "notes.txt"), "1.0")!!.asset)
    }

    @Test
    fun `only https downloads are used`() {
        val assets = listOf(GitHubAsset("RomVeil.apk", 1, "http://example.com/RomVeil.apk"))
        assertNull(ReleasePicker.installableAsset(assets))
    }

    @Test
    fun `release notes lose their markdown marks`() {
        val notes = ReleasePicker.plainNotes("## What's new\r\n\r\n- **Updater** added\n* See [the guide](https://example.com)\n\n\n\nThanks!")
        assertEquals("What's new\n\n• Updater added\n• See the guide\n\nThanks!", notes)
    }

    @Test
    fun `github's json is read, unknown fields ignored`() {
        val json = Json { ignoreUnknownKeys = true }
        val body = """
            {"url":"https://api.github.com/repos/Supermedo/RomVeil/releases/1","html_url":"https://github.com/Supermedo/RomVeil/releases/tag/v1.0.0",
             "tag_name":"v1.0.0","name":"RomVeil v1.0.0 - Initial Release","draft":false,"prerelease":false,"body":"Welcome",
             "assets":[{"name":"RomVeil-v1.0.0.zip","size":9011006,"content_type":"application/x-zip-compressed",
                        "browser_download_url":"https://github.com/Supermedo/RomVeil/releases/download/v1.0.0/RomVeil-v1.0.0.zip"}]}
        """.trimIndent()
        val release = json.decodeFromString<GitHubRelease>(body)
        assertEquals("v1.0.0", release.tagName)
        val update = ReleasePicker.updateFrom(release, "0.9")
        assertEquals("RomVeil-v1.0.0.zip", update!!.asset?.name)
        assertEquals(9011006L, update.asset?.size)
    }
}
