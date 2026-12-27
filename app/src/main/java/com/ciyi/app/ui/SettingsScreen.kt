package com.ciyi.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.BuildConfig
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.StudyTime
import com.ciyi.app.data.ActivityGoalPreferences
import com.ciyi.app.data.AutoBackupPreferences
import com.ciyi.app.data.CardDensity
import com.ciyi.app.data.CardField
import com.ciyi.app.data.RecallDirection
import com.ciyi.app.data.Settings
import com.ciyi.app.data.SettingsCatalog
import com.ciyi.app.data.SettingsGroup
import com.ciyi.app.data.SettingsItem
import com.ciyi.app.data.SettingsPresets
import com.ciyi.app.data.TtsSpeaker
import com.ciyi.app.data.UpdateUiState
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenGuide: () -> Unit,
    onReminderToggle: (ReminderKind, Boolean) -> Unit,
    onRemindersMasterToggle: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var expandedCsv by rememberSaveable { mutableStateOf("appearance,cards") }
    var goalDialogOpen by remember { mutableStateOf(false) }
    var minutesDialogOpen by remember { mutableStateOf(false) }
    var backupKeepDialogOpen by remember { mutableStateOf(false) }
    var reminderTimeKind by remember { mutableStateOf<ReminderKind?>(null) }
    var reminderDaysKind by remember { mutableStateOf<ReminderKind?>(null) }
    var reminderQuietEdge by remember { mutableStateOf<ReminderQuietEdge?>(null) }
    var resetTarget by remember { mutableStateOf<SettingsResetTarget?>(null) }
    val searching = query.isNotBlank()
    val matches = remember(query) { SettingsCatalog.search(query) }
    val expanded = expandedCsv.split(',').filter { it.isNotBlank() }.toSet()
    val settings = vm.settings
    val listState = rememberLazyListState()
    val searchResultsRequester = remember { BringIntoViewRequester() }
    val searchTargetKey = if (matches.isEmpty()) "search-empty" else "group-${matches.first().group.id}"
    val searchResultCount = if (matches.isEmpty()) 6 else 5 + matches.size
    LaunchedEffect(query) {
        if (searching) {
            withFrameNanos { }
            snapshotFlow { listState.layoutInfo.totalItemsCount }
                .first { it == searchResultCount }
            repeat(3) {
                var previousLayout: List<Any>? = null
                var stableFrames = 0
                for (frame in 0 until 60) {
                    withFrameNanos { }
                    val layout = listState.layoutInfo
                    val signature = listOf(
                        layout.totalItemsCount,
                        layout.viewportSize.height,
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset,
                    )
                    if (signature == previousLayout) stableFrames++ else stableFrames = 0
                    previousLayout = signature
                    if (stableFrames >= 2) break
                }
                val layout = listState.layoutInfo
                val target = layout.visibleItemsInfo.find { it.key == searchTargetKey }
                val settled = target != null && (!matches.isEmpty() ||
                    (target.offset >= 0 && target.offset + target.size <= layout.viewportSize.height))
                if (settled) return@repeat
                searchResultsRequester.bringIntoView()
                withFrameNanos { }
                if (listState.layoutInfo.visibleItemsInfo.none { it.key == searchTargetKey }) {
                    listState.scrollToItem(4)
                }
            }
        } else {
            listState.scrollToItem(0)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(key = "settings-header") {
                ScreenHeader("设置", "全部设置 · 改动自动保存", onBack)
            }
            item(key = "settings-search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(80) },
                    label = { Text("搜索设置") },
                    placeholder = { Text("发音、每日目标、FSRS…") },
                    leadingIcon = {
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            SearchIcon(Modifier.size(20.dp), CiyiMuted)
                        }
                    },
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconTap(onClick = { query = "" }, label = "清空设置搜索") {
                            CloseIcon(Modifier.size(17.dp), CiyiMuted)
                        }
                    }),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = RoundedCornerShape(CiyiTokens.Radius.large),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            item(key = "quick-setup") {
                SettingsQuickSetupCard(
                    current = SettingsPresets.current(settings),
                    onOpenPresets = onOpenPresets,
                    onOpenGuide = onOpenGuide,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (searching) {
                val keyword = query.trim()
                item(key = "search-summary") {
                    Text(
                        text = if (matches.isEmpty()) "没有找到“$keyword”。试试“发音”“每日目标”或“FSRS”。" else "${matches.sumOf { it.items.size }} 个匹配设置",
                        fontSize = 11.sp,
                        color = CiyiMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            if (matches.isEmpty()) {
                item(key = "search-empty") {
                    CiyiState(
                        title = "没有找到“${query.trim()}”",
                        detail = "试试“发音”“每日目标”或“FSRS”，或清空搜索查看全部设置",
                        scrollable = false,
                        modifier = Modifier
                            .bringIntoViewRequester(searchResultsRequester)
                            .padding(horizontal = 16.dp),
                    )
                }
            }
            matches.forEachIndexed { index, match ->
                item(key = "group-${match.group.id}") {
                    val groupExpanded = searching || match.group.id in expanded
                    SettingsGroupBlock(
                        group = match.group,
                        expanded = groupExpanded,
                        searchActive = searching,
                        canReset = SettingsCatalog.resetGroup(match.group.id, settings) != settings,
                        onToggle = {
                            expandedCsv = if (match.group.id in expanded) {
                                expanded.filterNot { it == match.group.id }.joinToString(",")
                            } else {
                                (expanded + match.group.id).joinToString(",")
                            }
                        },
                        onReset = { resetTarget = SettingsResetTarget(groupId = match.group.id) },
                        modifier = Modifier
                            .then(if (index == 0) Modifier.bringIntoViewRequester(searchResultsRequester) else Modifier)
                            .padding(horizontal = 16.dp),
                    ) {
                        if (match.group.id == "cards") {
                            CardDisplayPreview(
                                settings = settings,
                                ttsStatus = vm.tts.status,
                                speaking = vm.tts.speaking,
                                onSpeak = { vm.speakWord("serendipity") }
                            )
                        }
                        if (match.group.id == "backup") {
                            SettingsBackupCard(
                                onExportBackup = onExportBackup,
                                onRestoreBackup = onRestoreBackup,
                                restoreError = vm.restoreError,
                                restoreSuccess = vm.restoreSuccess,
                            )
                        }
                        match.items.forEach { item ->
                            val detailKind = reminderDetailKind(item.id)
                            if (!searching && detailKind != null && !settings.reminders.ruleFor(detailKind).enabled) {
                                return@forEach
                            }
                            SettingsItemBlock(
                                item = item,
                                canReset = SettingsCatalog.isModified(item, settings),
                                onReset = { resetTarget = SettingsResetTarget(itemId = item.id) }
                            ) {
                                SettingsControl(
                                    item = item,
                                    settings = settings,
                                    vm = vm,
                                    onOpenStats = onOpenStats,
                                    onReminderToggle = onReminderToggle,
                                    onRemindersMasterToggle = onRemindersMasterToggle,
                                    onCustomGoal = { goalDialogOpen = true },
                                    onCustomMinutes = { minutesDialogOpen = true },
                                    onCustomBackupKeep = { backupKeepDialogOpen = true },
                                    onReminderTime = { reminderTimeKind = it },
                                    onReminderDays = { reminderDaysKind = it },
                                    onQuietStart = { reminderQuietEdge = ReminderQuietEdge.START },
                                    onQuietEnd = { reminderQuietEdge = ReminderQuietEdge.END }
                                )
                            }
                        }
                    }
                }
            }
            if (!searching) {
                item(key = "update-card") {
                    SettingsUpdateCard(vm, Modifier.padding(horizontal = 16.dp))
                }
            }
            item(key = "settings-footer") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)) {
                    HorizontalDivider(color = CiyiHairline)
                    Spacer(Modifier.height(16.dp))
                    Text("版本 ${BuildConfig.VERSION_NAME}", fontSize = 11.sp, color = CiyiMuted)
                    Spacer(Modifier.height(4.dp))
                    Text("恢复默认只改设置，不删除词库、学习记录或个人笔记。", fontSize = 11.sp, color = CiyiMuted)
                }
            }
        }
    }

    if (goalDialogOpen) NumberDialog(
        title = "自定义每日目标",
        current = settings.dailyGoalWords,
        hint = if (settings.activityGoal.enabled) "0 到 500 之间的目标单位数，0 表示关闭目标" else "0 到 500 之间的单词数，0 表示关闭目标",
        onDismiss = { goalDialogOpen = false },
        onConfirm = { value ->
            vm.updateSettings { it.copy(dailyGoalWords = value) }
            goalDialogOpen = false
        }
    )
    if (minutesDialogOpen) NumberDialog(
        title = "自定义每日时长",
        current = settings.dailyGoalMinutes,
        hint = "0 到 600 之间的分钟数，0 表示关闭时长门槛",
        max = 600,
        onDismiss = { minutesDialogOpen = false },
        onConfirm = { value ->
            vm.updateSettings { it.copy(dailyGoalMinutes = value) }
            minutesDialogOpen = false
        }
    )

    if (backupKeepDialogOpen) NumberDialog(
        title = "自定义快照保留份数",
        current = settings.autoBackup.keepCount,
        hint = "${AutoBackupPreferences.MIN_KEEP} 到 ${AutoBackupPreferences.MAX_KEEP} 份，仅影响下次快照写入后的清理",
        min = AutoBackupPreferences.MIN_KEEP,
        max = AutoBackupPreferences.MAX_KEEP,
        onDismiss = { backupKeepDialogOpen = false },
        onConfirm = { value ->
            vm.updateSettings { it.copy(autoBackup = it.autoBackup.copy(keepCount = value)) }
            backupKeepDialogOpen = false
        }
    )

    reminderTimeKind?.let { kind ->
        ReminderTimeSheet(
            title = reminderTimeTitle(kind),
            subtitle = "24 小时制 · 到点检查条件，不满足仍不发送",
            currentMinute = settings.reminders.ruleFor(kind).minuteOfDay,
            onDismiss = { reminderTimeKind = null },
            onConfirm = { minute ->
                vm.updateSettings { s ->
                    val rule = s.reminders.ruleFor(kind)
                    s.copy(reminders = s.reminders.withRule(rule.copy(minuteOfDay = minute)))
                }
                reminderTimeKind = null
            }
        )
    }
    reminderDaysKind?.let { kind ->
        ReminderDaysSheet(
            kind = kind,
            currentDays = settings.reminders.ruleFor(kind).days,
            onDismiss = { reminderDaysKind = null },
            onConfirm = { days ->
                vm.updateSettings { s ->
                    val rule = s.reminders.ruleFor(kind)
                    s.copy(reminders = s.reminders.withRule(rule.copy(days = days)))
                }
                reminderDaysKind = null
            }
        )
    }
    reminderQuietEdge?.let { edge ->
        val start = edge == ReminderQuietEdge.START
        ReminderTimeSheet(
            title = if (start) "免打扰开始" else "免打扰结束",
            subtitle = "24 小时制 · 支持跨午夜 · 起止相同则关闭",
            currentMinute = if (start) settings.reminders.quietStartMinute else settings.reminders.quietEndMinute,
            onDismiss = { reminderQuietEdge = null },
            onConfirm = { minute ->
                vm.updateSettings { s ->
                    s.copy(reminders = if (start) {
                        s.reminders.copy(quietStartMinute = minute)
                    } else {
                        s.reminders.copy(quietEndMinute = minute)
                    })
                }
                reminderQuietEdge = null
            }
        )
    }

    resetTarget?.let { target ->
        val group = target.groupId?.let { id -> SettingsCatalog.GROUPS.firstOrNull { it.id == id } }
        val item = target.itemId?.let { id -> SettingsCatalog.ITEMS.firstOrNull { it.id == id } }
        val title = group?.title ?: item?.title ?: "设置"
        val reminderReset = target.groupId == "reminders" || target.itemId in setOf(
            "reminderMaster", "reminderDue", "reminderGoal", "reminderNewWords", "reminderCustom"
        )
        ConfirmDialog(
            title = "恢复“$title”默认？",
            message = buildString {
                append(if (group != null) "只会恢复这一组，其他设置保持不变。" else "只会恢复这一项，其他设置保持不变。")
                append("不会删除词库、学习记录或个人笔记。")
                if (reminderReset) append("本地提醒将按默认值关闭。")
                if (target.groupId == "algorithm" || target.itemId == "algorithm") {
                    append("调度算法将恢复 SM-2，并重算排期，但不会重置学习进度。")
                }
            },
            confirmLabel = "恢复默认",
            onConfirm = {
                val transform: (Settings) -> Settings = if (target.groupId != null) {
                    { SettingsCatalog.resetGroup(target.groupId, it) }
                } else if (target.itemId != null) {
                    { SettingsCatalog.resetItem(target.itemId, it) }
                } else {
                    { it }
                }
                vm.updateSettings(transform)
                vm.showMessage("已恢复默认：$title")
                resetTarget = null
            },
            onDismiss = { resetTarget = null }
        )
    }
}

