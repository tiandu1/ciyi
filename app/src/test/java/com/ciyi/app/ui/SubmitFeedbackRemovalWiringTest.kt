package com.ciyi.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * T12（1.28.8(85)，老板 seq 502）：刷卡页提交后底部不再显示 UndoBar 与「已记录XX」提交反馈。
 * 撤销能力保留：抽屉「撤销上一次标记 / 还有 N 步可撤销」、集合页独立 BatchUndoBar、非提交类 message 通道不动。
 */
class SubmitFeedbackRemovalWiringTest {

    @Test fun feedScreenNoLongerRendersSubmitUndoBar() {
        val source = feed
        assertTrue(feedHasNoSubmitUndoFeedback(source))
        val withBar = source + "\nprivate fun UndoBar(text: String) {}\n"
        assertFalse(feedHasNoSubmitUndoFeedback(withBar))
        val withVisible = source + "\nvar undoVisible by remember { mutableStateOf(false) }\n"
        assertFalse(feedHasNoSubmitUndoFeedback(withVisible))
        val withDelay = source.replaceFirst(
            "LaunchedEffect(vm.message)",
            "delay(5000)\n        LaunchedEffect(vm.message)"
        )
        assertFalse(feedHasNoSubmitUndoFeedback(withDelay))
        val withDismiss = source.replaceFirst(
            "LaunchedEffect(vm.message)",
            "vm.dismissUndo()\n        LaunchedEffect(vm.message)"
        )
        assertFalse(feedHasNoSubmitUndoFeedback(withDismiss))
    }

    @Test fun submitPathNoLongerSetsGradeMessageOrUndoEvent() {
        val vm = viewModel
        val persist = functionBody(vm, "persistStudy")
        assertTrue(submitPathIsClean(persist))
        val gradeMessageMutant = persist.replaceFirst(
            "submitted[uid] = event.grade",
            "submitted[uid] = event.grade\nmessage = \"已记录\${gradeLabel(event.grade)}\""
        )
        assertFalse(submitPathIsClean(gradeMessageMutant))
        val correctionMutant = persist.replaceFirst(
            "submitted[uid] = event.grade",
            "submitted[uid] = event.grade\nmessage = if (folderSession != null) \"已记录专项练习，不改变长期排期\" else \"已更正原记录并重算后续排期\""
        )
        assertFalse(submitPathIsClean(correctionMutant))
        val undoEventMutant = persist.replaceFirst(
            "submitted[uid] = event.grade",
            "submitted[uid] = event.grade\nundoEvent = UndoEvent(++undoSeq, card.word.headword, event.grade)"
        )
        assertFalse(submitPathIsClean(undoEventMutant))

        // undoEvent 状态已无消费点：声明/类型/seq/dismissUndo 一并清理，残留即红。
        assertTrue(undoEventStateRemoved(vm))
        assertFalse(undoEventStateRemoved(vm + "\n    private var undoSeq = 0\n"))
        assertFalse(undoEventStateRemoved(vm + "\n    fun dismissUndo() { undoEvent = null }\n"))
    }

