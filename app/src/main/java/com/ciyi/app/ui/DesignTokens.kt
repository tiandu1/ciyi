package com.ciyi.app.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object CiyiTokens {
    object Spacing {
        val xxs = 2.dp
        val xs = 4.dp
        val sm = 8.dp
        val md = 12.dp
        val lg = 16.dp
        val xl = 24.dp
        val xxl = 32.dp
        // 页面正文左右边距（ExtrasScreens 全线）与输入框/筛选行的更宽边距。
        val gutter = 22.dp
        val gutterTight = 18.dp
        // 卡片面板内边距（1.24.3 片3 归档：14×13 主卡、11 助记、12 学习进度）。
        val cardH = 14.dp
        val cardV = 13.dp
        val cardVCompact = 11.dp
        val cardVFlat = 12.dp
    }

    object Radius {
        val small = 8.dp
        val medium = 12.dp
        val large = 16.dp
        // 1.24.3 片3 归档决策：ExtrasScreens 的卡片面板统一用 14dp（介于 medium 与 large）。
        val card = 14.dp
        val pill = 100.dp
    }

    // Type 刻度：收编 ExtrasScreens 的裸 fontSize 字面量（值即原像素，语义按用途命名）。
    object Text {
        val micro = 9.sp
        val tag = 9.5.sp
        val caption = 10.sp
        val label = 10.5.sp
        val footnote = 11.sp
        val subbody = 11.5.sp
        val body = 12.sp
        val bodyLg = 12.5.sp
        val row = 13.sp
        val rowLg = 13.5.sp
        val control = 14.sp
        val section = 15.sp
        val sectionLg = 15.5.sp
        val title = 16.sp
        val screenTitle = 17.sp
        val stat = 18.sp
        val metric = 22.sp
        val hero = 26.sp
        val display = 34.sp
    }

    object Size {
        val touchTarget = 48.dp
        val iconSmall = 18.dp
        val icon = 20.dp
        val iconLarge = 22.dp
        val topBarMinHeight = 44.dp
        val headerMinHeight = 56.dp
        val progressHit = CiyiTokens.Size.touchTarget
        val progressTrack = 2.dp
        val hairline = 1.dp
        val contentMaxWidth = 600.dp
        val compactTopBarWidth = 360.dp
        // 720p 手机横屏只有 262 dp 高；低于此值时顶栏必须让位给卡面正文。
        val shortViewportHeight = 320.dp
        val selectionMarker = 3.dp
        val selectionMarkerHeight = 14.dp
        val spellCellWidth = 34.dp
        val spellCellHeight = 44.dp
    }

    object Motion {
        const val quick = 150
        const val standard = 220
        const val slow = 320
    }

    object Alpha {
        const val disabled = 0.38f
        const val icon = 0.82f
        const val topBarSurface = 0.96f
        const val choiceFill = 0.16f
        const val choiceBorder = 0.7f
        const val pressed = 0.7f
        const val faintHint = 0.45f
        const val undoSurface = 0.92f
    }
}