/** WS6/A：设置页「应用更新」卡（独立 prefs ciyi_updates；仅管 App 更新，不限制词库包下载；只下载不上传学习数据）。 */
@Composable
private fun SettingsUpdateCard(vm: MainViewModel, modifier: Modifier = Modifier) {
    val state = vm.updateState
    val checking = state is UpdateUiState.Checking
    val downloading = state is UpdateUiState.Downloading || state is UpdateUiState.Verifying
    val status = when (state) {
        UpdateUiState.Idle -> vm.updateCheckMessage ?: "尚未检查"
        UpdateUiState.Checking -> "正在检查…"
        is UpdateUiState.Available -> "发现新版本 v${state.manifest.versionName} (${state.manifest.versionCode})"
        is UpdateUiState.Downloading -> {
            val pct = if (state.totalBytes > 0) (state.bytesRead * 100 / state.totalBytes).toInt() else 0
            "正在下载 $pct%（${state.bytesRead} / ${state.totalBytes} 字节）"
        }
        UpdateUiState.Verifying -> "正在校验安装包…"
        is UpdateUiState.ReadyToInstall -> "已下载，可继续安装"
        is UpdateUiState.Failed -> state.message
    }
    CiyiPanel(modifier = modifier.padding(vertical = CiyiTokens.Spacing.sm)) {
        Column {
            Text("应用更新", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.height(CiyiTokens.Spacing.xxs))
            Text(
                "仅管理 App 更新；词库包下载不受此开关限制。联网只下载更新清单与安装包，不上传学习数据。",
                fontSize = 11.sp, color = CiyiMuted
            )
            Spacer(Modifier.height(CiyiTokens.Spacing.sm))
            SettingSwitch(
                label = "启动时自动检查更新",
                checked = vm.updateEnabled,
                subtitle = "默认开启 · 24 小时内最多自动检查一次",
                onChange = { vm.changeUpdateEnabled(it) }
            )
            Spacer(Modifier.height(CiyiTokens.Spacing.xs))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "当前版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    fontSize = 12.sp, color = CiyiInkSoft, modifier = Modifier.weight(1f)
                )
                when {
                    downloading -> TextButton(
                        onClick = { vm.cancelUpdateDownload() },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                    ) { Text("取消", color = CiyiInkSoft, fontSize = 12.sp) }
                    state is UpdateUiState.ReadyToInstall -> TextButton(
                        onClick = { vm.continueInstall() },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                    ) { Text("继续安装", color = CiyiAccent, fontSize = 12.sp) }
                    state is UpdateUiState.Available -> TextButton(
                        onClick = { vm.showUpdateDialog() },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                    ) { Text("查看", color = CiyiAccent, fontSize = 12.sp) }
                    else -> TextButton(
                        onClick = { vm.checkForUpdate(true) },
                        enabled = vm.updateEnabled && !checking,
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                    ) {
                        Text(
                            if (checking) "检查中…" else "检查更新",
                            color = if (vm.updateEnabled && !checking) CiyiAccent else CiyiDisabled,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Text(status, fontSize = 11.sp, color = if (state is UpdateUiState.Failed) CiyiWarn else CiyiMuted)
        }
    }
}

@Composable
private fun SettingsBackupCard(
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    restoreError: String?,
    restoreSuccess: String?,
) {
    val restoreRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(restoreError, restoreSuccess) {
        if (restoreError != null || restoreSuccess != null) {
            withFrameNanos { }
            restoreRequester.bringIntoView()
        }
    }
    CiyiPanel(modifier = Modifier.padding(vertical = CiyiTokens.Spacing.sm)) {
        Column {
            Text("备份范围", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.height(CiyiTokens.Spacing.md))
            Text("完整 JSON", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = CiyiInkSoft)
            Spacer(Modifier.height(CiyiTokens.Spacing.xxs))
            Text(
                "包含词库、进度、复习与拼写记录、卡片夹、个人内容和白名单设置。SHA-256 只校验完整性，不代表来源认证。",
                fontSize = 11.sp,
                color = CiyiMuted,
            )
            Spacer(Modifier.height(CiyiTokens.Spacing.md))
            Text("系统云备份与换机", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = CiyiInkSoft)
            Spacer(Modifier.height(CiyiTokens.Spacing.xxs))
            Text(
                "按 Android 规则带上数据库和本机设置，是否执行取决于系统设置；私有自动快照目录不在其中。换机前建议同时手动导出 JSON。",
                fontSize = 11.sp,
                color = CiyiMuted,
            )
            Spacer(Modifier.height(CiyiTokens.Spacing.md))
            Text("恢复时保留", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = CiyiInkSoft)
            Spacer(Modifier.height(CiyiTokens.Spacing.xxs))
            Text(
                "主题、提醒开关、会话等本机状态不会被 JSON 覆盖；导入后继续使用当前设备的这些设置。",
                fontSize = 11.sp,
                color = CiyiMuted,
            )
            Spacer(Modifier.height(CiyiTokens.Spacing.md))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < CiyiTokens.Size.compactTopBarWidth
                if (stacked) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
                    ) {
                        TextButton(
                            onClick = onExportBackup,
                            modifier = Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget),
                            contentPadding = PaddingValues(horizontal = CiyiTokens.Spacing.md),
                        ) {
                            Text("导出完整备份", fontSize = 12.sp, color = CiyiAccent)
                        }
                        TextButton(
                            onClick = onRestoreBackup,
                            modifier = Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget),
                            contentPadding = PaddingValues(horizontal = CiyiTokens.Spacing.md),
                        ) {
                            Text("从备份恢复", fontSize = 12.sp, color = CiyiInkSoft)
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
                    ) {
                        TextButton(
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget),
                        ) {
                            Text("导出完整备份", fontSize = 12.sp, color = CiyiAccent)
                        }
                        TextButton(
                            onClick = onRestoreBackup,
                            modifier = Modifier.weight(1f).heightIn(min = CiyiTokens.Size.touchTarget),
                        ) {
                            Text("从备份恢复", fontSize = 12.sp, color = CiyiInkSoft)
                        }
                    }
                }
            }
            if (restoreError != null || restoreSuccess != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .bringIntoViewRequester(restoreRequester)
                ) {
                    restoreError?.let {
                        Spacer(Modifier.height(CiyiTokens.Spacing.sm))
                        Text(it, color = CiyiWarn, fontSize = 12.sp)
                    }
                    restoreSuccess?.let {
                        Spacer(Modifier.height(CiyiTokens.Spacing.sm))
                        Text(it, color = CiyiAccent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupBlock(
    group: SettingsGroup,
    expanded: Boolean,
    searchActive: Boolean,
    canReset: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier.padding(top = CiyiTokens.Spacing.md)) {
        CiyiPanel(contentPadding = 0.dp) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = CiyiTokens.Size.touchTarget)
                            .clickable(
                                enabled = !searchActive,
                                onClickLabel = if (expanded) "收起${group.title}" else "展开${group.title}"
                            ) { onToggle() }
                            .semantics { contentDescription = "${group.title}分组，${if (expanded) "已展开" else "已收起"}" }
                            .padding(horizontal = CiyiTokens.Spacing.lg, vertical = CiyiTokens.Spacing.sm)
                    ) {
                        Text(group.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
                        Spacer(Modifier.height(CiyiTokens.Spacing.xxs))
                        Text(group.summary, fontSize = 10.5.sp, color = CiyiMuted)
                    }
                    if (canReset) {
                        TextButton(onClick = onReset, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                            Text("恢复整组", fontSize = 11.sp, color = CiyiAccent)
                        }
                    }
                    Box(
                        Modifier
                            .size(CiyiTokens.Size.touchTarget)
                            .clickable(enabled = !searchActive, onClickLabel = if (expanded) "收起${group.title}" else "展开${group.title}") { onToggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(CiyiTokens.Size.icon)
                                .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                            contentAlignment = Alignment.Center
                        ) {
                            ChevronDownIcon(Modifier.size(CiyiTokens.Size.iconSmall), CiyiMuted)
                        }
                    }
                }
                AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
                    Column(Modifier.padding(horizontal = CiyiTokens.Spacing.xs)) { content() }
                }
            }
        }
    }
}

