package com.ciyi.app.benchmark

import android.os.SystemClock
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * WS3-3.1 Macrobenchmark 场景（BM-01..BM-05），对应 docs/Macrobenchmark引入方案-20261220.md。
 * 仅 :benchmark 测试模块（com.android.test），不进入 release APK；基线由 QA 在 emulator-5554 执行，
 * 真机 NR-10 维持 not-run。夹具由 QA 按方案 §3 注入并在收尾逐字节还原。
 */
@RunWith(AndroidJUnit4::class)
class CiyiBenchmarks {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    /** BM-01 冷启动：StartupTimingMetric（TTID/TTFD）。 */
    @Test
    fun bm01_coldStartup() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.COLD,
        iterations = ITERATIONS
    ) {
        pressHome()
        startActivityAndWait()
    }

    /** BM-02 大词库刷词：进入 feed 就绪后连续 10 次上滑翻卡，量首屏与翻卡帧。 */
    @Test
    fun bm02_largeBankFeedSwipe() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = ITERATIONS,
        setupBlock = {
            killProcess()
            pressHome()
            startActivityAndWait()
            awaitFeedReady()
        }
    ) {
        val x = device.displayWidth / 2
        val fromY = (device.displayHeight * 0.72f).toInt()
        val toY = (device.displayHeight * 0.28f).toInt()
        repeat(10) {
            device.swipe(x, fromY, x, toY, 300)
            SystemClock.sleep(450)
        }
    }

    /** BM-03 智能集合页：打开抽屉→智能集合→列表滚动 5 次。 */
    @Test
    fun bm03_smartCollectionsScroll() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = ITERATIONS,
        setupBlock = {
            killProcess()
            pressHome()
            startActivityAndWait()
            awaitFeedReady()
            openDrawerAndTap("智能集合")
            waitForDescStartsWith("今日到期")
        }
    ) {
        val x = device.displayWidth / 2
        val fromY = (device.displayHeight * 0.72f).toInt()
        val toY = (device.displayHeight * 0.32f).toInt()
        repeat(5) {
            device.swipe(x, fromY, x, toY, 300)
            SystemClock.sleep(350)
        }
    }

    /** BM-04 多义词表：智能集合→多义待巩固→词表滚动 5 次→点首词进详情→返回。 */
    @Test
    fun bm04_multiSenseCollectionWords() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = ITERATIONS,
        setupBlock = {
            killProcess()
            pressHome()
            startActivityAndWait()
            awaitFeedReady()
            openDrawerAndTap("智能集合")
            waitForDescStartsWith("多义待巩固")
            checkNotNull(device.findObject(By.descStartsWith("多义待巩固"))) {
                "未找到「多义待巩固」集合卡（检查 QA 多义词夹具是否注入）"
            }.click()
            waitForDescStartsWith("打开 ")
        }
    ) {
        val x = device.displayWidth / 2
        val fromY = (device.displayHeight * 0.72f).toInt()
        val toY = (device.displayHeight * 0.32f).toInt()
        repeat(5) {
            device.swipe(x, fromY, x, toY, 300)
            SystemClock.sleep(350)
        }
        val first = checkNotNull(device.findObject(By.descStartsWith("打开 "))) { "多义词表为空" }
        first.click()
        SystemClock.sleep(500)
        device.pressBack()
        waitForDescStartsWith("打开 ")
    }

    /** BM-05 批量选中：新入待学词表→长按首词进多选→连点 19 词至 20 选中并断言批量栏。 */
    @Test
    fun bm05_batchSelection() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.None(),
        iterations = ITERATIONS,
        setupBlock = {
            killProcess()
            pressHome()
            startActivityAndWait()
            awaitFeedReady()
            openDrawerAndTap("智能集合")
            waitForDescStartsWith("新入待学")
            checkNotNull(device.findObject(By.descStartsWith("新入待学"))) {
                "未找到「新入待学」集合卡（检查默认词库/夹具）"
            }.click()
            waitForDescStartsWith("打开 ")
        }
    ) {
        val firstRow = checkNotNull(device.findObject(By.descStartsWith("打开 "))) { "新入待学词表为空" }
        firstRow.longClick()
        check(device.wait(Until.hasObject(By.descStartsWith("未选 ")), WAIT_TIMEOUT_MS)) {
            "长按后未进入多选态"
        }
        repeat(19) {
            val next = device.findObject(By.descStartsWith("未选 ")) ?: error("可选词不足 20 个")
            next.click()
        }
        check(device.wait(Until.hasObject(By.text("已选 20 个词")), WAIT_TIMEOUT_MS)) {
            "未出现「已选 20 个词」批量操作栏"
        }
    }

    private fun MacrobenchmarkScope.awaitFeedReady() {
        // 只有词卡非空才渲染顶栏（LoadingScreen / EmptyFeed 没有该入口）。
        waitForDescStartsWith("打开词库与设置")
    }

    private fun MacrobenchmarkScope.waitForDescStartsWith(prefix: String, timeoutMs: Long = WAIT_TIMEOUT_MS) {
        check(device.wait(Until.hasObject(By.descStartsWith(prefix)), timeoutMs)) {
            "等待节点超时：descStartsWith($prefix)"
        }
    }

    private fun MacrobenchmarkScope.openDrawerAndTap(label: String) {
        waitForDescStartsWith("打开词库与设置")
        checkNotNull(device.findObject(By.desc("打开词库与设置"))) { "未找到抽屉入口" }.click()
        val deadline = SystemClock.uptimeMillis() + WAIT_TIMEOUT_MS
        var target = device.findObject(By.textContains(label))
        while (target == null && SystemClock.uptimeMillis() < deadline) {
            val x = device.displayWidth / 2
            device.swipe(x, (device.displayHeight * 0.78f).toInt(), x, (device.displayHeight * 0.42f).toInt(), 300)
            SystemClock.sleep(300)
            target = device.findObject(By.textContains(label))
        }
        checkNotNull(target) { "抽屉中未找到入口：$label" }.click()
        SystemClock.sleep(400)
    }

    private companion object {
        const val TARGET_PACKAGE = "com.ciyi.app"
        const val ITERATIONS = 5
        const val WAIT_TIMEOUT_MS = 10_000L
    }
}
