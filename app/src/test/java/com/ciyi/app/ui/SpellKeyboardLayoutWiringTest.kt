package com.ciyi.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * R1-b 86：R1-UI-06 拼写键盘 QWERTY + TD-01 键盘固定底部槽接线守卫。
 * 源码级断言 + 变异对照，防「固定三行 / 不横滚 / 宽屏限宽 / 退格在第 3 行 / 底行三键 / 键盘移出滚动列」回退。
 */
class SpellKeyboardLayoutWiringTest {

    @Test fun keypadUsesFixedQwertyRowsWithoutChunkingOrHorizontalScroll() {
        val source = spelling
        assertTrue(fixedQwertyContract(source))
        // 变异：恢复按屏宽 chunk 重排 → 断言转红。
        val rechunked = source.replaceFirst(
            "val letterRows = SpellKeyboard.ROWS",
            "val letterRows = SpellKeyboard.ROWS.chunked(7)"
        )
        assertFalse(fixedQwertyContract(rechunked))
        // 变异：恢复横向滚动 → 断言转红。
        val scrolling = source.replaceFirst(
            "Modifier.width(keyboardWidth).align(Alignment.Center)",
            "Modifier.horizontalScroll(rememberScrollState()).width(keyboardWidth)"
        )
        assertFalse(fixedQwertyContract(scrolling))
        // 变异：删掉 600dp 上限 → 断言转红。
        val uncapped = source.replaceFirst("minOf(maxWidth, KEYPAD_MAX_WIDTH)", "maxWidth")
        assertFalse(fixedQwertyContract(uncapped))
    }

    @Test fun keypadRowHeightStaysAtLeast48dpAndLabelsDoNotWrap() {
        assertEquals(48f, CiyiTokens.Size.touchTarget.value, 0.001f)
        val source = spelling
        assertTrue(source.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains("maxLines = 1,"))
        assertTrue(source.contains("softWrap = false"))
    }

    @Test fun backspaceIsOnThirdRowRightAndBottomRowKeepsThreeActions() {
        val source = spelling
        assertTrue(backspaceOnThirdRow(source))
        // 变异：把删除键放回底行 → 断言转红。
        val movedBack = source.replaceFirst("SpellKey(label = \"-\"", "SpellKey(label = \"删除\"")
        assertFalse(backspaceOnThirdRow(movedBack))
    }

    @Test fun keypadIsAFixedBottomSlotOutsideTheScrollColumn() {
        val source = spelling
        assertTrue(keypadFixedSlotWiring(source))
        // 变异：把键盘放回滚动 Column 内 → 断言转红。
        val insideScroll = source.replaceFirst(
            "Spacer(Modifier.height(keypadHeight + remainingSafeBottom))",
            "SpellKeypad(onLetter = {}, onSpace = {}, onBackspace = {}, onAction = {}, letterEnabled = true, actionLabel = \"检查\", actionEnabled = true)\n                Spacer(Modifier.height(keypadHeight + remainingSafeBottom))"
        )
        assertFalse(keypadFixedSlotWiring(insideScroll))
        // 变异：去掉底部留白 → 断言转红。
        assertFalse(keypadFixedSlotWiring(source.replaceFirst("Spacer(Modifier.height(keypadHeight + remainingSafeBottom))", "Spacer(Modifier.height(0.dp))")))
        // 变异：去掉固定底部对齐 → 断言转红。
        val unaligned = source.replaceFirst(
            "                Modifier\n                    .align(Alignment.BottomCenter)\n                    .fillMaxWidth()\n                    .navigationBarsPadding()",
            "                Modifier\n                    .fillMaxWidth()\n                    .navigationBarsPadding()"
        )
        assertFalse(keypadFixedSlotWiring(unaligned))
    }

    private fun fixedQwertyContract(source: String): Boolean {
        val keypad = keypadBody(source)
        return !source.contains("horizontalScroll")
            && !source.contains(".chunked(")
            && !source.contains("SpellKeyboard.rows(")
            && source.contains("private val KEYPAD_MAX_WIDTH = 600.dp")
            && source.contains("private const val KEYPAD_ROW1_KEYS = 10")
            && source.contains("minOf(maxWidth, KEYPAD_MAX_WIDTH)")
            && source.contains("val letterRows = SpellKeyboard.ROWS")
            && source.contains("letterRows.dropLast(1).forEach")
            && source.contains("letterRows.last().forEach")
            && !keypad.contains("compactHeight")
            && !keypad.contains("keysPerRow")
            && keypad.contains("val keyWidth = ((keyboardWidth - keyGap * (KEYPAD_ROW1_KEYS - 1)) / KEYPAD_ROW1_KEYS.toFloat())")
    }

    private fun backspaceOnThirdRow(source: String): Boolean {
        val keypad = keypadBody(source)
        val thirdRow = keypad.substringAfter("letterRows.last().forEach", "")
        val beforeActions = thirdRow.substringBefore("Row(\n                Modifier.width(keyboardWidth),\n                horizontalArrangement = Arrangement.spacedBy(keyGap)\n            )")
        val actions = keypad.substringAfter("horizontalArrangement = Arrangement.spacedBy(keyGap)\n            )")
        return beforeActions.contains("SpellKey(label = \"删除\"")
            && actions.contains("SpellKey(label = \"-\"")
            && actions.contains("SpellKey(label = \"空格\"")
            && actions.contains("SpellKey(label = actionLabel")
            && !actions.contains("SpellKey(label = \"删除\"")
    }

    private fun keypadFixedSlotWiring(source: String): Boolean {
        val scrollStart = source.indexOf("Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(spellScrollState))")
        val spacerAt = source.indexOf("Spacer(Modifier.height(keypadHeight + remainingSafeBottom))")
        val keypadAt = source.indexOf("SpellKeypad(")
        val scrollSection = if (scrollStart >= 0 && spacerAt > scrollStart) source.substring(scrollStart, spacerAt) else ""
        val betweenSpacerAndKeypad = if (spacerAt >= 0 && keypadAt > spacerAt) source.substring(spacerAt, keypadAt) else ""
        return scrollStart >= 0 && spacerAt > scrollStart && keypadAt > spacerAt &&
            !scrollSection.contains("SpellKeypad(") &&
            betweenSpacerAndKeypad.contains(".align(Alignment.BottomCenter)") &&
            betweenSpacerAndKeypad.contains(".navigationBarsPadding()") &&
            betweenSpacerAndKeypad.contains("if (showKeypad) {") &&
            source.contains("val bottomReserved = if (showKeypad) keypadHeight + remainingSafeBottom else remainingSafeBottom") &&
            source.contains("maxHeight - safeDrawingTop - headerHeight - bottomReserved") &&
            source.contains("val pickupBottom = size.height - with(density) { bottomReserved.toPx() }")
    }

    private fun keypadBody(source: String): String =
        source.substringAfter("private fun SpellKeypad(").substringBefore("@Composable\nprivate fun SpellKey(")

    private val spelling: String by lazy { source("src/main/java/com/ciyi/app/ui/SpellingScreen.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
