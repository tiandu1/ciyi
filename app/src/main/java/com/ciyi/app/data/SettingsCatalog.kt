package com.ciyi.app.data

import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.SearchText
import java.util.Locale

data class SettingsGroup(val id: String, val title: String, val summary: String)

data class SettingsItem(
    val id: String,
    val groupId: String,
    val title: String,
    val summary: String,
    val keywords: String = "",
    val reset: (Settings) -> Settings
)

data class SettingsGroupMatch(val group: SettingsGroup, val items: List<SettingsItem>)

object SettingsCatalog {
    val GROUPS = listOf(
        SettingsGroup("appearance", "外观", "主题、强调色与视觉偏好"),
        SettingsGroup("cards", "卡片字段", "控制卡片正面与背面显示的内容"),
        SettingsGroup("study", "学习队列", "重现方式、核心词与每日队列上限"),
        SettingsGroup("algorithm", "调度算法", "选择复习排期算法，不重置学习进度"),
        SettingsGroup("spelling", "拼写练习", "提示、输入方式与朗读偏好"),
        SettingsGroup("goals", "每日目标", "打卡口径、时长、分界与漏学补偿"),
        SettingsGroup("challenge", "个人挑战", "独立目标，不影响每日打卡"),
        SettingsGroup("reminders", "本地提醒", "默认关闭 · 不联网 · 条件满足才发送"),
        SettingsGroup("speech", "发音", "系统离线朗读速度"),
        SettingsGroup("backup", "备份与换机", "完整导出、系统换机与操作前快照"),
        SettingsGroup("statistics", "统计显示", "模块显隐、顺序与统计口径")
    )

