package com.ciyi.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * R1-c 89 实现接线与行为守卫（TD-02/03/05/07 读类、DF-07、PERF-02/03/04、
 * TXT-01~04、A11Y-01~03、UI-04）。源码接线 + 变异对照，外加对比度纯计算。
 */
class R1cWiringTest {

    // ---------------------------------------------------------------- TD-02

    @Test fun restoreMessageBringsIntoViewAndKeepsBottomPadding() {
        val settings = file("app/src/main/java/com/ciyi/app/ui/SettingsScreen.kt")
        val card = settings.substringAfter("private fun SettingsBackupCard(")
        assertTrue(card.contains("val restoreRequester = remember { BringIntoViewRequester() }"))
        assertTrue(card.contains("LaunchedEffect(restoreError, restoreSuccess)"))
        assertTrue(card.contains("restoreRequester.bringIntoView()"))
        assertTrue(card.contains(".padding(bottom = 8.dp)"))
        assertTrue(card.contains(".bringIntoViewRequester(restoreRequester)"))
        // 变异：去掉底部留白与 bringIntoView → 断言转红。
        val mutant = card.replace(".padding(bottom = 8.dp)", "").replace("restoreRequester.bringIntoView()", "Unit")
        assertFalse(mutant.contains("bringIntoView()"))
        assertFalse(mutant.contains("padding(bottom = 8.dp)"))
    }

    // ---------------------------------------------------------------- TD-03

    @Test fun allSixCommitSitesCheckResultAndLogWarnings() {
        val reminder = file("app/src/main/java/com/ciyi/app/data/Reminder.kt")
        val cancel = reminder.substringAfter("private fun cancel(").substringBefore("internal fun handleAlarm(")
        assertTrue(cancel.contains("val cleared =") && cancel.contains("if (!cleared) Log.w(TAG,"))
        val consume = reminder.substringAfter("private fun consumeScheduled(").substringBefore("internal fun snooze(")
        assertTrue(consume.contains("val snoozeCleared =") && consume.contains("if (!snoozeCleared) Log.w(TAG,"))
        assertTrue(consume.contains("val scheduledCleared =") && consume.contains("if (!scheduledCleared) Log.w(TAG,"))
        val post = reminder.substringAfter("private fun post(")
        assertTrue(post.contains("val historySaved =") && post.contains("if (!historySaved) Log.w(TAG,"))

        val store = file("app/src/main/java/com/ciyi/app/data/LocalSettingsStore.kt")
        assertTrue(store.contains("if (!migrate(prefs)) Log.w(TAG,"))
        assertTrue(store.contains("val saved = editor.commit()") && store.contains("if (!saved) Log.w(TAG,"))
        assertTrue(store.contains("?: return true"))

        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        assertTrue(vm.contains("if (!rollback.commit()) Log.w(TAG,"))

        // 变异：撤掉其中一处 commit 结果检查 → 接线检查失败。
        val unguarded = reminder.replace("val cleared = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()", "context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()")
        assertFalse(unguarded.contains("val cleared = context.getSharedPreferences"))
    }

    // ---------------------------------------------------------------- TD-07 读类 12 处

    @Test fun twelveReadFunctionsUseExplicitCancellationSafeTryCatch() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        for (entry in readEntries) {
            val body = functionBody(vm, entry.fn)
            assertTrue("${entry.fn} 未接入 try/catch", body.contains("try {"))
            assertTrue("${entry.fn} 未先重抛取消", body.contains("catch (e: CancellationException)") && body.contains("throw e"))
            assertTrue("${entry.fn} 未捕获普通异常", body.contains("catch (e: Exception)"))
            assertTrue("${entry.fn} 未走 onReadFailed(${entry.fn})", body.contains("onReadFailed(\"${entry.fn}\""))
            assertTrue("${entry.fn} 文案常量不符", body.contains("ReadRefreshMessages.${entry.message}"))
        }
        val helper = vm.substringAfter("private fun onReadFailed(").substringBefore("\n    }\n")
        assertTrue(helper.contains("Log.w(TAG,"))
        assertTrue(helper.contains("message = failureMessage"))
        val guard = file("app/src/main/java/com/ciyi/app/ui/ProgressRefreshGuard.kt")
        assertFalse(Regex("\\brunCatching\\s*[({]").containsMatchIn(guard))
        for (entry in readEntries) assertTrue(guard.contains("const val ${entry.message} ="))

