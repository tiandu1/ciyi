package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.StudyTime
import com.ciyi.app.data.AccentMode
import com.ciyi.app.data.AlgoMode
import com.ciyi.app.data.CardDensity
import com.ciyi.app.data.QuickSettingsPolicy
import com.ciyi.app.data.RecallDirection
import com.ciyi.app.data.Settings
import com.ciyi.app.data.SettingsCatalog
import com.ciyi.app.data.SettingsItem
import com.ciyi.app.data.ThemeMode
import kotlin.math.abs

internal data class QuickChoiceOption(val value: Int, val label: String)

private fun quickItem(id: String): SettingsItem? = SettingsCatalog.ITEMS.firstOrNull { it.id == id }

/** 1.30.0：抽屉「常用设置」区（默认 6 项，可自定义；只包含短选/开关两类；与详情页共用设置项 id 与 updateSettings 路径）。 */
@Composable
internal fun QuickSettingsSection(
    vm: MainViewModel,
    onRemindersMasterToggle: (Boolean) -> Unit,
    onReminderToggle: (ReminderKind, Boolean) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var pendingChoice by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "常用设置",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = CiyiMuted,
                letterSpacing = 0.4.sp,
                modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
            )
            TextButton(
                onClick = { editing = true },
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                contentPadding = PaddingValues(horizontal = CiyiTokens.Spacing.sm),
            ) {
                Text("编辑", color = CiyiAccent, fontSize = 12.5.sp)
            }
        }
        if (vm.quickSettingIds.isEmpty()) {
            Text(
                QuickSettingsPolicy.EMPTY_MESSAGE,
                fontSize = 11.5.sp,
                color = CiyiMuted,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
            )
        } else {
            vm.quickSettingIds.forEach { id ->
                val item = quickItem(id) ?: return@forEach
                if (id in QuickSettingsPolicy.SWITCH_IDS) {
                    SettingSwitch(
                        label = item.title,
                        checked = quickSwitchValue(id, vm.settings),
                    ) { checked ->
                        applyQuickSwitch(vm, id, checked, onRemindersMasterToggle, onReminderToggle)
                    }
                } else {
                    QuickChoiceRow(
                        title = item.title,
                        value = quickChoiceLabel(id, vm.settings),
                        onClick = { pendingChoice = id },
                    )
                }
            }
        }
    }
    if (editing) QuickSettingsEditor(vm, onDismiss = { editing = false })
    pendingChoice?.let { id ->
        val item = quickItem(id)
        val options = quickChoiceOptions(id, vm.settings)
        if (item != null && options.isNotEmpty()) {
            QuickChoicePicker(
                title = item.title,
                options = options,
                currentValue = quickChoiceRawValue(id, vm.settings),
                onPick = { value ->
                    applyQuickChoice(vm, id, value)
                    pendingChoice = null
                },
                onDismiss = { pendingChoice = null },
            )
        } else {
            pendingChoice = null
        }
    }
}

@Composable
private fun QuickChoiceRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(RoundedCornerShape(CiyiTokens.Radius.small))
            .clickable(onClickLabel = "选择$title", onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            fontSize = 13.5.sp,
            color = CiyiInk,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(value, fontSize = 12.sp, color = CiyiInkSoft)
        Text("›", fontSize = 16.sp, color = CiyiMuted)
    }
}

@Composable
private fun QuickChoicePicker(
    title: String,
    options: List<QuickChoiceOption>,
    currentValue: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    val selected = option.value == currentValue
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = CiyiTokens.Size.touchTarget)
                            .clip(RoundedCornerShape(CiyiTokens.Radius.small))
                            .background(if (selected) CiyiAccentSoft else CiyiBg)
                            .clickable(onClickLabel = "选择${option.label}") { onPick(option.value) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            option.label,
                            fontSize = 13.5.sp,
                            color = if (selected) CiyiAccent else CiyiInk,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) Text("✓", fontSize = 13.sp, color = CiyiAccent)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                Text("取消", color = CiyiInkSoft, fontSize = 14.sp)
            }
        },
    )
}

