package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

enum class CardField(val label: String) {
    PART_OF_SPEECH("词性"),
    PHONETIC("音标"),
    MEANING("中文释义"),
    EXAMPLE("例句"),
    MNEMONIC("助记"),
    PERSONAL_NOTE("个人笔记")
}

enum class CardDensity(val label: String) {
    COMPACT("紧凑"),
    COMFORTABLE("舒适"),
    ROOMY("宽松")
}

data class CardDisplayPreferences(
    val order: List<CardField> = CardField.values().toList(),
    val density: CardDensity = CardDensity.COMFORTABLE,
    val autoSpeak: Boolean = false
) {
    fun normalized(): CardDisplayPreferences = copy(
        order = (order + CardField.values()).distinct(),
        density = density,
        autoSpeak = autoSpeak
    )

    fun move(field: CardField, steps: Int): CardDisplayPreferences {
        val current = normalized().order
        val from = current.indexOf(field)
        val to = (from + steps).coerceIn(0, current.lastIndex)
        if (from == to) return this
        val reordered = current.toMutableList().apply { add(to, removeAt(from)) }
        return copy(order = reordered)
    }

    fun toJson(): JSONObject = normalized().let { value ->
        JSONObject()
            .put("order", JSONArray(value.order.map { it.name }))
            .put("density", value.density.name)
            .put("autoSpeak", value.autoSpeak)
    }

    fun encode(): String = toJson().toString()

    companion object {
        fun fromJson(
            value: JSONObject?,
            fallback: CardDisplayPreferences = CardDisplayPreferences()
        ): CardDisplayPreferences {
            val base = fallback.normalized()
            if (value == null) return base
            val order = (value.opt("order") as? JSONArray)?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    val name = array.opt(index) as? String
                    CardField.values().firstOrNull { it.name == name }
                }
            } ?: base.order
            val densityName = value.opt("density") as? String
            return base.copy(
                order = (order + CardField.values()).distinct(),
                density = CardDensity.values().firstOrNull { it.name == densityName } ?: base.density,
                autoSpeak = (value.opt("autoSpeak") as? Boolean) ?: base.autoSpeak
            ).normalized()
        }

        fun decode(text: String?): CardDisplayPreferences {
            if (text == null) return CardDisplayPreferences()
            return try {
                val tokens = JSONTokener(text)
                val value = tokens.nextValue()
                if (value !is JSONObject || tokens.nextClean() != '\u0000') CardDisplayPreferences()
                else fromJson(value)
            } catch (_: JSONException) {
                CardDisplayPreferences()
            }
        }
    }
}
