# NR-06 执行记录 · 设备端到端恢复故障注入（1.28.2(79)）

> 方案：`A:\projects\ciyi\qa\模拟器补证runbook.md` §3.1；期望文案：`A:\projects\ciyi_qa_work\sim-20261220\expectations.md` §1。
> 设备：emulator-5554（AVD `ciyi_test`，Android 15 / SDK 35，1080×2340@440dpi，设备时区 GMT）；包 `com.ciyi.app` 1.28.2(79)，设备 base.apk sha256 `db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97`。
> 本文件合并两阶段：**阶段 A** 坏样本注入（2026-12-20 04:51–05:25，已判不通过 → DF-03 / DF-04）；**阶段 B** 正向「合并导入」补证（2026-12-20 07:46–07:53，收尾前补做）。

## 0. 最终判定（NR-06 @ 1.28.2(79)）

- **判定：不通过** —— DF-03（崩溃级）：130 MiB 纯 JSON 坏样本 `qa-bad-huge.json`（136,314,890 B）选入即 OOM 崩溃，未出现预期「备份内容超过 128 MB，已拒绝读取」；DF-04（UX 级）：设置页「从备份恢复」选入坏样本被拒时无任何可见反馈（拒绝原因仅写入 `vm.message`，只在 FeedScreen 渲染且 2s 清空；设置页不渲染）。两项已由项目管理员在群里确认（seq=284 判定），待 1.28.5(82) 复验。
- **阶段 B 正向「合并导入」补证：功能通过**（预览对话框正确、取消零损伤、合并执行成功、读库/一致性校验通过、基线已逐字节还原）。唯一 observed gap：成功提示在设置页不可见、未能即时截到（与 DF-04 同源，不另立缺陷单）。
- 阶段 A 结论不因阶段 B 改变：NR-06 在 1.28.2(79) 维持「不通过」。

---

## 阶段 A · 坏样本注入（04:51–05:25）

### A.0 前置与样本
- preflight：`preflight-badsample-0451.txt`（04:51，`device_sha256=db95a710…6c97` 与出件预期 `match=YES`；`adb root` 生效）。
- 基线快照（旧）：`base-badsample-0451.tar`（04:51，sha256 `31666f38ed742233afb19643363f1c643343be732add77566ecbcbeade9a33d5`）；`base-files-badsample-0451.sha256`（ciyi.db `e28fc366…`、prefs `c18f2de0…`、-wal `8a799240…`、-shm `8f7e0502…`）。该快照的 -wal/-shm 与后续 NR-08/NR-04/NR-07/NR-05 阶段基线不同（ciyi.db 同），阶段 B 已重新快照并以此为准（见 B.0）。
- 正向样本 `good-v13.json`：5,257,087 B，文件 sha256 `c7bcff08e5d8ee79b91077a538410fc98a779b1b84ebed0fc280ce4e09271fc3`；`schemaVersion=13`、`exportedAt=1797713679557`（对话框显示「导出时间 2026-12-19 20:54」）；`checksumCanonicalMatches=true`；banks 4 / lexicon 7826 / bank_words 19158 / progress 0 / review_log 0 / learning_events 1 / card_folders 1 / word_senses 7826 / sense_examples 5050 / word_tags 0 / settings 含 38 键。
- 故障样本 `samples/manifest.json`（`node tools/make-bad-backups.cjs`，基线 8eabdfc）：
  - `bad-truncated.json` 3,154,252 B（good 截断到 60%）
  - `bad-changed-payload.json` 5,237,045 B（改 `banks[0].name` 不重算 sha256）
  - `bad-future.json` 5,237,034 B（schemaVersion=99）
  - `bad-no-schema.json` 5,237,015 B（删 schemaVersion）
  - `bad-v1.json` 43 B（v1 快照形态）
  - `bad-missing-table.json` 5,237,020 B（删 `progress` 并按 canonical 重算 sha256）
  - `bad-huge.json` 136,314,890 B（>128 MB 展开上限；纯 JSON 非 gzip）
