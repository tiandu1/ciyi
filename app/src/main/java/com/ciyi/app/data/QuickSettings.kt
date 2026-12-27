package com.ciyi.app.data

import org.json.JSONArray

/**
 * 设置页重设计（1.30.0）：抽屉「常用设置」侧边栏配置的纯策略（本机 prefs `drawer_quick_settings`，不进备份/Settings 快照）。
 * - 默认 6 项：界面主题 / 进入时隐藏释义 / 只学核心词 / 主动提醒 / 朗读速度 / 今日达标词数；
 * - 上限 8 项；仅允许「简短控件白名单」（开关 + 短单选），复杂/多字段/入口类项只能在详情页；
 * - 允许用户删到 0（空态提示）；缺失/损坏的回退默认 6 项；未知/重复/超限被过滤/截断。
 */
object QuickSettingsPolicy {
    const val PREFS_KEY = "drawer_quick_settings"
    const val MAX_ITEMS = 8

    val DEFAULT_IDS: List<String> = listOf(
        "theme", "hideMeaning", "coreOnly", "reminderMaster", "ttsRate", "goalWords",
    )

    const val LIMIT_MESSAGE = "侧边栏最多放 8 项。请先移除一项，再添加新的。"
    const val EMPTY_MESSAGE = "侧边栏还没放设置项。点「编辑」添加常用项，或进「全部设置」。"
    const val RESTORE_CONFIRM_MESSAGE = "恢复默认侧边栏？将改回推荐的 6 项与顺序，不影响其它设置和学习数据。"

    /** 开关类白名单（简洁一眼可切；提醒规则开关走既有权限/主开关联动回调）。 */
    val SWITCH_IDS: Set<String> = setOf(
        "phonetic", "partOfSpeech", "meaning", "example", "mnemonic", "senses", "personalNote",
        "cardAutoSpeak", "hideMeaning", "autoInsertReview", "coreOnly", "adaptiveSuggestions",
        "spellLength", "spellFirst", "spellSpeak", "spellAdvance", "spellRetry", "spellSystemKeyboard",
        "challengeEnabled", "reminderMaster", "reminderDue", "reminderGoal", "reminderNewWords", "reminderCustom",
        "reminderSound", "reminderVibrate", "reminderPop", "autoBackupEnabled",
    )

    /** 短单选类白名单。显式排除：cardOrder / activityGoal / backlog / autoBackupKeep / reminderSnooze（滑块）/
     *  reminder Time·Days 子项 / reminderQuietStart·End（时间弹层）/ statistics（入口类）。 */
    val CHOICE_IDS: Set<String> = setOf(
        "theme", "accent", "repeatMode", "newReviewMix", "dailyNewLimit", "dailyReviewLimit", "recallDirection",
        "algorithm", "goalMode", "goalWords", "goalMinutes", "dayBoundary", "makeupQuota",
        "challengeDays", "challengeWords", "ttsRate", "cardDensity", "reminderDailyLimit",
    )

    private val eligibleSet: Set<String> = SWITCH_IDS + CHOICE_IDS

    /** 按 SettingsCatalog 顺序派生的可添加白名单（保证 id 必然存在）。 */
    val ELIGIBLE_IDS: List<String> = SettingsCatalog.ITEMS.map { it.id }.filter { it in eligibleSet }

    fun isEligible(id: String): Boolean = id in eligibleSet

    /** 过滤非法/未知/重复项并截断到上限；保持原顺序。 */
    fun normalize(ids: List<String>): List<String> {
        val out = ArrayList<String>(MAX_ITEMS)
        for (id in ids) {
            if (!isEligible(id) || id in out) continue
            out += id
            if (out.size >= MAX_ITEMS) break
        }
        return out
    }

    /** 持久化编码：JSON 数组（id 顺序即侧边栏顺序）。 */
    fun encode(ids: List<String>): String {
        val arr = JSONArray()
        normalize(ids).forEach { arr.put(it) }
        return arr.toString()
    }

    /**
     * 解码：缺失（null）或非法 JSON → 默认 6 项；合法数组（含 `[]`，用户主动删空）→ 过滤/截断后的结果。
     */
    fun decode(raw: String?): List<String> {
        if (raw == null) return DEFAULT_IDS
        return try {
            val arr = JSONArray(raw)
            val items = (0 until arr.length()).map { arr.optString(it, "") }
            normalize(items)
        } catch (e: Exception) {
            DEFAULT_IDS
        }
    }

    fun canAdd(ids: List<String>, id: String): Boolean =
        isEligible(id) && id !in ids && ids.size < MAX_ITEMS
}
