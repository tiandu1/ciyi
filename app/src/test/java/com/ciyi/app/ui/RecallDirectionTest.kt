package com.ciyi.app.ui

import com.ciyi.app.data.RecallDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.27.1 反向回忆方向解析：FORWARD 恒正、REVERSE 恒反、MIXED 按 uid 稳定交替。 */
class RecallDirectionTest {

    @Test fun forwardAlwaysFalse() {
        assertFalse(recallReverseFor(RecallDirection.FORWARD, "w1"))
        assertFalse(recallReverseFor(RecallDirection.FORWARD, "r1-100"))
    }

    @Test fun reverseAlwaysTrue() {
        assertTrue(recallReverseFor(RecallDirection.REVERSE, "w1"))
        assertTrue(recallReverseFor(RecallDirection.REVERSE, "anything"))
    }

    @Test fun mixedIsDeterministicPerUid() {
        // 同一 uid 两次判定结果一致（跨重建稳定，不会来回翻）。
        val uid = "w42"
        val first = recallReverseFor(RecallDirection.MIXED, uid)
        repeat(5) { assertEquals(first, recallReverseFor(RecallDirection.MIXED, uid)) }
    }

    @Test fun mixedSplitsAcrossUids() {
        // 造一批 uid，混合模式应同时出现正反两种（非全同）。
        val results = (1..200).map { recallReverseFor(RecallDirection.MIXED, "w$it") }
        assertTrue(results.any { it })
        assertTrue(results.any { !it })
        assertNotEquals(0, results.count { it })
        assertNotEquals(200, results.count { it })
    }
}
