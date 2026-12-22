package com.example.di

import android.content.Context
import com.example.data.create.MediaExportEngine
import com.example.data.db.GalleryDatabase
import com.example.data.media.MediaStoreDataSource
import com.example.data.prefs.GalleryPreferences
import com.example.data.repo.GalleryRepository
import com.example.data.vault.PrivateVaultManager

class AppContainer(context: Context) {
    val database: GalleryDatabase = GalleryDatabase.getInstance(context)
    val preferences: GalleryPreferences = GalleryPreferences(context)
    val mediaSource: MediaStoreDataSource = MediaStoreDataSource(context)
    val vaultManager: PrivateVaultManager = PrivateVaultManager(
        context = context,
        dao = database.galleryDao(),
        prefs = preferences,
        mediaSource = mediaSource
    )
    val exportEngine: MediaExportEngine = MediaExportEngine(context, mediaSource)
    val repository: GalleryRepository = GalleryRepository(
        context = context,
        dao = database.galleryDao(),
        mediaSource = mediaSource,
        prefs = preferences,
        vaultManager = vaultManager,
        exportEngine = exportEngine
    )
}
