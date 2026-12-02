package com.glyph.launcher.data.scraper

import android.content.Context
import android.net.Uri
import android.util.Log
import com.glyph.launcher.BuildConfig
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.data.remote.MobyGamesApi
import com.glyph.launcher.data.remote.RawgApi
import com.glyph.launcher.data.remote.ScreenScraperApi
import com.glyph.launcher.data.remote.TheGamesDbApi
import com.glyph.launcher.data.remote.dto.ScreenScraperGame
import com.glyph.launcher.data.repository.CoverStore
import com.glyph.launcher.data.repository.MameDb
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.util.HashUtil
import com.glyph.launcher.util.PreferencesManager
import com.glyph.launcher.util.ScraperIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** Everything a scrape can find for one game. Any field may be missing. */
data class ScrapedMetadata(
    val title: String? = null,
    val year: String? = null,
    val developer: String? = null,
    val genre: String? = null,
    val description: String? = null,
    val rating: Float? = null,
    val imagePath: String? = null,
    /** True for real box art; false for screenshots (RAWG), which are only a last resort. */
    val imageIsBoxArt: Boolean = false
) {
    val hasAnything: Boolean
        get() = title != null || year != null || description != null || imagePath != null

    /** Keep our own values; fill gaps from [other]. */
    fun fillFrom(other: ScrapedMetadata?): ScrapedMetadata {
        if (other == null) return this
        val takeImage = imagePath == null && other.imagePath != null
        return copy(
            title = title ?: other.title,
            year = year ?: other.year,
            developer = developer ?: other.developer,
            genre = genre ?: other.genre,
            description = description ?: other.description,
            rating = rating ?: other.rating,
            imagePath = if (takeImage) other.imagePath else imagePath,
            imageIsBoxArt = if (takeImage) other.imageIsBoxArt else imageIsBoxArt
        )
    }
}

/**
 * Finds titles, metadata and box art for a ROM across several providers.
 *
 * Order: LibRetro thumbnails (free, no key, real box art) → ScreenScraper → TheGamesDB →
 * MobyGames → RAWG. The user's preferred provider is moved to the front. Providers without
 * credentials are skipped. Once we have box art, later providers are only asked for text
 * metadata, so a lower-quality image (e.g. a RAWG screenshot) never replaces real box art.
 */
