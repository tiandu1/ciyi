package com.ciyi.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.Compensation
import com.ciyi.app.core.DailyProgress
import com.ciyi.app.core.DayCell
import com.ciyi.app.core.DayMark
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MeaningLayout
import com.ciyi.app.core.StudyTime
import com.ciyi.app.data.CardFolder
import com.ciyi.app.data.HistoryRow
import com.ciyi.app.data.LeechWord
import com.ciyi.app.data.ReviewHistory
import com.ciyi.app.data.SearchHit
import com.ciyi.app.data.WordDetail
import com.ciyi.app.data.WordLog
import com.ciyi.app.core.SmartCollectionKind
import com.ciyi.app.core.SmartCollectionView
import com.ciyi.app.core.SmartCollections
import com.ciyi.app.core.BatchKind
import androidx.compose.foundation.combinedClickable
import com.ciyi.app.data.DayCount
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ====================================================================== 统计页

/** DF-07：在全屏子页展示 vm.message，避免详情/卡片夹/标签操作的失败或结果提示只有日志不可见。 */
@Composable
internal fun ScreenMessage(vm: MainViewModel) {
    val msg = vm.message ?: return
    LaunchedEffect(msg) {
        kotlinx.coroutines.delay(2500)
        if (vm.message == msg) vm.clearMessage()
    }
    Box(
        Modifier
            .fillMaxWidth()
            .background(CiyiAccentSoft)
            .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 6.dp)
    ) {
        Text(msg, fontSize = CiyiTokens.Text.body, color = CiyiInk)
    }
}

// ====================================================================== 统计页

/** 今日达标进度环：只读去重词数与有效时长，点它没有任何副作用。 */
@Composable
internal fun GoalCard(progress: DailyProgress, compensation: Compensation?) {
    val off = progress.goalOff
    val ringText = when {
        off -> "关"
        progress.goalMode == GoalMode.MINUTES -> "${StudyTime.minutesOf(progress.todaySeconds)}"
        else -> "${if (progress.activityGoalEnabled) progress.todayGoalUnits else progress.todayDistinct}"
    }
    CiyiPanelColumn {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val track = CiyiHairline
            val ring = if (progress.todayMet || off) CiyiAccent else CiyiInkSoft
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(58.dp)) {
                    val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(track, -90f, 360f, useCenter = false, style = stroke)
                    val fraction = progress.fraction
                    if (fraction > 0f) {
                        drawArc(ring, -90f, 360f * fraction, useCenter = false, style = stroke)
                    }
                }
                Text(
                    text = ringText,
                    fontSize = if (off) CiyiTokens.Text.row else CiyiTokens.Text.stat,
                    fontWeight = FontWeight.Medium,
                    color = when {
                        off -> CiyiMuted
                        progress.todayMet -> CiyiAccent
                        else -> CiyiInk
                    }
                )
            }
            Column {
                Text(
                    text = progress.goalTitle,
                    fontSize = CiyiTokens.Text.row,
                    fontWeight = FontWeight.Medium,
                    color = CiyiInk
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = progress.goalNote,
                    fontSize = CiyiTokens.Text.label,
                    lineHeight = 15.sp,
                    color = CiyiMuted
                )
                val backlogNote = backlogText(progress, compensation)
                if (backlogNote != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(backlogNote, fontSize = CiyiTokens.Text.label, lineHeight = 15.sp, color = CiyiMuted)
                }
            }
        }
    }
}

/**
 * 补偿读数：只在「近 30 天确实有欠账」或「今天真的被追加」时占一行，
 * 目标关闭或没有欠账时整行不出现，避免统计页多出一块常驻噪音。
 */
private fun backlogText(progress: DailyProgress, c: Compensation?): String? {
    if (c == null || progress.goalWords <= 0) return null
    if (c.backlogWords <= 0 && c.todayAdd <= 0) return null
    val unit = if (progress.activityGoalEnabled) "单位" else "个"
    val head = if (c.todayAdd > 0) "漏学补偿今天多学 ${c.todayAdd} $unit" else "漏学补偿未追加"
    val debt = "近 ${Backlog.WINDOW_DAYS} 天欠 ${c.backlogWords} $unit（${c.owedDays} 天）"
    val tail = when {
        progress.goalMode == GoalMode.MINUTES -> " · 时长档下不影响打卡"
        c.strict && c.todayAdd > 0 -> " · 已计入今天 ${progress.todayTargetWords} $unit 的打卡目标"
        else -> ""
    }
    return "$head · $debt$tail"
}

/** 连续天数：当前 / 最长，加一条近 14 天打卡条，漏天可点按补签。 */
@Composable
internal fun StreakCard(
    progress: DailyProgress,
    onMakeup: (Long) -> Unit,
    onUnmakeup: (Long) -> Unit,
    showBest: Boolean,
    showQuota: Boolean
) {
    CiyiPanelColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("连续天数", fontSize = CiyiTokens.Text.body, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.weight(1f))
            if (showBest) Text("最长 ${progress.bestStreak} 天", fontSize = CiyiTokens.Text.caption, color = CiyiMuted)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${progress.streak}",
                fontSize = CiyiTokens.Text.hero,
                fontWeight = FontWeight.Medium,
                color = if (progress.streak > 0) CiyiAccent else CiyiInk
            )
            Spacer(Modifier.width(9.dp))
            Text("当前连续\n天", fontSize = CiyiTokens.Text.tag, lineHeight = 12.sp, color = CiyiMuted)
            Spacer(Modifier.weight(1f))
            Text(
                text = if (progress.todayChecked) "今天已打卡" else "今天还没打卡",
                fontSize = CiyiTokens.Text.caption,
                color = if (progress.todayChecked) CiyiAccent else CiyiMuted
            )
        }
        if (showQuota) {
            Spacer(Modifier.height(8.dp))
            Text("本月补签还能用 ${progress.makeupsLeft} / ${progress.makeupQuota} 次",
                fontSize = CiyiTokens.Text.footnote, color = CiyiInkSoft)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "左右滑动查看全部日期",
            color = CiyiInkSoft,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            progress.cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { cell ->
                        CheckDay(Modifier.width(56.dp), cell, progress, onMakeup, onUnmakeup)
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${cellLabel(progress.cells.firstOrNull()?.epochDay)} — 今天",
                style = MaterialTheme.typography.bodySmall,
                color = CiyiInkSoft
            )
            Text(
                "实心 = 达标 · 描边 = 补签 · 浅色 = 学过没达标",
                style = MaterialTheme.typography.bodySmall,
                color = CiyiInkSoft
            )
        }
    }
}

