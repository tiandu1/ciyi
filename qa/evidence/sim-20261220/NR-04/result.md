# NR-04 执行记录 · 进程被杀与断电故障注入

> 状态：**已执行**（1.28.2(79)，2026-12-20 05:48–06:37 +0800，模拟器 AVD ciyi_test / emulator-5554）。
> 被测：1.28.2(79)（versionCode 79 / versionName 1.28.2；设备 base.apk sha256 `db95a710…6c97`，preflight match=YES）。
> 方案：`A:\projects\ciyi\qa\模拟器补证runbook.md` §3.3；核对口径：`expectations.md` §3。
> 证据目录：`A:\projects\ciyi_qa_work\sim-20261220\NR-04\`（本文件同目录）。
> counts 六元组（下文简写）= `review_log / 有效REVIEW / 有效REVIEW且log_id非空 / progress / undo_stack / page`（page 为学习流 settledPage 序号：3=area 4=against 5=provide 6=point 7=follow 8=within 9=local 10=although 11=fact）。

## 0. 前置
- [x] preflight + 基线快照：`preflight.txt`、`base.tar`（7,778,816 B，sha256 `e9715128…a8eb039`，7 files，含 files/backups 3 个自动备份）、`base-files.sha256`、`base.ls.txt`、`base.meta`、`cmd.log`。
- [x] App 前台学习流，`uiautomator dump` 取节点（不写死坐标）：**正面上滑** `input swipe 540 1800 540 500 200` 触发「默认熟词档 GOOD」提交（`FeedPager settledPage → onPageChanged → persistStudy(marks)` 单事务）；设备端注入脚本 `tools/nr04-round2-device.sh`（A）/ `tools/nr04-reboot-device.sh`（B）/ `tools/nr04-run-a.sh` / `tools/nr04-run-b2.sh`（宿主编排）。
- [x] 初始读数 `verify-before.json`（label NR-04-before，checkedAt 2026-12-19T21:49:14Z）：PASS fail=0 warn=0；counts：banks 4 / lexicon 7826 / bank_words 19158 / **progress 0 / review_log 0 / learning_events 1（REVIEW revoked=1，历史遗留）/ undo_stack 0 / study_resume 4**。
- 校准探针（不 kill，`tools/nr04-calib-device.sh` / `nr04-calib2-device.sh`）：背面上滑 `no_change`（背面多义词卡不吃竖向拖拽）→ 改正面；`changed c0=1 c=2 t_swipe_end=1797717335497 t_seen=1797717335647 delta_ms=150 iters=0` → **提交在 swipe 返回后 ≤150ms 首次可见**（设备端 sqlite 轮询分辨率 ~150ms，单样本）。校准 2 轮共提交 2 条（review_log 0→2，停 page 3=area）→ 即 R1 起点 counts=2/2/2/2/2/3。

## 1. 子场景 A：评分提交中强杀（10 轮，`kill -9`）

杀法（设备端）：`input swipe 540 1800 540 500 200` 返回（t_swipe_end）后 sleep D ms → `kill -9 $(pidof com.ciyi.app)`（root shell）；杀后立即直读 `review_log` 计数（c_after_kill）。每轮重启 App → dump/shot → 重启后 counts。

| 轮次 | 延迟档 | 杀前 UI 状态 | 杀方式（kill 距 swipe 返回 / swipe 耗时） | 重启可进学习流 | FATAL | review_log Δ | learning_events Δ | 判定（提交前/后整步 或 半写） |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 0ms | area (p3)，counts 2/2/2/2/2/3 | kill -9 @ +117ms（span 418） | 是（area） | 0 | 0 | 0 | 提交前被杀：整步未落库，重启仍 area |
| 2 | 50ms | area (p3) | kill -9 @ +220ms（span 489） | 是（against）※ | 0 | +1（2→3） | +1 | 提交后整步：card 3→4 (against)，counts 3/3/3/3/3/4 |
| 3 | 100ms | against (p4)，counts 3/3/3/3/3/4 | kill -9 @ +333ms（span 437） | 是（against） | 0 | 0 | 0 | 提交前被杀：整步未落库，重启仍 against |
| 4 | 150ms | against (p4) | kill -9 @ +334ms（span 505） | 是（provide） | 0 | +1（3→4） | +1 | 提交后整步：card 4→5 (provide)，counts 4/4/4/4/4/5 |
| 5 | 200ms | provide (p5)，counts 4/4/4/4/4/5 | kill -9 @ +448ms（span 423） | 是（provide） | 0 | 0 | 0 | 提交前被杀：整步未落库，重启仍 provide |
| 6 | 300ms | provide (p5) | kill -9 @ +615ms（span 466） | 是（point）※ | 0 | +1（4→5） | +1 | 提交后整步：card 5→6 (point)，counts 5/5/5/5/5/6 |
| 7 | 0ms | point (p6)，counts 5/5/5/5/5/6 | kill -9 @ +61ms（span 493） | 是（point） | 0 | 0 | 0 | 提交前被杀：整步未落库，重启仍 point |
| 8 | 100ms | point (p6) | kill -9 @ +231ms（span 497） | 是（follow）※ | 0 | +1（5→6） | +1 | 提交后整步：card 6→7 (follow)，counts 6/6/6/6/6/7 |
| 9 | 200ms | follow (p7)，counts 6/6/6/6/6/7 | kill -9 @ +460ms（span 502） | 是（follow） | 0 | 0 | 0 | 提交前被杀：整步未落库，重启仍 follow |
| 10 | 300ms | follow (p7) | kill -9 @ +519ms（span 402） | 是（follow） | 0 | 0 | 0 | 提交前被杀：整步未落库，重启仍 follow |

- 合计：提交后整步 **4 轮**（R2/R4/R6/R8，review_log 2→6）、提交前整步丢失 **6 轮**（R1/R3/R5/R7/R9/R10）、**半写 0 轮**；10 轮 FATAL 全 0（`fatal-1..10.txt` 均 0 字节）；重启后首启 App 均可进学习流（`ui-post-*.xml` + `shot-a-*.png`）。
- ※ R2/R6/R8 的 `ui-post-*.xml` 是**过期 dump**（仍为杀前卡片），以同轮 `shot-a-2.png`(against) / `shot-a-6.png`(point) / `shot-a-8.png`(follow) 与 counts 为准。
- 杀后直读 c_after_kill：提交轮 = 新值（3/3/4/5/6），未提交轮 = 旧值（2/3/4/5/6）→ 与重启后 counts 一致，无「杀后读旧、重启变新」或反向。
- 未提交暂存与「半写」分开记录：未提交轮次均为**整步丢失**（五元组 counts 不变 + 重启后卡片仍为原词，重新上滑即提交，无残留暂存/无待写盘）。注：本轮**未单独做「翻面后未评分→被杀→重启」**（未评分无 pending 写盘）——记 not-run，残余风险低。
- [x] 10 轮后全量核对：`tools/sop.sh pull-db NR-04` → `node tools/verify-db.cjs NR-04/db-after/ciyi.db --expect-version 15 --json-out NR-04/verify-after-kill.json` → **PASS（fail=0, warn=0）**；counts：progress 6 / review_log 6 / learning_events 7（REVIEW revoked=0 ×6 + revoked=1 ×1）/ undo_stack 6 / study_resume 4 / spell_log 0 / card_folders 1 / folder_items 0 / word_tags 0 / banks 4 / lexicon 7826 / bank_words 19158；checks 全 ok（integrity ok、tail_progress mismatch=0 progressRows=6、event_json bad=0 of 7、event_chain breaks=0、undo_orphans 0、undo_cap rows=6）。该份 db 另存 `db-after-kill/`。

## 2. 子场景 B：断电模拟（`adb -s emulator-5554 reboot`）

注入：`input swipe 540 1800 540 500 200` 返回后 sleep D ms → `adb reboot`（设备端脚本记 `t_pre_reboot`；宿主发 reboot 并发 `reboot_rel_swipe_end`）。重启后先读 counts（mid，未启 App）→ `am start` → dump/shot/fatal → 再读 counts（post）。
**原轮 B2、B3 注入无效**（reboot 后系统弹「System UI isn't responding」挡屏，swipe 未落到卡片：pre `ui-bpre-*.xml` card=[]、counts 未变）→ 按要求记 **not-run（注入无效）**，不改判定；随后以 `tools/nr04-run-b2.sh` 补轮（先 dump 确认卡片可见、点掉 ANR「Wait」再注入）3 轮。

| 轮次 | 延迟档 | reboot 前状态（卡，counts） | reboot 距 swipe 返回（span） | 重启耗时 boot_sec | 首启 App 正常 | FATAL | 一致性核对 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 原 B1 | 0ms | follow (p7)，6/6/6/6/6/7 | +26ms（500） | 148s | 是※（`shot-b-1.png`：within 卡片可见，但「System UI isn't responding」弹窗盖在 App 上；`ui-bpost-1.xml` card=[] 系弹窗所致） | 0 | 提交后一致：mid/post 7/7/7/7/7/8（→within） |
| 原 B2 | 100ms | —（卡片被 ANR 弹窗遮住，ui-bpre-2 card=[]，未 swipe 到卡片） | +206ms（364） | 156s | 首启 dump 被 ANR 弹窗挡（card=[]） | 0 | **无效轮（注入无效）→ not-run**：counts 7→7 未变，swipe 未落地 |
| 原 B3 | 300ms | —（同上，ui-bpre-3 card=[]） | +386ms（331） | 100s | 是（pid 1578，MainActivity，within） | 0 | **无效轮（注入无效）→ not-run**：counts 7→7 未变 |
| 补 B2-1 | 0ms | within (p8)，7/7/7/7/7/8 | +97ms（410） | 142s | 是（local p9；anr_boot=`anr@540,1375>Wait` 已点掉） | 0 | 提交后一致：mid/post 8/8/8/8/8/9 |
| 补 B2-2 | 100ms | local (p9)，8/8/8/8/8/9 | +299ms（414） | 293s※（含宿主挂起/emulator 退出空窗；06:29:04 冷启→06:31:12 boot_completed ≈128s） | 是（although p10） | 0 | 提交后一致：mid/post 9/9/9/9/9/10 |
| 补 B2-3 | 300ms | although (p10)，9/9/9/9/9/10 | +483ms（405） | 77s | 是（fact p11） | 0 | 提交后一致：mid/post 10/10/10/10/10/11 |

- 有效 B 轮 = 原 B1 + 补 B2-1/B2-2/B2-3（共 4 轮；原 B2/B3 记 not-run 注入无效，已由补轮覆盖对应延迟档 100/300ms）。4 个有效轮 reboot 距 swipe 返回 26–483ms，**全部为「提交后整步一致」**（adb reboot 是优雅关机，系统给进程留了收尾时间，在飞事务得以完成；未命中「提交前」分支——该分支已在 A 轮 6 轮覆盖：整步丢失、无半写）。
- FATAL 全 0（`fatal-b1..b3.txt`、`fatal-b21..b23.txt` 均 0 字节）；首启 App 均能进学习流，卡片与 counts 一致（提交后 page+1）。
- [x] 3 轮（补轮）后 `pull-db` + `verify-db --expect-version 15 --json-out NR-04/verify-after-reboot.json` → **PASS（fail=0, warn=0）**；counts：progress 10 / review_log 10 / learning_events 11（REVIEW revoked=0 ×10 + revoked=1 ×1）/ undo_stack 10 / study_resume 4 / spell_log 0 / card_folders 1 / folder_items 0 / word_tags 0；checks 全 ok（integrity ok、tail_progress mismatch=0 progressRows=10、event_json bad=0 of 11、event_chain breaks=0、review_log_count 10==10、undo_orphans 0、undo_cap rows=10）。该份 db 在 `db-after/`（含 -wal/-shm/sha256.txt）。
- [x] 命中窗口说明（如实）：校准探针单样本得提交可见 ≤150ms；但 A 轮实测提交可见时延**抖动明显**——kill 在 +220ms / +231ms / +334ms / +615ms 时已提交，在 +61ms / +117ms / +333ms / +448ms / +460ms / +519ms 时未提交（相邻两轮 333ms 未提交、334ms 已提交；448ms 未提交而 615ms 已提交）。故**命中窗口落在「提交前/提交后」两侧均有样本**（A 10 轮：6 前 4 后），不是「未命中窗口的通过」；B 轮 4 个有效样本全部落在「提交后」。提交落地时刻不可精确预测，只证明每轮杀/断后状态与 counts 严格一致、无半写。

## 3. 结果
- `verify-db` 最终输出：
  - `verify-after-kill.json`：**RESULT: PASS (fail=0, warn=0)**（A 轮后；label "NR-04 after 10 kill -9 rounds"）
  - `verify-after-reboot.json`：**RESULT: PASS (fail=0, warn=0)**（B 轮后；label "NR-04 after reboot rounds (B redo: B1 orig + B2-1..B2-3)"）
- 判定：**通过（1.28.2(79)）**。依据：A 10 轮 + B 4 有效轮覆盖提交前/提交后两种落地；每轮增量整步一致（review_log / 有效REVIEW / log_id非空 / progress / undo_stack 同步 +1 且 page +1，或全部不变），半写 0；integrity_check=ok 且全部一致性断言 PASS；FATAL 0；重启后首启 App 正常进学习流且进度一致。
- 版本适用性：1.28.3(80)（自动快照 word_tags / 破坏性操作清撤销凭据）、1.28.4(81)（备份读取与设置页错误显示）、1.28.5(82)（提醒 DST 排程）的改动面均**不触及**学习提交持久化路径（saveStudy → LearningJournal.markEntry/append → review_log/learning_events/undo_stack/study_resume 单事务），本结论按代码改动面对 1.28.5(82) 同样适用；**未在 1.28.5(82) 上重跑 NR-04**（不在 PM 指定的 4 项复验清单内）。
- 回滚：`tools/sop.sh restore NR-04` → `restore verified: 7 files identical`（`after-restore.sha256` 与 `base-files.sha256` diff 为空，`restore-diff.txt` 空）；`tools/sop.sh finalize NR-04 --rooted` → force-stop + unroot（adb shell uid=2000）+ 清 `/data/local/tmp/qa_*` + logcat -c。
- 证据清单（NR-04/ 下）：
  - 前置：`preflight.txt`、`base.tar`、`base.tar.sha256`、`base-files.sha256`、`base.ls.txt`、`base.meta`、`cmd.log`、`db-before/`、`verify-before.json`、`after-restore.sha256`、`restore-diff.txt`
  - A：`rounds-a.log`、`ui-pre-1..10.xml`、`ui-post-1..10.xml`、`shot-a-1..10.png`、`logcat-1..10.txt`、`fatal-1..10.txt`、`dbstat-1..10.txt`、`db-after-kill/`、`verify-after-kill.json`
  - B 原轮：`rounds-b.log`、`ui-bpre-1..3.xml`、`ui-bpost-1..3.xml`、`shot-b-1..3.png`、`fatal-b1..b3.txt`、`logcat-b1..b3.txt`、`dbstat-b1..b3.txt`
  - B 补轮：`rounds-b2.log`、`ui-b2pre-1..3.xml`、`ui-b2post-1..3.xml`、`shot-b2-1..3.png`、`fatal-b21..b23.txt`、`logcat-b21..b23.txt`、`dbstat-b21..b23.txt`、`ui-anr.xml`
  - B 后：`db-after/`（ciyi.db / -wal / -shm / sha256.txt）、`verify-after-reboot.json`
  - 工装（宿主）：`tools/nr04-run-a.sh`、`tools/nr04-run-b2.sh`、`tools/nr04-round2-device.sh`、`tools/nr04-reboot-device.sh`、`tools/nr04-calib-device.sh`、`tools/nr04-calib2-device.sh`、`tools/start-emulator.sh`
- 偏离与意外：
  1. `uiautomator dump` 偶发过期（R2/R6/R8 的 `ui-post-*.xml` 仍为杀前卡片）→ 以同轮截图 + counts 为准；已按「先 rm /sdcard/ui.xml 再 dump」执行，仍偶发。
  2. 背面多义词卡（OverflowColumn）吃竖向拖拽 → 校准首探 `no_change`；统一在**正面**上滑注入。
  3. 模拟器 reboot 后屡现「System UI isn't responding」弹窗挡屏 → 原 B2/B3 swipe 未落到卡片（记 not-run 注入无效 + 补轮清除）。补轮脚本先 dump 确认卡片可见并点掉「Wait」再注入。
  4. **补 B2-2（delay=100）执行中宿主机异常**：06:18:15 起 qemu 进程全部线程 `Wait, Suspended`（设备时钟冻结 22:18:15 GMT）；用 PowerShell P/Invoke `NtResumeProcess`（`tools/resume-emulator.ps1`）恢复（rc=0）后 adb 短暂回话随即 offline → emulator/qemu 进程消失；06:29:04 以 `-no-snapshot-load` 冷启 AVD（`tools/start-emulator.sh`），06:31:12 `sys.boot_completed=1`；B2-2 的 mid/post 读数在该次冷启后采集（06:31:43）。即 B2-2 语义 = 「delay=100 注入 + 断电（含宿主挂起→模拟器非正常退出→冷启）」，其 boot_sec=293s 含停机空窗、非正常重启耗时。同期宿主跑着 Dev 的 release-gate（06:15:41 起），宿主内存仅 ~1GB free（疑似诱因，未确证）。
  5. A 轮 R1 重启后 `mCurrentFocus=null`（瞬时；同轮 dump 卡片 area 可见），后续轮 focus=MainActivity，不影响判定。
