# R1-c-89 补验批第一段 · 阶段简报（QA · 模拟器）

> 口径：seq=978 补验批第一段（优先机械/脚本项 TD-02/03、TD-07 读类 12、DF-07、TXT 全项、TD-05/UI-04）。
> 设备：emulator-5554（AVD ciyi_test），89/1.28.12（原发布件 sha `3eb40183…dc0b`），`adb root`。
> 结论：**本段 6 项全部通过（PASS）；无新增缺陷**；2 条观察（O-89-1/2）供 90 参考；3 条方法/口径说明如实披露。
> 时间线：05:03 起跑；05:23 运行环境中断（脚本/模拟器停止，08:00 收尾未执行）；11:13 模拟器冷启后续跑，**11:26 收尾还原 89 干净基线**并 finalize。中断期间设备未被人为改动（重启后核对 DB 表/基线正常）。

## 1. 结论总表

| 项 | 结果 | 关键证据（工作目录 `A:\projects\ciyi_qa_work\sim-20261220\R1-c-89\`） |
|---|---|---|
| TD-05 / UI-04 底部槽统一（持锁失败条） | ✅ PASS | `other/ui04.log`、`other/ui04-locked.{nodes.txt,png}`、`other/ui04-recovered.*`、`other/ui04-assert.log` |
| TD-02 恢复提示裁切（设置页恢复成功/错误） | ✅ PASS | `other/offline-td02-txt.log`（K4 既有 nodes 回放 `r1c-assert td02`） |
| DF-07 / F-87-1 ScreenMessage 可见（增/删/建 + 重复） | ✅ PASS | `df07/df07.log`、`df07/dup-shot-immediate.png`、`df07/df07-*.nodes.txt` |
| TD-07 读类 12 处守卫 | ✅ PASS（12/12） | `read12/read12c.log`、`read12/read12d.log`、`read12/b1b.log`、`read12/b1c.log`、`read12/a*-ciyi.log` |
| TD-03 SharedPreferences commit 6 处 | ✅ PASS | `other/offline-td02-txt.log`（源码/接线）+ `read12/read12d.log`（设备 prefs 读回） |
| TXT 全项（文案统一/禁用词） | ✅ PASS | K3（txt01–04，见 K 关键子集简报）+ `other/offline-td02-txt.log`（89 发布树静态扫描） |

## 2. 逐项结果

### 2.1 TD-05 / UI-04 底部槽统一（04:49–04:50）
- 注入：写锁（`BEGIN IMMEDIATE` 14s）→ 卡片翻面触发进度写失败。
- 结果：底部失败条 overlay「保存或载入未完成，学习已暂停」box `[38,2059][570,2125]`，TextButton「重新载入已保存的位置」`[817,2093]`，与卡背 hint 无重叠（`cardHintHits=1`，`msgHits=0`）；logw「进度刷新失败，保留上次结果」；pid 9901 不变、appfatal=0；解锁后点重试 → overlay=0、卡片恢复；`r1c-assert ui04` 4/4 PASS（`RESULT ui04 bad=0`）。

### 2.2 TD-02 恢复提示裁切（离线回放 K4 节点）
- `r1c-assert td02` 2/2 PASS：
  - 恢复成功「已恢复：新增 7826 词 · 1 条进度 · 1 条复习记录 · 1 条卡片夹」box `[99,1656][974,1722]`，bottomMargin=618px；
  - 坏样本错误「备份缺少字段 word_tags」box `[99,1840][459,1906]`，bottomMargin=434px。
- 均在屏内且底部留白 ≥22px（8dp），不再被底部裁切；实机抽页 K4 截图（restore-05 / bad-df08）一致。

### 2.3 DF-07 / F-87-1 详情与卡片夹 message 可见（04:51–04:56，+05:01 补证）
| 子项 | 注入 | logw | 可见性/状态 | 结论 |
|---|---|---|---|---|
| a) addWordTag 失败 | 写锁 10s | `addWordTag 失败：database is locked (code 5 SQLITE_BUSY)` | ScreenMessage「添加标签失败，请重试」`[61,309][391,375]`；word_tags=0；解锁重试 → 1、chip=1 | ✅ PASS |
| b) addWordTag 重复 | 同标签再添加 | —（非失败） | word_tags=1、chip=1 不重复；**即时截图 `df07/dup-shot-immediate.png` 见顶部绿条「该标签已存在」**（uiautomator dump 因 2.5s 自清窗口未捕获，非缺陷） | ✅ PASS |
| c) deleteManualRecall 失败 | 写锁 + 注入 1 条 MANUAL 事件 | `deleteManualRecall 失败：database is locked (code 5 SQLITE_BUSY)` | ScreenMessage「删除手动回忆记录失败，已保留上次状态，可重试」；manual=1 保留；解锁重试 → manual=0、条目消失 | ✅ PASS |
| d) createFolder 失败 | 写锁 | `createFolder 失败：database is locked (code 5 SQLITE_BUSY)` | ScreenMessage「新建卡片夹失败，请重试」`[61,309][424,375]`；folders 1→1；解锁重试 → 1→2、qafolder=1 | ✅ PASS |
- 未抽：addToFolder/removeFromFolder 弹窗内联消息（本轮 not-run；A4 锁注入时已实见同弹窗内联红字路径）。

### 2.4 TD-07 读类 12 处守卫（全部 PASS，12/12）
注入口径（如实披露）：设备 DB 为 **WAL** 模式，`BEGIN IMMEDIATE`/`BEGIN EXCLUSIVE` 不阻塞读（已探针证实）；且 App 持连接时无法取得 EXCLUSIVE 锁（探针 holder 报 `database is locked (5)`）。故运行期读失败采用 **`ALTER TABLE … RENAME TO qa_bak_*`** 制造 `SQLITE_ERROR (no such table)`，冷启两处读用 `review_log` 重命名后冷启；测试后立即改回。守卫路径均为 `onReadFailed(op,e,ReadRefreshMessages.*)`（与锁注入相同 try/catch 通道）。

| # | 操作 | 注入 | 失败日志 `W ciyi`（实测） | 状态保留 / 无崩 | 恢复后重试 |
|---|---|---|---|---|---|
| 1 | refreshStats | review_log 改名 + 冷启 | `refreshStats 失败：no such table: review_log (code 1 SQLITE_ERROR): …, while compiling: SELECT COUNT(*) FROM review_log r JOIN lexicon l …` | 卡片 system 正常载入、appfatal=0 | 还原+重拉 → logwRS=[]、卡片正常 |
| 2 | computeAdaptiveSuggestion | 同上 | `computeAdaptiveSuggestion 失败：no such table: review_log (code 1 SQLITE_ERROR): …, while compiling: SELECT CASE WHEN r.grade<=2 …` | 同上 | 同上（logwCAS=[]） |
| 3 | refreshBanks | banks 改名 + 评分提交（熟词+上滑） | `refreshBanks 失败：no such table: banks (code 1 SQLITE_ERROR)` | 卡片推进到下一张 part、appfatal=0 | 还原+再评 → 推进 area、logwRB=[] |
| 4 | updateSearchQuery | lexicon 改名 + 输入（sys→sysx） | `updateSearchQuery 失败：no such table: lexicon (code 1 SQLITE_ERROR)` | edit=sysx；旧 5 条命中保留 | 还原+DEL+t → syst 5 条 |
| 5 | openWord | lexicon 改名 + 点结果 | `openWord 失败：no such table: lexicon (code 1 SQLITE_ERROR)` | ScreenMessage「词条详情读取失败，已保留上次内容，可重试」（截图 `read12/a3-locked-openword-msg.png`）；appfatal=0 | 还原+重点 → 「词条详情」+ 释义「系统；体系」 |
| 6 | foldersOfWord | folder_items 改名 + 详情→放入卡片夹 | `foldersOfWord 失败：no such table: folder_items (code 1 SQLITE_ERROR)` | 弹窗内联红字「卡片夹读取失败，已保留上次结果，可重试」+ 顶部 ScreenMessage（截图 `read12/a4-locked-dialog-msg.png`）；appfatal=0 | 还原+重开弹窗 → 卡片夹列表 |
| 7 | loadRecentHits | lexicon 改名 + 打开搜索页 | `loadRecentHits 失败：no such table: lexicon (code 1 SQLITE_ERROR)` | 搜索页正常打开（无最近查看区）、appfatal=0 | 还原+回首页+重开搜索 → 「最近查看」=1（level） |
| 8 | loadLeeches | lexicon 改名 + 抽屉→难词处理 | `loadLeeches 失败：no such table: lexicon (code 1 SQLITE_ERROR)` | 难词处理页保留旧态（当前词库没有难词）、appfatal=0 | 还原+重开 → 页面正常 |
| 9 | loadSmartCollections | lexicon 改名 + 抽屉→智能集合 | `loadSmartCollections 失败：no such table: lexicon (code 1 SQLITE_ERROR)` | 页 header=1、新入待学=0（旧态）、appfatal=0 | 还原+重开 → 新入待学=2 |
| 10 | openCollection | lexicon 改名 + 点新入待学 | `openCollection 失败：no such table: lexicon (code 1 SQLITE_ERROR)` | 智能集合页保留（新入待学=2）、appfatal=0 | 还原+重点 → header=1、rows=10 |
| 11 | refreshFolders | card_folders 改名 + 抽屉→卡片夹 | `refreshFolders 失败：no such table: card_folders (code 1 SQLITE_ERROR)` | 卡片夹页打开（header=4）、appfatal=0 | 还原+重开 → 「1 个夹 · 共 0 词」+ 新建卡片夹 |
| 12 | loadFolderWords | folder_items 改名 + 点夹行 | `loadFolderWords 失败：no such table: folder_items (code 1 SQLITE_ERROR)` | 页 header=2、appfatal=0 | 还原+重开 → 「这个夹还是空的…」 |

- 12 项全程 pid 不变（进程未重启）、appfatal=0；每项测后 `tabs` 校验表名已还原；脚本终态 5 表均正常。
- 补充探针（未计入 12 项）：force-stop 后持 EXCLUSIVE 锁冷启 → DB 打开先失败于 `WordRepository.seedBuiltinIfNeeded(WordRepository.kt:50)`（`SQLiteDatabaseLockedException: database is locked (code 5 SQLITE_BUSY)`，栈 `MainViewModel.kt:396`），App **未崩**（appfatal=0）但显示空态「这一组已刷完 / 共 0 词」+ 瞬态 message「词库载入失败：…」；解锁重拉恢复正常。见观察 O-89-2。

### 2.5 TD-03 SharedPreferences commit 6 处
- 源码复核（89 发布树 `aa37a28`）6 处均在且失败 `Log.w`：`Reminder.kt:129/155/163/253`（取消/贪睡清除/已排程清除/投递历史）、`LocalSettingsStore.kt:10/19`（read/migrate+commit 结果检查）、`MainViewModel.kt:2762`（设置回滚 commit 失败）。
- JVM 接线用例：`R1cWiringTest.allSixCommitSitesCheckResultAndLogWarnings`（89 出件门禁 127/1255 与 87be87a 128/1256 均 0 失败；含变异反证）。
- 设备读回：设置→卡片显示→「音标」开关：`show_phonetic` `true`→点击后 `false` → force-stop 后读 prefs 仍 `false` → 冷启进设置「音标」行正常显示；`LocalSettingsStore` 无 warning 日志（`read12/read12d.log` TD-03 段、`read12/td03-*.nodes.txt`）。

### 2.6 TXT 全项
- K3 已覆（89 关键子集）：txt03 新 hint 文案在屏、txt04 顶栏/抽屉「导入词本」、txt01 --forbid 旧词、txt02 命中 0。
- 静态扫描（`aa37a28` 发布树，`other/offline-td02-txt.log`）：
  - 「其它」仅 2 处**注释**（ProgressRefreshGuard.kt:29 / WriteActionGuard.kt:24），UI 文案 0 处；
  - 旧入口文案「导入自定义词本 / 重命名词库 / 删除词库」作为按钮文案 0 处（命中仅为「已删除词库」兜底名与「不会删除词库」说明）；
  - 统一入口「导入词本」3 处（AppRoot.kt:663 / AppTopBar.kt:117 / CiyiDrawer.kt:174）；
  - `R1cWiringTest.copyFixesCoverHintTerminologyAndImportNames` 在 JVM 门禁覆盖。

## 3. 观察与方法说明（如实披露，不计缺陷）
- **O-89-1（观察，低）**：openWord 读失败且无「上次内容」时，详情页正文占位显示「词条不存在」，同时顶部 ScreenMessage 正确显示「词条详情读取失败，已保留上次内容，可重试」（`read12/a3-locked-openword-msg.png`）。建议 90 评估占位文案是否改为「载入失败」类中性措辞（非阻塞）。
- **O-89-2（观察，低）**：冷启时 DB 完全不可用（EXCLUSIVE 锁）→ App 不崩，但落在空态「这一组已刷完 / 共 0 词」+ 瞬态「词库载入失败：…」（2s 自清），无持久重试入口；解锁重拉即恢复。属极端冷启 DB 不可用场景，是否加持久失败条由 PM/Dev 评估（非 TD-07 读守卫项）。
- **方法说明 1**：TD-07 读类注入为「重命名表 → SQLITE_ERROR」，非 `SQLITE_BUSY`（WAL 限制，见 §2.4）；若要求必须 SQLITE_BUSY 读失败，需代码注入或切 journal 模式，本环境不可行。`read12/` 下 `s1*` / `s2a*` / `s2b*` / `s3*` 为首次 WAL 写锁探针（BEGIN IMMEDIATE 下读全部成功、未阻读，故未计入 12 项）；正式读类证据为 `a1*–a9*`、`b1b*`、`b1c*`、`b2*`。
- **方法说明 2**：ScreenMessage 2.5s 自清，uiautomator dump（≈4–6s）常错过（A3/A4/A8/A9 nodes msg=[]）；已用点击后 ~1s 即时 `screencap` 证明 A3/A4 可见，DF-07 重复消息同理（`dup-shot-immediate.png`）。
- **方法说明 3**：A1 首次 retry 未真正离开搜索页（IME 吞 BACK，页面同实例未重触发 LaunchedEffect）→ 已重做 A1redo（back_to_feed 后重开）确认真实恢复；B1 首次评分手势 v1（540,1500→600,240ms）未提交，改用 v2（540,1700→400,450ms）成功；均为测试手势问题，非产品缺陷。

## 4. 设备终态（wrapup 11:26）
- 基线还原：`R1-c-89/state/base.tar` → `HASH CHECK: 7 files IDENTICAL to baseline OK`（`wrapup/restored.sha256`）。
- 配置复位：wm 1080×2340 / 440、font_scale 1.0、accel_rot 1、user_rot 0、screen_off_timeout 60000、stay_on 0、theme DARK。
- preflight：`versionName=1.28.12 expected_sha256=3eb40183…dc0b match=YES`（`wrapup/preflight.out`）。
- `sop.sh finalize R1-c-89 --rooted` → `[ok] 收尾完成`；终态：`uid=2000(shell)`、pid 空、`89/1.28.12`、`fatal_after_finalize(app)=0`、`/data/local/tmp/qa_*` 无、`/sdcard/Download/qa-*` 无（`wrapup/post-final.txt`）。
- 设备持 89 干净基线（未 root），可续跑下一窗。

## 5. 产物与归档
- 工作目录：`A:\projects\ciyi_qa_work\sim-20261220\R1-c-89\`（png/raw xml/base.tar 留工作目录）；本报告 `R1-c-89/other/STAGE-REPORT.md`。
- 仓库证据：`qa/evidence/sim-20261220/R1-c-89/`（重归档后 197 文件，含本段新增 other/df07/read12/wrapup 文本）+ `MANIFEST.sha256` 同步更新（总 1295 行）。
- 待 PM 提交（QA 仅写 QA 路径，未 commit）：`qa/evidence/sim-20261220/R1-c-89/`、`qa/evidence/sim-20261220/MANIFEST.sha256`、`qa/R1-c-89-补验批第一段阶段简报（QA）-20261225.md`。
- 未跑（余量，排 12–14 或 22–08 窗）：PERF-02/03/04、A11Y-03 主用例、R0–R6 走查/BM、TD-06 余例（合并导入/中断/取消/异态）、DF-07 addToFolder/removeFromFolder 弹窗消息抽验、F-89-1 恢复往返复验（等 90 出件）。
