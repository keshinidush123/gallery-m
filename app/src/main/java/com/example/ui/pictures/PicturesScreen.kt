package com.example.ui.pictures

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Album
import com.example.domain.model.MediaItem
import com.example.domain.model.SortOrder
import com.example.domain.model.UiState
import com.example.ui.components.AlbumChipRow
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.CreateToolOption
import com.example.ui.components.CreateToolsBottomSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FloatingContextMenuCard
import com.example.ui.components.Formatters
import com.example.ui.components.MediaTile
import com.example.ui.components.PermissionPromptView
import kotlinx.coroutines.launch

private sealed interface TimelineRow {
    data class DateHeader(val label: String) : TimelineRow
    data class Item(val media: MediaItem) : TimelineRow
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PicturesScreen(
    uiState: UiState<List<MediaItem>>,
    albums: List<Album>,
    totalMediaCount: Int,
    allCoverUri: String?,
    selectedAlbumId: String,
    selectedMediaIds: Set<Long>,
    columns: Int,
    hasPermission: Boolean,
    isPartialAccess: Boolean,
    permanentlyDenied: Boolean,
    sortOrder: SortOrder,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectAlbumFilter: (String) -> Unit,
    onChangeColumns: (Int) -> Unit,
    onChangeSortOrder: (SortOrder) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: (List<MediaItem>) -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onLongPressContext: (MediaItem) -> Unit,
    onCreateTool: (CreateToolOption) -> Unit,
    onContextAction: (MediaItem, ContextMenuAction) -> Unit = { item, _ -> onLongPressContext(item) },
    modifier: Modifier = Modifier
) {
    val selectionMode = selectedMediaIds.isNotEmpty()
    var showOverflow by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showMultiSelectMore by remember { mutableStateOf(false) }
    var pinchAccum by remember { mutableFloatStateOf(1f) }
    var showColumnToast by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    val currentMedia = (uiState as? UiState.Content)?.data ?: emptyList()

    val timelineRows by remember(currentMedia) {
        derivedStateOf {
            val rows = mutableListOf<TimelineRow>()
            var lastLabel = ""
            currentMedia.forEach { item ->
                val label = Formatters.formatDateHeader(item.effectiveTimestamp)
                if (label != lastLabel) {
                    rows.add(TimelineRow.DateHeader(label))
                    lastLabel = label
                }
                rows.add(TimelineRow.Item(item))
            }
            rows
        }
    }

    val activeScrollDate by remember(timelineRows) {
        derivedStateOf {
            val firstIdx = gridState.firstVisibleItemIndex.coerceIn(0, (timelineRows.size - 1).coerceAtLeast(0))
            val row = timelineRows.getOrNull(firstIdx)
            when (row) {
                is TimelineRow.DateHeader -> row.label
                is TimelineRow.Item -> Formatters.formatDateHeader(row.media.effectiveTimestamp)
                null -> ""
            }
        }
    }

    val scrollFraction by remember(timelineRows) {
        derivedStateOf {
            if (timelineRows.isEmpty()) 0f
            else (gridState.firstVisibleItemIndex.toFloat() / timelineRows.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Top App Bar (switches cleanly between standard and multi-select mode)
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = if (selectionMode) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.background
            ),
            title = {
                if (selectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = selectedMediaIds.size.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "selected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.pictures_title),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            actions = {
                if (selectionMode) {
                    IconButton(
                        onClick = { onSelectAll(currentMedia) },
                        modifier = Modifier.testTag("select_all_button")
                    ) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(R.string.action_select_all))
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                showMultiSelectMore = false
                                onClearSelection()
                            }
                            .testTag("cancel_selection_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("pictures_search_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.action_search))
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflow = true },
                            modifier = Modifier.testTag("pictures_overflow_button")
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false }
                        ) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (order == sortOrder) "✓ ${order.label}" else order.label,
                                            fontWeight = if (order == sortOrder) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showOverflow = false
                                        onChangeSortOrder(order)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Grid: ${(columns % 5) + 2} columns") },
                                onClick = {
                                    showOverflow = false
                                    onChangeColumns(if (columns >= 6) 2 else columns + 1)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Create Studio") },
                                onClick = {
                                    showOverflow = false
                                    showCreateSheet = true
                                }
                            )
                        }
                    }
                }
            }
        )

        if (!hasPermission) {
            PermissionPromptView(
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettings,
                permanentlyDenied = permanentlyDenied
            )
            return@Column
        }

        // Partial access prompt (Android 14+)
        if (isPartialAccess) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable(onClick = onRequestPermission)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pictures_partial_access_banner),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.action_allow_all),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Album horizontal chip row
        AlbumChipRow(
            albums = albums,
            totalCount = totalMediaCount,
            allCoverUri = allCoverUri,
            selectedAlbumId = selectedAlbumId,
            onSelectAlbum = onSelectAlbumFilter
        )

        // Content area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(columns) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            pinchAccum *= zoom
                            if (pinchAccum > 1.32f) {
                                if (columns > 2) onChangeColumns(columns - 1)
                                pinchAccum = 1f
                                showColumnToast = true
                            } else if (pinchAccum < 0.76f) {
                                if (columns < 6) onChangeColumns(columns + 1)
                                pinchAccum = 1f
                                showColumnToast = true
                            }
                        }
                    }
                }
        ) {
            when (uiState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateView(
                        title = stringResource(R.string.pictures_error_title),
                        subtitle = uiState.message
                    )
                }
                is UiState.Empty -> {
                    EmptyStateView(
                        title = stringResource(R.string.pictures_empty_title),
                        subtitle = stringResource(R.string.pictures_empty_subtitle)
                    )
                }
                is UiState.Content -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns.coerceIn(2, 6)),
                        contentPadding = PaddingValues(
                            start = 8.dp,
                            end = 8.dp,
                            top = 4.dp,
                            bottom = if (selectionMode) 96.dp else 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.fillMaxSize().testTag("pictures_grid")
                    ) {
                        items(
                            items = timelineRows,
                            key = { row ->
                                when (row) {
                                    is TimelineRow.DateHeader -> "hdr:${row.label}"
                                    is TimelineRow.Item -> "item:${row.media.id}"
                                }
                            },
                            span = { row ->
                                if (row is TimelineRow.DateHeader) GridItemSpan(maxLineSpan)
                                else GridItemSpan(1)
                            }
                        ) { row ->
                            when (row) {
                                is TimelineRow.DateHeader -> {
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)
                                    )
                                }
                                is TimelineRow.Item -> {
                                    MediaTile(
                                        item = row.media,
                                        isSelected = selectedMediaIds.contains(row.media.id),
                                        selectionMode = selectionMode,
                                        onClick = {
                                            if (selectionMode) onToggleSelect(row.media.id)
                                            else onOpenViewer(row.media)
                                        },
                                        onLongClick = {
                                            if (!selectionMode) {
                                                onToggleSelect(row.media.id)
                                            } else {
                                                onLongPressContext(row.media)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Right-edge fast date scrubber while scrolling
                    if (timelineRows.size > 24 && (gridState.isScrollInProgress || activeScrollDate.isNotEmpty())) {
                        var isDraggingScrubber by remember { mutableStateOf(false) }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = gridState.isScrollInProgress || isDraggingScrubber,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(end = 6.dp, top = 24.dp, bottom = 24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(240.dp)
                                    .fillMaxHeight()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = (scrollFraction * 320).dp)
                                        .pointerInput(timelineRows.size) {
                                            detectVerticalDragGestures(
                                                onDragStart = { isDraggingScrubber = true },
                                                onDragEnd = { isDraggingScrubber = false },
                                                onDragCancel = { isDraggingScrubber = false },
                                                onVerticalDrag = { _, delta ->
                                                    val targetIdx = (gridState.firstVisibleItemIndex + (delta * 0.6f).toInt())
                                                        .coerceIn(0, (timelineRows.size - 1).coerceAtLeast(0))
                                                    scope.launch { gridState.scrollToItem(targetIdx) }
                                                }
                                            )
                                        }
                                ) {
                                    if (activeScrollDate.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                            tonalElevation = 4.dp
                                        ) {
                                            Text(
                                                text = activeScrollDate,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.UnfoldMore,
                                            contentDescription = "Scroll timeline",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Multi-Select Bottom Action Bar
            androidx.compose.animation.AnimatedVisibility(
                visible = selectionMode,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 18.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        SelectionBarButton(
                            icon = Icons.Rounded.AutoAwesomeMotion,
                            label = stringResource(R.string.action_create),
                            onClick = { showCreateSheet = true }
                        )
                        SelectionBarButton(
                            icon = Icons.Rounded.Share,
                            label = stringResource(R.string.action_share),
                            onClick = onShareSelected
                        )
                        SelectionBarButton(
                            icon = Icons.Rounded.DeleteOutline,
                            label = stringResource(R.string.action_delete),
                            onClick = onDeleteSelected
                        )
                        SelectionBarButton(
                            icon = Icons.Rounded.MoreVert,
                            label = stringResource(R.string.action_more),
                            onClick = { showMultiSelectMore = !showMultiSelectMore }
                        )
                    }
                }
            }

            // Frosted floating More popup menu matching Screenshot 2
            val activeSelectionItem = remember(selectedMediaIds, currentMedia) {
                val firstId = selectedMediaIds.firstOrNull()
                currentMedia.firstOrNull { it.id == firstId }
            }
            if (showMultiSelectMore && selectionMode && activeSelectionItem != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { showMultiSelectMore = false }
                ) {
                    FloatingContextMenuCard(
                        item = activeSelectionItem,
                        groups = listOf(
                            listOf(
                                ContextMenuAction.COPY_CLIPBOARD,
                                ContextMenuAction.COPY_ALBUM,
                                ContextMenuAction.MOVE_ALBUM,
                                ContextMenuAction.ADD_SHARED_ALBUM,
                                ContextMenuAction.TOGGLE_FAVOURITE,
                                ContextMenuAction.ADD_TAG,
                                ContextMenuAction.EDIT_DATETIME,
                                ContextMenuAction.EDIT_LOCATION
                            ),
                            listOf(
                                ContextMenuAction.SET_WALLPAPER,
                                ContextMenuAction.MOVE_SECURE_FOLDER,
                                ContextMenuAction.MOVE_PRIVATE_ALBUM
                            )
                        ),
                        onSelectAction = { action ->
                            showMultiSelectMore = false
                            onContextAction(activeSelectionItem, action)
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 18.dp, bottom = 92.dp)
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        CreateToolsBottomSheet(
            selectedCount = selectedMediaIds.size.coerceAtLeast(if (selectionMode) 0 else currentMedia.size.coerceAtLeast(0)),
            onDismiss = { showCreateSheet = false },
            onSelectTool = { tool ->
                showCreateSheet = false
                onCreateTool(tool)
            }
        )
    }
}

@Composable
private fun SelectionBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
