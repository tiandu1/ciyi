# NR-08 执行记录 · 真实系统时间回拨、时区与夏令时变化的设备端注入

> 状态：**已执行**（2026-12-20，1.28.2(79)，emulator-5554 / AVD ciyi_test，通道 A root）。
> **判定：通过（8/8 场景一致）**——项目管理员 seq=294 裁定：D/D2 与 `nextTriggerAt` 语义一致，墙钟 ±1h 记已知缺陷 **DF-05（低·边缘）**，不判不通过；DF-05 不并入 1.28.4(81)，排后续单独评估。
> 方案：`A:\projects\ciyi\qa\模拟器补证runbook.md` §3.2。期望值对照：`A:\projects\ciyi_qa_work\sim-20261220\expectations.md`。
> 期望值来源：`tools/reminder-mirror.cjs`（逐行镜像 `ReminderSchedule.nextTriggerAt/nextOccurrence/isQuietAt`，`ReminderPlan.kt:93-118`；先以夹具态回验：now=1797715925000/offset 0 → 1797798600000 与设备既有 `reminder_scheduled_at` 一致）。

## 0. 前置
- [x] preflight + 基线快照：`sop.sh preflight NR-08`（`preflight.txt`：base.apk sha256 与 sidecar 一致、1.28.2(79)）→ `sop.sh snapshot NR-08`（`base.tar` 7,778,816 B、7 个文件，`base-files.sha256`）
- [x] 初始值（`initial.txt`）：`Sat Dec 19 21:25:49 GMT 2026`（epoch 1797715549）/ `persist.sys.timezone=GMT` / `auto_time=1` / `auto_time_zone=1` / SDK 35
- [x] 提醒夹具：**原状态无闹钟**——`alarm-before-full.txt`（05:26 版）无 `com.ciyi.app`；根因：DUE 规则 22:00 ∈ 免打扰 22:00–08:00 → `nextOccurrence=null` → `cancel()`（无需改任何提醒参数，原样保留）。
  按 runbook「若原状态无提醒，先在 App 设置中开启一个提醒，并记录属测试夹具」：在 App 设置里打开「每日目标提醒」开关 → DAILY_GOAL 20:30（每天，enabled=true）。
  夹具态证据：`prefs-fixture.xml`（= `prefs-before.xml`；`reminder_scheduled_at=1797798600000`）、`alarm-before.txt`（`RTC_WAKEUP #17 origWhen 1797798600000 / 2026-12-20 20:30:00.000 window +10m tag=*walarm*:com.ciyi.app.action.REMINDER_ALARM`）、`ui-before-stats.txt` / `shot-00-before.png`（今日目标 10 个不同单词 / 还差 10 个 · 今天已学 0 个 / 新学·复习·专项·拼写 0 次 / 有效学习时长 未记录）。
  该夹具改动在收尾由 `base.tar` 整体还原（见 §1）。
- [x] 冻结自动对时：`settings put global auto_time 0; settings put global auto_time_zone 0`（每场景 `scen-*.log` 回读证实 0/0）
- [x] dry-run（`dryrun.txt`）：`cmd alarm help` 含 `set-time TIME`（毫秒 epoch）与 `set-timezone TZ`（Olson id）；toybox `date` 0.8.11 支持 `-s`；`/system/bin/sqlite3` 存在。**实际注入只用 `cmd alarm set-time` / `cmd alarm set-timezone`（均生效，未用 `date -s`/`setprop`）**。

## 场景结果（每场景：注入 → sleep 3 → 回读 date/epoch/offset/tz → prefs → dumpsys alarm → mirror 期望 → UI 学习统计 dump+截图 → DB 计数 → logcat）

