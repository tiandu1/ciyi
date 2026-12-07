package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import com.ciyi.app.data.CalendarMetric
import com.ciyi.app.data.CoveragePreset
import com.ciyi.app.data.StatisticsModule
import com.ciyi.app.data.StatisticsPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatisticsCustomization(
    value: StatisticsPreferences,
    boundaryHour: Int,
    onSave: (StatisticsPreferences, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by rememberSaveable(stateSaver = Saver<StatisticsPreferences, String>(
        save = { it.encode() }, restore = { StatisticsPreferences.decode(it) }
    )) { mutableStateOf(value.normalized()) }
    var dayBoundary by rememberSaveable { mutableIntStateOf(boundaryHour) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var submitted by remember { mutableStateOf(false) }
    val tabs = listOf("布局") + StatisticsModule.values().map { it.customizationLabel }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        val dialogView = LocalView.current
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        SideEffect {
            val dialogWindow = (dialogView.parent as? android.view.Window)
                ?: (dialogView.context as? android.app.Activity)?.window
            dialogWindow?.let { w ->
                WindowCompat.getInsetsController(w, dialogView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        Box(Modifier.fillMaxSize().background(CiyiBg).safeDrawingPadding(), Alignment.Center) {
            Surface(Modifier.widthIn(max = 640.dp).fillMaxSize(), color = CiyiBg, contentColor = CiyiInk) {
                Column {
                    Text("自定义统计", Modifier.padding(CiyiTokens.Spacing.lg), style = MaterialTheme.typography.titleLarge)
                    PrimaryScrollableTabRow(tab, containerColor = CiyiBg, contentColor = CiyiInk, edgePadding = 8.dp) {
                        tabs.forEachIndexed { index, title ->
                            Tab(selected = tab == index, onClick = { tab = index },
                                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget), text = { Text(title) })
                        }
                    }
                    key(tab) {
                        val scroll = rememberScrollState()
                        var viewport by remember { mutableStateOf(Rect.Zero) }
                        Column(Modifier.weight(1f).fillMaxWidth()
                            .onGloballyPositioned { viewport = it.boundsInRoot() }
                            .verticalScroll(scroll).padding(CiyiTokens.Spacing.lg), verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
                            Text("仅保存后生效；取消或返回将放弃修改。", color = CiyiInkSoft,
                                style = MaterialTheme.typography.bodyMedium)
                            if (tab == 0) {
                                StatisticsLayoutEditor(draft, scroll, viewport) { draft = it }
                                TextButton(onClick = { draft = StatisticsPreferences() },
                                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                                    Text("恢复默认布局", color = CiyiInk)
                                }
                                Text("重置模块顺序、显隐与各项设置，不更改一天分界。", color = CiyiInkSoft,
                                    style = MaterialTheme.typography.bodyMedium)
                            } else {
                                val module = StatisticsModule.values()[tab - 1]
                                if (module in draft.hidden) Text("此模块已隐藏，仍可编辑选项；显示请到布局。", color = CiyiInkSoft)
                                StatisticsModuleOptions(module, draft, dayBoundary, { draft = it }, { dayBoundary = it })
                            }
                        }
                    }
                    HorizontalDivider(color = CiyiHairline)
                    Row(Modifier.fillMaxWidth().padding(horizontal = CiyiTokens.Spacing.lg, vertical = CiyiTokens.Spacing.sm),
                        horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                            Text("取消", color = CiyiInkSoft)
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(enabled = !submitted, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget), onClick = {
                            if (!submitted) {
                                submitted = true
                                onSave(draft, dayBoundary)
                                onDismiss()
                            }
                        }) { Text("保存", color = CiyiAccent) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsModuleOptions(
    module: StatisticsModule,
    draft: StatisticsPreferences,
    boundaryHour: Int,
    change: (StatisticsPreferences) -> Unit,
    changeBoundary: (Int) -> Unit
) {
    when (module) {
        StatisticsModule.TODAY -> {
            StatisticsToggle("新词", draft.todayNew) { change(draft.copy(todayNew = it)) }
            StatisticsToggle("复习", draft.todayReview) { change(draft.copy(todayReview = it)) }
            StatisticsToggle("拼写", draft.todaySpelling) { change(draft.copy(todaySpelling = it)) }
            StatisticsToggle("有效学习时长", draft.todayTime) { change(draft.copy(todayTime = it)) }
            StatisticsToggle("漏学补偿", draft.todayCompensation) { change(draft.copy(todayCompensation = it)) }
            StatisticsToggle("复习预测", draft.todayForecast) { change(draft.copy(todayForecast = it)) }
        }
        StatisticsModule.STREAK -> {
            StatisticsToggle("最长连续天数", draft.streakBest) { change(draft.copy(streakBest = it)) }
            StatisticsToggle("剩余补签额度", draft.streakQuota) { change(draft.copy(streakQuota = it)) }
        }
        StatisticsModule.CALENDAR -> {
            StatisticsChoices("显示周数", draft.calendarWeeks, listOf(8, 12, 26).map { it to "$it 周" }) {
                change(draft.copy(calendarWeeks = it))
            }
            StatisticsChoices("日历指标", draft.calendarMetric, listOf(
                CalendarMetric.WORDS to "不同单词数", CalendarMetric.ATTEMPTS to "学习次数（含拼写）", CalendarMetric.TIME to "有效时长"
            )) { change(draft.copy(calendarMetric = it)) }
            StatisticsToggle("每周从周一开始", draft.weekStartsMonday) { change(draft.copy(weekStartsMonday = it)) }
            StatisticsChoices("一天分界（共享设置）", boundaryHour, listOf(0 to "00:00", 4 to "04:00"), changeBoundary)
            if (boundaryHour !in listOf(0, 4)) {
                Text("当前分界为 $boundaryHour:00，未选择新时间前将保留。", color = CiyiInkSoft)
            }
            Text("影响应用内按天归属的统计与达标口径；仅保存后生效，不会添加提醒。", color = CiyiInkSoft,
                style = MaterialTheme.typography.bodyMedium)
        }
        StatisticsModule.COVERAGE -> {
            StatisticsToggle("汇总全部词库", draft.coverageAllBanks) { change(draft.copy(coverageAllBanks = it)) }
            Text("关闭时仅统计当前词库。", color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
            StatisticsChoices("覆盖阈值", draft.coveragePreset, listOf(
                CoveragePreset.STANDARD to "标准 · 21 天", CoveragePreset.SOLID to "稳固 · 30 天",
                CoveragePreset.LONG_TERM to "长期 · 60 天"
            )) { change(draft.copy(coveragePreset = it)) }
            Text("以复习间隔 ≥ ${draft.coveragePreset.days} 天作为覆盖的代理指标，不保证实际记忆或长期掌握，也不修改复习安排。",
                color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
        }
        StatisticsModule.MILESTONES -> {
            Text("在布局中开启后，显示累计 100、500、1000 个不同单词的里程碑。", color = CiyiInkSoft)
            Text("跨词库汇总全部历史中的识词与专项练习，同词只计一次；不含拼写，也不代表掌握。撤销唯一学习记录后会回退。", color = CiyiInkSoft)
            Text("仅在统计页展示，不弹窗、不发送通知，不影响每日目标。", color = CiyiInkSoft)
        }
        StatisticsModule.QUALITY -> {
            StatisticsChoices("统计范围", draft.qualityDays, listOf(7, 30, 90).map { it to "近 $it 天" }) {
                change(draft.copy(qualityDays = it))
            }
            StatisticsToggle("包含拼写记录", draft.qualitySpelling) { change(draft.copy(qualitySpelling = it)) }
            StatisticsToggle("默认展开详情", draft.qualityExpanded) { change(draft.copy(qualityExpanded = it)) }
        }
    }
}

@Composable
private fun StatisticsToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget)
        .toggleable(value = checked, role = Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null, modifier = Modifier.size(CiyiTokens.Size.touchTarget),
            colors = CheckboxDefaults.colors(checkedColor = CiyiAccent, uncheckedColor = CiyiInkSoft, checkmarkColor = CiyiBg))
        Text(label, Modifier.weight(1f).padding(vertical = CiyiTokens.Spacing.sm), color = CiyiInk)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> StatisticsChoices(title: String, selected: T, options: List<Pair<T, String>>, choose: (T) -> Unit) {
    Text(title, color = CiyiInk, style = MaterialTheme.typography.titleMedium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)
    ) {
        options.forEach { (value, label) ->
            CiyiChoiceChip(label, selected = selected == value) { choose(value) }
        }
    }
}
