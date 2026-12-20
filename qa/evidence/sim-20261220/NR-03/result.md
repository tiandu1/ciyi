# NR-03 执行记录 · Doze 路径（本地提醒在 Doze 下的到点 / 投递 / 补投）

> 状态：**已执行**（2026-12-20，1.28.5(82) @ `0a1fffd`，emulator-5554 / AVD `ciyi_test`，Android 15 / SDK 35，root 通道）。
> **判定（按项目管理员 seq=358 已确认口径；待项目管理员评审）**：**S1 通过 · S2 通过（注入路径有效，未受限）**。
> - S1 读数链：Doze 内到点（20:30:31 / 20:34:01 两检查点均 pending、`device_idle` 约束为正 → defer）→ `unforce`（epoch 1797971701）→ 补投 **恰 1 次**（`occurrenceAt=1797971400000, deliveredAt=1797971782688`）→ 重排次日 20:30（`reminder_scheduled_at=1798057800000`，`origWhen=2026-12-23 20:30:00.000`）→ FATAL 0 → DB 计数不变。
> - S2 读数链：Doze 内到点（s2-c1 同样 defer）→ Doze 内注入 `cmd alarm set-time 1798065300000`（+2h05m）→ **TIME_SET 在 Doze 内送达 ciyi**（`sync unfroze 5412 com.ciyi.app` 22:35:00.873）→ 重排 `reminder_scheduled_at=1798144200000`（2026-12-24 20:30 GMT，与 `reminder-mirror-v82.cjs` 期望一致）→ 无补投 / 无新 history / 无新通知 → `unforce` 后 60s 复读仍无投递 → FATAL 0。
> - 首轮 S1a 因模拟器 system_server Watchdog 被杀（`Blocked in android.fg 68s`，NMI CPU1 卡 `virtio_console`）中止；**属环境侧异常，非 ciyi 缺陷（ciyi FATAL=0）**——项目管理员 seq=367 裁定，并按裁定重试一次（S1b）成功。详见 §1。
> 方案：`A:\projects\ciyi\qa\模拟器补证runbook.md` §3.6（口径 v1，PM seq=358 确认）。
> 工作目录（全文/大文件）：`A:\projects\ciyi_qa_work\sim-20261220\NR-03\`；仓库内文本证据副本：`qa/evidence/sim-20261220/NR-03/`（本文件同目录）。

---

## 0. 前置与基线（`preflight.txt` / `fixture.log` / `base-files.sha256` / `cmd.log`）

- [x] `sop.sh preflight NR-03`：emulator-5554 / AVD `ciyi_test`；`versionName=1.28.5 versionCode=82` targetSdk 37；1080×2340 / 440dpi；TZ GMT；base.apk sha256 `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf`；`adb root` 生效（uid=0）。
- [x] `sop.sh snapshot NR-03`：`base.tar` 7,778,816 B，sha256 `f4acdad6b3ac355853cdaf7dd2c3cbc06d908454c0b057a19e5ccce5d198f70c`，7 个文件（`base-files.sha256`：db / db-shm / db-wal / 3×backups json.gz / shared_prefs）。
- [x] 通知权限：`POST_NOTIFICATIONS granted=true`（`fixture.log`）。
- [x] 冻结自动对时：`settings put global auto_time 0; auto_time_zone 0`；TZ GMT。
- [x] 提醒夹具（`fixture.log`，原「每日目标提醒」为关）：`cmd alarm set-time 1797884640000` → 设备时间 `Mon Dec 21 20:24:03 GMT 2026`（epoch 1797884643）→ App 设置页打开「每日目标提醒」开关 → `reminder_scheduled_at=1797885000000`（2026-12-21 20:30:00 GMT）、`RTC_WAKEUP #3 origWhen 1797885000000 window=+10m0s0ms`。**属测试夹具，收尾由 `base.tar` 整体还原**。
- [x] 基线 DB 计数（只读 sqlite）：`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0`。

---

## 1. 首轮 S1a（2026-12-21 设备 GMT 20:24–20:35）— 环境受限中止（非 ciyi 缺陷）