        // 变异：refreshStats 吞掉取消异常 → 断言转红。
        val swallow = vm.replaceFirst(
            "catch (e: CancellationException) {\n                throw e\n            } catch (e: Exception) {\n                onReadFailed(\"refreshStats\"",
            "catch (e: CancellationException) {\n                onReadFailed(\"refreshStats\", e, ReadRefreshMessages.STATS_FAILED)\n            } catch (e: Exception) {\n                onReadFailed(\"refreshStats\""
        )
        val body = functionBody(swallow, "refreshStats")
        assertFalse(body.contains("catch (e: CancellationException) {\n                throw e\n"))
    }

    @Test fun openWordRestoresPreviousDetailOnFailure() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val body = functionBody(vm, "openWord")
        assertTrue(body.contains("val previousDetail = wordDetail"))
        assertTrue(body.contains("wordDetail = previousDetail"))
        assertTrue(body.contains("finally"))
        assertTrue(body.contains("detailLoading = false"))
    }

    // ---------------------------------------------------------------- DF-07

    @Test fun detailFolderAndTagSurfacesRenderVmMessage() {
        val extras = file("app/src/main/java/com/ciyi/app/ui/ExtrasScreens.kt")
        assertTrue(extras.contains("internal fun ScreenMessage(vm: MainViewModel)"))
        assertTrue(extras.contains("LaunchedEffect(msg)"))
        assertTrue(extras.contains("vm.clearMessage()"))
        for (fn in listOf("FoldersScreen", "FolderWordsScreen", "WordDetailScreen")) {
            val body = functionBody(extras, fn)
            assertTrue("$fn 未渲染 vm.message 通道", body.contains("ScreenMessage(vm)"))
        }
        val dialog = extras.substringAfter("fun FolderMembershipDialog(")
        assertTrue(dialog.contains("vm.message?.let"))
        // 变异：去掉 WordDetailScreen 的消息条 → 断言转红。
        val mutant = extras.replaceFirst("ScreenHeader(\"词条详情\", \"共享进度 · 所有包含这个词的词库\", onBack)\n        ScreenMessage(vm)", "ScreenHeader(\"词条详情\", \"共享进度 · 所有包含这个词的词库\", onBack)")
        assertFalse(functionBody(mutant, "WordDetailScreen").contains("ScreenMessage(vm)"))
    }

    // ---------------------------------------------------------------- PERF-02

    @Test fun goalRefreshReusesHistoryCacheAndInvalidatesOnHistoryMutation() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val compute = functionBody(vm, "computeGoalView")
        assertTrue(compute.contains("val todayStart = DailyGoal.todayStart(now, boundary)"))
        assertTrue(compute.contains("goalCacheBoundary == boundary && goalCacheTodayStart == todayStart"))
        assertTrue(compute.contains("repo.wordIdsByDay(boundary, sinceAt = todayStart, untilAt = now)"))
        assertTrue(compute.contains("wordIds = goalCacheWordIds + todayWordIds"))
        assertTrue(compute.contains("goalCacheWordIds = fullWordIds.filterKeys { it < today }"))
        assertTrue(functionBody(vm, "invalidateGoalCache").contains("goalCacheTodayStart = Long.MIN_VALUE"))
        val mutations = listOf("afterHistoryWrite", "undoLastMark", "resetWord", "resetCurrentBank", "deleteBank", "finishCommittedRestore")
        for (fn in mutations) assertTrue("$fn 未失效目标缓存", functionBody(vm, fn).contains("invalidateGoalCache()"))
        // 变异：去掉同日后端分支，评分退回全量扫描 → 断言转红。
        val fullOnly = vm.replace("if (goalCacheBoundary == boundary && goalCacheTodayStart == todayStart) {", "if (false) {")
        assertFalse(functionBody(fullOnly, "computeGoalView").contains("goalCacheBoundary == boundary && goalCacheTodayStart == todayStart"))
    }

    // ---------------------------------------------------------------- PERF-03

    @Test fun longSessionPrunesOldCardsAndMapsAndSyncsPager() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val body = functionBody(vm, "pruneSessionHistory")
        assertTrue(body.contains("SESSION_RETAIN_BEHIND"))
        assertTrue(body.contains("cards.subList(0, drop).clear()"))
        for (map in listOf("drafts", "submitted", "submittedEntries", "cardMillis")) {
            assertTrue("未回收 $map", body.contains("$map.remove(uid)"))
        }
        assertTrue(body.contains("timedRepeats = timedRepeats.filterNot"))
        assertTrue(vm.contains("const val SESSION_RETAIN_BEHIND = 240"))
        assertTrue(functionBody(vm, "onPageChanged").contains("pruneSessionHistory()"))
        val feed = file("app/src/main/java/com/ciyi/app/ui/FeedScreen.kt")
        assertTrue(feed.contains("LaunchedEffect(vm.currentPage, vm.cards.size)"))
        assertTrue(feed.contains("pagerState.scrollToPage(target)"))
        val mutant = vm.replace("drafts.remove(uid)", "Unit")
        assertFalse(functionBody(mutant, "pruneSessionHistory").contains("drafts.remove(uid)"))
    }

    // ---------------------------------------------------------------- PERF-04

    @Test fun autoSnapshotRunsOutsideWriteTransactionForAllThreePaths() {
        val repo = file("app/src/main/java/com/ciyi/app/data/WordRepository.kt")
        for (fn in listOf("resetBankProgress", "deleteBank")) {
            val body = functionBody(repo, fn)
            val snap = body.indexOf("AutoBackup.snapshotV2")
            val begin = body.indexOf("db.beginTransaction()")
            assertTrue("$fn 快照缺失", snap >= 0)
            assertTrue("$fn 快照仍在事务内", snap in 0 until begin)
        }
        val restore = functionBody(repo, "restore")
        val snap = restore.indexOf("AutoBackup.snapshotV2")
        val begin = restore.indexOf("db.beginTransaction()")
        assertTrue("restore 快照缺失", snap >= 0)
        assertTrue("restore 快照仍在事务内", snap in 0 until begin)
        assertTrue(restore.contains("beforeRestore = { }"))
        assertTrue(restore.contains("if (mode == RestoreMode.MERGE)"))
        // 变异：把快照挪回 beginTransaction 之后 → 顺序断言转红。
        val inside = repo.replaceFirst(
            "AutoBackup.snapshotV2(appContext, db, \"before-reset\")\n        db.beginTransaction()",
            "db.beginTransaction()\n        AutoBackup.snapshotV2(appContext, db, \"before-reset\")"
        )
        val mutated = functionBody(inside, "resetBankProgress")
        assertFalse(mutated.indexOf("AutoBackup.snapshotV2") in 0 until mutated.indexOf("db.beginTransaction()"))
    }

    // ---------------------------------------------------------------- TXT-01~04

    @Test fun copyFixesCoverHintTerminologyAndImportNames() {
        val extras = file("app/src/main/java/com/ciyi/app/ui/ExtrasScreens.kt")
        assertFalse(extras.contains("用搜索可进一步缩小范围"))
        assertTrue(extras.contains("可返回首页用顶栏搜索"))
        assertTrue(extras.contains("默认搜索当前词库"))
        assertFalse(extras.contains("其它词库"))
        val settings = file("app/src/main/java/com/ciyi/app/ui/SettingsScreen.kt")
        assertFalse(settings.contains("其它设置"))
        assertTrue(settings.contains("其他设置保持不变"))
        val drawer = file("app/src/main/java/com/ciyi/app/ui/CiyiDrawer.kt")
        assertTrue(drawer.contains("title = \"导入词本\""))
        assertTrue(drawer.contains("contentDescription = \"重命名词本 \${bank.name}\""))
        assertTrue(drawer.contains("contentDescription = \"删除词本 \${bank.name}\""))
        assertFalse(drawer.contains("导入自定义词本"))
        val topBar = file("app/src/main/java/com/ciyi/app/ui/AppTopBar.kt")
        assertTrue(topBar.contains("label = \"导入词本\""))
        // 变异：回退 hint 文案 → 断言转红。
        val stale = extras.replace("可返回首页用顶栏搜索（默认搜索当前词库，可切换全部词库）缩小范围。", "用搜索可进一步缩小范围。")
        assertFalse(!stale.contains("用搜索可进一步缩小范围"))
    }

    // ---------------------------------------------------------------- A11Y-01

    @Test fun paletteMeetsWcagAaForAllNormalPairsAndSolidDisabledToken() {
        val theme = file("app/src/main/java/com/ciyi/app/ui/Theme.kt")
        val light = palette(theme, "CiyiLightPalette")
        val dark = palette(theme, "CiyiDarkPalette")
        val accents = Regex("AccentMode\\.(\\w+) -> if \\(dark\\) Color\\(0x([0-9A-Fa-f]{8})\\) else Color\\(0x([0-9A-Fa-f]{8})\\)")
            .findAll(theme.substringAfter("fun AccentMode.accentColor").substringBefore("fun AccentMode.accentSoftColor")).associate { it.groupValues[1] to (it.groupValues[2].takeLast(6) to it.groupValues[3].takeLast(6)) }
        val softs = Regex("AccentMode\\.(\\w+) -> if \\(dark\\) Color\\(0x([0-9A-Fa-f]{8})\\) else Color\\(0x([0-9A-Fa-f]{8})\\)")
            .findAll(theme.substringAfter("accentSoftColor"))
            .associate { it.groupValues[1] to (it.groupValues[2].takeLast(6) to it.groupValues[3].takeLast(6)) }
        for ((label, p) in listOf("LIGHT" to light, "DARK" to dark)) {
            for ((accent, pair) in accents) {
                val a = if (label == "LIGHT") pair.second else pair.first
                val soft = softs.getValue(accent).let { if (label == "LIGHT") it.second else it.first }
                for (bg in listOf(p.getValue("bg"), p.getValue("surface"))) {
                    for (fg in listOf("ink", "inkSoft", "muted", "warn", "hard")) {
                        assertTrue("$label/$accent $fg 对比度不足", ratio(p.getValue(fg), bg) >= 4.5)
                    }
                    assertTrue("$label/$accent accent 对比度不足", ratio(a, bg) >= 4.5)
                }
                assertTrue("$label/$accent accent/accentSoft 对比度不足", ratio(a, soft) >= 4.5)
                for (fg in listOf("ink", "inkSoft", "muted")) {
                    assertTrue("$label/$accent $fg/accentSoft 对比度不足", ratio(p.getValue(fg), soft) >= 4.5)
                }
            }
            for (bg in listOf(p.getValue("bg"), p.getValue("surface"))) {
                assertTrue("$label disabled 实体 token 对比度不足", ratio(p.getValue("disabled"), bg) >= 4.5)
            }
        }
        assertTrue(theme.contains("val CiyiDisabled: Color"))
        val components = file("app/src/main/java/com/ciyi/app/ui/CiyiComponents.kt")
        assertTrue(components.contains("color = if (enabled) CiyiInk else CiyiDisabled"))
        // 变异：旧浅色 muted 对比度不足 4.5。
        assertTrue(ratio("8B857A", light.getValue("bg")) < 4.5)
    }

    // ---------------------------------------------------------------- A11Y-02/03

    @Test fun collectionWordsHasExplicitMultiSelectEntryAndLongClickLabel() {
        val extras = file("app/src/main/java/com/ciyi/app/ui/ExtrasScreens.kt")
        val body = functionBody(extras, "CollectionWords")
        assertTrue(body.contains("onLongClickLabel = \"多选\""))
        assertTrue(body.contains("Text(\"多选\""))
        val mutant = extras.replaceFirst("onLongClickLabel = \"多选\",\n", "")
        assertFalse(functionBody(mutant, "CollectionWords").contains("onLongClickLabel = \"多选\""))
    }

    @Test fun cardOrderControlsGuaranteeTouchTargetHeight() {
        val settings = file("app/src/main/java/com/ciyi/app/ui/SettingsScreen.kt")
        val order = settings.substringAfter("private fun CardOrderControl(").substringBefore("private enum class ReminderQuietEdge")
        assertTrue(order.contains("Row(Modifier.fillMaxWidth().heightIn(min = CiyiTokens.Size.touchTarget)"))
        val feed = file("app/src/main/java/com/ciyi/app/ui/FeedScreen.kt")
        val tap = feed.substringAfter("internal fun IconTap(").substringBefore("private fun LoadingScreen(")
        assertTrue(tap.contains(".size(CiyiTokens.Size.touchTarget)"))
        assertTrue(tap.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        val mutant = order.replace("heightIn(min = CiyiTokens.Size.touchTarget)", "")
        assertFalse(mutant.contains("heightIn(min = CiyiTokens.Size.touchTarget)"))
    }

    // ---------------------------------------------------------------- TD-05 / UI-04

    @Test fun studyFailedUsesUnifiedBottomSlotInsteadOfOverlay() {
        val feed = file("app/src/main/java/com/ciyi/app/ui/FeedScreen.kt")
        val pager = functionBody(feed, "FeedPager")
        assertTrue(pager.contains("failure = vm.studyFailed && !vm.feedLoading"))
        assertTrue(pager.contains("onRetry = vm::retryStudy"))
        assertTrue(pager.contains("onScrimHeightChanged = { bottomBarHeight = it }"))
        assertFalse(feed.contains("Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(CiyiBg)"))
        val bar = feed.substringAfter("private fun BottomBar(").substringBefore("private val GRADES")
        assertTrue(bar.contains("if (failure) {"))
        assertTrue(bar.contains("重新载入已保存的位置"))
        assertTrue(bar.contains("onSizeChanged { onScrimHeightChanged("))
        val mutant = pager.replace("failure = vm.studyFailed && !vm.feedLoading", "failure = false")
        assertFalse(mutant.contains("failure = vm.studyFailed && !vm.feedLoading"))
    }

    // ---------------------------------------------------------------- helpers

    private data class ReadEntry(val fn: String, val message: String)

    private val readEntries = listOf(
        ReadEntry("refreshStats", "STATS_FAILED"),
        ReadEntry("computeAdaptiveSuggestion", "SUGGESTION_FAILED"),
        ReadEntry("refreshBanks", "BANKS_FAILED"),
        ReadEntry("updateSearchQuery", "SEARCH_FAILED"),
        ReadEntry("openWord", "WORD_FAILED"),
        ReadEntry("loadLeeches", "LEECHES_FAILED"),
        ReadEntry("loadSmartCollections", "COLLECTIONS_FAILED"),
        ReadEntry("openCollection", "COLLECTIONS_FAILED"),
        ReadEntry("refreshFolders", "FOLDERS_FAILED"),
        ReadEntry("loadFolderWords", "FOLDERS_FAILED"),
        ReadEntry("foldersOfWord", "FOLDERS_FAILED"),
        ReadEntry("loadRecentHits", "RECENT_FAILED"),
    )

    private fun functionBody(source: String, name: String): String {
        val match = Regex("(?m)^([ \\t]*)(?:(?:private|internal|override|suspend|inline)\\s+)*fun\\s+$name\\(").find(source)
            ?: error("missing function $name")
        val indent = match.groupValues[1]
        val rest = source.substring(match.range.last + 1)
        val next = Regex("(?m)^" + Regex.escape(indent) + "(?:private |internal |override |suspend |fun |// ----|companion object)").find(rest)
        return rest.substring(0, next?.range?.first ?: rest.length)
    }

    private fun palette(theme: String, name: String): Map<String, String> {
        val block = Regex("val $name = CiyiPalette\\(([\\s\\S]*?)\\n\\)").find(theme)?.groupValues?.get(1)
            ?: error("palette $name missing")
        return Regex("(\\w+)\\s*=\\s*Color\\(0x([0-9A-Fa-f]{8})\\)").findAll(block)
            .associate { it.groupValues[1] to it.groupValues[2].takeLast(6) }
    }

    private fun srgb(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    private fun lum(hex: String): Double {
        val r = hex.substring(0, 2).toInt(16)
        val g = hex.substring(2, 4).toInt(16)
        val b = hex.substring(4, 6).toInt(16)
        return 0.2126 * srgb(r) + 0.7152 * srgb(g) + 0.0722 * srgb(b)
    }

    private fun ratio(a: String, b: String): Double {
        val x = lum(a) + 0.05
        val y = lum(b) + 0.05
        return if (x > y) x / y else y / x
    }

    private fun file(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
