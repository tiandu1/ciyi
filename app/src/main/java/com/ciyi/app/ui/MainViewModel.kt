package com.ciyi.app.ui

import android.app.Application
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ciyi.app.CiyiApp
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.CardFlow
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.Congratulations
import com.ciyi.app.core.nonCancellableResult
import com.ciyi.app.core.resultUnlessCancelled
import com.ciyi.app.core.withLockAndCleanup
import com.ciyi.app.core.BackupReading
import com.ciyi.app.core.Compensation
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.DrawerSections
import com.ciyi.app.core.DailyProgress
import com.ciyi.app.core.MakeupGuard
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixItem
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.RepeatPlan
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.ReminderPolicy
import com.ciyi.app.core.Sm2
import com.ciyi.app.core.StudyMix
import com.ciyi.app.core.StudyTime
import com.ciyi.app.core.TimedRepeat
import com.ciyi.app.core.TimeGoal
import com.ciyi.app.core.SpellCheck
import com.ciyi.app.core.TextDecoding
import com.ciyi.app.core.WordImporter
import com.ciyi.app.data.BackupCodec
import com.ciyi.app.data.AlgoMode
import com.ciyi.app.data.AccentMode
import com.ciyi.app.data.ApkgReader
import com.ciyi.app.data.BankInfo
import com.ciyi.app.data.CardFolder
import com.ciyi.app.data.CiyiWidget
import com.ciyi.app.data.HistoryRow
import com.ciyi.app.data.ImportedSettings
import com.ciyi.app.data.LeechWord
import com.ciyi.app.data.PackExchange
import com.ciyi.app.data.PendingImportedSettings
import com.ciyi.app.data.PendingSettingsCommit
import com.ciyi.app.data.PendingSettingsStore
import com.ciyi.app.data.PersonalWordContent
import com.ciyi.app.data.PersonalContentChoice
import com.ciyi.app.data.PersonalContentConflict
import com.ciyi.app.data.Reminder
import com.ciyi.app.data.ResumeCounts
import com.ciyi.app.data.ResumeSummary
import com.ciyi.app.data.SearchHit
import com.ciyi.app.data.SessionCard
import com.ciyi.app.data.StudySession
import com.ciyi.app.data.ReviewHistory
import java.util.UUID
import kotlinx.coroutines.CancellationException
import com.ciyi.app.data.Settings
import com.ciyi.app.data.ThemeMode
import com.ciyi.app.data.Stats
import com.ciyi.app.data.StatisticsReport
import com.ciyi.app.data.StatisticsCoverage
import com.ciyi.app.data.StatisticsPreferences
import com.ciyi.app.data.TtsSpeaker
import com.ciyi.app.data.UndoEntry
import com.ciyi.app.data.Word
import com.ciyi.app.data.WordDetail
import com.ciyi.app.data.WordRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = WordRepository(app)
    private val prefs = app.getSharedPreferences("ciyi_prefs", Application.MODE_PRIVATE)
    val tts: TtsSpeaker = (app as CiyiApp).tts
    private var loadingMore = false
    private var feedJob: Job? = null
    private var loadMoreJob: Job? = null
    private val shownWordIds = HashSet<Long>()
    private var repeatSeq = 0

    var loading by mutableStateOf(true); private set
    var seedProgress by mutableStateOf(0f); private set
    var banks by mutableStateOf<List<BankInfo>>(emptyList()); private set
    var currentBankId by mutableStateOf(-1L); private set
    val cards = mutableStateListOf<SessionCard>()
    var settings by mutableStateOf(loadSettings()); private set
    var stats by mutableStateOf(Stats()); private set
    var message by mutableStateOf<String?>(null); private set
    var generation by mutableStateOf(0); private set
    var hasMoreNew by mutableStateOf(false); private set
    var reviewOnly by mutableStateOf(false); private set
    var importPreview by mutableStateOf<ImportPreview?>(null); private set
    var importing by mutableStateOf(false); private set
    var loadMoreInFlight by mutableStateOf(false); private set
    var feedLoading by mutableStateOf(true); private set
    var restorePreview by mutableStateOf<RestorePreview?>(null); private set
    var restoring by mutableStateOf(false); private set
    var restoreError by mutableStateOf<String?>(null); private set
    internal var committedRestore by mutableStateOf<CommittedRestore?>(null); private set
    val restoreCommitted: Boolean get() = committedRestore != null
    var undoCount by mutableStateOf(0); private set
    var undoEvent by mutableStateOf<UndoEvent?>(null); private set
    var undoError by mutableStateOf<String?>(null); private set

    // v1.6：卡片草稿（正反面 + 暂存评分）与本会话已提交记录；上滑越过卡片才写库
    val drafts = mutableStateMapOf<String, CardFlow.Draft>()
    val submitted = mutableStateMapOf<String, Int>()
    private val submittedEntries = HashMap<String, UndoEntry>()
    private var settledPage = 0
    /** 「按分钟」档还没到点的重现；只活在本会话，重建队列或撤销即作废，不跨重启伪造。 */
    private var timedRepeats by mutableStateOf<List<TimedRepeat.Pending>>(emptyList())
    var currentPage by mutableStateOf(0); private set
    var savingStudy by mutableStateOf(false); private set
    private var sessionKey = UUID.randomUUID().toString()
    private var sessionScope = ""
    var studyFailed by mutableStateOf(false); private set
    private val markMutex = Mutex()

    // v1.13：卡片有效学习时间。只累计前台活跃毫秒，原始读数随事件落库，封顶与汇总都在读数处算。
    private var feedActive = false
    private var cardTick = android.os.SystemClock.elapsedRealtime()
    private val cardMillis = HashMap<String, Long>()

    // v1.2：统计 / 搜索 / 详情 / 难词
    var statisticsReport by mutableStateOf<StatisticsReport?>(null); private set
    var statisticsCoverage by mutableStateOf<List<StatisticsCoverage>>(emptyList()); private set
    var statsLoading by mutableStateOf(false); private set
    var statsError by mutableStateOf<String?>(null); private set
    private var statsJob: Job? = null
    var searchQuery by mutableStateOf(""); private set
    var searchResults by mutableStateOf<List<SearchHit>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchAllBanks by mutableStateOf(false); private set
    var wordDetail by mutableStateOf<WordDetail?>(null); private set
    var detailLoading by mutableStateOf(false); private set
    var personalEditorId by mutableStateOf<Long?>(null); private set
    var personalEditorWord by mutableStateOf<Word?>(null); private set
    var personalEditorError by mutableStateOf<String?>(null); private set
    var personalEditorSaving by mutableStateOf(false); private set
    private var personalEditorJob: Job? = null
    var leeches by mutableStateOf<List<LeechWord>>(emptyList()); private set
    var leechLoading by mutableStateOf(false); private set
    var ignoredLeechCount by mutableStateOf(0); private set

    // v1.10：每日目标与连续天数（跨词库去重口径，与统计页其余模块的单词库口径不同）
    var dailyProgress by mutableStateOf<DailyProgress?>(null); private set
    // v1.19：个人挑战进度（只读派生，不影响上面任何一块口径）
    var challengeProgress by mutableStateOf<Challenge.Progress?>(null); private set
    /** 达成时待恭喜的那份挑战；用户点「知道了」后清空并按身份记住，不再重复弹。 */
    var challengeCongrats by mutableStateOf<Challenge.Progress?>(null); private set
    /** 手势说明：首次提交之前显示，提交后置位，之后永不再现（本机偏好，不进备份）。 */
    var gestureHint by mutableStateOf(false); private set
    /** 抽屉里当前展开的分组（本机偏好，不进备份：这是界面习惯，不是学习数据）。 */
    var drawerSections by mutableStateOf(DrawerSections.decode(null)); private set

    fun isSectionExpanded(title: String): Boolean = drawerSections.contains(title)

    fun toggleSection(title: String) {
        val next = DrawerSections.toggled(drawerSections, title)
        if (next == drawerSections) return
        drawerSections = next
        prefs.edit().putString("drawer_sections", DrawerSections.encode(next)).apply()
    }

    // v1.11：漏学补偿强度读数，与 dailyProgress 同一次取数算出
    var compensation by mutableStateOf<Compensation?>(null); private set

    // 学习记录页：筛选状态 + 分页结果
    var historyRows by mutableStateOf<List<HistoryRow>>(emptyList()); private set
    var historyLoading by mutableStateOf(false); private set
    var historyMore by mutableStateOf(false); private set
    var historyBankId by mutableStateOf(HISTORY_CURRENT_BANK); private set
    var historyWindow by mutableStateOf(30); private set
    var historyDay by mutableStateOf<Long?>(null); private set
    var historyCoreOnly by mutableStateOf(false); private set
    var historyOnlyCorrected by mutableStateOf(false); private set
    var historyQuery by mutableStateOf(""); private set
    private var historyJob: Job? = null

    // v1.7：卡片夹
    var folders by mutableStateOf<List<CardFolder>>(emptyList()); private set
    var folderItemCount by mutableStateOf(0); private set
    var folderWords by mutableStateOf<List<SearchHit>>(emptyList()); private set
    var folderLoading by mutableStateOf(false); private set
    var folderAllBanks by mutableStateOf(true); private set
    var openFolderId by mutableStateOf(-1L); private set
    var folderSession by mutableStateOf<CardFolder?>(null); private set
    var dailyNote by mutableStateOf<String?>(null); private set

    var spellingMode by mutableStateOf(prefs.getBoolean("spelling_mode", false)); private set
    var spellQueue by mutableStateOf<List<Word>>(emptyList()); private set
    var spelling by mutableStateOf<com.ciyi.app.data.SpellingState?>(null); private set
    var spellLoading by mutableStateOf(false); private set
    var spellSaving by mutableStateOf(false); private set
    var spellSaveFailed by mutableStateOf(false); private set
    var spellFolderId by mutableStateOf(prefs.getLong("spell_folder", -1)); private set
    private var spellScope = ""
    private var spellGeneration = 0
    private var spellJob: Job? = null
    private var spellActive = false
    private var spellTick = android.os.SystemClock.elapsedRealtime()
    val spellIndex get() = spelling?.index ?: 0
    val spellInput get() = spelling?.input.orEmpty()
    val spellChecked get() = spelling?.checked == true
    val spellCorrect get() = spelling?.correct == true
    val spellRight get() = spelling?.blockCorrect ?: 0

    val quiz = RecallQuizState(viewModelScope) { query, folder ->
        val preferred = currentBankId
        withContext(Dispatchers.IO) {
            val hits = if (folder == null) repo.search(query, preferred, limit = 80)
            else repo.folderWords(folder, -1L, preferred).filter {
                val text = query.trim()
                it.word.headword.contains(text, ignoreCase = true) || it.word.displayMeaning.contains(text, ignoreCase = true)
            }.take(80)
            hits.map { hit ->
                val word = hit.word
                com.ciyi.app.core.QuizPrompt(word.id, word.headword, word.pos, word.displayMeaning)
            }
        }
    }

    // v1.4：搜索历史与最近查看
    var searchHistory by mutableStateOf(loadSearchHistory()); private set
    var recentHits by mutableStateOf<List<SearchHit>>(emptyList()); private set
    private var recentIds: List<Long> = prefs.getString("recent_words", "")
        .orEmpty().split(",").mapNotNull { it.toLongOrNull() }

    private var searchJob: Job? = null
    private val ignoredLeechIds: MutableSet<Long> =
        prefs.getStringSet("leech_ignored", emptySet()).orEmpty()
            .mapNotNull { it.toLongOrNull() }.toMutableSet()

    private var undoSeq = 0

    data class UndoEvent(val seq: Int, val headword: String, val grade: Int)

    data class RestorePreview(
        val fileName: String,
        val backup: BackupCodec.Backup,
        val byteSize: Long,
        val personalConflicts: List<PersonalContentConflict> = emptyList(),
        val resume: ResumeCounts = ResumeCounts.EMPTY
    )

    internal data class CommittedRestore(
        val result: WordRepository.RestoreResult,
        val pending: PendingImportedSettings,
        val imported: Settings
    )

    private var lastOrd = 0

    data class ImportPreview(
        val fileName: String,
        val format: String,
        val count: Int,
        val skipped: Int,
        val sample: List<WordImporter.Imported>,
        val words: List<WordImporter.Imported>,
        val suggestedName: String
    )

    val currentBank: BankInfo? get() = banks.firstOrNull { it.id == currentBankId }

    init {
        gestureHint = !prefs.getBoolean("gesture_hint_seen", false)
        drawerSections = DrawerSections.decode(prefs.getString("drawer_sections", null))
        ignoredLeechCount = ignoredLeechIds.size
        Reminder.ensure(getApplication(), Reminder.stateOf(getApplication()))
        viewModelScope.launch {
            val start = System.currentTimeMillis()
            try {
                val upgraded = withContext(Dispatchers.IO) {
                    repo.seedBuiltinIfNeeded { p -> seedProgress = p }
                }
                if (upgraded) {
                    // 词库包升级会重排 ord，旧书签位置失效
                    prefs.edit().apply {
                        prefs.all.keys
                            .filter { it.startsWith("last_ord_") || it.startsWith("last_word_") || it.startsWith("resume_") }
                            .forEach { remove(it) }
                    }.apply()
                }
                undoCount = withContext(Dispatchers.IO) {
                    repo.importLegacyUndoStack(prefs.getString("undo_stack", null))
                    prefs.edit().remove("undo_stack").apply()
                    repo.undoCount()
                }
                val storedAlgorithm = withContext(Dispatchers.IO) { repo.activeAlgorithm() }
                if (storedAlgorithm != null) {
                    settings = settings.copy(algoMode = storedAlgorithm)
                    prefs.edit().putString("algo_mode", storedAlgorithm.name).apply()
                }
                val recovery = withContext(Dispatchers.IO) {
                    repo.pendingSettingsRecovery(prefs.getString(PendingSettingsStore.APPLIED_KEY, null))
                }
                when (recovery) {
                    PendingSettingsStore.Recovery.None -> Unit
                    is PendingSettingsStore.Recovery.Acknowledge -> {
                        withContext(Dispatchers.IO) { resultUnlessCancelled { repo.acknowledgeImportedSettings(recovery.pending) } }
                    }
                    is PendingSettingsStore.Recovery.Apply -> {
                        if (!clearRestoredSessionPrefs()) {
                            message = "恢复设置将在下次启动重试"
                        } else {
                            val current = settings
                            val imported = ImportedSettings.mergeRecovery(current, recovery.pending.settings)
                            val applied = applySettings(current, imported, recovery.pending, recovery.pending.challengeStartDay)
                            if (applied) {
                                withContext(Dispatchers.IO) { resultUnlessCancelled { repo.acknowledgeImportedSettings(recovery.pending) } }
                            } else {
                                message = "恢复设置将在下次启动重试"
                            }
                        }
                    }
                }
                val list = withContext(Dispatchers.IO) { repo.banks() }
                banks = list
                val saved = prefs.getLong("current_bank", -1L)
                val bank = list.firstOrNull { it.id == saved } ?: list.firstOrNull()
                Log.i(TAG, "prepare finished in ${System.currentTimeMillis() - start} ms, banks=${list.size}")
                if (bank != null) selectBank(bank.id, restore = true) else rebuildFeed()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedLoading = false
                message = "词库载入失败：${e.message}"
            } finally {
                loading = false
            }
        }
    }

    // ------------------------------------------------------------------ 词库切换与刷词流

    fun selectBank(bankId: Long, restore: Boolean = false) {
        if (bankId == currentBankId && cards.isNotEmpty() && !restore && folderSession == null) return
        currentBankId = bankId
        prefs.edit().putLong("current_bank", bankId).apply()
        reviewOnly = false
        folderSession = null
        rebuildFeed()
    }

    fun startReviewOnly() {
        if (currentBankId < 0) return
        selectSpellingMode(false)
        reviewOnly = true
        folderSession = null
        rebuildFeed()
    }

    fun exitReviewOnly() {
        if (!reviewOnly) return
        reviewOnly = false
        rebuildFeed()
    }

    private fun rebuildFeed(persistInitial: Boolean = true) {
        feedJob?.cancel()
        loadMoreJob?.cancel()
        loadingMore = false
        loadMoreInFlight = false
        val bankId = currentBankId
        feedActive = false
        if (bankId < 0) { cards.clear(); feedLoading = false; return }
        refreshFolders()
        CiyiWidget.updateAll(getApplication())
        cards.clear()
        shownWordIds.clear()
        drafts.clear()
        submitted.clear()
        submittedEntries.clear()
        timedRepeats = emptyList()
        cardMillis.clear()
        cardTick = android.os.SystemClock.elapsedRealtime()
        settledPage = 0
        currentPage = 0
        hasMoreNew = false
        repeatSeq = 0
        feedLoading = true
        generation++
        savingStudy = false
        studyWrites = 0
        studyFailed = false
        sessionKey = UUID.randomUUID().toString()
        val folder = folderSession
        sessionScope = "$bankId/${folder?.id ?: -1}/${reviewOnly}/${settings.coreOnly}/${settings.autoInsertReview}/${settings.newReviewMix}/${if (folder != null) folderAllBanks else true}"
        val scope = sessionScope
        lastOrd = 0
        feedJob = viewModelScope.launch {
            try {
                // 续读的状态行、词行与事件必须来自同一次持锁读数：分开取会拼出「卡列表来自 t1、
                // 已提交档位来自 t2」的自相矛盾视图。
                val restored = markMutex.withLock {
                    withContext(Dispatchers.IO) {
                        val saved = repo.studyState(scope)
                        saved != null && restoreStudy(StudySession.decode(saved))
                    }
                }
                if (restored) {
                    dailyNote = null
                } else if (folder != null) {
                    val hits = withContext(Dispatchers.IO) {
                        repo.folderWords(folder.id, if (folderAllBanks) -1L else bankId, bankId, settings.coreOnly)
                    }
                    hits.forEach { hit ->
                        if (shownWordIds.add(hit.word.id)) cards += SessionCard("f${hit.word.id}", hit.word, hit.state > 0)
                    }
                    dailyNote = null
                } else {
                    val chunk = withContext(Dispatchers.IO) { loadChunk(bankId, 0, NEW_CHUNK) }
                    appendChunk(chunk)
                    if (!reviewOnly) restoreResume(bankId)
                    dailyNote = when {
                        chunk.newCapHit -> "今日新词已达上限 ${settings.dailyNewLimit} 个，明天再来"
                        reviewOnly && chunk.reviewCapHit -> "今日复习已达上限 ${settings.dailyReviewLimit} 个"
                        else -> null
                    }
                }
                feedLoading = false
                studyFailed = !persistInitial
                if (persistInitial) persistStudy()
                refreshStats()
                refreshBanks()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                feedLoading = false
                studyFailed = true
                message = "续读载入失败：${e.message}"
            }
        }
    }

    /** 从当前词库第一张重新开始 */
    fun restartBank() {
        val bankId = currentBankId
        if (bankId < 0) return
        val scope = sessionScope
        viewModelScope.launch {
            markMutex.withLock { withContext(Dispatchers.IO) { repo.clearStudy(scope) } }
            prefs.edit().remove("resume_$bankId").remove("last_ord_$bankId").apply()
            selectBank(bankId, restore = true)
        }
    }

    private suspend fun restoreStudy(saved: StudySession): Boolean {
        if (saved.cards.isEmpty() || saved.page == saved.cards.size) return false
        val restored = withContext(Dispatchers.IO) {
            saved.cards.map { item ->
                repo.wordById(item.wordId, item.bankId)?.let { SessionCard(item.uid, it, item.review, item.dueAt, item.repeat) }
            }
        }
        if (restored.any { it == null }) return false
        val events = withContext(Dispatchers.IO) { repo.studyEvents(saved.key) }
        sessionKey = saved.key
        failedSessions.remove(saved.key)
        cards.addAll(restored.filterNotNull())
        shownWordIds.addAll(cards.map { it.word.id })
        saved.cards.forEach {
            drafts[it.uid] = it.draft
            it.durationMs?.let { duration -> cardMillis[it.uid] = duration }
        }
        currentPage = saved.page
        settledPage = saved.page
        cardTick = android.os.SystemClock.elapsedRealtime()
        lastOrd = saved.lastOrd
        repeatSeq = saved.repeatSeq
        hasMoreNew = saved.hasMore
        events.filter { !it.revoked }.forEach { event ->
            val uid = event.key.removePrefix("$sessionKey/")
            submitted[uid] = event.grade
            cards.firstOrNull { it.uid == uid }?.let { submittedEntries[uid] = undoEntry(event, it.word.headword) }
        }
        return true
    }

    private fun studySnapshot() = StudySession(sessionKey, currentPage, lastOrd, repeatSeq, hasMoreNew,
        cards.map { StudySession.Card(it.uid, it.word.id, it.word.bankId, it.review, it.dueAt, it.repeat, draftOf(it), cardMillis[it.uid]) })

    /** 把退出时停留的那张卡放回队首，并恢复正反面与未提交的评分选择。 */
    private suspend fun restoreResume(bankId: Long) {
        val resume = CardFlow.Resume.decode(prefs.getString("resume_$bankId", null))
            ?: legacyResume(bankId) ?: return
        val idx = cards.indexOfFirst { it.word.id == resume.wordId }
        val card = when {
            idx == 0 -> cards[0]
            idx > 0 -> cards.removeAt(idx).also { cards.add(0, it) }
            else -> {
                val word = withContext(Dispatchers.IO) { repo.wordById(resume.wordId, bankId) } ?: return
                val learned = withContext(Dispatchers.IO) { repo.memoryOf(word.id).state > 0 }
                val review = resume.review || learned
                val uid = if (review) "r${word.id}-resume" else "w${word.id}"
                SessionCard(uid, word, review = review).also {
                    cards.add(0, it)
                    shownWordIds.add(word.id)
                }
            }
        }
        drafts[card.uid] = CardFlow.Draft(back = resume.back, grade = resume.grade)
    }

    /** v1.5 及更早只记了 last_word_，升级后首次启动用它续读一次。 */
    private fun legacyResume(bankId: Long): CardFlow.Resume? {
        val key = "last_word_$bankId"
        if (!prefs.contains(key)) return null
        val id = prefs.getLong(key, -1L)
        prefs.edit().remove(key).apply()
        return if (id > 0) {
            CardFlow.Resume(id, review = false, back = !settings.hideMeaningFirst && settings.showMeaning, grade = CardFlow.NO_GRADE)
        } else null
    }

    private data class Chunk(
        val newWords: List<Word>,
        val due: List<Pair<Word, Long>>,
        val newCapHit: Boolean = false,
        val reviewCapHit: Boolean = false
    )

    /** 复习模式只看到期，关掉自动穿插只等于「只学新词」，其余按用户选的刻度。 */
    private fun effectiveMix(): MixStep = when {
        reviewOnly -> MixStep.REVIEW_ONLY
        !settings.autoInsertReview -> MixStep.NEW_ONLY
        else -> settings.newReviewMix
    }

    private fun chunkCapacity(): Int = if (reviewOnly) REVIEW_ONLY_CHUNK else NEW_CHUNK

    private fun loadChunk(bankId: Long, afterOrd: Int, limit: Int): Chunk {
        val now = System.currentTimeMillis()
        val core = settings.coreOnly
        val mix = effectiveMix()
        val newAllowance = remainingNew(bankId, limit)
        val news = if (mix.newShare == 0 || newAllowance <= 0) emptyList()
        else repo.newWords(bankId, afterOrd, newAllowance, core)
        val reviewAllowance = remainingReview(bankId, if (reviewOnly) REVIEW_ONLY_CHUNK else limit)
        val due = if (mix.reviewShare > 0 && reviewAllowance > 0) {
            repo.dueWords(bankId, now, reviewAllowance, core)
        } else emptyList()
        return Chunk(
            newWords = news,
            due = due,
            newCapHit = !reviewOnly && settings.dailyNewLimit > 0 && newAllowance <= 0,
            reviewCapHit = settings.dailyReviewLimit > 0 && reviewAllowance <= 0
        )
    }

    private fun remainingNew(bankId: Long, want: Int): Int {
        val cap = settings.dailyNewLimit
        if (cap <= 0) return want
        val (newToday, _) = repo.todayCounts(bankId, settings.coreOnly, settings.dayBoundaryHour)
        return (cap - newToday).coerceIn(0, want)
    }

    private fun remainingReview(bankId: Long, want: Int): Int {
        val cap = settings.dailyReviewLimit
        if (cap <= 0) return want
        val (_, reviewed) = repo.todayCounts(bankId, settings.coreOnly, settings.dayBoundaryHour)
        return (cap - reviewed).coerceIn(0, want)
    }

    private fun appendChunk(chunk: Chunk) {
        val plan = StudyMix.plan(effectiveMix(), chunkCapacity(), chunk.newWords.size, chunk.due.size)
        var newIdx = 0
        var dueIdx = 0

        fun nextNew(): Word? {
            while (newIdx < chunk.newWords.size) {
                val word = chunk.newWords[newIdx++]
                // 游标照常前进，否则被去重跳过的词会让下一次装载重复取同一批
                lastOrd = maxOf(lastOrd, word.ord)
                if (shownWordIds.add(word.id)) return word
            }
            return null
        }

        fun nextDue(): Pair<Word, Long>? {
            while (dueIdx < chunk.due.size) {
                val hit = chunk.due[dueIdx++]
                if (shownWordIds.add(hit.first.id)) return hit
            }
            return null
        }

        for (item in StudyMix.order(plan)) {
            when (item) {
                MixItem.NEW -> {
                    val word = nextNew() ?: continue
                    cards += SessionCard("w${word.id}", word, review = false)
                }
                MixItem.REVIEW -> {
                    val (word, dueAt) = nextDue() ?: continue
                    cards += SessionCard("r${word.id}-$dueAt", word, review = true, dueAt = dueAt)
                }
            }
        }
        hasMoreNew = chunk.newWords.size >= NEW_CHUNK
    }

    fun retryStudy() { if (!feedLoading) rebuildFeed() }

    fun loadMore() {
        if (studyFailed || feedLoading || loadingMore || currentBankId < 0 || folderSession != null) return
        loadingMore = true
        loadMoreInFlight = true
        val bankId = currentBankId
        val after = lastOrd
        val gen = generation
        loadMoreJob = viewModelScope.launch {
            try {
                val chunk = withContext(Dispatchers.IO) { loadChunk(bankId, after, NEW_CHUNK) }
                val newPart = chunk.newWords.filter { it.id !in shownWordIds }
                val duePart = chunk.due.filter { it.first.id !in shownWordIds }
                appendChunk(Chunk(newPart, duePart))
                hasMoreNew = newPart.size >= NEW_CHUNK || (reviewOnly && duePart.isNotEmpty())
                if (chunk.newCapHit) dailyNote = "今日新词已达上限 ${settings.dailyNewLimit} 个，明天再来"
                persistStudy()
                refreshBanks()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation) message = "载入下一组失败：${e.message}"
            } finally {
                if (gen == generation) {
                    loadingMore = false
                    loadMoreInFlight = false
                }
            }
        }
    }

    fun onPageChanged(index: Int) {
        if (feedLoading || studyFailed || !CardFlow.isValidPage(index, cards.size) || index == settledPage) return
        accrueCardTime()
        val marks = CardFlow.indicesToSubmit(settledPage, index).mapNotNull { i ->
            cards.getOrNull(i)?.let { card ->
                WordRepository.CardMark("$sessionKey/${card.uid}", card.word.id, card.word.bankId,
                    pendingGrade(card), System.currentTimeMillis(), folderSession != null,
                    cardMillis.remove(card.uid))
            }
        }
        settledPage = index
        currentPage = index
        flushTimedRepeats()
        persistStudy(marks)
    }

    /** 「按分钟」档：翻页时把已到点的重现排到当前张之后；找不到原卡的待重现直接丢弃。 */
    private fun flushTimedRepeats() {
        if (settings.repeatMode != RepeatMode.MINUTES || timedRepeats.isEmpty()) return
        val due = TimedRepeat.due(timedRepeats, android.os.SystemClock.elapsedRealtime())
        if (due.isEmpty()) return
        timedRepeats = TimedRepeat.remaining(timedRepeats, due)
        due.forEachIndexed { offset, pending ->
            val word = cards.firstOrNull { it.uid == pending.uid }?.word ?: return@forEachIndexed
            cards.add((currentPage + 1 + offset).coerceAtMost(cards.size),
                SessionCard("t${pending.wordId}-${repeatSeq++}", word, review = true, repeat = true))
        }
    }

    /** 前台活跃判定与拼写共用 AppRoot 的同一个表达式；离开刷词页或退到后台就停表。 */
    fun setFeedActive(active: Boolean) {
        if (feedActive == active) return
        accrueCardTime()
        feedActive = active
        if (!active) persistStudy()
    }

    /**
     * 把当前卡从上次对表到现在的活跃毫秒记进它的读数，然后重新对表。
     * 从未成为当前页的卡（快甩越过的）没有读数，落库为 NULL 而不是零秒。
     */
    private fun accrueCardTime() {
        val now = android.os.SystemClock.elapsedRealtime()
        val uid = cards.getOrNull(settledPage)?.uid
        if (feedActive && !feedLoading && !loading && uid != null) {
            cardMillis[uid] = (cardMillis[uid] ?: 0L) + (now - cardTick).coerceAtLeast(0)
        }
        cardTick = now
    }

    private val failedSessions = HashSet<String>()
    private var studyWrites = 0

    private fun persistStudy(marks: List<WordRepository.CardMark> = emptyList()) {
        if (feedLoading || studyFailed || currentBankId < 0) return
        accrueCardTime()
        val snapshot = studySnapshot()
        val state = snapshot.encode()
        val scope = sessionScope
        val gen = generation
        studyWrites++
        savingStudy = true
        viewModelScope.launch {
            markMutex.withLockAndCleanup(cleanup = {
                if (gen == generation) {
                    studyWrites--
                    savingStudy = studyWrites > 0
                }
            }) {
                try {
                    if (snapshot.key in failedSessions) return@withLockAndCleanup
                    val events = withContext(Dispatchers.IO) { repo.saveStudy(scope, state, marks) }
                    prefs.edit().remove("resume_${scope.substringBefore('/')}").apply()
                    if (gen != generation) return@withLockAndCleanup
                    var stackChanged = false
                    events.forEach { event ->
                        val uid = event.key.removePrefix("${snapshot.key}/")
                        val card = cards.firstOrNull { it.uid == uid } ?: return@forEach
                        val previous = submitted[uid]
                        submitted[uid] = event.grade
                        val entry = undoEntry(event, card.word.headword)
                        submittedEntries[uid] = entry
                        if (previous != event.grade) {
                            stackChanged = true
                            undoEvent = UndoEvent(++undoSeq, card.word.headword, event.grade)
                            message = if (folderSession != null) "已记录专项练习，不改变长期排期"
                                else if (previous != null) "已更正原记录并重算后续排期" else "已记录${gradeLabel(event.grade)}"
                            syncRepeat(card, previous, event.grade)
                        }
                    }
                    if (stackChanged) {
                        undoCount = withContext(Dispatchers.IO) { repo.undoCount() }
                        undoError = null
                    }
                    if (events.isNotEmpty()) {
                        if (gestureHint) {
                            gestureHint = false
                            prefs.edit().putBoolean("gesture_hint_seen", true).apply()
                        }
                        refreshStats()
                        refreshBanks()
                        persistStudy()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failedSessions.add(snapshot.key)
                    if (gen == generation) {
                        message = "保存失败，已返回上次保存的位置：${e.message}"
                        rebuildFeed(persistInitial = false)
                    }
                }
            }
        }
    }

    private fun undoEntry(event: ReviewHistory.Event, headword: String) = UndoEntry(
        event.wordId, event.bankId, event.logId ?: -event.id, event.at, headword, event.before, event.key)

    private fun persistResume(card: SessionCard) {
        if (cards.getOrNull(currentPage)?.uid == card.uid) persistStudy()
    }

    // ------------------------------------------------------------------ 卡片草稿与提交

    fun draftOf(card: SessionCard): CardFlow.Draft =
        drafts[card.uid] ?: CardFlow.Draft(back = !settings.hideMeaningFirst && settings.showMeaning)

    fun setFace(card: SessionCard, back: Boolean) {
        if (studyFailed || feedLoading) return
        val d = draftOf(card)
        if (d.back == back) return
        drafts[card.uid] = d.copy(back = back)
        if (cards.getOrNull(currentPage)?.uid == card.uid) persistResume(card)
    }

    /** 暂存评分，不写库；再点同一档视为取消，回到默认熟词。 */
    fun stageGrade(card: SessionCard, grade: Int) {
        if (studyFailed || feedLoading) return
        val d = draftOf(card)
        val next = if (d.grade == grade) CardFlow.NO_GRADE else grade
        drafts[card.uid] = d.copy(grade = next)
        if (cards.getOrNull(currentPage)?.uid == card.uid) persistResume(card)
    }

    /** 当前卡片上滑后会记成什么。 */
    fun pendingGrade(card: SessionCard): Int = CardFlow.effectiveGrade(draftOf(card))

    /** 生词/模糊会在几张之后重现一次；更正成熟词则撤掉还没刷到的重现卡。决策逻辑在 core/RepeatPlan。 */
    private fun syncRepeat(card: SessionCard, prevGrade: Int?, grade: Int) {
        if (card.repeat || !settings.autoInsertReview) return
        if (settings.repeatMode == RepeatMode.MINUTES) {
            // 时间档不插队：判坏只记一个到点时刻；改判成熟词则把该词还没到点的重现作废。
            val now = android.os.SystemClock.elapsedRealtime()
            timedRepeats = if (RepeatPlan.shouldRemove(prevGrade, grade)) TimedRepeat.cancelFor(timedRepeats, card.word.id)
            else TimedRepeat.schedule(now, grade, card.uid, card.word.id)?.let { timedRepeats + it } ?: timedRepeats
            return
        }
        if (RepeatPlan.shouldInsert(prevGrade, grade)) {
            val idx = cards.indexOfFirst { it.uid == card.uid }
            val at = RepeatPlan.insertIndex(idx, currentPage, cards.size, grade)
            if (at != null) {
                cards.add(at, SessionCard("p${card.word.id}-${repeatSeq++}", card.word, review = true, repeat = true))
            }
        } else if (RepeatPlan.shouldRemove(prevGrade, grade)) {
            val prefix = "p${card.word.id}-"
            val stale = RepeatPlan.staleIndices(cards.map { it.uid }, prefix, currentPage, submitted.keys)
            stale.sortedDescending().forEach { cards.removeAt(it) }
        }
    }

    fun clearMessage() {
        message = null
    }

    fun showMessage(text: String) {
        message = text
    }

    fun undoLastMark() {
        viewModelScope.launch {
            markMutex.withLock {
                try {
                    val result = withContext(Dispatchers.IO) { repo.undoLatestMark() } ?: return@withLock
                    val entry = result.entry
                    val restored = result.restoredGrade
                    // 这次评分被撤回，它排下的「按分钟」重现也随之作废——不能撤了还照计划冒出来。
                    timedRepeats = TimedRepeat.cancelFor(timedRepeats, entry.lexiconId)
                    undoCount = withContext(Dispatchers.IO) { repo.undoCount() }
                    undoEvent = null
                    undoError = null
                    val uid = submittedEntries.entries.firstOrNull { it.value.eventKey == entry.eventKey }?.key
                    if (restored == null) {
                        uid?.let {
                            submittedEntries.remove(it)
                            submitted.remove(it)
                        }
                        message = "已撤销「${entry.headword}」并重算后续排期"
                    } else {
                        // 撤回的是那次改判，不是整条学习记录：档位回到当初那一档，这张卡仍可再撤一次。
                        uid?.let {
                            submitted[it] = restored
                            submittedEntries[it] = entry
                        }
                        message = "已撤回改判，「${entry.headword}」回到${gradeLabel(restored)}"
                    }
                    refreshStats()
                    refreshBanks()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    undoError = e.message ?: "这条记录无法安全撤销"
                    message = "撤销失败：${e.message}"
                }
            }
        }
    }

    /** 放弃栈顶那条撤销守卫拒绝的凭据；学习记录、评分与排期一行不动。 */
    fun discardLatestUndo() {
        viewModelScope.launch {
            markMutex.withLock {
                try {
                    val entry = withContext(Dispatchers.IO) { repo.discardLatestMark() } ?: return@withLock
                    undoCount = withContext(Dispatchers.IO) { repo.undoCount() }
                    undoError = null
                    message = "已放弃「${entry.headword}」的撤销凭据，学习记录未改动"
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "放弃失败：${e.message}" }
            }
        }
    }

    fun dismissUndo() {
        undoEvent = null
    }

    fun refreshStats() {
        val bankId = currentBankId
        if (bankId < 0) return
        val core = settings.coreOnly
        val boundary = settings.dayBoundaryHour
        viewModelScope.launch {
            stats = withContext(Dispatchers.IO) { repo.stats(bankId, core, boundary) }
        }
        refreshDailyProgress()
    }

    fun refreshBanks() {
        val bankId = currentBankId
        val core = settings.coreOnly
        val boundary = settings.dayBoundaryHour
        CiyiWidget.updateAll(getApplication())
        viewModelScope.launch {
            banks = withContext(Dispatchers.IO) { repo.banks() }
            if (bankId >= 0) stats = withContext(Dispatchers.IO) { repo.stats(bankId, core, boundary) }
        }
    }

    fun refreshLight() {
        if (loading) return
        refreshBanks()
        refreshDailyProgress()
    }

    // ------------------------------------------------------------------ 统计 / 搜索 / 详情

    fun loadStats() {
        statsJob?.cancel()
        statisticsReport = null
        statisticsCoverage = emptyList()
        statsError = null
        val bankId = currentBankId
        if (bankId < 0) {
            statsLoading = false
            return
        }
        val current = settings
        statsLoading = true
        statsJob = viewModelScope.launch {
            try {
                val (report, coverage, goal) = markMutex.withLock {
                    withContext(Dispatchers.IO) {
                        val report = repo.statisticsReport(bankId, current.coreOnly, current.dayBoundaryHour,
                            current.statistics.coveragePreset.days)
                        val coverage = if (current.statistics.coverageAllBanks)
                            repo.statisticsCoverage(null, current.coreOnly, current.statistics.coveragePreset.days)
                        else report.coverage
                        Triple(report, coverage, computeGoalView())
                    }
                }
                statisticsReport = report
                statisticsCoverage = coverage
                applyGoalView(goal)
                statsLoading = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statsError = "统计读取失败，请重试"
                statsLoading = false
                Log.w("CiyiStats", "Statistics query failed", e)
            }
        }
    }

    fun closeStatistics() {
        statsJob?.cancel()
        statsLoading = false
        statisticsReport = null
        statisticsCoverage = emptyList()
    }

    // ------------------------------------------------------------------ 每日目标

    /**
     * 目标口径的启用日。升级后第一次读到就固定成当天，之前的日子按「学过就算」承认，
     * 不改写历史数字。有意不进备份：换机后把所有历史日都当作已承认的日子，语义同样自洽。
     */
    private fun goalPolicyDay(): Long {
        val stored = prefs.getLong("goal_policy_since_day", -1L)
        if (stored > 0) return stored
        val today = DailyGoal.today(boundaryHour = settings.dayBoundaryHour)
        prefs.edit().putLong("goal_policy_since_day", today).apply()
        return today
    }

    /** 打卡日历与进度环显示的天数。 */
    private fun dailyWindow(): Int = 14

    private data class GoalView(val progress: DailyProgress, val compensation: Compensation, val challenge: Challenge.Progress)

    private fun computeGoalView(): GoalView {
        val boundary = settings.dayBoundaryHour
        val today = DailyGoal.today(boundaryHour = boundary)
        val now = System.currentTimeMillis()
        // 最长连续要看整段历史，learning_events 也没有 at 索引，限定起始时间省不下扫描。
        // 一次读出词 id 集合：目标侧的词数视图与挑战侧的跨天并集都从它派生，两侧不会看到不同的事件。
        // untilAt 与统计页的 at <= now 对齐，按备份原样导入的未来时刻不会凭空进今天的桶。
        val wordIds = repo.wordIdsByDay(boundary, sinceAt = 0L, untilAt = now)
        val counts = wordIds.mapValues { it.value.size }
        val policy = goalPolicyDay()
        val plan = Backlog.plan(
            counts = counts,
            goalWords = settings.dailyGoalWords,
            policySinceDay = policy,
            today = today,
            intensity = settings.backlogIntensity,
            strict = settings.strictMakeup,
        )
        // 达标口径统一由 DailyGoal 判定，补偿只提供今天的目标值，避免两处各算一遍。
        // 补偿只抬词数，不抬时长：时长目标与漏学补偿是两条独立的轴。
        val time = if (settings.dailyGoalMode == GoalMode.WORDS) TimeGoal.OFF
        else TimeGoal(settings.dailyGoalMode, settings.dailyGoalMinutes, timeGoalDay())
        val seconds = repo.activeSecondsByDay(boundary, sinceAt = 0L, untilAt = now)
        val progress = DailyGoal.progress(
            counts = counts,
            makeups = repo.makeups(),
            goalWords = settings.dailyGoalWords,
            makeupQuota = settings.makeupQuota,
            policySinceDay = policy,
            today = today,
            windowDays = dailyWindow(),
            todayTarget = plan.todayTarget,
            seconds = seconds,
            time = time,
        )
        // 挑战复用同一份词 id 旁路计算，不写 streak_makeups、不动 policySinceDay，因此不影响打卡与连续天数口径。
        val challenge = Challenge.progress(
            wordIdsByDay = wordIds,
            enabled = settings.challengeEnabled,
            startDay = prefs.getLong("challenge_start_day", -1L),
            days = settings.challengeDays,
            targetWords = settings.challengeTargetWords,
            today = today
        )
        return GoalView(progress, plan, challenge)
    }

    /**
     * 时长口径的启用日：第一次开启含时长的口径那天。之前的日子照旧承认，
     * 与 [goalPolicyDay] 同一套办法。有意不进备份——换机后重新起算，语义同样自洽。
     */
    private fun timeGoalDay(): Long {
        val stored = prefs.getLong("time_goal_since_day", -1L)
        if (stored > 0) return stored
        val today = DailyGoal.today(boundaryHour = settings.dayBoundaryHour)
        prefs.edit().putLong("time_goal_since_day", today).apply()
        return today
    }

    /** 一次读数同时刷目标进度与补偿，避免两块显示来自不同时刻的事件表。 */
    private fun applyGoalView(view: GoalView?) {
        if (view == null) return
        dailyProgress = view.progress
        compensation = view.compensation
        challengeProgress = view.challenge
        val identity = Congratulations.identity(view.challenge)
        val seen = prefs.getString("challenge_congrats_seen", null)
        challengeCongrats = if (Congratulations.shouldShow(identity, view.challenge.met, seen) != null) view.challenge else null
    }

    /** 关闭达成恭喜：按「起始日/天数/目标」记住这份已经说过，之后不再打扰。 */
    fun acknowledgeChallengeCongrats() {
        val progress = challengeCongrats ?: return
        prefs.edit().putString("challenge_congrats_seen", Congratulations.identity(progress)).apply()
        challengeCongrats = null
    }

    fun refreshDailyProgress() {
        if (statisticsReport != null || statsLoading) {
            loadStats()
        } else {
            viewModelScope.launch {
                val goal = markMutex.withLock { withContext(Dispatchers.IO) { computeGoalView() } }
                if (statisticsReport == null && !statsLoading) applyGoalView(goal)
            }
        }
    }

    /**
     * 统计页点「补签」：只写展示记录，不动学习事件与排期。
     * 准入判定与写入都在 markMutex 内、且用现读的视图——用点按钮那一刻的内存快照判定，
     * 连点两次会各自以为「本月还剩 1 次」，把月名额花超。
     */
    fun addMakeup(day: Long) {
        if (dailyProgress == null) return
        viewModelScope.launch {
            val result = markMutex.withLock {
                withContext(Dispatchers.IO) {
                    val fresh = computeGoalView()
                    val decision = MakeupGuard.add(fresh.progress, day,
                        DailyGoal.today(boundaryHour = settings.dayBoundaryHour))
                    when {
                        !decision.allowed -> Pair(fresh, decision.message)
                        !repo.addMakeup(day) -> Pair(fresh, "补签没写进去，这一天可能已经达标")
                        else -> Pair(computeGoalView(), null)
                    }
                }
            }
            applyGoalView(result.first)
            result.second?.let { message = it }
        }
    }

    fun removeMakeup(day: Long) {
        viewModelScope.launch {
            val result = markMutex.withLock {
                withContext(Dispatchers.IO) {
                    if (repo.removeMakeup(day)) Pair(computeGoalView(), null)
                    else Pair(null, "没有找到这天的补签记录")
                }
            }
            applyGoalView(result.first)
            result.second?.let { message = it }
        }
    }

    fun updateSearchQuery(raw: String) {
        val q = raw.take(40)
        searchQuery = q
        searchJob?.cancel()
        if (q.isBlank()) {
            searchResults = emptyList()
            searching = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(160)
            searching = true
            val bankId = if (searchAllBanks) -1L else currentBankId
            markMutex.withLock {
                searchResults = withContext(Dispatchers.IO) { repo.search(q, bankId) }
            }
            searching = false
        }
    }

    fun toggleSearchScope() {
        searchAllBanks = !searchAllBanks
        if (searchQuery.isNotBlank()) updateSearchQuery(searchQuery)
    }

    fun openWord(lexiconId: Long) {
        if (spellingMode && spellQueue.getOrNull(spellIndex)?.id == lexiconId) previewSpell()
        recordRecent(lexiconId)
        detailLoading = true
        wordDetail = null
        viewModelScope.launch {
            markMutex.withLock {
                wordDetail = withContext(Dispatchers.IO) { repo.wordDetail(lexiconId, currentBankId) }
                detailLoading = false
            }
        }
    }

    fun closeWord() {
        wordDetail = null
        detailLoading = false
    }

    fun openPersonalEditor(wordId: Long) {
        if (personalEditorSaving || restoring) return
        if (spellingMode && spellQueue.getOrNull(spellIndex)?.id == wordId) previewSpell()
        personalEditorJob?.cancel()
        personalEditorId = wordId
        personalEditorWord = null
        personalEditorError = null
        personalEditorJob = viewModelScope.launch {
            try {
                personalEditorWord = withContext(Dispatchers.IO) {
                    repo.wordById(wordId, -1L) ?: error("词条不存在")
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { personalEditorError = "无法载入：${e.message}" }
        }
    }

    fun closePersonalEditor() {
        if (personalEditorSaving) return
        personalEditorJob?.cancel()
        personalEditorId = null
        personalEditorWord = null
        personalEditorError = null
    }

    fun savePersonalContent(content: PersonalWordContent) {
        val word = personalEditorWord ?: return
        if (personalEditorSaving) return
        personalEditorSaving = true
        personalEditorError = null
        viewModelScope.launch {
            try {
                feedJob?.join()
                loadMoreJob?.join()
                spellJob?.join()
                markMutex.withLock {
                    withContext(Dispatchers.IO) { repo.savePersonalContent(word.id, content) }
                    fun updated(value: Word) = if (value.id == word.id) value.copy(personal = content) else value
                    cards.indices.forEach { index ->
                        val card = cards[index]
                        if (card.word.id == word.id) cards[index] = card.copy(word = updated(card.word))
                    }
                    spellQueue = spellQueue.map(::updated)
                    wordDetail = wordDetail?.let { it.copy(word = updated(it.word)) }
                    searchResults = searchResults.map { it.copy(word = updated(it.word)) }
                    recentHits = recentHits.map { it.copy(word = updated(it.word)) }
                    folderWords = folderWords.map { it.copy(word = updated(it.word)) }
                    leeches = leeches.map { it.copy(word = updated(it.word)) }
                }
                personalEditorSaving = false
                closePersonalEditor()
                if (searchQuery.isNotBlank()) updateSearchQuery(searchQuery)
                message = "已保存个人修订与笔记，学习进度不变"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { personalEditorError = "保存失败：${e.message}" }
            finally { personalEditorSaving = false }
        }
    }

    // ------------------------------------------------------------------ 难词（leech）

    fun loadLeeches() {
        val bankId = currentBankId
        if (bankId < 0) {
            leeches = emptyList()
            return
        }
        leechLoading = true
        val core = settings.coreOnly
        val ignored = ignoredLeechIds.toSet()
        viewModelScope.launch {
            markMutex.withLock {
                leeches = withContext(Dispatchers.IO) {
                    repo.leechWords(bankId, LEECH_MIN_LAPSES, core, ignored)
                }
                leechLoading = false
            }
        }
    }

    fun softenLeech(item: LeechWord) {
        viewModelScope.launch {
            markMutex.withLock {
                try {
                    withContext(Dispatchers.IO) { repo.softenLeech(item.word.id, System.currentTimeMillis()) }
                    message = "「${item.word.headword}」已降低难度，间隔改为 1 天"
                    loadLeeches()
                    refreshStats()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "调整失败：${e.message}" }
            }
        }
    }

    fun resetLeech(item: LeechWord) {
        resetWord(item.word.id, item.word.headword)
    }

    fun resetWord(lexiconId: Long, headword: String) {
        feedLoading = true
        feedJob?.cancel()
        loadMoreJob?.cancel()
        invalidateSpelling()
        viewModelScope.launch {
            markMutex.withLockAndCleanup(cleanup = { rebuildFeed(); reloadSpelling() }) {
                try {
                    nonCancellableResult { withContext(Dispatchers.IO) { repo.resetWordProgress(lexiconId) } }
                        .onSuccess {
                            message = "「$headword」已重置为新词"
                            loadLeeches()
                            refreshStats()
                            refreshBanks()
                        }.onFailure { message = "重置失败：${it.message}" }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "重置失败：${e.message}"
                }
            }
        }
    }

    fun ignoreLeech(item: LeechWord) {
        ignoredLeechIds += item.word.id
        persistIgnoredLeeches()
        leeches = leeches.filterNot { it.word.id == item.word.id }
        message = "已忽略「${item.word.headword}」"
    }

    fun clearIgnoredLeeches() {
        if (ignoredLeechIds.isEmpty()) return
        ignoredLeechIds.clear()
        persistIgnoredLeeches()
        loadLeeches()
        message = "已恢复所有被忽略的难词"
    }

    private fun persistIgnoredLeeches() {
        ignoredLeechCount = ignoredLeechIds.size
        prefs.edit()
            .putStringSet("leech_ignored", ignoredLeechIds.map { it.toString() }.toSet())
            .apply()
    }

    // ------------------------------------------------------------------ 学习记录与改判

    fun selectHistoryBank(bankId: Long) {
        if (bankId == historyBankId) return
        historyBankId = bankId
        refreshHistory()
    }

    fun selectHistoryWindow(days: Int) {
        if (days == historyWindow && historyDay == null) return
        historyDay = null
        historyCoreOnly = false
        historyWindow = days
        refreshHistory()
    }

    fun openHistoryDay(day: Long) {
        historyDay = day
        historyBankId = currentBankId
        historyCoreOnly = settings.coreOnly
        historyOnlyCorrected = false
        historyQuery = ""
        historyRows = emptyList()
        refreshHistory()
    }

    fun toggleHistoryOnlyCorrected() {
        historyOnlyCorrected = !historyOnlyCorrected
        refreshHistory()
    }

    fun updateHistoryQuery(raw: String) {
        historyQuery = raw.take(40)
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            delay(160)
            loadHistory(0)
        }
    }

    fun refreshHistory() {
        historyJob?.cancel()
        historyJob = viewModelScope.launch { loadHistory(0) }
    }

    fun loadMoreHistory() {
        if (historyJob?.isActive == true || !historyMore) return
        historyJob = viewModelScope.launch { loadHistory(historyRows.size) }
    }

    private suspend fun loadHistory(offset: Int) {
        historyLoading = true
        val bank = when (historyBankId) {
            HISTORY_ALL_BANKS -> null
            HISTORY_CURRENT_BANK -> currentBankId.takeIf { it >= 0 }
            else -> historyBankId
        }
        val boundary = settings.dayBoundaryHour
        val day = historyDay
        val since = when {
            day != null -> DailyGoal.dayStart(day, boundary)
            historyWindow <= 0 -> null
            else -> DailyGoal.dayStart(DailyGoal.today(boundaryHour = boundary) - historyWindow + 1, boundary)
        }
        val until = day?.let { DailyGoal.dayStart(it + 1, boundary) }
        val query = historyQuery
        val corrected = historyOnlyCorrected
        val core = historyCoreOnly
        val rows = withContext(Dispatchers.IO) {
            repo.history(bank, query, since, corrected, false, RECORD_PAGE, offset,
                untilAt = until, coreOnly = core)
        }
        historyRows = if (offset == 0) rows else historyRows + rows
        historyMore = rows.size >= RECORD_PAGE
        historyLoading = false
    }

    /** 纠正当时的误标：改原记录的档位，保留原时间，不新增学习次数。 */
    fun amendHistory(row: HistoryRow, grade: Int) {
        if (grade == row.grade) return
        viewModelScope.launch {
            markMutex.withLock {
                try {
                    if (withContext(Dispatchers.IO) { repo.amendStoredMark(row.eventKey, grade) }) {
                        message = "已把「${row.headword}」那次标记更正为${gradeLabel(grade)}，没有新增学习次数"
                        afterHistoryWrite()
                    } else {
                        message = "这条记录已撤销过或不是评分记录，无法更正"
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "更正失败：${e.message}" }
            }
        }
    }

    /** 现在重新复习：追加一条新的复习事件，按当前算法重算排期。 */
    fun restudyHistory(row: HistoryRow, grade: Int) {
        viewModelScope.launch {
            markMutex.withLock {
                try {
                    val bankId = if (row.bankId >= 0) row.bankId else currentBankId
                    withContext(Dispatchers.IO) {
                        repo.reviewWordNow(row.lexiconId, bankId, grade)
                    }
                    message = "已按${gradeLabel(grade)}重新复习「${row.headword}」，新增一条学习记录"
                    afterHistoryWrite()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "重新复习失败：${e.message}" }
            }
        }
    }

    private suspend fun afterHistoryWrite() {
        undoCount = withContext(Dispatchers.IO) { repo.undoCount() }
        refreshStats()
        refreshBanks()
        loadHistory(0)
    }

    // ------------------------------------------------------------------ 卡片夹

    val defaultFolder: CardFolder? get() = folders.firstOrNull { it.isDefault } ?: folders.firstOrNull()

    fun refreshFolders() {
        viewModelScope.launch {
            folders = withContext(Dispatchers.IO) { repo.folders() }
            folderItemCount = withContext(Dispatchers.IO) { repo.folderItemCount() }
        }
    }

    fun createFolder(name: String) {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.createFolder(clean) }
            refreshFolders()
            message = "已新建「$clean」"
        }
    }

    fun renameFolder(folderId: Long, name: String) {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.renameFolder(folderId, clean) }
            refreshFolders()
            if (folderSession?.id == folderId) folderSession = folderSession?.copy(name = clean)
        }
    }

    fun setDefaultFolder(folderId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.setDefaultFolder(folderId) }
            refreshFolders()
            message = "已设为默认卡片夹"
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repo.deleteFolder(folderId) }
            message = if (ok) "已删除卡片夹，单词与进度不受影响" else "默认卡片夹不能删除，请先换一个默认夹"
            refreshFolders()
            if (ok) {
                if (openFolderId == folderId) openFolderId = -1L
                if (folderSession?.id == folderId) exitFolderSession()
                if (spellFolderId == folderId) {
                    invalidateSpelling()
                    spellFolderId = -1L
                    prefs.edit().putLong("spell_folder", -1L).apply()
                    reloadSpelling()
                }
            }
        }
    }

    fun openFolder(folderId: Long) {
        openFolderId = folderId
        loadFolderWords()
    }

    fun loadFolderWords() {
        val folderId = openFolderId
        if (folderId < 0) {
            folderWords = emptyList()
            return
        }
        folderLoading = true
        val bankId = if (folderAllBanks) -1L else currentBankId
        val preferred = currentBankId
        viewModelScope.launch {
            markMutex.withLock {
                folderWords = withContext(Dispatchers.IO) { repo.folderWords(folderId, bankId, preferred) }
                folderLoading = false
            }
        }
    }

    fun toggleFolderScope() {
        folderAllBanks = !folderAllBanks
        loadFolderWords()
    }

    /** 放入指定夹（默认夹为 null）；已在夹里只提示，不重复。 */
    fun addToFolder(lexiconId: Long, headword: String, folderId: Long? = null) {
        viewModelScope.launch {
            val target = folderId ?: defaultFolder?.id ?: withContext(Dispatchers.IO) { repo.defaultFolderId() }
            val added = withContext(Dispatchers.IO) { repo.addToFolder(target, lexiconId) }
            val name = folders.firstOrNull { it.id == target }?.name ?: "卡片夹"
            message = if (added) "「$headword」已放入「$name」" else "「$headword」已在「$name」里"
            afterFolderChange(lexiconId)
        }
    }

    fun removeFromFolder(lexiconId: Long, headword: String, folderId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.removeFromFolder(folderId, lexiconId) }
            val name = folders.firstOrNull { it.id == folderId }?.name ?: "卡片夹"
            message = "「$headword」已移出「$name」"
            if (openFolderId == folderId) folderWords = folderWords.filterNot { it.word.id == lexiconId }
            afterFolderChange(lexiconId)
        }
    }

    private suspend fun afterFolderChange(lexiconId: Long) {
        val ids = withContext(Dispatchers.IO) { repo.foldersOf(lexiconId) }
        wordDetail = wordDetail?.let { if (it.word.id == lexiconId) it.copy(folderIds = ids) else it }
        refreshFolders()
    }

    fun foldersOfWord(lexiconId: Long, onResult: (Set<Long>) -> Unit) {
        viewModelScope.launch {
            onResult(withContext(Dispatchers.IO) { repo.foldersOf(lexiconId) })
        }
    }

    /** 从卡片夹开一轮专项刷词：队列只装这个夹的词，评分照常按上滑提交。 */
    fun startFolderSession(folder: CardFolder) {
        selectSpellingMode(false)
        folderSession = folder
        reviewOnly = false
        rebuildFeed()
    }

    fun exitFolderSession() {
        if (folderSession == null) return
        folderSession = null
        rebuildFeed()
    }

    // ------------------------------------------------------------------ 拼写练习

    private fun invalidateSpelling() {
        setSpellActive(false)
        spellJob?.cancel()
        spellGeneration++
        spelling = null
        spellQueue = emptyList()
        spellScope = ""
        spellLoading = true
        spellSaving = false
    }

    private fun reloadSpelling() {
        spellLoading = false
        if (spellingMode) startSpell(restore = true)
    }

    fun selectSpellingMode(enabled: Boolean) {
        if (spellingMode == enabled) return
        if (!enabled) setSpellActive(false)
        spellingMode = enabled
        prefs.edit().putBoolean("spelling_mode", enabled).apply()
        if (enabled) startSpell(restore = true)
    }

    fun startFolderSpell(folder: CardFolder?) {
        setSpellActive(false)
        spellFolderId = folder?.id ?: -1
        prefs.edit().putLong("spell_folder", spellFolderId).apply()
        spellingMode = true
        prefs.edit().putBoolean("spelling_mode", true).apply()
        startSpell(restore = true)
    }

    fun startSpell(restore: Boolean = false, onlyErrors: Boolean = false, persistInitial: Boolean = true) {
        val bankId = currentBankId
        if (bankId < 0) return
        val scope = "spell/$bankId/$spellFolderId/${settings.coreOnly}/$folderAllBanks"
        if (restore && scope == spellScope && spelling?.words?.isNotEmpty() == true && !spellLoading && !spellSaveFailed) return
        timedSpelling()?.let { spelling = it; if (!spellLoading && !spellSaveFailed) saveSpellState(it) }
        spellSaveFailed = !persistInitial
        val errors = if (onlyErrors) spelling?.let { s -> s.blockWords.map { it.first }.filter { it in s.errors }.toSet() }.orEmpty() else emptySet()
        val previousWords = spellQueue
        spellJob?.cancel()
        spellGeneration++
        val gen = spellGeneration
        spellLoading = true
        spellSaving = false
        spellScope = scope
        val folder = spellFolderId
        val core = settings.coreOnly
        val allBanks = folderAllBanks
        spellJob = viewModelScope.launch {
            try {
                val saved = markMutex.withLock { withContext(Dispatchers.IO) {
                    if (restore) repo.studyState(scope)?.let { com.ciyi.app.data.SpellingState.decode(it) } else null
                } }
                val restored = if (saved != null) withContext(Dispatchers.IO) {
                    saved.words.map { (id, bank) -> repo.wordById(id, bank) }
                } else emptyList()
                if (saved != null && saved.words.isNotEmpty() && restored.none { it == null }) {
                    spellQueue = restored.filterNotNull()
                    spelling = saved
                    failedSessions.remove(saved.key)
                } else {
                    spellQueue = if (onlyErrors) previousWords.filter { it.id in errors }
                        else withContext(Dispatchers.IO) { repo.spellCandidates(bankId, core, 60, folder, allBanks) }
                    spelling = com.ciyi.app.data.SpellingState(UUID.randomUUID().toString(), spellQueue.map { it.id to it.bankId })
                }
                spellTick = android.os.SystemClock.elapsedRealtime()
                if (persistInitial) saveSpellState(spelling!!)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == spellGeneration) {
                    spellSaveFailed = true
                    spelling = null
                    spellQueue = emptyList()
                    message = "拼写载入失败：${e.message}"
                }
            } finally {
                if (gen == spellGeneration) spellLoading = false
            }
        }
    }

    fun setSpellActive(active: Boolean) {
        if (spellActive == active) return
        if (!active && !spellLoading && !spellSaveFailed) timedSpelling()?.let { spelling = it; saveSpellState(it) }
        spellActive = active
        spellTick = android.os.SystemClock.elapsedRealtime()
    }

    private fun timedSpelling(): com.ciyi.app.data.SpellingState? {
        val s = spelling ?: return null
        val now = android.os.SystemClock.elapsedRealtime()
        val elapsed = if (spellActive && !s.checked && !s.summary) (now - spellTick).coerceAtLeast(0) else 0L
        spellTick = now
        return s.copy(elapsedMs = s.elapsedMs + elapsed)
    }

    private fun saveSpellState(state: com.ciyi.app.data.SpellingState, attempt: com.ciyi.app.data.SpellAttempt? = null) {
        val scope = spellScope
        val gen = spellGeneration
        if (attempt != null) spellSaving = true
        viewModelScope.launch {
            markMutex.withLockAndCleanup(cleanup = {
                if (attempt != null && gen == spellGeneration) spellSaving = false
            }) {
                try {
                    if (state.key in failedSessions) return@withLockAndCleanup
                    withContext(Dispatchers.IO) { repo.saveSpelling(scope, state, attempt) }
                    if (attempt != null && (statisticsReport != null || statsLoading)) loadStats()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failedSessions.add(state.key)
                    if (gen == spellGeneration) {
                        spelling = null
                        message = "拼写保存失败，已暂停练习：${e.message}"
                        startSpell(restore = true, persistInitial = false)
                    }
                }
            }
        }
    }

    fun updateSpellInput(raw: String) {
        if (spellSaveFailed || spellLoading || spellSaving || spellCorrect) return
        val s = timedSpelling() ?: return
        if (s.summary || s.index >= s.words.size) return
        spelling = s.editInput(raw)
        saveSpellState(spelling!!)
    }

    fun submitSpell() {
        if (spellSaveFailed || spellLoading || spellSaving) return
        if (spellChecked) {
            if (spellCorrect || !settings.spellRequireRetry) nextSpell()
            else updateSpellInput("")
            return
        }
        if (spellInput.isBlank()) return
        answerSpell(false)
    }

    fun previewSpell() {
        if (spellSaveFailed || spellLoading || spellChecked || spellSaving) return
        val state = timedSpelling() ?: return
        if (state.summary) return
        spelling = state.previewAnswer()
        saveSpellState(spelling!!)
    }

    fun revealSpell() { if (!spellSaveFailed && !spellLoading && !spellChecked && !spellSaving && spelling?.summary == false) answerSpell(true) }

    private fun answerSpell(reveal: Boolean) {
        val word = spellQueue.getOrNull(spellIndex) ?: return
        val s = timedSpelling() ?: return
        val next = s.answer(word.headword, reveal, s.elapsedMs)
        spelling = next
        saveSpellState(next, com.ciyi.app.data.SpellAttempt(s.attemptKey, word.id, word.bankId,
            next.correct, next.revealed, s.elapsedMs, System.currentTimeMillis()))
    }

    fun nextSpell() {
        val s = spelling ?: return
        if (spellSaveFailed || spellLoading || spellSaving || !s.checked || (!s.correct && settings.spellRequireRetry)) return
        spelling = s.advance(settings.spellRequireRetry)
        spellTick = android.os.SystemClock.elapsedRealtime()
        saveSpellState(spelling!!)
    }

    fun continueSpelling() {
        val s = spelling ?: return
        if (!s.summary || spellSaveFailed || spellSaving || spellLoading) return
        if (s.index >= s.words.size) startSpell()
        else {
            spelling = s.copy(summary = false)
            spellTick = android.os.SystemClock.elapsedRealtime()
            saveSpellState(spelling!!)
        }
    }

    fun saveSpellingErrors() {
        val state = spelling ?: return
        val ids = state.blockWords.map { it.first }.filter { it in state.errors }
        viewModelScope.launch {
            markMutex.withLock {
                try {
                    withContext(Dispatchers.IO) { repo.addToDefaultFolder(ids) }
                    refreshFolders()
                    message = "已将 ${ids.size} 个错词放入默认卡片夹"
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "错词保存失败：${e.message}" }
            }
        }
    }

    // ------------------------------------------------------------------ 搜索历史 / 最近查看

    private fun loadSearchHistory(): List<String> {
        val raw = prefs.getString("search_history", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun recordSearch(raw: String) {
        val q = raw.trim()
        if (q.isBlank()) return
        val next = (listOf(q) + searchHistory.filter { it != q }).take(HISTORY_MAX)
        if (next == searchHistory) return
        searchHistory = next
        prefs.edit().putString("search_history", org.json.JSONArray(next).toString()).apply()
    }

    fun clearSearchHistory() {
        searchHistory = emptyList()
        prefs.edit().remove("search_history").apply()
    }

    private fun recordRecent(id: Long) {
        val next = (listOf(id) + recentIds.filter { it != id }).take(RECENT_MAX)
        if (next == recentIds) return
        recentIds = next
        prefs.edit().putString("recent_words", next.joinToString(",")).apply()
    }

    fun loadRecentHits() {
        if (recentIds.isEmpty()) {
            recentHits = emptyList()
            return
        }
        val ids = recentIds
        val bankId = currentBankId
        viewModelScope.launch {
            markMutex.withLock {
                recentHits = withContext(Dispatchers.IO) { repo.hitsForIds(ids, bankId) }
            }
        }
    }

    // ------------------------------------------------------------------ 词本管理 / 导出

    fun renameBank(bankId: Long, newName: String) {
        val name = newName.trim().take(24)
        if (name.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.renameBank(bankId, name) }
            refreshBanks()
            message = "已重命名为「$name」"
        }
    }

    fun exportCsv(uri: Uri) {
        val bankId = currentBankId
        if (bankId < 0) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                resultUnlessCancelled {
                    val csv = "\uFEFF" + repo.exportCsv(bankId)
                    getApplication<Application>().contentResolver
                        .openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                        ?: error("无法写入目标文件")
                }
            }
            message = if (result.isSuccess) "CSV 已导出" else "CSV 导出失败，请重试"
        }
    }

    fun reminderPermissionNeeded(): Boolean = Build.VERSION.SDK_INT >= 33 &&
        getApplication<Application>().checkSelfPermission(
            android.Manifest.permission.POST_NOTIFICATIONS
        ) != android.content.pm.PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ 设置

    private fun loadSettings(): Settings {
        // 提醒七项一律走 Reminder.stateOf，升级迁移的规则因此只存在一处。
        val reminder = Reminder.stateOf(getApplication())
        return Settings(
            showPhonetic = prefs.getBoolean("show_phonetic", true),
            showPos = prefs.getBoolean("show_pos", true),
            showMeaning = prefs.getBoolean("show_meaning", true),
            showExample = prefs.getBoolean("show_example", true),
            showMnemonic = prefs.getBoolean("show_mnemonic", true),
            showPersonalNote = prefs.getBoolean("show_personal_note", true),
            hideMeaningFirst = prefs.getBoolean("hide_meaning_first", true),
            autoInsertReview = prefs.getBoolean("auto_review", true),
            repeatMode = runCatching {
                RepeatMode.valueOf(prefs.getString("repeat_mode", RepeatMode.COUNTS.name)!!)
            }.getOrDefault(RepeatMode.COUNTS),
            coreOnly = prefs.getBoolean("core_only", false),
            ttsRate = prefs.getFloat("tts_rate", 1.0f),
            dailyNewLimit = prefs.getInt("daily_new_limit", 0),
            dailyReviewLimit = prefs.getInt("daily_review_limit", 0),
            newReviewMix = StudyMix.fromName(prefs.getString("study_mix", null)),
            dailyGoalWords = prefs.getInt("daily_goal_words", DailyGoal.DEFAULT_WORDS).coerceIn(0, 500),
            dailyGoalMinutes = prefs.getInt("daily_goal_minutes", StudyTime.DEFAULT_MINUTES).coerceIn(0, 600),
            dailyGoalMode = GoalMode.fromName(prefs.getString("daily_goal_mode", null)),
            dayBoundaryHour = prefs.getInt("day_boundary_hour", DailyGoal.DEFAULT_BOUNDARY_HOUR).coerceIn(0, 23),
            makeupQuota = prefs.getInt("makeup_quota", DailyGoal.DEFAULT_MAKEUP_QUOTA).coerceIn(0, 28),
            backlogIntensity = prefs.getInt("backlog_intensity", Backlog.DEFAULT_INTENSITY).coerceIn(0, Backlog.MAX_INTENSITY),
            strictMakeup = prefs.getBoolean("strict_makeup", false),
            challengeEnabled = prefs.getBoolean("challenge_enabled", false),
            challengeDays = prefs.getInt("challenge_days", Challenge.DEFAULT_DAYS).coerceIn(1, 365),
            challengeTargetWords = prefs.getInt("challenge_target_words", Challenge.DEFAULT_TARGET_WORDS).coerceIn(1, 100000),
            reminderMasterEnabled = reminder.masterEnabled,
            reminderEnabled = reminder.channelEnabled,
            reminderHour = reminder.hour,
            reminderMinute = reminder.minute,
            reminderSound = reminder.sound,
            reminderVibrate = reminder.vibrate,
            reminderPop = reminder.pop,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
            }.getOrDefault(ThemeMode.SYSTEM),
            accentMode = runCatching {
                AccentMode.valueOf(prefs.getString("accent_mode", AccentMode.SAGE.name)!!)
            }.getOrDefault(AccentMode.SAGE),
            algoMode = runCatching {
                AlgoMode.valueOf(prefs.getString("algo_mode", AlgoMode.SM2.name)!!)
            }.getOrDefault(AlgoMode.SM2),
            spellShowLength = prefs.getBoolean("spell_show_length", true),
            spellShowFirst = prefs.getBoolean("spell_show_first", false),
            spellAutoAdvance = prefs.getBoolean("spell_auto_advance", true),
            spellRequireRetry = prefs.getBoolean("spell_require_retry", true),
            spellUseSystemKeyboard = prefs.getBoolean("spell_use_system_keyboard", false),
            spellAutoSpeak = prefs.getBoolean("spell_auto_speak", true),
            statistics = StatisticsPreferences.decode(prefs.getString("statistics", null))
        )
    }

    /** quiet=true 用于进页自动朗读：没有引擎时不该在界面上刷错误提示。 */
    fun speakWord(headword: String, quiet: Boolean = false) {
        if (headword.isBlank()) return
        when (tts.status) {
            TtsSpeaker.Status.UNAVAILABLE -> if (!quiet) message = tts.error ?: "当前设备暂不支持离线朗读"
            TtsSpeaker.Status.INIT -> if (!quiet) message = "语音引擎还在初始化，请稍后再试"
            TtsSpeaker.Status.READY -> if (!tts.speak(headword, settings.ttsRate)) {
                if (!quiet) message = tts.error ?: "朗读失败"
            }
        }
    }

    override fun onCleared() {
        tts.stop()
        super.onCleared()
    }

    private var changingAlgorithm = false

    fun updateSettings(transform: (Settings) -> Settings) {
        if (changingAlgorithm) return
        val prev = settings
        val next = transform(prev)
        if (next == prev) return
        if (next.algoMode != prev.algoMode) {
            changingAlgorithm = true
            feedLoading = true
            viewModelScope.launch {
                markMutex.withLockAndCleanup(cleanup = {
                    changingAlgorithm = false
                    rebuildFeed()
                }) {
                    try {
                        withContext(Dispatchers.IO) { repo.switchAlgorithm(next.algoMode == AlgoMode.FSRS) }
                        applySettings(prev, next)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = "切换失败：${e.message}"
                    }
                }
            }
        } else applySettings(prev, next)
    }

    private fun settingsEditor(next: Settings): android.content.SharedPreferences.Editor = prefs.edit()
        .putBoolean("show_phonetic", next.showPhonetic)
        .putBoolean("show_pos", next.showPos)
        .putBoolean("show_meaning", next.showMeaning)
        .putBoolean("show_example", next.showExample)
        .putBoolean("show_mnemonic", next.showMnemonic)
        .putBoolean("show_personal_note", next.showPersonalNote)
        .putBoolean("hide_meaning_first", next.hideMeaningFirst)
        .putBoolean("auto_review", next.autoInsertReview)
        .putString("repeat_mode", next.repeatMode.name)
        .putBoolean("core_only", next.coreOnly)
        .putFloat("tts_rate", next.ttsRate)
        .putInt("daily_new_limit", next.dailyNewLimit)
        .putInt("daily_review_limit", next.dailyReviewLimit)
        .putString("study_mix", next.newReviewMix.name)
        .putInt("daily_goal_words", next.dailyGoalWords)
        .putInt("daily_goal_minutes", next.dailyGoalMinutes.coerceIn(0, 600))
        .putString("daily_goal_mode", next.dailyGoalMode.name)
        .putInt("day_boundary_hour", next.dayBoundaryHour)
        .putInt("makeup_quota", next.makeupQuota)
        .putInt("backlog_intensity", next.backlogIntensity.coerceIn(0, Backlog.MAX_INTENSITY))
        .putBoolean("strict_makeup", next.strictMakeup)
        .putBoolean("challenge_enabled", next.challengeEnabled)
        .putInt("challenge_days", next.challengeDays.coerceIn(1, 365))
        .putInt("challenge_target_words", next.challengeTargetWords.coerceIn(1, 100000))
        .putBoolean(Reminder.KEY_MASTER, next.reminderMasterEnabled)
        .putBoolean(Reminder.KEY_ENABLED, next.reminderEnabled)
        .putInt(Reminder.KEY_HOUR, ReminderPolicy.clampHour(next.reminderHour))
        .putInt(Reminder.KEY_MINUTE, ReminderPolicy.clampMinute(next.reminderMinute))
        .putBoolean(Reminder.KEY_SOUND, next.reminderSound)
        .putBoolean(Reminder.KEY_VIBRATE, next.reminderVibrate)
        .putBoolean(Reminder.KEY_POP, next.reminderPop)
        .putString("theme_mode", next.themeMode.name)
        .putString("accent_mode", next.accentMode.name)
        .putString("algo_mode", next.algoMode.name)
        .putBoolean("spell_show_length", next.spellShowLength)
        .putBoolean("spell_show_first", next.spellShowFirst)
        .putBoolean("spell_auto_advance", next.spellAutoAdvance)
        .putBoolean("spell_require_retry", next.spellRequireRetry)
        .putBoolean("spell_use_system_keyboard", next.spellUseSystemKeyboard)
        .putBoolean("spell_auto_speak", next.spellAutoSpeak)
        .putString("statistics", next.statistics.encode())

    private fun applySettings(
        prev: Settings,
        next: Settings,
        pending: PendingImportedSettings? = null,
        challengeStartDay: Long = -1L
    ): Boolean {
        val editor = settingsEditor(next)
        pending?.let { editor.putString(PendingSettingsStore.APPLIED_KEY, it.id) }
        if (challengeStartDay >= 0L || (pending == null && !prev.challengeEnabled && next.challengeEnabled)) {
            editor.putLong(
                "challenge_start_day",
                if (challengeStartDay >= 0L) challengeStartDay else DailyGoal.today(boundaryHour = next.dayBoundaryHour)
            )
        }
        if (pending == null) {
            settings = next
            editor.apply()
        } else {
            val previous = PendingSettingsCommit.Snapshot(
                settings = prev,
                appliedId = prefs.getString(PendingSettingsStore.APPLIED_KEY, null),
                challengeStartDay = prefs.getLong("challenge_start_day", -1L)
            )
            val committed = PendingSettingsCommit.apply(
                previous = previous,
                commit = { editor.commit() },
                rollback = { snapshot ->
                    // commit() 失败也可能已更新内存映射，必须同步回滚，避免旧令牌让下次启动只确认。
                    val rollback = settingsEditor(snapshot.settings)
                    if (snapshot.appliedId == null) rollback.remove(PendingSettingsStore.APPLIED_KEY)
                    else rollback.putString(PendingSettingsStore.APPLIED_KEY, snapshot.appliedId)
                    if (snapshot.challengeStartDay >= 0L) {
                        rollback.putLong("challenge_start_day", snapshot.challengeStartDay)
                    } else {
                        rollback.remove("challenge_start_day")
                    }
                    rollback.commit()
                }
            )
            if (!committed) return false
            settings = next
        }
        if (next.autoInsertReview != prev.autoInsertReview || next.coreOnly != prev.coreOnly ||
            next.dailyNewLimit != prev.dailyNewLimit || next.dailyReviewLimit != prev.dailyReviewLimit ||
            next.newReviewMix != prev.newReviewMix
        ) {
            rebuildFeed()
        }
        if (next.dailyGoalWords != prev.dailyGoalWords || next.dayBoundaryHour != prev.dayBoundaryHour ||
            next.makeupQuota != prev.makeupQuota || next.backlogIntensity != prev.backlogIntensity ||
            next.strictMakeup != prev.strictMakeup || next.dailyGoalMinutes != prev.dailyGoalMinutes ||
            next.dailyGoalMode != prev.dailyGoalMode
        ) {
            // 目标、分界与补偿只改展示口径，不动学习记录，也不影响排期，因此不重建队列。
            refreshDailyProgress()
        }
        if (next.challengeEnabled != prev.challengeEnabled || next.challengeDays != prev.challengeDays ||
            next.challengeTargetWords != prev.challengeTargetWords
        ) {
            refreshDailyProgress()
        }
        if (next.statistics != prev.statistics || next.dayBoundaryHour != prev.dayBoundaryHour ||
            next.coreOnly != prev.coreOnly
        ) {
            loadStats()
        }
        if (next.dayBoundaryHour != prev.dayBoundaryHour) refreshHistory()
        if (next.themeMode != prev.themeMode || next.dayBoundaryHour != prev.dayBoundaryHour) {
            // 分界档一变，挂件的「今日已复习」就换了日切线，不重推会停在旧口径上。
            CiyiWidget.updateAll(getApplication())
        }
        if (next.reminderMasterEnabled != prev.reminderMasterEnabled ||
            next.reminderEnabled != prev.reminderEnabled ||
            next.reminderHour != prev.reminderHour ||
            next.reminderMinute != prev.reminderMinute ||
            next.reminderSound != prev.reminderSound ||
            next.reminderVibrate != prev.reminderVibrate ||
            next.reminderPop != prev.reminderPop
        ) {
            // 两级开关、时刻、表现方式任一项变化都重登记一次：渠道改不了已建好的项，只能重建。
            val state = Reminder.stateOf(getApplication())
            Reminder.ensure(getApplication(), state)
        }
        return true
    }

    // ------------------------------------------------------------------ 导入

    fun pickFile(uri: Uri) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { resultUnlessCancelled { readAndParse(uri) } }
            val parsed = outcome.getOrNull()
            if (parsed == null) {
                message = outcome.exceptionOrNull()?.message ?: "无法读取该文件"
                return@launch
            }
            val (name, result) = parsed
            if (result.words.isEmpty()) {
                message = "未识别到有效单词，请检查格式"
                return@launch
            }
            importPreview = ImportPreview(
                fileName = name,
                format = result.detectedFormat,
                count = result.words.size,
                skipped = result.skipped,
                sample = result.words.take(3),
                words = result.words,
                suggestedName = name.substringBeforeLast('.').take(24).ifBlank { "自定义词本" }
            )
        }
    }

    private fun readAndParse(uri: Uri): Pair<String, WordImporter.Result>? {
        val resolver = getApplication<Application>().contentResolver
        val displayName = fileDisplayName(uri)
        val bytes = resolver.openInputStream(uri)?.use { input ->
            try { BackupReading.read(input).bytes }
            catch (e: BackupReading.TooLarge) { throw BackupReading.TooLarge("导入文件过大，已拒绝读取") }
        } ?: return null
        if (displayName.lowercase().endsWith(".apkg")) {
            return displayName to ApkgReader.parse(bytes)
        }
        val text = decodeText(bytes)
        return displayName to WordImporter.parse(text, displayName)
    }

    private fun fileDisplayName(uri: Uri): String =
        resultUnlessCancelled {
            var displayName = "import.txt"
            getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c: Cursor ->
                    if (c.moveToFirst()) displayName = c.getString(0) ?: displayName
                }
            displayName
        }.getOrDefault("import.txt")

    // ------------------------------------------------------------------ 词库包交换

    data class PackPreview(
        val fileName: String,
        val packs: List<PackExchange.Pack>,
        val totalWords: Int
    )

    var packPreview by mutableStateOf<PackPreview?>(null); private set
    var packing by mutableStateOf(false); private set

    fun pickPack(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                resultUnlessCancelled {
                    val bytes = getApplication<Application>().contentResolver
                        .openInputStream(uri)?.use { input ->
                            try { BackupReading.read(input).bytes }
                            catch (e: BackupReading.TooLarge) { throw BackupReading.TooLarge("词库包文件过大，已拒绝读取") }
                        } ?: error("无法读取该文件")
                    fileDisplayName(uri) to PackExchange.read(bytes)
                }
            }
            result.onSuccess { (name, packs) ->
                packPreview = PackPreview(name, packs, packs.sumOf { it.rows.size })
            }.onFailure { message = it.message ?: "无法读取词库包" }
        }
    }

    fun cancelPack() {
        packPreview = null
    }

    fun confirmPack() {
        val preview = packPreview ?: return
        if (packing) return
        packing = true
        viewModelScope.launch {
            try {
                // 逐包独立事务：一个包失败不回滚已成功的，也不能让 packing 卡死；失败包名报给用户。
                val outcomesResult = nonCancellableResult {
                    withContext(Dispatchers.IO) {
                        preview.packs.map { pack -> pack to resultUnlessCancelled { repo.importPack(pack) } }
                    }
                }
                val outcomes = outcomesResult.getOrElse {
                    message = "词库包导入失败：${it.message}"
                    return@launch
                }
                val ok = outcomes.mapNotNull { it.second.getOrNull() }
                val failed = outcomes.filter { it.second.isFailure }
                    .map { (it.first.info.name ?: "未命名") + "：" + (it.second.exceptionOrNull()?.message ?: "导入失败") }
                if (ok.isEmpty()) {
                    message = "词库包导入失败：" + failed.joinToString("；")
                    return@launch
                }
                val targetBank = ok.first().bankId
                val selection = nonCancellableResult {
                    packPreview = null
                    selectBank(targetBank)
                }
                val refreshed = nonCancellableResult {
                    withContext(Dispatchers.IO) { repo.banks() }.also { banks = it }
                }
                if (selection.isFailure) {
                    currentBankId = targetBank
                    prefs.edit().putLong("current_bank", targetBank).apply()
                    feedLoading = false
                    studyFailed = true
                }
                message = buildString {
                    append("已导入 ${ok.size} 个词库：新增 ${ok.sumOf { it.added }} 词 · 同词补齐 ${ok.sumOf { it.enriched }}")
                    if (failed.isNotEmpty()) append("；${failed.size} 个失败：" + failed.joinToString("；"))
                    if (selection.isFailure) append("；界面刷新失败，请重试")
                    if (refreshed.isFailure) append("；词库列表刷新失败，请稍后重试")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "词库包导入失败：${e.message}"
            } finally {
                packing = false
            }
        }
    }

    fun exportPack(uri: Uri) {
        val bankId = currentBankId
        if (bankId < 0) return
        viewModelScope.launch {
            // 与评分/导入/恢复同一把锁：导出期间不让别的写入插进这一次快照之后落盘。
            val ok = markMutex.withLock {
                withContext(Dispatchers.IO) {
                    resultUnlessCancelled {
                        val bytes = repo.exportPack(bankId)
                        getApplication<Application>().contentResolver
                            .openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("无法写入目标文件")
                    }.isSuccess
                }
            }
            message = if (ok) "词库包已导出" else "导出失败，请重试"
        }
    }

    // ------------------------------------------------------------------ 导出与恢复

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val ok = markMutex.withLock {
                val snapshot = settings
                withContext(Dispatchers.IO) {
                    resultUnlessCancelled {
                        val json = repo.exportJson(snapshot)
                        getApplication<Application>().contentResolver
                            .openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                            ?: error("无法写入目标文件")
                    }.isSuccess
                }
            }
            message = if (ok) "备份已导出" else "导出失败，请重试"
        }
    }

    fun pickRestore(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                resultUnlessCancelled {
                    val raw = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.use { BackupReading.read(it) } ?: error("无法读取该文件")
                    val text = if (raw.gzipped) String(raw.bytes, Charsets.UTF_8) else decodeText(raw.bytes)
                    val backup = BackupCodec.parse(text)
                    RestorePreview(
                        fileDisplayName(uri), backup, raw.sourceBytes,
                        repo.personalContentConflicts(backup),
                        ResumeSummary.of(repo.resumeRows())
                    )
                }
            }
            result.onSuccess { preview ->
                restoreError = null
                restorePreview = preview
            }.onFailure { message = it.message ?: "无法读取备份" }
        }
    }

    fun cancelRestore() {
        if (!restoring && committedRestore == null) restorePreview = null
    }

    fun confirmRestore(
        mode: WordRepository.RestoreMode,
        choices: Map<Long, PersonalContentChoice> = emptyMap()
    ) {
        committedRestore?.let { retryRestoreSync(); return }
        val preview = restorePreview ?: return
        if (restoring) return
        restoreError = null
        restoring = true
        feedLoading = true
        feedJob?.cancel()
        loadMoreJob?.cancel()
        invalidateSpelling()
        var outcomeHandled = false
        viewModelScope.launch {
            try {
                markMutex.withLock {
                    val current = settings
                    val imported = ImportedSettings.merge(current, preview.backup.settings)
                    val pending = PendingImportedSettings.create(
                        UUID.randomUUID().toString(),
                        preview.backup.settings,
                        ImportedSettings.challengeStartDay(current, imported) { DailyGoal.today(boundaryHour = it) }
                    )
                    val outcome = nonCancellableResult {
                        val result = withContext(Dispatchers.IO) { repo.restore(preview.backup, mode, choices, pending) }
                        val committed = CommittedRestore(result, pending, imported)
                        committedRestore = committed
                        committed
                    }
                    outcome.onSuccess {
                        outcomeHandled = true
                        finishCommittedRestore(it)
                    }.onFailure {
                        restoreError = "恢复失败：${it.message}"
                        message = restoreError
                        withContext(Dispatchers.IO) { resultUnlessCancelled { repo.personalContentConflicts(preview.backup) } }
                            .onSuccess { conflicts -> restorePreview = preview.copy(personalConflicts = conflicts) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                restoreError = "恢复失败：${e.message}"
                message = restoreError
            } finally {
                restoring = false
                if (!outcomeHandled) {
                    rebuildFeed()
                    reloadSpelling()
                }
            }
        }
    }

    private fun retryRestoreSync() {
        val committed = committedRestore ?: return
        if (restoring) return
        restoreError = null
        restoring = true
        feedLoading = true
        invalidateSpelling()
        viewModelScope.launch {
            try {
                markMutex.withLock { finishCommittedRestore(committed) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                restoreError = "数据已恢复，但界面刷新失败：${e.message}。请重试刷新。"
                message = restoreError
                currentBankId = -1L
                banks = emptyList()
                rebuildFeed()
                reloadSpelling()
            } finally {
                restoring = false
            }
        }
    }

    private suspend fun finishCommittedRestore(committed: CommittedRestore) {
        val outcome = nonCancellableResult { synchronizeRestoredUi(committed) }
        outcome.onSuccess { settingsApplied ->
            val r = committed.result
            restorePreview = null
            committedRestore = null
            restoreError = null
            message = buildString {
                append("已恢复：新增 ${r.words} 词 · ${r.progress} 条进度")
                if (r.logs > 0) append(" · ${r.logs} 条复习记录")
                if (r.bookmarks > 0) append(" · ${r.bookmarks} 条卡片夹")
                if (!settingsApplied) append(" · 设置将在下次启动重试")
            }
        }.onFailure {
            restoreError = "数据已恢复，但界面刷新失败：${it.message ?: "未知错误"}。请重试刷新。"
            message = restoreError
            currentBankId = -1L
            banks = emptyList()
            rebuildFeed()
            reloadSpelling()
        }
    }

    private suspend fun synchronizeRestoredUi(committed: CommittedRestore): Boolean {
        val current = settings
        currentBankId = -1L
        spellFolderId = -1L
        prefs.edit().putLong("spell_folder", -1L).apply()
        // 恢复事务已按导入算法重写排期；偏好提交失败时，内存算法也必须跟随数据库。
        settings = current.copy(algoMode = committed.imported.algoMode)
        // 先确认旧会话偏好已清理再 ack，避免重启后待办消失而旧续读复活。
        check(clearRestoredSessionPrefs()) { "无法清理旧会话进度" }
        val settingsApplied = applySettings(current, committed.imported, committed.pending, committed.pending.challengeStartDay)
        if (settingsApplied) {
            withContext(Dispatchers.IO) { resultUnlessCancelled { repo.acknowledgeImportedSettings(committed.pending) } }
        }
        undoCount = 0
        undoEvent = null
        banks = withContext(Dispatchers.IO) { repo.banks() }
        val bank = banks.firstOrNull()
        if (bank != null) selectBank(bank.id, restore = true) else rebuildFeed()
        reloadSpelling()
        return settingsApplied
    }

    private fun clearRestoredSessionPrefs(): Boolean = prefs.edit().apply {
        prefs.all.keys.filter { it.startsWith("resume_") || it.startsWith("last_ord_") }.forEach { remove(it) }
    }.commit()

    private fun decodeText(bytes: ByteArray): String = TextDecoding.decode(bytes)

    fun cancelImport() {
        importPreview = null
    }

    fun confirmImport(name: String) {
        val preview = importPreview ?: return
        if (importing) return
        importing = true
        viewModelScope.launch {
            try {
                val created = nonCancellableResult {
                    withContext(Dispatchers.IO) { repo.createCustomBank(name, preview.words) }
                }
                created.onSuccess { id ->
                    val selection = nonCancellableResult {
                        importPreview = null
                        selectBank(id)
                    }
                    val refreshed = nonCancellableResult {
                        withContext(Dispatchers.IO) { repo.banks() }.also { banks = it }
                    }
                    if (selection.isFailure) {
                        currentBankId = id
                        prefs.edit().putLong("current_bank", id).apply()
                        feedLoading = false
                        studyFailed = true
                    }
                    message = buildString {
                        append("已导入 ${preview.count} 个单词")
                        if (selection.isFailure) append("；界面刷新失败，请重试")
                        if (refreshed.isFailure) append("；词库列表刷新失败，请稍后重试")
                    }
                }.onFailure {
                    message = "导入失败：${it.message}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "导入失败：${e.message}"
            } finally {
                importing = false
            }
        }
    }

    fun deleteBank(bankId: Long) {
        feedLoading = true
        feedJob?.cancel()
        loadMoreJob?.cancel()
        invalidateSpelling()
        viewModelScope.launch {
            markMutex.withLockAndCleanup(cleanup = { rebuildFeed(); reloadSpelling() }) {
                try {
                    val deleted = nonCancellableResult { withContext(Dispatchers.IO) { repo.deleteBank(bankId) } }
                    deleted.onSuccess {
                        val synchronized = nonCancellableResult {
                            banks = banks.filterNot { it.id == bankId }
                            if (currentBankId == bankId) {
                                currentBankId = banks.firstOrNull()?.id ?: -1L
                                prefs.edit().putLong("current_bank", currentBankId).apply()
                                reviewOnly = false
                                folderSession = null
                            }
                            undoCount = 0
                            undoEvent = null
                            withContext(Dispatchers.IO) { repo.banks() }.also { banks = it }
                        }
                        message = "已删除词库，卡片夹和学习记录已保留" +
                            if (synchronized.isFailure) "；词库列表刷新失败，请稍后重试" else ""
                    }.onFailure {
                        message = "删除失败：${it.message}"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "删除失败：${e.message}"
                }
            }
        }
    }

    fun resetCurrentBank() {
        val bankId = currentBankId
        if (bankId < 0) return
        feedLoading = true
        feedJob?.cancel()
        loadMoreJob?.cancel()
        invalidateSpelling()
        viewModelScope.launch {
            markMutex.withLockAndCleanup(cleanup = { rebuildFeed(); reloadSpelling() }) {
                try {
                    nonCancellableResult { withContext(Dispatchers.IO) { repo.resetBankProgress(bankId) } }
                        .onSuccess {
                            prefs.edit().remove("resume_$bankId").remove("last_ord_$bankId").apply()
                            undoCount = 0
                            undoEvent = null
                            message = "已重置本词库单词的共享学习进度"
                        }.onFailure { message = "重置失败：${it.message}" }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "重置失败：${e.message}"
                }
            }
        }
    }

    companion object {
        private const val TAG = "ciyi"
        private const val NEW_CHUNK = 80
        private const val REVIEW_ONLY_CHUNK = 60
        const val LEECH_MIN_LAPSES = 8
        private const val SPELL_COUNT = 10
        private const val HISTORY_MAX = 8
        private const val RECENT_MAX = 8

        /** 学习记录页的词库筛选哨兵值。 */
        const val HISTORY_CURRENT_BANK = -2L
        const val HISTORY_ALL_BANKS = -1L
        private const val RECORD_PAGE = 100

        fun gradeLabel(grade: Int): String = when (grade) {
            Sm2.GRADE_AGAIN -> "生词"
            Sm2.GRADE_HARD -> "模糊"
            else -> "熟词"
        }
    }
}