### 1.1 进入 Doze（`s1.log`）
- 首次 `cmd deviceidle force-idle deep` → `Unable to go deep idle; not enabled`（`mLightEnabled=false mDeepEnabled=false`，`cmd deviceidle enabled all` 为 0）→ `cmd deviceidle enable all` 后重试成功。
- 20:28:04（epoch 1797884885）：`Now forced in to deep idle mode`；`deep=IDLE`，`mLightEnabled=true mDeepEnabled=true mForceIdle=true mState=IDLE mLightState=OVERRIDE`，`mWakefulness=Asleep`。
- 进入时 alarm：`RTC_WAKEUP #2 origWhen 1797885000000 window=+10m0s0ms`；`policyWhenElapsed: requester=+1m45s754ms app_standby=-43s312ms device_idle=+14m55s519ms battery_saver=-16s618ms`；`whenElapsed=+14m55s519ms`。

### 1.2 事件：system_server 被 Watchdog 杀（`watchdog-excerpt.txt` 摘自 `diag3-logcat-full.txt` 28010 行全文）
| 设备时间 (GMT) | 事件（logcat 原文要点） |
| --- | --- |
| 20:28:09.69–754 | `E AppOps: attributionTag DeviceIdleController not declared in manifest of android`（system_server 日志） |
| 20:28:10.157 / .164 | `W Looper: Slow dispatch took 367ms android.fg h=...AbstractLocationProvider$Controller` / `Slow delivery took 425ms android.fg h=...LocationProviderManager` |
| 20:28:33.347 | `I Watchdog: WAITED_UNTIL_PRE_WATCHDOG`（随后 20:28:33–20:29:45 ANR 转储） |
| 20:29:50.723 | `I sysrq: Show Blocked State`；NMI backtrace cpu3（CPU: 3 PID: 663 Comm: watchdog）与 cpu1（`CPU: 1 PID: 504 Comm: logcat`，RIP `iowrite16`，栈 `vp_notify → virtqueue_kick → __send_to_port → put_chars → hvc_write → do_output_char → n_tty_write`，`[virtio_console]`） |
| 20:29:51.984 | `W Watchdog: *** WATCHDOG KILLING SYSTEM PROCESS: Blocked in handler on foreground thread (android.fg) for 68s`（随后 `android.fg annotated stack trace`） |
| 20:29:52.010 / .024 | `*** GOODBYE!` → `I Process: Sending signal. PID: 619 SIG: 9` |
- 到点检查点 c1（`checks.log`，`c1-date.txt`/`c1-prefs.xml`，epoch 1797885033 = Mon Dec 21 20:30:32 GMT）：`deep=`（空，system_server 不在）、`ciyi_alm=0`、`notif_ciyi=0`、`pid=`（空）、`fatal=0`；`scheduled_at=1797885000000`，`reminder_delivery_history` 无 —— **S1 首轮在到点前已被 Watchdog 打断，无有效 defer 读数**。

### 1.3 软重启后（`after-watchdog-logcat.txt` / `after-watchdog-state.txt` / `after-watchdog-prefs.xml` / `after-watchdog-extras.txt`）
- 新 system_server pid 4373：`LOCKED_BOOT_COMPLETED` 20:33:21.207 → launcher proc 5167 20:33:30.537 → `Posting BOOT_COMPLETED user #0` 20:33:39.425 → 20:33:48.488 `Start proc 5412:com.ciyi.app/u0a149 for broadcast {com.ciyi.app/com.ciyi.app.data.CiyiWidgetProvider}` → `Displayed com.android.launcher3/...QuickstepLauncher +15s820ms` 20:34:01.286 → 20:34:09.492 freezing 5412 → 20:34:17.653 `sync unfroze 5412 com.ciyi.app for 3`（BOOT_COMPLETED 送达）。
- **观察项（BOOT_COMPLETED 补投 1 条）**：`BootReceiver` → `ensure` 判 `inDeliveryWindow(1797885000000, now=20:34:18)` 为真 → 消费并投递：history `{"kind":"DAILY_GOAL","occurrenceAt":1797885000000,"deliveredAt":1797885259967,"snoozed":false}`（20:34:19.967）；通知 id 7303（title 今日目标还未完成）；重排 `scheduled_at=1797971400000`（2026-12-22 20:30 GMT）。**非 S1 口径路径，不作为 S1 判定依据**（PM seq=367 裁定口径）。
- 20:34:32 状态（`after-watchdog-state.txt`）：`auto_time=0 auto_time_zone=0 GMT`；`deviceidle enabled=0`、`deep=ACTIVE`；`mWakefulness=Awake`；ciyi pid 5412；ciyi FATAL 命中 **0**。20:35:01 focus 为系统弹窗 `Application Not Responding: com.android.settings`（`after-watchdog-extras.txt`）。
- 处置：如实上报（群进度 seq=361）→ PM seq=367 裁定：Watchdog 属模拟器环境侧异常，非 ciyi 缺陷；同意重试一次 S1（「若再复现 Watchdog：停手，记 not-run 报裁定」；重试成功则按已确认口径出结果）。

