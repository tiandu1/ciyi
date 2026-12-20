# NT-12 执行记录 · SAF（系统文件选择器）导入预览 + 抽屉内 自主小测 / 智能集合 设备截图

> 状态：**已执行（渲染截图类）**。2026-12-20，1.28.5(82) @ `A:\projects\ciyi`（preflight 时 `versionName=1.28.5 versionCode=82` targetSdk 37），emulator-5554 / AVD `ciyi_test`，Android 15 / SDK 35，1080×2340 / 440dpi，TZ GMT，root 通道（`adb root` 生效，收尾已 `unroot`）。
> **判定（QA 自评，待项目管理员评审）**：**通过**（渲染截图类补证；对应跟踪表 NT-12「SAF 文件选择类设备截图未取到」）。
> - 导入预览三文案全部设备落图：① 全已存在「识别到 3 个单词，跳过 3 行 / 3 个已在词库中，只补空字段、不覆盖已有内容；其余 0 个为新增。」② 混合「识别到 5 个单词，跳过 1 行 / 3 个已在词库中…其余 2 个为新增。」③ 全新增「识别到 2 个单词 / 全部为新增词条。」；样例行、词本名称默认值、取消后回 feed 均正常；**三次预览均点「取消」，DB/prefs 零改动**；`FATAL EXCEPTION` 命中 0。
> - 抽屉内截图齐：抽屉本体（词库 4 库 + 导入自定义词本/模板 + 学习工具 9 项）、自主小测出题页（4 种出题方式 chips + 开始小测（0））、智能集合六卡（含各自判定口径 hint 与底部说明）、点开「新入待学」集合词表页（「共 1072 个，仅列前 400 个…」+ 词条行）；`FATAL EXCEPTION` 命中 0。
> - **not-run**：点「导入」后的落库结果（本次只验证预览与取消路径；实际导入由 JVM 单测覆盖，设备端未点确认）；APKG/JSON/TXT 设备端预览；大文件拒绝提示的设备端文案；真机 SAF。详见 §5。
> 任务来源：PM seq=350 Q3 / seq=376「继续 Q3 NT-12（SAF 截图）」。跟踪表 NT-12 定义见 `qa/not-run-清单跟踪表.md:45`；对应 `docs/自测报告.md` 补账 U/V。
> 工作目录（大文件/截图 png/完整 XML dump/logcat 全文/base.tar）：`A:\projects\ciyi_qa_work\sim-20261220\NT-12\`；仓库内文本证据副本：`qa/evidence/sim-20261220/NT-12/`（本文件同目录；`MANIFEST.sha256` 已更新）。

---

## 0. 前置与基线（`preflight.txt` / `base-files.sha256` / `cmd.log` / `setup.log`）

- [x] `sop.sh preflight NT-12`（12-20 12:15:48 +08）：emulator-5554 / AVD `ciyi_test`；Android 15 / SDK 35；1080×2340 / 440dpi；TZ GMT；`versionName=1.28.5 versionCode=82` targetSdk 37；base.apk sha256 `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf` = expected，`match=YES`；`adb root` 生效。
- [x] `sop.sh snapshot NT-12`：`base.tar` 7,778,816 B，sha256 `f4acdad6b3ac355853cdaf7dd2c3cbc06d908454c0b057a19e5ccce5d198f70c`；7 个文件（`base-files.sha256`：ciyi.db / -shm / -wal / 3×backups json.gz / shared_prefs/ciyi_prefs.xml）。
- [x] 基线 DB（`baseline-db.txt`，12:15）：`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0 spell_log=0 word_tags=0`；`lexicon=7826 banks=4 bank_words=19158`；banks：1 四级 3846 / 2 六级 5434 / 3 考研 4800 / 4 雅思 5078。
- [x] 基线 prefs（`base-prefs.xml`）：`drawer_sections=词库,学习工具`；sha256 `c18f2de0149eb0ea3c49638b59921a50ec59f32c256e823196aba1067dd5f7b9`（= 快照基线）。
- [x] 词头存在性核对（`newcheck.txt` 只读查询）：在库 `government / ice-cream / abandon`；不在库（可作新词）`serendipity / ubiquitous / quintessential / perspicacious / zephyr / quokka / wobble / blorptastic / flibbertigibbet / kerfuffle / malarkey / doodle / frolic / gizmo / snicker / twirl / yodel`。
- [x] 夹具 CSV 推入 `/sdcard/Download/` 并核对 sha256（`push.log` / `push2.log`）：
  - `qa-nt12-import.csv` 262 B sha256 `0fd68b55899d53ef53e980c74238294a621d2ccec70261013b5854fa7c51d90e`（3 已存在 + 2 含数字词 + 1 空行）
  - `qa-nt12-import2.csv` 291 B sha256 `198775108e03f520fdea53fd8bc4825471422d9d40fed4ffe63eb81b5bd17243`（3 已存在 + 2 新增 + 1 空行）
  - `qa-nt12-import3.csv` 93 B sha256 `1ef028f401a5064622acf60d770d461c5ed66291db0c500df45a142071245879`（2 全新增）
  - 三份均在设备侧 `sha256sum` 复核一致。

---

## 1. 阶段 A — 导入预览（SAF，`import.log` 12:16–12:17 / `import2.log` 12:19–12:21）

路径：feed 顶栏「导入词本」（cd，[913,138]）→ 系统 DocumentsUI 打开即落在 **Downloads**（`text="Downloads"` / `"Files in Downloads"`，`s1-saf-open.nodes.txt`）→ 列表直接可见 CSV 行，点击行即选入（**未遇 adb 导航摩擦**，三轮均在 loop 1 选中）→ 应用弹「导入词本」预览对话框。

| 轮次 | 夹具 | 证据节点（`.nodes.txt`）+ png | 预览原文（uiautomator，`&#10;` 为换行） |
| --- | --- | --- | --- |
| 1 | `qa-nt12-import.csv` | `c1-import-preview`（png: c1） | 标题「导入词本」；`qa-nt12-import.csv · CSV`；**「识别到 3 个单词，跳过 3 行&#10;3 个已在词库中，只补空字段、不覆盖已有内容；其余 0 个为新增。」**；样例 3 行 `government / 政府；内阁`、`ice-cream / 冰淇淋的；乳白色的`、`abandon / 放弃`；EditText 词本名称默认 `qa-nt12-import`；「导入后可在词库列表中随时切换」；「取消」[613,1698][691,1753]、「导入」[795,1698][873,1753] |
| 2 | `qa-nt12-import2.csv` | `d1-import-preview-mixed`（png: d1） | `qa-nt12-import2.csv · CSV`；**「识别到 5 个单词，跳过 1 行&#10;3 个已在词库中，只补空字段、不覆盖已有内容；其余 2 个为新增。」**；词本名称默认 `qa-nt12-import2`；「取消」[613,1698][691,1753] |
| 3 | `qa-nt12-import3.csv` | `d2-import-preview-allnew`（png: d2） | `qa-nt12-import3.csv · CSV`；**「识别到 2 个单词&#10;全部为新增词条。」**；样例行 `kerfuffle / 小骚动（NT-12 新增）`、`doodle / 涂鸦（NT-12 新增）`；词本名称默认 `qa-nt12-import3`；「取消」[613,1603][691,1658] |

