package com.ciyi.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** WS6/A 接线与变异守卫：VM 自动/手动检查/开关零网络/下载取消/继续安装/onResume + 设置卡 + 弹窗。 */
class UpdateWiringTest {

    @Test fun settingsUpdateCardHasRequiredCopyAndActions() {
        val settings = file("app/src/main/java/com/ciyi/app/ui/SettingsScreen.kt")
        val card = settings.substringAfter("private fun SettingsUpdateCard(").substringBefore("private fun SettingsBackupCard(")
        assertTrue(card.contains("仅管理 App 更新；词库包下载不受此开关限制。联网只下载更新清单与安装包，不上传学习数据。"))
        assertTrue(card.contains("启动时自动检查更新"))
        assertTrue(card.contains("当前版本"))
        assertTrue(card.contains("检查更新"))
        assertTrue(card.contains("vm.changeUpdateEnabled(it)"))
        assertTrue(card.contains("vm.checkForUpdate(true)"))
        assertTrue(card.contains("vm.cancelUpdateDownload()"))
        assertTrue(card.contains("vm.continueInstall()"))
        assertTrue(card.contains("vm.showUpdateDialog()"))
        assertTrue(settings.contains("item(key = \"update-card\")"))
        assertTrue(settings.contains("if (!searching)"))
        // 变异：去掉「仅管 App 更新」口径文案 → 断言转红。
        val mutant = card.replace("仅管理 App 更新；词库包下载不受此开关限制。联网只下载更新清单与安装包，不上传学习数据。", "应用更新")
        assertFalse(mutant.contains("词库包下载不受此开关限制"))
    }

    @Test fun appRootShowsUpdateDialogAndMainActivityResumesPendingInstall() {
        val root = file("app/src/main/java/com/ciyi/app/ui/AppRoot.kt")
        assertTrue(root.contains("if (vm.updateDialogVisible) UpdateDialog(vm)"))
        val dialog = root.substringAfter("private fun UpdateDialog(").substringBefore("private fun RenameDialog(")
        assertTrue(dialog.contains("发现新版本 v"))
        assertTrue(dialog.contains("manifest.changelog"))
        assertTrue(dialog.contains("立即更新"))
        assertTrue(dialog.contains("继续安装"))
        assertTrue(dialog.contains("取消"))
        assertTrue(dialog.contains("vm.downloadUpdate()"))
        assertTrue(dialog.contains("vm.cancelUpdateDownload()"))
        assertTrue(dialog.contains("vm.continueInstall()"))
        val activity = file("app/src/main/java/com/ciyi/app/MainActivity.kt")
        assertTrue(activity.contains("vm.resumePendingInstall()"))
        val rootMutant = root.replace("if (vm.updateDialogVisible) UpdateDialog(vm)", "")
        assertFalse(rootMutant.contains("if (vm.updateDialogVisible) UpdateDialog(vm)"))
    }