@Composable
private fun CheckDay(
    modifier: Modifier,
    cell: DayCell,
    progress: DailyProgress,
    onMakeup: (Long) -> Unit,
    onUnmakeup: (Long) -> Unit
) {
    val canMakeup = cell.mark == DayMark.PARTIAL || cell.mark == DayMark.EMPTY
    val clickable = (canMakeup && progress.makeupsLeft > 0) || cell.mark == DayMark.MAKEUP
    val fill = when (cell.mark) {
        DayMark.MET -> CiyiAccent
        DayMark.MAKEUP -> CiyiAccentSoft
        DayMark.PARTIAL -> CiyiAccent.copy(alpha = 0.22f)
        DayMark.EMPTY -> CiyiHairline
        DayMark.FUTURE -> CiyiHairline.copy(alpha = 0.4f)
    }
    Box(
        modifier
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .semantics {
                contentDescription = "${java.time.LocalDate.ofEpochDay(cell.epochDay)}，${when (cell.mark) {
                    DayMark.MET -> "已达标"
                    DayMark.MAKEUP -> "已补签，点击取消补签"
                    DayMark.PARTIAL -> "已学习未达标" + if (clickable) "，点击补签" else ""
                    DayMark.EMPTY -> "未学习" + if (clickable) "，点击补签" else ""
                    DayMark.FUTURE -> "未来日期"
                }}"
            }
            .clip(RoundedCornerShape(4.dp))
            .background(fill)
            .then(
                if (cell.mark == DayMark.MAKEUP) {
                    Modifier.border(1.5.dp, CiyiAccent, RoundedCornerShape(4.dp))
                } else Modifier
            )
            .then(if (clickable) Modifier.clickable(role = Role.Button) {
                if (cell.mark == DayMark.MAKEUP) onUnmakeup(cell.epochDay) else onMakeup(cell.epochDay)
            } else Modifier)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            val date = java.time.LocalDate.ofEpochDay(cell.epochDay)
            val ink = if (cell.mark == DayMark.MET) CiyiBg else CiyiInk
            Text("${date.monthValue}/${date.dayOfMonth}", color = ink, style = MaterialTheme.typography.bodySmall)
            Text(when (cell.mark) {
                DayMark.MET -> "达标"
                DayMark.MAKEUP -> "补签"
                DayMark.PARTIAL -> "未达标"
                DayMark.EMPTY -> "未学"
                DayMark.FUTURE -> "未来"
            }, color = ink, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun cellLabel(epochDay: Long?): String =
    epochDay?.let { monthDay(it) } ?: ""

/** 业务日序号换成本地月日，只用于展示。 */
private fun monthDay(epochDay: Long?): String {
    if (epochDay == null) return ""
    val date = java.time.LocalDate.ofEpochDay(epochDay)
    return "${date.monthValue}月${date.dayOfMonth}日"
}

internal val MetricHorizontalPadding = 14.dp

/*
 * 规格常量而非 TextStyle：Text() 的参数形式会把字号/字距合并到 LocalTextStyle 基础样式上，
 * 抽成独立 TextStyle 会丢掉基础的行高，默认字号下标题与单位的高度会整体缩短。
 */
internal val MetricLabelFontSize = CiyiTokens.Text.label
internal val MetricLabelLetterSpacing = 0.6.sp
internal val MetricUnitFontSize = CiyiTokens.Text.tag

@Composable
internal fun Metric(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    CiyiPanelColumn(modifier = modifier, fillWidth = false, contentPaddingHorizontal = MetricHorizontalPadding) {
        Text(label, fontSize = MetricLabelFontSize, color = CiyiMuted, letterSpacing = MetricLabelLetterSpacing)
        Spacer(Modifier.height(6.dp))
        Text(value, fontSize = CiyiTokens.Text.metric, fontWeight = FontWeight.Medium, color = CiyiInk)
        Spacer(Modifier.height(3.dp))
        Text(unit, fontSize = MetricUnitFontSize, color = CiyiMuted)
    }
}

@Composable
internal fun Forecast(forecast: List<DayCount>) {
    if (forecast.isEmpty()) return
    val max = forecast.maxOf { it.count }.coerceAtLeast(1)
    CiyiPanelColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("未来 7 天到期", fontSize = CiyiTokens.Text.body, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.weight(1f))
            Text("共 ${forecast.sumOf { it.count }} 词", fontSize = CiyiTokens.Text.caption, color = CiyiMuted)
        }
        Spacer(Modifier.height(12.dp))
        val dayWidth = CiyiTokens.Size.touchTarget * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            forecast.forEachIndexed { i, day ->
                Column(
                    Modifier.width(dayWidth),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("${day.count}", fontSize = CiyiTokens.Text.tag, color = CiyiMuted)
                    Spacer(Modifier.height(3.dp))
                    val h = if (day.count <= 0) 3.dp else (6 + 42 * day.count / max).dp
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(h)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (i == 0) CiyiAccent else CiyiAccent.copy(alpha = 0.45f)
                            )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (i == 0) "今天" else dayLabel(day.dayStart),
                        fontSize = CiyiTokens.Text.micro,
                        color = if (i == 0) CiyiAccent else CiyiMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text("今天含已逾期词；按当前词库与核心词设置计算。", fontSize = CiyiTokens.Text.micro, color = CiyiMuted)
    }
}

@Composable
internal fun GradeBar(label: String, count: Int, total: Int, color: Color) {
    val fraction = if (total > 0) count.toFloat() / total else 0f
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("$count", color = CiyiInk, style = MaterialTheme.typography.bodyMedium)
        }
        Box(
            Modifier.fillMaxWidth().height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(CiyiHairline.copy(alpha = 0.8f))
        ) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(color)
            )
        }
    }
}

// ====================================================================== 搜索页

@Composable
fun SearchScreen(vm: MainViewModel, onBack: () -> Unit, onOpenWord: (Long) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        vm.loadRecentHits()
    }
    val openHit: (Long) -> Unit = { id ->
        vm.recordSearch(vm.searchQuery)
        onOpenWord(id)
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        ScreenHeader("搜索词条", "单词或中文释义", onBack)
        OutlinedTextField(
            value = vm.searchQuery,
            onValueChange = { vm.updateSearchQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CiyiTokens.Spacing.gutterTight, vertical = 12.dp)
                .focusRequester(focus),
            placeholder = { Text("例如 abandon 或 放弃", fontSize = CiyiTokens.Text.row, color = CiyiMuted) },
            leadingIcon = { SearchIcon(Modifier.size(18.dp), CiyiMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.recordSearch(vm.searchQuery) })
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CiyiTokens.Spacing.gutter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("全部词库", fontSize = CiyiTokens.Text.body, color = CiyiInkSoft)
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = vm.searchAllBanks,
                onCheckedChange = { vm.toggleSearchScope() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CiyiBg,
                    checkedTrackColor = CiyiAccent
                )
            )
            Spacer(Modifier.weight(1f))
            if (vm.searchQuery.isNotBlank()) {
                Text(
                    if (vm.searching) "搜索中…" else "${vm.searchResults.size} 条结果",
                    fontSize = CiyiTokens.Text.label,
                    color = CiyiMuted
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline.copy(alpha = 0.7f))
        when {
            vm.searchQuery.isBlank() -> Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (vm.searchHistory.isNotEmpty()) {
                    Column(Modifier.padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("搜索历史", fontSize = CiyiTokens.Text.label, color = CiyiMuted, letterSpacing = 1.2.sp)
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { vm.clearSearchHistory() },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) { Text("清空", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted) }
                        }
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            vm.searchHistory.forEach { q ->
                                CiyiChoiceChip(
                                    label = q,
                                    selected = false,
                                    role = Role.Button,
                                    selectable = false,
                                    onClick = { vm.updateSearchQuery(q) }
                                )
                            }
                        }
                    }
                }
                if (vm.recentHits.isNotEmpty()) {
                    Text(
                        "最近查看",
                        fontSize = CiyiTokens.Text.label,
                        color = CiyiMuted,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(start = CiyiTokens.Spacing.gutter, top = 8.dp, bottom = 4.dp)
                    )
                    vm.recentHits.forEach { hit ->
                        SearchRow(hit, onClick = { openHit(hit.word.id) })
                    }
                }
                if (vm.searchHistory.isEmpty() && vm.recentHits.isEmpty()) {
                    HintBlock(
                        "输入单词前缀，或中文释义中的词。\n结果按精确、前缀、包含的顺序排列。",
                        Modifier.fillMaxWidth().padding(vertical = 48.dp)
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
            vm.searchResults.isEmpty() && !vm.searching -> HintBlock(
                "没有找到「${vm.searchQuery}」",
                Modifier.weight(1f)
            )
            else -> LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                items(vm.searchResults, key = { it.word.id }) { hit ->
                    SearchRow(hit, onClick = { openHit(hit.word.id) })
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SearchRow(hit: SearchHit, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                hit.word.headword,
                fontSize = CiyiTokens.Text.title,
                fontWeight = FontWeight.Medium,
                color = CiyiInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StateTag(hit.state)
            Spacer(Modifier.width(8.dp))
            Text(hit.bankName, fontSize = CiyiTokens.Text.tag, color = CiyiMuted)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = listOf(hit.word.pos, hit.word.displayMeaning).filter { it.isNotBlank() }.joinToString(" "),
            fontSize = CiyiTokens.Text.body,
            color = CiyiInkSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    HorizontalDivider(
        thickness = 0.7.dp,
        color = CiyiHairline.copy(alpha = 0.6f),
        modifier = Modifier.padding(start = CiyiTokens.Spacing.gutter, end = 22.dp)
    )
}

@Composable
private fun StateTag(state: Int) {
    if (state == 0) {
        CiyiTag(stateLabel(state), CiyiMuted, CiyiHairline.copy(alpha = 0.6f), fontSize = CiyiTokens.Text.micro)
    } else {
        CiyiTag(stateLabel(state), CiyiAccent, CiyiAccentSoft, fontSize = CiyiTokens.Text.micro)
    }
}

// ====================================================================== 卡片夹

@Composable
fun FoldersScreen(vm: MainViewModel, onBack: () -> Unit, onOpenFolder: (Long) -> Unit) {
    LaunchedEffect(Unit) { vm.refreshFolders() }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CardFolder?>(null) }
    var deleting by remember { mutableStateOf<CardFolder?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        ScreenHeader(
            "卡片夹",
            "${vm.folders.size} 个夹 · 共 ${vm.folderItemCount} 词 · 独立于词库",
            onBack
        )
        ScreenMessage(vm)
        LazyColumn(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(top = 4.dp)
        ) {
            items(vm.folders, key = { it.id }) { folder ->
                FolderRow(
                    folder = folder,
                    onClick = { onOpenFolder(folder.id) },
                    onRename = { renaming = folder },
                    onSetDefault = { vm.setDefaultFolder(folder.id) },
                    onDelete = { deleting = folder }
                )
            }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CiyiTokens.Size.touchTarget)
                        .clickable { creating = true }
                        .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("＋", fontSize = CiyiTokens.Text.stat, color = CiyiAccent)
                    Spacer(Modifier.width(12.dp))
                    Text("新建卡片夹", fontSize = CiyiTokens.Text.section, color = CiyiAccent)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "长按刷词卡片拿起后松手在「卡片夹」区域 → 放入默认夹；悬停片刻可选其他夹。",
                    fontSize = CiyiTokens.Text.footnote,
                    lineHeight = 17.sp,
                    color = CiyiMuted,
                    modifier = Modifier.padding(horizontal = CiyiTokens.Spacing.gutter)
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (creating) {
        FolderNameDialog(title = "新建卡片夹", initial = "", onDismiss = { creating = false }) {
            vm.createFolder(it)
            creating = false
        }
    }
    renaming?.let { folder ->
        FolderNameDialog(title = "重命名", initial = folder.name, onDismiss = { renaming = null }) {
            vm.renameFolder(folder.id, it)
            renaming = null
        }
    }
    deleting?.let { folder ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text("删除「${folder.name}」？", fontSize = CiyiTokens.Text.screenTitle, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    if (folder.isDefault) "这是默认卡片夹，先把另一个夹设为默认再删除。"
                    else "只移除 ${folder.count} 个单词与这个夹的归属关系，单词本身和学习进度都不受影响。",
                    fontSize = CiyiTokens.Text.row,
                    lineHeight = 20.sp,
                    color = CiyiInkSoft
                )
            },
            confirmButton = {
                if (!folder.isDefault) {
                    TextButton(onClick = {
                        vm.deleteFolder(folder.id)
                        deleting = null
                    }) { Text("删除", color = CiyiWarn, fontSize = CiyiTokens.Text.control) }
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(if (folder.isDefault) "知道了" else "取消", color = CiyiInkSoft, fontSize = CiyiTokens.Text.control)
                }
            }
        )
    }
}

@Composable
private fun FolderRow(
    folder: CardFolder,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clickable(onClick = onClick)
            .padding(start = CiyiTokens.Spacing.gutter, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    folder.name,
                    fontSize = CiyiTokens.Text.title,
                    fontWeight = FontWeight.Medium,
                    color = CiyiInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (folder.isDefault) {
                    Spacer(Modifier.width(8.dp))
                    CiyiTag("默认", CiyiAccent, CiyiAccent.copy(alpha = 0.14f), fontSize = CiyiTokens.Text.caption)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text("${folder.count} 词", fontSize = CiyiTokens.Text.body, color = CiyiMuted)
        }
        if (!folder.isDefault) {
            IconTap(onClick = onSetDefault, label = "设为默认") {
                StarIcon(Modifier.size(18.dp), CiyiMuted, filled = false)
            }
        }
        IconTap(onClick = onRename, label = "重命名") { PencilIcon(Modifier.size(17.dp), CiyiMuted) }
        IconTap(onClick = onDelete, label = "删除") {
            TrashIcon(Modifier.size(17.dp), if (folder.isDefault) CiyiMuted.copy(alpha = 0.35f) else CiyiMuted)
        }
    }
    HorizontalDivider(
        thickness = 0.7.dp,
        color = CiyiHairline.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = CiyiTokens.Spacing.gutter)
    )
}

