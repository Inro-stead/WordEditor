package com.wordeditor.app.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    private fun segments(md: String): List<Segment> = MarkdownParser.parseToSegments(md, 40f)

    private fun text(md: String): String = segments(md).joinToString("") { it.text }

    @Test
    fun heading_renders_bold_and_larger() {
        val segs = segments("# 标题")
        assertTrue(
            segs.any { it.text == "标题" && MdStyle.BOLD in it.styles && it.fontSizePx == 40f * 1.8f }
        )
    }

    @Test
    fun bold_and_italic_render() {
        val segs = segments("**加粗** 和 *斜体*")
        assertTrue(segs.any { it.text == "加粗" && MdStyle.BOLD in it.styles })
        assertTrue(segs.any { it.text == "斜体" && MdStyle.ITALIC in it.styles })
    }

    @Test
    fun inlineCode_renders_mono() {
        val segs = segments("运行 `adb install`")
        assertTrue(segs.any { it.text == "adb install" && it.mono })
    }

    @Test
    fun fencedCodeBlock_renders_mono_with_indent() {
        val segs = segments("```\nval x = 1\n```")
        assertTrue(segs.any { it.text.contains("val x = 1") && it.mono && it.marginStart > 0 })
    }

    @Test
    fun bulletList_renders_prefix() {
        val t = text("- 苹果\n- 香蕉")
        assertTrue(t.contains("•  苹果"))
        assertTrue(t.contains("•  香蕉"))
    }

    @Test
    fun orderedList_renders_numbers() {
        val t = text("1. 第一\n2. 第二")
        assertTrue(t.contains("1. 第一"))
        assertTrue(t.contains("2. 第二"))
    }

    @Test
    fun blockQuote_renders_quote_style() {
        val segs = segments("> 引用内容")
        assertTrue(segs.any { it.text.contains("引用内容") && it.quote })
    }

    @Test
    fun link_renders_visual_only() {
        val segs = segments("[文档](https://example.com)")
        assertTrue(segs.any { it.text == "文档" && it.link })
    }

    @Test
    fun image_renders_alt_text() {
        val segs = segments("![示意图](a.png)")
        assertTrue(segs.any { it.text == "示意图" })
    }

    @Test
    fun thematicBreak_renders_line() {
        val segs = segments("---")
        assertTrue(segs.any { it.text.contains("—") })
    }

    @Test
    fun html_block_is_ignored() {
        // 行首 <script> 触发 HTML 块（type 1），块内容整体忽略
        val t = text("<script>\nalert(1)\n</script>\n正文")
        assertFalse(t.contains("alert"))
        assertTrue(t.contains("正文"))
    }

    @Test
    fun malformed_input_does_not_crash() {
        val segs = segments("[未闭合")
        assertTrue(segs.isNotEmpty())
    }
}
