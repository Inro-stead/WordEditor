package com.wordeditor.app.export

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * PNG 长图拼接（O-2 核心）。
 *
 * 长图导出的分块渲染会产生多张同宽 PNG。每张 PNG 的 IDAT 是独立的完整 zlib 流，
 * 直接拼接不构成合法 PNG（解码器只解出第一块数据）。因此 [join] 采用
 * 「解压 → 合并原始扫描线 → 重新压缩」方案：
 * 1. 校验各块签名与 IHDR 参数（宽度/位深/色彩类型/隔行一致）；
 * 2. 依次 Inflater 解压各块 IDAT，得到带 filter 字节的扫描线数据，流式喂给 Deflater；
 * 3. 重写 IHDR（高度 = 各块高度之和，CRC 重算），输出单一 IDAT（合法 zlib 流）+ IEND。
 * 纯 JVM 实现（java.io + java.util.zip），可单元测试。
 *
 * PNG 结构：8 字节签名 + 若干 chunk（length:4 + type:4 + data:length + crc:4）
 */
object PngJoiner {

    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /** 单块 PNG 的结构信息（IDAT 数据按顺序保留） */
    data class TileInfo(
        val width: Int,
        val height: Int,
        val bitDepth: Int,
        val colorType: Int,
        val compression: Int,
        val filter: Int,
        val interlace: Int,
        val idatList: List<ByteArray>
    )

    /**
     * 拼接多张同宽 PNG 为一张长图写入 [out]。
     * @throws IllegalArgumentException 块为空、签名无效或各块参数不一致
     */
    fun join(tiles: List<ByteArray>, out: OutputStream) {
        require(tiles.isNotEmpty()) { "tiles 不能为空" }
        val infos = tiles.map { parseTile(it) }
        val first = infos.first()
        require(infos.all {
            it.width == first.width && it.bitDepth == first.bitDepth &&
                it.colorType == first.colorType && it.interlace == first.interlace
        }) { "各分块 PNG 参数不一致，无法拼接" }
        // 仅支持 8bit 非隔行的灰度 / RGB / RGBA（Bitmap.compress 输出均为 8bit RGBA）
        require(first.bitDepth == 8 && first.colorType != 3 && first.interlace == 0) {
            "不支持该 PNG 色彩类型（仅支持 8bit 非隔行）"
        }

        val totalHeight = infos.sumOf { it.height }

        // 流式解压各块 IDAT → 重新压缩为单一 zlib 流
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        val idatOut = ByteArrayOutputStream()
        val scratch = ByteArray(65536)
        val outBuf = ByteArray(65536)

        fun pumpDeflater() {
            while (!deflater.needsInput() && !deflater.finished()) {
                val n = deflater.deflate(outBuf)
                if (n == 0) break
                idatOut.write(outBuf, 0, n)
            }
        }

        for (info in infos) {
            val inflater = Inflater()
            for (idat in info.idatList) {
                if (inflater.finished()) break
                inflater.setInput(idat)
                while (!inflater.finished()) {
                    val n = runCatching { inflater.inflate(scratch) }.getOrDefault(-1)
                    if (n > 0) {
                        deflater.setInput(scratch, 0, n)
                        pumpDeflater()
                    } else if (inflater.needsInput() || n == 0) {
                        break // 当前 chunk 输入已消费完，等待下一 chunk
                    }
                }
            }
            if (!inflater.finished()) {
                // 数据异常：IDAT 未构成完整 zlib 流
                inflater.end()
                deflater.end()
                throw IllegalArgumentException("分块 PNG 的 IDAT 数据不完整")
            }
            inflater.end()
        }
        deflater.finish()
        while (!deflater.finished()) {
            val n = deflater.deflate(outBuf)
            idatOut.write(outBuf, 0, n)
        }
        deflater.end()

        out.write(SIGNATURE)

        // 合并后的 IHDR（宽度不变，高度累加；CRC 需重算）
        val ihdr = ByteArray(13)
        writeInt(ihdr, 0, first.width)
        writeInt(ihdr, 4, totalHeight)
        ihdr[8] = first.bitDepth.toByte()
        ihdr[9] = first.colorType.toByte()
        ihdr[10] = first.compression.toByte()
        ihdr[11] = first.filter.toByte()
        ihdr[12] = first.interlace.toByte()
        writeChunk(out, "IHDR", ihdr)

        writeChunk(out, "IDAT", idatOut.toByteArray())

        writeChunk(out, "IEND", ByteArray(0))
    }

    /** 解析单块 PNG 字节，返回结构信息（含 IDAT 数据） */
    fun parseTile(bytes: ByteArray): TileInfo {
        val input = ByteArrayInputStream(bytes)
        val sig = ByteArray(8)
        check(input.read(sig) == 8 && sig.contentEquals(SIGNATURE)) { "无效的 PNG 签名" }

        val idats = ArrayList<ByteArray>()
        var ihdr: IntArray? = null
        while (true) {
            val lenBytes = ByteArray(4)
            readFully(input, lenBytes)
            val length = readInt(lenBytes)
            val type = ByteArray(4)
            readFully(input, type)
            val data = ByteArray(length)
            readFully(input, data)
            readFully(input, ByteArray(4)) // CRC（拼接时重算，无需保留）

            when (String(type, Charsets.US_ASCII)) {
                "IHDR" -> {
                    check(length == 13) { "IHDR 长度异常" }
                    ihdr = intArrayOf(
                        readInt(data, 0),             // width
                        readInt(data, 4),             // height
                        data[8].toInt() and 0xFF,     // bitDepth
                        data[9].toInt() and 0xFF,     // colorType
                        data[10].toInt() and 0xFF,    // compression
                        data[11].toInt() and 0xFF,    // filter
                        data[12].toInt() and 0xFF     // interlace
                    )
                }
                "IDAT" -> idats.add(data)
                "IEND" -> break
            }
        }
        val h = ihdr ?: throw IllegalArgumentException("PNG 缺少 IHDR")
        return TileInfo(h[0], h[1], h[2], h[3], h[4], h[5], h[6], idats)
    }

    private fun writeChunk(out: OutputStream, type: String, data: ByteArray) {
        val len = ByteArray(4)
        writeInt(len, 0, data.size)
        out.write(len)
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(data)
        val crc = CRC32().apply {
            update(type.toByteArray(Charsets.US_ASCII))
            update(data)
        }
        val crcBytes = ByteArray(4)
        writeInt(crcBytes, 0, crc.value.toInt())
        out.write(crcBytes)
    }

    private fun readFully(input: InputStream, buf: ByteArray) {
        var offset = 0
        while (offset < buf.size) {
            val n = input.read(buf, offset, buf.size - offset)
            check(n >= 0) { "PNG 数据截断" }
            offset += n
        }
    }

    private fun readInt(b: ByteArray, offset: Int = 0): Int =
        ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)

    private fun writeInt(b: ByteArray, offset: Int, value: Int) {
        b[offset] = (value ushr 24).toByte()
        b[offset + 1] = (value ushr 16).toByte()
        b[offset + 2] = (value ushr 8).toByte()
        b[offset + 3] = value.toByte()
    }
}
