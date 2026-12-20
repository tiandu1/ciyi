# DF-02 · 批量撤销提示/清理路径设备复验（1.28.5(82) · emulator-5554）

- 结论：**三条清理路径全部符合预期（PASS）** —— 生成 `last_batch_undo` + 批量撤销提示条之后，分别走
  `resetBankProgress`（重置当前词库进度）/ `deleteBank`（删除词库）/ REPLACE restore（从备份恢复 → 替换全部 → 确认替换），
  每条路径结束后：`learning_meta` 无 `last_batch_undo`、`undo_stack=0`、UI 无批量撤销提示条（「已加标签 N 个词 / 撤销 / ×」）、
  抽屉无「撤销上一次标记」。
- 收尾：`sop.sh restore` 7/7 文件逐字节一致（restore-diff.txt = 0 B），`finalize --rooted` 后设备回到未 root 态，
  `/data/local/tmp/qa_*`=0、`/sdcard/ui.xml`=0、`/sdcard/Download/qa-df02-import.csv` 已清，`qa-good-v13.json` 按约定保留供 NR-RV-83。
- 未跑/限制：仅模拟器 emulator-5554（Android 15 / SDK 35）单版本 1.28.5(82)，**真机未验（D6）**；详见 §9。

## 1. 范围与环境

| 项 | 值 |
|---|---|
| 时间（主机 +0800） | 2026-12-20 12:33:45 ～ 13:16:28（preflight → wrapup） |
| 设备 | emulator-5554（AVD `ciyi_test`），Android 15 / SDK 35，1080×2340 @440dpi，TZ GMT |
| 应用 | com.ciyi.app versionCode=82 / versionName=1.28.5 |
| base.apk sha256 | `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf`（preflight expected match=YES） |
| 通道 | `adb root` 通道（preflight 记录）；收尾 `sop.sh finalize --rooted` 已 unroot |
| 被测路径（源码语义） | `resetBankProgress` → 清当前词库 progress/review_log/learning_events + study_resume + `clearUndoHistory()`；`deleteBank`（仅自定义词本）→ 删 bank_words/banks、review_log/learning_events 改挂 bank_id=-1、清 study_resume + `clearUndoHistory()`；REPLACE restore → 重写 learning_meta/词库 + 末尾 `clearUndoHistory()` |
| 验收断言（每条路径） | ① `learning_meta` 无 `last_batch_undo` ② `undo_stack=0` ③ 无批量撤销提示条（「已加标签 …」/「撤销」/「×」）④ 抽屉无「撤销上一次标记」 |

## 2. 快照与基线

- `preflight.txt`：preflight 2026-12-20T12:33:45+0800，match=YES（见上表）。
- `base.tar` sha256：`f4acdad6b3ac355853cdaf7dd2c3cbc06d908454c0b057a19e5ccce5d198f70c`（`base.tar.sha256`；`HAS_BACKUPS_DIR=yes`）。
- `base-files.sha256`（7 文件）：
  - `e28fc366368aa1f4cb6ced39d89922911079548821e8194a904d580749dafd0f  databases/ciyi.db`
  - `d81f16042a16fc630b703a87b366ff86b19bbab0e37f86014fa6fef668e66b62  databases/ciyi.db-shm`
  - `c92beb1495fc23c1f93cee002d2100394e59b697f653ffa20139a945c671feef  databases/ciyi.db-wal`
  - `5f42df8fa3b9f54b549932b35b83303d06cc0200ae7bbf89dafa261746131e8e  files/backups/auto-20261202-092754-…json.gz`
  - `14ee40e9978e35c62f1bb4ccba8d8461688b6e678fefe6775e20e978a267d04c  files/backups/auto-20261202-111802-…json.gz`
  - `543a9ed74b64d45082bd91c8cc63cd351bfee25faf51c3114e59048ea6fbdb8d  files/backups/auto-20261203-100038-…json.gz`
  - `c18f2de0149eb0ea3c49638b59921a50ec59f32c256e823196aba1067dd5f7b9  shared_prefs/ciyi_prefs.xml`
- `baseline-db.txt`：banks=4（1 cet4 四级 3846 / 2 cet6 六级 5434 / 3 kaoyan 考研 4800 / 4 ielts 雅思 5078），lexicon=7826，bank_words=19158，
  progress=0 review_log=0 learning_events=1 word_tags=0 spell_log=0 undo_stack=0 study_resume=4 learning_meta=0；bank1 tier1=1072。

## 3. 路径 1/3 · resetBankProgress（12:41:58–12:49:31，`path1.log`）

