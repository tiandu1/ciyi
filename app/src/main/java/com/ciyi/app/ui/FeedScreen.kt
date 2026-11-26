package com.ciyi.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.CardFlow
import com.ciyi.app.core.CardGestures
import com.ciyi.app.core.FanLayout
import com.ciyi.app.core.MeaningLayout
import com.ciyi.app.core.Sm2
import com.ciyi.app.core.StudyTime
import com.ciyi.app.core.TopBarInfo
import com.ciyi.app.data.SessionCard
import com.ciyi.app.data.Settings
import com.ciyi.app.data.Word
import com.ciyi.app.data.TtsSpeaker
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun FeedScreen(
    vm: MainViewModel,
    active: Boolean,
    showProgressDetail: Boolean,
    onProgressDetailChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onImport: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenWord: (Long) -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        when {
            vm.loading -> LoadingScreen(vm.seedProgress)
            vm.feedLoading -> LoadingScreen(1f, "正在载入词库")
            vm.cards.isEmpty() -> {
                EmptyFeed(vm, onOpenDrawer)
                AppTopBar(
                    bankLabel = vm.currentBank?.name ?: "词库",
                    progress = 0f,
                    detailLines = listOf("这个词库还没有开始学 · 已学 ${vm.stats.learned} / ${vm.currentBank?.total ?: 0} 词"),
                    showDetail = showProgressDetail,
                    onShowDetailChange = onProgressDetailChange,
                    vm = vm,
                    onOpenDrawer = onOpenDrawer,
                    onImport = onImport,
                    onOpenSearch = onOpenSearch,
                    onOpenStats = onOpenStats
                )
            }
            else -> FeedPager(
                vm = vm,
                active = active && !vm.studyFailed,
                showProgressDetail = showProgressDetail,
                onProgressDetailChange = onProgressDetailChange,
                onOpenDrawer = onOpenDrawer,
                onImport = onImport,
                onOpenSearch = onOpenSearch,
                onOpenStats = onOpenStats,
                onOpenWord = onOpenWord
            )
        }
        if (vm.studyFailed && !vm.feedLoading) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(CiyiBg)
                .navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("保存或载入未完成，学习已暂停", color = CiyiWarn, fontSize = 14.sp)
                TextButton(onClick = vm::retryStudy) { Text("重新载入已保存的位置", color = CiyiAccent) }
            }
        }
    }
}

