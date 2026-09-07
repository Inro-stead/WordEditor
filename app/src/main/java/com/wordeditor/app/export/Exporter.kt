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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 导出模块（O-1 / O-5）：单张图片渲染、保存相册、系统分享。
 * 渲染路径与编辑器预览完全一致（LayoutEngine），导出即所见。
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

    /** 通过系统分享面板分享图片（O-5） */
    fun share(context: Context, bitmap: Bitmap) {
        val dir = File(context.cacheDir, "share")
        dir.mkdirs()
        val file = File(dir, fileName(ExportFormat.PNG))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = ExportFormat.PNG.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享图片")
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun fileName(format: ExportFormat): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "WordEditor_$ts.${format.ext}"
    }
}
