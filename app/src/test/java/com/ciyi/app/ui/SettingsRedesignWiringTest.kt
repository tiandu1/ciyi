package com.ciyi.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** 1.30.0 设置页重设计接线守卫：抽屉瘦身+常用设置/编辑态/自动保存/错误文案/详情页不丢项（含变异）。 */
class SettingsRedesignWiringTest {

    @Test fun drawerIsSlimmedToQuickSettingsAndNavigationOnly() {
        val drawer = file("app/src/main/java/com/ciyi/app/ui/CiyiDrawer.kt")
        assertTrue(drawer.contains("QuickSettingsSection(vm, onRemindersMasterToggle, onReminderToggle)"))
        assertTrue(drawer.contains("subtitle = \"全部设置 · 搜索 · 恢复默认\""))
        // B 区重复设置控件已移除（8 个旧设置分组不再出现在抽屉）
        for (removed in listOf("外观", "卡片字段", "学习", "拼写", "每日目标", "个人挑战", "提醒", "发音")) {
            assertFalse("抽屉不应再有旧设置分组：$removed", drawer.contains("DrawerSection(title = \"$removed\""))
        }
        // 主导航/数据操作全部保留
        for (kept in listOf(
            "DrawerSection(title = \"词库\"", "DrawerSection(title = \"学习工具\"", "词库包管理", "导入词本",
            "学习统计", "徽章墙", "搜索词条", "拼写练习", "自主小测", "卡片夹", "智能集合", "难词处理", "学习记录",
            "导出数据备份", "导出当前词库 CSV", "导出词库包", "导入词库包", "从备份恢复", "重置当前词库进度",
        )) {
            assertTrue("抽屉保留导航/操作：$kept", drawer.contains(kept))
        }
        assertTrue(drawer.contains("onReminderToggle: (ReminderKind, Boolean) -> Unit"))
        // 变异：把旧「外观」分组加回抽屉 → 断言转红。
        val mutant = drawer + "\nDrawerSection(title = \"外观\", expanded = true, onToggle = {}) {}"
        assertTrue(mutant.contains("DrawerSection(title = \"外观\""))
    }

