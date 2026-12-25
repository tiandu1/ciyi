package com.ciyi.app.data

import com.ciyi.app.core.Backlog
import com.ciyi.app.core.Challenge
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.StudyMix
import com.ciyi.app.core.StudyTime
import org.json.JSONObject

data class Word(
    val id: Long,
    val bankId: Long,
    val headword: String,
    val phonetic: String,
    val pos: String,
    val meaning: String,
    val example: String,
    val exampleZh: String,
    val mnemonic: String,
    val ord: Int,
    val personal: PersonalWordContent? = null,
    // 语境义项（来自 word_senses/sense_examples）；缺省空表示仅有扁平单义项。
    val senses: List<Sense> = emptyList()
) {
    val displayMeaning: String get() = personal?.meaning ?: meaning
    val displayExample: String get() = personal?.example ?: example
    val displayExampleZh: String get() = personal?.exampleZh ?: exampleZh
    val displayMnemonic: String get() = personal?.mnemonic ?: mnemonic
    val personalNote: String get() = personal?.note.orEmpty()
}

/** 语境例句：某义项下的一条例句。 */
data class SenseExample(
    val id: String,
    val text: String,
    val translation: String,
    val source: String,
    val position: Int
)

/** 语境义项：一个词的一个稳定义项及其例句、标签。 */
data class Sense(
    val id: String,
    val pos: String,
    val definition: String,
    val source: String,
    val position: Int,
    val examples: List<SenseExample> = emptyList(),
    val tags: List<String> = emptyList()
)

data class BankInfo(
    val id: Long,
    val code: String,
    val name: String,
    val builtin: Boolean,
    val total: Int,
    val learned: Int,
    val due: Int,
    val coreTotal: Int = 0,
    val coreLearned: Int = 0,
    /** WS5/B：banks.version（包管理页「可更新」判定用；默认 1 兼容旧构造）。 */
    val version: Int = 1
)

/** 刷词流中的一张卡：新词卡 or 复习卡 */
data class SessionCard(
    val uid: String,
    val word: Word,
    val review: Boolean,
    val dueAt: Long = 0L,
    /** 本次会话内因生词/模糊而重现的卡 */
    val repeat: Boolean = false
)

data class Stats(
    val total: Int = 0,
    val learned: Int = 0,
    val due: Int = 0,
    val today: Int = 0,
    val mastered: Int = 0
)

/** 主题：跟随系统 / 始终浅色 / 始终深色。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 调度算法：默认 SM-2，可切换 FSRS-5，随时回滚。 */
enum class AlgoMode { SM2, FSRS }

/** 1.27.1 回忆方向：正向=看英文忆中文释义；反向=看中文释义忆英文词；混合=逐卡交替。默认正向，行为与历史一致。 */
enum class RecallDirection {
    FORWARD, REVERSE, MIXED;

    companion object {
        fun fromName(name: String?): RecallDirection =
            values().firstOrNull { it.name == name } ?: FORWARD
    }
}

/** 强调色方案：默认鼠尾草绿，另三套低饱和色。只影响本机外观。 */
enum class AccentMode { SAGE, MIST, CLAY, PLUM }

