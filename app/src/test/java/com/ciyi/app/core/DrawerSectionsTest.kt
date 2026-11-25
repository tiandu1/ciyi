package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 抽屉分组展开状态的编解码与切换。 */
class DrawerSectionsTest {

    @Test fun titlesCoverEveryDrawerGroup() {
        assertEquals(10, DrawerSections.TITLES.size)
        assertEquals(DrawerSections.TITLES.distinct().size, DrawerSections.TITLES.size)
        assertTrue(DrawerSections.TITLES.contains("词库"))
        assertTrue(DrawerSections.TITLES.contains("发音"))
    }

    @Test fun neverStoredOpensOnlyNavigation() {
        assertEquals(setOf("词库"), DrawerSections.decode(null))
    }

    /** 全收起与「没存过」必须区分：空串是用户主动收起所有段。 */
    @Test fun emptyStoredMeansEverythingCollapsed() {
        assertEquals(emptySet<String>(), DrawerSections.decode(""))
        assertFalse(DrawerSections.decode("").contains("词库"))
    }

    @Test fun roundTripKeepsOrderAndSet() {
        val expanded = setOf("每日目标", "词库", "提醒")
        val stored = DrawerSections.encode(expanded)
        assertEquals("词库,每日目标,提醒", stored)
        assertEquals(expanded, DrawerSections.decode(stored))
    }

    @Test fun unknownTitlesAreDroppedInsteadOfBreakingTheDrawer() {
        assertEquals(setOf("词库", "拼写"), DrawerSections.decode("词库, 已经不存在的段 , 拼写"))
        // 存过但全是未知段名＝等价于「全收起」，不回落到默认展开，否则用户收起的段会自己弹开。
        assertEquals(emptySet<String>(), DrawerSections.decode("旧版段名"))
    }

    @Test fun toggleAddsAndRemoves() {
        val start = setOf("词库")
        val opened = DrawerSections.toggled(start, "拼写")
        assertEquals(setOf("词库", "拼写"), opened)
        assertEquals(start, DrawerSections.toggled(opened, "拼写"))
    }

    @Test fun togglingAnUnknownTitleChangesNothing() {
        val start = setOf("词库")
        assertEquals(start, DrawerSections.toggled(start, "不存在"))
    }
}
