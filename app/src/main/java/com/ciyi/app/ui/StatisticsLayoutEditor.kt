package com.ciyi.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ciyi.app.data.StatisticsModule
import com.ciyi.app.data.StatisticsPreferences
import kotlin.math.abs

internal val StatisticsModule.customizationLabel: String
    get() = when (this) {
        StatisticsModule.TODAY -> "今日"
        StatisticsModule.STREAK -> "连续天数"
        StatisticsModule.CALENDAR -> "学习日历"
        StatisticsModule.COVERAGE -> "词库覆盖"
        StatisticsModule.QUALITY -> "记忆质量"
        StatisticsModule.MILESTONES -> "里程碑"
    }

private data class StatisticsDrag(
    val rows: List<Pair<StatisticsModule, Rect>>,
    val from: Int,
    val top: Float,
    val pointerY: Float
) {
    val module get() = rows[from].first
    val origin get() = rows[from].second
    val target: Int get() = rows.indices.minBy { index ->
        val slotTop = if (index <= from) rows[index].second.top else rows[index].second.bottom - origin.height
        abs(top - slotTop)
    }
    fun moved(delta: Float, pointerDelta: Float = delta) = copy(
        top = (top + delta).coerceIn(rows.first().second.top, rows.last().second.bottom - origin.height),
        pointerY = pointerY + pointerDelta
    )
}

@Composable
internal fun StatisticsLayoutEditor(
    value: StatisticsPreferences,
    scroll: ScrollState,
    viewport: Rect,
    onChange: (StatisticsPreferences) -> Unit
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val bounds = remember { mutableMapOf<StatisticsModule, Rect>() }
    var drag by remember { mutableStateOf<StatisticsDrag?>(null) }
    var announcement by remember { mutableStateOf("尚未调整顺序") }
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val currentViewport by rememberUpdatedState(viewport)
    LaunchedEffect(drag?.module) {
        val owner = drag?.module ?: return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        while (drag?.module == owner) {
            val frame = withFrameNanos { it }
            val elapsed = ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
            lastFrame = frame
            val active = drag ?: break
            val view = currentViewport
            if (view.height <= 0f) continue
            val direction = when {
                active.pointerY < view.top + edge -> -1f
                active.pointerY > view.bottom - edge -> 1f
                else -> 0f
            }
            if (direction != 0f) {
                val consumed = scroll.scrollBy(direction * edge * 6f * elapsed)
                drag?.takeIf { it.module == owner }?.let { drag = it.moved(consumed, pointerDelta = 0f) }
            }
        }
    }
    fun move(module: StatisticsModule, target: Int) {
        val order = current.order.toMutableList()
        val from = order.indexOf(module)
        if (from < 0 || target !in order.indices) return
        if (from != target) {
            order.add(target, order.removeAt(from))
            change(current.copy(order = order))
        }
        announcement = "${module.customizationLabel}已放在第 ${target + 1} 位，共 ${order.size} 项"
    }
    Text("长按模块名称拖动排序，或使用上移、下移按钮。勾选显示模块，可全部隐藏。",
        color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
    val status = drag?.let { "正在拖动${it.module.customizationLabel}，目标第 ${it.target + 1} 位，松手完成" } ?: announcement
    Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
        value.order.forEachIndexed { index, module ->
            key(module) {
                val active = drag?.takeIf { it.module == module }
                var nameTop by remember { mutableFloatStateOf(0f) }
                val shape = RoundedCornerShape(CiyiTokens.Radius.medium)
                Box(Modifier.fillMaxWidth().zIndex(if (active != null) 1f else 0f)
                    .onGloballyPositioned { coordinates ->
                        bounds[module] = Rect(coordinates.positionInParent(),
                            Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat()))
                    }) {
                    Row(Modifier.fillMaxWidth()
                        .graphicsLayer { translationY = active?.let { it.top - it.origin.top } ?: 0f }
                        .background(CiyiSurface, shape)
                        .border(CiyiTokens.Size.hairline, if (active != null || drag?.target == index) CiyiAccent else CiyiHairline, shape)
                        .padding(horizontal = CiyiTokens.Spacing.xs, vertical = CiyiTokens.Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = module !in value.hidden, onCheckedChange = { visible ->
                            change(current.copy(hidden = if (visible) current.hidden - module else current.hidden + module))
                        }, modifier = Modifier.size(CiyiTokens.Size.touchTarget).semantics { contentDescription = "显示${module.customizationLabel}" },
                            colors = CheckboxDefaults.colors(checkedColor = CiyiAccent,
                                uncheckedColor = CiyiInkSoft, checkmarkColor = CiyiBg))
                        Column(Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget)
                            .onGloballyPositioned { nameTop = it.positionInRoot().y }
                            .semantics(mergeDescendants = true) {
                                contentDescription = "${module.customizationLabel}，长按排序"
                                stateDescription = if (active != null) "正在拖动，目标第 ${active.target + 1} 位"
                                    else "第 ${index + 1} 位，共 ${value.order.size} 项"
                            }
                            .pointerInput(module) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { point ->
                                        val rows = current.order.mapNotNull { item -> bounds[item]?.let { item to it } }
                                        val from = rows.indexOfFirst { it.first == module }
                                        if (drag == null && rows.size == current.order.size && from >= 0) {
                                            drag = StatisticsDrag(rows, from, rows[from].second.top, nameTop + point.y)
                                        }
                                    },
                                    onDrag = { event, amount ->
                                        drag?.takeIf { it.module == module }?.let {
                                            event.consume()
                                            drag = it.moved(amount.y)
                                        }
                                    },
                                    onDragEnd = {
                                        drag?.takeIf { it.module == module }?.let {
                                            if (current.order == it.rows.map { row -> row.first }) move(module, it.target)
                                            else announcement = "顺序已改变，本次拖动已取消"
                                            drag = null
                                        }
                                    },
                                    onDragCancel = {
                                        if (drag?.module == module) {
                                            drag = null
                                            announcement = "拖动已取消，顺序未改变"
                                        }
                                    }
                                )
                            }, verticalArrangement = Arrangement.Center) {
                            Text(module.customizationLabel, color = CiyiInk)
                            Text("长按排序", color = CiyiInkSoft, style = MaterialTheme.typography.bodySmall)
                        }
                        StatisticsMoveButton("↑", "上移${module.customizationLabel}", index > 0 && drag == null) {
                            move(module, index - 1)
                        }
                        StatisticsMoveButton("↓", "下移${module.customizationLabel}", index < value.order.lastIndex && drag == null) {
                            move(module, index + 1)
                        }
                    }
                }
            }
        }
    }
    if (value.hidden.containsAll(value.order)) {
        Text("所有模块均已隐藏；保存后统计页将不显示这些模块。可随时回来重新勾选。",
            color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StatisticsMoveButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    // 48dp 是触摸下限，不是字形上限：IconButton 内部写死 size(48.dp)，外部改 sizeIn 压不住它，
    // 2.08× 的 titleLarge 行盒仍被夹成 132px、箭头下缘整片削掉。这里自己摆一个可生长的盒。
    Box(
        modifier = Modifier
            .sizeIn(minWidth = CiyiTokens.Size.touchTarget, minHeight = CiyiTokens.Size.touchTarget)
            .clip(CircleShape)
            .semantics { contentDescription = description; role = Role.Button }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol,
            style = MaterialTheme.typography.titleLarge,
            color = if (enabled) CiyiInk else CiyiInkSoft.copy(alpha = CiyiTokens.Alpha.disabled))
    }
}
