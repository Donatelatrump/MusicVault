package com.musicvault.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.musicvault.app.R
import com.musicvault.app.data.Track
import com.musicvault.app.jams.*
import com.musicvault.app.ui.theme.VaultColors
import com.musicvault.app.ui.theme.VaultFonts
import com.musicvault.app.ui.theme.VaultIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JamsScreen(jams: JamsController, friends: JamFriendsController, selected: Track?,
    searchSongs: suspend (String) -> List<Track>, onOpenRoom: (String) -> Unit, favoriteIds: Set<String> = emptySet(), playlists: List<com.musicvault.app.data.Playlist> = emptyList(), onAddToPlaylist: (Track, String) -> Unit = { _, _ -> }, onFavorite: (Track) -> Unit = {}, onClose: () -> Unit) {
    val state by jams.state.collectAsStateWithLifecycle()
    val contacts by friends.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val trackFeedback by jams.trackFeedback.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showJoin by rememberSaveable { mutableStateOf(false) }
    var showSongs by rememberSaveable { mutableStateOf(false) }
    var showPeople by rememberSaveable { mutableStateOf(false) }
    var invitation by rememberSaveable { mutableStateOf("") }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var leaveConfirmation by rememberSaveable { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    fun share(link: String) {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, link), context.getString(R.string.jams_share)))
    }
    fun invite() { state.roomCode?.let { share(JamInvitation.roomUrl(it)) } }
    fun copyCode(code: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("JAMS", code))
        scope.launch { snackbar.showSnackbar(context.getString(R.string.jams_code_copied)) }
    }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); if (jams.state.value.message == it) jams.clearMessage() }
    }
    LaunchedEffect(contacts.message) {
        contacts.message?.let { snackbar.showSnackbar(it); if (friends.state.value.message == it) friends.clearMessage() }
    }
    LaunchedEffect(contacts.shareLink) {
        contacts.shareLink?.let { friends.consumeShare(); share(it) }
    }
    val onlineColor = Color(0xFF9AB88B)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.jams_back), tint = VaultColors.TextPrimary) }
                    Column(Modifier.weight(1f)) {
                        Text("JAMS", fontSize = 22.sp, fontFamily = VaultFonts.Display, fontWeight = FontWeight.Bold, color = VaultColors.TextPrimary, letterSpacing = 1.2.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val dot = when {
                                !state.active -> VaultColors.TextTertiary
                                state.connected -> onlineColor
                                else -> VaultColors.Accent
                            }
                            Box(Modifier.size(7.dp).background(dot, CircleShape))
                            Text(
                                stringResource(
                                    when {
                                        !state.active -> R.string.jams_subtitle
                                        state.connected -> R.string.jams_room_live
                                        else -> R.string.jams_connecting
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultColors.TextSecondary,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                    BadgedBox(badge = { val count = contacts.requests.size + contacts.invitations.size; if (count > 0) Badge { Text(count.toString()) } }) {
                        IconButton(onClick = { showPeople = true }) { Icon(Icons.Default.Person, stringResource(R.string.jams_friends), tint = VaultColors.TextSecondary) }
                    }
                    state.shortCode?.let { code ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VaultColors.Surface2,
                            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.jams_copy_code)) { copyCode(code) }
                        ) {
                            Text(
                                code.take(3) + " " + code.takeLast(3),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                color = VaultColors.Accent,
                                fontFamily = VaultFonts.Mono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                    if (state.active) Box {
                        IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.jams_room_options), tint = VaultColors.TextSecondary) }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            DropdownMenuItem(text = { Text(stringResource(if (state.isHost) R.string.jams_close else R.string.jams_leave)) },
                                onClick = { more = false; leaveConfirmation = true })
                        }
                    }
                }
            }
            if (state.busy || contacts.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = VaultColors.Accent) }
            if (state.active && !state.connected) item {
                JamNotice(icon = Icons.Default.Info, text = stringResource(R.string.jams_reconnecting), tint = VaultColors.Accent)
            } else if (state.active && !state.hostOnline) item {
                JamNotice(icon = Icons.Default.Info, text = stringResource(R.string.jams_host_offline), tint = VaultColors.TextSecondary)
            }
            item { JamRoomStage(state, onInvite = { if (state.active) invite() else jams.createRoom() }, onMember = { if (it != state.uid) person = it }) }
            if (!state.active) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.jams_lobby_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = VaultColors.TextPrimary)
                        Text(stringResource(R.string.jams_description), style = MaterialTheme.typography.bodyMedium, color = VaultColors.TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = jams::createRoom, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VaultColors.Accent, contentColor = VaultColors.OnAccent)) {
                            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.jams_create), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { showJoin = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultColors.TextPrimary)) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.jams_join_link))
                        }
                    }
                }
            } else {
                item { JamNowPlaying(state, jams) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = ::invite, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultColors.TextPrimary)) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.jams_invite_people))
                        }
                        Text(stringResource(R.string.jams_shared_controls), style = MaterialTheme.typography.bodySmall, color = VaultColors.TextTertiary)
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.jams_queue), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = VaultColors.TextPrimary)
                            if (state.songs.isNotEmpty()) Text(stringResource(R.string.jams_members, state.memberCount), style = MaterialTheme.typography.labelSmall, color = VaultColors.TextSecondary)
                        }
                        Text("${state.songs.size}", style = MaterialTheme.typography.labelLarge, color = VaultColors.TextSecondary)
                        IconButton(onClick = { showSongs = true }) { Icon(Icons.Default.Add, stringResource(R.string.jams_add_music), tint = VaultColors.Accent) }
                    }
                    if (state.songs.isEmpty()) {
                        OutlinedButton(onClick = { showSongs = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp), shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultColors.TextPrimary)) {
                            Icon(VaultIcons.LibraryMusic, null, tint = VaultColors.Accent); Spacer(Modifier.width(10.dp)); Text(stringResource(R.string.jams_add_music))
                        }
                    }
                }
                itemsIndexed(state.songs, key = { _, song -> song.key }) { index, song ->
                    val current = song.key == state.playback.songKey
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (current) VaultColors.AccentSoft else VaultColors.Surface1)
                        .border(1.dp, if (current) VaultColors.Accent.copy(alpha = .55f) else VaultColors.Divider, RoundedCornerShape(16.dp))
                        .clickable(enabled = !state.busy && state.connected) { jams.playSong(song.key) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((index + 1).toString(), modifier = Modifier.width(22.dp), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium, color = if (current) VaultColors.Accent else VaultColors.TextTertiary)
                        AsyncImage("https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg", null,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                                color = if (current) VaultColors.Accent else VaultColors.TextPrimary)
                            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = VaultColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        if (current) Icon(VaultIcons.GraphicEq, null, tint = VaultColors.Accent)
                        IconButton(onClick = { onFavorite(song.track()) }) {
                            Icon(if (song.track().id in favoriteIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                stringResource(R.string.jams_like), tint = if (song.track().id in favoriteIds) VaultColors.Accent else VaultColors.TextSecondary)
                        }
                        if (playlists.isNotEmpty()) Box {
                            var choosePlaylist by remember(song.key) { mutableStateOf(false) }
                            IconButton(onClick = { choosePlaylist = true }) { Icon(Icons.Default.Add, stringResource(R.string.jams_add_local_playlist), tint = VaultColors.TextSecondary) }
                            DropdownMenu(expanded = choosePlaylist, onDismissRequest = { choosePlaylist = false }) {
                                playlists.forEach { playlist -> DropdownMenuItem(text = { Text(playlist.title) }, onClick = {
                                    onAddToPlaylist(song.track(), playlist.id); choosePlaylist = false
                                }) }
                            }
                        }
                        IconButton(enabled = !state.busy && state.connected, onClick = { jams.removeSong(song.key) }) { Icon(Icons.Default.Close, stringResource(R.string.jams_remove), modifier = Modifier.size(18.dp), tint = VaultColors.TextSecondary) }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.jams_friends), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = VaultColors.TextPrimary)
                    TextButton(onClick = { showPeople = true }) { Text(stringResource(R.string.jams_view_all), color = VaultColors.Accent) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(70.dp).clickable(enabled = !contacts.busy) { friends.shareFriendLink() }) {
                            Box(Modifier.size(54.dp).border(1.dp, VaultColors.Divider, CircleShape).background(VaultColors.Surface1, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = VaultColors.Accent) }
                            Spacer(Modifier.height(6.dp)); Text(stringResource(R.string.jams_add_friend), style = MaterialTheme.typography.labelSmall, color = VaultColors.TextSecondary, maxLines = 1)
                        }
                    }
                    items(contacts.friends, key = { it }) { uid -> JamAvatar(uid, guestLabel(uid), false, false, onClick = { person = uid }) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp))
    }
    if (showJoin) AlertDialog(onDismissRequest = { showJoin = false }, title = { Text(stringResource(R.string.jams_join)) },
        text = { OutlinedTextField(invitation, { invitation = it }, label = { Text(stringResource(R.string.jams_six_digit_code)) }, singleLine = true) },
        confirmButton = { TextButton(enabled = invitation.isNotBlank() && !state.busy, onClick = { jams.joinRoom(invitation); showJoin = false }) { Text(stringResource(R.string.jams_join)) } },
        dismissButton = { TextButton(onClick = { showJoin = false }) { Text(stringResource(R.string.jams_cancel)) } })
    if (showSongs) JamSongPicker(searchSongs, selected, trackFeedback, jams::addAndPlay, jams::addTrack) { showSongs = false }
    if (showPeople) ModalBottomSheet(onDismissRequest = { showPeople = false }, containerColor = VaultColors.Surface1) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text(stringResource(R.string.jams_friends), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            item { Button(enabled = !contacts.busy, onClick = friends::shareFriendLink, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.jams_add_friend)) } }
            items(contacts.invitations, key = { "invite:${it.fromUid}" }) { invitation ->
                ContactRow(invitation.fromUid, stringResource(R.string.jams_invites_you)) {
                    TextButton(onClick = { showPeople = false; onOpenRoom(invitation.roomCode); friends.dismissInvite(invitation.fromUid) }, enabled = !state.busy) { Text(stringResource(R.string.jams_join)) }
                    IconButton(onClick = { friends.dismissInvite(invitation.fromUid) }) { Icon(Icons.Default.Close, stringResource(R.string.jams_decline)) }
                }
            }
            if (contacts.requests.isNotEmpty()) item { Text(stringResource(R.string.jams_requests), color = VaultColors.TextSecondary, style = MaterialTheme.typography.labelLarge) }
            items(contacts.requests, key = { "request:$it" }) { uid ->
                ContactRow(uid, null) {
                    IconButton(enabled = !contacts.busy, onClick = { friends.accept(uid) }) { Icon(Icons.Default.Check, stringResource(R.string.jams_accept), tint = VaultColors.Accent) }
                    IconButton(enabled = !contacts.busy, onClick = { friends.reject(uid) }) { Icon(Icons.Default.Close, stringResource(R.string.jams_decline)) }
                }
            }
            items(contacts.friends, key = { "friend:$it" }) { uid ->
                ContactRow(uid, null) {
                    if (state.active && uid !in state.members) TextButton(enabled = !contacts.busy, onClick = { friends.inviteToRoom(uid, state.roomCode!!) }) { Text(stringResource(R.string.jams_invite)) }
                    IconButton(onClick = { person = uid }) { Icon(Icons.Default.MoreVert, stringResource(R.string.jams_friend_options)) }
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
    person?.let { uid ->
        AlertDialog(onDismissRequest = { person = null }, icon = { JamAvatar(uid, "", false, uid in state.members) {} },
            title = { Text(guestLabel(uid)) }, confirmButton = {
                if (uid in contacts.friends) {
                    if (state.active && uid !in state.members) TextButton(onClick = { friends.inviteToRoom(uid, state.roomCode!!); person = null }) { Text(stringResource(R.string.jams_invite)) }
                    else TextButton(onClick = { friends.remove(uid); person = null }) { Text(stringResource(R.string.jams_remove_friend)) }
                } else if (state.active) TextButton(enabled = !contacts.busy, onClick = { friends.requestFromRoom(uid, state.roomCode!!); person = null }) { Text(stringResource(R.string.jams_add_friend)) }
            }, dismissButton = { TextButton(onClick = { person = null }) { Text(stringResource(R.string.jams_cancel)) } })
    }
    if (leaveConfirmation) AlertDialog(onDismissRequest = { leaveConfirmation = false }, title = { Text(stringResource(if (state.isHost) R.string.jams_close_confirm else R.string.jams_leave)) },
        confirmButton = { TextButton(onClick = { jams.leave(); leaveConfirmation = false }) { Text(stringResource(if (state.isHost) R.string.jams_close else R.string.jams_leave)) } },
        dismissButton = { TextButton(onClick = { leaveConfirmation = false }) { Text(stringResource(R.string.jams_cancel)) } })
}

@Composable
private fun JamNotice(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VaultColors.Surface1)
            .border(1.dp, VaultColors.Divider, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = VaultColors.TextSecondary)
    }
}

