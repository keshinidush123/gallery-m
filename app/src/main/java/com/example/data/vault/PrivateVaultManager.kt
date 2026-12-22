package com.example.data.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.db.GalleryDao
import com.example.data.db.PrivateVaultEntity
import com.example.data.media.MediaStoreDataSource
import com.example.data.prefs.GalleryPreferences
import com.example.domain.model.MediaItem
import com.example.domain.model.PrivateMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

class PrivateVaultManager(
    private val context: Context,
    private val dao: GalleryDao,
    private val prefs: GalleryPreferences,
    private val mediaSource: MediaStoreDataSource
) {
    private val vaultDir: File = File(context.filesDir, "private_vault").apply { mkdirs() }
    private val thumbDir: File = File(context.filesDir, "private_thumbs").apply { mkdirs() }

    private var lastBackgroundedAt: Long = 0L

    val hasPin: Flow<Boolean> = prefs.hasPinFlow

    val vaultItems: Flow<List<PrivateMediaItem>> = dao.observeVaultItems().map { list ->
        list.map {
            PrivateMediaItem(
                id = it.id,
                originalName = it.originalName,
                mimeType = it.mimeType,
                isVideo = it.isVideo,
                sizeBytes = it.sizeBytes,
                width = it.width,
                height = it.height,
                encryptedFilePath = it.encryptedFilePath,
                thumbFilePath = it.thumbFilePath,
                addedAt = it.addedAt
            )
        }
    }

    fun markBackgrounded() {
        lastBackgroundedAt = System.currentTimeMillis()
    }

    fun shouldAutoLock(timeoutMs: Long = 60_000L): Boolean {
        if (lastBackgroundedAt == 0L) return false
        return (System.currentTimeMillis() - lastBackgroundedAt) >= timeoutMs
    }

    fun resetBackgroundTimer() {
        lastBackgroundedAt = 0L
    }

    suspend fun setupPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        if (pin.length != PIN_LENGTH || !pin.all { it.isDigit() }) return@withContext false
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = pbkdf2(pin, salt)
        prefs.savePinCredentials(
            hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        )
        true
    }

    suspend fun clearPin() = withContext(Dispatchers.IO) {
        prefs.clearPinCredentials()
    }

    suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        if (pin.length != PIN_LENGTH || !pin.all { it.isDigit() }) return@withContext false
        val (storedHashB64, storedSaltB64) = prefs.pinCredentialsFlow.first()
        if (storedHashB64.isNullOrEmpty() || storedSaltB64.isNullOrEmpty()) return@withContext false
        val salt = Base64.decode(storedSaltB64, Base64.NO_WRAP)
        val expected = Base64.decode(storedHashB64, Base64.NO_WRAP)
        val actual = pbkdf2(pin, salt)
        MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 65_536, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain)
        return ByteArray(1 + iv.size + ciphertext.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ciphertext, 0, this, 1 + iv.size, ciphertext.size)
        }
    }

    private fun decryptBytes(blob: ByteArray): ByteArray {
        if (blob.isEmpty()) return ByteArray(0)
        val ivLen = blob[0].toInt() and 0xFF
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ciphertext = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    suspend fun moveToVault(item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        try {
            val rawBytes = mediaSource.readBytesFromUri(item.contentUri) ?: return@withContext false
            val encrypted = encryptBytes(rawBytes)
            val id = UUID.randomUUID().toString()
            val encFile = File(vaultDir, "$id.enc")
            encFile.writeBytes(encrypted)

            // Generate & encrypt thumbnail for both images and videos
            val thumbBitmap = if (!item.isVideo) {
                mediaSource.decodeSampledBitmap(item.contentUri, maxDim = 420)
            } else {
                extractVideoThumb(item.contentUri)
            }
            val thumbFile = File(thumbDir, "$id.tenc")
            if (thumbBitmap != null) {
                val out = ByteArrayOutputStream()
                thumbBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                thumbFile.writeBytes(encryptBytes(out.toByteArray()))
                thumbBitmap.recycle()
            }

            dao.upsertVaultItem(
                PrivateVaultEntity(
                    id = id,
                    originalName = item.displayName,
                    mimeType = item.mimeType,
                    isVideo = item.isVideo,
                    sizeBytes = item.size.coerceAtLeast(rawBytes.size.toLong()),
                    width = item.width,
                    height = item.height,
                    encryptedFilePath = encFile.absolutePath,
                    thumbFilePath = thumbFile.absolutePath
                )
            )
            // Attempt to delete original from MediaStore directly (Android 10- may succeed, 11+ may need intent)
            mediaSource.deleteUriDirectly(item.contentUri)
            // Always hide from app timeline as well
            val existingMeta = dao.getMetaById(item.id)
            dao.upsertMeta(
                (existingMeta ?: com.example.data.db.MediaMetaEntity(
                    id = item.id,
                    uri = item.uri,
                    bucketId = item.bucketId,
                    bucketName = item.bucketName,
                    displayName = item.displayName,
                    mimeType = item.mimeType
                )).copy(isHidden = true)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun decryptThumbnail(item: PrivateMediaItem): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(item.thumbFilePath)
            if (!file.exists()) return@withContext null
            val plain = decryptBytes(file.readBytes())
            BitmapFactory.decodeByteArray(plain, 0, plain.size)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun decryptFullImage(item: PrivateMediaItem): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(item.encryptedFilePath)
            if (!file.exists()) return@withContext null
            val plain = decryptBytes(file.readBytes())
            BitmapFactory.decodeByteArray(plain, 0, plain.size)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun restoreFromVault(item: PrivateMediaItem): Uri? = withContext(Dispatchers.IO) {
        try {
            val encFile = File(item.encryptedFilePath)
            if (!encFile.exists()) return@withContext null
            val plain = decryptBytes(encFile.readBytes())
            val restoredUri = if (!item.isVideo) {
                val bmp = BitmapFactory.decodeByteArray(plain, 0, plain.size)
                if (bmp != null) {
                    val uri = mediaSource.saveBitmapToPictures(bmp, item.originalName, "Restored")
                    bmp.recycle()
                    uri
                } else null
            } else {
                mediaSource.saveBytesToDownloads(plain, item.originalName, item.mimeType, "Restored")
            }
            if (restoredUri != null) {
                encFile.delete()
                File(item.thumbFilePath).delete()
                dao.deleteVaultItem(item.id)
            }
            restoredUri
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteFromVaultPermanently(item: PrivateMediaItem) = withContext(Dispatchers.IO) {
        File(item.encryptedFilePath).delete()
        File(item.thumbFilePath).delete()
        dao.deleteVaultItem(item.id)
    }

    private fun extractVideoThumb(uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            frame?.let { Bitmap.createScaledBitmap(it, 360, (360 * it.height / it.width.coerceAtLeast(1)).coerceAtLeast(200), true) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    companion object {
        const val PIN_LENGTH = 6
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "gallery_private_vault_aes256"
        private const val AES_GCM = "AES/GCM/NoPadding"
    }
}
