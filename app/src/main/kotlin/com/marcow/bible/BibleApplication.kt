package com.marcow.bible

import android.app.Application
import com.marcow.bible.core.database.BibleRepository
import com.marcow.bible.startup.LegacyImportStartup
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider

/**
 * Application entry point and Hilt dependency graph root.
 *
 * Replaces the Flutter embedding's `android:name="${applicationName}"` placeholder.
 */
@HiltAndroidApp
class BibleApplication : Application() {
    @Inject
    lateinit var legacyImportStartup: LegacyImportStartup

    @Inject
    lateinit var bibleRepository: Provider<BibleRepository>

    override fun onCreate() {
        super.onCreate()
        legacyImportStartup.start()
        // Room copies the 8.4 MB prepackaged scripture database on first use. Starting that copy
        // here lets it overlap process/Compose startup instead of beginning only when the reader's
        // first query runs. The query itself is deliberately discarded; it only forces the open.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                bibleRepository.get().books()
            } catch (_: Exception) {
                // The reader owns surfacing a real database failure; startup must not crash on warmup.
            }
        }
    }
}
