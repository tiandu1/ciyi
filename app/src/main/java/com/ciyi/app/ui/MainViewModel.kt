package com.ciyi.app.ui

import android.app.Application
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ciyi.app.CiyiApp
import com.ciyi.app.core.AchievementProgress
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.AutomaticSpeechState
import com.ciyi.app.core.CardFlow
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.Congratulations
import com.ciyi.app.core.nonCancellableResult
import com.ciyi.app.core.resultUnlessCancelled
import com.ciyi.app.core.withLockAndCleanup
import com.ciyi.app.core.BackupReading
import com.ciyi.app.core.Compensation
import com.ciyi.app.core.UpdateDecision
import com.ciyi.app.core.UpdatePolicy
import com.ciyi.app.BuildConfig
import com.ciyi.app.core.AdaptiveEngine
import com.ciyi.app.core.ActivityCounts
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.DrawerSections
import com.ciyi.app.core.DailyProgress
import com.ciyi.app.core.MakeupGuard
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixItem
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.QueueSuggestion
import com.ciyi.app.core.RepeatPlan
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.Sm2
import com.ciyi.app.core.StudyMix
import com.ciyi.app.core.VoiceRecallController
import com.ciyi.app.core.VoiceStage
import com.ciyi.app.core.TimedRepeat
import com.ciyi.app.core.TimeGoal
import com.ciyi.app.core.SpellCheck
import com.ciyi.app.core.TextDecoding
import com.ciyi.app.core.SmartCollectionKind
import com.ciyi.app.core.SmartCollectionView
import com.ciyi.app.core.BatchKind
import com.ciyi.app.core.BatchRequest
import com.ciyi.app.core.WordImporter
import com.ciyi.app.data.BackupCodec
import com.ciyi.app.data.SenseRecall
import com.ciyi.app.data.AlgoMode
import com.ciyi.app.data.AudioRecorder
import com.ciyi.app.data.CacheFileAudioRecorder
import com.ciyi.app.data.ApkgReader
import com.ciyi.app.data.ActivityGoalTimeline
import com.ciyi.app.data.BankInfo
import com.ciyi.app.data.CardFolder
import com.ciyi.app.data.CiyiWidget
import com.ciyi.app.data.HistoryRow
import com.ciyi.app.data.ImportedSettings
import com.ciyi.app.data.LeechWord
import com.ciyi.app.data.LearningPreferences
import com.ciyi.app.data.LocalSettingsStore
import com.ciyi.app.data.LocalPackState
import com.ciyi.app.data.PackDownloadVerifier
import com.ciyi.app.data.PackExchange
import com.ciyi.app.data.PackIndex
import com.ciyi.app.data.PackManagerUiState
import com.ciyi.app.data.PackRepository
import com.ciyi.app.data.PendingImportedSettings
import com.ciyi.app.data.QuickSettingsPolicy
import com.ciyi.app.data.PendingSettingsCommit
import com.ciyi.app.data.PendingSettingsStore
import com.ciyi.app.data.PersonalWordContent
import com.ciyi.app.data.PersonalContentChoice
import com.ciyi.app.data.PersonalContentConflict
import com.ciyi.app.data.Reminder
import com.ciyi.app.data.restoredSessionKeysToClear
import com.ciyi.app.data.ResumeCounts
import com.ciyi.app.data.ResumeSummary
import com.ciyi.app.data.SearchHit
import com.ciyi.app.data.SessionCard
import com.ciyi.app.data.SetupGuidePolicy
import com.ciyi.app.data.StudySession
import com.ciyi.app.data.ReviewHistory
import java.util.UUID
import kotlinx.coroutines.CancellationException
import com.ciyi.app.data.Settings
import com.ciyi.app.data.Stats
import com.ciyi.app.data.DownloadClient
import com.ciyi.app.data.DownloadResult
import com.ciyi.app.data.HttpUrlConnectionTransport
import com.ciyi.app.data.InstallLaunch
import com.ciyi.app.data.UpdateCleanup
import com.ciyi.app.data.UpdateInstallPolicy
import com.ciyi.app.data.UpdateInstallVerdict
import com.ciyi.app.data.UpdateInstaller
import com.ciyi.app.data.UpdateManifest
import com.ciyi.app.data.UpdateEndpoints
import com.ciyi.app.data.UpdateStateStore
import com.ciyi.app.data.UpdateUiState
import java.io.File
import com.ciyi.app.data.StatisticsReport
import com.ciyi.app.data.StatisticsCoverage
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
import kotlinx.coroutines.flow.collect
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
    var seedProgress by mutableFloatStateOf(0f); private set
    var banks by mutableStateOf<List<BankInfo>>(emptyList()); private set
    var currentBankId by mutableLongStateOf(-1L); private set
    val cards = mutableStateListOf<SessionCard>()
    var settings by mutableStateOf(loadSettings()); private set
    var automaticSpeech by mutableStateOf(AutomaticSpeechState()); private set
    var setupGuideVisible by mutableStateOf(false); private set
    var stats by mutableStateOf(Stats()); private set
    var message by mutableStateOf<String?>(null); private set
    var generation by mutableIntStateOf(0); private set
    var hasMoreNew by mutableStateOf(false); private set
    var reviewOnly by mutableStateOf(false); private set
    var importPreview by mutableStateOf<ImportPreview?>(null); private set
    var importing by mutableStateOf(false); private set
    var loadMoreInFlight by mutableStateOf(false); private set
    var feedLoading by mutableStateOf(true); private set
    var restorePreview by mutableStateOf<RestorePreview?>(null); private set
    var restoring by mutableStateOf(false); private set
    var restoreError by mutableStateOf<String?>(null); private set
    /** T8-1：恢复成功的持久提示，与 vm.message 同源；设置页备份卡内展示，新选文件/取消/重新恢复时清除。 */
    var restoreSuccess by mutableStateOf<String?>(null); private set
    // WS6/A：应用内更新（独立 prefs ciyi_updates，不进备份/Settings 快照）
    private val updateStateStore = UpdateStateStore(app.getSharedPreferences(UpdateStateStore.PREFS_NAME, Application.MODE_PRIVATE))
    var updateEnabled by mutableStateOf(updateStateStore.enabled); private set
    var updateState by mutableStateOf<UpdateUiState>(UpdateUiState.Idle); private set
    var updateCheckMessage by mutableStateOf<String?>(null); private set
    var updateDialogVisible by mutableStateOf(false); private set
    private var updateJob: Job? = null
    private var activeUpdateManifest: UpdateManifest? = null
    private val updateClient by lazy { DownloadClient(HttpUrlConnectionTransport()) }
    private val updateInstaller by lazy { UpdateInstaller(app) }
    // WS5/B：词库包管理（独立于 App 更新开关；清单不持久化，仅在进页/显式操作时请求）
    private val packRepository by lazy { PackRepository(getApplication<Application>().cacheDir, BuildConfig.VERSION_CODE) }
    var packManager by mutableStateOf(PackManagerUiState()); private set
    private var packIndex: PackIndex? = null
    private var packIndexJob: Job? = null
    private var packJob: Job? = null
    internal var committedRestore by mutableStateOf<CommittedRestore?>(null); private set
    val restoreCommitted: Boolean get() = committedRestore != null
    var undoCount by mutableIntStateOf(0); private set
    var undoError by mutableStateOf<String?>(null); private set

    // v1.6：卡片草稿（正反面 + 暂存评分）与本会话已提交记录；上滑越过卡片才写库
    val drafts = mutableStateMapOf<String, CardFlow.Draft>()
    val submitted = mutableStateMapOf<String, Int>()
    private val submittedEntries = HashMap<String, UndoEntry>()
    private var settledPage = 0
    /** 「按分钟」档还没到点的重现；只活在本会话，重建队列或撤销即作废，不跨重启伪造。 */
    private var timedRepeats by mutableStateOf<List<TimedRepeat.Pending>>(emptyList())
    var currentPage by mutableIntStateOf(0); private set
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
    // R1-PERF-02：目标读数的历史日缓存。评分只改变今天，历史日不重扫 learning_events；
    // 任何会改动历史事件（撤销/重置/恢复/批量撤销）的操作调用 invalidateGoalCache()。
    private var goalCacheBoundary = -1
    private var goalCacheTodayStart = Long.MIN_VALUE
    private var goalCacheWordIds: Map<Long, Set<Long>> = emptyMap()
    private var goalCacheActivities: Map<Long, ActivityCounts> = emptyMap()
    private var goalCacheSeconds: Map<Long, Int> = emptyMap()
    /** 1.26.2 自适应建议：引擎产出的每日队列调整建议，等待用户确认；null=无建议。 */
    var adaptiveSuggestion by mutableStateOf<QueueSuggestion?>(null); private set
    /** 本次会话是否已就当前建议做过展示，避免反复弹。 */
    var adaptiveSuggestionDismissed by mutableStateOf(false); private set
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
    var ignoredLeechCount by mutableIntStateOf(0); private set

    // 1.28.2 智能集合：按当前学习状态实时算的动态视图（只读、不入库、不进备份）
    var smartCollections by mutableStateOf<List<SmartCollectionView>>(emptyList()); private set
    var smartCollectionsLoading by mutableStateOf(false); private set
    var openSmartCollection by mutableStateOf<SmartCollectionKind?>(null); private set
    var smartCollectionWords by mutableStateOf<List<Word>>(emptyList()); private set
    var smartCollectionWordsLoading by mutableStateOf(false); private set
    /** 当前打开集合的完整命中数（列表按显示上限截断，此值给"共 N · 仅列前 M"用）。 */
    var smartCollectionTotal by mutableIntStateOf(0); private set
    /** 全词库去重标签（供批量加/移标签的快捷候选）。 */
    var allWordTags by mutableStateOf<List<String>>(emptyList()); private set
    /** 批量操作后的一次性撤销提示（"已… · 撤销"）；撤销或换操作后清空。 */
    var batchUndoHint by mutableStateOf<String?>(null); private set

    // v1.10：每日目标与连续天数（跨词库去重口径，与统计页其余模块的单词库口径不同）
    var dailyProgress by mutableStateOf<DailyProgress?>(null); private set
    // v1.19：个人挑战进度（只读派生，不影响上面任何一块口径）
    var challengeProgress by mutableStateOf<Challenge.Progress?>(null); private set
    /** 达成时待恭喜的那份挑战；用户点「知道了」后清空并按身份记住，不再重复弹。 */
    var challengeCongrats by mutableStateOf<Challenge.Progress?>(null); private set
    var achievements by mutableStateOf<List<AchievementProgress>>(emptyList()); private set
    /** 手势说明：首次提交之前显示，提交后置位，之后永不再现（本机偏好，不进备份）。 */
    var gestureHint by mutableStateOf(false); private set
    /** 抽屉里当前展开的分组（本机偏好，不进备份：这是界面习惯，不是学习数据）。 */
    var drawerSections by mutableStateOf(DrawerSections.decode(null)); private set
    /** 1.30.0：抽屉「常用设置」侧边栏（本机偏好，不进备份/Settings 快照；见 QuickSettingsPolicy）。 */
    var quickSettingIds by mutableStateOf(QuickSettingsPolicy.decode(prefs.getString(QuickSettingsPolicy.PREFS_KEY, null)))
        private set

    fun isSectionExpanded(title: String): Boolean = drawerSections.contains(title)

    fun toggleSection(title: String) {
        val next = DrawerSections.toggled(drawerSections, title)
        if (next == drawerSections) return
        drawerSections = next
        prefs.edit().putString("drawer_sections", DrawerSections.encode(next)).apply()
    }

    fun addQuickSetting(id: String) {
        if (!QuickSettingsPolicy.isEligible(id) || id in quickSettingIds) return
        if (quickSettingIds.size >= QuickSettingsPolicy.MAX_ITEMS) {
            message = QuickSettingsPolicy.LIMIT_MESSAGE
            return
        }
        persistQuickSettings(quickSettingIds + id)
    }

    fun removeQuickSetting(id: String) {
        if (id !in quickSettingIds) return
        persistQuickSettings(quickSettingIds - id)
    }

    fun moveQuickSetting(id: String, offset: Int) {
        val index = quickSettingIds.indexOf(id)
        val target = index + offset
        if (index < 0 || target !in quickSettingIds.indices || target == index) return
        val next = quickSettingIds.toMutableList()
        val moved = next.removeAt(index)
        next.add(target, moved)
        persistQuickSettings(next)
    }

    fun resetQuickSettings() {
        persistQuickSettings(QuickSettingsPolicy.DEFAULT_IDS)
    }

    private fun persistQuickSettings(ids: List<String>) {
        val normalized = QuickSettingsPolicy.normalize(ids)
        val saved = prefs.edit()
            .putString(QuickSettingsPolicy.PREFS_KEY, QuickSettingsPolicy.encode(normalized))
            .commit()
        if (!saved) {
            Log.w("ciyi", "侧边栏配置保存失败")
            message = "侧边栏配置保存失败，请重试"
            return
        }
        quickSettingIds = normalized
    }

    // v1.11：漏学补偿强度读数，与 dailyProgress 同一次取数算出
    var compensation by mutableStateOf<Compensation?>(null); private set

    // 学习记录页：筛选状态 + 分页结果
    var historyRows by mutableStateOf<List<HistoryRow>>(emptyList()); private set
    var historyLoading by mutableStateOf(false); private set
    var historyMore by mutableStateOf(false); private set
    var historyBankId by mutableLongStateOf(HISTORY_CURRENT_BANK); private set
    var historyWindow by mutableIntStateOf(30); private set
    var historyDay by mutableStateOf<Long?>(null); private set
    var historyCoreOnly by mutableStateOf(false); private set
    var historyOnlyCorrected by mutableStateOf(false); private set
    var historyQuery by mutableStateOf(""); private set
    private var historyJob: Job? = null

    // v1.7：卡片夹
    var folders by mutableStateOf<List<CardFolder>>(emptyList()); private set
    var folderItemCount by mutableIntStateOf(0); private set
    var folderWords by mutableStateOf<List<SearchHit>>(emptyList()); private set
    var folderLoading by mutableStateOf(false); private set
    var folderAllBanks by mutableStateOf(true); private set
    var openFolderId by mutableLongStateOf(-1L); private set
    var folderSession by mutableStateOf<CardFolder?>(null); private set
    var dailyNote by mutableStateOf<String?>(null); private set

    var spellingMode by mutableStateOf(prefs.getBoolean("spelling_mode", false)); private set
    var spellQueue by mutableStateOf<List<Word>>(emptyList()); private set
    var spelling by mutableStateOf<com.ciyi.app.data.SpellingState?>(null); private set
    var spellLoading by mutableStateOf(false); private set
    var spellSaving by mutableStateOf(false); private set
    var spellSaveFailed by mutableStateOf(false); private set
    var spellFolderId by mutableLongStateOf(prefs.getLong("spell_folder", -1)); private set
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
                val example = word.senses.firstOrNull { s -> s.examples.any { it.text.isNotBlank() } }
                    ?.examples?.firstOrNull { it.text.isNotBlank() }?.text ?: word.displayExample
                com.ciyi.app.core.QuizPrompt(word.id, word.headword, word.pos, word.displayMeaning, example)
            }
        }
    }

    // 1.27.5 口语回忆：纯状态机 + cacheDir 临时录音；不联网/不上传/不转文字/不进备份/不写学习记录。
    val voiceRecall = VoiceRecallController()
    private val audioRecorder: AudioRecorder by lazy { CacheFileAudioRecorder(getApplication()) }

    /** 运行时权限结果回调（UI 的权限启动器返回后调用）。 */
    fun onVoicePermissionResult(granted: Boolean) = voiceRecall.onPermissionResult(granted)

    fun startVoiceRecording(): Boolean = voiceRecall.startRecording() && audioRecorder.start().also {
        if (!it) voiceRecall.discard() // 硬件/权限异常回退，不卡在 RECORDING
    }

    fun stopVoiceRecording() {
        if (voiceRecall.stage == VoiceStage.RECORDING) voiceRecall.stopRecording(audioRecorder.stop())
    }

    fun playVoiceRecording(onEnded: () -> Unit) {
        if (voiceRecall.play()) {
            if (!audioRecorder.play(onEnded)) { voiceRecall.onPlaybackEnded() }
        }
    }

    /** 回放后即弃：删临时文件并复位状态。 */
    fun discardVoiceRecording() {
        audioRecorder.discard()
        voiceRecall.discard()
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
        /** 1.28.4：这批词里已在当前词库存量（按全局 lexicon 判同名）的词数，将走保守合并而非新建。 */
        val existingCount: Int = 0,
        val sample: List<WordImporter.Imported>,
        val words: List<WordImporter.Imported>,
        val suggestedName: String
    )

    val currentBank: BankInfo? get() = banks.firstOrNull { it.id == currentBankId }

    init {
        gestureHint = !prefs.getBoolean("gesture_hint_seen", false)
        drawerSections = DrawerSections.decode(prefs.getString("drawer_sections", null))
        ignoredLeechCount = ignoredLeechIds.size
        Reminder.ensure(getApplication(), Reminder.planOf(getApplication()))
        viewModelScope.launch { tts.completions.collect(::onAutomaticSpeechFinished) }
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
                val hasUserData = withContext(Dispatchers.IO) { repo.hasUserData() }
                val guideSeen = prefs.getBoolean(SetupGuidePolicy.SEEN_KEY, false)
                setupGuideVisible = SetupGuidePolicy.shouldShow(guideSeen, hasUserData, settings)
                if (!guideSeen && !setupGuideVisible) markSetupGuideSeen()
                val pendingUpdate = updateStateStore.pendingApkVersion.takeIf { it > BuildConfig.VERSION_CODE }
                withContext(Dispatchers.IO) {
                    UpdateCleanup.cleanup(updatesDir(), keepVersion = pendingUpdate, currentVersionCode = BuildConfig.VERSION_CODE)
                }
                if (pendingUpdate == null) updateStateStore.clearPending()
                maybeAutoCheckUpdate()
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
        automaticSpeech = AutomaticSpeechState()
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
                // 自适应建议只在初次进入词流时计算一次，避免每次重建重复计算或把已忽略的建议再次弹出。
                if (persistInitial && !adaptiveSuggestionDismissed) computeAdaptiveSuggestion()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                feedLoading = false
                studyFailed = true
                message = "续读载入失败：${e.message}"
            }
        }
    }

    /** TD-07：写/事务类协程失败统一记录日志并走既有 message 通道（不提示成功）。 */
    private fun onWriteFailed(operation: String, e: Exception, failureMessage: String) {
        Log.w(TAG, "$operation 失败：${e.message}", e)
        message = failureMessage
    }

    /** TD-07 读类：读取失败记录日志、保留上次状态，并经既有 message 通道提示。 */
    private fun onReadFailed(operation: String, e: Exception, failureMessage: String) {
        Log.w(TAG, "$operation 失败：${e.message}", e)
        message = failureMessage
    }

    /** 从当前词库第一张重新开始 */
    fun restartBank() {
        val bankId = currentBankId
        if (bankId < 0) return
        val scope = sessionScope
        viewModelScope.launch {
            val ok = guardWriteAction(
                WriteGuardMessages.RESTART_FAILED,
                { e, msg -> onWriteFailed("restartBank", e, msg) }
            ) {
                markMutex.withLock { withContext(Dispatchers.IO) { repo.clearStudy(scope) } }
            }
            if (ok != null) {
                prefs.edit().remove("resume_$bankId").remove("last_ord_$bankId").apply()
                selectBank(bankId, restore = true)
            }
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
        pruneSessionHistory()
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
                            syncRepeat(card, previous, event.grade)
                            // 语境独立回忆：多义项卡按义项各记一条，与整词排期解耦；单义项词由整词评分覆盖，不重复记。
                            if (card.word.senses.size > 1) {
                                val prefix = "${snapshot.key}/${card.uid}/"
                                val recalls = card.word.senses.map { sense ->
                                    SenseRecall(prefix + sense.id, sense.id, card.word.id, event.grade, event.at)
                                }
                                // R1-PERF-01：写库切到 IO 线程，评分主流程不在主线程同步 SQLite 写事务。
                                withContext(Dispatchers.IO) { repo.recordSenseRecalls(recalls) }
                            }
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

    /** 手动标记某义项回忆过：source=MANUAL，每次一条独立事件（UUID 键），与评分自动记录区分，不改整词排期。 */
    fun markSenseRecalled(card: SessionCard, senseId: String) {
        if (studyFailed || feedLoading) return
        viewModelScope.launch {
            val done = guardWriteAction(
                WriteGuardMessages.MARK_SENSE_FAILED,
                { e, msg -> onWriteFailed("markSenseRecalled", e, msg) }
            ) {
                withContext(Dispatchers.IO) {
                    repo.recordManualSenseRecall(senseId, card.word.id, pendingGrade(card), java.util.UUID.randomUUID().toString())
                }
            }
            if (done != null) message = "已手动标记该义项回忆过"
        }
    }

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

    /**
     * R1-PERF-03：长会话只保留当前页之前 [SESSION_RETAIN_BEHIND] 张卡（下滑回看窗口），
     * 更早的卡与草稿/提交/时长映射一并回收；shownWordIds 保留用于去重，避免同词再次入队。
     * 由 FeedScreen 监听 vm.currentPage 把 Pager 对齐到缩短后的索引。
     */
    private fun pruneSessionHistory() {
        if (currentPage <= SESSION_RETAIN_BEHIND) return
        val drop = currentPage - SESSION_RETAIN_BEHIND
        if (drop >= cards.size) return
        val removedUids = cards.subList(0, drop).map { it.uid }
        val removedSet = removedUids.toHashSet()
        cards.subList(0, drop).clear()
        currentPage -= drop
        settledPage = (settledPage - drop).coerceAtLeast(0)
        removedUids.forEach { uid ->
            drafts.remove(uid)
            submitted.remove(uid)
            submittedEntries.remove(uid)
            cardMillis.remove(uid)
        }
        timedRepeats = timedRepeats.filterNot { it.uid in removedSet }
    }

    // ------------------------------------------------------------------ WS6/A 应用内更新

    private fun updatesDir(): File = File(getApplication<Application>().cacheDir, "updates")

    /** 仅 debug/benchmark（BuildConfig.DEBUG）读取 externalFilesDir/latest_endpoints.txt 覆盖 latest 端点；release 恒为 null。 */
    private fun latestEndpointsForClient(): List<String> {
        val override = if (BuildConfig.DEBUG) {
            try {
                val dir = getApplication<Application>().getExternalFilesDir(null)
                val file = dir?.let { File(it, "latest_endpoints.txt") }
                if (file != null && file.isFile) file.readLines().map { it.trim() }.filter { it.isNotEmpty() } else null
            } catch (e: Exception) {
                null
            }
        } else null
        return UpdateEndpoints.latestEndpoints(override)
    }

    private fun updateNetworkAllowed(): Boolean =
        getApplication<Application>().checkSelfPermission(android.Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED

    fun changeUpdateEnabled(value: Boolean) {
        if (!updateStateStore.setEnabled(value)) {
            updateCheckMessage = "保存设置失败，请重试"
            return
        }
        updateEnabled = value
        if (!value) {
            updateJob?.cancel()
            updateJob = null
            updateState = UpdateUiState.Idle
            updateDialogVisible = false
            updateCheckMessage = "已关闭自动检查更新"
        }
    }

    private fun maybeAutoCheckUpdate() {
        if (!updateEnabled) return
        if (!UpdatePolicy.shouldAutoCheck(true, updateStateStore.lastAttemptMs, System.currentTimeMillis())) return
        if (!updateNetworkAllowed()) return
        checkForUpdate(manual = false)
    }

    fun checkForUpdate(manual: Boolean = true) {
        if (!updateEnabled) {
            if (manual) updateCheckMessage = "自动更新已关闭，请先开启"
            return
        }
        if (!updateNetworkAllowed()) {
            if (manual) updateCheckMessage = "检查失败：网络不可用或清单无效"
            return
        }
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateState = UpdateUiState.Checking
            updateCheckMessage = "检查中…"
            try {
                val result = withContext(Dispatchers.IO) { updateClient.fetchLatest(latestEndpointsForClient()) }
                updateStateStore.markAttempt(System.currentTimeMillis())
                when (result) {
                    is DownloadResult.Success -> {
                        val m = result.value
                        activeUpdateManifest = m
                        when (val decision = UpdatePolicy.evaluate(BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT, m)) {
                            is UpdateDecision.Available -> {
                                updateState = UpdateUiState.Available(m)
                                updateCheckMessage = "发现新版本 v${m.versionName} (${m.versionCode})"
                                updateDialogVisible = true
                            }
                            UpdateDecision.UpToDate -> {
                                updateState = UpdateUiState.Idle
                                updateCheckMessage = "已是最新版本"
                                updateDialogVisible = false
                            }
                            is UpdateDecision.Unsupported -> {
                                val msg = "当前系统版本不满足新版本要求"
                                updateState = UpdateUiState.Failed(msg)
                                updateCheckMessage = msg
                            }
                        }
                    }
                    is DownloadResult.Failure -> {
                        val msg = "检查失败：${result.userMessage}"
                        updateCheckMessage = msg
                        if (manual || updateState !is UpdateUiState.ReadyToInstall) {
                            updateState = if (manual) UpdateUiState.Failed(msg) else UpdateUiState.Idle
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = "检查失败：网络不可用或清单无效"
                updateCheckMessage = msg
                updateState = if (manual) UpdateUiState.Failed(msg) else UpdateUiState.Idle
            }
        }
    }

    fun downloadUpdate() {
        val manifest = (updateState as? UpdateUiState.Available)?.manifest ?: activeUpdateManifest ?: return
        val dir = updatesDir()
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateDialogVisible = true
            updateState = UpdateUiState.Downloading(manifest.versionCode, 0L, manifest.sizeBytes)
            updateCheckMessage = "正在下载更新…"
            try {
                val result = withContext(Dispatchers.IO) {
                    updateClient.downloadApk(manifest, getApplication<Application>().cacheDir, BuildConfig.VERSION_CODE) { read ->
                        updateState = UpdateUiState.Downloading(manifest.versionCode, read, manifest.sizeBytes)
                    }
                }
                when (result) {
                    is DownloadResult.Success -> {
                        updateState = UpdateUiState.Verifying
                        val verdict = withContext(Dispatchers.IO) {
                            UpdateInstallPolicy.verify(result.value, dir, manifest, BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT)
                        }
                        if (verdict is UpdateInstallVerdict.Ok) {
                            updateStateStore.setPending(manifest.versionCode)
                            updateState = UpdateUiState.ReadyToInstall(manifest, result.value)
                            updateCheckMessage = "已下载，可继续安装"
                        } else {
                            val reason = (verdict as UpdateInstallVerdict.Rejected).reason
                            result.value.delete()
                            updateStateStore.clearPending()
                            updateState = UpdateUiState.Failed(reason)
                            updateCheckMessage = reason
                        }
                    }
                    is DownloadResult.Failure -> {
                        val msg = result.userMessage
                        updateState = UpdateUiState.Failed(msg)
                        updateCheckMessage = msg
                    }
                }
            } catch (e: CancellationException) {
                updateState = UpdateUiState.Available(manifest)
                updateCheckMessage = "已取消"
                throw e
            } catch (e: Exception) {
                updateState = UpdateUiState.Failed("下载失败，请重试")
                updateCheckMessage = "下载失败，请重试"
            }
        }
    }

    fun cancelUpdateDownload() {
        updateJob?.cancel()
        updateJob = null
        val m = activeUpdateManifest
        updateState = if (m != null) UpdateUiState.Available(m) else UpdateUiState.Idle
        updateCheckMessage = "已取消"
        updateDialogVisible = m != null
    }

    fun currentUpdateManifest(): UpdateManifest? = activeUpdateManifest

    fun dismissUpdateDialog() {
        updateDialogVisible = false
    }

    fun showUpdateDialog() {
        val state = updateState
        if (state is UpdateUiState.Available || state is UpdateUiState.ReadyToInstall ||
            state is UpdateUiState.Downloading || state is UpdateUiState.Verifying || state is UpdateUiState.Failed
        ) updateDialogVisible = true
    }

    fun continueInstall() {
        val ready = updateState as? UpdateUiState.ReadyToInstall ?: return
        val verdict = UpdateInstallPolicy.verify(
            ready.file, updatesDir(), ready.manifest, BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT
        )
        if (verdict is UpdateInstallVerdict.Rejected) {
            ready.file.delete()
            updateStateStore.clearPending()
            updateState = UpdateUiState.Failed(verdict.reason)
            updateCheckMessage = verdict.reason
            return
        }
        updateStateStore.setPending(ready.manifest.versionCode)
        when (val launch = updateInstaller.install(ready.file)) {
            InstallLaunch.Launched -> updateCheckMessage = "已打开系统安装器"
            InstallLaunch.NeedPermission -> {
                // F-90-1：安装能力缺失（权限/provider 未声明）时不打开未知来源设置，直接引导手动下载覆盖安装。
                if (!updateInstaller.hasInstallPermissionDeclared() || !updateInstaller.hasFileProvider()) {
                    updateState = UpdateUiState.Failed(UpdateInstaller.MANUAL_UPDATE_MESSAGE)
                    updateCheckMessage = UpdateInstaller.MANUAL_UPDATE_MESSAGE
                } else {
                    val opened = updateInstaller.openUnknownSourcesSettings()
                    updateCheckMessage = if (opened) "请允许「词忆」安装未知来源应用，返回后继续安装"
                    else UpdateInstaller.MANUAL_UPDATE_MESSAGE
                }
            }
            is InstallLaunch.Failed -> {
                updateState = UpdateUiState.Failed(launch.message)
                updateCheckMessage = launch.message
            }
        }
    }

    /** MainActivity.onResume：仅待安装且具备安装能力时续装；能力缺失给手动下载引导（不崩、零网络/零副作用）。 */
    fun resumePendingInstall() {
        if (updateState !is UpdateUiState.ReadyToInstall) return
        if (!updateInstaller.hasInstallPermissionDeclared() || !updateInstaller.hasFileProvider()) {
            updateState = UpdateUiState.Failed(UpdateInstaller.MANUAL_UPDATE_MESSAGE)
            updateCheckMessage = UpdateInstaller.MANUAL_UPDATE_MESSAGE
            return
        }
        if (updateInstaller.canRequestPackageInstalls()) continueInstall()
    }

    // ------------------------------------------------------------------ WS5/B 词库包管理

    /** 仅 debug/benchmark 读取 externalFilesDir/pack_index_endpoints.txt 覆盖 packs 索引端点；release 恒为 null。 */
    private fun packIndexEndpointsForClient(): List<String> {
        val override = if (BuildConfig.DEBUG) {
            try {
                val dir = getApplication<Application>().getExternalFilesDir(null)
                val file = dir?.let { File(it, "pack_index_endpoints.txt") }
                if (file != null && file.isFile) file.readLines().map { it.trim() }.filter { it.isNotEmpty() } else null
            } catch (e: Exception) {
                null
            }
        } else null
        return UpdateEndpoints.packIndexEndpoints(override)
    }

    private fun localPackStates(): List<LocalPackState> =
        banks.map { LocalPackState(it.code, it.version, it.builtin) }

    private fun refreshPackRows() {
        packManager = packManager.copy(rows = packRepository.rows(packIndex, localPackStates()))
    }

    /** 进入包管理页：清上次提示、先渲染本地已装列表，再刷新 packs.json（失败不阻塞本地列表）。 */
    fun openPackManager() {
        packManager = packManager.copy(message = null)
        refreshPackRows()
        refreshPacks()
    }

    fun refreshPacks() {
        packIndexJob?.cancel()
        packManager = packManager.copy(loadingIndex = true, indexError = null)
        refreshPackRows()
        if (!updateNetworkAllowed()) {
            packManager = packManager.copy(loadingIndex = false, indexError = "无法连接网络，已显示本地状态；可稍后重试")
            return
        }
        packIndexJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { packRepository.loadIndex(packIndexEndpointsForClient()) }
                when (result) {
                    is DownloadResult.Success -> {
                        packIndex = result.value
                        packManager = packManager.copy(loadingIndex = false, indexError = null)
                    }
                    is DownloadResult.Failure -> {
                        packManager = packManager.copy(loadingIndex = false, indexError = result.userMessage)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                packManager = packManager.copy(loadingIndex = false, indexError = "词库清单无效或已过期，请稍后重试")
            }
            refreshPackRows()
        }
    }

    /**
     * 下载并安装/更新/重新下载清单包：一次仅允许一个包；失败/取消保留原状态并提示；
     * 校验（code/version/词数）→ 导入 DB → finally 删 zip（D-B5：不长期保留包体）。
     */
    fun downloadPack(id: String) {
        val entry = packIndex?.packs?.firstOrNull { it.id == id } ?: return
        if (packManager.downloadingId != null) return
        if (entry.minAppVersion > BuildConfig.VERSION_CODE) {
            packManager = packManager.copy(message = "需升级 App 后下载")
            return
        }
        if (!updateNetworkAllowed()) {
            packManager = packManager.copy(message = "无法连接网络或连接超时，请检查网络后重试")
            return
        }
        packJob?.cancel()
        packManager = packManager.copy(downloadingId = id, downloadBytes = 0L, downloadTotal = entry.sizeBytes, message = null)
        packJob = viewModelScope.launch {
            var outcome: String? = null
            try {
                val result = withContext(Dispatchers.IO) {
                    packRepository.download(entry) { read ->
                        packManager = packManager.copy(downloadBytes = read)
                    }
                }
                when (result) {
                    is DownloadResult.Success -> {
                        val file = result.value
                        val pack = try {
                            withContext(Dispatchers.IO) {
                                try {
                                    PackDownloadVerifier.verify(entry, PackExchange.read(file.readBytes()))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    if (!file.delete()) Log.w("ciyi", "词库包临时文件删除失败：${file.name}")
                                    throw e
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                        if (pack == null) {
                            outcome = PackDownloadVerifier.INVALID_MESSAGE
                        } else {
                            try {
                                val installed = withContext(Dispatchers.IO) {
                                    try {
                                        repo.installPack(pack)
                                    } finally {
                                        if (!file.delete()) Log.w("ciyi", "词库包临时文件删除失败：${file.name}")
                                    }
                                }
                                banks = withContext(Dispatchers.IO) { repo.banks() }
                                invalidateGoalCache()
                                if (currentBankId < 0) {
                                    banks.firstOrNull { it.code == entry.id }?.let { selectBank(it.id) }
                                }
                                outcome = buildString {
                                    append("已安装「${entry.name}」：${installed.linked} 词")
                                    if (installed.added > 0) append("，新增 ${installed.added} 词")
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w("ciyi", "词库包安装失败：${entry.id}", e)
                                outcome = "安装失败，请重试"
                            }
                        }
                    }
                    is DownloadResult.Failure -> outcome = result.userMessage
                }
            } catch (e: CancellationException) {
                outcome = "已取消"
                throw e
            } catch (e: Exception) {
                outcome = "下载失败，请重试"
            } finally {
                packManager = packManager.copy(
                    downloadingId = null,
                    downloadBytes = 0L,
                    downloadTotal = 0L,
                    message = outcome ?: packManager.message,
                )
                refreshPackRows()
            }
        }
    }

    fun cancelPackDownload() {
        packJob?.cancel()
    }

    fun redownloadPack(id: String) {
        downloadPack(id)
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
                    undoError = null
                    val uid = submittedEntries.entries.firstOrNull { it.value.eventKey == entry.eventKey }?.key
                    if (restored == null) {
                        uid?.let {
                            submittedEntries.remove(it)
                            submitted.remove(it)
                        }
                        // 整条学习记录撤回时，该卡本次会话的义项回忆一并作废（独立于排期，按 event_key 前缀）。
                        withContext(Dispatchers.IO) { repo.revokeSenseRecalls("${entry.eventKey}/") }
                        message = "已撤销「${entry.headword}」并重算后续排期"
                    } else {
                        // 撤回的是那次改判，不是整条学习记录：档位回到当初那一档，这张卡仍可再撤一次。
                        uid?.let {
                            submitted[it] = restored
                            submittedEntries[it] = entry
                        }
                        message = "已撤回改判，「${entry.headword}」回到${gradeLabel(restored)}"
                    }
                    invalidateGoalCache()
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

    fun refreshStats() {
        val bankId = currentBankId
        if (bankId < 0) return
        val core = settings.coreOnly
        val boundary = settings.dayBoundaryHour
        viewModelScope.launch {
            try {
                stats = withContext(Dispatchers.IO) { repo.stats(bankId, core, boundary) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("refreshStats", e, ReadRefreshMessages.STATS_FAILED)
            }
        }
        refreshDailyProgress()
    }

    /** 计算自适应建议：聚合近况指标→引擎产出建议。仅刷新建议状态，不自动改队列。 */
    fun computeAdaptiveSuggestion() {
        if (!settings.adaptiveSuggestionsEnabled) { adaptiveSuggestion = null; return }
        val bankId = currentBankId
        if (bankId < 0) return
        val core = settings.coreOnly
        val newLimit = settings.dailyNewLimit
        val reviewLimit = settings.dailyReviewLimit
        viewModelScope.launch {
            try {
                val suggestion = withContext(Dispatchers.IO) {
                    val metrics = repo.adaptiveMetrics(bankId, core, System.currentTimeMillis(), newLimit, reviewLimit)
                    AdaptiveEngine.suggest(metrics)
                }
                adaptiveSuggestion = suggestion
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("computeAdaptiveSuggestion", e, ReadRefreshMessages.SUGGESTION_FAILED)
            }
        }
    }

    /** 用户确认采纳建议：把建议的新词/复习上限写入设置（走正常 updateSettings，触发队列重建），并收起建议。 */
    fun applyAdaptiveSuggestion() {
        val s = adaptiveSuggestion ?: return
        updateSettings { settings ->
            settings.copy(
                dailyNewLimit = s.proposedNewLimit ?: settings.dailyNewLimit,
                dailyReviewLimit = s.proposedReviewLimit ?: settings.dailyReviewLimit,
            )
        }
        adaptiveSuggestion = null
        // 采纳后本会话不再重复建议，避免改设置触发重建后引擎就同一历史再次建议、级联下调。
        adaptiveSuggestionDismissed = true
        message = "已按建议调整每日队列"
    }

    /** 用户忽略本次建议：仅收起，不改任何设置。 */
    fun dismissAdaptiveSuggestion() {
        adaptiveSuggestion = null
        adaptiveSuggestionDismissed = true
    }

    fun refreshBanks() {
        val bankId = currentBankId
        val core = settings.coreOnly
        val boundary = settings.dayBoundaryHour
        CiyiWidget.updateAll(getApplication())
        viewModelScope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) {
                    repo.banks() to if (bankId >= 0) repo.stats(bankId, core, boundary) else null
                }
                banks = fresh.first
                fresh.second?.let { stats = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("refreshBanks", e, ReadRefreshMessages.BANKS_FAILED)
            }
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

    private data class GoalView(
        val progress: DailyProgress,
        val compensation: Compensation,
        val challenge: Challenge.Progress,
        val achievements: List<AchievementProgress>
    )

    private fun computeGoalView(): GoalView {
        val boundary = settings.dayBoundaryHour
        val today = DailyGoal.today(boundaryHour = boundary)
        val now = System.currentTimeMillis()
        // 最长连续要看整段历史，learning_events 也没有 at 索引，限定起始时间省不下扫描。
        // 一次读出词 id 集合：目标侧的词数视图与挑战侧的跨天并集都从它派生，两侧不会看到不同的事件。
        // untilAt 与统计页的 at <= now 对齐，按备份原样导入的未来时刻不会凭空进今天的桶。
        val todayStart = DailyGoal.todayStart(now, boundary)
        val wordIds: Map<Long, Set<Long>>
        val activities: Map<Long, ActivityCounts>
        val seconds: Map<Long, Int>
        if (goalCacheBoundary == boundary && goalCacheTodayStart == todayStart) {
            // 同一业务日内：历史日直接复用缓存，仅重算今天（评分/撤销今天事件会反映在下一次刷新）。
            val todayWordIds = repo.wordIdsByDay(boundary, sinceAt = todayStart, untilAt = now)
            val todayActivities = repo.activityCountsByDay(boundary, sinceAt = todayStart, untilAt = now)
            val todaySeconds = repo.activeSecondsByDay(boundary, sinceAt = todayStart, untilAt = now)
            wordIds = goalCacheWordIds + todayWordIds
            activities = goalCacheActivities + todayActivities
            seconds = goalCacheSeconds + todaySeconds
        } else {
            val fullWordIds = repo.wordIdsByDay(boundary, sinceAt = 0L, untilAt = now)
            val fullActivities = repo.activityCountsByDay(boundary, sinceAt = 0L, untilAt = now)
            val fullSeconds = repo.activeSecondsByDay(boundary, sinceAt = 0L, untilAt = now)
            wordIds = fullWordIds
            activities = fullActivities
            seconds = fullSeconds
            goalCacheBoundary = boundary
            goalCacheTodayStart = todayStart
            goalCacheWordIds = fullWordIds.filterKeys { it < today }
            goalCacheActivities = fullActivities.filterKeys { it < today }
            goalCacheSeconds = fullSeconds.filterKeys { it < today }
        }
        val counts = wordIds.mapValues { it.value.size }
        var timeline = ActivityGoalTimeline.decode(prefs.getString(ActivityGoalTimeline.PREFS_KEY, null))
        if (timeline.preferencesFor(today) != settings.activityGoal.normalized()) {
            timeline = timeline.with(settings.activityGoal, today)
        }
        val goalCounts = timeline.unitsByDay(counts, activities)
        val policy = goalPolicyDay()
        val plan = Backlog.plan(
            counts = goalCounts,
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
        val progress = DailyGoal.progress(
            counts = goalCounts,
            rawCounts = counts,
            activities = activities,
            activityGoalEnabled = settings.activityGoal.enabled,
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
        val achievements = repo.refreshAchievements(boundary, challenge.met, now)
        return GoalView(progress, plan, challenge, achievements)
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

    /** R1-PERF-02：历史事件被改写后清空缓存，下次刷新回到全量重算。 */
    private fun invalidateGoalCache() {
        goalCacheBoundary = -1
        goalCacheTodayStart = Long.MIN_VALUE
        goalCacheWordIds = emptyMap()
        goalCacheActivities = emptyMap()
        goalCacheSeconds = emptyMap()
    }

    /** 一次读数同时刷目标进度与补偿，避免两块显示来自不同时刻的事件表。 */
    private fun applyGoalView(view: GoalView?) {
        if (view == null) return
        dailyProgress = view.progress
        compensation = view.compensation
        challengeProgress = view.challenge
        achievements = view.achievements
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
                guardProgressRefresh(
                    failureMessage = ProgressRefreshMessages.REFRESH_FAILED,
                    onFailure = { e, msg ->
                        Log.w("CiyiGoal", "进度刷新失败，保留上次结果", e)
                        message = msg
                    },
                    compute = { markMutex.withLock { withContext(Dispatchers.IO) { computeGoalView() } } },
                    apply = { goal -> if (statisticsReport == null && !statsLoading) applyGoalView(goal) }
                )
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
            guardProgressRefresh(
                failureMessage = ProgressRefreshMessages.ADD_MAKEUP_FAILED,
                onFailure = { e, msg ->
                    Log.w("CiyiGoal", "补签处理失败，保留上次结果", e)
                    message = msg
                },
                compute = {
                    markMutex.withLock {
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
                },
                apply = { result ->
                    applyGoalView(result.first)
                    result.second?.let { message = it }
                }
            )
        }
    }

    fun removeMakeup(day: Long) {
        viewModelScope.launch {
            guardProgressRefresh(
                failureMessage = ProgressRefreshMessages.REMOVE_MAKEUP_FAILED,
                onFailure = { e, msg ->
                    Log.w("CiyiGoal", "取消补签失败，保留上次结果", e)
                    message = msg
                },
                compute = {
                    markMutex.withLock {
                        withContext(Dispatchers.IO) {
                            if (repo.removeMakeup(day)) Pair(computeGoalView(), null)
                            else Pair(null, "没有找到这天的补签记录")
                        }
                    }
                },
                apply = { result ->
                    applyGoalView(result.first)
                    result.second?.let { message = it }
                }
            )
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
            try {
                delay(160)
                searching = true
                val bankId = if (searchAllBanks) -1L else currentBankId
                markMutex.withLock {
                    searchResults = withContext(Dispatchers.IO) { repo.search(q, bankId) }
                }
                searching = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searching = false
                onReadFailed("updateSearchQuery", e, ReadRefreshMessages.SEARCH_FAILED)
            }
        }
    }

    fun toggleSearchScope() {
        searchAllBanks = !searchAllBanks
        if (searchQuery.isNotBlank()) updateSearchQuery(searchQuery)
    }

    fun openWord(lexiconId: Long) {
        if (spellingMode && spellQueue.getOrNull(spellIndex)?.id == lexiconId) previewSpell()
        recordRecent(lexiconId)
        val previousDetail = wordDetail
        detailLoading = true
        wordDetail = null
        viewModelScope.launch {
            try {
                wordDetail = markMutex.withLock {
                    withContext(Dispatchers.IO) { repo.wordDetail(lexiconId, currentBankId) }
                }
            } catch (e: CancellationException) {
                wordDetail = previousDetail
                throw e
            } catch (e: Exception) {
                wordDetail = previousDetail
                onReadFailed("openWord", e, ReadRefreshMessages.WORD_FAILED)
            } finally {
                detailLoading = false
            }
        }
    }

    fun closeWord() {
        wordDetail = null
        detailLoading = false
    }

    /** 删除一条手动回忆记录（仅 MANUAL），刷新当前词详情。 */
    fun deleteManualRecall(eventKey: String) {
        val lexiconId = wordDetail?.word?.id ?: return
        viewModelScope.launch {
            val done = guardWriteAction(
                WriteGuardMessages.DELETE_RECALL_FAILED,
                { e, msg -> onWriteFailed("deleteManualRecall", e, msg) }
            ) {
                withContext(Dispatchers.IO) {
                    markMutex.withLock {
                        repo.deleteManualSenseRecall(eventKey)
                        wordDetail = repo.wordDetail(lexiconId, currentBankId)
                    }
                }
            }
            if (done != null) message = "已删除该手动回忆记录"
        }
    }

    /** 给当前词加一个词级标签（1.28.1），空/重复则忽略。 */
    fun addWordTag(tag: String) {
        val lexiconId = wordDetail?.word?.id ?: return
        val t = tag.trim()
        if (t.isEmpty()) return
        viewModelScope.launch {
            val added = guardWriteAction(
                WriteGuardMessages.ADD_TAG_FAILED,
                { e, msg -> onWriteFailed("addWordTag", e, msg) }
            ) {
                withContext(Dispatchers.IO) {
                    markMutex.withLock {
                        val ok = repo.addWordTag(lexiconId, t)
                        if (ok) wordDetail = repo.wordDetail(lexiconId, currentBankId)
                        ok
                    }
                }
            }
            if (added == false) message = "该标签已存在"
        }
    }

    fun removeWordTag(tag: String) {
        val lexiconId = wordDetail?.word?.id ?: return
        viewModelScope.launch {
            guardWriteAction(
                WriteGuardMessages.REMOVE_TAG_FAILED,
                { e, msg -> onWriteFailed("removeWordTag", e, msg) }
            ) {
                withContext(Dispatchers.IO) {
                    markMutex.withLock {
                        repo.removeWordTag(lexiconId, tag)
                        wordDetail = repo.wordDetail(lexiconId, currentBankId)
                    }
                }
            }
        }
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
            try {
                markMutex.withLock {
                    leeches = withContext(Dispatchers.IO) {
                        repo.leechWords(bankId, LEECH_MIN_LAPSES, core, ignored)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("loadLeeches", e, ReadRefreshMessages.LEECHES_FAILED)
            } finally {
                leechLoading = false
            }
        }
    }

    /** 1.28.2：刷新当前词库/核心口径下的智能集合命中数。 */
    fun loadSmartCollections() {
        val bankId = currentBankId
        if (bankId < 0) {
            smartCollections = emptyList()
            return
        }
        smartCollectionsLoading = true
        val core = settings.coreOnly
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                markMutex.withLock {
                    smartCollections = withContext(Dispatchers.IO) { repo.smartCollections(bankId, core, now) }
                    allWordTags = withContext(Dispatchers.IO) { repo.allTags() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("loadSmartCollections", e, ReadRefreshMessages.COLLECTIONS_FAILED)
            } finally {
                smartCollectionsLoading = false
            }
        }
    }

    /** 打开某智能集合，加载命中词（按词头序）。 */
    fun openCollection(kind: SmartCollectionKind) {
        val bankId = currentBankId
        val previousKind = openSmartCollection
        val previousWords = smartCollectionWords
        val previousTotal = smartCollectionTotal
        openSmartCollection = kind
        smartCollectionWords = emptyList()
        smartCollectionTotal = 0
        if (bankId < 0) return
        smartCollectionWordsLoading = true
        val core = settings.coreOnly
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val ids = repo.smartCollectionWordIds(kind, bankId, core, now)
                    ids.size to repo.wordsByIds(ids.take(COLLECTION_DISPLAY_CAP), bankId)
                }
                markMutex.withLock {
                    smartCollectionTotal = result.first
                    smartCollectionWords = result.second
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                openSmartCollection = previousKind
                smartCollectionWords = previousWords
                smartCollectionTotal = previousTotal
                onReadFailed("openCollection", e, ReadRefreshMessages.COLLECTIONS_FAILED)
            } finally {
                smartCollectionWordsLoading = false
            }
        }
    }

    fun closeCollection() {
        openSmartCollection = null
        smartCollectionWords = emptyList()
        smartCollectionTotal = 0
        batchUndoHint = null
    }

    /** 1.28.3 对选中的词执行一类批量操作，给出可撤销提示并刷新当前集合视图。 */
    fun runBatch(kind: BatchKind, ids: List<Long>, tag: String? = null, folderId: Long? = null, bankId: Long? = null) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val changed = withContext(Dispatchers.IO) {
                markMutex.withLock {
                    try { repo.batchApply(BatchRequest(kind, ids, tag, folderId, bankId)) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { null }
                }
            }
            if (changed == null) { message = "批量操作失败"; return@launch }
            batchUndoHint = "已${com.ciyi.app.core.BatchEdit.verb(kind)} $changed 个词"
            message = null
            reloadCollections()
        }
    }

    fun undoBatch() {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                markMutex.withLock {
                    try { repo.batchUndoLast() to true }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { null to false }
                }
            }
            val (reverted, ok) = outcome
            if (!ok) message = "撤销失败"
            else if (reverted == null) { message = "没有可撤销的操作"; batchUndoHint = null }
            else { message = null; batchUndoHint = null }
            reloadCollections()
        }
    }

    /** 重新按当前词库/核心口径拉集合命中与打开中的集合词表（主线程赋值，IO 取数）。 */
    private suspend fun reloadCollections() {
        val bankId = currentBankId
        if (bankId < 0) return
        val core = settings.coreOnly
        val now = System.currentTimeMillis()
        val views = withContext(Dispatchers.IO) { repo.smartCollections(bankId, core, now) }
        val kind = openSmartCollection
        val (total, words) = if (kind == null) 0 to emptyList() else withContext(Dispatchers.IO) {
            val ids = repo.smartCollectionWordIds(kind, bankId, core, now)
            ids.size to repo.wordsByIds(ids.take(COLLECTION_DISPLAY_CAP), bankId)
        }
        smartCollections = views
        if (kind != null) { smartCollectionTotal = total; smartCollectionWords = words }
    }

    fun clearBatchUndoHint() { batchUndoHint = null }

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
                            invalidateGoalCache()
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
        invalidateGoalCache()
        undoCount = withContext(Dispatchers.IO) { repo.undoCount() }
        refreshStats()
        refreshBanks()
        loadHistory(0)
    }

    // ------------------------------------------------------------------ 卡片夹

    val defaultFolder: CardFolder? get() = folders.firstOrNull { it.isDefault } ?: folders.firstOrNull()

    fun refreshFolders() {
        viewModelScope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) { repo.folders() to repo.folderItemCount() }
                folders = fresh.first
                folderItemCount = fresh.second
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("refreshFolders", e, ReadRefreshMessages.FOLDERS_FAILED)
            }
        }
    }

    fun createFolder(name: String) {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val created = guardWriteAction(
                WriteGuardMessages.CREATE_FOLDER_FAILED,
                { e, msg -> onWriteFailed("createFolder", e, msg) }
            ) {
                withContext(Dispatchers.IO) { repo.createFolder(clean) }
            }
            if (created != null) {
                refreshFolders()
                message = "已新建「$clean」"
            }
        }
    }

    fun renameFolder(folderId: Long, name: String) {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val done = guardWriteAction(
                WriteGuardMessages.RENAME_FOLDER_FAILED,
                { e, msg -> onWriteFailed("renameFolder", e, msg) }
            ) {
                withContext(Dispatchers.IO) { repo.renameFolder(folderId, clean) }
            }
            if (done != null) {
                refreshFolders()
                if (folderSession?.id == folderId) folderSession = folderSession?.copy(name = clean)
            }
        }
    }

    fun setDefaultFolder(folderId: Long) {
        viewModelScope.launch {
            val done = guardWriteAction(
                WriteGuardMessages.SET_DEFAULT_FOLDER_FAILED,
                { e, msg -> onWriteFailed("setDefaultFolder", e, msg) }
            ) {
                withContext(Dispatchers.IO) { repo.setDefaultFolder(folderId) }
            }
            if (done != null) {
                refreshFolders()
                message = "已设为默认卡片夹"
            }
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            val ok = guardWriteAction(
                WriteGuardMessages.DELETE_FOLDER_FAILED,
                { e, msg -> onWriteFailed("deleteFolder", e, msg) }
            ) {
                withContext(Dispatchers.IO) { repo.deleteFolder(folderId) }
            }
            if (ok == null) return@launch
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
            try {
                markMutex.withLock {
                    folderWords = withContext(Dispatchers.IO) { repo.folderWords(folderId, bankId, preferred) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("loadFolderWords", e, ReadRefreshMessages.FOLDERS_FAILED)
            } finally {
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
            val added = guardWriteAction(
                WriteGuardMessages.ADD_TO_FOLDER_FAILED,
                { e, msg -> onWriteFailed("addToFolder", e, msg) }
            ) {
                val target = folderId ?: defaultFolder?.id ?: withContext(Dispatchers.IO) { repo.defaultFolderId() }
                val result = withContext(Dispatchers.IO) { repo.addToFolder(target, lexiconId) }
                target to result
            }
            if (added == null) return@launch
            val (target, result) = added
            val name = folders.firstOrNull { it.id == target }?.name ?: "卡片夹"
            message = if (result) "「$headword」已放入「$name」" else "「$headword」已在「$name」里"
            afterFolderChange(lexiconId)
        }
    }

    fun removeFromFolder(lexiconId: Long, headword: String, folderId: Long) {
        viewModelScope.launch {
            val done = guardWriteAction(
                WriteGuardMessages.REMOVE_FROM_FOLDER_FAILED,
                { e, msg -> onWriteFailed("removeFromFolder", e, msg) }
            ) {
                withContext(Dispatchers.IO) { repo.removeFromFolder(folderId, lexiconId) }
            }
            if (done == null) return@launch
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
            try {
                onResult(withContext(Dispatchers.IO) { repo.foldersOf(lexiconId) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("foldersOfWord", e, ReadRefreshMessages.FOLDERS_FAILED)
            }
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
                    if (attempt != null) refreshDailyProgress()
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
            try {
                markMutex.withLock {
                    recentHits = withContext(Dispatchers.IO) { repo.hitsForIds(ids, bankId) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onReadFailed("loadRecentHits", e, ReadRefreshMessages.RECENT_FAILED)
            }
        }
    }

    // ------------------------------------------------------------------ 词本管理 / 导出

    fun renameBank(bankId: Long, newName: String) {
        val name = newName.trim().take(24)
        if (name.isEmpty()) return
        viewModelScope.launch {
            val done = guardWriteAction(
                WriteGuardMessages.RENAME_BANK_FAILED,
                { e, msg -> onWriteFailed("renameBank", e, msg) }
            ) {
                withContext(Dispatchers.IO) { repo.renameBank(bankId, name) }
            }
            if (done != null) {
                refreshBanks()
                message = "已重命名为「$name」"
            }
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

    private fun loadSettings(): Settings = LocalSettingsStore.read(prefs)

    private fun enqueueWordSpeech(headword: String, quiet: Boolean): String? {
        if (headword.isBlank()) return null
        return when (tts.status) {
            TtsSpeaker.Status.UNAVAILABLE -> {
                if (!quiet) message = tts.error ?: "当前设备暂不支持离线朗读"
                null
            }
            TtsSpeaker.Status.INIT -> {
                if (!quiet) message = "语音引擎还在初始化，请稍后再试"
                null
            }
            TtsSpeaker.Status.READY -> tts.speak(headword, settings.ttsRate).also { utteranceId ->
                if (utteranceId == null && !quiet) message = tts.error ?: "朗读失败"
            }
        }
    }

    /** quiet=true 用于进页自动朗读：没有引擎时不该在界面上刷错误提示。 */
    fun speakWord(headword: String, quiet: Boolean = false): Boolean =
        enqueueWordSpeech(headword, quiet) != null

    fun speakCardAutomatically(card: SessionCard) {
        if (!settings.cardDisplay.autoSpeak || !automaticSpeech.canSpeak(card.uid)) return
        if (tts.status != TtsSpeaker.Status.READY || card.word.headword.isBlank()) return
        val utteranceId = enqueueWordSpeech(card.word.headword, quiet = true)
        if (utteranceId == null) {
            automaticSpeech = automaticSpeech.rejected(card.uid)
        } else {
            automaticSpeech = automaticSpeech.enqueued(card.uid, utteranceId)
        }
    }

    fun onAutomaticSpeechFinished(result: TtsSpeaker.UtteranceResult) {
        automaticSpeech = automaticSpeech.finished(result.utteranceId, result.outcome)
    }

    override fun onCleared() {
        tts.stop()
        super.onCleared()
    }

    private var changingAlgorithm = false

    fun updateSettings(transform: (Settings) -> Settings): Boolean {
        if (changingAlgorithm) return false
        val prev = settings
        val next = transform(prev)
        if (next == prev) return true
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
        } else return applySettings(prev, next)
        return true
    }

    fun completeSetupGuide(preferences: LearningPreferences, strictMakeup: Boolean): Boolean {
        if (!updateSettings { preferences.applyTo(it).copy(strictMakeup = strictMakeup) }) {
            message = "算法切换中，请稍后再保存"
            return false
        }
        markSetupGuideSeen()
        setupGuideVisible = false
        return true
    }

    fun skipSetupGuide() {
        markSetupGuideSeen()
        setupGuideVisible = false
    }

    private fun markSetupGuideSeen() {
        prefs.edit().putBoolean(SetupGuidePolicy.SEEN_KEY, true).apply()
    }

    private fun settingsEditor(next: Settings): android.content.SharedPreferences.Editor =
        LocalSettingsStore.editor(prefs, next)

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
        if (next.activityGoal != prev.activityGoal) {
            val timeline = ActivityGoalTimeline.decode(prefs.getString(ActivityGoalTimeline.PREFS_KEY, null))
                .with(next.activityGoal, DailyGoal.today(boundaryHour = next.dayBoundaryHour))
            editor.putString(ActivityGoalTimeline.PREFS_KEY, timeline.encode())
        }
        if (pending == null) {
            settings = next
            editor.apply()
        } else {
            val previous = PendingSettingsCommit.Snapshot(
                settings = prev,
                appliedId = prefs.getString(PendingSettingsStore.APPLIED_KEY, null),
                challengeStartDay = prefs.getLong("challenge_start_day", -1L),
                activityGoalTimeline = prefs.getString(ActivityGoalTimeline.PREFS_KEY, null)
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
                    if (snapshot.activityGoalTimeline == null) {
                        rollback.remove(ActivityGoalTimeline.PREFS_KEY)
                    } else {
                        rollback.putString(ActivityGoalTimeline.PREFS_KEY, snapshot.activityGoalTimeline)
                    }
                    if (!rollback.commit()) Log.w(TAG, "设置回滚写入失败，内存映射可能与磁盘不一致")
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
            next.dailyGoalMode != prev.dailyGoalMode || next.activityGoal != prev.activityGoal
        ) {
            // 目标、分界与补偿只改展示口径，不动学习记录，也不影响排期，因此不重建队列。
            refreshDailyProgress()
        }
        if (next.challengeEnabled != prev.challengeEnabled || next.challengeDays != prev.challengeDays ||
            next.challengeTargetWords != prev.challengeTargetWords || next.algoMode != prev.algoMode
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
        if (next.reminders != prev.reminders) {
            Reminder.ensure(getApplication(), next.reminders)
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
            val existingKeys = withContext(Dispatchers.IO) {
                repo.headwordKeysPresent(result.words.map { it.word })
            }
            val existingCount = WordImporter.splitAgainstExisting(result.words, existingKeys).second
            importPreview = ImportPreview(
                fileName = name,
                format = result.detectedFormat,
                count = result.words.size,
                skipped = result.skipped,
                existingCount = existingCount,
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

    private fun declaredFileSize(uri: Uri): Long? =
        resultUnlessCancelled {
            val resolver = getApplication<Application>().contentResolver
            var size: Long? = null
            resolver
                .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c: Cursor ->
                    if (c.moveToFirst() && !c.isNull(0)) size = c.getLong(0)
                }
            if (size == null) {
                resolver.openAssetFileDescriptor(uri, "r")?.use { size = it.length }
            }
            size?.takeIf { it >= 0L }
        }.getOrNull()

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
            // T8-2：选入新文件开始后台解析即清上一条错误/成功提示，避免解析期间残留旧原因。
            restoreError = null
            restoreSuccess = null
            val result = withContext(Dispatchers.IO) {
                resultUnlessCancelled {
                    val raw = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.use { BackupReading.read(it, declaredSize = declaredFileSize(uri)) }
                        ?: error("无法读取该文件")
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
            }.onFailure {
                val reason = it.message ?: "无法读取备份"
                restoreError = reason
                message = reason
            }
        }
    }

    fun cancelRestore() {
        if (!restoring && committedRestore == null) {
            restorePreview = null
            restoreSuccess = null
        }
    }

    fun confirmRestore(
        mode: WordRepository.RestoreMode,
        choices: Map<Long, PersonalContentChoice> = emptyMap()
    ) {
        committedRestore?.let { retryRestoreSync(); return }
        val preview = restorePreview ?: return
        if (restoring) return
        restoreError = null
        restoreSuccess = null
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
        restoreSuccess = null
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
        invalidateGoalCache()
        val outcome = nonCancellableResult { synchronizeRestoredUi(committed) }
        outcome.onSuccess { settingsApplied ->
            val r = committed.result
            restorePreview = null
            committedRestore = null
            restoreError = null
            val summary = buildString {
                append("已恢复：新增 ${r.words} 词 · ${r.progress} 条进度")
                if (r.logs > 0) append(" · ${r.logs} 条复习记录")
                if (r.bookmarks > 0) append(" · ${r.bookmarks} 条卡片夹")
                if (!settingsApplied) append(" · 设置将在下次启动重试")
            }
            message = summary
            restoreSuccess = summary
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
        batchUndoHint = null
        banks = withContext(Dispatchers.IO) { repo.banks() }
        val bank = banks.firstOrNull()
        if (bank != null) selectBank(bank.id, restore = true) else rebuildFeed()
        reloadSpelling()
        return settingsApplied
    }

    private fun clearRestoredSessionPrefs(): Boolean = prefs.edit().apply {
        restoredSessionKeysToClear(prefs.all.keys).forEach { remove(it) }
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
        val target = banks.firstOrNull { it.id == bankId }
        if (target != null && packManager.downloadingId == target.code) {
            packJob?.cancel()
            packJob = null
            packManager = packManager.copy(downloadingId = null, downloadBytes = 0L, downloadTotal = 0L, message = "已取消")
        }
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
                            batchUndoHint = null
                            withContext(Dispatchers.IO) { repo.banks() }.also { banks = it }
                            invalidateGoalCache()
                        }
                        val doneText = "已删除「${target?.name ?: "词库"}」词库，学习记录、卡片夹与个人内容保留" +
                            if (synchronized.isFailure) "；词库列表刷新失败，请稍后重试" else ""
                        message = doneText
                        packManager = packManager.copy(message = doneText)
                    }.onFailure {
                        message = "删除失败：${it.message}"
                        packManager = packManager.copy(message = "删除失败：${it.message}")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "删除失败：${e.message}"
                    packManager = packManager.copy(message = "删除失败：${e.message}")
                } finally {
                    refreshPackRows()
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
                            batchUndoHint = null
                            message = "已重置本词库单词的共享学习进度"
                            invalidateGoalCache()
                        }.onFailure { message = "重置失败：$it" }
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
        /** 智能集合词表显示上限（计数不受限，仅列表截断，避免大词库一次性取全量）。 */
        const val COLLECTION_DISPLAY_CAP = 400
        private const val SPELL_COUNT = 10
        private const val HISTORY_MAX = 8
        private const val RECENT_MAX = 8
        /** R1-PERF-03：长会话保留当前页之前的卡片窗口（可下滑回看）。 */
        private const val SESSION_RETAIN_BEHIND = 240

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
