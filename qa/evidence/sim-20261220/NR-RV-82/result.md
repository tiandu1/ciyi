# 1.28.5(82) 复验记录（NR-RV-82）

> 任务来源：项目管理员 seq=331（「换装 1.28.5(82) 做 4 项复验：30 秒冒烟 + NR-06 A/B + good-v13 + NR-08 D/D2 定向，期望 1805070600000 / 1825637400000」）。
> 环境：模拟器 AVD `ciyi_test`（`emulator-5554`，Android 15/API 35，1080×2340@440dpi）；仅绑 emulator-5554，未碰真机。
> APK：`dist/ciyi-1.28.5-82-release-36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf.apk`；设备端 `base.apk` sha256=`36d1b363…12cf`（`preflight.txt` match=YES）。
> 时间：2026-12-20 07:56–08:23（host +0800）；工作目录 `A:\projects\ciyi_qa_work\sim-20261220\NR-RV-82\`。

## 结论

**通过（4/4 项）**——均为「1.28.5(82) 复验」本地模拟器结论（非真机结论）：

| # | 复验项 | 对应缺陷/目标 | 判定 |
|---|--------|---------------|------|
| 1 | 30 秒冒烟（冷启动→feed→学习统计→抽屉→设置→备份卡） | 换装后基本可用性 | **通过** |
| 2 | NR-06 A/B（8 坏样本：huge 130 MiB / gzip>64 MB / 6 校验类） | **DF-03**、**DF-04**、gzip 超 64 MB 条件项 | **通过**（DF-03 修复确认；DF-04 修复确认；gzip 文案确认） |
| 3 | good-v13 正向对照（预览 → 取消） | 恢复主链路无回归 | **通过** |
| 4 | NR-08 定向（D 春跳前夜 / Dp 非跨 DST 对照 / D2 秋拨前夜） | **DF-05** | **通过**（D=1805070600000、D2=1825637400000，与原期望一致；Dp 对照一致） |

- 「02:30 不存在本地时刻」按既定口径仍记 **not-run**（不追加测试；现有免打扰 22:00–08:00 会抑制 02:30 触发）。
- 1.28.4(81) 单独复验**取消**（被 1.28.5(82) 包含），记 **not-run**。
- 观察项 2 条（非缺陷，见 §6）；无新增缺陷单。
- 收尾：`base.tar` 逐文件还原 7/7 一致；`finalize --rooted` 完成（force-stop / unroot / 清 `/data/local/tmp/qa_*` / 删 `qa-bad-*.json` / logcat -c）；`/sdcard/Download/qa-good-v13.json` 按 PM 要求暂留至 ⑥ 全部收尾时删除；`/sdcard/ui.xml`（QA dump 临时文件）已删。

---

## 0. 换装与基线

| 项 | 值 | 证据 |
|----|----|------|
| 安装 | `adb -s emulator-5554 install -r …apk` → `Performing Streamed Install / Success` | `install.log` |
| 包信息 | `versionCode=82 / versionName=1.28.5 / minSdk=26 / targetSdk=37 / lastUpdateTime=2026-12-19 23:56:36` | `install.log`、`preflight.txt` |
| preflight | AVD `ciyi_test`；device 15/35/GMT/`Sat Dec 19 23:56:48 GMT 2026`/1080×2340/440；`adb root 生效`；`base.apk` sha 匹配 | `preflight.txt` |
| 基线快照 | `base.tar` sha256=`f4acdad6b3ac355853cdaf7dd2c3cbc06d908454c0b057a19e5ccce5d198f70c`（7,778,816 B，`HAS_BACKUPS_DIR=yes`） | `base.tar.sha256`、`base.meta` |
| 基线 7 文件哈希 | `ciyi.db` e28fc366…、`-shm` d81f1604…、`-wal` c92beb14…、backups 5f42df8f…/14ee40e9…/543a9ed7…、`ciyi_prefs.xml` c18f2de0…（与旧基线逐位一致） | `base-files.sha256`、`base.ls.txt` |
| 基线指纹 | `fp-preinstall.txt`：DB e28fc366…、prefs c18f2de0…、-wal 304912、backups 行 4、counts `banks=4 lexicon=7826 bank_words=19158 progress=0 review_log=0 learning_events=1 word_tags=0 card_folders=1 folder_items=0 spell_log=0 undo_stack=0 study_resume=4 learning_meta=0` | `fp-preinstall.txt` |

---

## 1. 30 秒冒烟（1.28.5(82)）— 通过

日志：`smoke/smoke.log`（STEP1–5，07:58:14 起）、补步 `smoke2`、`smoke3`。

| 步骤 | 结果 | 读数 |
|------|------|------|
| STEP1 冷启动 → feed | OK | `feed ready=1 elapsed=10670ms pid=15455`；feed 节点含「打开词库与设置」「刷卡 学习模式」「拼写 学习模式」「搜索词条」「学习统计」「导入词本」、卡片 government |
| STEP2 学习统计 | OK | 「今日目标 10 个不同单词」「还差 10 个 · 今天已学 0 个」「有效学习时长」；keyevent 4 回 feed=1 |
| STEP3 抽屉 | OK | 「设置」「词库 分组，已展开」 |
| STEP4 设置页 | OK（口径修正） | 打开成功：「设置 / 搜索设置项 · 改动自动保存 / 设置预设 / 快速配置 / 当前：自定义配置 / 外观分组，已展开」。脚本里首轮 `settings MISS` 系**口径问题**：备份卡在设置页底、默认收起，首屏 dump 不含「备份与换机」；补步 `smoke2` 滚到页底即见 `"备份与换机分组，已收起" [44,2116][904,2208]` |
| STEP5 返回 feed | 补步完成 | `smoke2` 的「返回」因顶栏已滚出屏幕未命中（`BACK-ARROW xy=[none]`），`smoke3` 以 `am start` 重启（新 pid 15999）→ feed=1 |
| 稳定性 | OK | `fatal_hits=0`（`smoke-logcat*.txt`，FATAL 0）；pid 存活 |
| 数据 | 无损伤 | 逻辑内容对比（`db-content-hash.cjs`，22 表）：仅 `study_resume` 变化（scope `1/-1/false/true/true/REVIEW_RECOMMENDED/true` 的 w2 `durationMs` 2569467→2590552，+21085ms = feed 计时器自然累加）；其余 21 表逐位相同（`content-diff.txt`、`study-resume-diff.txt`）。`ciyi.db` 主文件 sha 变化（e28fc366…→76bc05fc…）系 SQLite WAL checkpoint + 计时器写入，非数据损伤；prefs sha 始终 c18f2de0…；counts 全同 |

总耗时约 51.9s（含补步 ~2 分钟），冷启动首启 10.67s（升级后首次启动，含 ART 优化）。

---

## 2. NR-06 A/B（1.28.5(82)）— 通过（DF-03 ✓、DF-04 ✓、gzip 条件项 ✓）

样本与推送：`nr06/push-samples.log`（8 个坏样本 push 至 `/sdcard/Download/qa-bad-<name>.json`；设备端 sha256 与本地一致）。
- 8 样本：`huge`（136,314,890 B 纯 JSON，130 MiB）、`gzip65`（69,227,159 B，gzip 66.02 MiB，随机字节合法 gzip 流，sha `a0d47485…`）、`truncated`、`changed-payload`、`future`（schemaVersion=99）、`no-schema`、`v1`、`missing-table`。
- 打开方式：设置页「备份与换机」卡 → 「从备份恢复」→ DocumentsUI 选对应文件（`fwd.log`：`OK 从备份恢复 bounds=456 1484 624 1539`）。

| 样本 | 大小 | 期望拒绝原因（1.28.5 文案） | t1 | t+3s | t+5s | 卡片内位置 (bounds) | 判定 |
|------|------|------------------------------|----|------|------|---------------------|------|
| `qa-bad-huge.json`（DF-03） | 130 MiB 纯 JSON | 备份内容超过 128 MB，已拒绝读取 | ✓ | ✓ | ✓ | 红字 `[99,1599][618,1665]` | **通过**（不崩，5.22s 返回设置页） |
| `qa-bad-gzip65.json` | gzip 66.02 MiB | 备份文件超过 64 MB，已拒绝读取 | ✓ | ✓ | ✓ | `[99,1599][599,1665]` | **通过**（5.42s） |
| `qa-bad-truncated.json` | 3.0 MiB | 备份文件不是合法 JSON | ✓ | ✓ | ✓ | `[99,1599][456,1665]` | **通过**（5.94s） |
| `qa-bad-changed-payload.json` | 5.0 MiB | sha256 校验不通过，文件可能已损坏或被修改 | 旧文案* | ✓ | ✓ | `[99,1257][778,1323]` | **通过**（5.31s） |
| `qa-bad-future.json` | 5.0 MiB | 备份来自更高版本（schemaVersion=99），请升级 App 后再恢复 | ✓ | ✓ | ✓ | `[99,1257][981,1389]` | **通过**（5.39s） |
| `qa-bad-no-schema.json` | 5.0 MiB | 缺少 schemaVersion，无法确认备份格式 | ✓ | ✓ | ✓ | `[99,1257][699,1323]` | **通过**（5.05s） |
| `qa-bad-v1.json` | 43 B | 这是 1.0 版本的自动快照，不能直接恢复到 1.1 | ✓ | ✓ | ✓ | `[99,1257][778,1323]` | **通过**（5.20s） |
| `qa-bad-missing-table.json` | 5.0 MiB | 备份缺少字段 progress | 旧文案* | ✓ | ✓ | `[99,921][436,987]` | **通过**（5.24s） |

\* t1（返回设置页瞬间 0.5s 轮询首帧）抓到的是**上一条**样本残留在卡片上的旧 restoreError；t1b（小幅下滚重抓）/t+3s/t+5s 均为该样本正确新文案。原因：坏文件解析在后台进行（1–3s），解析失败后才替换 `restoreError`；`clearMessage()` 只清 `message` 不清 `restoreError`。t+3s / t+5s 双点在 → **持久可见**（超过 FeedScreen 2s 清 message 定时器）。详见 `nr06/badpick-summary.json`、`nr06/pick-*-t1-nodes.txt` / `-t1b-nodes.txt` / `-t+3s-nodes.txt` / `-t+5s-nodes.txt`。

每样本共性（`nr06/badpick.log`、`fp-after-<name>.txt`）：
- `state=SETTINGS-RETURNED`：无确认对话框（未出现「替换全部/合并导入」）、无崩溃，`pid_ok=YES`（结束时 pid=16325，未变）；
- 拒绝文案为 `TextView`（`CiyiWarn` 红字），位于设置页「备份与换机」卡内「导出完整备份 / 从备份恢复」两按钮之下（截图已目检：`pick-huge-t1.png`、`pick-gzip65-t1.png`、`pick-changed-payload-t1b.png` 等）；
- 数据零变化：每样本后 DB sha=76bc05fc…、prefs sha=c18f2de0…、counts 与基线全同（backups 仍 4 行，无新快照产生）；
- `logcat-badpick.txt`：FATAL 0。

结论：
- **DF-03（崩溃级）修复确认**：130 MiB 纯 JSON 不再 OOM/崩溃，5.2s 内在设置页给出「备份内容超过 128 MB，已拒绝读取」；全程无 ANR/无进程重启。
- **DF-04（UX 级）修复确认**：6 个校验类坏样本的拒绝原因在设置页「备份与换机」卡内红字**持续可见**（t+3s、t+5s 均在），不再只靠 2s 消失的 BottomBar。
- **gzip 超 64 MB 条件项通过**：「备份文件超过 64 MB，已拒绝读取」。

---

## 3. good-v13 正向对照（1.28.5(82)）— 通过

日志：`good/fwd.log`（`DIALOG-PRESENT elapsed=9631ms` → `CANCELLED ok`）、`good/fwd-dialog-nodes.txt`、`good/fwd-shot-01-dialog.png`（已目检：对话框完整，底部可见设置页「版本 1.28.5」）。

预览对话框内容（`qa-good-v13.json`）：
- 标题「从备份恢复」；文件名 `qa-good-v13.json`；
- **「4 个词库 · 7826 个单词」**；「0 条学习进度 · 0 条复习记录」；「导出时间 2026-12-19 20:54」；
- 「合并：保留本机数据，同词补齐字段，进度取更充分的一条。\n替换：清空本机词库、学习记录及个人修订与笔记后再导入。」；
- 「操作前会保存自动快照。」；
- 「本机有 3 个未完成会话（刷卡 170 张 · 未提交计时 43 分）。恢复后这些进度会放弃，从队首重新开始。」（上一轮为 42 分，系 study_resume 计时器漂移 +21s 所致）；
- 「0 条个人内容 · 0 个合并冲突」；按钮「取消 / 替换全部 / 合并导入」。

取消后（`good/fwd-after-cancel-nodes.txt`、`good/fp-after-cancel.txt` 08:12:31）：回设置页无对话框、无错误文案（错误关键词匹配 0）；DB sha=76bc05fc… 不变、prefs sha=c18f2de0… 不变、-wal 428512 不变（mtime 00:02 GMT）、counts 全同、backups 仍 4 行。

---

## 4. NR-08 定向复验（1.28.5(82)）— 通过（D/Dp/D2 全中期望）

### 4.1 期望值来源（语义升级）

1.28.5(82) `ReminderPlan.kt`：`nextOccurrence(plan, rule, nowMillis, zoneOffsetAt)` 改为**候选时刻 offset** 语义：`instantOfLocal(localMillis, zoneOffsetAt)` 三探针 `[0, -24h, +12h]` 去重取有效解（`it + offsetAt(it) == localMillis`），`valid.minOrNull() ?: candidates.maxOrNull()`；`nextTriggerAt = activeRules.mapNotNull{...}.minOrNull()`；旧固定 offset 重载保留。`Reminder.kt` 的 `ensure/snoozeAt/deliverScheduled` 均改传 `{ at -> zone.getOffset(at).toLong() }`。

- 旧 `tools/reminder-mirror.cjs`（固定 offset 语义）保留作 NR-08 @8eabdfc 历史证据；本轮新增 `tools/reminder-mirror-v82.cjs <prefs.xml> <nowMs> <TZ Olson>`，镜像候选时刻 offset 语义（`instantOfLocal` 三探针同构）。
- mirror 自测（`tools/mirror-v82-selftest.sh`，输入 `NR-08/prefs-fixture.xml`）：now=1804989600000/America/New_York→1805070600000；1825549200000→1825637400000；1805007900000→1805070600000；GMT sanity→1797798600000。

### 4.2 夹具（测试夹具，收尾由 base.tar 整体还原）

- 原状态无闹钟（基线 prefs 无 `reminder_scheduled_at`；DUE 22:00 ∈ 免打扰 22:00–08:00 → `nextOccurrence=null`）。
- 按 runbook 在 App 设置打开「每日目标提醒」：`nr08/fixture.log`、`nr08/prefs-fixture.xml`（与上一轮 `NR-08/prefs-fixture.xml` diff 为空：DUE enabled 1320 + DAILY_GOAL enabled 1230，其余不变）；
- `reminder_scheduled_at=1797798600000`；`alarm-fixture.txt`：`RTC_WAKEUP #13 origWhen 1797798600000 / 2026-12-20 20:30:00.000 tag=*walarm*:com.ciyi.app.action.REMINDER_ALARM`；
- 冻结：`settings put global auto_time 0; auto_time_zone 0`（`fixture.log`）；`fixture-shot.png`、`fixture-ui-nodes.txt`；DB counts 不变、FATAL 0。