@Composable
private fun FolderNameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = CiyiTokens.Text.screenTitle, fontWeight = FontWeight.Medium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24) },
                singleLine = true,
                placeholder = { Text("例如：易混词、考前过一遍", fontSize = CiyiTokens.Text.row, color = CiyiMuted) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }) {
                Text("确定", color = CiyiAccent, fontSize = CiyiTokens.Text.control)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = CiyiInkSoft, fontSize = CiyiTokens.Text.control) }
        }
    )
}

@Composable
fun FolderWordsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenWord: (Long) -> Unit,
    onStartSession: (CardFolder) -> Unit,
    onStartSpelling: (CardFolder) -> Unit
) {
    LaunchedEffect(vm.openFolderId) { vm.loadFolderWords() }
    val folder = vm.folders.firstOrNull { it.id == vm.openFolderId }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        ScreenHeader(
            folder?.name ?: "卡片夹",
            (if (vm.folderAllBanks) "全部词库" else (vm.currentBank?.name ?: "当前词库")) +
                " · ${vm.folderWords.size} 词",
            onBack
        )
        ScreenMessage(vm)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("只看当前词库", fontSize = CiyiTokens.Text.row, color = CiyiInkSoft)
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = !vm.folderAllBanks,
                onCheckedChange = { vm.toggleFolderScope() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CiyiBg,
                    checkedTrackColor = CiyiAccent,
                    uncheckedThumbColor = CiyiMuted,
                    uncheckedTrackColor = CiyiSurface
                )
            )
            Spacer(Modifier.weight(1f))
            if (folder != null && vm.folderWords.isNotEmpty()) {
                Box(
                    Modifier
                        .heightIn(min = CiyiTokens.Size.touchTarget)
                        .clip(RoundedCornerShape(100.dp))
                        .background(CiyiAccent)
                        .clickable { onStartSession(folder) }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) { Text("开一轮专项刷词", fontSize = CiyiTokens.Text.bodyLg, color = CiyiBg) }
            }
        }
        if (folder != null && vm.folderWords.isNotEmpty()) {
            TextButton(onClick = { onStartSpelling(folder) }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("在这个夹里练拼写", color = CiyiAccent)
            }
        }
        when {
            vm.folderLoading && vm.folderWords.isEmpty() ->
                HintBlock("载入中…", Modifier.weight(1f).fillMaxWidth())
            vm.folderWords.isEmpty() ->
                HintBlock(
                    "这个夹还是空的。刷词时长按卡片拿起，松手在「卡片夹」区域即可放入；词条详情里也有按钮。",
                    Modifier.weight(1f).fillMaxWidth()
                )
            else -> LazyColumn(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                items(vm.folderWords, key = { it.word.id }) { hit ->
                    FolderWordRow(
                        hit = hit,
                        showBank = vm.folderAllBanks,
                        onClick = { onOpenWord(hit.word.id) },
                        onRemove = { folder?.let { vm.removeFromFolder(hit.word.id, hit.word.headword, it.id) } }
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun FolderWordRow(hit: SearchHit, showBank: Boolean, onClick: () -> Unit, onRemove: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clickable(onClick = onClick)
            .padding(start = CiyiTokens.Spacing.gutter, end = 8.dp, top = 11.dp, bottom = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                hit.word.headword,
                fontSize = CiyiTokens.Text.title,
                fontWeight = FontWeight.Medium,
                color = CiyiInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StateTag(hit.state)
            if (showBank && hit.bankName.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(hit.bankName, fontSize = CiyiTokens.Text.footnote, color = CiyiMuted)
            }
            IconTap(onClick = onRemove, label = "移出卡片夹 ${hit.word.headword}") {
                CloseIcon(Modifier.size(16.dp), CiyiMuted)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = listOf(hit.word.pos, hit.word.displayMeaning).filter { it.isNotBlank() }.joinToString(" "),
            fontSize = CiyiTokens.Text.body,
            color = CiyiInkSoft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    HorizontalDivider(
        thickness = 0.7.dp,
        color = CiyiHairline.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = CiyiTokens.Spacing.gutter)
    )
}

// ====================================================================== 词条详情

@Composable
fun WordDetailScreen(
    vm: MainViewModel,
    lexiconId: Long,
    onBack: () -> Unit
) {
    LaunchedEffect(lexiconId) { vm.openWord(lexiconId) }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        ScreenHeader("词条详情", "共享进度 · 所有包含这个词的词库", onBack)
        ScreenMessage(vm)
        val d = vm.wordDetail
        if (d == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (vm.detailLoading) "载入中…" else "词条不存在",
                    fontSize = CiyiTokens.Text.bodyLg,
                    color = CiyiMuted
                )
            }
        } else {
            DetailBody(vm, d)
        }
    }
}

@Composable
fun FolderMembershipDialog(vm: MainViewModel, wordId: Long, headword: String, onDismiss: () -> Unit) {
    var membership by remember(wordId) { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(wordId, vm.folders) {
        vm.foldersOfWord(wordId) { membership = it }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        title = { Text("「$headword」的卡片夹", fontSize = CiyiTokens.Text.stat) },
        text = {
            Column {
            vm.message?.let { msg ->
                Text(msg, fontSize = CiyiTokens.Text.footnote, color = CiyiWarn, modifier = Modifier.padding(bottom = 6.dp))
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(vm.folders, key = { it.id }) { folder ->
                    val included = membership?.contains(folder.id) == true
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(folder.name + if (folder.isDefault) " · 默认" else "",
                            color = CiyiInk, modifier = Modifier.weight(1f))
                        TextButton(enabled = membership != null, onClick = {
                            if (included) vm.removeFromFolder(wordId, headword, folder.id)
                            else vm.addToFolder(wordId, headword, folder.id)
                        }) { Text(if (included) "移出卡片夹" else "放入卡片夹", color = CiyiAccent) }
                    }
                }
            }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成", color = CiyiAccent) } }
    )
}

@Composable
private fun BookmarkChip(bookmarked: Boolean, onToggle: () -> Unit) {
    CiyiChoiceChip(
        label = if (bookmarked) "已放入" else "放入卡片夹",
        selected = bookmarked,
        role = Role.Button,
        selectable = false,
        icon = { StarIcon(Modifier.size(15.dp), if (bookmarked) CiyiAccent else CiyiInkSoft, filled = bookmarked) },
        onClick = onToggle
    )
}

@Composable
private fun DetailBody(vm: MainViewModel, d: WordDetail) {
    val word = d.word
    val hasPersonalContent = word.personal?.let {
        it.meaning != null || it.example != null || it.exampleZh != null || it.mnemonic != null || it.note.isNotBlank()
    } == true
    var showFolders by remember(word.id) { mutableStateOf(false) }
    if (showFolders) {
        FolderMembershipDialog(vm, word.id, word.headword) { showFolders = false }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                word.headword,
                fontSize = CiyiTokens.Text.display,
                fontWeight = FontWeight.Medium,
                color = CiyiInk,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            BookmarkChip(d.folderIds.isNotEmpty()) { showFolders = true }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (word.phonetic.isNotBlank()) {
                Text(word.phonetic, fontSize = CiyiTokens.Text.control, color = CiyiInkSoft, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            }
            if (word.phonetic.isNotBlank() && vm.tts.status != com.ciyi.app.data.TtsSpeaker.Status.UNAVAILABLE) {
                Spacer(Modifier.width(10.dp))
            }
            if (vm.tts.status != com.ciyi.app.data.TtsSpeaker.Status.UNAVAILABLE) {
                Box(
                    Modifier
                        .size(CiyiTokens.Size.touchTarget)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { vm.speakWord(word.headword) }
                        .semantics { contentDescription = "朗读 ${word.headword}" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(32.dp)
                            .clip(CircleShape)
                            .background(if (vm.tts.speaking) CiyiAccentSoft else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        SpeakerIcon(
                            Modifier.size(19.dp),
                            if (vm.tts.speaking) CiyiAccent
                            else if (vm.tts.status == com.ciyi.app.data.TtsSpeaker.Status.INIT) CiyiMuted.copy(alpha = 0.5f)
                            else CiyiMuted
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            StateTag(d.state)
        }
        TextButton(onClick = { vm.openPersonalEditor(word.id) }) { Text("修订与笔记", color = CiyiAccent) }
        if (hasPersonalContent) {
            Text("个人修订 / 笔记", fontSize = CiyiTokens.Text.footnote, color = CiyiAccent)
        }
        Spacer(Modifier.height(14.dp))
        if (word.pos.isNotBlank() || word.displayMeaning.isNotBlank()) {
            Text(
                text = listOf(word.pos, remember(word.displayMeaning) { MeaningLayout.format(word.displayMeaning) })
                    .filter { it.isNotBlank() }.joinToString(" "),
                fontSize = CiyiTokens.Text.screenTitle,
                lineHeight = 26.sp,
                color = CiyiInk
            )
        }
        if (word.displayExample.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Text(word.displayExample, fontSize = CiyiTokens.Text.control, lineHeight = 22.sp, color = CiyiInkSoft)
        }
        if (word.displayExampleZh.isNotBlank()) {
            Spacer(Modifier.height(if (word.displayExample.isNotBlank()) 4.dp else 18.dp))
            Text(word.displayExampleZh, fontSize = CiyiTokens.Text.row, lineHeight = 21.sp, color = CiyiMuted)
        }
        if (word.displayMnemonic.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            CiyiPanelColumn(radius = CiyiTokens.Radius.medium, contentPaddingVertical = CiyiTokens.Spacing.cardVCompact, background = CiyiAccentSoft) {
                Text("助记", fontSize = CiyiTokens.Text.tag, color = CiyiAccent, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(word.displayMnemonic, fontSize = CiyiTokens.Text.bodyLg, lineHeight = 19.sp, color = CiyiInkSoft)
            }
        }

        if (word.personalNote.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Text("个人笔记", fontSize = CiyiTokens.Text.footnote, color = CiyiAccent)
            Spacer(Modifier.height(6.dp))
            Text(word.personalNote, fontSize = CiyiTokens.Text.control, lineHeight = 22.sp, color = CiyiInkSoft)
        }
        Spacer(Modifier.height(18.dp))
        OriginalContentPanel(word)

        Spacer(Modifier.height(22.dp))
        Text("学习进度", fontSize = CiyiTokens.Text.label, color = CiyiMuted, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(8.dp))
        CiyiPanelColumn(contentPaddingVertical = CiyiTokens.Spacing.cardVFlat) {
            DetailLine("状态", stateLabel(d.state))
            DetailLine("复习间隔", if (d.intervalDays <= 0) "—" else "${d.intervalDays} 天")
            DetailLine("累计复习", "${d.reps} 次")
            DetailLine("遗忘次数", "${d.lapses} 次")
            DetailLine("难度系数", String.format(Locale.US, "%.2f", d.ease))
            DetailLine("下次到期", if (d.dueAt <= 0L) "—" else fmtDate(d.dueAt, "MM-dd HH:mm"))
            DetailLine("最近复习", if (d.lastReviewAt <= 0L) "—" else fmtDate(d.lastReviewAt, "yyyy-MM-dd HH:mm"))
        }
        if (d.lapses >= 8) {
            Spacer(Modifier.height(8.dp))
            Text(
                "这个词已遗忘 ${d.lapses} 次，可在「难词处理」中降低难度或重置。",
                fontSize = CiyiTokens.Text.label,
                lineHeight = 16.sp,
                color = CiyiWarn
            )
        }
        if (d.senseRecalls.isNotEmpty() || d.manualRecalls.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("语境回忆", fontSize = CiyiTokens.Text.label, color = CiyiMuted, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(8.dp))
            val defBySense = d.word.senses.associate { it.id to it.definition }
            if (d.senseRecalls.isNotEmpty()) {
                CiyiPanelColumn(contentPaddingVertical = CiyiTokens.Spacing.cardVFlat) {
                    d.senseRecalls.forEach { stat ->
                        val def = defBySense[stat.senseId]?.takeIf { it.isNotBlank() } ?: "（义项已删除）"
                        DetailLine(def, "回忆 ${stat.count} 次 · 最近 ${fmtDate(stat.lastAt, "MM-dd HH:mm")}")
                    }
                }
            }
            if (d.manualRecalls.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("手动标记", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted)
                Spacer(Modifier.height(4.dp))
                CiyiPanelColumn(contentPaddingVertical = CiyiTokens.Spacing.cardVFlat) {
                    d.manualRecalls.forEach { rec ->
                        val def = defBySense[rec.senseId]?.takeIf { it.isNotBlank() } ?: "（义项已删除）"
                        ManualRecallRow(def, fmtDate(rec.at, "MM-dd HH:mm"), onDelete = { vm.deleteManualRecall(rec.eventKey) })
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("所属词库", fontSize = CiyiTokens.Text.label, color = CiyiMuted, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            d.banks.joinToString(" · ") { it.second },
            fontSize = CiyiTokens.Text.bodyLg,
            lineHeight = 20.sp,
            color = CiyiInkSoft
        )

        Spacer(Modifier.height(18.dp))
        TagSection(vm, d)

        if (d.logs.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("最近评分", fontSize = CiyiTokens.Text.label, color = CiyiMuted, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(6.dp))
            d.logs.forEach { log -> LogLine(log) }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "词条内容与学习进度按单词全局共享；不同词库中的同一个词进度一致。",
            fontSize = CiyiTokens.Text.caption,
            lineHeight = 16.sp,
            color = CiyiMuted
        )
    }
}

@Composable
private fun TagSection(vm: MainViewModel, d: WordDetail) {
    val word = d.word
    var adding by remember(word.id) { mutableStateOf(false) }
    var draft by remember(word.id) { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("标签", fontSize = CiyiTokens.Text.label, color = CiyiMuted, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
        if (!adding) {
            TextButton(
                onClick = { adding = true },
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                    .semantics { contentDescription = "添加标签" },
                shape = RoundedCornerShape(CiyiTokens.Radius.small)
            ) { Text("+ 添加", fontSize = CiyiTokens.Text.control, color = CiyiAccent) }
        }
    }
    Spacer(Modifier.height(6.dp))
    if (d.tags.isEmpty() && !adding) {
        Text(
            "暂无标签，可给这个词打上「易混」「高频」等自定义标记。",
            fontSize = CiyiTokens.Text.footnote, lineHeight = 16.sp, color = CiyiMuted
        )
    }
    if (d.tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            d.tags.forEach { tag -> TagChip(tag = tag, onRemove = { vm.removeWordTag(tag) }) }
        }
    }
    if (adding) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 24) draft = it },
                placeholder = { Text("标签名", fontSize = CiyiTokens.Text.control) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = { vm.addWordTag(draft); draft = ""; adding = false },
                enabled = draft.isNotBlank(),
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
            ) { Text("添加", color = CiyiAccent, fontSize = CiyiTokens.Text.control) }
            TextButton(
                onClick = { adding = false; draft = "" },
                modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
            ) { Text("取消", color = CiyiMuted, fontSize = CiyiTokens.Text.control) }
        }
    }
}

/** 可移除的词级标签胶囊：整颗点击即删除，48dp 触控高度、token 配色。 */
@Composable
private fun TagChip(tag: String, onRemove: () -> Unit) {
    val shape = RoundedCornerShape(CiyiTokens.Radius.pill)
    Row(
        Modifier
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(shape)
            .background(CiyiAccentSoft)
            .clickable(role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = "移除标签：$tag" }
            .border(CiyiTokens.Size.hairline, CiyiHairline, shape)
            .padding(horizontal = CiyiTokens.Spacing.lg, vertical = CiyiTokens.Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(tag, fontSize = CiyiTokens.Text.control, color = CiyiInk)
        Spacer(Modifier.width(6.dp))
        Text("✕", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted)
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(label, fontSize = CiyiTokens.Text.subbody, color = CiyiMuted, modifier = Modifier.width(74.dp))
        Text(value, fontSize = CiyiTokens.Text.bodyLg, color = CiyiInk)
    }
}
@Composable
private fun ManualRecallRow(definition: String, time: String, onDelete: () -> Unit) {
    Row(
        Modifier.heightIn(min = CiyiTokens.Size.touchTarget).padding(horizontal = CiyiTokens.Spacing.gutterTight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(definition, fontSize = CiyiTokens.Text.bodyLg, color = CiyiInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("手动 · $time", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted)
        }
        TextButton(
            onClick = onDelete,
            modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                .semantics { contentDescription = "删除手动回忆：${definition.take(20)}" },
            shape = RoundedCornerShape(CiyiTokens.Radius.small)
        ) { Text("删除", fontSize = CiyiTokens.Text.control, color = CiyiWarn) }
    }
}

@Composable
private fun LogLine(log: WordLog) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(fmtDate(log.at, "MM-dd HH:mm"), fontSize = CiyiTokens.Text.footnote, color = CiyiMuted, modifier = Modifier.width(90.dp))
        Text(
            when (log.grade) {
                1 -> "生词"
                3 -> "模糊"
                else -> "熟词"
            },
            fontSize = CiyiTokens.Text.subbody,
            color = when (log.grade) {
                1 -> CiyiWarn
                3 -> CiyiHard
                else -> CiyiAccent
            }
        )
    }
}

// ====================================================================== 难词页

@Composable
fun LeechScreen(vm: MainViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadLeeches() }
    var pendingReset by remember { mutableStateOf<LeechWord?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        ScreenHeader(
            "难词处理",
            "遗忘 ≥ ${MainViewModel.LEECH_MIN_LAPSES} 次 · 共 ${vm.leeches.size} 个",
            onBack
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 8.dp)
        ) {
            Text(
                "降低难度：难度系数 -0.25，间隔改为 1 天并立即到期。\n" +
                    "重置：清除该词进度，回到新词状态。\n" +
                    "忽略：从列表隐藏，可随时恢复。",
                fontSize = CiyiTokens.Text.label,
                lineHeight = 17.sp,
                color = CiyiMuted
            )
            if (vm.ignoredLeechCount > 0) {
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = { vm.clearIgnoredLeeches() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text("已忽略 ${vm.ignoredLeechCount} 个 · 恢复", fontSize = CiyiTokens.Text.footnote, color = CiyiAccent)
                }
            }
        }
        HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline.copy(alpha = 0.7f))
        when {
            vm.leechLoading && vm.leeches.isEmpty() -> HintBlock("正在统计…", Modifier.weight(1f))
            vm.leeches.isEmpty() -> HintBlock(
                "当前词库没有难词。\n遗忘次数达到 ${MainViewModel.LEECH_MIN_LAPSES} 次后会出现在这里。",
                Modifier.weight(1f)
            )
            else -> LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                items(vm.leeches, key = { it.word.id }) { item ->
                    LeechRow(
                        item = item,
                        onSoften = { vm.softenLeech(item) },
                        onReset = { pendingReset = item },
                        onIgnore = { vm.ignoreLeech(item) }
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
    pendingReset?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text("重置「${item.word.headword}」？", fontSize = CiyiTokens.Text.screenTitle, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "将清除该词的复习进度，重新作为新词学习。复习历史会保留在复习记录中。",
                    fontSize = CiyiTokens.Text.row,
                    lineHeight = 20.sp,
                    color = CiyiInkSoft
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetLeech(item)
                    pendingReset = null
                }) { Text("重置", color = CiyiWarn, fontSize = CiyiTokens.Text.control) }
            },
            dismissButton = {
                TextButton(onClick = { pendingReset = null }) {
                    Text("取消", color = CiyiInkSoft, fontSize = CiyiTokens.Text.control)
                }
            }
        )
    }
}

/**
 * 1.28.2 智能集合：主视图列出六个动态集合（命中数 + 口径说明），点开进入该集合的词表。
 * 全部实时计算，不入库、不进备份；与当前词库、只看核心词口径一致。
 */
@Composable
fun SmartCollectionsScreen(vm: MainViewModel, onBack: () -> Unit, onOpenWord: (Long) -> Unit) {
    val selected = vm.openSmartCollection
    if (selected != null) {
        LaunchedEffect(selected) { vm.openCollection(selected) }
        CollectionWords(vm, selected, onBack = { vm.closeCollection() }, onOpenWord = onOpenWord)
        return
    }
    LaunchedEffect(Unit) { vm.loadSmartCollections() }
    Column(Modifier.fillMaxSize().background(CiyiBg)) {
        ScreenHeader("智能集合", (vm.currentBank?.name ?: "当前词库") + " · 按学习状态自动归拢", onBack)
        if (vm.smartCollectionsLoading && vm.smartCollections.isEmpty()) {
            HintBlock("正在统计…", Modifier.weight(1f).fillMaxWidth())
        } else {
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = CiyiTokens.Spacing.gutter)
            ) {
                items(vm.smartCollections, key = { it.kind }) { view ->
                    CollectionCard(
                        view = view,
                        onClick = { if (view.count > 0) vm.openCollection(view.kind) }
                    )
                }
                item {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "集合内容随时变化，不复制词条、不影响复习排期；点开可逐个查看或直接跳详情。",
                        fontSize = CiyiTokens.Text.caption, lineHeight = 16.sp, color = CiyiMuted
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun CollectionCard(view: SmartCollectionView, onClick: () -> Unit) {
    val shape = RoundedCornerShape(CiyiTokens.Radius.medium)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(shape)
            .background(CiyiSurface)
            .border(CiyiTokens.Size.hairline, CiyiHairline, shape)
            .clickable(enabled = view.count > 0, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${view.label}：${view.count} 词" }
            .padding(horizontal = CiyiTokens.Spacing.lg, vertical = CiyiTokens.Spacing.cardVCompact)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(view.label, fontSize = CiyiTokens.Text.screenTitle, fontWeight = FontWeight.Medium, color = CiyiInk, modifier = Modifier.weight(1f))
            Text(
                if (view.count > 0) "${view.count} 词" else "无",
                fontSize = CiyiTokens.Text.control,
                color = if (view.count > 0) CiyiAccent else CiyiMuted
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(view.hint, fontSize = CiyiTokens.Text.footnote, lineHeight = 16.sp, color = CiyiMuted)
    }
}

@Composable
private fun CollectionWords(
    vm: MainViewModel,
    kind: SmartCollectionKind,
    onBack: () -> Unit,
    onOpenWord: (Long) -> Unit
) {
    var selectionMode by remember(kind) { mutableStateOf(false) }
    var selected by remember(kind) { mutableStateOf(setOf<Long>()) }
    var sheet by remember(kind) { mutableStateOf<BatchKind?>(null) }
    var tagDraft by remember(kind) { mutableStateOf("") }

    fun finishOp() { selected = emptySet(); selectionMode = false }

    Column(Modifier.fillMaxSize().background(CiyiBg)) {
        ScreenHeader(
            if (selectionMode) "已选 ${selected.size} 个" else SmartCollections.label(kind),
            if (selectionMode) "点选要批量操作的词" else SmartCollections.predicateHint(kind),
            onBack = { if (selectionMode) { selectionMode = false; selected = emptySet() } else onBack() }
        )
        if (!selectionMode && vm.smartCollectionWords.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = CiyiTokens.Spacing.gutter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { selectionMode = true },
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
                ) {
                    Text("多选", fontSize = CiyiTokens.Text.control, color = CiyiAccent)
                }
            }
        }
        if (selectionMode) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = CiyiTokens.Spacing.gutter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { selected = vm.smartCollectionWords.map { it.id }.toSet() }) {
                    Text("全选", fontSize = CiyiTokens.Text.control, color = CiyiAccent)
                }
                TextButton(onClick = { selected = emptySet() }) {
                    Text("清空", fontSize = CiyiTokens.Text.control, color = CiyiInkSoft)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { selectionMode = false; selected = emptySet() }) {
                    Text("退出多选", fontSize = CiyiTokens.Text.control, color = CiyiInkSoft)
                }
            }
        }
        if (vm.smartCollectionTotal > vm.smartCollectionWords.size && vm.smartCollectionWords.isNotEmpty()) {
            Text(
                "共 ${vm.smartCollectionTotal} 个，仅列前 ${vm.smartCollectionWords.size} 个；可返回首页用顶栏搜索（默认搜索当前词库，可切换全部词库）缩小范围。",
                fontSize = CiyiTokens.Text.footnote, color = CiyiMuted,
                modifier = Modifier.padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 6.dp)
            )
        }
        vm.batchUndoHint?.let { hint ->
            BatchUndoBar(hint, onUndo = { vm.undoBatch() }, onDismiss = { vm.clearBatchUndoHint() })
        }
        when {
            vm.smartCollectionWordsLoading && vm.smartCollectionWords.isEmpty() ->
                HintBlock("载入中…", Modifier.weight(1f).fillMaxWidth())
            vm.smartCollectionWords.isEmpty() ->
                HintBlock("该集合当前没有词。", Modifier.weight(1f).fillMaxWidth())
            else -> LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                items(vm.smartCollectionWords, key = { it.id }) { w ->
                    val chosen = w.id in selected
                    Row(
                        Modifier
                            .heightIn(min = CiyiTokens.Size.touchTarget)
                            .fillMaxWidth()
                            .background(if (chosen) CiyiAccentSoft else Color.Transparent)
                            .combinedClickable(
                                role = Role.Button,
                                onLongClickLabel = "多选",
                                onLongClick = { selectionMode = true; selected = selected + w.id },
                                onClick = {
                                    if (selectionMode) selected = if (chosen) selected - w.id else selected + w.id
                                    else onOpenWord(w.id)
                                }
                            )
                            .semantics {
                                contentDescription = if (selectionMode) "${if (chosen) "已选" else "未选"} ${w.headword}" else "打开 ${w.headword}"
                            }
                            .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectionMode) {
                            Text(
                                if (chosen) "☑" else "☐",
                                fontSize = CiyiTokens.Text.screenTitle,
                                color = if (chosen) CiyiAccent else CiyiMuted
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(w.headword, fontSize = CiyiTokens.Text.row, fontWeight = FontWeight.Medium, color = CiyiInk)
                            Text(
                                listOf(w.pos, w.displayMeaning).filter { it.isNotBlank() }.joinToString(" "),
                                fontSize = CiyiTokens.Text.footnote, color = CiyiInkSoft,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(if (selectionMode) 92.dp else 24.dp)) }
            }
        }
        if (selectionMode && selected.isNotEmpty()) {
            SelectionActionBar(
                count = selected.size,
                onRun = { k, tag, folder -> vm.runBatch(k, selected.toList(), tag = tag, folderId = folder, bankId = vm.currentBankId); finishOp() },
                onTag = { k -> tagDraft = ""; sheet = k },
                onFolder = { k -> sheet = k },
                onUnlink = { sheet = BatchKind.UNLINK_BANK }
            )
        }
    }

    val sheetKind = sheet
    if (sheetKind == BatchKind.TAG_ADD || sheetKind == BatchKind.TAG_REMOVE) {
        TagPickDialog(
            title = if (sheetKind == BatchKind.TAG_ADD) "添加标签到 ${selected.size} 个词" else "从 ${selected.size} 个词移除标签",
            candidates = vm.allWordTags,
            value = tagDraft,
            onValue = { tagDraft = it },
            onDismiss = { sheet = null },
            onConfirm = {
                val t = tagDraft.trim()
                if (t.isNotEmpty()) { vm.runBatch(sheetKind, selected.toList(), tag = t); finishOp() }
                sheet = null
            }
        )
    }
    if (sheetKind == BatchKind.FOLDER_ADD || sheetKind == BatchKind.FOLDER_REMOVE) {
        FolderPickDialog(
            title = if (sheetKind == BatchKind.FOLDER_ADD) "放入卡片夹" else "移出卡片夹",
            folders = vm.folders,
            onDismiss = { sheet = null },
            onPick = { id -> vm.runBatch(sheetKind, selected.toList(), folderId = id); finishOp(); sheet = null }
        )
    }
    if (sheetKind == BatchKind.UNLINK_BANK) {
        AlertDialog(
            onDismissRequest = { sheet = null },
            containerColor = CiyiBg,
            shape = RoundedCornerShape(20.dp),
            title = { Text("从当前词库移出 ${selected.size} 个词？") },
            text = { Text("只把这些词从本词库移除，词条本身与其他词库的学习进度不受影响。可撤销。") },
            confirmButton = {
                TextButton(onClick = { vm.runBatch(BatchKind.UNLINK_BANK, selected.toList(), bankId = vm.currentBankId); finishOp(); sheet = null }) {
                    Text("移出", color = CiyiWarn)
                }
            },
            dismissButton = { TextButton(onClick = { sheet = null }) { Text("取消", color = CiyiInkSoft) } }
        )
    }
}

/** 多选底部操作栏：四类批量入口 + 三个即时操作。 */
@Composable
private fun SelectionActionBar(
    count: Int,
    onRun: (BatchKind, String?, Long?) -> Unit,
    onTag: (BatchKind) -> Unit,
    onFolder: (BatchKind) -> Unit,
    onUnlink: () -> Unit
) {
    Surface(tonalElevation = 3.dp, color = CiyiSurface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp)) {
            Text("已选 $count 个词", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted, modifier = Modifier.padding(horizontal = CiyiTokens.Spacing.gutter))
            Spacer(Modifier.height(2.dp))
            FlowRow(
                Modifier.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                BarAction("加标签") { onTag(BatchKind.TAG_ADD) }
                BarAction("移标签") { onTag(BatchKind.TAG_REMOVE) }
                BarAction("放入夹") { onFolder(BatchKind.FOLDER_ADD) }
                BarAction("移夹") { onFolder(BatchKind.FOLDER_REMOVE) }
                BarAction("标已掌握") { onRun(BatchKind.MARK_KNOWN, null, null) }
                BarAction("重置进度") { onRun(BatchKind.RESET_PROGRESS, null, null) }
                BarAction("移出库", danger = true) { onUnlink() }
            }
        }
    }
}

@Composable
private fun BarAction(label: String, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)
            .semantics { contentDescription = label }
    ) { Text(label, fontSize = CiyiTokens.Text.control, color = if (danger) CiyiWarn else CiyiAccent) }
}

@Composable
private fun TagPickDialog(
    title: String,
    candidates: List<String>,
    value: String,
    onValue: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = CiyiTokens.Text.screenTitle) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { if (it.length <= 24) onValue(it) },
                    placeholder = { Text("标签名", fontSize = CiyiTokens.Text.control) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (candidates.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("已有标签", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        candidates.take(12).forEach { c ->
                            TextButton(onClick = { onValue(c) }, modifier = Modifier.heightIn(min = 40.dp)) {
                                Text(c, fontSize = CiyiTokens.Text.control, color = CiyiInkSoft)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = value.isNotBlank()) { Text("确定", color = CiyiAccent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = CiyiInkSoft) } }
    )
}

@Composable
private fun FolderPickDialog(title: String, folders: List<CardFolder>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = CiyiTokens.Text.screenTitle) },
        text = {
            if (folders.isEmpty()) Text("还没有卡片夹。", fontSize = CiyiTokens.Text.row, color = CiyiMuted)
            else Column {
                folders.forEach { f ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget)
                            .clip(RoundedCornerShape(CiyiTokens.Radius.small))
                            .clickable(role = Role.Button) { onPick(f.id) }
                            .padding(horizontal = CiyiTokens.Spacing.gutterTight, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(f.name, fontSize = CiyiTokens.Text.row, color = CiyiInk, modifier = Modifier.weight(1f))
                        if (f.isDefault) Text("默认", fontSize = CiyiTokens.Text.footnote, color = CiyiMuted)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = CiyiInkSoft) } }
    )
}