- 每轮预览后点「取消」→ 回到 feed：`after-cancel: previewText=0 feedTop=1`（`c2-after-cancel` / `d1-…-after-cancel` / `d2-…-after-cancel` 的 `.nodes.txt`）。
- 取消后 DB 计数（`c3-db-after.txt` / `d3-db-after.txt` / `d5-db-after-screens.txt`，三次完全一致且 = 基线）：`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0 spell_log=0 word_tags=0`；`lexicon=7826 banks=4 bank_words=19158`；`zephyr=0 quokka=0 kerfuffle=0 doodle=0`（确认未落库）。
- logcat：`import-logcat.txt` / `import2-logcat.txt` `FATAL EXCEPTION`=0（`fatal-check.txt`）。
- **CSV1「跳过 3 行」说明（非缺陷）**：`qa-nt12-alpha` / `qa-nt12-beta` 含数字，`WordImporter.isPlausibleWord`（`WordImporter.kt:314-319`，仅允许字母/`-`/`'`/空格/`.`，首字符须为字母）判为不可信词头丢弃；另 1 行为空词头行。合计跳过 3 行 = 2 数字词 + 1 空行，与预览一致。该轮作为「已存在分支（其余 0 个为新增）」截图保留；第 2/3 轮改用纯字母新词（zephyr / quokka / kerfuffle / doodle，先经 `newcheck.txt` 确认不在库）覆盖「混合」与「全新增」分支。

---

## 2. 阶段 B — 抽屉本体（`screens.log` 12:21–12:29）