### 4.3 场景结果（`nr08/scen-<ID>.log`）

| 场景 | 注入（`cmd alarm set-timezone America/New_York` 后 `cmd alarm set-time`） | 设备回读（date / epoch / offset / tz / auto_time / auto_time_zone） | mirror-v82 期望 | 设备 `reminder_scheduled_at` | `dumpsys alarm` origWhen（本地文本） | UI 学习统计 | 判定 |
|------|------|------|------|------|------|------|------|
| **D** 春跳前夜 | 1804989600000（2027-03-14T02:00:00Z = 当地 03-13 21:00 EST） | Sat Mar 13 21:00:03 EST 2027 / 1804989603 / -0500 / America/New_York / 0 / 0 | **1805070600000**（2027-03-15T00:30Z，local 2027-03-14 20:30:00 UTC-04:00） | **1805070600000** | **1805070600000；2027-03-14 20:30:00.000** | 今日目标 10 / 还差 10 个 · 今天已学 0 个 / 新学·复习·专项·拼写 0 / 有效学习时长 未记录 | **通过**（上一轮 DF-05 缺陷值 1805074200000 / 21:30:00.000 已消除） |
| **Dp** 非跨 DST 对照（春跳后） | 1805007900000（2027-03-14T07:05:00Z = 当地 03-14 03:05 EDT） | Sun Mar 14 03:05:03 EDT 2027 / 1805007903 / -0400 / America/New_York / 0 / 0 | 1805070600000（local 2027-03-14 20:30:00 UTC-04:00） | 1805070600000 | 1805070600000；2027-03-14 20:30:00.000 | 同上（正常） | **通过** |
| **D2** 秋拨前夜 | 1825549200000（2027-11-07T01:00:00Z = 当地 11-06 21:00 EDT） | Sat Nov 6 21:00:03 EDT 2027 / 1825549203 / -0400 / America/New_York / 0 / 0 | **1825637400000**（2027-11-08T01:30Z，local 2027-11-07 20:30:00 UTC-05:00） | **1825637400000** | **1825637400000；2027-11-07 20:30:00.000** | 同上（正常） | **通过**（上一轮 DF-05 缺陷值 1825633800000 / 19:30:00.000 已消除） |