| 场景 | 注入命令（实际所用） | 注入生效证据（date / epoch / offset 回读） | `dumpsys alarm` next trigger（origWhen，设备本地墙钟） | `reminder_scheduled_at` | mirror 期望（nextTriggerAt 语义） | 比对 | 结论 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| A 回拨 1 天 | `cmd alarm set-time 1797629559000`（=1797715959−86400） | Fri Dec 18 21:32:42 GMT 2026 / 1797629562 / +0000 | RTC_WAKEUP #17 `origWhen 1797712200000`；2026-12-19 20:30:00.000 | 1797712200000 | 1797712200000（2026-12-19T20:30Z） | 一致 | 通过 |
| A2 回拨 30 天 | `cmd alarm set-time 1795037612000`（=1797629612−2592000） | Wed Nov 18 21:33:35 GMT 2026 / 1795037615 / +0000 | RTC_WAKEUP #16 `origWhen 1795120200000`；2026-11-19 20:30:00.000 | 1795120200000 | 1795120200000（2026-11-19T20:30Z） | 一致 | 通过 |
| B 前拨 1 天 | `cmd alarm set-time 1795124037000`（=1795037637+86400） | Thu Nov 19 21:34:00 GMT 2026 / 1795124040 / +0000 | RTC_WAKEUP #17 `origWhen 1795206600000`；2026-11-20 20:30:00.000 | 1795206600000 | 1795206600000（2026-11-20T20:30Z） | 一致 | 通过（附注 ①） |
| B2 前拨 7 天 | `cmd alarm set-time 1795728969000`（=1795124169+604800） | Thu Nov 26 21:36:12 GMT 2026 / 1795728972 / +0000 | RTC_WAKEUP #17 `origWhen 1795811400000`；2026-11-27 20:30:00.000 | 1795811400000 | 1795811400000（2026-11-27T20:30Z） | 一致 | 通过 |
| C 时区 Asia/Tokyo | `cmd alarm set-timezone Asia/Tokyo` | Fri Nov 27 06:36:40 JST 2026 / 1795729000 / +0900 / Asia/Tokyo | RTC_WAKEUP #15 `origWhen 1795779000000`；2026-11-27 20:30:00.000（JST） | 1795779000000 | 1795779000000（2026-11-27T11:30Z = 20:30 JST） | 一致 | 通过 |
| C2 时区 America/New_York | `cmd alarm set-timezone America/New_York` | Thu Nov 26 16:37:03 EST 2026 / 1795729023 / -0500 / America/New_York | RTC_WAKEUP #12 `origWhen 1795743000000`；2026-11-26 20:30:00.000（EST） | 1795743000000 | 1795743000000（2026-11-27T01:30Z = 20:30 EST） | 一致 | 通过 |
| D DST 春跳前夜（America/New_York） | `cmd alarm set-time 1804989600000`（2027-03-14T02:00:00Z = 当地 03-13 21:00 EST） | Sat Mar 13 21:00:03 EST 2027 / 1804989603 / -0500 | RTC_WAKEUP #20 `origWhen 1805074200000`；**2027-03-14 21:30:00.000（EDT）** | 1805074200000 | 1805074200000（2027-03-15T01:30Z） | 与 nextTriggerAt 语义一致；**墙钟 = 21:30 EDT，比规则 20:30 晚 1h** | 语义一致·DF-05（低·边缘） |
| Dp 春跳后（对照） | `cmd alarm set-time 1805007900000`（2027-03-14T07:05:00Z = 当地 03:05 EDT） | Sun Mar 14 03:05:03 EDT 2027 / 1805007903 / -0400 | RTC_WAKEUP #15 `origWhen 1805070600000`；2027-03-14 20:30:00.000（EDT） | 1805070600000 | 1805070600000（2027-03-15T00:30Z） | 一致（本地 20:30） | 通过 |
| D2 DST 秋拨前夜（America/New_York） | `cmd alarm set-time 1825549200000`（2027-11-07T01:00:00Z = 当地 11-06 21:00 EDT） | Sat Nov 6 21:00:03 EDT 2027 / 1825549203 / -0400 | RTC_WAKEUP #18 `origWhen 1825633800000`；**2027-11-07 19:30:00.000（EST）** | 1825633800000 | 1825633800000（2027-11-08T00:30Z） | 与 nextTriggerAt 语义一致；**墙钟 = 19:30 EST，比规则 20:30 早 1h** | 语义一致·DF-05（低·边缘） |
| D2p 秋拨后（对照） | `cmd alarm set-time 1825574400000`（2027-11-07T08:00:00Z = 当地 03:00 EST） | Sun Nov 7 03:00:03 EST 2027 / 1825574403 / -0500 | RTC_WAKEUP #15 `origWhen 1825637400000`；2027-11-07 20:30:00.000（EST） | 1825637400000 | 1825637400000（2027-11-08T01:30Z） | 一致（本地 20:30） | 通过 |

共用读数（每场景 `scen-<ID>.log`）：
- **UI 学习统计**（每场景 dump + 截图 `shot-scen-<ID>.png`）：均为「今日目标 10 个不同单词 / 还差 10 个 · 今天已学 0 个 / 新学 0 / 复习 0 / 专项练习 0 / 拼写 0 / 有效学习时长 未记录」——与库内无学习记录一致；无负数、无错日串数、无崩溃。
- **DB 计数**（每场景只读 sqlite）：`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0`，与基线（`before.txt`）逐项相同，全程零新增。
- **logcat**：每场景 `FATAL EXCEPTION| E AndroidRuntime` 命中 = 0（`tmp/scen-<ID>-logcat.txt`）。

