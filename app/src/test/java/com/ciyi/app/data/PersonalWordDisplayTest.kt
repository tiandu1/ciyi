package com.ciyi.app.data

import org.junit.Assert.*
import org.junit.Test

class PersonalWordDisplayTest {
    private val original = Word(1, 2, "bank", "/bæŋk/", "n.", "银行", "A bank.", "一家银行。", "原助记", 7)

    @Test fun missingPersonalContentUsesOriginalFields() {
        assertEquals("银行", original.displayMeaning)
        assertEquals("A bank.", original.displayExample)
        assertEquals("一家银行。", original.displayExampleZh)
        assertEquals("原助记", original.displayMnemonic)
        assertEquals("", original.personalNote)
    }

    @Test fun partialPersonalContentDoesNotReplaceOtherFieldsOrOriginals() {
        val word = original.copy(personal = PersonalWordContent(meaning = "河岸", note = "别忘了另一义项"))
        assertEquals("河岸", word.displayMeaning)
        assertEquals("银行", word.meaning)
        assertEquals(original.example, word.displayExample)
        assertEquals(original.exampleZh, word.displayExampleZh)
        assertEquals(original.mnemonic, word.displayMnemonic)
        assertEquals("别忘了另一义项", word.personalNote)
        assertEquals(original, word.copy(personal = null))
    }

    @Test fun emptyPersonalFieldsRemainEmptyRatherThanFallingBack() {
        val word = original.copy(personal = PersonalWordContent("", "", "", "", ""))
        assertEquals(listOf("", "", "", ""), listOf(word.displayMeaning, word.displayExample,
            word.displayExampleZh, word.displayMnemonic))
        assertEquals("银行", word.meaning)
    }

    @Test fun restoredOriginalContentCanKeepPersonalNoteAcrossBanks() {
        val content = PersonalWordContent(note = "个人提示")
        val word = original.copy(personal = content)
        assertEquals("银行", word.displayMeaning)
        assertEquals("个人提示", word.personalNote)
        val anotherBank = word.copy(bankId = 3, ord = 22)
        assertEquals(word.displayMeaning, anotherBank.displayMeaning)
        assertEquals(word.personalNote, anotherBank.personalNote)
    }

    @Test fun replacingCardContentKeepsLearningIdentityAndFlags() {
        val card = SessionCard("session/one", original, review = true, dueAt = 123, repeat = true)
        val revised = card.copy(word = original.copy(personal = PersonalWordContent(note = "memo")))
        assertEquals(card.uid, revised.uid)
        assertEquals(card.review, revised.review)
        assertEquals(card.dueAt, revised.dueAt)
        assertEquals(card.repeat, revised.repeat)
        assertEquals(card.word.id, revised.word.id)
        assertEquals(card.word.bankId, revised.word.bankId)
    }
}
