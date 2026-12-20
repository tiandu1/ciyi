# 词忆 ciyi · 模拟器补证 Runbook（NR-04/05/06/07/08 故障注入方案）

> 编写：测试验收工程师（QA）｜日期：2026-12-20｜版本：v0.1 方案稿
> **状态：仅方案，待项目管理员批准后执行。本轮未运行任何 adb / 模拟器命令，未连接任何设备。**
> 依据：`qa/not-run-清单跟踪表.md` §A NR-04~NR-08（`tools/release-gate.cjs:16-27` 门禁 notRunReasons[3..7]）与 §E 优先级；项目管理员 T2-QA 派单「模拟器可自动化补证 runbook（NR-04/05/06/07/08 故障注入等）→ qa/模拟器补证runbook.md（先出方案，模拟器执行待我批准）」
> 与项目管理员版《真机验收清单与not-run跟踪_v1.0.md》（N1–N11 编号）对应：**NR-04=N5、NR-05=N6、NR-06=N7、NR-08=N8**；NR-07（空自定义夹升级+算法切换并发）在管理员表中无单列，按门禁 notRunReasons[6] 原文执行。
> 交叉参考：`qa/JVM覆盖盲点分析-20261220.md`（T/K/U 系列建议用例；DF-01/DF-02 静态发现）。

---

## 0. 范围与结论

| 编号 | 项目（门禁原文） | 本 runbook 方案 | 预估耗时 | 风险 |
| --- | --- | --- | --- | --- |
| NR-06 | 设备端到端恢复故障注入 | 坏备份样本（截断/篡改校验和/未来版本/缺 schemaVersion/v1 快照/缺表）+ 合法备份正向对照，走「设置 → 从备份恢复」SAF 流程，验拒绝提示与数据零损伤 | 20 min | 低（只读+对话框，SAF 导航可能摩擦） |
| NR-08 | 真实系统时间回拨、时区与夏令时变化的设备端注入 | 关自动时间 → 回拨/前拨/setprop 时区/跨 DST 日期；观察「今日」计数、到期、`dumpsys alarm` 与 `reminder_scheduled_at` 重排 | 25 min | 中（需 root；命令语法执行前 dry-run） |
| NR-04 | 进程被杀与断电故障注入 | 评分提交窗口 `kill -9` / `am force-stop`（多轮）+ `adb reboot` 断电模拟；重启后 `PRAGMA integrity_check` 与一致性断言 | 20 min | 中（窗口短，需多轮；仅模拟器 reboot） |
| NR-07 | 空自定义夹升级与算法切换并发的设备端注入 | 旧版库（空 `card_folders` 行）→ 覆盖安装当前 APK 升级到 v15 / 或注入 v14 库触发 onUpgrade；SM-2↔FSRS 快速切换与切换中强杀；**附加 NR-07-EXT**：DF-02（restore 后 `last_batch_undo` 残留）设备侧可达性实证 | 30 min | 中（依赖可用旧 APK 或构造旧库；旧库注入需 chown/restorecon） |
| 合计 | — | 5 项 + 1 附加 | 约 2 小时（含快照/还原/记录） | — |

**执行顺序建议**：NR-06 → NR-08 → NR-04 → NR-07 → NR-05（注入不确定性从低到高；NR-05 的 chmod 注入是否生效需现场判定，若无效如实记「无效注入」而不是失败或通过）。
**可选扩展**（不在本次批准范围，需 PM 单独勾选，见 §6）：NR-03 Doze 路径、NT-12 SAF 截图、NT-11 权限拒绝降级、H-05 quiz 屏截图。

---

## 1. 环境常量与事实依据（执行前逐项核对）

| 项 | 值 | 依据 |
| --- | --- | --- |
| adb | `A:\Apps\android-sdk\platform-tools\adb.exe`（git-bash 下 `/a/Apps/android-sdk/platform-tools/adb.exe`） | 本机实测存在 |
| 模拟器 | `A:\Apps\android-sdk\emulator\emulator.exe`；AVD `ciyi_test`；serial `emulator-5554`（1080×2340 @440dpi） | 交接文档 §7；自测报告 157/318 行；本机实测存在 |
| 历史运行参数 | `-gpu swiftshader_indirect -no-window -no-audio`（无窗口，截图靠 screencap/uiautomator） | 自测报告 245/318 行 |
| 包名 | `com.ciyi.app` | 交接文档 §8 |
| 数据库 | `/data/data/com.ciyi.app/databases/ciyi.db`（`DbHelper` 名 `"ciyi.db"`），WAL 开启→可能并存 `ciyi.db-wal`/`ciyi.db-shm`；`DATABASE_VERSION = 15` | `WordRepository.kt:2341-2349,2421` |
| SharedPreferences | `/data/data/com.ciyi.app/shared_prefs/ciyi_prefs.xml`（全 App 只用 `ciyi_prefs` 一个文件名） | `MainViewModel.kt:109`、`Reminder.kt:32`、`AutoBackup.kt:31,36`、`WordRepository.kt:1903,2174`；grep `getSharedPreferences(` 无其他名 |
| 自动快照目录 | `/data/data/com.ciyi.app/files/backups/auto-<yyyyMMdd-HHmmss>-<uuid>.json.gz`；写入点：升级前（`beforeMigration`，V1 格式）、`before-reset`、`before-delete`、`before-replace`、`before-merge` | `AutoBackup.kt:16,19-30,35-61,81-98`；`WordRepository.kt:1051,1795,1908` |
| 版本 | 分析基线 commit `8eabdfc`（1.28.2(79)）；**当前 `dist/` 只有 1.28.1(78) 正式 APK**（`ciyi-1.28.1-78-release-df5d3694….apk` / `…0daf6e80….apk`），1.28.2 正式件待门禁出件 | `dist/` 实测；`app/build.gradle.kts:15` = 1.28.2 |
| APK 可调试性 | release 包**非 debuggable**（`run-as` 报 `package not debuggable`），历史设备取证用 `adb root` + `su 0` + 镜像内 `sqlite3`；debug 构建可用 `run-as` | 自测报告 153/325/396/465 行 |
| 宿主辅助 | Node v26.3.0 自带 `node:sqlite`（已实测可用 `DatabaseSync`），可拉库到宿主机做 `PRAGMA integrity_check` 与行数核对 | 本机实测 |
| 模拟器时区 | 历史为 GMT（宿主 +0800）；每轮以 `adb shell date`/`getprop persist.sys.timezone` 实读为准 | 自测报告 557 行 |

