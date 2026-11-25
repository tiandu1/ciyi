package com.ciyi.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import com.ciyi.app.data.PersonalWordContent
import com.ciyi.app.data.Word

private const val PERSONAL_FIELD_LIMIT = PersonalWordContent.MAX_TEXT_LENGTH

private val PersonalContentSaver = mapSaver(
    save = { content: PersonalWordContent ->
        mapOf(
            "meaning" to content.meaning,
            "example" to content.example,
            "exampleZh" to content.exampleZh,
            "mnemonic" to content.mnemonic,
            "note" to content.note
        )
    },
    restore = { values ->
        PersonalWordContent(
            meaning = values["meaning"] as? String,
            example = values["example"] as? String,
            exampleZh = values["exampleZh"] as? String,
            mnemonic = values["mnemonic"] as? String,
            note = values["note"] as? String ?: ""
        )
    }
)

@Composable
fun PersonalContentEditor(
    word: Word,
    saving: Boolean,
    error: String?,
    onSave: (PersonalWordContent) -> Unit,
    onDismiss: () -> Unit
) {
    key(word.id) {
        val initial = rememberSaveable(word.id, saver = PersonalContentSaver) {
            word.personal ?: PersonalWordContent()
        }
        var draft by rememberSaveable(word.id, stateSaver = PersonalContentSaver) { mutableStateOf(initial) }
        var confirmDiscard by rememberSaveable(word.id) { mutableStateOf(false) }
        val dirty = draft != initial
        val invalid = listOfNotNull(draft.meaning, draft.example, draft.exampleZh, draft.mnemonic, draft.note)
            .any { it.length > PERSONAL_FIELD_LIMIT }
        val requestDismiss: () -> Unit = {
            if (!saving) {
                if (dirty) confirmDiscard = true else onDismiss()
            }
        }
        val save: () -> Unit = {
            if (!saving && !invalid) onSave(draft)
        }
        BackHandler(onBack = requestDismiss)

        Surface(Modifier.fillMaxSize(), color = CiyiBg, contentColor = CiyiInk) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxSize()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("修订与笔记", style = MaterialTheme.typography.headlineSmall)
                        Text(word.headword, style = MaterialTheme.typography.titleMedium, color = CiyiInkSoft)
                        Text(
                            "只保存个人内容，不改动词库原文。清空字段会隐藏内容；使用原文可恢复。",
                            style = MaterialTheme.typography.bodyMedium, color = CiyiInkSoft
                        )
                    }
                    PersonalEditorActions(saving, invalid, save, requestDismiss)
                    if (error != null) {
                        Text(
                            error, color = CiyiWarn, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                    OriginalContentPanel(word, enabled = !saving)
                    TextButton(
                        enabled = !saving && listOf(draft.meaning, draft.example, draft.exampleZh, draft.mnemonic).any { it != null },
                        onClick = { draft = draft.copy(meaning = null, example = null, exampleZh = null, mnemonic = null) }
                    ) { Text("全部恢复原文（保留笔记）") }
                    PersonalOverrideField(
                        label = "释义", original = word.meaning, value = draft.meaning, enabled = !saving,
                        onChange = { draft = draft.copy(meaning = it) }
                    )
                    PersonalOverrideField(
                        label = "例句", original = word.example, value = draft.example, enabled = !saving,
                        onChange = { draft = draft.copy(example = it) }
                    )
                    PersonalOverrideField(
                        label = "例句译文", original = word.exampleZh, value = draft.exampleZh, enabled = !saving,
                        onChange = { draft = draft.copy(exampleZh = it) }
                    )
                    PersonalOverrideField(
                        label = "助记", original = word.mnemonic, value = draft.mnemonic, enabled = !saving,
                        onChange = { draft = draft.copy(mnemonic = it) }
                    )
                    Column {
                        OutlinedTextField(
                            value = draft.note,
                            onValueChange = { draft = draft.copy(note = it) },
                            enabled = !saving,
                            label = { Text("个人笔记") },
                            supportingText = { PersonalFieldHint(draft.note, original = false) },
                            isError = draft.note.length > PERSONAL_FIELD_LIMIT,
                            minLines = 3,
                            maxLines = 8,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(enabled = !saving && draft.note.isNotEmpty(), onClick = { draft = draft.copy(note = "") }) {
                            Text("清空笔记")
                        }
                    }
                    if (error != null) {
                        Text(error, color = CiyiWarn, style = MaterialTheme.typography.bodyMedium)
                    }
                    PersonalEditorActions(saving, invalid, save, requestDismiss)
                }
            }
        }
        if (confirmDiscard) {
            AlertDialog(
                onDismissRequest = { if (!saving) confirmDiscard = false },
                properties = DialogProperties(dismissOnBackPress = !saving, dismissOnClickOutside = !saving),
                containerColor = CiyiBg,
                title = { Text("放弃未保存的修改？") },
                text = { Text("本次修订与笔记尚未保存。", color = CiyiInkSoft) },
                confirmButton = {
                    TextButton(enabled = !saving, onClick = {
                        if (!saving) {
                            confirmDiscard = false
                            onDismiss()
                        }
                    }) { Text("放弃修改", color = if (saving) CiyiMuted else CiyiWarn) }
                },
                dismissButton = {
                    TextButton(enabled = !saving, onClick = { confirmDiscard = false }) { Text("继续编辑") }
                }
            )
        }
    }
}