@Composable
private fun SettingsItemBlock(
    item: SettingsItem,
    canReset: Boolean,
    onReset: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = CiyiHairline.copy(alpha = 0.65f))
        content()
        if (canReset) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onReset, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                    Text("恢复默认", fontSize = 11.sp, color = CiyiAccent)
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingsControl(
    item: SettingsItem,
    settings: Settings,
    vm: MainViewModel,
    onOpenStats: () -> Unit,
    onReminderToggle: (ReminderKind, Boolean) -> Unit,
    onRemindersMasterToggle: (Boolean) -> Unit,
    onCustomGoal: () -> Unit,
    onCustomMinutes: () -> Unit,
    onCustomBackupKeep: () -> Unit,
    onReminderTime: (ReminderKind) -> Unit,
    onReminderDays: (ReminderKind) -> Unit,
    onQuietStart: () -> Unit,
    onQuietEnd: () -> Unit
) {
    when (item.id) {
        "theme" -> ThemeRow(settings.themeMode) { vm.updateSettings { s -> s.copy(themeMode = it) } }
        "accent" -> AccentRow(settings.accentMode) { vm.updateSettings { s -> s.copy(accentMode = it) } }
        "phonetic" -> SettingSwitch("音标", settings.showPhonetic) { vm.updateSettings { s -> s.copy(showPhonetic = it) } }
        "partOfSpeech" -> SettingSwitch("词性", settings.showPos, "卡片词头行显示 v. / n. / adj. 等") { vm.updateSettings { s -> s.copy(showPos = it) } }
        "meaning" -> SettingSwitch("中文释义", settings.showMeaning) { vm.updateSettings { s -> s.copy(showMeaning = it) } }
        "example" -> SettingSwitch("例句", settings.showExample) { vm.updateSettings { s -> s.copy(showExample = it) } }
        "mnemonic" -> SettingSwitch("助记", settings.showMnemonic) { vm.updateSettings { s -> s.copy(showMnemonic = it) } }
        "senses" -> SettingSwitch("语境义项", settings.showSenses, "卡片背面按结构化义项分条显示释义与例句；关闭则回退单条显示") { vm.updateSettings { s -> s.copy(showSenses = it) } }
        "personalNote" -> SettingSwitch("个人笔记", settings.showPersonalNote, "卡片背面显示，不受释义开关影响") { vm.updateSettings { s -> s.copy(showPersonalNote = it) } }
        "cardOrder" -> CardOrderControl(settings, vm)
        "cardDensity" -> ChoiceRow(
            title = "内容密度",
            subtitle = "只调整内容间距，不缩小字号",
            current = settings.cardDisplay.density.ordinal,
            options = CardDensity.values().map { it.ordinal },
            label = { CardDensity.values()[it].label }
        ) { vm.updateSettings { s -> s.copy(cardDisplay = s.cardDisplay.copy(density = CardDensity.values()[it])) } }
        "cardAutoSpeak" -> SettingSwitch("进入卡片自动朗读", settings.cardDisplay.autoSpeak, "每张卡停稳后读一遍 · 回看与旋转不重复 · 使用离线语音") { vm.updateSettings { s -> s.copy(cardDisplay = s.cardDisplay.copy(autoSpeak = it)) } }
        "hideMeaning" -> SettingSwitch("进入时隐藏释义", settings.hideMeaningFirst) { vm.updateSettings { s -> s.copy(hideMeaningFirst = it) } }
        "autoInsertReview" -> SettingSwitch("复习卡自动穿插", settings.autoInsertReview) { vm.updateSettings { s -> s.copy(autoInsertReview = it) } }
        "repeatMode" -> ChoiceRow(
            title = "重现强度",
            subtitle = when (settings.repeatMode) {
                RepeatMode.COUNTS -> "判坏后隔几张重现：生词 3 张、模糊 8 张（默认）"
                RepeatMode.MINUTES -> "判坏后按时间重现：生词 1 分钟、模糊 10 分钟，仅本次会话"
            },
            current = settings.repeatMode.ordinal,
            options = listOf(RepeatMode.COUNTS.ordinal, RepeatMode.MINUTES.ordinal),
            label = { if (it == RepeatMode.MINUTES.ordinal) "按分钟" else "按张数" }
        ) { vm.updateSettings { s -> s.copy(repeatMode = if (it == RepeatMode.MINUTES.ordinal) RepeatMode.MINUTES else RepeatMode.COUNTS) } }
        "coreOnly" -> SettingSwitch("只学核心词", settings.coreOnly, "新词与复习只取高频核心词") { vm.updateSettings { s -> s.copy(coreOnly = it) } }
        "newReviewMix" -> MixRow(settings.newReviewMix) { vm.updateSettings { s -> s.copy(newReviewMix = it) } }
        "dailyNewLimit" -> ChoiceRow(
            title = "每日新词上限",
            subtitle = "达到上限后当天不再出现新词",
            current = settings.dailyNewLimit,
            options = listOf(0, 10, 20, 50),
            label = { if (it == 0) "不限" else "$it 个" }
        ) { vm.updateSettings { s -> s.copy(dailyNewLimit = it) } }
        "dailyReviewLimit" -> ChoiceRow(
            title = "每日复习上限",
            subtitle = "只限制到期复习卡，不影响已学统计",
            current = settings.dailyReviewLimit,
            options = listOf(0, 50, 100, 200),
            label = { if (it == 0) "不限" else "$it 个" }
        ) { vm.updateSettings { s -> s.copy(dailyReviewLimit = it) } }
        "adaptiveSuggestions" -> SettingSwitch("自适应建议", settings.adaptiveSuggestionsEnabled, "根据近期表现给出每日队列调整建议，采纳才生效；关闭后完全按手动设置") { vm.updateSettings { s -> s.copy(adaptiveSuggestionsEnabled = it) } }
        "recallDirection" -> ChoiceRow(
            title = "回忆方向",
            subtitle = "正向=看英文词忆中文释义；反向=看中文释义忆英文词；混合=逐卡交替",
            current = settings.recallDirection.ordinal,
            options = RecallDirection.values().map { it.ordinal },
            label = { when (RecallDirection.values()[it]) {
                RecallDirection.FORWARD -> "正向（英→中）"
                RecallDirection.REVERSE -> "反向（中→英）"
                RecallDirection.MIXED -> "混合交替"
            } }
        ) { vm.updateSettings { s -> s.copy(recallDirection = RecallDirection.values()[it]) } }
        "algorithm" -> AlgoRow(settings.algoMode) { vm.updateSettings { s -> s.copy(algoMode = it) } }
        "goalMode" -> GoalModeRow(settings.dailyGoalMode) { vm.updateSettings { s -> s.copy(dailyGoalMode = it) } }
        "goalWords" -> ChoiceRow(
            title = if (settings.activityGoal.enabled) "今日达标单位数" else "今日达标词数",
            subtitle = when {
                settings.activityGoal.enabled && settings.dailyGoalMode == GoalMode.MINUTES -> "活动加权单位不参与时长档打卡 · 仍用于漏学补偿"
                settings.activityGoal.enabled -> "按当天活动次数加权 · 同类跨词库去重"
                settings.dailyGoalMode == GoalMode.MINUTES -> "时长档下词数不参与打卡 · 仍用于漏学补偿"
                else -> "当天学过多少个不同单词算打卡 · 跨词库去重"
            },
            current = settings.dailyGoalWords,
            options = DailyGoal.WORD_PRESETS,
            label = { if (it == 0) "关闭" else if (settings.activityGoal.enabled) "$it 单位" else "$it 个" },
            customLabel = "自定义",
            onCustom = onCustomGoal
        ) { vm.updateSettings { s -> s.copy(dailyGoalWords = it) } }
        "activityGoal" -> ActivityGoalControl(settings.activityGoal) { value ->
            vm.updateSettings { s -> s.copy(activityGoal = value) }
        }
        "goalMinutes" -> ChoiceRow(
            title = "今日达标时长",
            subtitle = if (settings.dailyGoalMode == GoalMode.WORDS) "词数档下暂不计入 · 可提前设置，切到时长档后生效" else "前台刷卡的有效时长 · 拼写练习不计入",
            current = settings.dailyGoalMinutes,
            options = StudyTime.MINUTE_PRESETS,
            label = { if (it == 0) "关闭" else "$it 分钟" },
            customLabel = "自定义",
            onCustom = onCustomMinutes
        ) { vm.updateSettings { s -> s.copy(dailyGoalMinutes = it) } }
        "dayBoundary" -> ChoiceRow(
            title = "一天从几点算起",
            subtitle = "分界点之前的学习归前一天 · 统计与打卡共用",
            current = settings.dayBoundaryHour,
            options = DailyGoal.BOUNDARY_PRESETS,
            label = { if (it == 0) "零点" else "凌晨 $it 点" }
        ) { vm.updateSettings { s -> s.copy(dayBoundaryHour = it) } }
        "makeupQuota" -> ChoiceRow(
            title = "每月补签次数",
            subtitle = "只补打卡展示，不伪造学习记录",
            current = settings.makeupQuota,
            options = DailyGoal.MAKEUP_PRESETS,
            label = { if (it == 0) "关闭" else "$it 次" }
        ) { vm.updateSettings { s -> s.copy(makeupQuota = it) } }
        "backlog" -> BacklogRow(
            intensity = settings.backlogIntensity,
            strict = settings.strictMakeup,
            goalWords = settings.dailyGoalWords,
            goalMode = settings.dailyGoalMode,
            plan = vm.compensation,
            activityGoalEnabled = settings.activityGoal.enabled,
            onSelect = { vm.updateSettings { s -> s.copy(backlogIntensity = it) } },
            onStrict = { vm.updateSettings { s -> s.copy(strictMakeup = it) } }
        )
        "challengeEnabled" -> SettingSwitch("开启挑战", settings.challengeEnabled, "自己设的目标 · 达成记录单独列，不影响打卡与连续天数 · 不弹窗不通知") { vm.updateSettings { s -> s.copy(challengeEnabled = it) } }
        "challengeDays" -> ChoiceRow(
            title = "挑战天数",
            subtitle = "从开启那天起的窗口",
            current = settings.challengeDays,
            options = Challenge.DAY_PRESETS,
            label = { "$it 天" }
        ) { vm.updateSettings { s -> s.copy(challengeDays = it) } }
        "challengeWords" -> {
            ChoiceRow(
                title = "累计词数",
                subtitle = "窗口内学多少个不同单词算达成",
                current = settings.challengeTargetWords,
                options = Challenge.WORD_PRESETS,
                label = { "$it 词" }
            ) { vm.updateSettings { s -> s.copy(challengeTargetWords = it) } }
            if (settings.challengeEnabled) vm.challengeProgress?.let { progress ->
                if (!progress.inactive) Text(
                    when {
                        progress.met -> "已达成：${progress.learned} / ${progress.targetWords} 词"
                        progress.expired -> "未达成：${progress.learned} / ${progress.targetWords} 词（窗口已过）"
                        else -> "进行中：${progress.learned} / ${progress.targetWords} 词，还差 ${progress.remaining}"
                    },
                    fontSize = 11.sp,
                    color = CiyiMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        "spellLength" -> SettingSwitch("显示单词长度", settings.spellShowLength) { vm.updateSettings { s -> s.copy(spellShowLength = it) } }
        "spellFirst" -> SettingSwitch("提示首字母", settings.spellShowFirst) { vm.updateSettings { s -> s.copy(spellShowFirst = it) } }
        "spellSpeak" -> SettingSwitch("进入拼写自动朗读", settings.spellAutoSpeak, "每个新词读一遍，不联网") { vm.updateSettings { s -> s.copy(spellAutoSpeak = it) } }
        "spellAdvance" -> SettingSwitch("拼对后自动下一词", settings.spellAutoAdvance) { vm.updateSettings { s -> s.copy(spellAutoAdvance = it) } }
        "spellRetry" -> SettingSwitch("拼错后需重新拼对", settings.spellRequireRetry) { vm.updateSettings { s -> s.copy(spellRequireRetry = it) } }
        "spellSystemKeyboard" -> SettingSwitch("使用系统输入法", settings.spellUseSystemKeyboard, "默认用应用内键盘：系统输入法的英文候选会直接提示答案") { vm.updateSettings { s -> s.copy(spellUseSystemKeyboard = it) } }
        "reminderMaster" -> ReminderMasterRow(settings.reminders.enabled, onChange = onRemindersMasterToggle)
        "reminderDue" -> ReminderRuleSwitch(
            kind = ReminderKind.DUE,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onEnabled = { enabled -> onReminderToggle(ReminderKind.DUE, enabled) }
        )
        "reminderDueTime" -> ReminderRuleTimeRow(
            kind = ReminderKind.DUE,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderTime(ReminderKind.DUE) }
        )
        "reminderDueDays" -> ReminderRuleDaysRow(
            kind = ReminderKind.DUE,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderDays(ReminderKind.DUE) }
        )
        "reminderGoal" -> ReminderRuleSwitch(
            kind = ReminderKind.DAILY_GOAL,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onEnabled = { enabled -> onReminderToggle(ReminderKind.DAILY_GOAL, enabled) }
        )
        "reminderGoalTime" -> ReminderRuleTimeRow(
            kind = ReminderKind.DAILY_GOAL,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderTime(ReminderKind.DAILY_GOAL) }
        )
        "reminderGoalDays" -> ReminderRuleDaysRow(
            kind = ReminderKind.DAILY_GOAL,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderDays(ReminderKind.DAILY_GOAL) }
        )
        "reminderNewWords" -> ReminderRuleSwitch(
            kind = ReminderKind.NEW_WORDS,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onEnabled = { enabled -> onReminderToggle(ReminderKind.NEW_WORDS, enabled) }
        )
        "reminderNewWordsTime" -> ReminderRuleTimeRow(
            kind = ReminderKind.NEW_WORDS,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderTime(ReminderKind.NEW_WORDS) }
        )
        "reminderNewWordsDays" -> ReminderRuleDaysRow(
            kind = ReminderKind.NEW_WORDS,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderDays(ReminderKind.NEW_WORDS) }
        )
        "reminderCustom" -> ReminderRuleSwitch(
            kind = ReminderKind.CUSTOM,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onEnabled = { enabled -> onReminderToggle(ReminderKind.CUSTOM, enabled) }
        )
        "reminderCustomTime" -> ReminderRuleTimeRow(
            kind = ReminderKind.CUSTOM,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderTime(ReminderKind.CUSTOM) }
        )
        "reminderCustomDays" -> ReminderRuleDaysRow(
            kind = ReminderKind.CUSTOM,
            plan = settings.reminders,
            masterEnabled = settings.reminders.enabled,
            onClick = { onReminderDays(ReminderKind.CUSTOM) }
        )
        "reminderQuietStart" -> ReminderTimeValueRow(
            title = "免打扰开始",
            currentMinute = settings.reminders.quietStartMinute,
            subtitle = reminderQuietSummary(settings.reminders),
            onClick = onQuietStart
        )
        "reminderQuietEnd" -> ReminderTimeValueRow(
            title = "免打扰结束",
            currentMinute = settings.reminders.quietEndMinute,
            subtitle = reminderQuietSummary(settings.reminders),
            onClick = onQuietEnd
        )
        "reminderDailyLimit" -> ReminderChoiceRow(
            title = "每日通知上限",
            subtitle = "所有规则共用 · 条件满足也受此上限约束",
            current = settings.reminders.dailyLimit,
            options = (1..10).toList(),
            label = { "$it 条" }
        ) { vm.updateSettings { s -> s.copy(reminders = s.reminders.copy(dailyLimit = it)) } }
        "reminderSnooze" -> ReminderSnoozeRow(settings.reminders.snoozeMinutes) {
            vm.updateSettings { s -> s.copy(reminders = s.reminders.copy(snoozeMinutes = it)) }
        }
        "reminderSound" -> ReminderToggleRow("提醒声音", settings.reminders.sound, "通知是否播放声音") { vm.updateSettings { s -> s.copy(reminders = s.reminders.copy(sound = it)) } }
        "reminderVibrate" -> ReminderToggleRow("提醒震动", settings.reminders.vibrate, "通知是否震动") { vm.updateSettings { s -> s.copy(reminders = s.reminders.copy(vibrate = it)) } }
        "reminderPop" -> ReminderToggleRow("提醒顶部横幅", settings.reminders.pop, "通知是否以横幅显示") { vm.updateSettings { s -> s.copy(reminders = s.reminders.copy(pop = it)) } }
        "ttsRate" -> Column(Modifier.padding(vertical = 6.dp)) {
            Text("朗读速度", fontSize = 14.5.sp, color = CiyiInk)
            Spacer(Modifier.height(1.dp))
            Text("系统离线语音 · 不需要联网", fontSize = 10.5.sp, color = CiyiMuted)
            Spacer(Modifier.height(8.dp))
            RateRow(settings.ttsRate) { vm.updateSettings { s -> s.copy(ttsRate = it) } }
            Text(
                text = when (vm.tts.status) {
                    TtsSpeaker.Status.READY -> "语音引擎已就绪"
                    TtsSpeaker.Status.INIT -> "语音引擎初始化中…"
                    TtsSpeaker.Status.UNAVAILABLE -> vm.tts.error ?: "这台设备不支持离线朗读。可在系统设置里安装语音引擎后再试。"
                },
                fontSize = 10.5.sp,
                color = CiyiMuted,
                modifier = Modifier.padding(top = 7.dp)
            )
        }
        "autoBackupEnabled" -> SettingSwitch(
            "操作前自动快照",
            settings.autoBackup.enabled,
            "关闭后重置、删除、恢复前不再生成可恢复快照 · 旧库升级前保护仍保留"
        ) { vm.updateSettings { s -> s.copy(autoBackup = s.autoBackup.copy(enabled = it)) } }
        "autoBackupKeep" -> ChoiceRow(
            title = "快照保留份数",
            subtitle = if (settings.autoBackup.enabled) "每次写入后仅保留最近若干份" else "当前已关闭自动快照 · 可先设置，开启后生效",
            current = settings.autoBackup.keepCount,
            options = listOf(1, 3, 5, 10),
            label = { "$it 份" },
            customLabel = "自定义",
            onCustom = onCustomBackupKeep
        ) { vm.updateSettings { s -> s.copy(autoBackup = s.autoBackup.copy(keepCount = it)) } }
        "statistics" -> ActionRow(
            title = "调整统计布局",
            subtitle = "模块显隐与顺序 · 日历口径 · 覆盖范围 · 记忆质量",
            onClick = onOpenStats
        ) { StatsIcon(Modifier.size(18.dp), CiyiAccent) }
        else -> error("Missing settings control: ${item.id}")
    }
}

