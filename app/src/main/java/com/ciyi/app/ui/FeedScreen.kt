package com.ciyi.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onLongClick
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
import com.ciyi.app.core.AdaptiveBannerLayout
import com.ciyi.app.core.CardFlow
import com.ciyi.app.core.CardGestures
import com.ciyi.app.core.FanLayout
import com.ciyi.app.core.MeaningLayout
import com.ciyi.app.core.Sm2
import com.ciyi.app.core.StudyTime
import com.ciyi.app.core.TopBarInfo
import com.ciyi.app.core.QueueSuggestion
import com.ciyi.app.data.CardDensity
import com.ciyi.app.data.CardField
import com.ciyi.app.data.PersonalWordContent
import com.ciyi.app.data.RecallDirection
import com.ciyi.app.data.SessionCard
import com.ciyi.app.data.Settings
import com.ciyi.app.data.Word
import com.ciyi.app.data.Sense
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
    onOpenPacks: () -> Unit,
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
                EmptyFeed(vm, onOpenDrawer, onImport, onOpenPacks)
                AppTopBar(
                    bankLabel = vm.currentBank?.name ?: "词库",
                    progress = 0f,
                    detailLines = if (vm.currentBank == null) {
                        listOf("还没有词库 · 去词库包管理下载或导入词本")
                    } else {
                        listOf("这个词库还没有开始学 · 已学 ${vm.stats.learned} / ${vm.currentBank?.total ?: 0} 词")
                    },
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
        var bottomBarHeight by remember { mutableStateOf(0.dp) }
        // 1.28.7（T11）：自适应建议横幅的实测/动画高度回传为 WordPage 顶距槽位。
        // 可见容器高度与占位高度共用 animatedBannerHeight：出现先占位再展开淡入，消失先收位再移除，任何一帧都不叠字。
        val suggestion = vm.adaptiveSuggestion
        var bannerSuggestion by remember { mutableStateOf<QueueSuggestion?>(null) }
        var bannerContentHeight by remember { mutableStateOf(0.dp) }
        LaunchedEffect(suggestion) { if (suggestion != null) bannerSuggestion = suggestion }
        val bannerTargetHeight = if (suggestion != null) bannerContentHeight else 0.dp
        val animatedBannerHeight by animateDpAsState(
            targetValue = bannerTargetHeight,
            animationSpec = tween(if (suggestion != null) CiyiTokens.Motion.standard else CiyiTokens.Motion.quick),
            label = "adaptiveBannerHeight"
        )
        val bannerAlpha by animateFloatAsState(
            targetValue = if (suggestion != null) 1f else 0f,
            animationSpec = tween(CiyiTokens.Motion.quick),
            label = "adaptiveBannerAlpha"
        )
        val bannerActive = suggestion != null || animatedBannerHeight > 0.dp
        // R1-UI-01/02（86）：矮视口/横屏改紧凑单行横幅，并限制占位高度，给卡片正文保留最低预算。
        val viewportWidthDp = with(density) { boxSize.width.toDp().value }
        val viewportHeightDp = with(density) { boxSize.height.toDp().value }
        val compactBanner = viewportHeightDp > 0f &&
            AdaptiveBannerLayout.shouldUseCompact(viewportWidthDp, viewportHeightDp)
        // F-86-1：极矮视口（如 wm size 1080×860/900/760 + 紧凑横幅）底栏用紧凑内边距，释放纵向空间给背面正文。
        val compactBottomBar = AdaptiveBannerLayout.shouldCompactChrome(viewportHeightDp)
        val bannerMaxSlotDp = if (viewportHeightDp <= 0f) Float.POSITIVE_INFINITY
        else AdaptiveBannerLayout.maxSlotHeight(viewportHeightDp, headerHeight.value, bottomBarHeight.value)
        val bannerInset = AdaptiveBannerLayout.slotHeight(
            animatedBannerHeight.value, bannerActive, bannerMaxSlotDp
        ).dp
        // 可见横幅容器与占位共用上限：钳位时同步裁切，任何一帧都不会叠到卡片正文。
        val bannerMaxContent = (bannerInset.value - AdaptiveBannerLayout.TOP_GAP_DP - AdaptiveBannerLayout.CONTENT_GAP_DP)
            .coerceAtLeast(0f).dp
        val renderedBannerHeight = minOf(animatedBannerHeight, bannerMaxContent)
        LaunchedEffect(suggestion, animatedBannerHeight) {
            if (suggestion == null && animatedBannerHeight == 0.dp) {
                bannerSuggestion = null
                bannerContentHeight = 0.dp
            }
        }
        val haptic = LocalHapticFeedback.current
        var pickup by remember { mutableStateOf<Pickup?>(null) }
        var pickupPanelRect by remember { mutableStateOf<FanLayout.Bounds?>(null) }
        var lastHand by rememberSaveable { mutableIntStateOf(0) }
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
        val topInsetPx = with(density) { headerHeight.toPx() }
        val currentTopInsetPx by rememberUpdatedState(topInsetPx)

        fun startPickup(card: SessionCard, at: Offset) {
            if (pickup != null) return
            val w = boxSize.width.toFloat()
            val h = boxSize.height.toFloat()
            if (w <= 0f || h <= 0f) return
            val leftHand = FanLayout.pickHand(at.x, w, if (lastHand == 0) null else lastHand == 1)
            lastHand = if (leftHand) 1 else 2
            val origin = FanLayout.Point(at.x, at.y)
            val zones = FanLayout.mainZones(PickupZones.MAIN, origin, w, h, currentTopInsetPx, fanPx, marginPx, leftHand)
            pickup = Pickup(card, at, at, leftHand, zones)
            pickupPanelRect = null
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.foldersOfWord(card.word.id) { ids ->
                pickup = pickup?.let { if (it.card.uid == card.uid) it.copy(inFolders = ids) else it }
            }
        }

        LaunchedEffect(pickupPanelRect, pickup?.card?.uid) {
            val p = pickup ?: return@LaunchedEffect
            val rect = pickupPanelRect ?: return@LaunchedEffect
            val rw = boxSize.width.toFloat()
            val rh = boxSize.height.toFloat()
            val refit = FanLayout.mainZones(PickupZones.MAIN, FanLayout.Point(p.origin.x, p.origin.y),
                rw, rh, currentTopInsetPx, fanPx, marginPx, p.leftHand, obstacle = rect, clearance = hitPx)
            pickup = p.copy(zones = refit)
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
                boxSize.width.toFloat(), boxSize.height.toFloat(), currentTopInsetPx, subPx, marginPx
            )
            pickup = p.copy(expanded = true, subZones = subs)
        }

        fun performPickup(p: Pickup, zoneId: String) {
            val word = p.card.word
            when {
                zoneId.startsWith(PickupZones.SUB_PREFIX) -> {
                    val fid = zoneId.removePrefix(PickupZones.SUB_PREFIX).toLongOrNull() ?: return
                    vm.addToFolder(word.id, word.headword, fid)
                }
                zoneId == PickupZones.FOLDER -> vm.addToFolder(word.id, word.headword)
                zoneId == PickupZones.ALL_FOLDERS -> folderTarget = p.card
                zoneId == PickupZones.DETAIL -> onOpenWord(word.id)
                zoneId == PickupZones.EDIT -> vm.openPersonalEditor(word.id)
                zoneId == PickupZones.SPEAK -> vm.speakWord(word.headword)
                zoneId == PickupZones.RESET -> resetTarget = p.card
            }
        }

        fun endPickup() {
            val p = pickup ?: return
            pickup = null
            val zone = p.hitZone(hitPx) ?: return
            performPickup(p, zone.id)
        }

        // R1-PERF-03：长会话裁剪旧卡后 vm.currentPage 会变小，Pager 需同步回新索引（不触发重复提交）。
        LaunchedEffect(vm.currentPage, vm.cards.size) {
            val target = vm.currentPage.coerceIn(0, (vm.cards.size - 1).coerceAtLeast(0))
            if (pagerState.pageCount > 0 && pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
        }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { page ->
                vm.onPageChanged(page)
                if (page >= vm.cards.size - 4) vm.loadMore()
            }
        }
        LaunchedEffect(
            pagerState.settledPage,
            timingActive,
            vm.settings.cardDisplay.autoSpeak,
            vm.tts.status,
            vm.automaticSpeech
        ) {
            if (!timingActive) return@LaunchedEffect
            vm.cards.getOrNull(pagerState.settledPage)?.let(vm::speakCardAutomatically)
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
                onMarkSenseRecalled = { senseId -> vm.markSenseRecalled(card, senseId) },
                onPickupStart = { at -> startPickup(card, at) },
                onPickupMove = { at -> pickup = pickup?.copy(pos = at) },
                onPickupEnd = { endPickup() },
                onPickupCancel = { pickup = null },
                interactive = pickup == null,
                // 有续读会话时首屏不是第一张卡，所以条件不能绑「第一张」：首次提交之前显示，提交后永不再现。
                showGestureLegend = vm.gestureHint,
                headerHeight = headerHeight,
                bottomBarHeight = bottomBarHeight,
                bannerInset = bannerInset,
                bannerActive = bannerActive,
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
            onOpenStats = onOpenStats,
            actionsEnabled = pickup == null
        )

        // 1.26.2 自适应每日队列建议 → 1.28.7（T11）：非模态横幅不再以纯浮层压在卡片上；
        // 占位容器与 WordPage 顶距共用同一个动画高度，外层 clipToBounds 保证可见高度永远不超过占位。
        val shownSuggestion = suggestion ?: bannerSuggestion
        if (shownSuggestion != null) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = headerHeight + AdaptiveBannerLayout.TOP_GAP_DP.dp)
                    .fillMaxWidth()
                    .height(renderedBannerHeight)
                    .clipToBounds()
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(unbounded = true, align = Alignment.Top)
                        .onSizeChanged { bannerContentHeight = with(density) { it.height.toDp() } }
                        .alpha(bannerAlpha)
                ) {
                    AdaptiveSuggestionBanner(
                        suggestion = shownSuggestion,
                        compact = compactBanner,
                        onApply = vm::applyAdaptiveSuggestion,
                        onDismiss = vm::dismissAdaptiveSuggestion
                    )
                }
            }
        }

        val current = vm.cards.getOrNull(pagerState.currentPage)
        // 底部统一槽位：正常显示 message 通道，studyFailed 时由同一槽位展示失败态与重试（TD-05/UI-04）。
        BottomBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            message = vm.message,
            compact = compactBottomBar,
            failure = vm.studyFailed && !vm.feedLoading,
            onRetry = vm::retryStudy,
            onScrimHeightChanged = { bottomBarHeight = it }
        )

        pickup?.let { p ->
            PickupOverlay(
                pickup = p,
                folders = vm.folders,
                defaultFolderId = vm.defaultFolder?.id,
                hitRadius = hitRadius,
                onExpand = { expandPickup() },
                onSelect = { zoneId ->
                    pickup = null
                    performPickup(p, zoneId)
                },
                onPanelRect = { rect -> if (pickupPanelRect != rect) pickupPanelRect = rect },
                onCancel = { pickup = null }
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
    message: String?,
    compact: Boolean = false,
    failure: Boolean = false,
    onRetry: () -> Unit = {},
    onScrimHeightChanged: (Dp) -> Unit = {}
) {
    val density = LocalDensity.current
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        // 测高放在 navigationBarsPadding 内层：报出去的是 scrim 本体高，卡面底留白另自带 nav padding，避免双扣。
        Column(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { onScrimHeightChanged(with(density) { it.height.toDp() }) }
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, CiyiBg.copy(alpha = 0.94f), CiyiBg)
                    )
                )
                .padding(top = if (compact) 10.dp else 30.dp, bottom = if (compact) 6.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (failure) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("保存或载入未完成，学习已暂停", color = CiyiWarn, fontSize = 14.sp)
                    Spacer(Modifier.width(CiyiTokens.Spacing.sm))
                    TextButton(onClick = onRetry) {
                        Text("重新载入已保存的位置", color = CiyiAccent)
                    }
                }
            } else {
                Box(Modifier.heightIn(min = if (compact) 16.dp else 18.dp), contentAlignment = Alignment.Center) {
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
    onMarkSenseRecalled: (String) -> Unit,
    onPickupStart: (Offset) -> Unit,
    onPickupMove: (Offset) -> Unit,
    onPickupEnd: () -> Unit,
    onPickupCancel: () -> Unit,
    interactive: Boolean,
    showGestureLegend: Boolean,
    headerHeight: Dp,
    bottomBarHeight: Dp,
    bannerInset: Dp,
    bannerActive: Boolean,
) {
    val word = card.word
    var chooserOpen by rememberSaveable(card.uid) { mutableStateOf(false) }
    var pickupEndedAt by remember { mutableLongStateOf(0L) }
    // 翻转用「累计半圈」而不是 0/180 来回：手势往哪边划，卡片就往哪边转。
    // 以前 animateFloatAsState 只在 0↔180 之间走同一条路径，左滑看起来像在往右翻（用户报「极其影响手感」）。
    var halfTurns by rememberSaveable(card.uid) { mutableIntStateOf(if (draft.back) 1 else 0) }
    val rotation by animateFloatAsState(
        targetValue = halfTurns * 180f,
        animationSpec = tween(CiyiTokens.Motion.slow),
        label = "flip"
    )
    val showingBack = CardGestures.showsBack(kotlin.math.round(rotation / 180f).toInt())
    val density = LocalDensity.current
    var pageSize by remember(card.uid) { mutableStateOf(IntSize.Zero) }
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
            .onSizeChanged { pageSize = it }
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
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (System.currentTimeMillis() - pickupEndedAt < 400) return@clickable
                if (!draft.back) chooserOpen = !chooserOpen
            }
            .semantics {
                contentDescription = if (draft.back) "单词卡片背面 ${word.headword}"
                else "单词卡片 ${word.headword}，轻点选档位，左滑看释义，右滑打开抽屉"
                if (interactive) {
                    onLongClick(label = "打开卡片操作") {
                        if (pageSize.width > 0 && pageSize.height > 0) {
                            pickStart(Offset(pageSize.width / 2f, pageSize.height / 2f))
                            true
                        } else {
                            false
                        }
                    }
                } else {
                    disabled()
                }
            }
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density.density
            }
    ) {
        val landscape = maxWidth > maxHeight
        // 矮视口里顶栏已吃掉大半屏，留白必须让位给卡面，否则词头整段落在视口外（自测报告 70 节 dev42）。
        val shortViewport = maxHeight < CiyiTokens.Size.shortViewportHeight
        // 卡面可用高度装不下「词头 + 音标行 + 档位 + 提示」时进入拥挤态：常驻手势说明与音标行让位，
        // 档位改单行紧凑片。否则大字号小屏上轻点卡片后档位只有几十像素高，既看不见也点不到
        // （自测报告 70 节 dev44~dev46 设备探针：720x1280 + fontScale 2.0）。
        // sp 渲染出来的 dp 高度 = sp 值 × fontScale；toDp() 会抹掉 fontScale，直接用原始值算，
        // 否则 2 倍字号下算出的预算只有实际的一半，拥挤态永远判不出来（dev45 探针实测）。
        val headwordBlock = wordSize(word.headword).value * density.fontScale * 1.12f
        val crowdedFace = !landscape &&
            (maxHeight - headerHeight - bottomBarHeight - bannerInset) < headwordBlock.dp + CiyiTokens.Size.touchTarget * 2 + CiyiTokens.Spacing.xxl
        // 横屏背面把档位行与提示放在内容 Row 之外（不随内容滚动，避免吃掉上滑手势）。矮视口 + 大字号时
        // 这页脚会吃掉大半高度，weight(1f) 的内容 Row 被压到装不下词头，词头与义项整段不可见（dev63 实测：
        // 横屏 fontScale 2.0 下内容区只剩约 77px）。此时进入横屏拥挤态：去背面常驻提示、档位紧凑，并给内容 Row 保底高度。
        val landscapeCrowded = landscape &&
            (maxHeight - headerHeight - bottomBarHeight - bannerInset) <
                headwordBlock.dp + CiyiTokens.Size.touchTarget + 24.dp + CiyiTokens.Spacing.md * 2
        val backCrowded = crowdedFace || landscapeCrowded
        // F-86-1：极矮视口（含 wm size 1080×860/900/760 的宽>高分支）下，背面固定档位行会把正文区挤成 0；
        // 用实测 nav inset + 顶/底占位预算判定 tightFace（不排除 landscape），命中后背面改走单一滚动列，
        // 并取消横屏 44/72dp 底栏保底，直接按紧凑底栏实测高记账。
        val tightTopInset = headerHeight + bannerInset +
            if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg
        val tightBaseBottom = if (!landscape) bottomBarHeight
        else if (shortViewport) maxOf(bottomBarHeight, 44.dp) else maxOf(bottomBarHeight, 72.dp)
        val actualNavBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        val tightFace = AdaptiveBannerLayout.isTightFace(
            maxHeight.value, tightTopInset.value, tightBaseBottom.value, actualNavBottom.value
        )
        // 1.27.1 反向回忆：该卡是否看中文忆英文。
        val reverse = recallReverseFor(settings.recallDirection, card.uid)
        val faceModifier = Modifier
            .fillMaxSize()
            .padding(horizontal = CiyiTokens.Spacing.xxl)
            .padding(
                // 拥挤态的 16 dp 顶留白也让给卡面：窄屏 2 倍字号下这 16 dp 决定词头是否被裁；
                // 横幅占位槽（bannerInset）在短屏/拥挤态同样保留，避免建议横幅叠在词头上。
            top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg,
                // 底留白必须罩住 BottomBar scrim 实测高：否则背面短提示落进渐变不透明段，对比掉到 1.05（§70.30 F2）。
                bottom = if (tightFace) bottomBarHeight else tightBaseBottom
            )
            .navigationBarsPadding()
            .graphicsLayer { if (showingBack) rotationY = 180f }
        if (!showingBack) {
            FrontFace(
                card, settings, ttsStatus, speaking, onSpeak, landscape, chooserOpen, interactive, crowdedFace,
                reverse, faceModifier
            ) { grade ->
                chooserOpen = false
                onStage(grade)
                onFlip(true)
            }
        } else {
            BackFace(
                card, draft, settings, ttsStatus, speaking, onSpeak, landscape, backCrowded, faceModifier, onStage,
                onMarkSenseRecalled, interactive, tightFace = tightFace
            )
        }
        // 手势说明放在卡片层：续读会话可能恢复在背面，只挂在正面会让人以为功能没了。
        // 拥挤态不再叠画：它会压在词头与档位之上（自测报告 70 节 dev44 PNG 实证），短提示改由卡面内承担。
        // 正面展开档位选择器时同样不再叠画：常驻说明会压在两片档位之上（同节 dev46 PNG 实证）。
        // 背面也改由卡面内承接：卡片外层带 rotationY=180，这条说明在背面会被镜像成反字，
        // 又因它是后画的兄弟节点，会把档位片的无障碍边界裁掉上半（dev50 实测动作节点只剩 66px＝24dp）。
        // R1-UI-03（86）：常驻说明纳入统一让位记账——横幅可见、短视口或横屏时隐藏，避免压横幅按钮/底缘。
        if (showGestureLegend && !crowdedFace && !showingBack && !chooserOpen &&
            !bannerActive && !shortViewport && !landscape
        ) {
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
    val density = LocalDensity.current
    var box by remember { mutableIntStateOf(0) }
    var inner by remember { mutableIntStateOf(0) }
    Column(
        modifier
            .onSizeChanged { box = it.height }
            .verticalScroll(state, enabled = scrollEnabled && inner > box),
        // 溢出时必须顶对齐：Center 会把词头整段推出裁切盒且滚动救不回来（§70.30 补账 D）。
        verticalArrangement = if (inner > box) Arrangement.Top else verticalArrangement
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = with(density) { box.toDp() })
                .onSizeChanged { inner = it.height },
            content = content
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrontFace(
    card: SessionCard,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    landscape: Boolean,
    chooserOpen: Boolean,
    interactive: Boolean,
    crowded: Boolean,
    reverse: Boolean,
    modifier: Modifier,
    onPick: (Int) -> Unit
) {
    val word = card.word
    val chooser: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = chooserOpen,
            enter = fadeIn(tween(CiyiTokens.Motion.quick)) + expandVertically(tween(CiyiTokens.Motion.standard)),
            exit = fadeOut(tween(CiyiTokens.Motion.quick)) + shrinkVertically(tween(CiyiTokens.Motion.quick))
        ) {
            Column {
                if (crowded) {
                    // 拥挤态两个档位并排一行：FlowRow 在 2x 字号下会折成两行，把词头挤出卡面。
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
                    ) {
                        CiyiChoiceChip(
                            "模糊", selected = false, modifier = Modifier.weight(1f),
                            selectable = false, enabled = interactive, compact = true
                        ) { onPick(Sm2.GRADE_HARD) }
                        CiyiChoiceChip(
                            "生词", selected = false, modifier = Modifier.weight(1f),
                            selectable = false, enabled = interactive, compact = true
                        ) { onPick(Sm2.GRADE_AGAIN) }
                    }
                } else {
                    FlowRow(
                        // 必须显式占满宽度：wrap 内容的 FlowRow 在 2 倍字号下会把自身宽度报成 6px，
                        // 第二个档位片因此落在父级边界外、被 accessibility 树整节点丢掉（TalkBack 读不到，
                        // 设备探针与核心矩阵的「生词」等待同时超时；自测报告 70 节 dev46）。背面三档一直是对的，
                        // 因为它就是这么写的。
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
                    ) {
                        CiyiChoiceChip("模糊", selected = false, selectable = false, enabled = interactive) { onPick(Sm2.GRADE_HARD) }
                        CiyiChoiceChip("生词", selected = false, selectable = false, enabled = interactive) { onPick(Sm2.GRADE_AGAIN) }
                    }
                }
                // 拥挤态展开档位后不再补这句：窄屏 2 倍字号整个卡面只有 172 dp，多一行小字就把词头挤出视口。
                if (!crowded) {
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                    FaintHint("认识 · 直接上滑")
                }
            }
        }
    }
    if (landscape) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            OverflowColumn(
                Modifier.weight(0.55f).fillMaxHeight(),
                scrollEnabled = interactive,
                verticalArrangement = Arrangement.Center
            ) {
                if (card.review) {
                    ReviewPill(if (card.repeat) "重现" else "复习")
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                }
                if (reverse) ReversePrompt(word, settings, compact = true) else WordHeadword(word, settings, compact = true)
            }
            Spacer(Modifier.width(CiyiTokens.Spacing.xl))
            OverflowColumn(
                Modifier.weight(0.45f).fillMaxHeight(),
                scrollEnabled = interactive,
                verticalArrangement = Arrangement.Center
            ) {
                if (!reverse) WordPhonetic(word, settings, ttsStatus, speaking, onSpeak, compact = true, speakEnabled = interactive)
                Spacer(Modifier.height(CiyiTokens.Spacing.xl))
                chooser()
            }
        }
    } else {
        Column(modifier) {
            OverflowColumn(
                Modifier.weight(1f).fillMaxWidth(),
                scrollEnabled = interactive,
                verticalArrangement = Arrangement.Center
            ) {
                if (card.review) {
                    ReviewPill(if (card.repeat) "重现" else "复习")
                    Spacer(Modifier.height(if (crowded) CiyiTokens.Spacing.sm else CiyiTokens.Spacing.lg))
                }
                // 拥挤态正面只留词头（再缩一档）：音标与朗读在背面照旧，正面先保词头和档位都能点到。
                if (reverse) {
                    ReversePrompt(word, settings, compact = crowded)
                    AnimatedVisibility(
                        visible = !chooserOpen,
                        enter = fadeIn(tween(CiyiTokens.Motion.quick)),
                        exit = fadeOut(tween(CiyiTokens.Motion.quick))
                    ) { FaintHint("轻点选档位 · 上滑提交", compact = true) }
                } else if (crowded) {
                    WordHeadword(word, settings, compact = true)
                    // affordance 小字必须留在滚动列内：列外固定预算会把词头整段挤出裁切盒（§70.30 补账 D）。
                    AnimatedVisibility(
                        visible = !chooserOpen,
                        enter = fadeIn(tween(CiyiTokens.Motion.quick)),
                        exit = fadeOut(tween(CiyiTokens.Motion.quick))
                    ) { FaintHint("轻点选档位 · 上滑提交", compact = true) }
                } else {
                    WordTitle(word, settings, ttsStatus, speaking, onSpeak, speakEnabled = interactive)
                }
            }
            // 评分档位留在溢出滚动列之外：窄屏大字号时列内剩余高度只有几像素，档位会被压成 5px 高，
            // 轻点卡片后既看不见也点不到（自测报告 70 节 dev44 设备探针）。
            chooser()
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
    crowded: Boolean,
    modifier: Modifier,
    onStage: (Int) -> Unit,
    onMarkSenseRecalled: (String) -> Unit,
    interactive: Boolean,
    tightFace: Boolean = false
) {
    val word = card.word
    val pending = CardFlow.effectiveGrade(draft)
    val grades: @Composable () -> Unit = {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (landscape) Arrangement.spacedBy(CiyiTokens.Spacing.md, Alignment.CenterHorizontally)
            else Arrangement.spacedBy(CiyiTokens.Spacing.md),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            GRADES.forEach { (g, label) ->
                CiyiChoiceChip(label, selected = g == pending, enabled = interactive, compact = crowded) { onStage(g) }
            }
        }
    }
    val details: @Composable () -> Unit = { CardDetails(word, settings, onMarkSenseRecalled) }
    if (landscape) {
        val landscapeHint: @Composable () -> Unit = {
            FaintHint("轻点选档位 · 上滑提交 · 右滑回正面")
        }
        Column(modifier) {
            if (tightFace) {
                // F-86-1：极矮横屏分支（wm size 1080×860/900/760 等宽>高 + 紧凑横幅）把左右正文 Row、
                // 评分档位与短提示收进同一滚动列：首屏可见词头/释义，上滑可滚动到档位，避免固定档位行把正文 Row 压成 0。
                OverflowColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    scrollEnabled = interactive,
                    verticalArrangement = Arrangement.Top
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(0.42f)) {
                            if (card.review) {
                                ReviewPill(if (card.repeat) "重现" else "复习")
                                Spacer(Modifier.height(CiyiTokens.Spacing.md))
                            }
                            WordTitle(word, settings, ttsStatus, speaking, onSpeak, compact = true, speakEnabled = interactive)
                        }
                        Spacer(Modifier.width(CiyiTokens.Spacing.xl))
                        Column(Modifier.weight(0.58f)) { details() }
                    }
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                    grades()
                    if (!crowded) {
                        Spacer(Modifier.height(CiyiTokens.Spacing.md))
                        landscapeHint()
                    }
                }
            } else {
                // 内容 Row 用 weight 吃掉档位行之外的剩余高度，内部 OverflowColumn 溢出时可滚；
                // 拥挤态不再设固定最小高（R1-UI-01：横幅紧凑占位后固定 120dp 会把档位行挤出卡面）。
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    OverflowColumn(
                        Modifier.weight(0.42f).fillMaxHeight(),
                        scrollEnabled = interactive,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (card.review) {
                            ReviewPill(if (card.repeat) "重现" else "复习")
                            Spacer(Modifier.height(CiyiTokens.Spacing.md))
                        }
                        WordTitle(word, settings, ttsStatus, speaking, onSpeak, compact = true, speakEnabled = interactive)
                    }
                    Spacer(Modifier.width(CiyiTokens.Spacing.xl))
                    OverflowColumn(
                        Modifier.weight(0.58f).fillMaxHeight(),
                        scrollEnabled = interactive,
                        verticalArrangement = Arrangement.Center
                    ) { details() }
                }
                // 评分行不再进滚动列：它一被卷进去，横屏就只剩 19 px 的一条标签，且滚一滚就把上滑手势吃掉。
                Spacer(Modifier.height(CiyiTokens.Spacing.md))
                grades()
                // 横屏背面同样不再叠画常驻说明，短提示改在流内；矮视口拥挤态下连短提示也让位给内容 Row。
                if (!crowded) {
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                    landscapeHint()
                }
            }
        }
    } else {
        Column(modifier) {
            // 竖屏背面改用与横屏同一套「内容真高出盒子才滚」的容器：常开的 verticalScroll
            // 会先吃掉竖向拖拽，导致背面「上滑提交」的行程明显比正面长（用户实测反馈）。
            val portraitContent: @Composable () -> Unit = {
                if (card.review) {
                    ReviewPill(if (card.repeat) "重现" else "复习")
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                }
                // 拥挤态背面也要给释义和档位腾地方：音标行与正面一样先让位。
                if (crowded) {
                    WordHeadword(word, settings, compact = true)
                } else {
                    WordTitle(word, settings, ttsStatus, speaking, onSpeak, compact = true, speakEnabled = interactive)
                }
                Spacer(Modifier.height(cardSpacing(settings.cardDisplay.density).title))
                details()
            }
            val portraitHint: @Composable () -> Unit = {
                FaintHint("轻点选档位 · 上滑提交 · 右滑回正面")
            }
            if (tightFace) {
                // F-86-1：极矮视口（短屏+横幅）下把正文、评分档位与短提示收进同一滚动列：
                // 首屏先见词头/释义并可上滑滚动到档位，避免固定档位行把正文区压成 0 高度。
                OverflowColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    scrollEnabled = interactive,
                    verticalArrangement = Arrangement.Top
                ) {
                    portraitContent()
                    Spacer(Modifier.height(if (crowded) CiyiTokens.Spacing.sm else CiyiTokens.Spacing.lg))
                    grades()
                    if (!crowded) {
                        Spacer(Modifier.height(CiyiTokens.Spacing.md))
                        portraitHint()
                    }
                }
            } else {
                OverflowColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    scrollEnabled = interactive,
                    verticalArrangement = Arrangement.Center
                ) { portraitContent() }
                Spacer(Modifier.height(if (crowded) CiyiTokens.Spacing.sm else CiyiTokens.Spacing.lg))
                grades()
                // 背面短提示顶掉原来的 24 dp 空档：卡片层的常驻说明已退出背面（反字＋压片），改在流内补一条；
                // 拥挤态照旧让位给词头与档位，不新增行高。
                if (!crowded) {
                    Spacer(Modifier.height(CiyiTokens.Spacing.md))
                    portraitHint()
                }
            }
        }
    }
}