    @Test fun drawerUndoAndCollectionBatchUndoStayIntact() {
        val drawer = source("src/main/java/com/ciyi/app/ui/CiyiDrawer.kt")
        assertTrue(drawer.contains("title = \"撤销上一次标记\""))
        assertTrue(drawer.contains("\"还有 \${vm.undoCount} 步可撤销\""))
        assertTrue(drawer.contains("title = \"放弃这条撤销\""))
        val appRoot = source("src/main/java/com/ciyi/app/ui/AppRoot.kt")
        assertTrue(appRoot.contains("onUndo = { vm.undoLastMark() }"))
        assertTrue(appRoot.contains("onDiscardUndo = { vm.discardLatestUndo() }"))

        val vm = viewModel
        val undo = functionBody(vm, "undoLastMark")
        assertTrue(undo.contains("repo.undoLatestMark()"))
        assertTrue(undo.contains("timedRepeats = TimedRepeat.cancelFor"))
        assertTrue(undo.contains("message = \"已撤销「\${entry.headword}」并重算后续排期\""))
        val discard = functionBody(vm, "discardLatestUndo")
        assertTrue(discard.contains("repo.discardLatestMark()"))
        assertTrue(vm.contains("var undoCount by mutableIntStateOf(0); private set"))
        assertTrue(vm.contains("var undoError by mutableStateOf<String?>(null); private set"))

        val extras = source("src/main/java/com/ciyi/app/ui/ExtrasScreens.kt")
        assertTrue(extras.contains("BatchUndoBar(hint, onUndo = { vm.undoBatch() }, onDismiss = { vm.clearBatchUndoHint() })"))
        assertTrue(extras.contains("private fun BatchUndoBar("))

        // 变异对照：抽屉撤销入口/集合批量撤销条缺失必须被量具抓住。
        val drawerMutant = drawer.replaceFirst("title = \"撤销上一次标记\"", "title = \"__MISSING__\"")
        assertFalse(drawerMutant.contains("title = \"撤销上一次标记\""))
        val batchMutant = extras.replaceFirst(
            "BatchUndoBar(hint, onUndo = { vm.undoBatch() }",
            "BatchUndoBar(hint, onUndo = { }"
        )
        assertFalse(batchMutant.contains("BatchUndoBar(hint, onUndo = { vm.undoBatch() }"))
    }

    @Test fun nonSubmitMessageChannelsAndFailureOverlayStayWired() {
        val source = feed
        assertTrue(source.contains("LaunchedEffect(vm.message)"))
        assertTrue(source.contains("if (vm.message != null)"))
        assertTrue(source.contains("BottomBar("))
        assertTrue(source.contains("message = vm.message"))
        assertTrue(source.contains("failure = vm.studyFailed && !vm.feedLoading"))
        assertTrue(source.contains("onRetry = vm::retryStudy"))
        val vm = viewModel
        assertTrue(vm.contains("message = \"已按建议调整每日队列\""))
        assertTrue(vm.contains("append(\"已恢复：新增 \${r.words} 词 · \${r.progress} 条进度\")"))
        val mutant = source.replaceFirst("message = vm.message", "message = null")
        assertFalse(mutant.contains("message = vm.message"))
    }

    private fun feedHasNoSubmitUndoFeedback(source: String): Boolean =
        !source.contains("UndoBar") &&
            !source.contains("undoVisible") &&
            !source.contains("vm.undoEvent") &&
            !source.contains("vm.dismissUndo") &&
            !source.contains("delay(5000)")

    private fun submitPathIsClean(source: String): Boolean =
        !source.contains("已记录专项练习") &&
            !source.contains("已更正原记录") &&
            !source.contains("已记录\${gradeLabel") &&
            !source.contains("undoEvent") &&
            !source.contains("UndoEvent") &&
            source.contains("repo.saveStudy(scope, state, marks)") &&
            source.contains("submitted[uid] = event.grade") &&
            source.contains("syncRepeat(card, previous, event.grade)") &&
            source.contains("undoCount = withContext(Dispatchers.IO) { repo.undoCount() }")

    private fun undoEventStateRemoved(source: String): Boolean =
        !source.contains("undoEvent") &&
            !source.contains("UndoEvent") &&
            !source.contains("undoSeq") &&
            !source.contains("dismissUndo")

    private fun functionBody(source: String, name: String): String {
        val start = source.indexOf("fun $name(")
        assertTrue("missing function $name", start >= 0)
        val next = Regex("\n    (?:private |internal |public )?(?:suspend )?fun ")
            .find(source, start + 1)?.range?.first ?: source.length
        return source.substring(start, next)
    }

    private val feed: String by lazy { source("src/main/java/com/ciyi/app/ui/FeedScreen.kt") }
    private val viewModel: String by lazy { source("src/main/java/com/ciyi/app/ui/MainViewModel.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
