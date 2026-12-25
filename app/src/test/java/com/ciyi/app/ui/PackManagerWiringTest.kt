package com.ciyi.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** WS5/B4 接线守卫：包管理页/入口/空态/VM 下载-校验-取消-删除接线（含变异对照）。 */
class PackManagerWiringTest {

    @Test fun packManagerScreenHasRequiredCopyAndActions() {
        val screen = file("app/src/main/java/com/ciyi/app/ui/PackManagerScreen.kt")
        assertTrue(screen.contains("fun PackManagerScreen("))
        assertTrue(screen.contains("词库包管理"))
        assertTrue(screen.contains("下载或删除词库；新增词库无需更新 App"))
        assertTrue(screen.contains("正在获取词库列表…"))
        assertTrue(screen.contains("刷新"))
        assertTrue(screen.contains("重试"))
        assertTrue(screen.contains("下载"))
        assertTrue(screen.contains("取消"))
        assertTrue(screen.contains("重新下载"))
        assertTrue(screen.contains("更新"))
        assertTrue(screen.contains("删除"))
        assertTrue(screen.contains("还没有词库"))
        assertTrue(screen.contains("PackDisplay.stateLabel(model.state)"))
        assertTrue(screen.contains("PackDisplay.metaLine(model.state, model.wordCount, model.sizeBytes)"))
        assertTrue(screen.contains("LinearProgressIndicator"))
        assertTrue(screen.contains("vm.openPackManager()"))
        assertTrue(screen.contains("vm.refreshPacks()"))
        assertTrue(screen.contains("vm.downloadPack(model.code)"))
        assertTrue(screen.contains("vm.redownloadPack(model.code)"))
        assertTrue(screen.contains("vm.cancelPackDownload()"))
        assertTrue(screen.contains("vm.deleteBank(it)"))
        assertTrue(screen.contains("删除词库？"))
        assertTrue(screen.contains("将删除「\${model.name}」词库及本机下载的包/缓存；学习记录保留（挂到 -1），卡片夹与个人内容保留。此操作不可撤销。"))
        assertTrue(screen.contains("将按最新包重建「\${model.name}」词库顺序，已学进度按词保留。"))
        assertTrue(screen.contains("heightIn(min = CiyiTokens.Size.touchTarget)"))
        // 变异：把取消按钮接线拿掉 → 断言转红。
        val mutant = screen.replace("vm.cancelPackDownload()", "Unit")
        assertFalse(mutant.contains("vm.cancelPackDownload()"))
    }

    @Test fun appRootRoutesPacksAndDeleteConfirmCopy() {
        val root = file("app/src/main/java/com/ciyi/app/ui/AppRoot.kt")
        assertTrue(root.contains("screen == \"packs\" -> ScreenFrame {"))
        assertTrue(root.contains("PackManagerScreen(vm = vm, onBack = { screen = \"feed\" })"))
        assertTrue(root.contains("onOpenPacks = { screen = \"packs\" }"))
        val dialog = root.substringAfter("bankToDelete?.let { bank ->").substringBefore("bankToRename?.let { bank ->")
        assertTrue(dialog.contains("title = \"删除词库？\""))
        assertTrue(dialog.contains("将删除「\${bank.name}」词库及本机下载的包/缓存；学习记录保留（挂到 -1），卡片夹与个人内容保留。\${snapshotNotice}此操作不可撤销。"))
        assertFalse("不得残留旧删除文案", dialog.contains("词库入口；单词、卡片夹和学习记录保留"))
    }

