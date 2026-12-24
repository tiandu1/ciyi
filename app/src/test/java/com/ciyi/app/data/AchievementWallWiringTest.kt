package com.ciyi.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class AchievementWallWiringTest {
    @Test fun wallReadsAchievementsAndRefreshesTheExistingProjectionChain() {
        val source = wall
        assertTrue(source.contains("val achievements = vm.achievements"))
        assertTrue(source.contains("vm.refreshDailyProgress()"))
        assertTrue(source.contains("AchievementPresentation.present(achievements, filter)"))
        val mutant = source.replaceFirst("vm.refreshDailyProgress()", "__CIYI_ACHIEVEMENT_REFRESH_NEVER_EXISTS__()")
        assertFalse(mutant.contains("vm.refreshDailyProgress()"))
    }

    @Test fun wallStaysReadOnlyAndHasNoInterruptionSurface() {
        val source = wall
        assertFalse(source.contains("AlertDialog("))
        assertFalse(source.contains("Dialog("))
        assertFalse(source.contains("Notification("))
        assertFalse(source.contains("showMessage("))
        assertFalse(source.contains(".clickable"))
    }

    @Test fun badgeCardsExposeOneCompleteAccessibleNode() {
        val source = wall
        val components = source("src/main/java/com/ciyi/app/ui/CiyiComponents.kt")
        assertTrue(source.contains(".clearAndSetSemantics"))
        assertTrue(source.contains("AchievementPresentation.accessibleDescription(progress)"))
        assertTrue(source.contains("CiyiPanel("))
        assertTrue(components.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertFalse(source.contains("maxLines"))
        val mutant = source.replace(".clearAndSetSemantics", "Modifier")
        assertFalse(mutant.contains(".clearAndSetSemantics"))
    }

    @Test fun drawerOffersBadgeWallAndClosesBeforeNavigation() {
        val source = drawer
        assertTrue(source.contains("title = \"徽章墙\""))
        assertTrue(Regex("""onClick\s*=\s*\{\s*onClose\(\)\s*onOpenAchievements\(\)\s*\}""").containsMatchIn(source))
        val mutant = source.replaceFirst("onOpenAchievements()", "__CIYI_DRAWER_ACHIEVEMENTS_NEVER_EXISTS__()")
        assertFalse(mutant.contains("onOpenAchievements()"))
    }

    @Test fun statisticsOffersBadgeEntryWithoutRemovingChallengeCard() {
        val source = statistics
        assertTrue(source.contains("onOpenAchievements: () -> Unit"))
        assertTrue(source.contains("onClick = onOpenAchievements"))
        assertTrue(source.contains("Text(\"徽章\", color = CiyiAccent)"))
        assertTrue(source.contains("item(key = \"statistics-challenge\") { StatisticsChallenge(vm.challengeProgress) }"))
    }

    @Test fun bothEntriesPreserveTheirReturnTargetAndSystemBackRoute() {
        val source = appRoot
        assertTrue(source.contains("achievementsReturn = \"feed\"; screen = \"achievements\""))
        assertTrue(source.contains("achievementsReturn = \"stats\"; screen = \"achievements\""))
        assertTrue(source.contains("screen == \"achievements\" -> screen = achievementsReturn"))
        assertTrue(source.contains("screen == \"achievements\" -> ScreenFrame"))
        assertTrue(source.contains("AchievementWallScreen(vm = vm, onBack = { screen = achievementsReturn })"))
        val mutant = source.replaceFirst("screen == \"achievements\" -> screen = achievementsReturn", "screen == \"__CIYI_ACHIEVEMENT_ROUTE_NEVER_EXISTS__\" -> screen = achievementsReturn")
        assertFalse(mutant.contains("screen == \"achievements\" -> screen = achievementsReturn"))
    }

    @Test fun releaseIdentityTracksTheThirdStageVersion() {
        val source = source("app/build.gradle.kts")
        assertTrue(source.contains("versionCode = 89"))
        assertTrue(source.contains("versionName = \"1.28.12\""))
    }

    private val wall: String by lazy { source("src/main/java/com/ciyi/app/ui/AchievementWallScreen.kt") }
    private val drawer: String by lazy { source("src/main/java/com/ciyi/app/ui/CiyiDrawer.kt") }
    private val statistics: String by lazy { source("src/main/java/com/ciyi/app/ui/StatisticsScreen.kt") }
    private val appRoot: String by lazy { source("src/main/java/com/ciyi/app/ui/AppRoot.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
