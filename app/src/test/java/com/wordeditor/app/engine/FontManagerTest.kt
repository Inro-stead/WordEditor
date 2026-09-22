package com.wordeditor.app.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FontManagerTest {

    @Test
    fun ttf_header_valid() {
        assertTrue(FontManager.isValidFontHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
    }

    @Test
    fun otf_header_valid() {
        assertTrue(FontManager.isValidFontHeader("OTTO".toByteArray()))
    }

    @Test
    fun macTrueType_header_valid() {
        assertTrue(FontManager.isValidFontHeader("true".toByteArray()))
    }

    @Test
    fun ttc_header_valid() {
        assertTrue(FontManager.isValidFontHeader("ttcf".toByteArray()))
    }

    @Test
    fun zip_header_rejected() {
        assertFalse(FontManager.isValidFontHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
    }

    @Test
    fun png_header_rejected() {
        assertFalse(FontManager.isValidFontHeader(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
    }

    @Test
    fun short_header_rejected() {
        assertFalse(FontManager.isValidFontHeader(byteArrayOf(0x00, 0x01)))
    }

    @Test
    fun empty_header_rejected() {
        assertFalse(FontManager.isValidFontHeader(ByteArray(0)))
    }
}
