package com.wordeditor.app.engine

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Document
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser
import kotlin.math.roundToInt

/**
 * Markdown 解析（T-2）。
 *
 * 两层结构：
 * - [parseToSegments]：commonmark AST → 平台无关的 [Segment] 列表（样式描述，可 JVM 单测）
 * - [parse]：Segment → Android `Spanned`（StyleSpan / AbsoluteSizeSpan / LeadingMarginSpan 等），
 *   由 StaticLayout 原生渲染（预览与导出共用）。
 *
 * 支持：标题（#）、粗体、斜体、行内代码、代码块、无序/有序列表、引用、链接（仅视觉渲染）、分割线。
 */
enum class MdStyle { BOLD, ITALIC, UNDERLINE }

/** 渲染片段：文本 + 样式描述（平台无关） */
data class Segment(
    val text: String,
    val styles: Set<MdStyle> = emptySet(),
    /** 标题字号覆盖（px）；null 时使用正文基准字号 */
    val fontSizePx: Float? = null,
    /** 段落悬挂缩进（px），用于列表 / 引用 / 代码块 */
    val marginStart: Int = 0,
    /** 等宽字体（代码） */
    val mono: Boolean = false,
    /** 引用块（灰显） */
    val quote: Boolean = false,
    /** 链接（蓝色 + 下划线，仅视觉，不可点击） */
    val link: Boolean = false
)

object MarkdownParser {

    private val parser: Parser = Parser.builder().build()

    private const val CODE_INDENT = 48
    private const val QUOTE_INDENT = 36
    private const val LIST_INDENT = 48
    private const val BULLET = "•  "
    private const val THEMATIC_LINE = "——————————"

    private val CODE_COLOR = 0xFF334155.toInt()
    private val QUOTE_COLOR = 0xFF6B7280.toInt()
    private val LINK_COLOR = 0xFF2563EB.toInt()

    /** H1..H6 相对正文基准字号的倍率 */
    private val HEADING_SCALE = floatArrayOf(1.8f, 1.6f, 1.4f, 1.25f, 1.12f, 1.0f)