@Composable
private fun FeedPager(
    vm: MainViewModel,
    active: Boolean,
    showProgressDetail: Boolean,
    onProgressDetailChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onImport: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenWord: (Long) -> Unit
) {
    key(vm.generation) {
        var boxSize by remember { mutableStateOf(IntSize.Zero) }
        Box(Modifier.fillMaxSize().onSizeChanged { boxSize = it }) {
        val pagerState = rememberPagerState(initialPage = vm.currentPage, pageCount = { CardFlow.pageCount(vm.cards.size) })
        val density = LocalDensity.current
        var headerHeight by remember { mutableStateOf(0.dp) }
        val haptic = LocalHapticFeedback.current
        val statusTop = WindowInsets.statusBars.getTop(density)
        var pickup by remember { mutableStateOf<Pickup?>(null) }
        var lastHand by rememberSaveable { mutableStateOf(0) }
        var resetTarget by remember { mutableStateOf<SessionCard?>(null) }
        var folderTarget by remember { mutableStateOf<SessionCard?>(null) }
        val timingActive = StudyTime.feedTimingActive(
            active = active,
            currentPage = vm.currentPage,
            cardCount = vm.cards.size,
            pickup = pickup != null,
            resetTarget = resetTarget != null,
            folderTarget = folderTarget != null
        )
        LaunchedEffect(timingActive) { vm.setFeedActive(timingActive) }
        DisposableEffect(Unit) { onDispose { vm.setFeedActive(false) } }
        val hitRadius = 28.dp
        val hitPx = with(density) { hitRadius.toPx() }
        val fanPx = with(density) { 118.dp.toPx() }
        val subPx = with(density) { 198.dp.toPx() }
        val marginPx = with(density) { 44.dp.toPx() }
        val topInsetPx = statusTop + with(density) { 62.dp.toPx() }

        fun startPickup(card: SessionCard, at: Offset) {
            val w = boxSize.width.toFloat()
            val h = boxSize.height.toFloat()
            if (w <= 0f || h <= 0f) return
            val leftHand = FanLayout.pickHand(at.x, w, if (lastHand == 0) null else lastHand == 1)
            lastHand = if (leftHand) 1 else 2
            val origin = FanLayout.Point(at.x, at.y)
            val zones = FanLayout.mainZones(PickupZones.MAIN, origin, w, h, topInsetPx, fanPx, marginPx, leftHand)
            pickup = Pickup(card, at, at, leftHand, zones)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.foldersOfWord(card.word.id) { ids ->
                pickup = pickup?.let { if (it.card.uid == card.uid) it.copy(inFolders = ids) else it }
            }
        }

        fun expandPickup() {
            val p = pickup ?: return
            val anchor = p.zones.firstOrNull { it.id == PickupZones.FOLDER }?.center ?: return
            val defaultId = vm.defaultFolder?.id
            val others = vm.folders.filter { it.id != defaultId }
            if (others.isEmpty()) return
            val ids = others.take(4).map { PickupZones.SUB_PREFIX + it.id } +
                if (others.size > 4) listOf(PickupZones.ALL_FOLDERS) else emptyList()
            val subs = FanLayout.subZones(
                ids,
                FanLayout.Point(p.origin.x, p.origin.y), anchor,
                boxSize.width.toFloat(), boxSize.height.toFloat(), topInsetPx, subPx, marginPx
            )
            pickup = p.copy(expanded = true, subZones = subs)
        }

        fun endPickup() {
            val p = pickup ?: return
            pickup = null
            val zone = p.hitZone(hitPx) ?: return
            val word = p.card.word
            when {
                zone.id.startsWith(PickupZones.SUB_PREFIX) -> {
                    val fid = zone.id.removePrefix(PickupZones.SUB_PREFIX).toLongOrNull() ?: return
                    vm.addToFolder(word.id, word.headword, fid)
                }
                zone.id == PickupZones.FOLDER -> vm.addToFolder(word.id, word.headword)
                zone.id == PickupZones.ALL_FOLDERS -> folderTarget = p.card
                zone.id == PickupZones.DETAIL -> onOpenWord(word.id)
                zone.id == PickupZones.EDIT -> vm.openPersonalEditor(word.id)
                zone.id == PickupZones.SPEAK -> vm.speakWord(word.headword)
                zone.id == PickupZones.RESET -> resetTarget = p.card
            }
        }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { page ->
                vm.onPageChanged(page)
                if (page >= vm.cards.size - 4) vm.loadMore()
            }
        }

        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            pageSpacing = 0.dp,
            userScrollEnabled = active && pickup == null && !vm.savingStudy && !vm.studyFailed,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(1)
            ),
            key = { index -> vm.cards.getOrNull(index)?.uid ?: index }
        ) { page ->
            val card = vm.cards.getOrNull(page)
            if (card == null) {
                Column(Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(if (vm.loadMoreInFlight) "正在载入下一组" else "这一轮已完成", color = CiyiInk, fontSize = 24.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("下滑可以回看，回看不会重复记分", color = CiyiMuted, fontSize = 13.sp)
                    if (vm.folderSession != null) {
                        TextButton(onClick = vm::exitFolderSession) { Text("返回日常刷词", color = CiyiAccent) }
                    } else if (vm.reviewOnly) {
                        TextButton(onClick = vm::exitReviewOnly) { Text("返回日常刷词", color = CiyiAccent) }
                    }
                }
                return@VerticalPager
            }
            WordPage(
                card = card,
                draft = vm.draftOf(card),
                settings = vm.settings,
                ttsStatus = vm.tts.status,
                speaking = vm.tts.speaking,
                onSpeak = { vm.speakWord(card.word.headword) },
                onFlip = { back -> vm.setFace(card, back) },
                onOpenDrawer = onOpenDrawer,
                onStage = { grade -> vm.stageGrade(card, grade) },
                onPickupStart = { at -> startPickup(card, at) },
                onPickupMove = { at -> pickup = pickup?.copy(pos = at) },
                onPickupEnd = { endPickup() },
                onPickupCancel = { pickup = null },
                pickedUp = pickup?.card?.uid == card.uid,
                // 有续读会话时首屏不是第一张卡，所以条件不能绑「第一张」：首次提交之前显示，提交后永不再现。
                showGestureLegend = vm.gestureHint,
                headerHeight = headerHeight
            )
        }

        val goal = vm.dailyProgress
        val bank = vm.currentBank
        AppTopBar(
            bankLabel = when {
                vm.folderSession != null -> "卡片夹 · ${vm.folderSession!!.name}"
                vm.reviewOnly -> "复习 · " + (bank?.name ?: "词库")
                else -> bank?.name ?: "词库"
            },
            progress = TopBarInfo.feedFraction(vm.stats.learned, bank?.total ?: 0),
            detailLines = TopBarInfo.feedLines(
                bank?.name ?: "词库", vm.stats.learned, bank?.total ?: 0, vm.stats.due, goal
            ),
            showDetail = showProgressDetail,
            onShowDetailChange = onProgressDetailChange,
            vm = vm,
            modifier = Modifier.align(Alignment.TopCenter)
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
            onOpenDrawer = onOpenDrawer,
            onImport = onImport,
            onOpenSearch = onOpenSearch,
            onOpenStats = onOpenStats
        )

        val current = vm.cards.getOrNull(pagerState.currentPage)
        // 底部不再放常驻提示与提交反馈（用户裁定）：只保留全局 message 通道（改判、补签、撤销结果、失败原因）。
        BottomBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            message = vm.message
        )

        pickup?.let { p ->
            PickupOverlay(
                pickup = p,
                folders = vm.folders,
                defaultFolderId = vm.defaultFolder?.id,
                hitRadius = hitRadius,
                onExpand = { expandPickup() }
            )
        }

        folderTarget?.let { card ->
            FolderMembershipDialog(vm, card.word.id, card.word.headword) { folderTarget = null }
        }

        resetTarget?.let { card ->
            AlertDialog(
                onDismissRequest = { resetTarget = null },
                containerColor = CiyiBg,
                shape = RoundedCornerShape(20.dp),
                title = { Text("重置「${card.word.headword}」？", fontSize = 17.sp, fontWeight = FontWeight.Medium) },
                text = {
                    Text(
                        "将清除该词的复习进度，重新作为新词学习。复习历史会保留在复习记录中。",
                        fontSize = 13.sp, lineHeight = 20.sp, color = CiyiInkSoft
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.resetWord(card.word.id, card.word.headword)
                        resetTarget = null
                    }) { Text("重置", color = CiyiWarn, fontSize = 14.sp) }
                },
                dismissButton = {
                    TextButton(onClick = { resetTarget = null }) { Text("取消", color = CiyiInkSoft, fontSize = 14.sp) }
                }
            )
        }

        val undo = vm.undoEvent
        var undoVisible by remember { mutableStateOf(false) }
        LaunchedEffect(undo?.seq) {
            if (undo == null) {
                undoVisible = false
            } else {
                undoVisible = true
                delay(5000)
                undoVisible = false
                vm.dismissUndo()
            }
        }
        if (undoVisible && undo != null) {
            UndoBar(
                text = "「${undo.headword}」${MainViewModel.gradeLabel(undo.grade)}",
                onUndo = { vm.undoLastMark() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, bottom = 74.dp)
            )
        }

        LaunchedEffect(vm.message) {
            if (vm.message != null) {
                delay(2000)
                vm.clearMessage()
            }
        }
        }
    }
}