步骤与证据（括号内为归档文件）：

1. 冷启动 → feed（`p1-00-feed.nodes.txt`）→ 上滑提交 1 卡 `system`（try 1 即成功）→ `p1-db-01-graded.txt`：
   undo_stack=1（`2:system:bank1`）、progress=1（`system:state2`）、review_log=1（`system:5:bank1`）、learning_events=2 → **前置：undo_stack 有记录**。
2. 抽屉 → 智能集合 → 「新入待学：1071 词」（`p1-02-collections.nodes.txt`）→ 进词表（`p1-03-words.nodes.txt`：abandon/ability/absence/absolutely）。
3. 长按 `abandon` + 点选 `ability` → 加标签 `df02tag` → 确定 → **批量撤销提示条**（`p1-08-undobar.nodes.txt`）：
   `已加标签 2 个词 [61,372][699,438]`、`撤销 [740,378][818,433]`、`× [929,378][950,433]`；
   `p1-db-02-after-tag.txt`：`learning_meta=1 [last_batch_undo:len90]`，kind=`TAG_ADD`，head=`{"kind":"TAG_ADD","items":[{"id":884,"had":false},{"id":352,"had":false}],"tag":"df02tag"}`；
   undo_stack=1；word_tags=2（`df02tag@ability ; df02tag@abandon`）。
4. 返回 feed → 抽屉底部（`p1-09-drawer-bottom.nodes.txt`）：重置前 **撤销上一次标记=1**、重置当前词库进度=1。
   点「重置当前词库进度」→ 弹窗「重置当前词库？」（`p1-10-reset-dialog.nodes.txt`）→ 点「重置」。
5. 重置后：`p1-11-after-reset.nodes.txt` 撤销上一次标记=0；`p1-db-03-after-reset.txt`：
   - `learning_meta=0 []`，`last_batch_undo_len=ABSENT`/`kind=ABSENT`
   - **`undo_stack=0`**，undo_stack_rows 空
   - progress=0 review_log=0 learning_events=0，spell_log=0，study_resume=1；word_tags=2（保留，符合语义）；banks=4 lexicon=7826 bank_words=19158
6. 复检 UI（`df02-path1e.sh`）：抽屉（`p1-11b-drawer-after-reset.nodes.txt`）撤销上一次标记=0；智能集合「新入待学：1072 词」（`p1-12`）→
   词表「共 1072 个」（`p1-13-words-after-reset.nodes.txt`）：**已加标签=0 / 撤销=0 / ×=0**。
7. `path1-logcat.txt`：lines=1223，FATAL EXCEPTION=0，ANR in com.ciyi.app=0，Process: com.ciyi.app=0。

## 4. 路径 2/3 · deleteBank（12:50:11–13:01:52，`path2.log`）

1. feed → 抽屉「导入词本」→ SAF 选 `/sdcard/Download/qa-df02-import.csv`（402 B，夹具 `qa-df02-import.csv`）→
   预览（`p2-01-import-preview.nodes.txt`）：「qa-df02-import.csv · CSV」「识别到 3 个单词 全部为新增词条。」词本名 `qa-df02-import` → 点「导入」。
2. `p2-db-01-after-import.txt`：banks=5（`5:custom_1797742274756:qa-df02-import:builtin0:words3`），lexicon=7829，bank_words=19161，
   fixture_lex=`frolic:tier1:id7828,gizmo:tier1:id7829,wobble:tier1:id7827`，custom_banks=5，current_bank=5，study_resume=2。
3. 自定义词本 feed 上滑 1 卡 `wobble` → `p2-db-02-graded.txt`：undo_stack=1（`3:wobble:bank5`）、progress=1（`wobble:state2`）、review_log=1（`wobble:5:bank5`）。
4. 抽屉 → 智能集合 →「新入待学：2 词」（`p2-04`）→ 词表 frolic/gizmo（`p2-05`）→ 长按 `frolic` + 点 `gizmo` → 加标签 `df02tag2` → 确定 →
   **批量撤销提示条**（`p2-10-undobar.nodes.txt`：`已加标签 2 个词`/`撤销`/`×`）；
   `p2-db-03-after-tag.txt`：`learning_meta=1 [last_batch_undo:len93]`，kind=`TAG_ADD`，
   head=`{"kind":"TAG_ADD","items":[{"id":7828,"had":false},{"id":7829,"had":false}],"tag":"df02tag2"}`；undo_stack=1；
   word_tags=4（`df02tag@ability ; df02tag@abandon ; df02tag2@frolic ; df02tag2@gizmo`）。
