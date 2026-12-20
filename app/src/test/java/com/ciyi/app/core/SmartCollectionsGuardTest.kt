package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T9（G-02）：SmartCollections 阈值/顺序/文案守卫——改动参数必须同步文案并走评审。
 */
class SmartCollectionsGuardTest {

    @Test fun thresholdsArePinned() {
        assertEquals(8, SmartCollections.WEAK_MIN_LAPSES)
        assertEquals(7, SmartCollections.RECENT_ERROR_WINDOW_DAYS)
        assertEquals(21, SmartCollections.REFORGE_MIN_INTERVAL_DAYS)
        assertEquals(2, SmartCollections.MULTI_SENSE_MIN_COUNT)
        assertEquals(2, SmartCollections.UNMASTERED_MIN_LAPSES)
    }

    @Test fun orderAndLabelsCoverEveryKindInStableSequence() {
        assertEquals(
            listOf(
                SmartCollectionKind.DUE,
                SmartCollectionKind.WEAK,
                SmartCollectionKind.RECENT_ERRORS,
                SmartCollectionKind.NEW_IMPORTS,
                SmartCollectionKind.READING_REFORGE,
                SmartCollectionKind.MULTI_SENSE_UNMASTERED
            ),
            SmartCollectionKind.ORDER
        )
        assertEquals(SmartCollectionKind.values().toList(), SmartCollectionKind.ORDER)
        val labels = SmartCollectionKind.ORDER.map { SmartCollections.label(it) }
        assertEquals(
            listOf("今日到期", "薄弱难词", "最近出错", "新入待学", "阅读回炉", "多义待巩固"),
            labels
        )
        assertEquals("标签不得重复", labels.size, labels.toSet().size)
    }

    @Test fun predicateHintsStayInSyncWithThresholdConstants() {
        assertEquals(
            "累计遗忘 ${SmartCollections.WEAK_MIN_LAPSES} 次以上的词。",
            SmartCollections.predicateHint(SmartCollectionKind.WEAK)
        )
        assertEquals(
            "最近 ${SmartCollections.RECENT_ERROR_WINDOW_DAYS} 天内答错过一次的词。",
            SmartCollections.predicateHint(SmartCollectionKind.RECENT_ERRORS)
        )
        assertEquals(
            "间隔已满 ${SmartCollections.REFORGE_MIN_INTERVAL_DAYS} 天且现在到期的熟词，适合回炉精读。",
            SmartCollections.predicateHint(SmartCollectionKind.READING_REFORGE)
        )
        assertEquals(
            "有 ${SmartCollections.MULTI_SENSE_MIN_COUNT} 个及以上义项、但还没学牢（未学完或已遗忘 ${SmartCollections.UNMASTERED_MIN_LAPSES} 次）的词。",
            SmartCollections.predicateHint(SmartCollectionKind.MULTI_SENSE_UNMASTERED)
        )
        assertEquals("已学过、现在到复习点的词。", SmartCollections.predicateHint(SmartCollectionKind.DUE))
        assertEquals("已进词库但还没开始学的词。", SmartCollections.predicateHint(SmartCollectionKind.NEW_IMPORTS))
        val hints = SmartCollectionKind.ORDER.map { SmartCollections.predicateHint(it) }
        assertTrue(hints.all { it.isNotBlank() })
        assertEquals(hints.size, hints.toSet().size)
        assertNotEquals(
            "文案必须带出阈值数字供用户核对",
            SmartCollections.predicateHint(SmartCollectionKind.WEAK).replace(SmartCollections.WEAK_MIN_LAPSES.toString(), "?"),
            SmartCollections.predicateHint(SmartCollectionKind.WEAK)
        )
    }

    @Test fun smartCollectionViewExposesLabelAndHintFromCatalog() {
        val view = SmartCollectionView(SmartCollectionKind.WEAK, listOf(1L, 2L))
        assertEquals(2, view.count)
        assertEquals("薄弱难词", view.label)
        assertEquals(SmartCollections.predicateHint(SmartCollectionKind.WEAK), view.hint)
    }
}