@Composable
private fun ContactRow(uid: String, subtitle: String?, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        JamFace(uid, Modifier.size(42.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(guestLabel(uid), fontWeight = FontWeight.SemiBold); subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VaultColors.TextSecondary) } }
        actions()
    }
}
private fun guestLabel(uid: String) = "@" + uid.takeLast(6).lowercase()

@Composable
internal fun JamRoomStage(state: JamState, onInvite: () -> Unit, onMember: (String) -> Unit) {
    val self = state.uid ?: state.installationUid
    val people = (listOf(self) + state.members.filterNot { it == self }).distinct()
    val visible = people.take(8)
    val seats = visible.size.coerceAtLeast(4)
    BoxWithConstraints(Modifier.fillMaxWidth().height(278.dp).clip(RoundedCornerShape(28.dp))
        .background(Brush.verticalGradient(listOf(VaultColors.Surface2, VaultColors.Surface1)))
        .border(1.dp, VaultColors.Divider, RoundedCornerShape(28.dp))) {
        val width = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, 128.dp.toPx())
            drawOval(VaultColors.Surface3.copy(alpha = .55f), Offset(size.width * .065f, 61.dp.toPx()), Size(size.width * .87f, 142.dp.toPx()))
            drawOval(VaultColors.Accent.copy(alpha = .22f), Offset(size.width * .065f, 61.dp.toPx()), Size(size.width * .87f, 142.dp.toPx()), style = Stroke(1.dp.toPx()))
            repeat(3) { i ->
                val y = (90 + i * 31).dp.toPx()
                drawLine(VaultColors.Divider.copy(alpha = .55f), Offset(size.width * .15f, y), Offset(size.width * .85f, y), 1.dp.toPx())
            }
            drawCircle(VaultColors.Surface1, 49.dp.toPx(), center)
            drawCircle(VaultColors.Accent.copy(alpha = .35f), 49.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        }
        Surface(Modifier.align(Alignment.TopStart).padding(16.dp), shape = RoundedCornerShape(50), color = VaultColors.Background.copy(alpha = .5f)) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Default.Person, null, modifier = Modifier.size(13.dp), tint = VaultColors.TextSecondary)
                Text(people.size.toString(), style = MaterialTheme.typography.labelMedium, color = VaultColors.TextSecondary)
            }
        }
        val song = state.songs.firstOrNull { it.key == state.playback.songKey }
        Box(Modifier.offset(x = width / 2 - 38.dp, y = 90.dp).size(76.dp).clip(CircleShape).background(VaultColors.Background), contentAlignment = Alignment.Center) {
            if (song != null) AsyncImage("https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg", null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Icon(VaultIcons.Album, null, modifier = Modifier.size(44.dp), tint = VaultColors.Accent)
            Box(Modifier.size(11.dp).background(VaultColors.Surface1, CircleShape).border(1.dp, VaultColors.Accent, CircleShape))
        }
        repeat(seats) { index ->
            val angle = Math.toRadians(90.0 + index * (360.0 / seats))
            val x = width / 2 + width * (.35f * cos(angle).toFloat()) - 34.dp
            val y = (128 + 80 * sin(angle)).dp - 29.dp
            val uid = visible.getOrNull(index)
            if (uid != null) JamAvatar(uid, if (uid == self) stringResource(R.string.jams_you) else guestLabel(uid), uid == self,
                state.connected && state.active, Modifier.offset(x, y)) { onMember(uid) }
            else Column(Modifier.offset(x, y).width(68.dp).clickable(onClick = onInvite), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(54.dp).border(1.dp, VaultColors.Divider, CircleShape).background(VaultColors.Surface1.copy(alpha = .6f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, stringResource(R.string.jams_invite), tint = VaultColors.TextTertiary)
                }
            }
        }
        if (people.size > 8) Text("+${people.size - 8}", Modifier.align(Alignment.TopEnd).padding(18.dp), color = VaultColors.Accent)
    }
}

