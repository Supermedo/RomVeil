package com.glyph.launcher.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The parts of a GitHub release (api.github.com/repos/…/releases/latest) the updater uses. */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList()
)

@Serializable
data class GitHubAsset(
    val name: String = "",
    val size: Long = 0,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

/** A release that is newer than the installed app. */
data class AvailableUpdate(
    /** Version without the leading "v", e.g. "1.0.7". */
    val version: String,
    val title: String,
    /** Release notes as plain text (markdown marks removed). */
    val notes: String,
    /** The release page, for when there is nothing the app can install itself. */
    val pageUrl: String,
    /** The APK, or a zip with the APK inside; null when the release has neither. */
    val asset: GitHubAsset?
)

/**
 * A dotted version such as "1.0.7" or "v2.1". Anything after the numbers ("-beta", "+3") is
 * ignored, and missing parts count as 0, so "1.1" equals "1.1.0".
 */
class AppVersion private constructor(private val parts: List<Int>) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val diff = parts.getOrElse(i) { 0 }.compareTo(other.parts.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    override fun toString(): String = parts.joinToString(".")

    companion object {
        private val NUMBERS = Regex("""\d+(?:\.\d+)*""")

        /** Null when [text] has no version number in it at all. */
        fun parse(text: String): AppVersion? {
            val match = NUMBERS.find(text) ?: return null
            val parts = match.value.split('.').map { it.toIntOrNull() ?: return null }
            return AppVersion(parts)
        }
    }
}

object ReleasePicker {

    /**
     * The update [release] offers to an app at [installedVersion], or null when it is not newer
     * (or is a draft / pre-release, or its tag is not a version).
     */
    fun updateFrom(release: GitHubRelease, installedVersion: String): AvailableUpdate? {
        if (release.draft || release.prerelease) return null
        val offered = AppVersion.parse(release.tagName) ?: return null
        val installed = AppVersion.parse(installedVersion) ?: return null
        if (offered <= installed) return null
        return AvailableUpdate(
            version = offered.toString(),
            title = release.name?.takeIf { it.isNotBlank() } ?: "RomVeil $offered",
            notes = plainNotes(release.body.orEmpty()),
            pageUrl = release.htmlUrl,
            asset = installableAsset(release.assets)
        )
    }

    /** Prefer an APK; otherwise a zip (the APK is unpacked from it after the download). */
    fun installableAsset(assets: List<GitHubAsset>): GitHubAsset? {
        val usable = assets.filter { it.downloadUrl.startsWith("https://") }
        return usable.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: usable.firstOrNull { it.name.endsWith(".zip", ignoreCase = true) }
    }

    /** Release notes are markdown; strip the marks that would show up as stray symbols. */
    fun plainNotes(markdown: String): String = markdown
        .replace("\r\n", "\n")
        .lines()
        .joinToString("\n") { line ->
            line.trimEnd()
                .replace(Regex("""^\s*#{1,6}\s*"""), "")            // headings
                .replace(Regex("""^(\s*)[-*+]\s+"""), "$1• ")        // bullets
                .replace(Regex("""!\[[^\]]*]\([^)]*\)"""), "")       // images
                .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")    // links keep their text
                .replace(Regex("""(\*\*|__|`)"""), "")               // bold, code
        }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}