    val ITEMS = listOf(
        SettingsItem("theme", "appearance", "界面主题", "跟随系统、浅色或深色", "theme dark light system 深色 浅色") {
            it.copy(themeMode = Settings().themeMode)
        },
        SettingsItem("accent", "appearance", "主题色", "低饱和强调色", "accent color 鼠尾草 雾蓝 陶土 灰李") {
            it.copy(accentMode = Settings().accentMode)
        },
        SettingsItem("phonetic", "cards", "音标", "卡片正面显示音标", "phonetic IPA 音标") {
            it.copy(showPhonetic = Settings().showPhonetic)
        },
        SettingsItem("partOfSpeech", "cards", "词性", "显示 v. / n. / adj. 等", "pos part of speech 词性") {
            it.copy(showPos = Settings().showPos)
        },
        SettingsItem("meaning", "cards", "中文释义", "显示中文释义", "meaning definition 释义 中文") {
            it.copy(showMeaning = Settings().showMeaning)
        },
        SettingsItem("example", "cards", "例句", "显示例句", "example sentence 例句") {
            it.copy(showExample = Settings().showExample)
        },
        SettingsItem("mnemonic", "cards", "助记", "显示助记内容", "mnemonic 助记") {
            it.copy(showMnemonic = Settings().showMnemonic)
        },
        SettingsItem("senses", "cards", "语境义项", "卡片背面按结构化义项分条显示释义与例句；关闭则回退单条显示", "senses context 语境 义项 分条") {
            it.copy(showSenses = Settings().showSenses)
        },
        SettingsItem("personalNote", "cards", "个人笔记", "卡片背面显示，不受释义开关影响", "note personal 笔记") {
            it.copy(showPersonalNote = Settings().showPersonalNote)
        },
        SettingsItem("cardOrder", "cards", "字段顺序", "分别调整正面与背面内容的先后顺序", "card order field 卡片 字段 顺序 排序") {
            it.copy(cardDisplay = it.cardDisplay.copy(order = Settings().cardDisplay.order))
        },
        SettingsItem("cardDensity", "cards", "内容密度", "只调整内容间距，不缩小字号", "card density compact roomy 卡片 密度 紧凑 宽松 间距") {
            it.copy(cardDisplay = it.cardDisplay.copy(density = Settings().cardDisplay.density))
        },
        SettingsItem("cardAutoSpeak", "cards", "进入卡片自动朗读", "每张卡在当前页停留时读一遍，不联网", "card speak tts 卡片 自动 朗读 发音") {
            it.copy(cardDisplay = it.cardDisplay.copy(autoSpeak = Settings().cardDisplay.autoSpeak))
        },
        SettingsItem("hideMeaning", "study", "进入时隐藏释义", "先主动回忆，再查看释义", "hide meaning recall 隐藏 回忆") {
            it.copy(hideMeaningFirst = Settings().hideMeaningFirst)
        },
        SettingsItem("autoInsertReview", "study", "复习卡自动穿插", "在队列中自动插入到期复习卡", "review insert 复习 穿插") {
            it.copy(autoInsertReview = Settings().autoInsertReview)
        },
        SettingsItem("repeatMode", "study", "重现强度", "判坏后按张数或按分钟重现", "repeat counts minutes 重现 张数 分钟") {
            it.copy(repeatMode = Settings().repeatMode)
        },
        SettingsItem("coreOnly", "study", "只学核心词", "新词与复习只取高频核心词", "core vocabulary 核心词") {
            it.copy(coreOnly = Settings().coreOnly)
        },
        SettingsItem("newReviewMix", "study", "新词与复习配比", "只改变队列比例，不改复习时间", "mix ratio new review 配比 新词 复习") {
            it.copy(newReviewMix = Settings().newReviewMix)
        },
        SettingsItem("dailyNewLimit", "study", "每日新词上限", "达到上限后当天不再出现新词", "daily new limit 新词 上限") {
            it.copy(dailyNewLimit = Settings().dailyNewLimit)
        },
        SettingsItem("dailyReviewLimit", "study", "每日复习上限", "只限制到期复习卡", "daily review limit 复习 上限") {
            it.copy(dailyReviewLimit = Settings().dailyReviewLimit)
        },
        SettingsItem("adaptiveSuggestions", "study", "自适应建议", "根据近期表现给出每日队列调整建议，采纳才生效", "adaptive suggestion 自适应 建议 队列") {
            it.copy(adaptiveSuggestionsEnabled = Settings().adaptiveSuggestionsEnabled)
        },
        SettingsItem("recallDirection", "study", "回忆方向", "正向看词忆义、反向看义忆词、混合逐卡交替", "recall direction 回忆 方向 反向 中英 双向") {
            it.copy(recallDirection = Settings().recallDirection)
        },
        SettingsItem("algorithm", "algorithm", "调度算法", "SM-2 或 FSRS，切换不重置进度", "algorithm sm2 fsrs 算法 排期") {
            it.copy(algoMode = Settings().algoMode)
        },
        SettingsItem("spellLength", "spelling", "显示单词长度", "用空格提示待拼字母数量", "spell length 长度") {
            it.copy(spellShowLength = Settings().spellShowLength)
        },
        SettingsItem("spellFirst", "spelling", "提示首字母", "显示第一个字母", "spell first letter 首字母") {
            it.copy(spellShowFirst = Settings().spellShowFirst)
        },
        SettingsItem("spellSpeak", "spelling", "进入拼写自动朗读", "每个新词读一遍，不联网", "spell speak tts 朗读 发音") {
            it.copy(spellAutoSpeak = Settings().spellAutoSpeak)
        },
        SettingsItem("spellAdvance", "spelling", "拼对后自动下一词", "拼写正确后自动进入下一个词", "spell advance next 自动 下一词") {
            it.copy(spellAutoAdvance = Settings().spellAutoAdvance)
        },
        SettingsItem("spellRetry", "spelling", "拼错后需重新拼对", "拼错时保留当前词直到拼对", "spell retry 重试 拼错") {
            it.copy(spellRequireRetry = Settings().spellRequireRetry)
        },
        SettingsItem("spellSystemKeyboard", "spelling", "使用系统输入法", "默认使用不提示答案的应用内键盘", "spell keyboard ime 输入法 键盘") {
            it.copy(spellUseSystemKeyboard = Settings().spellUseSystemKeyboard)
        },
        SettingsItem("goalMode", "goals", "达标口径", "打卡看词数、有效时长，或两者都要", "daily goal mode words minutes 打卡 词数 时长") {
            it.copy(dailyGoalMode = Settings().dailyGoalMode)
        },
        SettingsItem("goalWords", "goals", "今日达标词数", "当天学过的不同单词数", "daily goal words target 每日目标 词数") {
            it.copy(dailyGoalWords = Settings().dailyGoalWords)
        },
        SettingsItem("activityGoal", "goals", "活动目标权重", "按新词、复习与专项活动加权，拼写需单独开启", "activity goal weight 活动 权重 新词 复习 专项 拼写 每日目标") {
            it.copy(activityGoal = Settings().activityGoal)
        },
        SettingsItem("goalMinutes", "goals", "今日达标时长", "前台刷卡的有效时长，拼写不计入", "daily goal minutes time 每日目标 时长 分钟") {
            it.copy(dailyGoalMinutes = Settings().dailyGoalMinutes)
        },
        SettingsItem("dayBoundary", "goals", "一天从几点算起", "统计与打卡共用的学习日分界", "day boundary midnight 分界 凌晨 零点") {
            it.copy(dayBoundaryHour = Settings().dayBoundaryHour)
        },
        SettingsItem("makeupQuota", "goals", "每月补签次数", "只补打卡展示，不伪造学习记录", "makeup quota 补签") {
            it.copy(makeupQuota = Settings().makeupQuota)
        },
        SettingsItem("backlog", "goals", "漏学补偿", "调整补偿强度，并可选择是否计入打卡", "backlog compensation strict makeup intensity 补偿 漏学 打卡") {
            it.copy(backlogIntensity = Settings().backlogIntensity, strictMakeup = Settings().strictMakeup)
        },
        SettingsItem("challengeEnabled", "challenge", "开启挑战", "独立目标，不弹窗、不通知", "challenge enable 挑战") {
            it.copy(challengeEnabled = Settings().challengeEnabled)
        },
        SettingsItem("challengeDays", "challenge", "挑战天数", "从开启那天起的窗口", "challenge days 挑战 天数") {
            it.copy(challengeDays = Settings().challengeDays)
        },
        SettingsItem("challengeWords", "challenge", "挑战累计词数", "窗口内学过的不同单词数", "challenge words target 挑战 词数") {
            it.copy(challengeTargetWords = Settings().challengeTargetWords)
        },
        SettingsItem("reminderMaster", "reminders", "主动提醒", "完全离线 · 条件不满足时不发送 · 关闭后静默", "reminder master notification offline local 主动提醒 通知 离线 联网") {
            it.copy(reminders = it.reminders.copy(enabled = Settings().reminders.enabled))
        },
        SettingsItem("reminderDue", "reminders", "到期复习提醒", "有到期卡时才发送本地通知", "reminder due review 到期复习 复习提醒") {
            val current = it.reminders.ruleFor(ReminderKind.DUE)
            val default = Settings().reminders.ruleFor(ReminderKind.DUE)
            it.copy(reminders = it.reminders.withRule(current.copy(enabled = default.enabled)))
        },
        SettingsItem("reminderDueTime", "reminders", "到期复习时间", "规则开启后按所选时间检查", "reminder due time schedule 到期复习 时间 闹钟") {
            val current = it.reminders.ruleFor(ReminderKind.DUE)
            val default = Settings().reminders.ruleFor(ReminderKind.DUE)
            it.copy(reminders = it.reminders.withRule(current.copy(minuteOfDay = default.minuteOfDay)))
        },
        SettingsItem("reminderDueDays", "reminders", "到期复习星期", "只在所选星期检查到期卡", "reminder due days weekdays 到期复习 星期 周几") {
            val current = it.reminders.ruleFor(ReminderKind.DUE)
            val default = Settings().reminders.ruleFor(ReminderKind.DUE)
            it.copy(reminders = it.reminders.withRule(current.copy(days = default.days)))
        },
        SettingsItem("reminderGoal", "reminders", "每日目标提醒", "当天目标未完成时才发送本地通知", "reminder daily goal target 每日目标 目标提醒") {
            val current = it.reminders.ruleFor(ReminderKind.DAILY_GOAL)
            val default = Settings().reminders.ruleFor(ReminderKind.DAILY_GOAL)
            it.copy(reminders = it.reminders.withRule(current.copy(enabled = default.enabled)))
        },
        SettingsItem("reminderGoalTime", "reminders", "每日目标时间", "规则开启后按所选时间检查", "reminder goal time schedule 每日目标 时间 闹钟") {
            val current = it.reminders.ruleFor(ReminderKind.DAILY_GOAL)
            val default = Settings().reminders.ruleFor(ReminderKind.DAILY_GOAL)
            it.copy(reminders = it.reminders.withRule(current.copy(minuteOfDay = default.minuteOfDay)))
        },
        SettingsItem("reminderGoalDays", "reminders", "每日目标星期", "只在所选星期检查目标", "reminder goal days weekdays 每日目标 星期 周几") {
            val current = it.reminders.ruleFor(ReminderKind.DAILY_GOAL)
            val default = Settings().reminders.ruleFor(ReminderKind.DAILY_GOAL)
            it.copy(reminders = it.reminders.withRule(current.copy(days = default.days)))
        },
        SettingsItem("reminderNewWords", "reminders", "新词提醒", "还有新词可学时才发送本地通知", "reminder new words vocabulary 新词 生词 提醒") {
            val current = it.reminders.ruleFor(ReminderKind.NEW_WORDS)
            val default = Settings().reminders.ruleFor(ReminderKind.NEW_WORDS)
            it.copy(reminders = it.reminders.withRule(current.copy(enabled = default.enabled)))
        },
        SettingsItem("reminderNewWordsTime", "reminders", "新词提醒时间", "规则开启后按所选时间检查", "reminder new words time schedule 新词 时间 闹钟") {
            val current = it.reminders.ruleFor(ReminderKind.NEW_WORDS)
            val default = Settings().reminders.ruleFor(ReminderKind.NEW_WORDS)
            it.copy(reminders = it.reminders.withRule(current.copy(minuteOfDay = default.minuteOfDay)))
        },
        SettingsItem("reminderNewWordsDays", "reminders", "新词提醒星期", "只在所选星期检查新词", "reminder new words days weekdays 新词 星期 周几") {
            val current = it.reminders.ruleFor(ReminderKind.NEW_WORDS)
            val default = Settings().reminders.ruleFor(ReminderKind.NEW_WORDS)
            it.copy(reminders = it.reminders.withRule(current.copy(days = default.days)))
        },
        SettingsItem("reminderCustom", "reminders", "自定义提醒", "按所选时间发送本地通知", "reminder custom schedule 自定义 提醒") {
            val current = it.reminders.ruleFor(ReminderKind.CUSTOM)
            val default = Settings().reminders.ruleFor(ReminderKind.CUSTOM)
            it.copy(reminders = it.reminders.withRule(current.copy(enabled = default.enabled)))
        },
        SettingsItem("reminderCustomTime", "reminders", "自定义提醒时间", "规则开启后按所选时间发送", "reminder custom time schedule 自定义 时间 闹钟") {
            val current = it.reminders.ruleFor(ReminderKind.CUSTOM)
            val default = Settings().reminders.ruleFor(ReminderKind.CUSTOM)
            it.copy(reminders = it.reminders.withRule(current.copy(minuteOfDay = default.minuteOfDay)))
        },
        SettingsItem("reminderCustomDays", "reminders", "自定义提醒星期", "只在所选星期发送", "reminder custom days weekdays 自定义 星期 周几") {
            val current = it.reminders.ruleFor(ReminderKind.CUSTOM)
            val default = Settings().reminders.ruleFor(ReminderKind.CUSTOM)
            it.copy(reminders = it.reminders.withRule(current.copy(days = default.days)))
        },
        SettingsItem("reminderQuietStart", "reminders", "免打扰开始", "支持跨午夜 · 与结束时间相同则关闭", "reminder quiet hours start dnd 免打扰 安静 开始") {
            it.copy(reminders = it.reminders.copy(quietStartMinute = Settings().reminders.quietStartMinute))
        },
        SettingsItem("reminderQuietEnd", "reminders", "免打扰结束", "支持跨午夜 · 与开始时间相同则关闭", "reminder quiet hours end dnd 免打扰 安静 结束") {
            it.copy(reminders = it.reminders.copy(quietEndMinute = Settings().reminders.quietEndMinute))
        },
        SettingsItem("reminderDailyLimit", "reminders", "每日通知上限", "所有规则共用 · 每天最多发送 1–10 条", "reminder daily limit quota 每日 通知 上限 数量") {
            it.copy(reminders = it.reminders.copy(dailyLimit = Settings().reminders.dailyLimit))
        },
        SettingsItem("reminderSnooze", "reminders", "稍后提醒时长", "5–120 分钟 · 自动避开免打扰", "reminder snooze delay later 稍后提醒 延迟 时长") {
            it.copy(reminders = it.reminders.copy(snoozeMinutes = Settings().reminders.snoozeMinutes))
        },
        SettingsItem("reminderSound", "reminders", "提醒声音", "通知是否播放声音", "reminder sound 声音") {
            it.copy(reminders = it.reminders.copy(sound = Settings().reminders.sound))
        },
        SettingsItem("reminderVibrate", "reminders", "提醒震动", "通知是否震动", "reminder vibrate 震动") {
            it.copy(reminders = it.reminders.copy(vibrate = Settings().reminders.vibrate))
        },
        SettingsItem("reminderPop", "reminders", "提醒顶部横幅", "通知是否以横幅显示", "reminder heads up banner 顶部横幅") {
            it.copy(reminders = it.reminders.copy(pop = Settings().reminders.pop))
        },
        SettingsItem("ttsRate", "speech", "朗读速度", "系统离线语音支持 0.7× 到 1.2×", "tts speech rate speed 发音 语速") {
            it.copy(ttsRate = Settings().ttsRate)
        },
        SettingsItem("autoBackupEnabled", "backup", "操作前自动快照", "重置、删除与恢复前保存本机快照", "backup snapshot auto 自动 备份 快照 恢复") {
            it.copy(autoBackup = it.autoBackup.copy(enabled = Settings().autoBackup.enabled))
        },
        SettingsItem("autoBackupKeep", "backup", "快照保留份数", "每次写入后仅保留最近若干份", "backup keep retention 备份 快照 保留 份数") {
            it.copy(autoBackup = it.autoBackup.copy(keepCount = Settings().autoBackup.keepCount))
        },
        SettingsItem("statistics", "statistics", "统计布局与口径", "在统计页调整模块显隐、顺序、日历与覆盖率", "statistics layout today streak calendar coverage quality 统计 布局 连续 日历 覆盖 质量") {
            it.copy(statistics = Settings().statistics)
        }
    )

    fun search(raw: String): List<SettingsGroupMatch> {
        val tokens = SearchText.normalize(raw).lowercase(Locale.ROOT)
            .split(' ')
            .filter { it.isNotEmpty() }
        return GROUPS.mapNotNull { group ->
            val groupText = searchable(group.title, group.summary)
            val groupMatches = tokens.all { groupText.contains(it) }
            val items = ITEMS.filter { it.groupId == group.id }.filter { item ->
                groupMatches || tokens.all { searchable(item.title, item.summary, item.keywords).contains(it) }
            }
            if (items.isEmpty()) null else SettingsGroupMatch(group, items)
        }
    }

    fun resetItem(itemId: String, settings: Settings): Settings =
        ITEMS.firstOrNull { it.id == itemId }?.reset?.invoke(settings) ?: settings

    fun resetGroup(groupId: String, settings: Settings): Settings =
        ITEMS.filter { it.groupId == groupId }.fold(settings) { value, item -> item.reset(value) }

    fun isModified(item: SettingsItem, settings: Settings): Boolean = item.reset(settings) != settings

    private fun searchable(vararg parts: String): String =
        parts.joinToString(" ").lowercase(Locale.ROOT)
}
