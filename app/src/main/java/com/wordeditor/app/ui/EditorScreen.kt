package com.wordeditor.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wordeditor.app.data.DocState
import com.wordeditor.app.engine.LayoutEngine
import com.wordeditor.app.ui.panels.BackgroundPanel
import com.wordeditor.app.ui.panels.ExportPanel
import com.wordeditor.app.ui.panels.TextPanel
import com.wordeditor.app.ui.theme.EditorPalette
import com.wordeditor.app.ui.theme.WordEditorTheme
import com.wordeditor.app.viewmodel.EditorViewModel
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 可拖动编辑栏的三档停靠位置 */
private enum class SheetDetent {
    COLLAPSED,  // 收起态：仅保留拖动条 + 底部胶囊标签栏，最大化展示画布
    HALF,       // 半展开：画布预览与参数编辑黄金分割
    EXPANDED    // 全展开：大空间专注输入长文、调整字体与边距
}

private val TabTitles = listOf("文字", "背景")

@Composable
fun EditorScreen(vm: EditorViewModel = viewModel()) {
    WordEditorTheme {
        val doc by vm.doc.collectAsState()
        var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 文字 / 1 背景
        var immersivePreview by rememberSaveable { mutableStateOf(false) }
        var showExport by rememberSaveable { mutableStateOf(false) }
        var currentDetent by rememberSaveable { mutableStateOf(SheetDetent.COLLAPSED) }

        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(EditorPalette.PaperBackground)
        ) {
            val totalHeightPx = with(density) { maxHeight.toPx() }
            val topBarHeightDp = 52.dp
            val navBottomPx = with(density) { navBottomDp.toPx() }

            // 三档停靠高度（像素）
            val collapsedHeightPx = with(density) { 92.dp.toPx() } + navBottomPx
            val halfHeightPx = (totalHeightPx * 0.46f).coerceAtLeast(collapsedHeightPx + with(density) { 180.dp.toPx() })
            val expandedHeightPx = (totalHeightPx * 0.80f).coerceAtLeast(halfHeightPx + with(density) { 120.dp.toPx() })

            fun detentHeight(detent: SheetDetent): Float = when (detent) {
                SheetDetent.COLLAPSED -> collapsedHeightPx
                SheetDetent.HALF -> halfHeightPx
                SheetDetent.EXPANDED -> expandedHeightPx
            }

            val sheetHeightPx = remember { Animatable(detentHeight(currentDetent)) }
            var isDragging by remember { mutableStateOf(false) }

            // 屏幕尺寸变化（如旋转/分屏）时同步停靠高度
            LaunchedEffect(totalHeightPx, navBottomPx) {
                if (!isDragging) {
                    sheetHeightPx.snapTo(detentHeight(currentDetent))
                }
            }

            fun animateToDetent(target: SheetDetent) {
                currentDetent = target
                scope.launch {
                    sheetHeightPx.animateTo(
                        targetValue = detentHeight(target),
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }

            fun toggleParams() {
                animateToDetent(
                    if (currentDetent == SheetDetent.COLLAPSED) SheetDetent.HALF else SheetDetent.COLLAPSED
                )
            }

            // 编辑栏直接叠放在画布之上，画布底部仅保留导航栏留白
            val targetCanvasBottomDp = navBottomDp + 24.dp
            val canvasTopPadding by animateDpAsState(
                targetValue = if (immersivePreview) 16.dp else topBarHeightDp,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                label = "canvasTopPadding"
            )

            // 1. 宣纸画廊式画布预览层
            CanvasStage(
                doc = doc,
                vm = vm,
                gesturesEnabled = !immersivePreview && activeTab == 1,
                immersive = immersivePreview,
                onExitImmersive = { immersivePreview = false },
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = canvasTopPadding, bottom = targetCanvasBottomDp)
            )

            // 2. 顶部极简浮空栏（参考「一言」留白排版）
            AnimatedVisibility(
                visible = !immersivePreview,
                enter = fadeIn(tween(220)) + slideInVertically(
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { -it / 2 }
                ),
                exit = fadeOut(tween(180)) + slideOutVertically(
                    animationSpec = tween(180),
                    targetOffsetY = { -it / 2 }
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                TopMinimalBar(
                    charCount = doc.text.length,
                    onToggleImmersive = { immersivePreview = true },
                    onQuickExport = { showExport = true },
                    modifier = Modifier.height(topBarHeightDp)
                )
            }

            // 3. 沉浸预览态下的底部轻盈返回胶囊
            AnimatedVisibility(
                visible = immersivePreview,
                enter = fadeIn(tween(260)) + slideInVertically(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it }
                ),
                exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBottomDp + 24.dp)
            ) {
                Surface(
                    onClick = { immersivePreview = false },
                    shape = CircleShape,
                    color = EditorPalette.InkPrimary.copy(alpha = 0.88f),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = "轻触返回编辑",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }

            // 4. 可自由拖动的底部编辑栏（三档弹性吸附 + 实时跟随）
            AnimatedVisibility(
                visible = !immersivePreview,
                enter = fadeIn(tween(220)) + slideInVertically(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it }
                ),
                exit = fadeOut(tween(180)) + slideOutVertically(
                    animationSpec = tween(200),
                    targetOffsetY = { it }
                ),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val sheetHeightDp = with(density) { sheetHeightPx.value.toDp() }
                val progress = ((sheetHeightPx.value - collapsedHeightPx) /
                    (halfHeightPx - collapsedHeightPx).coerceAtLeast(1f)).coerceIn(0f, 1f)

                val handleWidth by animateDpAsState(
                    targetValue = if (isDragging) 52.dp else 38.dp,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                    label = "handleWidth"
                )
                val handleColor by animateColorAsState(
                    targetValue = if (isDragging) EditorPalette.HandleActive else EditorPalette.HandleIdle,
                    animationSpec = tween(160),
                    label = "handleColor"
                )
                val sheetElevation by animateDpAsState(
                    targetValue = if (isDragging) 20.dp else 12.dp,
                    animationSpec = tween(160),
                    label = "sheetElevation"
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .height(sheetHeightDp),
                    shape = RoundedCornerShape(26.dp),
                    color = EditorPalette.CardSurface,
                    shadowElevation = sheetElevation,
                    border = BorderStroke(0.75.dp, EditorPalette.Hairline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = navBottomDp)
                    ) {
                        // 拖动把手 + 胶囊导航区（整块顶部区域均支持顺滑上下拖动）
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(collapsedHeightPx, halfHeightPx, expandedHeightPx) {
                                    val velocityTracker = VelocityTracker()
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            velocityTracker.resetTracking()
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            scope.launch {
                                                // 向上拖 dragAmount < 0 -> 增高；越界时加入阻尼感
                                                val rawNext = sheetHeightPx.value - dragAmount
                                                val damped = when {
                                                    rawNext < collapsedHeightPx ->
                                                        collapsedHeightPx - (collapsedHeightPx - rawNext) * 0.22f
                                                    rawNext > expandedHeightPx ->
                                                        expandedHeightPx + (rawNext - expandedHeightPx) * 0.22f
                                                    else -> rawNext
                                                }
                                                sheetHeightPx.snapTo(damped)
                                            }
                                        },
                                        onDragEnd = {
                                            isDragging = false
                                            val vy = velocityTracker.calculateVelocity().y // 向上滑动为负
                                            val h = sheetHeightPx.value
                                            val target = when {
                                                vy < -700f -> when (currentDetent) {
                                                    SheetDetent.COLLAPSED -> SheetDetent.HALF
                                                    SheetDetent.HALF, SheetDetent.EXPANDED -> SheetDetent.EXPANDED
                                                }
                                                vy > 700f -> when (currentDetent) {
                                                    SheetDetent.EXPANDED -> SheetDetent.HALF
                                                    SheetDetent.HALF, SheetDetent.COLLAPSED -> SheetDetent.COLLAPSED
                                                }
                                                else -> {
                                                    val detents = listOf(
                                                        SheetDetent.COLLAPSED to collapsedHeightPx,
                                                        SheetDetent.HALF to halfHeightPx,
                                                        SheetDetent.EXPANDED to expandedHeightPx
                                                    )
                                                    detents.minBy { abs(it.second - h) }.first
                                                }
                                            }
                                            animateToDetent(target)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                            animateToDetent(currentDetent)
                                        }
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // 拖动把手（双击可在收起态 / 半展开间切换）
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        detectTapGestures(onDoubleTap = { toggleParams() })
                                    }
                                    .padding(top = 10.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(handleWidth)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(handleColor)
                                )
                            }

                            // 极简滑动胶囊标签栏
                            FloatingTabBar(
                                titles = TabTitles,
                                selectedIndex = activeTab,
                                onSelect = { index -> activeTab = index },
                                onDoubleTap = { toggleParams() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 12.dp)
                            )
                        }

                        if (progress > 0.04f) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = EditorPalette.Hairline.copy(alpha = progress)
                            )

                            // 编辑面板内容区（随拖动渐隐渐现 + 标签切换弹性过渡）
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .graphicsLayer { alpha = progress }
                            ) {
                                AnimatedContent(
                                    targetState = activeTab,
                                    transitionSpec = {
                                        (fadeIn(tween(220)) + slideInVertically(
                                            animationSpec = spring(
                                                dampingRatio = 0.85f,
                                                stiffness = Spring.StiffnessMediumLow
                                            ),
                                            initialOffsetY = { it / 16 }
                                        )) togetherWith fadeOut(tween(140))
                                    },
                                    label = "panelSwitch"
                                ) { tab ->
                                    when (tab) {
                                        0 -> TextPanel(doc, vm)
                                        else -> BackgroundPanel(doc, vm)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showExport) {
                Dialog(onDismissRequest = { showExport = false }) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = EditorPalette.CardSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp)
                    ) {
                        Column(Modifier.padding(top = 16.dp)) {
                            Text(
                                "导出设置",
                                style = MaterialTheme.typography.titleMedium,
                                color = EditorPalette.InkPrimary,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            ExportPanel(doc, vm)
                        }
                    }
                }
            }
        }
    }
}