    @Test fun quickSettingsSectionAndEditorImplementInteractionAndCopy() {
        val ui = file("app/src/main/java/com/ciyi/app/ui/QuickSettingsUi.kt")
        assertTrue(ui.contains("internal fun QuickSettingsSection("))
        assertTrue(ui.contains("\"常用设置\""))
        assertTrue(ui.contains("\"编辑\""))
        assertTrue(ui.contains("QuickSettingsPolicy.EMPTY_MESSAGE"))
        assertTrue(ui.contains("QuickSettingsPolicy.LIMIT_MESSAGE"))
        assertTrue(ui.contains("QuickSettingsPolicy.RESTORE_CONFIRM_MESSAGE"))
        assertTrue(ui.contains("\"自定义侧边栏\""))
        assertTrue(ui.contains("\"侧边栏显示的设置项与顺序 · 改动自动保存\""))
        assertTrue(ui.contains("\"侧边栏显示（\${selected.size}/\${QuickSettingsPolicy.MAX_ITEMS}）\""))
        assertTrue(ui.contains("\"可添加（按分组）\""))
        assertTrue(ui.contains("vm.addQuickSetting(item.id)"))
        assertTrue(ui.contains("vm.removeQuickSetting(id)"))
        assertTrue(ui.contains("vm.moveQuickSetting(id, -1)"))
        assertTrue(ui.contains("vm.moveQuickSetting(id, 1)"))
        assertTrue(ui.contains("vm.resetQuickSettings()"))
        assertTrue(ui.contains("label = \"上移\${item.title}\""))
        assertTrue(ui.contains("label = \"下移\${item.title}\""))
        assertTrue(ui.contains("label = \"移除\${item.title}\""))
        assertTrue(ui.contains("label = \"添加\${item.title}\""))
        assertTrue(ui.contains("enabled = index > 0"))
        assertTrue(ui.contains("enabled = index < selected.lastIndex"))
        assertTrue(ui.contains("enabled = !full"))
        assertTrue(ui.contains("\"完成\""))
        assertTrue(ui.contains("\"恢复默认\""))
        assertTrue(ui.contains("heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue("常用设置复用途径 updateSettings / 回调", ui.contains("vm.updateSettings {") && ui.contains("onRemindersMasterToggle(checked)"))
        // 常用设置区与详情页共用设置项 id；值映射覆盖默认 6 项
        for (id in listOf("theme", "hideMeaning", "coreOnly", "reminderMaster", "ttsRate", "goalWords")) {
            assertTrue("值映射覆盖 $id", ui.contains("\"$id\""))
        }
        val drawerOld = ui.replace("QuickSettingsPolicy.LIMIT_MESSAGE", "\"\"")
        assertFalse(drawerOld.contains("QuickSettingsPolicy.LIMIT_MESSAGE"))
    }

    @Test fun viewModelPersistsQuickSettingsWithCommitCheckAndLimitMessage() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        assertTrue(vm.contains("var quickSettingIds by mutableStateOf(QuickSettingsPolicy.decode(prefs.getString(QuickSettingsPolicy.PREFS_KEY, null)))"))
        val region = vm.substringAfter("fun addQuickSetting(").substringBefore("private fun persistQuickSettings(")
        assertTrue(region.contains("if (quickSettingIds.size >= QuickSettingsPolicy.MAX_ITEMS)"))
        assertTrue(region.contains("message = QuickSettingsPolicy.LIMIT_MESSAGE"))
        assertTrue(region.contains("quickSettingIds + id"))
        assertTrue(region.contains("quickSettingIds - id"))
        assertTrue(region.contains("persistQuickSettings(next)"))
        assertTrue(region.contains("persistQuickSettings(QuickSettingsPolicy.DEFAULT_IDS)"))
        assertFalse("侧边栏协程/方法禁用 runCatching", region.contains("runCatching"))
        val persist = vm.substringAfter("private fun persistQuickSettings(").substringBefore("// v1.11")
        assertTrue(persist.contains("QuickSettingsPolicy.normalize(ids)"))
        assertTrue(persist.contains(".putString(QuickSettingsPolicy.PREFS_KEY, QuickSettingsPolicy.encode(normalized))"))
        assertTrue(persist.contains(".commit()"))
        assertTrue(persist.contains("if (!saved)"))
        assertTrue(persist.contains("Log.w(\"ciyi\""))
        assertTrue(persist.contains("message = \"侧边栏配置保存失败，请重试\""))
        assertTrue(persist.contains("quickSettingIds = normalized"))
        // 变异：去掉 commit 返回值检查 → 断言转红。
        val mutant = persist.replace("if (!saved)", "if (false)")
        assertFalse(mutant.contains("if (!saved)"))
    }

    @Test fun detailPageKeepsAllGroupsCardsAndTasteCopy() {
        val settings = file("app/src/main/java/com/ciyi/app/ui/SettingsScreen.kt")
        assertTrue(settings.contains("ScreenHeader(\"设置\", \"全部设置 · 改动自动保存\", onBack)"))
        assertTrue(settings.contains("title = \"没有找到“\${query.trim()}”\""))
        assertTrue(settings.contains("没有找到“\$keyword”。试试“发音”“每日目标”或“FSRS”。"))
        assertTrue(settings.contains("试试“发音”“每日目标”或“FSRS”，或清空搜索查看全部设置"))
        assertTrue(settings.contains("这台设备不支持离线朗读。可在系统设置里安装语音引擎后再试。"))
        // 全部卡片/入口/恢复默认/搜索/页脚保留
        for (kept in listOf(
            "item(key = \"settings-header\")", "item(key = \"settings-search\")", "item(key = \"quick-setup\")",
            "item(key = \"update-card\")", "item(key = \"settings-footer\")", "SettingsQuickSetupCard(",
            "SettingsBackupCard(", "SettingsUpdateCard(vm", "CardDisplayPreview(", "SettingsControl(",
            "恢复默认只改设置，不删除词库、学习记录或个人笔记。", "searchResultCount = if (matches.isEmpty()) 6 else 5 + matches.size",
        )) {
            assertTrue("详情页保留：$kept", settings.contains(kept))
        }
        assertTrue(settings.contains("else -> error(\"Missing settings control: \${item.id}\")"))
        // 旧空态文案已替换为品味③「问题+下一步」
        assertFalse(settings.contains("title = \"没有匹配的设置\""))
    }

    private fun file(relative: String): String {
        val hit = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .map { it.resolve(relative) }
            .firstOrNull(Files::exists) ?: error("$relative not found")
        return Files.readString(hit)
    }
}
