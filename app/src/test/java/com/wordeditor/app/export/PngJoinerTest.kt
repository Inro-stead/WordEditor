package com.wordeditor.app.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class PngJoinerTest {

    /** 用 JDK 图像库生成真实 PNG 字节（含合法 IHDR/IDAT/IEND 与 CRC） */
    private fun makePng(width: Int, height: Int, argb: Int): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) {
            for (x in 0 until width) img.setRGB(x, y, argb)
        }
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }

    @Test
    fun join_produces_valid_long_png() {
        val red = makePng(100, 50, 0xFFFF0000.toInt())
        val green = makePng(100, 50, 0xFF00FF00.toInt())
        val blue = makePng(100, 50, 0xFF0000FF.toInt())

        val joined = ByteArrayOutputStream().also { PngJoiner.join(listOf(red, green, blue), it) }.toByteArray()

        // 结构校验：IHDR 高度 = 各块之和
        val info = PngJoiner.parseTile(joined)
        assertEquals(100, info.width)
        assertEquals(150, info.height)

        // 解码校验：标准 PNG 解码器可读，尺寸正确，像素按块顺序保留
        val img = ImageIO.read(ByteArrayInputStream(joined))
        assertNotNull(img)
        assertEquals(100, img.width)
        assertEquals(150, img.height)
        assertEquals(0xFFFF0000.toInt(), img.getRGB(50, 25))
        assertEquals(0xFF00FF00.toInt(), img.getRGB(50, 75))
        assertEquals(0xFF0000FF.toInt(), img.getRGB(50, 125))
    }

    @Test
    fun join_single_tile_roundtrips() {
        val tile = makePng(64, 32, 0xFF112233.toInt())
        val joined = ByteArrayOutputStream().also { PngJoiner.join(listOf(tile), it) }.toByteArray()
        val img = ImageIO.read(ByteArrayInputStream(joined))
        assertEquals(64, img.width)
        assertEquals(32, img.height)
        assertEquals(0xFF112233.toInt(), img.getRGB(10, 10))
    }

    @Test
    fun join_empty_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            ByteArrayOutputStream().also { PngJoiner.join(emptyList(), it) }
        }
    }

    @Test
    fun join_mismatched_width_throws() {
        val a = makePng(100, 50, 0xFFFF0000.toInt())
        val b = makePng(80, 50, 0xFF00FF00.toInt())
        assertThrows(IllegalArgumentException::class.java) {
            ByteArrayOutputStream().also { PngJoiner.join(listOf(a, b), it) }
        }
    }

    @Test
    fun parseTile_rejects_bad_signature() {
        assertThrows(IllegalStateException::class.java) {
            PngJoiner.parseTile(ByteArray(20))
        }
    }
}
