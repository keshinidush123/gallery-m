package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NewLabel
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.MediaItem
import com.example.ui.theme.QuickSheetDark
import com.example.ui.theme.QuickSheetLight

enum class ContextMenuAction {
    DETAILS,
    COPY_CLIPBOARD,
    COPY_ALBUM,
    MOVE_ALBUM,
    ADD_SHARED_ALBUM,
    TOGGLE_FAVOURITE,
    ADD_TAG,
    EDIT_DATETIME,
    EDIT_LOCATION,
    SET_WALLPAPER,
    MOVE_SECURE_FOLDER,
    MOVE_PRIVATE_ALBUM,
    PRINT,
    OPEN_OTHER_WINDOW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaContextMenuSheet(
    item: MediaItem,
    onDismiss: () -> Unit,
    onAction: (ContextMenuAction) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header preview strip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp)
            ) {
                AsyncImage(
                    model = item.contentUri,
                    contentDescription = item.displayName,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Formatters.formatFileSize(item.size)} · ${item.bucketName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            val actions = listOf(
                Triple(ContextMenuAction.DETAILS, Icons.Rounded.Info, stringResource(R.string.ctx_details)),
                Triple(ContextMenuAction.COPY_CLIPBOARD, Icons.Rounded.ContentCopy, stringResource(R.string.ctx_copy_clipboard)),
                Triple(ContextMenuAction.COPY_ALBUM, Icons.Rounded.CreateNewFolder, stringResource(R.string.ctx_copy_album)),
                Triple(ContextMenuAction.MOVE_ALBUM, Icons.AutoMirrored.Rounded.DriveFileMove, stringResource(R.string.ctx_move_album)),
                Triple(ContextMenuAction.ADD_SHARED_ALBUM, Icons.Rounded.GroupAdd, stringResource(R.string.ctx_shared_album)),
                Triple(
                    ContextMenuAction.TOGGLE_FAVOURITE,
                    if (item.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (item.isFavourite) stringResource(R.string.ctx_remove_favourite) else stringResource(R.string.ctx_favourite)
                ),
                Triple(ContextMenuAction.ADD_TAG, Icons.Rounded.NewLabel, stringResource(R.string.ctx_add_tag)),
                Triple(ContextMenuAction.EDIT_DATETIME, Icons.Rounded.CalendarMonth, stringResource(R.string.ctx_edit_datetime)),
                Triple(ContextMenuAction.EDIT_LOCATION, Icons.Rounded.LocationOn, stringResource(R.string.ctx_edit_location)),
                Triple(ContextMenuAction.SET_WALLPAPER, Icons.Rounded.Wallpaper, stringResource(R.string.ctx_set_wallpaper)),
                Triple(ContextMenuAction.MOVE_SECURE_FOLDER, Icons.Rounded.Security, stringResource(R.string.ctx_move_secure_folder)),
                Triple(ContextMenuAction.MOVE_PRIVATE_ALBUM, Icons.Rounded.Lock, stringResource(R.string.ctx_move_private_album)),
                Triple(ContextMenuAction.PRINT, Icons.Rounded.Print, stringResource(R.string.ctx_print)),
                Triple(ContextMenuAction.OPEN_OTHER_WINDOW, Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.ctx_open_other_window))
            )

            actions.forEach { (action, icon, label) ->
                val enabled = when (action) {
                    ContextMenuAction.SET_WALLPAPER,
                    ContextMenuAction.PRINT -> !item.isVideo
                    else -> true
                }
                val subtitle = when (action) {
                    ContextMenuAction.ADD_SHARED_ALBUM -> "Offline mode · saves to a local album"
                    ContextMenuAction.SET_WALLPAPER -> if (item.isVideo) "Photos only" else null
                    ContextMenuAction.PRINT -> if (item.isVideo) "Photos only" else null
                    else -> null
                }
                ContextSheetRow(
                    icon = icon,
                    label = label,
                    subtitle = subtitle,
                    enabled = enabled,
                    onClick = {
                        onDismiss()
                        onAction(action)
                    },
                    modifier = Modifier.testTag("ctx_${action.name.lowercase()}")
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ContextSheetRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Frosted One UI 7 floating context menu card with subtle dotted dividers between groups,
 * used by the Viewer overflow button (Screenshot 1) and Pictures multi-select More button (Screenshot 2).
 */
@Composable
fun FloatingContextMenuCard(
    item: MediaItem,
    groups: List<List<ContextMenuAction>>,
    onSelectAction: (ContextMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val cardColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val borderColor = if (isLight) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f)
    val dividerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cardColor,
        shadowElevation = 10.dp,
        tonalElevation = 6.dp,
        modifier = modifier
            .widthIn(min = 248.dp, max = 290.dp)
            .border(1.dp, borderColor, RoundedCornerShape(26.dp))
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp)
        ) {
            groups.forEachIndexed { groupIdx, actions ->
                if (groupIdx > 0) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 6.dp)
                            .height(1.dp)
                    ) {
                        drawLine(
                            color = dividerColor,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f), 0f)
                        )
                    }
                }
                actions.forEach { action ->
                    val enabled = when (action) {
                        ContextMenuAction.SET_WALLPAPER,
                        ContextMenuAction.PRINT -> !item.isVideo
                        else -> true
                    }
                    val label = when (action) {
                        ContextMenuAction.DETAILS -> stringResource(R.string.ctx_details)
                        ContextMenuAction.COPY_CLIPBOARD -> stringResource(R.string.ctx_copy_clipboard)
                        ContextMenuAction.COPY_ALBUM -> stringResource(R.string.ctx_copy_album)
                        ContextMenuAction.MOVE_ALBUM -> stringResource(R.string.ctx_move_album)
                        ContextMenuAction.ADD_SHARED_ALBUM -> stringResource(R.string.ctx_shared_album)
                        ContextMenuAction.TOGGLE_FAVOURITE -> if (item.isFavourite) stringResource(R.string.ctx_remove_favourite) else stringResource(R.string.ctx_favourite)
                        ContextMenuAction.ADD_TAG -> stringResource(R.string.ctx_add_tag)
                        ContextMenuAction.EDIT_DATETIME -> stringResource(R.string.ctx_edit_datetime)
                        ContextMenuAction.EDIT_LOCATION -> stringResource(R.string.ctx_edit_location)
                        ContextMenuAction.SET_WALLPAPER -> stringResource(R.string.ctx_set_wallpaper)
                        ContextMenuAction.MOVE_SECURE_FOLDER -> stringResource(R.string.ctx_move_secure_folder)
                        ContextMenuAction.MOVE_PRIVATE_ALBUM -> stringResource(R.string.ctx_move_private_album)
                        ContextMenuAction.PRINT -> stringResource(R.string.ctx_print)
                        ContextMenuAction.OPEN_OTHER_WINDOW -> stringResource(R.string.ctx_open_other_window)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enabled) { onSelectAction(action) }
                            .padding(horizontal = 24.dp, vertical = 13.dp)
                            .testTag("float_ctx_${action.name.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                            color = if (enabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

