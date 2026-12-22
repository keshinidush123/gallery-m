package com.example.ui

import android.app.PendingIntent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.create.DrawStroke
import com.example.data.create.TextOverlay
import com.example.data.repo.GalleryRepository
import com.example.domain.model.Album
import com.example.domain.model.AlbumSortOrder
import com.example.domain.model.CollageLayoutType
import com.example.domain.model.CollectionGroup
import com.example.domain.model.EditParams
import com.example.domain.model.GallerySettings
import com.example.domain.model.MediaExifInfo
import com.example.domain.model.MediaItem
import com.example.domain.model.PdfPageSize
import com.example.domain.model.PrivateMediaItem
import com.example.domain.model.SearchTypeFilter
import com.example.domain.model.SortOrder
import com.example.domain.model.StorageStats
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(val repository: GalleryRepository) : ViewModel() {

    private val _selectedAlbumId = MutableStateFlow(GalleryRepository.ALL_ALBUM)
    val selectedAlbumId: StateFlow<String> = _selectedAlbumId.asStateFlow()

    private val _selectedMediaIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedMediaIds: StateFlow<Set<Long>> = _selectedMediaIds.asStateFlow()

    private val _albumSortOrder = MutableStateFlow(AlbumSortOrder.DEFAULT)
    val albumSortOrder: StateFlow<AlbumSortOrder> = _albumSortOrder.asStateFlow()

    private val _albumListMode = MutableStateFlow(false)
    val albumListMode: StateFlow<Boolean> = _albumListMode.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val _isPartialAccess = MutableStateFlow(false)
    val isPartialAccess: StateFlow<Boolean> = _isPartialAccess.asStateFlow()

    private val _isLoadingInitial = MutableStateFlow(true)
    val isLoadingInitial: StateFlow<Boolean> = _isLoadingInitial.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchTypeFilter = MutableStateFlow(SearchTypeFilter.ALL)
    val searchTypeFilter: StateFlow<SearchTypeFilter> = _searchTypeFilter.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    val settings: StateFlow<GallerySettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GallerySettings()
    )

    val allVisibleMedia: StateFlow<List<MediaItem>> = repository.visibleMediaFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val filteredPicturesState: StateFlow<UiState<List<MediaItem>>> = combine(
        repository.visibleMediaFlow,
        repository.albumCrossRefsFlow,
        _selectedAlbumId,
        _isLoadingInitial,
        _hasPermission
    ) { media, crossRefs, albumId, loading, granted ->
        if (!granted) return@combine UiState.Empty
        if (loading && media.isEmpty()) return@combine UiState.Loading
        val filtered = when {
            albumId == GalleryRepository.ALL_ALBUM -> media
            albumId == GalleryRepository.SMART_CAMERA -> media.filter {
                it.bucketName.equals("Camera", true) || it.relativePath.contains("DCIM/Camera", true)
            }
            albumId == GalleryRepository.SMART_SCREENSHOTS -> media.filter {
                it.bucketName.contains("Screenshot", true) || it.displayName.contains("Screenshot", true)
            }
            albumId == GalleryRepository.SMART_VIDEOS -> media.filter { it.isVideo }
            albumId == GalleryRepository.SMART_DOWNLOADS -> media.filter {
                it.bucketName.contains("Download", true) || it.relativePath.contains("Download", true)
            }
            albumId == GalleryRepository.SMART_FAVOURITES -> media.filter { it.isFavourite }
            albumId == GalleryRepository.SMART_RECENT -> {
                val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                media.filter { it.effectiveTimestamp >= weekAgo }
            }
            albumId == GalleryRepository.SMART_WHATSAPP -> media.filter {
                it.bucketName.contains("WhatsApp", true)
            }
            albumId.startsWith("bucket:") -> {
                val bId = albumId.removePrefix("bucket:")
                media.filter { it.bucketId == bId }
            }
            else -> {
                val ids = crossRefs.filter { it.albumId == albumId }.map { it.mediaId }.toSet()
                media.filter { ids.contains(it.id) }
            }
        }
        if (filtered.isEmpty()) UiState.Empty else UiState.Content(filtered)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val albums: StateFlow<List<Album>> = combine(
        repository.albumsFlow,
        _albumSortOrder
    ) { list, sort ->
        when (sort) {
            AlbumSortOrder.DEFAULT -> list.sortedBy { it.sortOrder }
            AlbumSortOrder.NAME -> list.sortedBy { it.name.lowercase() }
            AlbumSortOrder.COUNT -> list.sortedByDescending { it.itemCount }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val collections: StateFlow<List<CollectionGroup>> = repository.collectionsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val trashedMedia: StateFlow<List<MediaItem>> = repository.trashedMediaFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val vaultItems: StateFlow<List<PrivateMediaItem>> = repository.vaultItemsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val hasVaultPin: StateFlow<Boolean> = repository.hasVaultPinFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )

    val audioTracks: StateFlow<List<com.example.domain.model.AudioTrack>> = repository.audioTracksFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val deviceFiles: StateFlow<List<com.example.domain.model.DeviceFileItem>> = repository.deviceFilesFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val storageStats: StateFlow<StorageStats> = repository.storageStatsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        StorageStats(0, 0, 0, 0, 0, 0, 0, 0)
    )

    fun updatePermissionStatus(granted: Boolean, partial: Boolean) {
        _hasPermission.value = granted
        _isPartialAccess.value = partial
        if (granted) {
            refreshMedia()
        } else {
            _isLoadingInitial.value = false
        }
    }

    fun refreshMedia() {
        viewModelScope.launch {
            try {
                repository.refreshMedia()
            } finally {
                _isLoadingInitial.value = false
            }
        }
    }

    fun refreshAudio() {
        viewModelScope.launch { repository.refreshAudio() }
    }

    fun refreshDeviceFiles() {
        viewModelScope.launch { repository.refreshDeviceFiles() }
    }

    suspend fun loadSafFolderChildren(treeUri: Uri, parentDocId: String): List<com.example.domain.model.DeviceFileItem> =
        repository.loadSafFolderChildren(treeUri, parentDocId)

    suspend fun convertVideoToAudio(
        videoUri: Uri,
        baseName: String,
        volumePercent: Int = 100,
        bitrateKbps: Int = 128,
        onProgress: (Float) -> Unit
    ): Result<com.example.domain.model.ToolResult> =
        repository.convertVideoToAudio(videoUri, baseName, volumePercent, bitrateKbps, onProgress)

    suspend fun compressImage(
        imageUri: Uri,
        baseName: String,
        quality: Int,
        maxSide: Int,
        useWebp: Boolean
    ): Result<com.example.domain.model.ToolResult> =
        repository.compressImage(imageUri, baseName, quality, maxSide, useWebp)

    suspend fun compressVideo(
        videoUri: Uri,
        baseName: String,
        maxHeight: Int,
        targetBitrateBps: Int,
        onProgress: (Float) -> Unit
    ): Result<com.example.domain.model.ToolResult> =
        repository.compressVideo(videoUri, baseName, maxHeight, targetBitrateBps, onProgress)

    fun selectAlbumFilter(albumId: String) {
        _selectedAlbumId.value = albumId
    }

    fun setAlbumSortOrder(order: AlbumSortOrder) {
        _albumSortOrder.value = order
    }

    fun toggleAlbumListMode() {
        _albumListMode.value = !_albumListMode.value
    }

    // Selection
    fun toggleSelection(mediaId: Long) {
        val current = _selectedMediaIds.value
        _selectedMediaIds.value = if (current.contains(mediaId)) current - mediaId else current + mediaId
    }

    fun clearSelection() {
        _selectedMediaIds.value = emptySet()
    }

    fun selectAllVisible(items: List<MediaItem>) {
        _selectedMediaIds.value = items.map { it.id }.toSet()
    }

    fun getSelectedItems(): List<MediaItem> {
        val ids = _selectedMediaIds.value
        return allVisibleMedia.value.filter { ids.contains(it.id) }
    }

    // Actions
    fun toggleFavourite(item: MediaItem) {
        viewModelScope.launch {
            repository.toggleFavourite(item)
            emitToast(if (item.isFavourite) "Removed from favourites" else "Added to favourites")
        }
    }

    fun updateTags(item: MediaItem, tags: String) {
        viewModelScope.launch {
            repository.setTags(item, tags)
            emitToast("Tags updated")
        }
    }

    fun updateDateTaken(item: MediaItem, timestampMs: Long) {
        viewModelScope.launch {
            repository.setDateOverride(item, timestampMs)
            emitToast("Date & time updated")
        }
    }

    fun updateLocation(item: MediaItem, location: String) {
        viewModelScope.launch {
            repository.setLocationLabel(item, location)
            emitToast("Location saved")
        }
    }

    fun moveSelectedToTrash() {
        val selected = getSelectedItems()
        if (selected.isEmpty()) return
        moveToTrash(selected)
        clearSelection()
    }

    fun moveToTrash(items: List<MediaItem>) {
        viewModelScope.launch {
            repository.moveToTrash(items)
            emitToast("Moved ${items.size} item(s) to Recycle bin")
        }
    }

    fun restoreFromTrash(items: List<MediaItem>) {
        viewModelScope.launch {
            repository.restoreFromTrash(items)
            emitToast("Restored ${items.size} item(s)")
        }
    }

    fun buildDeleteRequest(items: List<MediaItem>): PendingIntent? {
        return repository.buildSystemDeleteIntent(items)
    }

    fun deletePermanently(items: List<MediaItem>) {
        viewModelScope.launch {
            repository.deletePermanently(items)
            emitToast("Deleted permanently")
        }
    }

    fun copyToClipboard(item: MediaItem) {
        repository.mediaSource.copyUriToClipboard(item)
        emitToast("Copied to clipboard")
    }

    fun copyToAlbum(item: MediaItem, album: Album) {
        viewModelScope.launch {
            if (album.isCustom) {
                repository.addMediaToAlbum(album.id, item)
                emitToast("Added to ${album.name}")
            } else {
                val uri = repository.copyMediaToFolder(item, album.name)
                emitToast(if (uri != null) "Copied to ${album.name}" else "Could not copy file")
            }
        }
    }

    fun moveToAlbum(item: MediaItem, album: Album) {
        viewModelScope.launch {
            if (album.isCustom) {
                repository.addMediaToAlbum(album.id, item)
                emitToast("Moved to ${album.name}")
            } else {
                val uri = repository.copyMediaToFolder(item, album.name)
                if (uri != null) {
                    emitToast("Copied to ${album.name}")
                } else {
                    emitToast("Could not move file")
                }
            }
        }
    }

    fun createAlbum(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createCustomAlbum(name)
            emitToast("Created album \"$name\"")
        }
    }

    fun renameAlbum(albumId: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.renameCustomAlbum(albumId, name)
            emitToast("Album renamed")
        }
    }

    fun deleteCustomAlbum(albumId: String) {
        viewModelScope.launch {
            repository.deleteCustomAlbum(albumId)
            emitToast("Album removed")
        }
    }

    fun shareItems(items: List<MediaItem>) {
        repository.mediaSource.shareMedia(items)
    }

    fun openInOtherWindow(item: MediaItem) {
        repository.mediaSource.openInOtherWindow(item)
    }

    // Search
    fun updateSearchQuery(q: String) {
        _searchQuery.value = q
        runSearch()
    }

    fun updateSearchTypeFilter(filter: SearchTypeFilter) {
        _searchTypeFilter.value = filter
        runSearch()
    }

    fun runSearch() {
        viewModelScope.launch {
            _searchResults.value = repository.searchMedia(
                query = _searchQuery.value,
                typeFilter = _searchTypeFilter.value,
                onlyFav = _searchTypeFilter.value == SearchTypeFilter.FAVOURITES
            )
        }
    }

    // Vault
    fun moveToPrivateVault(item: MediaItem) {
        moveMultipleToPrivateVault(listOf(item))
    }

    fun moveMultipleToPrivateVault(items: List<MediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            var moved = 0
            items.forEach { item ->
                if (repository.vaultManager.moveToVault(item)) moved++
            }
            if (moved > 0) {
                repository.refreshMedia()
                emitToast("$moved item(s) encrypted & moved to Secured folder")
            } else {
                emitToast("Could not move items to Secured folder")
            }
        }
    }

    suspend fun setupVaultPin(pin: String): Boolean {
        val ok = repository.vaultManager.setupPin(pin)
        if (ok) {
            _vaultUnlocked.value = true
            emitToast("6-digit password saved")
        }
        return ok
    }

    fun resetVaultPin() {
        viewModelScope.launch {
            repository.vaultManager.clearPin()
            _vaultUnlocked.value = false
            emitToast("Password reset — set a new 6-digit PIN")
        }
    }

    suspend fun verifyVaultPin(pin: String): Boolean {
        val ok = repository.vaultManager.verifyPin(pin)
        if (ok) _vaultUnlocked.value = true
        return ok
    }

    fun unlockVaultViaBiometric() {
        _vaultUnlocked.value = true
        repository.vaultManager.resetBackgroundTimer()
    }

    fun lockVault() {
        _vaultUnlocked.value = false
    }

    fun onAppBackgrounded() {
        repository.vaultManager.markBackgrounded()
    }

    fun onAppForegrounded() {
        if (repository.vaultManager.shouldAutoLock()) {
            _vaultUnlocked.value = false
        }
        repository.vaultManager.resetBackgroundTimer()
    }

    fun restoreFromVault(item: PrivateMediaItem) {
        viewModelScope.launch {
            val uri = repository.vaultManager.restoreFromVault(item)
            if (uri != null) {
                repository.refreshMedia()
                emitToast("Restored to gallery")
            } else {
                emitToast("Could not restore item")
            }
        }
    }

    fun deleteFromVault(item: PrivateMediaItem) {
        viewModelScope.launch {
            repository.vaultManager.deleteFromVaultPermanently(item)
            emitToast("Removed from Private album")
        }
    }

    // Editor & Studio helpers
    suspend fun readExif(item: MediaItem): MediaExifInfo = repository.readExif(item)
    suspend fun decodeBitmap(uri: Uri, maxDim: Int = 1400): Bitmap? =
        repository.mediaSource.decodeSampledBitmap(uri, maxDim)

    suspend fun renderPreview(
        src: Bitmap,
        params: EditParams,
        strokes: List<DrawStroke>,
        texts: List<TextOverlay>
    ): Bitmap = repository.renderPreviewEdit(src, params, strokes, texts)

    suspend fun runAiEraser(src: Bitmap, mask: List<DrawStroke>): Bitmap =
        repository.runAiEraser(src, mask)

    suspend fun saveEdited(
        item: MediaItem,
        bitmap: Bitmap,
        params: EditParams,
        overwrite: Boolean
    ): Uri? {
        val uri = repository.saveEditedImage(item, bitmap, params, overwrite)
        emitToast(if (uri != null) "Saved edited photo" else "Save failed")
        return uri
    }

    suspend fun exportCollage(
        items: List<MediaItem>,
        layout: CollageLayoutType,
        spacingPx: Float,
        cornerRadiusPx: Float,
        bgColor: Int
    ): Uri? {
        val uri = repository.createAndSaveCollage(items, layout, spacingPx, cornerRadiusPx, bgColor)
        emitToast(if (uri != null) "Collage saved to Pictures/GalleryCollages" else "Failed to create collage")
        return uri
    }

    suspend fun exportGif(items: List<MediaItem>, fps: Int): Uri? {
        val uri = repository.createAndSaveGif(items, fps)
        emitToast(if (uri != null) "GIF saved to Downloads/GalleryGIF" else "Failed to create GIF")
        return uri
    }

    suspend fun exportMovie(items: List<MediaItem>, secondsPerPhoto: Int): Uri? {
        val uri = repository.createAndSaveMovie(items, secondsPerPhoto)
        emitToast(if (uri != null) "Movie saved to Downloads/GalleryMovies" else "Video encoder unavailable on this device")
        return uri
    }

    suspend fun exportPdf(items: List<MediaItem>, pageSize: PdfPageSize): Uri? {
        val uri = repository.createAndSavePdf(items, pageSize)
        emitToast(if (uri != null) "PDF saved to Downloads/GalleryPDF" else "Failed to export PDF")
        return uri
    }

    // Settings
    fun setDefaultColumns(cols: Int) { viewModelScope.launch { repository.setDefaultColumns(cols) } }
    fun setSortOrder(order: SortOrder) { viewModelScope.launch { repository.setSortOrder(order) } }
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { repository.setThemeMode(mode) } }
    fun setDynamicColor(enabled: Boolean) { viewModelScope.launch { repository.setDynamicColor(enabled) } }
    fun setAccentPalette(palette: com.example.domain.model.AccentPalette) { viewModelScope.launch { repository.setAccentPalette(palette) } }
    fun setCustomAccentHue(hue: Float) { viewModelScope.launch { repository.setCustomAccentHue(hue) } }
    fun setAutoPlayVideos(enabled: Boolean) { viewModelScope.launch { repository.setAutoPlayVideos(enabled) } }
    fun setShowHiddenAlbums(show: Boolean) { viewModelScope.launch { repository.setShowHiddenAlbums(show) } }
    fun setTrashRetentionDays(days: Int) { viewModelScope.launch { repository.setTrashRetentionDays(days) } }

    fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    class Factory(private val repository: GalleryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GalleryViewModel(repository) as T
        }
    }
}