**prefs 键参考（注入与核对用）**：`algo_mode`（`MainViewModel.kt:381`、`WordRepository.kt:1903`）、`current_bank`、`resume_<bankId>`、`last_ord_<bankId>`、`spell_folder`、旧 `undo_stack`（`MainViewModel.kt:374-375`，升级后一次性搬入表并删除键）、`reminder_master_enabled/reminder_enabled/reminder_hour/reminder_minute/reminder_sound/reminder_vibrate/reminder_pop`（`Reminder.kt:34-41`）、`reminder_scheduled_at`、`reminder_pending_snooze`（`Reminder.kt:45-46`，写于 `scheduleAt` 的 `commit()`）、`daily_goal_words/daily_new_limit/daily_goal_minutes/day_boundary_hour` 等（`Reminder.kt:318-337` 附近）。DB 侧：`learning_meta` 键 `algorithm`、`last_batch_undo`（`BatchEditStore.kt:17`）。

---

## 2. 安全红线与通用 SOP（每项实验都必须完整走一遍）

### 2.1 红线（违反任一条立即中止）

1. **只绑 `emulator-5554`**：每条 adb 命令带 `-s emulator-5554`；开始前 `adb devices` 若出现非 `emulator-5554` 的在线设备（历史有无线真机 PFTM10），**不触碰、不 `adb kill-server`**，只按 serial 操作。
2. **不碰真机**（D6：真机验收暂缓）；破坏性注入只在模拟器。
3. **先快照、后注入**；跑完逐字节还原 + 校验哈希 + `am force-stop` + `adb unroot`（如用过 root）+ 清 `/data/local/tmp`。
4. **一切操作留痕**：命令、退出码、原始输出、前后状态指纹写进 `cmd.log`；无效注入/被拒/阻塞如实标 `not-run` 或 `阻塞`，**不伪造、不把本地结果说成真机结论**。
5. 不修改产品源码、不修改测试、不 commit（QA 只产出证据与报告；若需修复 DF-01/DF-02 由 Dev 实施）。
6. 还原主库文件前**必须清 `-wal`/`-shm` 旁文件**（WAL 旁文件若与覆盖后的主库不配对会造成不一致；交接文档 §8 与 `DbHelper` 注释 `WordRepository.kt:2346-2349` 明确「任何按文件覆盖主库的还原都必须先清旁文件」）。本 SOP 的「整目录替换」天然满足。

### 2.2 取证通道选择（待 PM 拍板，见 §5）

| 方案 | APK | 特权通道 | 优点 | 缺点 |
| --- | --- | --- | --- | --- |
| **A（建议首选）** | 1.28.2(79) 正式 release APK（门禁出件后） | `adb -s emulator-5554 root` → `su 0` | 测的就是交付件 | 依赖 AVD 镜像为可 root（历史 adbd 可 root，实测为准） |
| B | `./gradlew :app:assembleDebug` 产物（同一源码） | `run-as com.ciyi.app` | 不依赖 root | 测的是 debug 变量（debuggable、可能不同构建配置），结论须标明「debug 构建」；需 QA/Dev 额外构建并记哈希 |

下文命令默认写 `sudo()`=`su 0`（方案 A）；方案 B 时把 `su 0 <cmd>` 换成 `run-as com.ciyi.app <cmd>` 即可（`run-as` 只读 `/data/data/com.ciyi.app` 自身目录）。

### 2.3 证据目录约定

- 工作目录（仓库外，QA 输出规范）：`A:\projects\ciyi_qa_work\sim-<YYYYMMDD>\`；每项一个子目录 `NR-xx\`：
  - `cmd.log`（顺序记录命令原文 + 退出码 + 输出）、`preflight.txt`（设备/版本/前台/时间/时区/APK 哈希）、`base.tar` + `base.tar.sha256` + `base.ls.txt`（基线快照）、`prefs-before.xml`/`prefs-after.xml`、`db-after.sqlite`（拉回宿主核对用）、`logcat.txt`、`shot-*.png`、`result.md`（记录模板见 §5）。
- 基线 `base.tar` 等大二进制留仓库外；评审后由 PM 决定哪些文本证据（`cmd.log`、`result.md`、截图、哈希清单）归档进 `qa/evidence/`（与 T1 的 `qa/evidence/` 约定一致）。

### 2.4 标准快照 / 还原 SOP（所有 NR 共用）

```bash
ADB="/a/Apps/android-sdk/platform-tools/adb.exe"; SER="-s emulator-5554"
# 0) 设备守卫（结果写入 preflight.txt；avd name 不是 ciyi_test 或在线设备异常 → 中止）
"$ADB" devices
"$ADB" $SER emu avd name                                   # 期望 ciyi_test / OK
"$ADB" $SER shell "getprop ro.build.version.sdk; date; getprop persist.sys.timezone"
"$ADB" $SER shell "dumpsys package com.ciyi.app | grep -E 'versionCode|versionName|debuggable'"
"$ADB" $SER shell "su 0 sha256sum /data/data/com.ciyi.app/databases/ciyi.db" > "$OUT/db-before.sha256"

# 1) 基线快照（先停应用；toybox tar 走 stdin/stdout，二进制安全）
"$ADB" $SER shell am force-stop com.ciyi.app
"$ADB" $SER exec-out su 0 sh -c 'cd /data/data/com.ciyi.app && tar -cf - databases shared_prefs $( [ -d files/backups ] && echo files/backups )' > "$OUT/base.tar"
sha256sum "$OUT/base.tar" | tee "$OUT/base.tar.sha256"
"$ADB" $SER exec-out su 0 sh -c 'cd /data/data/com.ciyi.app && ls -lR databases shared_prefs files 2>/dev/null' > "$OUT/base.ls.txt"
#   失败兜底：若镜像无 tar，退回逐文件：adb exec-out su 0 cat /data/data/com.ciyi.app/databases/ciyi.db > base/ciyi.db（-wal/-shm、prefs 同理）

