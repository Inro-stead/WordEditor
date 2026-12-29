package com.wordeditor.app.ui.panels

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wordeditor.app.data.DocState
import com.wordeditor.app.data.ExportFormat
import com.wordeditor.app.ui.components.PanelCard
import com.wordeditor.app.ui.components.SectionLabel
import com.wordeditor.app.ui.components.Segmented
import com.wordeditor.app.ui.theme.EditorPalette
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
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        SectionLabel("导出规格")
        PanelCard {
            Segmented(
                options = listOf(ExportMode.SINGLE, ExportMode.LONG),
                labels = listOf("单张图片", "长图模式"),
                selected = mode,
                onSelect = { mode = it }
            )

            AnimatedVisibility(
                visible = !long,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Segmented(
                        options = listOf(ExportFormat.PNG, ExportFormat.JPG),
                        labels = listOf("PNG 无损", "JPG 压缩"),
                        selected = format,
                        onSelect = { format = it }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = if (long) {
                    "宽度 1080px，高度随内容完整延伸（PNG 无损）；背景图仅覆盖首屏，延伸区为素白底。"
                } else {
                    "固定 1080×1440（3:4，1x）单屏导出；超出画布的文字请切换至长图模式。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = EditorPalette.InkSecondary
            )
        }

        SectionLabel(if (long) "生成长图" else "生成图片")
        PanelCard {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = {
                        if (!vm.exporting) {
                            vm.exportToGallery(context, format, long) { ok ->
                                Toast.makeText(
                                    context,
                                    if (ok) "已保存到相册（Pictures/WordEditor）" else "保存失败",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (vm.exporting) EditorPalette.HandleIdle else EditorPalette.InkPrimary,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (vm.exporting) "导出中…"
                        else if (long) "保存长图"
                        else "保存到相册",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp)
                    )
                }
                Surface(
                    onClick = {
                        if (!vm.exporting) {
                            vm.exportShare(context, format, long) { ok ->
                                if (!ok) Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = EditorPalette.CardSurface,
                    border = BorderStroke(0.75.dp, EditorPalette.Hairline),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (long) "分享长图" else "分享图片",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (vm.exporting) EditorPalette.InkTertiary else EditorPalette.InkPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp)
                    )
                }
            }

            // 导出进度条（O-4：长图分块渲染时按块更新百分比）
            AnimatedVisibility(
                visible = vm.exporting,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    if (vm.exportProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { vm.exportProgress },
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
                            append(vm.exportStage)
                            if (vm.exportProgress > 0f) append("  ${(vm.exportProgress * 100).roundToInt()}%")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EditorPalette.InkSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }
}
