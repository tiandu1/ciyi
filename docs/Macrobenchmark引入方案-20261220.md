# 词忆 ciyi · AndroidX Macrobenchmark 引入方案（2026-12-20，T10-Dev · 待 PM 审）

> 编写：Android 开发工程师｜基线：`3dd654f`（AGP 9.4.0 / Gradle 9.8.1 / Kotlin 2.2.10 / compileSdk 37 / minSdk 26 / JDK 17）
> 状态：**仅方案，未动任何源码或 Gradle 文件**；批准后才实施。NR-10 真机维持 not-run；本轮基线仅 emulator-5554（QA 执行）。
> 依据：计划 v1.1 §4.2（WS3-3.1）＋ 跟踪表 NR-10「引入 AndroidX Macrobenchmark（FrameTimingMetric）跑基准——属源码改动需 PM 批准」。

## 1. 目标与硬约束

- 目标：给「冷启动 / 集合页 / 多义词表 / 批量选中 / 大词库刷词」建立可重复的**模拟器**帧与启动基线（P50/P90/P99），供后续优化对比；不编造数字、首轮只出基线。
- 硬约束：不改 `app/src/main` 生产代码（不加 testTag/依赖）；release 变体、包名、versionCode、权限（无 INTERNET）、DB v15 / 备份 schema 13、算法口径全部不变；`tools/release-gate.cjs` 三核心任务照旧全绿；benchmark 仅测试工具链，不进 release APK；离线纪律——新依赖需一次预缓存。

## 2. 模块与构建结构（批准后实施）

### 2.1 新增 `:benchmark` 模块（`com.android.test`）

- `settings.gradle.kts`：`include(":benchmark")`。
- `gradle/libs.versions.toml` 新增：插件 `android-test = { id = "com.android.test", version.ref = "agp" }`；库 `androidx-test-ext-junit`、`androidx-test-uiautomator`、`androidx-test-runner`、`androidx-benchmark-macro-junit4`（版本以实测可解析为准，建议 benchmark 1.3.x / ext-junit 1.2.x / uiautomator 2.3.x / runner 1.6.x；不新增任何 app `implementation`）。
- `benchmark/build.gradle.kts`：`plugins { alias(libs.plugins.android.test) }`；`namespace = "com.ciyi.app.benchmark"`；`compileSdk = 37`、`minSdk = 26`、`targetSdk = 37`；`targetProjectPath = ":app"`；`buildTypes { create("benchmark") { isDebuggable = true; signingConfig = signingConfigs.getByName("debug").signingConfig; matchingFallbacks += listOf("release") } }`；`testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`；`dependencies { implementation(benchmark-macro-junit4); implementation(ext-junit); implementation(uiautomator); implementation(runner) }`。
- `gradle.properties`：`android.experimental.self-instrumenting=true`（自仪器化 benchmark 模块要求；只影响 benchmark 模块任务）。
- `benchmark/src/main/AndroidManifest.xml`：`<manifest><application android:debuggable="true"/></manifest>`（test 模块自身；不并入 app）。

### 2.2 `:app` 仅加一个测试用 buildType（不动 release / debug）

```kotlin
buildTypes {
    create("benchmark") {
        initWith(getByName("release"))
        signingConfig = signingConfigs.getByName("debug")
        isDebuggable = false              // 量测要求非 debuggable；profileable 由下一行提供
        matchingFallbacks += listOf("release")
    }
    // 既有 release/debug 原样不动
}
```

- `app/src/benchmark/AndroidManifest.xml`：`<application><profileable android:shell="true" /></application>`（仅 benchmark 变体合并；让 Macrobenchmark 可采样而不打开 debuggable）。**不改 `app/src/main`**。
- 产物：`benchmark` 变体只供 `:benchmark` 目标使用；`assembleRelease` 产物、`lintRelease`、`testDebugUnitTest` 范围不变。

### 2.3 离线与依赖风险（前置验证）

- 新依赖需从既有仓库（aliyun/google/mavenCentral，见 `settings.gradle.kts`）拉取一次并预热 Gradle 缓存；若构建机之后断网，需先缓存或使用 `--offline` 复跑验证。若无法拉取/`com.android.test` 与 AGP 9.4 不兼容：**启用备选**（§6），不阻塞主线、不长期占用工作树。
- 先做最小验证（Step 1）：仅建模块 + 1 个空 benchmark 跑 `:benchmark:assembleBenchmark`（Dev，不连设备），确认编译/依赖/零警告通过后再写全场景与请 QA 上机。

## 3. 基准场景矩阵（QA 在 emulator-5554 执行）

