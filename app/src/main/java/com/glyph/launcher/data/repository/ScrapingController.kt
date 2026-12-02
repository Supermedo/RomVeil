package com.glyph.launcher.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Progress for one scrape run. */
data class ScrapingProgress(
    val current: Int,
    val total: Int,
    val currentTitle: String
) {
    val fraction: Float get() = if (total > 0) current.toFloat() / total else 0f
}

/** Live state of the scraper (survives leaving Settings). */
data class ScrapingState(
    val isScraping: Boolean = false,
    val progress: ScrapingProgress? = null
)

/**
 * Runs scraping in application scope so it continues when the user leaves Settings.
 * Exposes state and supports stop.
 */
@Singleton
class ScrapingController @Inject constructor(
    private val repository: GameRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var scrapeJob: Job? = null

    private val _state = MutableStateFlow(ScrapingState())
    val state: StateFlow<ScrapingState> = _state.asStateFlow()

    /** Scrape PENDING and FAILED games. Returns the job so callers can wait for it. */
    fun startScraping(): Job = launchRun(reset = false)

    /**
     * Finish a run that was cut short (app killed, crash, reboot): if games are still PENDING,
     * start scraping. Runs at most once per process so it never fights a run the user stopped.
     */
    fun resumeInterrupted() {
        if (!resumeChecked.compareAndSet(false, true)) return
        scope.launch {
            if (scrapeJob?.isActive != true && repository.hasPendingScrapes()) startScraping()
        }
    }

    private val resumeChecked = AtomicBoolean(false)

    /** Reset all games to PENDING, then scrape everything. */
    fun resetAndStartScraping(): Job = launchRun(reset = true)

    /** Scrape one game in the background (e.g. "Rescrape" from the ROM menu). */
    fun scrapeOne(gameId: Long): Job = scope.launch { repository.scrapeGame(gameId) }

    fun stopScraping() {
        scrapeJob?.cancel()
        scrapeJob = null
        _state.value = ScrapingState()
    }

    @Synchronized
    private fun launchRun(reset: Boolean): Job {
        scrapeJob?.cancel()
        _state.value = ScrapingState(true, ScrapingProgress(0, 0, if (reset) "Resetting…" else "Starting…"))
        lateinit var job: Job
        // LAZY so `scrapeJob` is assigned before the body can run (and finish) on another thread.
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (reset) repository.resetAllScrapeStatusToPending()
                repository.scrapeAllPending { current, total, title ->
                    if (scrapeJob === job) _state.value = ScrapingState(true, ScrapingProgress(current, total, title))
                }
            } finally {
                // Only the run that is still current may clear the state. Otherwise a cancelled
                // run's cleanup would hide the progress of the run that replaced it.
                if (scrapeJob === job) _state.value = ScrapingState()
            }
        }
        scrapeJob = job
        job.start()
        return job
    }
}
