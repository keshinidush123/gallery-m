package com.example.ui.albums

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.repo.GalleryRepository
import com.example.domain.model.Album
import com.example.domain.model.AlbumSortOrder
import com.example.ui.components.AlbumCard
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.FloatingPillDark
import com.example.ui.theme.FloatingPillLight
import com.example.ui.theme.QuickSheetDark
import com.example.ui.theme.QuickSheetLight
import com.example.ui.theme.StudioBadgeRed

enum class QuickActionTarget {
    VIDEOS, FAVOURITES, RECENT, SHOT_TYPES, PRIVATE_ALBUM, RECYCLE_BIN, SETTINGS, STUDIO,
    AUDIO, VIDEO_TO_AUDIO, COMPRESSOR, FILE_MANAGER
}

@Composable
fun AlbumsScreen(
    albums: List<Album>,
    sortOrder: AlbumSortOrder,
    isListMode: Boolean,
    showHidden: Boolean,
    audioCount: Int = 0,
    fileCount: Int = 0,
    onSelectAlbum: (Album) -> Unit,
    onCreateAlbum: (String) -> Unit,
    onChangeSortOrder: (AlbumSortOrder) -> Unit,
    onToggleListMode: () -> Unit,
    onToggleShowHidden: () -> Unit,
    onOpenSearch: () -> Unit,
    onQuickAction: (QuickActionTarget) -> Unit,
    showQuickSheetExternal: Boolean = false,
    onQuickSheetChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    var showCreateDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var showOverflow by remember { mutableStateOf(false) }
    var internalQuickSheet by remember { mutableStateOf(false) }
    val showQuickSheet = showQuickSheetExternal || internalQuickSheet

    fun setQuickSheet(open: Boolean) {
        internalQuickSheet = open
        onQuickSheetChange(open)
    }

    val essential = remember(albums) { albums.filter { it.isSmart } }
    val others = remember(albums) { albums.filter { !it.isSmart } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // One UI 7 Top Row: Floating frosted pill (+ · Search · Overflow) aligned top-right
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.albums_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = if (isLight) 0.94f else 0.92f),
                    shadowElevation = 3.dp,
                    modifier = Modifier.border(
                        width = 0.75.dp,
                        color = if (isLight) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(999.dp)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        IconButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("create_album_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_add_album),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("albums_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.action_search),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box {
                            IconButton(onClick = { showOverflow = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.action_more),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isListMode) stringResource(R.string.albums_view_grid) else stringResource(R.string.albums_view_list)) },
                                    onClick = { showOverflow = false; onToggleListMode() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (sortOrder == AlbumSortOrder.NAME) "✓ Sort by name" else stringResource(R.string.albums_sort_name)) },
                                    onClick = { showOverflow = false; onChangeSortOrder(AlbumSortOrder.NAME) }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (sortOrder == AlbumSortOrder.COUNT) "✓ Sort by count" else stringResource(R.string.albums_sort_count)) },
                                    onClick = { showOverflow = false; onChangeSortOrder(AlbumSortOrder.COUNT) }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (showHidden) "✓ ${stringResource(R.string.albums_show_hidden)}" else stringResource(R.string.albums_show_hidden)) },
                                    onClick = { showOverflow = false; onToggleShowHidden() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.albums_quick_actions)) },
                                    onClick = { showOverflow = false; setQuickSheet(true) }
                                )
                            }
                        }
                    }
                }
            }

            if (albums.isEmpty()) {
                EmptyStateView(
                    title = stringResource(R.string.albums_empty_title),
                    subtitle = stringResource(R.string.albums_empty_subtitle),
                    actionLabel = stringResource(R.string.action_add_album),
                    onAction = { showCreateDialog = true }
                )
            } else if (isListMode) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "hdr_essential") {
                        SectionTitle(stringResource(R.string.albums_essential))
                    }
                    item(key = "tools_files_section") {
                        AlbumsToolsSection(
                            audioCount = audioCount,
                            fileCount = fileCount,
                            onAction = onQuickAction
                        )
                    }
                    items(essential, key = { it.id }, contentType = { "album_row" }) { album ->
                        AlbumListRow(album = album, onClick = { onSelectAlbum(album) })
                    }
                    if (others.isNotEmpty()) {
                        item(key = "hdr_others") {
                            Spacer(Modifier.height(8.dp))
                            SectionTitle(stringResource(R.string.albums_my_albums))
                        }
                        items(others, key = { it.id }, contentType = { "album_row" }) { album ->
                            AlbumListRow(album = album, onClick = { onSelectAlbum(album) })
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().testTag("albums_grid")
                ) {
                    item(key = "hdr_essential", span = { GridItemSpan(2) }) {
                        SectionTitle(stringResource(R.string.albums_essential))
                    }
                    item(key = "tools_files_section_grid", span = { GridItemSpan(2) }) {
                        AlbumsToolsSection(
                            audioCount = audioCount,
                            fileCount = fileCount,
                            onAction = onQuickAction
                        )
                    }
                    items(essential, key = { it.id }, contentType = { "album_card" }) { album ->
                        AlbumCard(album = album, onClick = { onSelectAlbum(album) })
                    }
                    if (others.isNotEmpty()) {
                        item(key = "hdr_others", span = { GridItemSpan(2) }) {
                            Spacer(Modifier.height(4.dp))
                            SectionTitle(stringResource(R.string.albums_my_albums))
                        }
                        items(others, key = { it.id }, contentType = { "album_card" }) { album ->
                            AlbumCard(album = album, onClick = { onSelectAlbum(album) })
                        }
                    }
                }
            }
        }

        // Subtle Quick Actions trigger pill resting neatly above the bottom floating nav bar
        AnimatedVisibility(
            visible = !showQuickSheet,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 84.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isLight) 0.94f else 0.92f),
                shadowElevation = 5.dp,
                modifier = Modifier
                    .size(48.dp)
                    .border(
                        0.75.dp,
                        if (isLight) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f),
                        CircleShape
                    )
                    .clip(CircleShape)
                    .clickable { setQuickSheet(true) }
                    .testTag("quick_actions_pill")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = stringResource(R.string.albums_quick_actions),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        // Dim scrim when floating 8-icon Quick Actions sheet is open
        AnimatedVisibility(
            visible = showQuickSheet,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isLight) 0.14f else 0.4f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { setQuickSheet(false) }
            )
        }

        // Signature One UI 7 Floating Frosted 8-Icon Quick Actions Sheet (Screenshot 2!)
        AnimatedVisibility(
            visible = showQuickSheet,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            QuickActionsFloatingCard(
                isLight = isLight,
                onAction = { target ->
                    setQuickSheet(false)
                    onQuickAction(target)
                }
            )
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.albums_create_title)) },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text(stringResource(R.string.albums_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newAlbumName.isNotBlank()) {
                            onCreateAlbum(newAlbumName.trim())
                            newAlbumName = ""
                            showCreateDialog = false
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun QuickActionsFloatingCard(
    isLight: Boolean,
    onAction: (QuickActionTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.8.dp,
                color = if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(30.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 22.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickCircleItem(
                    icon = Icons.Outlined.SmartDisplay,
                    label = stringResource(R.string.album_videos),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.VIDEOS) },
                    modifier = Modifier.weight(1f)
                )
                QuickCircleItem(
                    icon = Icons.Outlined.FavoriteBorder,
                    label = stringResource(R.string.album_favourites),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.FAVOURITES) },
                    modifier = Modifier.weight(1f)
                )
                QuickCircleItem(
                    icon = Icons.Outlined.Schedule,
                    label = stringResource(R.string.album_recent),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.RECENT) },
                    modifier = Modifier.weight(1f)
                )
                QuickCircleItem(
                    icon = Icons.Outlined.CameraAlt,
                    label = stringResource(R.string.album_shot_types),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.SHOT_TYPES) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickCircleItem(
                    icon = Icons.Outlined.Lock,
                    label = stringResource(R.string.album_private),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.PRIVATE_ALBUM) },
                    modifier = Modifier.weight(1f)
                )
                QuickCircleItem(
                    icon = Icons.Outlined.DeleteOutline,
                    label = stringResource(R.string.album_recycle_bin),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.RECYCLE_BIN) },
                    modifier = Modifier.weight(1f)
                )
                QuickCircleItem(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.album_settings),
                    isLight = isLight,
                    onClick = { onAction(QuickActionTarget.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
                QuickCircleItem(
                    icon = Icons.Rounded.MovieFilter,
                    label = stringResource(R.string.album_studio),
                    isLight = isLight,
                    isStudioAccent = true,
                    onClick = { onAction(QuickActionTarget.STUDIO) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickMiniPill(
                    icon = Icons.Rounded.MusicNote,
                    label = stringResource(R.string.album_audio),
                    onClick = { onAction(QuickActionTarget.AUDIO) },
                    modifier = Modifier.weight(1f).testTag("quick_action_audio")
                )
                QuickMiniPill(
                    icon = Icons.Rounded.GraphicEq,
                    label = "To Audio",
                    onClick = { onAction(QuickActionTarget.VIDEO_TO_AUDIO) },
                    modifier = Modifier.weight(1f).testTag("quick_action_video_to_audio")
                )
                QuickMiniPill(
                    icon = Icons.Rounded.Compress,
                    label = "Compress",
                    onClick = { onAction(QuickActionTarget.COMPRESSOR) },
                    modifier = Modifier.weight(1f).testTag("quick_action_compressor")
                )
                QuickMiniPill(
                    icon = Icons.Rounded.FolderOpen,
                    label = "Files",
                    onClick = { onAction(QuickActionTarget.FILE_MANAGER) },
                    modifier = Modifier.weight(1f).testTag("quick_action_file_manager")
                )
            }
        }
    }
}

