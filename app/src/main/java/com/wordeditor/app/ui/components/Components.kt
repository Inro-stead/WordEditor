package com.wordeditor.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** 面板内小节标题 */
@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}

/** 分段选择控件（对齐方式 / 导出格式） */
@Composable
fun <T> Segmented(
    options: List<T>,
    labels: List<String>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { i, opt ->
            val isSelected = opt == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(opt) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labels[i],
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** 带数值显示的滑条 */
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
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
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

/** 预设色板 + 自定义取色器（T-8） */
private val PresetColors = listOf(
    0xFF1A1A1A, 0xFFFFFFFF, 0xFFE53935, 0xFFFB8C00,
    0xFFFDD835, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5,
    0xFF8E24AA, 0xFFEC407A, 0xFF795548, 0xFF9E9E9E
)

@Composable
fun ColorPicker(
    selected: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // 预设色板 6x2
        PresetColors.chunked(6).forEach { rowColors ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowColors.forEach { c ->
                    val color = Color(c)
                    val isSelected = c == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(3.dp)
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(color)
                            .then(
                                if (isSelected) Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(8.dp)
                                ) else Modifier
                            )
                            .clickable { onSelect(c) }
                    )
                }
            }
        }
        // 自定义 HSV 取色器
        var expanded by remember { mutableStateOf(false) }
        var h by remember { mutableFloatStateOf(0f) }
        var s by remember { mutableFloatStateOf(0f) }
        var v by remember { mutableFloatStateOf(1f) }
        Text(
            text = if (expanded) "收起自定义取色" else "自定义取色 ▾",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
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
        )
        if (expanded) {
            LabeledSlider(h, { h = it; onSelect(Color.hsv(h, s, v).value.toLong()) }, 0f..360f, "色相", "${h.roundToInt()}°")
            LabeledSlider(s, { s = it; onSelect(Color.hsv(h, s, v).value.toLong()) }, 0f..1f, "饱和度", "${(s * 100).roundToInt()}%")
            LabeledSlider(v, { v = it; onSelect(Color.hsv(h, s, v).value.toLong()) }, 0f..1f, "明度", "${(v * 100).roundToInt()}%")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("预览", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(selected))
                )
            }
        }
    }
}
