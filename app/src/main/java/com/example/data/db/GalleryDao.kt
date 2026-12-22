package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GalleryDao {

    // Media metadata
    @Query("SELECT * FROM media_meta")
    fun observeAllMeta(): Flow<List<MediaMetaEntity>>

    @Query("SELECT * FROM media_meta")
    suspend fun getAllMeta(): List<MediaMetaEntity>

    @Query("SELECT * FROM media_meta WHERE id = :id LIMIT 1")
    suspend fun getMetaById(id: Long): MediaMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(entity: MediaMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetaList(entities: List<MediaMetaEntity>)

    @Query("DELETE FROM media_meta WHERE id = :id")
    suspend fun deleteMetaById(id: Long)

    @Query("SELECT * FROM media_meta WHERE isTrashed = 1 ORDER BY trashedAt DESC")
    fun observeTrashedMeta(): Flow<List<MediaMetaEntity>>

    @Query("SELECT * FROM media_meta WHERE isTrashed = 1 AND trashedAt > 0 AND trashedAt < :cutoffMillis")
    suspend fun getExpiredTrash(cutoffMillis: Long): List<MediaMetaEntity>

    @Query("SELECT id FROM media_meta JOIN media_meta_fts ON media_meta.rowid = media_meta_fts.rowid WHERE media_meta_fts MATCH :query")
    suspend fun searchMetaIdsFts(query: String): List<Long>

    // Albums
    @Query("SELECT * FROM albums ORDER BY sortOrder ASC, createdAt DESC")
    fun observeCustomAlbums(): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbum(album: AlbumEntity)

    @Query("UPDATE albums SET name = :name WHERE id = :albumId")
    suspend fun renameAlbum(albumId: String, name: String)

    @Query("UPDATE albums SET isHidden = :hidden WHERE id = :albumId")
    suspend fun setAlbumHidden(albumId: String, hidden: Boolean)

    @Query("DELETE FROM albums WHERE id = :albumId")
    suspend fun deleteAlbum(albumId: String)

    // Album cross-refs
    @Query("SELECT * FROM album_items")
    fun observeAlbumCrossRefs(): Flow<List<AlbumItemCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbumItem(crossRef: AlbumItemCrossRef)

    @Query("DELETE FROM album_items WHERE albumId = :albumId AND mediaId = :mediaId")
    suspend fun removeAlbumItem(albumId: String, mediaId: Long)

    @Query("DELETE FROM album_items WHERE albumId = :albumId")
    suspend fun clearAlbumItems(albumId: String)

    // Edit history
    @Query("SELECT * FROM edit_history WHERE mediaId = :mediaId ORDER BY createdAt DESC")
    fun observeEditHistory(mediaId: Long): Flow<List<EditHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEditHistory(entity: EditHistoryEntity)

    // Private vault
    @Query("SELECT * FROM private_vault ORDER BY addedAt DESC")
    fun observeVaultItems(): Flow<List<PrivateVaultEntity>>

    @Query("SELECT * FROM private_vault WHERE id = :id LIMIT 1")
    suspend fun getVaultItemById(id: String): PrivateVaultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaultItem(item: PrivateVaultEntity)

    @Query("DELETE FROM private_vault WHERE id = :id")
    suspend fun deleteVaultItem(id: String)
}
