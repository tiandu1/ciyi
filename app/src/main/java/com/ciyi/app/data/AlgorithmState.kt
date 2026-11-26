package com.ciyi.app.data

internal object AlgorithmState {
    fun of(db: JournalDatabase): AlgoMode? {
        val value = db.query(
            "SELECT value FROM learning_meta WHERE key='algorithm'",
            emptyList()
        ).singleOrNull()?.get("value") as? String ?: return null
        return AlgoMode.valueOf(value)
    }

    fun useFsrs(db: JournalDatabase): Boolean = when (of(db)) {
        AlgoMode.FSRS -> true
        AlgoMode.SM2, null -> false
    }
}