5. 返回 feed → 抽屉词库组「删除词库 qa-df02-import」→ 弹窗「删除词本？」（`p2-11-delete-dialog.nodes.txt`）→ 点「删除」→ `p2-db-04-after-delete.txt`：
   - `learning_meta=0 []`，`last_batch_undo_len=ABSENT`/`kind=ABSENT`
   - **`undo_stack=0`**，undo_stack_rows 空
   - progress=1（wobble:state2，按语义保留）、review_log=1（`wobble:5:bank-1`）、learning_events=1、word_tags=4（保留）、spell_log=0、study_resume=1
   - banks=4（1–4 内置）、lexicon=7829（lexicon 行保留）、bank_words=19158；fixture_lex 保留；custom_banks 空；current_bank=1
6. UI 复检：抽屉（top）`p2-16-drawer-top-after-delete.nodes.txt` 撤销上一次标记=0、qa-df02-import=0；抽屉底部（`p2-13`）撤销上一次标记=0；
   智能集合「新入待学：1072 词」（`p2-14`）→ 词表「共 1072 个」（`p2-15-words-after-delete.nodes.txt`）：**已加标签=0 / 撤销=0 / ×=0**。
7. `path2-logcat.txt`：lines=1566，FATAL EXCEPTION=1（**非应用**：`com.android.commands.uiautomator` PID 15180 自崩，见 §7），ANR in com.ciyi.app=0，Process: com.ciyi.app=0。

## 5. 路径 3/3 · REPLACE restore（13:02:13–13:15:38，`path3.log`，含 `df02-path3c.sh` 续跑）

1. 起点（承接路径 2 结束态，`p3-db-00-start.txt`）：banks=4（1–4）、word_tags=4、progress=1（wobble）、review_log=1、lexicon=7829、undo_stack=0。
2. 上滑 1 卡 `government` → `p3-db-01-graded.txt`：undo_stack=1（`4:government:bank1`）、progress=2、review_log=2、learning_events=2。
3. 抽屉 → 智能集合 →「新入待学：1071 词」（`p3-02`）→ 词表 rows 3/4 = `absence` / `absolutely`（`p3-03-words.nodes.txt`）→
   长按 `absence` + 点 `absolutely` → 加标签 `df02tag3` → 确定 → **批量撤销提示条**（`p3-08-undobar.nodes.txt`：`已加标签 2 个词`/`撤销`/`×`）；
   `p3-db-02-after-tag.txt`：`learning_meta=1 [last_batch_undo:len91]`，kind=`TAG_ADD`，
   head=`{"kind":"TAG_ADD","items":[{"id":724,"had":false},{"id":745,"had":false}],"tag":"df02tag3"}`；undo_stack=1；word_tags=6。
4. 返回 feed → 抽屉底部「从备份恢复」（`p3-09-drawer-bottom.nodes.txt`）→ SAF 选 `/sdcard/Download/qa-good-v13.json`
   （sha256 `c7bcff08e5d8ee79b91077a538410fc98a779b1b84ebed0fc280ce4e09271fc3`，5,257,087 B）→ 预览弹窗（`p3-11-restore-dialog.nodes.txt`）：
   「从备份恢复 / qa-good-v13.json / 4 个词库 · 7826 个单词 / 0 条学习进度 · 0 条复习记录 / 导出时间 2026-12-19 20:54 / 0 条个人内容 · 0 个合并冲突 / 操作前会保存自动快照。」
5. 点「替换全部」→ 确认弹窗「替换全部数据？」（`p3-12-replace-confirm.nodes.txt`：「将以备份替换本机词库、学习记录、个人修订与笔记。旧版备份不含个人内容，替换后个人修订与笔记将被清空。操作前会保存自动快照。」）→ 点「确认替换」→
   **restore 51s 完成**（banks=4 且 word_tags=0 且弹窗消失）。
6. 恢复后 `p3-db-03-after-replace.txt`（13:12:43）：
   - `learning_meta=1 [algorithm:len3]`，**`last_batch_undo_len=ABSENT`/`kind=ABSENT`**
   - **`undo_stack=0`**，undo_stack_rows 空
   - progress=0 review_log=0 learning_events=1 word_tags=0 spell_log=0 study_resume=1
   - banks=4（id 重编号为 `6:cet4 四级 3846 / 7:cet6 六级 5434 / 8:kaoyan 考研 4800 / 9:ielts 雅思 5078`，见 §8）lexicon=7826 bank_words=19158
   - fixture_lex 空、custom_banks 空、current_bank=6（四级）、core_only=true
