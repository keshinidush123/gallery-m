package com.example.data.create

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.view.Surface
import com.example.data.media.MediaStoreDataSource
import com.example.domain.model.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fully offline native Android media utilities:
 * 1. Video -> Audio converter (.m4a) via MediaExtractor + MediaMuxer (fast lossless AAC path)
 *    with automatic MediaCodec PCM -> AAC fallback when source audio isn't MP4-muxer compatible.
 * 2. Image compressor (JPEG / WebP) with EXIF-safe decode and max-side downscaling.
 * 3. Video compressor (.mp4 H.264) via MediaCodec + EGL14/GLES20 offscreen surface scaling,
 *    preserving the original audio track losslessly.
 */
class MediaToolsEngine(
    private val context: Context,
    private val mediaSource: MediaStoreDataSource
) {

    suspend fun convertVideoToAudio(
        videoUri: Uri,
        baseName: String,
        volumePercent: Int = 100,
        bitrateKbps: Int = 128,
        onProgress: (Float) -> Unit
    ): Result<ToolResult> = withContext(Dispatchers.IO) {
        val cleanBase = baseName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_\\- ]"), "_").ifBlank { "audio" }
        val tag = when {
            bitrateKbps in 1..96 -> "cmp"
            volumePercent != 100 -> "vol${volumePercent}"
            else -> "m4a"
        }
        val outName = "${cleanBase}_${tag}_${System.currentTimeMillis() % 100000}.m4a"
        val tempOut = File(context.cacheDir, "exports/$outName").apply {
            parentFile?.mkdirs()
            if (exists()) delete()
        }
        val origSize = mediaSource.queryFileSize(videoUri)
        val clampedVol = volumePercent.coerceIn(10, 250)
        val needsProcessing = clampedVol != 100 || bitrateKbps > 0

        try {
            val ok = if (!needsProcessing) {
                // Fast lossless direct audio mux when user keeps Original quality & 100% volume
                tryDirectAudioExtract(videoUri, tempOut, onProgress) ||
                    transcodeAudioToAac(videoUri, tempOut, 100, 192, onProgress)
            } else {
                val targetKbps = if (bitrateKbps > 0) bitrateKbps.coerceIn(32, 320) else 192
                transcodeAudioToAac(videoUri, tempOut, clampedVol, targetKbps, onProgress)
            }

            if (!ok) {
                tempOut.delete()
                return@withContext Result.failure(
                    IllegalStateException("This video has no supported audio track.")
                )
            }

            if (!tempOut.exists() || tempOut.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Audio extraction produced an empty file."))
            }

            val savedUri = mediaSource.saveAudioFileToMusic(
                tempFile = tempOut,
                displayName = outName,
                mimeType = "audio/mp4",
                subFolder = "OmGalleryAudio"
            )
            val finalSize = tempOut.length()
            tempOut.delete()

            if (savedUri == null) {
                return@withContext Result.failure(IllegalStateException("Could not save audio file to Music folder."))
            }

            onProgress(1f)
            Result.success(
                ToolResult(
                    outputUri = savedUri,
                    displayName = outName,
                    originalBytes = origSize,
                    outputBytes = finalSize,
                    savedLocation = "Music/OmGalleryAudio/$outName",
                    mimeType = "audio/mp4"
                )
            )
        } catch (e: Exception) {
            tempOut.delete()
            Result.failure(e)
        }
    }

    private fun tryDirectAudioExtract(
        videoUri: Uri,
        tempOut: File,
        onProgress: (Float) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            extractor.setDataSource(context, videoUri, null)
            val audioTrackIdx = findTrack(extractor, "audio/")
            if (audioTrackIdx < 0) return false
            val format = extractor.getTrackFormat(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            // MediaMuxer MP4 only accepts AAC / mp4a directly
            if (!mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)) {
                return false
            }

            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else 1L

            extractor.selectTrack(audioTrackIdx)
            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(format)
            muxer.start()
            muxerStarted = true

            val maxBuf = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                max(64 * 1024, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
            } else 256 * 1024
            val buffer = ByteBuffer.allocate(maxBuf)
            val info = MediaCodec.BufferInfo()

            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(outTrack, buffer, info)
                onProgress((info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.96f))
                if (!extractor.advance()) break
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun transcodeAudioToAac(
        videoUri: Uri,
        tempOut: File,
        volumePercent: Int,
        bitrateKbps: Int,
        onProgress: (Float) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        val gain = volumePercent.coerceIn(10, 250) / 100f

        return try {
            extractor.setDataSource(context, videoUri, null)
            val audioTrackIdx = findTrack(extractor, "audio/")
            if (audioTrackIdx < 0) return false
            extractor.selectTrack(audioTrackIdx)
            val inputFormat = extractor.getTrackFormat(audioTrackIdx)
            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return false
            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else 1L

            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            fun startEncoder(rate: Int, channels: Int): MediaCodec {
                val encFormat = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    rate,
                    channels
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
                }
                return MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                    it.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    it.start()
                }
            }

            encoder = startEncoder(sampleRate, channelCount)
            val activeMuxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            var outTrack = -1
            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()

            var extractorDone = false
            var decoderDone = false
            var encoderDone = false
            var totalSamplesFed = 0L
            var lastEncPts = -1L

            fun drainAudioEncoder() {
                val enc = encoder ?: return
                while (true) {
                    val encOutIdx = enc.dequeueOutputBuffer(encInfo, 0)
                    when {
                        encOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                outTrack = activeMuxer.addTrack(enc.outputFormat)
                                activeMuxer.start()
                                muxerStarted = true
                            }
                        }
                        encOutIdx >= 0 -> {
                            val encData = enc.getOutputBuffer(encOutIdx)
                            if (encData != null && encInfo.size > 0 && muxerStarted &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                encData.position(encInfo.offset)
                                encData.limit(encInfo.offset + encInfo.size)
                                if (encInfo.presentationTimeUs <= lastEncPts) {
                                    encInfo.presentationTimeUs = lastEncPts + 1L
                                }
                                lastEncPts = encInfo.presentationTimeUs
                                activeMuxer.writeSampleData(outTrack, encData, encInfo)
                            }
                            enc.releaseOutputBuffer(encOutIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderDone = true
                                break
                            }
                        }
                    }
                }
            }

            while (!encoderDone) {
                if (!extractorDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extractorDone = true
                        } else {
                            val pts = extractor.sampleTime.coerceAtLeast(0L)
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                if (!decoderDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 10_000)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = decoder.outputFormat
                        val newRate = if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        } else sampleRate
                        val newCh = if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        } else channelCount
                        if (!muxerStarted && (newRate != sampleRate || newCh != channelCount)) {
                            sampleRate = newRate
                            channelCount = newCh
                            runCatching { encoder?.stop(); encoder?.release() }
                            encoder = startEncoder(sampleRate, channelCount)
                        }
                    } else if (outIdx >= 0) {
                        val pcmBuf = decoder.getOutputBuffer(outIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (pcmBuf != null && decInfo.size > 0) {
                            pcmBuf.position(decInfo.offset)
                            pcmBuf.limit(decInfo.offset + decInfo.size)
                            val copy = ByteArray(decInfo.size)
                            pcmBuf.get(copy)

                            if (volumePercent != 100) {
                                applyGainToPcm16(copy, gain)
                            }

                            val bytesPerFrame = (channelCount * 2).coerceAtLeast(2)
                            var offset = 0
                            while (offset < copy.size) {
                                val enc = encoder ?: break
                                val encInIdx = enc.dequeueInputBuffer(10_000)
                                if (encInIdx >= 0) {
                                    val encInBuf = enc.getInputBuffer(encInIdx) ?: break
                                    encInBuf.clear()
                                    val chunk = minOf(copy.size - offset, encInBuf.remaining())
                                    val aligned = chunk - (chunk % bytesPerFrame)
                                    val writeLen = if (aligned > 0) aligned else chunk
                                    encInBuf.put(copy, offset, writeLen)
                                    val ptsUs = (totalSamplesFed * 1_000_000L) / max(1, sampleRate).toLong()
                                    enc.queueInputBuffer(encInIdx, 0, writeLen, ptsUs, 0)
                                    totalSamplesFed += (writeLen / bytesPerFrame).toLong()
                                    offset += writeLen
                                }
                                drainAudioEncoder()
                            }
                            onProgress((decInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.96f))
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (isEos) {
                            decoderDone = true
                            val enc = encoder
                            if (enc != null) {
                                var queued = false
                                while (!queued) {
                                    val encInIdx = enc.dequeueInputBuffer(10_000)
                                    if (encInIdx >= 0) {
                                        val ptsUs = (totalSamplesFed * 1_000_000L) / max(1, sampleRate).toLong()
                                        enc.queueInputBuffer(encInIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        queued = true
                                    }
                                    drainAudioEncoder()
                                }
                            }
                        }
                    }
                }
                drainAudioEncoder()
            }
            muxerStarted
        } catch (_: Exception) {
            false
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Scales little-endian 16-bit PCM samples by [gain] with smooth soft limiting near full scale
     * so boosting audio (100% -> 250%) sounds louder and clean without harsh digital clipping.
     */
    private fun applyGainToPcm16(pcmBytes: ByteArray, gain: Float) {
        var i = 0
        while (i + 1 < pcmBytes.size) {
            val lo = pcmBytes[i].toInt() and 0xFF
            val hi = pcmBytes[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = sample * gain
            val limited = when {
                scaled > 28000f -> 28000f + 4767f * kotlin.math.tanh(((scaled - 28000f) / 12000f).toDouble()).toFloat()
                scaled < -28000f -> -28000f + 4767f * kotlin.math.tanh(((scaled + 28000f) / 12000f).toDouble()).toFloat()
                else -> scaled
            }.roundToInt().coerceIn(-32768, 32767)
            pcmBytes[i] = (limited and 0xFF).toByte()
            pcmBytes[i + 1] = ((limited shr 8) and 0xFF).toByte()
            i += 2
        }
    }

    suspend fun compressImage(
        imageUri: Uri,
        baseName: String,
        quality: Int,
        maxSide: Int,
        useWebp: Boolean
    ): Result<ToolResult> = withContext(Dispatchers.IO) {
        try {
            val origBytes = mediaSource.queryFileSize(imageUri)
            val decoded = mediaSource.decodeSampledBitmap(imageUri, maxSide.coerceAtLeast(320))
                ?: return@withContext Result.failure(IllegalStateException("Could not decode image."))
            val largest = max(decoded.width, decoded.height)
            val scaled = if (largest > maxSide) {
                val factor = maxSide.toFloat() / largest.toFloat()
                val nw = (decoded.width * factor).roundToInt().coerceAtLeast(16)
                val nh = (decoded.height * factor).roundToInt().coerceAtLeast(16)
                Bitmap.createScaledBitmap(decoded, nw, nh, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else decoded

            val ext = if (useWebp) "webp" else "jpg"
            val cleanBase = baseName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_\\- ]"), "_").ifBlank { "photo" }
            val outName = "${cleanBase}_cmp_${System.currentTimeMillis() % 100000}.$ext"
            val saved = mediaSource.saveCompressedImage(
                bitmap = scaled,
                displayName = outName,
                quality = quality,
                useWebp = useWebp
            )
            scaled.recycle()

            if (saved == null) {
                return@withContext Result.failure(IllegalStateException("Could not save compressed photo."))
            }
            Result.success(
                ToolResult(
                    outputUri = saved.first,
                    displayName = outName,
                    originalBytes = origBytes,
                    outputBytes = saved.second,
                    savedLocation = "Pictures/OmGalleryCompressed/$outName",
                    mimeType = if (useWebp) "image/webp" else "image/jpeg"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compressVideo(
        videoUri: Uri,
        baseName: String,
        maxHeight: Int,
        targetBitrateBps: Int,
        onProgress: (Float) -> Unit
    ): Result<ToolResult> = withContext(Dispatchers.IO) {
        val cleanBase = baseName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_\\- ]"), "_").ifBlank { "video" }
        val outName = "${cleanBase}_cmp_${System.currentTimeMillis() % 100000}.mp4"
        val tempOut = File(context.cacheDir, "exports/$outName").apply {
            parentFile?.mkdirs()
            if (exists()) delete()
        }
        val origSize = mediaSource.queryFileSize(videoUri)

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var outputSurface: CodecOutputSurface? = null
        var inputSurface: CodecInputSurface? = null
        var muxerStarted = false

        try {
            val retriever = MediaMetadataRetriever()
            var rotation = 0
            var durationMs = 0L
            try {
                retriever.setDataSource(context, videoUri)
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                runCatching { retriever.release() }
            }

            videoExtractor.setDataSource(context, videoUri, null)
            val vTrack = findTrack(videoExtractor, "video/")
            if (vTrack < 0) {
                return@withContext Result.failure(IllegalStateException("No video track found."))
            }
            videoExtractor.selectTrack(vTrack)
            val vFormat = videoExtractor.getTrackFormat(vTrack)
            val srcW = vFormat.getInteger(MediaFormat.KEY_WIDTH)
            val srcH = vFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val srcMime = vFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext Result.failure(
                IllegalStateException("Unsupported video format.")
            )
            val durationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) {
                vFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else (durationMs * 1000L).coerceAtLeast(1L)

            val isPortraitRotated = rotation == 90 || rotation == 270
            val dispW = if (isPortraitRotated) srcH else srcW
            val dispH = if (isPortraitRotated) srcW else srcH
            val scale = if (dispH > maxHeight) maxHeight.toFloat() / dispH.toFloat() else 1f
            val outW = (((srcW * scale).roundToInt()) / 2 * 2).coerceAtLeast(128)
            val outH = (((srcH * scale).roundToInt()) / 2 * 2).coerceAtLeast(128)
            val fps = if (vFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                vFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(15, 30)
            } else 30

            val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = CodecInputSurface(encoder.createInputSurface())
            encoder.start()
            inputSurface.makeCurrent()

            outputSurface = CodecOutputSurface(outW, outH)
            decoder = MediaCodec.createDecoderByType(srcMime)
            decoder.configure(vFormat, outputSurface.surface, null, 0)
            decoder.start()

            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotation != 0) {
                runCatching { muxer.setOrientationHint(rotation) }
            }

            // Prepare optional audio pass-through (AAC)
            audioExtractor.setDataSource(context, videoUri, null)
            val aTrackSrc = findTrack(audioExtractor, "audio/")
            val aFormat = if (aTrackSrc >= 0) audioExtractor.getTrackFormat(aTrackSrc) else null
            val copyAudio = aFormat?.getString(MediaFormat.KEY_MIME)?.equals(MediaFormat.MIMETYPE_AUDIO_AAC, true) == true
            if (copyAudio && aTrackSrc >= 0) {
                audioExtractor.selectTrack(aTrackSrc)
            }

            var muxVideoTrack = -1
            var muxAudioTrack = -1
            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()

            var inputDone = false
            var decodeDone = false
            var encodeDone = false

            while (!encodeDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx) ?: continue
                        val size = videoExtractor.readSampleData(buf, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, videoExtractor.sampleTime.coerceAtLeast(0L), 0)
                            videoExtractor.advance()
                        }
                    }
                }

                // Drain encoder
                var drainingEnc = true
                while (drainingEnc) {
                    val encStatus = encoder.dequeueOutputBuffer(encInfo, if (decodeDone) 10_000 else 0)
                    when {
                        encStatus == MediaCodec.INFO_TRY_AGAIN_LATER -> drainingEnc = false
                        encStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxVideoTrack = muxer.addTrack(encoder.outputFormat)
                                if (copyAudio && aFormat != null) {
                                    muxAudioTrack = muxer.addTrack(aFormat)
                                }
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        encStatus >= 0 -> {
                            val encData = encoder.getOutputBuffer(encStatus)
                            if (encData != null && encInfo.size > 0 && muxerStarted &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                encData.position(encInfo.offset)
                                encData.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxVideoTrack, encData, encInfo)
                            }
                            encoder.releaseOutputBuffer(encStatus, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encodeDone = true
                                drainingEnc = false
                            }
                        }
                    }
                }

                if (!decodeDone) {
                    val decStatus = decoder.dequeueOutputBuffer(decInfo, 10_000)
                    if (decStatus >= 0) {
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val render = decInfo.size > 0
                        decoder.releaseOutputBuffer(decStatus, render)
                        if (render) {
                            outputSurface.awaitNewImage()
                            outputSurface.drawImage()
                            inputSurface.setPresentationTime(decInfo.presentationTimeUs * 1000L)
                            inputSurface.swapBuffers()
                            val pct = (decInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.90f)
                            onProgress(pct)
                        }
                        if (isEos) {
                            decodeDone = true
                            encoder.signalEndOfInputStream()
                        }
                    }
                }
            }

            // Copy audio samples losslessly after video finishes
            if (copyAudio && muxerStarted && muxAudioTrack >= 0) {
                val aBuf = ByteBuffer.allocate(256 * 1024)
                val aInfo = MediaCodec.BufferInfo()
                while (true) {
                    aInfo.offset = 0
                    aInfo.size = audioExtractor.readSampleData(aBuf, 0)
                    if (aInfo.size < 0) break
                    aInfo.presentationTimeUs = audioExtractor.sampleTime.coerceAtLeast(0L)
                    aInfo.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(muxAudioTrack, aBuf, aInfo)
                    if (!audioExtractor.advance()) break
                }
            }

            onProgress(0.95f)
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            decoder = null
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            encoder = null
            runCatching { outputSurface.release() }
            outputSurface = null
            runCatching { inputSurface.release() }
            inputSurface = null
            if (muxerStarted) {
                runCatching { muxer.stop() }
                muxerStarted = false
            }
            runCatching { muxer.release() }
            muxer = null

            if (!tempOut.exists() || tempOut.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Video compression failed on this device."))
            }

            val savedUri = mediaSource.saveVideoFileToMovies(
                tempFile = tempOut,
                displayName = outName,
                mimeType = "video/mp4",
                subFolder = "OmGalleryCompressed"
            )
            val finalSize = tempOut.length()
            tempOut.delete()

            if (savedUri == null) {
                return@withContext Result.failure(IllegalStateException("Could not save compressed video."))
            }

            onProgress(1f)
            Result.success(
                ToolResult(
                    outputUri = savedUri,
                    displayName = outName,
                    originalBytes = origSize,
                    outputBytes = finalSize,
                    savedLocation = "Movies/OmGalleryCompressed/$outName",
                    mimeType = "video/mp4"
                )
            )
        } catch (e: Exception) {
            tempOut.delete()
            Result.failure(e)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { outputSurface?.release() }
            runCatching { inputSurface?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix, ignoreCase = true)) return i
        }
        return -1
    }
}

