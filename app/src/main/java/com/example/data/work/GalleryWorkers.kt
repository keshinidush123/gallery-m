package com.example.data.work

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.Coil
import coil.request.ImageRequest
import com.example.data.db.GalleryDatabase
import com.example.data.media.MediaStoreDataSource
import com.example.data.prefs.GalleryPreferences
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class TrashPurgeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val db = GalleryDatabase.getInstance(applicationContext)
            val dao = db.galleryDao()
            val prefs = GalleryPreferences(applicationContext)
            val mediaSource = MediaStoreDataSource(applicationContext)
            val retentionDays = prefs.settingsFlow.first().trashRetentionDays
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays.toLong())
            val expired = dao.getExpiredTrash(cutoff)
            expired.forEach { entity ->
                mediaSource.deleteUriDirectly(Uri.parse(entity.uri))
                dao.deleteMetaById(entity.id)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "gallery_trash_purge_daily"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<TrashPurgeWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

class ThumbnailWarmupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val mediaSource = MediaStoreDataSource(applicationContext)
            val items = mediaSource.loadPage(0, 48, com.example.domain.model.SortOrder.DATE_DESC)
            val loader = Coil.imageLoader(applicationContext)
            items.forEach { item ->
                val req = ImageRequest.Builder(applicationContext)
                    .data(item.contentUri)
                    .size(256, 256)
                    .allowRgb565(true)
                    .build()
                loader.enqueue(req)
            }
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }
}