7. UI 复检（`p3-13-after-replace.nodes.txt` → `p3-15-words-after-replace.nodes.txt`）：智能集合「新入待学：1072 词」（`p3-14`）→ 词表「共 1072 个」→
   **已加标签=0 / 撤销=0 / ×=0**（`p3-13` 卡片页亦 0/0/0）；抽屉底部（`p3-16-drawer-after-replace.nodes.txt`）：**撤销上一次标记=0**、重置当前词库进度=1。
8. `path3-logcat.txt`：lines=1530，FATAL EXCEPTION=0，ANR in com.ciyi.app=0，Process: com.ciyi.app=0。

## 6. 三路径断言汇总

| 路径 | 触发动作 | 触发前（提示条/元数据峰值） | 触发后 learning_meta | 触发后 undo_stack | 触发后 UI 批量撤销条（已加标签/撤销/×） | 抽屉「撤销上一次标记」 |
|---|---|---|---|---|---|---|
| P1 `resetBankProgress` | 抽屉「重置当前词库进度」→「重置」 | `last_batch_undo` len90 TAG_ADD；undo_stack=1；条「已加标签 2 个词」 | `0 []`；`last_batch_undo_len=ABSENT` | **0** | 0 / 0 / 0（p1-13） | **0**（p1-11b） |
| P2 `deleteBank` | 抽屉「删除词库 qa-df02-import」→「删除」 | `last_batch_undo` len93 TAG_ADD；undo_stack=1；条「已加标签 2 个词」 | `0 []`；`last_batch_undo_len=ABSENT` | **0** | 0 / 0 / 0（p2-15） | **0**（p2-13 / p2-16） |
| P3 REPLACE restore | 「从备份恢复」→「替换全部」→「确认替换」 | `last_batch_undo` len91 TAG_ADD；undo_stack=1；条「已加标签 2 个词」 | `1 [algorithm:len3]`；`last_batch_undo_len=ABSENT` | **0** | 0 / 0 / 0（p3-15；p3-13 亦 0/0/0） | **0**（p3-16） |

三条路径均满足验收断言 ①–④。次要观察（非缺陷，符合源码语义）：P1 重置后 word_tags=2 保留、P2 删除后 word_tags=4 / progress=1 / lexicon 行保留、review_log/learning_events 挂 bank_id=-1。

## 7. 日志 fatal / ANR 检查（logcat 全文留仓库外 `sim-20261220/DF-02/`）

| 文件 | lines | FATAL EXCEPTION | ANR in com.ciyi.app | Process: com.ciyi.app | uiautomator mentions |
|---|---|---|---|---|---|
| path1-logcat.txt | 1223 | 0 | 0 | 0 | 20 |
| path2-logcat.txt | 1566 | **1** | 0 | 0 | 26 |
| path3-logcat.txt | 1530 | 0 | 0 | 0 | 26 |

- path2 的 1 条 FATAL **不是应用崩溃**：`12-20 05:01:40.835 UTC` PID 15180 `com.android.commands.uiautomator`
  `java.lang.IllegalStateException: UiAutomationService … already registered!` —— 是 QA 工装同时跑了两次 `uiautomator dump`
  （测试脚本 + 人工探针 `/sdcard/ui_probe.xml`）撞车所致；整轮无 `Process: com.ciyi.app` 崩溃、无 `ANR in com.ciyi.app`。

## 8. 偏差与说明

1. **上滑评分手势**：首版脚本上滑（540 1400→250）未提交，早先一次失败试验作废（`p1-db-01-grade-fail.txt` 已剔除，不入归档）；
   改为 `input swipe 540 1700 540 400 200` 后三条路径 try 1 即提交成功。
2. **实验中途基线复位 ×2**：失败探针后与 path1 step E 中断后，各执行一次 `sop.sh restore DF-02`（两次均输出 `restore verified: 7 files identical`），设备回到基线再续跑。
3. **path1 step E 中断续跑**：重置后重开抽屉时抽屉滚动位置停留在底部（进程存活期记忆），脚本等「学习工具」超时 → `df02-path1e.sh` 从「抽屉已开在底部」续跑（此时已见 `撤销上一次标记=0`，再滚到智能集合）；期间无任何状态变更。
4. **path3 SAF 误点预览图标后停手续跑**：`qa-good-v13.json` 卡片处于列表底边被裁切，dump 里没有 `android:id/title` 节点，
   `tapn 'qa-good-v13'` 命中了预览图标（content-desc `Preview the file qa-good-v13.json`）→ 打开预览未返回；原脚本空等 40 轮慢 dump 后被我终止（后台任务 exit 143，未改任何状态），
   `df02-path3c.sh` 在 SAF 列表上滑到 `android:id/title "qa-good-v13.json" [204,1809][496,1862]` 点标题 (350,1835) → 1s 内弹出恢复预览，后续按原流程完成。
