package com.wordeditor.app.ui.panels

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.AlignMode
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.MAX_CHARS
import com.wordeditor.app.ui.components.ColorPicker
import com.wordeditor.app.ui.components.LabeledSlider
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.ui.components.Segmented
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
 * 边距（T-6 四向滑块）。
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
            .padding(horizontal = 14.dp)
    ) {
        SectionLabel("文本内容")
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
                .heightIn(min = 96.dp, max = 160.dp),
            placeholder = { Text("在这里输入文字…") },
            minLines = 4,
            maxLines = 8,
            textStyle = MaterialTheme.typography.bodyLarge
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                val clip = clipboard.getText()?.text ?: return@TextButton
                if (clip.isBlank()) return@TextButton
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
            }) {
                Text("粘贴剪贴板")
            }
            Text(
                text = "${textValue.text.length}/$MAX_CHARS",
                style = MaterialTheme.typography.bodySmall,
                color = if (textValue.text.length >= MAX_CHARS) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }

        SectionLabel("样式")
        LabeledSlider(
            value = doc.style.fontSizeSp,
            onValueChange = vm::setFontSize,
            valueRange = 8f..72f,
            label = "字号",
            valueText = "${doc.style.fontSizeSp.roundToInt()}sp"
        )
        Segmented(
            options = listOf(AlignMode.LEFT, AlignMode.CENTER, AlignMode.RIGHT),
            labels = listOf("左对齐", "居中", "右对齐"),
            selected = doc.style.align,
            onSelect = vm::setAlign,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StyleToggle("B", doc.style.bold, vm::setBold, Modifier.weight(1f))
            StyleToggle("I", doc.style.italic, vm::setItalic, Modifier.weight(1f))
            StyleToggle("U", doc.style.underline, vm::setUnderline, Modifier.weight(1f))
        }
        ColorPicker(selected = doc.style.color, onSelect = vm::setColor)

        SectionLabel("Markdown 语法")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Markdown 解析", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "开启后支持标题、粗体、斜体、列表、引用、代码块、链接等语法",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Switch(
                checked = doc.markdownEnabled,
                onCheckedChange = vm::setMarkdownEnabled
            )
        }

        SectionLabel("字体")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { fontPicker.launch(FONT_MIME) },
                enabled = !vm.fontLoading,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (vm.fontLoading) "导入中…" else "导入字体（ttf / otf）")
            }
            if (doc.fontFile != null) {
                TextButton(onClick = vm::removeFont) {
                    Text("移除字体")
                }
            }
        }
        if (doc.fontFile != null) {
            Text(
                text = "已应用：${doc.fontFile.substringAfterLast('/')}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        val fontError = vm.fontError
        if (fontError != null) {
            Text(
                text = fontError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        SectionLabel("边距")
        LabeledSlider(
            value = doc.margins.top.toFloat(),
            onValueChange = { v -> vm.updateMargins { it.copy(top = v.roundToInt()) } },
            valueRange = 0f..300f,
            label = "上边距",
            valueText = "${doc.margins.top}px"
        )
        LabeledSlider(
            value = doc.margins.bottom.toFloat(),
            onValueChange = { v -> vm.updateMargins { it.copy(bottom = v.roundToInt()) } },
            valueRange = 0f..300f,
            label = "下边距",
            valueText = "${doc.margins.bottom}px"
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

@Composable
private fun StyleToggle(
    label: String,
    active: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val container = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val content = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    androidx.compose.material3.OutlinedButton(
        onClick = { onToggle(!active) },
        modifier = modifier,
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            containerColor = container,
            contentColor = content
        )
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}