@Composable
private fun BatchUndoBar(hint: String, onUndo: () -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(CiyiInk.copy(alpha = CiyiTokens.Alpha.undoSurface))
            .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(hint, fontSize = CiyiTokens.Text.control, color = CiyiBg, modifier = Modifier.weight(1f))
        TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 40.dp)) { Text("撤销", color = CiyiBg, fontWeight = FontWeight.Medium) }
        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 40.dp)) { Text("×", color = CiyiBg) }
    }
}

@Composable
private fun LeechRow(
    item: LeechWord,
    onSoften: () -> Unit,
    onReset: () -> Unit,
    onIgnore: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.word.headword,
                fontSize = CiyiTokens.Text.title,
                fontWeight = FontWeight.Medium,
                color = CiyiInk,
                modifier = Modifier.weight(1f)
            )
            CiyiTag("遗忘 ${item.lapses} 次", CiyiWarn, CiyiWarn.copy(alpha = 0.12f),
                horizontalPadding = 8.dp)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = listOf(item.word.pos, item.word.displayMeaning).filter { it.isNotBlank() }.joinToString(" "),
            fontSize = CiyiTokens.Text.body,
            color = CiyiInkSoft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            String.format(Locale.US, "间隔 %d 天 · ease %.2f · 到期 %s", item.intervalDays, item.ease, fmtDate(item.dueAt, "MM-dd")),
            fontSize = CiyiTokens.Text.caption,
            color = CiyiMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = onSoften, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                Text("降低难度", fontSize = CiyiTokens.Text.subbody, color = CiyiAccent)
            }
            TextButton(onClick = onReset, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                Text("重置", fontSize = CiyiTokens.Text.subbody, color = CiyiWarn)
            }
            TextButton(onClick = onIgnore, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                Text("忽略", fontSize = CiyiTokens.Text.subbody, color = CiyiMuted)
            }
        }
    }
    HorizontalDivider(
        thickness = 0.7.dp,
        color = CiyiHairline.copy(alpha = 0.6f)
    )
}