---

## 2. S1b 重试（2026-12-22 设备 GMT 20:24–20:38，1.28.5(82)）— 通过

### 2.1 夹具与进入 Doze（`s1b.log` / `s1b-fixture-prefs.xml` / `s1b-enter-*`）
- 20:37:16 → `cmd alarm set-time 1797971040000` → 设备时间 `Tue Dec 22 20:24:05 GMT 2026`（epoch 1797971045）。
- 夹具读数（`s1b-readings.txt`）：`scheduled_at=1797971400000`；`RTC_WAKEUP #3: Alarm{b136cb1 ... origWhen 1797971400000 ... com.ciyi.app}`，`origWhen=2026-12-22 20:30:00.000 window=+10m0s0ms`；`policyWhenElapsed: requester=+5m53s175ms app_standby=-3m4s191ms device_idle=-- battery_saver=-1m47s209ms`；`whenElapsed=+5m53s175ms maxWhenElapsed=+15m53s175ms`；`history` 仅 1 条旧记录（attempt-1 的 1797885000000）。
- 进入（`s1b-enter-*`，host 11:25:07 起）：`input keyevent 223` → `mWakefulness=Asleep`；`dumpsys battery unplug`；`cmd deviceidle enabled all`=1（软重启后已为 1）→ `cmd deviceidle force-idle deep` → `Now forced in to deep idle mode`。
- 20:25:20（epoch 1797971120）：`deep=IDLE`，`mLightEnabled=true mDeepEnabled=true mForceIdle=true mState=IDLE mLightState=OVERRIDE`，`mWakefulness=Asleep`。进入时 alarm：`RTC_WAKEUP #3 origWhen 1797971400000`，`policyWhenElapsed: requester=+4m37s387ms app_standby=-2s399ms device_idle=+14m57s319ms battery_saver=-1m9s992ms`，`whenElapsed=+14m57s319ms maxWhenElapsed=+14m57s319ms`。