@Composable
private fun BottomBar(
    modifier: Modifier = Modifier,
    message: String?
) {
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, CiyiBg.copy(alpha = 0.94f), CiyiBg)
                )
            )
            .padding(top = 30.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.heightIn(min = 18.dp), contentAlignment = Alignment.Center) {
            val caption = message
            if (caption != null) {
                Text(
                    text = caption,
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.6.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    // 底部只剩 message 通道，配色固定用强调色（原来还要区分提示与消息）。
                    color = CiyiAccent
                )
            }
        }
    }
}

@Composable
private fun GradeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(if (selected) CiyiAccent.copy(alpha = 0.16f) else Color.Transparent)
            .border(
                0.8.dp,
                if (selected) CiyiAccent.copy(alpha = 0.7f) else CiyiHairline,
                RoundedCornerShape(100.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = if (selected) CiyiAccent else CiyiInkSoft,
            letterSpacing = 1.sp
        )
    }
}

private val GRADES = listOf(
    Sm2.GRADE_AGAIN to "生词",
    Sm2.GRADE_HARD to "模糊",
    Sm2.GRADE_GOOD to "熟词"
)

/**
 * 一张拟物卡片：正面是单词，背面是释义。
 * 轻点正面 → 出现“模糊 / 生词”；点选后暂存并翻到背面。左右滑 → 只翻面。上滑由外层 Pager 处理 = 提交。
 */