// ====================================================================== 学习记录页

private sealed interface HistoryEntry {
    data class Day(val label: String) : HistoryEntry
    data class Record(val row: HistoryRow) : HistoryEntry
}

private val RECORD_GRADES = listOf(
    com.ciyi.app.core.Sm2.GRADE_AGAIN,
    com.ciyi.app.core.Sm2.GRADE_HARD,
    com.ciyi.app.core.Sm2.GRADE_GOOD
)

@Composable
fun HistoryScreen(vm: MainViewModel, onBack: () -> Unit, onOpenWord: (Long) -> Unit) {
    LaunchedEffect(Unit) { vm.refreshHistory() }
    var open by remember { mutableStateOf<HistoryRow?>(null) }
    var showBankPicker by remember { mutableStateOf(false) }
    val boundary = vm.settings.dayBoundaryHour
    val today = com.ciyi.app.core.DailyGoal.today(boundaryHour = boundary)
    val entries = remember(vm.historyRows, today, boundary) {
        buildList<HistoryEntry> {
            var previous: Long? = null
            vm.historyRows.forEach { row ->
                val day = com.ciyi.app.core.DailyGoal.epochDay(row.at, boundary)
                if (day != previous) {
                    previous = day
                    val date = java.time.LocalDate.ofEpochDay(day).toString()
                    add(HistoryEntry.Day(when (day) {
                        today -> "今天 · $date"
                        today - 1 -> "昨天 · $date"
                        else -> date
                    }))
                }
                add(HistoryEntry.Record(row))
            }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
    ) {
        ScreenHeader("学习记录",
            "按 $boundary:00 分日" + (if (vm.historyCoreOnly) " · 仅核心词" else "") + " · 点记录更正或重练", onBack)
        OutlinedTextField(
            value = vm.historyQuery,
            onValueChange = { vm.updateHistoryQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CiyiTokens.Spacing.gutterTight, vertical = 10.dp),
            placeholder = { Text("按单词或释义筛选", fontSize = CiyiTokens.Text.row, color = CiyiMuted) },
            leadingIcon = { SearchIcon(Modifier.size(18.dp), CiyiMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = CiyiTokens.Spacing.gutterTight),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RecordChip(bankFilterLabel(vm), selected = true, role = Role.Button, selectable = false) {
                showBankPicker = true
            }
            vm.historyDay?.let { day ->
                RecordChip("${java.time.LocalDate.ofEpochDay(day)} · 清除", true,
                    role = Role.Button, selectable = false) {
                    vm.selectHistoryWindow(vm.historyWindow)
                }
            }
            listOf(1 to "今天", 7 to "近 7 天", 30 to "近 30 天", 0 to "全部").forEach { (days, label) ->
                RecordChip(label, vm.historyDay == null && vm.historyWindow == days) { vm.selectHistoryWindow(days) }
            }
            RecordChip("只看改过的", vm.historyOnlyCorrected, role = Role.Checkbox) {
                vm.toggleHistoryOnlyCorrected()
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline.copy(alpha = 0.7f))
        when {
            vm.historyLoading && vm.historyRows.isEmpty() -> HintBlock("正在载入…", Modifier.weight(1f))
            vm.historyRows.isEmpty() -> HintBlock(
                if (vm.historyQuery.isBlank() && !vm.historyOnlyCorrected) {
                    "这个范围里还没有可查看的刷卡记录。\n拼写与早期版本日志仅汇总到统计，不在此列出。"
                } else {
                    "没有符合条件的记录。\n换个词库、时间范围，或清掉筛选条件。"
                },
                Modifier.weight(1f)
            )
            else -> LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                items(entries, key = {
                    when (it) {
                        is HistoryEntry.Day -> "day-${it.label}"
                        is HistoryEntry.Record -> "rec-${it.row.eventId}"
                    }
                }) { entry ->
                    when (entry) {
                        is HistoryEntry.Day -> Text(
                            entry.label,
                            fontSize = CiyiTokens.Text.label,
                            color = CiyiMuted,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(start = CiyiTokens.Spacing.gutter, top = 12.dp, bottom = 2.dp)
                        )
                        is HistoryEntry.Record -> HistoryRowItem(entry.row, onClick = { open = entry.row })
                    }
                }
                item {
                    if (vm.historyMore) {
                        TextButton(
                            onClick = { vm.loadMoreHistory() },
                            enabled = !vm.historyLoading,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)
                        ) {
                            Text(if (vm.historyLoading) "正在载入…" else "载入更早的记录",
                                fontSize = CiyiTokens.Text.body, color = CiyiAccent)
                        }
                    } else {
                        Text(
                            "共 ${vm.historyRows.size} 条 · 已显示到当前筛选的最早一条",
                            fontSize = CiyiTokens.Text.label,
                            color = CiyiMuted,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
    open?.let { row ->
        RecordDialog(
            row = row,
            vm = vm,
            onDismiss = { open = null },
            onOpenWord = {
                open = null
                onOpenWord(it)
            }
        )
    }
    if (showBankPicker) {
        BankFilterDialog(vm, onDismiss = { showBankPicker = false })
    }
}

private fun bankFilterLabel(vm: MainViewModel): String = when {
    vm.historyBankId == MainViewModel.HISTORY_ALL_BANKS -> "全部词库"
    vm.historyBankId == MainViewModel.HISTORY_CURRENT_BANK ->
        "当前词库 · ${vm.currentBank?.name ?: "未选择"}"
    else -> vm.banks.firstOrNull { it.id == vm.historyBankId }?.name ?: "已删除词库"
}

@Composable
private fun RecordChip(
    text: String,
    selected: Boolean,
    role: Role = Role.RadioButton,
    selectable: Boolean = true,
    onClick: () -> Unit
) {
    CiyiChoiceChip(
        label = text,
        selected = selected,
        role = role,
        selectable = selectable,
        onClick = onClick
    )
}

@Composable
private fun BankFilterDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text("按词库筛选", fontSize = CiyiTokens.Text.screenTitle, fontWeight = FontWeight.Medium) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                listOf(
                    MainViewModel.HISTORY_CURRENT_BANK to "当前词库",
                    MainViewModel.HISTORY_ALL_BANKS to "全部词库"
                ).forEach { (id, name) ->
                    BankFilterRow(name, vm.historyBankId == id) {
                        vm.selectHistoryBank(id)
                        onDismiss()
                    }
                }
                vm.banks.forEach { bank ->
                    BankFilterRow(bank.name, vm.historyBankId == bank.id) {
                        vm.selectHistoryBank(bank.id)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = CiyiInkSoft, fontSize = CiyiTokens.Text.control) }
        }
    )
}

@Composable
private fun BankFilterRow(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, fontSize = CiyiTokens.Text.rowLg, color = if (selected) CiyiAccent else CiyiInk, modifier = Modifier.weight(1f))
        if (selected) Text("已选", fontSize = CiyiTokens.Text.label, color = CiyiMuted)
    }
}

@Composable
private fun HistoryRowItem(row: HistoryRow, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.headword,
                fontSize = CiyiTokens.Text.sectionLg,
                fontWeight = FontWeight.Medium,
                color = CiyiInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(8.dp))
            GradeTag(row.grade)
            if (row.kind == ReviewHistory.Kind.PRACTICE) {
                Spacer(Modifier.width(5.dp))
                SoftTag("专项")
            }
            if (row.revoked) {
                Spacer(Modifier.width(5.dp))
                SoftTag("已撤销")
            }
            if (row.corrections > 0) {
                Spacer(Modifier.width(5.dp))
                SoftTag("改过 ${row.corrections} 次")
            }
        }
        Spacer(Modifier.height(3.dp))
        if (row.meaning.isNotBlank()) {
            Text(
                row.meaning,
                fontSize = CiyiTokens.Text.body,
                color = CiyiInkSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
        }
        Text(
            "${fmtDate(row.at, "HH:mm")} · ${row.bankName.ifBlank { "已删除词库" }}",
            fontSize = CiyiTokens.Text.caption,
            color = CiyiMuted
        )
    }
    HorizontalDivider(thickness = 0.7.dp, color = CiyiHairline.copy(alpha = 0.6f))
}

