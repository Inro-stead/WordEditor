package com.wordeditor.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wordeditor.app.ui.theme.EditorPalette
import kotlin.math.roundToInt

/** 面板内小节标题（带极简右侧附加内容槽） */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = EditorPalette.InkSecondary
        )
        trailing?.invoke()
    }
}

/** 面板内圆角分组卡片：柔和宣纸色底 + 极细暖灰描边 */
@Composable
fun PanelCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = EditorPalette.CardSubtle,
        border = BorderStroke(0.75.dp, EditorPalette.Hairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            content = content
        )
    }
}

/** 弹性滑动胶囊分段选择控件（对齐方式 / 导出格式 / 导出模式） */
@Composable
fun <T> Segmented(
    options: List<T>,
    labels: List<String>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(EditorPalette.PillTrack)
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / options.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMedium
            ),
            label = "segmentIndicator"
        )

        // 滑动白色胶囊指示器
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 2.dp,
                    shape = RoundedCornerShape(9.dp),
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.08f)
                )
                .clip(RoundedCornerShape(9.dp))
                .background(EditorPalette.CardSurface)
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, opt ->
                val isSelected = opt == selected
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) EditorPalette.InkPrimary else EditorPalette.InkSecondary,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "segmentTextColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(opt) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labels[i],
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = textColor
                    )
                }
            }
        }
    }
}

/** 带数值胶囊显示的轻盈滑条 */
@Composable
fun LabeledSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String,
    valueText: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = EditorPalette.InkPrimary,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = EditorPalette.CardSurface,
                border = BorderStroke(0.5.dp, EditorPalette.Hairline)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = EditorPalette.InkAccent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = EditorPalette.InkPrimary,
                activeTrackColor = EditorPalette.InkPrimary,
                inactiveTrackColor = EditorPalette.PillTrack
            )
        )
    }
}

/** RGB(0..1) -> HSV（h:0..360, s:0..1, v:0..1） */
private fun rgbToHsv(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val hh = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }.let { if (it < 0) it + 360f else it }
    val ss = if (max == 0f) 0f else d / max
    return Triple(hh, ss, max)
}

/** 将 Compose Color 正确转为 0xAARRGGBB Long（修复原 Color.value.toLong() 高 32 位移位 bug） */
private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

/** 预设色板（T-8）：精选雅致墨色与自然色系 */
private val PresetColors = listOf(
    0xFF1F2329, 0xFFFFFFFF, 0xFF5A564E, 0xFF2D4756,
    0xFFC04851, 0xFFD4843E, 0xFFC7A252, 0xFF4A7C59,
    0xFF3A7CA5, 0xFF5C5470, 0xFF8C5A4B, 0xFF9EA3A8
)

@Composable
fun ColorPicker(
    selected: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // 预设色板 6x2 圆形色点
        PresetColors.chunked(6).forEach { rowColors ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowColors.forEach { c ->
                    val color = Color(c)
                    val isSelected = c == selected
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.12f else 1f,
                        animationSpec = spring(
                            dampingRatio = 0.65f,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "swatchScale"
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .border(2.dp, EditorPalette.InkPrimary, CircleShape)
                                        .padding(3.dp)
                                } else {
                                    Modifier.padding(2.dp)
                                }
                            )
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = 0.75.dp,
                                color = Color.Black.copy(alpha = 0.12f),
                                shape = CircleShape
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(c) }
                    )
                }
            }
        }

        // 自定义 HSV 取色器（可折叠动效）
        var expanded by remember { mutableStateOf(false) }
        var h by remember { mutableFloatStateOf(0f) }
        var s by remember { mutableFloatStateOf(0f) }
        var v by remember { mutableFloatStateOf(1f) }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    expanded = !expanded
                    if (expanded) {
                        val rgb = Color(selected)
                        val (hh, ss, vv) = rgbToHsv(rgb.red, rgb.green, rgb.blue)
                        h = hh
                        s = ss
                        v = vv
                    }
                }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (expanded) "收起自定义调色" else "自定义调色",
                style = MaterialTheme.typography.labelLarge,
                color = EditorPalette.InkAccent
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(selected))
                        .border(0.75.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (expanded) "▴" else "▾",
                    style = MaterialTheme.typography.labelLarge,
                    color = EditorPalette.InkSecondary
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                LabeledSlider(
                    value = h,
                    onValueChange = {
                        h = it
                        onSelect(Color.hsv(h, s, v).toArgbLong())
                    },
                    valueRange = 0f..360f,
                    label = "色相",
                    valueText = "${h.roundToInt()}°"
                )
                LabeledSlider(
                    value = s,
                    onValueChange = {
                        s = it
                        onSelect(Color.hsv(h, s, v).toArgbLong())
                    },
                    valueRange = 0f..1f,
                    label = "饱和度",
                    valueText = "${(s * 100).roundToInt()}%"
                )
                LabeledSlider(
                    value = v,
                    onValueChange = {
                        v = it
                        onSelect(Color.hsv(h, s, v).toArgbLong())
                    },
                    valueRange = 0f..1f,
                    label = "明度",
                    valueText = "${(v * 100).roundToInt()}%"
                )
            }
        }
    }
}
