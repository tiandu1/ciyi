package com.ciyi.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.StudyTime
import com.ciyi.app.data.BankInfo
import com.ciyi.app.data.WordRepository
import com.ciyi.app.data.UpdateUiState
import com.ciyi.app.BuildConfig
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 横屏 / 平板：把单列内容限制在 600dp 内居中，两侧仍铺满背景色。 */
@Composable
private fun ScreenFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(CiyiBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            Modifier
                .widthIn(max = CiyiTokens.Size.contentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            content()
        }
    }
}

@Composable
fun AppRoot(vm: MainViewModel) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val scope = rememberCoroutineScope()
    var showTemplate by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var showProgressDetail by remember { mutableStateOf(false) }
    var bankToDelete by remember { mutableStateOf<BankInfo?>(null) }
    var bankToRename by remember { mutableStateOf<BankInfo?>(null) }
    var screen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("feed") }
    var historyReturn by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("feed") }
    var statsReturn by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("feed") }
    var achievementsReturn by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("feed") }
    var detailId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    val snapshotNotice = if (vm.settings.autoBackup.enabled) {
        "操作前会保存自动快照。"
    } else {
        "自动快照已关闭，本次不会保存快照。"
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.pickFile(uri) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.exportBackup(uri) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) vm.exportCsv(uri) }

    val packExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> if (uri != null) vm.exportPack(uri) }

    val packPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.pickPack(uri) }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.pickRestore(uri) }

    var pendingReminderKind by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReminderMaster by rememberSaveable { mutableStateOf(false) }
    val notifyPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val kind = runCatching {
            ReminderKind.valueOf(pendingReminderKind.orEmpty())
        }.getOrNull()
        val master = pendingReminderMaster
        pendingReminderKind = null
        pendingReminderMaster = false
        if (granted && master) {
            vm.updateSettings { it.copy(reminders = it.reminders.copy(enabled = true)) }
        } else if (granted && kind != null) {
            vm.updateSettings { settings ->
                val current = settings.reminders.ruleFor(kind)
                settings.copy(reminders = settings.reminders.withRule(current.copy(enabled = true)))
            }
        } else if (!granted) {
            vm.showMessage("未授予通知权限，提醒无法显示")
        }
    }
    val setReminderRuleEnabled: (ReminderKind, Boolean) -> Unit = { kind, enabled ->
        if (enabled && vm.reminderPermissionNeeded()) {
            pendingReminderMaster = false
            pendingReminderKind = kind.name
            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.updateSettings { settings ->
                val current = settings.reminders.ruleFor(kind)
                settings.copy(reminders = settings.reminders.withRule(current.copy(enabled = enabled)))
            }
        }
    }
    val setRemindersMasterEnabled: (Boolean) -> Unit = { enabled ->
        if (enabled && vm.settings.reminders.rules.any { it.enabled } && vm.reminderPermissionNeeded()) {
            pendingReminderKind = null
            pendingReminderMaster = true
            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.updateSettings { it.copy(reminders = it.reminders.copy(enabled = enabled)) }
        }
    }

    BackHandler(enabled = screen != "quiz" && vm.personalEditorId == null && (detailId != null || screen != "feed" || drawerState.isOpen || vm.setupGuideVisible)) {
        when {
            vm.setupGuideVisible -> vm.skipSetupGuide()
            detailId != null -> { detailId = null; vm.closeWord() }
            screen == "folder" -> screen = "folders"
            screen == "history" -> screen = historyReturn
            screen == "stats" -> screen = statsReturn
            screen == "achievements" -> screen = achievementsReturn
            screen in setOf("settings-presets", "settings-custom", "settings-guide") -> screen = "settings"
            screen != "feed" -> screen = "feed"
            else -> scope.launch { drawerState.close() }
        }
    }

    // 整屏覆盖页与刷卡页同层叠加：被盖住的那一页原本仍把顶栏动作和卡面手势留在无障碍树里
    // （dev48 的 stats-long-bank-font2.xml 实证被盖分支 27 个节点、7 个可交互），TalkBack 会朗读并激活视觉不可见的按钮。
    // 抽屉不在判定内：ModalNavigationDrawer 打开时自己把底屏摘出树（dev48 的 drawer-bank-actions.xml 里「单词卡片」计数为 0）。
    val feedHiddenFromAccessibility = detailId != null || screen != "feed" ||
        vm.setupGuideVisible || vm.personalEditorId != null

    Box(Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = screen != "quiz" && !vm.setupGuideVisible,
            drawerContent = {
                CiyiDrawer(
                    vm = vm,
                    onClose = { scope.launch { drawerState.close() } },
                    onImportFile = { picker.launch(arrayOf("*/*")) },
                    onShowTemplate = { showTemplate = true },
                    onDeleteBank = { bankToDelete = it },
                    onRenameBank = { bankToRename = it },
                    onResetBank = { showReset = true },
                    onExport = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("ciyi-backup-$stamp.json")
                    },
                    onExportCsv = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        val safe = (vm.currentBank?.name ?: "词库")
                            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "-")
                            .ifBlank { "bank" }
                        csvLauncher.launch("ciyi-$safe-$stamp.csv")
                    },
                    onExportPack = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        val safe = (vm.currentBank?.code ?: "bank")
                            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "-")
                            .ifBlank { "bank" }
                        packExportLauncher.launch("ciyi-pack-$safe-$stamp.zip")
                    },
                    onImportPack = { packPicker.launch(arrayOf("*/*")) },
                    onRestore = { restoreLauncher.launch(arrayOf("*/*")) },
                    onUndo = { vm.undoLastMark() },
                    onDiscardUndo = { vm.discardLatestUndo() },
                    onOpenStats = { statsReturn = "feed"; screen = "stats" },
                    onOpenAchievements = { achievementsReturn = "feed"; screen = "achievements" },
                    onOpenSearch = { screen = "search" },
                    onOpenSpell = { vm.selectSpellingMode(true); screen = "feed" },
                    onOpenQuiz = { vm.refreshFolders(); screen = "quiz" },
                    onOpenBookmarks = { screen = "folders" },
                    onOpenLeech = { screen = "leech" },
                    onOpenSmartCollections = { vm.closeCollection(); screen = "smart-collections" },
                    onOpenPacks = { screen = "packs" },
                    onOpenHistory = {
                        historyReturn = "feed"
                        vm.selectHistoryWindow(vm.historyWindow)
                        screen = "history"
                    },
                    onOpenSettings = {
                        scope.launch {
                            drawerState.close()
                            screen = "settings"
                        }
                    },
                    onReminderToggle = { enabled ->
                        setReminderRuleEnabled(ReminderKind.DUE, enabled)
                    },
                    onRemindersMasterToggle = setRemindersMasterEnabled
                )
            }
        ) {
            ScreenFrame(
                modifier = if (feedHiddenFromAccessibility) Modifier.clearAndSetSemantics { } else Modifier
            ) {
                // 刷词与拼写共用同一条前台活跃判定，计时口径因此只有一处。
                val active = StudyTime.foregroundLearningActive(
                    resumed = resumed,
                    feedVisible = screen == "feed",
                    wordDetailOpen = detailId != null,
                    editorOpen = vm.personalEditorId != null,
                    drawerBlocking = drawerState.isOpen || drawerState.isAnimationRunning,
                    progressDetailOpen = showProgressDetail,
                    challengeCongratsOpen = vm.challengeCongrats != null,
                    otherBlockingUi = showTemplate || showReset || bankToDelete != null || bankToRename != null ||
                        vm.importPreview != null || vm.restorePreview != null || vm.packPreview != null || vm.restoring ||
                        vm.setupGuideVisible
                )
                if (vm.spellingMode) SpellingScreen(
                    vm,
                    active = active,
                    showProgressDetail = showProgressDetail,
                    onProgressDetailChange = { showProgressDetail = it },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onImport = { picker.launch(arrayOf("*/*")) },
                    onOpenSearch = { screen = "search" },
                    onOpenStats = { statsReturn = "feed"; screen = "stats" },
                    onOpenWord = { detailId = it }
                ) else FeedScreen(
                    vm = vm,
                    active = active,
                    showProgressDetail = showProgressDetail,
                    onProgressDetailChange = { showProgressDetail = it },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onImport = { picker.launch(arrayOf("*/*")) },
                    onOpenPacks = { screen = "packs" },
                    onOpenSearch = { screen = "search" },
                    onOpenStats = { statsReturn = "feed"; screen = "stats" },
                    onOpenWord = { detailId = it }
                )
            }
        }

        when {
            detailId != null -> ScreenFrame {
                WordDetailScreen(
                    vm = vm,
                    lexiconId = detailId!!,
                    onBack = {
                        detailId = null
                        vm.closeWord()
                    }
                )
            }
            screen == "quiz" -> Surface(Modifier.fillMaxSize(), color = CiyiBg) {
                ScreenFrame {
                    RecallQuizScreen(vm, onBack = { vm.quiz.close(); screen = "feed" })
                }
            }
            screen == "settings" -> ScreenFrame {
                SettingsScreen(
                    vm = vm,
                    onBack = { screen = "feed" },
                    onOpenStats = { statsReturn = "settings"; screen = "stats" },
                    onOpenPresets = { screen = "settings-presets" },
                    onOpenGuide = { screen = "settings-guide" },
                    onReminderToggle = { kind, enabled ->
                        setReminderRuleEnabled(kind, enabled)
                    },
                    onRemindersMasterToggle = setRemindersMasterEnabled,
                    onExportBackup = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("ciyi-backup-$stamp.json")
                    },
                    onRestoreBackup = { restoreLauncher.launch(arrayOf("*/*")) },
                )
            }
            screen == "settings-presets" -> ScreenFrame {
                SettingsPresetsScreen(
                    vm = vm,
                    onBack = { screen = "settings" },
                    onCustomize = { screen = "settings-custom" },
                )
            }
            screen == "settings-custom" -> ScreenFrame {
                SettingsCustomizeScreen(vm = vm, onBack = { screen = "settings" })
            }
            screen == "settings-guide" -> ScreenFrame {
                SettingsGuideScreen(vm = vm, onDone = { screen = "settings" })
            }
            screen == "stats" -> ScreenFrame {
                StatisticsScreen(
                    vm = vm,
                    onBack = { screen = statsReturn },
                    onOpenHistoryDay = { day ->
                        vm.openHistoryDay(day)
                        historyReturn = "stats"
                        screen = "history"
                    },
                    onOpenAchievements = { achievementsReturn = "stats"; screen = "achievements" },
                )
            }
            screen == "achievements" -> ScreenFrame {
                AchievementWallScreen(vm = vm, onBack = { screen = achievementsReturn })
            }
            screen == "search" -> ScreenFrame {
                SearchScreen(
                    vm = vm,
                    onBack = { screen = "feed" },
                    onOpenWord = { detailId = it }
                )
            }
            screen == "folders" -> ScreenFrame {
                FoldersScreen(
                    vm = vm,
                    onBack = { screen = "feed" },
                    onOpenFolder = { id ->
                        vm.openFolder(id)
                        screen = "folder"
                    }
                )
            }
            screen == "folder" -> ScreenFrame {
                FolderWordsScreen(
                    vm = vm,
                    onBack = { screen = "folders" },
                    onOpenWord = { detailId = it },
                    onStartSession = { folder ->
                        vm.selectSpellingMode(false)
                        vm.startFolderSession(folder)
                        screen = "feed"
                    },
                    onStartSpelling = { folder ->
                        vm.startFolderSpell(folder)
                        screen = "feed"
                    }
                )
            }
            screen == "leech" -> ScreenFrame {
                LeechScreen(vm, onBack = { screen = "feed" })
            }
            screen == "smart-collections" -> ScreenFrame {
                SmartCollectionsScreen(
                    vm = vm,
                    onBack = { vm.closeCollection(); screen = "feed" },
                    onOpenWord = { detailId = it }
                )
            }
            screen == "packs" -> ScreenFrame {
                PackManagerScreen(vm = vm, onBack = { screen = "feed" })
            }
            screen == "history" -> ScreenFrame {
                HistoryScreen(
                    vm = vm,
                    onBack = { screen = historyReturn },
                    onOpenWord = { detailId = it }
                )
            }
        }
        if (!vm.loading && vm.setupGuideVisible) {
            val interactionSource = remember { MutableInteractionSource() }
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = interactionSource,
                        onClickLabel = "学习设置引导",
                        onClick = {},
                    ),
                color = CiyiBg,
            ) {
                ScreenFrame {
                    SettingsGuideScreen(vm = vm, onDone = {})
                }
            }
        }
        vm.personalEditorId?.let { wordId ->
            ScreenFrame {
                val word = vm.personalEditorWord
                if (word != null) {
                    PersonalContentEditor(
                        word = word,
                        saving = vm.personalEditorSaving,
                        error = vm.personalEditorError,
                        onSave = vm::savePersonalContent,
                        onDismiss = vm::closePersonalEditor
                    )
                } else {
                    BackHandler { vm.closePersonalEditor() }
                    Surface(Modifier.fillMaxSize(), color = CiyiBg) {
                        Column {
                            ScreenHeader("修订与笔记", "原文和个人内容分开保存", vm::closePersonalEditor)
                            Text(vm.personalEditorError ?: "载入中…", color = CiyiInkSoft,
                                modifier = Modifier.padding(24.dp))
                            if (vm.personalEditorError != null) {
                                TextButton(onClick = { vm.openPersonalEditor(wordId) }) { Text("重试", color = CiyiAccent) }
                            }
                        }
                    }
                }
            }
        }
    }

    vm.importPreview?.let { preview ->
        ImportDialog(
            vm = vm,
            preview = preview,
            onDismiss = { vm.cancelImport() }
        )
    }

    if (showTemplate) {
        TemplateDialog(onDismiss = { showTemplate = false })
    }

    vm.restorePreview?.let { preview ->
        RestoreDialog(vm, preview)
    }

    vm.packPreview?.let { preview ->
        PackDialog(vm, preview)
    }

    // 挑战达成的一次性恭喜：不通知、不音效、不重复；点「知道了」后按身份记住。
    vm.challengeCongrats?.let { progress ->
        ConfirmDialog(
            title = "挑战达成",
            message = "${progress.days} 天窗口里你学了 ${progress.learned} 个不同单词，" +
                "达到你定的 ${progress.targetWords} 个目标（${java.time.LocalDate.now()}）。" +
                "挑战不会自动续期，想再来一次可以在抽屉「个人挑战」里重新开启。",
            confirmLabel = "知道了",
            onConfirm = { vm.acknowledgeChallengeCongrats() },
            onDismiss = { vm.acknowledgeChallengeCongrats() }
        )
    }

    if (showReset) {
        ConfirmDialog(
            title = "重置当前词库？",
            message = "将重置「${vm.currentBank?.name ?: "当前词库"}」中单词的共享学习进度和刷卡记录，其他词库中的同词也会受影响。词库、卡片夹和拼写记录保留；${snapshotNotice}此操作不可撤销。",
            confirmLabel = "重置",
            onConfirm = {
                showReset = false
                vm.resetCurrentBank()
            },
            onDismiss = { showReset = false }
        )
    }

    bankToDelete?.let { bank ->
        ConfirmDialog(
            title = "删除词库？",
            message = "将删除「${bank.name}」词库及本机下载的包/缓存；学习记录保留（挂到 -1），卡片夹与个人内容保留。${snapshotNotice}此操作不可撤销。",
            confirmLabel = "删除",
            onConfirm = {
                bankToDelete = null
                vm.deleteBank(bank.id)
            },
            onDismiss = { bankToDelete = null }
        )
    }

    bankToRename?.let { bank ->
        RenameDialog(
            initial = bank.name,
            onDismiss = { bankToRename = null },
            onConfirm = { name ->
                bankToRename = null
                vm.renameBank(bank.id, name)
            }
        )
    }

    if (vm.updateDialogVisible) UpdateDialog(vm)
}

