# NR-07 执行记录 · 空自定义夹升级与算法切换并发的设备端注入（含 NR-07-EXT）

> 状态：**已执行（1.28.2(79)，emulator-5554，通道 A adb root）**；A2/B1/B2/B3/NR-07-EXT 全部完成，无「不通过」项。
> 方案：`A:\projects\ciyi\qa\模拟器补证runbook.md` §3.4；口径澄清：`../../expectations.md` §2、§4。

## 0. 前置
- [x] preflight + 基线快照（`tools/sop.sh preflight NR-07` / `snapshot NR-07`）→ `preflight.txt`、`base.tar`（7,778,816 B，`base.tar.sha256`）、`base-files.sha256`、`base.ls.txt`（`base.meta`：HAS_BACKUPS_DIR=yes）；`restore-diff.txt` 为空、`after-restore.sha256` 记录还原后逐文件哈希
- [x] 路径选择：**A2**（构造 v14 库注入；无可实读的历史 dist 包，未走 A1）
- [x] 生成夹具：`v14-fixture.sqlite`（225,280 B，sha256 `ffa066d7558b81b52877f895013ba03fdc1fdbdeac57e899e8a4edd91926cbaa`，见 `v14-fixture.sqlite.summary.json`）
  - 实测：`ok=true`、`user_version=14`、`tables=20`（无 `word_tags`）、`card_folders=2`（卡片夹 id=1 is_default=1 / QA空夹 id=2 is_default=0，sort 0/1）、`folder_items=0`、`progress=2`、`learning_events=2`、`algorithm=SM2`
  - 注：夹具 `due` 值未手写构造，由生成脚本按当前时刻计算（见偏离 8）

## 1. A2 注入与升级
- [x] force-stop → `su 0 rm -f databases/ciyi.db-wal databases/ciyi.db-shm` → `adb push` → `cp` 到 databases/ciyi.db → `chown 10149:10149` + `restorecon`（`restorecon_ok`；`run-a2.log`、`db-lsZ-after-inject.txt`：`u0_a149 u0_a149 u:object_r:app_data_file`）
- [x] 注入后、启动前读数（`run-a2.log` PRE）：`uv=14 tables=20 word_tags_table=0 card_folders=[1|卡片夹|1|0;2|QA空夹|0|1;] folder_items=0 progress=2 events=2 algo=SM2 integrity=ok`（`pre-upgrade.sql` 9,549 B）
- [x] 启动 App（首次打开触发 onUpgrade 14→15）：`START pid=2627`，focus=`com.ciyi.app/com.ciyi.app.MainActivity`，`fatal-a2.txt` 0 字节，`shot-a2-first-open.png`（首页正常，不崩）
- [x] `pull-db` → `verify-db.cjs` → `verify-upgrade.json`：**PASS**（fails=0 warns=0；counts：banks 5 / lexicon 7829 / bank_words 19164 / progress 2 / learning_events 2 / review_log 0 / card_folders 2 / folder_items 0 / word_tags 0 / study_resume 1）
- [x] 升级后断言 `assert-upgrade.json`：**PASS**，fails=0

| 断言 | 期望 | 实测 | OK |
| --- | --- | --- | --- |
| user_version | 15 | 15 | OK |
| word_tags 表 | 存在且 0 行 | 存在，rows=0，索引 `idx_word_tags_tag` 存在 | OK |
| 新增表 | 仅 word_tags（+框架 android_metadata），不删表 | added=["android_metadata","word_tags"]，removed=[] | OK |
| card_folders | 2 行（卡片夹 id=1 / QA空夹 id=2，is_default 1/0）逐字段不变 | fix==after 完全一致 | OK |
| folder_items | 0 行不变 | 0 → 0，逐行不变 | OK |
| progress / learning_events | 2 / 2 逐字段不变 | 2/2 一致；learning_events 2/2 一致；review_log 0/0 | OK |
| algorithm | SM2 不变 | fix SM2 / after SM2 | OK |
| beforeMigration 快照文件 | 不应新增（v≥2 不走该分支） | `backups-before.txt` == `backups-after.txt`（4 行，无新增） | OK |
| integrity_check | ok | ok（升级前/后均 ok） | OK |
| 首次打开预期副作用（INFO 非 FAIL） | — | banks 1→5、lexicon 6→7829、bank_words 6→19164、study_resume 0→1（App 首次打开补齐内置词库/写学习续接） | 记录 |