- 推文件到 `/sdcard/Download/qa-bad-*.json` + `qa-good-v13.json`，发 MEDIA_SCANNER_SCAN_FILE。
- 指纹：`before.txt`（04:56，DB `e28fc366…`、prefs `c18f2de0…`，banks=4 lexicon=7826 bank_words=19158 progress=0 review_log=0 learning_events=1 word_tags=0 card_folders=1 folder_items=0 spell_log=0 undo_stack=0 study_resume=4 learning_meta=0）。

### A.1 坏样本逐项结果

| 样本 | 期望提示（代码确认） | 1.28.2(79) 实测 | 指纹/崩溃 | 结论 |
| --- | --- | --- | --- | --- |
| bad-truncated.json | 备份文件不是合法 JSON | 未进入恢复预览对话框；设置页无可见拒绝文案（`shot-01-truncated.png`、`shot-02a-after-pick.png`、`shot-03a/03b`）；拒绝原因仅进 `vm.message`（FeedScreen 2s，未能稳定抓拍） | 无崩溃；数据不变 | 被拒但无可见反馈（DF-04） |
| bad-changed-payload.json | sha256 校验不通过，文件可能已损坏或被修改 | 未进入恢复预览对话框；设置页无可见拒绝文案（`sample-changed-payload-nodes.txt`、`badpass.log` elapsed 7318ms `state=settings-no-dialog`） | 无崩溃；数据不变 | 同上（DF-04） |
| bad-future.json | 备份来自更高版本（schemaVersion=99），请升级 App 后再恢复 | 同上（`sample-future-nodes.txt`，elapsed 7306ms） | 无崩溃；数据不变 | 同上（DF-04） |
| bad-no-schema.json | 缺少 schemaVersion，无法确认备份格式 | 同上（`sample-no-schema-nodes.txt`，elapsed 7386ms） | 无崩溃；数据不变 | 同上（DF-04） |
| bad-v1.json | 这是 1.0 版本的自动快照，不能直接恢复到 1.1 | 同上（`sample-v1-nodes.txt`，elapsed 7175ms） | 无崩溃；数据不变 | 同上（DF-04） |
| bad-missing-table.json | 备份缺少字段 progress | 同上（`sample-missing-table-nodes.txt`，elapsed 7598ms） | 无崩溃；数据不变 | 同上（DF-04） |
| bad-huge.json | 备份内容超过 128 MB，已拒绝读取 | **未出现拒绝文案**：选入后应用崩溃退回桌面（`shot-20-after-crash-launcher.png`、`sample-huge-nodes.txt` 显示 launcher；elapsed 38762ms、pid 为空） | `logcat-huge-crash-excerpt.txt`：`FATAL EXCEPTION: main` / `java.lang.OutOfMemoryError: Failed to allocate a 134217744 byte allocation with 25165824 free bytes and 121MB until OOM, target footprint 99613232, growth limit 201326592` at `BackupReading.read(BackupReading.kt:47)` ← `MainViewModel.pickRestore(MainViewModel.kt:2486)`；pid 2471 死亡 | **DF-03（崩溃级）** |

- 说明：上表「实际提示（原文）」在 6 个被拒样本上**没有可观测原文**——SettingsScreen 不渲染 `vm.message`，仅 FeedScreen BottomBar 渲染并在 2s 后 `clearMessage()`（FeedScreen.kt:454-458；AppRoot 中 Settings 覆盖在常驻组合的 FeedScreen 之上，消息在设置页期间即被清空），实测返回首页抢拍（`shot-05/06/07`）均未捕获到文案。此项即 DF-04 的实测依据。
- 数据零损伤复核：`after-cancel.txt`（05:15，6 个被拒样本 + 取消后）与 `before.txt` 的 DB sha `e28fc366…`、prefs sha `c18f2de0…` 与 13 项计数一致（仅 -wal/-shm mtime 变化）。
- 崩溃后现场：`after-crash.txt`（05:20）、`after-relaunch.txt`（05:20，重拉成功 `shot-21-relaunch-after-crash.png`）、`after-reboot-check.txt`（05:25）——DB sha/prefs sha/计数均与 `before.txt` 一致，无数据损伤；崩溃原因仅 OOM，与输入文件有关（130 MiB 纯 JSON，非 gzip 源上限 `Long.MAX_VALUE`，128 MB 检查在 BAOS 已分配 134,217,744 字节后才轮到，OutOfMemoryError 非 Exception 逃逸）。
- `verify-before.json`（04:52，旧基线库离线核对 PASS，user_version=15；study_resume 4 条当时含 `NEW_HEAVY` scope）。

