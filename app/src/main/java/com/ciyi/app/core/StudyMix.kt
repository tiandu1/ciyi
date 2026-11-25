package com.ciyi.app.core

/**
 * 新词与复习在队列里的混合配比。滑块从「只学新词」到「只复习」，默认停在推荐位。
 * 配比只决定各层取多少、按什么顺序出现，不修改算法算出的到期时间。
 */
enum class MixStep(
    val newShare: Int,
    val reviewShare: Int,
    val label: String,
    val recommended: Boolean = false,
) {
    NEW_ONLY(1, 0, "只学新词"),
    NEW_HEAVY(3, 1, "新词为主 3∶1"),
    BALANCED(1, 1, "均衡 1∶1"),
    REVIEW_RECOMMENDED(1, 2, "复习为主 1∶2", recommended = true),
    REVIEW_HEAVY(1, 3, "复习为主 1∶3"),
    REVIEW_ONLY(0, 1, "只复习"),
}

data class MixPlan(val newCount: Int, val reviewCount: Int) {
    val total: Int get() = newCount + reviewCount
}

enum class MixItem { NEW, REVIEW }

object StudyMix {

    val DEFAULT: MixStep = MixStep.REVIEW_RECOMMENDED

    /** 刻度在滑块上的顺序。 */
    val STEPS: List<MixStep> = MixStep.entries.toList()

    /** 旧版本或手改过的备份里可能出现未知刻度名，退回推荐位而不是崩溃。 */
    fun fromName(name: String?): MixStep = STEPS.firstOrNull { it.name == name } ?: DEFAULT

    fun plan(mix: MixStep, capacity: Int, newAvailable: Int, reviewAvailable: Int): MixPlan {
        val newCap = newAvailable.coerceAtLeast(0)
        val reviewCap = reviewAvailable.coerceAtLeast(0)
        if (capacity <= 0 || mix.newShare + mix.reviewShare <= 0) return MixPlan(0, 0)

        val quota = quota(capacity, mix)
        var newCount = quota.newQuota.coerceAtMost(newCap)
        var reviewCount = quota.reviewQuota.coerceAtMost(reviewCap)

        // 某一侧不够时把剩余容量给「离目标差得更多」的一侧，让实际构成尽量贴住用户选的刻度；
        // 但单侧刻度（只学新词／只复习）不交叉填补，那等于替用户改主意。
        val canCrossFill = mix.newShare > 0 && mix.reviewShare > 0
        var free = capacity - newCount - reviewCount
        while (free > 0 && canCrossFill && (newCount < newCap || reviewCount < reviewCap)) {
            val newDeficit = quota.newQuota - newCount
            val reviewDeficit = quota.reviewQuota - reviewCount
            val takeNew = newCount < newCap && (reviewCount >= reviewCap || newDeficit > reviewDeficit)
            if (takeNew) newCount++ else reviewCount++
            free--
        }
        return MixPlan(newCount, reviewCount)
    }

    /** 把容量按刻度份额切成整数两份，余数给份额大的一侧。 */
    private fun quota(capacity: Int, mix: MixStep): Pair2 {
        val total = mix.newShare + mix.reviewShare
        val newBase = capacity * mix.newShare / total
        val reviewBase = capacity * mix.reviewShare / total
        val remainder = capacity - newBase - reviewBase
        val newWinsRemainder = mix.newShare > mix.reviewShare
        return if (newWinsRemainder) Pair2(newBase + remainder, reviewBase) else Pair2(newBase, reviewBase + remainder)
    }

    private data class Pair2(val newQuota: Int, val reviewQuota: Int)

    /** 把复习均匀散布进新词之间，避免连续两张到期卡挤在新词段首或段尾。 */
    fun order(plan: MixPlan): List<MixItem> {
        val total = plan.total
        if (total <= 0) return emptyList()
        val out = ArrayList<MixItem>(total)
        var reviewsPlaced = 0
        for (index in 0 until total) {
            val reviewsUpToHere = (index + 1) * plan.reviewCount / total
            if (reviewsUpToHere > reviewsPlaced) {
                out += MixItem.REVIEW
                reviewsPlaced = reviewsUpToHere
            } else {
                out += MixItem.NEW
            }
        }
        return out
    }
}
