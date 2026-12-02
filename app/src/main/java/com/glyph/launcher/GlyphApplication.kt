package com.glyph.launcher

import android.app.Application
import android.os.Build
import android.os.Process
import android.os.StrictMode
import com.glyph.launcher.data.repository.CoverStore
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Date
import javax.inject.Inject

@HiltAndroidApp
class GlyphApplication : Application() {
    @Inject lateinit var coverStore: CoverStore

    override fun onCreate() {
        // Local crash log (never uploaded): Android/data/com.glyph.launcher/files/crash_log.txt
        // Keeps the most recent crashes, newest last, so users can attach it to a bug report.
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val file = File(getExternalFilesDir(null), "crash_log.txt")
                val trace = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }
                val header = "=== ${Date()} · v${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} (${Build.MODEL}) ==="
                val previous = if (file.exists()) file.readText().takeLast(MAX_LOG_CHARS) else ""
                file.writeText("$previous$header\n$trace\n")
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        super.onCreate()

        // Allow file:// URIs in intents. Most emulators (RetroArch, DuckStation, Redream,
        // NetherSX2…) only understand file paths, not content:// URIs. Other launchers such as
        // Daijisho do the same.
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())

        // Shrink covers saved full-size by older versions (can be hundreds of MB on a large
        // library, which fills small devices like Android TV boxes).
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            runCatching { coverStore.shrinkOversized() }
        }, "cover-shrink").start()
    }

    private companion object {
        const val MAX_LOG_CHARS = 64_000
    }
}