@Composable
internal fun ActivityGoalControl(
    preferences: ActivityGoalPreferences,
    onChange: (ActivityGoalPreferences) -> Unit,
) {
    val value = preferences.normalized()
    Column(Modifier.padding(vertical = 6.dp)) {
        SettingSwitch(
            label = "按活动次数加权",
            checked = value.enabled,
            subtitle = "关闭时沿用跨库去重词数；开启后从当天开始生效",
        ) { onChange(value.copy(enabled = it)) }
        if (value.enabled) {
            Text(
                "同类活动按当天不同单词计次，跨词库去重；权重范围为 1–20。",
                fontSize = 10.5.sp,
                color = CiyiMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
            ActivityWeightSlider("新词权重", value.newWordWeight) {
                onChange(value.copy(newWordWeight = it))
            }
            ActivityWeightSlider("复习权重", value.reviewWeight) {
                onChange(value.copy(reviewWeight = it))
            }
            ActivityWeightSlider("专项练习权重", value.practiceWeight) {
                onChange(value.copy(practiceWeight = it))
            }
            SettingSwitch(
                label = "拼写计入每日目标",
                checked = value.includeSpelling,
                subtitle = "默认关闭；开启后按当天不同单词计次，不区分拼对或揭示",
            ) { onChange(value.copy(includeSpelling = it)) }
            if (value.includeSpelling) {
                ActivityWeightSlider("拼写权重", value.spellingWeight) {
                    onChange(value.copy(spellingWeight = it))
                }
            }
            Text(
                "目标展示会同时给出原始词数、活动次数与加权进度；挑战和普通统计仍按原始口径。",
                fontSize = 10.5.sp,
                color = CiyiMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun ActivityWeightSlider(label: String, weight: Int, onChange: (Int) -> Unit) {
    var draft by remember(weight) { mutableFloatStateOf(weight.toFloat()) }
    Row(Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.5.sp, color = CiyiInkSoft, modifier = Modifier.weight(1f))
        Text("${draft.roundToInt()}×", fontSize = 12.5.sp, color = CiyiAccent)
    }
    Slider(
        value = draft,
        onValueChange = { draft = it },
        onValueChangeFinished = { onChange(draft.roundToInt()) },
        valueRange = ActivityGoalPreferences.MIN_WEIGHT.toFloat()..ActivityGoalPreferences.MAX_WEIGHT.toFloat(),
        steps = ActivityGoalPreferences.MAX_WEIGHT - ActivityGoalPreferences.MIN_WEIGHT - 1,
        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
    )
}

@Composable
private fun CardOrderControl(settings: Settings, vm: MainViewModel) {
    val order = settings.cardDisplay.normalized().order
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("字段顺序", fontSize = 14.5.sp, color = CiyiInk)
        Spacer(Modifier.height(1.dp))
        Text("同一顺序分别作用于正面与背面 · 词头与朗读按钮固定", fontSize = 10.5.sp, color = CiyiMuted)
        Spacer(Modifier.height(6.dp))
        order.forEachIndexed { index, field ->
            Row(Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(field.label, fontSize = 13.5.sp, color = CiyiInkSoft)
                    Text(
                        if (field == CardField.PHONETIC || field == CardField.PART_OF_SPEECH) "正面" else "背面",
                        fontSize = 10.sp,
                        color = CiyiMuted
                    )
                }
                IconTap(
                    onClick = { vm.updateSettings { it.copy(cardDisplay = it.cardDisplay.move(field, -1)) } },
                    label = "上移${field.label}",
                    enabled = index > 0
                ) {
                    ChevronDownIcon(
                        Modifier.size(16.dp).graphicsLayer { rotationZ = 180f },
                        CiyiMuted
                    )
                }
                IconTap(
                    onClick = { vm.updateSettings { it.copy(cardDisplay = it.cardDisplay.move(field, 1)) } },
                    label = "下移${field.label}",
                    enabled = index < order.lastIndex
                ) {
                    ChevronDownIcon(Modifier.size(16.dp), CiyiMuted)
                }
            }
        }
    }
}

private enum class ReminderQuietEdge { START, END }

private fun reminderDetailKind(itemId: String): ReminderKind? = when (itemId) {
    "reminderDueTime", "reminderDueDays" -> ReminderKind.DUE
    "reminderGoalTime", "reminderGoalDays" -> ReminderKind.DAILY_GOAL
    "reminderNewWordsTime", "reminderNewWordsDays" -> ReminderKind.NEW_WORDS
    "reminderCustomTime", "reminderCustomDays" -> ReminderKind.CUSTOM
    else -> null
}

private data class SettingsResetTarget(val groupId: String? = null, val itemId: String? = null)