@Composable
private fun GradeTag(grade: Int) {
    CiyiTag(MainViewModel.gradeLabel(grade), gradeColor(grade),
        gradeColor(grade).copy(alpha = 0.12f), horizontalPadding = 8.dp)
}

@Composable
private fun SoftTag(text: String) {
    CiyiTag(text, CiyiMuted, CiyiSurface)
}

@Composable
private fun gradeColor(grade: Int): Color = when (grade) {
    com.ciyi.app.core.Sm2.GRADE_AGAIN -> CiyiWarn
    com.ciyi.app.core.Sm2.GRADE_HARD -> CiyiHard
    else -> CiyiAccent
}

/**
 * 一条记录的详情与两种改判：「纠正当时的误标」保留原时间、不新增学习次数；
 * 「现在重新复习」作为一次新学习重算排期。两者都要按「保存」才写入。
 */
@Composable
private fun RecordDialog(
    row: HistoryRow,
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onOpenWord: (Long) -> Unit
) {
    var action by remember(row.eventId) { mutableStateOf("") }
    var grade by remember(row.eventId) { mutableIntStateOf(row.grade) }
    val audits = auditLines(row.audit)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CiyiBg,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.headword, fontSize = CiyiTokens.Text.screenTitle, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                GradeTag(row.grade)
            }
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (row.meaning.isNotBlank()) {
                    Text(row.meaning, fontSize = CiyiTokens.Text.bodyLg, lineHeight = 19.sp, color = CiyiInkSoft)
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    "记录时间 ${fmtDate(row.at, "yyyy-MM-dd HH:mm")} · ${row.bankName.ifBlank { "已删除词库" }}",
                    fontSize = CiyiTokens.Text.footnote,
                    color = CiyiMuted
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (audits.isEmpty()) "这条记录没有改动痕迹。" else "改动痕迹：",
                    fontSize = CiyiTokens.Text.footnote,
                    color = CiyiMuted
                )
                audits.forEach { line ->
                    Text("· $line", fontSize = CiyiTokens.Text.footnote, lineHeight = 17.sp, color = CiyiMuted)
                }
                if (row.revoked) {
                    Spacer(Modifier.height(8.dp))
                    Text("这条已撤销，不计入学习次数；要再练一次请用「现在重新复习」。",
                        fontSize = CiyiTokens.Text.footnote, lineHeight = 17.sp, color = CiyiWarn)
                }
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecordChip("纠正当时的误标", action == "amend") { action = if (action == "amend") "" else "amend" }
                    RecordChip("现在重新复习", action == "restudy") { action = if (action == "restudy") "" else "restudy" }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when (action) {
                        "amend" -> "只把这条记录的档位改成下面选的，时间不变，也不增加学习次数。"
                        "restudy" -> "按下面选的档位新增一次复习，排期会重新计算。"
                        else -> "选一种操作：改当时的误标，还是现在再练一次。"
                    },
                    fontSize = CiyiTokens.Text.footnote,
                    lineHeight = 17.sp,
                    color = CiyiMuted
                )
                if (action.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RECORD_GRADES.forEach { g ->
                            RecordChip(
                                MainViewModel.gradeLabel(g),
                                grade == g &&
                                    !(action == "amend" && g == row.grade)
                            ) { grade = g }
                        }
                    }
                    if (action == "amend" && grade == row.grade) {
                        Spacer(Modifier.height(6.dp))
                        Text("档位没变，保存也不会写入。", fontSize = CiyiTokens.Text.label, color = CiyiMuted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenWord(row.lexiconId)
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text("打开词条详情", fontSize = CiyiTokens.Text.body, color = CiyiAccent)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = action.isNotEmpty() && !(action == "amend" && (grade == row.grade || row.revoked)),
                onClick = {
                    when (action) {
                        "amend" -> vm.amendHistory(row, grade)
                        "restudy" -> vm.restudyHistory(row, grade)
                    }
                    onDismiss()
                }
            ) { Text("保存", color = CiyiAccent, fontSize = CiyiTokens.Text.control) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = CiyiInkSoft, fontSize = CiyiTokens.Text.control) }
        }
    )
}

