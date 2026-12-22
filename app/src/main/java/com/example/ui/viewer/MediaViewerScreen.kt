package com.example.ui.viewer

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.domain.model.MediaExifInfo
import com.example.domain.model.MediaItem
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.FloatingContextMenuCard
import com.example.ui.components.Formatters
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.ViewerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, androidx.media3.common.util.UnstableApi::class)
@Composable
fun MediaViewerScreen(
    items: List<MediaItem>,
    initialIndex: Int,
    autoPlayVideos: Boolean,
    readExif: suspend (MediaItem) -> MediaExifInfo,
    onBack: () -> Unit,
    onToggleFavourite: (MediaItem) -> Unit,
    onEdit: (MediaItem, Boolean) -> Unit,
    onShare: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
    onOpenContextMenu: (MediaItem) -> Unit,
    onContextAction: (MediaItem, ContextMenuAction) -> Unit = { item, _ -> onOpenContextMenu(item) }
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val activity = context as? Activity

    // Restore device default orientation whenever leaving the viewer
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler {
        // If locked inside landscape video, return orientation cleanly before popping
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBack()
    }

    val safeStart = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { items.size })
    val filmstripState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var chromeVisible by remember { mutableStateOf(true) }
    var isVideoLocked by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFloatingMoreMenu by remember { mutableStateOf(false) }
    var exifInfo by remember { mutableStateOf<MediaExifInfo?>(null) }
    var verticalDragOffset by remember { mutableFloatStateOf(0f) }

    val currentItem = items.getOrNull(pagerState.currentPage) ?: items.first()
    val isLightMode = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val useLightChrome = isLightMode && chromeVisible && !currentItem.isVideo
    val chromeFg = if (useLightChrome) MaterialTheme.colorScheme.onBackground else Color.White
    val activeBackdrop = if (useLightChrome) MaterialTheme.colorScheme.background else ViewerBackdrop
    val bgAlpha = (1f - (kotlin.math.abs(verticalDragOffset) / 600f)).coerceIn(0.25f, 1f)

    LaunchedEffect(pagerState.currentPage) {
        filmstripState.animateScrollToItem(pagerState.currentPage.coerceAtLeast(0))
        isVideoLocked = false
    }

    LaunchedEffect(showInfoSheet, currentItem.id) {
        if (showInfoSheet) {
            exifInfo = readExif(currentItem)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(activeBackdrop.copy(alpha = bgAlpha))
            .offset { IntOffset(0, verticalDragOffset.roundToInt()) }
    ) {
        val isLandscape = maxWidth > maxHeight

        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isVideoLocked,
            key = { idx -> items.getOrNull(idx)?.id ?: idx.toLong() },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                VideoViewerPage(
                    item = item,
                    isActivePage = page == pagerState.currentPage,
                    autoPlay = autoPlayVideos,
                    isLandscape = isLandscape,
                    controlsVisible = chromeVisible && !isVideoLocked,
                    isLocked = isVideoLocked,
                    onToggleControls = { chromeVisible = !chromeVisible },
                    onToggleLock = {
                        isVideoLocked = !isVideoLocked
                        if (!isVideoLocked) chromeVisible = true
                    },
                    onToggleRotate = {
                        activity?.requestedOrientation = if (isLandscape) {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                    }
                )
            } else {
                ZoomableImagePage(
                    item = item,
                    onTap = { chromeVisible = !chromeVisible },
                    onDismissDrag = { delta -> verticalDragOffset += delta },
                    onDismissRelease = {
                        if (kotlin.math.abs(verticalDragOffset) > 220f) onBack()
                        else verticalDragOffset = 0f
                    }
                )
            }
        }

        // Top Bar (hidden while video screen is locked)
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible && !isVideoLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            if (useLightChrome) listOf(MaterialTheme.colorScheme.background.copy(alpha = 0.92f), Color.Transparent)
                            else listOf(Color(0xCC000000), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        onBack()
                    },
                    modifier = Modifier.testTag("viewer_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = chromeFg
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        text = if (currentItem.isVideo) currentItem.displayName
                        else SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())
                            .format(Date(currentItem.effectiveTimestamp)),
                        style = MaterialTheme.typography.titleMedium,
                        color = chromeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currentItem.isVideo) {
                            SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())
                                .format(Date(currentItem.effectiveTimestamp))
                        } else {
                            currentItem.locationLabel.ifBlank { currentItem.bucketName }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = chromeFg.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (currentItem.isVideo) {
                    ViewerIconButton(
                        icon = if (currentItem.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = stringResource(R.string.action_favourite),
                        tint = if (currentItem.isFavourite) CoralAccent else chromeFg,
                        onClick = { onToggleFavourite(currentItem) }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.action_share),
                        tint = chromeFg,
                        onClick = { onShare(currentItem) }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = stringResource(R.string.action_delete),
                        tint = chromeFg,
                        onClick = { showDeleteConfirm = true }
                    )
                }
                IconButton(onClick = { showInfoSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.viewer_info_title),
                        tint = chromeFg
                    )
                }
                IconButton(onClick = { showFloatingMoreMenu = !showFloatingMoreMenu }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.action_more),
                        tint = chromeFg
                    )
                }
            }
        }

        // Photo bottom filmstrip + [T] scan button + 6-icon row (ONLY for photos — videos keep their own bottom-flush player dock so timer bar NEVER floats in the middle on rotate!)
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible && !currentItem.isVideo,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            if (useLightChrome) listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                MaterialTheme.colorScheme.background
                            ) else listOf(Color.Transparent, Color(0xD9000000))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 18.dp, bottom = 8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF7B6F5C).copy(alpha = 0.88f),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(40.dp)
                            .border(1.dp, Color(0xFFF6D992).copy(alpha = 0.6f), CircleShape)
                            .clip(CircleShape)
                            .clickable { showInfoSheet = true }
                            .testTag("viewer_text_scan_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.TextFields,
                                contentDescription = "Inspect text and details",
                                tint = Color(0xFFFFE59A),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (items.size > 1) {
                    LazyRow(
                        state = filmstripState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(bottom = 8.dp)
                    ) {
                        itemsIndexed(items, key = { _, it -> "strip_${it.id}" }) { idx, stripItem ->
                            val isCurrent = idx == pagerState.currentPage
                            val scale by animateFloatAsState(
                                targetValue = if (isCurrent) 1.12f else 0.94f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                label = "filmstripScale"
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 44.dp)
                                    .scale(scale)
                                    .alpha(if (isCurrent) 1f else 0.72f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(
                                        if (isCurrent) Modifier.border(
                                            1.8.dp,
                                            if (useLightChrome) MaterialTheme.colorScheme.primary else Color.White,
                                            RoundedCornerShape(6.dp)
                                        ) else Modifier
                                    )
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                            ) {
                                AsyncImage(
                                    model = stripItem.contentUri,
                                    contentDescription = stripItem.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (stripItem.isVideo) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(2.dp)
                                            .size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    ViewerIconButton(
                        icon = if (currentItem.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = stringResource(R.string.action_favourite),
                        tint = if (currentItem.isFavourite) CoralAccent else chromeFg,
                        onClick = { onToggleFavourite(currentItem) }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.Edit,
                        label = stringResource(R.string.action_edit),
                        tint = chromeFg,
                        onClick = { onEdit(currentItem, false) }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = stringResource(R.string.action_ai),
                        tint = chromeFg,
                        onClick = { onEdit(currentItem, true) }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.action_share),
                        tint = chromeFg,
                        onClick = { onShare(currentItem) }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = stringResource(R.string.action_delete),
                        tint = chromeFg,
                        onClick = { showDeleteConfirm = true }
                    )
                    ViewerIconButton(
                        icon = Icons.Rounded.MoreVert,
                        label = stringResource(R.string.action_more),
                        tint = chromeFg,
                        onClick = { showFloatingMoreMenu = !showFloatingMoreMenu }
                    )
                }
            }
        }

        // Frosted floating More popup menu matching Screenshot 1
        if (showFloatingMoreMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showFloatingMoreMenu = false }
            ) {
                FloatingContextMenuCard(
                    item = currentItem,
                    groups = listOf(
                        listOf(ContextMenuAction.DETAILS),
                        listOf(ContextMenuAction.COPY_CLIPBOARD),
                        listOf(
                            ContextMenuAction.SET_WALLPAPER,
                            ContextMenuAction.MOVE_SECURE_FOLDER,
                            ContextMenuAction.MOVE_PRIVATE_ALBUM,
                            ContextMenuAction.PRINT
                        ),
                        listOf(ContextMenuAction.OPEN_OTHER_WINDOW)
                    ),
                    onSelectAction = { action ->
                        showFloatingMoreMenu = false
                        if (action == ContextMenuAction.DETAILS) {
                            showInfoSheet = true
                        } else {
                            onContextAction(currentItem, action)
                        }
                    },
                    modifier = Modifier
                        .align(if (currentItem.isVideo) Alignment.TopEnd else Alignment.BottomEnd)
                        .then(
                            if (currentItem.isVideo) Modifier.statusBarsPadding().padding(end = 16.dp, top = 56.dp)
                            else Modifier.navigationBarsPadding().padding(end = 16.dp, bottom = 112.dp)
                        )
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.action_delete)) },
            text = { Text(stringResource(R.string.viewer_move_to_trash_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(currentItem)
                        if (items.size <= 1) onBack()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showInfoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = stringResource(R.string.viewer_info_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
                val info = exifInfo
                if (info == null) {
                    Text("Reading metadata…", style = MaterialTheme.typography.bodyMedium)
                } else {
                    InfoRow("File name", info.fileName)
                    InfoRow("Folder / Path", info.path)
                    InfoRow("Date taken", info.dateFormatted)
                    InfoRow("File size", Formatters.formatFileSize(info.sizeBytes))
                    InfoRow("Resolution", info.resolution)
                    InfoRow("Format", info.mimeType)
                    info.durationFormatted?.let { InfoRow("Duration", it) }
                    info.cameraModel?.let { InfoRow("Camera", it) }
                    val exposureLine = listOfNotNull(info.aperture, info.shutterSpeed, info.iso, info.focalLength).joinToString("  ·  ")
                    if (exposureLine.isNotEmpty()) {
                        InfoRow("EXIF", exposureLine)
                    }
                    if (currentItem.tags.isNotBlank()) {
                        InfoRow("Tags", currentItem.tags)
                    }
                    if (info.latitude != null && info.longitude != null) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val mapUri = Uri.parse("geo:${info.latitude},${info.longitude}?q=${info.latitude},${info.longitude}")
                                val mapIntent = Intent(Intent.ACTION_VIEW, mapUri)
                                runCatching { context.startActivity(mapIntent) }
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.viewer_open_map))
                        }
                    } else if (currentItem.locationLabel.isNotBlank()) {
                        InfoRow("Location", currentItem.locationLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImagePage(
    item: MediaItem,
    onTap: () -> Unit,
    onDismissDrag: (Float) -> Unit,
    onDismissRelease: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = nextScale
        offset = if (nextScale > 1.02f) offset + panChange else Offset.Zero
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .then(
                if (scale <= 1.02f) {
                    Modifier.pointerInput(item.id) {
                        detectVerticalDragGestures(
                            onDragEnd = { onDismissRelease() },
                            onDragCancel = { onDismissRelease() },
                            onVerticalDrag = { _, dragAmount -> onDismissDrag(dragAmount) }
                        )
                    }
                } else Modifier
            )
            .transformable(state = transformState, canPan = { scale > 1.02f })
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.contentUri)
                .crossfade(true)
                .build(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

/**
 * Full-featured video player whose timer line & playback controls are ALWAYS pinned cleanly
 * at the very BOTTOM edge in both Portrait AND Landscape (never floating in the middle on rotate).
 */
@androidx.media3.common.util.UnstableApi
@Composable
private fun VideoViewerPage(
    item: MediaItem,
    isActivePage: Boolean,
    autoPlay: Boolean,
    isLandscape: Boolean,
    controlsVisible: Boolean,
    isLocked: Boolean,
    onToggleControls: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleRotate: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(item.contentUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(1L)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.duration > 0) {
                    durationMs = player.duration
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(isActivePage, autoPlay) {
        if (isActivePage && autoPlay) {
            player.playWhenReady = true
        } else {
            player.pause()
        }
    }

    LaunchedEffect(isPlaying, isScrubbing) {
        while (isPlaying && !isScrubbing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0) durationMs = player.duration
            delay(200)
        }
    }

    val resizeLabel = when (resizeMode) {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
        else -> "Fit"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!isLocked) onToggleControls()
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    this.resizeMode = resizeMode
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        // Centered Unlock button when controls are locked
        if (isLocked) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 20.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleLock)
                    .testTag("video_unlock_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Unlock controls",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            return@Box
        }

        // Center playback cluster: -10s · Play/Pause · +10s
        androidx.compose.animation.AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable {
                            val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
                            player.seekTo(target)
                            positionMs = target
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (player.isPlaying) player.pause() else player.play()
                        }
                        .testTag("video_play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable {
                            val target = (player.currentPosition + 10_000L).coerceAtMost(durationMs)
                            player.seekTo(target)
                            positionMs = target
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // Bottom-anchored timer line + FULL video options (flush at bottom edge in BOTH portrait & landscape!)
        androidx.compose.animation.AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.9f))
                        )
                    )
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = if (isLandscape) 6.dp else 10.dp,
                        bottom = if (isLandscape) 4.dp else 10.dp
                    )
            ) {
                // Timer row: elapsed [Seek Slider] total
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = Formatters.formatDuration(positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Slider(
                        value = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            isScrubbing = true
                            positionMs = (frac * durationMs).toLong()
                        },
                        onValueChangeFinished = {
                            player.seekTo(positionMs)
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.36f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .testTag("video_seek_slider")
                    )
                    Text(
                        text = Formatters.formatDuration(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                // All playback options row pinned directly below the timer line
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (player.isPlaying) player.pause() else player.play() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                player.volume = if (isMuted) 0f else 1f
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Mute",
                                tint = if (isMuted) MaterialTheme.colorScheme.error else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                isLooping = !isLooping
                                player.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Loop",
                                tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                speed = when (speed) {
                                    1f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2f
                                    2f -> 0.75f
                                    0.75f -> 0.5f
                                    else -> 1f
                                }
                                player.setPlaybackSpeed(speed)
                            }
                        ) {
                            Text("${speed}×", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                resizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(resizeLabel, color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(
                            onClick = onToggleLock,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Lock screen", tint = Color.White)
                        }
                        IconButton(
                            onClick = onToggleRotate,
                            modifier = Modifier.size(48.dp).testTag("video_rotate_button")
                        ) {
                            Icon(
                                imageVector = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isLandscape) "Exit landscape" else "Rotate landscape",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerIconButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(106.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
