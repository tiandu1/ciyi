package com.ciyi.app.core

object MeaningLayout {
    private const val POS = "(?:adj|adv|prep|conj|pron|art|interj|aux|num|det|vt|vi|n|v|a)\\."
    private val marker = Regex(
        "(?<![A-Za-z0-9_./])(?:$POS(?:[ \\t]*[&/][ \\t]*$POS)*|[1-9][0-9]?[.、]|[①-⑳])(?=[ \\t]|[\\p{IsHan}])"
    )
    private val lineBreak = Regex("\\r\\n|[\\r\\n]")

    fun format(raw: String): String {
        val protected = BooleanArray(raw.length)
        val brackets = ArrayDeque<Char>()
        val opening = "([（【{《“‘"
        val closing = ")]）】}》”’"
        var quote: Char? = null
        var escaped = false
        raw.forEachIndexed { index, char ->
            protected[index] = quote != null || brackets.isNotEmpty()
            val apostrophe = (char == '\'' || char == '’') && index > 0 && index + 1 < raw.length &&
                raw[index - 1].lowercaseChar() in 'a'..'z' && raw[index + 1].lowercaseChar() in 'a'..'z'
            if (quote != null) {
                if (char == quote && !escaped && !apostrophe) quote = null
                escaped = char == '\\' && !escaped
            } else if ((char == '"' || char == '\'') && !apostrophe) {
                quote = char
                escaped = false
            } else {
                val open = opening.indexOf(char)
                if (open >= 0) brackets.addLast(closing[open])
                else if (!apostrophe && brackets.lastOrNull() == char) brackets.removeLast()
            }
        }
        val out = StringBuilder(raw.length)
        var start = 0
        for (match in lineBreak.findAll(raw)) {
            out.append(formatLine(raw.substring(start, match.range.first), protected, start)).append(match.value)
            start = match.range.last + 1
        }
        return out.append(formatLine(raw.substring(start), protected, start)).toString()
    }

    private fun formatLine(line: String, protected: BooleanArray, offset: Int): String {
        val matches = marker.findAll(line).toList()
        if (matches.isEmpty()) return line
        val eligible = matches.filter { !protected[offset + it.range.first] }
        val breaks = mutableListOf<Int>()
        var endOfHeader = 0
        var hasBody = false
        var nextNumber = 1
        var numberStyle = ""
        for (match in eligible) {
            val at = match.range.first
            val gap = line.substring(endOfHeader, at)
            if (gap.isNotBlank()) hasBody = true
            val first = match.value.first()
            val numbered = first.isDigit() || first in '①'..'⑳'
            if (numbered) {
                val number = if (first in '①'..'⑳') first - '①' + 1 else match.value.dropLast(1).toInt()
                val style = if (first in '①'..'⑳') "circle" else match.value.last().toString()
                // A number in prose is not a heading; require a leading, ordered list.
                if (numberStyle.isEmpty() && (hasBody || endOfHeader > 0)) continue
                if (numberStyle.isNotEmpty() && (number != nextNumber || style != numberStyle)) continue
                nextNumber = number + 1
                numberStyle = style
            }
            if (hasBody) breaks += at
            hasBody = false
            endOfHeader = match.range.last + 1
        }
        if (breaks.isEmpty()) return line
        return buildString(line.length + breaks.size) {
            var start = 0
            for (at in breaks) {
                append(line, start, at).append('\n')
                start = at
            }
            append(line, start, line.length)
        }
    }
}