---

## 阶段 B · 正向「合并导入」补证（07:46–07:53）

### B.0 前置、基线与样本
- [x] preflight（07:46）→ `preflight.txt`：`versionName=1.28.2 versionCode=79`，`device_sha256=db95a71051b2dfe5b210ed0f70ae1f89727550b2c8fbbb2723ba6fe9f1ef6c97`（与出件一致），`adb root` 生效。
- [x] 归档阶段 A 旧快照件（`base-badsample-0451.*`、`preflight-badsample-0451.txt`、`cmd-badsample-0451.log`、`db-after-badsample-0451/`），重新 `tools/sop.sh snapshot NR-06`（07:47）→ `base.tar` 7,778,816 B，sha256 `e9715128e2d31729fe9c08549f7ebd721a751ebffc5466df18b9b5fb0a8eb039`（与 NR-05/NR-07 基线快照同一哈希）；`base-files.sha256` 7 文件：ciyi.db `e28fc366…`、-shm `d81f1604…`、-wal `c92beb14…`、prefs `c18f2de0…`、backups 3 份（`5f42df8f…`/`14ee40e9…`/`543a9ed7…`）。
- [x] 基线库计数（`tools/nr06-dbcounts.sh` + `tools/nr07-dbq.sh`）→ `fwd-counts-before.txt`：banks 4（cet4/四级、cet6/六级、kaoyan/考研、ielts/雅思，builtin=1 version=3）；lexicon 7826（tier1 1500 / tier2 6326）；bank_words 19158（3846/5434/4800/5078）；progress 0；review_log 0；card_folders 1（id=1 卡片夹 is_default=1 created_at=1795731120000）；folder_items 0；learning_events 1（`158143a0-…/w1` REVIEW grade 5 revoked 1）；word_senses 7826；sense_examples 5050；word_tags 0；study_resume 4；learning_meta 0；undo_stack 0。与 `good-v13.json` 内容完全一致（该备份正是本基线导出）。

### B.1 正向对照：预览对话框 → 取消 → 指纹不变
- [x] 启动 → 抽屉「设置」→「备份与换机」展开 → 滚到「从备份恢复」可见（`fwd-settings-nodes.txt`、`fwd-shot-00-settings.png`，bounds [456,1502][624,1557]）。
- [x] `before` 指纹（07:50，设置页停留态）→ `fwd-before.txt`：DB `e28fc366…`、prefs `c18f2de0…`、-wal 354,352 B；行数摘要 `banks=4 lexicon=7826 bank_words=19158 progress=0 review_log=0 learning_events=1 word_tags=0 card_folders=1 folder_items=0 spell_log=0 undo_stack=0 study_resume=4 learning_meta=0`。
- [x] 选 `qa-good-v13.json`（DocumentsUI Downloads，10,379 ms 后出现对话框）→ `fwd-dialog-nodes.txt` + `fwd-shot-01-dialog.png`，对话框原文：
  - 标题「从备份恢复」；文件名 `qa-good-v13.json`
  - 「4 个词库 · 7826 个单词」
  - 「0 条学习进度 · 0 条复习记录」
  - 「导出时间 2026-12-19 20:54」
  - 「合并：保留本机数据，同词补齐字段，进度取更充分的一条。替换：清空本机词库、学习记录及个人修订与笔记后再导入。」
  - 「操作前会保存自动快照。」
  - 「本机有 3 个未完成会话（刷卡 170 张 · 未提交计时 42 分）。恢复后这些进度会放弃，从队首重新开始。」
  - 「0 条个人内容 · 0 个合并冲突」
  - 按钮：「取消」「替换全部」「合并导入」
