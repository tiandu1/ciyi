package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.data.BankInfo
import com.ciyi.app.data.PackDisplay
import com.ciyi.app.data.PackListRow
import com.ciyi.app.data.PackManagerUiState
import com.ciyi.app.data.PackUiState

private data class PackCardModel(
    val code: String,
    val name: String,
    val description: String,
    val wordCount: Int,
    val sizeBytes: Long?,
    val state: PackUiState,
    val bankId: Long?,
    val hasLocal: Boolean,
)

private fun PackListRow.toModel(bank: BankInfo?): PackCardModel? {
    val code = entry?.id ?: local?.code ?: bank?.code ?: return null
    return PackCardModel(
        code = code,
        name = entry?.name ?: bank?.name ?: code,
        description = entry?.description.orEmpty(),
        wordCount = entry?.wordCount ?: bank?.total ?: 0,
        sizeBytes = entry?.sizeBytes,
        state = state,
        bankId = bank?.id,
        hasLocal = local != null || bank != null,
    )
}

/** WS5/B §4.4：词库包管理页（名称/词数/大小/已下载态；下载进度+取消、校验失败提示、删除/重下/更新）。 */
@Composable
fun PackManagerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ui = vm.packManager
    var pendingDelete by remember { mutableStateOf<PackCardModel?>(null) }
    var pendingInstall by remember { mutableStateOf<PackCardModel?>(null) }
    LaunchedEffect(Unit) { vm.openPackManager() }
    Column(Modifier.fillMaxSize().background(CiyiBg)) {
        ScreenHeader(
            title = "词库包管理",
            subtitle = "下载或删除词库；新增词库无需更新 App",
            onBack = onBack,
            trailing = {
                TextButton(
                    onClick = { vm.refreshPacks() },
                    enabled = !ui.loadingIndex,
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                ) {
                    Text("刷新", color = if (ui.loadingIndex) CiyiDisabled else CiyiAccent, fontSize = 14.sp)
                }
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CiyiTokens.Spacing.gutter, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ui.loadingIndex) {
                Text("正在获取词库列表…", fontSize = 12.sp, color = CiyiMuted)
            }
            ui.indexError?.let { err ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(err, fontSize = 12.sp, color = CiyiWarn, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { vm.refreshPacks() },
                        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                    ) { Text("重试", color = CiyiAccent, fontSize = 14.sp) }
                }
            }
            ui.message?.let { msg ->
                Text(msg, fontSize = 12.sp, color = CiyiInkSoft)
            }
            if (ui.rows.isEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text("还没有词库", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
                Text("去词库页下载内置词库，或导入自己的词本", fontSize = 12.5.sp, color = CiyiMuted)
            }
            ui.rows.forEach { row ->
                val bank = row.local?.let { local -> vm.banks.firstOrNull { it.code == local.code } }
                val model = row.toModel(bank) ?: return@forEach
                PackRowCard(
                    model = model,
                    ui = ui,
                    onDownload = { pendingInstall = model },
                    onCancel = { vm.cancelPackDownload() },
                    onDelete = { pendingDelete = model },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("联网仅用于获取词库清单与下载词库包，不上传学习数据。", fontSize = 11.sp, color = CiyiMuted)
        }
    }
    pendingDelete?.let { model ->
        ConfirmDialog(
            title = "删除词库？",
            message = "将删除「${model.name}」词库及本机下载的包/缓存；学习记录保留（挂到 -1），卡片夹与个人内容保留。此操作不可撤销。",
            confirmLabel = "删除",
            onConfirm = {
                pendingDelete = null
                model.bankId?.let { vm.deleteBank(it) }
            },
            onDismiss = { pendingDelete = null },
        )
    }
    pendingInstall?.let { model ->
        val updating = model.state == PackUiState.UPDATE_AVAILABLE
        val redownload = model.state == PackUiState.INSTALLED
        ConfirmDialog(
            title = if (updating) "更新词库包？" else if (redownload) "重新下载词库包？" else "下载词库包？",
            message = if (updating || redownload) {
                "将按最新包重建「${model.name}」词库顺序，已学进度按词保留。"
            } else {
                "将下载并安装「${model.name}」（${PackDisplay.formatSize(model.sizeBytes ?: 0L)}）；学习进度按词保留。"
            },
            confirmLabel = if (updating) "更新" else if (redownload) "重新下载" else "下载",
            onConfirm = {
                pendingInstall = null
                if (redownload) vm.redownloadPack(model.code) else vm.downloadPack(model.code)
            },
            onDismiss = { pendingInstall = null },
        )
    }
}

@Composable
private fun PackRowCard(
    model: PackCardModel,
    ui: PackManagerUiState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val downloading = ui.downloadingId == model.code
    val otherBusy = ui.downloadingId != null && !downloading
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CiyiTokens.Radius.card))
            .background(CiyiSurface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                model.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = CiyiInk,
                modifier = Modifier.weight(1f),
            )
            Text(
                PackDisplay.stateLabel(model.state),
                fontSize = 11.sp,
                color = when (model.state) {
                    PackUiState.DOWNLOADABLE -> CiyiAccent
                    PackUiState.UPDATE_AVAILABLE -> CiyiWarn
                    else -> CiyiMuted
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            PackDisplay.metaLine(model.state, model.wordCount, model.sizeBytes),
            fontSize = 11.5.sp,
            color = CiyiMuted,
        )
        if (model.description.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                model.description,
                fontSize = 11.5.sp,
                color = CiyiInkSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (downloading) {
            val fraction = if (ui.downloadTotal > 0) {
                (ui.downloadBytes.toFloat() / ui.downloadTotal).coerceIn(0f, 1f)
            } else 0f
            val pct = (fraction * 100).toInt()
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = CiyiAccent,
                trackColor = CiyiHairline,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "正在下载 $pct%（${ui.downloadBytes} / ${ui.downloadTotal} 字节）",
                    fontSize = 11.sp,
                    color = CiyiMuted,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
                ) { Text("取消", color = CiyiInkSoft, fontSize = 14.sp) }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (model.state) {
                    PackUiState.DOWNLOADABLE -> PackAction("下载", enabled = !otherBusy, onClick = onDownload)
                    PackUiState.UPDATE_AVAILABLE -> {
                        PackAction("更新", enabled = !otherBusy, onClick = onDownload)
                        PackAction("删除", enabled = !otherBusy, danger = true, onClick = onDelete)
                    }
                    PackUiState.INSTALLED -> {
                        PackAction("重新下载", enabled = !otherBusy, onClick = onDownload)
                        PackAction("删除", enabled = !otherBusy, danger = true, onClick = onDelete)
                    }
                    PackUiState.LOCAL_ONLY -> PackAction("删除", enabled = !otherBusy, danger = true, onClick = onDelete)
                    PackUiState.NEED_APP_UPGRADE -> {
                        Text("需升级 App 后下载", fontSize = 11.5.sp, color = CiyiMuted, modifier = Modifier.weight(1f))
                        if (model.hasLocal) {
                            PackAction("删除", enabled = !otherBusy, danger = true, onClick = onDelete)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackAction(label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget),
    ) {
        Text(
            label,
            color = when {
                !enabled -> CiyiDisabled
                danger -> CiyiWarn
                else -> CiyiAccent
            },
            fontSize = 14.sp,
        )
    }
}
