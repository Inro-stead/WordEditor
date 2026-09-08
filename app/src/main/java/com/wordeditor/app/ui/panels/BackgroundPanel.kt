package com.wordeditor.app.ui.panels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.DocState
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.viewmodel.EditorViewModel
import kotlin.math.roundToInt

/**
 * 背景图面板（模块 1）：
 * B-1 相册选取（Photo Picker）、B-2 文件导入（SAF）、
 * B-4/B-5 变换说明与缩放模式、B-7 变换自动持久化（ViewModel）。
 * 导入过程显示复制/解码进度条，失败时给出明确错误提示。
 */
@Composable
fun BackgroundPanel(doc: DocState, vm: EditorViewModel) {
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) vm.importBackground(uri) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.importBackground(uri) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        SectionLabel("选择背景图")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    try {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } catch (e: Exception) {
                        // 部分设备没有系统相册选择器（厂商 ROM / 无 Google 服务），回退到文件导入
                        filePicker.launch(arrayOf("image/*"))
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("从相册选取")
            }
            OutlinedButton(
                onClick = { filePicker.launch(arrayOf("image/*")) },
                modifier = Modifier.weight(1f)
            ) {
                Text("文件导入")
            }
        }

        // 导入进度条（复制 0..70% → 解码 70..100%）；进度为 0 时显示不确定动画
        if (vm.bgLoading) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                if (vm.bgProgress > 0f) {
                    LinearProgressIndicator(
                        progress = { vm.bgProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    text = buildString {
                        append(vm.bgStage)
                        if (vm.bgProgress > 0f) append("  ${(vm.bgProgress * 100).roundToInt()}%")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 导入失败提示
        val bgError = vm.bgError
        if (bgError != null) {
            Text(
                text = bgError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        val bg = vm.bgBitmap
        if (doc.background.hasImage && bg != null) {
            SectionLabel("当前背景")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = bg.asImageBitmap(),
                    contentDescription = "背景图缩略图",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        text = "缩放 ${"%.2f".format(doc.background.scale)}x · 旋转 ${doc.background.rotation.roundToInt()}°",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "在画布上双指捏合缩放 / 旋转，单指拖动调整位置",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                TextButton(onClick = vm::resetBackgroundTransform) {
                    Text("重置变换")
                }
                TextButton(onClick = vm::removeBackground) {
                    Text("移除背景")
                }
            }

            SectionLabel("缩放模式")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("锁定比例（铺满画布）", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "开启：等比缩放且始终覆盖画布，不出现白边\n关闭：自由缩放，可任意放大缩小",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = doc.background.lockAspect,
                    onCheckedChange = { vm.toggleLockAspect() }
                )
            }
        } else {
            Text(
                text = "尚未选择背景图，当前画布为白色。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
