package com.ciyi.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.ciyi.app.data.PersonalContentChoice
import com.ciyi.app.data.PersonalContentConflict
import com.ciyi.app.data.PersonalWordContent

@Composable
internal fun PersonalContentConflictDialog(
    conflicts: List<PersonalContentConflict>,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (Map<Long, PersonalContentChoice>) -> Unit
) {
    var selected by rememberSaveable(conflicts) { mutableStateOf(emptyMap<Long, Boolean>()) }
    val complete = conflicts.all { it.sourceWordId in selected }
    BoxWithConstraints {
        val landscape = maxWidth > maxHeight
        AlertDialog(
            onDismissRequest = { if (!saving) onDismiss() },
            modifier = if (landscape) Modifier.fillMaxWidth().wrapContentSize(Alignment.Center) else Modifier,
            properties = if (landscape) DialogProperties(usePlatformDefaultWidth = false) else DialogProperties(),
            containerColor = CiyiBg,
            // 原用主题默认 24.sp 标题，是家族里唯一 outlier，2.08x 下折两行吃高度；统一到 17.sp。
            title = { Text("选择个人内容", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("已选择 ${selected.size} / ${conflicts.size} 词。每词保留一整份修订与笔记；未冲突内容正常合并。",
                        color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
                    error?.let { Text(it, color = CiyiWarn) }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(conflicts, key = { it.sourceWordId }) { conflict ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(conflict.headword, color = CiyiInk, style = MaterialTheme.typography.titleMedium)
                                ContentVersion("本机", conflict.local)
                                ContentVersion("备份", conflict.incoming)
                                listOf(false to "保留本机", true to "使用备份").forEach { (incoming, label) ->
                                    val checked = selected[conflict.sourceWordId] == incoming
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                            .selectable(selected = checked, enabled = !saving, role = Role.RadioButton,
                                                onClick = { selected = selected + (conflict.sourceWordId to incoming) }),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = checked, enabled = !saving, onClick = null)
                                        Text(label, color = CiyiInk, modifier = Modifier.padding(start = 8.dp))
                                    }
                                }
                                HorizontalDivider(color = CiyiHairline)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = complete && !saving, onClick = {
                    onConfirm(conflicts.associate { conflict ->
                        conflict.sourceWordId to PersonalContentChoice(conflict.local, conflict.incoming,
                            selected.getValue(conflict.sourceWordId))
                    })
                }) { Text(if (saving) "恢复中…" else "按选择合并", color = CiyiAccent) }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = onDismiss) { Text("返回", color = CiyiInkSoft) }
            }
        )
    }
}

@Composable
private fun ContentVersion(label: String, content: PersonalWordContent) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = CiyiAccent, style = MaterialTheme.typography.labelLarge)
        listOf("释义" to content.meaning, "例句" to content.example,
            "例句翻译" to content.exampleZh, "助记" to content.mnemonic).forEach { (field, value) ->
            Text("$field：${value?.ifEmpty { "（留空）" } ?: "沿用词库原文"}",
                color = CiyiInkSoft, style = MaterialTheme.typography.bodySmall)
        }
        Text("笔记：${content.note.ifEmpty { "（无笔记）" }}", color = CiyiInkSoft,
            style = MaterialTheme.typography.bodySmall)
    }
}