- [x] App 内 UI：卡片夹页可见「QA空夹」→ 打开（空）/ 改名对话框 → 改名生效 → 删除确认 → 删除成功，全程无崩溃：`shot-ui-folders.png`、`shot-ui-empty-folder.png`、`shot-ui-rename-dialog.png`、`shot-ui-after-rename.png`、`shot-ui-delete-confirm.png`、`shot-ui-after-delete.png`
- [x] UI 验证后已还原基线快照再继续 B（`restore-diff.txt` 空 = 逐文件哈希一致）

## 2. B 算法切换并发/中断（1.28.2(79)，恢复基线后）
| 子场景 | 操作 | 期望 | 实测 | 结论 |
| --- | --- | --- | --- | --- |
| B1 快速连点切换 | 设置页 SM-2↔FSRS 5 连点，间隔 150ms（run1 + run2 两轮） | 不崩/无 ANR；UI 算法==`learning_meta.algorithm`==重启后；`SWITCH` 事件数=成功切换次数×progress 行数；reps/lapses 不清零 | 见下方 B1 明细 | 通过 |
| B2 切换中强杀 | 点击切换后 0/100/300ms `kill -9` 各 2 轮 + B2b 补轮（名义 40–90ms×6）+ B2c（D=0 立即 kill×2），共 14 轮 | 整步提交或整步回滚；`algorithm`、活动列（due_at）、`SWITCH` 事件三者一致；无半写 | 见 `b/b2-verdicts.md` | 通过 |
| B3 切换×评分并发 | 交替 tap 切换与评分 6 轮（每轮 1 次切换 + 1 次评分） | `markMutex` 串行无异常/无 ANR；收尾 `verify-db` 无 FAIL | 见下方 B3 明细 | 通过 |

### B1 明细（`b/b1-*.txt`）
- 基线读数 `b1-pre.txt`：`M algo=SM2 prog=2 sw=0 swF=0 swRev=0 rev=0 undo=0`；P1 `1|2|2.5|3|2|0|…|2|3`、P2 `2|3|2.6|10|4|1|…|3|10`
- run1（5 tap，gap 150ms，`b1-run.txt`）：pid 2752/2752；fatal 0 / anr 0；终态 `algo=FSRS prog=2 sw=2 swF=2 rev=0`；新增 SWITCH 仅 2 条（`S 3|1|…`、`S 4|2|…`）= 1 次生效切换 × 2 progress 行。**命中偏差**：首 tap 切换后设置页布局上移约 191px，后续 tap 落到他处 → 5 tap 仅 1 次生效（见偏离 4）
- run2（布局稳定后 5 tap，gap 150ms，`b1-run2.txt`）：pid 2752/2752；fatal 0 / anr 0；终态 `algo=SM2 prog=2 sw=12 swF=6 rev=0` = pre(sw=0) + 6 次成功切换 × 2 行（run2 的 5 tap + run1 的 1 次）；`S 5..14` 共 10 条新增 SWITCH，无缺无重；重现 UI==DB 一致
- 重启核对 `b1-after-restart.txt`：`M algo=SM2 prog=2 sw=12 swF=6 swRev=0 rev=0 undo=0`（与 kill 前一致，UI/DB/重启三方一致）
- reps/lapses 列（末两列）切换后仍为 `2|3`、`3|10`，**未清零**

