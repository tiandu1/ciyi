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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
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
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    onOpenDrawer: () -> Unit,
    onImport: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStats: () -> Unit,
) {
    var showDetail by remember { mutableStateOf(false) }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(CiyiBg.copy(alpha = 0.96f))
            .statusBarsPadding()
    ) {
        val landscape = maxWidth > maxHeight
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconTap(onClick = onOpenDrawer, label = "打开词库与设置") {
                    MenuIcon(Modifier.size(22.dp), CiyiInk.copy(alpha = 0.82f))
                }
                Spacer(Modifier.width(2.dp))
                Row(
                    Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (landscape) Arrangement.Start else Arrangement.Center
                ) {
                    LearningTabs(vm)
                    if (!landscape) Spacer(Modifier.width(12.dp))
                    // 库名宽度必须封顶：否则拼写页比刷卡页长几个字，就会把右侧图标推走，
                    // 同一个槽位在两种模式落在不同坐标（设备腿实测到）。
                    Text(
                        text = bankLabel,
                        fontSize = 10.5.sp,
                        color = CiyiMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 110.dp).padding(end = 4.dp)
                    )
                }
                IconTap(onClick = onOpenSearch, label = "搜索词条") {
                    SearchIcon(Modifier.size(20.dp), CiyiInk.copy(alpha = 0.82f))
                }
                IconTap(onClick = onOpenStats, label = "学习统计") {
                    StatsIcon(Modifier.size(20.dp), CiyiInk.copy(alpha = 0.82f))
                }
                IconTap(onClick = onImport, label = "导入词本") {
                    ImportIcon(Modifier.size(21.dp), CiyiInk.copy(alpha = 0.82f))
                }
            }
            // 细轨只有 2 dp，点按区域撑到 14 dp；读屏给得出动作名。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .then(if (progress == null) Modifier else Modifier.clickable { showDetail = true })
                    .semantics {
                        if (progress != null) {
                            contentDescription = "进度详情"
                            onClick(label = "查看进度详情") { showDetail = true; true }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (progress != null) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(CiyiHairline)) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(2.dp)
                                .background(CiyiAccent)
                        )
                    }
                }
            }
        }
    }

    if (showDetail) {
        AlertDialog(
            onDismissRequest = { showDetail = false },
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
                TextButton(onClick = { showDetail = false }) { Text("知道了", color = CiyiAccent, fontSize = 14.sp) }
            }
        )
    }
}