/** 顶部极简浮空标题栏 */
@Composable
private fun TopMinimalBar(
    charCount: Int,
    onToggleImmersive: () -> Unit,
    onQuickExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "文字排版",
                style = MaterialTheme.typography.titleMedium,
                color = EditorPalette.InkPrimary
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = EditorPalette.PillTrack.copy(alpha = 0.8f)
            ) {
                Text(
                    text = "$charCount 字",
                    style = MaterialTheme.typography.labelSmall,
                    color = EditorPalette.InkSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // 沉浸预览按钮
        Surface(
            onClick = onToggleImmersive,
            shape = CircleShape,
            color = EditorPalette.CardSurface.copy(alpha = 0.85f),
            border = BorderStroke(0.75.dp, EditorPalette.Hairline)
        ) {
            Text(
                text = "预览",
                style = MaterialTheme.typography.labelMedium,
                color = EditorPalette.InkSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        Spacer(Modifier.width(8.dp))

        // 快捷导出按钮
        Surface(
            onClick = onQuickExport,
            shape = CircleShape,
            color = EditorPalette.InkPrimary
        ) {
            Text(
                text = "导出",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

/** 底部编辑栏内的弹性滑动胶囊 Tab 栏 */
@Composable
private fun FloatingTabBar(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .height(42.dp)
            .clip(CircleShape)
            .background(EditorPalette.PillTrack)
            .padding(3.dp)
    ) {
        val tabWidth = maxWidth / titles.size
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.8f,
                stiffness = Spring.StiffnessMedium
            ),
            label = "tabPillOffset"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 2.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.1f),
                    spotColor = Color.Black.copy(alpha = 0.1f)
                )
                .clip(CircleShape)
                .background(EditorPalette.CardSurface)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            titles.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) EditorPalette.InkPrimary else EditorPalette.InkSecondary,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "tabTextColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .pointerInput(index) {
                            detectTapGestures(
                                onTap = { onSelect(index) },
                                onDoubleTap = {
                                    onSelect(index)
                                    onDoubleTap()
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = textColor
                    )
                }
            }
        }
    }
}

