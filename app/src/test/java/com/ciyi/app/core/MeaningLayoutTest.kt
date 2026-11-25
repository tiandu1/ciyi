package com.ciyi.app.core

import com.ciyi.app.data.PersonalWordContent
import com.ciyi.app.data.Word
import org.junit.Assert.assertEquals
import org.junit.Test

class MeaningLayoutTest {
    private val original = Word(
        id = 1L,
        bankId = 2L,
        headword = "bank",
        phonetic = "/bæŋk/",
        pos = "n.",
        meaning = "n. 银行 v. 倾斜",
        example = "A bank.",
        exampleZh = "一家银行。",
        mnemonic = "原助记",
        ord = 7
    )

    @Test
    fun explicitPartsOfSpeechStartNewLinesEvenWithoutSpaceBeforeChinese() {
        val labels = listOf(
            "n.", "v.", "vt.", "vi.", "adj.", "adv.", "prep.", "conj.",
            "pron.", "art.", "interj.", "aux.", "num.", "det.", "a."
        )
        for (label in labels) {
            assertEquals(
                label,
                "前一释义；\n${label}后一释义",
                MeaningLayout.format("前一释义；${label}后一释义")
            )
        }
    }

    @Test
    fun multiplePartsOfSpeechSplitWithoutAddingNumbersOrBullets() {
        assertEquals(
            "n. 银行；河岸;堤岸 \nv. 倾斜；转弯 \nvt. 存入 \nvi. 转向",
            MeaningLayout.format("n. 银行；河岸;堤岸 v. 倾斜；转弯 vt. 存入 vi. 转向")
        )
    }

    @Test
    fun semicolonsBetweenSynonymsDoNotCreateBoundaries() {
        for (raw in listOf("银行; 河岸；堤岸", "n. 银行; 河岸；堤岸", "明亮；清楚; 清晰；")) {
            assertEquals(raw, MeaningLayout.format(raw))
        }
    }

    @Test
    fun textWithoutExplicitBoundariesIsUnchanged() {
        for (raw in listOf(
            "  这是完整释义，没有额外词性或编号。  ",
            "a river bank, or the side of a hill.",
            "说明：保持原文（包括标点）、空白和顺序。"
        )) {
            assertEquals(raw, MeaningLayout.format(raw))
        }
    }

    @Test
    fun consecutiveDotNumbersAtLineStartBecomeSeparateLines() {
        assertEquals(
            "  1. 第一义 \n2. 第二义 \n3. 第三义  ",
            MeaningLayout.format("  1. 第一义 2. 第二义 3. 第三义  ")
        )
        assertEquals("1.甲 \n2.乙 \n3.丙", MeaningLayout.format("1.甲 2.乙 3.丙"))
    }

    @Test
    fun consecutiveCircledNumbersKeepTheirOriginalSymbols() {
        assertEquals("①第一义\n②第二义\n③第三义", MeaningLayout.format("①第一义②第二义③第三义"))
    }

    @Test
    fun consecutiveChineseSeparatorNumbersKeepTheirPunctuation() {
        assertEquals("1、第一义 \n2、第二义 \n3、第三义", MeaningLayout.format("1、第一义 2、第二义 3、第三义"))
    }

    @Test
    fun numbersInsideProseDoNotBecomeListHeadings() {
        for (raw in listOf(
            "释义见 1. 说明 2. 补充",
            "释义见① 说明② 补充",
            "共有 1、苹果 2、梨",
            "n. 参考 1. 说明 2. 补充"
        )) {
            assertEquals(raw, MeaningLayout.format(raw))
        }
    }

    @Test
    fun nonconsecutiveOrMixedStyleNumbersAreNotSplitAsAList() {
        for (raw in listOf(
            "1. 第一义 3. 第三义",
            "①第一义③第三义",
            "1. 第一义 2、第二义",
            "1. 第一义 ②第二义",
            "①第一义 2. 第二义"
        )) {
            assertEquals(raw, MeaningLayout.format(raw))
        }
    }

    @Test
    fun decimalsAndVersionNumbersAreNotHeadings() {
        for (raw in listOf(
            "3.14 是圆周率；2.50 是金额",
            "版本 1.2.3；v2.0.1；10.11.12",
            "1.2.3 是版本；3.14 是数值"
        )) {
            assertEquals(raw, MeaningLayout.format(raw))
        }
        assertEquals(
            "n. 版本 1.2.3；数值 3.14 \nv. 升级至 2.0",
            MeaningLayout.format("n. 版本 1.2.3；数值 3.14 v. 升级至 2.0")
        )
    }

