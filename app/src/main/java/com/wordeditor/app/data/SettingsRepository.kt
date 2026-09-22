package com.wordeditor.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wordeditor_settings")

/**
 * 排版状态持久化（DataStore Preferences）。
 * P0 阶段用 DataStore 持久化整个文档状态；Room 多项目数据层留待 P2 图片插入等场景引入。
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val TEXT = stringPreferencesKey("doc_text")
        val FONT_SIZE = floatPreferencesKey("style_font_size")
        val COLOR = longPreferencesKey("style_color")
        val BOLD = booleanPreferencesKey("style_bold")
        val ITALIC = booleanPreferencesKey("style_italic")
        val UNDERLINE = booleanPreferencesKey("style_underline")
        val ALIGN = intPreferencesKey("style_align")
        val M_TOP = intPreferencesKey("margin_top")
        val M_BOTTOM = intPreferencesKey("margin_bottom")
        val M_LEFT = intPreferencesKey("margin_left")
        val M_RIGHT = intPreferencesKey("margin_right")
        val BG_URI = stringPreferencesKey("bg_uri")
        val BG_SCALE = floatPreferencesKey("bg_scale")
        val BG_ROTATION = floatPreferencesKey("bg_rotation")
        val BG_OX = floatPreferencesKey("bg_offset_x")
        val BG_OY = floatPreferencesKey("bg_offset_y")
        val BG_LOCK = booleanPreferencesKey("bg_lock_aspect")
        val MD_ENABLED = booleanPreferencesKey("md_enabled")
        val FONT_FILE = stringPreferencesKey("font_file")
    }

    val docState: Flow<DocState> = context.dataStore.data.map { p ->
        DocState(
            text = p[Keys.TEXT] ?: SAMPLE_TEXT,
            style = TextStyleState(
                fontSizeSp = p[Keys.FONT_SIZE] ?: 20f,
                color = p[Keys.COLOR] ?: 0xFF1A1A1A,
                bold = p[Keys.BOLD] ?: false,
                italic = p[Keys.ITALIC] ?: false,
                underline = p[Keys.UNDERLINE] ?: false,
                align = AlignMode.entries.getOrElse(p[Keys.ALIGN] ?: 0) { AlignMode.LEFT }
            ),
            margins = Margins(
                top = p[Keys.M_TOP] ?: 160,
                bottom = p[Keys.M_BOTTOM] ?: 160,
                left = p[Keys.M_LEFT] ?: 120,
                right = p[Keys.M_RIGHT] ?: 120
            ),
            background = BackgroundState(
                uri = p[Keys.BG_URI],
                scale = p[Keys.BG_SCALE] ?: 1f,
                rotation = p[Keys.BG_ROTATION] ?: 0f,
                offsetX = p[Keys.BG_OX] ?: 0f,
                offsetY = p[Keys.BG_OY] ?: 0f,
                lockAspect = p[Keys.BG_LOCK] ?: true
            ),
            markdownEnabled = p[Keys.MD_ENABLED] ?: false,
            fontFile = p[Keys.FONT_FILE]
        )
    }

    suspend fun save(doc: DocState) {
        context.dataStore.edit { p ->
            p[Keys.TEXT] = doc.text
            p[Keys.FONT_SIZE] = doc.style.fontSizeSp
            p[Keys.COLOR] = doc.style.color
            p[Keys.BOLD] = doc.style.bold
            p[Keys.ITALIC] = doc.style.italic
            p[Keys.UNDERLINE] = doc.style.underline
            p[Keys.ALIGN] = doc.style.align.ordinal
            p[Keys.M_TOP] = doc.margins.top
            p[Keys.M_BOTTOM] = doc.margins.bottom
            p[Keys.M_LEFT] = doc.margins.left
            p[Keys.M_RIGHT] = doc.margins.right
            val bgUri = doc.background.uri
            if (bgUri != null) p[Keys.BG_URI] = bgUri else p.remove(Keys.BG_URI)
            p[Keys.BG_SCALE] = doc.background.scale
            p[Keys.BG_ROTATION] = doc.background.rotation
            p[Keys.BG_OX] = doc.background.offsetX
            p[Keys.BG_OY] = doc.background.offsetY
            p[Keys.BG_LOCK] = doc.background.lockAspect
            p[Keys.MD_ENABLED] = doc.markdownEnabled
            val fontFile = doc.fontFile
            if (fontFile != null) p[Keys.FONT_FILE] = fontFile else p.remove(Keys.FONT_FILE)
        }
    }
}
