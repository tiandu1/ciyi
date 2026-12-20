# 1.28.6(83) 复验记录（NR-RV-83）

> 任务来源：项目管理员 seq=384（Q5：①换装 ②30 秒冒烟 ③O-1 ④O-2 ⑤O-3 ⑥NR-06 回归 ⑦NR-05 commit 探针 ⑧收尾，共 8 项）。
> 环境：模拟器 AVD `ciyi_test`（`emulator-5554`，Android 15/API 35，1080×2340@440dpi，TZ `GMT`）；仅绑 emulator-5554，未碰真机。
> APK：`dist/ciyi-1.28.6-83-release-8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e.apk`（10,865,094 B）；设备端 `base.apk` sha256=`8eade6d9…cd2e`（`preflight.txt` match=YES）。
> 时间：2026-12-20 13:18:55–13:57:35（host +0800）；工作目录 `A:\projects\ciyi_qa_work\sim-20261220\NR-RV-83\`。

## 结论

**通过（8/8 项）**——均为「1.28.6(83) 复验」本地模拟器结论（非真机结论）：

| # | 复验项 | 目标 | 判定 |
|---|--------|------|------|
| ① | 换装 1.28.6(83) + preflight + snapshot | install -r 保留数据；base.apk sha 匹配；快照 7 文件哈希与 1.28.5(82) 基线一致 | **通过** |
| ② | 30 秒冒烟（冷启动→feed→学习统计→抽屉→设置→备份卡） | 换装后基本可用性 | **通过** |
| ③ | O-1 Reminder.scheduleAt 尊重 commit() 返回值 | chmod 500 写失败 → logcat 新增 Log.w 且不 setWindow / 无异常；chmod 700 恢复；重启无残留 | **通过** |
| ④ | O-2 good-v13 正向恢复（合并导入） | 成功提示「已恢复：新增 0 词 · 0 条进度」在「备份与换机」卡内可见且 t+3s/t+5s 持久；取消后清除 | **通过** |
| ⑤ | O-3 选入新文件即清上一条提示 | 连续选坏样本：t1 无旧文案；解析完成显示新原因；t+3s/t+5s 持久 | **通过** |
| ⑥ | NR-06 回归（坏样本拒绝 + 正向预览/取消） | 卡内红字持久、不崩 | **通过**（本轮抽 truncated / changed-payload / huge + good-v13 预览/取消；其余 5 类未抽，见 §7） |
| ⑦ | NR-05 commit 探针 | chmod 500 → 改设置 → logcat Couldn't rename/降级 → chmod 700 恢复；Reminder.ensure 自愈观察 | **通过**（与 ③ 同一组实验，共用 `o1/` 证据） |
| ⑧ | 收尾 | restore 7/7 逐字节一致；good-v13 复核 sha 后删；Download 无 qa 残留；finalize --rooted；终态回读 | **通过** |

---

## 0. 换装与基线

| 项 | 结果 | 证据 |
|----|------|------|
| 换装前读数 | `versionCode=82 / versionName=1.28.5`。本轮开工前最近一次设备回读：DF-02 preflight 12:33:45 +0800（`versionCode=82 / versionName=1.28.5`，base.apk sha256=`36d1b363…12cf`）；NR-RV-82 收尾 08:23 +0800 同为 82/1.28.5。**说明**：`install -r` 一瞬之前未再单独执行一次 `dumpsys package`（如实披露） | `DF-02/preflight.txt`、`NR-RV-82/result.md` §5 |
| 安装 | `adb -s emulator-5554 install -r …8eade6d9….apk` → `Performing Streamed Install` / `Success`（13:18:55） | `install.log` |
| 换装后 preflight（13:18:58） | `versionCode=83 / versionName=1.28.6 / minSdk=26 / targetSdk=37`；`firstInstallTime=2026-11-14 06:04:56`（与 DF-02 preflight 相同 → 未卸载、数据保留）；`base.apk` `device_sha256=8eade6d95c2de6483a218986bc854fcd7b42e97cf92bc9dda982347407e2cd2e` = expected `match=YES`；`adb root 生效（adb shell uid=0）` | `preflight.txt` |
| 快照（13:19:12） | `base.tar` sha256=`ba493583…7f30`（7,778,816 B，合法 tar）；`HAS_BACKUPS_DIR=yes`；7 文件哈希：`databases/ciyi.db e28fc366…`、`ciyi.db-shm d81f1604…`、`ciyi.db-wal c92beb14…`、`files/backups/auto-2026120{2,3}-*.json.gz ×3`（`5f42df8f…`/`14ee40e9…`/`543a9ed7…`）、`shared_prefs/ciyi_prefs.xml c18f2de0…`（4903 B） | `base-files.sha256`、`base.tar.sha256`、`base.meta`、`base.ls.txt`、`cmd.log` |
| 与 1.28.5(82) 基线一致性 | `diff NR-RV-82/base-files.sha256 NR-RV-83/base-files.sha256` 为空（逐行相同；亦与 `NR-RV-82/after-restore.sha256` 相同）→ 换装后数据未变 | 见上 |
| 指纹（13:22:45） | DB sha `e28fc366…`、prefs sha `c18f2de0…`（4903 B）、counts 基线：`banks=4 lexicon=7826 bank_words=19158 progress=0 review_log=0 learning_events=1 word_tags=0 card_folders=1 folder_items=0 spell_log=0 undo_stack=0 study_resume=4 learning_meta=0` | `fp-preinstall.txt` |

---

## 1. 30 秒冒烟（1.28.6(83)）— 通过

`smoke/smoke.log`（13:22:48 起，总耗时 140,250 ms）：

| 步骤 | 观测 | 判定 |
|------|------|------|
| 版本 | `versionCode=83 / versionName=1.28.6` | — |
| STEP1 冷启动 → feed | `feed ready=1 elapsed=16636ms pid=19354`；顶栏 打开词库与设置/刷卡/拼写/搜索词条/学习统计/导入词本 可见（`smoke-01-feed-nodes.txt`） | 通过 |
| STEP2 学习统计 | 「学习统计」「今日目标 10 个不同单词」「还差 10 个 · 今天已学 0 个」「有效学习时长」；返回 `back-to-feed=1` | 通过 |
| STEP3 抽屉 | 「词忆 / ciyi / 离线 · 间隔重复 · 上下滑动」+「设置 / 搜索设置项 · 分组折叠 · 恢复默认」；词库分组已展开（四级 3846 / 六级 5434 / 考研 4800 / 雅思 5078 词）（`smoke-03-drawer-nodes.txt`、`smoke-03-drawer.png`） | 通过 |
| STEP4 设置 | 「设置 / 搜索设置项 · 改动自动保存」「设置预设」（`smoke-04-settings-nodes.txt`） | 通过 |
| STEP4b 备份卡 | 滚动 8 次后「备份与换机分组，已收起」可见 → 点击展开为「备份与换机分组，已展开」（卡内「备份范围 / 完整 JSON」可见；恢复/导出按钮位于首屏之下，与 1.28.5(82) 同）；页脚「版本 1.28.6」 | 通过 |
| STEP5 返回 | 返回箭头 xy=[83 143] → `back-to-feed=1` | 通过 |
| 稳定性 | `fatal_hits=0 anr_hits=0`；pid 19354 全程未变 | 通过 |
| 数据副作用 | DB 内容对比 22 表仅 1 处变化：`study_resume` `$.cards[1].durationMs 2569467 → 2584911`（另 3 行及 json 长度 9131 不变）；prefs sha `c18f2de0…` 不变（`content-diff.txt`、`study-resume-diff.txt`、`fp-after-smoke.txt`） | 预期内（feed 计时） |

---

## 2. O-2 good-v13 正向恢复 + 成功提示持久可见 — 通过

`o2/o2.log`、`o2/o2c.log`；样本 `qa-good-v13.json`（sha `c7bcff08…1fc3`）；方式：合并导入（PM：合并或替换均可）。

**前置（13:27:26）**：`fp-before-o2` counts 与基线相同（`study_resume=4 learning_meta=0`）；prefs sha `c18f2de0…`（= 基线）。

| 步骤 | 观测 | 判定 |
|------|------|------|
| A 预览对话框（`o2-01-dialog`） | 「从备份恢复」/「qa-good-v13.json」/「4 个词库 · 7826 个单词」/「0 条学习进度 · 0 条复习记录」/「导出时间 2026-12-19 20:54」/「操作前会保存自动快照。」/「本机有 3 个未完成会话（刷卡 170 张 · 未提交计时 45 分）。恢复后这些进度会放弃，从队首重新开始。」/「0 条个人内容 · 0 个合并冲突」；按钮「替换全部」[519,1605][661,1660]、「合并导入」[727,1605][881,1660] | 通过 |
| B 合并导入 #1（tap 合并导入 804,1633） | 轮询至对话框消失：`closed after 52135ms (polls=12)`（每次轮询含 1 次 uiautomator dump → 上界）；t1 / t+3s / t+5s 三次 dump 均命中「已恢复：新增 0 词 · 0 条进度」（bounds [99,2202][516,2208]）；pid 19354；fp：`study_resume 4→1`、`learning_meta 0→1`，其余计数不变；prefs sha `56c2bc06…` | 通过 |
| C 预览 → 取消（`o2c.log`，修正工具后重跑） | 重开 picker 选 good-v13 → 预览对话框（`o2-05-dialog2`）→ 点取消 → 回设置：`dialog=0 success_hit=0 err_hit=0 从备份恢复=1`（`o2-06-after-cancel`）→ 成功文案已清除 | 通过 |
| D 合并导入 #2 | `closed after 46867ms (polls=11)`；t1（`o2-08-success2`，13:38:00）与 t+5s（`o2-09-success2-t+5s`，13:38:13）命中「已恢复：新增 0 词 · 0 条进度」；fp 计数同 merge1；prefs sha `d3d41a10…`（5171 B）；pid 19354；`fatal_hits=0` | 通过 |

- **N=0 / M=0 语义**：good-v13 为 4 词库 / 7826 词 / 0 进度，本机基线同为 4 词库 / 7826 词 / 0 进度 → 合并后「新增 0 词 · 0 条进度」正确。
- **prefs 变化（相对基线，`prefs-after-merge2.xml` vs base）**：仅 +4 键（4903→5171 B）：`adaptive_suggestions_enabled=true`、`show_senses=true`、`recall_direction=FORWARD`、`pending_imported_settings_applied_v1=bbfedcae-002d-4fab-a0c2-6186b9ccc4d7`；其余键（含 `reminders`、`algo_mode=SM2`）与基线一致。
- **可见性/时序说明**：首屏滚动位置下成功文案位于卡片文本底部，bounds [99,2202][516,2208] 被系统导航栏裁掉最后 6 px；下滑一次后完整可见（[99,1923][516,1989]，见 §3 P0）。t+3s/t+5s 为抽样时刻：首样 13:30:18.3 → t+3s 13:30:26.8（+8.5 s）、t+5s 13:30:34.6（+16.3 s），实际持久 ≥ 抽样间隔。
- **偏离（非产品缺陷）**：首次运行步骤 C 中止——QA 工具 `pick_in_saf` 点中标题 bounds [204,2194][496,2247]（位于导航栏 [0,2208][1080,2340] 之下），tap (350,2220) 命中系统导航返回 → DocumentsUI 关闭、未选择文件（logcat `WindowManager … m=CLOSE … PickActivity` 05:31:05.854；`o2-fail-dialog2.*` 保留，显示成功文案仍在）。修正工具（可见窗口限定 y∈[250,2100]）后重跑 C/D 成功。

---

## 3. O-3 选入新文件即清上一条提示 — 通过

`o3/o3.log`、`nr06/nr06.log`（huge 样本）。前置（13:39:00）：`fp-before-o3`（`study_resume=1 learning_meta=1`）、prefs `d3d41a10…`。

**P0：成功文案完整可见 + 持续**（`o3-00` / `o3-01`）

- 下滑 1 次（540,1750→540,1400）后「已恢复：新增 0 词 · 0 条进度」bounds [99,1923][516,1989] 完整可见；t+3s 复查仍在同位置（截图 `o3-00-success-visible.png` / `o3-01-success-visible-t+3s.png`）。

**坏样本场景（每个：选入 → 轮询检测 picker 已关 → t1 → t+3s → t+5s，检查旧文案残留 / 新原因出现）**

| 样本（期望新文案） | 选取与 picker 关闭 | t1 | 新原因首次出现 | t+3s | t+5s | 旧文案残留 | 判定 |
|------|------|------|------|------|------|------|------|
| `qa-bad-truncated.json`（「备份文件不是合法 JSON」） | title [689,1968][981,2021] tap=(835,1994)；picker closed +1288 ms | TAP+6775 ms：旧「已恢复：」残留=**NO**；新红字 **YES** [99,1923][456,1989] | t1（+6775 ms） | +12812 ms：YES | +18263 ms：YES | t+3s/t+5s 均 NO | **通过** |
| `qa-bad-changed-payload.json`（「sha256 校验不通过，文件可能已损坏或被修改」） | title [204,1726][496,1779] tap=(350,1752)；picker closed +1082 ms | TAP+6222 ms：旧「备份文件不是合法 JSON」残留=**NO**、旧「已恢复：」残留=NO；状态槽**为空**（无文案）；新原因尚未出现 | poll1 @ +11300 ms：新红字 **YES** [99,1923][778,1989] | +21273 ms：YES | +26549 ms：YES | t+3s/t+5s 均 NO | **通过** |
| `qa-bad-huge.json`（「备份内容超过 128 MB，已拒绝读取」） | title [204,2006][496,2059] tap=(350,2032)；picker closed +1152 ms | TAP+6425 ms：旧 truncated 文案残留=NO、旧 changed-payload 文案残留=NO；新红字 **YES** [99,1923][618,1989] | t1（+6425 ms） | +12673 ms：YES | +18036 ms：YES | 均 NO | **通过** |

- 结论：1.28.6 的 `pickRestore` 起始清空上一条 `restoreError/restoreSuccess` 已生效——changed-payload 场景 t1 时槽位为空（旧红字与旧成功文案都消失），解析完成后才出现新原因；三个样本 t+3s/t+5s 均稳定显示新原因、无旧文案残留。
- 每场景 pid 19354 未变；fp 计数不变（`study_resume=1 learning_meta=1`）；prefs `d3d41a10…` 不变；`fatal_hits=0 anr_hits=0`。
- 截图目视：成功文案为 accent 绿调字、错误文案为红字（`o3/*.png`、`nr06/huge-t1.png`）。

---

## 4. O-1 Reminder.scheduleAt 尊重 commit() 返回值 — 通过

`o1/o1.log`（13:48:14–13:56:30）；同一组实验同时覆盖 ⑦ NR-05 commit 探针。前置：O-2/O-3 之后的 prefs `prefs-s0.xml`（sha `d3d41a10…`，5171 B）；基线无排队闹钟（`Pending alarms per uid: [1000:17, 1002:1, u0a79:1]`，`REMINDER_ALARM_tag=0`）。「每日目标提醒」默认 false、20:30（minute 1230）在免打扰 22:00–08:00 之外 → 开启后应排 `origWhen=1797798600000`（2026-12-20 20:30:00 GMT）。

| 步骤 | 操作 | 观测 | 判定 |
|------|------|------|------|
| 恢复 + P0（pid 24630） | 修回 `chmod 700` → 重启应用 → 设置→本地提醒→「每日目标提醒」 | `ls-ldZ`：`drwx------ 2 u0_a149 u0_a149 u:object_r:app_data_file:s0`；行 `checked=false`；prefs `d3d41a10…`（=S0）；alarm `REMINDER_ALARM_tag=0`、Pending per uid `[1000:17, 1002:1, u0a79:1]` | 基线 |
| **P1 注入 `chmod 500` → 点开关** | `ls-ldZ`：`dr-x------`；tap (540,1427) 13:50:13 | UI `checked=true`（仅内存态，pid 24630）；logcat：`12-20 05:50:13.306 E/SharedPreferencesImpl(24630): Couldn't rename file /data/user/0/com.ciyi.app/shared_prefs/ciyi_prefs.xml to backup file /data/user/0/com.ciyi.app/shared_prefs/ciyi_prefs.xml.bak`、`12-20 05:50:13.308 W/Reminder(24630): 提醒排程写入失败，跳过本次闹钟设置`（Reminder_w=1 rename_err=1 FATAL=0 ANR=0）；磁盘 prefs 字节不变 `d3d41a10…`=S0（目录仅 ciyi_prefs.xml，无 .bak/.tmp）；**alarm：`REMINDER_ALARM_tag=0`、Pending per uid 无 u0a149**（未 setWindow）；pid 24630 未变 | **通过**（O-1 新行为生效） |
| P2 阻塞态重启 | 仍 500，force-stop → 启动 → 设置→本地提醒 | 行 `checked=false`（[55,1447,1025,1623]，回到磁盘旧值）；logcat 无新增 Reminder/SharedPrefs 行（该文件仅含 P1 的 2 条 05:50:13.306/.308，pid 24630）；alarm tag=0、无 u0a149；prefs `d3d41a10…`=S0；`ls-ldZ` 仍 `dr-x------` | 通过（无残留 alarm / 无持久化不一致） |
| **P3 解锁 `chmod 700` → 点开关** | `ls-ldZ`：`drwx------`；tap (540,1318) 13:54:12 | UI `checked=true`（pid 25229）；logcat Reminder_w=0 rename_err=0 FATAL=0 ANR=0；prefs 落盘 `prefs-after-unlock-toggle.xml` sha `894006d2…`（5234 B）：`reminders` 中 `DAILY_GOAL enabled=true`、新增 `<long name="reminder_scheduled_at" value="1797798600000" />`；alarm：`RTC_WAKEUP #12: Alarm{e1c7094 type 0 origWhen 1797798600000 whenElapsed 59989000 com.ciyi.app}`、`tag=*walarm*:com.ciyi.app.action.REMINDER_ALARM`、`type=RTC_WAKEUP origWhen=2026-12-20 20:30:00.000 window=+10m0s0ms repeatInterval=0 count=0 flags=0x0`、`whenElapsed=+14h35m39s181ms maxWhenElapsed=+14h45m39s181ms`、`operation=PendingIntent{2e1373d: PendingIntentRecord{ee74b32 com.ciyi.app broadcastIntent}}`；Pending per uid `[1000:17, 1002:1, u0a79:1, u0a149:1]` | 通过 |
| P4 解锁态重启（观察 Reminder.ensure） | force-stop → 启动 → 设置→本地提醒 | 行 `checked=true`（[55,1259,1025,1435]）；logcat 0/0；prefs `894006d2…` 与 P3 逐字节相同；alarm `RTC_WAKEUP #12: Alarm{ab3c49f … origWhen 1797798600000 …}` + 同 tag/type（`window=+10m0s0ms`）；Pending per uid 含 `u0a149:1`（仍仅 1 个）；alarm history `u0a149 #1: Reason=pi_cancelled elapsed=-1m51s80ms rtc=2026-12-20 05:54:23.867`，`Snapshot: type=RTC_WAKEUP tag=*walarm*:com.ciyi.app.action.REMINDER_ALARM`（启动时 ensure 取消旧 PendingIntent 并以同一 `origWhen` 重排：不重复、不丢失） | 通过（ensure 自愈/幂等） |
| P5 关开关（还原 pre-state） | tap (540,1347) | 行 `checked=false`；logcat 0/0；Pending per uid `[1000:17, 1002:1, u0a79:1]`（无 u0a149）；history `u0a149 #1: Reason=alarm_cancelled elapsed=-9s238ms rtc=2026-12-20 05:56:17.348 Snapshot … REMINDER_ALARM`、`#2: Reason=pi_cancelled … rtc=05:54:23.867`；prefs `prefs-after-o1.xml` 与 S0 逐字节一致（`d3d41a10…`）；终 pid 26282 FATAL=0 ANR=0 | 通过 |

- **与旧版对照**：1.28.2(79) NR-05 commit 探针观察到「commit 失败仍 `alarm.setWindow` 排出 u0a149 闹钟」；1.28.6(83) 本轮 commit 失败时 **无 u0a149 alarm** 且 logcat 新增 `W/Reminder … 提醒排程写入失败，跳过本次闹钟设置` → O-1 修复确认。
- **Reminder.ensure 观察（⑦）**：阻塞态重启无任何触发、无新日志（磁盘旧值，DUE 22:00 在免打扰内 → 无候选 → 不排）；解锁态重启按磁盘计划 cancel+reschedule（alarm handle e1c7094→ab3c49f，origWhen 不变）；关闭后 `alarm_cancelled`，无残留。
- 偏离（QA 工具，非产品问题）：首次运行（`o1/raw-broken-run/`，13:44–13:47）因脚本内嵌引号被 shell 误解析，只完成 `chmod 500` + 点选（pid 19354，内存态 checked=true，磁盘未变 `d3d41a10…`），后续采样语句被吞；停手后 `chmod 700` + force-stop/重启恢复（checked=false），用修正版 `tools/rv83-o1run.sh` 重跑得到 `o1.log`。raw-broken-run logcat 里 pid 19354 在 05:47:03 已出现同两条告警（Couldn't rename + W/Reminder 跳过本次闹钟设置），与干净重跑一致（仅作旁证，不入库）。
- P2 logcat 含 P1 旧行（重启前未 `logcat -c`）；P1/P3/P5 点选前均 `logcat -c`。

---

## 5. NR-06 回归 — 通过（抽测）

- 坏样本：`qa-bad-truncated.json`（sha `4050be44…`）、`qa-bad-changed-payload.json`（`8f365154…`）、`qa-bad-huge.json`（`f896dbf5…`）由 `nr06/push-samples.log` 推送（设备 sha 与 host 一致）。结果见 §3 表：三个样本均出现正确拒绝文案（truncated「备份文件不是合法 JSON」、changed-payload「sha256 校验不通过，文件可能已损坏或被修改」、huge「备份内容超过 128 MB，已拒绝读取」），t+3s/t+5s 红字持续、不崩（pid 19354 未变、FATAL 0、ANR 0）、DB/prefs 无副作用。
- 正向预览/取消：见 §2（good-v13 预览对话框内容完整；取消后回设置页无残留提示；合并导入成功）。
- **未抽（not-run）**：`gzip65`（gzip >64 MB）、`future`、`no-schema`、`v1`、`missing-table` 五类本轮未点选（`qa-bad-future.json` 已推送但未选入，finalize 已删）；其中 DF-03/DF-04 涉及的样本在 NR-RV-82（1.28.5(82)）已全量通过。

---

## 6. 收尾与还原

| 步骤 | 结果 | 证据 |
|------|------|------|
| 收尾前（13:57:14） | `uid=0(root)`；pid 26282；`versionCode=83 / versionName=1.28.6`；Download 含 `qa-good-v13.json`、`qa-bad-{truncated,changed-payload,future,huge}.json`；`/sdcard/ui.xml` 存在（25448 B，05:56） | `wrapup/wrapup.log`、`wrapup/download-before.txt` |
| good 样本复核后删 | 设备端 `qa-good-v13.json` sha=`c7bcff08…1fc3` = expect `match=YES` → `rm -f` → `No such file or directory` | `wrapup/wrapup.log` |
| 删除 dump 残留 | `/sdcard/ui.xml`、`/sdcard/window_dump.xml` → `No such file or directory` | `wrapup/wrapup.log` |
| 还原基线 | `bash tools/sop.sh restore NR-RV-83`：`restorecon_ok`；**`restore verified: 7 files identical`**；`after-restore.sha256` == `base-files.sha256`（7 行逐行相同）；`restore-diff.txt` 0 字节；rc=0 | `cmd.log`、`after-restore.sha256`、`restore-diff.txt` |
| 还原后（rooted，13:57:24） | `shared_prefs drwxrwx--x 2 u0_a149 u0_a149 u:object_r:app_data_file:s0`；`ciyi_prefs.xml` 4903 B；`ciyi.db 5320704 / -shm 32768 / -wal 304912`；`backups` 3 文件（`-rw-------`） | `wrapup/post-restore-rooted.txt` |
| finalize --rooted（13:57:31） | force-stop + unroot + 清 `/data/local/tmp/qa_*` + 删 `/sdcard/Download/qa-bad-*.json` + `logcat -c` → `[ok] 收尾完成` | `cmd.log`、`wrapup/wrapup.log` |
| 终态回读（13:57:32） | `id: uid=2000(shell)`；pid 空；`versionCode=83 / versionName=1.28.6`；date `Sun Dec 20 05:57:32 GMT 2026`；tz `GMT`；auto_time 1；Download `qa-*` 0 个；`/data/local/tmp` 无 `qa_*`；`/sdcard/ui.xml` 不存在 | `wrapup/post-final.txt` |

**已删文件（本轮 QA 创建/推送）**

- `/sdcard/Download/qa-good-v13.json`（复核 sha 后手工 rm）
- `/sdcard/Download/qa-bad-truncated.json`、`qa-bad-changed-payload.json`、`qa-bad-future.json`、`qa-bad-huge.json`（`sop.sh finalize` 的 `rm -f /sdcard/Download/qa-bad-*.json`）
- `/sdcard/ui.xml`、`/sdcard/window_dump.xml`（uiautomator dump 产物，手工 rm）
- app 数据目录全部改动（prefs 4 个新增键 / reminders / reminder_scheduled_at、DB 变更等）由 `base.tar` 整体还原并逐字节校验 7/7；设备 logcat 缓冲已清空

**保留（未动）**

- `/sdcard/Download` 既有 27 项：`ciyi-backup-*.json ×12`（20261114-0525、20261115-1528、20261116-1104、20261116-1202、20261116-1352、20261116-1354、20261117-0439、20261117-0556、20261117-0702、20261117-0812、20261127-1900、20261219-2054）、`ciyi-fixture.apkg`、`ciyi-gz-test.json.gz`、`ciyi-my-words-20261114-0728.csv`、`ciyi-pack-fixture-20261114-1623.zip`、`ciyi115-restore-point.json.gz`、`ciyi115-tampered.json`、`ciyi_template.csv`、`fixture-pack.zip`、`sense78.json`、`test-import.csv`、`FastMinding/` 目录
- `/data/local/tmp` 既有 `ciyi-*`、`ciyi_prefs*.xml`、`fixture.db`、`fm-*.xml`、`quiz*`、`restore.db`、`v1.db`、`dalvik-cache/` 等（本轮无 `qa_*` 新增）
- 设备上 1.28.6(83) 安装态（数据为基线快照）

---

## 7. 观察项与残余风险

观察项（非缺陷）：
1. **成功/错误提示位于「备份与换机」卡内文本底部**：当前滚动位置 bounds [99,2202][516,2208] 被系统导航栏裁掉最后 6 px，需下滑一次才完整露出（[99,1923][516,1989]）。文案存在且持续（>1 分钟）。可选建议：提示出现时 `bringIntoView` 或底部加 padding。
2. **恢复/合并导入耗时**：tap 合并导入 → 首次轮询观测到对话框消失 52.1 s / 46.9 s（polls=12/11，含每次 dump ~4 s → 上界）；模拟器较慢，非性能结论。
3. **冷启动 16.6 s**（安装后首次冷启 + 模拟器 + 轮询开销；非性能结论）。
4. **合并导入后的数据/设置变化**：prefs +4 键（见 §2）；`study_resume 4→1`、`learning_meta 0→1`；二次合并幂等。
5. **阻塞态内存态 UI**：chmod 500 时点击开关，UI 暂显 `checked=true`（内存态），磁盘/闹钟不变；重启回退 false；解锁后重新点选才落盘。属注入场景暂态，未判缺陷。
6. **alarm window**：排程 `window=+10m0s0ms`（INEXACT_WINDOW），`origWhen=2026-12-20 20:30:00.000`，与 1.28.2/1.28.5 口径一致。
7. **P4 重启 ensure**：以 `pi_cancelled` 取消旧 PendingIntent 后用同一 `origWhen` 重排（handle 变化，`Pending per uid` 仍 `u0a149:1`），无重复 alarm。

残余风险 / not-run：
1. **NR-06 仅抽 3 个坏样本**（truncated / changed-payload / huge）；`gzip65` / `future` / `no-schema` / `v1` / `missing-table` 本轮未抽 → **not-run**（NR-RV-82 在 1.28.5(82) 已全量过）。
2. **未等 20:30 真实到点触发提醒通知**：仅验证排程写入/取消（dumpsys alarm）；到点投递链路上轮 NR-08 B 已测；真机 Doze/省电下到点表现不在范围（真机 D6 暂缓）。
3. **t+3s / t+5s 为 uiautomator dump 抽样时刻**：因 dump 单次 ~1.5–6 s，实际偏移为 TAP+12–27 s（O-2 相对首样 +8.5 s / +16.3 s），均 ≥ 标称；无法精确在 +3.0 s/+5.0 s 采样。
4. **仅 emulator-5554**；1.28.6(83) JVM 全量（开发门禁口径）本轮 QA 未重跑（不在 8 项范围）。
5. **换装前一瞬未单独回读 versionCode**（以 DF-02 preflight 12:33:45 与 NR-RV-82 收尾的 82/1.28.5 为准；firstInstallTime 未变 + 7 文件哈希与 82 基线逐行一致作为数据保留证据）。
6. **真机验收 7 项**仍暂缓（D6）。

---

## 8. 证据索引（`A:\projects\ciyi_qa_work\sim-20261220\NR-RV-83\`）

- 换装/基线：`install.log`、`preflight.txt`、`base.tar`（7.78 MB，仓库外）、`base.tar.sha256`、`base.ls.txt`、`base.meta`、`base-files.sha256`、`fp-preinstall.txt`、`cmd.log`
- 冒烟 `smoke/`：`smoke.log`、`smoke-01..06*.png`、`smoke-01..06*-nodes.txt`、`smoke-logcat.txt`、`content-diff.txt`、`study-resume-diff.txt`、`fp-after-smoke.txt`、`content-*.json`、`base-extract/`、`db-smoke/`
- O-2 `o2/`：`o2.log`、`o2c.log`、`o2-00..09-*.png`、`o2-00..09-*.nodes.txt`、`o2-fail-dialog2.*`、`fp-{before-o2,after-merge,after-merge2}.txt`、`prefs-after-merge2.xml`、`logcat-o2c.txt`
- O-3 `o3/`：`o3.log`、`o3-00-success-visible*`、`o3-01-success-visible-t+3s*`、`truncated-t{1,+3s,+5s}.*`、`changed-payload-{t1,hit,t+3s,t+5s}.*`、`fp-{before-o3,after-o3}.txt`、`*.nodes.txt`、`logcat-o3.txt`
- NR-06 `nr06/`：`push-samples.log`、`nr06.log`、`huge-t{1,+3s,+5s}.*`、`fp-{before,after}-nr06.txt`、`logcat-nr06.txt`
- O-1 `o1/`：`o1a.log`、`o1a-ui-local-reminders.*`、`o1.log`、`o1-00..05-*.png|.txt|.nodes.txt`、`prefs-s0.xml`、`prefs-during-blocked.xml`、`prefs-p2-restart-blocked.xml`、`prefs-after-unlock-toggle.xml`、`prefs-p4-restart-unlocked.xml`、`prefs-after-o1.xml`、`ls-ld-*.txt`、`ls-shared_prefs-blocked.txt`、`alarm-{before,p1-blocked,p2-restart-blocked,p3-after-unlock-toggle,p4-restart-unlocked,p5-toggle-off}.txt`、`logcat-{p1-blocked-toggle,p2-blocked-restart,p3-unlocked-toggle,p4-unlocked-restart,p5-toggle-off,final}.txt`；`raw-broken-run/`（作废首跑，仅留工作目录）
- 收尾 `wrapup/`：`wrapup.log`、`download-before.txt`、`post-restore-rooted.txt`、`post-final.txt`；上级 `after-restore.sha256`、`restore-diff.txt`
- 截图 38 张 png、原始 XML dump 38 份、完整 logcat 10 份（另 raw-broken-run 1 份）留工作目录，不入库；仓库 `qa/evidence/sim-20261220/NR-RV-83/` 仅归档文本摘要 + `fatal-check.txt`。
- 工装（`sim-20261220/tools/`）：`rv83-lib.sh`、`rv83-push.sh`、`rv83-smoke.sh`、`rv83-content-diff.cjs`、`rv83-o2.sh`、`rv83-o2c.sh`、`rv83-o3.sh`、`rv83-nr06.sh`、`rv83-switch.cjs`、`rv83-o1a.sh`、`rv83-o1.sh`（首版，作废）、`rv83-o1run.sh`、`rv83-o1-reorg.sh`、`rv83-o1-verify.sh`、`rv83-state.sh`、`rv83-wrapup.sh`、`rv83-archive.sh`、`rv83-manifest-check.sh`