    @Test
    fun partsOfSpeechInsideEnglishWordsOrIdentifiersAreNotMatched() {
        val raw = "an. run. div. xv. madj. badv. xprep. xconj. xpron. xart. xvt. xvi. _n. /v. .adj. 2adv."
        assertEquals(raw, MeaningLayout.format(raw))
        assertEquals("$raw \nn. 真正的词性", MeaningLayout.format("$raw n. 真正的词性"))
    }

    @Test
    fun bracketedMarkersStayInlineAndOutsideMarkersStillSplit() {
        val delimiters = listOf("(" to ")", "（" to "）", "[" to "]", "【" to "】", "{" to "}", "《" to "》")
        for ((open, close) in delimiters) {
            val quoted = "说明${open}n. 名词 v. 动词${close} "
            assertEquals("$quoted\nadj. 形容词", MeaningLayout.format("${quoted}adj. 形容词"))
        }
        assertEquals(
            "说明（n. 名词【v. 动词】） \nadj. 形容词",
            MeaningLayout.format("说明（n. 名词【v. 动词】） adj. 形容词")
        )
        assertEquals(
            "1. 第一义（2. 示例 3. 例子） \n2. 第二义",
            MeaningLayout.format("1. 第一义（2. 示例 3. 例子） 2. 第二义")
        )
    }

    @Test
    fun quotedMarkersStayInlineIncludingSingleQuotes() {
        // 引用中的词性是原文内容，不是释义分段；单双引号遵循同一契约。
        val delimiters = listOf("\"" to "\"", "“" to "”", "‘" to "’", "'" to "'")
        for ((open, close) in delimiters) {
            val quoted = "释义${open}n. 名词 v. 动词${close} "
            assertEquals("$quoted\nadj. 形容词", MeaningLayout.format("${quoted}adj. 形容词"))
        }
    }

    @Test
    fun bracketAndQuoteProtectionSurvivesExistingLineBreaks() {
        // 原有换行不应把尚未闭合的括号或引用变成普通正文。
        val delimiters = listOf("(" to ")", "（" to "）", "\"" to "\"", "“" to "”")
        for ((open, close) in delimiters) {
            val quoted = "说明${open}n. 名词\r\n补充 v. 动词${close} "
            assertEquals("$quoted\nadj. 形容词", MeaningLayout.format("${quoted}adj. 形容词"))
        }
    }

    @Test
    fun apostrophesInsideEnglishWordsDoNotOpenOrCloseQuotes() {
        assertEquals("n. one's bank \nv. don't tilt", MeaningLayout.format("n. one's bank v. don't tilt"))
        assertEquals(
            "说明'n. one's bank v. don't tilt' \nadj. 倾斜的",
            MeaningLayout.format("说明'n. one's bank v. don't tilt' adj. 倾斜的")
        )
    }

    @Test
    fun curlyApostropheInsideAQuotationDoesNotEndTheQuotation() {
        val raw = "说明‘don’t v. 动词’"
        assertEquals(raw, MeaningLayout.format(raw))
        assertEquals("$raw \nadj. 形容词", MeaningLayout.format("$raw adj. 形容词"))
    }

    @Test
    fun mixedNumberingAfterPartOfSpeechDoesNotBecomeAListOnTheSecondPass() {
        val formatted = MeaningLayout.format("①甲 v. 1.乙 2.丙")
        assertEquals("①甲 \nv. 1.乙 2.丙", formatted)
        assertEquals(formatted, MeaningLayout.format(formatted))
        assertEquals("v. 1.乙 2.丙", MeaningLayout.format("v. 1.乙 2.丙"))
    }

    @Test
    fun joinedPartsOfSpeechRemainOneHeadingWithOriginalSpacing() {
        for (heading in listOf("n. & v.", "n./v.", "n. / v.", "n.\t& \tv.", "vt./vi.")) {
            assertEquals("$heading 工作；劳动", MeaningLayout.format("$heading 工作；劳动"))
            assertEquals(
                "说明；\n$heading 工作；劳动 \nadj. 工作的",
                MeaningLayout.format("说明；$heading 工作；劳动 adj. 工作的")
            )
        }
    }