| 步骤 | 证据节点 + png | 关键节点读数（原文） |
| --- | --- | --- |
| 打开抽屉（顶栏 cd「打开词库与设置」[83,138]） | `e0-drawer-top`（png: e0-drawer-top） | 「词忆 ciyi」「离线 · 间隔重复 · 上下滑动」；「设置」；分组 cd「词库 分组，已展开」：四级「3846 词 · 核心 1072 · 已学 0」、六级「5434 词 · 核心 1121 · 已学 0」、考研「4800 词 · 核心 1165 · 已学 0」、雅思「5078 词 · 核心 1112 · 已学 0」；「导入自定义词本 / CSV / JSON / TXT / APKG」「导入模板与字段说明 / 查看模板内容」；分组 cd「学习工具 分组，已展开」（首屏底部可见分组头） |
| 抽屉上滑 1 次 | `e0-drawer`（png: e0-drawer） | 学习工具条目：学习统计、徽章墙、搜索词条、拼写练习、自主小测（[155,2115][311,2181]） |
| 抽屉上滑 2 次 | `e0-drawer2`（png: e0-drawer2） | 卡片夹、**智能集合**（[155,1346][311,1412]，副标题「到期 · 薄弱 · 最近出错 · 新词 · 回炉 · 多义」）、难词处理、学习记录 |

---

## 3. 阶段 C — 自主小测出题页（`e1-quiz-picker`）

- 抽屉「自主小测」→ 页头「自主小测」；搜索框「搜索单词或释义」；「出题方式」4 chips（View+TextView，cd 同名）：**看词回忆** [55,1031][335,1163]、**听音回忆** [357,1031][637,1163]、**例句挖空** [659,1031][939,1163]、**口语回忆** [55,1163][335,1295]；「开始小测（0）」[121,1367][374,1422]。
- 未选任何词/方式时点 BACK 直接回 feed（`after quiz back: feedTop=1 drawer=0`），无确认弹窗。
- 备注：本屏未出现 TTS 降级提示（选「听音回忆」后才出现，已由 H-05 `a2-quiz-picker-listen.nodes.txt` 覆盖）。

---

## 4. 阶段 D — 智能集合六卡 + 集合词表页（`e2-collections` / `e3-collection-words`）

### 4.1 智能集合列表（页头「智能集合」，副标题「四级 · 按学习状态自动归拢」）

| 卡片（cd） | 点击态 | hint 原文 | png |
| --- | --- | --- | --- |
| 今日到期：0 词 | clickable=false（无「无」旁路） | 已学过、现在到复习点的词。 | e2-collections |
| 薄弱难词：0 词 | false | 累计遗忘 8 次以上的词。 | 同上 |
| 最近出错：0 词 | false | 最近 7 天内答错过一次的词。 | 同上 |
| **新入待学：1072 词** | **true** | 已进词库但还没开始学的词。 | 同上 |
| 阅读回炉：0 词 | false | 间隔已满 21 天且现在到期的熟词，适合回炉精读。 | 同上 |
| 多义待巩固：0 词 | false | 有 2 个及以上义项、但还没学牢（未学完或已遗忘 2 次）的词。 | 同上 |

- 底部说明：「集合内容随时变化，不复制词条、不影响复习排期；点开可逐个查看或直接跳详情。」
- 计数口径与基线一致：基线 `progress=0 review_log=0`，故到期/薄弱/最近出错/回炉/多义均为 0；仅「新入待学」1072（= 四级「核心 1072」且未开始学）。四个 0 计数卡渲染「无」且不可点。
- 证据：`e2-collections.nodes.txt`（png: e2-collections）；重复采集 `e2c-collections-now.nodes.txt` 数值一致。

### 4.2 集合词表页（点开「新入待学」卡片中心 540,953）

- 页头「新入待学」+ 副标题「已进词库但还没开始学的词。」；**「共 1072 个，仅列前 400 个；用搜索可进一步缩小范围。」**（[61,239][808,305]，COLLECTION_DISPLAY_CAP=400）。
- 词条行（cd「打开 <词>」+ 词头 + 释义）：`abandon / v. 放弃；抛弃；遗弃`、`ability / n. 能力；才能；天赋`、`absence`、`absolutely`、`absorb`、`abstract`、`abundant`、`academic`、`accelerate`…（词头序）。
- 返回：BACK 直接回 feed（`after card back: collections=0 feedTop=1`，`e4-after-back.nodes.txt`）；未进入多选态，无 BatchUndoBar。
- 证据：`e3-collection-words.nodes.txt`（png: e3-collection-words）；`e4-after-back.nodes.txt`（png: e4-after-back）。

---

## 5. QA 侧偏离与非缺陷观察

