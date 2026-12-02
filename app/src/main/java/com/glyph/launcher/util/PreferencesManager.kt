package com.glyph.launcher.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "glyph_prefs")

/**
 * A folder-to-platform mapping. User assigns a folder to a specific console.
 */
@Serializable
data class FolderMapping(
    val uri: String,
    val platformTag: String,
    val folderName: String
)

/** How the game list is ordered on the main screen. */
enum class SortMode(val label: String) {
    TITLE("A–Z"),
    RECENTLY_PLAYED("RECENT"),
    MOST_PLAYED("MOST PLAYED"),
    RECENTLY_ADDED("NEWEST"),
    RATING("TOP RATED");

    fun next(): SortMode = entries[(ordinal + 1) % entries.size]
}

/** Metadata sources the user can prefer. */
object ScraperIds {
    const val DEFAULT = "default"
    const val SCREENSCRAPER = "screenscraper"
    const val THEGAMESDB = "thegamesdb"
    const val RAWG = "rawg"
    const val MOBYGAMES = "mobygames"
    val ALL = listOf(DEFAULT, SCREENSCRAPER, THEGAMESDB, RAWG, MOBYGAMES)
}

/**
 * Manages persistent user preferences using Jetpack DataStore.
 */
@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val data get() = context.dataStore.data

    companion object {
        val KEY_SETUP_COMPLETE = booleanPreferencesKey("setup_complete")
        val KEY_ROMS_FOLDER_URI = stringPreferencesKey("roms_folder_uri")
        val KEY_LAST_PLATFORM_FILTER = stringPreferencesKey("last_platform_filter")
        val KEY_FOLDER_MAPPINGS = stringPreferencesKey("folder_mappings")
        val KEY_THEGAMESDB_API_KEY = stringPreferencesKey("thegamesdb_api_key")
        val KEY_RAWG_API_KEY = stringPreferencesKey("rawg_api_key")
        val KEY_MOBYGAMES_API_KEY = stringPreferencesKey("mobygames_api_key")
        val KEY_SS_DEV_ID = stringPreferencesKey("ss_devid")
        val KEY_SS_DEV_PASS = stringPreferencesKey("ss_devpass")
        val KEY_SS_USER = stringPreferencesKey("ss_user")
        val KEY_SS_PASS = stringPreferencesKey("ss_pass")
        val KEY_DEFAULT_SCRAPER = stringPreferencesKey("default_scraper")
        val KEY_SORT_MODE = stringPreferencesKey("sort_mode")
        val KEY_AUTO_SCRAPE = booleanPreferencesKey("auto_scrape_new_games")
        val KEY_DYNAMIC_ACCENT = booleanPreferencesKey("dynamic_accent")
        val KEY_MEDIA_COVERS = booleanPreferencesKey("media_covers")
        val KEY_AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val KEY_LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")

        fun emulatorKeyFor(platformTag: String) =
            stringPreferencesKey("emulator_$platformTag")
    }

    private fun string(key: Preferences.Key<String>): Flow<String> =
        data.map { it[key].orEmpty() }.distinctUntilChanged()

    private suspend fun set(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value.trim() }
    }

    // ── General ──────────────────────────────────────────────────────────────

    val isSetupComplete: Flow<Boolean> = data.map { it[KEY_SETUP_COMPLETE] ?: false }

    suspend fun setSetupComplete(complete: Boolean) {
        context.dataStore.edit { it[KEY_SETUP_COMPLETE] = complete }
    }

    /** Legacy single-folder setting from very early versions. Kept so old installs still rescan. */
    val romsFolderUri: Flow<String?> = data.map { it[KEY_ROMS_FOLDER_URI] }

    val lastPlatformFilter: Flow<String?> = data.map { it[KEY_LAST_PLATFORM_FILTER] }

    suspend fun setLastPlatformFilter(platformTag: String?) {
        context.dataStore.edit { prefs ->
            if (platformTag != null) prefs[KEY_LAST_PLATFORM_FILTER] = platformTag
            else prefs.remove(KEY_LAST_PLATFORM_FILTER)
        }
    }

    val sortMode: Flow<SortMode> = data.map { prefs ->
        prefs[KEY_SORT_MODE]?.let { runCatching { SortMode.valueOf(it) }.getOrNull() } ?: SortMode.TITLE
    }.distinctUntilChanged()

    suspend fun setSortMode(mode: SortMode) {
        context.dataStore.edit { it[KEY_SORT_MODE] = mode.name }
    }

    /** Start scraping automatically after a scan finds new games. */
    val autoScrape: Flow<Boolean> = data.map { it[KEY_AUTO_SCRAPE] ?: true }

    suspend fun setAutoScrape(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_SCRAPE] = enabled }
    }

    /** Tint the UI with a colour taken from the selected game's cover art. */
    val dynamicAccent: Flow<Boolean> = data.map { it[KEY_DYNAMIC_ACCENT] ?: true }

    suspend fun setDynamicAccent(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DYNAMIC_ACCENT] = enabled }
    }

    /** Show the selected game as its disc or cartridge (true) or as the flat box cover (false). */
    val mediaCovers: Flow<Boolean> = data.map { it[KEY_MEDIA_COVERS] ?: true }

    suspend fun setMediaCovers(enabled: Boolean) {
        context.dataStore.edit { it[KEY_MEDIA_COVERS] = enabled }
    }

    // ── Updates ──────────────────────────────────────────────────────────────

    /** Look for a new version on GitHub when the app starts. */
    val autoUpdateCheck: Flow<Boolean> = data.map { it[KEY_AUTO_UPDATE_CHECK] ?: true }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_UPDATE_CHECK] = enabled }
    }

    /** When the last check that found nothing new finished (epoch millis; 0 = never). */
    val lastUpdateCheck: Flow<Long> = data.map { it[KEY_LAST_UPDATE_CHECK] ?: 0L }

    suspend fun setLastUpdateCheck(timeMillis: Long) {
        context.dataStore.edit { it[KEY_LAST_UPDATE_CHECK] = timeMillis }
    }

    // ── Emulators ────────────────────────────────────────────────────────────

    /** Default emulator package for a platform, or null if none is set. */
    fun getEmulatorPreference(platformTag: String): Flow<String?> =
        data.map { prefs -> prefs[emulatorKeyFor(platformTag)]?.takeIf { it.isNotBlank() } }

    suspend fun setEmulatorPreference(platformTag: String, packageName: String?) {
        context.dataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) prefs.remove(emulatorKeyFor(platformTag))
            else prefs[emulatorKeyFor(platformTag)] = packageName
        }
    }

    // ── Folder Mappings ──────────────────────────────────────────────────────

    val folderMappings: Flow<List<FolderMapping>> = data.map { decodeMappings(it) }

    suspend fun getFolderMappingsOnce(): List<FolderMapping> = folderMappings.first()

    suspend fun addFolderMapping(mapping: FolderMapping) = editMappings { current ->
        current.filterNot { it.uri == mapping.uri } + mapping
    }

    suspend fun removeFolderMapping(uri: String) = editMappings { current ->
        current.filterNot { it.uri == uri }
    }

    suspend fun clearFolderMappings() {
        context.dataStore.edit { it.remove(KEY_FOLDER_MAPPINGS) }
    }

    private fun decodeMappings(prefs: Preferences): List<FolderMapping> {
        val raw = prefs[KEY_FOLDER_MAPPINGS] ?: return emptyList()
        return runCatching { json.decodeFromString<List<FolderMapping>>(raw) }.getOrDefault(emptyList())
    }

    private suspend fun editMappings(transform: (List<FolderMapping>) -> List<FolderMapping>) {
        context.dataStore.edit { prefs: MutablePreferences ->
            prefs[KEY_FOLDER_MAPPINGS] = json.encodeToString(transform(decodeMappings(prefs)))
        }
    }

    // ── Scraper credentials ──────────────────────────────────────────────────

    val theGamesDbApiKey: Flow<String> = string(KEY_THEGAMESDB_API_KEY)
    suspend fun setTheGamesDbApiKey(key: String) = set(KEY_THEGAMESDB_API_KEY, key)

    val rawgApiKey: Flow<String> = string(KEY_RAWG_API_KEY)
    suspend fun setRawgApiKey(key: String) = set(KEY_RAWG_API_KEY, key)

    val mobyGamesApiKey: Flow<String> = string(KEY_MOBYGAMES_API_KEY)
    suspend fun setMobyGamesApiKey(key: String) = set(KEY_MOBYGAMES_API_KEY, key)

    val ssDevId: Flow<String> = string(KEY_SS_DEV_ID)
    suspend fun setSsDevId(value: String) = set(KEY_SS_DEV_ID, value)

    val ssDevPass: Flow<String> = string(KEY_SS_DEV_PASS)
    suspend fun setSsDevPass(value: String) = set(KEY_SS_DEV_PASS, value)

    val ssUser: Flow<String> = string(KEY_SS_USER)
    suspend fun setSsUser(value: String) = set(KEY_SS_USER, value)

    val ssPass: Flow<String> = string(KEY_SS_PASS)
    suspend fun setSsPass(value: String) = set(KEY_SS_PASS, value)

    /** Preferred metadata source; tried first when it is available. */
    val defaultScraper: Flow<String> = data.map { prefs ->
        prefs[KEY_DEFAULT_SCRAPER]?.takeIf { it in ScraperIds.ALL } ?: ScraperIds.DEFAULT
    }

    suspend fun setDefaultScraper(scraper: String) {
        context.dataStore.edit { it[KEY_DEFAULT_SCRAPER] = scraper.takeIf { s -> s in ScraperIds.ALL } ?: ScraperIds.DEFAULT }
    }
}
