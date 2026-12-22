# R1-a 排查问题清单（QA · 模拟器）— 1.28.7(84) / 1.28.8(85)

> **状态：v1.1（评审后回填，2026-12-22 19:20；v1.0 已于 ee0a893 入库）。本版变更：① QA 触控条按 12-22 晚评审决议（决议二）改号 R1-A11Y-01 → **R1-A11Y-03**（Dev R1-A11Y-01=浅色对比度保留）；② §5 WS5/WS6 验收预备按决议记录（D-B1~5/D-A1~4）更新；③ 增补「评审结论回填」小表。采集范围与证据不变（D1/D2 @1.28.7(84)；D3/D4/D5/A11Y + DF-06/TD-05a 复验 @1.28.8(85)）。**
> 环境：模拟器 `emulator-5554` / AVD `ciyi_test` / Android 15-API35 / TZ GMT；D1/D2 采集于 `1.28.7(84)`（APK sha256 `24d8d9b5…6bcf`，`R1-a/preflight.txt`）；D3/D4/D5/A11Y 与复验采集于 `1.28.8(85)`（APK sha256 `3017592a…fe0b`，`perf-20261221/preflight.txt`）；数据基线 = `R1-a` 快照（7 文件哈希与 83/84/85 基线一致，`R1-a/base-files.sha256`）。
> 工作目录：`A:\projects\ciyi_qa_work\sim-20261220\R1-a\`（截图/raw XML/日志全文；子目录 `UI/`、`D3/`、`D4/`、`D5/`）；证据归档 `qa/evidence/sim-20261220/R1-a/`（文本：nodes/log/txt）+ `MANIFEST.sha256`（png/raw XML/base.tar 留工作目录，不入库）。
> 字段口径（PM seq=452 统一 11 字段）：ID（`R1-<UI|DATA|PERF|TXT|A11Y>-NN`）｜严重度｜页面与入口｜配置态｜复现步骤｜期望 vs 实际｜证据｜建议修法｜归属批次（R1-b P0/P1 / R1-c P2）｜状态｜发现人/日期。
> 严重度口径：P0=遮挡正文/数据丢失或损坏/崩溃；P1=功能错误或明显体验缺陷但有绕行；P2=观感/文案/边缘。**终评以 R1 评审为准。**
> 交叉引用：Dev 源码侧清单（`docs/R1-a-排查问题清单（Dev 源码侧）-20261222.md`，commit 1a80fd2）同编号条目只计一次；TD-01~06 已立案条目不重复计。

## 0. 总览

| ID | 严重度 | 标题 | 归属 | 状态 |
|----|--------|------|------|------|
| **R1-DATA-01**（= PM 开单 **DF-06**） | **P0** | 外部连接持 ciyi.db 写锁（SQLITE_BUSY）时，词流翻面触发 `refreshDailyProgress→refreshAchievements` 协程未捕获 → 进程崩溃（2/2） | 热修 `1.28.8(85)`（已修） | **verified（85 复验通过，RV-85）** |
| **R1-UI-01** | P1（建议；终评 R1） | 横屏（2340×1080）+ 自适应建议横幅：卡面内容被压成 33px/16px 细条，背面内容零高度（无节点） | R1-b | open |
| **R1-UI-02** | P1（建议） | 短屏 1080×860（313dp）+ 横幅：卡面内容区仅 49px，词头/音标/释义被裁出 | R1-b | open |
| **R1-UI-03** | P1（建议；并入 TD-05 扩展） | 常驻手势说明（bottom=96dp 浮层）在短屏/横屏压横幅按钮行/底缘 33px | R1-b/R1-c 评审定 | open |
| **R1-UI-04**（= TD-05a / TD-05 候选 1） | **P2（已确认；PM seq=555/557 裁定入 R1-c）** | studyFailed 失败暂停覆盖层与卡背提示文字交叠、BottomBar message 同锚点 | R1-c（与 TD-05 候选 1 合并「底部条高度统一记账/让位」） | **confirmed（85，RV-85 稳定态证据）** |
| **R1-TXT-03** | P2 | 集合词表页顶部提示「共 1072 个，仅列前 400 个；用搜索可进一步缩小范围。」——页内并无搜索/筛选入口，提示指向的“搜索”是顶栏全局搜索（返回即离开词表），文案误导 | R1-c | open |
| **R1-TXT-04** | P2 | 导入入口文案混淆：顶栏图标 content-desc「导入词本」点击直接起系统文件选择器；抽屉同/近功能入口另有「导入自定义词本」「导入词库包」（+「导入模板与字段说明」） | R1-c | open |
| **R1-A11Y-03** | P2 | 设置页卡片字段排序按钮「下移词性」触控高度 103px（≈37.5dp）< 48dp 最小触控目标 | R1-c | open |
| （TD-05 候选 2） | — | 手势说明 bottom=96dp 压卡底文本（非 crowded 矮视口） | — | **未复现（负结果，见 §2）** |
| R1-UI-05（观察） | 不立项（建议） | 抽屉滚动中途底部条目在导航栏上缘被截（可继续滚动露出；正常滚动裁切） | — | 观察（见 §2） |
| R1-TXT-05（观察） | 不立项（建议） | 超长词库名在词流顶栏被省略为「2026考研…」（约 5 字，宽 140px）；完整名见抽屉/智能集合副标题 | — | 观察（见 §2） |
| **FR-01（候选）** | 功能候选 | 词表/集合词表页内搜索 + A-Z 索引（与 R1-TXT-03 关联；评审定批次） | 评审定（倾向 R1-c） | candidate |
| **FR-02（候选）** | 功能候选 | 搜索页进入词条返回后光标停在开头（估时 0.1–0.2 人日，待评审确认） | R1-c 候选 | candidate |

> D1/D2 其余走查（默认配置页扫：feed 正/档位选择器/抽屉/设置 顶/中/底/搜索；D2 配置：font_scale 1.3、小屏 720×1280@320、横屏无横幅）**未发现除上述外的新叠字/遮挡/截断**；已知 TD-02（恢复提示首屏被导航栏裁 6px）属技术债清单，不重复计。
> D3 长文本（85，长词头/长释义/长例句/长助记/长笔记/4 义项/长库名/长夹名）**未发现截断/溢出缺陷**（长内容背面可滚动看全文且不误提交）；D4 已查：首启引导、本地提醒+时间选择器、备份与换机卡、卡片夹空态、学习统计基线、智能集合空集合卡、导入入口、install -r 升级、空词库——**未发现新缺陷**（明细见 §3 与 §2 观察）。

### 0.1 评审结论回填（12-22 晚老板终评，决议记录 `ciyi-评审决议-20261222晚.md` 为权威口径）

- **编号裁定**：QA 触控条改号 **R1-A11Y-03**（Dev R1-A11Y-01=浅色对比度 token 保留原号；A11Y-02=多选入口/label 属 Dev 侧）。
- **分级/分批（决议二）**：R1-UI-01/02/03 → **R1-b**（86，与 TD-01 同批，沿用 TD-05 统一让位/记账口径）；R1-UI-04（TD-05a）→ **R1-c**（TD-05 剩余项，复用 86 口径）；R1-TXT-03（hint 误导）→ **R1-c 首批先改**（FR-01 延后，按 FR-01 方案 §4.4 fallback 改 hint 指向顶栏搜索并写明口径，~0.1 人日）；R1-TXT-04 → R1-c；R1-A11Y-03（触控 48dp）→ R1-c；**FR-01 / FR-02 延后**（移出 R1-c，后续另议）；TD-07 写类 12 处升 P1 入 R1-b（读类 12 处留 R1-c）；TD-04/PERF-05 记录不修；TD-06 不引入 Robolectric（R1-c 验收补设备端迁移/恢复/撤销复测）。
- **观察确认**：R1-UI-05（抽屉滚动裁切）、R1-TXT-05（顶栏库名省略）观察不立项；TD-05b 未复现关闭；DF-08 已关闭观察。
- **BM 口径（决议三）**：确认 BM-03 新口径（集合词表滚动·新入待学；与旧口径不可比、基线自 85 重起）；接受 swiftshader caveat、TTFD/NR-10 现为 not-run（2.x 补 reportFullyDrawn；对外发版前必补真机 NR-10）；**优化验收=相对 85 基线改善幅度（参考 P50≥10%、P90≥15%，同环境复跑确认），不设绝对毫秒阈值**。
- **证书（D-A4 变更，seq717）**：86 起统一专用 release 证书（85 旧 debug 证书不同 → 85→86 需卸载重装、数据导出/导入已知情）；QA 签名/SHA 预期以 PM 86 派单为准（模拟器 85→86 = 卸载 + 全新装 + 基线注入，不可覆盖；85 仍为当前模拟器基线）。

---

## 1. 条目（统一 11 字段）

### R1-DATA-01（= DF-06，P0）DB 写锁（SQLITE_BUSY）下翻面 → 协程未捕获崩溃

- **严重度**：P0（崩溃类；PM seq=497 已核定级并开单 DF-06）。
- **页面与入口**：词流 `feed`（任意触发 `refreshDailyProgress` 的操作，如翻面/评分）。
- **配置态**：1080×2340@440dpi / font_scale 1.0 / 竖屏 / DARK；1.28.7(84)。
- **复现步骤**：
  1. `sop.sh snapshot R1-a` → 启动应用进入词流（可正常看到卡片「背面 system」）；
  2. 注入：设备侧 `nohup sh -c '(echo "BEGIN IMMEDIATE;"; sleep 30) | su 0 sqlite3 /data/data/com.ciyi.app/databases/ciyi.db' &`（外部连接对 ciyi.db 持写锁，模拟并发写连接/IO 异常导致 SQLITE_BUSY）；
  3. 在词流对卡片翻面一次（`input swipe 200 1300 900 1300 220`）；
  4. 约 4–5 秒后进程崩溃（回桌面，FATAL EXCEPTION=1）。等待锁自然释放（sleep 30）后重启应用恢复正常（词流可用，fatal=0）。
- **期望 vs 实际**：期望 DB 写失败/被占用时有降级（保留上次进度/成就值、提示重试，或走既有 `studyFailed` 覆盖通道）；实际未捕获异常沿协程传出 → 主线程 FATAL 崩溃。**2/2 可复现（run1 PID 9528 23:37:05；run2 PID 9781 23:38:58，栈一致）**。
- **证据**：`R1-a/UI/r1-td05a/t05a2-run1-crash-logcat.txt`、`t05a-run2-crash-logcat.txt`（完整 FATAL 栈：`SQLiteDatabaseLockedException: database is locked (code 5 SQLITE_BUSY)` @ `SQLiteDatabase.beginTransaction` ← `WordRepository.refreshAchievements(WordRepository.kt:1840)` ← `MainViewModel.computeGoalView(MainViewModel.kt:1177)` ← `MainViewModel$refreshDailyProgress$1$goal$1$1.invokeSuspend(MainViewModel.kt:1217)`；设备构建 2e147d8 行号），`t05a2-run1.log`、`t05a_run2.log`、`t05a-run2-before.nodes.txt`（翻面前「单词卡片背面 system」）、`t05a-run2-after.png/.nodes.txt`（崩溃后桌面）。
- **建议修法（仅供 Dev 复核）**：`refreshDailyProgress()` 的 `viewModelScope.launch` 内对 `computeGoalView()/applyGoalView` 显式 try/catch（不吞 CancellationException）→ 失败保留上次 `dailyProgress/compensation/challenge/achievements` 并经 message 提示重试；`refreshAchievements` 的 `beginTransaction` 锁失败回退上次值；同模式「协程内 DB 未捕获」点扫描（Dev 修复单 seq=495 已含）。
- **归属批次**：热修 `1.28.8(85)`（提前于 R1-b；Dev 修复 commit 待 PM 推送后回填）。
- **状态**：**verified（1.28.8(85) 复验通过，RV-85，PM seq=553/555 裁定闭环）**：持写锁（`BEGIN IMMEDIATE`）+ 翻面 2/2 进程存活（84 同注入 4–5s 必崩）；降级 message「进度刷新失败，已保留上次结果，可重试」（logcat `W/CiyiGoal`）+ studyFailed 覆盖层「保存或载入未完成，学习已暂停」；锁释放后重试恢复；学习统计读数与注入前逐字一致（旧值保留）；30s 冒烟 FATAL 0。证据归档：`qa/evidence/sim-20261220/RV-85/`（`RV-85/result.md` §1）。
- **发现人 / 日期**：测试验收工程师 / 2026-12-20 23:37（留证即报 seq=492）。

### R1-UI-01（P1 建议）横屏 + 自适应建议横幅：卡面内容被压成 33px/16px 细条、背面零高度

- **严重度**：P1（建议；明显体验缺陷但有绕行：忽略横幅或转竖屏；终评 R1）。
- **页面与入口**：词流 feed（横屏）+ 自适应建议横幅（`adaptiveSuggestion` 非空）。
- **配置态**：横屏 2340×1080（393dp 高）/ dpi 440 / font_scale 1.0 / DARK；夹具：`t11r-reinject.sh`（400 到期 + 30 review_log，prefs 10/50/DARK；见 `T11-R/fixture/`）。
- **复现步骤**：1) 注入 T11-R 夹具；2) `settings put system accelerometer_rotation 0; settings put system user_rotation 1`；3) 冷启进入词流 → 建议横幅出现（`每日队列自适应建议：积压约 400 词…`）；4) 观察正面/背面卡片内容。
- **期望 vs 实际**：期望横幅占位后卡片正文仍可读（或矮视口下横幅紧凑/让位/卡片可滚动）；**实际**：横幅 outer [406,364][1934,783]（占高 419px），顶栏 342 → 卡面起点 `342+463+44=849`，底部预算 `max(bottomBar,72dp)=198px` → **内容区仅 33px**：正面词头「system」[433,849][735,882]（高 33px，被裁）、音标 [1329,866][1490,882]（高 16px）；背面 `单词卡片背面 system` 无任何卡面文本节点（内容零高度，截图仅横幅）。不叠字（A1 66px 等 T11-R 已判 PASS），但内容不可读。
- **证据**：`R1-a/UI/r1-t11obs/obs1-landscape-front.nodes.txt`（背面零内容）、`obs1-landscape-back.nodes.txt`（翻到正面：词头/音标细条）、`obs1-landscape-front.png`、`obs1-landscape-back.png`；T11-R 同设备证据 `T11-R/v5/v5-a.*`、`v5-c-afterflip.*`。
- **建议修法（源码位置+方向，供 Dev 复核）**：矮视口按「内容预算」驱动横幅紧凑单行/可折叠或让位；`bannerInset` 设上限（`FeedScreen.kt:196-210,405-421`；`AdaptiveBannerLayout.kt:6-16` 仅钳下界；WordPage 698-715）。与 Dev `R1-UI-01` 交叉引用（同条不重复计）。
- **归属批次**：R1-b（P1）。
- **状态**：open。
- **发现人 / 日期**：测试验收工程师 / 2026-12-20（T11-R 观察①；R1-a 23:40 复核）。

### R1-UI-02（P1 建议）短屏 1080×860 + 横幅：内容区仅 49px，词头/音标/释义被裁出

- **严重度**：P1（建议；有绕行：忽略横幅或恢复常规高度）。
- **页面与入口**：词流 feed（短视口）+ 自适应建议横幅。
- **配置态**：`wm size 1080x860`（≈393×313dp < 320dp shortViewport）/ dpi 440 / font 1.0 / DARK；T11-R 夹具同 R1-UI-01。
- **复现步骤**：1) 注入 T11-R 夹具；2) `wm size 1080x860`；3) 冷启进入词流等横幅出现；4) 观察卡面。
- **期望 vs 实际**：期望短视口（顶距 0 分支）横幅不把卡面挤出；**实际**：横幅 inner [94,271][986,624] → outer [61,238][1019,657]；顶栏高 216（无进度详情节点）→ 卡面 top = 216+463 = 679，navTop 728 → **内容区 49px**：节点树无任何卡面正文文本（词头/音标/释义/档位片全被裁出；截图横幅下方空白细条）。
- **证据**：`R1-a/UI/r1-t11obs/obs2-short-screen.nodes.txt`、`obs2-short-screen.png`；T11-R `v3/v3-a.*`、`v3-b.*`。
- **建议修法**：同 R1-UI-01（shortViewport 分支仍整块叠加 bannerInset → 矮视口横幅紧凑/让位 + 上限）。与 Dev `R1-UI-02` 交叉引用。
- **归属批次**：R1-b（P1）。**状态**：open。**发现人 / 日期**：测试验收工程师 / 2026-12-20（T11-R 观察②；R1-a 23:40 复核）。

### R1-UI-03（P1 建议；并入 TD-05 扩展）常驻手势说明压横幅按钮行/底缘 33px

- **严重度**：P1（建议；点击冲突/可读性；有绕行：等首次提交后手势说明消失，或忽略横幅）。
- **页面与入口**：词流 feed 正面首次进入（`showGestureLegend` 为真）且横幅存在；短屏/横屏。
- **配置态**：① 横屏 2340×1080；② `wm size 1080x860`；dpi 440 / font 1.0 / DARK；T11-R 夹具。
- **复现步骤**：1) 注入 T11-R 夹具；2) 配上述横屏或短屏；3) 冷启进入词流（正面、未提交过）等横幅出现；4) 观察常驻手势说明「上滑提交 · 轻点选档位 · 左滑翻面 · 右滑开抽屉」位置。
- **期望 vs 实际**：期望手势说明让位（隐藏/上移），不与横幅及其按钮重叠；**实际**：① 横屏：说明 [846,750][1588,816] 与横幅 outer 底 783 重叠 **33px**（压在「采纳/忽略」下方边带）；② 短屏 1080×860：说明绘制在横幅按钮行上（截图中与「采纳」[135,531][213,586]、「忽略」[317,531][395,586] 同行重叠；该态说明节点未出现在无障碍树中，但截图可见）。原因：外层 `Box(align BottomCenter).padding(bottom=96.dp)` 固定高度、未随横幅/矮视口让位（`FeedScreen.kt:742-746` 让位条件漏 `bannerActive`/矮视口）。
- **证据**：`R1-a/UI/r1-t11obs/obs2-short-screen.png`（说明压采纳/忽略）；`obs1-landscape-back.nodes.txt`（说明 [846,750][1588,816]）与 `obs1-landscape-front.nodes.txt`（横幅 outer 底 783 = 750+33）；T11-R `v3/v3-a.png`、`v5/v5-a.png`。
- **建议修法**：手势说明/底部浮层与横幅统一记账（`bannerActive` 或矮视口时隐藏/上移）；与 Dev `R1-UI-03`/TD-05 扩展交叉引用。
- **归属批次**：R1-b（P1，评审定）。**状态**：open。**发现人 / 日期**：测试验收工程师 / 2026-12-20（T11-R 观察③；R1-a 23:40 复核）。

### R1-UI-04（= TD-05a / TD-05 候选 1，P2 已确认）studyFailed 覆盖层压卡背提示文字 + 与 BottomBar(message) 同锚点

- **严重度**：**P2（PM seq=555/557 已裁定入 R1-c「底部条高度统一记账/让位」口径，与 TD-05 候选 1 合并）**。
- **页面与入口**：词流 feed 背面，`studyFailed=true` 时外层 `BottomCenter` 覆盖层（`保存或载入未完成，学习已暂停` + `重新载入已保存的位置`）与卡背提示文字（`轻点选档位 · 上滑提交 · 右滑回正面`）/ `BottomBar(message)` 同底（`FeedScreen.kt:163-168` vs `:430-434/514-556`）。
- **配置态**：默认 1080×2340@440，DARK；1.28.8(85)；写锁注入稳定态（RV-85 方法：外部连接 `BEGIN IMMEDIATE` + 翻面）。
- **复现步骤**：1) 词流背面；2) 外部连接持 `ciyi.db` 写锁（`(echo "BEGIN IMMEDIATE;"; sleep 30) | su 0 sqlite3 …`）；3) 翻面触发写失败降级 → 进入 studyFailed 稳定态（不崩，DF-06 已修）；4) 观察底部覆盖层与卡背提示/message 的位置。
- **期望 vs 实际**：期望失败覆盖层出现时卡背提示与底部条让位、不互相覆盖；**实际**：studyFailed 覆盖层标题 bounds **[274,1955][806,2021]** 与卡背提示 **[182,1959][315,2025]** 交叠（x 274–315、y 1959–2021 重叠）；BottomBar(message) 与覆盖层同锚点（RV-85 证据）。
- **证据**：`qa/evidence/sim-20261220/RV-85/`（`df06/` 稳定态节点与截图；RV-85 result §1、§2.4）；工作目录 `RV-85/df06/`。
- **建议修法（供 Dev 复核）**：底部槽统一记账——studyFailed 时隐藏卡背手势提示与 BottomBar(message)，或三者共用单一底部槽按优先级让位（PM 裁定口径）。
- **归属批次**：R1-c。**状态**：confirmed（85，RV-85 稳定态证据；待 R1-c 修复后复验）。**发现人 / 日期**：测试验收工程师 / 2026-12-20（初现于 r1-td05a run1；2026-12-21 RV-85 复验确认）。

### R1-TXT-03（P2）集合词表页提示「用搜索可进一步缩小范围」但页内无搜索入口

- **严重度**：P2（文案误导；有绕行：回顶栏全局搜索，但会离开词表页）。
- **页面与入口**：智能集合 → 任一集合词表（本例「新入待学」词表；词表行数超过显示上限时出现提示行）。
- **配置态**：默认 1080×2340@440 / font 1.0 / 竖屏 / DARK；1.28.8(85)；基线数据（新入待学 1072 个）。
- **复现步骤**：1) 抽屉 → 智能集合 → 新入待学；2) 观察列表顶部提示行与页面是否有搜索/筛选入口。
- **期望 vs 实际**：期望提示所指的「搜索」在本页可用（页内搜索/筛选），或提示如实说明需返回顶栏搜索；**实际**：提示行 `"共 1072 个，仅列前 400 个；用搜索可进一步缩小范围。"` [61,309][808,375] 存在，但全页节点中无任何搜索框/筛选控件（`page_search_hits=1` 仅命中提示自身文字；顶栏仅「返回」+ 标题「新入待学」+ 副标题「已进词库但还没开始学的词。」），用户只能返回顶栏用全局搜索重新检索（且无法在结果里限定到该集合）。源码：`ExtrasScreens.kt:1462`。
- **证据**：`R1-a/D3/g3-newimports.png`、`g3-newimports.nodes.txt`（`R1-a/D3/d3-run5.log`；首屏 11 行「打开 xxx」行节点为证，列表可滚；提示行写明仅列前 400 个）。工作目录 `A:\projects\ciyi_qa_work\sim-20261220\R1-a\D3\`。
- **建议修法（供 Dev 复核）**：与 FR-01 合并评估（页内搜索 + A-Z 索引），或把提示文案改为「仅显示前 400 个，完整列表请返回顶栏搜索」。
- **归属批次**：R1-c（与 FR-01 关联）。**状态**：open。**发现人 / 日期**：测试验收工程师 / 2026-12-22（00:34 D3）。

### R1-TXT-04（P2）导入入口文案混淆（顶栏「导入词本」vs 抽屉「导入自定义词本」/「导入词库包」）

- **严重度**：P2（文案/入口歧义；用户易混）。
- **页面与入口**：词流顶栏导入图标（content-desc「导入词本」）；抽屉词库分组「导入自定义词本」（副标题 CSV / JSON / TXT / APKG）「导入模板与字段说明 / 查看模板内容」、学习工具/其它分组入口「导入词库包」（`CiyiDrawer.kt:174/647`、`AppTopBar.kt:117`、`AppRoot.kt:590/821`）。
- **配置态**：默认 1080×2340@440 / DARK；1.28.8(85)。
- **复现步骤**：1) 词流顶栏点导入图标（[931,142][1063,274]「导入词本」）→ 直接起系统 DocumentsUI（Downloads，显示 ciyi-backup-*.json 等文件）；2) 打开抽屉对照：「导入自定义词本」（CSV / JSON / TXT / APKG）、「导入模板与字段说明」（查看模板内容）、「导入词库包」。
- **期望 vs 实际**：期望同一动作只有一套命名（如「导入词本」/「导入词库包」二选一或明确区分：自定义词本 vs 词库包）；**实际**：顶栏叫「导入词本」，抽屉叫「导入自定义词本」，另有「导入词库包」；顶栏图标点击**直接起系统文件选择器**（无中间说明页），与抽屉的说明型入口体验不一致，用户难以分辨各入口会做什么。
- **证据**：`R1-a/D4/e0-import-page.png`、`e0-import-page.nodes.txt`（点击顶栏导入后为 `com.android.documentsui` Downloads 列表）；`R1-a/D3/b0-drawer.png`、`b0-drawer.nodes.txt`、`f4-drawer-bottom.nodes.txt`（抽屉入口）；`R1-a/D3/` 与 `R1-a/D4/d4-explore.log`。工作目录 `A:\projects\ciyi_qa_work\sim-20261220\R1-a\`。
- **建议修法（供 Dev/UI 复核）**：统一命名与分组（顶栏与抽屉同词；「导入词库包」与「导入自定义词本」各自说明差异），或顶栏入口先到说明/选择页。
- **归属批次**：R1-c。**状态**：open。**发现人 / 日期**：测试验收工程师 / 2026-12-22（00:52 D4）。

### R1-A11Y-03（P2）设置页「下移词性」按钮触控高度 < 48dp

- **严重度**：P2（无障碍触控目标 < 48dp；有绕行）。
- **页面与入口**：设置 → 卡片字段（展开）→ 字段排序控制「上移词性 / 下移词性」。
- **配置态**：默认 1080×2340@440（1dp=2.75px，48dp=132px）；DARK；1.28.7(84) D1 设置页扫描（sweep-default 07-settings-bottom）。
- **复现步骤**：设置页滚到「卡片字段」排序区，读「下移词性」节点 bounds。
- **期望 vs 实际**：期望可点控件高度 ≥48dp(132px)；**实际**：`"下移词性"` clickable View bounds **[893,70][1025,173]** → 132×**103px ≈ 48×37.5dp**（高度不足 48dp）。
- **证据**：`R1-a/UI/sweep-default/07-settings-bottom.nodes.txt`（离线扫描 `tools/r1a-a11y-scan.cjs` 结果：86 份 nodes 中唯一 in-app 过小可点击节点；其余为系统组件 quicksearchbox/systemui 节点）。
- **建议修法（供 Dev 复核）**：`heightIn(min = CiyiTokens.Size.touchTarget)`（同 BarAction 做法）或增大垂直 padding。
- **归属批次**：R1-c（A11Y 批）。**状态**：open。**发现人 / 日期**：测试验收工程师 / 2026-12-22（A11Y 离线扫描）。

### 候选改进（非缺陷，供评审定批次）

- **FR-01（功能候选）词表/集合词表页内搜索 + A-Z 索引**：与 R1-TXT-03 关联；本轮证据：集合词表 400 行无页内搜索/索引、字母定位只能靠滚动（`R1-a/D3/g3-newimports.nodes.txt`）；长列表（400 行 / 大词库）定位成本高。评审倾向 R1-c。
- **FR-02（功能候选）搜索进入词条返回后光标停在开头**：搜索框焦点/选区在返回后未恢复（前轮 R1 候选，PM seq=555 提到「FR-02 估时 0.1–0.2 人日预填仍待确认」）；估时待评审确认；建议随 R1-c 批。

---

## 2. 负结果 / 观察（不立项或待评审）

- **R1-TXT-05（观察）超长词库名顶栏省略**：长文本夹具（库名 54 字「2026考研英语高分写作核心词汇与学术表达扩展包（超长名称测试版·含真题例句与同义替换·二〇二六修订）」）下，词流顶栏库名节点 bounds [516,175][656,241]（宽 140px）视觉显示为「2026考研…」（省略号截断，语义 text 仍全名）；抽屉内该库名完整换行显示（[67,1607][532,1937]，330px 高，不裁切）。属顶栏空间约束下的合理省略，建议不立项；若评审认为需要，可将顶栏改为副标题/抽屉提示。证据：`R1-a/D3/a0-feed-front.png`、`a0-feed-front.nodes.txt`、`b0-drawer.nodes.txt`。
- **D3 长文本负结果（无截断/溢出缺陷）**：45 字母长词头 `pneumonoultramicroscopicsilicovolcanoconiosis` 正面 3 行完整换行 [88,456][992,777]（不截断）；长音标 2 行 [88,893][992,1025]；长释义（79 字）背面 [88,893][992,1409] 完整换行；长例句/译文/助记/个人笔记（114 字）超出一屏时背面**可滚动查看全文**（两次上滑后依次露出译文/助记/个人笔记全文，节点文本完整）且滚动不误触发提交（progress 行数 0）；4 义项卡（run）依次显示义项+例句+译文，可滚动；超长卡片夹名（28 字「考研英语一写作高频连接词与学术表达精选（卡片夹超长名称测试）」）在卡片夹页单行完整显示 [61,556][662,622]。证据：`R1-a/D3/{a0-feed-front,f1-long-back,h2-long-back-scroll1,h3-long-back-scroll2,f2-run-front,f3-run-back,f5-folders}.{png,nodes.txt}`、`d3-run1/3/4.log`。
- **D4 本地提醒/备份/空态负结果**：本地提醒组展开：主动提醒开关、到期复习提醒（22:00 / 每天）等；点时间行弹底部选择器（24h 滚轮 hour/minute + 取消/完成，back 可关）正常；备份与换机展开：「备份范围 完整 JSON（含说明）/系统云备份与换机」说明可见；卡片夹默认夹 0 词显示「0 词」；学习统计基线 0 值显示「今日目标 10 个不同单词 / 还差 10 个 · 今天已学 0 个 / 有效学习时长 未记录」；智能集合主列表 6 卡+页脚（今日到期/薄弱难词/最近出错/新入待学 1072/阅读回炉/多义待巩固；0 命中显示「无」）。证据：`R1-a/D4/{s3-reminder-expanded,s4-backup-expanded,s5-reminder-rows,s6-time-picker,s7-backup-rows,f0-folders-baseline,g0-stats-baseline}.{png,nodes.txt}`、`d4-run*.log`；`R1-a/D3/g2-smartcollections.*`。
- **D4 首启引导（新装）**：全新安装首启为「学习设置引导」3 步（第 1/3 步：达标口径 词数/时长/两者都要，每日词数目标，每日有效时长；底部「下一步」「稍后设置」与返回）；点「稍后设置」→ 1s 内进词流、`setup_guide_seen=true`。属正常首启流程（非缺陷）。证据：`perf-20261221/manual/first-launch.nodes.txt`、`init-feed.nodes.txt`、`manual/prep.log`、`step2-init.log`。
- **TD-05 候选 2（手势说明 bottom=96dp 压卡底文本，非 crowded 矮视口）— 未复现**（1.28.7(84)，基线数据、FORWARD 正面）：高度扫描 2340 / 1300 / 1150 / 1080（均非 crowded，音标可见）：词头+音标底 731/671/662/661 vs 手势说明顶 2010/970/820/750 → 最小间距仍 **89px**（1080 时）；1020/980 已触发横排（1080>高）且不重叠；更矮进入 crowded 后手势说明让位（且观察 ③ 情形见 R1-UI-03）。原因：正面仅词头+音标且居中，底部无文本；**建议评审决定降为关闭/观察**（若未来正面出现更多内容再议）。证据：`R1-a/UI/r1-td05b/t05b-{default,h1300,h1150,h1080,h1020,h980}.nodes.txt`、`t05b.log`。
- **抽屉滚动中途底部条目被导航栏上缘截断（观察，不立项）**：`sweep-default/03-drawer-top` 中「学习工具」分组标题 [61,2166][224,2208]、`04-drawer-scrolled` 中「卡片夹」说明 [155,2182][624,2208] 恰在 navTop(2208) 截断，可继续滚动完整露出（正常滚动裁切）。证据：`R1-a/UI/sweep-default/03-drawer-top.nodes.txt`、`04-drawer-scrolled.nodes.txt`。
- **搜索页软键盘（环境限制）**：模拟器为硬件键盘，点搜索框不弹软键盘 → 「键盘顶起遮挡」项本轮 **not-run（环境限制）**（`sweep-default/08-search.nodes.txt`、`09-search-keyboard.nodes.txt`）。
- **默认配置页扫无新问题**：feed 正/档位选择器（模糊/生词 + 「认识 · 直接上滑」，手势说明按条件隐藏 ✓）/抽屉/设置 顶/中/底（页脚「版本 1.28.7」可见；备份与换机默认收起）/搜索页首屏：未见新叠字、遮挡、异常截断；FATAL/ANR 0。证据：`R1-a/UI/sweep-default/`、`R1-a/UI/sweep-lib-*/`。
- **D2 配置抽样（无横幅，基线数据）**：`font_scale 1.3`（`d2-font13/`）、小屏 `720×1280@320`（`d2-small/`）、横屏 `2340×1080`（`d2-landscape/`）的 feed 正/背、抽屉顶部、设置顶部：未见新叠字/截断/越界（FATAL/ANR 0；`d2.log`）。浅色主题 feed 已在 T11-R V6 覆盖；设置/抽屉浅色与其它页 D2 细项留 D3/D4 阶段补查。
- **D4 `install -r` 升级（85→85 覆盖）— 通过（无缺陷）**：`adb install -r` 后 `firstInstallTime` 不变（00:27:36）/`lastUpdateTime` 更新（00:30:34）；7 文件哈希与基线 IDENTICAL（数据保留）；`launch_feed ok`，词流卡片正常（背面 system），fatal 0。证据：`R1-a/D4/d4-upgrade.log`、`upgrade-feed.nodes.txt`、`upgrade-after.sha256`。
- **D4 空词库（0 词自定义库「空词库（测试）」）— 通过（无缺陷）**：feed 空态「这一组已刷完」+「共 0 词 · 已学 0 · 待复习 0」+「从头再看 / 选择词库」入口；顶栏库名正确显示「空词库（测试）」；fatal 0 anr 0。证据：`R1-a/D4/d4-empty.log`、`empty-feed.{png,nodes.txt}`、`fixture-empty/fixture-expect.txt`。
- **D4 导入导出各格式正/异常路径**：本轮不重跑全量（交叉引用既有 `DF-02`/`T11-R`/`RV-85` 证据：导入预览/替换/合并/取消/坏样本/legacy 等）；顶栏导入→SAF 与抽屉入口已核（TXT-04）。
- **D5 性能观感抽样（主观、不编数字）**：多义待巩固 120 行词表滚动 5 次、长按多选 2 词→「标已掌握」→BatchUndoBar「已标记已掌握 2 个词 + 撤销」→撤销（DB progress 120 行 SUM(state)=240 前后一致）、抽屉/设置长列表滚动：未见白屏/冻屏/ANR/FATAL；**模拟器 swiftshader 软件渲染下整体交互偏慢属环境**（量化见《性能基线报告（模拟器）》BM-02..05，仅模拟器；精确帧率/recomposition not-run）。翻面（背→正）正常；「提交并切下一卡」抓拍未命中（dump 时机），不据此下结论。证据：`R1-a/D5/d5-sample.log`、`s0..s9.*`。
- **A11Y 离线扫描（86 份 nodes）**：in-app 可点击节点仅 R1-A11Y-03 一例 < 48dp；小屏 720×1280@320 顶栏 4 图标 96×96px=48dp ✓；抽屉 scrim 条 76px 宽（38dp@320，点击外部关闭热区，非按钮，观察）；无 text/desc 的可点击节点均为系统组件（quicksearchbox 搜索条、systemui scrim、DocumentsUI），app 节点无缺失标签。对比度目视为定性（浅色 T11-R V6 正常；量化对比度 not-run；评审有对比度 token 议题）。证据：`tools/r1a-a11y-scan.cjs` 输出（工作目录）、`R1-a/UI/d2-small/*.nodes.txt`。

## 3. 覆盖记录

| 项 | 覆盖 | 证据目录 |
|----|------|----------|
| D1 浮层/遮挡（默认配置） | feed 正/档位选择器/抽屉（顶+滚动）/设置（顶/中/底）/搜索 | `R1-a/UI/sweep-default/`、`R1-a/UI/sweep-settings.log` |
| D1 TD-05 两候选 | 候选 1（R1-UI-04）85 复验 confirmed（P2）；候选 2 未复现 | `R1-a/UI/r1-td05a/`、`r1-td05b/`；`RV-85/df06/` |
| D1 T11 观察 ①②③ 复核 | 横屏+横幅 / 短屏 1080×860+横幅 / 手势说明压横幅 → 全部复现（R1-UI-01/02/03） | `R1-a/UI/r1-t11obs/` |
| D1 新发现（崩溃） | DF-06 / R1-DATA-01（P0，2/2）→ 85 verified | `R1-a/UI/r1-td05a/`；`RV-85/df06/` |
| D2 配置适配 | font_scale 1.3 / 小屏 720×1280@320 / 横屏（无横幅）feed+抽屉+设置 | `R1-a/UI/d2-font13/`、`d2-small/`、`d2-landscape/` |
| D3 长文本/截断/滚动（85，长文本夹具） | 长词头/长音标/长释义/长例句/长译文/长助记/长笔记/多义 4 义项（正/背/滚动）/超长库名（顶栏+抽屉）/超长卡片夹名/集合词表（新入待学 400 行 + 提示行 TXT-03）/集合六卡 | `R1-a/D3/`（`fixture/`、`a0/a1`, `f0..f5`, `h0..h3`, `g0..g5`） |
| D3 导入入口 / 设置提醒 / 备份 / 卡片夹 / 统计 / 首启（85） | 顶栏导入→SAF（TXT-04）；设置：提醒展开+时间选择器、备份与换机展开；卡片夹基线 0 词；学习统计基线；新装首启引导 3 步+稍后设置 | `R1-a/D4/`、`R1-a/D3/b0/b1/f4`、`perf-20261221/manual/` |
| D4 数据路径 | ① 升级 `install -r` 85→85：firstInstallTime 不变/07 数据保留、7 文件 IDENTICAL、feed 正常；② 空词库（0 词自定义库）：空态「这一组已刷完/共 0 词·已学 0·待复习 0」+「从头再看/选择词库」；③ 恢复/坏样本/legacy（RV-85 DF-08 观察关闭）；④ 批量撤销/抽屉撤销/BatchUndoBar（RV-85 T12 verified + D5 抽样）；⑤ 智能集合 0 命中卡（「无」）/卡片夹空夹/统计 0 值 | `R1-a/D4/{d4-upgrade.log,upgrade-feed.*,d4-empty.log,empty-feed.*}`、`R1-a/D5/`、`qa/evidence/sim-20261220/RV-85/` |
| D5 性能观感抽样（85；只记观感，不编帧率数字） | 翻面（背→正）、多义待巩固词表 120（bm04 夹具）滚动 5 次、长按多选 2 词→标已掌握→BatchUndoBar「已标记已掌握 2 个词+撤销」→撤销（progress 120 行 SUM(state)=240 前后一致）、抽屉/设置长列表滚动：**未观察到 ANR/冻屏/白屏/FATAL（fatal 0 anr 0）**；模拟器 swiftshader 软件渲染下交互整体偏慢（与《性能基线报告（模拟器）》BM-02..05 量级一致，属环境）；精确帧率/recomposition 数值 **not-run**（量化见 BM 基线，仅模拟器）。 | `R1-a/D5/{d5-sample.log,s1..s9.*}`；`qa/性能基线报告（模拟器）.md` |
| A11Y 抽样（85/84 节点离线） | 触控目标扫描（R1-A11Y-03）、无标签可点击（仅系统组件）、小屏 48dp 复核、对比度目视 | `tools/r1a-a11y-scan.cjs`（输出见 §2）；`R1-a/UI/d2-small/` |

## 4. 边界与残留披露

- **not-run / 环境限制**：真机全部项（D6 真机 7 项，按约定暂缓）；TalkBack 主路径抽查（仅离线 A11Y 扫描 + 目视）；搜索页软键盘顶起遮挡（模拟器为硬件键盘）；精确帧率/recomposition（D5 只记观感，量化仅模拟器 BM 基线，真机 NR-10 not-run）；分屏/小窗/平板/折叠屏与其它 Android 版本。
- **跨阶段证据引用**：恢复/坏样本/legacy → `qa/evidence/sim-20261220/RV-85/`（DF-08 观察关闭）；T12 撤销语义 → RV-85；横幅遮挡修复 → `T11-R`；83 补证 → `NR-RV-83`。
- **数据基线**：每轮实验前快照、后逐字节还原（7 文件 IDENTICAL）并 finalize；设备终态 = release 85、unroot（uid=2000）、screen_off_timeout=60000 / stay_on_while_plugged_in=0、fatal 0。

## 5. WS5/WS6 验收预备（按 12-22 晚评审决议 D-B1~5 / D-A1~5（权威）＋老板 seq=559 / PM seq=564/586 / 计划 v1.4；待实现出件后由 PM 派单执行）

> 本版已按决议记录更新：D-B2 Pages 超时/重试/失败提示+版本防缓存参数+**实测国内网络下载（QA 实测复核；不稳定报 PM 转老板定镜像/备用源）**；D-B5 **失败/取消/中断也要清理临时包（.part/临时 zip）**；D-A1 开关文案写明仅管 App 更新、词库包下载不受其限、联网只下载不上传学习数据；**D-A3 不允许 not-run：91 发包前老板真机干净装 90 → 应用内下载安装 91（覆盖校验/取消/降级拒绝）**；D-A4 86 起专用 release 证书（85→86 卸载重装）。

**B · 词库包应用内下载与管理（1.29.0(90)，1-2~1-5；权限 90 = 现 release 4 项（主清单 3：POST_NOTIFICATIONS/RECEIVE_BOOT_COMPLETED/RECORD_AUDIO + androidx 自动 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION）+ INTERNET = 五权限）**
1. 新装仅内置 CET4；其余内置（CET6/IELTS/考研 等）为下载包；词库列表显示 名称/词数/大小/已下载态；下载（进度+取消+sha256 校验，错则拒绝）/删除/重新下载；清单 `packs.json` 可扩展（新增词库无需发 App 新版）。
2. 全部词库含内置均可删除；**删空后显示空态并引导去词库页下载**；删空后不复活内置/demo（seed 语义=首次引导）。
3. **删除后残留扫描 = 0（QA 验收重点）**：白名单——`banks/bank_words` 无该库、`review_log/learning_events/spell_log` 无该 bank_id（原记录按既有口径改 -1）、`cacheDir/packs` 无该 id 的 zip/part、prefs 的 `resume_/last_ord_/last_word_/widget_bank_` 清掉；**允许保留**：`ciyi_packs` 的 `asset_seed_cet4` 防复活标记、`lexicon/progress/personal_word_content/folder_items/achievement_unlocks`（跨库共享既有口径）、`filesDir/backups` 自动快照（既有 AutoBackup 策略）。删除后仍可重新下载。
4. **85→90 升级**：保留老用户既有库与进度（老内置库标「本地」可删；自定义库不在包页删）。
5. 离线/下载失败：超时/重试/失败提示明确、可重试；**D-B5：导入成功即删 zip；失败/取消/中断也清理临时包（.part/临时 zip）**（残留扫描含临时包目录检查）。
6. **D-B2 国内网络实测（QA 配合复核）**：Pages 托管 `packs.json`/`latest.json` 必须带超时/重试/失败提示+版本防缓存参数；模拟器实测国内网络下载（成功率/耗时/失败提示）；不稳定则报 PM 转老板定国内镜像/备用源。
7. 权限/门禁：90 变体权限 = 五权限（含 INTERNET）；sidecar permissions 与门禁白名单断言同步；CHANGELOG/README/交接文档 §5 修订注明 seq 559。

**A · 应用内自动更新（1.29.1(91)，1-6~1-9，六权限：+ REQUEST_INSTALL_PACKAGES）**
1. `latest.json`（Release asset，稳定 URL `releases/latest/download/latest.json`；字段 versionCode/versionName/apkUrl/sha256/sizeBytes/changelog/releasedAt/minSdk）；启动节流 24h + 「更新提示」开关默认开（独立 `ciyi_updates` prefs，**不入备份/Settings 快照**）+ 设置页手动「检查更新」；**D-A1 文案**：开关仅管 App 更新、**词库包下载不受其限**，并写明**联网只下载、不上传学习数据**。
2. **开关关 = 零网络**（网络审计验证）；**网络审计**：仅清单/词库包/APK 的域名与路径（HTTPS + 主机白名单 + 重定向逐跳校验），**无任何学习数据上传**。
3. 有新版弹窗（版本号+更新日志）→ 下载（进度可取消）→ 校验 sha256/size（错则拒绝）→ FileProvider + ACTION_VIEW 调起系统安装；`REQUEST_INSTALL_PACKAGES` 未授权引导；返回续装（方案口径）。
4. 降级保护：versionCode 只升不降 + minSdk 检查；缓存清理。
5. 权限/门禁：91 变体权限 = 六权限；sidecar 6 权限、门禁权限断言（白名单+必需集+新负对照）核验；文档同步。
6. **D-A3 老板真机必测（不允许 not-run）**：91 发包前老板真机 **干净装 90 → 应用内下载安装 91**（新证书 85 不能覆盖）；必测：覆盖校验（sha256/size）、下载中取消、降级拒绝（旧 latest.json/同版本/低 versionCode）、未知来源安装引导。QA 预备：用例清单 + 记录模板 + 证据归档规范（截图/系统界面/日志由老板执行采集，QA 整理归档）；PM 协调老板窗口；模拟器侧验 intent/sha256/取消/降级/开关关零网络/网络审计 先行。
