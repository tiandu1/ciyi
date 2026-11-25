package com.ciyi.app.data

import com.ciyi.app.core.Fsrs
import com.ciyi.app.core.Sm2
import org.json.JSONArray

object ReviewHistory {
    enum class Kind { REVIEW, PRACTICE, SWITCH, RESET, SOFTEN, BASELINE }

    data class Event(
        val id: Long,
        val key: String,
        val wordId: Long,
        val bankId: Long,
        val kind: Kind,
        val grade: Int,
        val at: Long,
        val useFsrs: Boolean,
        val logId: Long?,
        val before: ProgressSnapshot?,
        val after: ProgressSnapshot?,
        val audit: String = "[]",
        val revoked: Boolean = false,
        /** 这张卡片从成为当前页到提交的活跃前台毫秒；null = 没有记录（1.13 之前的事件、被快甩划过的卡）。 */
        val durationMs: Long? = null
    )

    fun apply(before: ProgressSnapshot?, event: Event): ProgressSnapshot? {
        if (event.revoked) return before
        return when (event.kind) {
            Kind.REVIEW -> schedule(before, event.grade, event.at, event.useFsrs)
            Kind.PRACTICE -> before
            Kind.SWITCH -> before?.let { switch(it, event.useFsrs) }
            Kind.RESET -> null
            Kind.SOFTEN -> before?.copy(
                ease = maxOf(1.3, before.ease - 0.25), intervalDays = 1,
                dueAt = event.at, lapses = 0,
                sm2IntervalDays = 1, fsrsIntervalDays = 1,
                fsrsStability = maxOf(0.1, minOf(1.0, before.fsrsStability))
            )
            Kind.BASELINE -> event.after
        }
    }

    fun replay(events: List<Event>): List<Event> {
        var state = events.firstOrNull()?.before
        return events.map { event ->
            val next = apply(state, event)
            event.copy(before = state, after = next).also { state = next }
        }
    }

    fun schedule(before: ProgressSnapshot?, grade: Int, at: Long, useFsrs: Boolean): ProgressSnapshot {
        require(grade in listOf(Sm2.GRADE_AGAIN, Sm2.GRADE_HARD, Sm2.GRADE_GOOD))
        val previous = before?.let { Sm2.Memory(it.state, it.ease, it.intervalDays, it.reps, it.lapses) }
            ?: Sm2.Memory()
        val sm2 = if (useFsrs) null else Sm2.schedule(previous, grade, at)
        val fsrs = if (!useFsrs) null else Fsrs.schedule(
            Fsrs.Memory(
                state = before?.fsrsState ?: 0, stability = before?.fsrsStability ?: 0.0,
                difficulty = before?.fsrsDifficulty ?: 0.0, intervalDays = before?.fsrsIntervalDays ?: 0,
                reps = before?.reps ?: 0, lapses = before?.lapses ?: 0,
                lastReviewAt = before?.fsrsLastReviewAt ?: 0L
            ), Fsrs.ratingFor(grade), at
        )
        return ProgressSnapshot(
            state = fsrs?.memory?.state ?: sm2!!.memory.state,
            ease = sm2?.memory?.ease ?: previous.ease,
            intervalDays = fsrs?.memory?.intervalDays ?: sm2!!.memory.intervalDays,
            reps = fsrs?.memory?.reps ?: sm2!!.memory.reps,
            lapses = fsrs?.memory?.lapses ?: sm2!!.memory.lapses,
            dueAt = fsrs?.dueAt ?: sm2!!.dueAt, lastReviewAt = at, lastGrade = grade,
            fsrsState = fsrs?.memory?.state ?: before?.fsrsState ?: 0,
            fsrsStability = fsrs?.memory?.stability ?: before?.fsrsStability ?: 0.0,
            fsrsDifficulty = fsrs?.memory?.difficulty ?: before?.fsrsDifficulty ?: 0.0,
            fsrsIntervalDays = fsrs?.memory?.intervalDays ?: before?.fsrsIntervalDays ?: 0,
            fsrsLastReviewAt = fsrs?.memory?.lastReviewAt ?: before?.fsrsLastReviewAt ?: 0L,
            sm2State = sm2?.memory?.state ?: before?.let { if (it.sm2State > 0) it.sm2State else it.state } ?: 0,
            sm2IntervalDays = sm2?.memory?.intervalDays
                ?: before?.let { if (it.sm2State > 0) it.sm2IntervalDays else it.intervalDays } ?: 0
        )
    }

    fun switch(snapshot: ProgressSnapshot, toFsrs: Boolean): ProgressSnapshot {
        var s = snapshot
        if (toFsrs) {
            if (s.fsrsLastReviewAt == 0L && s.state > 0) {
                s = s.copy(
                    fsrsState = s.state, fsrsStability = maxOf(0.1, s.intervalDays.toDouble()),
                    fsrsDifficulty = (1 + (2.8 - s.ease) * 6).coerceIn(1.0, 10.0),
                    fsrsIntervalDays = s.intervalDays, fsrsLastReviewAt = s.lastReviewAt,
                    sm2State = if (s.sm2State > 0) s.sm2State else s.state,
                    sm2IntervalDays = if (s.sm2State > 0) s.sm2IntervalDays else s.intervalDays
                )
            }
            val due = if (s.fsrsLastReviewAt > 0) s.fsrsLastReviewAt + s.fsrsIntervalDays * Sm2.MS_DAY else 0L
            return s.copy(state = s.fsrsState, intervalDays = s.fsrsIntervalDays, dueAt = due)
        }
        if (s.sm2State == 0 && s.fsrsLastReviewAt > 0) {
            s = s.copy(sm2State = s.fsrsState, sm2IntervalDays = s.fsrsIntervalDays,
                ease = (2.8 - (s.fsrsDifficulty - 1) / 6).coerceIn(1.3, 2.8))
        }
        val due = if (s.sm2State > 0 && s.lastReviewAt > 0) s.lastReviewAt + s.sm2IntervalDays * Sm2.MS_DAY else 0L
        return s.copy(state = s.sm2State, intervalDays = s.sm2IntervalDays, dueAt = due)
    }

    fun encode(s: ProgressSnapshot?): String = if (s == null) "null" else JSONArray(listOf(
        s.state, s.ease, s.intervalDays, s.reps, s.lapses, s.dueAt, s.lastReviewAt, s.lastGrade,
        s.fsrsState, s.fsrsStability, s.fsrsDifficulty, s.fsrsIntervalDays, s.fsrsLastReviewAt,
        s.sm2State, s.sm2IntervalDays
    )).toString()

    fun decode(json: String): ProgressSnapshot? {
        if (json == "null") return null
        val a = JSONArray(json)
        require(a.length() == 15)
        return ProgressSnapshot(a.getInt(0), a.getDouble(1), a.getInt(2), a.getInt(3), a.getInt(4),
            a.getLong(5), a.getLong(6), a.getInt(7), a.getInt(8), a.getDouble(9), a.getDouble(10),
            a.getInt(11), a.getLong(12), a.getInt(13), a.getInt(14))
    }
}