### 2.2 读数链（`s1b-readings.txt`；全文 dump 在仓库外工作目录）
| 检查点（设备 GMT） | epoch | deep / wake | ciyi alarm（origWhen；policy device_idle / requester；whenElapsed / maxWhenElapsed） | scheduled_at | history 条数（occurrenceAt…deliveredAt） | ciyi 通知 | FATAL |
| --- | --- | --- | --- | --- | --- | --- | --- |
| b-c1 20:30:31 | 1797971431 | IDLE / Asleep | `RTC_WAKEUP #3 origWhen 1797971400000`；`requester=-33s143ms app_standby=-5m12s929ms device_idle=+9m46s789ms battery_saver=-4m38s693ms`；`whenElapsed=+9m46s789ms maxWhenElapsed=+9m46s789ms` | 1797971400000 | 1 条（1797885000000…1797885259967） | 1 条（when=1797885260140，attempt-1 旧通知） | 0 |
| b-c2 20:34:01 | 1797971640 | IDLE / Asleep | `RTC_WAKEUP #2 origWhen 1797971400000`；`requester=-4m2s810ms app_standby=-8m42s596ms device_idle=+6m17s122ms battery_saver=-8m8s360ms`；`whenElapsed=+6m17s122ms maxWhenElapsed=+6m17s122ms` | 1797971400000 | 1 条 | 1 条（旧） | 0 |
| b-u0 20:35:01（unforce 后） | 1797971702 | ACTIVE / Asleep | `RTC_WAKEUP #1 origWhen 1797971400000`；`requester=-5m3s178ms app_standby=-9m42s964ms device_idle=-2s54ms battery_saver=-9m8s728ms`；`whenElapsed=-2s54ms maxWhenElapsed=+4m56s822ms` | 1797971400000 | 1 条 | 1 条（旧） | 0 |
| b-u5 20:35:09 | 1797971710 | ACTIVE / Asleep | `RTC_WAKEUP #1 origWhen 1797971400000`；`requester=-5m10s911ms app_standby=-6s928ms device_idle=-9s787ms battery_saver=-9m16s461ms`；`whenElapsed=-6s928ms maxWhenElapsed=+4m49s89ms` | 1797971400000 | 1 条 | 1 条（旧） | 0 |
| b-u15 20:35:18 | 1797971718 | ACTIVE / Asleep | `RTC_WAKEUP #1 origWhen 1797971400000`；`requester=-5m19s54ms app_standby=-15s71ms device_idle=-17s930ms`；`whenElapsed=-15s71ms maxWhenElapsed=+4m40s946ms` | 1797971400000 | 1 条 | 1 条（旧） | 0 |
| b-u30 20:35:33 | 1797971733 | ACTIVE / Asleep | `RTC_WAKEUP #1 origWhen 1797971400000`；`requester=-5m34s65ms app_standby=-30s82ms device_idle=-32s941ms`；`whenElapsed=-30s82ms maxWhenElapsed=+4m25s935ms` | 1797971400000 | 1 条 | 1 条（旧） | 0 |
| b-u60 20:36:01 | 1797971762 | ACTIVE / Asleep | `RTC_WAKEUP #1 origWhen 1797971400000`；`requester=-6m2s996ms app_standby=-59s13ms device_idle=-1m1s872ms battery_saver=-10m8s546ms`；`whenElapsed=-59s13ms maxWhenElapsed=+3m57s4ms` | 1797971400000 | 1 条 | 1 条（旧） | 0 |
| **b-u120 20:37:02** | 1797971822 | ACTIVE / Asleep | **`RTC_WAKEUP #22 origWhen 1798057800000`**（`2026-12-23 20:30:00.000 window=+10m0s0ms`）；`requester=+23h52m56s305ms app_standby=-40s875ms device_idle=-- battery_saver=-40s875ms`；`whenElapsed=+23h52m56s305ms maxWhenElapsed=+1d0h2m56s305ms` | **1798057800000** | **2 条**（新增 `1797971400000…1797971782688`） | 1 条（when=**1797971782737**） | 0 |
| s1b-final 20:38:15 | 1797971895 | ACTIVE / Asleep | `RTC_WAKEUP #22 origWhen 1798057800000`；`requester=+23h51m42s474ms app_standby=-1m54s706ms device_idle=--` | 1798057800000 | 2 条 | 1 条（when=1797971782737） | 0 |

### 2.3 关键证据与断言
- **到点 defer（两检查点）**：20:30:31 与 20:34:01 均在 Doze 内：`deep=IDLE`、`mWakefulness=Asleep`；ciyi 闹钟仍 pending，`policyWhenElapsed` 中 `device_idle=+9m46s789ms` / `+6m17s122ms` 为正（约束未满足），`requester` 为负 → 系统未派发；`reminder_scheduled_at` 未变、history 未增、通知未变（旧 when=1797885260140）、FATAL 0。
- **退出 Doze（`s1b-unforce.log`）**：`cmd deviceidle unforce` → `Light state: OVERRIDE, deep state: IDLE / mForceModeManagerQuickDozeRequest: false / mForceModeManagerOffBodyState: false`；`dumpsys battery reset`；`unforced at device_epoch=1797971701`（20:35:01）。b-u0：`deep=ACTIVE`，`device_idle=-2s54ms`（约束已放开，alarm 可投递）。
- **补投恰 1 次**：history 新条 `{"kind":"DAILY_GOAL","occurrenceAt":1797971400000,"deliveredAt":1797971782688,"snoozed":false}`（20:36:22.688）；相对重试前基线恰新增 1 条、无重复、无丢失。logcat：`20:36:21.682 W DeviceIdleController: motion timeout went off and device isn't stationary` → `20:36:21.702 D ActivityManager: sync unfroze 5412 com.ciyi.app for 3`。
- **重排次日**：`reminder_scheduled_at=1798057800000`（2026-12-23 20:30:00 GMT）；`RTC_WAKEUP #22 origWhen=2026-12-23 20:30:00.000 window=+10m0s0ms`；`Alarm Stats: u0a149:com.ciyi.app +1s178ms running, 1 wakeups, 1 alarms: *walarm*:com.ciyi.app.action.REMINDER_ALARM, last -1m55s877ms`（`s1b-final-summary.txt`，软重启以来该闹钟仅 1 次唤醒派发 = 本次补投）。
- **通知（`s1b-final-summary.txt`，`dumpsys notification --noredact`）**：`NotificationRecord pkg=com.ciyi.app id=7303 importance=4 key=0|com.ciyi.app|7303|null|10149 channel=ciyi_reminder.4.1.1 when=1797971782737`；`android.title=今日目标还未完成`；`android.text=完成后今日打卡，进度可在统计页查看`；含「稍后提醒 10 分钟」动作；`mCreationTimeMs=1797885260255`（同一 id 自 attempt-1 起，见 §5 观察项 4）。通知栏截图：`A:\projects\ciyi_qa_work\sim-20261220\NR-03\s1b-shade.png`（127,930 B，通知卡可见上述标题/正文/按钮）。
- **FATAL 0**：`s1b-final-logcat.txt` 全文 `FATAL EXCEPTION` 命中 0；pid 5412 未变（`s1b-final-state.txt`）。
- **DB 计数不变**（`s1b-final-state.txt`）：`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0`，与基线逐项一致（`ReminderSnapshotReader` 只读）。

