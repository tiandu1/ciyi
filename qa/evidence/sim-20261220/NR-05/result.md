# NR-05 执行记录 · SharedPreferences 磁盘写入失败注入

> 状态：**已执行（1.28.2(79) / emulator-5554 / 通道 A adb root）**；判定：**通过**（注入有效）。
> 方案：`A:\projects\ciyi\qa\模拟器补证runbook.md` §3.5。
> 执行人 / 时间：测试验收工程师 / 2026-12-20 07:37–07:44 (+0800)；设备 `date`：Sat Dec 19 23:37–23:44 GMT。

## 0. 前置
- [x] preflight：`preflight.txt`（AVD ciyi_test；Android 15 / SDK 35；1080×2340 @440dpi；com.ciyi.app versionName 1.28.2 / versionCode 79；base.apk sha256 `db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97`；`adb root` 生效 uid=0）
- [x] 基线快照（`tools/sop.sh snapshot NR-05`）：`base.tar` sha256 `e9715128e2d31729fe9c08549f7ebd721a751ebffc5466df18b9b5fb0a8eb039`；`base-files.sha256` 7 文件（与 NR-07 还原后的基线哈希一致：ciyi.db `e28fc366…`、ciyi_prefs.xml `c18f2de0…`）
- [x] `prefs-before.xml` sha256 = `c18f2de0149eb0ea3c49638b59921a50ec59f32c256e823196aba1067dd5f7b9`（4903 B）；`ls -lZ shared_prefs`（before）：`drwxrwx--x 2 u0_a149 u0_a149 u:object_r:app_data_file:s0` + `ciyi_prefs.xml 4903 B u:object_r:app_data_file:s0`（`ls-shared_prefs-before.txt`）
- [x] 选定「普通设置」键（均走 `applySettings → editor.apply()`，**避开**恢复后 ack 路径 `PendingSettingsStore.APPLIED_KEY`）：
  - 窗口 1：卡片字段开关 `show_phonetic`（音标）、`show_pos`（词性）、`show_example`（例句）
  - 解锁后新键：`show_mnemonic`（助记）
  - 可选 commit() 探针：本地提醒「每日目标提醒」规则（`reminders` JSON + `Reminder.scheduleAt` 的 `commit()`）

