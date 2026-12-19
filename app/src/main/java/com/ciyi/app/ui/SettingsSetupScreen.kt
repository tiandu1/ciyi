package com.ciyi.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.StudyTime
import com.ciyi.app.data.LearningPreferences
import com.ciyi.app.data.SettingsPreset
import com.ciyi.app.data.SettingsPresets

@Composable
internal fun SettingsQuickSetupCard(
    current: SettingsPreset?,
    onOpenPresets: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CiyiPanel(modifier = modifier, contentPadding = 14.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    SettingsIcon(Modifier.size(19.dp), CiyiAccent)
                }
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("快速配置", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
                    Text(
                        current?.let { "当前：${it.title}预设" } ?: "当前：自定义配置",
                        fontSize = 11.sp,
                        color = CiyiMuted,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "先选一套学习节奏，再逐项微调；预设只改学习行为，不动显示、备份、算法、提醒或学习记录。",
                fontSize = 11.sp,
                color = CiyiInkSoft,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onOpenPresets, modifier = Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget)) {
                    Text("设置预设", color = CiyiAccent, fontSize = 13.sp)
                }
                TextButton(onClick = onOpenGuide, modifier = Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget)) {
                    Text("引导配置", color = CiyiAccent, fontSize = 13.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPresetsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onCustomize: () -> Unit,
) {
    var pending by remember { mutableStateOf<SettingsPreset?>(null) }
    val current = SettingsPresets.current(vm.settings)

    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
            .navigationBarsPadding()
    ) {
        ScreenHeader("设置预设", "一次调整学习节奏，之后仍可自由微调", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            item(key = "preset-current") {
                Column(Modifier.padding(vertical = 12.dp)) {
                    Text(
                        current?.let { "当前使用「${it.title}」" } ?: "当前是自定义配置",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = CiyiInk,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "预设只改目标、队列、回忆与拼写设置；算法、提醒、外观、挑战、统计和学习记录保持不变。",
                        fontSize = 11.sp,
                        color = CiyiMuted,
                    )
                }
            }
            items(SettingsPresets.ALL, key = { it.id }) { preset ->
                PresetCard(
                    preset = preset,
                    selected = preset.id == current?.id,
                    onClick = {
                        if (preset.id == current?.id) vm.showMessage("当前已是「${preset.title}」预设")
                        else pending = preset
                    },
                )
            }
            item(key = "preset-customize") {
                Column(Modifier.padding(top = 16.dp)) {
                    HorizontalDivider(color = CiyiHairline)
                    ActionRow(
                        title = "继续高级自定义",
                        subtitle = "逐项调整目标、队列、回忆、拼写与漏学补偿",
                        onClick = onCustomize,
                    ) { SettingsIcon(Modifier.size(18.dp), CiyiAccent) }
                    Text(
                        "预设只是起点，不锁定后续修改；任何一项变化后，当前配置会显示为“自定义”。",
                        fontSize = 11.sp,
                        color = CiyiMuted,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    pending?.let { preset ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pending = null },
            sheetState = sheetState,
            containerColor = CiyiBg,
            tonalElevation = 0.dp,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    "应用「${preset.title}」预设？",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = CiyiInk,
                )
                Spacer(Modifier.height(8.dp))
                Text(preset.summary, fontSize = 12.sp, color = CiyiInkSoft)
                Spacer(Modifier.height(12.dp))
                Text(
                    "将一次更新每日目标、队列上限与配比、主动回忆和拼写设置。不会改算法、提醒、外观、挑战、统计或学习记录。",
                    fontSize = 11.sp,
                    color = CiyiMuted,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = { pending = null },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                    ) {
                        Text("取消", fontSize = 13.sp, color = CiyiInkSoft)
                    }
                    TextButton(
                        onClick = {
                            val applied = vm.updateSettings { SettingsPresets.apply(preset.id, it) }
                            if (applied) {
                                vm.showMessage("已应用「${preset.title}」预设")
                                pending = null
                            } else {
                                vm.showMessage("算法切换中，请稍后再试")
                            }
                        },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                    ) {
                        Text("应用预设", fontSize = 13.sp, color = CiyiAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: SettingsPreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    CiyiPanel(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .clickable(onClickLabel = "应用${preset.title}预设") { onClick() }
            .semantics { contentDescription = "${preset.title}预设，${if (selected) "当前已选中" else "未选中"}" },
        background = if (selected) CiyiAccent.copy(alpha = 0.12f) else CiyiSurface,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    preset.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selected) CiyiAccent else CiyiInk,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        CheckIcon(Modifier.size(18.dp), CiyiAccent)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(preset.summary, fontSize = 12.sp, color = CiyiInkSoft)
            Spacer(Modifier.height(8.dp))
            Text(presetSummary(preset.preferences), fontSize = 11.sp, color = CiyiMuted)
        }
    }
}

@Composable
fun SettingsCustomizeScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
) {
    val settings = vm.settings
    var goalDialogOpen by remember { mutableStateOf(false) }
    var minutesDialogOpen by remember { mutableStateOf(false) }
    var newLimitDialogOpen by remember { mutableStateOf(false) }
    var reviewLimitDialogOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
            .navigationBarsPadding()
    ) {
        ScreenHeader("高级自定义", "常用学习行为逐项调整，改动自动保存", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            item(key = "custom-goals") {
                CustomizeSection("每日目标") {
                    GoalModeRow(settings.dailyGoalMode) {
                        vm.updateSettings { s -> s.copy(dailyGoalMode = it) }
                    }
                    ChoiceRow(
                        title = if (settings.activityGoal.enabled) "今日达标单位数" else "今日达标词数",
                        subtitle = when {
                            settings.activityGoal.enabled && settings.dailyGoalMode == GoalMode.MINUTES -> "活动加权单位不参与时长档打卡 · 仍用于漏学补偿"
                            settings.activityGoal.enabled -> "按当天活动次数加权 · 同类跨词库去重"
                            else -> "跨词库去重；时长档下仍可用于漏学补偿"
                        },
                        current = settings.dailyGoalWords,
                        options = DailyGoal.WORD_PRESETS,
                        label = { if (it == 0) "关闭" else if (settings.activityGoal.enabled) "$it 单位" else "$it 个" },
                        customLabel = "自定义",
                        onCustom = { goalDialogOpen = true },
                    ) { vm.updateSettings { s -> s.copy(dailyGoalWords = it) } }
                    ActivityGoalControl(settings.activityGoal) { value ->
                        vm.updateSettings { s -> s.copy(activityGoal = value) }
                    }
                    ChoiceRow(
                        title = "今日达标时长",
                        subtitle = "只计前台刷卡的有效时长，拼写不计入",
                        current = settings.dailyGoalMinutes,
                        options = StudyTime.MINUTE_PRESETS,
                        label = { if (it == 0) "关闭" else "$it 分钟" },
                        customLabel = "自定义",
                        onCustom = { minutesDialogOpen = true },
                    ) { vm.updateSettings { s -> s.copy(dailyGoalMinutes = it) } }
                }
            }
            item(key = "custom-queue") {
                CustomizeSection("学习队列") {
                    MixRow(settings.newReviewMix) { vm.updateSettings { s -> s.copy(newReviewMix = it) } }
                    ChoiceRow(
                        title = "每日新词上限",
                        subtitle = "0 表示不限；达到上限后当天不再出现新词",
                        current = settings.dailyNewLimit,
                        options = listOf(0, 10, 20, 50),
                        label = { if (it == 0) "不限" else "$it 个" },
                        customLabel = "自定义",
                        onCustom = { newLimitDialogOpen = true },
                    ) { vm.updateSettings { s -> s.copy(dailyNewLimit = it) } }
                    ChoiceRow(
                        title = "每日复习上限",
                        subtitle = "只限制到期复习卡，不影响已学统计",
                        current = settings.dailyReviewLimit,
                        options = listOf(0, 50, 100, 200),
                        label = { if (it == 0) "不限" else "$it 个" },
                        customLabel = "自定义",
                        onCustom = { reviewLimitDialogOpen = true },
                    ) { vm.updateSettings { s -> s.copy(dailyReviewLimit = it) } }
                    SettingSwitch("进入时隐藏释义", settings.hideMeaningFirst, "先主动回忆，再查看释义") {
                        vm.updateSettings { s -> s.copy(hideMeaningFirst = it) }
                    }
                    SettingSwitch("复习卡自动穿插", settings.autoInsertReview, "在队列中自动插入到期复习卡") {
                        vm.updateSettings { s -> s.copy(autoInsertReview = it) }
                    }
                    ChoiceRow(
                        title = "重现强度",
                        subtitle = "判坏后按张数或按分钟重现，只影响本次会话",
                        current = settings.repeatMode.ordinal,
                        options = listOf(RepeatMode.COUNTS.ordinal, RepeatMode.MINUTES.ordinal),
                        label = { if (it == RepeatMode.MINUTES.ordinal) "按分钟" else "按张数" },
                    ) {
                        vm.updateSettings { s ->
                            s.copy(repeatMode = if (it == RepeatMode.MINUTES.ordinal) RepeatMode.MINUTES else RepeatMode.COUNTS)
                        }
                    }
                }
            }
            item(key = "custom-spelling") {
                CustomizeSection("拼写练习") {
                    SettingSwitch("显示单词长度", settings.spellShowLength) {
                        vm.updateSettings { s -> s.copy(spellShowLength = it) }
                    }
                    SettingSwitch("提示首字母", settings.spellShowFirst) {
                        vm.updateSettings { s -> s.copy(spellShowFirst = it) }
                    }
                    SettingSwitch("拼对后自动下一词", settings.spellAutoAdvance) {
                        vm.updateSettings { s -> s.copy(spellAutoAdvance = it) }
                    }
                    SettingSwitch("拼错后需重新拼对", settings.spellRequireRetry, "关闭后拼错也能继续下一词") {
                        vm.updateSettings { s -> s.copy(spellRequireRetry = it) }
                    }
                }
            }
            item(key = "custom-backlog") {
                CustomizeSection("漏学补偿") {
                    BacklogRow(
                        intensity = settings.backlogIntensity,
                        strict = settings.strictMakeup,
                        goalWords = settings.dailyGoalWords,
                        goalMode = settings.dailyGoalMode,
                        plan = vm.compensation,
                        activityGoalEnabled = settings.activityGoal.enabled,
                        onSelect = { vm.updateSettings { s -> s.copy(backlogIntensity = it) } },
                        onStrict = { vm.updateSettings { s -> s.copy(strictMakeup = it) } },
                    )
                }
            }
            item(key = "custom-footer") {
                Text(
                    "这里改一项就保存一项。需要卡片字段、算法、提醒或统计布局时，请返回完整设置页。",
                    fontSize = 11.sp,
                    color = CiyiMuted,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
    }

    if (goalDialogOpen) NumberDialog(
        title = "自定义每日目标",
        current = settings.dailyGoalWords,
        hint = if (settings.activityGoal.enabled) "0 到 500 之间的目标单位数，0 表示关闭目标" else "0 到 500 之间的单词数，0 表示关闭目标",
        onDismiss = { goalDialogOpen = false },
        onConfirm = {
            vm.updateSettings { s -> s.copy(dailyGoalWords = it) }
            goalDialogOpen = false
        },
    )
    if (minutesDialogOpen) NumberDialog(
        title = "自定义每日时长",
        current = settings.dailyGoalMinutes,
        hint = "0 到 600 之间的分钟数，0 表示关闭时长门槛",
        max = 600,
        onDismiss = { minutesDialogOpen = false },
        onConfirm = {
            vm.updateSettings { s -> s.copy(dailyGoalMinutes = it) }
            minutesDialogOpen = false
        },
    )
    if (newLimitDialogOpen) NumberDialog(
        title = "自定义每日新词上限",
        current = settings.dailyNewLimit,
        hint = "0 到 999 之间，0 表示不限",
        max = 999,
        onDismiss = { newLimitDialogOpen = false },
        onConfirm = {
            vm.updateSettings { s -> s.copy(dailyNewLimit = it) }
            newLimitDialogOpen = false
        },
    )
    if (reviewLimitDialogOpen) NumberDialog(
        title = "自定义每日复习上限",
        current = settings.dailyReviewLimit,
        hint = "0 到 999 之间，0 表示不限",
        max = 999,
        onDismiss = { reviewLimitDialogOpen = false },
        onConfirm = {
            vm.updateSettings { s -> s.copy(dailyReviewLimit = it) }
            reviewLimitDialogOpen = false
        },
    )
}

@Composable
fun SettingsGuideScreen(
    vm: MainViewModel,
    onDone: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var strictMakeup by rememberSaveable { mutableStateOf(vm.settings.strictMakeup) }
    var draft by rememberSaveable(stateSaver = learningPreferencesSaver) {
        mutableStateOf(LearningPreferences.from(vm.settings))
    }
    var goalDialogOpen by remember { mutableStateOf(false) }
    var minutesDialogOpen by remember { mutableStateOf(false) }
    var newLimitDialogOpen by remember { mutableStateOf(false) }
    var reviewLimitDialogOpen by remember { mutableStateOf(false) }

    val skip: () -> Unit = {
        vm.skipSetupGuide()
        onDone()
    }
    BackHandler {
        if (step > 0) step -= 1 else skip()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
            .navigationBarsPadding()
    ) {
        ScreenHeader(
            title = "学习设置引导",
            subtitle = "3 步确定节奏，随时可跳过",
            onBack = {
                if (step > 0) step -= 1 else skip()
            },
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            item(key = "guide-progress") {
                GuideStepHeader(
                    step = step,
                    title = when (step) {
                        0 -> "先定每日目标"
                        1 -> "再定学习队列"
                        else -> "最后定拼写与补偿"
                    },
                    summary = when (step) {
                        0 -> "目标可以随时调整，先选一个能长期坚持的量。"
                        1 -> "配比只改变队列构成，不会重排到期时间。"
                        else -> "提示越多越轻松；主动回忆与重试会更严格。"
                    },
                )
            }
            when (step) {
                0 -> item(key = "guide-goals") {
                    GoalModeRow(draft.dailyGoalMode) { draft = draft.copy(dailyGoalMode = it) }
                    ChoiceRow(
                        title = "每日词数目标",
                        subtitle = "当天学过的不同单词数，跨词库去重",
                        current = draft.dailyGoalWords,
                        options = DailyGoal.WORD_PRESETS,
                        label = { if (it == 0) "关闭" else "$it 个" },
                        customLabel = "自定义",
                        onCustom = { goalDialogOpen = true },
                    ) { draft = draft.copy(dailyGoalWords = it) }
                    ChoiceRow(
                        title = "每日有效时长",
                        subtitle = "只计前台刷卡，拼写练习不计入",
                        current = draft.dailyGoalMinutes,
                        options = StudyTime.MINUTE_PRESETS,
                        label = { if (it == 0) "关闭" else "$it 分钟" },
                        customLabel = "自定义",
                        onCustom = { minutesDialogOpen = true },
                    ) { draft = draft.copy(dailyGoalMinutes = it) }
                    GuideNote("词数与时长不会伪造记录；没有时长数据的历史日期仍按旧口径承认。")
                }
                1 -> item(key = "guide-queue") {
                    MixRow(draft.newReviewMix) { draft = draft.copy(newReviewMix = it) }
                    ChoiceRow(
                        title = "每日新词上限",
                        subtitle = "0 表示不限",
                        current = draft.dailyNewLimit,
                        options = listOf(0, 10, 20, 50),
                        label = { if (it == 0) "不限" else "$it 个" },
                        customLabel = "自定义",
                        onCustom = { newLimitDialogOpen = true },
                    ) { draft = draft.copy(dailyNewLimit = it) }
                    ChoiceRow(
                        title = "每日复习上限",
                        subtitle = "只限制到期复习卡",
                        current = draft.dailyReviewLimit,
                        options = listOf(0, 50, 100, 200),
                        label = { if (it == 0) "不限" else "$it 个" },
                        customLabel = "自定义",
                        onCustom = { reviewLimitDialogOpen = true },
                    ) { draft = draft.copy(dailyReviewLimit = it) }
                    SettingSwitch("进入时隐藏释义", draft.hideMeaningFirst, "先主动回忆，再查看释义") {
                        draft = draft.copy(hideMeaningFirst = it)
                    }
                    SettingSwitch("复习卡自动穿插", draft.autoInsertReview) {
                        draft = draft.copy(autoInsertReview = it)
                    }
                }
                else -> item(key = "guide-spelling") {
                    SettingSwitch("显示单词长度", draft.spellShowLength) {
                        draft = draft.copy(spellShowLength = it)
                    }
                    SettingSwitch("提示首字母", draft.spellShowFirst) {
                        draft = draft.copy(spellShowFirst = it)
                    }
                    SettingSwitch("拼对后自动下一词", draft.spellAutoAdvance) {
                        draft = draft.copy(spellAutoAdvance = it)
                    }
                    SettingSwitch("拼错后需重新拼对", draft.spellRequireRetry) {
                        draft = draft.copy(spellRequireRetry = it)
                    }
                    BacklogRow(
                        intensity = draft.backlogIntensity,
                        strict = strictMakeup,
                        goalWords = draft.dailyGoalWords,
                        goalMode = draft.dailyGoalMode,
                        plan = null,
                        preview = true,
                        onSelect = { draft = draft.copy(backlogIntensity = it) },
                        onStrict = { strictMakeup = it },
                    )
                    GuideNote("本次配置：${learningGoalLabel(draft)} · ${draft.newReviewMix.label} · ${if (draft.spellRequireRetry) "拼错重试" else "拼错可继续"}")
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step > 0) {
                    OutlinedButton(onClick = { step -= 1 }, modifier = Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget)) {
                        Text("上一步")
                    }
                }
                Button(
                    onClick = {
                        if (step < 2) step += 1 else {
                            if (vm.completeSetupGuide(draft, strictMakeup)) onDone()
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget),
                ) {
                    Text(if (step < 2) "下一步" else "完成并保存")
                }
            }
            TextButton(onClick = skip, modifier = Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget)) {
                Text("稍后设置", color = CiyiInkSoft)
            }
        }
    }

    if (goalDialogOpen) NumberDialog(
        title = "自定义每日词数",
        current = draft.dailyGoalWords,
        hint = "0 到 500 之间，0 表示关闭",
        onDismiss = { goalDialogOpen = false },
        onConfirm = {
            draft = draft.copy(dailyGoalWords = it)
            goalDialogOpen = false
        },
    )
    if (minutesDialogOpen) NumberDialog(
        title = "自定义每日时长",
        current = draft.dailyGoalMinutes,
        hint = "0 到 600 分钟，0 表示关闭",
        max = 600,
        onDismiss = { minutesDialogOpen = false },
        onConfirm = {
            draft = draft.copy(dailyGoalMinutes = it)
            minutesDialogOpen = false
        },
    )
    if (newLimitDialogOpen) NumberDialog(
        title = "自定义每日新词上限",
        current = draft.dailyNewLimit,
        hint = "0 到 999 之间，0 表示不限",
        max = 999,
        onDismiss = { newLimitDialogOpen = false },
        onConfirm = {
            draft = draft.copy(dailyNewLimit = it)
            newLimitDialogOpen = false
        },
    )
    if (reviewLimitDialogOpen) NumberDialog(
        title = "自定义每日复习上限",
        current = draft.dailyReviewLimit,
        hint = "0 到 999 之间，0 表示不限",
        max = 999,
        onDismiss = { reviewLimitDialogOpen = false },
        onConfirm = {
            draft = draft.copy(dailyReviewLimit = it)
            reviewLimitDialogOpen = false
        },
    )
}

@Composable
private fun CustomizeSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = CiyiMuted)
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = CiyiHairline)
        content()
    }
}

