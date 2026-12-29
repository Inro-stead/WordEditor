package com.wordeditor.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 视觉体系参考「一言」极简人文美学：
 * 温润宣纸底色 + 纯净卡片 + 深墨主色 + 柔和石青点缀。
 */
object EditorPalette {
    val PaperBackground = Color(0xFFF5F2EB)     // 温润宣纸画布台面
    val CardSurface = Color(0xFFFFFFFF)         // 纯白浮层与画布边框
    val CardSubtle = Color(0xFFF6F4EE)          // 面板内分组卡片底色
    val PillTrack = Color(0xFFECE8DF)           // 分段控件与轨道底色
    val Hairline = Color(0xFFE5E0D6)            // 极细暖灰分割线
    val InkPrimary = Color(0xFF1F2329)          // 深墨正文与主操作
    val InkSecondary = Color(0xFF726E67)        // 淡墨说明文案
    val InkTertiary = Color(0xFFA09B92)         // 极淡墨提示
    val InkAccent = Color(0xFF2D4756)           // 青墨强调色
    val InkAccentSoft = Color(0xFFE3ECEF)       // 柔和青墨底色
    val SealError = Color(0xFFC04851)           // 印章红错误/警示
    val HandleIdle = Color(0xFFD5CFC4)          // 拖动条默认色
    val HandleActive = Color(0xFF8C867C)        // 拖动条激活色
}

private val LightColors = lightColorScheme(
    primary = EditorPalette.InkPrimary,
    onPrimary = Color.White,
    primaryContainer = EditorPalette.InkAccentSoft,
    onPrimaryContainer = EditorPalette.InkAccent,
    secondary = EditorPalette.InkAccent,
    onSecondary = Color.White,
    secondaryContainer = EditorPalette.PillTrack,
    onSecondaryContainer = EditorPalette.InkPrimary,
    background = EditorPalette.PaperBackground,
    onBackground = EditorPalette.InkPrimary,
    surface = EditorPalette.CardSurface,
    onSurface = EditorPalette.InkPrimary,
    surfaceVariant = EditorPalette.CardSubtle,
    onSurfaceVariant = EditorPalette.InkSecondary,
    outline = EditorPalette.Hairline,
    outlineVariant = EditorPalette.PillTrack,
    error = EditorPalette.SealError,
    onError = Color.White
)

private val EditorTypography = Typography(
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.6.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.2.sp,
        lineHeight = 15.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 17.sp
    )
)

@Composable
fun WordEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = EditorTypography,
        content = content
    )
}
