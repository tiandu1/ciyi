package com.ciyi.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class AdaptiveSuggestionBannerWiringTest {
    @Test fun bannerHeightIsMeasuredAndFedIntoWordPageTopInset() {
        val source = feed
        assertTrue(bannerInsetIsWired(source))
        val droppedTopInset = source.replaceFirst("top = headerHeight + bannerInset + if", "top = headerHeight + if")
        assertFalse(bannerInsetIsWired(droppedTopInset))
        val droppedParam = source.replaceFirst("bannerInset = bannerInset,", "bannerInset = 0.dp,")
        assertFalse(bannerInsetIsWired(droppedParam))
        assertTrue(source.contains("var bannerContentHeight by remember { mutableStateOf(0.dp) }"))
        assertTrue(source.contains(".onSizeChanged { bannerContentHeight = with(density) { it.height.toDp() } }"))
        assertTrue(wordPageSignature(source).contains("bannerInset: Dp,"))
        assertTrue(wordPageSignature(source).contains("bannerActive: Boolean,"))
    }

    @Test fun shortViewportAndLandscapeUseCompactBannerWithCappedSlot() {
        val source = feed
        assertTrue(compactBannerIsWired(source))
        // 变异：去掉紧凑分支 → 断言转红。
        assertFalse(compactBannerIsWired(source.replaceFirst("compact = compactBanner,", "compact = false,")))
        // 变异：占位不传上限 → 断言转红。
        assertFalse(compactBannerIsWired(source.replaceFirst(", bannerMaxSlotDp", "")))
        // 变异：可见容器不再受上限裁切 → 断言转红。
        assertFalse(compactBannerIsWired(source.replaceFirst(".height(renderedBannerHeight)", ".height(animatedBannerHeight)")))
        // 变异：去掉横屏/矮视口判定 → 断言转红。
        assertFalse(compactBannerIsWired(source.replaceFirst("AdaptiveBannerLayout.shouldUseCompact(viewportWidthDp, viewportHeightDp)", "false")))
    }

    @Test fun gestureLegendYieldsToBannerShortViewportAndLandscape() {
        val source = feed
        assertTrue(legendGate(source))
        // 变异：让位条件漏掉横幅 / 矮视口 / 横屏任一 → 断言转红。
        assertFalse(legendGate(source.replaceFirst("!bannerActive && !shortViewport && !landscape", "!shortViewport && !landscape")))
        assertFalse(legendGate(source.replaceFirst("!bannerActive && !shortViewport && !landscape", "!bannerActive && !landscape")))
        assertFalse(legendGate(source.replaceFirst("!bannerActive && !shortViewport && !landscape", "!bannerActive && !shortViewport")))
    }

    @Test fun compactBannerReasonIsSingleLineEllipsisToAvoidClipping() {
        val source = feed
        assertTrue(compactReasonSingleLine(source))
        assertFalse(compactReasonSingleLine(source.replaceFirst("maxLines = 1,", "maxLines = 2,")))
        // 说明保持明确省略（ellipsis + 完整语义 contentDescription 仍带全文）。
        assertTrue(source.contains("contentDescription = \"每日队列自适应建议：\${suggestion.reason}\""))
    }

    @Test fun tightShortBackFaceScrollsContentAndGradesTogether() {
        val source = feed
        assertTrue(tightBackFaceWired(source))
        // 变异：去掉 tightFace 接线 → 断言转红。
        assertFalse(tightBackFaceWired(source.replaceFirst("tightFace = tightFace", "tightFace = false")))
        // 变异：横屏极矮分支失效（退回固定档位行）→ 断言转红。
        assertFalse(tightBackFaceWired(source.replaceFirst(
            "            if (tightFace) {\n                // F-86-1：极矮横屏分支",
            "            if (false) {\n                // F-86-1：极矮横屏分支"
        )))
        // 变异：极矮判定不再看真实预算（固定 false）→ 断言转红。
        assertFalse(tightBackFaceWired(source.replaceFirst(
            "val tightFace = AdaptiveBannerLayout.isTightFace(",
            "val tightFace = false && AdaptiveBannerLayout.isTightFace("
        )))
        // 变异：tightFace 不再压掉横屏底栏保底 → 断言转红。
        assertFalse(tightBackFaceWired(source.replaceFirst(
            "bottom = if (tightFace) bottomBarHeight else tightBaseBottom",
            "bottom = tightBaseBottom"
        )))
    }

    @Test fun ultraShortViewportUsesCompactBottomBarToFreeBackFaceSpace() {
        val source = feed
        assertTrue(compactBottomBarWired(source))
        assertFalse(compactBottomBarWired(source.replaceFirst("compact = compactBottomBar,", "compact = false,")))
        assertFalse(compactBottomBarWired(source.replaceFirst(
            "val compactBottomBar = AdaptiveBannerLayout.shouldCompactChrome(viewportHeightDp)",
            "val compactBottomBar = false"
        )))
    }

    @Test fun crowdedBudgetsAndShortViewportStillReserveTheBannerSlot() {
        val source = feed
        val budgets = Regex("""\(maxHeight - headerHeight - bottomBarHeight - bannerInset\) <""").findAll(source).count()
        assertEquals("正/背与横竖屏拥挤态预算都要扣除横幅占位", 2, budgets)
        assertTrue(
            source.contains("top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg")
        )
        val budgetBlind = source.replace(
            "(maxHeight - headerHeight - bottomBarHeight - bannerInset)",
            "(maxHeight - headerHeight - bottomBarHeight)"
        )
        assertEquals(
            "拥挤态预算丢掉横幅占位后量具要能发现",
            0,
            Regex("""\(maxHeight - headerHeight - bottomBarHeight - bannerInset\) <""").findAll(budgetBlind).count()
        )
        val crowdedDropsInset = source.replaceFirst(
            "top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg",
            "top = headerHeight + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg"
        )
        assertFalse(crowdedDropsInset.contains("top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp"))
    }

    @Test fun bannerIsClippedToTheSameAnimatedHeightUsedForReservation() {
        val source = feed
        assertTrue(slotIsClipped(source))
        val noClip = source.replaceFirst(".clipToBounds()", "")
        assertFalse(slotIsClipped(noClip))
        val noUnbounded = source.replaceFirst(
            ".wrapContentHeight(unbounded = true, align = Alignment.Top)",
            ".wrapContentHeight()"
        )
        assertFalse(noUnbounded.contains(".wrapContentHeight(unbounded = true, align = Alignment.Top)"))
        val exitReservationDropped = source.replaceFirst(
            "val bannerActive = suggestion != null || animatedBannerHeight > 0.dp",
            "val bannerActive = suggestion != null"
        )
        assertFalse(exitReservationDropped.contains("val bannerActive = suggestion != null || animatedBannerHeight > 0.dp"))
    }

    @Test fun bannerIsNoLongerAPureOverlayOnThePager() {
        val source = feed
        assertFalse(pureOverlayPattern(source))
        assertFalse(source.contains("padding(top = headerHeight + 8.dp)"))
        assertTrue(source.contains("padding(top = headerHeight + AdaptiveBannerLayout.TOP_GAP_DP.dp)"))
        assertTrue(source.contains("AdaptiveSuggestionBanner(\n                        suggestion = shownSuggestion,"))
        val reintroduced = source.replaceFirst(
            "AdaptiveSuggestionBanner(\n                        suggestion = shownSuggestion,",
            "AdaptiveSuggestionBanner(\n                        suggestion = shownSuggestion,\n                        modifier = Modifier.align(Alignment.TopCenter).padding(top = headerHeight + 8.dp),"
        )
        assertTrue(pureOverlayPattern(reintroduced))
        assertFalse(pureOverlayPattern(source))
    }

    @Test fun applyAndDismissSemanticsStayUnchanged() {
        val source = feed
        assertTrue(source.contains("onApply = vm::applyAdaptiveSuggestion"))
        assertTrue(source.contains("onDismiss = vm::dismissAdaptiveSuggestion"))
        assertTrue(source.contains("Text(\"自适应建议\""))
        assertTrue(source.contains("Text(\"采纳\""))
        assertTrue(source.contains("Text(\"忽略\""))
        val apply = viewModel
            .substringAfter("fun applyAdaptiveSuggestion()")
            .substringBefore("fun dismissAdaptiveSuggestion()")
        assertTrue(apply.contains("dailyNewLimit = s.proposedNewLimit ?: settings.dailyNewLimit"))
        assertTrue(apply.contains("dailyReviewLimit = s.proposedReviewLimit ?: settings.dailyReviewLimit"))
        assertTrue(apply.contains("adaptiveSuggestion = null"))
        assertTrue(apply.contains("adaptiveSuggestionDismissed = true"))
        assertTrue(apply.contains("message = \"已按建议调整每日队列\""))
        val dismiss = viewModel
            .substringAfter("fun dismissAdaptiveSuggestion()")
            .substringBefore("fun refreshBanks()")
        assertTrue(dismiss.contains("adaptiveSuggestion = null"))
        assertTrue(dismiss.contains("adaptiveSuggestionDismissed = true"))
        assertFalse(dismiss.contains("updateSettings"))
    }

    private fun bannerInsetIsWired(source: String): Boolean =
        source.contains("var bannerContentHeight by remember { mutableStateOf(0.dp) }") &&
            source.contains(".onSizeChanged { bannerContentHeight = with(density) { it.height.toDp() } }") &&
            source.contains("AdaptiveBannerLayout.slotHeight(") &&
            source.contains("animatedBannerHeight.value, bannerActive, bannerMaxSlotDp") &&
            source.contains("AdaptiveBannerLayout.maxSlotHeight(viewportHeightDp, headerHeight.value, bottomBarHeight.value)") &&
            wordPageCall(source).contains("bannerInset = bannerInset,") &&
            wordPageCall(source).contains("bannerActive = bannerActive,") &&
            wordPageSignature(source).contains("bannerInset: Dp,") &&
            wordPageSignature(source).contains("bannerActive: Boolean,") &&
            source.contains(
                "top = headerHeight + bannerInset + if (shortViewport || crowdedFace || bannerActive) 0.dp else CiyiTokens.Spacing.lg"
            )

    private fun compactBannerIsWired(source: String): Boolean =
        source.contains("AdaptiveBannerLayout.shouldUseCompact(viewportWidthDp, viewportHeightDp)") &&
            source.contains("val compactBanner = viewportHeightDp > 0f &&") &&
            source.contains("AdaptiveBannerLayout.maxSlotHeight(viewportHeightDp, headerHeight.value, bottomBarHeight.value)") &&
            source.contains("animatedBannerHeight.value, bannerActive, bannerMaxSlotDp") &&
            source.contains("val renderedBannerHeight = minOf(animatedBannerHeight, bannerMaxContent)") &&
            source.contains("compact = compactBanner,") &&
            source.contains(".height(renderedBannerHeight)") &&
            source.contains("if (compact) {") &&
            source.contains("maxLines = 1,")

    private fun legendGate(source: String): Boolean =
        source.contains("!bannerActive && !shortViewport && !landscape")

    private fun compactReasonSingleLine(source: String): Boolean {
        val compact = source.substringAfter("if (compact) {").substringBefore("Column(\n        modifier.fillMaxWidth()")
        return compact.contains("maxLines = 1,") &&
            compact.contains("overflow = TextOverflow.Ellipsis") &&
            !compact.contains("vertical = 6.dp")
    }

    private fun tightBackFaceWired(source: String): Boolean {
        val back = source.substringAfter("private fun BackFace(")
        val tightIfs = Regex("""if \(tightFace\) \{""").findAll(back).count()
        return source.contains("val tightFace = AdaptiveBannerLayout.isTightFace(") &&
            source.contains("maxHeight.value, tightTopInset.value, tightBaseBottom.value, actualNavBottom.value") &&
            source.contains("WindowInsets.navigationBars.getBottom(density).toDp()") &&
            source.contains("bottom = if (tightFace) bottomBarHeight else tightBaseBottom") &&
            source.contains("tightFace: Boolean = false") &&
            source.contains("tightFace = tightFace") &&
            tightIfs == 2 &&
            back.contains("Row(Modifier.fillMaxWidth())") &&
            back.contains("verticalArrangement = Arrangement.Top") &&
            back.contains("portraitContent()") &&
            back.contains("grades()")
    }

    private fun compactBottomBarWired(source: String): Boolean =
        source.contains("val compactBottomBar = AdaptiveBannerLayout.shouldCompactChrome(viewportHeightDp)") &&
            source.contains("compact = compactBottomBar,") &&
            source.contains("private fun BottomBar(\n    modifier: Modifier = Modifier,\n    message: String?,\n    compact: Boolean = false,") &&
            source.contains("padding(top = if (compact) 10.dp else 30.dp, bottom = if (compact) 6.dp else 18.dp)") &&
            source.contains("heightIn(min = if (compact) 16.dp else 18.dp)")

    private fun slotIsClipped(source: String): Boolean =
        source.contains("val animatedBannerHeight by animateDpAsState(") &&
            source.contains(".height(renderedBannerHeight)") &&
            source.contains(".clipToBounds()") &&
            source.contains(".wrapContentHeight(unbounded = true, align = Alignment.Top)") &&
            source.contains(".alpha(bannerAlpha)") &&
            source.contains("val bannerActive = suggestion != null || animatedBannerHeight > 0.dp")

    private fun pureOverlayPattern(source: String): Boolean =
        Regex("""AdaptiveSuggestionBanner\(\s*suggestion = \w+,\s*modifier = Modifier\.align\(Alignment\.TopCenter\)""")
            .containsMatchIn(source)

    private fun wordPageCall(source: String): String =
        source.substringAfter("WordPage(\n                card = card,")
            .substringBefore("            )\n        }\n\n        val goal = vm.dailyProgress")

    private fun wordPageSignature(source: String): String =
        Regex("""private fun WordPage\([\s\S]*?\) \{""").find(source)?.value ?: ""

    private val feed: String by lazy { source("src/main/java/com/ciyi/app/ui/FeedScreen.kt") }
    private val viewModel: String by lazy { source("src/main/java/com/ciyi/app/ui/MainViewModel.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
