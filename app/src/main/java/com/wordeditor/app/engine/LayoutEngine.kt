package com.wordeditor.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.wordeditor.app.data.AlignMode
import com.wordeditor.app.data.BackgroundState
import com.wordeditor.app.data.DocState

/**
 * 排版引擎：把「背景图变换 + 文字富文本」渲染到离屏 Bitmap。
 * 编辑器预览与导出共用同一渲染路径，保证所见即所得。
 *
 * 画布规格：1080 x 1440（3:4 竖版，1x 导出分辨率）
 * 字号换算：canvas 按密度 3x 定义，1sp = 3 canvas px。
 *
 * P1 扩展：
 * - T-2 Markdown：文字渲染源为 CharSequence（Markdown 开关时经 MarkdownParser 转为 Spanned 富文本）
 * - T-13 自定义字体：TextPaint 优先使用 FontManager 加载的内部字体
 * - O-2 长图导出：[renderTile] 分块渲染（峰值内存可控），背景仅在画布区显示，延伸区域白底承接文字
 */
object LayoutEngine {

    const val CANVAS_W = 1080
    const val CANVAS_H = 1440
    const val SP_TO_PX = 3f

    /** 编辑器预览允许的最大动态高度（超出按画布裁剪，长图导出为 P1） */
    const val MAX_PREVIEW_H = 3600

    /** 长图分块渲染的单块最大高度（峰值内存 ≈1080×4096×4 ≈ 18MB） */
    const val LONG_TILE_H = 4096

    data class RenderResult(val bitmap: Bitmap, val textHeight: Int)

