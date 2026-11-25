package com.ciyi.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.core.MeaningLayout
import com.ciyi.app.core.QuizPrompt
import com.ciyi.app.core.QuizRecall
import com.ciyi.app.core.QuizRound

@Composable
fun RecallQuizScreen(vm: MainViewModel, onBack: () -> Unit) {
    val state = vm.quiz
    val round = state.round
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    val leave = {
        if (round != null || state.selected.isNotEmpty()) confirmExit = true else onBack()
    }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize().background(CiyiBg).navigationBarsPadding().imePadding()) {
        ScreenHeader("自主小测", "不计时 · 不改复习排期", leave)
        when {
            round == null -> QuizPicker(vm)
            round.finished -> QuizResults(state, round)
            else -> QuizQuestion(state, round)
        }
    }
    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("离开小测？") },
        text = { Text("本轮选词和结果仅临时保留，离开后清除；不会写入学习记录，也不会改变复习排期。") },
        confirmButton = { TextButton(onClick = { confirmExit = false; onBack() }) { Text("离开小测") } },
        dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("继续小测") } }
    )
}

@Composable
private fun QuizPicker(vm: MainViewModel) {
    val state = vm.quiz
    val focus = LocalFocusManager.current
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var sourceMenu by remember { mutableStateOf(false) }
    val candidates = if (selectedOnly) state.selected else state.candidates
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("给自己一轮安静的回忆", color = CiyiInk, fontSize = 23.sp, lineHeight = 32.sp)
            Text("选 1–20 个词，先回忆释义，再揭示答案并自评。小测不计入每日目标、里程碑或学习记录；离开页面或应用进程结束后，本轮内容不保留。",
                color = CiyiInkSoft, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            Column {
                TextButton(onClick = { sourceMenu = true }) {
                    Text("选词范围：" + (vm.folders.firstOrNull { it.id == state.folderId }?.name ?: "全部词库"), color = CiyiInkSoft)
                }
                DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                    DropdownMenuItem(text = { Text("全部词库") }, onClick = {
                        sourceMenu = false; selectedOnly = false; state.chooseFolder(null)
                    })
                    vm.folders.forEach { folder ->
                        DropdownMenuItem(text = { Text("卡片夹 · ${folder.name}") }, onClick = {
                            sourceMenu = false; selectedOnly = false; state.chooseFolder(folder.id)
                        })
                    }
                }
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = { selectedOnly = false; state.search(it) },
                label = { Text("搜索单词或释义") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); state.refresh() })
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { focus.clearFocus(); state.start() }, enabled = state.selected.isNotEmpty()) {
                    Text("开始小测（${state.selected.size}）")
                }
                OutlinedButton(onClick = { focus.clearFocus(); selectedOnly = !selectedOnly }) {
                    Text(if (selectedOnly) "返回搜索结果" else "查看已选（${state.selected.size}）")
                }
            }
            if (state.selected.size == QuizRound.MAX_WORDS) Text("已选满 20 个词，可先取消部分选择。",
                color = CiyiInkSoft, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            when {
                selectedOnly -> Text("已选 ${state.selected.size} 个词 · 点击可移除", color = CiyiInkSoft)
                state.loading -> Text("读取词条中…", color = CiyiInkSoft)
                state.error != null -> {
                    Text(state.error!!, color = CiyiInkSoft)
                    TextButton(onClick = state::refresh) { Text("重试") }
                }
                state.folderId == null && state.query.isBlank() -> Text("输入关键词，或从卡片夹选择。", color = CiyiInkSoft)
                candidates.isEmpty() -> Text("没有符合条件的词条。可以换个关键词或选词范围。", color = CiyiInkSoft)
                else -> Text("${candidates.size} 条候选 · 最多显示 80 条，可搜索缩小范围", color = CiyiInkSoft)
            }
        }
        items(candidates, key = { it.id }) { prompt ->
            QuizSelectionRow(prompt, state.selected.any { it.id == prompt.id }, state.selected.size < QuizRound.MAX_WORDS) {
                state.toggle(prompt)
            }
        }
    }
}