# 2) 还原（整目录替换 → 天然清掉 -wal/-shm 等旁文件）
"$ADB" $SER shell am force-stop com.ciyi.app
"$ADB" $SER exec-in su 0 sh -c 'cd /data/data/com.ciyi.app && rm -rf databases shared_prefs && tar -xf -' < "$OUT/base.tar"
# 3) 逐文件哈希校验（比 tar 整包比对更稳）
"$ADB" $SER exec-out su 0 sh -c 'cd /data/data/com.ciyi.app && find databases shared_prefs -type f 2>/dev/null | sort | xargs sha256sum' > "$OUT/after-restore.sha256"
#    对照 base.ls.txt/base 逐文件 sha256（快照时同法生成一份 base-files.sha256）；不一致 → 重做还原并记录
# 4) 收尾
"$ADB" $SER shell am force-stop com.ciyi.app
"$ADB" $SER unroot            # 若本轮 root 过
"$ADB" $SER shell "su 0 rm -rf /data/local/tmp/qa_*" 2>/dev/null || "$ADB" $SER shell "rm -rf /data/local/tmp/qa_*"
"$ADB" $SER logcat -c
```

> 快照口径说明：`am force-stop` 是强杀，SQLite 的 `-wal` 可能未 checkpoint；因此快照**整套**（`ciyi.db` + 存在的 `-wal`/`-shm`）原样保存、原样放回，二者是一致的一组。宿主侧如需核对库内容：`"$ADB" $SER exec-out su 0 cat /data/data/com.ciyi.app/databases/ciyi.db > db-after.sqlite`（如需含未 checkpoint 的帧，把 `-wal` 一并拉回同目录），再用 Node `node:sqlite` 打开做 `PRAGMA integrity_check` 与计数。
> 还原后属主/上下文：整目录 tar 还原在 `su 0` 下保留原 uid 与 SELinux 标签；若手工 `cp` 单文件（如 NR-07 路径 A2），必须 `chown` 成 app uid 并 `restorecon`（见 NR-07）。

### 2.5 UI 自动化与取证约定

- 历史工装：`output/ui.cjs`（`feed`/`dtap`/`sql`/`shot`，每次 dump 前删旧 `/sdcard/ui.xml`）；执行时可复用或重新封装到 `qa/`（QA 脚本属允许改动范围）。**不盲用旧坐标**：每次以新鲜 `uiautomator dump` 的唯一节点定位；先核对前台包名 `com.ciyi.app`。
- 每步证据：`adb exec-out screencap -p > shot-XX.png` + `uiautomator dump /sdcard/ui.xml && pull`（文本断言用 dump 的 text/content-desc，不靠 OCR）；`adb -s emulator-5554 logcat -d -v threadtime` 落 `logcat.txt`，关注 `FATAL EXCEPTION`、`AndroidRuntime`、`SQLite`、`Reminder`、`ciyi` tag。
- 测试夹具前提：若模拟器内现有库没有可学/到期词，需先在 App 内导入或学几个词，**并在记录里写明夹具来源**；NR-07 之外的项**不做 SQL 伪造进度**（若确需老化 `due_at`，按历史做法标注「仅模拟器夹具」并记入 `cmd.log`）。

---

## 3. 逐项方案

### 3.1 NR-06 设备端到端恢复故障注入

**对应**：NR-06（gate notRunReasons[5]；管理员表 N7）。**JVM 已覆盖**：`BackupCodecTest`（约 55 例：JSON 损坏、校验和、版本门槛、缺表、非法行等）、`BackupReadingTest`(14)、`BoundedZipTest`(7)。**设备端未验**：SAF 选文件 → `pickRestore` → 提示文案 → 数据零损伤。

**前置**：当前版本 APK 已装并启动过；模拟器里有一份可导出的数据（或用历史合法备份样本，须 schema 13 兼容）。

**准备样本（宿主机，执行时写一个 QA 小脚本，如 `qa/make-bad-backups.cjs`，用 Node 处理 JSON）**：
1. 正向基线：App「设置 → 导出完整备份」→ SAF 存到 `Download` → `adb pull /sdcard/Download/<导出名> good-v13.json`；`node -e` 校验可解析、`schemaVersion=13`、`word_tags` 为数组（非 v13 样本不要用）。
2. 故障样本（推到 `/sdcard/Download/qa-bad-*.json`）：
   - `bad-truncated.json`：`good` 截断到 60% 字节 → 期望提示「备份文件不是合法 JSON」（`BackupCodec.parse`）。
   - `bad-changed-payload.json`：改一条 `banks[0].name` 而不重算 `sha256` → 期望提示「sha256 校验不通过…」。
   - `bad-future.json`：`schemaVersion=99` → 期望「备份来自更高版本（schemaVersion=99），请升级 App 后再恢复」（**注意**：`parse` 先做版本判断还是先验校验和，执行时以实际提示为准并在 `result.md` 记录两者顺序；若先验校验和，需按 canonical 规则重算后再试）。
   - `bad-no-schema.json`：删除 `schemaVersion` → 期望「缺少 schemaVersion…」。
   - `bad-v1.json`：`{"words":[],"progress":[],"review_log":[]}` 形态（v1 快照，含 `words` 无 `lexicon`）→ 期望「v1 快照」显式拒绝文案。
   - `bad-missing-table.json`（可选）：删除 `progress` 数组并按 `BackupCodec.canonical` 同规则重算 sha256 → 期望缺表提示（重算逻辑以 `BackupCodec.kt` 的 canonical 为准，执行时若做不出正确签名就降级为「不做校验和重算」并在记录说明）。
   - `bad-huge.json`（可选）：> 大小上限的大文件（`BackupReading` 的 TooLarge 路径，复用 `BackupReadingTest` 的阈值口径）→ 期望「过大拒绝」提示。
3. 推文件：`adb -s emulator-5554 push bad-*.json good-v13.json /sdcard/Download/`；`am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/<file>`（确保 DocumentsUI 可见）。

**执行步骤（逐样本）**：
1. 取值指纹：DB 逐文件 sha256 + `prefs` sha256 + 关键行数（`banks/lexicon/progress/review_log/learning_events/word_tags` 计数）写 `before.txt`。
2. `uiautomator dump` 定位：设置页 →「从备份恢复」按钮（`SettingsScreen.kt:458/476`「从备份恢复」）→ 系统 DocumentsUI 打开 → 点 `Downloads` → 选样本文件。
3. 观察并截图/dump：出现的是**拒绝提示**（Snackbar/message 文本）还是恢复预览对话框；记录原始文案。
4. 断言：未出现恢复确认对话框；取消/返回后重取指纹，与 `before.txt` **逐字节相同**；`logcat` 无 FATAL。

**正向对照**：选 `good-v13.json` → 期望出现恢复预览对话框（文件显示名、词数、个人内容冲突若有、续读实况提示）→ 点取消（`cancelRestore`）→ 指纹不变；再走一次 **MERGE 确认** → 出现「已恢复：新增 X 词 · Y 条进度…」成功提示 → 读库确认行数/词数符合预期 → **完成后还原基线快照**（正向恢复会改数据）。

**判定**：全部故障样本被拒 + 每一步数据指纹不变 + 无崩溃 = 通过；任一坏样本进入确认对话框/改数据/崩溃 = 不通过（记缺陷证据：文件、文案、指纹差）。若 SAF 选择器导航失败（历史 NT-12 同类摩擦），保留阻塞截图与命令，标 `not-run（阻塞：SAF 导航）`。

**回滚**：还原基线快照；`adb shell rm -f /sdcard/Download/qa-bad-*.json`（含可选把导出样本一并清理或保留记录）。

---

### 3.2 NR-08 真实系统时间回拨、时区与夏令时变化的设备端注入

**对应**：NR-08（gate notRunReasons[7]；管理员表 N8）。**JVM 已覆盖**：排期/提醒时间纯函数（`ReminderSchedule`/`ReminderPlan`/`DailyGoal` 相关测试；`review_log.at` 等）。**设备端未验**：`BootReceiver` 对 `TIME_SET`/`TIMEZONE_CHANGED` 的 `Reminder.ensure` 重排、App 对系统时间跳变的真实表现。

**前置**：`adb -s emulator-5554 root`（或 `su 0` 可用）；关闭自动时间/时区；先记录初始值：`date`、`getprop persist.sys.timezone`、`settings get global auto_time`、`settings get global auto_time_zone`。提醒需为开启状态（否则 `Reminder.ensure` 走 `cancel()`，观察点改为「已调度闹钟被取消/不产生」）；若原状态无提醒，先在 App 设置中开启一个提醒（如 09:00 自定义），并记录该改动属于测试夹具。

**命令脚手架**（toybox `date` 语法执行前先 `su 0 date --help` dry-run；以下为方案示例）：
```bash
"$ADB" $SER shell "date; getprop persist.sys.timezone; settings get global auto_time; settings get global auto_time_zone"
"$ADB" $SER shell "dumpsys alarm | grep -i -A3 ciyi" > alarm-before.txt
"$ADB" $SER exec-out su 0 cat /data/data/com.ciyi.app/shared_prefs/ciyi_prefs.xml > prefs-before.xml
NOW=$(date +%s)
# 冻结自动对时（否则模拟器会跟宿主同步把改动冲掉）
"$ADB" $SER shell "su 0 settings put global auto_time 0; su 0 settings put global auto_time_zone 0"
```

| 场景 | 注入 | 观察 / 断言 |
| --- | --- | --- |
| A 回拨 1 天/1 个月 | `su 0 date -s @$((NOW-86400))`（或 toybox 的 `date MMDDhhmmYYYY.ss`，执行前确认） | ① `BootReceiver`（`ACTION_TIME_CHANGED`，`Reminder.kt:412-426`）触发 `Reminder.ensure`：`dumpsys alarm` 中 `com.ciyi.app` 的 `RTC_WAKEUP` 触发时刻 = 回拨后「下一个本地提醒时刻」；`prefs` 中 `reminder_scheduled_at` 更新为该时刻（`Reminder.kt:103-114`）；② 打开 App：「今日」窗口/到期词按回拨后的本地时刻计算（`DailyGoal.epochDay`，默认 `day_boundary_hour=0`，`DailyGoal.kt:20`），不崩、不产生负数天/重复打卡/重复计数；③ `learning_events`/`review_log` 无新增重复事件 |
| B 前拨 1 天/7 天 | `su 0 date -s @$((NOW+86400*7))` | 到期词按新时间增多符合排期；今日计数进入新的一天（不串前一天的数）；提醒触发时刻随之落到新「今天」的下一个点 |
| C 时区切换 | `su 0 setprop persist.sys.timezone Asia/Tokyo`（再试 `UTC`/`America/New_York`）；也可 `cmd alarm set-timezone`（若镜像支持，执行时先查 `cmd alarm help`） | `ACTION_TIMEZONE_CHANGED` → `Reminder.ensure` 重排；`dumpsys alarm` next trigger 与 `reminder_scheduled_at` 应保持「新时区的同一个本地钟点」；App 内今日/到期显示随本地时区一致刷新 |
| D 夏令时（DST） | 时区设 `America/New_York`，日期设到 3 月第二个周日 02:00 春季跳变前夜/或 11 月第一个周日 02:00 秋季回拨前夜，设提醒在 02:30 或 09:00 附近（可用 prefs `reminder_hour/reminder_minute` 经 App 设置改，不要直接改 XML） | **口径以「与 `ReminderSchedule.nextTriggerAt` 语义一致」为准**（2026-12-20 项目管理员裁定，见 §3.2 表下注）：跨 DST 未重排时墙钟 ±1h 记已知缺陷 DF-05（低·边缘），重排后恢复；不存在的本地时刻（02:30）未单测记 not-run（现有免打扰 22:00–08:00 会抑制 02:30 触发；同一 offset 机制已由 20:30 夹具等价揭示）；`dumpsys alarm`/`reminder_scheduled_at` 与 `ReminderSchedule.nextTriggerAt` 语义一致（该纯函数已 JVM 测）；App 不崩 |

> 口径裁定注（2026-12-20，项目管理员，基于 NR-08 设备实测 `..\ciyi_qa_work\sim-20261220\NR-08\result.md`）：D 行原「09:00 仍为本地 09:00」改记「跨 DST 未重排时 ±1h（DF-05），重排后恢复」；DF-05 后续验证项（未验证，非本轮补测）：真实 DST 切换时系统若发出 `TIMEZONE_CHANGED`，`BootReceiver` 以新 offset 重排可自愈。

**记录要点**：每场景前后各存：`date` 输出、`alarm-*.txt`、`prefs-*.xml`（`reminder_scheduled_at`、`reminder_history`）、App 首页「今日 x / y」显示（`uiautomator dump` 文本）、页面截图；SQL 读数（`review_log` 当日条数等）用 `su 0 sqlite3 /data/data/com.ciyi.app/databases/ciyi.db "..."`。

**恢复**：`su 0 settings put global auto_time 1; su 0 settings put global auto_time_zone 1`；`persist.sys.timezone` 还原为初始值；`adb -s emulator-5554 reboot` 让模拟器重新对时并复验 `date` 正常；最后走 §2.4 还原基线快照。

**判定**：四个场景 App 不崩、无重复/错日计数、提醒重排与本地规则一致（alarm 与 prefs 读数互相印证）、无异常日志 = 通过；任一读数与预期不符 → 不通过并附原始读数（不脑补原因，原因分析交 Dev）。

**风险/限制**：模拟器对 `date -s` 与 `setprop persist.sys.timezone` 的支持随镜像版本不同；若某注入命令不生效（`date` 未变），记录「注入无效」并标该场景 `not-run`。DST 场景若镜像不接受相应时区/日期，也记 `not-run`。

---

### 3.3 NR-04 进程被杀与断电故障注入

**对应**：NR-04（gate notRunReasons[3]；管理员表 N5）。**JVM 已覆盖**：假库事务回滚/快照测试（`LearningJournalTest.transactionFailureRollsBackScoreEventProgressAndResumeTogether`、`UndoStackTest.undoRejectedAfterRollbackLeavesCredentialOnTheStack` 等）。**设备端未验**：真实 SQLite(WAL) 上「提交瞬间进程死亡/断电」的落地状态。

**注入依据（代码事实）**：评分提交在 `WordRepository.saveStudy`（`WordRepository.kt:877-892`）单事务内完成「`journal.markEntry`（learning_events + review_log + progress）→ `INSERT OR REPLACE study_resume` → `undo_stack.push`」；SQLite 事务原子 ⇒ 任一时刻被杀应只有「提交前」或「提交后」两种一致态，不允许半写。

**子场景 A：评分提交中被强杀（多轮）**
1. App 打开进入学习流，确认界面在前台且当前词可见（uiautomator dump 取当前档位按钮节点坐标）。
2. 并行注入：一个脚本循环 `input tap <档位坐标>`（或上滑）；另一个脚本在随机延迟 0–300ms 后 `su 0 sh -c 'p=$(pidof com.ciyi.app); [ -n "$p" ] && kill -9 $p'`（或直接 `am force-stop com.ciyi.app`）。重复 **10 轮**（每轮换不同延迟档：0/50/100/150/200/300ms）。
3. 每轮重启 App（`am start -n com.ciyi.app/.MainActivity`），记录：能否正常进入学习流（续读恢复）、无崩溃弹窗；`logcat` 无 FATAL。
4. 全部轮次结束后做全量一致性核对（宿主 `node:sqlite` 或设备 `su 0 sqlite3`）：
   - `PRAGMA integrity_check` = `ok`；`PRAGMA user_version` = 15。
   - `review_log` 行数 == `learning_events WHERE kind='REVIEW' AND revoked=0` 的行数（有效评分一一对应）；`learning_events WHERE kind='REVIEW' AND revoked=0 AND log_id IS NULL` 为 0（`BackupCodec` 同一不变式）。
   - `learning_events` 中 `kind='REVIEW'` 的每条 `after_json` 序列重放尾态 == `progress` 当前行（每个 lexicon 至多一行；无进度行的词没有有效 REVIEW）。
   - `undo_stack` 行数 ≤ 20；每条凭据的 `event_key` 能在 `learning_events` 找到对应事件（否则为孤儿凭据）。
   - `study_resume` 行允许存在/消失（每次续读会覆盖），但内容可被 App 正常解析（打开不崩）。
   - 记录每轮前后 `review_log` 增量 ∈ {0, 1} 类整步变化（不出现「事件+1 但 review_log 不变」等半写）。
5. 若某轮杀在 UI 翻面后尚未提交（`stageGrade` 仅内存暂存，`MainViewModel.kt:873` 附近），重启后该次暂存丢失属预期（未落库），在记录中区分「未提交丢失(预期)」与「半写(缺陷)」。

**子场景 B：断电模拟（模拟器 reboot）**
1. 同 A 的并行注入，把 `kill -9` 换成 `adb -s emulator-5554 reboot`（约 30s 恢复，历史 165 行），重复 3 轮。
2. 重启后首启 App：期望无 crash、数据为提交前/后一致态；再做 A 的全量一致性核对。
3. 备选 `adb -s emulator-5554 emu kill` 后按 §1 参数重启 AVD（仅当 reboot 路径异常时使用，记录启动命令）。

**判定**：多轮注入后 `integrity_check=ok` + 全部一致性断言通过 + 无 FATAL + 无半写 = 通过；任何半写/孤儿凭据/崩 = 不通过（保留 `db-after.sqlite` 原样为证）。

**回滚**：走 §2.4 还原基线快照（本项会改数据）。

**风险/限制**：提交窗口毫秒级，`input tap` 与 `kill` 的竞态不保证命中事务内；以「多轮 + 延迟扫描」近似覆盖，并在 `result.md` 如实写「命中时机未知，只能证明 K 轮后无不一致」。若发现 `kill -9` 从未在提交前/后落到窗口内（如每轮都是未提交丢失），结论降级为「未命中提交窗口的通过」并标出残余风险。

---

### 3.4 NR-07 空自定义夹升级与算法切换并发的设备端注入

**对应**：NR-07（gate notRunReasons[6]「空自定义夹升级与算法切换并发的设备端注入（真实 SQLite 与源码机械回归已覆盖）」；管理员表无单列）。**JVM 已覆盖**：`MigrationV5Test`（card_folders/folder_items）、`MigrationV12–V15Test`、`FolderQueriesTest`、`LearningJournalTest.switchedAndResetTimelinesSurviveOldCorrections`、Algorithm 相关测试。**设备端未验**：真实升级链（DB 版本 <15 → 15）上空夹数据保留；切换算法与并发/中断。

**A. 空自定义夹 + 升级到 v15**

- **路径 A1（首选：真实旧版覆盖安装）**：
  1. 确认可用旧 APK：`dist/` 现存历史包 `ciyi-1.3.0.apk`…`ciyi-1.7.0.apk`、`ciyi-1.10.0-dev.apk`…`ciyi-1.23.3-68-release-*.apk` 等；**需其 DB 版本 ∈ [5,14]**（≥5 才有自定义夹 V5；<15 才会触发升级）且与当前包同签名（历史均为同一 debug 证书，安装时以 `install -r` 是否 `Success` 实测为准）。**选哪个旧包由 Dev/PM 在批准时指定**（可先在模拟器装旧包后 `su 0 sqlite3 … "PRAGMA user_version"` 读版本再定）。
  2. 从基线快照还原回干净态（或卸载当前包 `pm uninstall com.ciyi.app`——会清数据，先确认快照在手）→ `adb -s emulator-5554 install -r <old.apk>` → 启动。
  3. 在旧版本 UI 建一个**空**自定义夹（`card_folders` 有 1 行、`folder_items` 0 行；若旧版 UI 不支持空夹或建夹必选词，改用旧版自带 `sqlite3` 插入 1 行 `card_folders` 并记 `cmd.log` 标注为夹具）。
  4. 读升级前基线：`user_version`（期望 <15）、`card_folders` 行数=1、`folder_items` 计数、`banks/lexicon/progress/review_log/learning_events` 计数。存 `pre-upgrade.sql` dump。
  5. `adb -s emulator-5554 install -r <当前版本 APK>`（**不卸载**）→ 启动 App → 首次打开应完成 `onUpgrade`。
  6. 断言：不崩；`user_version=15`；`word_tags` 表存在（空）；`card_folders` 1 行仍在、`folder_items` 不变；App 内能看到该空夹、可打开/改名/删除，无异常；`PRAGMA integrity_check=ok`；升级前快照文件 `files/backups/auto-*.json.gz` 新增 1 个 beforeMigration 文件（若旧库是 v1 才走 beforeMigration；v≥2 直接升级不写该文件，以实际为准）；迁移链里 `sense_recall_events.source` 已补（v13 及以下起点时）。
- **路径 A2（备选：构造旧库注入）**：在宿主机用 `node:sqlite` 按 `MigrationV2..CREATE_V14` 常量（可抄自源码或建一个 QA 脚本读取）建 v14 库：含 `card_folders` 1 空行 + 1 bank + 若干 lexicon/bank_words/progress/review_log 种子 → `force-stop` → `su 0 cp ciyi.db` 覆盖（先 `rm -f ciyi.db-wal ciyi.db-shm`）→ `su 0 chown <app uid:app uid>`（`stat -c %u:%g` 取原文件属主）→ `su 0 restorecon -R /data/data/com.ciyi.app/databases`（若设备有 restorecon；否则 `chcon` 对照原 context `ls -Z`）→ 启动 App 触发 14→15 升级 → 同 A1 第 6 步断言。

**B. 算法切换并发/中断**
1. 前置：库内有若干带进度的词（进度非空才走 `switchAlgorithm` 的重算分支，`WordRepository.kt:945-972` 对每条 `progress` append 一条 `SWITCH` 事件）。
2. B1 正常切换 + 快速连点：设置页算法切换（SM-2↔FSRS）快速连点多次（uiautomator 取节点后 100–200ms 间隔 tap 3–5 次）；断言：不崩/无 ANR；结束后界面显示算法 == `learning_meta.algorithm` == 重启后依旧；`learning_events WHERE kind='SWITCH'` 条数 = 切换成功次数 × progress 行数；`progress.reps/lapses` 未被清零（切换不重置进度）。
3. B2 切换中强杀（与 NR-04 组合）：点击切换后立即 `kill -9`/`am force-stop`（延迟 0/100/300ms 各 2 轮）；重启后断言：`learning_meta.algorithm`、active 列（`due_at` 由目标算法列重算）与 `SWITCH` 事件三者一致（要么整步提交要么整步回滚：`switchAlgorithm` 单事务）；无半写。
4. B3 切换与评分并发：极速交替 tap「切换」与「评分」按钮若干轮，验 `markMutex` 串行下无异常、无 ANR、收尾数据一致。

**附加 NR-07-EXT（DF-02 设备侧可达性实证；建议纳入，待 PM 勾选）**：
- 目的：验证盲点分析 DF-02——`restore/reset/delete` 不清 `learning_meta.last_batch_undo`，旧批量撤销快照是否可能在数据重建后被 UI 触发并作用到重建后的词上。
- 步骤：① 在 App 做一次批量操作（如集合页多选给 2 个词加标签）→ 记录 `learning_meta` 中 `last_batch_undo` 存在、界面撤销提示条出现（uiautomator dump 文本）；② 不点撤销，直接「设置 → 从备份恢复」选一份 **REPLACE** 恢复（不同数据/或同一份重放）并成功；③ 查 `SELECT key,length(value) FROM learning_meta WHERE key='last_batch_undo'` 是否仍存在；若提示条仍在，点「撤销」观察发生什么（成功/报错/误改数据）；用快照对比 word_tags/progress 是否被改到了不相干的词；④ 记录实际现象并回填：若证实风险成立 → 填缺陷单交 Dev（附 db 前后 dump 与截图）；若证明 UI 不可达或后果无害 → 同样记录证据并更新盲点分析 K-03/DF-02 为「已实证非缺陷/低危」。无论结果如何，本项都不修改产品代码；测试后还原快照。

**判定**：A 的升级链断言全过 + B 的三种切换场景无崩/无半写/读数一致 = 通过；「空夹丢失/升级崩/切换后读数不一致」= 不通过。A1 若拿不到可用旧 APK 且 A2 构造库被启动拒绝（校验失败），标 `not-run（依赖缺口）` 并说明。

**回滚**：还原基线快照（A/B 都会改数据/安装包）；若安装过旧 APK，按 PM 要求恢复当前版本 APK 并核对 `dumpsys package` 版本与设备上 `base.apk` sha256；清 `/data/local/tmp`、`/sdcard/Download/qa_*`。

---

### 3.5 NR-05 SharedPreferences 磁盘写入失败注入

**对应**：NR-05（gate notRunReasons[4]；管理员表 N6）。**JVM 已覆盖**：`LocalSettingsSnapshotTest`、`PendingSettingsStoreTest`(9) 等编解码/待写层。**设备端未验**：真实磁盘写失败时 App 行为。

**注入机制（待现场确认效果）**：Settings 写入是「在 `shared_prefs/` 目录里写临时文件再 rename」；因此让**目录**不可写比改 xml 文件权限更可能生效——`su 0 chmod 500 /data/data/com.ciyi.app/shared_prefs`（owner=app uid 去写位；`su 0` 为 root 不受影响，只有 app 进程受影响）。备选：`chmod 400 shared_prefs/ciyi_prefs.xml`（可能不生效，因为写新文件+rename 不走原文件写权限）。

**步骤**：
1. 基线快照、`prefs-before.xml` 及其 sha256、`ls -lZ shared_prefs`。
2. `su 0 chmod 500 /data/data/com.ciyi.app/shared_prefs`（记 `ls -ld` 前后）。
3. 触发：App 设置页切换一个「普通设置」（如字号/主题/每日新词数/提醒开关之一；**避开**恢复后的设置 ack 路径，那条留到 NR-06 正向恢复失败链另测）。操作 2–3 个不同键。
4. 观察并记录：App 是否崩溃（期望不崩）；界面是否提示失败（普通设置走 `prefs.edit().apply()` 无失败回执——预期是「界面可能先显示新值，磁盘未写」）；`logcat` 是否有 `SharedPreferences`/`ciyi_prefs` 相关告警；`ls -l` 看有无残留 `.xml.tmp` 或损坏半写；`cat prefs` 是否仍为旧内容且 XML 完整（可被解析，不出现截断）。
5. `su 0 chmod 700 /data/data/com.ciyi.app/shared_prefs` 恢复可写；再切一次设置 → 期望文件更新成功；`am force-stop` 后重启 App 验证「失败期间改的设置回到旧值、恢复后可写的新设置保留」。
6. **判定**：不崩溃、无半写/损坏 XML、重启后设置回退到旧值且数据无其他损伤 = 通过（按平台语义，`apply()` 失败静默属预期，不算缺陷；若发现 `commit()` 路径（如 `Reminder.scheduleAt`、`clearRestoredSessionPrefs`）在失败时出现状态不一致或崩溃，则记不通过并附现场）。**若注入后 SharedPreferences 仍写入成功（chmod 未拦住，如写入走其他机制）→ 如实记「注入无效」，标 `not-run（注入无效）`**，可在记录中建议改期用其他手段（如满盘/只读重挂 `/data`——破坏性更大，不在本 runbook 默认范围）。

**回滚**：`chmod 700 shared_prefs`；还原基线快照；核对 `prefs-after.xml` sha256 == before。

---

### 3.6 NR-03 Doze 路径（本地提醒在 Doze 下的到点 / 投递 / 补投）— 口径草案 v1

> **状态：已确认（PM）——项目管理员 seq=358（cmsg_01ma8psa7qmt4mkyg0nv581sv6，2026-12-20）确认口径通过，可按此上机执行。** 草案 v1（2026-12-20，QA 拟）由 PM 逐条核对代码引用并确认：S1 真实时钟方案、检查点 20:30:30 / 20:34、退出后轮询 ≤2 min、S2 边界、裁决口径、NR-03 由 PM 评审后回填均同意；确认件未改动口径正文。**执行结果（2026-12-20，1.28.5(82) @ 0a1fffd）：已执行——S1b 通过 · S2 通过（注入路径有效）；首轮 S1a 因模拟器 Watchdog 杀 system_server 中止（环境侧，非 ciyi 缺陷），按 PM seq=367 裁定重试一次（S1b）成功；结果见 `qa/evidence/sim-20261220/NR-03/result.md`，跟踪表 NR-03 已由 PM 回填为 verified（仅模拟器 force-idle 路径）。**
> **对应**：not-run 跟踪表 NR-03（本地提醒 Doze/省电下到点投递；门禁 `notRunReasons[2]`）。**范围**：仅模拟器 `emulator-5554` 的 Doze 路径观测；**真机听感/振感、真机 Doze/厂商省电策略仍 not-run（D6）**。**NR-03 在跟踪表是否转 verified / 部分 verified 由项目管理员裁定，QA 不自改。**

**代码事实（判定期望值依据，1.28.5(82) @ `0a1fffd`）**：
- `Reminder.scheduleAt`（`Reminder.kt:102-113`）：`commit()` 写 `reminder_scheduled_at` 后 `alarm.setWindow(RTC_WAKEUP, triggerAt, 10min, alarmIntent)`，窗口 `INEXACT_WINDOW_MILLIS = 10 min`（`Reminder.kt:45`）——**非精确窗口闹钟**，未用 `setExactAndAllowWhileIdle`；按 AOSP Doze 语义预期在 IDLE 下被**推迟**（维护窗口或退出 Doze 后派发），实测为准。
- 到点回调 `ReminderReceiver(ACTION_ALARM)` → `Reminder.handleAlarm`（`Reminder.kt:126-139`）→ `consumeScheduled` → `deliverScheduled`：`ReminderSchedule.deliverableOccurrences`（`ReminderPlan.kt:191-211`）要求 `occurrence.at ≤ now && now − occurrence.at ≤ DELIVERY_WINDOW_MILLIS（2h）`（`ReminderPlan.kt:94,144-149`）→ 窗口内**补投**（`post`：`reminder_delivery_history` 追加 `{kind,occurrenceAt,deliveredAt,snoozed:false}` 并 `notify`）→ `finally ensure` 重排下一次（`reminder_scheduled_at` 更新）；**超 2h 窗口不投递、只重排**。
- `BootReceiver`（`TIME_SET`/`TIMEZONE_CHANGED`/`BOOT_COMPLETED`，`Reminder.kt:413-427`）的 `ensure` 遇 `scheduledAt` 在 2h 窗口内会**立即补投**（NR-08 B 已实证，O-5）——故本项**不用时间注入制造到点**，改用「真实时钟走过触发点」，避免 `TIME_SET` 广播干扰 Doze 延迟观测（S2 例外）。

**前置**：`tools/sop.sh preflight` → `sop.sh snapshot NR-03`（新工作目录 `sim-20261220/NR-03/`）；`settings put global auto_time 0; auto_time_zone 0`，TZ GMT；记录 `POST_NOTIFICATIONS` 是否 granted（未授予 → 记 not-run 并中止）、通知渠道与 `dumpsys package` 版本。**夹具**（沿用 NR-RV-82 做法）：`cmd alarm set-time <当日 20:24:00 GMT>`（例 2026-12-21 20:24:00 GMT = `1797884640000`）→ App 设置开启「每日目标提醒」（DAILY_GOAL enabled 20:30，免打扰 22:00–08:00 不抑制；新的一天未学 → `goalPending=true`）→ 期望 `reminder_scheduled_at=1797885000000`（20:30:00 GMT，次日 20:30 = `1797971400000`），`dumpsys alarm` 含 `RTC_WAKEUP … origWhen=1797885000000 window +10m tag=*walarm*:com.ciyi.app.action.REMINDER_ALARM`。随后回 launcher（`input keyevent 3`）。

**场景 S1（核心）：Doze 内到点（预期 defer）→ 退出 Doze 后补投**
1. 夹具就绪后读 prefs/alarm 存证（`s1-fixture-*`）。`input keyevent 223`（SLEEP）→ `dumpsys power | grep mWakefulness` 期望 `Asleep`；`dumpsys battery unplug`；`cmd deviceidle force-idle`（不支持则回退 `dumpsys deviceidle force-idle`，记录实际命令）→ `dumpsys deviceidle get deep` 期望 `IDLE`；存 `dumpsys deviceidle` 全文（`mState=IDLE`/`mForceIdle=true`）与 `dumpsys alarm` 全文（ciyi 闹钟 pending）。
2. **Doze 内到点检查**（真实时钟，约 T0+6.5 min 与 T0+10 min，即 20:30:30 与 20:34 前后）：各存 `date`/`date +%s`、`dumpsys deviceidle get deep`、`dumpsys alarm` 全文、`dumpsys notification --noredact`（grep `com.ciyi.app`）、`prefs.xml`（`reminder_scheduled_at` 仍 = 20:30:00？`reminder_delivery_history` 无新增？）、`dumpsys power`。
   - 期望：闹钟仍 pending、无通知、无 delivery_history 新条 → 「Doze 下到点被 defer」。若实测 Doze 内即投递，照实记「未 defer，即投递」，按「到点投递成功（未丢失）」口径记。
3. **退出 Doze**：`cmd deviceidle unforce`（回退 `dumpsys deviceidle unforce`）+ `dumpsys battery reset`；`dumpsys deviceidle get deep` 期望 ACTIVE；记退出时刻（epoch ms）。
4. **补投检查**（退出后 5s/15s/30s/60s 轮询，上限 2 min）：logcat `Reminder`/`ciyi` 行；`dumpsys notification --noredact` 期望 `pkg=com.ciyi.app` 通知（标题「今日目标还未完成」/正文「完成后今日打卡，进度可在统计页查看」/渠道 `ciyi_reminder.*`）+ 通知栏截图（`cmd statusbar expand-notifications` + `screencap`）；prefs 期望 `reminder_delivery_history` 恰新增 1 条 `{"kind":"DAILY_GOAL","occurrenceAt":1797885000000,"deliveredAt":<退出后时刻>,"snoozed":false}`、`reminder_scheduled_at=1797971400000`；`dumpsys alarm` 新 `origWhen=1797971400000`；记录 `deliveredAt − occurrenceAt`（应 ≤2h）与「退出→投递」延迟秒数。
5. 断言：FATAL 0（`logcat -d`）；DB 计数不变（`progress/review_log/learning_events/undo_stack/study_resume/learning_meta`，`ReminderSnapshotReader` 只读）。

**场景 S2（窗口边界）：Doze 延迟 > 2h → 不补投、仅重排（时间注入）**
- S1 后重做夹具（`reminder_scheduled_at`=T 20:30）→ 进 Doze → 到点后仍在 Doze 内执行 `cmd alarm set-time <T+2h05m>` → 读 prefs/alarm（`reminder-mirror-v82.cjs` 核对期望重排）→ `unforce` 退出 → 等 60s。
- 期望：无投递（`reminder_delivery_history` 不新增、无通知）；`reminder_scheduled_at` = 注入时刻后的下一个 20:30（次日 20:30）；FATAL 0。若 TIME_SET 在 Doze 下不投递广播导致注入路径受限 → 照实记读数并标该子场景 `not-run（注入路径受限）`，不强行判缺陷。
- 维护窗口内投递不定向构造（时机非确定性），标 `not-run`。

**判定**：S1 读数链完整且「到点→退出→补投 1 次→重排次日→FATAL 0→DB 不变」= 模拟器 Doze 路径通过（若 Doze 内即投递，按「未 defer、到点投递成功」记）；补投丢失/不投/重复投/重排错/崩 = 不通过（留证报 PM，不擅自扩大实验）。S2 按期望不补投 = 通过（仅注记）。**口径**：本项只产出「模拟器 emulator-5554 `force-idle` 观测」；真机听感/振感、厂商省电、自然 Doze 时序仍 not-run；NR-03 状态由 PM 裁定。

**回滚**：`dumpsys battery reset` → `settings put global auto_time 1; auto_time_zone 1; cmd alarm set-timezone GMT` → `adb reboot`（等 `sys.boot_completed`）→ 回读 `date/tz/auto_time` 正常 → `adb root` → `sop.sh restore NR-03`（7 文件逐字节一致）→ `sop.sh finalize NR-03 --rooted`。证据：`sim-20261220/NR-03/`；文本归档 `qa/evidence/sim-20261220/NR-03/` + `MANIFEST.sha256`。

**风险/限制**：`cmd deviceidle force-idle`/`unforce`/`dumpsys deviceidle` 命令形态以 Android 15（API 35）实测为准，两法皆无效 → 记 `not-run（注入无效）`；镜像对窗口闹钟在 force-idle 下的 defer 行为若与文档不一致，以实测读数为准；仅模拟器，不代表真机结论；单场景约 15 min（S1 含 ~7 min 真实等待）。

---

## 4. 结果记录模板（每项 `result.md`）

```markdown
# <NR-xx> 执行记录
- 执行人 / 日期时间（宿主机 + 设备）
- 设备：emulator-5554 / AVD ciyi_test / Android SDK 版本 / 分辨率
- APK：路径 / sha256（设备 base.apk sha256 对照） / versionCode / debuggable
- 源码基线 commit：（工作区是否干净）
- 取证通道：release+adb root / debug+run-as
- 基线快照：base.tar sha256 = ______；逐文件 sha256 清单 before/after 是否一致 = 是/否
- 注入前读数 / 注入动作 / 注入后读数（逐场景表格）
- 原始证据文件清单（cmd.log / logcat.txt / shot-*.png / dump-*.xml / db-after.sqlite / prefs-*.xml）
- 判定：通过 / 不通过 / 阻塞 / not-run（原因）｜置信与残余风险
- 偏离与意外（如实记录：坐标误点、注入未命中、SAF 摩擦、模拟器卡死等）
- 是否回填：qa/not-run-清单跟踪表.md（NR-xx 行） / qa/JVM覆盖盲点分析-20261220.md（若涉及 DF-01/DF-02）
```

---

## 5. 批准前待项目管理员确认的事项（勾选清单）

1. **是否批准执行**本 runbook 的 5 项 + 附加 NR-07-EXT；批准后才开始任何 adb 命令。
2. **APK 与取证通道**：方案 A（1.28.2(79) 正式 release APK + `adb root`/`su 0`，建议）还是方案 B（debug 构建 + `run-as`）；若 A，请确认正式件出件时间与哈希；若 B，谁负责构建并记录哈希。
3. **旧版 APK（NR-07 路径 A1）**：请 Dev 指认一个 DB 版本 ∈ [5,14] 的 `dist/` 历史包；若指认不出，同意路径 A2（构造 v14 库注入，QA 写脚本）。
4. **NR-07-EXT（DF-02 实证）** 是否纳入本次；以及盲点分析 DF-01/DF-02 是否转 Dev 复核/缺陷单（见 `qa/JVM覆盖盲点分析-20261220.md` §7）。
5. **可选扩展**（默认不做）：NR-03 Doze 路径（`dumpsys deviceidle force-idle` + 提醒窗口；受系统策略影响大）、NT-12 SAF 截图、NT-11 `pm revoke RECORD_AUDIO` 权限拒绝降级、H-05 quiz 屏截图——如需纳入请在批准中勾选。
6. **证据归档**：默认存 `A:\projects\ciyi_qa_work\sim-<date>\`（仓库外）；跑完后由 PM 决定哪些文本/截图/hash 复制进 `qa/evidence/` 并随文档提交（QA 不自行 commit）。
7. **模拟器状态**：执行会改变 `ciyi_test` 上的数据库/已装 APK（结束后按快照还原）；若该 AVD 当前有其他人在用/有需保留的现场，请先告知。

---

## 6. 未执行声明与残余风险

- 本文件为**方案稿**：编写过程中未执行任何 adb / 模拟器 / 真机命令，所有命令均为待批准后现场验证的草案（toybox `date`/`tar`/`chmod`/`setprop` 的语法与权限行为以执行时实测为准；凡命令无效即记「注入无效/阻塞」，不代替结果）。
- 方案基于静态读码的事实：`saveStudy` 单事务（`WordRepository.kt:877-892`）、`switchAlgorithm` 单事务（945-972）、WAL 旁文件规则（2346-2349）、`Reminder.ensure`/`BootReceiver` 重排（`Reminder.kt:58-114,412-426`）、`BackupCodec` 解析与错误文案（`BackupCodec.kt`）、`AutoBackup` 快照目录与命名（`AutoBackup.kt:16,81-98`）、prefs 文件名与键（§1 表）。
- 这些设备端证据只能证明「模拟器上可自动化的部分」；真机听感/TTS/录音/读屏/帧率等仍属 not-run（见 `qa/not-run-清单跟踪表.md`），不因本 runbook 执行而改变真机结论。