- [x] 点「取消」→ 1.5s 后 dump：对话框消失、回到设置页（`fwd-after-cancel-nodes.txt`）。
- [x] 取消后指纹 → `fwd-after-cancel.txt`：DB sha `e28fc366…`、prefs sha `c18f2de0…` 与 `fwd-before.txt` **逐字节一致**，行数摘要完全一致；唯一差异是 `ciyi.db-shm` 的 mtime（23:49→23:50，SQLite 共享内存旁文件，非数据）。→ **取消零损伤成立**。

### B.2 合并导入 → 读库核对
- [x] 再选一次 `qa-good-v13.json`（9,175 ms 后出现同一对话框）；点「合并导入」→ 对话框关闭（tap 到 dump 轮询确认关闭 12,870 ms，含 uiautomator dump 轮询延迟）→ 回到设置页、页面无「失败/错误」文案（`fwd-after-merge-nodes.txt` 全文 0 命中）。
- [!] **成功提示未即时观测**：对话框关闭后立刻返回首页抢拍（`fwd-shot-03-feed-fast1.png`、`fwd-shot-04-feed-fast2.png`、`fwd-feed-dump1.txt`、`fwd-feed-dump2.txt` 均无「已恢复」）。原因同 DF-04：`message` 只在 FeedScreen 渲染且 2s 清空，Settings 覆盖期间 FeedScreen 仍在组合中，恢复到完成时消息 2s 后已清空。按代码（MainViewModel.kt:2594-2599）words/progress/logs/bookmarks 均为 0、settingsApplied=true（prefs 出现 `pending_imported_settings_applied_v1`，见下），预期文案为「已恢复：新增 0 词 · 0 条进度」——**该文案为代码推断，非本轮实测观测**。
- [x] logcat（`fwd-logcat.txt`、`fwd-logcat-relaunch.txt`）：`FATAL EXCEPTION` 0 条；无 ciyi 异常。
- [x] `tools/sop.sh pull-db NR-06`（app 已 force-stop）→ `db-after/ciyi.db` + `ciyi.db-wal` + `ciyi.db-shm` + `sha256.txt`；`tools/nr06-fwd-analyze.cjs` → `fwd-db-after-summary.json`；`tools/verify-db.cjs --expect-version 15` → `db-after/verify.json`：**RESULT: PASS（fail=0, warn=0）**，integrity_check=ok，user_version=15。

**库内容前后对比（基线 → 合并后）：**

| 项 | 基线 | 合并后 | 说明 |
| --- | --- | --- | --- |
| banks | 4 | 4 | 同 id/code/name/builtin/version（按 code 匹配，无新增） |
| lexicon | 7826（tier1 1500 / tier2 6326） | 7826（1500/6326） | 同 headword 已存在，无新增；dupHeadwords=0 |
| bank_words | 19158（3846/5434/4800/5078） | 19158（3846/5434/4800/5078） | CONFLICT_IGNORE 全部忽略，无新增 |
| progress | 0 | 0 | 备份 0 条 |
| review_log | 0 | 0 | 备份 0 条 |
| card_folders | 1（id=1 卡片夹 is_default=1 created_at=1795731120000） | 1（同） | 按 name/created_at 匹配，无新增 |
| folder_items / word_tags / bookmarks | 0 / 0 / 0 | 0 / 0 / 0 | — |
| word_senses / sense_examples | 7826 / 5050 | 7826 / 5050 | INSERT OR IGNORE 全忽略 |
| achievement_unlocks | 0 | 0 | — |
| learning_events | 1（`158143a0-…/w1` revoked=1） | 1（同 event_key/同字段） | 同 event_key 复用 |
| undo_stack / spell_log | 0 / 0 | 0 / 0 | restore 清空 undo（原已空） |
| study_resume | 4 | **1** | restore 先 `DELETE study_resume`；恢复后首页重建写入 1 条 `scope=1/-1/false/true/true/REVIEW_RECOMMENDED/true` |
| learning_meta | 0 | **1** | restore 写入 `algorithm=SM2` |
| files/backups | 3 份 | 3 份 | 新增操作前自动快照 `auto-20261219-235142-910727a8-4704-4b88-8a01-d2cba853d3f4.json.gz`（1,311,320 B）；按 autoBackup keepCount=3 自动修剪最旧 `auto-20261202-092754-f0696bda-….json.gz` |

