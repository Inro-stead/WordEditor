package com.wordeditor.app.data

/**
 * 对齐方式（T-5）
 */
enum class AlignMode { LEFT, CENTER, RIGHT }

/**
 * 导出图片格式（O-1）
 */
enum class ExportFormat(val ext: String, val mime: String) {
    PNG("png", "image/png"),
    JPG("jpg", "image/jpeg")
}

/**
 * 文字样式（T-7 / T-8 / T-9）
 */
data class TextStyleState(
    val fontSizeSp: Float = 20f,
    val color: Long = 0xFF1A1A1A,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: AlignMode = AlignMode.LEFT
)

/**
 * 四向边距（T-6），单位：画布像素（画布 1080x1440）
 */
data class Margins(
    val top: Int = 160,
    val bottom: Int = 160,
    val left: Int = 120,
    val right: Int = 120
)

/**
 * 背景图状态（B-4 / B-5 / B-7）
 * scale 为相对「按画布等比适配(contain)」基准的倍率；rotation 为绕画布中心旋转角度；offsetX/Y 为平移量。
 */
data class BackgroundState(
    val uri: String? = null,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val lockAspect: Boolean = true
) {
    val hasImage: Boolean get() = !uri.isNullOrBlank()
}

/**
 * 完整排版文档状态
 */
data class DocState(
    val text: String = SAMPLE_TEXT,
    val style: TextStyleState = TextStyleState(),
    val margins: Margins = Margins(),
    val background: BackgroundState = BackgroundState(),
    /** T-2 Markdown 语法解析开关（关闭时按纯文本渲染，保持 P0 行为） */
    val markdownEnabled: Boolean = false,
    /** T-13 自定义字体文件路径（应用内部 filesDir/fonts/，ttf/otf） */
    val fontFile: String? = null
)

const val MAX_CHARS = 5000 // T-14 字数上限

val SAMPLE_TEXT: String = "文字排版\n\n点按下方「文字」标签开始编辑\n双指缩放 / 旋转背景图，单指拖动调整位置"
