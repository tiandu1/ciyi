package com.ciyi.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.FanLayout
import com.ciyi.app.core.SpellCells
import com.ciyi.app.core.SpellCheck
import com.ciyi.app.core.SpellKeyboard
import com.ciyi.app.core.StudyTime
import com.ciyi.app.core.TopBarInfo
import com.ciyi.app.data.SessionCard
import kotlinx.coroutines.delay

@Composable
fun LearningTabs(vm: MainViewModel) {
    Row(Modifier.selectableGroup().clip(RoundedCornerShape(100.dp)).background(CiyiHairline.copy(alpha = 0.45f)).padding(3.dp)) {
        listOf(false to "刷卡", true to "拼写").forEach { (spelling, title) ->
            Box(Modifier.clip(RoundedCornerShape(100.dp))
                .background(if (vm.spellingMode == spelling) CiyiSurface else Color.Transparent)
                .selectable(selected = vm.spellingMode == spelling, role = androidx.compose.ui.semantics.Role.Tab,
                    onClick = { vm.selectSpellingMode(spelling) })
                .semantics { contentDescription = "$title 学习模式" }
                .padding(horizontal = 15.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(title, color = if (vm.spellingMode == spelling) CiyiInk else CiyiMuted,
                    fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpellingScreen(
    vm: MainViewModel,
    active: Boolean,
    showProgressDetail: Boolean,
    onProgressDetailChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onImport: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenWord: (Long) -> Unit,
) {
    val state = vm.spelling
    val word = vm.spellQueue.getOrNull(vm.spellIndex)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var membership by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    var pickup by remember { mutableStateOf<Pickup?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var rootAt by remember { mutableStateOf(Offset.Zero) }
    var cardAt by remember { mutableStateOf(Offset.Zero) }
    var lastLeft by remember { mutableStateOf<Boolean?>(null) }
    val density = LocalDensity.current
    val hit = with(density) { 28.dp.toPx() }
    val radius = with(density) { 118.dp.toPx() }
    val subRadius = with(density) { 198.dp.toPx() }
    val margin = with(density) { 44.dp.toPx() }
    val top = WindowInsets.statusBars.getTop(density) + with(density) { 62.dp.toPx() }
    val useSystemKeyboard = vm.settings.spellUseSystemKeyboard
    val keypadHeight = with(density) { 232.dp.toPx() }
    val usableHeight by rememberUpdatedState(
        size.height.toFloat() - WindowInsets.ime.getBottom(density) - if (useSystemKeyboard) 0f else keypadHeight)
    val interactive = active && !vm.spellSaveFailed && !membership && !reset && pickup == null
    val timingActive = StudyTime.spellingTimingActive(
        active = active,
        hasWord = word != null && state != null,
        loading = vm.loading,
        spellLoading = vm.spellLoading,
        saveFailed = vm.spellSaveFailed,
        checked = state?.checked == true,
        summary = state?.summary == true,
        membership = membership,
        reset = reset,
        pickup = pickup != null
    )
    val successColor = if (LocalCiyiPalette.current.dark) CiyiDarkPalette.accent else CiyiLightPalette.accent
    val scale by animateFloatAsState(if (vm.spellCorrect) 1.025f else 1f, spring(), label = "spelling-correct")

    LaunchedEffect(vm.currentBankId, vm.spellFolderId, vm.settings.coreOnly, vm.folderAllBanks) { vm.startSpell(restore = true) }
    LaunchedEffect(timingActive) { vm.setSpellActive(timingActive) }
    DisposableEffect(Unit) { onDispose { vm.setSpellActive(false) } }
    LaunchedEffect(word?.id, state?.summary, interactive, vm.spellLoading, vm.loading, useSystemKeyboard) {
        if (word != null && state?.summary == false && interactive && !vm.spellLoading && !vm.loading) {
            // 应用内键盘模式下绝不抢焦点：一聚焦系统输入法就弹出来，候选条会把答案提示掉。
            if (useSystemKeyboard) {
                focus.requestFocus()
                keyboard?.show()
            } else {
                keyboard?.hide()
            }
        } else if (state?.summary == true || !active || vm.spellSaveFailed || vm.spellLoading || vm.loading) keyboard?.hide()
    }
    LaunchedEffect(active, word?.id, vm.settings.spellAutoSpeak) {
        if (active && vm.settings.spellAutoSpeak && interactive && word != null && state?.summary != true) {
            vm.speakWord(word.headword, quiet = true)
        }
    }
    LaunchedEffect(state?.key, state?.index, vm.spellCorrect, vm.spellSaving, interactive, vm.settings.spellAutoAdvance) {
        if (vm.spellCorrect && !vm.spellSaving && interactive && vm.settings.spellAutoAdvance) {
            delay(800)
            vm.nextSpell()
        }
    }
    LaunchedEffect(active, word?.id) { if (!active) pickup = null }

    Box(Modifier.fillMaxSize().background(CiyiBg).onSizeChanged { size = it }
        .onGloballyPositioned { rootAt = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
            // 与刷卡页共用同一条顶栏：槽位、高度、进度轨完全一致；「选项」已搬进抽屉「拼写」段。
            val spellTotal = state?.words?.size ?: 0
            AppTopBar(
                bankLabel = vm.currentBank?.name ?: "词库",
                progress = TopBarInfo.spellFraction(vm.spellIndex, spellTotal, state?.summary == true),
                detailLines = TopBarInfo.spellLines(vm.spellIndex, spellTotal,
                    state?.blockCorrect ?: 0, state?.blockWords?.size ?: 0),
                showDetail = showProgressDetail,
                onShowDetailChange = onProgressDetailChange,
                vm = vm,
                onOpenDrawer = onOpenDrawer,
                onImport = onImport,
                onOpenSearch = onOpenSearch,
                onOpenStats = onOpenStats
            )
            when {
                vm.loading || vm.spellLoading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("正在准备拼写", color = CiyiMuted)
                }
                vm.spellSaveFailed -> Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("拼写暂时不可用", color = CiyiWarn, fontSize = 22.sp)
                    Text("载入或保存未完成，练习已暂停。", color = CiyiMuted, fontSize = 14.sp)
                    vm.message?.let { Text(it, color = CiyiMuted, fontSize = 12.sp) }
                    TextButton(onClick = { vm.startSpell(restore = true) }) { Text("重新载入已保存的位置", color = CiyiAccent) }
                }
                state == null || vm.spellQueue.isEmpty() -> Column(Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有可练习的词", color = CiyiInk, fontSize = 24.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("先刷几张卡片，或从卡片夹开始专项拼写。", color = CiyiMuted, fontSize = 14.sp)
                    TextButton(onClick = { vm.selectSpellingMode(false) }) { Text("去刷卡", color = CiyiAccent) }
                    TextButton(onClick = { vm.startFolderSpell(null) }) { Text("重新载入当前词库", color = CiyiMuted) }
                }
                state.summary -> {
                    var drag by remember { mutableFloatStateOf(0f) }
                    Column(Modifier.weight(1f).fillMaxWidth().padding(28.dp)
                        .pointerInput(state.key, state.index) {
                            detectVerticalDragGestures(onDragStart = { drag = 0f },
                                onDragEnd = { if (drag < -80f) vm.continueSpelling() },
                                onVerticalDrag = { change, amount -> change.consume(); drag += amount })
                        }.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                        Text("这一小组，收好了", color = CiyiMuted, fontSize = 14.sp)
                        Spacer(Modifier.height(16.dp))
                        Text("${state.blockCorrect} / ${state.blockWords.size}", color = CiyiInk, fontSize = 48.sp)
                        Text("首次拼对 · 重拼不会覆盖第一次的结果", color = CiyiMuted, fontSize = 12.sp)
                        Spacer(Modifier.height(24.dp))
                        TextButton(onClick = vm::continueSpelling) { Text("继续下一组", color = CiyiAccent) }
                        if (state.blockCorrect < state.blockWords.size) {
                            TextButton(onClick = { vm.startSpell(onlyErrors = true) }) { Text("只练错词", color = CiyiInk) }
                            TextButton(onClick = vm::saveSpellingErrors) { Text("错词放入默认卡片夹", color = CiyiInk) }
                        }
                        Text("上滑也可以继续", color = CiyiMuted, fontSize = 12.sp)
                        vm.message?.let { Text(it, color = CiyiAccent, fontSize = 12.sp) }
                    }
                }
                word != null -> Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp, vertical = 22.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (vm.spellFolderId >= 0) "卡片夹专项" else vm.currentBank?.name.orEmpty(), color = CiyiMuted, fontSize = 12.sp)
                        Text("${state.index % 10 + 1} / ${minOf(10, state.words.size - state.index / 10 * 10)}", color = CiyiMuted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(24.dp))
                    Column(Modifier.fillMaxWidth().onGloballyPositioned { cardAt = it.positionInRoot() - rootAt }
                        .pointerInput(word.id, active) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { at ->
                                    if (active) {
                                        val origin = cardAt + at
                                        val left = FanLayout.pickHand(origin.x, size.width.toFloat(), lastLeft)
                                        lastLeft = left
                                        val zones = FanLayout.mainZones(PickupZones.MAIN, FanLayout.Point(origin.x, origin.y),
                                            size.width.toFloat(), usableHeight, top, radius, margin, left)
                                        val token = java.util.UUID.randomUUID().toString()
                                        pickup = Pickup(SessionCard(token, word, true), origin, origin, left, zones)
                                        vm.foldersOfWord(word.id) { ids ->
                                            pickup = pickup?.let { if (it.card.uid == token) it.copy(inFolders = ids) else it }
                                        }
                                    }
                                },
                                onDrag = { change, amount -> change.consume(); pickup = pickup?.let { it.copy(pos = it.pos + amount) } },
                                onDragCancel = { pickup = null },
                                onDragEnd = {
                                    val p = pickup
                                    pickup = null
                                    val zone = p?.hitZone(hit)?.id
                                    when {
                                        zone == PickupZones.FOLDER -> vm.addToFolder(word.id, word.headword)
                                        zone == PickupZones.ALL_FOLDERS -> membership = true
                                        zone?.startsWith(PickupZones.SUB_PREFIX) == true -> vm.addToFolder(word.id, word.headword,
                                            zone.removePrefix(PickupZones.SUB_PREFIX).toLong())
                                        zone == PickupZones.SPEAK -> vm.speakWord(word.headword)
                                        zone == PickupZones.DETAIL -> { vm.previewSpell(); onOpenWord(word.id) }
                                        zone == PickupZones.EDIT -> vm.openPersonalEditor(word.id)
                                        zone == PickupZones.RESET -> reset = true
                                    }
                                })
                        }.graphicsLayer { scaleX = scale; scaleY = scale }) {
                        if (word.pos.isNotBlank()) Text(word.pos, color = CiyiAccent, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        if (word.displayMeaning.isNotBlank()) {
                            Text(word.displayMeaning, color = CiyiInk, fontSize = 28.sp, lineHeight = 39.sp, fontWeight = FontWeight.Medium)
                        } else {
                            Text("暂无显示释义 · 可用发音练习", color = CiyiMuted, fontSize = 14.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (word.phonetic.isNotBlank()) Text(word.phonetic, color = CiyiMuted, fontSize = 14.sp)
                            TextButton(onClick = { vm.speakWord(word.headword) }) { Text("发音", color = CiyiAccent) }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    BasicTextField(value = vm.spellInput, onValueChange = vm::updateSpellInput,
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "输入单词，键盘完成键检查拼写" },
                        readOnly = !interactive || vm.spellSaving || vm.spellCorrect,
                        singleLine = true, textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                        cursorBrush = SolidColor(Color.Transparent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.submitSpell() }),
                        decorationBox = { input ->
                            Box {
                                Box(Modifier.size(1.dp)) { input() }
                                val target = SpellCheck.normalize(word.headword)
                                val typed = SpellCheck.normalize(vm.spellInput)
                                val length = SpellCells.slots(target.length, typed.length,
                                    vm.settings.spellShowLength, vm.spellChecked)
                                // 按容器宽度算每行格数，整行居中；被填满且后面还有行的行尾画连字符。
                                val perRow = SpellCells.perRow(
                                    with(density) { (size.width - 52.dp.toPx()).toDp().value })
                                val rows = SpellCells.plan(length, perRow)
                                var index = 0
                                Column(
                                    Modifier.fillMaxWidth()
                                        // 在抽屉里刚切换过来时输入法弹不出来（那一刻窗口焦点在抽屉上），
                                        // 所以给输入区一个落点：点格子就等于唤起系统键盘。
                                        .clickable(enabled = useSystemKeyboard) {
                                            focus.requestFocus()
                                            keyboard?.show()
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rows.forEachIndexed { rowIndex, rowSize ->
                                        val cells = (0 until rowSize).map {
                                            val i = index++
                                            val ch = typed.getOrNull(i)
                                            val shown = ch?.toString()
                                                ?: if (i == 0 && vm.settings.spellShowFirst) target.take(1) else ""
                                            val tint = when {
                                                vm.spellChecked && ch == target.getOrNull(i) && ch != null -> successColor
                                                vm.spellChecked -> CiyiWarn
                                                else -> CiyiInk
                                            }
                                            Triple(shown, tint, i)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            cells.forEach { (shown, tint, _) ->
                                                Box(Modifier.size(34.dp, 44.dp).clip(RoundedCornerShape(8.dp))
                                                    .background(CiyiSurface)
                                                    .border(1.dp, if (vm.spellChecked) tint else CiyiHairline, RoundedCornerShape(8.dp)),
                                                    contentAlignment = Alignment.Center) {
                                                    Text(if (shown == " ") "·" else shown, color = tint,
                                                        fontSize = 22.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }
                                            if (SpellCells.needsHyphen(rowSize, perRow, rowIndex == rows.lastIndex)) {
                                                Text("‐", color = CiyiMuted, fontSize = 18.sp,
                                                    modifier = Modifier.padding(start = 2.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        })
                    Spacer(Modifier.height(18.dp))
                    if (vm.spellChecked) {
                        Text(if (vm.spellCorrect) "拼对了" else "正确拼写  ${word.headword}",
                            color = if (vm.spellCorrect) successColor else CiyiWarn, fontSize = 17.sp)
                        if (!vm.spellCorrect) Text(if (vm.settings.spellRequireRetry) "再拼一遍，拼对后继续" else "可以继续下一词",
                            color = CiyiMuted, fontSize = 12.sp)
                        if (!vm.spellCorrect && vm.settings.spellRequireRetry) TextButton(onClick = { vm.updateSpellInput("") }) {
                            Text("重新拼写", color = CiyiAccent)
                        }
                        if (!vm.settings.spellAutoAdvance || (!vm.spellCorrect && !vm.settings.spellRequireRetry))
                            TextButton(onClick = vm::nextSpell, enabled = !vm.spellSaving && (vm.spellCorrect || !vm.settings.spellRequireRetry)) {
                                Text("下一词", color = CiyiAccent)
                            }
                    } else {
                        if (state.revealed) Text("已查看过答案 · 本次检查不计为首次拼对", color = CiyiMuted, fontSize = 12.sp)
                        TextButton(onClick = vm::revealSpell, enabled = !vm.spellSaving) { Text("看答案", color = CiyiMuted) }
                    }
                    Text(if (useSystemKeyboard) "按键盘完成键检查 · 长按释义拿起卡片" else "长按释义拿起卡片",
                        color = CiyiMuted, fontSize = 11.sp)
                    if (vm.spellFolderId >= 0) TextButton(onClick = { vm.startFolderSpell(null) }) { Text("回到词库拼写", color = CiyiMuted) }
                    vm.message?.let { Text(it, color = CiyiAccent, fontSize = 12.sp) }
                }
            }
            if (!useSystemKeyboard && word != null && state != null && !state.summary &&
                !vm.loading && !vm.spellLoading && !vm.spellSaveFailed) {
                val targetLength = SpellCheck.normalize(word.headword).length
                SpellKeypad(
                    letterEnabled = interactive && !vm.spellSaving,
                    actionLabel = when {
                        !vm.spellChecked -> "检查"
                        vm.spellCorrect -> "下一词"
                        vm.settings.spellRequireRetry -> "重新拼写"
                        else -> "下一词"
                    },
                    actionEnabled = !vm.spellSaving && (vm.spellChecked || vm.spellInput.isNotBlank()),
                    onLetter = { key ->
                        vm.updateSpellInput(SpellKeyboard.append(vm.spellInput, key,
                            SpellKeyboard.cap(vm.settings.spellShowLength, targetLength)))
                    },
                    onSpace = {
                        vm.updateSpellInput(SpellKeyboard.append(vm.spellInput, " ",
                            SpellKeyboard.cap(vm.settings.spellShowLength, targetLength)))
                    },
                    onBackspace = { vm.updateSpellInput(SpellKeyboard.backspace(vm.spellInput)) },
                    onAction = vm::submitSpell
                )
            }
        }
        pickup?.let { p -> PickupOverlay(
            p, vm.folders, vm.defaultFolder?.id, 28.dp, onExpand = {
            val others = vm.folders.filter { it.id != vm.defaultFolder?.id }
            val anchor = p.zones.first { it.id == PickupZones.FOLDER }.center
            val ids = others.take(4).map { PickupZones.SUB_PREFIX + it.id } +
                if (others.size > 4) listOf(PickupZones.ALL_FOLDERS) else emptyList()
            if (ids.isNotEmpty()) pickup = p.copy(expanded = true, subZones = FanLayout.subZones(ids,
                FanLayout.Point(p.origin.x, p.origin.y), anchor, size.width.toFloat(), usableHeight, top, subRadius, margin))
        }, concealHeadword = !vm.spellChecked) }
    }
    if (membership && word != null) FolderMembershipDialog(vm, word.id, "当前单词") { membership = false }
    if (reset && word != null) AlertDialog(onDismissRequest = { reset = false }, title = { Text("重置长期学习进度？") },
        text = { Text("拼写记录保留；该词会重新作为新词进入刷卡队列。") },
        confirmButton = { TextButton(onClick = { reset = false; vm.resetWord(word.id, word.headword) }) { Text("重置") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("取消") } })
}

/**
 * 应用内拼写键盘：三行 QWERTY（只有字母和空格，不带候选），底部删除 / 空格 / 检查。
 * 系统输入法会弹英文候选条，把正确拼写直接提示出来，练习就失效了，所以默认走这块自建键盘。
 */
@Composable
private fun SpellKeypad(
    letterEnabled: Boolean,
    actionLabel: String,
    actionEnabled: Boolean,
    onLetter: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onAction: () -> Unit
) {
    val widest = SpellKeyboard.ROWS.maxOf { it.size }
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(CiyiBg)
            .border(1.dp, CiyiHairline, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
        val keyWidth = (maxWidth - (6.dp * (widest - 1))) / widest.toFloat()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SpellKeyboard.ROWS.forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    row.forEach { key ->
                        SpellKey(label = key, enabled = letterEnabled, fontSize = 19.sp,
                            modifier = Modifier.width(keyWidth).semantics { contentDescription = "字母 $key" },
                            onClick = { onLetter(key) })
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpellKey(label = "删除", enabled = letterEnabled, fontSize = 14.sp,
                    modifier = Modifier.weight(1.7f).semantics { contentDescription = "删除一个字母" },
                    onClick = onBackspace)
                SpellKey(label = "空格", enabled = letterEnabled, fontSize = 14.sp,
                    modifier = Modifier.weight(4.5f).semantics { contentDescription = "输入空格" },
                    onClick = onSpace)
                SpellKey(label = actionLabel, enabled = actionEnabled, fontSize = 15.sp, emphasized = true,
                    modifier = Modifier.weight(2.3f).semantics { contentDescription = actionLabel },
                    onClick = onAction)
            }
        }
    }
}

@Composable
private fun SpellKey(
    label: String,
    enabled: Boolean,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    val source = remember { MutableInteractionSource() }
    val pressed = source.collectIsPressedAsState().value
    Box(
        modifier.height(46.dp).clip(shape)
            .graphicsLayer {
                scaleX = if (pressed && enabled) 0.95f else 1f
                scaleY = if (pressed && enabled) 0.95f else 1f
                alpha = if (enabled) 1f else 0.42f
            }
            .background(if (pressed && enabled) CiyiHairline.copy(alpha = 0.7f) else if (emphasized) CiyiAccentSoft else CiyiSurface)
            .border(1.dp, if (emphasized) CiyiAccent.copy(alpha = 0.55f) else CiyiHairline, shape)
            .clickable(enabled = enabled, interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (emphasized) CiyiAccent else CiyiInk, fontSize = fontSize,
            fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal)
    }
}