    /**
     * @param dynamicHeight true 时预览高度随文字内容增高（供编辑器滚动查看溢出内容）；
     *                      false 时固定为画布高度（单图导出，O-1）。
     */
    fun render(doc: DocState, bg: Bitmap?, dynamicHeight: Boolean = false): RenderResult {
        val layout = buildLayout(doc)
        val textH = layout.height
        val h = if (dynamicHeight) {
            val needed = doc.margins.top + textH + doc.margins.bottom
            needed.coerceIn(CANVAS_H, MAX_PREVIEW_H)
        } else {
            CANVAS_H
        }
        val bitmap = Bitmap.createBitmap(CANVAS_W, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        draw(canvas, doc, bg, layout)
        return RenderResult(bitmap, textH)
    }

    /**
     * 构建文字布局。
     * - Markdown 开关开启时，文本经 [MarkdownParser] 解析为 Spanned 富文本（标题/粗斜体/列表/引用/代码块/链接）
     * - 自定义字体开启时（[DocState.fontFile]），TextPaint 使用 [FontManager] 加载的字体
     */
    fun buildLayout(doc: DocState): StaticLayout {
        val width = (CANVAS_W - doc.margins.left - doc.margins.right).coerceAtLeast(1)
        val text: CharSequence = if (doc.markdownEnabled) {
            MarkdownParser.parse(doc.text, doc.style.fontSizeSp * SP_TO_PX)
        } else {
            doc.text
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doc.style.color.toInt()
            textSize = doc.style.fontSizeSp * SP_TO_PX
            typeface = typefaceFor(doc)
            isUnderlineText = doc.style.underline
        }
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(
                when (doc.style.align) {
                    AlignMode.LEFT -> Layout.Alignment.ALIGN_NORMAL
                    AlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
                    AlignMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                }
            )
            .setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
    }

    private fun typefaceFor(doc: DocState): Typeface {
        val custom = FontManager.typefaceFor(doc.fontFile)
        val style = when {
            doc.style.bold && doc.style.italic -> Typeface.BOLD_ITALIC
            doc.style.bold -> Typeface.BOLD
            doc.style.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return if (custom != null) Typeface.create(custom, style) else Typeface.create(Typeface.DEFAULT, style)
    }

    fun draw(canvas: Canvas, doc: DocState, bg: Bitmap?, layout: StaticLayout) {
        drawBackgroundRegion(canvas, doc, bg, 0, CANVAS_H)
        canvas.save()
        // 单图导出时 canvas.height == CANVAS_H；动态预览时随内容延伸，允许滚动查看溢出文字
        canvas.clipRect(0, 0, CANVAS_W, canvas.height)
        canvas.translate(doc.margins.left.toFloat(), doc.margins.top.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    /** 长图总高度：文字内容全部渲染（至少一屏） */
    fun totalTextHeight(doc: DocState, layout: StaticLayout): Int =
        doc.margins.top + layout.height + doc.margins.bottom

    /**
     * 分块渲染长图（O-2）：渲染 yOffset 起的 height 像素区域。
     * 背景仅在画布区（0..CANVAS_H）内绘制；延伸区域为白底，承接超出画布的文字。
     * 单块 Bitmap 峰值内存 ≈ CANVAS_W × LONG_TILE_H × 4。
     */
    fun renderTile(doc: DocState, bg: Bitmap?, layout: StaticLayout, yOffset: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(CANVAS_W, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawBackgroundRegion(canvas, doc, bg, yOffset, height)
        canvas.save()
        canvas.clipRect(0f, 0f, CANVAS_W.toFloat(), height.toFloat())
        canvas.translate(0f, -yOffset.toFloat())
        canvas.translate(doc.margins.left.toFloat(), doc.margins.top.toFloat())
        layout.draw(canvas)
        canvas.restore()
        return bitmap
    }

    /** 背景绘制（设备空间）：白底铺满整块，背景图仅绘制在「块区域 ∩ 第一屏」内 */
    private fun drawBackgroundRegion(canvas: Canvas, doc: DocState, bg: Bitmap?, yOffset: Int, height: Int) {
        canvas.drawColor(Color.WHITE)
        if (bg == null) return
        val bs = doc.background
        val s0 = minOf(CANVAS_W / bg.width.toFloat(), CANVAS_H / bg.height.toFloat())
        val baseW = bg.width * s0
        val baseH = bg.height * s0
        val cx = CANVAS_W / 2f
        val cy = CANVAS_H / 2f

        val matrix = Matrix()
        matrix.postTranslate((CANVAS_W - baseW) / 2f, (CANVAS_H - baseH) / 2f)
        matrix.postScale(bs.scale, bs.scale, cx, cy)
        matrix.postRotate(bs.rotation, cx, cy)
        matrix.postTranslate(bs.offsetX, bs.offsetY)

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.save()
        val clipTop = maxOf(0, yOffset)
        val clipBottom = minOf(CANVAS_H, yOffset + height)
        if (clipBottom > clipTop) {
            canvas.clipRect(0f, clipTop.toFloat(), CANVAS_W.toFloat(), clipBottom.toFloat())
            canvas.drawBitmap(bg, matrix, paint)
        }
        canvas.restore()
    }

    /**
     * 锁定比例模式下的变换约束：图片始终等比缩放且铺满画布（无白边）。
     * @param imgW/imgH 解码后的位图尺寸（已按画布比例适配基准）
     */
    fun clampTransform(bs: BackgroundState, imgW: Int, imgH: Int): BackgroundState {
        if (imgW <= 0 || imgH <= 0) return bs
        val s0 = minOf(CANVAS_W / imgW.toFloat(), CANVAS_H / imgH.toFloat())
        val coverS0 = maxOf(CANVAS_W / imgW.toFloat(), CANVAS_H / imgH.toFloat())
        val minScale = coverS0 / s0 // 铺满画布所需的最小相对倍率
        val s = maxOf(bs.scale, minScale)
        val hw = imgW * s0 * s / 2f
        val hh = imgH * s0 * s / 2f
        val maxOx = (hw - CANVAS_W / 2f).coerceAtLeast(0f)
        val maxOy = (hh - CANVAS_H / 2f).coerceAtLeast(0f)
        return bs.copy(
            scale = s,
            offsetX = bs.offsetX.coerceIn(-maxOx, maxOx),
            offsetY = bs.offsetY.coerceIn(-maxOy, maxOy)
        )
    }

    /** 文字内容是否超出画布可用高度（用于编辑器提示） */
    fun overflowsCanvas(doc: DocState, textHeight: Int): Boolean =
        doc.margins.top + textHeight + doc.margins.bottom > CANVAS_H
}