## 1. 注入与观察
| 步骤 | 命令/操作 | 读数/现象 | 期望 | 结论 |
| --- | --- | --- | --- | --- |
| chmod 前 | `su 0 ls -ld shared_prefs` | `drwxrwx--x 2 u0_a149 u0_a149` | — | 记录 |
| 注入 1 | `su 0 chmod 500 /data/data/com.ciyi.app/shared_prefs` | `ls -ld` 后：`dr-x------ 2 u0_a149 u0_a149`（`ls-ld-after-inject.txt`） | 目录对 app uid 不可写 | 注入生效 |
| 窗口 1 | App 设置页逐个切 音标 / 词性 / 例句（true→false，逐个 dump 重定位坐标） | UI：3 个开关均 `checked=false`（`ui-after-toggles-blocked.xml`、`shot-01-toggles-blocked.png`）；进程 pid 12830 不变、无崩溃；logcat 每条切换各 1 条 `E SharedPreferencesImpl: Couldn't rename file /data/user/0/com.ciyi.app/shared_prefs/ciyi_prefs.xml to backup file .../ciyi_prefs.xml.bak`（23:39:29.543 / 23:39:49.248 / 23:39:58.089，共 3 条；`logcat-blocked.txt`） | 不崩；界面先显示新值但未落盘；无半写/损坏 XML | 符合 |
| 文件状态 | `ls -laZ shared_prefs`、pull `prefs-during-blocked.xml`、sha256 | 目录内仅 `ciyi_prefs.xml` 4903 B（无 `.bak`/`.tmp`/半写残留）；sha256 `c18f2de0…` 与 before **逐字节一致**（`cmp` IDENTICAL）；XML 完整可被 pull/解析 | 无残留 tmp；XML 完整；不截断 | 符合 |
| 重启验证（仍 500） | `am force-stop` → 启动 → 设置 → 卡片字段 | 音标/词性/例句 全部 `checked=true`（回到旧值）；`ui-after-restart-blocked.xml`、`shot-02-after-restart-blocked.png` | 失败期设置回退旧值 | 符合 |
| 恢复可写 | `su 0 chmod 700 shared_prefs` → `drwx------`；切 助记（true→false） | UI `checked=false`（`shot-03-after-unlock-toggle.png`）；logcat 无 SharedPreferences 错误（`logcat-after-unlock.txt` 0 条）；`prefs-after-unlock.xml` sha256 `acddcde0…`（5070 B）≠ before；diff：`show_mnemonic true→false`，`show_phonetic/show_pos/show_example` 仍 `true`（失败期改动未复活） | 成功写入 | 符合 |
| 重启验证 2 | `am force-stop` → 启动 → 设置 → 卡片字段 | 助记 `checked=false` 保留；音标/词性/例句 `checked=true`（`ui-after-restart-unlocked.xml`、`shot-04-after-restart-unlocked.png`） | 恢复后的新设置保留 | 符合 |
| 关键路径（可选）commit() | 注入 2：再次 `chmod 500`（`ls-ld-after-inject2.txt` `dr-x------`）→ 展开「本地提醒」→ 切「每日目标提醒」（false→true，默认 20:30） | UI `checked=true`（`ui-commit-probe-blocked.xml`、`shot-05-commit-probe-blocked.png`）；logcat 1 条 `E SharedPreferencesImpl: Couldn't rename…`（23:42:52.509，`logcat-commit-probe-blocked.txt`）；磁盘 prefs 仍 `acddcde0…` 未变（`reminder_scheduled_at` 未落盘）；但 AlarmManager 已按新计划设置：`RTC_WAKEUP origWhen=1797798600000 (2026-12-20 20:30:00) tag=*walarm*:com.ciyi.app.action.REMINDER_ALARM`（`alarm-during-commit-probe-blocked.txt`）→ `commit()` 失败返回 false 被忽略，未抛异常、未崩、无状态错乱 | 不崩、无状态不一致 | 符合（观察见偏离 7） |
| 重启验证 3（仍 500） | `am force-stop` → 启动 → 设置 → 本地提醒 | 「每日目标提醒」`checked=false`（回到旧值，`ui-after-restart-commit-probe.xml`、`shot-06-after-restart-commit-probe.png`）；启动时 `Reminder.ensure` 按磁盘旧计划（DUE 22:00 处于免打扰 22:00–08:00 被跳过、其余规则关闭 → 无候选）→ `cancel()` 撤销上一步的 alarm：dumpsys 记 `u0a149 #1 Reason=pi_cancelled rtc=2026-12-19 23:43:13.156`，`Pending alarms per uid` 无 u0a149（`alarm-after-restart-blocked.txt`）→ 无残留 alarm / 无持久化不一致 | 旧值回退、状态自洽 | 符合 |
| 解锁 | `chmod 700` → `drwx------`；`ls -laZ`：`ciyi_prefs.xml` 5070 B | 文件已随成功写入更新 | — | 记录 |

## 2. 判定规则提醒
- 注入有效性：阻断期 3 次 `apply()` 在 logcat 均出现 `SharedPreferencesImpl: Couldn't rename file … to backup file …bak`，且磁盘文件逐字节未变 → **注入有效**。
- 通过 = 不崩溃、无半写/损坏 XML、重启后设置回退旧值、数据无其他损伤；`apply()` 失败静默属平台语义不算缺陷 → **全部满足**。
- 不通过 = 崩溃 / XML 截断损坏 / `commit()` 路径状态不一致 → **未出现**（全程 FATAL 0、ANR 0；`logcat-final.txt` FATAL EXCEPTION 计数 0）。

## 3. 结果
- **判定：通过（1.28.2(79)）** ｜ 置信：高（注入生效有 logcat + 磁盘哈希双重证据；3 个 apply 键 + 1 个解锁后键 + 1 个 commit() 路径 + 2 次重启验证）
- **残余风险**：
  1. 单机单轮（emulator-5554 / Android 15 / 通道 A root）；不同厂商 ROM 的 SharedPreferences 落盘失败日志与行为可能略异
  2. `commit()` 探针观察到 1.28.2 的 `Reminder.scheduleAt` 未检查 `commit()` 返回值：写入失败时 AlarmManager 仍被设置（内存态与磁盘短暂不一致），重启后 `Reminder.ensure` 按磁盘旧计划 `cancel()` 自愈；未覆盖「失败后不重启、且新计划在重启前到点触发」的极端窗口（本次新计划 20:30 在数小时后，未发生）。记录为观察项，不判缺陷
  3. 解锁后首次成功写入为 `LocalSettingsSnapshot` 全量快照：会把当时内存中的全部设置落盘，并把基线文件中不存在的默认键补进文件（本次新增 `adaptive_suggestions_enabled=true`、`show_senses=true`、`recall_direction=FORWARD`）——预期实现，非异常
  4. 注入依赖 root（`chmod 500`）；无 root 的真机/环境不可用此手段（NR-05 属 not-run 中"故障注入"类，本次以模拟器通道 A 补齐）
