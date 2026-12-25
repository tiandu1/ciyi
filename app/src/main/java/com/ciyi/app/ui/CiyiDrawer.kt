package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import com.ciyi.app.BuildConfig
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.Compensation
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPolicy
import com.ciyi.app.core.StudyMix
import com.ciyi.app.core.StudyTime
import com.ciyi.app.data.AccentMode
import com.ciyi.app.data.AlgoMode
import com.ciyi.app.data.BankInfo
import com.ciyi.app.data.ThemeMode
import com.ciyi.app.data.TtsSpeaker

@Composable
fun CiyiDrawer(
    vm: MainViewModel,
    onClose: () -> Unit,
    onImportFile: () -> Unit,
    onShowTemplate: () -> Unit,
    onDeleteBank: (BankInfo) -> Unit,
    onRenameBank: (BankInfo) -> Unit,
    onResetBank: () -> Unit,
    onExport: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPack: () -> Unit,
    onImportPack: () -> Unit,
    onRestore: () -> Unit,
    onUndo: () -> Unit,
    onDiscardUndo: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSpell: () -> Unit,
    onOpenQuiz: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenLeech: () -> Unit,
    onOpenSmartCollections: () -> Unit,
    onOpenPacks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onReminderToggle: (Boolean) -> Unit,
    onRemindersMasterToggle: (Boolean) -> Unit
) {
    var goalDialogOpen by remember { mutableStateOf(false) }
    var minutesDialogOpen by remember { mutableStateOf(false) }
    ModalDrawerSheet(
        modifier = Modifier
            .width(322.dp)
            .fillMaxHeight(),
        drawerShape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp),
        drawerContainerColor = CiyiBg,
        drawerContentColor = CiyiInk
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(30.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "词忆",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 3.sp,
                    color = CiyiInk
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "ciyi",
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    color = CiyiMuted,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "离线 · 间隔重复 · 上下滑动",
                fontSize = 11.5.sp,
                color = CiyiMuted,
                letterSpacing = 0.6.sp
            )

            Spacer(Modifier.height(22.dp))
            ActionRow(
                title = "设置",
                subtitle = "搜索设置项 · 分组折叠 · 恢复默认",
                onClick = {
                    onClose()
                    onOpenSettings()
                }
            ) { SettingsIcon(Modifier.size(19.dp), CiyiAccent) }

            Spacer(Modifier.height(14.dp))
            DrawerSection(title = "词库", expanded = vm.isSectionExpanded("词库"), onToggle = { vm.toggleSection("词库") }) {
            vm.banks.forEach { bank ->
                BankRow(
                    bank = bank,
                    selected = bank.id == vm.currentBankId,
                    onClick = {
                        vm.selectBank(bank.id)
                        onClose()
                    },
                    onDelete = { onDeleteBank(bank) },
                    onRename = { onRenameBank(bank) }
                )
            }
            if (vm.banks.isEmpty()) {
                Text(
                    "还没有词库，去「词库包管理」下载或导入词本",
                    fontSize = 11.5.sp,
                    color = CiyiMuted,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            ActionRow(
                title = "词库包管理",
                subtitle = "下载 / 更新 / 删除内置与下载词库",
                onClick = {
                    onClose()
                    onOpenPacks()
                }
            ) { ChevronDownIcon(Modifier.size(17.dp), CiyiMuted) }

            Spacer(Modifier.height(14.dp))
            ActionRow(
                title = "导入词本",
                subtitle = "CSV / JSON / TXT / APKG · 导入为自定义词本",
                onClick = {
                    onClose()
                    onImportFile()
                }
            ) { PlusIcon(Modifier.size(19.dp), CiyiInkSoft) }

            ActionRow(
                title = "导入模板与字段说明",
                subtitle = "查看模板内容",
                onClick = onShowTemplate
            ) { ChevronDownIcon(Modifier.size(17.dp), CiyiMuted) }

            if (vm.stats.due > 0 && !vm.reviewOnly) {
                ActionRow(
                    title = "开始复习",
                    subtitle = "${vm.stats.due} 个单词已到期",
                    accent = true,
                    onClick = {
                        vm.startReviewOnly()
                        onClose()
                    }
                ) { CheckIcon(Modifier.size(18.dp), CiyiAccent) }
            }
            if (vm.reviewOnly) {
                ActionRow(
                    title = "退出复习模式",
                    subtitle = "回到新词流",
                    onClick = {
                        vm.exitReviewOnly()
                        onClose()
                    }
                ) { ChevronUpIcon(Modifier.size(17.dp), CiyiMuted) }
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline)
            Spacer(Modifier.height(22.dp))

            }
            DrawerSection(title = "学习工具", expanded = vm.isSectionExpanded("学习工具"), onToggle = { vm.toggleSection("学习工具") }) {
            ActionRow(
                title = "学习统计",
                subtitle = "连续天数 · 30 天热力 · 自评分布",
                onClick = {
                    onClose()
                    onOpenStats()
                }
            ) { StatsIcon(Modifier.size(18.dp), CiyiAccent) }

            ActionRow(
                title = "徽章墙",
                subtitle = "学习成就 · 分类进度 · 解锁时间",
                onClick = {
                    onClose()
                    onOpenAchievements()
                }
            ) { StarIcon(Modifier.size(18.dp), CiyiAccent) }

            ActionRow(
                title = "搜索词条",
                subtitle = "单词或中文释义",
                onClick = {
                    onClose()
                    onOpenSearch()
                }
            ) { SearchIcon(Modifier.size(18.dp), CiyiInkSoft) }

            ActionRow(
                title = "拼写练习",
                subtitle = if (vm.settings.activityGoal.enabled && vm.settings.activityGoal.includeSpelling) {
                    "看释义拼单词 · 已计入每日目标加权"
                } else {
                    "看释义拼单词 · 不计入每日目标"
                },
                onClick = {
                    onClose()
                    onOpenSpell()
                }
            ) { Text("拼", fontSize = 11.sp, color = CiyiInkSoft) }

            ActionRow(
                title = "自主小测",
                subtitle = "自选词 · 不计时 · 不改复习排期",
                onClick = {
                    onClose()
                    onOpenQuiz()
                }
            ) { CheckIcon(Modifier.size(18.dp), CiyiInkSoft) }

            ActionRow(
                title = "卡片夹",
                subtitle = if (vm.folderItemCount > 0) {
                    "${vm.folders.size} 个夹 · 共 ${vm.folderItemCount} 词 · 长按卡片放入"
                } else {
                    "还没放入单词 · 长按卡片拿起即可放入"
                },
                onClick = {
                    onClose()
                    onOpenBookmarks()
                }
            ) { StarIcon(Modifier.size(18.dp), CiyiAccent, filled = vm.folderItemCount > 0) }

            ActionRow(
                title = "智能集合",
                subtitle = "到期 · 薄弱 · 最近出错 · 新词 · 回炉 · 多义",
                onClick = {
                    onClose()
                    onOpenSmartCollections()
                }
            ) { Text("集", fontSize = 12.sp, color = CiyiInkSoft) }

            ActionRow(
                title = "难词处理",
                subtitle = "遗忘 ≥ ${MainViewModel.LEECH_MIN_LAPSES} 次：降难度 / 重置 / 忽略",
                onClick = {
                    onClose()
                    onOpenLeech()
                }
            ) { Text("!", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CiyiWarn) }

            ActionRow(
                title = "学习记录",
                subtitle = "回看每次评分 · 更正误标或再练一次",
                onClick = {
                    onClose()
                    onOpenHistory()
                }
            ) { Text("录", fontSize = 12.sp, color = CiyiInkSoft) }

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "外观", expanded = vm.isSectionExpanded("外观"), onToggle = { vm.toggleSection("外观") }) {
            ThemeRow(vm.settings.themeMode) { mode ->
                vm.updateSettings { s -> s.copy(themeMode = mode) }
            }
            AccentRow(vm.settings.accentMode) { accent ->
                vm.updateSettings { s -> s.copy(accentMode = accent) }
            }

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "卡片字段", expanded = vm.isSectionExpanded("卡片字段"), onToggle = { vm.toggleSection("卡片字段") }) {
            SettingSwitch("音标", vm.settings.showPhonetic) {
                vm.updateSettings { s -> s.copy(showPhonetic = it) }
            }
            SettingSwitch("词性", vm.settings.showPos, subtitle = "正面显示 v. / n. / adj. 等") {
                vm.updateSettings { s -> s.copy(showPos = it) }
            }
            SettingSwitch("中文释义", vm.settings.showMeaning) {
                vm.updateSettings { s -> s.copy(showMeaning = it) }
            }
            SettingSwitch("例句", vm.settings.showExample) {
                vm.updateSettings { s -> s.copy(showExample = it) }
            }
            SettingSwitch("助记", vm.settings.showMnemonic) {
                vm.updateSettings { s -> s.copy(showMnemonic = it) }
            }
            SettingSwitch("个人笔记", vm.settings.showPersonalNote, subtitle = "卡片背面显示，不受释义开关影响") {
                vm.updateSettings { s -> s.copy(showPersonalNote = it) }
            }

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "学习", expanded = vm.isSectionExpanded("学习"), onToggle = { vm.toggleSection("学习") }) {
            SettingSwitch("进入时隐藏释义", vm.settings.hideMeaningFirst) {
                vm.updateSettings { s -> s.copy(hideMeaningFirst = it) }
            }
            SettingSwitch("复习卡自动穿插", vm.settings.autoInsertReview) {
                vm.updateSettings { s -> s.copy(autoInsertReview = it) }
            }
            ChoiceRow(
                title = "重现强度",
                subtitle = when (vm.settings.repeatMode) {
                    RepeatMode.COUNTS -> "判坏后隔几张重现：生词 3 张、模糊 8 张（默认）"
                    RepeatMode.MINUTES -> "判坏后按时间重现：生词 1 分钟、模糊 10 分钟，仅本次会话"
                },
                current = vm.settings.repeatMode.ordinal,
                options = listOf(RepeatMode.COUNTS.ordinal, RepeatMode.MINUTES.ordinal),
                label = { if (it == RepeatMode.COUNTS.ordinal) "按张数" else "按分钟" }
            ) { vm.updateSettings { s -> s.copy(repeatMode = if (it == RepeatMode.MINUTES.ordinal) RepeatMode.MINUTES else RepeatMode.COUNTS) } }
            SettingSwitch(
                "只学核心词",
                vm.settings.coreOnly,
                subtitle = "新词与复习只取高频核心词"
            ) {
                vm.updateSettings { s -> s.copy(coreOnly = it) }
            }

            Spacer(Modifier.height(10.dp))
            AlgoRow(vm.settings.algoMode) { algo ->
                vm.updateSettings { s -> s.copy(algoMode = algo) }
            }

            MixRow(vm.settings.newReviewMix) { mix ->
                vm.updateSettings { s -> s.copy(newReviewMix = mix) }
            }

            Spacer(Modifier.height(10.dp))
            ChoiceRow(
                title = "每日新词上限",
                subtitle = "达到上限后当天不再出现新词",
                current = vm.settings.dailyNewLimit,
                options = listOf(0, 10, 20, 50),
                label = { if (it == 0) "不限" else "$it 个" }
            ) { vm.updateSettings { s -> s.copy(dailyNewLimit = it) } }

            ChoiceRow(
                title = "每日复习上限",
                subtitle = "只限制到期复习卡，不影响已学统计",
                current = vm.settings.dailyReviewLimit,
                options = listOf(0, 50, 100, 200),
                label = { if (it == 0) "不限" else "$it 个" }
            ) { vm.updateSettings { s -> s.copy(dailyReviewLimit = it) } }
            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "拼写", expanded = vm.isSectionExpanded("拼写"), onToggle = { vm.toggleSection("拼写") }) {
            SettingSwitch("显示单词长度", vm.settings.spellShowLength) {
                vm.updateSettings { s -> s.copy(spellShowLength = it) }
            }
            SettingSwitch("提示首字母", vm.settings.spellShowFirst) {
                vm.updateSettings { s -> s.copy(spellShowFirst = it) }
            }
            SettingSwitch("进入拼写自动朗读", vm.settings.spellAutoSpeak,
                subtitle = "每个新词读一遍，不联网") {
                vm.updateSettings { s -> s.copy(spellAutoSpeak = it) }
            }
            SettingSwitch("拼对后自动下一词", vm.settings.spellAutoAdvance) {
                vm.updateSettings { s -> s.copy(spellAutoAdvance = it) }
            }
            SettingSwitch("拼错后需重新拼对", vm.settings.spellRequireRetry) {
                vm.updateSettings { s -> s.copy(spellRequireRetry = it) }
            }
            SettingSwitch(
                "使用系统输入法",
                vm.settings.spellUseSystemKeyboard,
                subtitle = "默认用应用内键盘：系统输入法的英文候选会直接提示答案"
            ) {
                vm.updateSettings { s -> s.copy(spellUseSystemKeyboard = it) }
            }

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "每日目标", expanded = vm.isSectionExpanded("每日目标"), onToggle = { vm.toggleSection("每日目标") }) {
            val activityGoal = vm.settings.activityGoal
            GoalModeRow(vm.settings.dailyGoalMode) { mode ->
                vm.updateSettings { s -> s.copy(dailyGoalMode = mode) }
            }
            SettingSwitch(
                label = "按活动次数加权",
                checked = activityGoal.enabled,
                subtitle = if (activityGoal.enabled) {
                    val spelling = if (activityGoal.includeSpelling) "${activityGoal.spellingWeight}×" else "关闭"
                    "新词 ${activityGoal.newWordWeight}× · 复习 ${activityGoal.reviewWeight}× · 专项 ${activityGoal.practiceWeight}× · 拼写 $spelling；完整权重在设置页"
                } else {
                    "关闭时按跨库去重词数；完整权重在设置页"
                }
            ) { vm.updateSettings { s -> s.copy(activityGoal = s.activityGoal.copy(enabled = it)) } }
            ChoiceRow(
                title = if (activityGoal.enabled) "今日达标单位数" else "今日达标词数",
                subtitle = when {
                    activityGoal.enabled && vm.settings.dailyGoalMode == GoalMode.MINUTES -> "活动加权单位不参与时长档打卡 · 仍用于漏学补偿"
                    activityGoal.enabled -> "按当天活动次数加权 · 同类跨词库去重"
                    vm.settings.dailyGoalMode == GoalMode.MINUTES -> "时长档下词数不参与打卡 · 仍用于漏学补偿"
                    else -> "当天学过多少个不同单词算打卡 · 跨词库去重"
                },
                current = vm.settings.dailyGoalWords,
                options = DailyGoal.WORD_PRESETS,
                label = { if (it == 0) "关闭" else if (activityGoal.enabled) "$it 单位" else "$it 个" },
                customLabel = "自定义",
                onCustom = { goalDialogOpen = true }
            ) { vm.updateSettings { s -> s.copy(dailyGoalWords = it) } }

            if (vm.settings.dailyGoalMode != GoalMode.WORDS) {
                ChoiceRow(
                    title = "今日达标时长",
                    subtitle = "前台刷卡的有效时长 · 拼写练习不计入",
                    current = vm.settings.dailyGoalMinutes,
                    options = StudyTime.MINUTE_PRESETS,
                    label = { if (it == 0) "关闭" else "$it 分钟" },
                    customLabel = "自定义",
                    onCustom = { minutesDialogOpen = true }
                ) { vm.updateSettings { s -> s.copy(dailyGoalMinutes = it) } }
            }

            ChoiceRow(
                title = "一天从几点算起",
                subtitle = "分界点之前的学习归前一天 · 统计与打卡共用",
                current = vm.settings.dayBoundaryHour,
                options = DailyGoal.BOUNDARY_PRESETS,
                label = { if (it == 0) "零点" else "凌晨 $it 点" }
            ) { vm.updateSettings { s -> s.copy(dayBoundaryHour = it) } }

            ChoiceRow(
                title = "每月补签次数",
                subtitle = "只补打卡展示，不伪造学习记录",
                current = vm.settings.makeupQuota,
                options = DailyGoal.MAKEUP_PRESETS,
                label = { if (it == 0) "关闭" else "$it 次" }
            ) { vm.updateSettings { s -> s.copy(makeupQuota = it) } }

            BacklogRow(
                intensity = vm.settings.backlogIntensity,
                strict = vm.settings.strictMakeup,
                goalWords = vm.settings.dailyGoalWords,
                goalMode = vm.settings.dailyGoalMode,
                plan = vm.compensation,
                activityGoalEnabled = vm.settings.activityGoal.enabled,
                onSelect = { value -> vm.updateSettings { s -> s.copy(backlogIntensity = value) } },
                onStrict = { value -> vm.updateSettings { s -> s.copy(strictMakeup = value) } }
            )

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "个人挑战", expanded = vm.isSectionExpanded("个人挑战"), onToggle = { vm.toggleSection("个人挑战") }) {
            SettingSwitch(
                "开启挑战",
                vm.settings.challengeEnabled,
                subtitle = "自己设的目标 · 达成记录单独列，不影响打卡与连续天数 · 不弹窗不通知"
            ) { vm.updateSettings { s -> s.copy(challengeEnabled = it) } }
            if (vm.settings.challengeEnabled) {
                ChoiceRow(
                    title = "挑战天数",
                    subtitle = "从开启那天起的窗口",
                    current = vm.settings.challengeDays,
                    options = Challenge.DAY_PRESETS,
                    label = { "$it 天" }
                ) { vm.updateSettings { s -> s.copy(challengeDays = it) } }
                ChoiceRow(
                    title = "累计词数",
                    subtitle = "窗口内学多少个不同单词算达成",
                    current = vm.settings.challengeTargetWords,
                    options = Challenge.WORD_PRESETS,
                    label = { "$it 词" }
                ) { vm.updateSettings { s -> s.copy(challengeTargetWords = it) } }
                vm.challengeProgress?.let { p ->
                    if (!p.inactive) Text(
                        when {
                            p.met -> "已达成：${p.learned} / ${p.targetWords} 词"
                            p.expired -> "未达成：${p.learned} / ${p.targetWords} 词（窗口已过）"
                            else -> "进行中：${p.learned} / ${p.targetWords} 词，还差 ${p.remaining}"
                        },
                        fontSize = 11.sp, color = CiyiMuted, modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "提醒", expanded = vm.isSectionExpanded("提醒"), onToggle = { vm.toggleSection("提醒") }) {
            val reminders = vm.settings.reminders
            val due = reminders.ruleFor(ReminderKind.DUE)
            SettingSwitch(
                "主动提醒",
                reminders.enabled,
                subtitle = "关闭时不发送任何通知 · 正常进度与小组件不受影响"
            ) { onRemindersMasterToggle(it) }

            SettingSwitch(
                "到期复习提醒",
                due.enabled,
                subtitle = if (reminders.enabled) {
                    "有到期卡时才发送本地通知 · 不需要联网"
                } else {
                    "先打开「主动提醒」"
                },
                enabled = reminders.enabled
            ) { onReminderToggle(it) }

            if (reminders.enabled && due.enabled) {
                val minutes = due.minuteOfDay
                ChoiceRow(
                    title = "到期复习时间",
                    subtitle = if (minutes in ReminderPolicy.TIME_PRESETS) {
                        "系统省电策略可能让通知略有延迟"
                    } else {
                        "备份带回的 ${ReminderPolicy.label(minutes / 60, minutes % 60)} · 点任一档可归位"
                    },
                    current = minutes,
                    options = ReminderPolicy.TIME_PRESETS,
                    label = { ReminderPolicy.label(it / 60, it % 60) }
                ) { value ->
                    vm.updateSettings { s ->
                        val current = s.reminders.ruleFor(ReminderKind.DUE)
                        s.copy(reminders = s.reminders.withRule(current.copy(minuteOfDay = value)))
                    }
                }
                ReminderStyleRow(
                    sound = reminders.sound,
                    vibrate = reminders.vibrate,
                    pop = reminders.pop,
                    onChange = { sound, vibrate, pop ->
                        vm.updateSettings { s ->
                            s.copy(reminders = s.reminders.copy(sound = sound, vibrate = vibrate, pop = pop))
                        }
                    }
                )
            }

            Spacer(Modifier.height(14.dp))
            }
            DrawerSection(title = "发音", expanded = vm.isSectionExpanded("发音"), onToggle = { vm.toggleSection("发音") }) {
            RateRow(vm.settings.ttsRate) { rate ->
                vm.updateSettings { s -> s.copy(ttsRate = rate) }
            }
            Text(
                text = when (vm.tts.status) {
                    TtsSpeaker.Status.READY -> "系统离线语音 · 不需要联网"
                    TtsSpeaker.Status.INIT -> "语音引擎初始化中…"
                    TtsSpeaker.Status.UNAVAILABLE -> vm.tts.error ?: "当前设备不支持离线朗读"
                },
                fontSize = 10.sp,
                color = CiyiMuted,
                modifier = Modifier.padding(start = 2.dp, top = 7.dp)
            )

            Spacer(Modifier.height(24.dp))
            }
            HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline)
            Spacer(Modifier.height(16.dp))

            if (vm.undoCount > 0) {
                val failure = vm.undoError
                ActionRow(
                    title = "撤销上一次标记",
                    subtitle = failure?.let { "撤销失败：$it" } ?: "还有 ${vm.undoCount} 步可撤销",
                    accent = failure == null,
                    onClick = {
                        onClose()
                        onUndo()
                    }
                ) { Text("↶", fontSize = 16.sp, color = if (failure == null) CiyiAccent else CiyiMuted) }
                if (failure != null) {
                    ActionRow(
                        title = "放弃这条撤销",
                        subtitle = "只移除这条撤不掉的凭据，学习记录与排期不变",
                        onClick = {
                            onClose()
                            onDiscardUndo()
                        }
                    ) { Text("×", fontSize = 15.sp, color = CiyiInkSoft) }
                }
            }

            ActionRow(
                title = "导出数据备份",
                subtitle = "JSON · 含词库、进度与记录；不含主题和提醒开关",
                onClick = {
                    onClose()
                    onExport()
                }
            ) { Text("↑", fontSize = 15.sp, color = CiyiInkSoft) }

            ActionRow(
                title = "导出当前词库 CSV",
                subtitle = "单词字段 + 学习进度，可用 Excel 打开",
                onClick = {
                    onClose()
                    onExportCsv()
                }
            ) { Text("表", fontSize = 11.sp, color = CiyiInkSoft) }

            ActionRow(
                title = "导出词库包",
                subtitle = "ZIP · 可传到其他设备导入",
                onClick = {
                    onClose()
                    onExportPack()
                }
            ) { Text("包", fontSize = 11.sp, color = CiyiInkSoft) }

            ActionRow(
                title = "导入词库包",
                subtitle = "ZIP · 差量合并，只补新增与空字段",
                onClick = {
                    onClose()
                    onImportPack()
                }
            ) { Text("⇄", fontSize = 14.sp, color = CiyiInkSoft) }

            ActionRow(
                title = "从备份恢复",
                subtitle = "JSON · 合并或替换；保留本机主题与提醒开关",
                onClick = {
                    onClose()
                    onRestore()
                }
            ) { Text("↓", fontSize = 15.sp, color = CiyiInkSoft) }

            Spacer(Modifier.height(14.dp))
            ActionRow(
                title = "重置当前词库进度",
                subtitle = "清除学习记录与复习队列",
                danger = true,
                onClick = onResetBank
            ) { Text("↺", fontSize = 16.sp, color = CiyiWarn) }

            Spacer(Modifier.height(18.dp))
            Text(
                "版本 ${BuildConfig.VERSION_NAME} · 所有数据仅存本机",
                fontSize = 10.5.sp,
                color = CiyiMuted.copy(alpha = 0.8f),
                letterSpacing = 0.4.sp
            )
            Spacer(Modifier.height(26.dp))

            if (goalDialogOpen) NumberDialog(
                title = "自定义每日目标",
                current = vm.settings.dailyGoalWords,
                hint = if (vm.settings.activityGoal.enabled) "0 到 500 之间的目标单位数，0 表示关闭目标" else "0 到 500 之间的单词数，0 表示关闭目标",
                onDismiss = { goalDialogOpen = false },
                onConfirm = { n ->
                    vm.updateSettings { s -> s.copy(dailyGoalWords = n) }
                    goalDialogOpen = false
                }
            )

            if (minutesDialogOpen) NumberDialog(
                title = "自定义每日时长",
                current = vm.settings.dailyGoalMinutes,
                hint = "0 到 600 之间的分钟数，0 表示关闭时长门槛",
                max = 600,
                onDismiss = { minutesDialogOpen = false },
                onConfirm = { n ->
                    vm.updateSettings { s -> s.copy(dailyGoalMinutes = n) }
                    minutesDialogOpen = false
                }
            )
        }
    }
}

@Composable
internal fun NumberDialog(
    title: String,
    current: Int,
    hint: String,
    max: Int = 500,
    min: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter { it.isDigit() }.take(3) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text(hint, fontSize = 10.5.sp, color = CiyiMuted)
            }
        },
        confirmButton = {
            TextButton(enabled = value != null && value in min..max, onClick = { onConfirm(value ?: min) }) {
                Text("保存", color = CiyiAccent, fontSize = 14.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = CiyiInkSoft, fontSize = 14.sp) }
        }
    )
}

