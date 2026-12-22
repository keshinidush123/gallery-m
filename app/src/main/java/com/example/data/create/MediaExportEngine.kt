package com.example.data.create

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import com.example.data.media.MediaStoreDataSource
import com.example.domain.model.CollageLayoutType
import com.example.domain.model.PdfPageSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

class MediaExportEngine(
    private val context: Context,
    private val mediaSource: MediaStoreDataSource
) {

    suspend fun createCollage(
        bitmaps: List<Bitmap>,
        layout: CollageLayoutType,
        spacingPx: Float = 18f,
        cornerRadiusPx: Float = 24f,
        backgroundColor: Int = Color.parseColor("#F7F5FB"),
        outputWidth: Int = 1440,
        outputHeight: Int = 1800
    ): Bitmap = withContext(Dispatchers.Default) {
        val result = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(backgroundColor)

        val cells = layoutCells(layout, outputWidth.toFloat(), outputHeight.toFloat(), spacingPx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        cells.forEachIndexed { idx, rect ->
            val bmp = bitmaps.getOrNull(idx % max(1, bitmaps.size)) ?: return@forEachIndexed
            canvas.save()
            val clip = Path().apply { addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW) }
            canvas.clipPath(clip)
            drawCenterCrop(canvas, bmp, rect, paint)
            canvas.restore()
        }
        result
    }

    private fun layoutCells(
        layout: CollageLayoutType,
        w: Float,
        h: Float,
        s: Float
    ): List<RectF> {
        val innerW = w - s * 2
        val innerH = h - s * 2
        return when (layout) {
            CollageLayoutType.TWO_VERTICAL -> listOf(
                RectF(s, s, s + (innerW - s) / 2f, h - s),
                RectF(s + (innerW + s) / 2f, s, w - s, h - s)
            )
            CollageLayoutType.TWO_HORIZONTAL -> listOf(
                RectF(s, s, w - s, s + (innerH - s) / 2f),
                RectF(s, s + (innerH + s) / 2f, w - s, h - s)
            )
            CollageLayoutType.THREE_FEATURE -> {
                val topH = innerH * 0.56f
                val botTop = s + topH + s
                val cellW = (innerW - s) / 2f
                listOf(
                    RectF(s, s, w - s, s + topH),
                    RectF(s, botTop, s + cellW, h - s),
                    RectF(s + cellW + s, botTop, w - s, h - s)
                )
            }
            CollageLayoutType.THREE_COLUMNS -> {
                val cellH = (innerH - s * 2) / 3f
                (0..2).map { i ->
                    RectF(s, s + i * (cellH + s), w - s, s + i * (cellH + s) + cellH)
                }
            }
            CollageLayoutType.FOUR_GRID -> {
                val cw = (innerW - s) / 2f
                val ch = (innerH - s) / 2f
                listOf(
                    RectF(s, s, s + cw, s + ch),
                    RectF(s + cw + s, s, w - s, s + ch),
                    RectF(s, s + ch + s, s + cw, h - s),
                    RectF(s + cw + s, s + ch + s, w - s, h - s)
                )
            }
            CollageLayoutType.FOUR_HERO -> {
                val topH = innerH * 0.62f
                val botTop = s + topH + s
                val cw = (innerW - s * 2) / 3f
                listOf(
                    RectF(s, s, w - s, s + topH),
                    RectF(s, botTop, s + cw, h - s),
                    RectF(s + cw + s, botTop, s + cw * 2 + s, h - s),
                    RectF(s + cw * 2 + s * 2, botTop, w - s, h - s)
                )
            }
            CollageLayoutType.SIX_GRID -> {
                val cw = (innerW - s) / 2f
                val ch = (innerH - s * 2) / 3f
                (0 until 6).map { idx ->
                    val col = idx % 2
                    val row = idx / 2
                    val left = s + col * (cw + s)
                    val top = s + row * (ch + s)
                    RectF(left, top, left + cw, top + ch)
                }
            }
            CollageLayoutType.MOSAIC -> {
                val leftW = innerW * 0.58f
                val rightLeft = s + leftW + s
                val rightH = (innerH - s * 2) / 3f
                listOf(
                    RectF(s, s, s + leftW, h - s),
                    RectF(rightLeft, s, w - s, s + rightH),
                    RectF(rightLeft, s + rightH + s, w - s, s + rightH * 2 + s),
                    RectF(rightLeft, s + rightH * 2 + s * 2, w - s, h - s)
                )
            }
        }
    }

    private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, dst: RectF, paint: Paint) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val scale = max(dst.width() / bw, dst.height() / bh)
        val srcW = (dst.width() / scale).toInt().coerceIn(1, bitmap.width)
        val srcH = (dst.height() / scale).toInt().coerceIn(1, bitmap.height)
        val srcX = ((bitmap.width - srcW) / 2).coerceAtLeast(0)
        val srcY = ((bitmap.height - srcH) / 2).coerceAtLeast(0)
        canvas.drawBitmap(bitmap, Rect(srcX, srcY, srcX + srcW, srcY + srcH), dst, paint)
    }

    suspend fun exportPdf(
        bitmaps: List<Bitmap>,
        pageSize: PdfPageSize,
        fileName: String = "Gallery_${System.currentTimeMillis()}.pdf"
    ): Uri? = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext null
        val pdf = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        bitmaps.forEachIndexed { idx, bmp ->
            val pw = if (pageSize.widthPt > 0) pageSize.widthPt else bmp.width.coerceAtMost(1600)
            val ph = if (pageSize.heightPt > 0) pageSize.heightPt else bmp.height.coerceAtMost(2000)
            val pageInfo = PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val pad = if (pageSize == PdfPageSize.ORIGINAL) 0f else 28f
            val availW = pw - pad * 2
            val availH = ph - pad * 2
            val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val left = (pw - dw) / 2f
            val top = (ph - dh) / 2f
            canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), paint)
            pdf.finishPage(page)
        }
        val baos = ByteArrayOutputStream()
        pdf.writeTo(baos)
        pdf.close()
        mediaSource.saveBytesToDownloads(baos.toByteArray(), fileName, "application/pdf", "GalleryPDF")
    }

    suspend fun exportGif(
        bitmaps: List<Bitmap>,
        fps: Int = 2,
        fileName: String = "Gallery_${System.currentTimeMillis()}.gif"
    ): Uri? = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext null
        val delayCs = (100 / fps.coerceIn(1, 10)).coerceAtLeast(10)
        val out = ByteArrayOutputStream()
        val maxSide = 420
        val scaledFrames = bitmaps.map { bmp ->
            val scale = min(1f, maxSide / max(bmp.width, bmp.height).toFloat())
            val w = max(16, (bmp.width * scale).toInt())
            val h = max(16, (bmp.height * scale).toInt())
            Bitmap.createScaledBitmap(bmp, w, h, true)
        }
        val fw = scaledFrames[0].width
        val fh = scaledFrames[0].height
        val encoder = SimpleGifEncoder()
        encoder.start(out, fw, fh, delayCs)
        scaledFrames.forEach { frame ->
            val resized = if (frame.width != fw || frame.height != fh) {
                Bitmap.createScaledBitmap(frame, fw, fh, true)
            } else frame
            encoder.addFrame(resized)
            if (resized !== frame) resized.recycle()
        }
        encoder.finish()
        scaledFrames.forEach { it.recycle() }
        mediaSource.saveBytesToDownloads(out.toByteArray(), fileName, "image/gif", "GalleryGIF")
    }

    suspend fun exportMovieMp4(
        bitmaps: List<Bitmap>,
        secondsPerPhoto: Int = 2,
        fileName: String = "GalleryMovie_${System.currentTimeMillis()}.mp4"
    ): Uri? = withContext(Dispatchers.IO) {
        if (bitmaps.isEmpty()) return@withContext null
        val width = 720
        val height = 1280
        val fps = 15
        val framesPerPhoto = (secondsPerPhoto.coerceIn(1, 5)) * fps
        val outputFile = File(context.cacheDir, "exports/$fileName").apply {
            parentFile?.mkdirs()
            if (exists()) delete()
        }

        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var muxerStarted = false

            val canvasBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(canvasBmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val argbBuf = IntArray(width * height)

            var globalFrame = 0L
            val totalFrames = bitmaps.size * framesPerPhoto

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val data = encoder.getOutputBuffer(outIdx) ?: continue
                            if (bufferInfo.size > 0 && muxerStarted) {
                                data.position(bufferInfo.offset)
                                data.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, data, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                }
            }

            bitmaps.forEach { srcBmp ->
                for (f in 0 until framesPerPhoto) {
                    val progress = f.toFloat() / max(1, framesPerPhoto - 1).toFloat()
                    // Smooth Ken-Burns zoom-in (1.0 -> 1.12)
                    val zoom = 1.0f + progress * 0.12f
                    canvas.drawColor(Color.BLACK)
                    val bw = srcBmp.width.toFloat()
                    val bh = srcBmp.height.toFloat()
                    val baseScale = max(width / bw, height / bh) * zoom
                    val dw = bw * baseScale
                    val dh = bh * baseScale
                    val left = (width - dw) / 2f
                    val top = (height - dh) / 2f
                    canvas.drawBitmap(srcBmp, null, RectF(left, top, left + dw, top + dh), paint)

                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            canvasBmp.getPixels(argbBuf, 0, width, 0, 0, width, height)
                            val yuv = encodeNV12(argbBuf, width, height)
                            inBuf.put(yuv, 0, min(yuv.size, inBuf.remaining()))
                            val ptsUs = (globalFrame * 1_000_000L) / fps
                            val flags = if (globalFrame == totalFrames - 1L) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                            encoder.queueInputBuffer(inIdx, 0, min(yuv.size, inBuf.capacity()), ptsUs, flags)
                        }
                    }
                    drainEncoder(false)
                    globalFrame++
                }
            }
            drainEncoder(true)
            canvasBmp.recycle()
            encoder.stop()
            encoder.release()
            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()

            val bytes = outputFile.readBytes()
            outputFile.delete()
            if (bytes.isEmpty()) return@withContext null
            mediaSource.saveBytesToDownloads(bytes, fileName, "video/mp4", "GalleryMovies")
        } catch (_: Exception) {
            outputFile.delete()
            null
        }
    }

    private fun encodeNV12(argb: IntArray, width: Int, height: Int): ByteArray {
        val frameSize = width * height
        val yuv = ByteArray(frameSize * 3 / 2)
        var yIndex = 0
        var uvIndex = frameSize
        var idx = 0
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[idx++]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIndex + 1 < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }
}