private fun auditLines(audit: String): List<String> = runCatching {
    val array = org.json.JSONArray(audit)
    (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val at = fmtDate(item.optLong("at"), "MM-dd HH:mm")
        val from = MainViewModel.gradeLabel(item.optInt("from"))
        if (item.optString("action") == "undo") "$at 撤销了这次标记（原为「$from」）"
        else "$at 由「$from」改为「${MainViewModel.gradeLabel(item.optInt("to"))}」"
    }
}.getOrDefault(emptyList())

// ====================================================================== 公共

@Composable
internal fun ScreenHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = { Spacer(Modifier.width(46.dp)) },
    responsiveTrailing: Boolean = false,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(CiyiBg)
            .statusBarsPadding()
    ) {
        val stackTrailing = responsiveTrailing && maxWidth < CiyiTokens.Size.compactTopBarWidth
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CiyiTokens.Size.headerMinHeight)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconTap(onClick = onBack, label = "返回") {
                    BackIcon(Modifier.size(22.dp), CiyiInk.copy(alpha = 0.82f))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = CiyiTokens.Text.section, fontWeight = FontWeight.Medium, color = CiyiInk)
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(subtitle, fontSize = CiyiTokens.Text.caption, color = CiyiMuted)
                    }
                }
                if (!stackTrailing) trailing()
            }
            if (stackTrailing) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CiyiTokens.Size.touchTarget)
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    trailing()
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline.copy(alpha = 0.7f))
        }
    }
}

private fun stateLabel(state: Int): String = when (state) {
    1 -> "学习中"
    2 -> "复习中"
    else -> "新词"
}

private fun dayLabel(ms: Long): String = fmtDate(ms, "MM-dd")

private fun fmtDate(ms: Long, pattern: String): String =
    if (ms <= 0L) "—" else SimpleDateFormat(pattern, Locale.US).format(Date(ms))