@Composable
private fun PersonalOverrideField(
    label: String,
    original: String,
    value: String?,
    enabled: Boolean,
    onChange: (String?) -> Unit
) {
    Column {
        OutlinedTextField(
            value = value ?: original,
            onValueChange = { onChange(it) },
            enabled = enabled,
            label = { Text(label) },
            supportingText = { PersonalFieldHint(value, original = true) },
            isError = value != null && value.length > PERSONAL_FIELD_LIMIT,
            minLines = 2,
            maxLines = 6,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        TextButton(enabled = enabled && value != null, onClick = { onChange(null) }) { Text("使用原文") }
    }
}

@Composable
private fun PersonalFieldHint(value: String?, original: Boolean) {
    val invalid = value != null && value.length > PERSONAL_FIELD_LIMIT
    Text(
        text = when {
            invalid -> "已输入 ${value?.length} 字符，超过 $PERSONAL_FIELD_LIMIT 字符上限，请缩短后保存"
            value == null -> "使用原文 · 输入后保存为个人修订"
            original && value.isEmpty() -> "已隐藏此字段 · 0 / $PERSONAL_FIELD_LIMIT"
            else -> "${value.length} / $PERSONAL_FIELD_LIMIT"
        },
        color = if (invalid) CiyiWarn else CiyiInkSoft,
        style = MaterialTheme.typography.bodySmall
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonalEditorActions(saving: Boolean, invalid: Boolean, onSave: () -> Unit, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !saving && !invalid, onClick = onSave) { Text(if (saving) "保存中…" else "保存") }
            TextButton(enabled = !saving, onClick = onCancel) { Text("取消") }
        }
        if (invalid) {
            Text("有字段超过 $PERSONAL_FIELD_LIMIT 字符，暂不能保存。", color = CiyiWarn, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun OriginalContentPanel(word: Word, enabled: Boolean = true) {
    var expanded by rememberSaveable(word.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(CiyiSurface, RoundedCornerShape(12.dp)).padding(12.dp)
    ) {
        TextButton(enabled = enabled, onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起词库原文" else "查看词库原文")
        }
        if (expanded) {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("释义" to word.meaning, "例句" to word.example, "例句译文" to word.exampleZh, "助记" to word.mnemonic)
                        .forEach { (label, raw) ->
                            Column {
                                Text(label, color = CiyiAccent, style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.height(4.dp))
                                Text(if (raw.isEmpty()) "（空）" else raw, color = CiyiInkSoft, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                }
            }
        }
    }
}
