package com.example.domain.model

import android.net.Uri

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data object Empty : UiState<Nothing>
    data class Error(val message: String) : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
}

enum class MediaKind { PHOTO, VIDEO, GIF }

enum class SortOrder(val label: String) {
    DATE_DESC("Newest first"),
    DATE_ASC("Oldest first"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Largest first")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AccentPalette(val label: String, val previewHex: Long) {
    LAVENDER("Lavender", 0xFF6C4DF6),
    CRIMSON("Crimson", 0xFFD10052),
    OCEAN("Ocean", 0xFF1E6EE8),
    EMERALD("Emerald", 0xFF0F8A61),
    SUNSET("Sunset", 0xFFD95B2B),
    GRAPHITE("Graphite", 0xFF455066),
    CUSTOM("Custom", 0xFFD10052)
}

enum class AlbumSortOrder(val label: String) {
    DEFAULT("Default"),
    NAME("Name"),
    COUNT("Item count")
}

enum class SearchTypeFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    GIF("GIF"),
    FAVOURITES("Favourites")
}

data class MediaItem(
    val id: Long,
    val uri: String,
    val bucketId: String,
    val bucketName: String,
    val displayName: String,
    val mimeType: String,
    val dateTaken: Long,
    val dateAdded: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val isVideo: Boolean,
    val isFavourite: Boolean = false,
    val isHidden: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long = 0L,
    val tags: String = "",
    val locationLabel: String = "",
    val ocrText: String = "",
    val relativePath: String = ""
) {
    val contentUri: Uri get() = Uri.parse(uri)
    val isGif: Boolean get() = mimeType.equals("image/gif", ignoreCase = true)
    val effectiveTimestamp: Long get() = if (dateTaken > 0L) dateTaken else dateAdded * 1000L
    val mediaKind: MediaKind
        get() = when {
            isVideo -> MediaKind.VIDEO
            isGif -> MediaKind.GIF
            else -> MediaKind.PHOTO
        }
}

data class Album(
    val id: String,
    val name: String,
    val coverUri: String?,
    val itemCount: Int,
    val isSmart: Boolean,
    val isCustom: Boolean = false,
    val isHidden: Boolean = false,
    val sortOrder: Int = 0,
    val bucketId: String? = null
)

data class CollectionGroup(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CollectionCategory,
    val coverUri: String?,
    val itemIds: List<Long>
)

enum class CollectionCategory {
    ON_THIS_DAY,
    PEOPLE,
    PLACES,
    THINGS,
    DOCUMENTS,
    SCREENSHOTS
}

data class MediaExifInfo(
    val fileName: String,
    val path: String,
    val sizeBytes: Long,
    val resolution: String,
    val mimeType: String,
    val dateFormatted: String,
    val cameraModel: String? = null,
    val aperture: String? = null,
    val iso: String? = null,
    val shutterSpeed: String? = null,
    val focalLength: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val durationFormatted: String? = null
)

data class StorageStats(
    val photoCount: Int,
    val photoBytes: Long,
    val videoCount: Int,
    val videoBytes: Long,
    val trashCount: Int,
    val trashBytes: Long,
    val vaultCount: Int,
    val vaultBytes: Long
) {
    val totalCount: Int get() = photoCount + videoCount + trashCount + vaultCount
    val totalBytes: Long get() = photoBytes + videoBytes + trashBytes + vaultBytes
}

data class PrivateMediaItem(
    val id: String,
    val originalName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val encryptedFilePath: String,
    val thumbFilePath: String,
    val addedAt: Long
)

data class AudioTrack(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val folder: String,
    val durationMs: Long,
    val size: Long,
    val dateAdded: Long,
    val mimeType: String
) {
    val contentUri: Uri get() = Uri.parse(uri)
}

enum class DeviceFileCategory(val label: String) {
    ALL("All"),
    PDF("PDF"),
    WORD("Word"),
    EXCEL("Excel"),
    PPT("PPT"),
    ARCHIVE("ZIP"),
    TEXT("Text"),
    APK("APK"),
    OTHER("Other")
}

data class DeviceFileItem(
    val id: String,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val size: Long,
    val dateModified: Long,
    val relativePath: String,
    val category: DeviceFileCategory,
    val extension: String,
    val isDirectory: Boolean = false
) {
    val contentUri: Uri get() = Uri.parse(uri)
}

enum class CompressionPreset(
    val label: String,
    val subtitle: String,
    val jpegQuality: Int,
    val maxImageSide: Int,
    val videoMaxHeight: Int,
    val videoBitrateBps: Int
) {
    LIGHT("Light", "High quality · Smaller file", 82, 2048, 1080, 3_500_000),
    BALANCED("Balanced", "Best mix of size & clarity", 62, 1440, 720, 1_800_000),
    SMALL("Small size", "Maximum space saving", 42, 1024, 480, 900_000)
}

data class ToolResult(
    val outputUri: Uri,
    val displayName: String,
    val originalBytes: Long,
    val outputBytes: Long,
    val savedLocation: String,
    val mimeType: String
)

data class GallerySettings(
    val defaultColumns: Int = 3,
    val sortOrder: SortOrder = SortOrder.DATE_DESC,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.LAVENDER,
    val customAccentHue: Float = 335f,
    val autoPlayVideos: Boolean = true,
    val showHiddenAlbums: Boolean = false,
    val trashRetentionDays: Int = 30
)

enum class FilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    FILM("Film"),
    FADE("Fade"),
    MONO("Mono"),
    NOIR("Noir"),
    SEPIA("Sepia"),
    DREAM("Dream"),
    GOLDEN("Golden"),
    CYBER("Cyber")
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_FOUR("3:4", 3f / 4f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f)
}

data class EditParams(
    val filter: FilterPreset = FilterPreset.ORIGINAL,
    val filterStrength: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val vignette: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val straightenDegrees: Float = 0f,
    val rotationQuarterTurns: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropAspect: CropAspect = CropAspect.FREE
)

enum class CollageLayoutType(val label: String, val slots: Int) {
    TWO_VERTICAL("Split H", 2),
    TWO_HORIZONTAL("Split V", 2),
    THREE_FEATURE("Feature 3", 3),
    THREE_COLUMNS("Trio", 3),
    FOUR_GRID("Grid 2×2", 4),
    FOUR_HERO("Hero + 3", 4),
    SIX_GRID("Grid 2×3", 6),
    MOSAIC("Mosaic", 4)
}

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4_PORTRAIT("A4 Portrait", 595, 842),
    A4_LANDSCAPE("A4 Landscape", 842, 595),
    ORIGINAL("Fit Photo", 0, 0)
}
