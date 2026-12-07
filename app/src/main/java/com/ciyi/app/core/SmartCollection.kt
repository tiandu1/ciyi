package com.ciyi.app.core

/**
 * 1.28.2 智能集合：按学习状态自动归拢的动态视图，不复制词条、不进备份（每次按当前数据算）。
 * 每个集合的判定口径集中在本文件的常量与 [SmartCollections.predicateHint]，仓储层据此出 SQL；
 * 阈值调整只改这里，便于按真实体验微调。
 */
enum class SmartCollectionKind {
    DUE,
    WEAK,
    RECENT_ERRORS,
    NEW_IMPORTS,
    READING_REFORGE,
    MULTI_SENSE_UNMASTERED,
    ;

    companion object {
        /** 稳定顺序（抽屉/列表按此展示）。 */
        val ORDER: List<SmartCollectionKind> = values().toList()
    }
}

/** 单个智能集合的一次计算结果：命中词 id（按词头序）与展示元数据。 */
data class SmartCollectionView(
    val kind: SmartCollectionKind,
    val wordIds: List<Long>,
) {
    val count: Int get() = wordIds.size
    val label: String get() = SmartCollections.label(kind)
    val hint: String get() = SmartCollections.predicateHint(kind)
}

object SmartCollections {

    /** 弱词判定：遗忘次数达此阈值（与 1.26 难词口径一致）。 */
    const val WEAK_MIN_LAPSES = 8

    /** 最近出错窗口（天）：本期内有 AGAIN（grade<=2）评分的词进「最近出错」。 */
    const val RECENT_ERROR_WINDOW_DAYS = 7

    /** 阅读回炉判定：已达长记忆（间隔≥此天数）且当前到期的词——"记住了但正在变熟边缘，值得再读一遍"。 */
    const val REFORGE_MIN_INTERVAL_DAYS = 21

    /** 多义项未掌握：义项数达此值即算"多义项"。 */
    const val MULTI_SENSE_MIN_COUNT = 2

    /** 多义项未掌握的"不牢"判定：遗忘次数达此阈值（比弱词轻）。 */
    const val UNMASTERED_MIN_LAPSES = 2

    fun label(kind: SmartCollectionKind): String = when (kind) {
        SmartCollectionKind.DUE -> "今日到期"
        SmartCollectionKind.WEAK -> "薄弱难词"
        SmartCollectionKind.RECENT_ERRORS -> "最近出错"
        SmartCollectionKind.NEW_IMPORTS -> "新入待学"
        SmartCollectionKind.READING_REFORGE -> "阅读回炉"
        SmartCollectionKind.MULTI_SENSE_UNMASTERED -> "多义待巩固"
    }

    fun predicateHint(kind: SmartCollectionKind): String = when (kind) {
        SmartCollectionKind.DUE -> "已学过、现在到复习点的词。"
        SmartCollectionKind.WEAK -> "累计遗忘 ${WEAK_MIN_LAPSES} 次以上的词。"
        SmartCollectionKind.RECENT_ERRORS -> "最近 ${RECENT_ERROR_WINDOW_DAYS} 天内答错过一次的词。"
        SmartCollectionKind.NEW_IMPORTS -> "已进词库但还没开始学的词。"
        SmartCollectionKind.READING_REFORGE -> "间隔已满 ${REFORGE_MIN_INTERVAL_DAYS} 天且现在到期的熟词，适合回炉精读。"
        SmartCollectionKind.MULTI_SENSE_UNMASTERED ->
            "有 ${MULTI_SENSE_MIN_COUNT} 个及以上义项、但还没学牢（未学完或已遗忘 ${UNMASTERED_MIN_LAPSES} 次）的词。"
    }
}