data class Settings(
    val showPhonetic: Boolean = true,
    /** 卡片正面显示词性 */
    val showPos: Boolean = true,
    val showMeaning: Boolean = true,
    val showExample: Boolean = true,
    val showMnemonic: Boolean = true,
    /** 卡面是否用结构化语境义项列表渲染（关闭则回退扁平单义项/单例句） */
    val showSenses: Boolean = true,
    val hideMeaningFirst: Boolean = true,
    val autoInsertReview: Boolean = true,
    /** 重现强度档：按张数（默认，行为与历史逐字一致）或按分钟（FSRS learning 步长） */
    val repeatMode: RepeatMode = RepeatMode.COUNTS,
    /** 只进出 tier=1 的核心词 */
    val coreOnly: Boolean = false,
    /** 离线朗读速度：0.7 / 1.0 / 1.2 */
    val ttsRate: Float = 1.0f,
    /** 每日新词上限；0 表示不限 */
    val dailyNewLimit: Int = 0,
    /** 1.26.4 自适应总开关：关闭后不再计算/展示每日队列调整建议，队列完全由手动设置决定。 */
    val adaptiveSuggestionsEnabled: Boolean = true,
    /** 每日复习上限；0 表示不限 */
    val dailyReviewLimit: Int = 0,
    /** 队列里新词与复习的混合刻度，只改构成，不改算法算出的到期时间 */
    val newReviewMix: MixStep = StudyMix.DEFAULT,
    /** 每日保底目标：当天学过多少个不同单词算达标；0 表示关闭 */
    val dailyGoalWords: Int = DailyGoal.DEFAULT_WORDS,
    /** 每日有效时长目标（分钟）；0 表示关闭。只在口径含时长时参与判定 */
    val dailyGoalMinutes: Int = StudyTime.DEFAULT_MINUTES,
    /** 达标口径：词数（默认，与 1.12 行为逐字一致）/ 有效时长 / 两者都要 */
    val dailyGoalMode: GoalMode = GoalMode.WORDS,
    /** 一天的分界小时，统计、打卡与每日目标共用同一口径；0 即本地零点 */
    val dayBoundaryHour: Int = DailyGoal.DEFAULT_BOUNDARY_HOUR,
    /** 每月可补签次数；0 表示关闭补签 */
    val makeupQuota: Int = DailyGoal.DEFAULT_MAKEUP_QUOTA,
    /** 漏学补偿强度 0..4；0 不追加任务，4 等于每天再加一个完整目标 */
    val backlogIntensity: Int = Backlog.DEFAULT_INTENSITY,
    /** 严格模式：打卡要求保底与当天补偿都完成；默认关闭，补偿只单独显示 */
    val strictMakeup: Boolean = false,
    /** 个人挑战总开关；默认关闭，由用户主动开。达成记录单独列，不影响打卡/连续天数/每日目标 */
    val challengeEnabled: Boolean = false,
    /** 挑战窗口天数（业务日）；起始日只在本机、不进备份 */
    val challengeDays: Int = Challenge.DEFAULT_DAYS,
    /** 挑战目标：窗口内累计学习多少个不同单词 */
    val challengeTargetWords: Int = Challenge.DEFAULT_TARGET_WORDS,
    /** 本地提醒总开关与规则；总开关和规则开关都不写入应用备份。 */
    val reminders: ReminderPlan = ReminderPlan(),
    /** 只影响本机外观，不写入备份 */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 只影响本机外观，不写入备份 */
    val accentMode: AccentMode = AccentMode.SAGE,
    /** 调度算法；切换时重算排期，不重置进度 */
    val algoMode: AlgoMode = AlgoMode.SM2,
    /** 1.27.1 回忆方向；默认 FORWARD 与历史逐字一致 */
    val recallDirection: RecallDirection = RecallDirection.FORWARD,
    val spellShowLength: Boolean = true,
    val spellShowFirst: Boolean = false,
    val spellAutoAdvance: Boolean = true,
    val spellRequireRetry: Boolean = true,
    /** 拼写时改用应用内键盘（默认）：系统输入法的英文候选条会把答案提示出来 */
    val spellUseSystemKeyboard: Boolean = false,
    /** 进入拼写页自动朗读一次单词 */
    val spellAutoSpeak: Boolean = true,
    val statistics: StatisticsPreferences = StatisticsPreferences(),
    val showPersonalNote: Boolean = true,
    val cardDisplay: CardDisplayPreferences = CardDisplayPreferences(),
    val autoBackup: AutoBackupPreferences = AutoBackupPreferences(),
    val activityGoal: ActivityGoalPreferences = ActivityGoalPreferences()
) {
    fun backupSettingsJson(algorithm: String = algoMode.name): JSONObject = JSONObject()
        .put("showPhonetic", showPhonetic)
        .put("showPos", showPos)
        .put("showMeaning", showMeaning)
        .put("showExample", showExample)
        .put("showMnemonic", showMnemonic)
        .put("showSenses", showSenses)
        .put("showPersonalNote", showPersonalNote)
        .put("hideMeaningFirst", hideMeaningFirst)
        .put("autoInsertReview", autoInsertReview)
        .put("repeatMode", repeatMode.name)
        .put("coreOnly", coreOnly)
        .put("ttsRate", ttsRate.toDouble())
        .put("dailyNewLimit", dailyNewLimit)
        .put("adaptiveSuggestionsEnabled", adaptiveSuggestionsEnabled)
        .put("dailyReviewLimit", dailyReviewLimit)
        .put("newReviewMix", newReviewMix.name)
        .put("dailyGoalWords", dailyGoalWords)
        .put("dailyGoalMinutes", dailyGoalMinutes)
        .put("dailyGoalMode", dailyGoalMode.name)
        .put("dayBoundaryHour", dayBoundaryHour)
        .put("makeupQuota", makeupQuota)
        .put("backlogIntensity", backlogIntensity)
        .put("strictMakeup", strictMakeup)
        .put("challengeEnabled", challengeEnabled)
        .put("challengeDays", challengeDays)
        .put("challengeTargetWords", challengeTargetWords)
        .put("algoMode", algorithm)
        .put("recallDirection", recallDirection.name)
        .put("spellShowLength", spellShowLength)
        .put("spellShowFirst", spellShowFirst)
        .put("spellAutoAdvance", spellAutoAdvance)
        .put("spellRequireRetry", spellRequireRetry)
        .put("spellUseSystemKeyboard", spellUseSystemKeyboard)
        .put("spellAutoSpeak", spellAutoSpeak)
        .put("reminders", ReminderPreferences.backupJson(reminders))
        .put("statistics", statistics.toJson())
        .put("cardDisplay", cardDisplay.toJson())
        .put("autoBackup", autoBackup.toJson())
        .put("activityGoal", activityGoal.toJson())
}

