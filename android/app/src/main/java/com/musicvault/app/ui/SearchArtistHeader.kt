package com.musicvault.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicvault.app.R
import com.musicvault.app.catalog.CatalogArtist
import com.musicvault.app.ui.theme.VaultColors

@Composable
internal fun SearchArtistHeader(
    artist: CatalogArtist,
    loading: Boolean,
    onBack: () -> Unit,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val hybrid = LocalHybridDesign.current
    Box(
        modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(if (hybrid) 22.dp else 16.dp))
            .background(VaultColors.Surface1)
    ) {
        val portrait = artist.portraitUri
        if (!portrait.isNullOrBlank()) {
            CachedCover(
                url = portrait,
                contentDescription = artist.name,
                modifier = Modifier.fillMaxSize(),
                targetSizePx = 640,
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(VaultColors.Surface3, VaultColors.Surface1))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Person, null, tint = VaultColors.TextTertiary, modifier = Modifier.size(72.dp))
            }
        }
        // Scrims keep the title and controls legible over bright portraits.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.45f to Color.Transparent,
                        1f to VaultColors.Background.copy(alpha = 0.94f)
                    )
                )
        )
        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            shape = CircleShape,
            color = VaultColors.Background.copy(alpha = 0.55f)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(R.string.search_artist_back),
                    tint = VaultColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.search_artist_label),
                    color = VaultColors.Accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Text(
                    artist.name,
                    color = VaultColors.TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onPlay != null) {
                Spacer(Modifier.width(12.dp))
                FilledIconButton(
                    onClick = onPlay,
                    shape = CircleShape,
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = VaultColors.Accent,
                        contentColor = VaultColors.OnAccent
                    )
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        stringResource(R.string.ui_reproducir_d1a188),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
        if (loading) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(3.dp),
                color = VaultColors.Accent,
                trackColor = Color.Transparent
            )
        }
    }
}

@Composable
internal fun SearchArtistTabs(
    songsLabel: String,
    albumsLabel: String,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtistTabLabel(songsLabel, selectedTab == 0, { onSelect(0) }, Modifier.weight(1f), TextAlign.Start)
        ArtistTabLabel(albumsLabel, selectedTab == 1, { onSelect(1) }, Modifier.weight(1f), TextAlign.End)
    }
}

@Composable
private fun ArtistTabLabel(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    textAlign: TextAlign
) {
    val interaction = remember { MutableInteractionSource() }
    Text(
        label,
        modifier = modifier
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 10.dp),
        color = if (selected) VaultColors.Accent else VaultColors.TextSecondary,
        fontSize = 15.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        textAlign = textAlign,
        maxLines = 1
    )
}
