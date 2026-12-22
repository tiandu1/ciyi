package com.ciyi.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onLongClick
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
fun LearningTabs(vm: MainViewModel, enabled: Boolean = true) {
    Row(
        Modifier
            .selectableGroup()
            .clip(RoundedCornerShape(CiyiTokens.Radius.pill))
            .background(CiyiHairline.copy(alpha = CiyiTokens.Alpha.faintHint))
            .padding(CiyiTokens.Spacing.xxs)
    ) {
        listOf(false to "刷卡", true to "拼写").forEach { (spelling, title) ->
            val selected = vm.spellingMode == spelling
            Box(
                Modifier
                    .heightIn(min = CiyiTokens.Size.touchTarget)
                    .clip(RoundedCornerShape(CiyiTokens.Radius.pill))
                    .background(if (selected) CiyiSurface else Color.Transparent)
                    .selectable(
                        selected = selected,
                        enabled = enabled,
                        role = androidx.compose.ui.semantics.Role.Tab,
                        onClick = { vm.selectSpellingMode(spelling) }
                    )
                    .semantics { contentDescription = "$title 学习模式" }
                    .padding(horizontal = CiyiTokens.Spacing.lg, vertical = CiyiTokens.Spacing.sm),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    title,
                    color = if (selected) CiyiInk else CiyiInkSoft,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                )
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
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    var lastLeft by remember { mutableStateOf<Boolean?>(null) }
    var pickupBounds by remember { mutableStateOf(FanLayout.Bounds(0f, 0f, 0f, 0f)) }
    var spellPanelRect by remember { mutableStateOf<FanLayout.Bounds?>(null) }
    val density = LocalDensity.current
    val spellScrollState = rememberScrollState()
    var headerHeight by remember { mutableStateOf(0.dp) }
    var keypadHeight by remember { mutableStateOf(0.dp) }
    val hitRadius = 28.dp
    val hit = with(density) { hitRadius.toPx() }
    val radius = with(density) { 118.dp.toPx() }
    val subRadius = with(density) { 198.dp.toPx() }
    val margin = with(density) { maxOf(44.dp, hitRadius + 8.dp).toPx() }
    val top = (with(density) { headerHeight.toPx() } - spellScrollState.value).coerceAtLeast(0f)
    val currentTop by rememberUpdatedState(top)
    val useSystemKeyboard = vm.settings.spellUseSystemKeyboard
    val showKeypad = !useSystemKeyboard && word != null && state != null && !state.summary &&
        !vm.loading && !vm.spellLoading && !vm.spellSaveFailed
    val usableHeight by rememberUpdatedState(
        size.height.toFloat() -
            if (useSystemKeyboard) 0f else with(density) { keypadHeight.toPx() })
    val interactive = active && !vm.spellSaveFailed && !membership && !reset && pickup == null
    val canScrollForward by rememberUpdatedState(spellScrollState.canScrollForward)

    fun layoutPickup(p: Pickup, bounds: FanLayout.Bounds): Pickup {
        val zones = FanLayout.mainZones(
            PickupZones.MAIN,
            FanLayout.Point(p.origin.x, p.origin.y),
            bounds,
            radius,
            margin,
            p.leftHand,
            obstacle = spellPanelRect,
            clearance = hit
        )
        if (!p.expanded) return p.copy(zones = zones, subZones = emptyList())
        val others = vm.folders.filter { it.id != vm.defaultFolder?.id }
        val anchor = zones.firstOrNull { it.id == PickupZones.FOLDER }?.center ?: return p.copy(zones = zones)
        val ids = others.take(4).map { PickupZones.SUB_PREFIX + it.id } +
            if (others.size > 4) listOf(PickupZones.ALL_FOLDERS) else emptyList()
        return p.copy(
            zones = zones,
            subZones = FanLayout.subZones(
                ids,
                FanLayout.Point(p.origin.x, p.origin.y),
                anchor,
                bounds,
                subRadius,
                margin
            )
        )
    }

    fun startPickup(origin: Offset) {
        val cardWord = word ?: return
        if (!interactive || pickup != null) return
        if (size.width <= 0 || usableHeight <= 0f) return
        if (useSystemKeyboard) keyboard?.hide()
        val left = FanLayout.pickHand(origin.x, size.width.toFloat(), lastLeft)
        lastLeft = left
        val token = java.util.UUID.randomUUID().toString()
        spellPanelRect = null
        val initial = Pickup(SessionCard(token, cardWord, true), origin, origin, left, emptyList())
        pickup = layoutPickup(initial, pickupBounds)
        vm.foldersOfWord(cardWord.id) { ids ->
            pickup = pickup?.let { if (it.card.uid == token) it.copy(inFolders = ids) else it }
        }
    }

    fun expandPickup(p: Pickup) {
        pickup = layoutPickup(p.copy(expanded = true), pickupBounds)
    }

    fun performPickup(p: Pickup, zoneId: String) {
        val cardWord = p.card.word
        when {
            zoneId == PickupZones.FOLDER -> vm.addToFolder(cardWord.id, cardWord.headword)
            zoneId == PickupZones.ALL_FOLDERS -> membership = true
            zoneId.startsWith(PickupZones.SUB_PREFIX) -> vm.addToFolder(
                cardWord.id,
                cardWord.headword,
                zoneId.removePrefix(PickupZones.SUB_PREFIX).toLong()
            )
            zoneId == PickupZones.SPEAK -> vm.speakWord(cardWord.headword)
            zoneId == PickupZones.DETAIL -> {
                vm.previewSpell()
                onOpenWord(cardWord.id)
            }
            zoneId == PickupZones.EDIT -> vm.openPersonalEditor(cardWord.id)
            zoneId == PickupZones.RESET -> reset = true
        }
    }

    fun endPickup() {
        val p = pickup ?: return
        pickup = null
        p.hitZone(hit)?.let { performPickup(p, it.id) }
    }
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
    LaunchedEffect(pickup?.card?.uid, pickup?.expanded, pickupBounds, spellPanelRect) {
        val current = pickup ?: return@LaunchedEffect
        pickup = layoutPickup(current, pickupBounds)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(CiyiBg).imePadding().onSizeChanged { size = it }
        .onGloballyPositioned { rootAt = it.positionInRoot() }) {
        val safeDrawingTop = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }
        val safeDrawingBottom = with(density) { WindowInsets.safeDrawing.getBottom(density).toDp() }
        val safeDrawingLeft = with(density) {
            WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current).toDp()
        }
        val safeDrawingRight = with(density) {
            WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current).toDp()
        }
        val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val remainingSafeBottom = (safeDrawingBottom - imeBottom).coerceAtLeast(0.dp)
        // TD-01：键盘固定底部槽位；底部预算 = 键盘本体高 + 安全区（无键盘时为安全区）。
        val bottomReserved = if (showKeypad) keypadHeight + remainingSafeBottom else remainingSafeBottom
        val pickupTop = maxOf(currentTop, with(density) { safeDrawingTop.toPx() })
        val pickupBottom = size.height - with(density) { bottomReserved.toPx() }
        val pickupLeft = with(density) { safeDrawingLeft.toPx() }
        val pickupRight = size.width - with(density) { safeDrawingRight.toPx() }
        SideEffect {
            if (pickupRight > pickupLeft && pickupBottom > pickupTop) {
                pickupBounds = FanLayout.Bounds(pickupLeft, pickupTop, pickupRight, pickupBottom)
            }
        }
        val contentMinHeight = (
            maxHeight - safeDrawingTop - headerHeight - bottomReserved
        ).coerceAtLeast(0.dp)
        // 系统栏与刘海安全区必须留在滚动视口外，顶栏和内容滚走后都不能穿入。
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(spellScrollState)) {
            // 与刷卡页共用同一条顶栏：槽位、高度、进度轨完全一致；「选项」已搬进抽屉「拼写」段。
            val spellTotal = state?.words?.size ?: 0
            AppTopBar(
                bankLabel = vm.currentBank?.name ?: "词库",
                progress = TopBarInfo.spellFraction(vm.spellIndex, spellTotal, state?.summary == true),
                detailLines = TopBarInfo.spellLines(
                    index = vm.spellIndex,
                    totalWords = spellTotal,
                    blockCorrect = state?.blockCorrect ?: 0,
                    blockWords = state?.blockWords?.size ?: 0,
                    spellingCountsTowardGoal = vm.settings.activityGoal.enabled && vm.settings.activityGoal.includeSpelling,
                ),
                showDetail = showProgressDetail,
                onShowDetailChange = onProgressDetailChange,
                vm = vm,
                modifier = Modifier.onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                onOpenDrawer = onOpenDrawer,
                onImport = onImport,
                onOpenSearch = onOpenSearch,
                onOpenStats = onOpenStats,
                actionsEnabled = pickup == null,
                applyStatusBarPadding = false,
            )
            when {
                vm.loading || vm.spellLoading -> Box(
                    Modifier.heightIn(min = contentMinHeight).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("正在准备拼写", color = CiyiMuted)
                }
                vm.spellSaveFailed -> Column(Modifier.heightIn(min = contentMinHeight).fillMaxWidth().padding(28.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("拼写暂时不可用", color = CiyiWarn, fontSize = 22.sp)
                    Text("载入或保存未完成，练习已暂停。", color = CiyiMuted, fontSize = 14.sp)
                    vm.message?.let { Text(it, color = CiyiMuted, fontSize = 12.sp) }
                    TextButton(onClick = { vm.startSpell(restore = true) }) { Text("重新载入已保存的位置", color = CiyiAccent) }
                }
                state == null || vm.spellQueue.isEmpty() -> Column(
                    Modifier.heightIn(min = contentMinHeight).fillMaxWidth().padding(CiyiTokens.Spacing.xxl),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有可练习的词", color = CiyiInk, fontSize = 24.sp)
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                    Text("先刷几张卡片，或从卡片夹开始专项拼写。", color = CiyiInkSoft, fontSize = 14.sp)
                    TextButton(onClick = { vm.selectSpellingMode(false) }) { Text("去刷卡", color = CiyiAccent) }
                    TextButton(onClick = { vm.startFolderSpell(null) }) { Text("重新载入当前词库", color = CiyiMuted) }
                }
                state.summary -> {
                    var drag by remember { mutableFloatStateOf(0f) }
                    Column(
                        Modifier
                            .heightIn(min = contentMinHeight)
                            .fillMaxWidth()
                            .padding(28.dp)
                            .pointerInput(state.key, state.index) {
                                var drag = 0f
                                var delegated = false
                                detectVerticalDragGestures(
                                    onDragStart = { drag = 0f; delegated = false },
                                    onDragEnd = {
                                        if (!delegated && drag < -with(density) { 80.dp.toPx() }) {
                                            vm.continueSpelling()
                                        }
                                    },
                                    onVerticalDrag = { change, amount ->
                                        if (!delegated && drag + amount < 0f && !canScrollForward) {
                                            change.consume()
                                            drag += amount
                                        } else {
                                            delegated = true
                                        }
                                    }
                                )
                            },
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("这一小组，收好了", color = CiyiInkSoft, fontSize = 14.sp)
                        Spacer(Modifier.height(CiyiTokens.Spacing.lg))
                        Text("${state.blockCorrect} / ${state.blockWords.size}", color = CiyiInk, fontSize = 48.sp)
                        Text("首次拼对 · 重拼不会覆盖第一次的结果", color = CiyiInkSoft, fontSize = 12.sp)
                        Spacer(Modifier.height(CiyiTokens.Spacing.xl))
                        TextButton(onClick = vm::continueSpelling) { Text("继续下一组", color = CiyiAccent) }
                        if (state.blockCorrect < state.blockWords.size) {
                            TextButton(onClick = { vm.startSpell(onlyErrors = true) }) { Text("只练错词", color = CiyiInk) }
                            TextButton(onClick = vm::saveSpellingErrors) { Text("错词放入默认卡片夹", color = CiyiInk) }
                        }
                        Text("滚到底部后上滑也可以继续", color = CiyiMuted, fontSize = 12.sp)
                        vm.message?.let { Text(it, color = CiyiAccent, fontSize = 12.sp) }
                    }
                }
                word != null -> Column(
                    Modifier
                        .heightIn(min = contentMinHeight)
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp, vertical = CiyiTokens.Spacing.xl)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (vm.spellFolderId >= 0) "卡片夹专项" else vm.currentBank?.name.orEmpty(), color = CiyiMuted, fontSize = 12.sp)
                        Text("${state.index % 10 + 1} / ${minOf(10, state.words.size - state.index / 10 * 10)}", color = CiyiMuted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(CiyiTokens.Spacing.xl))
                    Column(Modifier.fillMaxWidth()
                        .onSizeChanged { cardSize = it }
                        .onGloballyPositioned { cardAt = it.positionInRoot() - rootAt }
                        .pointerInput(word.id, active) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { at -> if (active) startPickup(cardAt + at) },
                                onDrag = { change, amount ->
                                    change.consume()
                                    pickup = pickup?.let { it.copy(pos = it.pos + amount) }
                                },
                                onDragCancel = { pickup = null },
                                onDragEnd = { endPickup() }
                            )
                        }
                        .semantics {
                            contentDescription = "拼写释义 ${word.displayMeaning}，长按拿起卡片"
                            if (interactive) {
                                onLongClick(label = "打开卡片操作") {
                                    if (cardSize.width > 0 && cardSize.height > 0) {
                                        startPickup(cardAt + Offset(cardSize.width / 2f, cardSize.height / 2f))
                                        true
                                    } else {
                                        false
                                    }
                                }
                            } else {
                                disabled()
                            }
                        }
                        .focusable()
                        .graphicsLayer { scaleX = scale; scaleY = scale }) {
                        if (word.pos.isNotBlank()) Text(word.pos, color = CiyiAccent, fontSize = 14.sp)
                        Spacer(Modifier.height(CiyiTokens.Spacing.sm))
                        if (word.displayMeaning.isNotBlank()) {
                            Text(word.displayMeaning, color = CiyiInk, fontSize = 28.sp, lineHeight = 39.sp, fontWeight = FontWeight.Medium)
                        } else {
                            Text("暂无显示释义 · 可用发音练习", color = CiyiMuted, fontSize = 14.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (word.phonetic.isNotBlank()) Text(word.phonetic, color = CiyiInkSoft, fontSize = 14.sp)
                            TextButton(onClick = { vm.speakWord(word.headword) }, enabled = interactive) { Text("发音", color = CiyiAccent) }
                        }
                    }
                    Spacer(Modifier.height(CiyiTokens.Spacing.xxl))
                    BasicTextField(value = vm.spellInput, onValueChange = { if (interactive) vm.updateSpellInput(it) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "输入单词，键盘完成键检查拼写" },
                        readOnly = !interactive || vm.spellSaving || vm.spellCorrect,
                        singleLine = true, textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                        cursorBrush = SolidColor(Color.Transparent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (interactive) vm.submitSpell() }),
                        decorationBox = { input ->
                            Box {
                                Box(Modifier.size(1.dp)) { input() }
                                val target = remember(word.headword) { SpellCheck.normalize(word.headword) }
                                val typed = remember(vm.spellInput) { SpellCheck.normalize(vm.spellInput) }
                                val length = remember(target, typed, vm.settings.spellShowLength, vm.spellChecked) {
                                    SpellCells.slots(target.length, typed.length,
                                        vm.settings.spellShowLength, vm.spellChecked)
                                }
                                val perRow = remember(size.width, density.fontScale) {
                                    SpellCells.perRow(
                                        with(density) { (size.width - 52.dp.toPx()).coerceAtLeast(1f).toDp().value })
                                }
                                val cellWidth = CiyiTokens.Size.spellCellWidth * density.fontScale.coerceAtLeast(1f)
                                val cellHeight = remember(density.fontScale, vm.settings.spellShowFirst) {
                                    val textHeight = with(density) { (22.sp * 1.2f).toDp() }
                                    val hintHeight = if (vm.settings.spellShowFirst) {
                                        with(density) { (8.sp * 1.2f).toDp() } + 2.dp
                                    } else 0.dp
                                    maxOf(CiyiTokens.Size.spellCellHeight, textHeight + hintHeight + CiyiTokens.Spacing.xs)
                                }
                                val rows = remember(length, perRow) { SpellCells.plan(length, perRow) }
                                var index = 0
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clickable(enabled = useSystemKeyboard && interactive) {
                                            focus.requestFocus()
                                            keyboard?.show()
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
                                ) {
                                    rows.forEachIndexed { rowIndex, rowSize ->
                                        val cells = (0 until rowSize).map { index++ }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            cells.forEach { i ->
                                                val ch = typed.getOrNull(i)
                                                val hinted = ch == null && i == 0 && vm.settings.spellShowFirst
                                                val shown = ch?.toString() ?: if (hinted) target.take(1) else ""
                                                val correct = vm.spellChecked && ch != null && ch == target.getOrNull(i)
                                                val incorrect = vm.spellChecked && !correct
                                                val tint = when {
                                                    correct -> CiyiAccent
                                                    incorrect -> CiyiWarn
                                                    else -> CiyiInk
                                                }
                                                val marker = when {
                                                    correct -> "✓"
                                                    incorrect -> "×"
                                                    else -> ""
                                                }
                                                val valueLabel = when {
                                                    ch == null -> "未填"
                                                    ch == ' ' -> "空格"
                                                    else -> "字符 $ch"
                                                }
                                                val statusLabel = when {
                                                    hinted -> "提示"
                                                    correct -> "正确"
                                                    incorrect -> "错误"
                                                    else -> "未检查"
                                                }
                                                Box(
                                                    Modifier
                                                        .size(cellWidth, cellHeight)
                                                        .clip(RoundedCornerShape(CiyiTokens.Radius.small))
                                                        .background(CiyiSurface)
                                                        .border(
                                                            1.dp,
                                                            if (vm.spellChecked) tint else CiyiHairline,
                                                            RoundedCornerShape(CiyiTokens.Radius.small)
                                                        )
                                                        .clearAndSetSemantics {
                                                            contentDescription = "第 ${i + 1} 格，$statusLabel，$valueLabel"
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(if (shown == " ") "·" else shown, color = tint,
                                                        fontSize = 22.sp, fontFamily = FontFamily.Monospace)
                                                    if (marker.isNotEmpty()) {
                                                        Text(marker, color = tint, fontSize = 9.sp,
                                                            modifier = Modifier.align(Alignment.TopEnd).padding(2.dp))
                                                    }
                                                    if (hinted) {
                                                        Text("提示", color = CiyiMuted, fontSize = 7.sp,
                                                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
                                                    }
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
                    Spacer(Modifier.height(CiyiTokens.Spacing.lg))
                    if (vm.spellChecked) {
                        Text(if (vm.spellCorrect) "拼对了" else "正确拼写  ${word.headword}",
                            color = if (vm.spellCorrect) CiyiAccent else CiyiWarn, fontSize = 17.sp)
                        if (!vm.spellCorrect) Text(if (vm.settings.spellRequireRetry) "再拼一遍，拼对后继续" else "可以继续下一词",
                            color = CiyiMuted, fontSize = 12.sp)
                        if (!vm.spellCorrect && vm.settings.spellRequireRetry) TextButton(
                            onClick = { vm.updateSpellInput("") },
                            enabled = interactive && !vm.spellSaving
                        ) {
                            Text("重新拼写", color = CiyiAccent)
                        }
                        if (!vm.settings.spellAutoAdvance || (!vm.spellCorrect && !vm.settings.spellRequireRetry))
                            TextButton(
                                onClick = vm::nextSpell,
                                enabled = interactive && !vm.spellSaving && (vm.spellCorrect || !vm.settings.spellRequireRetry)
                            ) {
                                Text("下一词", color = CiyiAccent)
                            }
                    } else {
                        if (state.revealed) Text("已查看过答案 · 本次检查不计为首次拼对", color = CiyiMuted, fontSize = 12.sp)
                        TextButton(onClick = vm::revealSpell, enabled = interactive && !vm.spellSaving) { Text("看答案", color = CiyiMuted) }
                    }
                    Text(if (useSystemKeyboard) "按键盘完成键检查 · 长按释义拿起卡片" else "长按释义拿起卡片",
                        color = CiyiInkSoft, fontSize = 11.sp)
                    if (vm.spellFolderId >= 0) TextButton(onClick = { vm.startFolderSpell(null) }, enabled = interactive) { Text("回到词库拼写", color = CiyiMuted) }
                    vm.message?.let { Text(it, color = CiyiAccent, fontSize = 12.sp) }
                }
            }
            if (showKeypad) {
                // TD-01：键盘移出滚动列后成为固定底部槽位；内容列末尾留出键盘 + 安全区高度，末行可完整滚到键盘上方。
                Spacer(Modifier.height(keypadHeight + remainingSafeBottom))
            }
        }
        if (showKeypad) {
            val targetLength = SpellCheck.normalize(word?.headword.orEmpty()).length
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                SpellKeypad(
                    modifier = Modifier.fillMaxWidth().onSizeChanged { keypadHeight = with(density) { it.height.toDp() } },
                    letterEnabled = interactive && !vm.spellSaving,
                    actionLabel = when {
                        !vm.spellChecked -> "检查"
                        vm.spellCorrect -> "下一词"
                        vm.settings.spellRequireRetry -> "重新拼写"
                        else -> "下一词"
                    },
                    actionEnabled = interactive && !vm.spellSaving && (vm.spellChecked || vm.spellInput.isNotBlank()),
                    onLetter = { key ->
                        vm.updateSpellInput(SpellKeyboard.append(vm.spellInput, key,
                            SpellKeyboard.cap(vm.settings.spellShowLength, targetLength)))
                    },
                    onSpace = {
                        vm.updateSpellInput(SpellKeyboard.append(vm.spellInput, " ",
                            SpellKeyboard.cap(vm.settings.spellShowLength, targetLength)))
                    },
                    onBackspace = { vm.updateSpellInput(SpellKeyboard.backspace(vm.spellInput)) },
                    onAction = { if (interactive) vm.submitSpell() }
                )
            }
        }
        pickup?.let { p ->
            PickupOverlay(
                pickup = p,
                folders = vm.folders,
                defaultFolderId = vm.defaultFolder?.id,
                hitRadius = hitRadius,
                viewport = pickupBounds,
                onExpand = { expandPickup(p) },
                onSelect = { zoneId ->
                    pickup = null
                    performPickup(p, zoneId)
                },
                onPanelRect = { rect -> if (spellPanelRect != rect) spellPanelRect = rect },
                onCancel = { pickup = null },
                concealHeadword = !vm.spellChecked
            )
        }
    }
    if (membership && word != null) FolderMembershipDialog(vm, word.id, "当前单词") { membership = false }
    if (reset && word != null) AlertDialog(onDismissRequest = { reset = false }, title = { Text("重置长期学习进度？") },
        text = { Text("拼写记录保留；该词会重新作为新词进入刷卡队列。") },
        confirmButton = { TextButton(onClick = { reset = false; vm.resetWord(word.id, word.headword) }) { Text("重置") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("取消") } })
}

private val KEYPAD_MAX_WIDTH = 600.dp
private const val KEYPAD_ROW1_KEYS = 10
private const val KEYPAD_BACKSPACE_FACTOR = 1.5f

/**
 * 应用内拼写键盘（R1-UI-06）：固定标准 QWERTY 三行 10/9/7，不再按屏宽 chunk、不再横向滚动；
 * 键宽按屏宽自适应（宽屏/平板限宽约 600dp 居中），行高 ≥48dp；退格在第 3 行右侧，
 * 底行保留连字符 / 空格 / 检查（只有字母与标点，不带候选，避免系统输入法提示答案）。
 */
@Composable
private fun SpellKeypad(
    modifier: Modifier = Modifier,
    letterEnabled: Boolean,
    actionLabel: String,
    actionEnabled: Boolean,
    onLetter: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onAction: () -> Unit
) {
    val keyGap = CiyiTokens.Spacing.xs
    val horizontalPadding = CiyiTokens.Spacing.sm
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(CiyiBg)
            .border(
                CiyiTokens.Size.hairline,
                CiyiHairline,
                RoundedCornerShape(topStart = CiyiTokens.Radius.large, topEnd = CiyiTokens.Radius.large)
            )
            .padding(horizontal = horizontalPadding, vertical = CiyiTokens.Spacing.md)
    ) {
        val keyboardWidth = minOf(maxWidth, KEYPAD_MAX_WIDTH)
        val keyWidth = ((keyboardWidth - keyGap * (KEYPAD_ROW1_KEYS - 1)) / KEYPAD_ROW1_KEYS.toFloat())
            .coerceAtLeast(1.dp)
        val backspaceWidth = (keyWidth * KEYPAD_BACKSPACE_FACTOR).coerceAtLeast(CiyiTokens.Size.touchTarget)
        Column(
            Modifier.width(keyboardWidth).align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            val letterRows = SpellKeyboard.ROWS
            letterRows.dropLast(1).forEach { row ->
                Row(
                    Modifier.width(keyboardWidth),
                    horizontalArrangement = Arrangement.spacedBy(keyGap, Alignment.CenterHorizontally)
                ) {
                    row.forEach { key ->
                        SpellKey(label = key, enabled = letterEnabled, fontSize = 18.sp,
                            modifier = Modifier.width(keyWidth).semantics { contentDescription = "字母 $key" },
                            onClick = { onLetter(key) })
                    }
                }
            }
            Row(
                Modifier.width(keyboardWidth),
                horizontalArrangement = Arrangement.spacedBy(keyGap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                letterRows.last().forEach { key ->
                    SpellKey(label = key, enabled = letterEnabled, fontSize = 18.sp,
                        modifier = Modifier.width(keyWidth).semantics { contentDescription = "字母 $key" },
                        onClick = { onLetter(key) })
                }
                SpellKey(label = "删除", enabled = letterEnabled, fontSize = 14.sp,
                    modifier = Modifier.width(backspaceWidth).semantics { contentDescription = "删除一个字母" },
                    onClick = onBackspace)
            }
            Row(
                Modifier.width(keyboardWidth),
                horizontalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                SpellKey(label = "-", enabled = letterEnabled, fontSize = 18.sp,
                    modifier = Modifier.weight(1.6f).widthIn(min = CiyiTokens.Size.touchTarget)
                        .semantics { contentDescription = "输入连字符" },
                    onClick = { onLetter("-") })
                SpellKey(label = "空格", enabled = letterEnabled, fontSize = 14.sp,
                    modifier = Modifier.weight(4.2f).widthIn(min = CiyiTokens.Size.touchTarget)
                        .semantics { contentDescription = "输入空格" },
                    onClick = onSpace)
                SpellKey(label = actionLabel, enabled = actionEnabled, fontSize = 15.sp, emphasized = true,
                    modifier = Modifier.weight(2.7f).widthIn(min = CiyiTokens.Size.touchTarget)
                        .semantics { contentDescription = actionLabel },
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
    val shape = RoundedCornerShape(CiyiTokens.Radius.small)
    val source = remember { MutableInteractionSource() }
    val pressed = source.collectIsPressedAsState().value
    Box(
        modifier
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(shape)
            .graphicsLayer {
                scaleX = if (pressed && enabled) 0.95f else 1f
                scaleY = if (pressed && enabled) 0.95f else 1f
                alpha = if (enabled) 1f else CiyiTokens.Alpha.disabled
            }
            .background(
                if (pressed && enabled) CiyiHairline.copy(alpha = CiyiTokens.Alpha.pressed)
                else if (emphasized) CiyiAccentSoft else CiyiSurface
            )
            .border(
                1.dp,
                if (emphasized) CiyiAccent.copy(alpha = CiyiTokens.Alpha.choiceBorder) else CiyiHairline,
                shape
            )
            .clickable(enabled = enabled, interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = CiyiInk,
            fontSize = fontSize,
            fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}