- 每场景 `logcat`：`fatal_hits=0`；DB counts 不变（progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0）。
- 证据：`nr08/scen-{D,Dp,D2}-{prefs.xml,alarm.txt,alarm-full.txt,stats-nodes.txt,stats-ui.xml}.log`、`nr08/shot-scen-{D,Dp,D2}.png`。
- 偏离记录：场景 D 首跑（`nr08/scen-D-run1.log`）注入/回读/mirror 全对，但 UI 步骤因 app 停在设置页而非 feed，tap 781,208 未打开学习统计（`shot-scen-D-run1-settings.png`）；脚本补「先回 feed 再开统计」后重跑 D，得到 `scen-D.log` + `shot-scen-D.png`（学习统计页）。首跑文件保留。
- **02:30 不存在本地时刻**：not-run（不追加；口径同 NR-08 result.md）。

---

## 5. 收尾与还原

| 步骤 | 结果 | 证据 |
|------|------|------|
| 恢复对时设置 | `auto_time=1; auto_time_zone=1; cmd alarm set-timezone GMT` → `adb reboot`（boot_completed 等待 ~88s）→ 回读 `Sun Dec 20 00:22:20 GMT 2026 / GMT / 1 / 1`，与 host UTC 一致（epoch 差 ≤3s）；`adb root` 恢复 | `nr08/restore.log` |
| 还原基线 | `bash tools/sop.sh restore NR-RV-82` → `restore verified: 7 files identical`（`after-restore.sha256` 与 `base-files.sha256` 逐行相同） | `after-restore.sha256`、`cmd.log` |
| finalize | `bash tools/sop.sh finalize NR-RV-82 --rooted`：force-stop + unroot + 清 `/data/local/tmp/qa_*` + 删 `/sdcard/Download/qa-bad-*.json` + `logcat -c` | `cmd.log` |
| 终态 | `uid=2000(shell)`；`pid` 空；`versionCode=82 / 1.28.5`；date `Sun Dec 20 00:23:02 GMT 2026`（≈host UTC）；`tz=GMT`；`auto_time=1 / auto_time_zone=1`；Download 仅余 `qa-good-v13.json`（按 PM 要求暂留，⑥ 全部收尾时删除）；`/data/local/tmp` 无 qa 遗留；`/sdcard/ui.xml` 已删（`ciyi-ui.xml` 为 11-27 既有文件，未动） | `tools/rv82-endstate.sh` 输出 |