@Composable
internal fun WordTitle(
    word: Word,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    compact: Boolean = false,
    speakEnabled: Boolean = true
) {
    WordHeadword(word, settings, compact)
    WordPhonetic(word, settings, ttsStatus, speaking, onSpeak, compact, speakEnabled)
}

@Composable
internal fun WordHeadword(word: Word, settings: Settings, compact: Boolean = false) {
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

/** 1.27.1 该卡是否反向提问（看中文忆英文）。MIXED 用 uid 哈希奇偶稳定交替，跨重建一致。 */
internal fun recallReverseFor(direction: RecallDirection, uid: String): Boolean = when (direction) {
    RecallDirection.FORWARD -> false
    RecallDirection.REVERSE -> true
    RecallDirection.MIXED -> (uid.hashCode() and 1) == 1
}

/** 反向卡正面提示：显示中文释义（有结构化义项时取首义项），不泄露英文词头。 */
@Composable
private fun ReversePrompt(word: Word, settings: Settings, compact: Boolean = false) {
    val prompt = word.senses.firstOrNull { it.definition.isNotBlank() }?.definition
        ?.let { if (it.isNotBlank()) it else null } ?: word.displayMeaning
    val size = if (compact) 18.sp else 24.sp
    Text(
        text = prompt,
        fontSize = size,
        lineHeight = size * 1.4f,
        color = CiyiInk,
        modifier = Modifier.semantics { contentDescription = "中文释义提示" }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordPhonetic(
    word: Word,
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit,
    compact: Boolean = false,
    speakEnabled: Boolean = true
) {
    val spacing = cardSpacing(settings.cardDisplay.density)
    val fields = settings.cardDisplay.normalized().order.filter { field ->
        when (field) {
            CardField.PART_OF_SPEECH -> settings.showPos && word.pos.isNotBlank()
            CardField.PHONETIC -> settings.showPhonetic && word.phonetic.isNotBlank()
            else -> false
        }
    }
    val speakAvailable = ttsStatus != TtsSpeaker.Status.UNAVAILABLE
    if (fields.isNotEmpty() || speakAvailable) {
        Spacer(Modifier.height(if (compact) spacing.compactMeta else spacing.meta))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)
        ) {
            fields.forEachIndexed { index, field ->
                if (index > 0) {
                    Text(
                        text = "·",
                        fontSize = 12.sp,
                        color = CiyiMuted,
                        modifier = Modifier.padding(horizontal = CiyiTokens.Spacing.sm)
                    )
                }
                Text(
                    text = if (field == CardField.PART_OF_SPEECH) word.pos else word.phonetic,
                    fontSize = when {
                        field == CardField.PART_OF_SPEECH -> 12.sp
                        compact -> 14.sp
                        else -> 16.sp
                    },
                    color = if (field == CardField.PART_OF_SPEECH) CiyiAccent else CiyiMuted,
                    letterSpacing = if (field == CardField.PART_OF_SPEECH) 1.sp else 0.4.sp
                )
            }
            if (speakAvailable) {
                if (fields.isNotEmpty()) Spacer(Modifier.width(CiyiTokens.Spacing.md))
                Box(
                    Modifier
                        .size(CiyiTokens.Size.touchTarget)
                        .clip(CircleShape)
                        .clickable(enabled = speakEnabled) { onSpeak() }
                        .semantics {
                            contentDescription = "朗读 ${word.headword}"
                            if (!speakEnabled) disabled()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    SpeakerIcon(
                        Modifier.size(CiyiTokens.Size.icon),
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

private data class CardSpacing(
    val meta: Dp,
    val compactMeta: Dp,
    val title: Dp,
    val section: Dp,
    val example: Dp,
    val detail: Dp,
    val inline: Dp
)

private fun cardSpacing(density: CardDensity): CardSpacing = when (density) {
    CardDensity.COMPACT -> CardSpacing(6.dp, 4.dp, 18.dp, 14.dp, 18.dp, 14.dp, 4.dp)
    CardDensity.COMFORTABLE -> CardSpacing(10.dp, 6.dp, 24.dp, 22.dp, 26.dp, 22.dp, 6.dp)
    CardDensity.ROOMY -> CardSpacing(14.dp, 10.dp, 32.dp, 30.dp, 34.dp, 30.dp, 10.dp)
}

@Composable
internal fun CardDetails(word: Word, settings: Settings, onMarkSenseRecalled: ((String) -> Unit)? = null) {
    val spacing = cardSpacing(settings.cardDisplay.density)
    // 语境卡片：有结构化义项且开关开启时按义项列表渲染；否则回退到扁平单义项/单例句字段（向后兼容）。
    if (settings.showSenses && word.senses.isNotEmpty()) {
        SenseDetails(word.senses, settings, spacing, onMarkSenseRecalled)
        return
    }
    var shown = false
    Column {
        settings.cardDisplay.normalized().order.forEach { field ->
            val visible = when (field) {
                CardField.MEANING -> settings.showMeaning && word.displayMeaning.isNotBlank()
                CardField.EXAMPLE -> settings.showExample &&
                    (word.displayExample.isNotBlank() || word.displayExampleZh.isNotBlank())
                CardField.MNEMONIC -> settings.showMnemonic && word.displayMnemonic.isNotBlank()
                CardField.PERSONAL_NOTE -> settings.showPersonalNote && word.personalNote.isNotBlank()
                else -> false
            }
            if (!visible) return@forEach
            if (shown) {
                Spacer(Modifier.height(when (field) {
                    CardField.EXAMPLE -> spacing.example
                    CardField.MNEMONIC, CardField.PERSONAL_NOTE -> spacing.detail
                    else -> spacing.section
                }))
            }
            when (field) {
                CardField.MEANING -> Text(
                    text = remember(word.displayMeaning) { MeaningLayout.format(word.displayMeaning) },
                    fontSize = 20.sp,
                    lineHeight = 31.sp,
                    color = CiyiInk.copy(alpha = 0.92f),
                    letterSpacing = 0.2.sp
                )
                CardField.EXAMPLE -> Column {
                    if (word.displayExample.isNotBlank()) {
                        Text(
                            text = word.displayExample,
                            fontSize = 14.5.sp,
                            lineHeight = 23.sp,
                            color = CiyiInkSoft
                        )
                    }
                    if (word.displayExampleZh.isNotBlank()) {
                        if (word.displayExample.isNotBlank()) Spacer(Modifier.height(spacing.inline))
                        Text(
                            text = word.displayExampleZh,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = CiyiMuted
                        )
                    }
                }
                CardField.MNEMONIC -> Row(verticalAlignment = Alignment.Top) {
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
                CardField.PERSONAL_NOTE -> Column {
                    Text("个人笔记", fontSize = 11.sp, color = CiyiAccent)
                    Spacer(Modifier.height(spacing.inline))
                    Text(word.personalNote, fontSize = 14.sp, lineHeight = 22.sp, color = CiyiInkSoft)
                }
                else -> Unit
            }
            shown = true
        }
        if (!shown) FaintHint("详细内容已关闭 · 可在设置中调整")
    }
}

/** 语境义项列表渲染：逐义项显示「词性+释义」，其下显示例句（中英）。受 showMeaning/showExample 控制。
 *  onMarkSenseRecalled 非空时（卡背）每个义项附一个「标记回忆」按钮，记录一次手动独立回忆。 */
@Composable
private fun SenseDetails(
    senses: List<Sense>,
    settings: Settings,
    spacing: CardSpacing,
    onMarkSenseRecalled: ((String) -> Unit)? = null
) {
    Column {
        senses.forEachIndexed { index, sense ->
            if (index > 0) Spacer(Modifier.height(spacing.section))
            if (settings.showMeaning && sense.definition.isNotBlank()) {
                val head = if (sense.pos.isNotBlank()) "${sense.pos} ${sense.definition}" else sense.definition
                Text(
                    text = remember(head) { MeaningLayout.format(head) },
                    fontSize = 20.sp,
                    lineHeight = 31.sp,
                    color = CiyiInk.copy(alpha = 0.92f),
                    letterSpacing = 0.2.sp
                )
            }
            if (settings.showExample) {
                sense.examples.forEach { ex ->
                    Spacer(Modifier.height(spacing.example))
                    if (ex.text.isNotBlank()) {
                        Text(text = ex.text, fontSize = 14.5.sp, lineHeight = 23.sp, color = CiyiInkSoft)
                    }
                    if (ex.translation.isNotBlank()) {
                        if (ex.text.isNotBlank()) Spacer(Modifier.height(spacing.inline))
                        Text(text = ex.translation, fontSize = 13.sp, lineHeight = 20.sp, color = CiyiMuted)
                    }
                }
            }
            if (onMarkSenseRecalled != null) {
                Spacer(Modifier.height(spacing.inline))
                MarkRecallChip(senseId = sense.id, definition = sense.definition, onMark = onMarkSenseRecalled)
            }
        }
    }
}

/** 卡背「标记回忆」按钮：48dp 触控下限 + 无障碍名称，点击记一次手动独立回忆。 */
@Composable
private fun MarkRecallChip(senseId: String, definition: String, onMark: (String) -> Unit) {
    TextButton(
        onClick = { onMark(senseId) },
        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
            .semantics { contentDescription = "标记回忆过：${definition.take(20)}" },
        shape = RoundedCornerShape(CiyiTokens.Radius.small)
    ) {
        Text("标记回忆", fontSize = CiyiTokens.Text.control, color = CiyiAccent)
    }
}

@Composable
internal fun CardDisplayPreview(
    settings: Settings,
    ttsStatus: TtsSpeaker.Status,
    speaking: Boolean,
    onSpeak: () -> Unit
) {
    val word = remember {
        Word(
            id = 0L,
            bankId = 0L,
            headword = "serendipity",
            phonetic = "/ˌser.ənˈdɪp.ə.ti/",
            pos = "n.",
            meaning = "意外发现美好事物的运气；机缘巧合",
            example = "Finding that little bookshop was pure serendipity.",
            exampleZh = "发现那家小书店，完全是一次美好的巧合。",
            mnemonic = "把 serendipity 拆成“偶然遇见美好”的画面。",
            ord = 0,
            personal = PersonalWordContent(note = "在旧书页里发现这个词，记住了那次意外的喜悦。")
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CiyiTokens.Radius.large))
            .background(CiyiSurface)
            .border(0.8.dp, CiyiHairline, RoundedCornerShape(CiyiTokens.Radius.large))
            .padding(CiyiTokens.Spacing.lg)
    ) {
        Text("卡片实时预览", fontSize = 11.sp, color = CiyiAccent, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(CiyiTokens.Spacing.md))
        WordHeadword(word, settings)
        WordPhonetic(word, settings, ttsStatus, speaking, onSpeak)
        Spacer(Modifier.height(cardSpacing(settings.cardDisplay.density).title))
        CardDetails(word, settings)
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
internal fun IconTap(
    onClick: () -> Unit,
    label: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    Box(
        Modifier
            .size(CiyiTokens.Size.touchTarget)
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(RoundedCornerShape(CiyiTokens.Radius.medium))
            .clickable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else CiyiTokens.Alpha.disabled }
            .semantics {
                contentDescription = label
                if (!enabled) disabled()
            },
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
private fun EmptyFeed(vm: MainViewModel, onOpenDrawer: () -> Unit, onImport: () -> Unit, onOpenPacks: () -> Unit) {
    val noBanks = vm.banks.isEmpty()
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
                noBanks -> "还没有词库"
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
            text = if (noBanks) {
                "去词库页下载内置词库，或导入自己的词本"
            } else {
                "共 ${vm.stats.total} 词 · 已学 ${vm.stats.learned} · 待复习 ${vm.stats.due}"
            },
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
        if (noBanks) {
            TextButton(onClick = onOpenPacks) {
                Text("下载词库", color = CiyiAccent, fontSize = 14.sp)
            }
            TextButton(onClick = onImport) {
                Text("导入自定义词本", color = CiyiInkSoft, fontSize = 14.sp)
            }
        } else {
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
}

/**
 * 1.26.2 自适应每日队列建议横幅：非模态，展示引擎给出的调整理由与目标值，提供「采纳/忽略」。
 * 采纳才写入设置；忽略仅收起本次。按钮保持 48dp 触控与无障碍名称。
 */
@Composable
internal fun AdaptiveSuggestionBanner(
    suggestion: QueueSuggestion,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    // R1-UI-01/02（86）：矮视口/横屏紧凑单行：说明最多 2 行 + 采纳/忽略（触控仍 ≥48dp），
    // 不再用完整两段式横幅把卡片正文压成细条；语义文案与「采纳/忽略」动作口径不变。
    if (compact) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = CiyiTokens.Spacing.gutter)
                .clip(RoundedCornerShape(CiyiTokens.Radius.card))
                .background(CiyiAccent.copy(alpha = 0.12f))
                .padding(horizontal = CiyiTokens.Spacing.md)
                .semantics { contentDescription = "每日队列自适应建议：${suggestion.reason}" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("自适应建议", fontSize = CiyiTokens.Text.label, color = CiyiAccent, letterSpacing = 1.sp)
                // F-86-2：紧凑态说明固定 1 行 ellipsis，明确省略完整句子（语义 contentDescription 仍带全文），
                // 避免短屏 2 行折行超出紧凑槽位被裁半行；无垂直内边距使整行高度由 48dp 触控按钮兜底。
                Text(
                    suggestion.reason,
                    fontSize = CiyiTokens.Text.caption,
                    lineHeight = 16.sp,
                    color = CiyiInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xs)) {
                TextButton(
                    onClick = onApply,
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                    shape = RoundedCornerShape(CiyiTokens.Radius.small)
                ) { Text("采纳", fontSize = CiyiTokens.Text.control, color = CiyiAccent) }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                    shape = RoundedCornerShape(CiyiTokens.Radius.small)
                ) { Text("忽略", fontSize = CiyiTokens.Text.control, color = CiyiInkSoft) }
            }
        }
        return
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = CiyiTokens.Spacing.gutter)
            .clip(RoundedCornerShape(CiyiTokens.Radius.card))
            .background(CiyiAccent.copy(alpha = 0.12f))
            .padding(CiyiTokens.Spacing.md)
            .semantics { contentDescription = "每日队列自适应建议：${suggestion.reason}" }
    ) {
        Text("自适应建议", fontSize = CiyiTokens.Text.label, color = CiyiAccent, letterSpacing = 1.sp)
        Spacer(Modifier.height(6.dp))
        Text(suggestion.reason, fontSize = CiyiTokens.Text.control, lineHeight = 20.sp, color = CiyiInk)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
            TextButton(
                onClick = onApply,
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                shape = RoundedCornerShape(CiyiTokens.Radius.small)
            ) { Text("采纳", fontSize = CiyiTokens.Text.control, color = CiyiAccent) }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                shape = RoundedCornerShape(CiyiTokens.Radius.small)
            ) { Text("忽略", fontSize = CiyiTokens.Text.control, color = CiyiInkSoft) }
        }
    }
}