@Composable
private fun JamAvatar(uid: String, label: String, self: Boolean, online: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.width(68.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(58.dp)) {
            JamFace(uid, Modifier.size(54.dp).align(Alignment.Center).then(if (self) Modifier.border(2.dp, VaultColors.Accent, CircleShape).padding(3.dp) else Modifier))
            if (online) Box(Modifier.align(Alignment.BottomEnd).padding(2.dp).size(11.dp).background(Color(0xFF9AB88B), CircleShape).border(2.dp, VaultColors.Surface2, CircleShape))
        }
        if (label.isNotEmpty()) { Spacer(Modifier.height(4.dp)); Text(label, style = MaterialTheme.typography.labelSmall, color = if (self) VaultColors.Accent else VaultColors.TextSecondary, maxLines = 1) }
    }
}

@Composable
private fun JamFace(uid: String, modifier: Modifier = Modifier) {
    val tone = VaultColors.SpineAccents[uid.hashCode().ushr(1) % VaultColors.SpineAccents.size]
    Canvas(modifier.clip(CircleShape).background(tone.copy(alpha = .18f).compositeOver(VaultColors.Surface1))) {
        val w = size.width
        drawCircle(tone, w * .18f, Offset(w * .5f, w * .37f))
        drawOval(tone, Offset(w * .19f, w * .6f), Size(w * .62f, w * .5f))
        drawCircle(VaultColors.Surface1, w * .018f, Offset(w * .44f, w * .36f))
        drawCircle(VaultColors.Surface1, w * .018f, Offset(w * .56f, w * .36f))
    }
}