### 附注 ①（B 前拨 1 天）：旧 trigger 落到过去 → 闹钟立即投递（顺带证实通知链路）
- 注入前 `reminder_scheduled_at=1795120200000`（Nov 19 20:30 GMT）；前拨 +1 天后 now=Nov 19 21:34 → 原 RTC 闹钟已在过去 → 系统立即投递 `REMINDER_ALARM`。
- 证据：`scen-B-prefs.xml` 中 `reminder_delivery_history=[{kind:DAILY_GOAL, occurrenceAt:1795120200000, deliveredAt:1795124037159, snoozed:false}]`；logcat `TouchableRegionManager onHeadsUpPinnedModeChanged 21:33:58.644`、`RingtonePlayer … Notification sound`（系统 `tmp/scen-B-logcat.txt`）；随后 `Reminder.ensure` 重排到 1795206600000（与 mirror 一致）。
- 插曲：弹出的 heads-up 提醒通知覆盖顶栏，脚本的 `input tap 781 208` 点在通知横幅上 → 经通知 PendingIntent 打开 MainActivity（`ActivityTaskManager START … MainActivity (has extras) flg=0x14000000`）→ 首次 UI dump 采到的是 Feed。已 `am start` 重新进入并补采学习统计（`scen-B-stats-*`、`shot-scen-B.png`，读数同上）。属脚本操作插曲，非缺陷。
- B2（+7 天）时旧 occurrence 已超出 2h 投递窗口 → 未再投递（`reminder_delivery_history` 无新增），符合 `DELIVERY_WINDOW_MILLIS`。

### 附注 ②（DST 现象 → 已定级 **DF-05（低·边缘）**；不判不通过）：跨 DST 切换日前排程出现 ±1h 墙钟偏移
- 现象：切换**前夜**排程，触发时刻按「切换前的 offset」计算 → 切换日当天的触发墙钟偏移 1 小时：
  - 春季（EST→EDT）：D 注入 Sat Mar 13 21:00 EST，规则下一个本地 20:30 应为 2027-03-14 20:30 EDT = 1805070600000；设备实际 `reminder_scheduled_at=1805074200000`，`dumpsys alarm origWhen=2027-03-14 21:30:00.000`（EDT）→ **晚 1h**。
  - 秋季（EDT→EST）：D2 注入 Sat Nov 6 21:00 EDT，规则应为 2027-11-07 20:30 EST = 1825637400000；设备实际 `1825633800000`，`origWhen=2027-11-07 19:30:00.000`（EST）→ **早 1h**。
  - 切换后（Dp/D2p 当地 03:00+ 注入）重排恢复正常：本地 20:30 整。
- 机制（静态读码 + mirror 复算一致）：`Reminder.ensure` 取 `TimeZone.getDefault().getOffset(now)`（`Reminder.kt:66`），`ReminderSchedule.nextOccurrence` 用**同一固定 offset** 推算未来 14 天的候选（`ReminderPlan.kt:103-115`：`localDay*DAY + minute*MINUTE − offset`），不按候选时刻的 DST 状态换算。故设备读数与 `nextTriggerAt` 语义**完全一致**（mirror 全部命中），但与「下一个本地 20:30」的墙钟预期差 1h。
- 影响：仅 DST 切换日当天那一次触发偏 ±1h（触发后 `handleAlarm → ensure` 用新 offset 重算即恢复）。JVM 用例（`ReminderPlanTest`）仅用固定 offset（`east8`），未覆盖真实 DST 时区。
- **项目管理员定级（seq=294，2026-12-20）**：立缺陷单 **DF-05（低·边缘）**，本轮不阻塞、不并入 1.28.4(81)（1.28.4 保持 DF-03+DF-04 最小范围，不动提醒排程核心），排后续单独评估（修复方向：`nextOccurrence` 按候选时刻 offset 计算 + 真实 DST 时区 JVM 用例）。回填口径：**D/D2 与 `nextTriggerAt` 语义一致，墙钟 ±1h 记已知缺陷 DF-05（低·边缘），不判不通过**；runbook §3.2 D 行「09:00 仍为本地 09:00」改记「跨 DST 未重排时 ±1h（DF-05），重排后恢复」（已回填 `qa/模拟器补证runbook.md` §3.2）。
- DF-05 后续验证项（PM 补充线索，未验证、不要求本轮补测）：`AndroidManifest` 中 `BootReceiver` 已注册 `BOOT_COMPLETED`/`TIME_SET`/`TIMEZONE_CHANGED`（exported=false 仍可收系统广播）。若真实 DST 切换时系统发出 `TIMEZONE_CHANGED`，`BootReceiver` 会以新 offset 重排自愈，实际影响可能更窄。
- 未测子项：runbook D 的「02:30 不存在的本地时刻顺延」与「09:00」需经 App TimePicker 改 DAILY_GOAL 时间/免打扰（本轮以现有 20:30 夹具完成跨 DST 探针，已等价揭示同一 offset 机制的 ±1h 偏移）；**「02:30 不存在时刻」记 not-run**（口径按 PM seq=294：现有免打扰 22:00–08:00 会直接抑制 02:30 的触发（`isQuietAt`），同一 offset 机制已由 20:30 夹具等价揭示）。

