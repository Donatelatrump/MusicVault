package com.musicvault.app.ui.coordinators

import android.content.Context
import com.musicvault.app.data.MusicDatabase
import com.musicvault.app.data.Track
import com.musicvault.app.lyrics.DownloadLyrics
import com.musicvault.app.lyrics.LyricsLocalStore
import com.musicvault.app.lyrics.LyricsProvider
import com.musicvault.app.lyrics.lyricsAttempt
import com.musicvault.app.providers.NewPipeStreamResolver
import com.musicvault.app.settings.AppPreferences
import com.musicvault.app.ui.LyricsUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Fetches local/online lyrics for the full player and caches one result per track. */
class LyricsCoordinator(
    private val context: Context,
    private val database: MusicDatabase,
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
    private val onError: (String) -> Unit = {}
) {
    private val _lyrics = MutableStateFlow(LyricsUiState())
    val lyrics: StateFlow<LyricsUiState> = _lyrics.asStateFlow()
    private var job: Job? = null
    private val cache = LinkedHashMap<String, LyricsUiState>()
    private val preferences = AppPreferences.prefs(context)

    private fun cacheKey(track: Track): String {
        val exactVideoId = NewPipeStreamResolver.cachedYoutubeVideoId(track.id)
            ?: track.sourceId?.takeIf { it.length == 11 }
            ?: Regex("(?:[?&]v=|youtu\\.be/)([A-Za-z0-9_-]{11})")
                .find(track.url.orEmpty())?.groupValues?.get(1)
        return "${track.id}|${exactVideoId.orEmpty()}"
    }

    fun adjustOffset(track: Track, deltaMs: Long) {
        val key = "lyrics_offset_${track.id}"
        preferences.edit()
            .putLong(key, (preferences.getLong(key, 0L) + deltaMs).coerceIn(-30_000L, 30_000L))
            .apply()
        load(track, reloadLocal = true)
    }

    fun importLyrics(track: Track, uri: android.net.Uri) {
        scope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= 1_048_576) { "La letra supera 1 MB" }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray().toString(Charsets.UTF_8)
                    } ?: error("No se pudo abrir la letra")
                    LyricsProvider.parseStoredLrc(raw)?.copy(origin = "user") ?: error("Letra vacía")
                }
                LyricsLocalStore.writeCached(context, track.id, parsed)
                load(track, reloadLocal = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onError(error.message ?: "No se pudo importar la letra")
            }
        }
    }

    fun load(track: Track, force: Boolean = false, reloadLocal: Boolean = false) {
        if (!force && !reloadLocal && _lyrics.value.trackId == track.id &&
            (_lyrics.value.loading || _lyrics.value.plain != null || _lyrics.value.synced.isNotEmpty())
        ) return
        job?.cancel()
        val key = cacheKey(track)
        if (!force && !reloadLocal) {
            cache[key]?.let {
                _lyrics.value = it
                return
            }
        }
        _lyrics.value = LyricsUiState(trackId = track.id, loading = true)
        job = scope.launch {
            var failure: String? = null
            val result = try {
                withContext(Dispatchers.IO) {
                    lyricsAttempt {
                        val reference = database.downloadRecordDao().get(track.id)?.path ?: track.audioUri
                        val stored = if (force) null else lyricsAttempt {
                            LyricsLocalStore.readCached(context, track.id)
                        } ?: lyricsAttempt {
                            LyricsLocalStore.read(context, reference)
                        }?.takeIf { DownloadLyrics.canUseStoredLyrics(track.source, it) }
                        val found = stored ?: if (isOnline()) {
                            DownloadLyrics.fetch(context, track, reference)
                        } else {
                            failure = "Sin conexión. Esta canción todavía no tiene una letra guardada."
                            null
                        }
                        found?.let {
                            val trusted = LyricsProvider.keepOnlyTrustedSync(
                                it,
                                track.durationMs,
                                exactTimeline = it.origin == "youtube" || it.origin == "user"
                            )
                            lyricsAttempt { LyricsLocalStore.writeCached(context, track.id, trusted) }
                            trusted
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failure = "No se pudo consultar o guardar la letra. Reintenta."
                null
            }
            // A canceled lookup must never publish over the next song.
            ensureActive()
            val offset = preferences.getLong("lyrics_offset_${track.id}", 0L)
            val state = when {
                result == null || result.isEmpty -> LyricsUiState(
                    trackId = track.id,
                    notFound = true,
                    message = failure
                )
                result.instrumental -> LyricsUiState(
                    trackId = track.id,
                    notFound = true,
                    message = "Canción instrumental: no tiene letra."
                )
                else -> LyricsUiState(
                    trackId = track.id,
                    plain = result.plain,
                    synced = result.synced.map { line ->
                        line.copy(timeMs = (line.timeMs + offset).coerceAtLeast(0L))
                    }
                )
            }
            if (cache.size >= 40) cache.clear()
            if (!state.notFound) cache[key] = state
            _lyrics.value = state
        }
    }
}