@Singleton
class MetadataScraper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val theGamesDbApi: TheGamesDbApi,
    private val rawgApi: RawgApi,
    private val mobyGamesApi: MobyGamesApi,
    private val screenScraperApi: ScreenScraperApi,
    private val coverStore: CoverStore,
    private val preferences: PreferencesManager
) {
    /** ScreenScraper allows one request at a time for most accounts; MobyGames is similar. */
    private val screenScraperGate = Semaphore(1)
    private val mobyGamesGate = Semaphore(1)

    /** Set after a 401/403 so we stop sending bad credentials for the rest of the session. */
    @Volatile private var screenScraperDisabled = false

    /** Call when the user saves new ScreenScraper credentials. */
    fun resetScreenScraper() {
        screenScraperDisabled = false
    }

    private class Job(val game: GameEntity, val platform: Platform) {
        /** Arcade/Neo Geo short names ("kof94") resolved to real titles. */
        val mameTitle: String? =
            if (platform == Platform.ARCADE || platform == Platform.NEOGEO) MameDb.getRealTitle(game.filename) else null
        val cleanName: String = mameTitle ?: HashUtil.cleanFilename(game.filename).ifBlank { game.displayTitle }
        val searchTerms: List<String> = listOfNotNull(
            game.displayTitle,
            cleanName,
            cleanName.split(' ').filter { it.length > 1 }.take(3).joinToString(" ")
        ).map { it.trim() }.filter { it.length >= 2 }.distinct()
    }

    private enum class Source { LIBRETRO, SCREENSCRAPER, THEGAMESDB, MOBYGAMES, RAWG }

    suspend fun scrape(game: GameEntity, platform: Platform): ScrapedMetadata {
        val job = Job(game, platform)
        val keys = Keys(
            tgdb = preferences.theGamesDbApiKey.first().ifBlank { BuildConfig.THEGAMESDB_API_KEY },
            rawg = preferences.rawgApiKey.first().ifBlank { BuildConfig.RAWG_API_KEY },
            moby = preferences.mobyGamesApiKey.first().ifBlank { BuildConfig.MOBYGAMES_API_KEY }
        )

        var result = ScrapedMetadata(title = job.mameTitle)
        var libRetroTitle: String? = null

        for (source in sourceOrder()) {
            val needImage = result.imagePath == null || !result.imageIsBoxArt
            val found = runProvider(source.name) {
                when (source) {
                    Source.LIBRETRO -> if (needImage) libRetro(job)?.also { libRetroTitle = it.title }?.copy(title = null) else null
                    Source.SCREENSCRAPER -> screenScraper(job, needImage)
                    Source.THEGAMESDB -> keys.tgdb.takeIf { it.isNotBlank() }?.let { theGamesDb(job, it, needImage) }
                    Source.MOBYGAMES -> keys.moby.takeIf { it.isNotBlank() }?.let { mobyGames(job, it, needImage) }
                    // RAWG images are screenshots: only use one if nothing else had an image.
                    Source.RAWG -> keys.rawg.takeIf { it.isNotBlank() }?.let { rawg(job, it, result.imagePath == null) }
                }
            }
            result = result.fillFrom(found)
            if (result.imageIsBoxArt && result.year != null && result.description != null) break
        }

        // Prefer a provider's official title; fall back to the LibRetro name we matched.
        return result.copy(title = result.title ?: libRetroTitle)
    }

    private data class Keys(val tgdb: String, val rawg: String, val moby: String)

    private suspend fun sourceOrder(): List<Source> {
        val preferred = when (preferences.defaultScraper.first()) {
            ScraperIds.SCREENSCRAPER -> Source.SCREENSCRAPER
            ScraperIds.THEGAMESDB -> Source.THEGAMESDB
            ScraperIds.MOBYGAMES -> Source.MOBYGAMES
            ScraperIds.RAWG -> Source.RAWG
            else -> null
        }
        val default = listOf(Source.LIBRETRO, Source.SCREENSCRAPER, Source.THEGAMESDB, Source.MOBYGAMES, Source.RAWG)
        return if (preferred == null) default else listOf(preferred) + (default - preferred)
    }

    private suspend fun runProvider(name: String, block: suspend () -> ScrapedMetadata?): ScrapedMetadata? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$name failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }

    // ── LibRetro thumbnails ─────────────────────────────────────────────────

    /**
     * https://thumbnails.libretro.com/{System}/Named_Boxarts/{Game}.png
     * Libretro replaces the characters & * / : ` < > ? \ | " in game names with "_".
     */
    private suspend fun libRetro(job: Job): ScrapedMetadata? {
        val system = job.platform.libRetroName ?: return null
        val base = job.game.filename.substringBeforeLast('.')
        val minimal = HashUtil.stripTags(base)

        // No-Intro moves a leading article behind the main title:
        // "The Legend of Zelda - A Link to the Past" → "Legend of Zelda, The - A Link to the Past".
        val articled = minimal.takeIf { it.startsWith("The ", ignoreCase = true) }?.substring(4)?.let { rest ->
            val dash = rest.indexOf(" - ")
            if (dash >= 0) rest.substring(0, dash) + ", The" + rest.substring(dash) else "$rest, The"
        }
        val tags = TAG_GROUP.findAll(base).joinToString(" ") { it.value } // "(USA)", "(Japan, USA) (En,Ja)"

        val candidates = buildList {
            add(base)                       // No-Intro names match exactly, e.g. "Super Mario World (USA)"
            job.mameTitle?.let { add(it) }
            add(job.game.displayTitle)
            for (name in listOfNotNull(minimal, articled)) {
                add(name)
                if (tags.isNotEmpty()) add("$name $tags")
                REGION_TAGS.forEach { (short, full) -> if (base.contains(short, ignoreCase = true)) add("$name $full") }
                if (!REGION_TAGS.any { base.contains(it.second, ignoreCase = true) }) {
                    add("$name (USA)"); add("$name (World)"); add("$name (Europe)")
                }
            }
            if (minimal.contains(" - ")) add(minimal.replace(" - ", ": "))
            if (minimal.contains("&")) add(minimal.replace("&", "and"))
        }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        val encodedSystem = urlEncode(system)
        for (name in candidates) {
            val sanitized = name.replace(LIBRETRO_ILLEGAL, "_")
            val url = "https://thumbnails.libretro.com/$encodedSystem/Named_Boxarts/${urlEncode(sanitized)}.png"
            val path = coverStore.download(url, job.game.gameId) ?: continue
            Log.d(TAG, "LibRetro box art: '$name'")
            // Show "The Legend of Zelda…", not the archive spelling "Legend of Zelda, The…".
            val title = if (articled != null && name.startsWith(articled)) minimal else HashUtil.stripTags(name)
            return ScrapedMetadata(title = title, imagePath = path, imageIsBoxArt = true)
        }
        return null
    }

    // ── ScreenScraper ───────────────────────────────────────────────────────

    private suspend fun screenScraper(job: Job, needImage: Boolean): ScrapedMetadata? {
        if (screenScraperDisabled) return null
        val devId = preferences.ssDevId.first().ifBlank { BuildConfig.SCREEN_SCRAPER_DEV_ID }
        val devPass = preferences.ssDevPass.first().ifBlank { BuildConfig.SCREEN_SCRAPER_DEV_PASSWORD }
        if (devId.isBlank() || devPass.isBlank()) return null  // ScreenScraper rejects every call without developer credentials
        val user = preferences.ssUser.first().ifBlank { null }
        val pass = preferences.ssPass.first().ifBlank { null }
        val systemId = job.platform.screenScraperId.toString()

        return screenScraperGate.withPermit {
            val uri = Uri.parse(job.game.fileUri)
            val size = HashUtil.getFileSize(context, uri)
            // Hashing is only cheap for cartridge-sized files; disc images are skipped.
            val crc = if (size != null && size <= MAX_HASH_BYTES) HashUtil.computeCrc32(context, uri) else null

            val exact = ssCall {
                screenScraperApi.getGameInfo(
                    devId = devId, devPassword = devPass, softname = SOFTNAME,
                    ssid = user, ssPassword = pass,
                    romName = job.game.filename, systemId = systemId,
                    romSize = size, crc = crc
                ).response?.game
            }
            val game = exact?.takeIf { it.id != null } ?: ssCall {
                val results = screenScraperApi.searchGame(
                    devId = devId, devPassword = devPass, softname = SOFTNAME,
                    ssid = user, ssPassword = pass,
                    systemId = systemId, searchQuery = job.cleanName
                ).response?.games.orEmpty().filter { it.id != null }
                TitleMatcher.best(job.cleanName, results, threshold = 0.6f) { preferredName(it) }
            }
            game?.let { toMetadata(it, job, needImage) }
        }
    }

    /** Runs a ScreenScraper call, translating its HTTP errors. Returns null when nothing was found. */
    private suspend fun <T> ssCall(block: suspend () -> T?): T? = try {
        block()
    } catch (e: HttpException) {
        when (e.code()) {
            401, 403 -> {
                Log.w(TAG, "ScreenScraper rejected the credentials (${e.code()}); disabled for this session")
                screenScraperDisabled = true
            }
            429, 430, 431 -> delay(RATE_LIMIT_BACKOFF_MS)  // over quota / too many threads
            else -> Unit                                    // 404 = not found
        }
        null
    }

    private suspend fun toMetadata(game: ScreenScraperGame, job: Job, needImage: Boolean): ScrapedMetadata {
        val description = game.synopsis?.let { list ->
            list.firstOrNull { it.language == "en" } ?: list.firstOrNull()
        }?.text?.trim()

        val imagePath = if (needImage) {
            val media = game.medias.orEmpty()
            val url = SS_MEDIA_PRIORITY.firstNotNullOfOrNull { type ->
                val ofType = media.filter { it.type.equals(type, ignoreCase = true) && it.url != null }
                SS_REGION_PRIORITY.firstNotNullOfOrNull { r -> ofType.firstOrNull { it.region == r } } ?: ofType.firstOrNull()
            }?.url
            url?.let { coverStore.download(it, job.game.gameId) }
        } else null

        return ScrapedMetadata(
            title = preferredName(game),
            year = game.releaseYear,
            developer = game.developerName,
            genre = game.genreName,
            description = description,
            rating = game.ratingOutOfFive,
            imagePath = imagePath,
            imageIsBoxArt = imagePath != null
        )
    }

    private fun preferredName(game: ScreenScraperGame): String? {
        val names = game.noms.orEmpty().filter { !it.text.isNullOrBlank() }
        return (SS_REGION_PRIORITY.firstNotNullOfOrNull { r -> names.firstOrNull { it.region == r } } ?: names.firstOrNull())?.text
    }

    // ── TheGamesDB ──────────────────────────────────────────────────────────

    private suspend fun theGamesDb(job: Job, apiKey: String, needImage: Boolean): ScrapedMetadata? {
        val platformId = job.platform.theGamesDbId ?: return null
        for (term in job.searchTerms) {
            val games = theGamesDbApi.getGamesByName(apiKey, term, platformId).body()?.data?.games ?: continue
            val match = TitleMatcher.best(job.cleanName, games, threshold = 0.5f) { it.gameTitle } ?: continue
            val gameId = match.id ?: continue

            val imagePath = if (needImage) {
                val data = theGamesDbApi.getGameImages(apiKey, gameId).body()?.data
                val base = data?.baseUrl?.let { it.original ?: it.large ?: it.medium }
                val images = data?.images?.get(gameId.toString()).orEmpty()
                val pick = images.firstOrNull { it.type.equals("boxart", true) && it.side.equals("front", true) }
                    ?: images.firstOrNull { it.type.equals("boxart", true) }
                pick?.filename?.let { file -> base?.let { coverStore.download(it.trimEnd('/') + "/" + file, job.game.gameId) } }
            } else null

            return ScrapedMetadata(
                title = match.gameTitle,
                year = match.releaseDate?.take(4),
                imagePath = imagePath,
                imageIsBoxArt = imagePath != null
            )
        }
        return null
    }

    // ── MobyGames ───────────────────────────────────────────────────────────

    private suspend fun mobyGames(job: Job, apiKey: String, needImage: Boolean): ScrapedMetadata? =
        mobyGamesGate.withPermit {
            for (term in job.searchTerms) {
                val games = mobyGamesApi.searchGames(apiKey, term, job.platform.mobyGamesId).body()?.games ?: continue
                val match = TitleMatcher.best(job.cleanName, games, threshold = 0.7f) { it.title } ?: continue
                val gameId = match.gameId ?: continue
                val platformId = job.platform.mobyGamesId
                    ?: match.platforms?.firstOrNull()?.platformId

                val imagePath = if (needImage && platformId != null) {
                    delay(MOBY_REQUEST_SPACING_MS)
                    val covers = mobyGamesApi.getCovers(gameId, platformId, apiKey).body()
                        ?.coverGroups.orEmpty().flatMap { it.covers.orEmpty() }
                    val cover = covers.firstOrNull { it.scanOf.equals("Front Cover", true) } ?: covers.firstOrNull()
                    (cover?.image ?: cover?.thumbnailImage)?.let { coverStore.download(it, job.game.gameId) }
                } else null

                return@withPermit ScrapedMetadata(
                    title = match.title,
                    year = match.releaseDate?.take(4),
                    imagePath = imagePath,
                    imageIsBoxArt = imagePath != null
                )
            }
            null
        }

    // ── RAWG ────────────────────────────────────────────────────────────────

    private suspend fun rawg(job: Job, apiKey: String, wantImage: Boolean): ScrapedMetadata? {
        val platformIds = job.platform.rawgId?.toString()
        for (term in job.searchTerms) {
            val results = rawgApi.searchGames(apiKey, term, platformIds, pageSize = 10).body()?.results ?: continue
            // RAWG search is loose and its images are screenshots, so demand a close match.
            val match = TitleMatcher.best(job.cleanName, results, threshold = 0.7f) { it.name } ?: continue
            val imagePath = if (wantImage) match.backgroundImage?.let { coverStore.download(it, job.game.gameId) } else null
            return ScrapedMetadata(
                title = match.name,
                year = match.released?.take(4),
                genre = match.genres?.firstNotNullOfOrNull { it.name },
                rating = match.rating?.takeIf { it > 0f }?.coerceIn(0f, 5f),
                imagePath = imagePath,
                imageIsBoxArt = false
            )
        }
        return null
    }

    private fun urlEncode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private companion object {
        const val TAG = "MetadataScraper"
        const val SOFTNAME = "RomVeil"
        const val MAX_HASH_BYTES = 16L * 1024 * 1024
        const val RATE_LIMIT_BACKOFF_MS = 2_000L
        const val MOBY_REQUEST_SPACING_MS = 1_000L
        val LIBRETRO_ILLEGAL = Regex("[&*/:`<>?\\\\|\"]")
        val TAG_GROUP = Regex("\\([^)]*\\)|\\[[^]]*]")
        val REGION_TAGS = listOf("(U)" to "(USA)", "(E)" to "(Europe)", "(J)" to "(Japan)", "(W)" to "(World)")
        val SS_MEDIA_PRIORITY = listOf("box-2D", "box-3D", "mixrbv2", "mixrbv1", "screenmarquee", "wheel", "ss", "sstitle")
        val SS_REGION_PRIORITY = listOf("us", "wor", "eu", "ss", "jp")
    }
}