@Composable
private fun GuideStepHeader(step: Int, title: String, summary: String) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (index <= step) CiyiAccent else CiyiHairline)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("第 ${step + 1} / 3 步", fontSize = 11.sp, color = CiyiAccent)
        Spacer(Modifier.height(3.dp))
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
        Spacer(Modifier.height(4.dp))
        Text(summary, fontSize = 12.sp, color = CiyiMuted)
    }
}

@Composable
private fun GuideNote(text: String) {
    CiyiPanel(
        modifier = Modifier.padding(top = 8.dp),
        contentPadding = 12.dp,
    ) {
        Text(text, fontSize = 11.sp, color = CiyiMuted)
    }
}

private fun presetSummary(preferences: LearningPreferences): String = buildString {
    append(learningGoalLabel(preferences))
    append(" · 新词 ")
    append(if (preferences.dailyNewLimit == 0) "不限" else "${preferences.dailyNewLimit} 个")
    append(" · 复习 ")
    append(if (preferences.dailyReviewLimit == 0) "不限" else "${preferences.dailyReviewLimit} 个")
    append(" · ")
    append(if (preferences.hideMeaningFirst) "先回忆" else "先看释义")
    append(" · ")
    append(if (preferences.spellRequireRetry) "拼错重试" else "拼错可继续")
}

