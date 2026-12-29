package com.wordeditor.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.ExportFormat
import com.wordeditor.app.engine.LayoutEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 导出模块（O-1 / O-2 / O-4 / O-5）：
 * 单张图片渲染、长图渲染（分块 + PNG 拼接）、保存相册、系统分享。
 * 渲染路径与编辑器预览完全一致（LayoutEngine），导出即所见。
 *
 * O-2 长图：文字内容全部渲染到一张 PNG（宽度 1080，高度按内容），
 * 分块渲染控制峰值内存，块完成时回调进度（O-4）。
 */
object Exporter {

    /** 渲染画布为单张位图（O-1，固定 1080x1440） */
    fun render(doc: DocState, bg: Bitmap?): Bitmap =
        LayoutEngine.render(doc, bg, dynamicHeight = false).bitmap

    /** 保存到系统相册（O-5），返回 MediaStore Uri */
    suspend fun saveToGallery(context: Context, bitmap: Bitmap, format: ExportFormat): Uri? =
        withContext(Dispatchers.IO) {
            runCatching {
                val name = fileName(format)
                val resolver = context.contentResolver
                val values = android.content.ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mime)
                    if (Build.VERSION.SDK_INT >= 29) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/WordEditor")
                    } else {
                        // API 26-28：通过 DATA 路径写入（需要 WRITE_EXTERNAL_STORAGE，见 Manifest）
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "WordEditor")
                        dir.mkdirs()
                        put(MediaStore.Images.Media.DATA, File(dir, name).absolutePath)
                    }
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                val ok = resolver.openOutputStream(uri)?.use { os ->
                    bitmap.compress(
                        if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                        95,
                        os
                    )
                } ?: false
                if (!ok) {
                    resolver.delete(uri, null, null)
                    return@runCatching null
                }
                uri
            }.getOrNull()
        }

    /**
     * 渲染长图 PNG（O-2 / O-4）：分块渲染 → 逐块编码 PNG → [PngJoiner] 拼接为单张长图。
     * @param onProgress 0..1，每完成一块回调一次（后台线程）
     */
    suspend fun renderLongPng(
        doc: DocState,
        bg: Bitmap?,
        onProgress: (Float) -> Unit = {}
    ): ByteArray = withContext(Dispatchers.Default) {
        val layout = LayoutEngine.buildLayout(doc)
        val totalH = maxOf(LayoutEngine.CANVAS_H, LayoutEngine.totalTextHeight(doc, layout))
        val tiles = ArrayList<ByteArray>()
        var y = 0
        while (y < totalH) {
            val h = minOf(LayoutEngine.LONG_TILE_H, totalH - y)
            val tile = LayoutEngine.renderTile(doc, bg, layout, y, h)
            val bytes = ByteArrayOutputStream().use { bos ->
                tile.compress(Bitmap.CompressFormat.PNG, 100, bos)
                bos.toByteArray()
            }
            tile.recycle()
            tiles.add(bytes)
            y += h
            onProgress(y.toFloat() / totalH)
        }
        ByteArrayOutputStream().use { bos ->
            PngJoiner.join(tiles, bos)
            bos.toByteArray()
        }
    }

    /** 长图保存到系统相册（Pictures/WordEditor），返回 MediaStore Uri */
    suspend fun saveLongPngToGallery(
        context: Context,
        doc: DocState,
        bg: Bitmap?,
        onProgress: (Float) -> Unit = {}
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val png = renderLongPng(doc, bg, onProgress)
            val name = longFileName()
            val resolver = context.contentResolver
            val values = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= 29) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/WordEditor")
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "WordEditor")
                    dir.mkdirs()
                    put(MediaStore.Images.Media.DATA, File(dir, name).absolutePath)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null
            val ok = resolver.openOutputStream(uri)?.use { os ->
                os.write(png)
                true
            } ?: false
            if (!ok) {
                resolver.delete(uri, null, null)
                return@runCatching null
            }
            uri
        }.getOrNull()
    }

    /** 长图系统分享（写入 cache 供 FileProvider 暴露） */
    suspend fun shareLongPng(
        context: Context,
        doc: DocState,
        bg: Bitmap?,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val png = renderLongPng(doc, bg, onProgress)
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, "WordEditor_long.png")
            file.writeBytes(png)

            val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "分享长图")
            if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            true
        }.getOrElse { false }
    }

    /** 通过系统分享面板分享图片（O-5） */
    suspend fun share(context: Context, bitmap: Bitmap, format: ExportFormat = ExportFormat.PNG) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val target = File(dir, "WordEditor_share.${format.ext}")
            target.outputStream().use {
                bitmap.compress(
                    if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                    95,
                    it
                )
            }
            target
        }

        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享图片")
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) {
            context.startActivity(chooser)
        }
    }

    private fun fileName(format: ExportFormat): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "WordEditor_$ts.${format.ext}"
    }

    private fun longFileName(): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "WordEditor_long_$ts.png"
    }
}