/** 宣纸画廊式画布预览舞台 */
@Composable
private fun CanvasStage(
    doc: DocState,
    vm: EditorViewModel,
    gesturesEnabled: Boolean,
    immersive: Boolean,
    onExitImmersive: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 渲染与导出同一路径；key 为 (doc, bgBitmap) 结构相等，输入不变则不重渲
    val render = remember(doc, vm.bgBitmap) {
        LayoutEngine.render(doc, vm.bgBitmap, dynamicHeight = true)
    }
    val overflow = render.textHeight > 0 && LayoutEngine.overflowsCanvas(doc, render.textHeight)
    var previewSize by remember { mutableStateOf(IntSize.Zero) }

    val horizontalPad by animateDpAsState(
        targetValue = if (immersive) 14.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "stagePad"
    )
    val cardScale by animateFloatAsState(
        targetValue = if (immersive) 1f else 0.99f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "cardScale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (immersive) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures { onExitImmersive() }
                    }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = horizontalPad, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        // 卡片式画布容器（柔和阴影 + 圆角装裱感）
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .onSizeChanged { previewSize = it },
            shape = RoundedCornerShape(16.dp),
            color = EditorPalette.CardSurface,
            shadowElevation = if (immersive) 14.dp else 8.dp,
            border = BorderStroke(0.75.dp, EditorPalette.Hairline)
        ) {
            Box {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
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
            }
        }

        // 底部轻盈提示胶囊（背景手势指引 / 超出单屏提示）
        val showBgHint = gesturesEnabled && doc.background.hasImage
        val showOverflowHint = !immersive && overflow && !showBgHint

        AnimatedVisibility(
            visible = showBgHint || showOverflowHint,
            enter = fadeIn(tween(200)) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = EditorPalette.InkPrimary.copy(alpha = 0.78f),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = if (showBgHint) {
                        "双指缩放旋转 · 单指拖动背景"
                    } else {
                        "内容超出单屏可滚动 · 建议长图导出"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
