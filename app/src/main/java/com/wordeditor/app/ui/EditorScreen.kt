package com.wordeditor.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wordeditor.app.data.DocState
import com.wordeditor.app.engine.LayoutEngine
import com.wordeditor.app.ui.panels.BackgroundPanel
import com.wordeditor.app.ui.panels.ExportPanel
import com.wordeditor.app.ui.panels.TextPanel
import com.wordeditor.app.ui.theme.WordEditorTheme
import com.wordeditor.app.viewmodel.EditorViewModel

@Composable
fun EditorScreen(vm: EditorViewModel = viewModel()) {
    WordEditorTheme {
        val doc by vm.doc.collectAsState()
        var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 文字 / 1 背景 / 2 导出

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 顶部栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "文字排版",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { activeTab = 2 }) {
                    Text("导出")
                }
            }

            // 画布预览（可滚动查看溢出内容）
            CanvasPreview(
                doc = doc,
                vm = vm,
                gesturesEnabled = activeTab == 1,
                modifier = Modifier.weight(1f)
            )

            // 底部面板
            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("文字") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("背景") })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("导出") })
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                when (activeTab) {
                    0 -> TextPanel(doc, vm)
                    1 -> BackgroundPanel(doc, vm)
                    2 -> ExportPanel(doc, vm)
                }
            }
        }
    }
}

@Composable
private fun CanvasPreview(
    doc: DocState,
    vm: EditorViewModel,
    gesturesEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    // 渲染与导出同一路径；key 为 (doc, bgBitmap) 结构相等，输入不变则不重渲
    val render = remember(doc, vm.bgBitmap) {
        LayoutEngine.render(doc, vm.bgBitmap, dynamicHeight = true)
    }
    val overflow = render.textHeight > 0 && LayoutEngine.overflowsCanvas(doc, render.textHeight)
    var previewSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { previewSize = it }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                bitmap = render.bitmap.asImageBitmap(),
                contentDescription = "排版画布预览",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )
        }

        // 背景变换手势层（仅在背景标签页且有背景图时启用）
        if (gesturesEnabled && doc.background.hasImage) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            if (previewSize.width > 0) {
                                val factor = LayoutEngine.CANVAS_W / previewSize.width.toFloat()
                                vm.onBackgroundGesture(zoom, rotation, pan.x * factor, pan.y * factor)
                            }
                        }
                    }
            )
        }

        // 溢出提示（P0 单图导出裁剪；长图导出为 P1）
        if (overflow) {
            Text(
                text = "文字超出画布，已可滚动查看；单张导出仅包含画布范围",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
