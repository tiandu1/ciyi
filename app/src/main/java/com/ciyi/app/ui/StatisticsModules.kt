package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.Compensation
import com.ciyi.app.core.DailyProgress
import com.ciyi.app.data.ContextRecallSummary
import com.ciyi.app.data.StatisticsCoverage
import com.ciyi.app.data.StatisticsDay
import com.ciyi.app.data.StatisticsPreferences
import com.ciyi.app.data.StatisticsReport

@Composable
internal fun StatisticsHeading(title: String, subtitle: String? = null) {
    CiyiSectionHeading(title, subtitle)
}

@Composable
internal fun StatisticsNote(text: String, modifier: Modifier = Modifier) {
    CiyiNote(text, modifier)
}

@Composable
internal fun StatisticsPanel(content: @Composable ColumnScope.() -> Unit) {
    CiyiPanel {
        Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md), content = content)
    }
}

internal data class StatisticsMilestone(val words: Int, val reached: Boolean)

internal fun statisticsMilestones(lifetimeWords: Int): List<StatisticsMilestone> =
    listOf(100, 500, 1000).map { StatisticsMilestone(it, lifetimeWords >= it) }

@Composable
internal fun StatisticsMilestones(lifetimeWords: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
        StatisticsHeading("学习里程碑", "累计学习过 $lifetimeWords 个不同单词")
        StatisticsPanel {
            statisticsMilestones(lifetimeWords).forEach { milestone ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (milestone.reached) CiyiAccent.copy(alpha = 0.12f) else CiyiBg)
                        .padding(CiyiTokens.Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)
                ) {
                    Text("${milestone.words} 词", Modifier.weight(1f), color = CiyiInk,
                        style = MaterialTheme.typography.titleMedium)
                    Text(if (milestone.reached) "已达到" else "还差 ${milestone.words - lifetimeWords} 词",
                        Modifier.weight(1f), color = if (milestone.reached) CiyiAccent else CiyiInkSoft,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        StatisticsNote("跨词库、全部历史去重；识词与专项练习计入，拼写不计，不代表已掌握。")
        StatisticsNote("撤销唯一学习记录后会回退；重置进度不抹去仍保留的学习历史。")
    }
}

/** 语境独立回忆汇总：与整词排期解耦的义项回忆活动。无数据时整块不渲染（克制，不留空卡）。 */
@Composable
internal fun StatisticsContextRecall(summary: ContextRecallSummary) {
    if (summary.events == 0) return
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
        StatisticsHeading("语境回忆", "累计 ${summary.events} 次义项回忆，覆盖 ${summary.words} 个词")
        StatisticsPanel {
            ContextRecallStatRow("回忆事件", "${summary.events} 次")
            ContextRecallStatRow("涉及义项", "${summary.senses} 个")
            ContextRecallStatRow("涉及单词", "${summary.words} 个")
            ContextRecallStatRow("手动标记", "${summary.manualEvents} 次")
        }
        StatisticsNote("独立于整词评分与排期：评分自动产生与手动标记都计入；手动标记可在词条详情删除。")
    }
}

@Composable
private fun ContextRecallStatRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = CiyiTokens.Spacing.md, vertical = CiyiTokens.Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = CiyiInk, style = MaterialTheme.typography.titleMedium)
    }
}

