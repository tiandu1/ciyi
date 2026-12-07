package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ciyi.app.data.StatisticsModule

@Composable
internal fun StatisticsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenHistoryDay: (Long) -> Unit,
    onOpenAchievements: () -> Unit,
) {
    val settings = vm.settings
    val preferences = remember(settings.statistics) { settings.statistics.normalized() }
    val modules = remember(preferences.order, preferences.hidden) {
        preferences.order.filterNot { it in preferences.hidden }
    }
    val bank = vm.currentBank
    val report = vm.statisticsReport
    val error = vm.statsError
    var customizing by rememberSaveable { mutableStateOf(false) }
    var qualityExpanded by rememberSaveable(preferences.qualityExpanded) {
        mutableStateOf(preferences.qualityExpanded)
    }
    var selectedEpochDay by rememberSaveable(bank?.id, settings.dayBoundaryHour, settings.coreOnly) {
        mutableStateOf<Long?>(null)
    }

    DisposableEffect(vm) {
        vm.loadStats()
        onDispose { vm.closeStatistics() }
    }

    Column(Modifier.fillMaxSize().background(CiyiBg).navigationBarsPadding()) {
        ScreenHeader(
            title = "学习统计",
            subtitle = (bank?.name ?: "未选择词库") + if (settings.coreOnly) " · 仅核心词" else "",
            onBack = onBack,
            responsiveTrailing = true,
            trailing = {
                Row {
                    TextButton(onClick = onOpenAchievements, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                        Text("徽章", color = CiyiAccent)
                    }
                    TextButton(onClick = { customizing = true }, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                        Text("自定义", color = CiyiAccent)
                    }
                }
            }
        )
        when {
            bank == null -> StatisticsState(
                title = "还没有选择词库",
                detail = "返回选择或导入一个词库后，即可查看学习统计。",
                modifier = Modifier.weight(1f),
                actionLabel = "返回选择词库",
                onAction = onBack
            )
            modules.isEmpty() -> StatisticsState(
                title = "所有统计模块已隐藏",
                detail = "数据仍然保留。在「自定义」中重新开启想看的模块。",
                modifier = Modifier.weight(1f),
                actionLabel = "自定义统计",
                onAction = { customizing = true }
            )
            vm.statsLoading -> StatisticsState(
                title = "正在统计…",
                detail = "正在读取本机学习记录。",
                modifier = Modifier.weight(1f),
                loading = true
            )
            error != null -> StatisticsState(
                title = "统计暂时不可用",
                detail = error.ifBlank { "读取本机记录失败，请重试。" },
                modifier = Modifier.weight(1f),
                actionLabel = "重试",
                onAction = { vm.loadStats() }
            )
            report == null -> StatisticsState(
                title = "尚未载入统计",
                detail = "可重新读取本机记录。无记录时词数与次数为零，缺失时长显示为未记录。",
                modifier = Modifier.weight(1f),
                actionLabel = "载入统计",
                onAction = { vm.loadStats() }
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = CiyiTokens.Spacing.lg, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                items(modules, key = { "statistics-${it.name}" }) { module ->
                    when (module) {
                        StatisticsModule.TODAY -> StatisticsToday(
                            report = report,
                            progress = vm.dailyProgress,
                            compensation = vm.compensation,
                            preferences = preferences,
                            bankName = bank.name
                        )
                        StatisticsModule.STREAK -> StatisticsStreak(
                            progress = vm.dailyProgress,
                            preferences = preferences,
                            onMakeup = { vm.addMakeup(it) },
                            onUnmakeup = { vm.removeMakeup(it) }
                        )
                        StatisticsModule.CALENDAR -> StatisticsCalendar(
                            days = report.days,
                            preferences = preferences,
                            onOpenDay = { selectedEpochDay = it }
                        )
                        StatisticsModule.COVERAGE -> StatisticsCoverageModule(
                            coverage = vm.statisticsCoverage,
                            preferences = preferences
                        )
                        StatisticsModule.MILESTONES -> StatisticsMilestones(report.lifetimeWords)
                        StatisticsModule.QUALITY -> StatisticsQuality(
                            report = report,
                            preferences = preferences,
                            expanded = qualityExpanded,
                            onExpandedChange = { qualityExpanded = it }
                        )
                    }
                }
                // 挑战徽章不进可自定义模块系统（避免牵动里程碑 legacy 断言）；仅在挑战开启时固定追加一张卡。
                if (vm.challengeProgress?.inactive == false) {
                    item(key = "statistics-challenge") { StatisticsChallenge(vm.challengeProgress) }
                }
                // 语境回忆汇总同样不进可自定义模块系统（避免牵动 6 模块的 order/hidden 序列化断言）；有数据才追加一张卡。
                if (report.contextRecall.events > 0) {
                    item(key = "statistics-context-recall") { StatisticsContextRecall(report.contextRecall) }
                }
            }
        }
    }

    if (customizing) {
        StatisticsCustomization(
            value = preferences,
            boundaryHour = settings.dayBoundaryHour,
            onSave = { value, boundary ->
                vm.updateSettings { it.copy(statistics = value, dayBoundaryHour = boundary) }
                customizing = false
            },
            onDismiss = { customizing = false }
        )
    }
    if (!vm.statsLoading && error == null && bank != null && !customizing) {
        report?.days?.firstOrNull { it.epochDay == selectedEpochDay }?.let { day ->
            StatisticsDayDialog(
                day = day,
                bankName = bank.name,
                coreOnly = settings.coreOnly,
                boundaryHour = settings.dayBoundaryHour,
                onOpenHistoryDay = onOpenHistoryDay,
                onDismiss = { selectedEpochDay = null }
            )
        }
    }
}

@Composable
private fun StatisticsState(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    CiyiState(
        title = title,
        detail = detail,
        modifier = modifier,
        loading = loading,
        actionLabel = actionLabel,
        onAction = onAction
    )
}
