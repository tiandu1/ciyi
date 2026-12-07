package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.data.CalendarMetric
import com.ciyi.app.data.StatisticsDay
import com.ciyi.app.data.StatisticsPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun StatisticsCalendar(
    days: List<StatisticsDay>,
    preferences: StatisticsPreferences,
    onOpenDay: (Long) -> Unit
) {
    val today = days.lastOrNull()?.epochDay
    val dates = remember(today, preferences.calendarWeeks, preferences.weekStartsMonday) {
        if (today == null) emptyList() else statisticsCalendarDays(
            today, preferences.calendarWeeks, preferences.weekStartsMonday
        )
    }
    val byDay = remember(days) { days.associateBy { it.epochDay } }
    val metric = preferences.calendarMetric
    val maximum = remember(dates, byDay, metric) {
        dates.mapNotNull { byDay[it]?.calendarValue(metric) }.maxOrNull()?.coerceAtLeast(1) ?: 1
    }
    StatisticsPanel {
        StatisticsHeading("学习日历", "当前词库 · ${preferences.calendarWeeks} 周（含本周）")
        StatisticsNote(when (metric) {
            CalendarMetric.WORDS -> "词数：识词与专项练习的当日去重词数，不含拼写。"
            CalendarMetric.ATTEMPTS -> "次数：识词新学 + 识词复习 + 专项练习 + 拼写。"
            CalendarMetric.TIME -> "有效时长：已计时的识词与专项练习，不含拼写。"
        })
        if (today == null) {
            StatisticsNote("暂无日历数据。")
        } else {
            StatisticsNote("${LocalDate.ofEpochDay(dates.first())} — ${LocalDate.ofEpochDay(dates.last())}")
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Keep every date a real touch target; scroll only this grid on narrow screens.
                val cellWidth = maxOf(48.dp * LocalDensity.current.fontScale.coerceAtLeast(1f), (maxWidth - 24.dp) / 7)
                val gridWidth = cellWidth * 7 + 24.dp
                Column(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)
                ) {
                    Row(Modifier.width(gridWidth), horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)) {
                        val weekdays = if (preferences.weekStartsMonday) listOf("一", "二", "三", "四", "五", "六", "日")
                        else listOf("日", "一", "二", "三", "四", "五", "六")
                        weekdays.forEach { label ->
                            Box(Modifier.width(cellWidth).padding(vertical = CiyiTokens.Spacing.sm), contentAlignment = Alignment.Center) {
                                Text("周$label", color = CiyiInkSoft, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    dates.chunked(7).forEach { week ->
                        Row(Modifier.width(gridWidth), horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)) {
                            week.forEach { epochDay ->
                                androidx.compose.runtime.key(epochDay) {
                                    StatisticsCalendarCell(
                                        epochDay = epochDay,
                                        day = byDay[epochDay],
                                        today = today,
                                        metric = metric,
                                        maximum = maximum,
                                        modifier = Modifier.width(cellWidth),
                                        onClick = { onOpenDay(epochDay) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            StatisticsNote("点日期查看明细；窄屏可横向滑动日历。描边为今天，未来日期不可选。")
            StatisticsNote(if (metric == CalendarMetric.TIME) {
                "颜色越深，已记录时长越多。— 表示未记录，0 秒表示已记录为零；分钟向下取整，详情显示到秒。"
            } else {
                "颜色越深，数值越大；0 表示当日没有该指标的记录。"
            })
        }
    }
}

/** Exactly N whole aligned weeks, ending with the week that contains the report's business today. */
internal fun statisticsCalendarDays(today: Long, weeks: Int, weekStartsMonday: Boolean): List<Long> {
    val count = weeks.takeIf { it in setOf(8, 12, 26) } ?: 12
    val firstWeekday = if (weekStartsMonday) 1 else 7
    val offset = (LocalDate.ofEpochDay(today).dayOfWeek.value - firstWeekday + 7) % 7
    val first = today - offset - (count - 1) * 7L
    return List(count * 7) { first + it }
}

@Composable
private fun StatisticsCalendarCell(
    epochDay: Long,
    day: StatisticsDay?,
    today: Long,
    metric: CalendarMetric,
    maximum: Int,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val date = LocalDate.ofEpochDay(epochDay)
    val future = epochDay > today
    val enabled = !future && day != null
    val value = day?.calendarValue(metric)
    val fraction = (value ?: 0).toFloat() / maximum
    val fill = when {
        future -> CiyiBg
        value != null && value > 0 -> CiyiAccent.copy(alpha = 0.08f + 0.20f * fraction.coerceIn(0f, 1f))
        else -> CiyiSurface
    }
    val compactValue = when {
        future -> "未来"
        day == null -> "未载入"
        value == null -> "—"
        metric == CalendarMetric.TIME && value >= 60 -> "${value / 60}分"
        metric == CalendarMetric.TIME -> "${value}秒"
        else -> "$value"
    }
    val description = when {
        future -> "$date，未来日期，不可选择"
        day == null -> "$date，数据未载入"
        metric == CalendarMetric.WORDS -> "$date，识词与专项练习去重 ${day.distinctWords} 词"
        metric == CalendarMetric.ATTEMPTS -> "$date，识词、专项练习与拼写共 ${day.statisticsAttempts()} 次"
        else -> "$date，有效时长${statisticsTimeLabel(day.activeSeconds)}"
    } + if (epochDay == today) "，今天" else ""
    Column(
        modifier.clip(RoundedCornerShape(CiyiTokens.Radius.small))
            .background(fill)
            .border(CiyiTokens.Size.hairline, if (epochDay == today) CiyiAccent else CiyiHairline, RoundedCornerShape(CiyiTokens.Radius.small))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "查看当天学习明细", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .heightIn(min = 56.dp)
            .padding(horizontal = CiyiTokens.Spacing.xxs, vertical = CiyiTokens.Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)
    ) {
        Text(
            "${date.monthValue}/${date.dayOfMonth}",
            color = if (future) CiyiMuted else CiyiInk,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { }
        )
        Text(
            compactValue,
            color = if (future) CiyiMuted else CiyiInkSoft,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { }
        )
    }
}

private fun StatisticsDay.calendarValue(metric: CalendarMetric): Int? = when (metric) {
    CalendarMetric.WORDS -> distinctWords
    CalendarMetric.ATTEMPTS -> statisticsAttempts()
    CalendarMetric.TIME -> activeSeconds
}

@Composable
internal fun StatisticsDayDialog(
    day: StatisticsDay,
    bankName: String,
    coreOnly: Boolean,
    boundaryHour: Int,
    onOpenHistoryDay: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val interval = remember(day.epochDay, boundaryHour, zone) {
        val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
        fun at(epochDay: Long) = Instant.ofEpochMilli(DailyGoal.dayStart(epochDay, boundaryHour, zone))
            .atZone(zone).format(format)
        "${at(day.epochDay)} 至 ${at(day.epochDay + 1)}（结束时刻不含）"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        title = { StatisticsHeading("${LocalDate.ofEpochDay(day.epochDay)} · 学习明细") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)
            ) {
                StatisticsNote("当前词库 · $bankName" + if (coreOnly) " · 仅核心词" else "")
                StatisticsHeading("业务日区间")
                StatisticsNote("按 ${boundaryHour.toString().padStart(2, '0')}:00 分界 · ${zone.id}\n$interval")
                HorizontalDivider(color = CiyiHairline)
                StatisticsNote("识词新学 ${day.newCount} 次 · 识词复习 ${day.reviewCount} 次")
                StatisticsNote("专项练习 ${day.practiceCount} 次 · 拼写 ${day.spellingCount} 次")
                StatisticsNote("合计 ${day.statisticsAttempts()} 次（识词 + 专项 + 拼写）")
                StatisticsNote("当日去重 ${day.distinctWords} 词（识词 + 专项，不含拼写）")
                StatisticsNote("有效时长：${statisticsTimeLabel(day.activeSeconds)}")
                StatisticsNote("仅累计有计时的前台识词与专项评分事件，单次最多 2 分钟；缺失时长不补零，拼写不计入。")
                HorizontalDivider(color = CiyiHairline)
                StatisticsHeading("识词自评 · 含首次学习")
                if (day.gradeAgain + day.gradeHard + day.gradeGood > 0) {
                    StatisticsGradeDistribution(day.gradeAgain, day.gradeHard, day.gradeGood)
                } else {
                    StatisticsNote("当天暂无识词评分。")
                }
                StatisticsHeading("已学词回忆自评", "仅评分前已学过的词，不是客观正确率。")
                if (day.recallAgain + day.recallHard + day.recallGood > 0) {
                    StatisticsGradeDistribution(day.recallAgain, day.recallHard, day.recallGood)
                } else {
                    StatisticsNote("当天暂无已学词回忆自评样本。")
                }
                HorizontalDivider(color = CiyiHairline)
                StatisticsHeading("拼写表现")
                StatisticsSpellingSummary(day.spellingCount, day.spellingCorrect, day.spellingRevealed)
                HorizontalDivider(color = CiyiHairline)
                StatisticsNote("拼写与旧版日志计入本页汇总；学习记录页只支持查看、更正有学习事件的识词与专项练习记录，因此两页条数可能不同。")
            }
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                onClick = {
                    onDismiss()
                    onOpenHistoryDay(day.epochDay)
                }
            ) { Text("查看当天学习记录", color = CiyiAccent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                Text("关闭", color = CiyiInkSoft)
            }
        }
    )
}
