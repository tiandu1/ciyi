package com.ciyi.app.benchmark

import android.os.SystemClock
import android.util.Log
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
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

    /** BM-02 大词库刷词：进入 feed 就绪后连续 10 次上滑翻卡（60 steps≈300ms 快滑，与 app 上滑提交手势一致），量首屏与翻卡帧。 */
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
            device.swipe(x, fromY, x, toY, SWIPE_STEPS)
            SystemClock.sleep(450)
        }
    }

    /**
     * BM-03 集合词表滚动（新入待学）：打开抽屉→智能集合→新入待学词表（400 行）→列表滚动 5 次。
     * 说明：智能集合首页仅 6 卡，1080×2340 下内容不满屏、swipe 不产生重绘（trace 无 renderthread slices，
     * QA 01:05 证据），故改测真正可滚的 400 行词表；方法名保留供 QA 选择器稳定使用。
     */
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
            waitForDescStartsWith("新入待学")
            checkNotNull(device.findObject(By.descStartsWith("新入待学"))) {
                "未找到「新入待学」集合卡（检查基线夹具）"
            }.click()
            waitForDescStartsWith("打开 ")
        }
    ) {
        val x = device.displayWidth / 2
        val fromY = (device.displayHeight * 0.72f).toInt()
        val toY = (device.displayHeight * 0.32f).toInt()
        repeat(5) {
            device.swipe(x, fromY, x, toY, SWIPE_STEPS)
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
            device.swipe(x, fromY, x, toY, SWIPE_STEPS)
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
        val firstRow = device.findObject(By.descStartsWith("打开 "))
            ?: failWithHierarchy("新入待学词表为空")
        firstRow.longClick()
        // 每次只点位于可点区域（多选工具栏之下、底部批量栏之上）的「未选」行；可见行不够时对列表区小滚再选。
        // 不改「选 20 个」语义（不用全选替代：全选=400 会改变场景口径）。
        if (!waitForSelectedCount(1)) failWithHierarchy("长按后未进入多选态（未出现「已选 1 个」）")
        var selected = 1
        var scrolls = 0
        val deadline = SystemClock.uptimeMillis() + BM05_SELECT_DEADLINE_MS
        while (selected < 20 && SystemClock.uptimeMillis() < deadline) {
            val target = findClickableUnselectedRow()
            if (target != null) {
                target.click()
                val next = selected + 1
                if (!waitForSelectedCount(next)) {
                    failWithHierarchy("连点未推进到已选 $next 个（点击后未出现「已选 $next 个」）")
                }
                selected = next
            } else {
                if (scrolls >= BM05_MAX_SCROLLS) {
                    failWithHierarchy("已选 $selected 个后找不到可点「未选」行（已滚动 $scrolls 次）")
                }
                val x = device.displayWidth / 2
                device.swipe(
                    x, (device.displayHeight * 0.60f).toInt(),
                    x, (device.displayHeight * 0.45f).toInt(),
                    SWIPE_STEPS
                )
                SystemClock.sleep(SWIPE_PAUSE_MS)
                scrolls++
            }
        }
        if (selected < 20) {
            failWithHierarchy("${BM05_SELECT_DEADLINE_MS}ms 内未选满 20 个（停在已选 $selected 个，滚动 $scrolls 次）")
        }
        // 批量操作栏是 Column 底部固定页脚（不在 LazyColumn 内，始终在视口内）；页头「已选 20 个」或页脚「已选 20 个词」任一命中即通过。
        val batchBar = device.wait(Until.hasObject(By.text("已选 20 个词")), WAIT_TIMEOUT_MS)
        if (!batchBar && !device.wait(Until.hasObject(By.text("已选 20 个")), WAIT_TIMEOUT_MS)) {
            failWithHierarchy("未出现「已选 20 个词」批量操作栏或页头「已选 20 个」")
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
        val deadline = SystemClock.uptimeMillis() + DRAWER_DEADLINE_MS
        var swipes = 0
        var target = device.findObject(By.textContains(label))
        while (target == null && swipes < DRAWER_MAX_SWIPES && SystemClock.uptimeMillis() < deadline) {
            // 兜底：新装/缺 drawer_sections 时「学习工具」分组默认收起，智能集合等入口未渲染；见到就先展开。
            device.findObject(By.desc("学习工具 分组，已收起"))?.click()
            target = device.findObject(By.textContains(label))
            if (target != null) break
            val x = device.displayWidth / 2
            device.swipe(
                x, (device.displayHeight * 0.78f).toInt(),
                x, (device.displayHeight * 0.30f).toInt(),
                SWIPE_STEPS
            )
            SystemClock.sleep(SWIPE_PAUSE_MS)
            swipes++
            target = device.findObject(By.textContains(label))
        }
        checkNotNull(target) { "抽屉中未找到入口：$label（滑动 $swipes 次）" }.click()
        SystemClock.sleep(400)
    }

    /**
     * BM-05：找出位于可点区域内的「未选 」行——visibleBounds 需在顶部多选工具栏（「全选」行）之下、
     * 底部批量栏（最下方的「已选 …」文案）之上；返回 null 表示当前可见行都被遮挡/已在区域外，需小滚列表。
     */
    private fun MacrobenchmarkScope.findClickableUnselectedRow(): UiObject2? {
        val toolbarBottom = device.findObject(By.text("全选"))?.visibleBounds?.bottom ?: return null
        val batchBarTop = device.findObjects(By.textStartsWith("已选 "))
            .maxByOrNull { it.visibleBounds.top }?.visibleBounds?.top ?: return null
        return device.findObjects(By.descStartsWith("未选 ")).firstOrNull { node ->
            val bounds = node.visibleBounds
            bounds.height() > 0 && bounds.top > toolbarBottom && bounds.bottom < batchBarTop
        }
    }

    /** 多选态计数判定：页头「已选 N 个」或底部批量栏「已选 N 个词」任一命中。 */
    private fun MacrobenchmarkScope.waitForSelectedCount(count: Int, timeoutMs: Long = SELECTION_STEP_TIMEOUT_MS): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() <= deadline) {
            if (device.findObject(By.text("已选 $count 个")) != null ||
                device.findObject(By.text("已选 $count 个词")) != null
            ) return true
            SystemClock.sleep(80)
        }
        return false
    }

    private fun MacrobenchmarkScope.failWithHierarchy(message: String): Nothing {
        dumpHierarchy(message)
        error(message)
    }

    /** 失败诊断：当前窗口层级写到 benchmark 进程 cacheDir，并把前若干字符写入 logcat（tag=CiyiBenchmark）。 */
    private fun MacrobenchmarkScope.dumpHierarchy(reason: String) {
        try {
            val context = InstrumentationRegistry.getInstrumentation().context
            val dir = File(context.cacheDir, "bm-diagnostics").apply { mkdirs() }
            val file = File(dir, "hierarchy-${System.currentTimeMillis()}.xml")
            device.dumpWindowHierarchy(file)
            val text = try {
                if (file.exists()) file.readText() else ""
            } catch (e: Exception) {
                ""
            }
            Log.e(LOG_TAG, "窗口层级转储（$reason）：${file.absolutePath}（${file.length()} B）")
            if (text.isNotEmpty()) {
                Log.e(LOG_TAG, "窗口层级（$reason）：\n${text.take(HIERARCHY_LOG_CHARS)}")
            }
        } catch (t: Throwable) {
            Log.e(LOG_TAG, "窗口层级转储失败（$reason）：${t.message}")
        }
    }

    private companion object {
        const val TARGET_PACKAGE = "com.ciyi.app"
        const val ITERATIONS = 5
        const val WAIT_TIMEOUT_MS = 10_000L
        // UiDevice.swipe 第 5 参是 steps 不是毫秒：每步约 sleep 5ms，60 steps ≈ 300ms 快滑带惯性（300 steps ≈ 1.5s 慢拖）。
        const val SWIPE_STEPS = 60
        const val SWIPE_PAUSE_MS = 350L
        const val DRAWER_MAX_SWIPES = 8
        const val DRAWER_DEADLINE_MS = 25_000L
        const val LOG_TAG = "CiyiBenchmark"
        const val HIERARCHY_LOG_CHARS = 6000
        const val SELECTION_STEP_TIMEOUT_MS = 3_000L
        const val BM05_MAX_SCROLLS = 6
        const val BM05_SELECT_DEADLINE_MS = 25_000L
    }
}