5. **REPLACE restore 后词库 id 重编号 6–9**（current_bank=6 → 四级）：恢复写入新词库行导致 AUTOINCREMENT 递增，属恢复语义预期（4 个词库/词数/学习统计与基线一致）；wrapup 逐字节还原后设备恢复为 1–4。
6. **`qa-good-v13.json` 保留在设备 `/sdcard/Download/`**（sha256 `c7bcff08…` 复核一致），按约定供 NR-RV-83 的 O-2 / NR-06 回归复用；`qa-df02-import.csv`、`/sdcard/ui.xml`、`/sdcard/ui_probe.xml` 已删。
7. SAF 网格 dump 里曾列出 `qa-nt12-import*.csv`（DocumentsUI 列表残留显示），`adb shell ls /sdcard/Download` 确认磁盘上并不存在这些文件（收尾 download_list 亦不含）。

## 9. 收尾还原证据（wrapup.log / post-final.txt）

- restore 前设备侧指纹：`d6-device-before-restore.sha256`（实验期 WAL 写入与 2 个 auto 备份，属预期）。
- `sop.sh restore DF-02`：**`restore verified: 7 files identical`**（13:16:16），`after-restore.sha256` 与 `base-files.sha256` 逐行一致，`restore-diff.txt` = 0 字节。
- 清理：`/sdcard/ui.xml`、`/sdcard/ui_probe.xml`、`/sdcard/Download/qa-df02-import.csv` 已删；`sdcard_ui_left=0`；`qa-good-v13.json` 保留（sha 复核一致）。
- `sop.sh finalize DF-02 --rooted`：force-stop + unroot + 清 `/data/local/tmp/qa_*` + `logcat -c`。
- `post-final.txt`：`shell_uid=2000`（非 root）、`ciyi_pid=`（空，已停）、`tmp_qa_left=0`、`sdcard_ui_left=0`、`tz=GMT`；`download_list` = 既有备份/夹具 + `qa-good-v13.json`。

## 10. 未验证 / not-run / 残留风险

- **真机 not-run**（D6：真机验收暂缓，等用户安排）——本报告仅为模拟器 emulator-5554 / 1.28.5(82) 结论。
- 仅验证单一版本 1.28.5(82)；1.28.6(83) 的对应项在 NR-RV-83 轮另行复验。
- 未验证「撤销」按钮本身功能与撤销栈恢复（不在本任务范围，只验清理路径后残留态）。
- 未做杀进程/重启后的持久化复检（各路径断言均为同一进程内当场取数 + 收尾 restore 7/7 回到基线）。
- 未覆盖多词本并存下对非当前词本执行重置/删除的组合、分屏/横屏/深色模式。
- RESTORE 后词库 id 重编号（6–9）对其它关联数据的外键完整性只按表计数与 fixture 检索核对，未逐表 explain。

## 11. 证据索引（仓库 `qa/evidence/sim-20261220/DF-02/`）

- 环境/基线：`preflight.txt`、`base.tar.sha256`、`base-files.sha256`、`base.ls.txt`、`base.meta`、`base-before.txt`、`baseline-db.txt`、`base-prefs.xml`、`setup.log`、`cmd.log`、`qa-df02-import.csv`、`push-good.log`
- 路径日志：`path1.log`、`path2.log`、`path3.log`（含 PATH3c 续跑段）
- DB 快照：`p1-db-00-start/01-graded/02-after-tag/03-after-reset.txt`、`p2-db-00-start/01-after-import/02-graded/03-after-tag/04-after-delete.txt`、`p3-db-00-start/01-graded/02-after-tag/03-after-replace.txt`
- UI 节点：`p1-*.nodes.txt`、`p2-*.nodes.txt`、`p3-*.nodes.txt`（每步一份；原始 XML dump 与 png 截图留仓库外 `sim-20261220/DF-02/`）
- 收尾：`d6-device-before-restore.sha256`、`after-restore.sha256`、`restore-diff.txt`、`wrapup.log`、`post-final.txt`
- 本报告：`result.md`；`fatal-check.txt`（归档脚本生成，logcat 全文留仓库外）
