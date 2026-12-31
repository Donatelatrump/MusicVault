package com.musicvault.app.ui

import com.musicvault.app.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicvault.app.ui.theme.VaultColors
import com.musicvault.app.ui.theme.VaultFonts
import com.musicvault.app.ui.theme.VaultIcons

@Composable
internal fun SettingsScreen(
    vm: MusicVaultViewModel,
    appUpdates: com.musicvault.app.updates.AppUpdateViewModel,
    crossfadeSeconds: Int,
    playerStyle: String,
    appDesign: String,
    downloadDirLabel: String,
    spotifyConnected: Boolean,
    spotifyBusy: Boolean,
    onCrossfadeChange: (Int) -> Unit,
    onPlayerStyleChange: (String) -> Unit,
    onAppDesignChange: (String) -> Unit,
    onPickDownloadFolder: () -> Unit,
    onUseInternalFolder: () -> Unit,
    onConnectSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onClose: () -> Unit
) {
    var tool by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val offline by vm.offlineMode.collectAsState()
    if (tool != null) {
        androidx.activity.compose.BackHandler { tool = null }
        when (tool) {
            "library" -> LibraryManagementScreen { tool = null }
            "playback" -> PlaybackToolsScreen { tool = null }
            "providers" -> ProviderToolsScreen { tool = null }
        }
        return
    }
    val hybrid = LocalHybridDesign.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (hybrid) 16.dp else 20.dp, vertical = if (hybrid) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (hybrid) 12.dp else 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_atras_0e715a), tint = VaultColors.TextPrimary) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_ajustes_9751f8), color = VaultColors.TextPrimary, fontSize = if (hybrid) 24.sp else 26.sp, fontWeight = FontWeight.Bold, fontFamily = VaultFonts.Display, letterSpacing = (-0.75).sp)
                Text(stringResource(R.string.ui_settings_subtitle), color = VaultColors.TextSecondary, fontSize = 12.sp)
            }
        }
        AppUpdateSettings(appUpdates)
        SettingsSection(stringResource(R.string.ui_conexion_y_herramientas_baa597), icon = Icons.Default.Settings) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Text(stringResource(R.string.ui_modo_sin_conexion_f73a84), modifier = Modifier.weight(1f), color = VaultColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = offline,
                    onCheckedChange = vm::setOfflineMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VaultColors.OnAccent,
                        checkedTrackColor = VaultColors.Accent,
                        uncheckedThumbColor = VaultColors.TextSecondary,
                        uncheckedTrackColor = VaultColors.Surface3,
                        uncheckedBorderColor = VaultColors.Divider
                    )
                )
            }
            SettingsActionRow(VaultIcons.GraphicEq, stringResource(R.string.ui_reproduccion_y_chromecast_1abd2c)) { tool = "playback" }
            SettingsActionRow(VaultIcons.FolderOpen, stringResource(R.string.ui_almacenamiento_m3u_y_respaldos_59647b)) { tool = "library" }
            SettingsActionRow(VaultIcons.LibraryMusic, stringResource(R.string.ui_proveedores_fallos_y_listenbrainz_801ea2)) { tool = "providers" }
        }
        SettingsSection(stringResource(R.string.ui_apariencia_0f2c3a), icon = Icons.Default.Home) {
            SettingsSubtitle(stringResource(R.string.ui_diseno_de_la_aplicacion_c99ac9))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StyleOption(
                    title = stringResource(R.string.ui_hibrido_9cb40a),
                    description = stringResource(R.string.ui_mas_claro_compacto_y_facil_de_recorrer_c1cb4d),
                    icon = Icons.Default.Home,
                    selected = appDesign == APP_DESIGN_HYBRID,
                    onClick = { onAppDesignChange(APP_DESIGN_HYBRID) },
                    modifier = Modifier.fillMaxWidth()
                )
                StyleOption(
                    title = stringResource(R.string.ui_clasico_5fff0e),
                    description = stringResource(R.string.ui_restaura_la_apariencia_anterior_de_musicvault_f239b1),
                    icon = VaultIcons.LibraryMusic,
                    selected = appDesign == APP_DESIGN_CLASSIC,
                    onClick = { onAppDesignChange(APP_DESIGN_CLASSIC) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = VaultColors.Divider)
            Spacer(Modifier.height(14.dp))
            SettingsSubtitle(stringResource(R.string.ui_estilo_del_reproductor_43172e))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StyleOption(
                    title = stringResource(R.string.ui_tornamesa_vinilo_d11d6f),
                    description = stringResource(R.string.ui_disco_giratorio_con_brazo_control_de_rpm_y_har_6f62f0),
                    icon = VaultIcons.Album,
                    selected = playerStyle == "vinyl",
                    onClick = { onPlayerStyleChange("vinyl") },
                    modifier = Modifier.fillMaxWidth()
                )
                StyleOption(
                    title = stringResource(R.string.ui_visualizador_circular_9a3ecc),
                    description = stringResource(R.string.ui_portada_central_rodeada_por_anillos_de_graves_f92ccd),
                    icon = VaultIcons.GraphicEq,
                    selected = playerStyle == "circular",
                    onClick = { onPlayerStyleChange("circular") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        SettingsSection(stringResource(R.string.ui_reproduccion_5e88a8), icon = Icons.Default.PlayArrow) {
            // Keep the drag value local so a 60 Hz gesture never recomposes the whole
            // app (crossfadeSeconds feeds the root state combine) nor hits prefs.
            var dragValue by remember { mutableStateOf<Float?>(null) }
            val shownSeconds = dragValue?.toInt() ?: crossfadeSeconds
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ui_crossfade_00acfc), modifier = Modifier.weight(1f), color = VaultColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Surface(shape = RoundedCornerShape(50), color = VaultColors.AccentSoft) {
                    Text(
                        if (shownSeconds == 0) "OFF" else "${shownSeconds}s",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        color = VaultColors.Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = VaultFonts.Mono
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Slider(
                value = dragValue ?: crossfadeSeconds.toFloat(),
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    dragValue?.toInt()?.let(onCrossfadeChange)
                    dragValue = null
                },
                valueRange = 0f..12f,
                steps = 11,
                colors = SliderDefaults.colors(thumbColor = VaultColors.Accent, activeTrackColor = VaultColors.Accent, inactiveTrackColor = VaultColors.Surface3),
                modifier = Modifier.fillMaxWidth()
            )
        }
        SettingsSection(stringResource(R.string.ui_almacenamiento_a825b8), icon = VaultIcons.FolderOpen) {
            SettingsSubtitle(stringResource(R.string.ui_ruta_de_descargas_5cb409))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VaultColors.Background.copy(alpha = .4f))
                    .border(1.dp, VaultColors.Divider, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(VaultIcons.FolderOpen, null, tint = VaultColors.Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(downloadDirLabel, color = VaultColors.Accent, fontSize = 12.sp, fontFamily = VaultFonts.Mono, maxLines = 2)
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onPickDownloadFolder,
                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VaultColors.Accent, contentColor = VaultColors.OnAccent),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(VaultIcons.FolderOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ui_elegir_carpeta_6df387), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onUseInternalFolder,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultColors.TextPrimary)
            ) {
                Text(stringResource(R.string.ui_usar_carpeta_interna_782032), fontSize = 13.sp)
            }
        }
        LibraryToolsSettings()
        SettingsSection(stringResource(R.string.ui_spotify_d41904), icon = Icons.Default.Person) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(if (spotifyConnected) Color(0xFF1DB954) else VaultColors.TextTertiary, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (spotifyConnected) stringResource(R.string.ui_cuenta_conectada_en_este_dispositivo_0995f6) else stringResource(R.string.ui_spotify_no_esta_conectado_cdb07a),
                    color = VaultColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            if (spotifyConnected) {
                OutlinedButton(
                    onClick = onDisconnectSpotify,
                    enabled = !spotifyBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultColors.TextPrimary)
                ) { Text(stringResource(R.string.ui_desconectar_spotify_547c56), fontSize = 13.sp) }
            } else {
                Button(
                    onClick = onConnectSpotify,
                    enabled = !spotifyBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VaultColors.Accent,
                        contentColor = VaultColors.OnAccent
                    )
                ) { Text(stringResource(R.string.ui_conectar_spotify_ed2de8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsSubtitle(title: String) {
    Text(title, color = VaultColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun SettingsActionRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape)
            .background(VaultColors.Background.copy(alpha = .4f))
            .border(1.dp, VaultColors.Divider, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(VaultColors.AccentSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = VaultColors.Accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(title, modifier = Modifier.weight(1f), color = VaultColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = VaultColors.TextTertiary, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun SettingsSection(title: String, icon: ImageVector? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val hybrid = LocalHybridDesign.current
    val shape = RoundedCornerShape(if (hybrid) 20.dp else 14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (hybrid) VaultColors.Surface2 else VaultColors.Surface1)
            .border(1.dp, VaultColors.Divider, shape)
            .padding(if (hybrid) 18.dp else 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, null, tint = VaultColors.Accent, modifier = Modifier.size(16.dp))
            Text(title, color = VaultColors.Accent, fontSize = 10.sp, fontFamily = VaultFonts.Mono, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/** Selectable row for appearance and player-style settings. */
@Composable
private fun StyleOption(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .clip(shape)
            .background(if (selected) VaultColors.AccentSoft else VaultColors.Background.copy(alpha = .4f))
            .border(1.dp, if (selected) VaultColors.Accent else VaultColors.Divider, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (selected) VaultColors.Accent.copy(alpha = .18f) else VaultColors.Surface2), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (selected) VaultColors.Accent else VaultColors.TextSecondary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = VaultColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(description, color = if (selected) VaultColors.TextSecondary else VaultColors.TextTertiary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        if (selected) {
            Icon(Icons.Default.Check, null, tint = VaultColors.Accent, modifier = Modifier.size(18.dp))
        } else {
            Box(Modifier.size(18.dp).border(1.5.dp, VaultColors.Divider, CircleShape))
        }
    }
}
