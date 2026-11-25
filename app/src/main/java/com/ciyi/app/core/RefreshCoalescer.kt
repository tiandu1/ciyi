package com.ciyi.app.core

/**
 * 「同一时刻只跑一个刷新，后来的请求并成一次补跑」的状态机。
 *
 * 挂件读库再写 RemoteViews 是异步的：两次刷新并发跑，先起的那次可能后落地，桌面就退回旧数字。
 * 只要把并发收敛成「正在跑 + 是否有人排队」，后到的请求不需要各自起任务。
 */
class RefreshCoalescer {

    private var running = false
    private var queued = false

    /** 调用方拿到 true 才需要真的排一次任务；false 表示这次已经并进正在进行的那次。 */
    @Synchronized
    fun request(): Boolean {
        if (running) {
            queued = true
            return false
        }
        running = true
        return true
    }

    /** 一轮渲染结束后调用：true 表示期间有人排队、当前任务要继续跑下一轮（仍持有所有权）。 */
    @Synchronized
    fun finish(): Boolean {
        if (!queued) {
            running = false
            return false
        }
        queued = false
        return true
    }

    /** 仅供测试与诊断：是否有请求正等着补跑。 */
    @Synchronized
    fun isQueued(): Boolean = queued
}