1. **CSV1 数字词被跳过**：`qa-nt12-alpha` / `qa-nt12-beta` 触发 `isPlausibleWord` 数字拒绝规则 → 预览「跳过 3 行」，非缺陷；已用第 2/3 轮纯字母新词补齐「混合」「全新增」两分支，并保留 CSV1 作为「全已存在」分支证据。
2. **e3 首次/二次点击未命中**：`screens2` 的 awk 字段下标写错把卡片中心算到 (552,431)（卡片间缝隙）；`screens3` 误用整份单行 XML 解析 bounds 得到错误坐标。两次落空均未改变应用状态，失败截图 `fail-collection-words*.png` 留工作目录（未归档）；`screens4` 修正后 1s 内进入词表页。纯 QA 工装问题，与应用无关。
3. **抽屉学习工具条目在首屏视口下方**：需上滑 1–2 次才见（1080×2340）；`e0-drawer-top / e0-drawer / e0-drawer2` 三段覆盖。
4. **设备侧 DB 文件字节在实验期间变化**：App 启动/查询后 `ciyi.db` / `-wal` / `-shm` 哈希偏离基线（`d4-fingerprint.txt`、`d6-device-before-restore.sha256`），但三次逻辑计数全部 = 基线（`c3/d3/d5`），`zephyr/quokka/kerfuffle/doodle=0` 未落库；`sop.sh restore` 后 7 文件逐字节还原（见 §6）。

---

## 6. 收尾与还原（`wrapup.log` / `after-restore.sha256` / `post-final.txt` / `cmd.log`）

- [x] `sop.sh restore NT-12`：`restorecon_ok`；**`restore verified: 7 files identical`**；`restore-diff.txt` 为空（0 字节）。
- [x] 清理 `/sdcard` 夹具：`su 0 rm -f /sdcard/ui.xml /sdcard/Download/qa-nt12-import*.csv`；清理后 `sdcard_qa_left=0:0`。
- [x] `sop.sh finalize NT-12 --rooted`：`[ok] 收尾完成`（force-stop + unroot + 清 `/data/local/tmp/qa_*` + `logcat -c`）。
- [x] 终态（`post-final.txt`）：`shell_uid=2000`；`date=Sun Dec 20 04:29:48 GMT 2026`；`tz=GMT`；`auto_time=1 auto_time_zone=1`；`ciyi_pid=`（空，已 force-stop）；`tmp_qa_left=0`；`download_qa_left=0`；`sdcard_ui_left=0`。
- [x] 全程 `FATAL EXCEPTION` 命中 0（5 份 logcat：`import-logcat` / `import2-logcat` / `screens-logcat` / `screens3-logcat` / `screens4-logcat`，见 `fatal-check.txt`）；未见 `ANR in com.ciyi.app`。

---

## 7. not-run / 未覆盖面与残余风险

- **点「导入」确认后的落库**（新建词本、词条入 `lexicon`/`bank_words`、重复词补空字段合并、撤销条）：本轮只取预览 + 取消路径，未在设备上点「导入」；由 JVM 单测与 NR-06/其他轮次覆盖，本记录不宣称设备端落库已验证。
- **非 CSV 格式设备端预览**（JSON/TSV/TXT/APKG、超大文件「导入文件过大，已拒绝读取」、空结果「未识别到有效单词，请检查格式」）：未取。
- **真机 SAF**（不同厂商 DocumentsUI 文案/路径差异）：未取（D6 真机暂缓）。
- **集合词表页长列表滚动/多选态/BatchUndoBar、集合搜索**：未取。
- 建议跟踪表 NT-12 回填口径：**verified（渲染截图：导入预览三文案 + 抽屉内 quiz/集合页）；仍 not-run：确认导入落库、非 CSV 格式与异常分支、集合多选、真机**。

---

## 8. 证据清单

- 仓库内文本证据：`qa/evidence/sim-20261220/NT-12/`（`preflight.txt`、`base-files.sha256`、`base.tar.sha256`、`base.ls.txt`、`base.meta`、`baseline-db.txt`、`base-prefs.xml`、`newcheck.txt`、`qa-nt12-import{,2,3}.csv`、`push.log`、`push2.log`、`import.log`、`import2.log`、`screens.log`、`c1/c2/c3`、`d1/d2/d3`、`e0-drawer-top/e0-drawer/e0-drawer2/e1/e2/e3/e4` 的 `.nodes.txt`、`d4-fingerprint.txt`、`d5-db-after-screens.txt`、`d6-device-before-restore.sha256`、`wrapup.log`、`post-final.txt`、`after-restore.sha256`、`restore-diff.txt`、`cmd.log`、`fatal-check.txt`、`setup.log`、`result.md`）。
- 仓库外大文件（`A:\projects\ciyi_qa_work\sim-20261220\NT-12\`）：截图 png（s1/s2、c1/c2、d1×3、d2×3、e0×3、e1、e2、e2c、e3、e4、fail-*）、完整 XML dump（`*.txt` 非 nodes）、logcat 全文（5 份）、`base.tar`、`base.tar.sha256`。
