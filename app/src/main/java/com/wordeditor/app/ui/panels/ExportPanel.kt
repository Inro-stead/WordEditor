package com.wordeditor.app.ui.panels

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.ExportFormat
import com.wordeditor.app.export.Exporter
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.ui.components.Segmented
import com.wordeditor.app.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导出面板（模块 4）：
 * O-1 单张图片导出（PNG / JPG）、O-5 保存相册 / 系统分享。
 */
@Composable
fun ExportPanel(doc: DocState, vm: EditorViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by rememberSaveable { mutableStateOf(ExportFormat.PNG) }
    var exporting by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        SectionLabel("导出格式")
        Segmented(
            options = listOf(ExportFormat.PNG, ExportFormat.JPG),
            labels = listOf("PNG（无损）", "JPG（压缩）"),
            selected = format,
            onSelect = { format = it }
        )

        SectionLabel("单张图片导出")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    exporting = true
                    scope.launch {
                        val bitmap = withContext(Dispatchers.Default) { Exporter.render(doc, vm.bgBitmap) }
                        val uri = Exporter.saveToGallery(context, bitmap, format)
                        exporting = false
                        Toast.makeText(
                            context,
                            if (uri != null) "已保存到相册（Pictures/WordEditor）" else "保存失败",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                enabled = !exporting,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (exporting) "导出中…" else "保存到相册")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val bitmap = withContext(Dispatchers.Default) { Exporter.render(doc, vm.bgBitmap) }
                        Exporter.share(context, bitmap)
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("分享图片")
            }
        }

        Text(
            text = "导出分辨率 1080×1440（3:4，1x）。\n文字超出画布的部分不会出现在单张导出中；长图导出为后续 P1 功能。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}
