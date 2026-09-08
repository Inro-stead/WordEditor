package com.wordeditor.app.engine

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import kotlin.coroutines.coroutineContext

/**
 * 图片导入与解码（B-1 / B-2）：
 * - [copyToInternal]：把所选图片复制到应用内部存储 filesDir/images/，
 *   彻底解决「内容 URI 授权过期导致重启后无法加载」的问题，并按字节上报复制进度。
 * - [decode]：两次解码 + inSampleSize 采样，保证解码尺寸不超过 maxDim（防 OOM），
 *   按字节分阶段上报解码进度；手动读取 EXIF 方向并旋转（兼容 API 26/27）。
 */
object BitmapDecoder {

    private const val COPY_BUFFER = 128 * 1024

    /**
     * 把 content:// / file:// 图片复制到应用内部存储 images/ 目录并返回目标文件。
     *
     * @param onProgress 复制进度 0..1（基于已复制字节 / 总字节；提供方未给出总大小时不回调）
     * @return 复制成功返回目标文件；失败返回 null；协程取消时自动删除半成品文件并抛出 [CancellationException]
     */
    suspend fun copyToInternal(context: Context, uri: Uri, onProgress: (Float) -> Unit = {}): File? =
        withContext(Dispatchers.IO) {
            var target: File? = null
            try {
                val resolver = context.contentResolver
                val dir = File(context.filesDir, "images").apply { mkdirs() }
                target = File(dir, "bg_${System.currentTimeMillis()}${extensionFor(resolver, uri)}")
                val total = streamLength(resolver, uri)

                val input = resolver.openInputStream(uri)
                    ?: error("无法读取所选文件")
                input.use { ins ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(COPY_BUFFER)
                        var copied = 0L
                        while (true) {
                            // 协程取消时退出循环，由外层清理半成品文件
                            coroutineContext.ensureActive()
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            copied += n
                            if (total > 0) {
                                onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                target
            } catch (e: CancellationException) {
                target?.delete()
                throw e
            } catch (e: Exception) {
                target?.delete()
                null
            }
        }

    /**
     * 解码图片。
     *
     * @param onProgress 解码进度 0..1：读边界 0..10%，采样解码 10..90%，EXIF/旋转 90..100%
     * @return 解码成功返回位图；失败返回 null；协程取消时原样抛出 [CancellationException]
     */
    suspend fun decode(
        context: Context,
        uri: Uri,
        maxDim: Int = 2048,
        onProgress: (Float) -> Unit = {}
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val total = streamLength(resolver, uri)

            // 把「已读字节数」映射到 start..end 区间；总大小未知时跳过（由调用方显示不确定进度）
            fun stage(start: Float, end: Float, read: Long) {
                if (total > 0) {
                    onProgress((start + (end - start) * (read.toFloat() / total.toFloat())).coerceIn(start, end))
                }
            }

            // 第一遍：只读边界（0%..10%）
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsOk = resolver.openInputStream(uri)?.use { input ->
                stage(0f, 0.1f, 0)
                val counting = CountingStream(input) { read -> stage(0.02f, 0.10f, read) }
                BitmapFactory.decodeStream(counting, null, bounds)
                bounds.outWidth > 0 && bounds.outHeight > 0
            } ?: false
            if (!boundsOk) return@withContext null

            // 计算采样率：inSampleSize 取 2 的幂，保证解码尺寸 <= maxDim
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }

            // 第二遍：采样解码（10%..90%）
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { input ->
                stage(0.10f, 0.90f, 0)
                val counting = CountingStream(input) { read -> stage(0.10f, 0.90f, read) }
                BitmapFactory.decodeStream(counting, null, opts)
            } ?: return@withContext null

            // EXIF 方向校正 + 旋转（90%..100%）
            onProgress(0.9f)
            val rotation = readExifRotation(resolver, uri)
            val out = if (rotation == 0) decoded else rotate(decoded, rotation)
            onProgress(1f)
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun readExifRotation(resolver: ContentResolver, uri: Uri): Int = try {
        val input = resolver.openInputStream(uri) ?: return 0
        input.use {
            val exif = ExifInterface(it)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    } catch (_: Exception) {
        0
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (out != src) src.recycle()
        return out
    }

    /** 依据 MIME 推断扩展名；无法推断时回退到 URI 路径中的扩展名 */
    private fun extensionFor(resolver: ContentResolver, uri: Uri): String {
        val mime = runCatching { resolver.getType(uri) }.getOrNull() ?: ""
        return when (mime.lowercase()) {
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            "image/bmp" -> ".bmp"
            "image/heic", "image/heif" -> ".heic"
            else -> uri.lastPathSegment
                ?.substringAfterLast('.', "")
                ?.takeIf { it.isNotBlank() && it.length <= 5 }
                ?.let { ".$it" }
                ?: ""
        }
    }

    /** 获取流的总字节数；提供方未知时返回 -1 */
    private fun streamLength(resolver: ContentResolver, uri: Uri): Long = try {
        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    } catch (_: Exception) {
        -1L
    }

    /** 包装输入流：统计已读字节并回调（用于计算进度百分比） */
    private class CountingStream(
        private val delegate: InputStream,
        private val onRead: (Long) -> Unit
    ) : FilterInputStream(delegate) {
        private var count = 0L

        override fun read(): Int =
            delegate.read().also { if (it >= 0) onRead(++count) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            delegate.read(b, off, len).also { n -> if (n > 0) { count += n; onRead(count) } }
    }
}