/**
 * 可折叠分组：组头是标题 + 箭头，点它整段在头下方滑出/收回。
 * 段内内容原样搬进来（不改任何控件与文案），只是不再永远占着高度。
 */
@Composable
internal fun DrawerSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            // 分组头只有 10.5sp 的「收起」和标题，量出来 36dp，够不到 48dp 触控底线（自测报告 70 节 dev50）
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clickable(onClickLabel = if (expanded) "收起 $title" else "展开 $title") { onToggle() }
            .semantics { contentDescription = "$title 分组，${if (expanded) "已展开" else "已收起"}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = CiyiMuted,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (expanded) "收起" else "展开",
            fontSize = 10.5.sp,
            color = CiyiMuted.copy(alpha = 0.8f)
        )
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
            contentAlignment = Alignment.Center
        ) { ChevronDownIcon(Modifier.size(14.dp), CiyiMuted) }
    }
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        Column(content = content)
    }
}

@Composable
internal fun BankRow(
    bank: BankInfo,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = bank.name,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) CiyiAccent else CiyiInk,
                letterSpacing = 0.2.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${bank.total} 词 · 核心 ${bank.coreTotal} · 已学 ${bank.learned}" +
                    if (bank.due > 0) " · 待复习 ${bank.due}" else "",
                fontSize = 10.5.sp,
                color = CiyiMuted
            )
        }
        if (selected) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(CiyiAccent, CircleShape)
            )
        }
        if (!bank.builtin) {
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier
                    .size(CiyiTokens.Size.touchTarget)
                    .clip(RoundedCornerShape(CiyiTokens.Radius.small))
                    .semantics { contentDescription = "重命名词本 ${bank.name}" }
                    .clickable(onClick = onRename),
                contentAlignment = Alignment.Center
            ) {
                PencilIcon(Modifier.size(16.dp), CiyiMuted.copy(alpha = 0.85f))
            }
        }
        // WS5/B：内置/下载/本地/自定义词库全部可删（删除确认文案与残留清理见 PackDelete/deleteBank）。
        Spacer(Modifier.width(2.dp))
        Box(
            Modifier
                .size(CiyiTokens.Size.touchTarget)
                .clip(RoundedCornerShape(CiyiTokens.Radius.small))
                .semantics { contentDescription = "删除词本 ${bank.name}" }
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            TrashIcon(Modifier.size(17.dp), CiyiMuted.copy(alpha = 0.85f))
        }
    }
}