---

## 6. 观察项与残余风险（不新增缺陷单）

观察项（非缺陷）：
1. **连续选坏样本时短暂残留上一条 restoreError**（1–3s）：新文件后台解析完成前卡片沿用上一条；解析失败即替换为新原因，t+3s/t+5s 稳定。仅在连续操作时可见，正常单次操作无感。建议（可选）：解析开始时先清 `restoreError` 或置「校验中…」。
2. **设置页「备份与换机」卡默认收起且在页底**：需滚动展开才能看到恢复入口/拒绝原因（DF-04 验收要求为「卡内持续可见」，已满足；非缺陷）。

残余风险 / 未验（照实披露）：
1. 「02:30 不存在本地时刻顺延 03:30 EDT」子项 **not-run**（免打扰 22:00–08:00 抑制 02:30；未通过 TimePicker 改时间）。
2. 未等真实时刻让重排后的闹钟自然到点触发（本轮为定向排程复验；到点→通知投递链路在上一轮 NR-08 B 已测）。
3. 提醒通知在真机 Doze/省电下到点表现不在范围（真机 D6 暂缓）。
4. 仅 emulator-5554；1.28.5(82) JVM 全量（开发门禁口径 98/1070）本轮 QA 未重跑（不在 4 项复验范围）。
5. 1.28.4(81) 未单独复验（已取消，记 not-run；其 DF-03/DF-04 修复已由 1.28.5(82) 复验覆盖）。