@Composable
private fun WordPage(
    card: SessionCard,
    draft: CardFlow.Draft,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    onFlip: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onStage: (Int) -> Unit,
    onPickupStart: (Offset) -> Unit,
    onPickupMove: (Offset) -> Unit,
    onPickupEnd: () -> Unit,
    onPickupCancel: () -> Unit,
    pickedUp: Boolean,
    showGestureLegend: Boolean,
    headerHeight: Dp
) {
    val word = card.word
    var chooserOpen by rememberSaveable(card.uid) { mutableStateOf(false) }
    var pickupEndedAt by remember { mutableStateOf(0L) }
    // 翻转用「累计半圈」而不是 0/180 来回：手势往哪边划，卡片就往哪边转。
    // 以前 animateFloatAsState 只在 0↔180 之间走同一条路径，左滑看起来像在往右翻（用户报「极其影响手感」）。
    var halfTurns by rememberSaveable(card.uid) { mutableIntStateOf(if (draft.back) 1 else 0) }
    val rotation by animateFloatAsState(
        targetValue = halfTurns * 180f,
        animationSpec = tween(320),
        label = "flip"
    )
    val showingBack = CardGestures.showsBack(kotlin.math.round(rotation / 180f).toInt())
    val density = LocalDensity.current
    val isBack by rememberUpdatedState(draft.back)
    val flip by rememberUpdatedState(onFlip)
    val openDrawer by rememberUpdatedState(onOpenDrawer)
    val pickStart by rememberUpdatedState(onPickupStart)
    val pickMove by rememberUpdatedState(onPickupMove)
    val pickEnd by rememberUpdatedState(onPickupEnd)
    // 非手势的翻面（轻点选档位后翻到背面）也要转起来：奇偶对不上就往前补半圈。
    LaunchedEffect(draft.back) { halfTurns = CardGestures.realign(halfTurns, draft.back) }
    val pickCancel by rememberUpdatedState(onPickupCancel)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(card.uid) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (abs(total) > 56.dp.toPx()) {
                            chooserOpen = false
                            // 左滑＝顺方向翻到另一面；右滑在背面是退回正面、在正面是打开抽屉（退一层）。
                            when (val action = CardGestures.swipe(total, isBack)) {
                                CardGestures.Action.FLIP_FORWARD, CardGestures.Action.FLIP_BACK -> {
                                    // 两种翻面都是「换到另一面」，区别只在转的方向跟不跟手。
                                    halfTurns = CardGestures.turnsAfter(halfTurns, action)
                                    flip(!isBack)
                                }
                                CardGestures.Action.OPEN_DRAWER -> openDrawer()
                                CardGestures.Action.NONE -> Unit
                            }
                        }
                    },
                    onDragCancel = { total = 0f }
                ) { change, dx ->
                    total += dx
                    change.consume()
                }
            }
            // Main-pass dispatch runs inside out: a lifted card must consume movement before the flip detector.
            .pointerInput(card.uid) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pickStart(it) },
                    onDragEnd = {
                        pickupEndedAt = System.currentTimeMillis()
                        pickEnd()
                    },
                    onDragCancel = {
                        pickupEndedAt = System.currentTimeMillis()
                        pickCancel()
                    }
                ) { change, _ ->
                    change.consume()
                    pickMove(change.position)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (System.currentTimeMillis() - pickupEndedAt < 400) return@clickable
                if (!draft.back) chooserOpen = !chooserOpen
            }
            .semantics {
                contentDescription = if (draft.back) "单词卡片背面 ${word.headword}"
                else "单词卡片 ${word.headword}，轻点选档位，左滑看释义，右滑打开抽屉"
            }
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density.density
            }
    ) {
        val landscape = maxWidth > maxHeight
        val faceModifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 30.dp)
            .padding(top = headerHeight + 16.dp, bottom = if (landscape) 72.dp else 0.dp)
            .graphicsLayer { if (showingBack) rotationY = 180f }
        if (!showingBack) {
            FrontFace(card, settings, ttsStatus, speaking, onSpeak, landscape, chooserOpen, faceModifier) { grade ->
                chooserOpen = false
                onStage(grade)
                onFlip(true)
            }
        } else {
            BackFace(card, draft, settings, ttsStatus, speaking, onSpeak, landscape, faceModifier, onStage, !pickedUp)
        }
        // 手势说明放在卡片层：续读会话可能恢复在背面，只挂在正面会让人以为功能没了。
        if (showGestureLegend) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp),
                contentAlignment = Alignment.Center
            ) { FaintHint("上滑提交 · 轻点选档位 · 左滑翻面 · 右滑开抽屉") }
        }
    }
}