data class DayCount(val dayStart: Long, val count: Int)

data class SearchHit(
    val word: Word,
    val bankName: String,
    val state: Int = 0,
    val intervalDays: Int = 0,
    val dueAt: Long = 0L,
    val lapses: Int = 0
)

data class LeechWord(
    val word: Word,
    val lapses: Int,
    val ease: Double,
    val intervalDays: Int,
    val dueAt: Long
)

/** 学习记录列表的一行：一条学习事件加它的词头、词库名与更正次数。 */
data class HistoryRow(
    val eventId: Long,
    val eventKey: String,
    val lexiconId: Long,
    /** 词库被删后历史事件保留 -1 */
    val bankId: Long,
    val bankName: String,
    val headword: String,
    val meaning: String,
    val kind: ReviewHistory.Kind,
    val grade: Int,
    val at: Long,
    val revoked: Boolean,
    val corrections: Int,
    /** 更正痕迹原文（JSON 数组），由记录详情页解析展示 */
    val audit: String,
    val useFsrs: Boolean
)

data class WordLog(val grade: Int, val at: Long)

data class WordDetail(
    val word: Word,
    val state: Int = 0,
    val intervalDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val ease: Double = 2.5,
    val dueAt: Long = 0L,
    val lastReviewAt: Long = 0L,
    val lastGrade: Int = -1,
    val banks: List<Pair<Long, String>> = emptyList(),
    val logs: List<WordLog> = emptyList(),
    /** 所在卡片夹 id；空集表示没放进任何夹 */
    val folderIds: Set<Long> = emptySet(),
    /** 每个义项的独立回忆统计（次数 + 最近一次时间），来自 sense_recall_events 非撤销行 */
    val senseRecalls: List<SenseRecallStat> = emptyList(),
    /** 手动标记的回忆事件明细（带 event_key 供删除），与评分自动记录区分 */
    val manualRecalls: List<SenseRecall> = emptyList(),
    /** 词级标签（1.28.1），按字母序 */
    val tags: List<String> = emptyList()
)

/** 某义项的独立回忆聚合：有效次数与最近一次时间。 */
data class SenseRecallStat(val senseId: String, val count: Int, val lastAt: Long)

data class CardFolder(
    val id: Long,
    val name: String,
    val isDefault: Boolean,
    val createdAt: Long,
    val count: Int
)

/** 一次标记前的进度快照，用于撤销时精确回滚。 */
data class ProgressSnapshot(
    val state: Int,
    val ease: Double,
    val intervalDays: Int,
    val reps: Int,
    val lapses: Int,
    val dueAt: Long,
    val lastReviewAt: Long,
    val lastGrade: Int,
    val fsrsState: Int = 0,
    val fsrsStability: Double = 0.0,
    val fsrsDifficulty: Double = 0.0,
    val fsrsIntervalDays: Int = 0,
    val fsrsLastReviewAt: Long = 0L,
    val sm2State: Int = 0,
    val sm2IntervalDays: Int = 0
)
