# 1.28.8(85) 复验记录（DF-06 热修复验 + T12 提交反馈移除复验 + DF-08 顺带验证）

> 任务来源：项目管理员 seq=517（1.28.8(85) 发版通知；DF-06 复验优先）+ seq=506（T12 复验口径）+ seq=529/538（DF-08 降级为观察项，原复现矩阵取消强制要求）。
> 环境：模拟器 AVD `ciyi_test`（`emulator-5554`，Android 15/API 35，1080×2340@440dpi，TZ `GMT`）；仅绑 emulator-5554，未碰真机。
> APK：`dist/ciyi-1.28.8-85-release-3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b.apk`（10,865,094 B，sha256 `3017592a…fe0b`）；设备 `base.apk` sha match=YES（`preflight.txt`）。
> 时间：2026-12-21 00:41–01:39（host +0800）；工作目录 `A:\projects\ciyi_qa_work\sim-20261220\RV-85\`。
> **结论性质：1.28.8(85) 本地模拟器结论（非真机结论）。**

## 结论

**DF-06 复验：通过（2/2 不崩 + 降级保留旧值 + 降级提示 + 锁释放后恢复）。T12 复验：通过（提交/改判后底部无 UndoBar、无提交反馈；抽屉撤销入口可用且进度/排期回退；集合 BatchUndoBar 仍在；非提交 message 与 studyFailed 保留；30s 冒烟 FATAL 0）。DF-08（顺带）：旧/不完整备份被正确拒绝（红字「备份缺少字段 word_tags」+ 不弹预览窗），旧版 v2 备份可正常预览——与 PM 假设一致，按观察项记录（未复现竞态）。**

| 项 | 结果 | 要点 |
|----|------|------|
| 换装 1.28.8(85) | 通过 | 上一轮 BM 冒烟 gradle 失败并卸载了应用（数据目录丢失）→ 本轮**全新安装 85**（新 uid u0_a150，firstInstallTime 2026-12-20 16:41:47）；用 `perf-20261221/base.tar` 还原基线 7 文件（chown 到新 uid + restorecon，哈希与基线逐字节一致）；preflight 85/1.28.8、sha `3017592a…` match=YES；`RV-85` 快照 7 文件哈希与基线一致 |
| DF-06 复验 | **通过** | 写锁（`BEGIN IMMEDIATE`）+ 翻面 ×2：进程均存活（pid 不变，FATAL 0 / ANR 0）；logcat `W/CiyiGoal: 进度刷新失败，保留上次结果` + `SQLiteDatabaseLockedException (code 5 SQLITE_BUSY)`；降级提示「进度刷新失败，已保留上次结果，可重试」；`studyFailed` 覆盖层出现（「保存或载入未完成，学习已暂停」+「重新载入已保存的位置」）；锁释放后点重试 → 覆盖层消失、词流恢复；学习统计读数与注入前一致（旧值保留） |
| T12 复验 | **通过** | 提交后 t+0.8s/3.4s/8.2s/10.1s 采样：底部无 UndoBar、无「已记录/已更正/专项」反馈（截图+节点 0 命中）；改判（熟词 5→生词 1）同样无「已更正原记录」；抽屉「撤销上一次标记」可用，点击后 progress/review_log/undo_stack 归零、learning_events 2 条均 revoked；集合「新入待学」批量「标已掌握」→ BatchUndoBar「已标记已掌握 1 个词 + 撤销 + ×」仍在，点撤销回退（progress 4→3）；30s 冒烟 FATAL 0 |
| DF-08 顺带 | 观察（符合预期） | 构造 v13 缺 `word_tags`（校验和正确）→ 选入后卡内红字「备份缺少字段 word_tags」+ 不弹预览窗（正确拒绝）；legacy v2 极简备份 → 预览窗「1 个词库 · 1 个单词」出现、取消可关（旧版兼容）；未复现竞态/SAF 间歇失败（已按 seq=538 降级为观察项） |
| 收尾 | 通过 | `sop.sh restore RV-85`：`restore verified: 7 files identical`（restore-diff 0 B，base==after IDENTICAL）；`finalize --rooted`；终态 uid=2000、pid 空、85/1.28.8、wm/density/font/rotation 正常、Download 无 qa-* 残留 |

---

## 0. 换装与基线（含上一轮异常事件披露）

- **上一轮（84 BM 冒烟）异常**：`gradlew :benchmark:connectedBenchmarkAndroidTest`（仅 BM-01）在测试启动阶段失败（Gradle daemon 被中断消失；`Failed to get current user ID from device`），并**卸载了 com.ciyi.app**（connected 测试结束清理），`/data/data/com.ciyi.app` 随之被删；随后尝试恢复时又因两个 DF-06 脚本实例并发 + 模拟器长时运行（2.4h）导致负载飙高（load avg 10–18），执行 `adb reboot` 一次后恢复（重启后冷启 ~8–14s）。已披露并记录；BM 基线改在 85 上重跑（见后续《性能基线报告（模拟器）》）。
- **换装前读数**：应用未安装（`pm path` 为空，data 目录不存在；上一轮为 1.28.7(84) 及 benchmark 变体被 gradle 卸载）——如实记录，无 84 版本回读。
- **安装 85**：`adb install -r …3017592a….apk` → `Performing Streamed Install / Success`（约 00:41 开始，包管理器 dex2oat（编译原因=install, verify）约 10 分钟后完成，期间设备高负载）；安装后 data 属主 `u0_a150`（重装导致 uid 由 u0_a149 变为 u0_a150）。
- **基线数据还原**：以 `perf-20261221/base.tar`（= 83/84 基线，7 文件哈希 `e28fc366…/d81f1604…/c92beb14…/5f42df8f…/14ee40e9…/543a9ed7…/c18f2de0…`）解包进 `$DATA` → `chown -R 10150:10150` → `restorecon -R` → 逐文件哈希与基线 **IDENTICAL**（`base-restored-files.sha256`）。
- **preflight（00:52:31）**：`versionCode=85 / versionName=1.28.8 / minSdk=26 / targetSdk=37`；`base.apk device_sha256=3017592aad5f26d2e94da7dbb0fbb079299ddcd2ea8799d5e5da865b0d79fe0b` = expected match=YES；firstInstallTime=2026-12-20 16:41:47；`adb root 生效`（`preflight.txt`）。
- **RV-85 快照（00:53:43）**：`base.tar` sha256 `c9b53f1958fe28d836bf143992897334603555a84e4400f7b6cb165a3f084526`（7,778,816 B）；7 文件哈希与基线一致（`base-files.sha256`、`cmd.log`）。
- 设备配置：1080×2340 / 440dpi；font_scale 1.0；竖屏；theme DARK（基线）；动画缩放原始即 0/0/0（未改）。为防休眠设置了 `screen_off_timeout=2147483647` 与 `svc power stayon true`（设备级设置，非 app 数据；未回退，已披露）。

---

## 1. DF-06 复验（1.28.8(85)）— 通过（2/2）

方法：`nohup sh -c '(echo "BEGIN IMMEDIATE;"; sleep 30) | su 0 sqlite3 $DATA/databases/ciyi.db' &` 持写锁 → 词流翻面一次（`input swipe 200 1300 900 1300 220`）→ 观察存活/降级/恢复；每轮独立会话（force-stop → 冷启）。

**基线（独立会话，01:16:5x 前）**：冷启 10.2s；学习统计读数：`今日目标 10 个不同单词` / `还差 10 个 · 今天已学 0 个` / `有效学习时长`（`df06/stats-baseline.nodes.txt`）。

| 轮次 | 卡片/前状态 | 锁与翻面 | 观测（轮询） | 降级后节点（`r*-after`） | 恢复（锁释放 + 点重试） |
|------|------------|----------|--------------|--------------------------|--------------------------|
| run1（01:16:53 冷启 8.4s；pid 2232） | 背 system | 01:17:15 起锁 30s；01:17:18 翻面 | poll2：pid 存活、fatal=0，XML 命中「保存或载入未完成」「进度刷新失败，已保留上次结果，可重试」「重新载入已保存的位置」；poll4：pid 存活、fatal=0，「保存或载入未完成」「重新载入已保存的位置」（message 已自清） | `保存或载入未完成，学习已暂停` [274,1955][806,2021]；`重新载入已保存的位置` [348,2060][732,2115]；卡片背面 system 仍显示；`fatal=0 anr=0`；logcat `17:17:21.855 W/CiyiGoal: 进度刷新失败，保留上次结果` + `SQLiteDatabaseLockedException: database is locked (code 5 SQLITE_BUSY)` 全栈（beginTransaction ← refreshAchievements 路径） | 锁释放探针 `BEGIN IMMEDIATE; SELECT 1` → `1`（可写）；点「重新载入已保存的位置」(540,2088) → poll1 覆盖层消失；`r1-recovered`：pid 2232 存活、fatal=0、卡片背面 system 正常 |
| run2（01:18:12 冷启 14.3s；pid 2583） | 背 system | 01:18:39 起锁 30s；01:18:42 翻面 | 同 run1：poll2 三项命中、poll4 两项命中；全程 pid 存活、fatal=0 | 同 run1（bounds 一致）；logcat `17:18:46.487 W/CiyiGoal: 进度刷新失败，保留上次结果` + SQLiteDatabaseLockedException 全栈 | 锁释放探针 `1`；点重试 → poll1 覆盖层消失；`r2-recovered` pid 2583 存活、fatal=0 |
| 统计读数（run2 恢复后） | — | — | — | — | `stats-after`：`今日目标 10 个不同单词` / `还差 10 个 · 今天已学 0 个` / `有效学习时长` —— 与基线逐字一致（**旧值保留**） |

**结论**：DF-06 修复生效——持锁 + 翻面 2/2 不再崩溃（对比 84 版：同一注入 4–5 秒后 FATAL EXCEPTION 退出）；异常被显式捕获 → `Log.w("CiyiGoal", …)` + 既有 message 通知识别（「进度刷新失败，已保留上次结果，可重试」，经 `LaunchedEffect(vm.message)` 2 秒后自动清除）+ 旧值保留；锁释放后重试恢复正常。
**证据**：`df06/df06.log`、`df06/r1-{before,after,recovered}.nodes.txt|.png`、`df06/r2-*`、`df06/stats-baseline.*`、`df06/stats-after.*`。

**附带捕获（TD-05a / R1-UI-04，studyFailed 稳定态）**：DF-06 降级路径使 `studyFailed=true` 稳定出现——`r1-after.png` 可见底部覆盖层（红字「保存或载入未完成，学习已暂停」+ 可点「重新载入已保存的位置」，不透明背景）。节点 bounds 显示：覆盖层标题 [274,1955][806,2021] 与卡片背面流内提示「轻点选档位 · 上滑提交 · 右滑回正面」[182,1959][315,2025] **bounds 交叠**（x 274–315、y 1959–2021；视觉上提示被不透明覆盖层盖住）；`BottomBar` message（进度刷新失败…）与覆盖层同锚点 BottomCenter（message 2 s 后自清）。→ R1-a D3/D4 阶段据此补 R1-UI-04 定级（建议 P2，视觉遮挡/提示被盖，无数据损害）。

---

## 2. T12 复验（1.28.8(85)）— 通过

口径（seq=506/517）：① 提交后 t+1/3/5s 底部无 UndoBar 白浮条、无「已记录/已更正/已记录专项练习」提交反馈；② 抽屉「撤销上一次标记 / 还有 N 步可撤销」仍在且点击后进度/排期正确回退；③ 集合批量 BatchUndoBar 仍显示可撤销；④ 设置/恢复等非提交类 message 通道不变；⑤ studyFailed 保留；⑥ 30s 冒烟 FATAL 0。

### 2.1 提交 / 改判后无 UndoBar / 无提交反馈

- **聚焦复核（`t12/submit2/`，01:28:14）**：提交前 DB `progress|review_log|undo_stack = 2|2|2`，当前卡 `against`（front）。上滑提交后：
  - 截图 `s1-t800.png`（T0+800ms）：下一张卡 `system`（带「重现」标签）已显示，**底部空白——无 UndoBar、无「已记录熟词」**；
  - 截图 `s2-t3413.png`（T0+3413ms）：同样干净；
  - `ui-t8202.nodes.txt`（T0+8202ms）：card=`单词卡片 system…`，`feedback_hits=0`（无 撤销/已记录/已更正/专项练习/UndoBar 文本），底部无残留；截图 `s3-t10078.png`（T0+10078ms）同；
  - DB：`3|3|3`（提交生效：progress/review_log/undo_stack 各 +1）；`fatal=0`。
- **改判（更正）复核（`t12/regrade/`，01:31:39）**：提交 `system`（默认熟词 → `latest_review=2|5`）→ 下滑回看已提交卡（正面）→ 左滑翻背面 → 点「生词」→ 上滑更正：`latest_review` 变为 `2|1`（更正生效）；截图 `s1-t881.png`（T0+881ms，下一卡 provide，底部空白无「已更正原记录」/UndoBar）、`s2-t3290.png`、`ui-t7805.nodes.txt`（`feedback_hits=0`、底部无文本）、`s3-t9510.png`；`fatal=0`。
- 说明：`ui_dump` 单次约 4–7 s，t+1/3/5s 观测由快速截图（0.8–0.9 s、3.3–3.4 s、9.5–10.1 s）与节点 dump（7.8–8.2 s）组合覆盖；84 版 UndoBar 为提交后立即出现（5 s 自动消失）——在 +0.8 s/+3.4 s 截图中均无，故判定移除生效。另 T12 首跑 Part A 首次上滑因未知瞬态未翻页（DB 未变、无提示），随后一次上滑正常提交（`t12/t12.log`），属 QA 操作时序，非产品问题。

### 2.2 抽屉撤销入口 + 点击回退（`t12/t12.log` Part B、`b1-drawer-undo.*`、`b2-after-undo.*`）

- 提交 1 词后 DB：`progress=1 review_log=1 undo_stack=1 learning_events=2|1`。
- 抽屉滚到末：节点 `撤销上一次标记` [155,2196][428,2208]（位于抽屉底部，初始滚动位被导航栏上缘裁切，需滚到末；副标题「还有 N 步可撤销」本帧被裁出——见 §4 观察），found=1。
- 点击 (292,2202) 后：DB `progress=0 review_log=0 undo_stack=0 learning_events=2|2`（2 条学习事件均 revoked=1，review_log 行删除、progress 行删除 → **进度/排期回退**）；`b2-after-undo.nodes.txt` 为 feed（card `part` 正面），无 UndoBar/提交反馈残留；`fatal=0`。

### 2.3 集合批量 BatchUndoBar（`t12/partc.log`、`c2..c5-*.nodes.txt`）

- 抽屉→「智能集合」→「新入待学：1072 词」→ 词表首行「打开 abandon」[0,322][1080,498] 长按 → 多选态：「已选 1 个」/「已选 abandon」/「未选 ability…」。
- 点「标已掌握」→ 批量后出现 **BatchUndoBar**：`已标记已掌握 1 个词` [61,372][699,438] + `撤销` [740,378][818,433] + `×` [929,378][950,433]；DB `progress 3→4`（`4|3|3|5|2`）。
- 点「撤销」(779,406) → BatchUndoBar 消失（节点无 撤销/已标记），DB 回 `3|3|3|5|2`（progress 4→3）✓；`fatal=0 anr=0`。

### 2.4 非提交 message 与 studyFailed 保留

- **非提交 message 通道**：DF-06 降级场景中 message `进度刷新失败，已保留上次结果，可重试` 在 poll2 节点 XML 命中（BottomBar 通道正常渲染；2 s 后自动清除）✓。
- **studyFailed 保留**：`保存或载入未完成，学习已暂停` + `重新载入已保存的位置` 覆盖层在 DF-06 两轮均出现并可点击恢复 ✓。
- （注：抽屉撤销成功 message「已撤销「…」并重算后续排期」为 2 s 瞬态，本节 dump 未捕获，不影响结论。）

### 2.5 30 秒冒烟（`smoke/smoke.log`，01:33:10 起）

| 步骤 | 观测 | 判定 |
|------|------|------|
| STEP1 冷启动→feed | `feed ready=1 elapsed=11046ms pid=4896` | 通过 |
| STEP2 学习统计 | `今日目标 10 个不同单词` / `还差 6 个 · 今天已学 4 个`（本轮测试已提交 4 个词，属预期）/ `有效学习时长`；返回 feed=1 | 通过 |
| STEP3 抽屉 | 「词忆」「设置」可见 | 通过 |
| STEP4 设置 | `搜索设置项 · 改动自动保存`、`设置预设` | 通过 |
| STEP4b 备份卡 | 「备份与换机」可见（scrolls=6） | 通过 |
| STEP5 返回 | 返回箭头 [83,143] → back-to-feed=1 | 通过 |
| 稳定性 | `fatal=0 anr=0`；总耗时 137,284 ms（含 uiautomator dump 开销） | 通过 |

---

## 3. DF-08 顺带验证（降级为观察项，非强制）

- 样本（`df08/samples/`，host 生成，`tools/df08-samples.cjs`）：
  - `qa-bad-df08-missing-wordtags.json`（513 B，sha256 `ac0ec408…`）：schemaVersion=13、其它必需数组齐全、**缺 `word_tags`**、canonical 校验和正确；
  - `qa-bad-df08-legacy-v2.json`（297 B，sha256 `3cf4ad7c…`）：极简 schemaVersion=2 旧版备份（banks/lexicon/bank_words/progress/review_log/settings/bookmarks）。
- 结果（`df08/df08.log`、`d1-after-missing.*`、`d2-after-legacy.*`）：
  - 缺 `word_tags` 样本：DocumentsUI 选入 → 返回设置页备份卡，卡内出现红字 **`备份缺少字段 word_tags`** [99,1485][459,1551]，**未弹预览对话框**（无「替换全部/合并导入」）→ 正确拒绝 ✓（与老板描述「提示缺少某个东西、不弹替换/合并窗口」现象一致，文案即「备份缺少字段 X」类）。
  - legacy v2 样本：选入 → 弹出预览对话框「从备份恢复 / qa-bad-df08-legacy-v2.json / 1 个词库 · 1 个单词」+ 取消/替换全部/合并导入 → 点取消关闭（dialog_present=0）→ 旧版备份兼容 ✓。
  - `fatal=0 anr=0`；样本已从 Download 删除。
- **结论建议（报 PM 定级）**：与 PM 源码假设一致——对「旧/不完整备份」的**正确拒绝**（红字「备份缺少字段 X」+ 不弹窗），「偶尔」取决于选到的文件；本轮未复现竞态/SAF 权限丢失导致的间歇失败（同一 good 备份在本轮 T11-R O-2/O-3 与 T12/DF-08 多次选取均正常弹窗；本轮样本各 1 次）。按 seq=538 降级为观察项、不开缺陷单；若老板再遇，建议索取逐字文案与备份文件以逐字核对。

---

## 4. 收尾与还原

| 步骤 | 结果 | 证据 |
|------|------|------|
| 收尾前（01:39:1x） | uid=0(root)；pid 空；85/1.28.8；wm 1080×2340/440dpi；font 1.0；竖屏；theme DARK | `wrapup/wrapup.log` |
| 还原基线 | `sop.sh restore RV-85` 01:39:26：`restorecon_ok`；**`restore verified: 7 files identical`**；`restore-diff.txt` 0 B；`base-files.sha256` == `after-restore.sha256`（IDENTICAL）；rc=0 | `wrapup/wrapup.log`、`after-restore.sha256`、`restore-diff.txt` |
| finalize --rooted | force-stop + unroot + 清 `/data/local/tmp/qa_*` + 删 `/sdcard/Download/qa-bad-*.json` + `logcat -c` → `[ok] 收尾完成` | `cmd.log`、`wrapup/wrapup.log` |
| 终态回读（01:39:37） | `uid=2000(shell)`；pid 空；`versionCode=85 / versionName=1.28.8`；date `Sun Dec 20 17:39:37 GMT 2026`；tz GMT；auto_time 1；wm 1080×2340 / 440dpi；font_scale 1.0；accel 1 / user_rot 0；Download = 既有 22 文件 + `FastMinding/`（无 qa-*/t11r/ui.xml）；`/data/local/tmp` 无 `qa_*` | `wrapup/post-final.txt` |

**已删（本轮 QA 创建/推送）**：`/sdcard/Download/qa-bad-df08-missing-wordtags.json`、`qa-bad-df08-legacy-v2.json`（脚本内 rm + finalize `qa-bad-*.json`）；`/sdcard/ui.xml`；app 数据（测试提交/撤销/批量操作等）由 `base.tar` 整体还原 7/7；logcat 清空。
**保留（未动）**：`/sdcard/Download` 既有 22 文件 + `FastMinding/`；`/data/local/tmp` 既有文件（无 `qa_*`）。
**未回退的设备级设置**：`screen_off_timeout=2147483647`、`svc power stayon true`（防休眠；非 app 数据/权限；已披露）。

---

## 5. 观察项 / not-run / 残余风险

观察项：
1. **抽屉撤销入口位于抽屉底部**：初始滚动位节点 [155,2196][428,2208] 被导航栏上缘裁切（副标题「还有 N 步可撤销」在屏外），需滚到抽屉末尾才完整露出；点击仍可用（本轮滚到后点中）。供 R1 走查/评审参考（不判缺陷）。
2. **DF-06 降级路径的 studyFailed 覆盖层**与卡片背面流内提示 bounds 交叠（[274,1955][806,2021] vs [182,1959][315,2025]）——并入 R1-UI-04（TD-05a）证据。
3. 降级提示 message（「进度刷新失败，已保留上次结果，可重试」）经既有 `LaunchedEffect(vm.message)` 2 秒后自动清除（与其它 message 一致），属瞬态提示；如需更久可见可评估（非缺陷）。
4. 首次上滑偶发未翻页（T12 首跑一次；后续与 probe 均正常）：未定位到必然原因（疑为启动后时序/手势）；复测 probe 与后续多次上滑均一次成功，记观察。

not-run：
1. **补签 / 取消补签 guard 设备抽测**（PM 口径「可抽 1」）：本轮未抽（时间与界面路径成本）；JVM `ProgressRefreshGuardTest(4)` 已由 Dev 覆盖三处接线与锁失败降级；如需设备抽测可在 85 上补。
2. 真机 D6；1.28.8(85) JVM 全量 QA 未重跑（Dev/PM 门禁 115/1158 0/0/0、Lint 0、`--verify-evidence` pass）。
3. DF-08 竞态/SAF URI 权限丢失路径（未复现，无法主动构造；观察项）。

偏离/事件：
- 上一轮 BM 冒烟 gradle（84）失败（daemon 被中断），并卸载了 app + 数据目录丢失；本轮全新安装 85 + 还原基线 7 文件（新 uid u0_a150）。emulator 2.4h 后高负载（曾有两个 DF-06 实例并发）→ `adb reboot` 一次后恢复。
- T12 首跑 Part C 因 QA 脚本边界解析 bug（`][` 未替换）中途退出（非产品）；修复脚本（sed）后 `rv85-t12-partc.sh` 重跑成功。
- T12 首跑 Part A 首次上滑未翻页（见观察 4）；聚焦复核（submit2/regrade）补足 t+1/3/5s 证据。

---

## 6. 证据索引（`A:\projects\ciyi_qa_work\sim-20261220\RV-85\`）

- 换装/基线：`preflight.txt`、`install.log`、`base.tar`（仓库外）、`base.tar.sha256`、`base-files.sha256`、`base.ls.txt`、`base.meta`、`cmd.log`、`base-restored-files.sha256`、`restore-baseline.log`、`after-restore.sha256`、`restore-diff.txt`、`afterboot.log`
- DF-06 `df06/`：`df06.log`、`r1-{before,after,recovered}.{xml,nodes.txt,png}`、`r2-*`、`stats-baseline.{xml,nodes.txt,png}`、`stats-after.{xml,nodes.txt,png}`
- T12 `t12/`：`t12.log`、`swipe-probe.log`、`a0-before.*`…`a5-regrade.*`、`b1-drawer-undo.*`、`b2-after-undo.*`、`c2-newimports-list.*`、`c3-selection.*`、`c4-after-batch.*`、`c5-after-batch-undo.*`、`partc.log`；`t12/submit2/{submit2.log, s1-t800.png, s2-t3413.png, s3-t10078.png, ui-t8202.*}`；`t12/regrade/{regrade.log, r0-submitted-card.*, s1-t881.png, s2-t3290.png, s3-t9510.png, ui-t7805.*}`
- 冒烟 `smoke/`：`smoke.log`、`smoke-01..06-*.{nodes.txt,png}`、`smoke-logcat.txt`
- DF-08 `df08/`：`samples/{qa-bad-df08-missing-wordtags.json,qa-bad-df08-legacy-v2.json}`、`df08.log`、`d1-after-missing.{xml,nodes.txt,png}`、`d2-after-legacy.{xml,nodes.txt,png}`、`push-*.log`
- 收尾 `wrapup/`：`wrapup.log`、`download-before.txt`、`post-restore-rooted.txt`、`post-final.txt`
- 工装（`sim-20261220/tools/`）：`rv85-install.sh`、`rv85-restore-baseline.sh`、`rv85-probe.sh`、`rv85-wake.sh`、`rv85-afterboot.sh`、`rv85-df06.sh`、`rv85-t12.sh`、`rv85-t12-submit2.sh`、`rv85-t12-regrade.sh`、`rv85-t12-partc.sh`、`rv85-swipe-probe.sh`、`rv85-smoke.sh`、`df08-samples.cjs`、`rv85-df08.sh`、`rv85-wrapup.sh`、`rv85-archive.sh`、`rv85-manifest-check.sh`、`start-bg.ps1`、`list-procs.ps1`
- 截图 png、原始 XML、完整 logcat、base.tar 留工作目录；仓库 `qa/evidence/sim-20261220/RV-85/` 只归档文本摘要 + nodes + `fatal-check.txt` + `result.md`。
