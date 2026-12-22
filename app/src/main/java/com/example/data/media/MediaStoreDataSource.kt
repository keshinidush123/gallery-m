package com.example.data.media

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.domain.model.AudioTrack
import com.example.domain.model.DeviceFileCategory
import com.example.domain.model.DeviceFileItem
import com.example.domain.model.MediaExifInfo
import com.example.domain.model.MediaItem
import com.example.domain.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaStoreDataSource(private val context: Context) {

    private val resolver: ContentResolver get() = context.contentResolver

    suspend fun loadAllMedia(sortOrder: SortOrder = SortOrder.DATE_DESC): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val images = queryCollection(
                collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                },
                isVideo = false
            )
            val videos = queryCollection(
                collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                },
                isVideo = true
            )
            val combined = images + videos
            when (sortOrder) {
                SortOrder.DATE_DESC -> combined.sortedByDescending { it.effectiveTimestamp }
                SortOrder.DATE_ASC -> combined.sortedBy { it.effectiveTimestamp }
                SortOrder.NAME_ASC -> combined.sortedBy { it.displayName.lowercase(Locale.getDefault()) }
                SortOrder.SIZE_DESC -> combined.sortedByDescending { it.size }
            }
        }

    suspend fun loadAllAudio(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val result = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        try {
            resolver.query(
                collection,
                projection.toTypedArray(),
                "${MediaStore.Audio.Media.SIZE} > 0",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleIdx = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val nameIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val addedIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val mimeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val rawTitle = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty() else ""
                    val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Audio $id" }
                    val rawArtist = if (artistIdx >= 0) cursor.getString(artistIdx).orEmpty() else ""
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Unknown artist" else rawArtist
                    val rawAlbum = if (albumIdx >= 0) cursor.getString(albumIdx).orEmpty() else ""
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "Audio" else rawAlbum
                    val relPath = if (relIdx >= 0) cursor.getString(relIdx).orEmpty() else ""
                    val folder = relPath.trimEnd('/').substringAfterLast('/').ifBlank { album }
                    val dur = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    val added = if (addedIdx >= 0) cursor.getLong(addedIdx).coerceAtLeast(0L) else 0L
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "audio/*" else "audio/*"
                    result.add(
                        AudioTrack(
                            id = id,
                            uri = uri.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            folder = folder,
                            durationMs = dur,
                            size = size,
                            dateAdded = added,
                            mimeType = mime
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        result
    }

    suspend fun loadDeviceDocuments(): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<DeviceFileItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val projection = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Files.FileColumns.RELATIVE_PATH)
        }
        try {
            resolver.query(
                collection,
                projection.toTypedArray(),
                "${MediaStore.Files.FileColumns.SIZE} > 0",
                null,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val modIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    if (displayName.isBlank()) continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val ext = displayName.substringAfterLast('.', "").lowercase(Locale.getDefault())
                    if (isPureMediaFile(mime, ext)) continue
                    val category = classifyFileCategory(ext, mime)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    val modifiedSec = if (modIdx >= 0) cursor.getLong(modIdx).coerceAtLeast(0L) else 0L
                    val relPath = if (relIdx >= 0) cursor.getString(relIdx).orEmpty() else ""

                    result.add(
                        DeviceFileItem(
                            id = "ms:$id",
                            uri = uri.toString(),
                            displayName = displayName,
                            mimeType = mime.ifBlank { guessMimeType(ext) },
                            size = size,
                            dateModified = modifiedSec * 1000L,
                            relativePath = relPath.ifBlank { "Device storage" },
                            category = category,
                            extension = ext.uppercase(Locale.getDefault()).ifBlank { "FILE" }
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        result
    }

    suspend fun loadSafFolderChildren(treeUri: Uri, parentDocumentId: String): List<DeviceFileItem> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<DeviceFileItem>()
            try {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                )
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else docId
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else "application/octet-stream"
                        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        val size = if (!isDir && sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                        val modified = if (modIdx >= 0) cursor.getLong(modIdx).coerceAtLeast(0L) else 0L
                        val ext = if (isDir) "DIR" else name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        result.add(
                            DeviceFileItem(
                                id = docId,
                                uri = docUri.toString(),
                                displayName = name,
                                mimeType = mime,
                                size = size,
                                dateModified = modified,
                                relativePath = parentDocumentId.substringAfterLast(':', parentDocumentId),
                                category = if (isDir) DeviceFileCategory.OTHER else classifyFileCategory(ext, mime),
                                extension = if (isDir) "FOLDER" else ext.uppercase(Locale.getDefault()).ifBlank { "FILE" },
                                isDirectory = isDir
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }
            result.sortedWith(compareByDescending<DeviceFileItem> { it.isDirectory }.thenBy { it.displayName.lowercase(Locale.getDefault()) })
        }

    fun isPureMediaFile(mime: String, ext: String): Boolean {
        val m = mime.lowercase(Locale.getDefault())
        if (m.startsWith("image/") || m.startsWith("video/") || m.startsWith("audio/")) return true
        return ext in setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "dng",
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v",
            "mp3", "m4a", "wav", "flac", "ogg", "aac", "opus", "wma"
        )
    }

    fun classifyFileCategory(ext: String, mime: String): DeviceFileCategory {
        val e = ext.lowercase(Locale.getDefault())
        val m = mime.lowercase(Locale.getDefault())
        return when {
            e == "pdf" || m == "application/pdf" -> DeviceFileCategory.PDF
            e in setOf("doc", "docx", "rtf", "odt") || m.contains("word") -> DeviceFileCategory.WORD
            e in setOf("xls", "xlsx", "csv", "ods") || m.contains("sheet") || m.contains("excel") -> DeviceFileCategory.EXCEL
            e in setOf("ppt", "pptx", "odp") || m.contains("presentation") || m.contains("powerpoint") -> DeviceFileCategory.PPT
            e in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") || m.contains("zip") || m.contains("archive") || m.contains("compressed") -> DeviceFileCategory.ARCHIVE
            e in setOf("txt", "md", "json", "xml", "log", "html", "htm", "kt", "java", "py", "js", "css", "ini", "yaml", "yml") || m.startsWith("text/") -> DeviceFileCategory.TEXT
            e == "apk" || m == "application/vnd.android.package-archive" -> DeviceFileCategory.APK
            else -> DeviceFileCategory.OTHER
        }
    }

    fun guessMimeType(ext: String): String = when (ext.lowercase(Locale.getDefault())) {
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "zip" -> "application/zip"
        "rar" -> "application/vnd.rar"
        "7z" -> "application/x-7z-compressed"
        "tar" -> "application/x-tar"
        "gz" -> "application/gzip"
        "txt", "md", "log" -> "text/plain"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "apk" -> "application/vnd.android.package-archive"
        else -> "*/*"
    }

    suspend fun saveAudioFileToMusic(
        tempFile: java.io.File,
        displayName: String,
        mimeType: String = "audio/mp4",
        subFolder: String = "OmGalleryAudio"
    ): Uri? = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() == 0L) return@withContext null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.TITLE, displayName.substringBeforeLast('.'))
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$subFolder")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                    null,
                    null
                )
                uri
            } catch (_: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        } else {
            val dir = java.io.File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                subFolder
            ).apply { mkdirs() }
            val dest = java.io.File(dir, displayName)
            tempFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        }
    }

    suspend fun saveVideoFileToMovies(
        tempFile: java.io.File,
        displayName: String,
        mimeType: String = "video/mp4",
        subFolder: String = "OmGalleryCompressed"
    ): Uri? = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || tempFile.length() == 0L) return@withContext null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$subFolder")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                    null,
                    null
                )
                uri
            } catch (_: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        } else {
            val dir = java.io.File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                subFolder
            ).apply { mkdirs() }
            val dest = java.io.File(dir, displayName)
            tempFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        }
    }

    suspend fun saveCompressedImage(
        bitmap: Bitmap,
        displayName: String,
        quality: Int,
        useWebp: Boolean,
        subFolder: String = "OmGalleryCompressed"
    ): Pair<Uri, Long>? = withContext(Dispatchers.IO) {
        val format = if (useWebp) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
            else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        } else {
            Bitmap.CompressFormat.JPEG
        }
        val mime = if (useWebp) "image/webp" else "image/jpeg"
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality.coerceIn(10, 98), baos)
        val bytes = baos.toByteArray()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$subFolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null
                )
            }
            uri to bytes.size.toLong()
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    fun queryDisplayName(uri: Uri): String {
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty().ifBlank { uri.lastPathSegment?.substringAfterLast('/') ?: "file" }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        }
    }

    fun queryFileSize(uri: Uri): Long {
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    fun openFileUri(uri: Uri, mimeType: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open with").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareFileUri(uri: Uri, mimeType: String, title: String = "Share") {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) { }
    }

    suspend fun loadPage(offset: Int, limit: Int, sortOrder: SortOrder): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val all = loadAllMedia(sortOrder)
            if (offset >= all.size) emptyList()
            else all.subList(offset, minOf(offset + limit, all.size))
        }

    private fun queryCollection(collection: Uri, isVideo: Boolean): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        )
        if (isVideo) {
            projection.add(MediaStore.Video.Media.DURATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.MediaColumns.RELATIVE_PATH)
        }

        val sortCol = "${MediaStore.MediaColumns.DATE_TAKEN} DESC, ${MediaStore.MediaColumns.DATE_ADDED} DESC"
        try {
            resolver.query(collection, projection.toTypedArray(), null, null, sortCol)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val addedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val bucketIdIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val durIdx = if (isVideo) cursor.getColumnIndex(MediaStore.Video.Media.DURATION) else -1
                val relPathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Media_$id" else "Media_$id"
                    val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: (if (isVideo) "video/mp4" else "image/jpeg") else (if (isVideo) "video/mp4" else "image/jpeg")
                    val dateAdded = if (addedIdx >= 0) cursor.getLong(addedIdx) else 0L
                    val dateTaken = if (takenIdx >= 0) cursor.getLong(takenIdx) else 0L
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val width = if (widthIdx >= 0) cursor.getInt(widthIdx) else 0
                    val height = if (heightIdx >= 0) cursor.getInt(heightIdx) else 0
                    val bucketId = if (bucketIdIdx >= 0) cursor.getString(bucketIdIdx) ?: "default" else "default"
                    val bucketName = if (bucketNameIdx >= 0) cursor.getString(bucketNameIdx) ?: "Camera" else "Camera"
                    val duration = if (durIdx >= 0) cursor.getLong(durIdx) else 0L
                    val relPath = if (relPathIdx >= 0) cursor.getString(relPathIdx) ?: "" else ""

                    // Filter out zero-byte pending files safely
                    if (size <= 0L && !isVideo) continue

                    result.add(
                        MediaItem(
                            id = if (isVideo) -id - 10_000_000L else id,
                            uri = uri.toString(),
                            bucketId = bucketId,
                            bucketName = bucketName,
                            displayName = displayName,
                            mimeType = mimeType,
                            dateTaken = dateTaken,
                            dateAdded = dateAdded,
                            size = size,
                            width = width,
                            height = height,
                            durationMs = duration,
                            isVideo = isVideo,
                            relativePath = relPath
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    suspend fun readExifInfo(item: MediaItem): MediaExifInfo = withContext(Dispatchers.IO) {
        val dateFmt = SimpleDateFormat("d MMM yyyy, HH:mm:ss", Locale.getDefault())
        var camera: String? = null
        var aperture: String? = null
        var iso: String? = null
        var shutter: String? = null
        var focal: String? = null
        var lat: Double? = null
        var lon: Double? = null

        if (!item.isVideo) {
            try {
                resolver.openInputStream(item.contentUri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                    camera = listOfNotNull(make, model).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { null }
                    exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { aperture = "f/$it" }
                    exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { iso = "ISO $it" }
                    exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let {
                        val v = it.toDoubleOrNull()
                        shutter = if (v != null && v > 0 && v < 1) "1/${(1.0 / v).toInt()} s" else "${it} s"
                    }
                    exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { raw ->
                        val parts = raw.split("/")
                        focal = if (parts.size == 2) {
                            val num = parts[0].toDoubleOrNull()
                            val den = parts[1].toDoubleOrNull()
                            if (num != null && den != null && den != 0.0) {
                                String.format(Locale.getDefault(), "%.1f mm", num / den)
                            } else "$raw mm"
                        } else "$raw mm"
                    }
                    exif.latLong?.let { coords ->
                        lat = coords[0]
                        lon = coords[1]
                    }
                }
            } catch (_: Exception) {
                // EXIF unavailable for some formats
            }
        }

        val durationText = if (item.isVideo && item.durationMs > 0) {
            val totalSec = item.durationMs / 1000
            val min = totalSec / 60
            val sec = totalSec % 60
            String.format(Locale.getDefault(), "%d:%02d", min, sec)
        } else null

        MediaExifInfo(
            fileName = item.displayName,
            path = item.relativePath.ifBlank { item.bucketName },
            sizeBytes = item.size,
            resolution = if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "Unknown",
            mimeType = item.mimeType,
            dateFormatted = dateFmt.format(Date(item.effectiveTimestamp)),
            cameraModel = camera,
            aperture = aperture,
            iso = iso,
            shutterSpeed = shutter,
            focalLength = focal,
            latitude = lat,
            longitude = lon,
            durationFormatted = durationText
        )
    }

    suspend fun saveBitmapToPictures(
        bitmap: Bitmap,
        displayName: String,
        subFolder: String = "GalleryEdits",
        quality: Int = 94,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG
    ): Uri? = withContext(Dispatchers.IO) {
        val mime = if (format == Bitmap.CompressFormat.PNG) "image/png" else "image/jpeg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$subFolder")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { out: OutputStream ->
                bitmap.compress(format, quality, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun saveBytesToDownloads(
        bytes: ByteArray,
        displayName: String,
        mimeType: String,
        subFolder: String = "Gallery"
    ): Uri? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subFolder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null
                )
                uri
            } catch (_: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        } else {
            val dir = java.io.File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                subFolder
            ).apply { mkdirs() }
            val file = java.io.File(dir, displayName)
            file.writeBytes(bytes)
            Uri.fromFile(file)
        }
    }

    suspend fun overwriteImage(uri: Uri, bitmap: Bitmap): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.openOutputStream(uri, "wt")?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun copyMediaToFolder(item: MediaItem, folderName: String): Uri? = withContext(Dispatchers.IO) {
        try {
            val mime = item.mimeType
            val collection = if (item.isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val dir = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "COPY_${item.displayName}")
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/$folderName")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val target = resolver.insert(collection, values) ?: return@withContext null
            resolver.openInputStream(item.contentUri)?.use { input ->
                resolver.openOutputStream(target)?.use { output ->
                    input.copyTo(output)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
            target
        } catch (_: Exception) {
            null
        }
    }

    fun buildDeleteRequest(uris: List<Uri>): PendingIntent? {
        if (uris.isEmpty()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                MediaStore.createDeleteRequest(resolver, uris)
            } catch (_: Exception) {
                null
            }
        } else null
    }

    fun buildTrashRequest(uris: List<Uri>, toTrash: Boolean): PendingIntent? {
        if (uris.isEmpty()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                MediaStore.createTrashRequest(resolver, uris, toTrash)
            } catch (_: Exception) {
                null
            }
        } else null
    }

    suspend fun deleteUriDirectly(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun copyUriToClipboard(item: MediaItem) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newUri(resolver, item.displayName, item.contentUri))
    }

    suspend fun decodeSampledBitmap(uri: Uri, maxDim: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            var sample = 1
            val largest = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (largest / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@withContext null
            // Respect EXIF orientation
            val orientation = try {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            rotateByExif(raw, orientation)
        } catch (_: Exception) {
            null
        }
    }

    private fun rotateByExif(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    fun shareMedia(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val intent = if (items.size == 1) {
            val item = items.first()
            Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, item.contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList<Uri>(items.map { it.contentUri })
            val hasVideo = items.any { it.isVideo }
            val hasImage = items.any { !it.isVideo }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (hasVideo && hasImage) "*/*" else if (hasVideo) "video/*" else "image/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, "Share").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openInOtherWindow(item: MediaItem) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.contentUri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(item.contentUri, item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(fallback)
            } catch (_: Exception) { }
        }
    }

    fun readBytesFromUri(uri: Uri): ByteArray? = try {
        resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            input.copyTo(buffer)
            buffer.toByteArray()
        }
    } catch (_: Exception) {
        null
    }

    companion object {
        const val PAGE_SIZE = 200
    }
}

class MediaPagingSource(
    private val dataSource: MediaStoreDataSource,
    private val sortOrder: SortOrder
) : PagingSource<Int, MediaItem>() {
    override fun getRefreshKey(state: PagingState<Int, MediaItem>): Int? {
        return state.anchorPosition?.let { pos ->
            state.closestPageToPosition(pos)?.prevKey?.plus(MediaStoreDataSource.PAGE_SIZE)
                ?: state.closestPageToPosition(pos)?.nextKey?.minus(MediaStoreDataSource.PAGE_SIZE)
        }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MediaItem> {
        return try {
            val offset = params.key ?: 0
            val items = dataSource.loadPage(offset, params.loadSize, sortOrder)
            LoadResult.Page(
                data = items,
                prevKey = if (offset == 0) null else maxOf(0, offset - params.loadSize),
                nextKey = if (items.size < params.loadSize) null else offset + items.size
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}
