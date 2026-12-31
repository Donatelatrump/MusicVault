package com.musicvault.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicvault.app.R
import com.musicvault.app.catalog.CatalogAlbum
import com.musicvault.app.catalog.CatalogContentType
import com.musicvault.app.catalog.CatalogTrack
import com.musicvault.app.jams.JamTrackFeedback
import com.musicvault.app.jams.JamTrackStatus
import com.musicvault.app.ui.search.MoreAction
import com.musicvault.app.ui.theme.VaultColors
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ArtistProfileContent(
    profile: SearchArtist,
    artistTab: Int,
    onArtistTabChange: (Int) -> Unit,
    songsLabel: String,
    albumsLabel: String,
    noSongsLabel: String,
    noAlbumsLabel: String,
    onBack: () -> Unit,
    onPlayFirst: (() -> Unit)?,
    onAlbumClick: (CatalogAlbum) -> Unit,
    onTrackClick: (CatalogTrack) -> Unit,
    onCancelDownload: (String) -> Unit,
    onMoreAction: (CatalogTrack, MoreAction) -> Unit,
    downloadedIds: Set<String>,
    downloadProgress: Map<String, Int>,
    selectedTrackId: String?,
    isPlaying: Boolean,
    jamFeedback: Map<String, JamTrackFeedback>,
    favoriteIds: Set<String>,
    searchField: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onVisibleTracksChange: (Int, Int) -> Unit = { _, _ -> }
) {
    val listState = rememberLazyListState()
    LaunchedEffect(profile.artist.id) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(artistTab) {
        if (listState.firstVisibleItemIndex > 1) listState.scrollToItem(1)
    }
    LaunchedEffect(listState, artistTab, profile.artist.id) {
        if (artistTab != 0) return@LaunchedEffect
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) Int.MIN_VALUE to Int.MIN_VALUE
            else visible.first().index to visible.last().index
        }
            .distinctUntilChanged()
            .collect { (first, last) ->
                if (first != Int.MIN_VALUE) onVisibleTracksChange(first, last)
            }
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        item(key = "artist-search-field") {
            searchField()
        }
        stickyHeader(key = "artist-header") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VaultColors.Background)
            ) {
                SearchArtistHeader(
                    artist = profile.artist,
                    loading = profile.loading,
                    onBack = onBack,
                    onPlay = onPlayFirst
                )
                SearchArtistTabs(
                    songsLabel = songsLabel,
                    albumsLabel = albumsLabel,
                    selectedTab = artistTab,
                    onSelect = onArtistTabChange
                )
                Spacer(Modifier.height(2.dp))
            }
        }
        val contentLoading = profile.loading && profile.tracks.isEmpty() && profile.albums.isEmpty()
        if (contentLoading) {
            items(7, key = { "artist-skeleton-$it" }) { SkeletonRow() }
        } else if (artistTab == 0) {
            if (profile.tracks.isEmpty()) {
                item(key = "artist-empty-tracks") { ArtistListMessage(noSongsLabel) }
            } else {
                items(
                    items = profile.tracks,
                    key = { "artist-track:${it.provider}:${it.id}" }
                ) { track ->
                    ArtistTrackRow(
                        track = track,
                        downloadedIds = downloadedIds,
                        progress = downloadProgress,
                        selectedTrackId = selectedTrackId,
                        isPlaying = isPlaying,
                        jamFeedback = jamFeedback,
                        favoriteIds = favoriteIds,
                        onClick = { onTrackClick(track) },
                        onCancelDownload = onCancelDownload,
                        onMoreAction = onMoreAction
                    )
                }
            }
        } else {
            if (profile.albums.isEmpty()) {
                item(key = "artist-empty-albums") { ArtistListMessage(noAlbumsLabel) }
            } else {
                items(
                    items = profile.albums,
                    key = { "artist-album:${it.provider}:${it.id}" }
                ) { album ->
                    ArtistAlbumRow(album = album, onClick = { onAlbumClick(album) })
                }
            }
        }
    }
}

@Composable
private fun ArtistListMessage(text: String) {
    Text(
        text,
        color = VaultColors.TextPrimary,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 18.dp)
    )
}

@Composable
private fun ArtistAlbumRow(album: CatalogAlbum, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CachedCover(
            url = album.coverUri,
            contentDescription = album.title,
            modifier = Modifier.size(50.dp).clip(RoundedCornerShape(6.dp)),
            targetSizePx = 56,
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                album.title,
                color = VaultColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                album.artistName + (album.year?.let { " · $it" } ?: ""),
                color = VaultColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(Modifier.width(28.dp).height(48.dp), contentAlignment = Alignment.Center) {
            Text("›", color = VaultColors.TextTertiary, fontSize = 28.sp)
        }
    }
}