/**
 * Lightweight pure-Kotlin GIF89a writer using a fixed 6-6-6 RGB web palette and uncompressed/simple
 * LZW block output for guaranteed offline compatibility across Android versions.
 */
private class SimpleGifEncoder {
    private var out: OutputStream? = null
    private var width = 0
    private var height = 0
    private var delayCs = 50
    private val palette = ByteArray(256 * 3)

    init {
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    palette[idx++] = (r * 51).toByte()
                    palette[idx++] = (g * 51).toByte()
                    palette[idx++] = (b * 51).toByte()
                }
            }
        }
    }

    fun start(output: OutputStream, w: Int, h: Int, delayCentiseconds: Int) {
        out = output
        width = w
        height = h
        delayCs = delayCentiseconds
        // Header GIF89a
        output.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(w)
        writeShort(h)
        // Global color table flag=1, color res=7, sort=0, size=7 (256 colors)
        output.write(0xF7)
        output.write(0x00)
        output.write(0x00)
        output.write(palette)
        // NETSCAPE2.0 looping extension
        output.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        output.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        output.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))
    }

    fun addFrame(bmp: Bitmap) {
        val output = out ?: return
        // Graphic Control Extension
        output.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
        writeShort(delayCs)
        output.write(0x00)
        output.write(0x00)
        // Image Descriptor
        output.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        output.write(0x00)

        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (((c shr 16) and 0xFF) + 25) / 51
            val g = (((c shr 8) and 0xFF) + 25) / 51
            val b = ((c and 0xFF) + 25) / 51
            indexed[i] = (r.coerceIn(0, 5) * 36 + g.coerceIn(0, 5) * 6 + b.coerceIn(0, 5)).toByte()
        }

        // Uncompressed 8-bit LZW encoding (guaranteed lossless index stream, zero decoder glitches)
        val minCodeSize = 8
        output.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        val bitWriter = GifBitWriter(output)
        bitWriter.writeBits(clearCode, 9)
        var count = 0
        for (byteVal in indexed) {
            bitWriter.writeBits(byteVal.toInt() and 0xFF, 9)
            count++
            if (count >= 120) {
                bitWriter.writeBits(clearCode, 9)
                count = 0
            }
        }
        bitWriter.writeBits(eoiCode, 9)
        bitWriter.flush()
        output.write(0x00) // block terminator
    }

    fun finish() {
        out?.write(0x3B)
        out?.flush()
    }

    private fun writeShort(v: Int) {
        out?.write(v and 0xFF)
        out?.write((v shr 8) and 0xFF)
    }

    private class GifBitWriter(private val out: OutputStream) {
        private var bitBuf = 0
        private var bitCount = 0
        private val subBlock = ByteArray(255)
        private var blockLen = 0

        fun writeBits(code: Int, bits: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += bits
            while (bitCount >= 8) {
                emitByte(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        private fun emitByte(b: Int) {
            subBlock[blockLen++] = b.toByte()
            if (blockLen == 255) flushBlock()
        }

        private fun flushBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(subBlock, 0, blockLen)
                blockLen = 0
            }
        }

        fun flush() {
            if (bitCount > 0) {
                emitByte(bitBuf and 0xFF)
                bitBuf = 0
                bitCount = 0
            }
            flushBlock()
        }
    }
}