private fun learningGoalLabel(preferences: LearningPreferences): String = when (preferences.dailyGoalMode) {
    GoalMode.WORDS -> if (preferences.dailyGoalWords == 0) "目标关闭" else "每日 ${preferences.dailyGoalWords} 词"
    GoalMode.MINUTES -> if (preferences.dailyGoalMinutes == 0) "目标关闭" else "每日 ${preferences.dailyGoalMinutes} 分钟"
    GoalMode.BOTH -> "每日 ${preferences.dailyGoalWords} 词 + ${preferences.dailyGoalMinutes} 分钟"
}

private val learningPreferencesSaver = listSaver<LearningPreferences, Any>(
    save = {
        listOf(
            it.dailyGoalMode.name,
            it.dailyGoalWords,
            it.dailyGoalMinutes,
            it.dailyNewLimit,
            it.dailyReviewLimit,
            it.newReviewMix.name,
            it.hideMeaningFirst,
            it.autoInsertReview,
            it.repeatMode.name,
            it.spellShowLength,
            it.spellShowFirst,
            it.spellAutoAdvance,
            it.spellRequireRetry,
            it.backlogIntensity,
        )
    },
    restore = {
        LearningPreferences(
            dailyGoalMode = GoalMode.valueOf(it[0] as String),
            dailyGoalWords = it[1] as Int,
            dailyGoalMinutes = it[2] as Int,
            dailyNewLimit = it[3] as Int,
            dailyReviewLimit = it[4] as Int,
            newReviewMix = MixStep.valueOf(it[5] as String),
            hideMeaningFirst = it[6] as Boolean,
            autoInsertReview = it[7] as Boolean,
            repeatMode = RepeatMode.valueOf(it[8] as String),
            spellShowLength = it[9] as Boolean,
            spellShowFirst = it[10] as Boolean,
            spellAutoAdvance = it[11] as Boolean,
            spellRequireRetry = it[12] as Boolean,
            backlogIntensity = it[13] as Int,
        )
    },
)