/**
 * 只有内容真的高出盒子才变成滚动列：常开的 verticalScroll 会把「上滑提交」的手势吃掉（自测报告 32.5）。
 */
@Composable
private fun OverflowColumn(
    modifier: Modifier = Modifier,
    scrollEnabled: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    val state = rememberScrollState()
    var box by remember { mutableIntStateOf(0) }
    var inner by remember { mutableIntStateOf(0) }
    Column(
        modifier
            .onSizeChanged { box = it.height }
            .verticalScroll(state, enabled = scrollEnabled && inner > box),
        verticalArrangement = verticalArrangement
    ) {
        Column(Modifier.fillMaxWidth().onSizeChanged { inner = it.height }, content = content)
    }
}

@Composable
private fun FrontFace(
    card: SessionCard,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    landscape: Boolean,
    chooserOpen: Boolean,
    modifier: Modifier,
    onPick: (Int) -> Unit
) {
    val word = card.word
    val chooser: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = chooserOpen,
            enter = fadeIn(tween(160)) + expandVertically(tween(180)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
        ) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GradeChip("模糊", selected = false) { onPick(Sm2.GRADE_HARD) }
                    GradeChip("生词", selected = false) { onPick(Sm2.GRADE_AGAIN) }
                }
                Spacer(Modifier.height(12.dp))
                FaintHint("认识 · 直接上滑")
            }
        }
        // 常驻手势提示已撤掉；只在首次提交之前显示一次说明（提交后写本机偏好，永不再现）。
    }
    if (landscape) {
        // 横屏卡面在 2.08× 只有 531 px 高：单栏竖叠必然把词头切掉，而给词头加滚动列又会吃掉「上滑提交」
        // 的手势（自测报告 32.3 / 32.5），所以左右分栏、谁都不滚。
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(0.55f)) {
                if (card.review) {
                    ReviewPill(if (card.repeat) "重现" else "复习")
                    Spacer(Modifier.height(12.dp))
                }
                WordHeadword(word, settings, compact = true)
            }
            Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(0.45f)) {
                WordPhonetic(word, settings, ttsStatus, speaking, onSpeak, compact = true)
                Spacer(Modifier.height(22.dp))
                chooser()
            }
        }
    } else {
        Column(modifier) {
            Spacer(Modifier.weight(0.86f))
            Column(Modifier.fillMaxWidth()) {
                if (card.review) {
                    ReviewPill(if (card.repeat) "重现" else "复习")
                    Spacer(Modifier.height(16.dp))
                }
                WordTitle(word, settings, ttsStatus, speaking, onSpeak)
                Spacer(Modifier.height(30.dp))
                chooser()
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackFace(
    card: SessionCard,
    draft: CardFlow.Draft,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    landscape: Boolean,
    modifier: Modifier,
    onStage: (Int) -> Unit,
    scrollEnabled: Boolean
) {
    val word = card.word
    val pending = CardFlow.effectiveGrade(draft)
    val grades: @Composable () -> Unit = {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (landscape) Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
            else Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GRADES.forEach { (g, label) ->
                GradeChip(label, selected = g == pending) { onStage(g) }
            }
        }
    }
    val meaning: @Composable () -> Unit = {
        if (settings.showMeaning) MeaningBlock(word, settings) else FaintHint("释义显示已关闭 · 可在设置中开启")
        if (settings.showPersonalNote && word.personalNote.isNotBlank()) {
            Spacer(Modifier.height(22.dp))
            Text("个人笔记", fontSize = 11.sp, color = CiyiAccent)
            Spacer(Modifier.height(6.dp))
            Text(word.personalNote, fontSize = 14.sp, lineHeight = 22.sp, color = CiyiInkSoft)
        }
    }
    if (landscape) {
        Column(modifier) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                OverflowColumn(
                    Modifier.weight(0.42f).fillMaxHeight(),
                    scrollEnabled = scrollEnabled,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (card.review) {
                        ReviewPill(if (card.repeat) "重现" else "复习")
                        Spacer(Modifier.height(12.dp))
                    }
                    WordTitle(word, settings, ttsStatus, speaking, onSpeak, compact = true)
                }
                Spacer(Modifier.width(26.dp))
                OverflowColumn(
                    Modifier.weight(0.58f).fillMaxHeight(),
                    scrollEnabled = scrollEnabled,
                    verticalArrangement = Arrangement.Center
                ) { meaning() }
            }
            // 评分行不再进滚动列：它一被卷进去，横屏就只剩 19 px 的一条标签，且滚一滚就把上滑手势吃掉。
            Spacer(Modifier.height(14.dp))
            grades()
        }
    } else {
        Column(modifier) {
            // 竖屏背面改用与横屏同一套「内容真高出盒子才滚」的容器：常开的 verticalScroll
            // 会先吃掉竖向拖拽，导致背面「上滑提交」的行程明显比正面长（用户实测反馈）。
            OverflowColumn(
                Modifier.weight(1f).fillMaxWidth(),
                scrollEnabled = scrollEnabled,
                verticalArrangement = Arrangement.Center
            ) {
                if (card.review) {
                    ReviewPill(if (card.repeat) "重现" else "复习")
                    Spacer(Modifier.height(14.dp))
                }
                WordTitle(word, settings, ttsStatus, speaking, onSpeak, compact = true)
                Spacer(Modifier.height(24.dp))
                meaning()
            }
            Spacer(Modifier.height(18.dp))
            grades()
            // 底部原来给常驻提示与撤销条留的 92 dp 空档撤掉：两者都不在了，卡面可以多用这段高度。
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FaintHint(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(22.dp)
                .height(1.dp)
                .background(CiyiMuted.copy(alpha = 0.45f))
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            fontSize = 12.sp,
            color = CiyiMuted,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun WordTitle(
    word: Word,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    compact: Boolean = false
) {
    WordHeadword(word, settings, compact)
    WordPhonetic(word, settings, ttsStatus, speaking, onSpeak, compact)
}

@Composable
private fun WordHeadword(word: Word, settings: Settings, compact: Boolean = false) {
    // 词性不再单独占一行（它挪到音标那一行），卡面正面只剩「词头 + 一行小字」两层。
    val size = if (compact) (wordSize(word.headword) * 0.62f) else wordSize(word.headword)
    Text(
        text = word.headword,
        fontSize = size,
        lineHeight = size * 1.12f,
        fontWeight = FontWeight.Medium,
        color = CiyiInk,
        letterSpacing = (-0.8).sp,
        fontFamily = FontFamily.SansSerif
    )
}

@Composable
private fun WordPhonetic(
    word: Word,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    compact: Boolean = false
) {
    val showPhonetic = settings.showPhonetic && word.phonetic.isNotBlank()
    val showPos = settings.showPos && word.pos.isNotBlank()
    val speakAvailable = ttsStatus != TtsSpeaker.Status.UNAVAILABLE
    if (showPos || showPhonetic || speakAvailable) {
        Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showPos) {
                Text(
                    text = word.pos,
                    fontSize = 12.sp,
                    color = CiyiAccent,
                    letterSpacing = 1.sp
                )
                if (showPhonetic || speakAvailable) {
                    Text(
                        text = "·",
                        fontSize = 12.sp,
                        color = CiyiMuted,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
            if (showPhonetic) {
                Text(
                    text = word.phonetic,
                    fontSize = if (compact) 14.sp else 16.sp,
                    color = CiyiMuted,
                    letterSpacing = 0.4.sp
                )
            }
            if (speakAvailable) {
                if (showPhonetic) Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { onSpeak() }
                        .semantics { contentDescription = "朗读 ${word.headword}" },
                    contentAlignment = Alignment.Center
                ) {
                    SpeakerIcon(
                        Modifier.size(19.dp),
                        tint = when {
                            speaking -> CiyiAccent
                            ttsStatus == TtsSpeaker.Status.READY -> CiyiMuted
                            else -> CiyiMuted.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MeaningBlock(word: Word, settings: Settings) {
    Column {
        if (!settings.showPos && word.pos.isNotBlank()) {
            Text(
                text = word.pos,
                fontSize = 12.sp,
                color = CiyiAccent,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(7.dp))
        }
        if (word.displayMeaning.isNotBlank()) {
            Text(
                text = remember(word.displayMeaning) { MeaningLayout.format(word.displayMeaning) },
                fontSize = 20.sp,
                lineHeight = 31.sp,
                color = CiyiInk.copy(alpha = 0.92f),
                letterSpacing = 0.2.sp
            )
        }
        if (settings.showExample) {
            if (word.displayExample.isNotBlank()) {
                Spacer(Modifier.height(26.dp))
                Text(
                    text = word.displayExample,
                    fontSize = 14.5.sp,
                    lineHeight = 23.sp,
                    color = CiyiInkSoft
                )
            }
            if (word.displayExampleZh.isNotBlank()) {
                Spacer(Modifier.height(if (word.displayExample.isNotBlank()) 6.dp else 26.dp))
                Text(
                    text = word.displayExampleZh,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = CiyiMuted
                )
            }
        }
        if (settings.showMnemonic && word.displayMnemonic.isNotBlank()) {
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "助记",
                    fontSize = 10.sp,
                    color = CiyiAccent,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .border(0.7.dp, CiyiAccent.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = word.displayMnemonic,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = CiyiMuted
                )
            }
        }
    }
}
@Composable
private fun ReviewPill(text: String) {
    Box(
        Modifier
            .border(0.8.dp, CiyiAccent.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                letterSpacing = 1.2.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            color = CiyiAccent
        )
    }
}

private fun wordSize(word: String): TextUnit = when {
    word.length <= 6 -> 56.sp
    word.length <= 9 -> 48.sp
    word.length <= 12 -> 40.sp
    else -> 34.sp
}

@Composable
private fun UndoBar(text: String, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(100.dp))
            .background(CiyiInk.copy(alpha = 0.92f))
            .clickable(onClick = onUndo)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = CiyiBg,
            letterSpacing = 0.3.sp
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "撤销",
            fontSize = 12.sp,
            color = Color(0xFFB6CDBB),
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
internal fun IconTap(
    onClick: () -> Unit,
    label: String,
    content: @Composable () -> Unit
) {
    Box(
        Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun LoadingScreen(progress: Float, label: String = "正在准备离线词库") {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "词忆",
            fontSize = 30.sp,
            letterSpacing = 8.sp,
            color = CiyiInk,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "离线 · 间隔重复",
            fontSize = 11.5.sp,
            letterSpacing = 2.sp,
            color = CiyiMuted
        )
        Spacer(Modifier.height(46.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .width(148.dp)
                .height(1.5.dp),
            color = CiyiAccent,
            trackColor = CiyiHairline
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = CiyiMuted,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun EmptyFeed(vm: MainViewModel, onOpenDrawer: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = when {
                vm.folderSession != null -> "这一夹已刷完"
                vm.reviewOnly -> "暂无到期复习"
                else -> "这一组已刷完"
            },
            fontSize = 21.sp,
            fontWeight = FontWeight.Medium,
            color = CiyiInk,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "共 ${vm.stats.total} 词 · 已学 ${vm.stats.learned} · 待复习 ${vm.stats.due}",
            fontSize = 13.sp,
            color = CiyiMuted,
            textAlign = TextAlign.Center
        )
        vm.dailyNote?.let { note ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = note,
                fontSize = 11.5.sp,
                color = CiyiWarn,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(30.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                vm.folderSession != null -> TextButton(onClick = { vm.exitFolderSession() }) {
                    Text("回到词库", color = CiyiAccent, fontSize = 14.sp)
                }
                vm.reviewOnly -> TextButton(onClick = { vm.exitReviewOnly() }) {
                    Text("回到新词", color = CiyiAccent, fontSize = 14.sp)
                }
                else -> TextButton(onClick = { vm.restartBank() }) {
                    Text("从头再看", color = CiyiAccent, fontSize = 14.sp)
                }
            }
            TextButton(onClick = onOpenDrawer) {
                Text("选择词库", color = CiyiInkSoft, fontSize = 14.sp)
            }
        }
    }
}
