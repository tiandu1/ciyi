package com.ciyi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.ciyi.app.core.AchievementProgress

@Composable
internal fun AchievementWallScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
) {
    val achievements = vm.achievements
    var filterName by rememberSaveable { mutableStateOf(AchievementWallFilter.ALL.name) }
    val filter = AchievementWallFilter.valueOf(filterName)
    val presentation = remember(achievements, filter) { AchievementPresentation.present(achievements, filter) }

    DisposableEffect(vm) {
        vm.refreshDailyProgress()
        onDispose { }
    }

    Column(Modifier.fillMaxSize().background(CiyiBg).navigationBarsPadding()) {
        ScreenHeader(
            title = "徽章墙",
            subtitle = "学习成就 · 分类进度 · 解锁记录",
            onBack = onBack,
        )
        if (achievements.isEmpty() && vm.dailyProgress == null) {
            AchievementWallLoading()
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = CiyiTokens.Spacing.lg, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md),
            ) {
                item(key = "achievement-summary") {
                    AchievementWallSummary(presentation.summary)
                }
                item(key = "achievement-filters") {
                    AchievementWallFilters(filter, presentation.summary) { filterName = it.name }
                }
                if (presentation.sections.isEmpty()) {
                    item(key = "achievement-empty") { AchievementWallEmpty(filter) }
                } else {
                    presentation.sections.forEach { section ->
                        item(key = "achievement-category-${section.category.name}") {
                            AchievementCategoryHeading(section)
                        }
                        items(section.items, key = { it.definition.id }) { progress ->
                            AchievementBadgeCard(progress)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementWallSummary(summary: AchievementWallSummary) {
    CiyiPanel {
        Column(verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md)) {
                Text(
                    "${summary.unlocked} / ${summary.total}",
                    color = CiyiAccent,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text("枚徽章已解锁", color = CiyiInk, style = MaterialTheme.typography.titleMedium)
            }
            StatisticsNote(
                if (summary.inProgress > 0) "${summary.inProgress} 枚正在推进，${summary.untouched} 枚尚未开始。"
                else "进度按本机学习事实实时计算。"
            )
            StatisticsNote("解锁记录不会因撤销而消失；这里不弹窗、不通知，个人挑战原有的一次性恭喜保持不变。")
        }
    }
}

@Composable
private fun AchievementWallFilters(
    selected: AchievementWallFilter,
    summary: AchievementWallSummary,
    onSelect: (AchievementWallFilter) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm),
    ) {
        AchievementWallFilter.values().forEach { value ->
            CiyiChoiceChip(
                label = AchievementPresentation.filterLabel(value, summary),
                selected = selected == value,
            ) { onSelect(value) }
        }
    }
}

@Composable
private fun AchievementCategoryHeading(section: AchievementWallSection) {
    val unlocked = section.items.count { it.unlocked }
    Column(
        Modifier.fillMaxWidth().padding(top = CiyiTokens.Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.xxs),
    ) {
        CiyiSectionHeading(AchievementPresentation.categoryLabel(section.category))
        Text(
            "$unlocked / ${section.items.size} 已解锁",
            color = CiyiMuted,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun AchievementBadgeCard(progress: AchievementProgress) {
    val unlocked = progress.unlocked
    CiyiPanel(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = AchievementPresentation.accessibleDescription(progress)
        },
        background = if (unlocked) CiyiAccentSoft else CiyiSurface,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (unlocked) CiyiAccent.copy(alpha = 0.14f) else CiyiBg),
                contentAlignment = Alignment.Center,
            ) {
                StarIcon(
                    Modifier.size(24.dp),
                    tint = if (unlocked) CiyiAccent else CiyiMuted,
                    filled = unlocked,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(progress.definition.title, color = CiyiInk, style = MaterialTheme.typography.titleMedium)
                Text(progress.definition.description, color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = if (unlocked) CiyiAccent else CiyiInkSoft.copy(alpha = 0.55f),
                    trackColor = CiyiHairline,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CiyiTokens.Spacing.sm)) {
                    Text(
                        AchievementPresentation.statusLabel(progress),
                        Modifier.weight(1f),
                        color = if (unlocked) CiyiAccent else CiyiInkSoft,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        AchievementPresentation.progressLabel(progress),
                        color = CiyiInkSoft,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Text(
                    AchievementPresentation.unlockLabel(progress) ?: AchievementPresentation.remainingLabel(progress),
                    color = CiyiMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun AchievementWallEmpty(filter: AchievementWallFilter) {
    val title = when (filter) {
        AchievementWallFilter.UNLOCKED -> "还没有解锁徽章"
        AchievementWallFilter.LOCKED -> "所有徽章已解锁"
        AchievementWallFilter.ALL -> "正在整理徽章"
    }
    val detail = when (filter) {
        AchievementWallFilter.UNLOCKED -> "继续学习后，符合条件的徽章会在这里出现。"
        AchievementWallFilter.LOCKED -> "当前目录中的徽章都已留下解锁记录。"
        AchievementWallFilter.ALL -> "学习记录读取完成后，这里会显示分类进度。"
    }
    CiyiState(
        title = title,
        detail = detail,
        scrollable = false,
        icon = { StarIcon(Modifier.size(36.dp), tint = CiyiMuted) },
    )
}

@Composable
private fun AchievementWallLoading() {
    CiyiState(title = "正在整理徽章…", loading = true, scrollable = false)
}