@Composable
private fun QuizSelectionRow(prompt: QuizPrompt, selected: Boolean, room: Boolean, onToggle: () -> Unit) {
    val usable = prompt.meaning.isNotBlank() && prompt.headword.isNotBlank()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = selected, enabled = selected || usable && room, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = "选择 ${prompt.headword}" }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = selected, onCheckedChange = null, enabled = selected || usable && room)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(prompt.headword, color = CiyiInk, fontSize = 20.sp, lineHeight = 28.sp)
            if (prompt.pos.isNotBlank()) Text(prompt.pos, color = CiyiInkSoft)
            if (!usable) Text("释义为空，不能加入", color = CiyiInkSoft)
        }
    }
}

@Composable
private fun QuizQuestion(state: RecallQuizState, round: QuizRound) {
    val prompt = round.current ?: return
    val scroll = rememberLazyListState()
    LaunchedEffect(prompt.id) { scroll.scrollToItem(0) }
    LazyColumn(state = scroll, contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item { Text("第 ${round.answers.size + 1} / ${round.prompts.size} 词", color = CiyiInkSoft) }
        item {
            Text(prompt.headword, color = CiyiInk, fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium)
            if (prompt.pos.isNotBlank()) Text(prompt.pos, color = CiyiInkSoft, modifier = Modifier.padding(top = 8.dp))
        }
        if (round.revealed) {
            item {
                Text("对照释义", color = CiyiInkSoft)
                Text(remember(prompt) { MeaningLayout.format(prompt.meaning) }, color = CiyiInk,
                    fontSize = 20.sp, lineHeight = 31.sp, modifier = Modifier.padding(top = 8.dp))
            }
            item {
                Text("按揭示前的回忆自评，不代表已掌握。", color = CiyiInkSoft)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { state.respond(prompt.id, QuizRecall.RECALLED) }) { Text("想起了") }
                    OutlinedButton(onClick = { state.respond(prompt.id, QuizRecall.PRACTICE) }) { Text("还需练习") }
                }
            }
        } else {
            item { Text("先在心里回忆释义，准备好再看答案。", color = CiyiInkSoft) }
            item { Button(onClick = state::reveal) { Text("看释义") } }
        }
        item { TextButton(onClick = { state.respond(prompt.id, QuizRecall.SKIPPED) }) { Text("跳过此词") } }
    }
}

@Composable
private fun QuizResults(state: RecallQuizState, round: QuizRound) {
    LazyColumn(contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Text("本轮回看", color = CiyiInk, fontSize = 26.sp, lineHeight = 36.sp)
            Text("想起了 ${round.answers.count { it.recall == QuizRecall.RECALLED }} · 还需练习 ${round.answers.count { it.recall == QuizRecall.PRACTICE }} · 跳过 ${round.answers.count { it.recall == QuizRecall.SKIPPED }}",
                color = CiyiInkSoft, modifier = Modifier.padding(top = 8.dp))
            Text("这里只记录本轮自评，不是正确率，也不改变学习进度。", color = CiyiInkSoft, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (round.practice.isNotEmpty()) Button(onClick = state::retry) { Text("再练待巩固（${round.practice.size}）") }
                OutlinedButton(onClick = state::reselect) { Text("重新选词") }
            }
        }
        items(round.answers, key = { it.prompt.id }) { answer ->
            Column(Modifier.fillMaxWidth().background(CiyiSurface).padding(16.dp)) {
                Text(answer.prompt.headword, color = CiyiInk, fontSize = 22.sp, lineHeight = 30.sp)
                Text(when (answer.recall) {
                    QuizRecall.RECALLED -> "自评：想起了"
                    QuizRecall.PRACTICE -> "自评：还需练习"
                    QuizRecall.SKIPPED -> "本轮跳过"
                }, color = CiyiInkSoft, modifier = Modifier.padding(vertical = 8.dp))
                Text(remember(answer.prompt) { MeaningLayout.format(answer.prompt.meaning) }, color = CiyiInk, fontSize = 17.sp, lineHeight = 26.sp)
            }
        }
    }
}