/** 1.30.0：自定义侧边栏编辑态（增/删/上下移/恢复默认；改动即时自动保存；上限 8；空态允许；横屏居中面板）。 */
@Composable
private fun QuickSettingsEditor(vm: MainViewModel, onDismiss: () -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }
    val selected = vm.quickSettingIds
    val full = selected.size >= QuickSettingsPolicy.MAX_ITEMS
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CiyiBg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text("自定义侧边栏", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = CiyiInk)
                Spacer(Modifier.height(2.dp))
                Text("侧边栏显示的设置项与顺序 · 改动自动保存", fontSize = 11.5.sp, color = CiyiMuted)
                Spacer(Modifier.height(10.dp))
                Column(Modifier.weight(1f, fill = false).heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "侧边栏显示（${selected.size}/${QuickSettingsPolicy.MAX_ITEMS}）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CiyiInkSoft,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    selected.forEachIndexed { index, id ->
                        val item = quickItem(id) ?: return@forEachIndexed
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                item.title,
                                fontSize = 13.5.sp,
                                color = CiyiInk,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconTap(onClick = { vm.moveQuickSetting(id, -1) }, label = "上移${item.title}", enabled = index > 0) {
                                Text("▲", fontSize = 10.sp, color = if (index > 0) CiyiAccent else CiyiDisabled)
                            }
                            IconTap(onClick = { vm.moveQuickSetting(id, 1) }, label = "下移${item.title}", enabled = index < selected.lastIndex) {
                                Text("▼", fontSize = 10.sp, color = if (index < selected.lastIndex) CiyiAccent else CiyiDisabled)
                            }
                            IconTap(onClick = { vm.removeQuickSetting(id) }, label = "移除${item.title}") {
                                Text("−", fontSize = 20.sp, color = CiyiWarn)
                            }
                        }
                    }
                    if (full) {
                        Text(
                            QuickSettingsPolicy.LIMIT_MESSAGE,
                            fontSize = 11.5.sp,
                            color = CiyiWarn,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = CiyiHairline)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "可添加（按分组）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CiyiInkSoft,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    SettingsCatalog.GROUPS.forEach { group ->
                        val available = SettingsCatalog.ITEMS.filter {
                            it.groupId == group.id && QuickSettingsPolicy.isEligible(it.id) && it.id !in selected
                        }
                        if (available.isEmpty()) return@forEach
                        Text(
                            group.title,
                            fontSize = 11.sp,
                            color = CiyiMuted,
                            modifier = Modifier
                                .padding(top = 6.dp, bottom = 2.dp)
                                .clip(RoundedCornerShape(CiyiTokens.Radius.pill))
                                .background(CiyiSurface)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                        available.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    item.title,
                                    fontSize = 13.5.sp,
                                    color = CiyiInk,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconTap(onClick = { vm.addQuickSetting(item.id) }, label = "添加${item.title}", enabled = !full) {
                                    Text("+", fontSize = 20.sp, color = if (full) CiyiDisabled else CiyiAccent)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = CiyiHairline)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { confirmReset = true },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                    ) { Text("恢复默认", color = CiyiAccent, fontSize = 13.sp) }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                        shape = RoundedCornerShape(CiyiTokens.Radius.small),
                        colors = ButtonDefaults.buttonColors(containerColor = CiyiAccent, contentColor = CiyiBg),
                    ) { Text("完成", fontSize = 14.sp) }
                }
            }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text("恢复默认侧边栏？", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
            text = { Text(QuickSettingsPolicy.RESTORE_CONFIRM_MESSAGE, fontSize = 13.sp, lineHeight = 20.sp, color = CiyiInkSoft) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.resetQuickSettings()
                        confirmReset = false
                    },
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                ) { Text("恢复默认", color = CiyiAccent, fontSize = 14.sp) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmReset = false },
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                ) { Text("取消", color = CiyiInkSoft, fontSize = 14.sp) }
            },
        )
    }
}

// ------------------------------------------------------------------ 值映射（常用设置区与详情页共用同一 Settings 字段与 updateSettings 路径）

