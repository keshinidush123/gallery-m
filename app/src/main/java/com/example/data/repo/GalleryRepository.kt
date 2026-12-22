package com.example.data.repo

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.create.DrawStroke
import com.example.data.create.ImageEditorEngine
import com.example.data.create.MediaExportEngine
import com.example.data.create.MediaToolsEngine
import com.example.data.create.TextOverlay
import com.example.data.db.AlbumEntity
import com.example.data.db.AlbumItemCrossRef
import com.example.data.db.EditHistoryEntity
import com.example.data.db.GalleryDao
import com.example.data.db.MediaMetaEntity
import com.example.data.media.MediaStoreDataSource
import com.example.data.prefs.GalleryPreferences
import com.example.data.vault.PrivateVaultManager
import com.example.domain.model.Album
import com.example.domain.model.AudioTrack
import com.example.domain.model.CollageLayoutType
import com.example.domain.model.CollectionCategory
import com.example.domain.model.CollectionGroup
import com.example.domain.model.DeviceFileItem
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
import com.example.domain.model.ToolResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class GalleryRepository(
    private val context: Context,
    private val dao: GalleryDao,
    val mediaSource: MediaStoreDataSource,
    private val prefs: GalleryPreferences,
    val vaultManager: PrivateVaultManager,
    val exportEngine: MediaExportEngine
) {
    val toolsEngine: MediaToolsEngine = MediaToolsEngine(context, mediaSource)
    private val _rawMediaFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _audioFlow = MutableStateFlow<List<AudioTrack>>(emptyList())
    private val _deviceFilesFlow = MutableStateFlow<List<DeviceFileItem>>(emptyList())
    private val _isRefreshing = MutableStateFlow(false)

    val settingsFlow: Flow<GallerySettings> = prefs.settingsFlow
    val isRefreshing: Flow<Boolean> = _isRefreshing
    val audioTracksFlow: Flow<List<AudioTrack>> = _audioFlow
    val deviceFilesFlow: Flow<List<DeviceFileItem>> = _deviceFilesFlow
    val vaultItemsFlow: Flow<List<PrivateMediaItem>> = vaultManager.vaultItems
    val hasVaultPinFlow: Flow<Boolean> = vaultManager.hasPin

    val allMediaMergedFlow: Flow<List<MediaItem>> = combine(
        _rawMediaFlow,
        dao.observeAllMeta(),
        prefs.settingsFlow
    ) { rawList, metaList, settings ->
        val metaMap = metaList.associateBy { it.id }
        val merged = rawList.map { item ->
            val meta = metaMap[item.id]
            if (meta != null) {
                item.copy(
                    dateTaken = if (meta.dateTakenOverride > 0L) meta.dateTakenOverride else item.dateTaken,
                    isFavourite = meta.isFavourite,
                    isHidden = meta.isHidden,
                    isTrashed = meta.isTrashed,
                    trashedAt = meta.trashedAt,
                    tags = meta.tags,
                    locationLabel = meta.locationLabel,
                    ocrText = meta.ocrText
                )
            } else item
        }
        when (settings.sortOrder) {
            SortOrder.DATE_DESC -> merged.sortedByDescending { it.effectiveTimestamp }
            SortOrder.DATE_ASC -> merged.sortedBy { it.effectiveTimestamp }
            SortOrder.NAME_ASC -> merged.sortedBy { it.displayName.lowercase(Locale.getDefault()) }
            SortOrder.SIZE_DESC -> merged.sortedByDescending { it.size }
        }
    }

    val visibleMediaFlow: Flow<List<MediaItem>> = combine(
        allMediaMergedFlow,
        prefs.settingsFlow
    ) { all, settings ->
        all.filter { item -> !item.isTrashed && (settings.showHiddenAlbums || !item.isHidden) }
    }

    val trashedMediaFlow: Flow<List<MediaItem>> = allMediaMergedFlow.combine(_isRefreshing) { all, _ ->
        all.filter { it.isTrashed }.sortedByDescending { it.trashedAt }
    }

    val albumsFlow: Flow<List<Album>> = combine(
        visibleMediaFlow,
        dao.observeCustomAlbums(),
        dao.observeAlbumCrossRefs(),
        prefs.settingsFlow
    ) { media, customEntities, crossRefs, settings ->
        val result = mutableListOf<Album>()

        // Smart albums
        val camera = media.filter {
            it.bucketName.equals("Camera", true) || it.relativePath.contains("DCIM/Camera", true)
        }
        if (camera.isNotEmpty() || media.isNotEmpty()) {
            result.add(
                Album(
                    id = SMART_CAMERA,
                    name = "Camera",
                    coverUri = camera.firstOrNull()?.uri ?: media.firstOrNull()?.uri,
                    itemCount = camera.size,
                    isSmart = true,
                    sortOrder = 0
                )
            )
        }

        val screenshots = media.filter {
            it.bucketName.contains("Screenshot", true) || it.displayName.contains("Screenshot", true)
        }
        result.add(
            Album(
                id = SMART_SCREENSHOTS,
                name = "Screenshots",
                coverUri = screenshots.firstOrNull()?.uri,
                itemCount = screenshots.size,
                isSmart = true,
                sortOrder = 1
            )
        )

        val videos = media.filter { it.isVideo }
        result.add(
            Album(
                id = SMART_VIDEOS,
                name = "Videos",
                coverUri = videos.firstOrNull()?.uri,
                itemCount = videos.size,
                isSmart = true,
                sortOrder = 2
            )
        )

        val downloads = media.filter {
            it.bucketName.contains("Download", true) || it.relativePath.contains("Download", true)
        }
        result.add(
            Album(
                id = SMART_DOWNLOADS,
                name = "Downloads",
                coverUri = downloads.firstOrNull()?.uri,
                itemCount = downloads.size,
                isSmart = true,
                sortOrder = 3
            )
        )

        val favourites = media.filter { it.isFavourite }
        result.add(
            Album(
                id = SMART_FAVOURITES,
                name = "Favourites",
                coverUri = favourites.firstOrNull()?.uri,
                itemCount = favourites.size,
                isSmart = true,
                sortOrder = 4
            )
        )

        val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val recent = media.filter { it.effectiveTimestamp >= weekAgo }
        result.add(
            Album(
                id = SMART_RECENT,
                name = "Recent",
                coverUri = recent.firstOrNull()?.uri,
                itemCount = recent.size,
                isSmart = true,
                sortOrder = 5
            )
        )

        val whatsapp = media.filter { it.bucketName.contains("WhatsApp", true) }
        if (whatsapp.isNotEmpty()) {
            result.add(
                Album(
                    id = SMART_WHATSAPP,
                    name = "WhatsApp Images",
                    coverUri = whatsapp.firstOrNull()?.uri,
                    itemCount = whatsapp.size,
                    isSmart = true,
                    sortOrder = 6
                )
            )
        }

        // Device folder buckets (non-duplicate names)
        val smartNames = setOf("camera", "screenshots", "screenshot", "videos", "download", "downloads", "whatsapp images")
        val byBucket = media.groupBy { it.bucketId }
        byBucket.forEach { (bucketId, items) ->
            val name = items.firstOrNull()?.bucketName ?: return@forEach
            if (!smartNames.contains(name.lowercase(Locale.getDefault()))) {
                result.add(
                    Album(
                        id = "bucket:$bucketId",
                        name = name,
                        coverUri = items.firstOrNull()?.uri,
                        itemCount = items.size,
                        isSmart = false,
                        isCustom = false,
                        bucketId = bucketId,
                        sortOrder = 100
                    )
                )
            }
        }

        // Custom user albums from Room
        val refsByAlbum = crossRefs.groupBy { it.albumId }
        val mediaById = media.associateBy { it.id }
        customEntities.forEach { entity ->
            if (!settings.showHiddenAlbums && entity.isHidden) return@forEach
            val ids = refsByAlbum[entity.id]?.map { it.mediaId } ?: emptyList()
            val albumItems = ids.mapNotNull { mediaById[it] }
            result.add(
                Album(
                    id = entity.id,
                    name = entity.name,
                    coverUri = albumItems.firstOrNull()?.uri ?: entity.coverUri,
                    itemCount = albumItems.size,
                    isSmart = false,
                    isCustom = true,
                    isHidden = entity.isHidden,
                    sortOrder = 50 + entity.sortOrder
                )
            )
        }

        result
    }

    val collectionsFlow: Flow<List<CollectionGroup>> = visibleMediaFlow.combine(_isRefreshing) { media, _ ->
        val groups = mutableListOf<CollectionGroup>()
        val nowCal = Calendar.getInstance()
        val todayMonth = nowCal.get(Calendar.MONTH)
        val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val thisYear = nowCal.get(Calendar.YEAR)

        // On this day
        val onThisDay = media.filter { item ->
            val cal = Calendar.getInstance().apply { timeInMillis = item.effectiveTimestamp }
            cal.get(Calendar.MONTH) == todayMonth &&
                cal.get(Calendar.DAY_OF_MONTH) == todayDay &&
                cal.get(Calendar.YEAR) < thisYear
        }.ifEmpty { media.take(8) }
        if (onThisDay.isNotEmpty()) {
            groups.add(
                CollectionGroup(
                    id = "col:on_this_day",
                    title = "On this day",
                    subtitle = "${onThisDay.size} memories",
                    category = CollectionCategory.ON_THIS_DAY,
                    coverUri = onThisDay.first().uri,
                    itemIds = onThisDay.map { it.id }
                )
            )
        }

        // People & portraits (tall aspect / portrait / DCIM heuristics)
        val portraits = media.filter {
            !it.isVideo && (it.height > it.width * 1.1f || it.bucketName.contains("Portrait", true) || it.tags.contains("people", true))
        }
        groups.add(
            CollectionGroup(
                id = "col:people",
                title = "People & portraits",
                subtitle = "${portraits.size} items",
                category = CollectionCategory.PEOPLE,
                coverUri = portraits.firstOrNull()?.uri,
                itemIds = portraits.map { it.id }
            )
        )

        // Places (items with location labels or camera photos)
        val places = media.filter { it.locationLabel.isNotBlank() || it.bucketName.equals("Camera", true) }
        groups.add(
            CollectionGroup(
                id = "col:places",
                title = "Places",
                subtitle = "${places.size} items",
                category = CollectionCategory.PLACES,
                coverUri = places.firstOrNull()?.uri,
                itemIds = places.map { it.id }
            )
        )

        // Things & nature (landscape shots)
        val things = media.filter { !it.isVideo && it.width >= it.height }
        groups.add(
            CollectionGroup(
                id = "col:things",
                title = "Things & scenes",
                subtitle = "${things.size} items",
                category = CollectionCategory.THINGS,
                coverUri = things.firstOrNull()?.uri,
                itemIds = things.map { it.id }
            )
        )

        // Documents (WhatsApp docs / downloads / scan / high-contrast keywords)
        val docs = media.filter {
            it.displayName.contains("doc", true) ||
                it.displayName.contains("scan", true) ||
                it.displayName.contains("receipt", true) ||
                it.bucketName.contains("Document", true) ||
                it.ocrText.isNotBlank()
        }
        groups.add(
            CollectionGroup(
                id = "col:documents",
                title = "Documents",
                subtitle = "${docs.size} items",
                category = CollectionCategory.DOCUMENTS,
                coverUri = docs.firstOrNull()?.uri,
                itemIds = docs.map { it.id }
            )
        )

        // Screenshots
        val shots = media.filter {
            it.bucketName.contains("Screenshot", true) || it.displayName.contains("Screenshot", true)
        }
        groups.add(
            CollectionGroup(
                id = "col:screenshots",
                title = "Screenshots",
                subtitle = "${shots.size} items",
                category = CollectionCategory.SCREENSHOTS,
                coverUri = shots.firstOrNull()?.uri,
                itemIds = shots.map { it.id }
            )
        )

        groups
    }

    val storageStatsFlow: Flow<StorageStats> = combine(
        allMediaMergedFlow,
        vaultItemsFlow
    ) { all, vault ->
        val active = all.filter { !it.isTrashed }
        val photos = active.filter { !it.isVideo }
        val videos = active.filter { it.isVideo }
        val trash = all.filter { it.isTrashed }
        StorageStats(
            photoCount = photos.size,
            photoBytes = photos.sumOf { it.size },
            videoCount = videos.size,
            videoBytes = videos.sumOf { it.size },
            trashCount = trash.size,
            trashBytes = trash.sumOf { it.size },
            vaultCount = vault.size,
            vaultBytes = vault.sumOf { it.sizeBytes }
        )
    }

    val albumCrossRefsFlow: Flow<List<AlbumItemCrossRef>> = dao.observeAlbumCrossRefs()

    suspend fun refreshMedia() {
        _isRefreshing.value = true
        try {
            val order = prefs.settingsFlow.first().sortOrder
            val loaded = mediaSource.loadAllMedia(order)
            _rawMediaFlow.value = loaded
            _audioFlow.value = mediaSource.loadAllAudio()
            _deviceFilesFlow.value = mediaSource.loadDeviceDocuments()
        } finally {
            _isRefreshing.value = false
        }
    }

    suspend fun refreshAudio() {
        _audioFlow.value = mediaSource.loadAllAudio()
    }

    suspend fun refreshDeviceFiles() {
        _deviceFilesFlow.value = mediaSource.loadDeviceDocuments()
    }

    suspend fun loadSafFolderChildren(treeUri: Uri, parentDocId: String): List<DeviceFileItem> =
        mediaSource.loadSafFolderChildren(treeUri, parentDocId)

    suspend fun convertVideoToAudio(
        videoUri: Uri,
        baseName: String,
        volumePercent: Int = 100,
        bitrateKbps: Int = 128,
        onProgress: (Float) -> Unit
    ): Result<ToolResult> {
        val result = toolsEngine.convertVideoToAudio(videoUri, baseName, volumePercent, bitrateKbps, onProgress)
        if (result.isSuccess) {
            refreshAudio()
        }
        return result
    }

    suspend fun compressImage(
        imageUri: Uri,
        baseName: String,
        quality: Int,
        maxSide: Int,
        useWebp: Boolean
    ): Result<ToolResult> {
        val result = toolsEngine.compressImage(imageUri, baseName, quality, maxSide, useWebp)
        if (result.isSuccess) {
            refreshMedia()
        }
        return result
    }

    suspend fun compressVideo(
        videoUri: Uri,
        baseName: String,
        maxHeight: Int,
        targetBitrateBps: Int,
        onProgress: (Float) -> Unit
    ): Result<ToolResult> {
        val result = toolsEngine.compressVideo(videoUri, baseName, maxHeight, targetBitrateBps, onProgress)
        if (result.isSuccess) {
            refreshMedia()
        }
        return result
    }

    suspend fun filterByAlbumId(albumId: String?): List<MediaItem> {
        val media = visibleMediaFlow.first()
        if (albumId.isNullOrBlank() || albumId == ALL_ALBUM) return media
        return when {
            albumId == SMART_CAMERA -> media.filter {
                it.bucketName.equals("Camera", true) || it.relativePath.contains("DCIM/Camera", true)
            }
            albumId == SMART_SCREENSHOTS -> media.filter {
                it.bucketName.contains("Screenshot", true) || it.displayName.contains("Screenshot", true)
            }
            albumId == SMART_VIDEOS -> media.filter { it.isVideo }
            albumId == SMART_DOWNLOADS -> media.filter {
                it.bucketName.contains("Download", true) || it.relativePath.contains("Download", true)
            }
            albumId == SMART_FAVOURITES -> media.filter { it.isFavourite }
            albumId == SMART_RECENT -> {
                val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                media.filter { it.effectiveTimestamp >= weekAgo }
            }
            albumId == SMART_WHATSAPP -> media.filter { it.bucketName.contains("WhatsApp", true) }
            albumId.startsWith("bucket:") -> {
                val bId = albumId.removePrefix("bucket:")
                media.filter { it.bucketId == bId }
            }
            else -> {
                val ids = dao.observeAlbumCrossRefs().first()
                    .filter { it.albumId == albumId }
                    .map { it.mediaId }
                    .toSet()
                media.filter { ids.contains(it.id) }
            }
        }
    }

    suspend fun searchMedia(query: String, typeFilter: SearchTypeFilter, onlyFav: Boolean): List<MediaItem> {
        val all = visibleMediaFlow.first()
        val trimmed = query.trim().lowercase(Locale.getDefault())
        val ftsMatches = if (trimmed.length >= 2) {
            runCatching { dao.searchMetaIdsFts("$trimmed*") }.getOrDefault(emptyList()).toSet()
        } else emptySet()

        return all.filter { item ->
            val typeOk = when (typeFilter) {
                SearchTypeFilter.ALL -> true
                SearchTypeFilter.PHOTOS -> !item.isVideo && !item.isGif
                SearchTypeFilter.VIDEOS -> item.isVideo
                SearchTypeFilter.GIF -> item.isGif
                SearchTypeFilter.FAVOURITES -> item.isFavourite
            }
            val favOk = !onlyFav || item.isFavourite
            val queryOk = trimmed.isEmpty() ||
                item.displayName.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.bucketName.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.tags.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.locationLabel.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.ocrText.lowercase(Locale.getDefault()).contains(trimmed) ||
                ftsMatches.contains(item.id)
            typeOk && favOk && queryOk
        }
    }

    suspend fun toggleFavourite(item: MediaItem) {
        val existing = dao.getMetaById(item.id) ?: item.toMetaEntity()
        dao.upsertMeta(existing.copy(isFavourite = !existing.isFavourite))
    }

    suspend fun setTags(item: MediaItem, tags: String) {
        val existing = dao.getMetaById(item.id) ?: item.toMetaEntity()
        dao.upsertMeta(existing.copy(tags = tags.trim()))
    }

    suspend fun setDateOverride(item: MediaItem, timestampMillis: Long) {
        val existing = dao.getMetaById(item.id) ?: item.toMetaEntity()
        dao.upsertMeta(existing.copy(dateTakenOverride = timestampMillis))
    }

    suspend fun setLocationLabel(item: MediaItem, location: String) {
        val existing = dao.getMetaById(item.id) ?: item.toMetaEntity()
        dao.upsertMeta(existing.copy(locationLabel = location.trim()))
    }

    suspend fun moveToTrash(items: List<MediaItem>) {
        val now = System.currentTimeMillis()
        items.forEach { item ->
            val existing = dao.getMetaById(item.id) ?: item.toMetaEntity()
            dao.upsertMeta(existing.copy(isTrashed = true, trashedAt = now))
        }
    }

    suspend fun restoreFromTrash(items: List<MediaItem>) {
        items.forEach { item ->
            val existing = dao.getMetaById(item.id) ?: item.toMetaEntity()
            dao.upsertMeta(existing.copy(isTrashed = false, trashedAt = 0L))
        }
    }

    suspend fun deletePermanently(items: List<MediaItem>) {
        items.forEach { item ->
            mediaSource.deleteUriDirectly(item.contentUri)
            dao.deleteMetaById(item.id)
        }
        refreshMedia()
    }

    fun buildSystemDeleteIntent(items: List<MediaItem>): PendingIntent? {
        return mediaSource.buildDeleteRequest(items.map { it.contentUri })
    }

    suspend fun createCustomAlbum(name: String): String {
        val id = "custom:${UUID.randomUUID()}"
        dao.upsertAlbum(AlbumEntity(id = id, name = name.trim()))
        return id
    }

    suspend fun renameCustomAlbum(albumId: String, newName: String) {
        dao.renameAlbum(albumId, newName.trim())
    }

    suspend fun toggleAlbumHidden(albumId: String, hidden: Boolean) {
        dao.setAlbumHidden(albumId, hidden)
    }

    suspend fun deleteCustomAlbum(albumId: String) {
        dao.clearAlbumItems(albumId)
        dao.deleteAlbum(albumId)
    }

    suspend fun addMediaToAlbum(albumId: String, mediaItem: MediaItem) {
        dao.insertAlbumItem(AlbumItemCrossRef(albumId = albumId, mediaId = mediaItem.id))
    }

    suspend fun copyMediaToFolder(item: MediaItem, folderName: String): Uri? {
        val uri = mediaSource.copyMediaToFolder(item, folderName)
        if (uri != null) refreshMedia()
        return uri
    }

    suspend fun saveEditedImage(
        item: MediaItem,
        bitmap: Bitmap,
        params: EditParams,
        overwrite: Boolean
    ): Uri? {
        val outUri = if (overwrite) {
            val ok = mediaSource.overwriteImage(item.contentUri, bitmap)
            if (ok) item.contentUri else null
        } else {
            val baseName = item.displayName.substringBeforeLast(".")
            mediaSource.saveBitmapToPictures(
                bitmap = bitmap,
                displayName = "${baseName}_edit_${System.currentTimeMillis()}.jpg",
                subFolder = "GalleryEdits"
            )
        }
        if (outUri != null) {
            dao.insertEditHistory(
                EditHistoryEntity(
                    mediaId = item.id,
                    operation = if (overwrite) "OVERWRITE" else "SAVE_COPY",
                    paramsJson = "filter=${params.filter.name},rot=${params.rotationQuarterTurns},crop=${params.cropAspect.name}",
                    outputUri = outUri.toString()
                )
            )
            refreshMedia()
        }
        return outUri
    }

    suspend fun renderPreviewEdit(
        source: Bitmap,
        params: EditParams,
        strokes: List<DrawStroke>,
        texts: List<TextOverlay>
    ): Bitmap = ImageEditorEngine.renderEditedBitmap(source, params, strokes, texts)

    suspend fun runAiEraser(source: Bitmap, maskStrokes: List<DrawStroke>): Bitmap =
        ImageEditorEngine.eraseMaskedRegion(source, maskStrokes)

    suspend fun createAndSaveCollage(
        items: List<MediaItem>,
        layout: CollageLayoutType,
        spacingPx: Float,
        cornerRadiusPx: Float,
        bgColor: Int
    ): Uri? {
        val bitmaps = items.mapNotNull { mediaSource.decodeSampledBitmap(it.contentUri, 900) }
        if (bitmaps.isEmpty()) return null
        val collage = exportEngine.createCollage(bitmaps, layout, spacingPx, cornerRadiusPx, bgColor)
        val uri = mediaSource.saveBitmapToPictures(
            bitmap = collage,
            displayName = "Collage_${System.currentTimeMillis()}.jpg",
            subFolder = "GalleryCollages"
        )
        bitmaps.forEach { it.recycle() }
        collage.recycle()
        if (uri != null) refreshMedia()
        return uri
    }

    suspend fun createAndSaveGif(items: List<MediaItem>, fps: Int): Uri? {
        val bitmaps = items.mapNotNull { mediaSource.decodeSampledBitmap(it.contentUri, 640) }
        if (bitmaps.isEmpty()) return null
        val uri = exportEngine.exportGif(bitmaps, fps)
        bitmaps.forEach { it.recycle() }
        if (uri != null) refreshMedia()
        return uri
    }

    suspend fun createAndSaveMovie(items: List<MediaItem>, secondsPerPhoto: Int): Uri? {
        val bitmaps = items.mapNotNull { mediaSource.decodeSampledBitmap(it.contentUri, 1080) }
        if (bitmaps.isEmpty()) return null
        val uri = exportEngine.exportMovieMp4(bitmaps, secondsPerPhoto)
        bitmaps.forEach { it.recycle() }
        if (uri != null) refreshMedia()
        return uri
    }

    suspend fun createAndSavePdf(items: List<MediaItem>, pageSize: PdfPageSize): Uri? {
        val bitmaps = items.mapNotNull { mediaSource.decodeSampledBitmap(it.contentUri, 1400) }
        if (bitmaps.isEmpty()) return null
        val uri = exportEngine.exportPdf(bitmaps, pageSize)
        bitmaps.forEach { it.recycle() }
        return uri
    }

    suspend fun readExif(item: MediaItem): MediaExifInfo = mediaSource.readExifInfo(item)

    // Settings updates
    suspend fun setDefaultColumns(cols: Int) = prefs.setDefaultColumns(cols)
    suspend fun setSortOrder(order: SortOrder) {
        prefs.setSortOrder(order)
        refreshMedia()
    }
    suspend fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    suspend fun setDynamicColor(enabled: Boolean) = prefs.setDynamicColor(enabled)
    suspend fun setAccentPalette(palette: com.example.domain.model.AccentPalette) = prefs.setAccentPalette(palette)
    suspend fun setCustomAccentHue(hue: Float) = prefs.setCustomAccentHue(hue)
    suspend fun setAutoPlayVideos(enabled: Boolean) = prefs.setAutoPlayVideos(enabled)
    suspend fun setShowHiddenAlbums(show: Boolean) = prefs.setShowHiddenAlbums(show)
    suspend fun setTrashRetentionDays(days: Int) = prefs.setTrashRetentionDays(days)

    private fun MediaItem.toMetaEntity() = MediaMetaEntity(
        id = id,
        uri = uri,
        bucketId = bucketId,
        bucketName = bucketName,
        displayName = displayName,
        mimeType = mimeType,
        isFavourite = isFavourite,
        isHidden = isHidden,
        isTrashed = isTrashed,
        trashedAt = trashedAt,
        tags = tags,
        locationLabel = locationLabel,
        ocrText = ocrText
    )

    companion object {
        const val ALL_ALBUM = "smart:all"
        const val SMART_CAMERA = "smart:camera"
        const val SMART_SCREENSHOTS = "smart:screenshots"
        const val SMART_VIDEOS = "smart:videos"
        const val SMART_DOWNLOADS = "smart:downloads"
        const val SMART_FAVOURITES = "smart:favourites"
        const val SMART_RECENT = "smart:recent"
        const val SMART_WHATSAPP = "smart:whatsapp"
    }
}