@Composable
private fun QuickMiniPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlbumsToolsSection(
    audioCount: Int,
    fileCount: Int,
    onAction: (QuickActionTarget) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AlbumToolTile(
                icon = Icons.Rounded.MusicNote,
                title = stringResource(R.string.album_audio),
                subtitle = if (audioCount > 0) "$audioCount tracks" else "Music & recordings",
                onClick = { onAction(QuickActionTarget.AUDIO) },
                modifier = Modifier.weight(1f).testTag("albums_audio_card")
            )
            AlbumToolTile(
                icon = Icons.Rounded.GraphicEq,
                title = stringResource(R.string.album_video_to_audio),
                subtitle = "Convert MP4 → M4A",
                onClick = { onAction(QuickActionTarget.VIDEO_TO_AUDIO) },
                modifier = Modifier.weight(1f).testTag("albums_video_to_audio_card")
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AlbumToolTile(
                icon = Icons.Rounded.Compress,
                title = stringResource(R.string.album_compressor),
                subtitle = "Photos & videos",
                onClick = { onAction(QuickActionTarget.COMPRESSOR) },
                modifier = Modifier.weight(1f).testTag("albums_compressor_card")
            )
            AlbumToolTile(
                icon = Icons.Rounded.FolderOpen,
                title = stringResource(R.string.album_file_manager),
                subtitle = if (fileCount > 0) "$fileCount · PDF, DOCX, ZIP" else "PDF, DOCX, ZIP & more",
                onClick = { onAction(QuickActionTarget.FILE_MANAGER) },
                modifier = Modifier.weight(1f).testTag("albums_file_manager_card")
            )
        }
    }
}

@Composable
private fun AlbumToolTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickCircleItem(
    icon: ImageVector,
    label: String,
    isLight: Boolean,
    isStudioAccent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("quick_action_${label.lowercase().replace(" ", "_")}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (isLight) Color(0xFFFFFFFF).copy(alpha = 0.72f)
                    else Color.White.copy(alpha = 0.08f)
                )
        ) {
            if (isStudioAccent) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(StudioBadgeRed)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun AlbumListRow(album: Album, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (album.coverUri != null) {
                    AsyncImage(
                        model = album.coverUri,
                        contentDescription = album.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(album.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.albums_item_count, album.itemCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (album.id == GalleryRepository.SMART_FAVOURITES) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(18.dp))
            }
        }
    }
}