/** 个人挑战徽章：未开启或无进度时整块不渲染（克制，不留空卡）。 */
@Composable
internal fun StatisticsChallenge(progress: Challenge.Progress?) {    if (progress == null || progress.inactive) return
    val state = when {
        progress.met -> "已达成"
        progress.expired -> "已结束"
        else -> "还差 ${progress.remaining} 词"
    }
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
        StatisticsHeading("个人挑战", if (progress.met) "已达成" else if (progress.expired) "未达成（窗口已过）" else "进行中")
        StatisticsPanel {
            Row(
                Modifier.fillMaxWidth().padding(CiyiTokens.Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)
            ) {
                Text("窗口内累计 ${progress.learned} / ${progress.targetWords} 词", Modifier.weight(1f),
                    color = CiyiInk, style = MaterialTheme.typography.titleMedium)
                Text(state, color = if (progress.met) CiyiAccent else CiyiInkSoft,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        StatisticsNote("自开启日起 ${progress.days} 天内累计学习（跨词库去重）；不影响打卡与连续天数。")
        StatisticsNote("在抽屉「个人挑战」开启或调整；这里只读展示，不弹窗不通知。")
    }
}

@Composable
internal fun StatisticsToday(
    report: StatisticsReport,
    progress: DailyProgress?,
    compensation: Compensation?,
    preferences: StatisticsPreferences,
    bankName: String
) {
    val today = report.days.lastOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
        StatisticsHeading("今日学习")
        StatisticsNote(
            if (progress?.activityGoalEnabled == true) {
                "每日目标 · 活动加权单位与有效时长，不是下方的当前词库次数。"
            } else {
                "每日目标 · 跨词库去重词数与有效时长，不是下方的当前词库次数。"
            }
        )
        if (progress != null) {
            GoalCard(progress, if (preferences.todayCompensation) compensation else null)
        } else {
            StatisticsNote("每日目标进度暂不可用。")
        }
        StatisticsHeading("当前词库 · $bankName", "次数按提交累计；重复学习同一个词也会累计。")
        if (today == null) {
            StatisticsNote("暂无今日明细。")
        } else {
            val metrics = remember(today, preferences.todayNew, preferences.todayReview,
                preferences.todaySpelling, preferences.todayTime) {
                buildList {
                    if (preferences.todayNew) add(TodayMetric("新学（识词）", "${today.newCount}", "次"))
                    if (preferences.todayReview) {
                        add(TodayMetric("复习（识词）", "${today.reviewCount}", "次 · 不含专项练习"))
                        add(TodayMetric("专项练习", "${today.practiceCount}", "次 · 与识词复习分开"))
                    }
                    if (preferences.todaySpelling) add(TodayMetric("拼写", "${today.spellingCount}", "次 · 独立记录"))
                    if (preferences.todayTime) {
                        add(TodayMetric("有效学习时长", statisticsTimeLabel(today.activeSeconds), "识词与专项 · 不含拼写"))
                    }
                }
            }
            if (metrics.isEmpty()) {
                StatisticsNote("今日明细指标已隐藏，可在「自定义」中开启。")
            } else {
                StatisticsTodayMetrics(metrics)
            }
            if (preferences.todayTime) {
                StatisticsNote("时长仅累计有计时的前台评分事件，单次最多 2 分钟；未记录不等于 0 秒。")
            }
        }
        if (preferences.todayForecast) {
            Forecast(report.forecast)
        }
    }
}

private data class TodayMetric(val label: String, val value: String, val unit: String)

@Composable
private fun StatisticsTodayMetrics(metrics: List<TodayMetric>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellContentPx = with(LocalDensity.current) {
            ((maxWidth - 8.dp) / 2 - MetricHorizontalPadding * 2).toPx()
        }
        val measurer = rememberTextMeasurer()
        val fontScale = LocalDensity.current.fontScale
        val captionPx = remember(metrics, measurer, fontScale) { captionWidthPx(metrics, measurer) }
        // CJK breaks anywhere, so a caption that cannot fit one half-width line would split mid-word;
        // the large value may still wrap, exactly as it did before this rule existed.
        val columns = if (maxWidth >= 320.dp && captionPx <= cellContentPx) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
            metrics.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
                    row.forEach { metric ->
                        Metric(metric.label, metric.value, metric.unit, Modifier.weight(1f))
                    }
                    if (columns == 2 && row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/*
 * Only the caption advance width matters here, and width is independent of line height, so a bare
 * TextStyle is safe for measuring even though Metric() renders with the parameter form.
 */
private fun captionWidthPx(metrics: List<TodayMetric>, measurer: TextMeasurer): Int =
    metrics.maxOf { metric ->
        maxOf(
            measurer.measure(metric.label, TextStyle(fontSize = MetricLabelFontSize, letterSpacing = MetricLabelLetterSpacing)).size.width,
            measurer.measure(metric.unit, TextStyle(fontSize = MetricUnitFontSize)).size.width
        )
    }

@Composable
internal fun StatisticsStreak(
    progress: DailyProgress?,
    preferences: StatisticsPreferences,
    onMakeup: (Long) -> Unit,
    onUnmakeup: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
        StatisticsHeading("连续打卡", "跨词库 · 按每日目标与当前业务日分界计算。")
        if (progress != null) {
            StreakCard(
                progress = progress,
                onMakeup = onMakeup,
                onUnmakeup = onUnmakeup,
                showBest = preferences.streakBest,
                showQuota = preferences.streakQuota
            )
        } else {
            StatisticsNote("连续打卡进度暂不可用。")
        }
        StatisticsNote("补签只影响打卡展示，不增加学习次数、时长，也不改变复习排期。")
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun StatisticsCoverageModule(
    coverage: List<StatisticsCoverage>,
    preferences: StatisticsPreferences
) {
    val threshold = preferences.coveragePreset.days
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
        StatisticsHeading(
            "词库覆盖",
            if (preferences.coverageAllBanks) "全部词库 · 此范围只影响覆盖模块" else "当前词库 · 当前词条归属"
        )
        StatisticsNote("三个阶段互斥：未学；已学且间隔 < $threshold 天；已学且间隔 ≥ $threshold 天。")
        StatisticsNote("「已掌握」是复习间隔的进度代理，不是记忆效果保证。")
        if (coverage.isEmpty()) {
            StatisticsPanel { StatisticsNote("此范围暂无词库覆盖数据。") }
        }
        coverage.forEach { bank ->
            androidx.compose.runtime.key(bank.bankId) {
                StatisticsPanel {
                    StatisticsHeading(bank.name, "共 ${bank.total} 词")
                    if (bank.total <= 0) {
                        StatisticsNote("此词库在当前筛选下没有词条。")
                    } else {
                        Row(
                            Modifier.fillMaxWidth().height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        ) {
                            if (bank.unlearned > 0) {
                                Spacer(Modifier.weight(bank.unlearned.toFloat()).height(8.dp).background(CiyiMuted))
                            }
                            if (bank.learning > 0) {
                                Spacer(Modifier.weight(bank.learning.toFloat()).height(8.dp).background(CiyiInkSoft))
                            }
                            if (bank.mastered > 0) {
                                Spacer(Modifier.weight(bank.mastered.toFloat()).height(8.dp).background(CiyiAccent))
                            }
                        }
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)
                        ) {
                            StatisticsNote("未学 ${bank.unlearned} 词")
                            StatisticsNote("学习中 ${bank.learning} 词")
                            StatisticsNote("已掌握 ${bank.mastered} 词")
                        }
                    }
                }
            }
        }
        if (preferences.coverageAllBanks) {
            StatisticsNote("同一单词可能属于多个词库，各库分别展示，不跨库相加。")
        }
    }
}

@Composable
internal fun StatisticsQuality(
    report: StatisticsReport,
    preferences: StatisticsPreferences,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit
) {
    val window = preferences.qualityDays
    val days = remember(report.days, window) { report.days.takeLast(window) }
    val again = days.sumOf { it.gradeAgain }
    val hard = days.sumOf { it.gradeHard }
    val good = days.sumOf { it.gradeGood }
    val gradeTotal = again + hard + good
    StatisticsPanel {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(CiyiTokens.Radius.small))
                .clickable(role = Role.Button, onClickLabel = if (expanded) "收起记忆质量" else "展开记忆质量") {
                    onExpandedChange(!expanded)
                }
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                .heightIn(min = CiyiTokens.Size.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)
        ) {
            Column(Modifier.weight(1f)) {
                StatisticsHeading("记忆质量")
                StatisticsNote("当前词库 · 近 $window 天（含今天）")
            }
            Text(if (expanded) "收起" else "展开", color = CiyiAccent, style = MaterialTheme.typography.labelLarge)
        }
        if (!expanded) {
            StatisticsNote(if (gradeTotal > 0) "识词自评 $gradeTotal 次 · 展开查看分布与样本。" else "这段时间暂无识词自评；展开可查看其他记录。")
        } else {
            StatisticsHeading("识词评分分布", "含首次学习与复习，共 $gradeTotal 次；不含专项练习与拼写。")
            if (gradeTotal > 0) {
                StatisticsGradeDistribution(again, hard, good)
            } else {
                StatisticsNote("这段时间暂无识词评分。")
            }
            HorizontalDivider(color = CiyiHairline)
            val recallAgain = days.sumOf { it.recallAgain }
            val recallHard = days.sumOf { it.recallHard }
            val recallGood = days.sumOf { it.recallGood }
            val recallTotal = recallAgain + recallHard + recallGood
            StatisticsHeading("已学词回忆自评", "仅评分前已学过的词，共 $recallTotal 次；自评不是客观正确率。")
            if (recallTotal > 0) {
                StatisticsGradeDistribution(recallAgain, recallHard, recallGood)
            } else {
                StatisticsNote("还没有已学词的回忆自评样本。")
            }
            if (preferences.qualitySpelling) {
                HorizontalDivider(color = CiyiHairline)
                StatisticsHeading("拼写表现")
                StatisticsSpellingSummary(
                    count = days.sumOf { it.spellingCount },
                    correct = days.sumOf { it.spellingCorrect },
                    revealed = days.sumOf { it.spellingRevealed }
                )
            }
            HorizontalDivider(color = CiyiHairline)
            StatisticsHeading("当前难词 · ${report.leechCount} 词")
            StatisticsNote("累计遗忘 ≥ 8 次的当前存量（含已忽略），不是近 $window 天新增，也不是这段时间的遗忘次数。")
        }
    }
}

