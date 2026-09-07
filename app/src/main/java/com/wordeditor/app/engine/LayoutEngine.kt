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
 */
object LayoutEngine {

    const val CANVAS_W = 1080
    const val CANVAS_H = 1440
    const val SP_TO_PX = 3f

    /** 编辑器预览允许的最大动态高度（超出按画布裁剪，长图导出为 P1） */
    const val MAX_PREVIEW_H = 3600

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

    fun buildLayout(doc: DocState): StaticLayout {
        val width = (CANVAS_W - doc.margins.left - doc.margins.right).coerceAtLeast(1)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doc.style.color.toInt()
            textSize = doc.style.fontSizeSp * SP_TO_PX
            typeface = Typeface.create(Typeface.DEFAULT, typefaceStyle(doc))
            isUnderlineText = doc.style.underline
        }
        return StaticLayout.Builder
            .obtain(doc.text, 0, doc.text.length, paint, width)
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

    private fun typefaceStyle(doc: DocState): Int = when {
        doc.style.bold && doc.style.italic -> Typeface.BOLD_ITALIC
        doc.style.bold -> Typeface.BOLD
        doc.style.italic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }

    fun draw(canvas: Canvas, doc: DocState, bg: Bitmap?, layout: StaticLayout) {
        drawBackground(canvas, doc, bg)
        canvas.save()
        // 文字限定在画布区域内（T-4）
        canvas.clipRect(0, 0, CANVAS_W, CANVAS_H)
        canvas.translate(doc.margins.left.toFloat(), doc.margins.top.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    fun drawBackground(canvas: Canvas, doc: DocState, bg: Bitmap?) {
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
        // 背景仅覆盖画布区域（预览超出部分为白底）
        canvas.clipRect(0, 0, CANVAS_W, CANVAS_H)
        canvas.drawBitmap(bg, matrix, paint)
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
