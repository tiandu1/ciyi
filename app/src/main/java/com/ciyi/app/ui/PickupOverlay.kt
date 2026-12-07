package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.FanLayout
import com.ciyi.app.data.CardFolder
import com.ciyi.app.data.SessionCard
import kotlinx.coroutines.delay

/** 长按拿起后的全部状态；zones 随落点一次算好，弹出后不再移动。 */
data class Pickup(
    val card: SessionCard,
    val origin: Offset,
    val pos: Offset,
    val leftHand: Boolean,
    val zones: List<FanLayout.Zone>,
    val subZones: List<FanLayout.Zone> = emptyList(),
    val expanded: Boolean = false,
    val inFolders: Set<Long> = emptySet()
)

object PickupZones {
    const val FOLDER = "folder"
    const val DETAIL = "detail"
    const val SPEAK = "speak"
    const val RESET = "reset"
    const val EDIT = "edit"
    const val ALL_FOLDERS = "all-folders"
    val MAIN = listOf(FOLDER, DETAIL, SPEAK, RESET, EDIT)
    const val SUB_PREFIX = "sub:"
    const val HOVER_EXPAND_MS = 500L

    fun label(id: String): String = when (id) {
        FOLDER -> "卡片夹"
        ALL_FOLDERS -> "全部夹"
        DETAIL -> "详情"
        SPEAK -> "朗读"
        RESET -> "重置"
        EDIT -> "修订/笔记"
        else -> id
    }
}

/** 当前指尖命中的区域（子区优先）。 */
fun Pickup.hitZone(hitRadiusPx: Float): FanLayout.Zone? {
    val p = FanLayout.Point(pos.x, pos.y)
    return FanLayout.hit(subZones, p, hitRadiusPx) ?: FanLayout.hit(zones, p, hitRadiusPx)
}

@Composable
fun PickupOverlay(
    pickup: Pickup,
    folders: List<CardFolder>,
    defaultFolderId: Long?,
    hitRadius: androidx.compose.ui.unit.Dp,
    onExpand: () -> Unit,
    onSelect: (String) -> Unit,
    onCancel: () -> Unit,
    concealHeadword: Boolean = false,
    viewport: FanLayout.Bounds? = null,
    onPanelRect: (FanLayout.Bounds) -> Unit = {}
) {
    val density = LocalDensity.current
    val panelRectReport = rememberUpdatedState(onPanelRect)
    val hitPx = with(density) { hitRadius.toPx() }
    val hovered = pickup.hitZone(hitPx)
    val expand = rememberUpdatedState(onExpand)
    val select = rememberUpdatedState(onSelect)
    val cancel = rememberUpdatedState(onCancel)

    LaunchedEffect(hovered?.id, pickup.expanded) {
        if (hovered?.id == PickupZones.FOLDER && !pickup.expanded && folders.size > 1) {
            delay(PickupZones.HOVER_EXPAND_MS)
            expand.value()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(CiyiBg.copy(alpha = 0.62f))
            .semantics {
                testTagsAsResourceId = true
                contentDescription = "卡片操作"
                dismiss("取消") { cancel.value(); true }
            }
            .focusable()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        val zoneSize = hitRadius * 2
        (pickup.zones + pickup.subZones).forEach { zone ->
            val active = hovered?.id == zone.id
            val folderOf = zone.id.removePrefix(PickupZones.SUB_PREFIX).toLongOrNull()
                ?.let { id -> folders.firstOrNull { it.id == id } }
            val label = when {
                zone.id.startsWith(PickupZones.SUB_PREFIX) ->
                    (folderOf?.name ?: "") + if (folderOf != null && folderOf.id in pickup.inFolders) " ✓" else ""
                zone.id == PickupZones.FOLDER -> {
                    val inDefault = defaultFolderId != null && defaultFolderId in pickup.inFolders
                    if (inDefault) "已放入" else "卡片夹"
                }
                else -> PickupZones.label(zone.id)
            }
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            (zone.center.x - hitPx).toInt(),
                            (zone.center.y - hitPx).toInt()
                        )
                    }
                    .size(zoneSize)
                    .graphicsLayer { if (active) { scaleX = 1.12f; scaleY = 1.12f } }
                    .clip(CircleShape)
                    .background(if (active) CiyiAccent else CiyiSurface.copy(alpha = 0.96f))
                    .border(
                        0.8.dp,
                        if (active) CiyiAccent else CiyiHairline,
                        CircleShape
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = label
                        selected = active
                        role = Role.Button
                        onClick(label) { select.value(zone.id); true }
                    }
                    .focusable(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = if (zone.id.startsWith(PickupZones.SUB_PREFIX)) 11.sp else 12.5.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = if (active) CiyiBg else CiyiInk,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        val cardW = 132.dp
        val cardWPx = with(density) { cardW.toPx() }
        var cardH by remember { mutableStateOf(76.dp) }
        val lift = with(density) { 58.dp.toPx() }
        Column(
            Modifier
                .testTag("pickupPanel")
                .offset {
                    val heightPx = with(density) { cardH.toPx() }
                    val x = pickup.pos.x - cardWPx / 2
                    val y = pickup.pos.y - heightPx / 2 - lift
                    IntOffset(
                        (viewport?.let { x.coerceIn(it.left, (it.right - cardWPx).coerceAtLeast(it.left)) } ?: x).toInt(),
                        (viewport?.let { y.coerceIn(it.top, (it.bottom - heightPx).coerceAtLeast(it.top)) } ?: y).toInt()
                    )
                }
                .width(cardW)
                .onSizeChanged { cardH = with(density) { it.height.toDp() } }
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInWindow()
                    if (rect.right > rect.left && rect.bottom > rect.top) {
                        panelRectReport.value(FanLayout.Bounds(rect.left, rect.top, rect.right, rect.bottom))
                    }
                }
                .clip(RoundedCornerShape(CiyiTokens.Radius.medium))
                .background(CiyiSurface)
                .border(0.8.dp, CiyiAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (concealHeadword) "拼写练习" else pickup.card.word.headword,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = CiyiInk
            )
            Text(
                hovered?.let { z ->
                    when {
                        z.id.startsWith(PickupZones.SUB_PREFIX) -> "放入这个夹"
                        z.id == PickupZones.FOLDER ->
                            if (defaultFolderId != null && defaultFolderId in pickup.inFolders) "已在默认夹里" else "放入默认夹"
                        z.id == PickupZones.ALL_FOLDERS -> "选择卡片夹"
                        z.id == PickupZones.DETAIL -> "打开详情"
                        z.id == PickupZones.EDIT -> "修订内容与笔记"
                        z.id == PickupZones.SPEAK -> "朗读单词"
                        z.id == PickupZones.RESET -> "重置为新词"
                        else -> ""
                    }
                } ?: "松手取消",
                fontSize = 10.5.sp,
                color = if (hovered != null) CiyiAccent else CiyiMuted
            )
        }
    }
}