private fun quickSwitchValue(id: String, s: Settings): Boolean = when (id) {
    "phonetic" -> s.showPhonetic
    "partOfSpeech" -> s.showPos
    "meaning" -> s.showMeaning
    "example" -> s.showExample
    "mnemonic" -> s.showMnemonic
    "senses" -> s.showSenses
    "personalNote" -> s.showPersonalNote
    "cardAutoSpeak" -> s.cardDisplay.autoSpeak
    "hideMeaning" -> s.hideMeaningFirst
    "autoInsertReview" -> s.autoInsertReview
    "coreOnly" -> s.coreOnly
    "adaptiveSuggestions" -> s.adaptiveSuggestionsEnabled
    "spellLength" -> s.spellShowLength
    "spellFirst" -> s.spellShowFirst
    "spellSpeak" -> s.spellAutoSpeak
    "spellAdvance" -> s.spellAutoAdvance
    "spellRetry" -> s.spellRequireRetry
    "spellSystemKeyboard" -> s.spellUseSystemKeyboard
    "challengeEnabled" -> s.challengeEnabled
    "reminderMaster" -> s.reminders.enabled
    "reminderDue" -> s.reminders.ruleFor(ReminderKind.DUE).enabled
    "reminderGoal" -> s.reminders.ruleFor(ReminderKind.DAILY_GOAL).enabled
    "reminderNewWords" -> s.reminders.ruleFor(ReminderKind.NEW_WORDS).enabled
    "reminderCustom" -> s.reminders.ruleFor(ReminderKind.CUSTOM).enabled
    "reminderSound" -> s.reminders.sound
    "reminderVibrate" -> s.reminders.vibrate
    "reminderPop" -> s.reminders.pop
    "autoBackupEnabled" -> s.autoBackup.enabled
    else -> false
}

private fun applyQuickSwitch(
    vm: MainViewModel,
    id: String,
    checked: Boolean,
    onRemindersMasterToggle: (Boolean) -> Unit,
    onReminderToggle: (ReminderKind, Boolean) -> Unit,
) {
    when (id) {
        "reminderMaster" -> onRemindersMasterToggle(checked)
        "reminderDue" -> onReminderToggle(ReminderKind.DUE, checked)
        "reminderGoal" -> onReminderToggle(ReminderKind.DAILY_GOAL, checked)
        "reminderNewWords" -> onReminderToggle(ReminderKind.NEW_WORDS, checked)
        "reminderCustom" -> onReminderToggle(ReminderKind.CUSTOM, checked)
        else -> vm.updateSettings { s ->
            when (id) {
                "phonetic" -> s.copy(showPhonetic = checked)
                "partOfSpeech" -> s.copy(showPos = checked)
                "meaning" -> s.copy(showMeaning = checked)
                "example" -> s.copy(showExample = checked)
                "mnemonic" -> s.copy(showMnemonic = checked)
                "senses" -> s.copy(showSenses = checked)
                "personalNote" -> s.copy(showPersonalNote = checked)
                "cardAutoSpeak" -> s.copy(cardDisplay = s.cardDisplay.copy(autoSpeak = checked))
                "hideMeaning" -> s.copy(hideMeaningFirst = checked)
                "autoInsertReview" -> s.copy(autoInsertReview = checked)
                "coreOnly" -> s.copy(coreOnly = checked)
                "adaptiveSuggestions" -> s.copy(adaptiveSuggestionsEnabled = checked)
                "spellLength" -> s.copy(spellShowLength = checked)
                "spellFirst" -> s.copy(spellShowFirst = checked)
                "spellSpeak" -> s.copy(spellAutoSpeak = checked)
                "spellAdvance" -> s.copy(spellAutoAdvance = checked)
                "spellRetry" -> s.copy(spellRequireRetry = checked)
                "spellSystemKeyboard" -> s.copy(spellUseSystemKeyboard = checked)
                "challengeEnabled" -> s.copy(challengeEnabled = checked)
                "reminderSound" -> s.copy(reminders = s.reminders.copy(sound = checked))
                "reminderVibrate" -> s.copy(reminders = s.reminders.copy(vibrate = checked))
                "reminderPop" -> s.copy(reminders = s.reminders.copy(pop = checked))
                "autoBackupEnabled" -> s.copy(autoBackup = s.autoBackup.copy(enabled = checked))
                else -> s
            }
        }
    }
}