@Composable
private fun JamNowPlaying(state: JamState, jams: JamsController) {
    val song = state.songs.firstOrNull { it.key == state.playback.songKey }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(VaultColors.Surface1)
        .border(1.dp, VaultColors.Divider, RoundedCornerShape(24.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(66.dp).clip(RoundedCornerShape(16.dp)).background(VaultColors.Surface2), contentAlignment = Alignment.Center) {
                if (song != null) AsyncImage("https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg", null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                else Icon(VaultIcons.Album, null, modifier = Modifier.size(32.dp), tint = VaultColors.Accent)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(song?.title ?: stringResource(R.string.jams_ready_to_listen), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = VaultColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (song != null) Text(song.artist, color = VaultColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val statusText = stringResource(
                        when {
                            !state.connected -> R.string.jams_connecting
                            state.playback.buffering -> R.string.jams_preparing_track
                            state.playback.playing -> R.string.jams_playing
                            else -> R.string.jams_paused
                        }
                    )
                    val activePlayback = state.connected && state.playback.playing && !state.playback.buffering
                    Surface(shape = RoundedCornerShape(50), color = if (activePlayback) VaultColors.AccentSoft else VaultColors.Surface2) {
                        Text(statusText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            color = if (activePlayback) VaultColors.Accent else VaultColors.TextSecondary,
                            fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp, maxLines = 1)
                    }
                    if (state.connected) {
                        Box(Modifier.size(6.dp).background(if (state.slowNetwork) VaultColors.Accent else Color(0xFF9AB88B), CircleShape))
                        Text(stringResource(if (state.slowNetwork) R.string.jams_sync_slow else R.string.jams_sync_ok),
                            style = MaterialTheme.typography.labelSmall, color = VaultColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = !state.busy && state.connected && state.songs.isNotEmpty(), onClick = jams::previous) { Icon(VaultIcons.SkipPrevious, stringResource(R.string.jams_previous), tint = VaultColors.TextPrimary) }
            Spacer(Modifier.width(14.dp))
            FilledIconButton(onClick = jams::toggle, enabled = state.connected && state.songs.isNotEmpty(), modifier = Modifier.size(60.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = VaultColors.Accent, contentColor = VaultColors.OnAccent)) {
                Icon(if (state.playback.playing) VaultIcons.Pause else Icons.Default.PlayArrow, stringResource(if (state.playback.playing) R.string.jams_pause else R.string.jams_play), modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(14.dp))
            IconButton(enabled = !state.busy && state.connected && state.songs.isNotEmpty(), onClick = jams::next) { Icon(VaultIcons.SkipNext, stringResource(R.string.jams_next), tint = VaultColors.TextPrimary) }
            if (state.audioError) IconButton(onClick = jams::retryAudio) { Icon(Icons.Default.Refresh, stringResource(R.string.jams_retry_audio), tint = VaultColors.Error) }
        }
        if (state.playback.buffering && state.memberCount > 1) {
            Text(stringResource(R.string.jams_ready_progress, state.readyCount, state.memberCount),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall, color = VaultColors.TextSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JamSongPicker(searchSongs: suspend (String) -> List<Track>, selected: Track?, feedback: Map<String, JamTrackFeedback>, play: (Track) -> Unit, add: (Track) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        results = emptyList(); failed = false
        if (query.trim().length < 2) { searching = false; return@LaunchedEffect }
        searching = true
        delay(350)
        try { results = searchSongs(query) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { searching = false }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VaultColors.Surface1) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.85f).padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.jams_add_music), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.jams_search_music)) }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(16.dp))
            if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val visible = if (query.isBlank()) listOfNotNull(selected) else results
                items(visible, key = { it.id }) { track ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { play(track) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(track.coverUri, null, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(track.artistName, style = MaterialTheme.typography.bodySmall, color = VaultColors.TextSecondary) }
                        when (feedback[track.id]?.status) {
                            JamTrackStatus.LOADING -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            JamTrackStatus.ADDED -> Icon(Icons.Default.Check, stringResource(R.string.jams_track_added), tint = VaultColors.Accent)
                            else -> IconButton(onClick = { add(track) }) { Icon(Icons.Default.Add, stringResource(R.string.jams_add_music)) }
                        }
                    }
                }
                if (failed) item { Text(stringResource(R.string.jams_search_failed), color = VaultColors.Error) }
            }
        }
    }
}