private class CodecInputSurface(private val surface: Surface) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    init {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)
        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
    }

    fun makeCurrent() {
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    fun swapBuffers(): Boolean = EGL14.eglSwapBuffers(eglDisplay, eglSurface)

    fun setPresentationTime(nsecs: Long) {
        android.opengl.EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, nsecs)
    }

    fun release() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(eglDisplay)
        }
        surface.release()
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }
}

private class CodecOutputSurface(private val width: Int, private val height: Int) :
    SurfaceTexture.OnFrameAvailableListener {

    private var surfaceTexture: SurfaceTexture
    val surface: Surface
    private val frameSync = Object()
    private var frameAvailable = false
    private val textureId: Int
    private val program: Int
    private val mvpMatrix = FloatArray(16)
    private val stMatrix = FloatArray(16)
    private val vertexBuffer: FloatBuffer
    private val texPosHandle: Int
    private val texCoordHandle: Int
    private val mvpHandle: Int
    private val stHandle: Int

    init {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR.toFloat())
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR.toFloat())
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val quad = floatArrayOf(
            -1f, -1f, 0f, 0f, 0f,
            1f, -1f, 0f, 1f, 0f,
            -1f, 1f, 0f, 0f, 1f,
            1f, 1f, 0f, 1f, 1f
        )
        vertexBuffer = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vertexBuffer.put(quad).position(0)

        val vsh = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uSTMatrix;
            attribute vec4 aPosition;
            attribute vec4 aTextureCoord;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = uMVPMatrix * aPosition;
                vTextureCoord = (uSTMatrix * aTextureCoord).xy;
            }
        """.trimIndent()
        val fsh = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTextureCoord);
            }
        """.trimIndent()

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsh)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsh)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)

        texPosHandle = GLES20.glGetAttribLocation(program, "aPosition")
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTextureCoord")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        stHandle = GLES20.glGetUniformLocation(program, "uSTMatrix")
        Matrix.setIdentityM(mvpMatrix, 0)

        surfaceTexture = SurfaceTexture(textureId)
        surfaceTexture.setOnFrameAvailableListener(this)
        surface = Surface(surfaceTexture)
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    override fun onFrameAvailable(st: SurfaceTexture) {
        synchronized(frameSync) {
            frameAvailable = true
            frameSync.notifyAll()
        }
    }

    fun awaitNewImage() {
        synchronized(frameSync) {
            var attempts = 0
            while (!frameAvailable && attempts < 20) {
                try {
                    frameSync.wait(100)
                } catch (_: InterruptedException) { }
                attempts++
            }
            frameAvailable = false
        }
        surfaceTexture.updateTexImage()
    }

    fun drawImage() {
        surfaceTexture.getTransformMatrix(stMatrix)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(texPosHandle, 3, GLES20.GL_FLOAT, false, 20, vertexBuffer)
        GLES20.glEnableVertexAttribArray(texPosHandle)

        vertexBuffer.position(3)
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 20, vertexBuffer)
        GLES20.glEnableVertexAttribArray(texCoordHandle)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(stHandle, 1, false, stMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glFinish()
    }

    fun release() {
        surface.release()
        surfaceTexture.release()
        GLES20.glDeleteProgram(program)
        GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
    }
}
