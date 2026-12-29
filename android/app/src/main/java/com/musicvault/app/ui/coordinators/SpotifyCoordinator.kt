package com.musicvault.app.ui.coordinators

import android.webkit.CookieManager
import android.webkit.WebStorage
import com.musicvault.app.catalog.CatalogTrack
import com.musicvault.app.data.MusicRepository
import com.musicvault.app.data.Playlist
import com.musicvault.app.data.Track
import com.musicvault.app.spotify.SpotifyLink
import com.musicvault.app.spotify.SpotifyLinkKind
import com.musicvault.app.spotify.SpotifyLinks
import com.musicvault.app.spotify.SpotifyPlaylist
import com.musicvault.app.spotify.SpotifySessionStore
import com.musicvault.app.spotify.SpotifySongMirrorClient
import com.musicvault.app.spotify.SpotifyTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Owns Spotify session state, clipboard link detection and import workflows. */
class SpotifyCoordinator(
    private val repository: MusicRepository,
    private val session: SpotifySessionStore,
    private val client: SpotifySongMirrorClient,
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
    private val onMessage: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onTrackImported: (CatalogTrack) -> Unit,
    private val onPlaylistImported: (Playlist) -> Unit
) {
    private val _connected = MutableStateFlow(session.isConfigured())
    val connected: StateFlow<Boolean> = _connected.asStateFlow()
    private val _offer = MutableStateFlow<SpotifyLink?>(null)
    val offer: StateFlow<SpotifyLink?> = _offer.asStateFlow()
    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()
    private val _playlistReview = MutableStateFlow<SpotifyPlaylist?>(null)
    val playlistReview: StateFlow<SpotifyPlaylist?> = _playlistReview.asStateFlow()
    private var lastClipboardUrl: String? = null

    fun inspectClipboard(text: String?) {
        val link = SpotifyLinks.findInText(text)
        val canonical = link?.canonicalUrl
        if (canonical == lastClipboardUrl) return
        lastClipboardUrl = canonical
        if (link == null) {
            _offer.value = null
            return
        }
        // Keep the offer even when Spotify is disconnected. The link is still
        // valid and useful; import link explains that the account must be connected.
        scope.launch(Dispatchers.IO) {
            val kind = if (link.kind == SpotifyLinkKind.TRACK) "track" else "playlist"
            val alreadyImported = repository.containsSpotifyImport(kind, link.id)
            // Clipboard inspection is asynchronous. Never publish an older result
            // after the user has copied a different link in the meantime.
            if (lastClipboardUrl == canonical) {
                _offer.value = link.takeUnless { alreadyImported }
            }
        }
    }

    fun clearOffer() {
        _offer.value = null
    }

    fun connect(cookie: String) {
        if (!isOnline()) { onError(SPOTIFY_OFFLINE); return }
        if (_importing.value) return
        _importing.value = true
        scope.launch(Dispatchers.IO) {
            try {
                client.validate(cookie)
                session.save(cookie)
                // The current clipboard may have been inspected while disconnected.
                // Let the foreground observer offer that same link now that it is usable.
                lastClipboardUrl = null
                _connected.value = true
                onMessage("Spotify quedó conectado para importar canciones y playlists.")
            } catch (failure: Exception) {
                onError(failure.message ?: "Spotify rechazó la sesión.")
            } finally {
                _importing.value = false
            }
        }
    }

    fun disconnect() {
        session.clear()
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
        WebStorage.getInstance().deleteAllData()
        _connected.value = false
        _offer.value = null
        _playlistReview.value = null
        onMessage("Se eliminó la sesión local de Spotify.")
    }

    fun importOffer() {
        _offer.value?.let(::importLink)
    }

    /** Returns true when the text contained a Spotify link and was handled as an import. */
    fun importIfSpotifyLink(text: String): Boolean {
        val link = SpotifyLinks.findInText(text) ?: return false
        importLink(link)
        return true
    }

    private fun importLink(link: SpotifyLink) {
        if (!isOnline()) { onError(SPOTIFY_OFFLINE); return }
        if (_importing.value) return
        val cookie = session.read()
        if (cookie == null) {
            _connected.value = false
            onError("Conecta tu cuenta de Spotify antes de importar.")
            return
        }
        _offer.value = null
        _importing.value = true
        scope.launch(Dispatchers.IO) {
            try {
                when (link.kind) {
                    SpotifyLinkKind.TRACK -> importTrack(client.fetchTrack(link.id, cookie))
                    SpotifyLinkKind.PLAYLIST -> {
                        _playlistReview.value = client.fetchPlaylist(link.id, cookie)
                    }
                }
            } catch (failure: Exception) {
                onError(failure.message ?: "No se pudo importar desde Spotify.")
            } finally {
                _importing.value = false
            }
        }
    }

    fun cancelPlaylistImport() {
        _playlistReview.value = null
    }

    fun confirmPlaylistImport(selectedIds: Set<String>) {
        val playlist = _playlistReview.value ?: return
        val selected = playlist.tracks.filter { it.id in selectedIds }
        if (selected.isEmpty()) {
            onError("Selecciona al menos una canción para importarla.")
            return
        }
        _playlistReview.value = null
        _importing.value = true
        scope.launch(Dispatchers.IO) {
            try {
                val tracks = selected.map(::spotifyToTrack)
                val playlistId = "playlist:spotify:${playlist.id}"
                repository.replaceSpotifyPlaylist(playlistId, playlist.title, playlist.coverUrl, tracks)
                val model = Playlist(
                    playlistId,
                    playlist.title,
                    "Importada desde Spotify",
                    tracks.map { it.id },
                    playlist.coverUrl
                )
                onPlaylistImported(model)
                onMessage("${tracks.size} canciones importadas desde Spotify.")
            } catch (failure: Exception) {
                onError(failure.message ?: "No se pudo guardar la playlist de Spotify.")
            } finally {
                _importing.value = false
            }
        }
    }

    private suspend fun importTrack(track: SpotifyTrack) {
        val local = spotifyToTrack(track)
        repository.importSpotifyTrack(local)
        onTrackImported(spotifyToCatalogTrack(track))
        onMessage("Canción importada: ${track.title}")
    }

    private fun spotifyToTrack(track: SpotifyTrack) = Track(
        id = "spotify:recording:${track.id}",
        title = track.title,
        artistName = track.artist,
        albumId = "spotify:release:${track.album.lowercase().hashCode()}",
        albumTitle = track.album,
        durationMs = track.durationMs,
        coverUri = track.coverUrl,
        source = "Spotify",
        sourceId = track.id,
        url = track.url
    )

    private fun spotifyToCatalogTrack(track: SpotifyTrack) = CatalogTrack(
        id = track.id,
        title = track.title,
        artistId = "",
        artistName = track.artist,
        albumId = null,
        albumTitle = track.album,
        durationMs = track.durationMs,
        coverUri = track.coverUrl,
        provider = "spotify",
        url = track.url,
        source = "Spotify",
        sourceId = track.id
    )

    private companion object {
        const val SPOTIFY_OFFLINE = "Desactiva el modo sin conexión para conectar con Spotify."
    }
}
