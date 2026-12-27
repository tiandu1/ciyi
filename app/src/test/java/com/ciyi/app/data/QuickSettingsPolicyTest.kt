package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** 1.30.0 设置页重设计：侧边栏常用设置纯策略（默认 6/上限 8/白名单/健壮解码/分组顺序/不进备份）。 */
class QuickSettingsPolicyTest {

    @Test fun defaultsAreSixShortItemsAndAllEligible() {
        assertEquals(listOf("theme", "hideMeaning", "coreOnly", "reminderMaster", "ttsRate", "goalWords"), QuickSettingsPolicy.DEFAULT_IDS)
        assertEquals(6, QuickSettingsPolicy.DEFAULT_IDS.size)
        assertEquals(QuickSettingsPolicy.DEFAULT_IDS, QuickSettingsPolicy.normalize(QuickSettingsPolicy.DEFAULT_IDS))
        assertEquals(8, QuickSettingsPolicy.MAX_ITEMS)
        val catalogIds = SettingsCatalog.ITEMS.map { it.id }.toSet()
        assertTrue(QuickSettingsPolicy.DEFAULT_IDS.all { it in catalogIds })
        assertTrue(QuickSettingsPolicy.ELIGIBLE_IDS.all { it in catalogIds })
        assertTrue(QuickSettingsPolicy.SWITCH_IDS.intersect(QuickSettingsPolicy.CHOICE_IDS).isEmpty())
        assertTrue(QuickSettingsPolicy.ELIGIBLE_IDS.containsAll(QuickSettingsPolicy.DEFAULT_IDS))
    }

    @Test fun eligibleWhitelistExcludesComplexAndEntryItems() {
        val excluded = listOf(
            "cardOrder", "activityGoal", "backlog", "autoBackupKeep", "reminderQuietStart", "reminderQuietEnd",
            "reminderSnooze", "reminderDueTime", "reminderDueDays", "reminderGoalTime", "reminderGoalDays",
            "reminderNewWordsTime", "reminderNewWordsDays", "reminderCustomTime", "reminderCustomDays", "statistics",
        )
        for (id in excluded) {
            assertFalse("复杂/入口项不应进侧边栏白名单：$id", QuickSettingsPolicy.isEligible(id))
        }
        for (id in listOf("theme", "accent", "hideMeaning", "coreOnly", "reminderMaster", "ttsRate", "goalWords", "algorithm", "cardDensity", "reminderSound")) {
            assertTrue("简短控件应在白名单：$id", QuickSettingsPolicy.isEligible(id))
        }
    }

    @Test fun normalizeEncodeDecodeHandleRobustInputs() {
        assertEquals(listOf("coreOnly", "theme"), QuickSettingsPolicy.normalize(listOf("coreOnly", "bogus", "theme", "coreOnly")))
        val nine = QuickSettingsPolicy.ELIGIBLE_IDS.take(9)
        assertEquals("超上限截断到 8", 8, QuickSettingsPolicy.normalize(nine).size)
        val encoded = QuickSettingsPolicy.encode(listOf("goalWords", "bogus", "theme", "goalWords"))
        assertEquals(listOf("goalWords", "theme"), QuickSettingsPolicy.decode(encoded))
        assertEquals("缺失回退默认", QuickSettingsPolicy.DEFAULT_IDS, QuickSettingsPolicy.decode(null))
        assertEquals("损坏 JSON 回退默认", QuickSettingsPolicy.DEFAULT_IDS, QuickSettingsPolicy.decode("{not json"))
        assertEquals("对象非数组回退默认", QuickSettingsPolicy.DEFAULT_IDS, QuickSettingsPolicy.decode("{\"ids\":[\"theme\"]}"))
        assertEquals("用户主动删空允许为空态", emptyList<String>(), QuickSettingsPolicy.decode("[]"))
        assertEquals("未知/非法 id 过滤后保留合法项", listOf("theme"), QuickSettingsPolicy.decode("[\"ghost\",\"theme\",\"statistics\"]"))
        assertEquals("重复 id 去重", listOf("ttsRate"), QuickSettingsPolicy.decode("[\"ttsRate\",\"ttsRate\"]"))
        val mixed = QuickSettingsPolicy.decode("[\"goalWords\",\"nope\",\"coreOnly\"]")
        assertEquals(listOf("goalWords", "coreOnly"), mixed)
    }

    @Test fun canAddRespectsEligibilityDuplicateAndCap() {
        val base = QuickSettingsPolicy.DEFAULT_IDS
        assertTrue(QuickSettingsPolicy.canAdd(base, "algorithm"))
        assertFalse("重复不可加", QuickSettingsPolicy.canAdd(base, "theme"))
        assertFalse("非白名单不可加", QuickSettingsPolicy.canAdd(base, "cardOrder"))
        val full = QuickSettingsPolicy.DEFAULT_IDS + listOf("algorithm", "accent")
        assertEquals(8, full.size)
        assertFalse("达上限不可加", QuickSettingsPolicy.canAdd(full, "cardDensity"))
        assertTrue(QuickSettingsPolicy.canAdd(full, "algorithm") == false)
    }

    @Test fun detailPageGroupOrderMatchesRedesignAndCatalogStays62() {
        assertEquals(
            listOf("appearance", "cards", "study", "algorithm", "goals", "challenge", "spelling", "reminders", "speech", "backup", "statistics"),
            SettingsCatalog.GROUPS.map { it.id },
        )
        assertEquals(11, SettingsCatalog.GROUPS.size)
        assertEquals(62, SettingsCatalog.ITEMS.size)
        // ITEMS 按分组顺序排列（与 GROUPS 顺序一致，搜索空查询仍按目录顺序返回）
        val flatGroups = SettingsCatalog.ITEMS.map { it.groupId }.distinct()
        assertEquals(SettingsCatalog.GROUPS.map { it.id }, flatGroups)
        val spellingAfterChallenge = SettingsCatalog.ITEMS.indexOfFirst { it.id == "spellLength" } >
            SettingsCatalog.ITEMS.indexOfFirst { it.id == "challengeWords" }
        assertTrue("拼写练习组排在个人挑战之后", spellingAfterChallenge)
    }

    @Test fun quickPrefsStayOutOfSettingsSnapshotAndBackup() {
        assertEquals("drawer_quick_settings", QuickSettingsPolicy.PREFS_KEY)
        for (rel in listOf(
            "app/src/main/java/com/ciyi/app/data/LocalSettingsSnapshot.kt",
            "app/src/main/java/com/ciyi/app/data/BackupCodec.kt",
            "app/src/main/java/com/ciyi/app/data/LocalSettingsStore.kt",
            "app/src/main/java/com/ciyi/app/data/Models.kt",
        )) {
            val text = file(rel)
            assertFalse("$rel 不得包含 drawer_quick_settings", text.contains("drawer_quick_settings"))
        }
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        assertTrue(vm.contains("QuickSettingsPolicy.decode(prefs.getString(QuickSettingsPolicy.PREFS_KEY, null))"))
    }

    private fun file(relative: String): String {
        val hit = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .map { it.resolve(relative) }
            .firstOrNull(Files::exists) ?: error("$relative not found")
        return Files.readString(hit)
    }
}