    /**
     * 解析 markdown 为可渲染富文本（Android `Spanned`）。
     * @param baseSizePx 正文基准字号（画布像素），标题按倍率放大
     * 解析失败时回退为纯文本。
     */
    fun parse(markdown: String, baseSizePx: Float): CharSequence {
        val segments = parseToSegments(markdown, baseSizePx)
        val sb = SpannableStringBuilder()
        var marginStart = -1
        var marginVal = 0
        for (seg in segments) {
            if (marginStart < 0 && seg.marginStart > 0) {
                marginStart = sb.length
                marginVal = seg.marginStart
            }
            val start = sb.length
            sb.append(seg.text)
            if (start < sb.length) {
                seg.fontSizePx?.let {
                    sb.setSpan(AbsoluteSizeSpan(it.roundToInt()), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (MdStyle.BOLD in seg.styles) {
                    sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (MdStyle.ITALIC in seg.styles) {
                    sb.setSpan(StyleSpan(Typeface.ITALIC), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (MdStyle.UNDERLINE in seg.styles) {
                    sb.setSpan(UnderlineSpan(), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (seg.mono) {
                    sb.setSpan(TypefaceSpan("monospace"), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(ForegroundColorSpan(CODE_COLOR), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (seg.quote) {
                    sb.setSpan(ForegroundColorSpan(QUOTE_COLOR), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (seg.link) {
                    sb.setSpan(ForegroundColorSpan(LINK_COLOR), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(UnderlineSpan(), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            // 段落结束（含换行符）：应用悬挂缩进 span
            if (seg.text.endsWith("\n") && marginStart >= 0) {
                sb.setSpan(
                    LeadingMarginSpan.Standard(marginVal), marginStart, sb.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                marginStart = -1
            }
        }
        // 最后一个段落没有换行符结尾
        if (marginStart >= 0) {
            sb.setSpan(LeadingMarginSpan.Standard(marginVal), marginStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    /** 平台无关解析结果（JVM 单测用）；解析失败回退纯文本 */
    fun parseToSegments(markdown: String, baseSizePx: Float): List<Segment> {
        val out = ArrayList<Segment>()
        try {
            val doc = parser.parse(markdown)
            walk(doc, out, Ctx(baseSizePx, emptySet(), 0, false, false, null))
        } catch (e: Exception) {
            out.add(Segment(markdown))
        }
        return trim(out)
    }

    private data class Ctx(
        val baseSizePx: Float,
        val styles: Set<MdStyle>,
        val indent: Int,
        val quote: Boolean,
        val link: Boolean,
        val listPrefix: String?,
        val fontSizePx: Float? = null
    )

    private fun walk(node: Node, out: MutableList<Segment>, ctx: Ctx) {
        when (node) {
            is Document -> node.childrenForEach { walk(it, out, ctx) }

            is Paragraph -> {
                // 列表首段已由前缀（•  / 1. ）开始当前行，不再强制换行
                if (ctx.listPrefix == null) ensureBreak(out)
                val c = ctx.copy(listPrefix = null)
                node.childrenForEach { walk(it, out, c) }
                ensureBreak(out)
            }

            is Heading -> {
                ensureBreak(out)
                val size = ctx.baseSizePx * HEADING_SCALE.getOrElse(node.level - 1) { 1.4f }
                val c = ctx.copy(
                    styles = ctx.styles + MdStyle.BOLD,
                    listPrefix = null,
                    fontSizePx = size
                )
                node.childrenForEach { walk(it, out, c) }
                ensureBreak(out)
            }

            is OrderedList -> {
                ensureBreak(out)
                var index = node.markerStartNumber ?: 1
                var item = node.firstChild
                while (item != null) {
                    ensureBreak(out)
                    val prefix = "$index. "
                    // 前缀：使用父级缩进
                    out.add(Segment(prefix, ctx.styles, ctx.fontSizePx, ctx.indent, false, ctx.quote, ctx.link))
                    // 列表项内容：额外缩进一级
                    val itemCtx = ctx.copy(indent = ctx.indent + LIST_INDENT, listPrefix = prefix)
                    walk(item, out, itemCtx)
                    index++
                    item = item.next
                }
                ensureBreak(out)
            }

            is BulletList -> {
                ensureBreak(out)
                var item = node.firstChild
                while (item != null) {
                    ensureBreak(out)
                    out.add(Segment(BULLET, ctx.styles, ctx.fontSizePx, ctx.indent, false, ctx.quote, ctx.link))
                    val itemCtx = ctx.copy(indent = ctx.indent + LIST_INDENT, listPrefix = BULLET)
                    walk(item, out, itemCtx)
                    item = item.next
                }
                ensureBreak(out)
            }

            is ListItem -> {
                // 前缀已由父列表输出（当前行已开始），内容直接继续（保留 listPrefix 供首段判断）
                node.childrenForEach { walk(it, out, ctx) }
                ensureBreak(out)
            }

            is BlockQuote -> {
                ensureBreak(out)
                val c = ctx.copy(quote = true, indent = ctx.indent + QUOTE_INDENT)
                node.childrenForEach { walk(it, out, c) }
                ensureBreak(out)
            }

            is FencedCodeBlock, is IndentedCodeBlock -> {
                ensureBreak(out)
                val literal = when (node) {
                    is FencedCodeBlock -> node.literal
                    else -> (node as IndentedCodeBlock).literal
                }
                val code = literal?.trim('\n').orEmpty()
                if (code.isNotEmpty()) {
                    out.add(
                        Segment(code, ctx.styles, ctx.fontSizePx, ctx.indent + CODE_INDENT, mono = true, quote = false, link = false)
                    )
                }
                ensureBreak(out)
            }

            is ThematicBreak -> {
                ensureBreak(out)
                out.add(Segment(THEMATIC_LINE, marginStart = ctx.indent, quote = true))
                ensureBreak(out)
            }

            is Emphasis -> node.childrenForEach { walk(it, out, ctx.copy(styles = ctx.styles + MdStyle.ITALIC)) }
            is StrongEmphasis -> node.childrenForEach { walk(it, out, ctx.copy(styles = ctx.styles + MdStyle.BOLD)) }
            is Link -> node.childrenForEach { walk(it, out, ctx.copy(link = true)) }

            is Code -> {
                val code = node.literal ?: return
                if (code.isNotEmpty()) {
                    out.add(Segment(code, ctx.styles, ctx.fontSizePx, ctx.indent, mono = true, quote = false, link = false))
                }
            }

            is Image -> {
                // 图片无内联文本，渲染其 alt 文本（占位语义）
                val alt = buildString { node.childrenForEach { if (it is Text) append(it.literal) } }
                if (alt.isNotEmpty()) {
                    out.add(Segment(alt, ctx.styles, ctx.fontSizePx, ctx.indent, false, ctx.quote, ctx.link))
                }
            }

            is Text -> {
                val text = node.literal ?: return
                if (text.isNotEmpty()) {
                    out.add(Segment(text, ctx.styles, ctx.fontSizePx, ctx.indent, false, ctx.quote, ctx.link))
                }
            }

            is SoftLineBreak, is HardLineBreak -> out.add(Segment("\n"))

            // HTML 片段：忽略，保证安全
            is HtmlInline, is HtmlBlock -> Unit
        }
    }

    private fun Node.childrenForEach(block: (Node) -> Unit) {
        var child = firstChild
        while (child != null) {
            block(child)
            child = child.next
        }
    }

    /** 块级节点前后保证换行分隔 */
    private fun ensureBreak(out: MutableList<Segment>) {
        if (out.isEmpty()) return
        if (out.last().text.endsWith("\n")) return
        out.add(Segment("\n"))
    }

    /** 去掉开头换行与结尾多余换行（避免首尾空行影响渲染高度） */
    private fun trim(out: MutableList<Segment>): List<Segment> {
        while (out.isNotEmpty()) {
            val first = out.first().text
            when {
                first.isEmpty() -> out.removeAt(0)
                first.startsWith("\n") -> {
                    val nt = first.trimStart('\n')
                    if (nt.isEmpty()) out.removeAt(0) else out[0] = out[0].copy(text = nt)
                }
                else -> break
            }
        }
        while (out.isNotEmpty()) {
            val last = out.last().text
            when {
                last.isEmpty() -> out.removeAt(out.lastIndex)
                last.endsWith("\n") -> {
                    val nt = last.trimEnd('\n')
                    if (nt.isEmpty()) out.removeAt(out.lastIndex) else out[out.lastIndex] = out[out.lastIndex].copy(text = nt)
                }
                else -> break
            }
        }
        return out
    }
}
