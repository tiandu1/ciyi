BM 失败取证（1.28.8(85)，签名修 6c3e095 后首次真实执行到测试体）
====================================================================
时间：2026-12-21 02:03~02:06（host）；run: bm01b.log
命令（detached）：./gradlew :benchmark:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.ciyi.app.benchmark.CiyiBenchmarks#bm01_coldStartup
结果：BUILD FAILED in 1m 22s，exit=1；UTP 安装两台 APK 成功（不再有 INSTALL_PARSE_FAILED_NO_CERTIFICATES），测试已启动：
  TestRunner: started: bm01_coldStartup(com.ciyi.app.benchmark.CiyiBenchmarks)
然后在 AndroidJUnit4 规则链前置阶段失败：
  logcat: UiAutomationShellCmd: Requesting permission: pm grant com.ciyi.app android.permission.READ_EXTERNAL_STORAGE
  logcat: GrantPermissionCallable: Permission: android.permission.READ_EXTERNAL_STORAGE cannot be granted!
  XML  : junit.framework.AssertionFailedError: Failed to grant permissions, see logcat for details
         at androidx.test.runner.permission.PermissionRequester.requestPermissions
         at androidx.test.rule.GrantPermissionRule$RequestPermissionStatement.evaluate

根因（QA 侧静态取证，未改源码）：
- benchmark 模块依赖 androidx.benchmark:benchmark-macro-junit4:1.3.4（gradle/libs.versions.toml:9）。
- javap 反汇编该 jar 的 androidx.benchmark.macro.junit4.MacrobenchmarkRule（见 macrobenchmarkrule-apply-javap.txt）：
  apply() 无条件 RuleChain.outerRule(GrantPermissionRule.grant("android.permission.WRITE_EXTERNAL_STORAGE")).around(...)。
- androidx.test 的 PermissionRequester 在 API 30+ 会把 WRITE_EXTERNAL_STORAGE 归一成 READ_EXTERNAL_STORAGE 去执行 pm grant（logcat 首行为 READ）。
- com.ciyi.app 的 4 项权限里没有任何存储权限（主 manifest 仅 POST_NOTIFICATIONS / RECEIVE_BOOT_COMPLETED / RECORD_AUDIO 等），
  目标 API 37 + 模拟器 API 35：pm grant READ_EXTERNAL_STORAGE 被系统拒绝 -> "cannot be granted!" -> 规则前置失败，测试体未执行。
- 与 app 自身功能无关（app 不使用外部存储）；纯 benchmark 规则链在 1.3.4 上的兼容问题（google issue 235344525 / nowinandroid#796 同类）。

失败后设备状态：UTP 收尾卸载 com.ciyi.app 与 com.ciyi.app.benchmark（pm path 均为空）；QA 随后重装 85 + 还原基线 7 文件。

实证探针（perm-probe.log，2026-12-21 02:13~02:14，同模拟器 API 35）：
- 用 SDK build-tools 36.0.0 打了一个无代码 manifest 探针 APK（包 com.qa.probe.storageperm，minSdk 26 / targetSdk 37，
  仅声明 READ_EXTERNAL_STORAGE + WRITE_EXTERNAL_STORAGE），安装后：
    pm grant com.qa.probe.storageperm android.permission.READ_EXTERNAL_STORAGE  -> 无报错
    dumpsys: android.permission.READ_EXTERNAL_STORAGE: granted=true
             android.permission.WRITE_EXTERNAL_STORAGE: granted=true
  证明：API 35 + targetSdk 37 下，只要清单声明了存储权限，GrantPermissionRule 的 pm grant 就能成功。
- 因此可选最小修：app/src/benchmark/AndroidManifest.xml（仅 benchmark 变体合并，不进 release）加两条 uses-permission：
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />
  release/main 清单 4 权限门禁不受影响；是否需 lint tools:ignore="ScopedStorage" 由 Dev 定。
- 备选：升级 androidx.benchmark:benchmark-macro-junit4（1.3.4 → 新版本是否已移除该 grant QA 未核实，需 Dev 核实 jar/javap）。
- 探针 APK 已卸载（pm uninstall 成功）；随后重装 85 + 还原基线（restore85.log，7 文件 IDENTICAL，APK sha 匹配）。