@Composable
internal fun ActionRow(
    title: String,
    subtitle: String,
    accent: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(RoundedCornerShape(CiyiTokens.Radius.small))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 字形图标随系统字号一起长高，否则 1.5× 起会被 20dp 方框裁成残片。
        val iconWidth = 20.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Box(Modifier.width(iconWidth), contentAlignment = Alignment.Center) { trailing() }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                color = when {
                    danger -> CiyiWarn
                    accent -> CiyiAccent
                    else -> CiyiInk
                }
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(subtitle, fontSize = 10.5.sp, color = CiyiMuted)
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun MixRow(current: MixStep, onSelect: (MixStep) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("新词与复习配比", fontSize = 14.5.sp, color = CiyiInk)
        Spacer(Modifier.height(1.dp))
        Text("只决定队列里两者的多少，不改算法算出的复习时间", fontSize = 10.5.sp, color = CiyiMuted)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)
        ) {
            StudyMix.STEPS.forEach { step ->
                CiyiChoiceChip(
                    label = if (step.recommended) "${step.label} · 推荐" else step.label,
                    selected = step == current,
                ) { onSelect(step) }
            }
        }
    }
}

/**
 * 漏学补偿强度。滑块改的是「今天建议多学几个目标单位」，不改复习时间、不动历史记录，
 * 追加量还会被实际欠账裁一次，所以读数里始终给出待补总量。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun BacklogRow(
    intensity: Int,
    strict: Boolean,
    goalWords: Int,
    goalMode: GoalMode,
    plan: Compensation?,
    preview: Boolean = false,
    activityGoalEnabled: Boolean = false,
    onSelect: (Int) -> Unit,
    onStrict: (Boolean) -> Unit,
) {
    val steps = Backlog.INTENSITY_PRESETS
    val perStop = steps.map { Backlog.addFor(goalWords, it) }
    val add = plan?.todayAdd ?: perStop[steps.indexOf(intensity.coerceIn(0, Backlog.MAX_INTENSITY)).coerceAtLeast(0)]
    val unit = if (activityGoalEnabled) "单位" else "个"
    val threshold = if (activityGoalEnabled) "单位门槛" else "词数门槛"
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("漏学补偿", fontSize = 14.5.sp, color = CiyiInk)
        Spacer(Modifier.height(1.dp))
        Text("把近 30 天「学过但没学够」的差额摊到每天，不改复习时间", fontSize = 10.5.sp, color = CiyiMuted)
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                goalWords <= 0 -> "$threshold 已关闭，补偿暂不生效"
                plan == null && !preview -> "正在读取学习记录…"
                plan == null && add <= 0 -> "当前选择不追加 · 保存后按近 30 天记录校准"
                plan == null -> "按当前目标估算：每天多学 $add $unit，保存后按记录校准"
                plan.backlogWords <= 0 && goalMode != GoalMode.WORDS -> "最近没有欠下的进度 · 打卡按所选口径判定"
                plan.backlogWords <= 0 -> "最近没有欠下的进度，今天学满 $goalWords $unit 就算完成"
                add <= 0 -> "不追加任务 · 仍欠 ${plan.backlogWords} $unit"
                else -> "今天多学 $add $unit · 近 30 天欠 ${plan.backlogWords} $unit（来自 ${plan.owedDays} 天）"
            },
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = CiyiAccent
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)
        ) {
            steps.forEachIndexed { stepIndex, step ->
                // 门槛关闭时各档追加量都是 0，档位片退化成强度序号，避免出现四个同文「多学 0 个」
                CiyiChoiceChip(
                    label = when {
                        step == 0 -> "不追加"
                        goalWords <= 0 -> "强度 $step"
                        else -> "多学 ${perStop[stepIndex]} $unit"
                    },
                    selected = step == intensity.coerceIn(0, Backlog.MAX_INTENSITY),
                ) { onSelect(step) }
            }
        }
        Spacer(Modifier.height(4.dp))
        SettingSwitch(
            "补偿计入打卡",
            strict,
            subtitle = when {
                goalMode == GoalMode.MINUTES -> "时长档下不参与打卡 · 保留${if (activityGoalEnabled) "单位" else "词数"}档的设置"
                goalMode == GoalMode.BOTH -> "仅调整${if (activityGoalEnabled) "单位" else "词数"}门槛 · 仍须满足时长门槛"
                strict && plan != null && plan.todayAdd > 0 ->
                    "开启后今天要有 ${plan.todayTarget} $unit 才算打卡"
                strict -> "开启后达标要看目标加补偿的${if (activityGoalEnabled) "加权单位" else "词数"}"
                else -> "默认关闭 · 学满保底目标就算打卡，补偿单独显示"
            },
            enabled = goalMode != GoalMode.MINUTES
        ) { onStrict(it) }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ChoiceRow(
    title: String,
    subtitle: String,
    current: Int,
    options: List<Int>,
    label: (Int) -> String,
    customLabel: String? = null,
    onCustom: () -> Unit = {},
    onSelect: (Int) -> Unit
) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, fontSize = 14.5.sp, color = CiyiInk)
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(1.dp))
            Text(subtitle, fontSize = 10.5.sp, color = CiyiMuted)
        }
        Spacer(Modifier.height(7.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                CiyiChoiceChip(label(option), selected = option == current) { onSelect(option) }
            }
            // 当前值不在预设档位里时，自定义 chip 顶替它的位置并显示实际数字。
            if (customLabel != null) {
                val isCustom = current !in options
                CiyiChoiceChip(
                    label = if (isCustom) "$customLabel $current" else customLabel,
                    selected = isCustom,
                    selectable = false,
                    onClick = onCustom
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ThemeRow(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = listOf(
        ThemeMode.SYSTEM to "跟随系统",
        ThemeMode.LIGHT to "浅色",
        ThemeMode.DARK to "深色"
    )
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("界面主题", fontSize = 14.sp, color = CiyiInkSoft)
        Spacer(Modifier.height(7.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            options.forEach { (mode, label) ->
                CiyiChoiceChip(label, selected = mode == current) { onSelect(mode) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AccentRow(current: AccentMode, onSelect: (AccentMode) -> Unit) {
    val options = listOf(
        AccentMode.SAGE to "鼠尾草",
        AccentMode.MIST to "雾蓝",
        AccentMode.CLAY to "陶土",
        AccentMode.PLUM to "灰李"
    )
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("主题色", fontSize = 14.sp, color = CiyiInkSoft)
        Spacer(Modifier.height(7.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            options.forEach { (mode, label) ->
                val selected = mode == current
                Row(
                    modifier = Modifier
                        .heightIn(min = CiyiTokens.Size.touchTarget)
                        .clip(RoundedCornerShape(CiyiTokens.Radius.pill))
                        .background(if (selected) CiyiAccent.copy(alpha = CiyiTokens.Alpha.choiceFill) else Color.Transparent)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(mode) })
                        .padding(horizontal = CiyiTokens.Spacing.md, vertical = CiyiTokens.Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
                ) {
                    Box(
                        Modifier
                            .size(CiyiTokens.Spacing.sm)
                            .background(mode.accentColor(LocalCiyiPalette.current.dark), CircleShape)
                    )
                    Text(
                        text = if (selected) "$label ✓" else label,
                        fontSize = 12.sp,
                        color = CiyiInk,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun GoalModeRow(current: GoalMode, onSelect: (GoalMode) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("达标口径", fontSize = 14.5.sp, color = CiyiInk)
        Spacer(Modifier.height(1.dp))
        Text("打卡看词数、看有效时长，还是两者都要", fontSize = 10.5.sp, color = CiyiMuted)
        Spacer(Modifier.height(7.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            listOf(
                GoalMode.WORDS to "词数",
                GoalMode.MINUTES to "时长",
                GoalMode.BOTH to "两者都要"
            ).forEach { (mode, label) ->
                CiyiChoiceChip(label, selected = mode == current) { onSelect(mode) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AlgoRow(current: AlgoMode, onSelect: (AlgoMode) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("调度算法", fontSize = 14.5.sp, color = CiyiInk)
        Spacer(Modifier.height(1.dp))
        Text(
            "FSRS-5 与 SM-2 两种算法 · 随时切换，不重置进度",
            fontSize = 10.5.sp,
            color = CiyiMuted
        )
        Spacer(Modifier.height(7.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            listOf(AlgoMode.SM2 to "SM-2", AlgoMode.FSRS to "FSRS").forEach { (mode, label) ->
                CiyiChoiceChip(label, selected = mode == current) { onSelect(mode) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun RateRow(current: Float, onSelect: (Float) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
    ) {
        listOf("0.7×" to 0.7f, "1.0×" to 1.0f, "1.2×" to 1.2f).forEach { (label, rate) ->
            val selected = kotlin.math.abs(current - rate) < 0.01f
            CiyiChoiceChip(label, selected = selected) { onSelect(rate) }
        }
    }
}

@Composable
internal fun SettingSwitch(
    label: String,
    checked: Boolean,
    subtitle: String? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    CiyiSwitchRow(
        label = label,
        checked = checked,
        subtitle = subtitle,
        enabled = enabled,
        onChange = onChange
    )
}

/** 通知表现方式：三项都是独立开关，勾上即选中。改任一项都会重建通知渠道。 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ReminderStyleRow(
    sound: Boolean,
    vibrate: Boolean,
    pop: Boolean,
    onChange: (Boolean, Boolean, Boolean) -> Unit
) {
    val current = booleanArrayOf(sound, vibrate, pop)
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("提醒表现", fontSize = 14.5.sp, color = CiyiInk)
        Spacer(Modifier.height(1.dp))
        Text("通知栏始终有这一条 · 下面三项决定它有多显眼", fontSize = 10.5.sp, color = CiyiMuted)
        Spacer(Modifier.height(7.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("声音", "震动", "顶部横幅").forEachIndexed { index, name ->
                CiyiChoiceChip(name, selected = current[index], role = Role.Checkbox) {
                    val next = booleanArrayOf(sound, vibrate, pop)
                    next[index] = !next[index]
                    onChange(next[0], next[1], next[2])
                }
            }
        }
    }
}