    @Test
    fun numberAndImmediatelyFollowingPartOfSpeechStayTogether() {
        assertEquals(
            "1. n. 银行 \n2. v. 倾斜 \n3. adj. 倾斜的",
            MeaningLayout.format("1. n. 银行 2. v. 倾斜 3. adj. 倾斜的")
        )
        assertEquals(
            "① n. 银行 \n② v. 倾斜",
            MeaningLayout.format("① n. 银行 ② v. 倾斜")
        )
        assertEquals(
            "1.\tn. & v. 工作 \n2.\tadj. 工作的",
            MeaningLayout.format("1.\tn. & v. 工作 2.\tadj. 工作的")
        )
    }

    @Test
    fun crlfTabsSpacesAndExistingLineEndingsArePreservedExactly() {
        val raw = "\t n. 银行；河岸 \t v. 倾斜  \r\n\r\n  adj. 陡峭的\t adv. 陡峭地 \r末行  \n"
        val expected = "\t n. 银行；河岸 \t \nv. 倾斜  \r\n\r\n  adj. 陡峭的\t \nadv. 陡峭地 \r末行  \n"
        assertEquals(expected, MeaningLayout.format(raw))
    }

    @Test
    fun formattingIsIdempotentAndDoesNotAddBlankLinesToFormattedText() {
        val alreadyFormatted = "  n. 名词\r\n\r\n\tv. 动词\nadj. 形容词\r"
        assertEquals(alreadyFormatted, MeaningLayout.format(alreadyFormatted))
        for (raw in listOf(
            "n. 名词 v. 动词",
            "1. n. 银行 2. v. 倾斜 3. adj. 倾斜的",
            "①第一义②第二义③第三义",
            "n. & v. 工作 adj. 工作的",
            "说明（n. 名词 v. 动词） adj. 形容词",
            "\t n. 名词 \t v. 动词  \r\n  adj. 形容词 adv. 副词 \r",
            alreadyFormatted
        )) {
            val formatted = MeaningLayout.format(raw)
            assertEquals(formatted, MeaningLayout.format(formatted))
        }
    }

    @Test
    fun emptyAndWhitespaceOnlyStringsAreUnchanged() {
        // format 接受非空类型 String；无内容以空串测试，不人为传入 null。
        for (raw in listOf("", " ", "\t  ", "\r\n", " \t\r\n\n\r ", "\u3000\u00a0")) {
            assertEquals(raw, MeaningLayout.format(raw))
        }
    }

    @Test
    fun veryLongTextIsNotTruncatedAndStillFormatsItsBoundary() {
        val body = "同义；近义;释义 \t".repeat(20_000)
        assertEquals(body, MeaningLayout.format(body))
        assertEquals("$body\nadj. 最后一义  ", MeaningLayout.format("${body}adj. 最后一义  "))
    }

    @Test
    fun displayMeaningFallbackAndExplicitEmptyRevisionRemainUnchanged() {
        for (personal in listOf(null, PersonalWordContent(note = "仅有注记"))) {
            val word = original.copy(personal = personal)
            val snapshot = word.copy()
            assertEquals("n. 银行 v. 倾斜", word.displayMeaning)
            assertEquals("n. 银行 \nv. 倾斜", MeaningLayout.format(word.displayMeaning))
            assertEquals("n. 银行 v. 倾斜", word.displayMeaning)
            assertEquals(snapshot, word)
        }
        val emptyRevision = original.copy(personal = PersonalWordContent(meaning = ""))
        assertEquals("", emptyRevision.displayMeaning)
        assertEquals("", MeaningLayout.format(emptyRevision.displayMeaning))
        assertEquals("", emptyRevision.displayMeaning)
        assertEquals(original.meaning, emptyRevision.meaning)
    }

    @Test
    fun formattingPersonalDisplayMeaningDoesNotRewriteStoredContent() {
        val revised = "\t n. 河岸；堤岸 \t v. 储存 \r\n个人补充；不拆分  "
        val personal = PersonalWordContent(meaning = revised, note = "个人注记")
        val word = original.copy(personal = personal)
        val snapshot = word.copy(personal = personal.copy())
        assertEquals(revised, word.displayMeaning)
        assertEquals(
            "\t n. 河岸；堤岸 \t \nv. 储存 \r\n个人补充；不拆分  ",
            MeaningLayout.format(word.displayMeaning)
        )
        assertEquals(revised, word.displayMeaning)
        assertEquals(revised, word.personal?.meaning)
        assertEquals("n. 银行 v. 倾斜", word.meaning)
        assertEquals(snapshot, word)
        assertEquals(original, word.copy(personal = null))
    }
}