### 2.4 时序如实说明
- `unforce` 时刻 epoch **1797971701**（20:35:01），`deliveredAt=1797971782688`（20:36:22.688）→ **补投发生在退出 Doze 后 81.7 s**（logcat unfreeze 行 20:36:21.702 为 +80.7 s；其前 20 ms 有 `DeviceIdleController: motion timeout went off and device isn't stationary`）。
- 退出后轮询点为 b-u0(+1s) / b-u5(+9s) / b-u15(+17s) / b-u30(+32s) / b-u60(+61s) / b-u120(+121s)。投递发生在 +81.7 s（history 的 `deliveredAt`），**首次被观测到是在 +121 s 的 b-u120 采集点**（比 runbook「轮询上限 2 min」晚约 1 s，系轮询步长所致；投递本身在 2 min 内）。同时 b-u60 的 `maxWhenElapsed=+3m57s4ms`（约 20:39:58）表明当时该闹钟仍处可接受窗口内。
- 口径对照：PM seq=358 已确认口径「到点→退出→补投 1 次→重排次日→FATAL 0→DB 不变 = 通过」——以上 5 项均满足，故 S1 按口径判 **通过**；上述 81.7 s 延迟属非 force 退出的系统派发时序，按观察项记录（§5 观察项 3），不判缺陷。

---

## 3. S2（2026-12-23 设备 GMT 20:24–22:37，1.28.5(82)）— 通过（Doze 内注入路径有效）

### 3.1 夹具与进入 Doze（`s2.log` / `s2-fixture-prefs.xml` / `s2-enter-*`）
- 20:39:10（epoch 1797971950）→ `cmd alarm set-time 1798057440000` → `Wed Dec 23 20:24:04 GMT 2026`（epoch 1798057444）；`scheduled_at=1798057800000`；`RTC_WAKEUP #3 origWhen=2026-12-23 20:30:00.000 window=+10m0s0ms`，`requester=+5m54s402ms device_idle=--`。
- 进入：`keyevent 223` → Asleep；`dumpsys battery unplug`（AC/USB false）；`cmd deviceidle enabled all`=1 → `force-idle deep` → 20:24:09 `deep=IDLE`，`mForceIdle=true mState=IDLE mLightState=OVERRIDE`；`RTC_WAKEUP #5 origWhen 1798057800000`，`requester=+5m49s234ms app_standby=-2s607ms device_idle=+14m58s401ms`，`whenElapsed=+14m58s401ms maxWhenElapsed=+15m49s234ms`。

