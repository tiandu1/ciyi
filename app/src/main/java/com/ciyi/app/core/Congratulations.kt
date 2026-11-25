package com.ciyi.app.core

/**
 * 挑战达成的一次性恭喜：只在「已达成」且这一份挑战还没恭喜过时给出。
 *
 * 边界按用户定的克制口径：不通知、不音效、不重复弹、不催续期。身份用
 * 「起始日/天数/目标词数」三元组——换了窗口或目标算一份新挑战，值得再恭喜一次；
 * 同一份挑战达成后只说一次，之后无论怎么打开都不再打扰。
 */
object Congratulations {

    /** 恭喜的身份；未开启挑战（或设置无效）时为 null。 */
    fun identity(progress: Challenge.Progress): String? =
        if (progress.inactive) null else "${progress.startDay}/${progress.days}/${progress.targetWords}"

    /**
     * 该不该弹：返回需要记住的身份，null 表示不弹。未达成不弹；
     * 与上次已恭喜的身份相同不弹（同一份挑战只说一次）。
     * 过期不需要单独判：`expired` 定义就是「未达成且已过窗口」，达成时不可能为真。
     */
    fun shouldShow(identity: String?, met: Boolean, acknowledged: String?): String? =
        if (identity != null && met && identity != acknowledged) identity else null
}
