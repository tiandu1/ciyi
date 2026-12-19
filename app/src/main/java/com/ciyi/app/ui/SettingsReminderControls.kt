package com.ciyi.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.ReminderPolicy
import kotlin.math.roundToInt

@Composable
internal fun ReminderMasterRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    ReminderToggleRow(
        label = "主动提醒",
        checked = checked,
        subtitle = "不联网 · 条件不满足时不发送 · 关闭后完全静默",
        onChange = onChange,
    )
}

@Composable
internal fun ReminderRuleSwitch(
    kind: ReminderKind,
    plan: ReminderPlan,
    masterEnabled: Boolean,
    onEnabled: (Boolean) -> Unit,
) {
    val rule = plan.ruleFor(kind)
    val condition = when (kind) {
        ReminderKind.DUE -> "有到期卡时才发送"
        ReminderKind.DAILY_GOAL -> "当天目标未完成时才发送"
        ReminderKind.NEW_WORDS -> "还有新词可学时才发送"
        ReminderKind.CUSTOM -> "按所选时间发送"
    }
    ReminderToggleRow(
        label = reminderRuleTitle(kind),
        checked = rule.enabled,
        subtitle = when {
            !masterEnabled -> "先打开「主动提醒」 · 本规则当前不会发送"
            rule.enabled -> "$condition · 不联网"
            else -> "开启后：$condition"
        },
        enabled = masterEnabled,
        onChange = onEnabled,
    )
}

@Composable
internal fun ReminderRuleTimeRow(
    kind: ReminderKind,
    plan: ReminderPlan,
    masterEnabled: Boolean,
    onClick: () -> Unit,
) {
    val rule = plan.ruleFor(kind)
    ReminderValueRow(
        title = reminderTimeTitle(kind),
        value = reminderMinuteLabel(rule.minuteOfDay),
        subtitle = if (masterEnabled) {
            "到点检查条件 · 不满足仍不发送"
        } else {
            "总提醒关闭，暂不发送 · 可先保留时间"
        },
        enabled = masterEnabled && rule.enabled,
        onClick = onClick,
    )
}

@Composable
internal fun ReminderRuleDaysRow(
    kind: ReminderKind,
    plan: ReminderPlan,
    masterEnabled: Boolean,
    onClick: () -> Unit,
) {
    val rule = plan.ruleFor(kind)
    ReminderValueRow(
        title = reminderDaysTitle(kind),
        value = ReminderWeekdays.label(rule.days),
        subtitle = if (masterEnabled) {
            "未选星期不发送 · 周一至周日"
        } else {
            "总提醒关闭，暂不发送 · 可先保留星期"
        },
        enabled = masterEnabled && rule.enabled,
        onClick = onClick,
    )
}