公共前置（QA 按 runbook 纪律）：emulator-5554 快照 7 文件；`window_animation_scale/window_animation_scale/animator_duration_scale=0`；固定 `font_scale=1.0`、竖屏、默认主题（SAGE/light）、关闭自动朗读/提醒；每场景前 force-stop + 等待 idle；测试后 `sop.sh restore` + `finalize --rooted`。

| ID | 场景 | 操作步骤（UiAutomator + Macrobenchmark） | 夹具 / 前置数据 | Metric 与迭代 |
| --- | --- | --- | --- | --- |
| BM-01 | 冷启动 | `measureRepeated(packageName="com.ciyi.app", metrics=StartupTimingMetric(), iterations=5, startupMode=COLD, compilationMode=None())` → `startActivityAndWait()`；记录 TTID/TTFD 各自 P50/P90/P99 | 默认基线数据（4 内置库 7826 词、无 progress 或 QA 基线态，运行前记录 DB/prefs 哈希） | `StartupTimingMetric`：`timeToInitialDisplayMs`、`timeToFullDisplayMs` |
| BM-02 | 大词库刷词（首帧 + 翻卡） | 启动进入 feed → 等首卡词头可见（UiAutomator 文本/资源或等待 300ms 稳定）→ 在 `FrameTimingMetric` 内连续 10 次 `swipeUp(500ms)` + 400ms 间隔；另测从抽屉切到「考研/雅思」等大库后加载首屏 | 默认 4 库（各约 2k 词）；可加 QA 注入 400 到期 + 30 review_log（与 T11-R 夹具同源，快照后注入） | `FrameTimingMetric`：frameDurationCpuMs / frameOverrunMs P50/P90/P99；5 iterations |
| BM-03 | 智能集合页 | 启动 → 抽屉「智能集合」→ 等六卡出现 → 滚动 5 次（在 `FrameTimingMetric` 内）；再返回 | 默认（新入待学 1072 词）+ 可选注入到期/薄弱数据使六卡非 0 | `FrameTimingMetric`；5 iterations |
| BM-04 | 多义词表 | 启动 → 抽屉「智能集合」→ 点「多义待巩固」→ 等词表 → 滚动 5 次 → 点首词进详情 → 返回 | QA 注入：≥100 个词各 ≥2 义项（`word_senses` 2 行）+ 对应 `progress.lapses>=2`（满足 MULTI_SENSE_UNMASTERED 口径），快照后注入、收尾还原 | `FrameTimingMetric`；5 iterations |
| BM-05 | 批量选中 | 启动 → 抽屉「智能集合」→「新入待学」→ 词表 → 长按首词进入多选 → 连续点选 20 行（在 `FrameTimingMetric` 内）→ 断言底部批量栏出现（如「已选 20」/「加标签」）→ 退出 | 默认「新入待学 1072 词」 | `FrameTimingMetric`；5 iterations |

口径说明：
- 首轮统一 `CompilationMode.None()`（冷/JIT 基线，不做 Baseline Profile）；后续如需可加 `CompilationMode.Partial()`（需先产 baseline profile，另行审批）。
- 每场景输出原始 JSON/XML 报告（Macrobenchmark 写到 `benchmark/build/outputs/…` 与 logcat），QA 归档 `qa/evidence/perf-20261221/` + `MANIFEST.sha256`，逐字段摘录进《性能基线报告（模拟器）》（`qa/性能基线报告（模拟器）.md`）。
- 不设通过/失败阈值（首轮基线）；报告必须标注「仅模拟器 emulator-5554，不代表真机；真机 NR-10 维持 not-run」，不编造帧率/耗时。
- 若某场景在模拟器上因帧率/夹具限制无法完成（如长按坐标/语义节点不可达），如实记 not-run 并写明卡点，不扩大范围。

## 4. 执行与交付节奏（批准后）

1. **Dev**：按 §2 建模块 + 依赖预热 + 最小编译（`:benchmark:assembleBenchmark`）→ 提交方案实施 commit（不升版本；若需走门禁则先本地全量 JVM+门禁自检）并回报。
2. **QA**：按 §3 在 emulator-5554 执行（先用 `connectedBenchmarkAndroidTest` 或 `adb shell am instrument` 跑 1 次冒烟确认模块可用，再跑矩阵），归档证据 + 出《性能基线报告（模拟器）》交 PM。
3. **Dev/PM**：评审基线；后续优化（若发现明显退化/热点）按 R1/后续批次另派，不在本方案范围。
4. NR-10 跟踪表状态：**真机维持 not-run**；模拟器基线作为补充证据单独归档，不把模拟器数字写成真机结论。

## 5. 对门禁 / 包体 / 测试的影响（已核对现状）