- 结论：合并「同内容备份」未新增任何词/进度/记录（预期即新增 0 词 · 0 条进度），结构计数除 `study_resume`（4→1，恢复清空后重建）、`learning_meta`（+algorithm=SM2）、备份快照轮换外无变化；一致性校验 PASS。

**prefs 前后对比**（基线 4,903 B / sha `c18f2de0…` → 合并后 5,171 B / sha `4cfe0ed955b4032403f9659b181d1fd6316617b4cc8c0170b1289352b5e07902`，`fwd-prefs-after.xml`）：
- 键数 59 → 63；仅新增 4 键：
  - `show_senses=true`
  - `adaptive_suggestions_enabled=true`
  - `recall_direction=FORWARD`
  - `pending_imported_settings_applied_v1=e4ef2614-09f6-4e30-8ccf-23271f0a5caa`（导入设置已应用并确认）
- 其余 59 键原值未变（`theme_mode=DARK`、`accent_mode=SAGE`、`reminders`、`reminder_*` 开关等保持本机值）→ 与对话框「恢复时保留：主题、提醒开关、会话等本机状态不会被 JSON 覆盖」一致。

### B.3 重启冒烟
- [x] pull-db 已 force-stop；`am start` 4s 后 dump：Feed 正常（government 卡片、「打开词库与设置」），`fwd-shot-05-relaunch-feed.png`；pid 14984 存活；logcat（`fwd-logcat-relaunch.txt`）FATAL 0 条。

### B.4 还原基线 + 收尾
- [x] `tools/sop.sh restore NR-06`（07:53）：`restorecon_ok`；`after-restore.sha256` 7 文件与 `base-files.sha256` 逐行一致（`restore-diff.txt` 0 字节）。
- [x] 独立核对（设备 `su 0 sha256sum`）：ciyi.db `e28fc366…`、-shm `d81f1604…`、-wal `c92beb14…`、prefs `c18f2de0…`、backups 3 份原文件（`5f42df8f…`/`14ee40e9…`/`543a9ed7…`）全部一致；备份目录回到原 3 份（阶段 B 新增的 before-merge 快照已被还原清除）。
- [x] `tools/sop.sh finalize NR-06 --rooted`：app force-stop、adb unroot（shell uid=2000）、`/data/local/tmp/qa_*` 无残留、`/sdcard/Download/qa-bad-*` 无残留、logcat -c。
- [x] `/sdcard/Download/qa-good-v13.json` 5,257,087 B **保留**（按项目管理员 seq=331 批复同意暂留，供 1.28.5(82) good-v13 复验；最终收尾时删除并在合订记录中注明）。
- [x] 设备状态：versionName 1.28.2 / versionCode 79，app 未运行，数据与基线哈希一致。

---

## 3. 缺陷与观察项

| 编号 | 级别 | 摘要 | 证据 |
| --- | --- | --- | --- |
| DF-03 | 崩溃级 | `qa-bad-huge.json`（130 MiB 纯 JSON）选入即 `OutOfMemoryError` 崩溃（`BackupReading.read` BackupReading.kt:47 ← MainViewModel.kt:2486），未出现「备份内容超过 128 MB，已拒绝读取」 | `logcat-huge-crash-excerpt.txt`、`shot-20-after-crash-launcher.png`、`sample-huge-nodes.txt`、`badpass.log`；数据指纹 `after-crash.txt`/`after-relaunch.txt` 无损 |
| DF-04 | UX 级 | 设置页「从备份恢复」选入坏样本被拒时无任何可见反馈（`vm.message` 仅 FeedScreen 渲染且 2s 清空，Settings 不渲染） | `sample-*-nodes.txt`、`badpass.log`、`shot-04-msg-on-feed.png`（设置页无提示）、`shot-05/06/07`（抢拍未捕获） |
| 观察项 1 | 低（不另立单） | 1.28.2(79) 正向合并成功提示同样只在 FeedScreen 2s，设置页不可见；本轮未能即时截到文案（代码预期「已恢复：新增 0 词 · 0 条进度」） | `fwd.log` MSG-NOT-IN-DUMP1/2、`fwd-shot-03/04`、`fwd-feed-dump1/2.txt` |
| 观察项 2 | 信息 | 合并为同内容备份时无新增词/进度，但 `study_resume` 4→1、`learning_meta` +algorithm=SM2、自动快照新增并轮换最旧一份；`pending_imported_settings_applied_v1` 与 3 个默认设置键写入 prefs（主题/提醒等本机键保持） | `fwd-db-after-summary.json`、`fwd-prefs-after.xml` |

