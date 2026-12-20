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
    }

    @Test fun crowdedBudgetsAndShortViewportStillReserveTheBannerSlot() {
        val source = feed
        val budgets = Regex("""\(maxHeight - headerHeight - bottomBarHeight - bannerInset\) <""").findAll(source).count()
        assertEquals("正/背与横竖屏拥挤态预算都要扣除横幅占位", 2, budgets)
        assertTrue(
            source.contains("top = headerHeight + bannerInset + if (shortViewport || crowdedFace) 0.dp else CiyiTokens.Spacing.lg")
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
            "top = headerHeight + bannerInset + if (shortViewport || crowdedFace) 0.dp else CiyiTokens.Spacing.lg",
            "top = headerHeight + if (shortViewport || crowdedFace) 0.dp else CiyiTokens.Spacing.lg"
        )
        assertFalse(crowdedDropsInset.contains("top = headerHeight + bannerInset + if (shortViewport || crowdedFace) 0.dp"))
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
            source.contains("val bannerInset = AdaptiveBannerLayout.slotHeight(animatedBannerHeight.value, bannerActive).dp") &&
            wordPageCall(source).contains("bannerInset = bannerInset,") &&
            wordPageSignature(source).contains("bannerInset: Dp,") &&
            source.contains(
                "top = headerHeight + bannerInset + if (shortViewport || crowdedFace) 0.dp else CiyiTokens.Spacing.lg"
            )

    private fun slotIsClipped(source: String): Boolean =
        source.contains("val animatedBannerHeight by animateDpAsState(") &&
            source.contains(".height(animatedBannerHeight)") &&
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