- **release APK / 包体**：无 app 依赖、无 `app/src/main` 改动；`benchmark` buildType 不参与 `assembleRelease` 与签名发布；APK 大小/权限/签名不变（`release` 仍 debug 签名）。
- **`tools/release-gate.cjs`**：脚本只校验 `:app:testDebugUnitTest`、`:app:lintRelease`、`:app:assembleRelease` 三核心任务实际执行、`BUILD SUCCESSFUL`、JVM 计数、Lint 0 Error、Kotlin 零警告与 14 负对照；**不硬编码任务总数**（已 grep 确认无 `78/actionable tasks` 断言）。新增 `:benchmark` 后：Three tasks 仍全执行；Gradle 配置阶段会配置新模块，`actionable tasks` 数可能变化，仅影响 README/CHANGELOG 里记录的历史读数文案，不触发门禁失败（实施后实跑确认再回填说明）。
- **Kotlin 零警告**：门禁只检查三任务日志；`:benchmark` 源码不参与门禁编译，实施时单独要求 `:benchmark:assembleBenchmark` 零 `w:`/`e:`。
- **JVM 测试计数**：`testDebugUnitTest` 不变（benchmark 是 androidTest 仪器类，不进 JVM 套件）。
- **Lint**：`lintRelease` 仅 `:app`；benchmark 模块可手工 `:benchmark:lint` 自查，不进发布门禁。
- **离线**：新依赖需一次性缓存（§2.3）；门禁自身不调用 benchmark 任务，不影响离线三任务流程。

## 6. 风险与回退

| 风险 | 缓解/回退 |
| --- | --- |
| AGP 9.4 + Gradle 9.8.1 下 `com.android.test` / benchmark 1.3.x 解析或运行不兼容 | Step 1 先做最小编译 + 1 次冒烟；失败则停止并回报，备选：继续用现有 `dumpsys gfxinfo` + `am start -W` 手工采数（QA 既有口径）出模拟器基线，不引入模块 |
| 依赖无法联网拉取/缓存 | 先确认缓存可得；不可得则同上回退，不把网络依赖带进门禁 |
| `profileable` / non-debuggable 目标在模拟器上无法采样 | 切 `benchmark` buildType 最小配置（以官方模板为准）重试一次；仍失败记 not-run 并回报，不改 release/debug |
| 夹具注入污染设备数据 | 沿用 QA 纪律：先快照 7 文件、跑后逐字节还原、`finalize --rooted`；夹具与结果归档 MANIFEST |
| 误把模拟器数字当性能结论 | 报告标题/结论逐处标注「仅模拟器；真机 NR-10 not-run」 |

## 7. 待 PM 确认事项

1. 是否批准按本方案引入 `:benchmark` 模块与三组 AndroidX 测试依赖（仅 benchmark/测试链，不进 release APK）；版本默认取可解析的最新稳定 1.3.x 系列是否可接受。
2. 场景矩阵 BM-01~BM-05 与夹具注入范围（尤其 BM-04 多义词注入、BM-02 到期注入）是否照此。
3. 执行分工：Dev 只做 Step 1 编译/代码；设备执行与《性能基线报告（模拟器）》由 QA 负责（与计划 v1.1 §4.2 一致）。

## 8. 实施记录（2026-12-20，Step 1 完成）

- 实际依赖版本：`benchmark-macro-junit4 1.3.4`、`androidx.test.ext:junit 1.2.1`、`androidx.test:runner 1.6.2`、`androidx.test.uiautomator:uiautomator 2.3.0`；`com.android.test` 插件 9.4.0（与 AGP 一致）。
- 模块：`:benchmark`（`com.android.test`、`targetProjectPath=":app"`、`gradle.properties` 加 `android.experimental.self-instrumenting=true`、`benchmark` buildType）；app 仅新增 `benchmark` buildType（`initWith(release)`、debug 签名、`isDebuggable=false`）+ `app/src/benchmark/AndroidManifest.xml`（`<profileable android:shell="true"/>`，仅 benchmark 变体合并，release 合并清单无该项）；场景 `benchmark/src/main/java/com/ciyi/app/benchmark/CiyiBenchmarks.kt`（BM-01~BM-05）。
- 读数：`:benchmark:assembleBenchmark` BUILD SUCCESSFUL、零 `w:`/`e:`；门禁三任务实跑 `./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease --rerun-tasks` → BUILD SUCCESSFUL in 10m 22s、**78 actionable tasks: 78 executed（任务数不变）**、JVM 113 套件 / 1150 用例 0/0/0、Lint 0 Error、Kotlin 零警告；release APK 仍 10,865,094 B、合并清单无 `profileable`（不进 release 包）；未升版本、未 push。
- 设备基线（QA，T11-R 后）：`qa/evidence/perf-20261221/` + 《性能基线报告（模拟器）》，NR-10 真机维持 not-run。