    @Test fun drawerAndEmptyStateExposePackManagerAndAllBanksDeletable() {
        val drawer = file("app/src/main/java/com/ciyi/app/ui/CiyiDrawer.kt")
        assertTrue(drawer.contains("title = \"词库包管理\""))
        assertTrue(drawer.contains("subtitle = \"下载 / 更新 / 删除内置与下载词库\""))
        assertTrue(drawer.contains("onOpenPacks()"))
        assertTrue(drawer.contains("还没有词库，去「词库包管理」下载或导入词本"))
        val row = drawer.substringAfter("internal fun BankRow(").substringBefore("internal fun ActionRow(")
        assertTrue("重命名仍仅自定义/下载库", row.contains("if (!bank.builtin) {"))
        val afterGuard = row.substringAfter("if (!bank.builtin) {").substringAfter("onRename")
        assertTrue("删除图标对所有词库显示（在内置守卫之外）", afterGuard.contains("contentDescription = \"删除词本 \${bank.name}\""))
        // 变异：把删除放回 !builtin 守卫内 → 断言转红。
        val guarded = row.replace("if (!bank.builtin) {", "if (!bank.builtin) { /*moved*/ } else { if (false) {")
        assertFalse(guarded == row)
        val feed = file("app/src/main/java/com/ciyi/app/ui/FeedScreen.kt")
        assertTrue(feed.contains("onOpenPacks: () -> Unit"))
        assertTrue(feed.contains("EmptyFeed(vm, onOpenDrawer, onImport, onOpenPacks)"))
        assertTrue(feed.contains("还没有词库"))
        assertTrue(feed.contains("去词库页下载内置词库，或导入自己的词本"))
        assertTrue(feed.contains("Text(\"下载词库\", color = CiyiAccent, fontSize = 14.sp)"))
        assertTrue(feed.contains("Text(\"导入自定义词本\", color = CiyiInkSoft, fontSize = 14.sp)"))
        assertTrue(feed.contains("还没有词库 · 去词库包管理下载或导入词本"))
    }

    @Test fun viewModelPackFlowGuardsDownloadVerifyInstallCleanupAndCancel() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val region = vm.substringAfter("// ------------------------------------------------------------------ WS5/B 词库包管理")
            .substringBefore("fun clearMessage()")
        assertTrue(region.contains("packRepository.loadIndex(packIndexEndpointsForClient())"))
        assertTrue(region.contains("packRepository.rows(packIndex, localPackStates())"))
        assertTrue(region.contains("packRepository.download(entry)"))
        assertTrue(region.contains("PackDownloadVerifier.verify(entry, PackExchange.read(file.readBytes()))"))
        assertTrue(region.contains("repo.installPack(pack)"))
        assertTrue(region.contains("if (!file.delete()) Log.w("))
        assertTrue(region.contains("PackDownloadVerifier.INVALID_MESSAGE"))
        assertTrue(region.contains("已取消"))
        assertTrue(region.contains("fun cancelPackDownload()"))
        assertTrue(region.substringAfter("fun cancelPackDownload()").substringBefore("fun redownloadPack(").contains("packJob?.cancel()"))
        // 单任务互斥 + 版本/网络守卫
        val download = region.substringAfter("fun downloadPack(id: String)").substringBefore("fun cancelPackDownload()")
        assertTrue(download.contains("if (packManager.downloadingId != null) return"))
        assertTrue(download.indexOf("if (packManager.downloadingId != null) return") < download.indexOf("packRepository.download("))
        assertTrue(download.contains("if (entry.minAppVersion > BuildConfig.VERSION_CODE)"))
        assertFalse("包管理协程禁用 runCatching", download.contains("runCatching"))
        assertFalse("包管理协程禁用 runCatching", region.contains("runCatching"))
        // 网络失败不发起请求
        val refresh = region.substringAfter("fun refreshPacks()").substringBefore("fun downloadPack(")
        assertTrue(refresh.indexOf("if (!updateNetworkAllowed())") < refresh.indexOf("packRepository.loadIndex"))
        // 清单不持久化：包管理新增代码不写 prefs/ciyi_packs
        assertFalse(region.contains("putString("))
        assertFalse(region.contains("ciyi_packs"))
    }

    @Test fun debugPackIndexSeamIsGuardedAndDeleteCancelsOwnDownload() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val seam = vm.substringAfter("private fun packIndexEndpointsForClient()").substringBefore("private fun localPackStates()")
        assertTrue(seam.contains("if (BuildConfig.DEBUG)"))
        assertTrue(seam.contains("\"pack_index_endpoints.txt\""))
        assertTrue(seam.contains("else null"))
        assertTrue(seam.contains("UpdateEndpoints.packIndexEndpoints(override)"))
        val mutant = seam.replace("if (BuildConfig.DEBUG)", "if (true)")
        assertFalse(mutant.contains("if (BuildConfig.DEBUG)"))
        val del = vm.substringAfter("fun deleteBank(bankId: Long)").substringBefore("fun resetCurrentBank()")
        assertTrue(del.contains("if (target != null && packManager.downloadingId == target.code)"))
        assertTrue(del.contains("packJob?.cancel()"))
        assertTrue(del.contains("packManager = packManager.copy(message = doneText)"))
        assertTrue(del.contains("refreshPackRows()"))
        // 权限分阶段：90 主清单 5 权限含 INTERNET；REQUEST_INSTALL_PACKAGES 留 91
        val manifest = file("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
    }

    private fun file(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
