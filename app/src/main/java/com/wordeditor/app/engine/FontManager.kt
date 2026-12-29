package com.wordeditor.app.engine

import android.content.ContentResolver
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * 自定义字体管理（T-13）。
 *
 * - [importFont]：SAF 选取 ttf / otf → 复制到应用内部存储 `filesDir/fonts/`（解决 URI 授权过期问题），
 *   文件头校验 + `Typeface.createFromFile` 验证，失败返回带原因的 Result。
 * - [typefaceFor]：按路径加载并 LRU 缓存（纯 JVM 实现，可单测），供 LayoutEngine 渲染使用。
 * - [isValidFontHeader]：纯函数文件头校验（可 JVM 单测）。
 */
object FontManager {

    // 纯 JVM LRU（accessOrder=true），避免 android.util.LruCache 依赖导致 JVM 单测无法加载
    private val cache = object : LinkedHashMap<String, Typeface?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Typeface?>?): Boolean = size > 8
    }

    /** 按内部文件路径加载字体（带缓存）；路径为空或加载失败返回 null（回落默认字体） */
    fun typefaceFor(filePath: String?): Typeface? {
        if (filePath.isNullOrBlank()) return null
        synchronized(cache) {
            cache[filePath]?.let { return it }
        }
        val tf = runCatching { Typeface.createFromFile(filePath) }.getOrNull() ?: return null
        synchronized(cache) {
            cache[filePath] = tf
        }
        return tf
    }

    /**
     * 导入字体：复制到内部存储并校验。
     * @return 成功返回目标文件；失败返回包含错误信息的 [Result.failure]
     */
    suspend fun importFont(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val dir = File(context.filesDir, "fonts").apply { mkdirs() }
            val target = File(dir, "font_${System.currentTimeMillis()}${extensionFor(resolver, uri)}")

            val input = resolver.openInputStream(uri) ?: error("无法读取所选文件")
            input.use { ins ->
                FileOutputStream(target).use { out -> ins.copyTo(out) }
            }

            // 文件头校验（ttf / otf / ttc）
            val header = ByteArray(4)
            val read = FileInputStream(target).use { it.read(header) }
            if (read < 4 || !isValidFontHeader(header)) {
                target.delete()
                error("不是有效的字体文件（仅支持 ttf / otf）")
            }

            // 最终验证 Typeface 可加载
            val tf = runCatching { Typeface.createFromFile(target) }.getOrNull()
            if (tf == null) {
                target.delete()
                error("字体加载失败，请更换文件重试")
            }
            synchronized(cache) {
                cache[target.absolutePath] = tf
            }
            target
        }
    }

    /** 移除自定义字体（删除内部文件 + 清缓存） */
    fun removeFontFile(context: Context, filePath: String?) {
        if (filePath.isNullOrBlank()) return
        synchronized(cache) {
            cache.remove(filePath)
        }
        runCatching {
            val file = File(filePath)
            val fontsDir = File(context.filesDir, "fonts")
            if (file.parentFile?.absolutePath == fontsDir.absolutePath) file.delete()
        }
    }

    /** 字体文件头校验：TTF(0x00010000 / true) / OTF(OTTO) / TTC(ttcf) */
    fun isValidFontHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        return (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||   // 0x00010000 TTF
            (b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F) ||      // OTTO
            (b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65) ||      // true
            (b0 == 0x74 && b1 == 0x74 && b2 == 0x63 && b3 == 0x66)         // ttcf
    }

    private fun extensionFor(resolver: ContentResolver, uri: Uri): String {
        val mime = runCatching { resolver.getType(uri) }.getOrNull() ?: ""
        return when (mime.lowercase()) {
            "font/ttf", "application/x-font-ttf", "application/font-sfnt" -> ".ttf"
            "font/otf", "application/vnd.ms-opentype", "application/x-font-opentype" -> ".otf"
            else -> uri.lastPathSegment
                ?.substringAfterLast('.', "")
                ?.takeIf { it.isNotBlank() && it.length <= 5 && (it.equals("ttf", true) || it.equals("otf", true)) }
                ?.let { ".${it.lowercase()}" }
                ?: ".ttf"
        }
    }
}