private fun quickChoiceRawValue(id: String, s: Settings): Int = when (id) {
    "theme" -> s.themeMode.ordinal
    "accent" -> s.accentMode.ordinal
    "repeatMode" -> s.repeatMode.ordinal
    "newReviewMix" -> s.newReviewMix.ordinal
    "dailyNewLimit" -> s.dailyNewLimit
    "dailyReviewLimit" -> s.dailyReviewLimit
    "recallDirection" -> s.recallDirection.ordinal
    "algorithm" -> s.algoMode.ordinal
    "goalMode" -> s.dailyGoalMode.ordinal
    "goalWords" -> s.dailyGoalWords
    "goalMinutes" -> s.dailyGoalMinutes
    "dayBoundary" -> s.dayBoundaryHour
    "makeupQuota" -> s.makeupQuota
    "challengeDays" -> s.challengeDays
    "challengeWords" -> s.challengeTargetWords
    "ttsRate" -> listOf(0.7f, 1.0f, 1.2f).indexOfFirst { abs(it - s.ttsRate) < 0.01f }.coerceAtLeast(0)
    "cardDensity" -> s.cardDisplay.density.ordinal
    "reminderDailyLimit" -> s.reminders.dailyLimit
    else -> 0
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}

private fun accentLabel(mode: AccentMode): String = when (mode) {
    AccentMode.SAGE -> "鼠尾草"
    AccentMode.MIST -> "雾蓝"
    AccentMode.CLAY -> "陶土"
    AccentMode.PLUM -> "灰李"
}

private fun goalWordsLabel(value: Int, activityEnabled: Boolean): String = when {
    value == 0 -> "关闭"
    activityEnabled -> "$value 单位"
    else -> "$value 个"
}

private fun quickChoiceOptions(id: String, s: Settings): List<QuickChoiceOption> = when (id) {
    "theme" -> ThemeMode.values().map { QuickChoiceOption(it.ordinal, themeLabel(it)) }
    "accent" -> AccentMode.values().map { QuickChoiceOption(it.ordinal, accentLabel(it)) }
    "repeatMode" -> listOf(
        QuickChoiceOption(RepeatMode.COUNTS.ordinal, "按张数"),
        QuickChoiceOption(RepeatMode.MINUTES.ordinal, "按分钟"),
    )
    "newReviewMix" -> MixStep.values().map {
        QuickChoiceOption(it.ordinal, if (it.recommended) "${it.label} · 推荐" else it.label)
    }
    "dailyNewLimit" -> listOf(0, 10, 20, 50).map { QuickChoiceOption(it, if (it == 0) "不限" else "$it 个") }
    "dailyReviewLimit" -> listOf(0, 50, 100, 200).map { QuickChoiceOption(it, if (it == 0) "不限" else "$it 个") }
    "recallDirection" -> RecallDirection.values().map {
        QuickChoiceOption(
            it.ordinal,
            when (it) {
                RecallDirection.FORWARD -> "正向（英→中）"
                RecallDirection.REVERSE -> "反向（中→英）"
                RecallDirection.MIXED -> "混合交替"
            },
        )
    }
    "algorithm" -> AlgoMode.values().map { QuickChoiceOption(it.ordinal, if (it == AlgoMode.SM2) "SM-2" else "FSRS") }
    "goalMode" -> GoalMode.values().map {
        QuickChoiceOption(
            it.ordinal,
            when (it) {
                GoalMode.WORDS -> "词数"
                GoalMode.MINUTES -> "时长"
                GoalMode.BOTH -> "两者都要"
            },
        )
    }
    "goalWords" -> {
        val presets = DailyGoal.WORD_PRESETS.map { QuickChoiceOption(it, goalWordsLabel(it, s.activityGoal.enabled)) }
        if (s.dailyGoalWords in DailyGoal.WORD_PRESETS || s.dailyGoalWords == 0) presets
        else presets + QuickChoiceOption(s.dailyGoalWords, "自定义 ${s.dailyGoalWords}")
    }
    "goalMinutes" -> {
        val presets = StudyTime.MINUTE_PRESETS.map { QuickChoiceOption(it, if (it == 0) "关闭" else "$it 分钟") }
        if (s.dailyGoalMinutes in StudyTime.MINUTE_PRESETS || s.dailyGoalMinutes == 0) presets
        else presets + QuickChoiceOption(s.dailyGoalMinutes, "自定义 ${s.dailyGoalMinutes}")
    }
    "dayBoundary" -> DailyGoal.BOUNDARY_PRESETS.map { QuickChoiceOption(it, if (it == 0) "零点" else "凌晨 $it 点") }
    "makeupQuota" -> DailyGoal.MAKEUP_PRESETS.map { QuickChoiceOption(it, if (it == 0) "关闭" else "$it 次") }
    "challengeDays" -> Challenge.DAY_PRESETS.map { QuickChoiceOption(it, "$it 天") }
    "challengeWords" -> Challenge.WORD_PRESETS.map { QuickChoiceOption(it, "$it 词") }
    "ttsRate" -> listOf("0.7×", "1.0×", "1.2×").mapIndexed { index, label -> QuickChoiceOption(index, label) }
    "cardDensity" -> CardDensity.values().map { QuickChoiceOption(it.ordinal, it.label) }
    "reminderDailyLimit" -> (1..10).map { QuickChoiceOption(it, "$it 条") }
    else -> emptyList()
}