### 3.2 读数链（`s2-readings.txt` / `s2-mirror.txt`）
| 检查点（设备 GMT） | epoch | deep / wake | ciyi alarm（origWhen；policy device_idle / requester；whenElapsed） | scheduled_at | history 条数 | ciyi 通知（when） | FATAL |
| --- | --- | --- | --- | --- | --- | --- | --- |
| s2-c1 20:30:31（到点后） | 1798057831 | IDLE / Asleep | `RTC_WAKEUP #4 origWhen 1798057800000`；`requester=-32s571ms app_standby=-6m24s412ms device_idle=+8m36s596ms battery_saver=-5m11s474ms`；`whenElapsed=+8m36s596ms maxWhenElapsed=+9m27s429ms` | 1798057800000 | 2（旧） | 1（1797971782737） | 0 |
| 注入 `set-time 1798065300000` 22:35:00 | 1798065300 | — | （logcat 22:35:00.220 `ConditionProviders.SCP: onReceive android.intent.action.TIME_SET`；22:35:00.873 `sync unfroze 5412 com.ciyi.app for 3` → TIME_SET 在 Doze 内送达 ciyi，见 `s2-time-set-excerpt.txt`） | — | — | — | — |
| s2-inj05 22:35:05 | 1798065305 | IDLE / Asleep | `RTC_WAKEUP #21 origWhen 1798144200000`（`2026-12-24 20:30:00.000 window=+10m0s0ms`）；`requester=+21h54m53s228ms app_standby=-4s922ms device_idle=+7m15s69ms battery_saver=-4s922ms`；`whenElapsed=+21h54m53s228ms maxWhenElapsed=+22h4m53s228ms` | **1798144200000** | 2（旧，未增） | 1（旧 1797971782737） | 0 |
| s2-inj60 22:36:02 | 1798065362 | IDLE / Asleep | `RTC_WAKEUP #20 origWhen 1798144200000`；`requester=+21h53m56s620ms app_standby=-1m1s530ms device_idle=+6m18s461ms`；`whenElapsed=+21h53m56s620ms` | 1798144200000 | 2（旧） | 1（旧） | 0 |
| unforce 22:36:08 → battery reset；s2-u0 22:36:09 | 1798065369 | ACTIVE / Asleep | `RTC_WAKEUP #19 origWhen 1798144200000`；`requester=+21h53m49s709ms app_standby=-1s115ms device_idle=-1s686ms battery_saver=-1m8s441ms`；`whenElapsed=+21h53m49s709ms` | 1798144200000 | 2（旧） | 1（旧） | 0 |
| s2-u60 22:37:10（unforce 后 +61s） | 1798065430 | ACTIVE / Asleep | `RTC_WAKEUP #19 origWhen 1798144200000`；`requester=+21h52m48s804ms app_standby=-1m2s20ms device_idle=-1m2s591ms battery_saver=-50s276ms`；`whenElapsed=+21h52m48s804ms maxWhenElapsed=+22h2m48s804ms` | 1798144200000 | 2（旧） | 1（旧 1797971782737） | 0 |

- **镜像期望（`s2-mirror.txt`，注入时刻 now=1798065300000，GMT）**：`rule=DUE minute=1320 → null`；`rule=DAILY_GOAL minute=1230 → 1798144200000 (2026-12-24 20:30:00 (UTC+00:00))`；`expected=1798144200000`。
- **断言**：① 到点（s2-c1）仍在 Doze、`device_idle=+8m36s596ms` → defer（与 S1 一致）；② 注入（+2h05m = 超出 2h `DELIVERY_WINDOW_MILLIS`）后 ciyi 在 Doze 内收到 TIME_SET → `ensure` 重排 `scheduled_at=1798144200000` = mirror 期望；③ 无补投（history 仍 2 条旧记录）、无新通知（1 条旧，when 未变）；④ unforce 退出后 60 s 复读仍无投递；⑤ FATAL 0；pid 5412 未变。
- 结论：按 runbook §3.6「S2 期望：无投递、`reminder_scheduled_at` = 注入时刻后的下一个 20:30、FATAL 0」→ **通过**；注入路径有效，未出现「注入路径受限 / not-run」情形。维护窗口内投递仍按 runbook 标 **not-run**（不定向构造）。

---

## 4. 恢复与收尾（`rollback.log` / `after-restore.sha256` / `cmd.log`）

- [x] 2026-12-20 11:49:51 host（设备 `Wed Dec 23 22:37:49 GMT 2026` / 1798065469，auto_time=0 / auto_time_zone=0 / GMT）→ `dumpsys battery reset; settings put global auto_time 1; auto_time_zone 1; cmd alarm set-timezone GMT` → 回读 1 / 1 / GMT。
- [x] `adb reboot` → `sys.boot_completed=1`（约 90 s）→ 回读：`Sun Dec 20 03:52:46 GMT 2026`（1797738766；宿主 UTC 03:52:53 = 1797738773，一致）、tz GMT、auto_time=1、auto_time_zone=1；`adb root` → `uid=0(root)`；`deep=ACTIVE`、AC powered true。
- [x] `sop.sh restore NR-03` → `restore verified: 7 files identical`（`after-restore.sha256` = `base-files.sha256`；`restore-diff.txt` 为空）。
- [x] `sop.sh finalize NR-03 --rooted` → `[ok] 收尾完成`（force-stop + unroot + 清 `/data/local/tmp/qa_*` + logcat -c）。
- [x] 终态复核（host 11:53）：`Sun Dec 20 03:53:20 GMT 2026`（1797738800）、tz GMT、auto_time=1、auto_time_zone=1、`uid=2000(shell)`（已 unroot）、ciyi 未运行、`deep=ACTIVE`、AC powered true。

