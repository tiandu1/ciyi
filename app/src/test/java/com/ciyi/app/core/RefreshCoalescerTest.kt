package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 挂件刷新的并发收敛：同时只跑一轮，后来的并成一轮补跑。 */
class RefreshCoalescerTest {

    @Test fun firstRequestOwnsTheRunAndSecondMergesIntoIt() {
        val c = RefreshCoalescer()
        assertTrue(c.request())
        assertFalse(c.request())
        assertTrue(c.isQueued())
    }

    @Test fun finishWithoutQueueReleasesOwnership() {
        val c = RefreshCoalescer()
        assertTrue(c.request())
        assertFalse(c.finish())
        assertFalse(c.isQueued())
        assertTrue("空闲后下一次请求要重新起任务", c.request())
    }

    @Test fun queuedRequestRunsExactlyOneExtraRound() {
        val c = RefreshCoalescer()
        assertTrue(c.request())
        assertFalse(c.request())
        assertFalse(c.request())
        assertTrue("期间有人排队，当前任务继续跑下一轮", c.finish())
        assertFalse("排队标记要吃掉，不能每轮都再跑一次", c.finish())
    }

    /** 模拟真实调用序列：跑一轮的同时来了 k 次请求，总共只应渲染 2 轮（当前 + 补跑）。 */
    @Test fun manyMergedRequestsStillProduceTwoRounds() {
        val c = RefreshCoalescer()
        var rounds = 0
        if (c.request()) {
            repeat(5) { c.request() }
            rounds++
            while (c.finish()) rounds++
        }
        assertEquals(2, rounds)
    }
}
