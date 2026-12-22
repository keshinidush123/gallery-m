package com.example.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.StorageStats
import com.example.ui.components.Formatters
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.VioletPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    stats: StorageStats,
    onOpenRecycleBin: () -> Unit,
    onOpenPrivateAlbum: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAboutDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            title = {
                Text(
                    text = stringResource(R.string.menu_title),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold
                )
            }
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Privacy badge card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.menu_privacy_badge),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Zero cloud upload · Zero analytics · Encrypted vault",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }

            // Storage breakdown card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.menu_storage_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = Formatters.formatFileSize(stats.totalBytes),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(12.dp))

                        val total = stats.totalBytes.coerceAtLeast(1L).toFloat()
                        val photoFrac = (stats.photoBytes / total).coerceIn(0f, 1f)
                        val videoFrac = (stats.videoBytes / total).coerceIn(0f, 1f)
                        val trashFrac = (stats.trashBytes / total).coerceIn(0f, 1f)
                        val vaultFrac = (stats.vaultBytes / total).coerceIn(0f, 1f)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if (photoFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(photoFrac).background(VioletPrimary))
                            if (videoFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(videoFrac).background(CoralAccent))
                            if (vaultFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(vaultFrac).background(Color(0xFF3E8BFF)))
                            if (trashFrac > 0.01f) Box(Modifier.fillMaxHeight().weight(trashFrac).background(Color(0xFFF5A623)))
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StorageLegendItem(VioletPrimary, "Photos (${stats.photoCount})", Formatters.formatFileSize(stats.photoBytes))
                            StorageLegendItem(CoralAccent, "Videos (${stats.videoCount})", Formatters.formatFileSize(stats.videoBytes))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StorageLegendItem(Color(0xFF3E8BFF), "Vault (${stats.vaultCount})", Formatters.formatFileSize(stats.vaultBytes))
                            StorageLegendItem(Color(0xFFF5A623), "Trash (${stats.trashCount})", Formatters.formatFileSize(stats.trashBytes))
                        }
                    }
                }
            }

            item {
                MenuActionCard(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.album_private),
                    subtitle = "${stats.vaultCount} encrypted items · PIN + Biometric",
                    onClick = onOpenPrivateAlbum
                )
            }
            item {
                MenuActionCard(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.album_recycle_bin),
                    subtitle = "${stats.trashCount} items · Restorable for 30 days",
                    onClick = onOpenRecycleBin
                )
            }
            item {
                MenuActionCard(
                    icon = Icons.Rounded.AutoAwesomeMotion,
                    title = stringResource(R.string.album_studio),
                    subtitle = "Collage, GIF, Movie & PDF maker",
                    onClick = onOpenStudio
                )
            }
            item {
                MenuActionCard(
                    icon = Icons.Rounded.Search,
                    title = stringResource(R.string.action_search),
                    subtitle = "Search filenames, albums, tags & dates",
                    onClick = onOpenSearch
                )
            }
            item {
                MenuActionCard(
                    icon = Icons.Rounded.Settings,
                    title = stringResource(R.string.album_settings),
                    subtitle = "Grid layout, theme, retention & PIN",
                    onClick = onOpenSettings
                )
            }
            item {
                MenuActionCard(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.menu_about),
                    subtitle = stringResource(R.string.settings_about_version),
                    onClick = { showAboutDialog = true }
                )
            }
        }
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(stringResource(R.string.menu_about)) },
            text = {
                Text(
                    "Gallery 1.0\n\nA fast, offline, privacy-first Android photo and video gallery. " +
                        "All browsing, smart grouping, editing, AI eraser inpainting, creation studio tools, " +
                        "and AES-256 encrypted vault storage happen exclusively on your device."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.action_done))
                }
            }
        )
    }
}

@Composable
private fun StorageLegendItem(dotColor: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun MenuActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