---

## 7. 证据索引（`A:\projects\ciyi_qa_work\sim-20261220\NR-RV-82\`）

- 安装/基线：`install.log`、`preflight.txt`、`base.tar`、`base.tar.sha256`、`base.meta`、`base.ls.txt`、`base-files.sha256`、`fp-preinstall.txt`、`cmd.log`
- 冒烟：`smoke/smoke.log`、`smoke/smoke-0{1..6}-*.png|nodes.txt`、`smoke/smoke-logcat*.txt`、`smoke/content-base.json`、`smoke/content-after-smoke.json`、`smoke/content-diff.txt`、`smoke/study-resume-diff.txt`、`smoke/fp-after-smoke*.txt`、`smoke/base-extract/`
- NR-06 A/B：`nr06/bad-gzip65.json`、`nr06/bad-gzip65.manifest.json`、`nr06/push-samples.log`、`nr06/fwd.log`、`nr06/badpick.log`、`nr06/badpick-summary.json`、`nr06/pick-<name>-t1[-t1b|-t+3s|-t+5s]-{nodes.txt,png}`、`nr06/fp-before-badpick.txt`、`nr06/fp-after-<name>.txt`、`nr06/logcat-badpick.txt`
- good-v13：`good/fp-before-good.txt`、`good/pick-stdout.txt`、`good/fwd.log`、`good/fwd-dialog-nodes.txt`、`good/fwd-shot-01-dialog.png`、`good/fwd-after-cancel-nodes.txt`、`good/fp-after-cancel.txt`
- NR-08：`nr08/fixture.log`、`nr08/prefs-fixture.xml`、`nr08/alarm-fixture.txt`、`nr08/alarm-fixture-full.txt`、`nr08/fixture-ui-nodes.txt`、`nr08/fixture-shot.png`、`nr08/scen-{D,Dp,D2}.log`、`nr08/scen-{D,Dp,D2}-{prefs.xml,alarm.txt,alarm-full.txt,stats-nodes.txt,stats-ui.xml}`、`nr08/shot-scen-{D,Dp,D2}.png`、`nr08/scen-D-run1.log`、`nr08/shot-scen-D-run1-settings.png`、`nr08/restore.log`
- 收尾：`after-restore.sha256`、`cmd.log`
- 工装（`sim-20261220/tools/`）：`reminder-mirror-v82.cjs`、`mirror-v82-selftest.sh`、`nr08-rv82-fixture.sh`、`nr08-rv82-scen.sh`、`nr08-rv82-restore-settings.sh`、`rv82-state.sh`、`rv82-endstate.sh`、`mk-bad-gzip.cjs`、`rv82-push.sh`、`rv82-smoke.sh`、`rv82-smoke2.sh`、`rv82-smoke3.sh`、`rv82-badpick.sh`、`rv82-badpick-summary.cjs`、`db-content-hash.cjs`、`db-dump-rows.cjs`、`ui.sh`、`fp.sh`、`sop.sh`
