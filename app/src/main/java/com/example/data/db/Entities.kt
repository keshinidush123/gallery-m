package com.example.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

@Entity(tableName = "media_meta")
data class MediaMetaEntity(
    @PrimaryKey val id: Long,
    val uri: String,
    val bucketId: String,
    val bucketName: String,
    val displayName: String,
    val mimeType: String,
    val dateTakenOverride: Long = 0L,
    val isFavourite: Boolean = false,
    val isHidden: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long = 0L,
    val tags: String = "",
    val locationLabel: String = "",
    val ocrText: String = ""
)

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverUri: String? = null,
    val isSmart: Boolean = false,
    val isHidden: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0
)

@Entity(
    tableName = "album_items",
    primaryKeys = ["albumId", "mediaId"]
)
data class AlbumItemCrossRef(
    val albumId: String,
    val mediaId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "edit_history")
data class EditHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: Long,
    val operation: String,
    val paramsJson: String,
    val outputUri: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "private_vault")
data class PrivateVaultEntity(
    @PrimaryKey val id: String,
    val originalName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val encryptedFilePath: String,
    val thumbFilePath: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Fts4(contentEntity = MediaMetaEntity::class)
@Entity(tableName = "media_meta_fts")
data class MediaSearchFts(
    val displayName: String,
    val bucketName: String,
    val tags: String,
    val ocrText: String
)