## 1. 恢复（`restore.log` / `after-restore.sha256` / `cmd.log`）
- [x] `settings put global auto_time 1; settings put global auto_time_zone 1; cmd alarm set-timezone GMT`
- [x] `adb -s emulator-5554 reboot` → 复验：`Sat Dec 19 21:43:00 GMT 2026`（epoch 1797716580；宿主 UTC 21:43:07 对照一致）、tz=GMT、auto_time=1、auto_time_zone=1；`adb root` 重新生效（uid=0）
- [x] `sop.sh restore <NR-08 绝对路径>` → **7/7 文件哈希一致**（`after-restore.sha256` = `base-files.sha256`；`restore-diff.txt` 为空）
  - 插曲：首次 restore 后的哈希清单只输出 6 行（漏了 `files/backups/auto-20261202-092754-…json.gz` 一行，`after-restore.first.sha256` / `restore-diff.first.txt` 已留档）；当即在设备上对该文件单独 `sha256sum` 得 `5f42df8f…131e8e`，与 base 一致；重跑 `sop.sh restore` 后 7/7 一致 → 判为清单采集瞬时遗漏，非内容不符。
- [x] `sop.sh finalize <NR-08 绝对路径> --rooted`（force-stop、unroot、清 `/data/local/tmp/qa_*`、删 `qa-bad-*.json`、logcat -c）

## 2. 结果
- **判定：通过（8/8 场景一致）**（项目管理员 seq=294 裁定）。A / A2 / B / B2 / C / C2 / Dp / D2p = **通过**（alarm 与 prefs 互相印证且与 mirror 期望逐位一致；UI 无错日/负数；DB 零新增；0 FATAL）。
  D / D2（DST 跨切换日前夜排程）：与 `ReminderSchedule.nextTriggerAt` 语义一致（mirror 命中），墙钟 ±1h 偏移 → **记已知缺陷 DF-05（低·边缘）**，不判不通过（见附注②）。
- **残余风险 / 未验**：① 「02:30 不存在本地时刻」子项记 not-run（现有免打扰 22:00–08:00 会抑制 02:30 触发；同一 offset 机制已由 20:30 夹具等价揭示）；「09:00」子项按裁定口径改记「跨 DST 未重排时 ±1h（DF-05），重排后恢复」；② 未等真实时刻让重排后的闹钟自然到点触发（改用「前拨跨过 trigger」方式在 B 实测了到点→通知投递链路）；③ 提醒通知在真机的 Doze/省电下到点表现不在本轮范围（真机 D6 暂缓）；④ DF-05 后续验证项：真实 DST 切换时系统若发 `TIMEZONE_CHANGED`，`BootReceiver` 以新 offset 重排自愈（未验证）。
- **证据清单**（`A:\projects\ciyi_qa_work\sim-20261220\NR-08\`）：
  - 前置/基线：`preflight.txt`、`initial.txt`、`base.tar`(+`.sha256`)、`base-files.sha256`、`base.ls.txt`、`base.meta`、`prefs-before.xml`、`prefs-fixture.xml`、`prefs-after-arm.xml`、`alarm-before.txt`、`alarm-before-full.txt`、`alarm-full-1.txt`、`alarm-full-2.txt`、`ui-before.txt`、`ui-before-drawer.txt`、`ui-before-stats.txt`、`shot-00-before.png`、`dryrun.txt`
  - 场景（A/A2/B/B2/C/C2/D/Dp/D2/D2p）：`scen-<ID>.log`（含 mirror 期望与逐项读数）、`scen-<ID>-prefs.xml`、`scen-<ID>-alarm.txt`、`scen-<ID>-alarm-full.txt`、`scen-<ID>-stats-ui.xml`、`scen-<ID>-stats-nodes.txt`、`shot-scen-<ID>.png`；场景 logcat 原文在 `..\tmp\scen-<ID>-logcat.txt`
  - 恢复：`restore.log`、`restore-diff.txt`（空）、`restore-diff.first.txt`（首次瞬时遗漏留档）、`after-restore.sha256`、`after-restore.first.sha256`、`cmd.log`
  - 复算工具：`..\tools\reminder-mirror.cjs`（nextTriggerAt 镜像）、`..\tools\nr08-scen.sh`、`..\tools\nr08-ui.sh`、`..\tools\nr08-dryrun.sh`、`..\tools\nr08-restore-settings.sh`
- **偏离与意外**：B 场景 tap 被 heads-up 提醒通知截获（已补采，见附注①）；首次 restore 哈希清单漏行（已复核+重跑，7/7 一致）；其余按 runbook 执行。
