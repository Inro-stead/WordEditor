package com.wordeditor.app.ui.panels

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.AlignMode
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.MAX_CHARS
import com.wordeditor.app.ui.components.ColorPicker
import com.wordeditor.app.ui.components.LabeledSlider
import com.wordeditor.app.ui.components.PanelCard
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.ui.components.Segmented
import com.wordeditor.app.ui.theme.EditorPalette
import com.wordeditor.app.viewmodel.EditorViewModel
import kotlin.math.roundToInt

/** 字体导入支持的 MIME（SAF 过滤；部分文件管理器将 ttf/otf 报为 octet-stream） */
private val FONT_MIME = arrayOf(
    "font/ttf", "font/otf",
    "application/x-font-ttf", "application/vnd.ms-opentype",
    "application/octet-stream"
)

/**
 * 文字面板（模块 2）：
 * 文本内容编辑（T-1 剪贴板 / T-3 系统 IME / T-14 字数限制）、
 * 样式（T-5 对齐 / T-7 字号 / T-8 颜色 / T-9 加粗斜体下划线）、
 * Markdown（T-2）、自定义字体（T-13）、边距（T-6 四向滑块）。
 */
@Composable
fun TextPanel(doc: DocState, vm: EditorViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // 字体导入（T-13，SAF 选 ttf / otf）
    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.importFont(uri) }

    // 编辑区内容（本地持有光标状态，仅由用户输入或初始加载更新）
    var textValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(doc.text))
    }
    var synced by remember { mutableStateOf(false) }
    LaunchedEffect(doc.text) {
        if (!synced) {
            textValue = TextFieldValue(doc.text)
            synced = true
        }
    }

    fun pushText(newText: String) {
        vm.updateText(newText)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        // 1. 文本内容卡片
        SectionLabel(
            text = "文本内容",
            trailing = {
                Text(
                    text = "${textValue.text.length} / $MAX_CHARS",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (textValue.text.length >= MAX_CHARS) EditorPalette.SealError
                    else EditorPalette.InkTertiary
                )
            }
        )
        PanelCard {
            OutlinedTextField(
                value = textValue,
                onValueChange = { nv ->
                    if (nv.text.length <= MAX_CHARS) {
                        textValue = nv
                        pushText(nv.text)
                    } else {
                        Toast.makeText(context, "字数已达上限 $MAX_CHARS", Toast.LENGTH_SHORT).show()
                        textValue = nv.copy(text = nv.text.take(MAX_CHARS))
                        pushText(textValue.text)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = 180.dp),
                placeholder = {
                    Text(
                        "写下此刻的文字…",
                        color = EditorPalette.InkTertiary
                    )
                },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = EditorPalette.CardSurface,
                    unfocusedContainerColor = EditorPalette.CardSurface,
                    focusedBorderColor = EditorPalette.InkPrimary,
                    unfocusedBorderColor = EditorPalette.Hairline,
                    cursorColor = EditorPalette.InkPrimary
                ),
                textStyle = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        val clip = clipboard.getText()?.text ?: return@Surface
                        if (clip.isBlank()) return@Surface
                        val cur = textValue.selection
                        val merged = textValue.text.replaceRange(cur.start, cur.end, clip)
                        if (merged.length > MAX_CHARS) {
                            Toast.makeText(context, "字数已达上限 $MAX_CHARS", Toast.LENGTH_SHORT).show()
                            val cut = merged.take(MAX_CHARS)
                            textValue = TextFieldValue(cut, TextRange(cut.length))
                            pushText(cut)
                        } else {
                            textValue = TextFieldValue(merged, TextRange(cur.start + clip.length))
                            pushText(merged)
                        }
                    },
                    shape = CircleShape,
                    color = EditorPalette.CardSurface,
                    border = BorderStroke(0.75.dp, EditorPalette.Hairline)
                ) {
                    Text(
                        text = "粘贴剪贴板",
                        style = MaterialTheme.typography.labelMedium,
                        color = EditorPalette.InkPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                if (textValue.text.isNotEmpty()) {
                    Surface(
                        onClick = {
                            textValue = TextFieldValue("")
                            pushText("")
                        },
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(0.75.dp, EditorPalette.Hairline)
                    ) {
                        Text(
                            text = "清空",
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorPalette.InkSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 2. 排版样式卡片
        SectionLabel("排版样式")
        PanelCard {
            LabeledSlider(
                value = doc.style.fontSizeSp,
                onValueChange = vm::setFontSize,
                valueRange = 8f..72f,
                label = "字号",
                valueText = "${doc.style.fontSizeSp.roundToInt()}sp"
            )
            Spacer(Modifier.height(6.dp))
            Segmented(
                options = listOf(AlignMode.LEFT, AlignMode.CENTER, AlignMode.RIGHT),
                labels = listOf("左对齐", "居中", "右对齐"),
                selected = doc.style.align,
                onSelect = vm::setAlign
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StyleToggle(
                    label = "B",
                    active = doc.style.bold,
                    onToggle = vm::setBold,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StyleToggle(
                    label = "I",
                    active = doc.style.italic,
                    onToggle = vm::setItalic,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.weight(1f)
                )
                StyleToggle(
                    label = "U",
                    active = doc.style.underline,
                    onToggle = vm::setUnderline,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. 文字色彩卡片
        SectionLabel("文字颜色")
        PanelCard {
            ColorPicker(selected = doc.style.color, onSelect = vm::setColor)
        }

        // 4. Markdown 与自定义字体
        SectionLabel("渲染与字体")
        PanelCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Markdown 解析",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = EditorPalette.InkPrimary
                    )
                    Text(
                        text = "支持标题、粗斜体、列表、引用与代码块",
                        style = MaterialTheme.typography.bodySmall,
                        color = EditorPalette.InkSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = doc.markdownEnabled,
                    onCheckedChange = vm::setMarkdownEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = EditorPalette.InkPrimary,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = EditorPalette.HandleIdle,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { if (!vm.fontLoading) fontPicker.launch(FONT_MIME) },
                    shape = RoundedCornerShape(12.dp),
                    color = EditorPalette.CardSurface,
                    border = BorderStroke(0.75.dp, EditorPalette.Hairline),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (vm.fontLoading) "正在导入字体…" else "导入自定义字体（ttf / otf）",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (vm.fontLoading) EditorPalette.InkTertiary else EditorPalette.InkPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    )
                }
                if (doc.fontFile != null) {
                    Surface(
                        onClick = vm::removeFont,
                        shape = RoundedCornerShape(12.dp),
                        color = EditorPalette.SealError.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = "移除",
                            style = MaterialTheme.typography.labelLarge,
                            color = EditorPalette.SealError,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = doc.fontFile != null) {
                Text(
                    text = "当前字体：${doc.fontFile?.substringAfterLast('/').orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorPalette.InkAccent,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            AnimatedVisibility(visible = vm.fontError != null) {
                Text(
                    text = vm.fontError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorPalette.SealError,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        // 5. 四向边距卡片（紧凑双列）
        SectionLabel("画布留白")
        PanelCard {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LabeledSlider(
                    value = doc.margins.top.toFloat(),
                    onValueChange = { v -> vm.updateMargins { it.copy(top = v.roundToInt()) } },
                    valueRange = 0f..300f,
                    label = "上边距",
                    valueText = "${doc.margins.top}px",
                    modifier = Modifier.weight(1f)
                )
                LabeledSlider(
                    value = doc.margins.bottom.toFloat(),
                    onValueChange = { v -> vm.updateMargins { it.copy(bottom = v.roundToInt()) } },
                    valueRange = 0f..300f,
                    label = "下边距",
                    valueText = "${doc.margins.bottom}px",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LabeledSlider(
                    value = doc.margins.left.toFloat(),
                    onValueChange = { v -> vm.updateMargins { it.copy(left = v.roundToInt()) } },
                    valueRange = 0f..300f,
                    label = "左边距",
                    valueText = "${doc.margins.left}px",
                    modifier = Modifier.weight(1f)
                )
                LabeledSlider(
                    value = doc.margins.right.toFloat(),
                    onValueChange = { v -> vm.updateMargins { it.copy(right = v.roundToInt()) } },
                    valueRange = 0f..300f,
                    label = "右边距",
                    valueText = "${doc.margins.right}px",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StyleToggle(
    label: String,
    active: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Medium,
    fontStyle: FontStyle = FontStyle.Normal,
    textDecoration: TextDecoration = TextDecoration.None
) {
    val container by animateColorAsState(
        targetValue = if (active) EditorPalette.InkPrimary else EditorPalette.CardSurface,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "styleBg"
    )
    val content by animateColorAsState(
        targetValue = if (active) Color.White else EditorPalette.InkPrimary,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "styleFg"
    )
    Surface(
        onClick = { onToggle(!active) },
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(10.dp),
        color = container,
        border = if (active) null else BorderStroke(0.75.dp, EditorPalette.Hairline)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = fontWeight,
                    fontStyle = fontStyle,
                    textDecoration = textDecoration
                ),
                color = content
            )
        }
    }
}