@Composable
internal fun ReminderTimeValueRow(
    title: String,
    currentMinute: Int,
    subtitle: String,
    onClick: () -> Unit,
) {
    ReminderValueRow(
        title = title,
        value = reminderMinuteLabel(currentMinute),
        subtitle = subtitle,
        onClick = onClick,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderChoiceRow(
    title: String,
    subtitle: String,
    current: Int,
    options: List<Int>,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    ChoiceRow(
        title = title,
        subtitle = subtitle,
        current = current,
        options = options,
        label = label,
        onSelect = onSelect,
    )
}

@Composable
internal fun ReminderSnoozeRow(current: Int, onSelect: (Int) -> Unit) {
    var draft by remember(current) { mutableFloatStateOf(current.coerceIn(5, 120).toFloat()) }
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("稍后提醒时长", fontSize = 14.5.sp, color = CiyiInk)
                Text("5–120 分钟 · 自动避开免打扰", fontSize = 10.5.sp, color = CiyiMuted)
            }
            Text("${draft.roundToInt()} 分钟", fontSize = 12.5.sp, color = CiyiAccent)
        }
        Slider(
            value = draft,
            onValueChange = { draft = it },
            onValueChangeFinished = { onSelect(draft.roundToInt()) },
            valueRange = 5f..120f,
            steps = 114,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CiyiTokens.Size.touchTarget)
                .semantics { contentDescription = "稍后提醒时长" },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimeSheet(
    title: String,
    subtitle: String,
    currentMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val (initialHour, initialMinute) = ReminderPolicy.splitMinutes(currentMinute)
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CiyiBg,
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 11.sp, color = CiyiMuted)
            Spacer(Modifier.height(12.dp))
            TimePicker(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                colors = TimePickerDefaults.colors(
                    containerColor = CiyiBg,
                    clockDialColor = CiyiSurface,
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                    Text("取消", fontSize = 13.sp, color = CiyiInkSoft)
                }
                TextButton(
                    onClick = { onConfirm(state.hour * 60 + state.minute) },
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                ) {
                    Text("完成", fontSize = 13.sp, color = CiyiAccent)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReminderDaysSheet(
    kind: ReminderKind,
    currentDays: Set<Int>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Int>) -> Unit,
) {
    var selected by remember(currentDays) {
        mutableStateOf(currentDays.filter { it in 1..7 }.toSet())
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CiyiBg,
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(reminderDaysTitle(kind), fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.height(4.dp))
            Text("至少选择一天 · 未选星期不会发送", fontSize = 11.sp, color = CiyiMuted)
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReminderSheetChip("每天", selected == ReminderPlan.ALL_DAYS) { selected = ReminderPlan.ALL_DAYS }
                ReminderSheetChip("工作日", selected == (1..5).toSet()) { selected = (1..5).toSet() }
                ReminderSheetChip("周末", selected == setOf(6, 7)) { selected = setOf(6, 7) }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..7).forEach { day ->
                    val checked = day in selected
                    ReminderSheetChip(
                        text = "周${ReminderWeekdays.shortLabel(day)}",
                        selected = checked,
                        enabled = !checked || selected.size > 1,
                        role = Role.Checkbox,
                    ) {
                        selected = if (checked) selected - day else selected + day
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(ReminderWeekdays.label(selected), fontSize = 12.sp, color = CiyiAccent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                    Text("取消", fontSize = 13.sp, color = CiyiInkSoft)
                }
                TextButton(
                    onClick = { onConfirm(selected.toSet()) },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                ) {
                    Text("完成", fontSize = 13.sp, color = CiyiAccent)
                }
            }
        }
    }
}

@Composable
internal fun ReminderToggleRow(
    label: String,
    checked: Boolean,
    subtitle: String,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    CiyiSwitchRow(
        label = label,
        checked = checked,
        subtitle = subtitle,
        enabled = enabled,
        onChange = onChange,
    )
}

@Composable
private fun ReminderValueRow(
    title: String,
    value: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    CiyiValueRow(
        title = title,
        value = value,
        subtitle = subtitle,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun ReminderSheetChip(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    onClick: () -> Unit,
) {
    CiyiChoiceChip(
        label = text,
        selected = selected,
        modifier = Modifier.widthIn(min = 56.dp),
        enabled = enabled,
        role = role,
        onClick = onClick,
    )
}

internal fun reminderMinuteLabel(minuteOfDay: Int): String =
    ReminderPolicy.label(minuteOfDay / 60, minuteOfDay % 60)

internal fun reminderRuleTitle(kind: ReminderKind): String = when (kind) {
    ReminderKind.DUE -> "到期复习提醒"
    ReminderKind.DAILY_GOAL -> "每日目标提醒"
    ReminderKind.NEW_WORDS -> "新词提醒"
    ReminderKind.CUSTOM -> "自定义提醒"
}

internal fun reminderTimeTitle(kind: ReminderKind): String = when (kind) {
    ReminderKind.DUE -> "到期复习时间"
    ReminderKind.DAILY_GOAL -> "每日目标时间"
    ReminderKind.NEW_WORDS -> "新词提醒时间"
    ReminderKind.CUSTOM -> "自定义提醒时间"
}

internal fun reminderDaysTitle(kind: ReminderKind): String = when (kind) {
    ReminderKind.DUE -> "到期复习星期"
    ReminderKind.DAILY_GOAL -> "每日目标星期"
    ReminderKind.NEW_WORDS -> "新词提醒星期"
    ReminderKind.CUSTOM -> "自定义提醒星期"
}

internal fun reminderQuietSummary(plan: ReminderPlan): String {
    val start = reminderMinuteLabel(plan.quietStartMinute)
    val end = reminderMinuteLabel(plan.quietEndMinute)
    return when {
        plan.quietStartMinute == plan.quietEndMinute -> "当前已关闭免打扰（开始与结束相同）"
        plan.quietStartMinute < plan.quietEndMinute -> "每天 $start 至 $end"
        else -> "跨午夜：$start 至次日 $end"
    }
}

internal object ReminderWeekdays {
    private val labels = listOf("一", "二", "三", "四", "五", "六", "日")

    fun shortLabel(day: Int): String = labels[(day - 1).coerceIn(0, labels.lastIndex)]

    fun label(days: Set<Int>): String {
        val selected = days.filter { it in 1..7 }.sorted()
        return when (selected.size) {
            0 -> "未选择"
            7 -> "每天"
            else -> selected.joinToString("、") { "周${shortLabel(it)}" }
        }
    }
}
