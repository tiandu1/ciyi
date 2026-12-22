BM 失败取证 #3（1.28.8(85)，0ce93b5 权限修之后）
====================================================================
时间：2026-12-22 00:19~00:21（host）；run: bm01c.log（detached，class=…#bm01_coldStartup）
结果：BUILD FAILED in 2m 26s，exit=1；UTP 安装两台 APK 成功，测试体进入 bm01_coldStartup。
- 权限前置已通过（上一阻塞 #2 已解除）：logcat 显示
    pm grant com.ciyi.app android.permission.READ_EXTERNAL_STORAGE  -> 成功（无 GrantPermissionCallable 报错）
    pm grant com.ciyi.app android.permission.WRITE_EXTERNAL_STORAGE -> 成功
  （行 4-8；之后不再有 "Failed to grant permissions"）。
- 新失败（benchmark 库 1.3.4 自检，非选择器/业务）：
    java.lang.AssertionError: ERRORS (not suppressed): EMULATOR NOT-SELF-INSTRUMENTING
    ERROR: Benchmark manifest is instrumenting separate process
      Macrobenchmark instrumentation target in manifest com.ciyi.app does not match
      macrobenchmark package com.ciyi.app.benchmark.
      要求 test APK 为 self-instrumenting：<instrumentation android:targetPackage="com.ciyi.app.benchmark"/>
      "In gradle test modules, specify the experimental self-instrumenting property:
         android { targetProjectPath = ":app"
                   experimentalProperties["android.experimental.self-instrumenting"] = true }"
    at androidx.benchmark.macro.MacrobenchmarkKt.checkErrors(Macrobenchmark.kt:190) ... CiyiBenchmarks.bm01_coldStartup(CiyiBenchmarks.kt:30)

根因（QA 静态取证，未改源码/build）：
- benchmark/build.gradle.kts 的 android {} 中**没有** experimentalProperties["android.experimental.self-instrumenting"] = true；
  项目把 `android.experimental.self-instrumenting=true` 写在根 gradle.properties（第 7 行）。
- AGP 9.4.0 只在模块 DSL 的 experimentalProperties map 里读取该开关：
  javap com.android.build.gradle.internal.variant.TestVariantFactory：
    getstatic ModulePropertyKey$BooleanWithDefault.SELF_INSTRUMENTING
    invokeinterface TestExtension.getExperimentalProperties()Ljava/util/Map;
    invokevirtual  BooleanWithDefault.getValue(Map)Z
  （见 agp-TestVariantFactory-javap-excerpt.txt；ModulePropertyKey$BooleanWithDefault.SELF_INSTRUMENTING 的 key 字符串="android.experimental.self-instrumenting", default=false）
  → gradle.properties 的全局键不参与读取，self-instrumenting 实为 false。
- 后果：AGP 生成的 test APK 清单 <instrumentation android:targetPackage="com.ciyi.app">（见 benchmark-test-apk-instrumentation.txt），
  androidx.benchmark 1.3.4 checkErrors() 判定 NOT-SELF-INSTRUMENTING（+模拟器 EMULATOR 提示合并为同一 AssertionError）。
- 注：EMULATOR 也是 error（非 suppress 时直接抛）；按方案基线在模拟器跑，需在 benchmark defaultConfig 加
  testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"（仅抑制模拟器项，保留其它检查；报告需注明"模拟器数据非真机结论"）。

建议最小修（供 PM 转 Dev 定，QA 未改任何 build 文件）：
1) benchmark/build.gradle.kts android {} 内加：experimentalProperties["android.experimental.self-instrumenting"] = true
   （可同时删掉 gradle.properties 那行无效键以免误导）；
2) defaultConfig 加：testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
   （否则即使 self-instrumenting 生效，模拟器仍会被 checkErrors 拒绝；two errors are independent）。
3) 重建 :benchmark:assembleBenchmark + :app:assembleBenchmark，核 test APK 合并清单 instrumentation targetPackage=com.ciyi.app.benchmark；
   apksigner 双验；release 4 权限不受影响。

失败后设备状态：UTP 收尾已卸载 com.ciyi.app 与 com.ciyi.app.benchmark；QA 随后重装 85 + 还原基线 7 文件 + 回退防休眠。
