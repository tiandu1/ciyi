package com.ciyi.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ciyi.app.core.QuizMode
import com.ciyi.app.core.QuizPrompt
import com.ciyi.app.core.QuizRecall
import com.ciyi.app.core.QuizRound
import com.ciyi.app.core.QuizSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class RecallQuizState(
    private val scope: CoroutineScope,
    private val load: suspend (String, Long?) -> List<QuizPrompt>
) {
    var query by mutableStateOf(""); private set
    var folderId by mutableStateOf<Long?>(null); private set
    var mode by mutableStateOf(QuizMode.VISUAL); private set
    var candidates by mutableStateOf<List<QuizPrompt>>(emptyList()); private set
    var selected by mutableStateOf<List<QuizPrompt>>(emptyList()); private set
    var round by mutableStateOf<QuizRound?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    private var job: Job? = null
    private var requestId = 0L

    fun search(value: String) {
        query = value.take(100)
        refresh()
    }

    fun chooseFolder(id: Long?) {
        folderId = id
        query = ""
        refresh()
    }

    fun refresh() {
        val request = ++requestId
        job?.cancel()
        candidates = emptyList()
        error = null
        val text = query
        val folder = folderId
        if (text.isBlank() && folder == null) {
            loading = false
            return
        }
        loading = true
        job = scope.launch {
            try {
                delay(180)
                val result = load(text, folder)
                if (requestId == request) candidates = result
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (requestId == request) error = "未能读取词条，请重试。"
            } finally {
                if (requestId == request) loading = false
            }
        }
    }

    fun toggle(prompt: QuizPrompt) {
        if (round == null) selected = QuizSelection.toggle(selected, prompt)
    }

    /** 切换出题模态；仅在未开局时允许（开局后 mode 固定于本轮）。 */
    fun selectMode(value: QuizMode) {
        if (round == null) mode = value
    }

    fun start() {
        if (round != null) return
        round = QuizRound.start(selected, mode)
        requestId++
        job?.cancel()
        loading = false
    }

    fun reveal() { round = round?.reveal() }
    fun respond(id: Long, recall: QuizRecall) { round = round?.respond(id, recall) }
    fun retry() { round?.retry()?.let { round = it } }
    fun reselect() { round = null; refresh() }

    fun close() {
        requestId++
        job?.cancel()
        query = ""
        folderId = null
        mode = QuizMode.VISUAL
        candidates = emptyList()
        selected = emptyList()
        round = null
        loading = false
        error = null
    }
}
