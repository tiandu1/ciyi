package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拼写字母格的分排与连字符（长词换行要看得出是同一个词）。 */
class SpellCellsTest {

    @Test fun perRowMatchesCellWidthAndGap() {
        // 34dp 格 + 6dp 间距：376dp 放得下 10 个（10*34+9*6=394 不行，9 个=360 才行）
        assertEquals(9, SpellCells.perRow(376f))
        assertEquals(1, SpellCells.perRow(0f))
        assertEquals(1, SpellCells.perRow(-100f))
    }

    @Test fun planKeepsEveryCellAndSplitsRows() {
        assertEquals(listOf(5), SpellCells.plan(5, 10))
        assertEquals(listOf(10, 4), SpellCells.plan(14, 10))
        assertEquals(listOf(10, 10), SpellCells.plan(20, 10))
        assertEquals(listOf(1), SpellCells.plan(0, 10))
        assertEquals(23, SpellCells.plan(23, 10).sum())
    }

    @Test fun hyphenOnlyOnFilledRowsBeforeMoreContent() {
        val rows = SpellCells.plan(14, 10)
        assertTrue(SpellCells.needsHyphen(rows[0], 10, isLastRow = false))
        assertFalse(SpellCells.needsHyphen(rows[1], 10, isLastRow = true))
        // 末行就算正好填满也不画连字符
        assertFalse(SpellCells.needsHyphen(10, 10, isLastRow = true))
    }

    @Test fun slotsFollowLengthSetting() {
        assertEquals(7, SpellCells.slots(7, 3, showLength = true, checked = false))
        // 隐藏长度时按已输入留位，且至少一行看起来是空的输入区
        assertEquals(8, SpellCells.slots(7, 0, showLength = false, checked = false))
        assertEquals(12, SpellCells.slots(7, 11, showLength = false, checked = false))
        // 检查完一定要看到完整词长
        assertEquals(9, SpellCells.slots(9, 4, showLength = false, checked = true))
    }
}

/** 应用内拼写键盘：只出小写字母和空格，按目标词长封顶。 */
class SpellKeyboardTest {

    @Test fun rowsAreQwertyWithNoDuplicateKeys() {
        assertEquals(26, SpellKeyboard.KEYS.size)
        assertEquals(26, SpellKeyboard.KEYS.toSet().size)
        assertEquals("q", SpellKeyboard.KEYS.first())
        assertEquals("m", SpellKeyboard.KEYS.last())
        assertEquals(listOf(10, 9, 7), SpellKeyboard.ROWS.map { it.size })
    }

    @Test fun rowsStayStandardQwertyWithoutRechunking() {
        // R1-UI-06：固定标准 10/9/7，不再按屏宽 chunk 重排。
        assertEquals(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), SpellKeyboard.ROWS[0])
        assertEquals(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"), SpellKeyboard.ROWS[1])
        assertEquals(listOf("z", "x", "c", "v", "b", "n", "m"), SpellKeyboard.ROWS[2])
        assertEquals(SpellKeyboard.KEYS, SpellKeyboard.ROWS.flatten())
    }

    @Test fun lowercaseSpaceHyphenApostropheAndPeriodAreAccepted() {
        assertTrue(SpellKeyboard.accepts("a"))
        assertTrue(SpellKeyboard.accepts("z"))
        assertTrue(SpellKeyboard.accepts(" "))
        assertTrue(SpellKeyboard.accepts("-"))
        // R1-UI-06：单引号/弯引号/句点放行（o'clock / o’clock / Mr.）；弯引号在 SpellCheck 归一为直引号。
        assertTrue(SpellKeyboard.accepts("'"))
        assertTrue(SpellKeyboard.accepts("\u2019"))
        assertTrue(SpellKeyboard.accepts("."))
        assertFalse(SpellKeyboard.accepts("A"))
        assertFalse(SpellKeyboard.accepts("1"))
        assertFalse(SpellKeyboard.accepts(","))
        assertFalse(SpellKeyboard.accepts("app"))
        assertFalse(SpellKeyboard.accepts(""))
    }

    @Test fun apostropheAndPeriodWordsCanBeTypedAndJudged() {
        var s = ""
        "o'clock".forEach { c -> s = SpellKeyboard.append(s, c.toString(), SpellKeyboard.cap(true, 7)) }
        assertEquals("o'clock", s)
        assertTrue(SpellCheck.isCorrect(s, "o'clock"))
        // 目标词用弯引号、键盘输入直引号（或反之）都判正确。
        assertTrue(SpellCheck.isCorrect(s, "o\u2019clock"))
        assertTrue(SpellCheck.isCorrect("o\u2019clock", "o'clock"))
        var t = ""
        "mr.".forEach { c -> t = SpellKeyboard.append(t, c.toString(), SpellKeyboard.cap(true, 3)) }
        assertEquals("mr.", t)
        assertTrue(SpellCheck.isCorrect(t, "Mr."))
    }

    @Test fun hyphenatedWordCanBeTypedAndJudged() {
        // by-product：连字符键必须能拼进去，且 SpellCheck 判定通过。
        var s = ""
        "by-product".forEach { c -> s = SpellKeyboard.append(s, c.toString(), SpellKeyboard.cap(true, 10)) }
        assertEquals("by-product", s)
        assertTrue(SpellCheck.isCorrect(s, "by-product"))
        // CD-ROM 归一化后为 cd-rom，逐字符可拼。
        var t = ""
        "cd-rom".forEach { c -> t = SpellKeyboard.append(t, c.toString(), SpellKeyboard.cap(true, 6)) }
        assertTrue(SpellCheck.isCorrect(t, "CD-ROM"))
    }

    @Test fun appendStopsAtTargetLengthAndRejectsOtherKeys() {
        assertEquals("ap", SpellKeyboard.append("a", "p", 5))
        assertEquals("appp", SpellKeyboard.append("app", "p", 4))
        assertEquals("appp", SpellKeyboard.append("appp", "y", 4))
        assertEquals("app", SpellKeyboard.append("app", "x", 3))
        assertEquals("app", SpellKeyboard.append("app", "A", 10))
        assertEquals("ap ", SpellKeyboard.append("ap", " ", 10))
        assertEquals("ap", SpellKeyboard.append("ap", "  ", 10))
        assertEquals("ap", SpellKeyboard.append("ap", "!", 10))
    }

    @Test fun capOnlyBindsWhenLengthIsShown() {
        assertEquals(7, SpellKeyboard.cap(showLength = true, targetLength = 7))
        assertEquals(Int.MAX_VALUE, SpellKeyboard.cap(showLength = false, targetLength = 7))
    }

    @Test fun backspaceNeverGoesNegative() {
        assertEquals("app", SpellKeyboard.backspace("appl"))
        assertEquals("", SpellKeyboard.backspace(""))
        assertEquals("", SpellKeyboard.backspace("a"))
    }
}
