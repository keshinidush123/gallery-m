package com.example

import android.Manifest
import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.print.PrintHelper
import com.example.data.repo.GalleryRepository
import com.example.domain.model.Album
import com.example.domain.model.CollectionGroup
import com.example.domain.model.MediaExifInfo
import com.example.domain.model.MediaItem
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import com.example.ui.GalleryViewModel
import com.example.ui.albums.AlbumDetailScreen
import com.example.ui.albums.AlbumsScreen
import com.example.ui.albums.QuickActionTarget
import com.example.ui.audio.AudioScreen
import com.example.ui.collections.CollectionsScreen
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.CreateToolOption
import com.example.ui.components.Formatters
import com.example.ui.components.MediaContextMenuSheet
import com.example.ui.create.CreateStudioScreen
import com.example.ui.editor.PhotoEditorScreen
import com.example.ui.files.FileManagerScreen
import com.example.ui.files.InAppFileViewerScreen
import com.example.ui.menu.MenuScreen
import com.example.ui.pictures.PicturesScreen
import com.example.ui.privatealbum.PrivateAlbumScreen
import com.example.ui.search.SearchScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.tools.CompressorScreen
import com.example.ui.tools.VideoToAudioScreen
import com.example.ui.theme.FloatingPillActiveDark
import com.example.ui.theme.FloatingPillActiveLight
import com.example.ui.theme.FloatingPillDark
import com.example.ui.theme.FloatingPillLight
import com.example.ui.theme.GalleryTheme
import com.example.ui.trash.RecycleBinScreen
import com.example.ui.viewer.MediaViewerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MainTab(
    val labelRes: Int,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector
) {
    PICTURES(R.string.nav_pictures, Icons.Rounded.Photo, Icons.Outlined.Photo),
    ALBUMS(R.string.nav_albums, Icons.Rounded.PhotoAlbum, Icons.Outlined.PhotoAlbum),
    COLLECTIONS(R.string.nav_collections, Icons.Rounded.AutoAwesomeMosaic, Icons.Outlined.AutoAwesomeMosaic),
    MENU(R.string.nav_menu, Icons.Rounded.Menu, Icons.Outlined.Menu)
}

private sealed interface OverlayRoute {
    data class AlbumDetail(val albumId: String, val title: String, val isCustom: Boolean) : OverlayRoute
    data class CollectionDetail(val group: CollectionGroup) : OverlayRoute
    data class Viewer(val items: List<MediaItem>, val initialIndex: Int) : OverlayRoute
    data class Editor(val item: MediaItem, val startAiEraser: Boolean) : OverlayRoute
    data class Studio(val tool: CreateToolOption, val seedIds: List<Long>) : OverlayRoute
    data class PrivateAlbum(val forceResetPin: Boolean = false) : OverlayRoute
    data object RecycleBin : OverlayRoute
    data object Audio : OverlayRoute
    data object VideoToAudio : OverlayRoute
    data object Compressor : OverlayRoute
    data object FileManager : OverlayRoute
    data class InAppFileViewer(val file: com.example.domain.model.DeviceFileItem) : OverlayRoute
    data object Search : OverlayRoute
    data object Settings : OverlayRoute
}

class MainActivity : FragmentActivity() {

