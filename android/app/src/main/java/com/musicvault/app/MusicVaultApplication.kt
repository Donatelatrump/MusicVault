package com.musicvault.app

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.musicvault.app.catalog.CoverImageCache
import com.musicvault.app.providers.Providers
import com.musicvault.app.player.StreamingCache

/**
 * Registers CoverImageCache's loader as the process-wide Coil singleton so
 * every AsyncImage (mini player, vinyl, circular visualizer, queue, dialogs)
 * shares ONE memory/disk cache instead of Coil's default loader duplicating
 * caches alongside the configured one.
 *
 * Download concurrency is bounded by DownloadWorker's two-slot semaphore.
 * WorkManager keeps its default scheduler limit (the builder rejects values
 * below 20 with an IllegalArgumentException at initialization).
 */
class MusicVaultApplication : Application(), ImageLoaderFactory, Configuration.Provider {

    override fun onCreate() {
        super.onCreate()
        com.musicvault.app.jams.InstallationIdentity.get(this)
        // Start reading persisted settings off the main thread before any
        // activity/service asks for them.
        com.musicvault.app.settings.AppPreferences.preload(this)
        com.musicvault.app.diagnostics.PerformanceDiagnostics.initialize(this)
        com.musicvault.app.diagnostics.LocalCrashRecorder.install(this)
        Providers.init(this)
        StreamingCache.initialize(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun newImageLoader(): ImageLoader = CoverImageCache.loader(this)
}