- **回滚**：`chmod 700` → `tools/sop.sh restore NR-05` → **7 files identical**（`after-restore.sha256`、`restore-diff.txt` 为空）→ `tools/sop.sh finalize NR-05 --rooted`（force-stop + unroot + 清 `/data/local/tmp/qa_*` + logcat -c）；核对 `dumpsys package com.ciyi.app` = 1.28.2(79)；`/data/local/tmp` 无 qa_*；`/sdcard/Download/qa-good-v13.json` 暂留（供 NR-06 正向合并导入与 1.28.5(82) good-v13 正向对照），收尾时删。
- **证据清单**：`preflight.txt`、`base.tar`(+`base.tar.sha256`)、`base-files.sha256`、`base.ls.txt`、`base.meta`、`cmd.log`、`prefs-before.xml`(+`prefs-before.sha256`)、`ls-shared_prefs-before.txt`、`ls-ld-after-inject.txt`、`ls-shared_prefs-blocked.txt`、`ui-after-toggles-blocked.xml`、`shot-01-toggles-blocked.png`、`prefs-during-blocked.xml`、`logcat-blocked.txt`、`ui-after-restart-blocked.xml`、`shot-02-after-restart-blocked.png`、`shot-03-after-unlock-toggle.png`、`ui-after-unlock-toggle.xml`、`prefs-after-unlock.xml`、`logcat-after-unlock.txt`、`ui-after-restart-unlocked.xml`、`shot-04-after-restart-unlocked.png`、`ls-ld-after-inject2.txt`、`ui-commit-probe-blocked.xml`、`shot-05-commit-probe-blocked.png`、`logcat-commit-probe-blocked.txt`、`prefs-during-commit-probe.xml`、`alarm-before-blocked.txt`、`alarm-during-commit-probe-blocked.txt`、`alarm-after-restart-blocked.txt`、`ui-after-restart-commit-probe.xml`、`shot-06-after-restart-commit-probe.png`、`logcat-final.txt`、`after-restore.sha256`、`restore-diff.txt`
- **偏离与意外**：
  1. **首次 3 连点因布局位移落空 2 次**：点「音标」后该行出现「恢复默认」链接、行高增加、下方各行下移约 110px，固定坐标的第 2/3 次 tap（869 / 1271）落空未改到设置（无对应写入）；改为每次 dump 重新定位开关行 bounds 后逐个点击成功（logcat 3 条 E 与 3 次点击一一对应）
  2. 阻断期失败日志为 AOSP `SharedPreferencesImpl` 的 `Couldn't rename file … to backup file …bak`（路径 `/data/user/0/com.ciyi.app/...`），每次 apply 恰 1 条；App 层无异常栈
  3. 解锁后 prefs 新增 3 个缺省键（`adaptive_suggestions_enabled`、`show_senses`、`recall_direction`）：源于全量快照写入；基线文件（4903 B）无这些键，属正常
  4. 解锁后 app 重写的 `ciyi_prefs.xml` SELinux label 带 categories（`u:object_r:app_data_file:s0:c149,c256,c512,c768`）；`restore` 已还原原文件
  5. 设备时区显示为 GMT；dumpsys 中 alarm `origWhen=1797798600000` 显示为 `2026-12-20 20:30:00`（本地 20:30，= 每日目标默认 minute 1230）
  6. 基线 prefs 本身无 `reminder_scheduled_at` 键：DUE 规则 22:00 与免打扰 22:00–08:00 重叠被 `nextOccurrence` 跳过、其余规则关闭 → `nextTriggerAt=null` → 不排 alarm；故 commit() 探针选择默认 20:30（免打扰之外）的「每日目标提醒」来触发 `Reminder.scheduleAt`
  7. commit() 探针：`Reminder.scheduleAt` 忽略 `commit()` 返回值仍 `alarm.setWindow(...)`（见残余风险 2）；重启后 `Reminder.ensure` 以旧计划 `cancel()` 自愈，无残留 alarm
  8. `qa-good-v13.json` 仍留设备（与 PM 约定一致）；`/sdcard/Download` 其余 `ciyi-*` 文件为既有现场数据未触碰
