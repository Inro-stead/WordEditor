package com.wordeditor.app.ui.panels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.DocState
import com.wordeditor.app.ui.components.PanelCard
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.ui.theme.EditorPalette
import com.wordeditor.app.viewmodel.EditorViewModel
import kotlin.math.roundToInt

/**
 * 背景图面板（模块 1）：
 * B-1 相册选取（Photo Picker）、B-2 文件导入（SAF）、
 * B-4/B-5 变换说明与缩放模式、B-7 变换自动持久化（ViewModel）。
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
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        SectionLabel("背景来源")
        PanelCard {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = {
                        try {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } catch (_: Exception) {
                            filePicker.launch(arrayOf("image/*"))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = EditorPalette.InkPrimary,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "从相册选取",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                }
                Surface(
                    onClick = { filePicker.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(12.dp),
                    color = EditorPalette.CardSurface,
                    border = BorderStroke(0.75.dp, EditorPalette.Hairline),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "从文件导入",
                        style = MaterialTheme.typography.labelLarge,
                        color = EditorPalette.InkPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                }
            }

            // 导入进度条（复制 0..70% → 解码 70..100%）
            AnimatedVisibility(
                visible = vm.bgLoading,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    if (vm.bgProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { vm.bgProgress },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = EditorPalette.InkPrimary,
                            trackColor = EditorPalette.PillTrack,
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = EditorPalette.InkPrimary,
                            trackColor = EditorPalette.PillTrack,
                            strokeCap = StrokeCap.Round
                        )
                    }
                    Text(
                        text = buildString {
                            append(vm.bgStage)
                            if (vm.bgProgress > 0f) append("  ${(vm.bgProgress * 100).roundToInt()}%")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EditorPalette.InkSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            // 导入失败提示
            AnimatedVisibility(visible = vm.bgError != null) {
                Text(
                    text = vm.bgError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorPalette.SealError,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        val bg = vm.bgBitmap
        if (doc.background.hasImage && bg != null) {
            SectionLabel("当前背景")
            PanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = bg.asImageBitmap(),
                        contentDescription = "背景图缩略图",
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "缩放 ${"%.2f".format(doc.background.scale)}x · 旋转 ${doc.background.rotation.roundToInt()}°",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = EditorPalette.InkPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "在上方画布双指缩放旋转，单指拖动",
                            style = MaterialTheme.typography.bodySmall,
                            color = EditorPalette.InkSecondary
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = vm::resetBackgroundTransform,
                        shape = CircleShape,
                        color = EditorPalette.CardSurface,
                        border = BorderStroke(0.75.dp, EditorPalette.Hairline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "重置变换",
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorPalette.InkPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    Surface(
                        onClick = vm::removeBackground,
                        shape = CircleShape,
                        color = EditorPalette.SealError.copy(alpha = 0.10f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "移除背景",
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorPalette.SealError,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }

            SectionLabel("构图约束")
            PanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "锁定比例（铺满画布）",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = EditorPalette.InkPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "开启时等比覆盖不留白边；关闭后可自由缩放",
                            style = MaterialTheme.typography.bodySmall,
                            color = EditorPalette.InkSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = doc.background.lockAspect,
                        onCheckedChange = { vm.toggleLockAspect() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EditorPalette.InkPrimary,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = EditorPalette.HandleIdle,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
            PanelCard {
                Text(
                    text = "当前使用素白宣纸底色，可从相册或文件选取背景图片进行装裱。",
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorPalette.InkSecondary
                )
            }
        }
    }
}