### B2 明细（`b/b2-verdicts.md`，按 pre/post 读数重算）
- 汇总：总轮数 14 · **committed=12 · rolled_back=2 · HALF_WRITE_FAIL=0 · fatal=0 · anr=0**
- B2 主轮 6 轮（foreground input tap + sleep 0/100/300ms）：kill_rel 85/287/456/89/323/426 ms；6/6 committed；sw 14→16→18→20→22→24（每轮 +2 = 1 次切换 × 2 行）；新增 SWITCH 2/2 全 OK；kill 后立即读数 == 重启后读数
- B2b 补轮 6 轮（background input tap，名义 40–90ms）：kill_rel 164/148/269/221/228/256 ms；6/6 committed；sw 26→28→30→32→34→36
- B2c 补轮 2 轮（D=0 立即 kill + 目标 FSRS）：kill_rel 54/53 ms；2/2 **rolled_back**（sw 维持 36，algorithm 未变，新增 SWITCH 0 条）；无半写
- 全程未出现 HALF_WRITE_FAIL；`b2-r*-fatal/anr.txt` 均 0 字节

### B3 明细（`b/rounds-b3.log`、`b/b3-r*-*.txt`、`b/b3/db-after/`）
- 6 轮（R1 pid 7000；R2–R6 pid 7656，同进程内 `markMutex` 串行）：每轮 1 次切换（FSRS↔SM-2 交替，目标 FSRS/SM2/FSRS/SM2/FSRS/SM2）+ 1 次评分
- sw 36→38→41→44→47→50→54（+18 = 6 轮 × 3 progress 行；sw_exp 全对）；rev 0→1→2→3→4→5→6
- R1 与 R6 后重启核对：`restart home_ok=1 fatal=0 anr=0`，R6 后 `M algo=SM2 prog=5 sw=54 swF=26 swRev=0 rev=6 undo=6`，与第二轮切换结束时一致
- 全部轮次 `fatal=0 anr=0`；`verify.json`：**PASS**（fails=0；counts：progress 5 / review_log 6 / learning_events 62 = BASELINE 2 + REVIEW 6 + SWITCH 54 / undo_stack 6 / card_folders 1 / word_tags 0）
- `algo-assert.json`：**PASS**（fails=0 warns=0；checks：A_algo SM2、B_progress_active 5/5、C_switch_after_formula switch=54 bad=0、D1_batch_coverage batches=24 bad=0、其余项全 ok；reviewsByAlgo fsrs=3/sm2=3）

## 3. NR-07-EXT：DF-02 设备侧可达性（完整记录见 `ext/ext-record.md`）
- [x] ① 集合页「新入待学」多选 2 词（abandon / ability）→ 加标签 `qatag` → `word_tags`：`358|qatag`、`889|qatag`；`last_batch_undo|88` 存在（`SELECT key,length(value) FROM learning_meta WHERE key='last_batch_undo'` = `last_batch_undo|88`）；界面出现 BatchUndoBar「已加标签 2 个词 / 撤销 / ×」（`06-after-addtag.png`、`07-after-addtag.xml`、`08-after-batch-db.txt`）
- [x] ② 不点撤销 → 系统返回键回 feed（保留内存 hint）→ 抽屉「设置」→「备份与换机」→「从备份恢复」选 `qa-good-v13.json`（预览：4 个词库 · 7826 个单词）→「替换全部」→「确认替换」成功（`10-restore-dialog.*`、`11-confirm-replace.*`；成功依据 = DB 已替换 + 集合页「新入待学 1072 词」，因成功 message 在设置页不可见，见偏离 12）
- [x] ③ 恢复后查询 `last_batch_undo`：**仍在（88 B，值为 `{"kind":"TAG_ADD","items":[{"id":889,"had":false},{"id":358,"had":false}],"tag":"qatag"}`）**；`undo_stack`=0、`word_tags`=0、`progress` 无行、banks id 6–9（四级 3846 / 六级 5434 / 考研 4800 / 雅思 5078）、lexicon 7826（`13-after-replace-db.txt`、`19-idmap-after-replace.txt`）。界面提示条：**不在**（恢复后 settings / feed / 智能集合列表 / 集合词表 dump 中 grep「已加标签|撤销」= 0；`14/15/16/17-*.xml`）
- [x] ④ 提示条不可见 → **未发生撤销点击**；无数据被误改（word_tags 0 / progress 0 / lexicon 7826 / banks 6–9）
- [x] 补充事实：恢复后 lexicon id 自 7830 起（`7830|15655`，AUTOINCREMENT 未复用）；stale id 889/358 在恢复库命中 0；abandon=8713、ability=8181 → TAG_ADD 槽即使被触发也只会删 0 行
- [x] 结论：**DF-02 在 1.28.2(79) 设备端：数据层残留「证实」（REPLACE 后 `last_batch_undo` 88 B 仍存）；UI 触达「不可达」（无提示条/无撤销入口，未触发）；本次场景无害**。已在 1.28.3(80) fb1f148 修复（`BatchEditStore.clearSlot` + `clearUndoHistory` + 3 处 `batchUndoHint=null`），本实证仅适用 1.28.2(79)。已回填 `qa/JVM覆盖盲点分析-20261220.md` 5 处（§0/§2 K-03/§4.2/§7/§8），未新增缺陷单