    private val viewModel: GalleryViewModel by viewModels {
        val app = application as GalleryApplication
        GalleryViewModel.Factory(app.container.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            GalleryTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
                accentPalette = settings.accentPalette,
                customAccentHue = settings.customAccentHue
            ) {
                GalleryRootApp(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }
}

@Composable
private fun GalleryRootApp(viewModel: GalleryViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val filteredState by viewModel.filteredPicturesState.collectAsStateWithLifecycle()
    val allMedia by viewModel.allVisibleMedia.collectAsStateWithLifecycle()
    val audioTracks by viewModel.audioTracks.collectAsStateWithLifecycle()
    val deviceFiles by viewModel.deviceFiles.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val trashed by viewModel.trashedMedia.collectAsStateWithLifecycle()
    val vaultItems by viewModel.vaultItems.collectAsStateWithLifecycle()
    val hasVaultPin by viewModel.hasVaultPin.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val selectedAlbumId by viewModel.selectedAlbumId.collectAsStateWithLifecycle()
    val selectedMediaIds by viewModel.selectedMediaIds.collectAsStateWithLifecycle()
    val albumSortOrder by viewModel.albumSortOrder.collectAsStateWithLifecycle()
    val albumListMode by viewModel.albumListMode.collectAsStateWithLifecycle()
    val hasPermission by viewModel.hasPermission.collectAsStateWithLifecycle()
    val isPartialAccess by viewModel.isPartialAccess.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchTypeFilter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.PICTURES) }
    var overlayStack by remember { mutableStateOf<List<OverlayRoute>>(emptyList()) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var albumsQuickSheetOpen by remember { mutableStateOf(false) }

    // Context menu & action dialog states
    var contextItem by remember { mutableStateOf<MediaItem?>(null) }
    var detailsDialogInfo by remember { mutableStateOf<Pair<MediaItem, MediaExifInfo>?>(null) }
    var albumPickerTarget by remember { mutableStateOf<Pair<MediaItem, Boolean>?>(null) } // isMove
    var tagDialogItem by remember { mutableStateOf<MediaItem?>(null) }
    var tagDraft by remember { mutableStateOf("") }
    var locationDialogItem by remember { mutableStateOf<MediaItem?>(null) }
    var locationDraft by remember { mutableStateOf("") }
    var dateShiftItem by remember { mutableStateOf<MediaItem?>(null) }
    var albumDetailItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var albumReloadTick by remember { mutableIntStateOf(0) }

    fun pushOverlay(route: OverlayRoute) {
        overlayStack = overlayStack + route
    }

    fun popOverlay() {
        if (overlayStack.isNotEmpty()) overlayStack = overlayStack.dropLast(1)
    }

    val topOverlay = overlayStack.lastOrNull()

    LaunchedEffect(topOverlay, allMedia, albumReloadTick) {
        if (topOverlay is OverlayRoute.AlbumDetail) {
            albumDetailItems = viewModel.repository.filterByAlbumId(topOverlay.albumId)
        }
    }

    // Collect toast events
    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Runtime permission flow (Android 14 partial access aware)
    fun checkPermissions(): Pair<Boolean, Boolean> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val img = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                val vid = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                val partial = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
                (img || vid || partial) to (!img && !vid && partial)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val img = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                val vid = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                (img || vid) to false
            }
            else -> {
                val ext = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                ext to false
            }
        }
    }

    fun checkAudioPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasAudioPermission by remember { mutableStateOf(checkAudioPermission()) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted || checkAudioPermission()
        if (hasAudioPermission) {
            viewModel.refreshAudio()
        }
    }

    fun requestAudioPermission() {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        audioPermissionLauncher.launch(perm)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val (granted, partial) = checkPermissions()
        permanentlyDenied = !granted
        hasAudioPermission = checkAudioPermission()
        viewModel.updatePermissionStatus(granted, partial)
        if (hasAudioPermission) {
            viewModel.refreshAudio()
        }
    }

    fun requestMediaPermissions() {
        val perms = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms)
    }

    LaunchedEffect(Unit) {
        val (granted, partial) = checkPermissions()
        hasAudioPermission = checkAudioPermission()
        viewModel.updatePermissionStatus(granted, partial)
        if (hasAudioPermission) {
            viewModel.refreshAudio()
        }
    }

    // Handle all 14 long-press context menu actions cleanly
    fun handleContextAction(item: MediaItem, action: ContextMenuAction) {
        when (action) {
            ContextMenuAction.DETAILS -> {
                scope.launch {
                    val info = viewModel.readExif(item)
                    detailsDialogInfo = item to info
                }
            }
            ContextMenuAction.COPY_CLIPBOARD -> viewModel.copyToClipboard(item)
            ContextMenuAction.COPY_ALBUM -> albumPickerTarget = item to false
            ContextMenuAction.MOVE_ALBUM -> albumPickerTarget = item to true
            ContextMenuAction.ADD_SHARED_ALBUM -> {
                scope.launch {
                    val sharedId = viewModel.repository.createCustomAlbum("Shared (${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date())})")
                    viewModel.repository.addMediaToAlbum(sharedId, item)
                    viewModel.emitToast("Saved to local shared album (offline)")
                }
            }
            ContextMenuAction.TOGGLE_FAVOURITE -> viewModel.toggleFavourite(item)
            ContextMenuAction.ADD_TAG -> {
                tagDraft = item.tags
                tagDialogItem = item
            }
            ContextMenuAction.EDIT_DATETIME -> dateShiftItem = item
            ContextMenuAction.EDIT_LOCATION -> {
                locationDraft = item.locationLabel
                locationDialogItem = item
            }
            ContextMenuAction.SET_WALLPAPER -> {
                scope.launch {
                    val bmp = viewModel.decodeBitmap(item.contentUri, 1920)
                    if (bmp != null) {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                WallpaperManager.getInstance(context).setBitmap(bmp)
                                true
                            }.getOrDefault(false)
                        }
                        bmp.recycle()
                        viewModel.emitToast(if (ok) "Wallpaper updated" else "Could not set wallpaper")
                    }
                }
            }
            ContextMenuAction.MOVE_SECURE_FOLDER,
            ContextMenuAction.MOVE_PRIVATE_ALBUM -> viewModel.moveToPrivateVault(item)
            ContextMenuAction.PRINT -> {
                scope.launch {
                    val bmp = viewModel.decodeBitmap(item.contentUri, 1600)
                    if (bmp != null) {
                        val printer = PrintHelper(context).apply {
                            scaleMode = PrintHelper.SCALE_MODE_FIT
                        }
                        printer.printBitmap(item.displayName, bmp)
                    } else {
                        viewModel.emitToast("Could not load photo to print")
                    }
                }
            }
            ContextMenuAction.OPEN_OTHER_WINDOW -> viewModel.openInOtherWindow(item)
        }
    }

    val showFloatingBottomBar = topOverlay == null &&
        !(currentTab == MainTab.PICTURES && selectedMediaIds.isNotEmpty()) &&
        !(currentTab == MainTab.ALBUMS && albumsQuickSheetOpen)

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (showFloatingBottomBar) 84.dp else 8.dp)
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (topOverlay == null) {
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
                    },
                    label = "mainTabTransition"
                ) { tab ->
                when (tab) {
                    MainTab.PICTURES -> {
                        val currentList = (filteredState as? UiState.Content)?.data ?: emptyList()
                        PicturesScreen(
                            uiState = filteredState,
                            albums = albums,
                            totalMediaCount = allMedia.size,
                            allCoverUri = allMedia.firstOrNull()?.uri,
                            selectedAlbumId = selectedAlbumId,
                            selectedMediaIds = selectedMediaIds,
                            columns = settings.defaultColumns,
                            hasPermission = hasPermission,
                            isPartialAccess = isPartialAccess,
                            permanentlyDenied = permanentlyDenied,
                            sortOrder = settings.sortOrder,
                            onRequestPermission = { requestMediaPermissions() },
                            onOpenSettings = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            },
                            onSelectAlbumFilter = viewModel::selectAlbumFilter,
                            onChangeColumns = viewModel::setDefaultColumns,
                            onChangeSortOrder = viewModel::setSortOrder,
                            onOpenSearch = { pushOverlay(OverlayRoute.Search) },
                            onOpenViewer = { item ->
                                val idx = currentList.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                pushOverlay(OverlayRoute.Viewer(currentList, idx))
                            },
                            onToggleSelect = viewModel::toggleSelection,
                            onSelectAll = viewModel::selectAllVisible,
                            onClearSelection = viewModel::clearSelection,
                            onShareSelected = { viewModel.shareItems(viewModel.getSelectedItems()) },
                            onDeleteSelected = { viewModel.moveSelectedToTrash() },
                            onLongPressContext = { item -> contextItem = item },
                            onContextAction = { item, action -> handleContextAction(item, action) },
                            onCreateTool = { tool ->
                                val seed = selectedMediaIds.toList().ifEmpty { currentList.take(4).map { it.id } }
                                viewModel.clearSelection()
                                pushOverlay(OverlayRoute.Studio(tool, seed))
                            }
                        )
                    }

                    MainTab.ALBUMS -> {
                        AlbumsScreen(
                            albums = albums,
                            audioCount = audioTracks.size,
                            fileCount = deviceFiles.size,
                            sortOrder = albumSortOrder,
                            isListMode = albumListMode,
                            showHidden = settings.showHiddenAlbums,
                            showQuickSheetExternal = albumsQuickSheetOpen,
                            onQuickSheetChange = { albumsQuickSheetOpen = it },
                            onSelectAlbum = { album ->
                                pushOverlay(OverlayRoute.AlbumDetail(album.id, album.name, album.isCustom))
                            },
                            onCreateAlbum = viewModel::createAlbum,
                            onChangeSortOrder = viewModel::setAlbumSortOrder,
                            onToggleListMode = viewModel::toggleAlbumListMode,
                            onToggleShowHidden = { viewModel.setShowHiddenAlbums(!settings.showHiddenAlbums) },
                            onOpenSearch = { pushOverlay(OverlayRoute.Search) },
                            onQuickAction = { target ->
                                when (target) {
                                    QuickActionTarget.VIDEOS -> pushOverlay(OverlayRoute.AlbumDetail(GalleryRepository.SMART_VIDEOS, "Videos", false))
                                    QuickActionTarget.AUDIO -> {
                                        hasAudioPermission = checkAudioPermission()
                                        if (hasAudioPermission) viewModel.refreshAudio()
                                        pushOverlay(OverlayRoute.Audio)
                                    }
                                    QuickActionTarget.VIDEO_TO_AUDIO -> pushOverlay(OverlayRoute.VideoToAudio)
                                    QuickActionTarget.COMPRESSOR -> pushOverlay(OverlayRoute.Compressor)
                                    QuickActionTarget.FILE_MANAGER -> {
                                        viewModel.refreshDeviceFiles()
                                        pushOverlay(OverlayRoute.FileManager)
                                    }
                                    QuickActionTarget.FAVOURITES -> pushOverlay(OverlayRoute.AlbumDetail(GalleryRepository.SMART_FAVOURITES, "Favourites", false))
                                    QuickActionTarget.RECENT -> pushOverlay(OverlayRoute.AlbumDetail(GalleryRepository.SMART_RECENT, "Recent", false))
                                    QuickActionTarget.SHOT_TYPES -> pushOverlay(OverlayRoute.AlbumDetail(GalleryRepository.SMART_CAMERA, "Shot types", false))
                                    QuickActionTarget.PRIVATE_ALBUM -> pushOverlay(OverlayRoute.PrivateAlbum())
                                    QuickActionTarget.RECYCLE_BIN -> pushOverlay(OverlayRoute.RecycleBin)
                                    QuickActionTarget.SETTINGS -> pushOverlay(OverlayRoute.Settings)
                                    QuickActionTarget.STUDIO -> pushOverlay(OverlayRoute.Studio(CreateToolOption.COLLAGE, allMedia.take(4).map { it.id }))
                                }
                            }
                        )
                    }

                    MainTab.COLLECTIONS -> {
                        CollectionsScreen(
                            collections = collections,
                            onSelectCollection = { group -> pushOverlay(OverlayRoute.CollectionDetail(group)) }
                        )
                    }

                    MainTab.MENU -> {
                        MenuScreen(
                            stats = storageStats,
                            onOpenRecycleBin = { pushOverlay(OverlayRoute.RecycleBin) },
                            onOpenPrivateAlbum = { pushOverlay(OverlayRoute.PrivateAlbum()) },
                            onOpenStudio = { pushOverlay(OverlayRoute.Studio(CreateToolOption.COLLAGE, allMedia.take(4).map { it.id })) },
                            onOpenSearch = { pushOverlay(OverlayRoute.Search) },
                            onOpenSettings = { pushOverlay(OverlayRoute.Settings) }
                        )
                    }
                }
                }
            } else {
                when (val route = topOverlay) {
                    is OverlayRoute.AlbumDetail -> {
                        AlbumDetailScreen(
                            title = route.title,
                            items = albumDetailItems,
                            columns = settings.defaultColumns,
                            isCustomAlbum = route.isCustom,
                            onBack = ::popOverlay,
                            onOpenViewer = { item ->
                                val idx = albumDetailItems.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                pushOverlay(OverlayRoute.Viewer(albumDetailItems, idx))
                            },
                            onLongPressContext = { contextItem = it },
                            onRenameAlbum = { newName ->
                                viewModel.renameAlbum(route.albumId, newName)
                                overlayStack = overlayStack.dropLast(1) + route.copy(title = newName)
                            },
                            onDeleteAlbum = {
                                viewModel.deleteCustomAlbum(route.albumId)
                                popOverlay()
                            }
                        )
                    }

                    is OverlayRoute.CollectionDetail -> {
                        val ids = route.group.itemIds.toSet()
                        val colItems = remember(allMedia, ids) { allMedia.filter { ids.contains(it.id) } }
                        AlbumDetailScreen(
                            title = route.group.title,
                            items = colItems,
                            columns = settings.defaultColumns,
                            isCustomAlbum = false,
                            onBack = ::popOverlay,
                            onOpenViewer = { item ->
                                val idx = colItems.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                pushOverlay(OverlayRoute.Viewer(colItems, idx))
                            },
                            onLongPressContext = { contextItem = it },
                            onRenameAlbum = {},
                            onDeleteAlbum = {}
                        )
                    }

                    is OverlayRoute.Viewer -> {
                        // Keep live favourite/meta state in sync
                        val liveMap = remember(allMedia) { allMedia.associateBy { it.id } }
                        val liveItems = remember(route.items, liveMap) {
                            route.items.mapNotNull { liveMap[it.id] ?: it.takeUnless { item -> item.isTrashed } }
                        }
                        MediaViewerScreen(
                            items = liveItems,
                            initialIndex = route.initialIndex,
                            autoPlayVideos = settings.autoPlayVideos,
                            readExif = viewModel::readExif,
                            onBack = ::popOverlay,
                            onToggleFavourite = viewModel::toggleFavourite,
                            onEdit = { item, ai -> pushOverlay(OverlayRoute.Editor(item, ai)) },
                            onShare = { item -> viewModel.shareItems(listOf(item)) },
                            onDelete = { item -> viewModel.moveToTrash(listOf(item)) },
                            onOpenContextMenu = { contextItem = it },
                            onContextAction = { item, action -> handleContextAction(item, action) }
                        )
                    }

                    is OverlayRoute.Editor -> {
                        PhotoEditorScreen(
                            item = route.item,
                            startInAiEraser = route.startAiEraser,
                            decodeBitmap = viewModel::decodeBitmap,
                            renderPreview = viewModel::renderPreview,
                            runAiEraser = viewModel::runAiEraser,
                            onSave = { bmp, params, overwrite ->
                                viewModel.saveEdited(route.item, bmp, params, overwrite)
                            },
                            onClose = ::popOverlay
                        )
                    }

                    is OverlayRoute.Studio -> {
                        CreateStudioScreen(
                            availablePhotos = allMedia,
                            initialSelectedIds = route.seedIds,
                            initialTool = route.tool,
                            onExportCollage = viewModel::exportCollage,
                            onExportGif = viewModel::exportGif,
                            onExportMovie = viewModel::exportMovie,
                            onExportPdf = viewModel::exportPdf,
                            onBack = ::popOverlay
                        )
                    }

                    is OverlayRoute.PrivateAlbum -> {
                        PrivateAlbumScreen(
                            hasPin = hasVaultPin,
                            isUnlocked = vaultUnlocked,
                            forcePinReset = route.forceResetPin,
                            vaultItems = vaultItems,
                            availableGalleryItems = allMedia,
                            onSetupPin = { pin ->
                                val ok = viewModel.setupVaultPin(pin)
                                if (ok && route.forceResetPin) {
                                    overlayStack = overlayStack.dropLast(1) + OverlayRoute.PrivateAlbum(false)
                                }
                                ok
                            },
                            onVerifyPin = viewModel::verifyVaultPin,
                            onResetPin = viewModel::resetVaultPin,
                            onBiometricUnlocked = viewModel::unlockVaultViaBiometric,
                            onLock = viewModel::lockVault,
                            onAddItemsToVault = viewModel::moveMultipleToPrivateVault,
                            onDecryptThumb = { viewModel.repository.vaultManager.decryptThumbnail(it) },
                            onDecryptFull = { viewModel.repository.vaultManager.decryptFullImage(it) },
                            onRestore = viewModel::restoreFromVault,
                            onDeletePermanently = viewModel::deleteFromVault,
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.RecycleBin -> {
                        RecycleBinScreen(
                            trashedItems = trashed,
                            retentionDays = settings.trashRetentionDays,
                            onRestore = viewModel::restoreFromTrash,
                            onDeletePermanently = viewModel::deletePermanently,
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.Audio -> {
                        AudioScreen(
                            tracks = audioTracks,
                            hasAudioPermission = hasAudioPermission,
                            onRequestPermission = { requestAudioPermission() },
                            onRefresh = viewModel::refreshAudio,
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.VideoToAudio -> {
                        val videos = remember(allMedia) { allMedia.filter { it.isVideo } }
                        VideoToAudioScreen(
                            videos = videos,
                            onConvert = viewModel::convertVideoToAudio,
                            onQueryName = { viewModel.repository.mediaSource.queryDisplayName(it) },
                            onQuerySize = { viewModel.repository.mediaSource.queryFileSize(it) },
                            onShareFile = { uri, mime, title ->
                                viewModel.repository.mediaSource.shareFileUri(uri, mime, title)
                            },
                            onOpenAudioLibrary = {
                                hasAudioPermission = checkAudioPermission()
                                if (hasAudioPermission) viewModel.refreshAudio()
                                overlayStack = overlayStack.dropLast(1) + OverlayRoute.Audio
                            },
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.Compressor -> {
                        CompressorScreen(
                            allMedia = allMedia,
                            onCompressImage = viewModel::compressImage,
                            onCompressVideo = viewModel::compressVideo,
                            onQueryName = { viewModel.repository.mediaSource.queryDisplayName(it) },
                            onQuerySize = { viewModel.repository.mediaSource.queryFileSize(it) },
                            onShareFile = { uri, mime, title ->
                                viewModel.repository.mediaSource.shareFileUri(uri, mime, title)
                            },
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.FileManager -> {
                        FileManagerScreen(
                            files = deviceFiles,
                            onRefresh = viewModel::refreshDeviceFiles,
                            onLoadSafChildren = viewModel::loadSafFolderChildren,
                            onViewFileInApp = { file ->
                                pushOverlay(OverlayRoute.InAppFileViewer(file))
                            },
                            onOpenFile = { uri, mime ->
                                viewModel.repository.mediaSource.openFileUri(uri, mime)
                            },
                            onShareFile = { uri, mime, title ->
                                viewModel.repository.mediaSource.shareFileUri(uri, mime, title)
                            },
                            onBack = ::popOverlay
                        )
                    }

                    is OverlayRoute.InAppFileViewer -> {
                        InAppFileViewerScreen(
                            file = route.file,
                            onOpenExternal = { uri, mime ->
                                viewModel.repository.mediaSource.openFileUri(uri, mime)
                            },
                            onShare = { uri, mime, title ->
                                viewModel.repository.mediaSource.shareFileUri(uri, mime, title)
                            },
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.Search -> {
                        SearchScreen(
                            query = searchQuery,
                            typeFilter = searchFilter,
                            results = searchResults,
                            onQueryChange = viewModel::updateSearchQuery,
                            onFilterChange = viewModel::updateSearchTypeFilter,
                            onOpenViewer = { item ->
                                val idx = searchResults.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                pushOverlay(OverlayRoute.Viewer(searchResults, idx))
                            },
                            onLongPressContext = { contextItem = it },
                            onRefreshSearch = viewModel::runSearch,
                            onBack = ::popOverlay
                        )
                    }

                    OverlayRoute.Settings -> {
                        SettingsScreen(
                            settings = settings,
                            onChangeColumns = viewModel::setDefaultColumns,
                            onChangeSortOrder = viewModel::setSortOrder,
                            onChangeThemeMode = viewModel::setThemeMode,
                            onChangeDynamicColor = viewModel::setDynamicColor,
                            onChangeAccentPalette = viewModel::setAccentPalette,
                            onChangeCustomAccentHue = viewModel::setCustomAccentHue,
                            onChangeAutoPlay = viewModel::setAutoPlayVideos,
                            onChangeShowHidden = viewModel::setShowHiddenAlbums,
                            onChangeRetentionDays = viewModel::setTrashRetentionDays,
                            onChangeVaultPin = { pushOverlay(OverlayRoute.PrivateAlbum(forceResetPin = true)) },
                            onBack = ::popOverlay
                        )
                    }
                }
            }

            // Signature One UI 7 Floating Pill 4-Tab Bottom Navigation Bar
            AnimatedVisibility(
                visible = showFloatingBottomBar,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                FloatingPillBottomNav(
                    currentTab = currentTab,
                    onSelectTab = { tab ->
                        albumsQuickSheetOpen = false
                        currentTab = tab
                    }
                )
            }
        }
    }

    // Long-press 14-action context menu sheet
    contextItem?.let { item ->
        MediaContextMenuSheet(
            item = item,
            onDismiss = { contextItem = null },
            onAction = { action -> handleContextAction(item, action) }
        )
    }

    // Details dialog
    detailsDialogInfo?.let { (_, info) ->
        AlertDialog(
            onDismissRequest = { detailsDialogInfo = null },
            title = { Text(stringResource(R.string.viewer_info_title)) },
            text = {
                Column {
                    Text("Name: ${info.fileName}", style = MaterialTheme.typography.bodyMedium)
                    Text("Path: ${info.path}", style = MaterialTheme.typography.bodyMedium)
                    Text("Date: ${info.dateFormatted}", style = MaterialTheme.typography.bodyMedium)
                    Text("Size: ${Formatters.formatFileSize(info.sizeBytes)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Resolution: ${info.resolution}", style = MaterialTheme.typography.bodyMedium)
                    info.cameraModel?.let { Text("Camera: $it", style = MaterialTheme.typography.bodyMedium) }
                    info.aperture?.let { Text("Aperture: $it  ${info.iso.orEmpty()}", style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsDialogInfo = null }) { Text(stringResource(R.string.action_done)) }
            }
        )
    }

    // Copy / Move to Album Picker
    albumPickerTarget?.let { (media, isMove) ->
        AlertDialog(
            onDismissRequest = { albumPickerTarget = null },
            title = { Text(if (isMove) "Move to album" else "Copy to album") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(albums.filter { !it.isSmart }, key = { it.id }) { album: Album ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isMove) viewModel.moveToAlbum(media, album)
                                    else viewModel.copyToAlbum(media, album)
                                    albumReloadTick++
                                    albumPickerTarget = null
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(album.name, style = MaterialTheme.typography.bodyLarge)
                                Text("${album.itemCount} items", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val newId = viewModel.repository.createCustomAlbum("Group ${albums.count { it.isCustom } + 1}")
                                    viewModel.repository.addMediaToAlbum(newId, media)
                                    albumReloadTick++
                                    viewModel.emitToast("Created new album & added item")
                                    albumPickerTarget = null
                                }
                            }
                        ) { Text("+ Create new album") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { albumPickerTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Add tag dialog
    tagDialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { tagDialogItem = null },
            title = { Text(stringResource(R.string.ctx_add_tag)) },
            text = {
                OutlinedTextField(
                    value = tagDraft,
                    onValueChange = { tagDraft = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateTags(item, tagDraft)
                        tagDialogItem = null
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { tagDialogItem = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Edit location dialog
    locationDialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { locationDialogItem = null },
            title = { Text(stringResource(R.string.ctx_edit_location)) },
            text = {
                OutlinedTextField(
                    value = locationDraft,
                    onValueChange = { locationDraft = it },
                    label = { Text("Place / City") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateLocation(item, locationDraft)
                        locationDialogItem = null
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { locationDialogItem = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Edit date & time dialog (quick adjustment presets)
    dateShiftItem?.let { item ->
        AlertDialog(
            onDismissRequest = { dateShiftItem = null },
            title = { Text(stringResource(R.string.ctx_edit_datetime)) },
            text = {
                Column {
                    Text(
                        "Current: ${SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(item.effectiveTimestamp))}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = {
                        viewModel.updateDateTaken(item, System.currentTimeMillis())
                        dateShiftItem = null
                    }) { Text("Set to Today (now)") }
                    TextButton(onClick = {
                        viewModel.updateDateTaken(item, item.effectiveTimestamp - 86_400_000L)
                        dateShiftItem = null
                    }) { Text("Shift back 1 day") }
                    TextButton(onClick = {
                        viewModel.updateDateTaken(item, item.effectiveTimestamp + 86_400_000L)
                        dateShiftItem = null
                    }) { Text("Shift forward 1 day") }
                }
            },
            confirmButton = {
                TextButton(onClick = { dateShiftItem = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun FloatingPillBottomNav(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isLight) 0.94f else 0.92f),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .border(
                width = 0.85.dp,
                color = if (isLight) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(999.dp)
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            MainTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val activeBg = MaterialTheme.colorScheme.primaryContainer
                val fgColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) activeBg else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab(tab) }
                        .testTag("nav_tab_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (selected) tab.iconSelected else tab.iconUnselected,
                        contentDescription = stringResource(tab.labelRes),
                        tint = fgColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
