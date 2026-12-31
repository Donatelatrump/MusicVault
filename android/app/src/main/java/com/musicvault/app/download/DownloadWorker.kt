package com.musicvault.app.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.WorkInfo
import com.musicvault.app.MainActivity
import com.musicvault.app.R
import com.musicvault.app.data.*
import com.musicvault.app.providers.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        // WorkManager's scheduler limit is a scheduling cap, not a running-worker
        // cap. Keep real concurrent downloads bounded to avoid saturating low-end
        // devices with parallel network/FFmpeg work.
        private val downloadSlots = Semaphore(2)
        private const val CHANNEL_ID = "musicvault_downloads"
        @Volatile private var channelReady = false
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (downloadSlots.tryAcquire()) {
            try {
                runDownload()
            } finally {
                downloadSlots.release()
            }
        } else {
            // Waiting workers must already be foreground so WorkManager keeps
            // them alive; pre-checks still run once a slot is available.
            val pendingTitle = inputData.getString("trackId")?.let { trackId ->
                runCatching {
                    MusicDatabase.get(applicationContext).downloadQueueDao().get(trackId)?.track?.title
                }.getOrNull()
            }.orEmpty()
            runCatching {
                setForeground(foreground(pendingTitle.ifBlank { "Descarga en cola" }, 0))
            }
            downloadSlots.withPermit { runDownload() }
        }
    }

    private suspend fun runDownload(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString("trackId") ?: return@withContext Result.failure()
        val generation = inputData.getString("generation") ?: return@withContext Result.failure()
        val context = applicationContext
        com.musicvault.app.settings.AppPreferences.awaitReady(context)
        val db = MusicDatabase.get(context)
        val dao = db.downloadQueueDao()
        val row = dao.get(trackId) ?: return@withContext Result.success()
        if (row.generation != generation || !DownloadQueue.isActive(row.state)) return@withContext Result.success()
        var wifiLost = false
        var chargingLost = false
        var offlineEnabled = false
        var pendingOutput: ProviderResult.Success? = null
        try {
            if (offline(context)) {
                dao.update(trackId, generation, "waiting", row.progress, "Modo sin conexión activo; descarga pendiente hasta desactivarlo", row.attempts)
                return@withContext Result.retry()
            }
            if (row.wifiOnly && !DownloadPreferences.wifiAvailable(context)) {
                dao.update(trackId, generation, "waiting", 0, "Esperando Wi-Fi", row.attempts)
                return@withContext Result.retry()
            }
            if (row.requiresCharging && !charging(context)) {
                dao.update(trackId, generation, "waiting", 0, "Esperando que el dispositivo esté cargando", row.attempts)
                return@withContext Result.retry()
            }
            setForeground(foreground(row.track.title, 0))
            dao.update(trackId, generation, "running", 0, null, row.attempts + 1)
            Providers.init(context)
            var lastProgress = -1
            var lastTime = 0L
            val result = coroutineScope {
                val progressUpdates = Channel<Int>(Channel.CONFLATED)
                val progressLock = Any()
                launch {
                    for (value in progressUpdates) {
                        val changed = dao.update(trackId, generation, "running", value, null, row.attempts + 1)
                        if (changed > 0) {
                            DownloadEvents.progress(context, trackId, value)
                            updateNotification(row.track.title, value)
                        }
                    }
                }
                val transfer = async {
                    try {
                        Providers.download(row.track.title, row.track.artistName,
                            requestId = generation, sourceUrl = row.sourceUrl, cacheKey = trackId,
                            quality = DownloadQuality.parse(row.quality), albumTitle = row.track.albumTitle,
                            coverUri = row.track.coverUri, onProgress = { value ->
                                val now = android.os.SystemClock.elapsedRealtime()
                                val emit = synchronized(progressLock) {
                                    if (value != lastProgress && (value == 100 || now - lastTime >= 1_000)) {
                                        lastTime = now
                                        lastProgress = value
                                        true
                                    } else false
                                }
                                // The callback runs on the native cache/yt-dlp thread; hand
                                // progress to a coroutine instead of blocking it on Room IO.
                                if (emit) progressUpdates.trySend(value)
                            })
                    } finally {
                        progressUpdates.close()
                    }
                }
                val networkWatch = launch {
                    // Event-driven stop instead of polling every second:
                    // network loss, Wi-Fi-only loss, charger unplug or offline
                    // mode toggles arrive through callbacks/broadcasts.
                    val lost = constraintEvents(context)
                        .map {
                            Triple(
                                offline(context),
                                row.wifiOnly && !DownloadPreferences.wifiAvailable(context),
                                row.requiresCharging && !charging(context)
                            )
                        }
                        .first { it.first || it.second || it.third }
                    offlineEnabled = lost.first
                    wifiLost = lost.second
                    chargingLost = lost.third
                    Providers.cancel(generation)
                    transfer.cancel()
                }
                try { transfer.await() } catch (cancelled: CancellationException) {
                    // Stop blocking native IO before coroutineScope waits for
                    // the transfer child, including WorkManager constraint stops.
                    Providers.cancel(generation)
                    throw cancelled
                } finally { networkWatch.cancel() }
            }
            pendingOutput = result as? ProviderResult.Success
            ensureActive()
            if (wifiLost) {
                dao.update(trackId, generation, "waiting", 0, "Esperando Wi-Fi", row.attempts)
                return@withContext Result.retry()
            }
            when (result) {
                is ProviderResult.Success -> {
                    val stored = db.withTransaction {
                        val current = dao.get(trackId)
                        if (current?.generation != generation || !DownloadQueue.isActive(current.state)) false else {
                            val track = DownloadMetadata.complete(db.trackDao().get(trackId), row.track, result.audioUri)
                            if (track.albumId != "unknown") db.albumDao().insertIfAbsent(
                                AlbumEntity(track.albumId, track.albumTitle, "artist:${track.artistName}", track.artistName, 0, track.coverUri))
                            db.trackDao().upsertAll(listOf(track))
                            db.downloadRecordDao().save(DownloadRecordEntity(trackId, result.localPath ?: result.audioUri))
                            dao.update(trackId, generation, "complete", 100, null, row.attempts + 1)
                            true
                        }
                    }
                    if (!stored) discardOutput(result)
                    pendingOutput = null
                    if (stored) {
                        DownloadEvents.result(context, trackId, result)
                        val saved = db.trackDao().get(trackId) ?: row.track
                        val track = Track(saved.id, saved.title, saved.artistName, saved.albumId,
                            saved.albumTitle, saved.durationMs, result.audioUri, true, saved.coverUri,
                            saved.source, saved.sourceId, row.sourceUrl)
                        // Lyrics are optional and must not keep the WorkManager
                        // worker (and its foreground notification) alive for 20s
                        // after the song is already saved.
                        com.musicvault.app.lyrics.OfflineLyricsJob.enqueue(
                            context, track, result.localPath ?: result.audioUri
                        )
                    }
                    Result.success()
                }
                else -> {
                    val message = when (result) {
                        is ProviderResult.Error -> result.message
                        is ProviderResult.Unavailable -> result.reason
                        else -> "No se pudo descargar"
                    }
                    val retry = result is ProviderResult.Error && (result.failure?.retryable != false) && row.attempts < 2
                    val changed = dao.update(trackId, generation, if (retry) "waiting" else "failed", 0, message, row.attempts + 1)
                    if (!retry && changed > 0) DownloadEvents.result(context, trackId, result)
                    if (retry) Result.retry() else Result.failure()
                }
            }
        } catch (cancelled: CancellationException) {
            Providers.cancel(generation)
            withContext(NonCancellable) {
                pendingOutput?.let { output ->
                    if (db.trackDao().get(trackId)?.audioUri != output.audioUri) discardOutput(output)
                }
            }
            withContext(NonCancellable) {
                val reasonCode = if (Build.VERSION.SDK_INT >= 31) stopReason else WorkInfo.STOP_REASON_NOT_STOPPED
                val timedOut = reasonCode == WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT || reasonCode == WorkInfo.STOP_REASON_TIMEOUT
                val reason = when {
                    offlineEnabled -> "Modo sin conexión activo; descarga pendiente hasta desactivarlo"
                    timedOut -> "Android detuvo la descarga por límite de tiempo. Abre la app y reintenta desde Descargas."
                    wifiLost || reasonCode == WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> "Esperando Wi-Fi o conexión disponible"
                    chargingLost || reasonCode == WorkInfo.STOP_REASON_CONSTRAINT_CHARGING -> "Esperando que el dispositivo esté cargando"
                    reasonCode == WorkInfo.STOP_REASON_QUOTA -> "Android aplazó la descarga por cuota; pendiente"
                    else -> "Descarga interrumpida; pendiente"
                }
                dao.update(trackId, generation, if (timedOut) "failed" else "waiting", 0, reason, row.attempts)
                com.musicvault.app.diagnostics.LocalDiagnostics.record(context, "download_stop", "reason=$reasonCode")
            }
            if ((offlineEnabled || wifiLost || chargingLost) && currentCoroutineContext().isActive) Result.retry() else throw cancelled
        } catch (failure: Throwable) {
            currentCoroutineContext().ensureActive()
            if (failure is VirtualMachineError || failure is ThreadDeath) throw failure
            android.util.Log.e("MusicVaultDownload", "Download worker failed", failure)
            val message = "No se pudo preparar o completar la descarga. Reintenta desde Descargas."
            if (dao.update(trackId, generation, "failed", 0, message, row.attempts + 1) > 0) {
                DownloadEvents.result(context, trackId, ProviderResult.Error(message))
            }
            Result.failure()
        }
    }

    private fun discardOutput(result: ProviderResult.Success) {
        val path = result.localPath ?: return
        runCatching {
            if (path.startsWith("content://")) android.provider.DocumentsContract.deleteDocument(applicationContext.contentResolver, android.net.Uri.parse(path))
            else java.io.File(path).delete()
        }
    }

    private fun offline(context: Context): Boolean =
        com.musicvault.app.settings.AppPreferences.prefs(context).getBoolean("offline_mode", false)

    private fun charging(context: Context): Boolean =
        context.getSystemService(android.os.BatteryManager::class.java).isCharging

    private fun notificationId(): Int = 10000 + (id.hashCode() and 0x0fffffff)

    private fun ensureChannel(context: Context) {
        if (channelReady) return
        synchronized(this) {
            if (channelReady) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Descargas", NotificationManager.IMPORTANCE_LOW))
            channelReady = true
        }
    }

    private fun buildNotification(context: Context, title: String, progress: Int): Notification {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.musicvault_icon).setContentTitle(title)
            .setContentText("Descargando… $progress%")
            .setProgress(100, progress, progress == 0).setOngoing(true)
            .setContentIntent(open).setGroup("musicvault-downloads").build()
    }

    private fun updateNotification(title: String, progress: Int) {
        val context = applicationContext
        ensureChannel(context)
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                .notify(notificationId(), buildNotification(context, title, progress))
        }
    }

    private fun foreground(title: String, progress: Int): ForegroundInfo {
        val context = applicationContext
        ensureChannel(context)
        val notification = buildNotification(context, title, progress)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(notificationId(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId(), notification)
    }

    private fun constraintEvents(context: Context): Flow<Unit> = callbackFlow {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val notify: () -> Unit = { trySend(Unit); Unit }
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { notify() }
            override fun onLost(network: Network) { notify() }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) { notify() }
        }
        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { notify() }
        }
        val networkRegistered = runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) }.isSuccess
        val receiverRegistered = runCatching {
            ContextCompat.registerReceiver(
                context,
                powerReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_POWER_CONNECTED)
                    addAction(Intent.ACTION_POWER_DISCONNECTED)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.isSuccess
        trySend(Unit)
        launch {
            com.musicvault.app.settings.AppPreferences.changes(context).collect { trySend(Unit) }
        }
        awaitClose {
            if (networkRegistered) runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
            if (receiverRegistered) runCatching { context.unregisterReceiver(powerReceiver) }
        }
    }.conflate()
}