@Composable
internal fun StatisticsGradeDistribution(again: Int, hard: Int, good: Int) {
    val total = again + hard + good
    Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
        GradeBar("生词", again, total, CiyiWarn)
        GradeBar("模糊", hard, total, CiyiInkSoft)
        GradeBar("熟词", good, total, CiyiAccent)
    }
}

@Composable
internal fun StatisticsSpellingSummary(count: Int, correct: Int, revealed: Int) {
    if (count <= 0) {
        StatisticsNote("暂无拼写样本，暂不计算正确率。")
    } else {
        val locale = LocalLocale.current.platformLocale
        val rate = String.format(locale, "%.1f%%", correct.toDouble() * 100 / count)
        StatisticsNote("拼写正确率 $rate · 正确 $correct / 尝试 $count 次")
        StatisticsNote("查看答案 $revealed 次；这是拼写判定，与识词的主观自评分开。")
    }
}

internal fun statisticsTimeLabel(seconds: Int?): String {
    if (seconds == null) return "未记录"
    val value = seconds.coerceAtLeast(0)
    return when {
        value < 60 -> "$value 秒"
        value % 60 == 0 -> "${value / 60} 分钟"
        else -> "${value / 60} 分 ${value % 60} 秒"
    }
}

internal fun StatisticsDay.statisticsAttempts(): Int = newCount + reviewCount + practiceCount + spellingCount