@Composable
private fun ArtistTrackRow(
    track: CatalogTrack,
    downloadedIds: Set<String>,
    progress: Map<String, Int>,
    selectedTrackId: String?,
    isPlaying: Boolean,
    jamFeedback: Map<String, JamTrackFeedback>,
    favoriteIds: Set<String>,
    onClick: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onMoreAction: (CatalogTrack, MoreAction) -> Unit
) {
    val context = LocalContext.current
    val localId = "${track.provider}:recording:${track.id}"
    val p = progress[localId]
    val downloaded = localId in downloadedIds
    val downloading = p != null && !downloaded
    val jamStatus = jamFeedback[localId]?.status
    val preparing = jamStatus == JamTrackStatus.LOADING
    val active = isPlaying && selectedTrackId == localId
    val highlighted = active || selectedTrackId == localId || preparing

    val feedbackText = when (jamStatus) {
        JamTrackStatus.LOADING -> stringResource(R.string.jams_preparing_track)
        JamTrackStatus.ADDED -> stringResource(R.string.jams_track_added)
        JamTrackStatus.FAILED -> stringResource(R.string.jams_track_failed)
        else -> track.description.orEmpty()
    }
    val subtitle = buildArtistTrackSubtitle(track, context)

    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CachedCover(
            url = track.coverUri,
            contentDescription = track.albumTitle,
            modifier = Modifier.size(50.dp).clip(RoundedCornerShape(6.dp)),
            targetSizePx = 56,
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = if (highlighted) VaultColors.Accent else VaultColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = VaultColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (downloading || preparing) {
                Spacer(Modifier.height(3.dp))
                ThinDownloadProgress(
                    progress = if (preparing) null else ((p ?: 0) / 100f).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (feedbackText.isNotBlank()) {
                Text(
                    feedbackText,
                    color = if (jamStatus == JamTrackStatus.FAILED) VaultColors.Error else VaultColors.Accent,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        ArtistTrackMenu(
            track = track,
            localId = localId,
            downloaded = downloaded,
            downloading = p != null,
            favorite = localId in favoriteIds,
            onCancelDownload = onCancelDownload,
            onMoreAction = onMoreAction
        )
    }
}

@Composable
private fun ArtistTrackMenu(
    track: CatalogTrack,
    localId: String,
    downloaded: Boolean,
    downloading: Boolean,
    favorite: Boolean,
    onCancelDownload: (String) -> Unit,
    onMoreAction: (CatalogTrack, MoreAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.MoreVert,
                stringResource(R.string.ui_mas_opciones_977c75),
                tint = VaultColors.TextPrimary
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = VaultColors.Surface2
        ) {
            fun choose(action: MoreAction) {
                expanded = false
                if (action == MoreAction.CANCEL_DOWNLOAD) onCancelDownload(localId)
                else onMoreAction(track, action)
            }
            DropdownMenuItem(
                text = { Text(stringResource(if (favorite) R.string.ui_quitar_de_me_gusta_d81660 else R.string.ui_me_gusta_f3b81e)) },
                onClick = { choose(MoreAction.FAVORITE) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_agregar_a_cola_de_reproduccion_f8c617)) },
                onClick = { choose(MoreAction.QUEUE) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_agregar_a_album_7c4ad3)) },
                onClick = { choose(MoreAction.ALBUM) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_iniciar_radio_de_esta_cancion_cc8ac4)) },
                onClick = { choose(MoreAction.RADIO) }
            )
            when {
                downloaded -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.ui_eliminar_cancion_descargada_8c5b0a)) },
                    onClick = { choose(MoreAction.DELETE) }
                )
                downloading -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.ui_cancelar_descarga_f42d93)) },
                    onClick = { choose(MoreAction.CANCEL_DOWNLOAD) }
                )
                else -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.ui_descargar_8b98cb)) },
                    onClick = { choose(MoreAction.DOWNLOAD) }
                )
            }
        }
    }
}

private fun buildArtistTrackSubtitle(track: CatalogTrack, context: android.content.Context): String {
    val parts = buildList {
        if (track.artistName.isNotBlank()) add(track.artistName)
        when (track.contentType) {
            CatalogContentType.MUSIC -> Unit
            CatalogContentType.PODCAST -> add(context.getString(R.string.ui_podcast_bafb6e))
            CatalogContentType.ASMR -> add(context.getString(R.string.ui_asmr_11ddb2))
            CatalogContentType.OTHER -> add(context.getString(R.string.ui_otro_ada1c1))
        }
        add(formatArtistTrackDuration(track.durationMs, context))
    }.filter { it.isNotBlank() }
    val base = parts.joinToString(" · ")
    val source = track.source?.takeIf { it.isNotBlank() } ?: track.provider
    return if (base.isBlank()) source else "$base · $source"
}

private fun formatArtistTrackDuration(durationMs: Long, context: android.content.Context): String {
    if (durationMs <= 0L) return context.getString(R.string.ui_duracion_desconocida_ab5898)
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}
