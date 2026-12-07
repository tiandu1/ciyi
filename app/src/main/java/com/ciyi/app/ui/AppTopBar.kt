package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 刷卡页与拼写页共用的顶栏：单行 `[菜单][刷卡|拼写][库名][搜索/统计/导入]`，
 * 下面一条可点的细进度轨（不写数字，点开看详情对话框）。
 *
 * 两个页面以前各有一套头部（拼写页多一条全宽粗轨和一个「选项」文字按钮，菜单按钮的
 * contentDescription 还不一样），高度与槽位都不一致；统一后同一屏的元素位置在两种模式间不动。
 */
@Composable
internal fun AppTopBar(
    bankLabel: String,
    progress: Float?,
    detailLines: List<String>,
    showDetail: Boolean,
    onShowDetailChange: (Boolean) -> Unit,
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    onOpenDrawer: () -> Unit,
    onImport: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStats: () -> Unit,
    actionsEnabled: Boolean = true,
    applyStatusBarPadding: Boolean = true,
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(CiyiBg.copy(alpha = CiyiTokens.Alpha.topBarSurface))
            .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
    ) {
        val landscape = maxWidth > maxHeight
        val tabsOnSeparateRow = maxWidth < CiyiTokens.Size.compactTopBarWidth
        // 矮视口（横屏 + 大字号）下顶栏能长到 190 dp，而整屏只有 262 dp：
        // 此时库名回到单行截断、细进度轨收起，否则卡面正文整段被挤到视口外（自测报告 70 节 dev42）。
        val shortViewport = maxHeight < CiyiTokens.Size.shortViewportHeight
        // 窄屏叠加大字号时模式行、库名行、细轨逐条堆叠，实测顶栏 293 dp 占掉 465 dp 视口的 63%，
        // 17 字母词头被压成一行且评分档位点不出来；此时库名行只让出一行，细轨仍保留 48 dp 触控。
        val crowdedHeader = tabsOnSeparateRow && LocalDensity.current.fontScale > 1.3f
        val bankOnSeparateRow = (LocalDensity.current.fontScale > 1.3f || tabsOnSeparateRow) &&
            !(shortViewport && !tabsOnSeparateRow)
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CiyiTokens.Size.topBarMinHeight)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconTap(onClick = onOpenDrawer, label = "打开词库与设置", enabled = actionsEnabled) {
                    MenuIcon(Modifier.size(CiyiTokens.Size.iconLarge), CiyiInk.copy(alpha = CiyiTokens.Alpha.icon))
                }
                Spacer(Modifier.width(CiyiTokens.Spacing.xxs))
                if (!tabsOnSeparateRow) {
                    Row(
                        Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (landscape) Arrangement.Start else Arrangement.Center
                    ) {
                        LearningTabs(vm, enabled = actionsEnabled)
                        if (!landscape && !bankOnSeparateRow) Spacer(Modifier.width(12.dp))
                        // 常规屏幕封顶库名，避免两种模式的右侧图标槽位漂移。
                        if (!bankOnSeparateRow) {
                            Text(
                                text = bankLabel,
                                fontSize = 10.5.sp,
                                color = CiyiInkSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = if (shortViewport) 200.dp else 110.dp)
                                    .padding(end = 4.dp)
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                IconTap(onClick = onOpenSearch, label = "搜索词条", enabled = actionsEnabled) {
                    SearchIcon(Modifier.size(CiyiTokens.Size.icon), CiyiInk.copy(alpha = CiyiTokens.Alpha.icon))
                }
                IconTap(onClick = onOpenStats, label = "学习统计", enabled = actionsEnabled) {
                    StatsIcon(Modifier.size(CiyiTokens.Size.icon), CiyiInk.copy(alpha = CiyiTokens.Alpha.icon))
                }
                IconTap(onClick = onImport, label = "导入词本", enabled = actionsEnabled) {
                    ImportIcon(Modifier.size(CiyiTokens.Size.icon), CiyiInk.copy(alpha = CiyiTokens.Alpha.icon))
                }
            }
            if (tabsOnSeparateRow) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = if (landscape) Arrangement.Start else Arrangement.Center
                ) {
                    LearningTabs(vm, enabled = actionsEnabled)
                }
            }
            if (bankOnSeparateRow) {
                Text(
                    text = bankLabel,
                    fontSize = 10.5.sp,
                    color = CiyiInkSoft,
                    maxLines = if (crowdedHeader) 1 else Int.MAX_VALUE,
                    overflow = if (crowdedHeader) TextOverflow.Ellipsis else TextOverflow.Clip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CiyiTokens.Spacing.lg)
                        .padding(bottom = CiyiTokens.Spacing.sm)
                )
            }
            // 细轨只有 2 dp，点按区域使用共享的 48 dp 触控下限。
            // 矮视口只留装饰轨：48 dp 触控条一出现，卡面正文就整段被挤出视口（进度详情在竖屏与统计页仍可达）。
            val progressHitHeight = if (shortViewport) CiyiTokens.Size.progressTrack else CiyiTokens.Size.progressHit
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(progressHitHeight)
                    .then(if (progress != null && actionsEnabled && !shortViewport) Modifier.clickable { onShowDetailChange(true) } else Modifier)
                    .semantics {
                        if (progress != null && !shortViewport) {
                            contentDescription = "进度详情"
                            if (actionsEnabled) onClick(label = "查看进度详情") { onShowDetailChange(true); true }
                            else disabled()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (progress != null) {
                    Box(Modifier.fillMaxWidth().height(CiyiTokens.Size.progressTrack).background(CiyiHairline)) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(CiyiTokens.Size.progressTrack)
                                .background(CiyiAccent)
                        )
                    }
                }
            }
        }
    }

    if (showDetail) {
        AlertDialog(
            onDismissRequest = { onShowDetailChange(false) },
            title = { Text("进度", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
            text = {
                Column {
                    detailLines.forEach { line ->
                        Text(line, fontSize = 12.5.sp, lineHeight = 19.sp, color = CiyiMuted,
                            modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShowDetailChange(false) }) { Text("知道了", color = CiyiAccent, fontSize = 14.sp) }
            }
        )
    }
}
