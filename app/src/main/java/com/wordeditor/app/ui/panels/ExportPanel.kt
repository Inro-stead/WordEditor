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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.ExportFormat
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.ui.components.Segmented
import com.wordeditor.app.viewmodel.EditorViewModel
import kotlin.math.roundToInt

/** 导出类型：单张图片（O-1）或长图（O-2） */
private enum class ExportMode { SINGLE, LONG }

/**
 * 导出面板（模块 4）：
 * O-1 单张图片导出（PNG / JPG）、O-2 长图导出（PNG）、O-4 导出进度条、O-5 保存相册 / 系统分享。
 */
@Composable
fun ExportPanel(doc: DocState, vm: EditorViewModel) {
    val context = LocalContext.current
    var format by rememberSaveable { mutableStateOf(ExportFormat.PNG) }
    var mode by rememberSaveable { mutableStateOf(ExportMode.SINGLE) }
    val long = mode == ExportMode.LONG

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        SectionLabel("导出类型")
        Segmented(
            options = listOf(ExportMode.SINGLE, ExportMode.LONG),
            labels = listOf("单张图片", "长图"),
            selected = mode,
            onSelect = { mode = it }
        )

        if (long) {
            Text(
                text = "长图导出为 PNG 无损格式：宽度 1080，高度随文字内容自动延伸（文字全部保留）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            SectionLabel("导出格式")
            Segmented(
                options = listOf(ExportFormat.PNG, ExportFormat.JPG),
                labels = listOf("PNG（无损）", "JPG（压缩）"),
                selected = format,
                onSelect = { format = it }
            )
        }

        SectionLabel(if (long) "长图导出" else "单张图片导出")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    vm.exportToGallery(context, format, long) { ok ->
                        Toast.makeText(
                            context,
                            if (ok) "已保存到相册（Pictures/WordEditor）" else "保存失败",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                enabled = !vm.exporting,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    if (vm.exporting) "导出中…"
                    else if (long) "保存长图"
                    else "保存到相册"
                )
            }
            OutlinedButton(
                onClick = {
                    vm.exportShare(context, format, long) { ok ->
                        if (!ok) Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = !vm.exporting,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (long) "分享长图" else "分享图片")
            }
        }

        // 导出进度条（O-4：长图分块渲染时按块更新百分比）
        if (vm.exporting) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                if (vm.exportProgress > 0f) {
                    LinearProgressIndicator(
                        progress = { vm.exportProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    text = buildString {
                        append(vm.exportStage)
                        if (vm.exportProgress > 0f) append("  ${(vm.exportProgress * 100).roundToInt()}%")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Text(
            text = if (long) {
                "文字全部保留；背景图仅显示在第一屏（1080×1440），延伸区域为白底。"
            } else {
                "导出分辨率 1080×1440（3:4，1x）。文字超出画布的部分不会出现在单张导出中，请使用长图导出。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}
