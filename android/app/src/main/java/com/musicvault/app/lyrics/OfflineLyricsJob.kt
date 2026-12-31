package com.musicvault.app.lyrics

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.musicvault.app.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Optional offline lyrics persisted after the audio is already saved. */
internal object OfflineLyricsJob {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    fun enqueue(context: Context, track: Track, reference: String) {
        val app = context.applicationContext
        scope.launch {
            lock.withLock {
                val started = SystemClock.elapsedRealtime()
                try {
                    withTimeoutOrNull(15_000L) {
                        DownloadLyrics.persist(app, track, reference)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.w("MusicVaultDownload", "Offline lyrics unavailable", failure)
                } finally {
                    Log.d("MusicVaultDownload", "lyrics id=${track.id} ${SystemClock.elapsedRealtime() - started}ms")
                }
            }
        }
    }
}