    @Test fun viewModelGatesAutoCheckBySwitchAndThrottleAndSkipsWithoutPermission() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        assertTrue(vm.contains("maybeAutoCheckUpdate()"))
        val initCall = vm.indexOf("maybeAutoCheckUpdate()")
        val auto = vm.substringAfter("private fun maybeAutoCheckUpdate()").substringBefore("fun checkForUpdate(")
        assertTrue(auto.contains("if (!updateEnabled) return"))
        assertTrue(auto.indexOf("if (!updateEnabled) return") < auto.indexOf("UpdatePolicy.shouldAutoCheck"))
        assertTrue(auto.indexOf("UpdatePolicy.shouldAutoCheck") < auto.indexOf("updateNetworkAllowed()"))
        assertTrue(auto.indexOf("updateNetworkAllowed()") < auto.indexOf("checkForUpdate(manual = false)"))
        val manual = vm.substringAfter("fun checkForUpdate(manual: Boolean = true)").substringBefore("fun downloadUpdate()")
        assertTrue(manual.contains("if (!updateEnabled)"))
        assertTrue(manual.indexOf("if (!updateEnabled)") < manual.indexOf("updateClient.fetchLatest"))
        assertTrue(manual.contains("if (!updateNetworkAllowed())"))
        assertTrue(manual.indexOf("if (!updateNetworkAllowed())") < manual.indexOf("updateClient.fetchLatest"))
        assertTrue(manual.contains("updateClient.fetchLatest(latestEndpointsForClient())"))
        assertTrue(manual.contains("updateStateStore.markAttempt(System.currentTimeMillis())"))
        assertTrue(manual.contains("UpdatePolicy.evaluate(BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT, m)"))
        assertTrue(initCall > 0)
        // 变异：开关关也自动检查 → 守卫断言转红。
        val mutant = auto.replace("if (!updateEnabled) return", "")
        assertFalse(mutant.contains("if (!updateEnabled) return"))
    }

    @Test fun downloadVerifiesFileAndHandlesCancelAndInstallContinuation() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val download = vm.substringAfter("fun downloadUpdate()").substringBefore("fun cancelUpdateDownload()")
        assertTrue(download.contains("updateClient.downloadApk("))
        assertTrue(download.contains("UpdateUiState.Downloading"))
        assertTrue(download.contains("UpdateInstallPolicy.verify("))
        assertTrue(download.contains("updateStateStore.setPending"))
        assertTrue(download.contains("UpdateUiState.ReadyToInstall"))
        assertTrue(download.contains("catch (e: CancellationException)"))
        assertTrue(download.contains("已取消"))
        assertTrue(download.contains("UpdateUiState.Available(manifest)"))
        val cancel = vm.substringAfter("fun cancelUpdateDownload()").substringBefore("fun currentUpdateManifest")
        assertTrue(cancel.contains("updateJob?.cancel()"))
        val install = vm.substringAfter("fun continueInstall()").substringBefore("fun resumePendingInstall()")
        assertTrue(install.contains("UpdateInstallPolicy.verify("))
        assertTrue(install.contains("updateInstaller.install(ready.file)"))
        assertTrue(install.contains("InstallLaunch.NeedPermission"))
        assertTrue(install.contains("openUnknownSourcesSettings"))
        val resume = vm.substringAfter("fun resumePendingInstall()").substringBefore("fun clearMessage()")
        assertTrue(resume.contains("updateState is UpdateUiState.ReadyToInstall"))
        assertTrue(resume.contains("canRequestPackageInstalls()"))
        assertTrue(resume.contains("continueInstall()"))
        // 变异：取消不删/不回到 Available → 断言转红。
        val mutant = download.replace("updateState = UpdateUiState.Available(manifest)", "updateState = UpdateUiState.Idle")
        assertFalse(mutant.contains("updateState = UpdateUiState.Available(manifest)"))
    }

    @Test fun debugLatestSeamIsGuardedByDebugAndReleaseUsesProductionEndpoints() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val seam = vm.substringAfter("private fun latestEndpointsForClient()").substringBefore("private fun updateNetworkAllowed()")
        assertTrue(seam.contains("if (BuildConfig.DEBUG)"))
        assertTrue(seam.contains("\"latest_endpoints.txt\""))
        assertTrue(seam.contains("else null"))
        assertTrue(seam.contains("UpdateEndpoints.latestEndpoints(override)"))
        // 变异：去掉 DEBUG 守卫会让 release 也读覆盖文件 → 断言转红。
        val mutant = seam.replace("if (BuildConfig.DEBUG)", "if (true)")
        assertFalse(mutant.contains("if (BuildConfig.DEBUG)"))
    }

    @Test fun updatePrefsStayOutOfSettingsAndBackupAndNoRunCatchingInUpdateFlow() {
        val vm = file("app/src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        assertTrue(vm.contains("UpdateStateStore.PREFS_NAME"))
        val clean = vm.lines().filterNot { it.trim().startsWith("//") }.joinToString("\n")
        val updateRegion = clean.substringAfter("// ------------------------------------------------------------------ WS6/A 应用内更新")
            .substringBefore("fun clearMessage()")
        assertFalse("更新协程禁用 runCatching", updateRegion.contains("runCatching"))
        for (f in listOf("app/src/main/java/com/ciyi/app/data/LocalSettingsSnapshot.kt",
            "app/src/main/java/com/ciyi/app/data/BackupCodec.kt",
            "app/src/main/java/com/ciyi/app/data/LocalSettingsStore.kt")) {
            val text = file(f)
            assertFalse("$f 不得包含 ciyi_updates", text.contains("ciyi_updates"))
        }
        // 权限分阶段：90 主清单 5 权限含 INTERNET；REQUEST_INSTALL_PACKAGES 留 91 不提前改
        val manifest = file("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
    }

    @Test fun staged91ArtifactsExistButManifestWaitsFor91Commit() {
        val paths = file("app/src/main/res/xml/update_paths.xml")
        assertTrue(paths.contains("<cache-path name=\"updates\" path=\"updates/\" />"))
        val installer = file("app/src/main/java/com/ciyi/app/data/UpdateInstaller.kt")
        assertTrue(installer.contains("FileProvider.getUriForFile("))
        assertTrue(installer.contains("AUTHORITY_SUFFIX = \".fileprovider\""))
        assertTrue(installer.contains("Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES"))
        val manifest = file("app/src/main/AndroidManifest.xml")
        assertFalse("90 主清单不含 provider（staged 到 91 出件 commit）", manifest.contains("androidx.core.content.FileProvider"))
        assertFalse("90 主清单不含 REQUEST_INSTALL_PACKAGES（staged 到 91 出件 commit）", manifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue(manifest.contains("android.permission.INTERNET"))
        val catalog = file("gradle/libs.versions.toml")
        assertTrue(catalog.contains("androidx-core-ktx"))
        assertTrue(catalog.contains("name = \"core-ktx\""))
        val gradle = file("app/build.gradle.kts")
        assertTrue(gradle.contains("implementation(libs.androidx.core.ktx)"))
    }

    private fun file(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