---

## 5. 观察项（非缺陷，不另立缺陷单）

1. **首轮 Watchdog（环境侧）**：见 §1.2。system_server 在 force-idle 后约 2 min 被 Watchdog 杀（`Blocked in handler on foreground thread (android.fg) for 68s`；NMI CPU1 卡在 `virtio_console` 的 `hvc_write`/`__send_to_port` 路径；此前已出现 `Slow dispatch 367ms android.fg`）。ciyi FATAL 命中 0。**PM seq=367 裁定：模拟器环境侧异常，非 ciyi 缺陷。** 首轮未取得有效 defer 读数，按 PM 同意重试一次（S1b）成功。
2. **软重启后 BOOT_COMPLETED 补投 1 条（旁证，不入 S1 判定）**：attempt-1 夹具 `scheduled_at=1797885000000`；软重启后 `BOOT_COMPLETED` 送达 → `BootReceiver` → `ensure` 判 `inDeliveryWindow` 为真（20:34:18，距 occurrence 4m18s，在 2h 内）→ `deliveredAt=1797885259967`（20:34:19.967），通知 id 7303，重排 `1797971400000`。与 NR-08「重启→2h 窗口内补投」行为一致（PM seq=367 口径：可写入观察项）。
3. **S1b 补投发生在 unforce 后 81.7 s**（不是立即）：`deliveredAt=1797971782688`；logcat 20:36:21.682 `DeviceIdleController: motion timeout went off and device isn't stationary` → 20:36:21.702 `sync unfroze 5412 com.ciyi.app for 3` → 通知 when=1797971782737。退出后 5 个轮询点（+1/+9/+17/+32/+61 s）时该闹钟仍 pending、`whenElapsed` 为负（已可投递），系统在 +80 s 左右才派发。属非 force 退出 Doze 的系统侧派发时序，非 ciyi 行为；在本项口径内（投递 1 次、重排正确、无丢失/重复）。
4. **通知复用同一 id 7303**：attempt-1 期间（20:34:19）已发出 id=7303 的通知（`mCreationTimeMs=1797885260255`；`when=1797885260140`）；S1b 补投后为**同 id 更新**（`when=1797971782737`，title/text/channel 相同），通知记录数始终为 1（`ciyi_notif_records=1`）。与固定 `NOTIFY_ID_BASE=7302 + kind.ordinal`（DAILY_GOAL→7303）设计一致；「新增通知」以 `when` 更新 + history 新条为证，不按新 id 记。
5. **deviceidle 开关在软重启后归零**：`cmd deviceidle enabled all` 在 system_server 重启后回到 0（attempt-1 首次强制前遇到 `Unable to go deep idle; not enabled`），`cmd deviceidle enable all` 后恢复；S1b/S2 均先回读 enabled=1 再 force-idle。模拟器/Android 15 测试环境行为，记录备查。

---

## 6. not-run / 范围限制（照实，不记通过）

- **真机 Doze / 厂商省电策略下的投递与延迟**：未验，not-run（D6；本次仅 emulator-5554 的 force-idle 路径）。
- **自然进入 Doze（deep/light 自动进入）时序**：未验，not-run（本轮为 `cmd deviceidle force-idle deep` 强制注入）。
- **维护窗口内到点投递**：not-run（runbook 口径：时机非确定性，不构造）。
- **Doze 下的实际声音 / 振动 / 亮屏 / 锁屏展示**：模拟器不具备真实音频/振动输出，not-run；仅验证到通知记录写入与通知栏可见（`s1b-shade.png`）。
- **S2 注入路径受限**：未发生（TIME_SET 在 Doze 内正常送达），未标 not-run。
- 残留风险：S1b 观测到「unforce → 系统派发」约 80 s 延迟；在真机 Doze 退出/自然唤醒场景下的实际投递时延未知（口径只要求「不丢失、不重复、2h 窗口内补投」，未规定时延上限）。

