package com.glyph.launcher.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.glyph.launcher.data.local.GameDao
import com.glyph.launcher.data.local.entity.GameEntity
import com.glyph.launcher.data.local.entity.ScrapeStatus
import com.glyph.launcher.data.scanner.RomScanner
import com.glyph.launcher.data.scraper.MetadataScraper
import com.glyph.launcher.domain.model.Platform
import com.glyph.launcher.util.HashUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val romScanner: RomScanner,
    private val scraper: MetadataScraper,
    private val coverStore: CoverStore
) {

    // ── Queries ──────────────────────────────────────────────────────────────

    fun getAllGames(): Flow<List<GameEntity>> = gameDao.getAllGames()

    fun getDistinctPlatforms(): Flow<List<String>> = gameDao.getDistinctPlatforms()

    fun observeGameCount(): Flow<Int> = gameDao.observeGameCount()

    fun observeTotalPlays(): Flow<Int> = gameDao.observeTotalPlays()

    suspend fun getGameById(id: Long): GameEntity? = gameDao.getGameById(id)

    suspend fun getGameCount(): Int = gameDao.getGameCount()

    // ── Scanning ─────────────────────────────────────────────────────────────

    /**
     * Scan a folder and add new ROMs. Files that disappeared from the folder since the
     * last scan are removed from the library when [pruneMissing] is true.
     */
    suspend fun scanDirectory(
        treeUri: Uri,
        forcePlatform: Platform? = null,
        pruneMissing: Boolean = true,
        onProgress: ((scanned: Int, currentFile: String) -> Unit)? = null
    ): RomScanner.ScanResult = withContext(Dispatchers.IO) {
        val existingUris = gameDao.getAllFileUris().toHashSet()
        val result = romScanner.scan(treeUri, forcePlatform, existingUris, onProgress)

        if (result.discovered.isNotEmpty()) {
            gameDao.insertGames(result.discovered)
        }
        if (pruneMissing && result.completed) {
            val prefix = RomScanner.documentUriPrefix(treeUri)
            val missing = gameDao.getGamesUnderUri(prefix).filter { it.fileUri !in result.seenUris }
            if (missing.isNotEmpty()) {
                Log.d(TAG, "Removing ${missing.size} games whose files are gone")
                deleteGames(missing.map { it.gameId })
            }
        }
        result
    }

    /** Remove every game that lives under a folder (used when the user removes the folder). */
    suspend fun removeGamesInFolder(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        val games = gameDao.getGamesUnderUri(RomScanner.documentUriPrefix(treeUri))
        deleteGames(games.map { it.gameId })
        games.size
    }

    /** Add a single ROM file manually. Returns the inserted game or null if duplicate/unsupported. */
    suspend fun addSingleRom(uri: Uri, platformTag: String): GameEntity? = withContext(Dispatchers.IO) {
        if (Platform.fromTag(platformTag) == null) return@withContext null
        if (gameDao.getGameByUri(uri.toString()) != null) return@withContext null
        val filename = displayName(uri) ?: return@withContext null

        val game = GameEntity(
            fileUri = uri.toString(),
            filename = filename,
            displayTitle = HashUtil.displayTitle(filename),
            platformTag = platformTag
        )
        val id = gameDao.insertGame(game)
        if (id > 0) game.copy(gameId = id) else null
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')

    // ── Scraping ─────────────────────────────────────────────────────────────

    /**
     * Scrape metadata + cover art for one game. Keeps existing values for anything the
     * providers didn't return. Returns true if the game ends up with a cover.
     */
    suspend fun scrapeGame(gameId: Long): Boolean = withContext(Dispatchers.IO) {
        val current = gameDao.getGameById(gameId) ?: return@withContext false
        val platform = Platform.fromTag(current.platformTag) ?: return@withContext false

        val found = try {
            scraper.scrape(current, platform)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Scrape crashed for '${current.filename}': ${e.message}")
            null
        }

        if (found == null || !found.hasAnything) {
            gameDao.setScrapeStatus(gameId, ScrapeStatus.FAILED)
            return@withContext false
        }

        val image = found.imagePath ?: current.backgroundImagePath
        gameDao.updateScrapedData(
            gameId = gameId,
            displayTitle = found.title?.let(::normalizeTitle)?.ifBlank { null }
                ?.let { HashUtil.withDisc(it, current.filename) }
                ?: current.displayTitle,
            releaseDate = found.year ?: current.releaseDate,
            developer = found.developer ?: current.developer,
            genre = found.genre ?: current.genre,
            description = found.description ?: current.description,
            backgroundImagePath = image,
            // No cover yet → FAILED, so "Scrape missing" will try again later.
            scrapeStatus = if (image != null) ScrapeStatus.SUCCESS else ScrapeStatus.FAILED,
            rating = found.rating ?: current.rating
        )
        image != null
    }

    /** Give ScreenScraper another chance after its credentials change (it backs off on auth errors). */
    fun resetScraperBackoff() = scraper.resetScreenScraper()

    suspend fun resetAllScrapeStatusToPending() = withContext(Dispatchers.IO) {
        gameDao.resetScrapeStatusToPending()
    }

    /** Scrape every PENDING or FAILED game, [SCRAPE_CONCURRENCY] at a time. */
    /** True when some games have never been scraped (e.g. a run was interrupted). */
    suspend fun hasPendingScrapes(): Boolean = withContext(Dispatchers.IO) {
        gameDao.getGamesByScrapeStatus(listOf(ScrapeStatus.PENDING)).isNotEmpty()
    }

    suspend fun scrapeAllPending(
        onProgress: ((current: Int, total: Int, title: String) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val pending = gameDao.getGamesByScrapeStatus(listOf(ScrapeStatus.PENDING, ScrapeStatus.FAILED))
        if (pending.isEmpty()) return@withContext
        onProgress?.invoke(0, pending.size, "")
        val done = AtomicInteger(0)
        val gate = Semaphore(SCRAPE_CONCURRENCY)
        coroutineScope {
            pending.map { game ->
                async {
                    gate.withPermit { scrapeGame(game.gameId) }
                    onProgress?.invoke(done.incrementAndGet(), pending.size, game.displayTitle)
                }
            }.awaitAll()
        }
    }

    // ── Play Tracking & edits ────────────────────────────────────────────────

    suspend fun recordPlay(gameId: Long) = gameDao.recordPlay(gameId)

    /** Per-game emulator override; null clears it so the platform default is used. */
    suspend fun setPreferredEmulator(gameId: Long, packageName: String?) =
        gameDao.setPreferredEmulator(gameId, packageName)

    suspend fun updateGameTitle(gameId: Long, title: String) {
        val clean = title.trim()
        if (clean.isNotEmpty()) gameDao.updateGameTitle(gameId, clean)
    }

    suspend fun updateFavorite(gameId: Long, isFavorite: Boolean) = gameDao.updateFavorite(gameId, isFavorite)

    /** Use a user-picked image as the cover. */
    suspend fun importCover(gameId: Long, imageUri: Uri): Boolean {
        val path = coverStore.import(imageUri, gameId) ?: return false
        gameDao.updateBackgroundImage(gameId, path)
        gameDao.setScrapeStatus(gameId, ScrapeStatus.SUCCESS)
        return true
    }

    suspend fun deleteGame(gameId: Long) = deleteGames(listOf(gameId))

    private suspend fun deleteGames(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.forEach(coverStore::deleteForGame)
        ids.chunked(500).forEach { gameDao.deleteGames(it) } // stay under SQLite's variable limit
    }

    suspend fun deleteAllGames() = withContext(Dispatchers.IO) {
        coverStore.deleteAll()
        gameDao.deleteAllGames()
    }

    /** Trim whitespace and stray trailing punctuation from a scraped title. */
    private fun normalizeTitle(title: String): String =
        title.replace(Regex("\\s+"), " ").trim().trimEnd('.', ',', ':', ';', '-', '–', '—').trim()

    private companion object {
        const val TAG = "GameRepository"
        /** Games scraped in parallel. ScreenScraper/MobyGames calls are further limited inside the scraper. */
        const val SCRAPE_CONCURRENCY = 6
    }
}