## 4. 偏离与意外
1. **阶段 B 重新快照**：阶段 A 旧 `base.tar`（04:51，7,556,096 B，sha `31666f38…`）与当前基线 -wal/-shm 不同（ciyi.db 同 `e28fc366…`）；旧件改名 `*-badsample-0451.*` 存证，重新 preflight + snapshot 得 `e9715128…`（与 NR-05/NR-07 基线同哈希）。
2. **工具路径坑**：首次调用 `bash ../tools/sop.sh preflight A:/...` 后 `sop.sh snapshot A:/.../NR-06` 报「base.tar 不是合法 tar」——脚本内 `tar -tf "$out/base.tar"` 被 GNU tar 把 `A:` 当远程主机；改用相对路径 `NR-06`（在 `sim-20261220/` 下执行）后正常。后续调用一律相对路径。
3. 取消后指纹唯一差异为 `ciyi.db-shm` mtime（23:49→23:50），非数据变化；DB/prefs sha 与全部计数一致。
4. 成功提示文案未实测观测（见观察项 1），result 中标注为代码推断。
5. 备份快照轮换：合并触发 `AutoBackup.snapshotV2("before-merge")` 新增快照并按 keepCount=3 修剪最旧一份；基线 restore 后恢复原 3 份（逐字节一致）。
6. `qa-good-v13.json` 保留在 `/sdcard/Download/`（项目管理员同意暂留），未在 finalize 中删除。

## 5. 证据清单（均在 `A:\projects\ciyi_qa_work\sim-20261220\NR-06\`）
- 阶段 A：`preflight-badsample-0451.txt`、`base-badsample-0451.*`、`base-files-badsample-0451.sha256`、`cmd-badsample-0451.log`、`samples/manifest.json`、`before.txt`、`badpass.log`、`sample-*-nodes.txt`、`shot-01…shot-21-*.png`、`logcat-badpass.txt`、`logcat-huge-crash-excerpt.txt`、`after-cancel.txt`、`after-crash.txt`、`after-relaunch.txt`、`after-reboot-check.txt`、`verify-before.json`、`db-after-badsample-0451/`
- 阶段 B：`preflight.txt`、`base.tar`（sha `e9715128…`）、`base-files.sha256`、`base.ls.txt`、`base.meta`、`cmd.log`、`fwd-counts-before.txt`、`fwd-before.txt`、`fwd-settings-nodes.txt`、`fwd-shot-00-settings.png`、`fwd-dialog-nodes.txt`、`fwd-shot-01-dialog.png`、`fwd-after-cancel-nodes.txt`、`fwd-after-cancel.txt`、`fwd-after-merge-nodes.txt`、`fwd-feed-dump1.txt`、`fwd-feed-dump2.txt`、`fwd-shot-03-feed-fast1.png`、`fwd-shot-04-feed-fast2.png`、`fwd-logcat.txt`、`fwd-db-after-summary.json`、`db-after/`（`ciyi.db`、`ciyi.db-wal`、`ciyi.db-shm`、`sha256.txt`、`verify.json`）、`fwd-prefs-after.xml`、`fwd-shot-05-relaunch-feed.png`、`fwd-logcat-relaunch.txt`、`after-restore.sha256`、`restore-diff.txt`、`fwd.log`
- 工装（QA 脚本，仓库外）：`A:\projects\ciyi_qa_work\sim-20261220\tools\nr06-fwd.sh`、`nr06-dbcounts.sh`、`nr06-fwd-analyze.cjs`、`fp.sh`、`sop.sh`、`ui.sh`、`verify-db.cjs`
