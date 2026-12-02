package com.glyph.launcher.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class ScreenScraperResponse(
    @SerialName("response")
    val response: ResponseContent? = null
)

@Serializable
data class ResponseContent(
    @SerialName("jeu")
    val game: ScreenScraperGame? = null
)

@Serializable
data class ScreenScraperGame(
    @SerialName("id")
    val id: String? = null,
    @SerialName("noms")
    val noms: List<ScreenScraperName>? = null,
    @SerialName("medias")
    val medias: List<ScreenScraperMedia>? = null,
    @SerialName("synopsis")
    val synopsis: List<ScreenScraperSynopsis>? = null,
    // The fields below are kept as raw JSON: ScreenScraper's shapes vary between
    // games, and a strict schema would make the whole lookup fail.
    @SerialName("dates")
    val dates: JsonElement? = null,
    @SerialName("developpeur")
    val developer: JsonElement? = null,
    @SerialName("genres")
    val genres: JsonElement? = null,
    @SerialName("note")
    val note: JsonElement? = null
) {
    /** Earliest 4-digit release year across regions. */
    val releaseYear: String?
        get() = (dates as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.text()?.take(4)?.takeIf { y -> y.all(Char::isDigit) } }
            ?.minOrNull()

    val developerName: String?
        get() = (developer as? JsonObject)?.text()

    /** First genre name, preferring English. */
    val genreName: String?
        get() {
            val first = (genres as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
            val names = first["noms"] as? JsonArray ?: return null
            val objects = names.mapNotNull { it as? JsonObject }
            val english = objects.firstOrNull { (it["langue"] as? JsonPrimitive)?.contentOrNull == "en" }
            return (english ?: objects.firstOrNull())?.text()
        }

    /** ScreenScraper rates out of 20; converted to 0–5 stars. */
    val ratingOutOfFive: Float?
        get() = (note as? JsonObject)?.text()?.toFloatOrNull()?.let { (it / 4f).coerceIn(0f, 5f) }

    private fun JsonObject.text(): String? =
        (this["text"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}

@Serializable
data class ScreenScraperName(
    @SerialName("region")
    val region: String? = null,
    @SerialName("text")
    val text: String? = null
)

@Serializable
data class ScreenScraperMedia(
    @SerialName("type")
    val type: String? = null,
    @SerialName("url")
    val url: String? = null,
    @SerialName("region")
    val region: String? = null
)

@Serializable
data class ScreenScraperSynopsis(
    @SerialName("region")
    val region: String? = null,
    /** Synopses are keyed by language ("en", "fr"…), not region. */
    @SerialName("langue")
    val language: String? = null,
    @SerialName("text")
    val text: String? = null
)

// ── Search Response (jeuRecherche.php) ───────────────────────────────────────

@Serializable
data class ScreenScraperSearchResponse(
    @SerialName("response")
    val response: SearchResponseContent? = null
)

@Serializable
data class SearchResponseContent(
    /** Each entry has the same shape as a jeuInfos game. An empty result is `[{}]`. */
    @SerialName("jeux")
    val games: List<ScreenScraperGame>? = null
)
