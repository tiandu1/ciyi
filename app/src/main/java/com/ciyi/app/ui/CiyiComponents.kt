package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

@Composable
internal fun CiyiChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    selectable: Boolean = true,
    compact: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(CiyiTokens.Radius.pill)
    Row(
        modifier
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(shape)
            .background(if (selected) (if (enabled) CiyiAccent else CiyiDisabled).copy(alpha = CiyiTokens.Alpha.choiceFill) else Color.Transparent)
            .then(
                if (selectable) {
                    Modifier.selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
                } else {
                    Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                }
            )
            .border(
                CiyiTokens.Size.hairline,
                if (selected && enabled) CiyiAccent.copy(alpha = CiyiTokens.Alpha.choiceBorder) else CiyiHairline,
                shape
            )
            .semantics { contentDescription = label }
            .padding(
                horizontal = if (compact) CiyiTokens.Spacing.sm else CiyiTokens.Spacing.lg,
                vertical = CiyiTokens.Spacing.sm
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 拥挤态去掉选中标记：大字号下两个档位要并排放进一行，标记那点宽度全让给标签。
        if (icon != null) {
            icon()
            Spacer(Modifier.width(CiyiTokens.Spacing.sm))
        } else if (!compact) {
            Box(
                Modifier
                    .width(CiyiTokens.Size.selectionMarker)
                    .height(CiyiTokens.Size.selectionMarkerHeight)
                    .background(if (selected) (if (enabled) CiyiAccent else CiyiDisabled) else Color.Transparent)
            )
            Spacer(Modifier.width(CiyiTokens.Spacing.sm))
        }
        Text(label, fontSize = 14.sp, color = if (enabled) CiyiInk else CiyiDisabled, letterSpacing = 1.sp)
    }
}

@Composable
internal fun CiyiPanel(
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
    radius: Dp = CiyiTokens.Radius.large,
    contentPadding: Dp = CiyiTokens.Spacing.lg,
    contentPaddingHorizontal: Dp = contentPadding,
    contentPaddingVertical: Dp = contentPadding,
    background: Color = CiyiSurface,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        (if (fillWidth) modifier.fillMaxWidth() else modifier)
            .clip(RoundedCornerShape(radius))
            .background(background)
            .padding(horizontal = contentPaddingHorizontal, vertical = contentPaddingVertical),
        content = content
    )
}

/** 竖排内容的面板：收编 ExtrasScreens 的六处手写卡片容器。 */
@Composable
internal fun CiyiPanelColumn(
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
    radius: Dp = CiyiTokens.Radius.card,
    contentPaddingHorizontal: Dp = CiyiTokens.Spacing.cardH,
    contentPaddingVertical: Dp = CiyiTokens.Spacing.cardV,
    background: Color = CiyiSurface,
    content: @Composable ColumnScope.() -> Unit,
) {
    CiyiPanel(
        modifier = modifier,
        fillWidth = fillWidth,
        radius = radius,
        contentPaddingHorizontal = contentPaddingHorizontal,
        contentPaddingVertical = contentPaddingVertical,
        background = background
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun CiyiSwitchRow(
    label: String,
    checked: Boolean,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = CiyiTokens.Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, color = if (enabled) CiyiInkSoft else CiyiMuted)
            if (subtitle != null) Text(subtitle, fontSize = 10.sp, color = CiyiMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.sizeIn(minWidth = CiyiTokens.Size.touchTarget, minHeight = CiyiTokens.Size.touchTarget),
            colors = SwitchDefaults.colors(
                checkedThumbColor = CiyiBg,
                checkedTrackColor = CiyiAccent,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = LocalCiyiPalette.current.switchThumb,
                uncheckedTrackColor = LocalCiyiPalette.current.switchTrack,
                uncheckedBorderColor = LocalCiyiPalette.current.switchBorder
            )
        )
    }
}

@Composable
internal fun CiyiValueRow(
    title: String,
    value: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val iconSize = CiyiTokens.Size.iconSmall * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = CiyiTokens.Size.touchTarget)
            .clip(RoundedCornerShape(CiyiTokens.Radius.small))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "设置$title", onClick = onClick)
            .semantics { if (!enabled) disabled() }
            .padding(vertical = CiyiTokens.Spacing.sm, horizontal = CiyiTokens.Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, color = if (enabled) CiyiInkSoft else CiyiDisabled)
            if (subtitle != null) Text(subtitle, fontSize = 10.sp, color = if (enabled) CiyiMuted else CiyiDisabled)
        }
        Text(value, fontSize = 12.5.sp, color = if (enabled) CiyiAccent else CiyiDisabled)
        ChevronDownIcon(Modifier.sizeIn(minWidth = iconSize, minHeight = iconSize), if (enabled) CiyiMuted else CiyiDisabled)
    }
}

@Composable
internal fun CiyiSectionHeading(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Text(
        title,
        color = CiyiInk,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.semantics { heading() }
    )
    if (subtitle != null) CiyiNote(subtitle)
}

@Composable
internal fun CiyiNote(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun CiyiState(
    title: String,
    detail: String? = null,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    scrollable: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(CiyiTokens.Spacing.xl)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (loading) CircularProgressIndicator(color = CiyiAccent, trackColor = CiyiHairline)
            if (icon != null) icon()
            Text(title, color = CiyiInk, style = MaterialTheme.typography.titleMedium)
            if (detail != null) CiyiNote(detail)
            if (actionLabel != null) {
                TextButton(onClick = onAction, modifier = Modifier.heightIn(min = CiyiTokens.Size.touchTarget)) {
                    Text(actionLabel, color = CiyiAccent)
                }
            }
        }
    }
}

/** 只读小标签：收编各屏手写 pill（状态、评分、备注）。 */
@Composable
fun CiyiTag(
    text: String,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 9.5.sp,
    horizontalPadding: Dp = 7.dp,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(100.dp))
            .background(background)
            .semantics { contentDescription = text }
            .padding(horizontal = horizontalPadding, vertical = 2.dp)
    ) {
        Text(text, fontSize = fontSize, color = color)
    }
}

/** 空态/加载态提示：整宽居中，浅墨。 */
@Composable
fun HintBlock(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.sp, lineHeight = 19.sp, color = CiyiMuted)
    }
}

/** 卡面与抽屉的常驻弱提示；compact 用于拥挤态全宽两行。 */
@Composable
fun FaintHint(text: String, compact: Boolean = false) {
    if (compact) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = CiyiMuted,
            letterSpacing = 1.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = CiyiTokens.Spacing.sm)
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(CiyiTokens.Size.iconLarge)
                .height(CiyiTokens.Size.hairline)
                .background(CiyiMuted.copy(alpha = CiyiTokens.Alpha.faintHint))
        )
        Spacer(Modifier.width(CiyiTokens.Spacing.md))
        Text(
            text = text,
            fontSize = 12.sp,
            color = CiyiMuted,
            letterSpacing = 1.sp
        )
    }
}