## 4. 结果
- **判定：NR-07 通过（1.28.2(79)）**（含 NR-07-EXT：DF-02 设备端实证完成，结论如上）
- **残余风险**：
  1. DF-02 的 reset/delete 两类清理路径的设备侧可达性仅静态推论，未实测（REPLACE 已实证 UI 不可达；无证据表明 reset/delete 存在不同 UI 入口）
  2. B2 强杀窗口由名义 sleep 控制（实际 kill_rel 53–456 ms），未覆盖「恰好半写」的纳秒级窗口——14 轮 0 半写为采样结论，非全窗口证明
  3. B1 run1 因布局位移只产生 1 次生效切换，有效「5 连点」由 run2 覆盖
  4. 所有结论仅限 emulator-5554（Android 15），不代表真机（D6）
- **回滚**：`tools/sop.sh restore NR-07`（files/backups 整目录还原）→ 逐文件哈希一致；`tools/sop.sh finalize NR-07 --rooted`；清 `/sdcard/Download/qa_*`；核对 `dumpsys package com.ciyi.app` 为 1.28.2(79)

## 5. 偏离与意外
1. **A2 attempt1 注入失败（未生效，已作废并重跑）**：`run-a2-attempt1-aborted.log` 显示 adb push 路径被 MSYS 转换为 `/a/projects/...`，`/data/local/tmp/qa_v14.sqlite` 不存在，`cp` 失败 → 设备仍用原库启动（uv 13→15）；`pre-upgrade-attempt1-wrong.sql`、`logcat-a2-attempt1.txt`、`shot-a2-attempt1-wrong.png` 存证。随后 restore 基线快照 + 以 `MSYS_NO_PATHCONV=1` 重跑 attempt2（正式 A2），PRE/POST 符合预期
2. **B1 run1 仅 1 次切换生效**：切换后设置页布局上移约 191px，固定坐标 5 tap 中后 4 次落到别处；run2 重新定位节点后 5 tap 5 次全生效（sw 2→12）。B1「SWITCH 事件数 = 成功切换次数 × progress 行数」在 run1/run2 均成立
3. **B2 判定脚本首版 verdict 字符串有 bug**，已按 pre/post 读数重算：`b2-verdicts.md` 为唯一判定依据（14 轮：12 committed / 2 rolled_back / 0 HALF_WRITE_FAIL）
4. **B2b 名义 sleep 开销**：名义 40–90ms 延迟下实际 kill_rel 148–269 ms（adb input tap 与 kill 链自身耗时），作为窗口采样补轮而非精确延迟点；B2c（D=0 立即 kill，kill_rel 53–54 ms）才命中真正的「未提交窗口」→ 回滚
5. **B3 R3 首次 ABORT「chip FSRS not reachable」、R3 第二次 ABORT「home not reached at start」**：评分后卡片/按钮位置偏移、以及「这一轮已完成」→ 自动切四级词库，重新定位重试至 R3–R6 正常；R5 `quick_card=0` 为评分后卡片仍在加载动画（wait 后完成），不影响 DB 断言
6. **algo-assert 口径修订**：B 段中途修订 `algo-assert` 校验口径（`D1_batch_coverage` 每批 SWITCH 覆盖当时已存在的全部 progress 行），修订后复跑 PASS（fail=0 warn=0）
7. **夹具 due 由生成脚本按当前时刻计算**，非手写固定值；不影响升级断言（逐字段比对 fix==after）
8. **NR-07-EXT 边缘手势拉抽屉失败**：`smart-collections` 覆盖层在 ModalNavigationDrawer 之上（`AppRoot.kt:397-403`），边缘右滑落入词条详情（`18-edge-swipe-on-collection.xml` 复现）→ 改走系统返回键 + 设置页路径，内存 hint 仍在
9. **抽屉「设置」入口**：`ui-find-tap.sh` 向下滚 12 次越过顶部「设置」→ NOT FOUND；改 `ui-top.sh` 回顶找到。设置页「从备份恢复」在折叠的「备份与换机」组内，展开后可见
10. **恢复成功提示未捕获**：`ui-wait.sh "已恢复" 12 次轮询 NOT FOUND——`vm.message` 仅在 FeedScreen 底部渲染且 2s 清空、非 feed 页 `clearAndSetSemantics`；以 DB 替换完成 + 集合页「新入待学 1072 词」判成功。非缺陷（与 1.28.4「设置页恢复失败反馈」同域，已更正次版本修复）
11. **ext-snap.sh 首版误带 `word_tags.created_at` 列**（实际无该列）：修正查询后重跑 `08-after-batch-db.txt`；`04-pre-db.txt` word_tags 段为空但 count=0 正确
12. **good-v13 本身 progress=0**，REPLACE 后 progress 无行属预期，非数据丢失
13. **设备时区 GMT**：设备 `date` 为 Sat Dec 19 23:32 GMT ↔ host 2026-12-20 07:32 +0800；文中日期均以 host 为准

## 6. 证据清单
- A2：`preflight.txt`、`base.meta`、`base.tar`(+sha256)、`base-files.sha256`、`base.ls.txt`、`after-restore.sha256`、`restore-diff.txt`、`v14-fixture.sqlite`(+summary.json)、`run-a2-attempt1-aborted.log`、`pre-upgrade-attempt1-wrong.sql`、`logcat-a2-attempt1.txt`、`shot-a2-attempt1-wrong.png`、`fatal-a2-attempt1.txt`、`run-a2.log`、`pre-upgrade.sql`、`db-lsZ-*.txt`、`backups-{before,after,attempt1}.txt`、`logcat-a2.txt`、`fatal-a2.txt`、`shot-a2-first-open.png`、`db-after/`、`verify-upgrade.json`、`assert-upgrade.json`、`shot-ui-*.png`（6 张）
- B1：`b/b1-pre.txt`、`b/b1-run.txt`、`b/b1-post.txt`、`b/b1-logcat.txt`、`b/b1-fatal.txt`、`b/b1-anr.txt`、`b/b1-run2.txt`、`b/b1-run2-post.txt`、`b/b1-run2-logcat.txt`、`b/b1-run2-{fatal,anr}.txt`、`b/b1-after-restart.txt`、`b/shot-b0-settings-sm2-selected.png`、`b/shot-b1-*.png`、`b/ui-b1-after-restart.xml`
- B2：`b/b2-verdicts.md`、`b/b2-r{1..6}-*.{txt,xml}`、`b/b2b-r{1..6}-*.{txt,xml}`、`b/b2c-r{1,2}-*.{txt,xml}`（pre/post/fatal/anr/ui-before-tap）
- B3：`b/rounds-b3.log`、`b/b3-r{1..6}-*.{txt,xml}`、`b/b3-after-restart.txt`、`b/b3-restart-{fatal,anr}.txt`、`b/shot-b3-*.png`、`b/ui-b3-after-restart.xml`、`b/b3/db-after/`（ciyi.db + sha256.txt + verify.json + algo-assert.json）
- NR-07-EXT：`ext/ext-record.md`、`ext/01-collections.xml` … `ext/19-idmap-after-replace.txt`（共 20 项，清单见 ext-record.md）
- 工具：`tools/nr07-ui-step.sh`、`tools/nr07-state.sh`、`tools/nr07-dbq.sh`、`tools/sop.sh`、`tools/ext-snap.sh`、`tools/ext-idmap.sh`、`tools/ui-find-tap.sh`、`tools/ui-top.sh`、`tools/ui-wait.sh`（`../../tools/`）
