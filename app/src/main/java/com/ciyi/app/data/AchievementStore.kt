package com.ciyi.app.data

import com.ciyi.app.core.AchievementFacts
import com.ciyi.app.core.AchievementProgress
import com.ciyi.app.core.AchievementRules
import com.ciyi.app.core.AchievementSource
import com.ciyi.app.core.AchievementUnlock
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.time.LocalDate

internal class AchievementStore(private val db: JournalDatabase) {
    fun unlocks(): Map<String, AchievementUnlock> = db.query(
        "SELECT badge_id,unlocked_at,source FROM achievement_unlocks"
    ).associate { row ->
        val id = row["badge_id"] as String
        id to AchievementUnlock(id, integer(row["unlocked_at"]), AchievementSource.valueOf(row["source"] as String))
    }

    fun facts(boundaryHour: Int, now: Long): AchievementFacts {
        val horizon = now.coerceAtLeast(0L)
        val offset = boundaryHour.coerceIn(0, 23) * HOUR_MILLIS
        val wordDays = db.query(
            "SELECT date((at-$offset)/1000,'unixepoch','localtime') AS bucket,lexicon_id FROM (" +
                "SELECT at,lexicon_id FROM learning_events " +
                "WHERE kind IN ('REVIEW','PRACTICE') AND revoked=0 AND at>=0 AND at<=$horizon " +
                "UNION " +
                "SELECT r.at,r.lexicon_id FROM review_log r WHERE r.at>=0 AND r.at<=$horizon " +
                "AND NOT EXISTS(SELECT 1 FROM learning_events e WHERE e.log_id=r.id))"
        )
        val byDay = LinkedHashMap<Long, MutableSet<Long>>()
        for (row in wordDays) {
            val bucket = row["bucket"] as? String ?: continue
            val day = runCatching { LocalDate.parse(bucket).toEpochDay() }.getOrNull() ?: continue
            val wordId = integer(row["lexicon_id"])
            byDay.getOrPut(day) { linkedSetOf() }.add(wordId)
        }
        val summary = AchievementRules.summarizeWordIdsByDay(byDay)
        val reviewAttempts = count(
            "SELECT COUNT(*) AS n FROM review_log r LEFT JOIN learning_events e ON e.log_id=r.id " +
                "WHERE r.at>=0 AND r.at<=$horizon AND (e.id IS NULL OR e.revoked=0)"
        )
        val practiceAttempts = count(
            "SELECT COUNT(*) AS n FROM learning_events " +
                "WHERE kind='PRACTICE' AND revoked=0 AND at>=0 AND at<=$horizon"
        )
        val spellingCorrect = count(
            "SELECT COUNT(*) AS n FROM spell_log WHERE correct=1 AND at>=0 AND at<=$horizon"
        )
        val masteredWords = count(
            "SELECT COUNT(*) AS n FROM progress WHERE state>0 AND interval_days>=21"
        )
        return AchievementFacts(
            lifetimeWords = summary.lifetimeWords,
            longestLearningStreak = summary.longestLearningStreak,
            reviewAttempts = reviewAttempts,
            practiceAttempts = practiceAttempts,
            spellingCorrect = spellingCorrect,
            masteredWords = masteredWords,
        )
    }

    fun progress(boundaryHour: Int, now: Long, challengeMet: Boolean): List<AchievementProgress> =
        AchievementRules.evaluate(facts(boundaryHour, now).copy(challengeMet = challengeMet), now, unlocks())

    fun project(boundaryHour: Int, now: Long, challengeMet: Boolean): List<AchievementProgress> {
        check(db.inTransaction)
        val previous = unlocks()
        val result = AchievementRules.evaluate(facts(boundaryHour, now).copy(challengeMet = challengeMet), now, previous)
        result.forEach { progress ->
            val unlock = progress.unlock ?: return@forEach
            if (previous[unlock.badgeId] != unlock) write(unlock)
        }
        return result
    }

    fun restore(rows: JSONArray, replace: Boolean) {
        check(db.inTransaction)
        val incoming = AchievementCodec.decodeRows(rows)
        if (replace) db.execute("DELETE FROM achievement_unlocks")
        val merged = if (replace) emptyMap() else unlocks()
        val identity = merged.toMutableMap()
        for (unlock in incoming) {
            val local = identity[unlock.badgeId]
            if (local == null || unlock.unlockedAt < local.unlockedAt) {
                write(unlock)
                identity[unlock.badgeId] = unlock
            }
        }
    }

    private fun write(unlock: AchievementUnlock) {
        db.execute(
            "INSERT OR REPLACE INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES(?,?,?)",
            listOf(unlock.badgeId, unlock.unlockedAt, unlock.source.name)
        )
    }

    private fun count(sql: String): Int = (db.query(sql).single()["n"] as Number).toInt()

    private fun integer(value: Any?): Long = when (value) {
        is Byte, is Short, is Int, is Long -> (value as Number).toLong()
        is BigInteger -> value.toString().toLong()
        else -> error("徽章数据库字段必须是整数")
    }

    companion object {
        private const val HOUR_MILLIS = 3_600_000L
    }
}

internal object AchievementCodec {
    fun encode(unlock: AchievementUnlock): JSONObject = JSONObject()
        .put("badge_id", unlock.badgeId)
        .put("unlocked_at", unlock.unlockedAt)
        .put("source", unlock.source.name)

    fun decodeRows(rows: JSONArray): List<AchievementUnlock> {
        val seen = HashSet<String>()
        return (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            val badgeId = row.get("badge_id")
            require(badgeId is String && badgeId.isNotBlank() && seen.add(badgeId)) {
                "徽章记录 ${index + 1} 的 badge_id 为空、非字符串或重复"
            }
            val unlockedAt = integer(row.get("unlocked_at"))
            require(unlockedAt >= 0L) { "徽章记录 ${index + 1} 的 unlocked_at 不能为负" }
            val source = row.get("source")
            require(source is String) { "徽章记录 ${index + 1} 的 source 必须是字符串" }
            AchievementUnlock(badgeId, unlockedAt, AchievementSource.valueOf(source))
        }
    }

    private fun integer(value: Any): Long = when (value) {
        is Byte, is Short, is Int, is Long -> (value as Number).toLong()
        is BigInteger -> value.toString().toLong()
        else -> throw IllegalArgumentException("unlocked_at 必须是整数")
    }
}