---

## 7. 证据索引

### 7.1 仓库内文本证据副本：`qa/evidence/sim-20261220/NR-03/`
- 记录：`result.md`（本文件）
- 基线/收尾：`preflight.txt`、`base-files.sha256`、`after-restore.sha256`、`restore-diff.txt`、`cmd.log`、`rollback.log`
- 全程日志：`checks.log`（c1 / b-c1 / b-c2 / s2-c1 等待检查）、`s1.log`、`s1b.log`、`s1b-unforce.log`、`s2.log`
- attempt-1：`after-watchdog-state.txt`、`after-watchdog-extras.txt`、`after-watchdog-prefs.xml`、`diag-alarm.txt`、`watchdog-excerpt.txt`
- S1b：`s1b-readings.txt`（按检查点抽取的 prefs history / 通知数 / alarm policy 原文）、`s1b-final-state.txt`、`s1b-final-summary.txt`、`s1b-uptime-check.txt`、`s1b-fixture-prefs.xml`、`s1b-enter-prefs.xml`、`s1b-final-prefs.xml`、`b-c1-alarm.txt`、`b-c2-alarm.txt`、`b-u0..b-u120-alarm.txt`、`b-c1-prefs.xml`、`b-c2-prefs.xml`
- S2：`s2-readings.txt`、`s2-mirror.txt`、`s2-time-set-excerpt.txt`、`s2-fixture-prefs.xml`、`s2-enter-prefs.xml`、`s2-c1-prefs.xml`、`s2-inj05-prefs.xml`、`s2-inj60-prefs.xml`、`s2-u0-prefs.xml`、`s2-u60-prefs.xml`、`s2-c1-alarm.txt`、`s2-inj05-alarm.txt`、`s2-inj60-alarm.txt`、`s2-u0-alarm.txt`、`s2-u60-alarm.txt`
- 清单：`qa/evidence/sim-20261220/MANIFEST.sha256`（已加入 NR-03 行）

### 7.2 仓库外全文（`A:\projects\ciyi_qa_work\sim-20261220\NR-03\`）
- 快照：`base.tar`（7,778,816 B）、`base.tar.sha256`、`base-files.sha256`、`base.ls.txt`、`base.meta`
- 全文 dump（每检查点）：`b-c1-*`、`b-c2-*`、`b-u{0,5,15,30,60,120}-*`、`s2-c1-*`、`s2-inj05-*`、`s2-inj60-*`、`s2-u0-*`、`s2-u60-*`、`s1b-final-*`（alarm-full ~35 KB、notification ~90 KB、logcat ~1.2 MB、power 等）
- attempt-1：`diag-logcat.txt`、`diag3-logcat-full.txt`（3 MB / 28010 行）、`diag-alarm.txt`、`diag2-ps.txt`、`c1-*`、`s1-enter-*`、`after-watchdog-logcat.txt`、`after-watchdog-notification.txt`
- 截图（二进制，留仓库外）：`fixture-shot.png`、`s1b-pre-shot.png`、`s1b-shade.png`（通知栏：今日目标还未完成 / 完成后今日打卡，进度可在统计页查看 / 稍后提醒 10 分钟）
- 工具（`A:\projects\ciyi_qa_work\sim-20261220\tools\`）：`nr03-fixture.sh`、`nr03-s1-enter-doze.sh`、`nr03-force-idle.sh`、`nr03-wait-check.sh`、`nr03-diag*.sh`、`nr03-s1b-fixture.sh`、`nr03-s1b-enter.sh`、`nr03-s1b-unforce.sh`、`nr03-s1b-verify.sh`、`nr03-s1b-final.sh`、`nr03-s1b-shade.sh`、`nr03-s2-enter.sh`、`nr03-s2-inject.sh`、`nr03-s2-rollback.sh`、`nr03-archive.sh`、`reminder-mirror-v82.cjs`、`sop.sh`、`ui.sh`

---

## 8. 待项目管理员事项
- 评审本 `result.md` 与证据副本；按需回填 not-run 跟踪表 NR-03 状态（建议口径：**模拟器 Doze force-idle 路径通过**（S1 通过 + S2 通过）；真机 Doze/省电、自然 Doze、维护窗口投递仍 not-run）。
- runbook §3.6 状态行是否更新为「已执行 / 结果见 result.md」由 PM 决定（本轮未改动 runbook 正文）。
