package com.wordeditor.app.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wordeditor.app.data.AlignMode
import com.wordeditor.app.data.BackgroundState
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.ExportFormat
import com.wordeditor.app.data.Margins
import com.wordeditor.app.data.MAX_CHARS
import com.wordeditor.app.data.SettingsRepository
import com.wordeditor.app.data.TextStyleState
import com.wordeditor.app.engine.BitmapDecoder
import com.wordeditor.app.engine.FontManager
import com.wordeditor.app.engine.LayoutEngine
import com.wordeditor.app.export.Exporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepository(app)

    private val _doc = MutableStateFlow(DocState())
    val doc: StateFlow<DocState> = _doc.asStateFlow()

    /** 解码后的背景位图（预览与导出共用，最大 2048px） */
    var bgBitmap by mutableStateOf<Bitmap?>(null)
        private set

    // ---------- 背景图导入状态（进度条 / 错误反馈） ----------

    /** 是否正在导入（复制 + 解码）背景图 */
    var bgLoading by mutableStateOf(false)
        private set

    /** 导入总进度 0..1（复制阶段 0..70%，解码阶段 70..100%） */
    var bgProgress by mutableFloatStateOf(0f)
        private set

    /** 当前阶段文案（"正在复制图片…" / "正在解码图片…"） */
    var bgStage by mutableStateOf("")
        private set

    /** 导入失败原因；无错误时为 null */
    var bgError by mutableStateOf<String?>(null)
        private set

    /** 统一管理背景解码/导入任务：新任务启动前取消旧任务，避免并发竞态 */
    private var bgJob: Job? = null

    /** 已提交/已解码的背景 URI，用于避免 DataStore 自动保存回流时重复解码 */
    private var lastDecodedUri: String? = null

    init {
        // 启动时仅读取一次持久化状态（B-7），随后再开启 400ms 防抖自动保存，
        // 避免 DataStore 回流覆盖正在编辑的内容或冷启动时用默认值覆盖旧数据
        viewModelScope.launch {
            val loaded = repo.docState.first()
            _doc.value = loaded
            if (loaded.background.uri != lastDecodedUri) {
                lastDecodedUri = loaded.background.uri
                decodeBackground(loaded.background.uri)
            }
            _doc.drop(1).collectLatest { doc ->
                delay(400)
                repo.save(doc)
            }
        }
    }

    // ---------- 文字（T-1 粘贴由 UI 层处理，T-14 字数限制） ----------

    fun updateText(text: String) {
        _doc.update { it.copy(text = text.take(MAX_CHARS)) }
    }

    // ---------- Markdown（T-2） ----------

    fun setMarkdownEnabled(enabled: Boolean) {
        _doc.update { it.copy(markdownEnabled = enabled) }
    }

    // ---------- 自定义字体（T-13） ----------

    /** 是否正在导入字体 */
    var fontLoading by mutableStateOf(false)
        private set

    /** 字体导入失败原因；无错误时为 null */
    var fontError by mutableStateOf<String?>(null)
        private set

    /** 导入字体：复制到内部存储 + 校验 + 提交路径；失败通过 [fontError] 提示 */
    fun importFont(uri: Uri?) {
        if (uri == null) return
        fontError = null
        val app = getApplication<Application>()
        viewModelScope.launch {
            fontLoading = true
            val result = FontManager.importFont(app, uri)
            fontLoading = false
            result.onSuccess { file ->
                val old = _doc.value.fontFile
                if (old != null && old != file.absolutePath) {
                    FontManager.removeFontFile(app, old)
                }
                _doc.update { it.copy(fontFile = file.absolutePath) }
            }.onFailure { e ->
                fontError = e.message ?: "字体导入失败"
            }
        }
    }

    /** 移除自定义字体（删除内部文件 + 清缓存） */
    fun removeFont() {
        val app = getApplication<Application>()
        val old = _doc.value.fontFile
        _doc.update { it.copy(fontFile = null) }
        FontManager.removeFontFile(app, old)
        fontError = null
    }

    // ---------- 样式（T-5 / T-7 / T-8 / T-9） ----------

    fun updateStyle(transform: (TextStyleState) -> TextStyleState) {
        _doc.update { it.copy(style = transform(it.style)) }
    }

    fun setFontSize(sp: Float) = updateStyle { it.copy(fontSizeSp = sp) }

    fun setAlign(align: AlignMode) = updateStyle { it.copy(align = align) }

    fun setColor(color: Long) = updateStyle { it.copy(color = color) }

    fun setBold(v: Boolean) = updateStyle { it.copy(bold = v) }

    fun setItalic(v: Boolean) = updateStyle { it.copy(italic = v) }

    fun setUnderline(v: Boolean) = updateStyle { it.copy(underline = v) }

    // ---------- 边距（T-6） ----------

    fun updateMargins(transform: (Margins) -> Margins) {
        _doc.update { it.copy(margins = transform(it.margins)) }
    }

    // ---------- 背景图（B-1 / B-2 / B-4 / B-5 / B-7） ----------

    /**
     * 导入背景图（B-1 相册选取 / B-2 文件导入）。
     *
     * 流程：复制所选图片到应用内部存储（解决 URI 授权过期导致重启后无法加载）
     * → 解码 → 提交内部文件 URI 并重置变换。全程通过 [bgProgress] / [bgStage]
     * 反馈进度，失败通过 [bgError] 提示；新导入会自动取消上一次导入。
     */
    fun importBackground(uri: Uri?) {
        if (uri == null) return
        bgJob?.cancel()
        bgError = null
        val app = getApplication<Application>()
        bgJob = viewModelScope.launch {
            bgLoading = true
            bgProgress = 0f
            var newFile: File? = null
            try {
                // 阶段 1：复制到内部存储（0%..70%）
                bgStage = "正在复制图片…"
                newFile = BitmapDecoder.copyToInternal(app, uri) { p ->
                    bgProgress = p * 0.7f
                } ?: error("无法读取所选图片")

                // 阶段 2：解码（70%..100%）
                bgStage = "正在解码图片…"
                val bmp = BitmapDecoder.decode(app, Uri.fromFile(newFile), onProgress = { p ->
                    bgProgress = 0.7f + p * 0.3f
                })
                if (bmp == null) {
                    newFile.delete()
                    error("图片格式不支持或文件损坏")
                }
                if (!isActive) return@launch

                // 成功：提交内部文件 URI（授权永不过期），重置变换参数
                val newUri = Uri.fromFile(newFile).toString()
                val oldUri = _doc.value.background.uri
                lastDecodedUri = newUri
                _doc.update {
                    it.copy(
                        background = it.background.copy(
                            uri = newUri, scale = 1f, rotation = 0f, offsetX = 0f, offsetY = 0f
                        )
                    )
                }
                bgBitmap = bmp
                reClamp()
                deleteStoredImage(oldUri) // 清理上一张背景文件（仅限本应用 images/ 目录）
                bgLoading = false
                bgProgress = 1f
                bgStage = ""
            } catch (e: CancellationException) {
                newFile?.delete()
                throw e
            } catch (e: Exception) {
                bgLoading = false
                bgProgress = 0f
                bgStage = ""
                bgError = "图片导入失败：${e.message ?: "未知错误"}"
            }
        }
    }

    fun removeBackground() {
        bgJob?.cancel()
        bgError = null
        bgLoading = false
        bgProgress = 0f
        bgStage = ""
        val oldUri = _doc.value.background.uri
        _doc.update { it.copy(background = it.background.copy(uri = null)) }
        deleteStoredImage(oldUri)
        bgBitmap = null
        lastDecodedUri = null
    }

    fun toggleLockAspect() {
        _doc.update { it.copy(background = it.background.copy(lockAspect = !it.background.lockAspect)) }
        reClamp()
    }

    fun resetBackgroundTransform() {
        _doc.update { it.copy(background = it.background.copy(scale = 1f, rotation = 0f, offsetX = 0f, offsetY = 0f)) }
        reClamp()
    }

    /**
     * 画布上的背景变换手势（zoom 为倍率、rotDeg 为角度、panCanvas 为画布像素平移量）。
     * 手势增量由 UI 层从屏幕坐标换算为画布坐标后传入。
     */
    fun onBackgroundGesture(zoom: Float, rotDeg: Float, panCanvasX: Float, panCanvasY: Float) {
        _doc.update { d ->
            val bg = d.background
            val nb = bg.copy(
                scale = (bg.scale * zoom).coerceIn(0.2f, 8f),
                rotation = (bg.rotation + rotDeg) % 360f,
                offsetX = bg.offsetX + panCanvasX,
                offsetY = bg.offsetY + panCanvasY
            )
            d.copy(background = if (nb.lockAspect) clamp(nb) else nb)
        }
    }

    /** 应用启动时加载持久化的背景（本地内部文件，解码快）；失败则清除失效引用（自动修复旧版遗留 URI） */
    private fun decodeBackground(uri: String?) {
        if (uri.isNullOrBlank()) {
            bgBitmap = null
            return
        }
        bgJob?.cancel()
        bgJob = viewModelScope.launch {
            val app = getApplication<Application>()
            val bmp = runCatching { Uri.parse(uri) }.getOrNull()
                ?.let { BitmapDecoder.decode(app, it) }
            if (!isActive) return@launch
            bgBitmap = bmp
            reClamp()
            // 旧版本遗留的失效 URI（授权过期 / 文件被删）：解码失败则清除引用，避免一直显示空白背景
            if (bmp == null && _doc.value.background.uri == uri) {
                _doc.update { it.copy(background = it.background.copy(uri = null)) }
                lastDecodedUri = null
                deleteStoredImage(uri)
            }
        }
    }

    /** 锁定比例模式下，根据图片实际尺寸重新约束变换（防止白边） */
    private fun reClamp() {
        val bmp = bgBitmap ?: return
        _doc.update { d ->
            val bg = d.background
            if (bg.lockAspect) d.copy(background = LayoutEngine.clampTransform(bg, bmp.width, bmp.height)) else d
        }
    }

    private fun clamp(bg: BackgroundState): BackgroundState {
        val bmp = bgBitmap ?: return bg
        return LayoutEngine.clampTransform(bg, bmp.width, bmp.height)
    }

    /** 仅删除本应用内部 images/ 目录下的背景文件（绝不影响用户相册等外部文件） */
    private fun deleteStoredImage(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        runCatching {
            val u = Uri.parse(uriString)
            if (u.scheme != "file") return@runCatching
            val file = File(u.path ?: return@runCatching)
            val imagesDir = File(getApplication<Application>().filesDir, "images")
            if (file.parentFile?.absolutePath == imagesDir.absolutePath) {
                file.delete()
            }
        }
    }

    // ---------- 导出（O-1 / O-2 / O-4 / O-5） ----------

    /** 是否正在导出（单图或长图） */
    var exporting by mutableStateOf(false)
        private set

    /** 导出进度 0..1（长图分块渲染时按块更新；单图无中间进度） */
    var exportProgress by mutableFloatStateOf(0f)
        private set

    /** 导出阶段文案（"正在渲染长图…" 等） */
    var exportStage by mutableStateOf("")
        private set

    private var exportJob: Job? = null

    /**
     * 保存到相册（O-5）：单图（PNG/JPG，O-1）或长图（PNG，O-2，带进度 O-4）。
     * @param onResult 主线程结果回调：true 成功 / false 失败
     */
    fun exportToGallery(context: Context, format: ExportFormat, long: Boolean, onResult: (Boolean) -> Unit) {
        if (exporting) return
        exportJob = viewModelScope.launch {
            exporting = true
            exportProgress = 0f
            try {
                val ok = if (long) {
                    exportStage = "正在渲染长图…"
                    val uri = Exporter.saveLongPngToGallery(context, doc.value, bgBitmap) { p -> exportProgress = p }
                    exportStage = ""
                    uri != null
                } else {
                    exportStage = "正在导出…"
                    val bitmap = withContext(Dispatchers.Default) { Exporter.render(doc.value, bgBitmap) }
                    exportStage = ""
                    Exporter.saveToGallery(context, bitmap, format) != null
                }
                onResult(ok)
            } catch (e: Exception) {
                onResult(false)
            } finally {
                exporting = false
                exportStage = ""
            }
        }
    }

    /**
     * 系统分享（O-5）：单图或长图。
     * @param onResult 主线程结果回调：true 已调起分享 / false 失败
     */
    fun exportShare(context: Context, format: ExportFormat, long: Boolean, onResult: (Boolean) -> Unit = {}) {
        if (exporting) return
        exportJob = viewModelScope.launch {
            exporting = true
            exportProgress = 0f
            try {
                if (long) {
                    exportStage = "正在渲染长图…"
                    val ok = Exporter.shareLongPng(context, doc.value, bgBitmap) { p -> exportProgress = p }
                    exportStage = ""
                    onResult(ok)
                } else {
                    exportStage = "正在导出…"
                    val bitmap = withContext(Dispatchers.Default) { Exporter.render(doc.value, bgBitmap) }
                    exportStage = ""
                    Exporter.share(context, bitmap, format)
                    onResult(true)
                }
            } catch (e: Exception) {
                onResult(false)
            } finally {
                exporting = false
                exportStage = ""
            }
        }
    }
}