/** WS6/A：新版弹窗（下载进度/取消/继续安装/失败重试；任一页面可弹出）。 */
@Composable
private fun UpdateDialog(vm: MainViewModel) {
    val state = vm.updateState
    val manifest = vm.currentUpdateManifest() ?: (state as? UpdateUiState.Available)?.manifest
        ?: (state as? UpdateUiState.ReadyToInstall)?.manifest
    val title = when {
        manifest != null -> "发现新版本 v${manifest.versionName} (${manifest.versionCode})"
        state is UpdateUiState.Failed -> "更新未完成"
        else -> "应用更新"
    }
    AlertDialog(
        onDismissRequest = { if (state !is UpdateUiState.Downloading && state !is UpdateUiState.Verifying) vm.dismissUpdateDialog() },
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
        text = {
            Column {
                if (manifest != null && manifest.changelog.isNotBlank()) {
                    Text(
                        manifest.changelog,
                        fontSize = 13.sp, lineHeight = 20.sp, color = CiyiInkSoft,
                        modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())
                    )
                    Spacer(Modifier.height(10.dp))
                }
                when (state) {
                    is UpdateUiState.Downloading -> {
                        val pct = if (state.totalBytes > 0) (state.bytesRead * 100 / state.totalBytes).toInt() else 0
                        Text("正在下载 $pct%（${state.bytesRead} / ${state.totalBytes} 字节）", fontSize = 13.sp, color = CiyiMuted)
                    }
                    UpdateUiState.Verifying -> Text("正在校验安装包…", fontSize = 13.sp, color = CiyiMuted)
                    is UpdateUiState.ReadyToInstall -> Text("安装包已下载并校验通过。", fontSize = 13.sp, color = CiyiMuted)
                    is UpdateUiState.Failed -> Text(state.message, fontSize = 13.sp, color = CiyiWarn)
                    else -> Text("当前版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 12.sp, color = CiyiMuted)
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateUiState.Available -> TextButton(onClick = { vm.downloadUpdate() }) {
                    Text("立即更新", color = CiyiAccent, fontSize = 14.sp)
                }
                is UpdateUiState.ReadyToInstall -> TextButton(onClick = { vm.continueInstall() }) {
                    Text("继续安装", color = CiyiAccent, fontSize = 14.sp)
                }
                is UpdateUiState.Downloading, UpdateUiState.Verifying -> TextButton(onClick = { vm.cancelUpdateDownload() }) {
                    Text("取消", color = CiyiInkSoft, fontSize = 14.sp)
                }
                is UpdateUiState.Failed -> TextButton(onClick = {
                    if (manifest != null) vm.downloadUpdate() else vm.checkForUpdate(true)
                }) {
                    Text("重试", color = CiyiAccent, fontSize = 14.sp)
                }
                else -> TextButton(onClick = { vm.dismissUpdateDialog() }) {
                    Text("关闭", color = CiyiInkSoft, fontSize = 14.sp)
                }
            }
        },
        dismissButton = {
            if (state is UpdateUiState.Available || state is UpdateUiState.ReadyToInstall || state is UpdateUiState.Failed) {
                TextButton(onClick = { vm.dismissUpdateDialog() }) {
                    Text("稍后", color = CiyiInkSoft, fontSize = 14.sp)
                }
            }
        }
    )
}

@Composable
private fun RenameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text("重命名词本", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
        text = {
            // 键盘弹起会压缩对话框可用高度；没有滚动护栏时输入框可能被顶出裁剪区。
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("词本名称", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text("仅自定义词本可重命名", fontSize = 10.5.sp, color = CiyiMuted)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) }
            ) { Text("保存", color = CiyiAccent, fontSize = 14.sp) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = CiyiInkSoft, fontSize = 14.sp)
            }
        }
    )
}

