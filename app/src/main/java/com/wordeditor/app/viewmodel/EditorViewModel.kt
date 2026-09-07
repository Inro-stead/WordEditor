package com.wordeditor.app.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wordeditor.app.data.AlignMode
import com.wordeditor.app.data.BackgroundState
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.Margins
import com.wordeditor.app.data.MAX_CHARS
import com.wordeditor.app.data.SettingsRepository
import com.wordeditor.app.data.TextStyleState
import com.wordeditor.app.engine.BitmapDecoder
import com.wordeditor.app.engine.LayoutEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepository(app)

    private val _doc = MutableStateFlow(DocState())
    val doc: StateFlow<DocState> = _doc.asStateFlow()

    /** 解码后的背景位图（预览与导出共用，最大 2048px） */
    var bgBitmap by mutableStateOf<Bitmap?>(null)
        private set

    init {
        // 加载持久化状态（B-7）
        viewModelScope.launch {
            repo.docState.collect { loaded ->
                _doc.value = loaded
                decodeBackground(loaded.background.uri)
            }
        }
        // 自动保存：400ms 防抖
        viewModelScope.launch {
            _doc.collectLatest { doc ->
                delay(400)
                repo.save(doc)
            }
        }
    }

    // ---------- 文字（T-1 粘贴由 UI 层处理，T-14 字数限制） ----------

    fun updateText(text: String) {
        _doc.update { it.copy(text = text.take(MAX_CHARS)) }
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

    fun setBackgroundUri(uri: Uri?) {
        val s = uri?.toString()
        // 换图时重置变换参数
        _doc.update {
            it.copy(background = it.background.copy(uri = s, scale = 1f, rotation = 0f, offsetX = 0f, offsetY = 0f))
        }
        decodeBackground(s)
    }

    fun removeBackground() {
        _doc.update { it.copy(background = it.background.copy(uri = null)) }
        bgBitmap = null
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

    private fun decodeBackground(uri: String?) {
        if (uri.isNullOrBlank()) {
            bgBitmap = null
            return
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val bmp = runCatching { Uri.parse(uri) }.getOrNull()?.let { BitmapDecoder.decode(app, it) }
            bgBitmap = bmp
            reClamp()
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
}