private fun quickChoiceLabel(id: String, s: Settings): String {
    val options = quickChoiceOptions(id, s)
    val raw = quickChoiceRawValue(id, s)
    options.firstOrNull { it.value == raw }?.let { return it.label }
    return when (id) {
        "goalWords" -> goalWordsLabel(s.dailyGoalWords, s.activityGoal.enabled)
        "goalMinutes" -> if (s.dailyGoalMinutes == 0) "关闭" else "${s.dailyGoalMinutes} 分钟"
        "dayBoundary" -> if (s.dayBoundaryHour == 0) "零点" else "凌晨 ${s.dayBoundaryHour} 点"
        "makeupQuota" -> if (s.makeupQuota == 0) "关闭" else "${s.makeupQuota} 次"
        "challengeDays" -> "${s.challengeDays} 天"
        "challengeWords" -> "${s.challengeTargetWords} 词"
        "reminderDailyLimit" -> "${s.reminders.dailyLimit} 条"
        else -> "—"
    }
}

private fun applyQuickChoice(vm: MainViewModel, id: String, value: Int) {
    vm.updateSettings { s ->
        when (id) {
            "theme" -> s.copy(themeMode = ThemeMode.values()[value.coerceIn(ThemeMode.values().indices)])
            "accent" -> s.copy(accentMode = AccentMode.values()[value.coerceIn(AccentMode.values().indices)])
            "repeatMode" -> s.copy(repeatMode = if (value == RepeatMode.MINUTES.ordinal) RepeatMode.MINUTES else RepeatMode.COUNTS)
            "newReviewMix" -> s.copy(newReviewMix = MixStep.values()[value.coerceIn(MixStep.values().indices)])
            "dailyNewLimit" -> s.copy(dailyNewLimit = value)
            "dailyReviewLimit" -> s.copy(dailyReviewLimit = value)
            "recallDirection" -> s.copy(recallDirection = RecallDirection.values()[value.coerceIn(RecallDirection.values().indices)])
            "algorithm" -> s.copy(algoMode = AlgoMode.values()[value.coerceIn(AlgoMode.values().indices)])
            "goalMode" -> s.copy(dailyGoalMode = GoalMode.values()[value.coerceIn(GoalMode.values().indices)])
            "goalWords" -> s.copy(dailyGoalWords = value)
            "goalMinutes" -> s.copy(dailyGoalMinutes = value)
            "dayBoundary" -> s.copy(dayBoundaryHour = value)
            "makeupQuota" -> s.copy(makeupQuota = value)
            "challengeDays" -> s.copy(challengeDays = value)
            "challengeWords" -> s.copy(challengeTargetWords = value)
            "ttsRate" -> s.copy(ttsRate = listOf(0.7f, 1.0f, 1.2f)[value.coerceIn(0, 2)])
            "cardDensity" -> s.copy(cardDisplay = s.cardDisplay.copy(density = CardDensity.values()[value.coerceIn(CardDensity.values().indices)]))
            "reminderDailyLimit" -> s.copy(reminders = s.reminders.copy(dailyLimit = value.coerceIn(1, 10)))
            else -> s
        }
    }
}