@Composable
private fun ImportDialog(
    vm: MainViewModel,
    preview: MainViewModel.ImportPreview,
    onDismiss: () -> Unit
) {
    var name by remember(preview) { mutableStateOf(preview.suggestedName) }

    BoxWithConstraints {
        val landscape = maxWidth > maxHeight
        AlertDialog(
            onDismissRequest = onDismiss,
            modifier = if (landscape) Modifier.fillMaxWidth().wrapContentSize(Alignment.Center) else Modifier,
            properties = if (landscape) DialogProperties(usePlatformDefaultWidth = false) else DialogProperties(),
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("导入词本", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            },
            text = {
                Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        text = "${preview.fileName} · ${preview.format}",
                        fontSize = 11.5.sp,
                        color = CiyiMuted,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = buildString {
                            append("识别到 ${preview.count} 个单词")
                            if (preview.skipped > 0) append("，跳过 ${preview.skipped} 行")
                            append("\n")
                            append(
                                if (preview.existingCount > 0)
                                    "${preview.existingCount} 个已在词库中，只补空字段、不覆盖已有内容；其余 ${preview.count - preview.existingCount} 个为新增。"
                                else "全部为新增词条。"
                            )
                        },
                        fontSize = 14.sp,
                        color = CiyiInk
                    )
                    Spacer(Modifier.height(12.dp))
                    preview.sample.forEach { w ->
                        // 横排时释义无 weight 先量、大字号下吃满整行，带 weight 的词被分到 0 宽逐字折行，
                        // 把输入框与页脚顶出裁剪区（自测报告 36）。上下堆叠后两者都不可能被挤到 0 宽。
                        Column(Modifier.padding(vertical = 3.dp)) {
                            Text(text = w.word, fontSize = 13.sp, color = CiyiInk)
                            Text(text = w.meaning.take(16), fontSize = 12.sp, color = CiyiMuted)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(24) },
                        label = { Text("词本名称", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "导入后可在词库列表中随时切换",
                        fontSize = 10.5.sp,
                        color = CiyiMuted
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && !vm.importing,
                    onClick = { vm.confirmImport(name.trim()) }
                ) {
                    Text(if (vm.importing) "导入中…" else "导入", color = CiyiAccent, fontSize = 14.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("取消", color = CiyiInkSoft, fontSize = 14.sp)
                }
            }
        )
    }
}

@Composable
private fun RestoreDialog(vm: MainViewModel, preview: MainViewModel.RestorePreview) {
    if (vm.restoreCommitted) {
        ConfirmDialog(
            title = "数据已恢复",
            message = vm.restoreError ?: "备份数据已写入，正在刷新界面。",
            confirmLabel = if (vm.restoring) "刷新中…" else "重试刷新",
            confirmEnabled = !vm.restoring,
            onConfirm = { vm.confirmRestore(WordRepository.RestoreMode.MERGE) },
            onDismiss = {},
            dismissLabel = null
        )
        return
    }
    val backup = preview.backup
    val snapshotNotice = if (vm.settings.autoBackup.enabled) {
        "操作前会保存自动快照。"
    } else {
        "自动快照已关闭，本次不会保存快照。"
    }
    var choosingPersonalContent by androidx.compose.runtime.saveable.rememberSaveable(preview.fileName) { mutableStateOf(false) }
    var confirmingReplace by remember(preview) { mutableStateOf(false) }
    if (choosingPersonalContent) {
        PersonalContentConflictDialog(
            conflicts = preview.personalConflicts,
            saving = vm.restoring,
            error = vm.restoreError,
            onDismiss = { choosingPersonalContent = false },
            onConfirm = { vm.confirmRestore(WordRepository.RestoreMode.MERGE, it) }
        )
        return
    }
    if (confirmingReplace) {
        ConfirmDialog(
            title = "替换全部数据？",
            message = "将以备份替换本机词库、学习记录、个人修订与笔记。旧版备份不含个人内容，替换后个人修订与笔记将被清空。${snapshotNotice}",
            confirmLabel = "确认替换",
            onConfirm = {
                confirmingReplace = false
                vm.confirmRestore(WordRepository.RestoreMode.REPLACE)
            },
            onDismiss = { confirmingReplace = false }
        )
        return
    }
    BoxWithConstraints {
        // 横屏默认对话框只有 320dp 宽，2.08× 下按钮折行把正文挤到 132px（自测报告 34）。
        val landscape = maxWidth > maxHeight
        AlertDialog(
            onDismissRequest = { if (!vm.restoring) vm.cancelRestore() },
            modifier = if (landscape) Modifier.fillMaxWidth().wrapContentSize(Alignment.Center) else Modifier,
            properties = if (landscape) DialogProperties(usePlatformDefaultWidth = false) else DialogProperties(),
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("从备份恢复", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            },
            text = {
                Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                    Text(preview.fileName, fontSize = 11.5.sp, color = CiyiMuted, maxLines = 2)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "${backup.banks.length()} 个词库 · ${backup.wordCount} 个单词",
                        fontSize = 14.sp,
                        color = CiyiInk
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${backup.progress.length()} 条学习进度 · ${backup.reviewLog.length()} 条复习记录" +
                            if (backup.folderItemCount > 0) " · ${backup.folderItemCount} 条卡片夹" else "",
                        fontSize = 12.sp,
                        color = CiyiInkSoft
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "导出时间 ${formatStamp(backup.exportedAt)}",
                        fontSize = 10.5.sp,
                        color = CiyiMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "合并：保留本机数据，同词补齐字段，进度取更充分的一条。\n" +
                            "替换：清空本机词库、学习记录及个人修订与笔记后再导入。",
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
                        color = CiyiInkSoft
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        snapshotNotice,
                        fontSize = 10.5.sp,
                        color = CiyiMuted
                    )
                    if (!preview.resume.none) {
                        Spacer(Modifier.height(8.dp))
                        val r = preview.resume
                        val bits = buildList {
                            if (r.feedCards > 0) add("刷卡 ${r.feedCards} 张")
                            if (r.stagedGrades > 0) add("${r.stagedGrades} 张已暂存评分")
                            if (r.spellWords > 0) add("拼写 ${r.spellWords} 词")
                            if (r.pendingInputs > 0) add("${r.pendingInputs} 个正在输入")
                            if (r.millis >= 60_000) add("未提交计时 ${r.millis / 60_000} 分")
                        }
                        Text(
                            "本机有 ${r.sessions} 个未完成会话" +
                                (if (bits.isEmpty()) "" else "（${bits.joinToString(" · ")}）") +
                                "。恢复后这些进度会放弃，从队首重新开始。",
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp,
                            color = CiyiInkSoft
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("${backup.personalContent.length()} 条个人内容 · ${preview.personalConflicts.size} 个合并冲突",
                        color = CiyiInkSoft, fontSize = 12.sp)
                    if (preview.personalConflicts.isNotEmpty()) {
                        Text("合并时逐词选择保留本机或使用备份；不会按时间自动覆盖。", color = CiyiInkSoft, fontSize = 12.sp)
                    }
                    vm.restoreError?.let { Text(it, color = CiyiWarn, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                // Row 会把宽度不够的按钮压到折字；FlowRow 整颗换行，标签始终一行。
                FlowRow(horizontalArrangement = Arrangement.End) {
                    TextButton(
                        enabled = !vm.restoring,
                        onClick = { confirmingReplace = true }
                    ) {
                        Text("替换全部", color = CiyiWarn, fontSize = 13.sp)
                    }
                    TextButton(
                        enabled = !vm.restoring,
                        onClick = {
                            if (preview.personalConflicts.isEmpty()) vm.confirmRestore(WordRepository.RestoreMode.MERGE)
                            else choosingPersonalContent = true
                        }
                    ) {
                        Text(if (vm.restoring) "恢复中…" else "合并导入", color = CiyiAccent, fontSize = 14.sp)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !vm.restoring, onClick = { vm.cancelRestore() }) {
                    Text("取消", color = CiyiInkSoft, fontSize = 14.sp)
                }
            }
        )
    }
}

@Composable
private fun PackDialog(vm: MainViewModel, preview: MainViewModel.PackPreview) {
    BoxWithConstraints {
        val landscape = maxWidth > maxHeight
        AlertDialog(
            onDismissRequest = { if (!vm.packing) vm.cancelPack() },
            modifier = if (landscape) Modifier.fillMaxWidth().wrapContentSize(Alignment.Center) else Modifier,
            properties = if (landscape) DialogProperties(usePlatformDefaultWidth = false) else DialogProperties(),
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text("导入词库包", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
            text = {
                Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                    Text(preview.fileName, fontSize = 11.5.sp, color = CiyiMuted, maxLines = 2)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "${preview.packs.size} 个词库 · ${preview.totalWords} 个单词",
                        fontSize = 14.sp,
                        color = CiyiInk
                    )
                    Spacer(Modifier.height(6.dp))
                    preview.packs.forEach { p ->
                        Text(
                            "${p.info.name} · ${p.rows.size} 词",
                            fontSize = 12.sp,
                            color = CiyiInkSoft,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "差量合并：新词加入对应词库；已有词只补齐空字段，不覆盖已有内容、不重置学习进度。",
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
                        color = CiyiInkSoft
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !vm.packing,
                    onClick = { vm.confirmPack() }
                ) { Text(if (vm.packing) "导入中…" else "导入", color = CiyiAccent, fontSize = 14.sp) }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelPack() }) { Text("取消", color = CiyiInkSoft, fontSize = 14.sp) }
            }
        )
    }
}

private fun formatStamp(ms: Long): String =
    if (ms <= 0L) "未知" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

@Composable
private fun TemplateDialog(onDismiss: () -> Unit) {
    BoxWithConstraints {
        // 有护栏但横屏仍窄：l208 实测视口仅 268 px、17 帧才读全（自测报告 36.6），加宽减少滚动。
        val landscape = maxWidth > maxHeight
        AlertDialog(
            onDismissRequest = onDismiss,
            modifier = if (landscape) Modifier.fillMaxWidth().wrapContentSize(Alignment.Center) else Modifier,
            properties = if (landscape) DialogProperties(usePlatformDefaultWidth = false) else DialogProperties(),
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text("导入模板与字段说明", fontSize = 17.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "支持 CSV / TSV / JSON / TXT（UTF-8 最佳，兼容 GBK）与 Anki .apkg。\n" +
                            "每行一个单词，word 必填；缺少释义时以「（待补充释义）」占位。\n" +
                            ".apkg 取第 1 字段为单词、第 2 字段为释义，自动剥离 HTML 与发音标记。",
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                        color = CiyiInkSoft
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("CSV 表头（中英文均可）", fontSize = 11.sp, color = CiyiAccent, letterSpacing = 0.8.sp)
                    Spacer(Modifier.height(6.dp))
                    Mono(
                        "word,phonetic,pos,meaning,example,example_zh,mnemonic\n" +
                            "单词,音标,词性,释义,例句,例句翻译,助记"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("示例", fontSize = 11.sp, color = CiyiAccent, letterSpacing = 0.8.sp)
                    Spacer(Modifier.height(6.dp))
                    Mono(
                        "abandon,/əˈbændən/,v.,放弃；抛弃,He abandoned the plan.,他放弃了计划。,band 乐队散场离开"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("TXT", fontSize = 11.sp, color = CiyiAccent, letterSpacing = 0.8.sp)
                    Spacer(Modifier.height(6.dp))
                    Mono("abandon 放弃；抛弃\nabandon,放弃；抛弃\n（也支持 3~7 列 TAB 分隔）")
                    Spacer(Modifier.height(14.dp))
                    Text("JSON", fontSize = 11.sp, color = CiyiAccent, letterSpacing = 0.8.sp)
                    Spacer(Modifier.height(6.dp))
                    Mono("[{\"word\":\"abandon\",\"phonetic\":\"/əˈbændən/\",\"meaning\":\"放弃\"}]")
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "完整模板文件：app/src/main/assets/templates/ciyi_import_template.csv",
                        fontSize = 10.5.sp,
                        color = CiyiMuted,
                        lineHeight = 16.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text("知道了", color = CiyiAccent, fontSize = 14.sp) }
            }
        )
    }
}

@Composable
private fun Mono(text: String) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.5.sp,
        lineHeight = 18.sp,
        color = CiyiInkSoft,
        modifier = Modifier.padding(start = 2.dp)
    )
}

@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    dismissLabel: String? = "取消"
) {
    BoxWithConstraints {
        val landscape = maxWidth > maxHeight
        AlertDialog(
            onDismissRequest = onDismiss,
            modifier = if (landscape) Modifier.fillMaxWidth().wrapContentSize(Alignment.Center) else Modifier,
            properties = if (landscape) DialogProperties(usePlatformDefaultWidth = false) else DialogProperties(),
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium) },
            text = {
                // 裸 Text 没有滚动也没有上限：2.08x 横屏实测 7 行只剩 4 行、尾部告知永久读不到（自测报告 36）。
                Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                    Text(message, fontSize = 13.sp, lineHeight = 20.sp, color = CiyiInkSoft)
                }
            },
            confirmButton = {
                TextButton(enabled = confirmEnabled, onClick = onConfirm) {
                    Text(confirmLabel, color = CiyiWarn, fontSize = 14.sp)
                }
            },
            dismissButton = if (dismissLabel == null) null else {
                {
                    TextButton(onClick = onDismiss) {
                        Text(dismissLabel, color = CiyiInkSoft, fontSize = 14.sp)
                    }
                }
            }
        )
    }
}
