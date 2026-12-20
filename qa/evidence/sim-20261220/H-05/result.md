# H-05 执行记录 · quiz 屏（听音/挖空）渲染截图 + 连字符键盘渲染截图

> 状态：**已执行（部分 not-run：听音实际音频）**。2026-12-20，1.28.5(82) @ `A:\projects\ciyi` 工作树（HEAD `a831b58`，preflight 时 `versionName=1.28.5 versionCode=82`），emulator-5554 / AVD `ciyi_test`，Android 15 / SDK 35，1080×2340 / 440dpi，TZ GMT，root 通道（`adb root`）。
> **判定（QA 自评，待项目管理员评审）**：**通过**（渲染类补证）。
> - quiz 屏（听音/挖空）渲染：picker → 选题 → 题面 → 揭示自评全链路截图 + 节点读数已取；听音模式在无 TTS 引擎设备上按设计降级（浅灰提示，不显示单词、无「播放读音」按钮）；挖空模式例句挖空句、空位 `____`、揭示后释义自评正常。`FATAL EXCEPTION` 命中 0。
> - 连字符键盘渲染：拼写页应用内键盘 4 行字母 + 底行「删除 / `-` / 空格 / 检查」完整入镜；`-` 键可输入、格子第 4 格 `字符 -`，逐键输入 `ice-cream` → 检查 → 界面「拼对了」、9 格全部标「正确」、DB `correct=true`。`FATAL EXCEPTION` 命中 0。
> - **not-run**：听音模式实际音频播放（模拟器无离线朗读引擎，需 TTS 引擎/真机）；余见 §4。
> 任务来源：PM seq=350 Q2「H-05 quiz 屏（听音/挖空）渲染截图 + 连字符键盘渲染截图补取（听音实际音频 not-run）」。
> 工作目录（大文件/截图 png/logcat 全文）：`A:\projects\ciyi_qa_work\sim-20261220\H-05\`；仓库内文本证据副本：`qa/evidence/sim-20261220/H-05/`（本文件同目录；`MANIFEST.sha256` 已更新）。

---

## 0. 前置与基线（`preflight.txt` / `base-files.sha256` / `cmd.log`）

- [x] `sop.sh preflight H-05`（12-20 11:59:58 +08）：emulator-5554 / AVD `ciyi_test`；Android 15 / SDK 35；1080×2340 / 440dpi；TZ GMT；`versionName=1.28.5 versionCode=82` targetSdk 37；base.apk sha256 `36d1b363da78c30b637b257e44b32227ae73c8d0f6f305d2dd510599353612cf` = expected，`match=YES`；`adb root` 生效（uid=0）。
- [x] `sop.sh snapshot H-05`：`base.tar` 7,778,816 B，sha256 `f4acdad6b3ac355853cdaf7dd2c3cbc06d908454c0b057a19e5ccce5d198f70c`；7 个文件（`base-files.sha256`：ciyi.db / -shm / -wal / 3×backups json.gz / shared_prefs/ciyi_prefs.xml）。
- [x] 基线 DB 计数（`inject-attempt1.log` 注入前）：`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0 spell_log=0`。
- [x] 基线 spell 断点行（`inject-before-attempt1.txt`）：`{"key":"f6f17f0f-48c7-4208-8255-015e0705c1e0","words":[],...}`（空队列）。
- [x] 夹具词（`inject-attempt1.log` 只读查询）：`3834 | bank=1 | ice-cream | pos=adj. | meaning=冰淇淋的；乳白色的 | phonetic=/ˈaiskriːm/ | example=`（example 为空 → 不适合挖空；挖空轮改用 `government`）。
- [x] 环境提示：preflight 时焦点为系统 ANR 弹窗 `Application Not Responding: com.android.systemui`；脚本检测 `isn't responding` 点「Wait」关闭后继续（`quiz.log` 第 2–3 行）。运行期间未复现影响本轮的 ANR。

---

## 1. 阶段 A — quiz 屏（听音 / 挖空）渲染取证（只读，不改 DB；`quiz.log` 12:01:44–12:04:46）

> 全程仅 UI 操作（抽屉 → 自主小测 → 搜索选词 → 小测 → 离开小测确认），未向 DB 写入夹具；结果文件：`a2`–`a8` 的 `.nodes.txt`，截图 png 位于工作目录。

### 1.1 听音回忆（LISTEN）

| 步骤 | 证据文件 | 关键节点读数（uiautomator，原文） |
| --- | --- | --- |
| 选词页（已点「听音回忆」chip） | `a2-quiz-picker-listen.nodes.txt`（png: a2） | 「自主小测」「不计时 · 不改复习排期」「给自己一轮安静的回忆」「选 1–20 个词，先回忆释义，再揭示答案并自评。小测不计入每日目标、里程碑或学习记录；离开页面或应用进程结束后，本轮内容不保留。」「选词范围：全部词库」「搜索单词或释义」「出题方式」+ chips「看词回忆 / 听音回忆 / 例句挖空 / 口语回忆」；**「本设备无离线朗读引擎，听音模式暂不可用。」**（[55,1312][755,1378]）；「开始小测（0）」「查看已选（0）」「输入关键词，或从卡片夹选择。」 |
| 搜索 `government` 并选 1 词 | `a3-picker-listen-picked.nodes.txt`（png: a3） | EditText `government`；「2 条候选 · 最多显示 80 条，可搜索缩小范围」；候选行 cd「选择 government」「选择 governments」；「开始小测（1）」「查看已选（1）」；TTS 降级提示仍在（[55,1312][755,1378]） |
| 开始小测 → 题面（未揭示） | `a4-quiz-listen-hint.nodes.txt`（png: a4） | 「第 1 / 1 词」「**听读音，回忆是哪个词**」「本设备无离线朗读引擎，听音模式暂不可用。」「先在心里回忆释义，准备好再看答案。」「看释义」「跳过此词」；**无单词文本（hasHeadwordText=0）、无「播放读音」按钮（hasPlayBtn=0）** |
| 点「看释义」→ 揭示自评 | `a5-quiz-listen-revealed.nodes.txt`（png: a5） | 「第 1 / 1 词」「government」「n.」「对照释义」「政府；内阁」「按揭示前的回忆自评，不代表已掌握。」「想起了」「还需练习」「跳过此词」 |
| 返回（确认离开小测） | `a8-feed-after.nodes.txt`（png: a8） | 回到 feed（顶栏「打开词库与设置」可见） |

### 1.2 例句挖空（CLOZE）

| 步骤 | 证据文件 | 关键节点读数（uiautomator，原文） |
| --- | --- | --- |
| 选词页（已点「例句挖空」chip）并选 `government` | `a6a-picker-cloze-picked.nodes.txt`（png: a6a） | 「开始小测（1）」「查看已选（1）」；候选行 cd「选择 government」「选择 governments」；CLOZE 选中时无 TTS 降级提示行 |
| 开始小测 → 题面（未揭示） | `a6-quiz-cloze-hint.nodes.txt`（png: a6） | 「第 1 / 1 词」「**根据例句回忆被挖空的词**」；句 `Why does the US ____ let people have guns?`（cd「例句挖空提示」，[66,498][1014,674]）；「先在心里回忆释义，准备好再看答案。」「看释义」「跳过此词」；**无单词文本（hasHeadwordText=0）** |
| 点「看释义」→ 揭示自评 | `a7-quiz-cloze-revealed.nodes.txt`（png: a7） | 「第 1 / 1 词」「government」「n.」「对照释义」「政府；内阁」「按揭示前的回忆自评，不代表已掌握。」「想起了」「还需练习」「跳过此词」（与听音揭示页同构） |
| 返回（确认离开小测） | `quiz.log` | 「离开小测」→ 1s 内回到 feed |

### 1.3 阶段 A 结论
- 听音/挖空两种出题方式的 picker、题面、揭示自评三态渲染与文案均符合源码设计（`RecallQuizScreen.kt` / `RecallQuiz.kt`）；挖空句经 `ClozeDeletion` 将整词替换为 `____`（`government` → 句中原位空位）。
- **听音实际音频：not-run** —— 模拟器无离线朗读引擎，应用按设计走降级分支：picker 与题面均显示「本设备无离线朗读引擎，听音模式暂不可用。」，题面只有提示语 + 看释义/跳过此词，不显示单词也不给「播放读音」按钮（不泄题）。
- logcat（`quiz-logcat.txt` 922 行，仓库外）：`FATAL EXCEPTION` 0、`ANR in com.ciyi.app` 0、`Process: com.ciyi.app` 0（`fatal-check.txt`）。

---

## 2. 阶段 B — 连字符键盘渲染 + `ice-cream` 逐键拼对（夹具注入，快照后执行）

### 2.1 夹具注入（`inject-attempt1.log` / `inject-update.sql`）
- 操作：force-stop 后，将 `study_resume` 的 `scope='spell/1/-1/true/true'` 行 state 整体替换为单词 `[[3834,1]]`（ice-cream）：
  `{"key":"0a050000-0000-4000-8000-000000000001","words":[[3834,1]],"index":0,"input":"","checked":false,"correct":false,"revealed":false,"attempt":0,"errors":[],"elapsedMs":0,"summary":false}`
- 结果：`changes=1`；`PRAGMA integrity_check` = `ok`；注入前后 DB 计数一致（`progress=0 review_log=0 learning_events=1 undo_stack=0 study_resume=4 learning_meta=0 spell_log=0`）。
- 偏离记录：首次 `adb push` 用 MSYS 风格路径 `/a/...` 报 `cannot stat … No such file or directory`（adb.exe 为 Windows 程序），改用 `A:/projects/ciyi_qa_work/sim-20261220/H-05/inject-update.sql` 后成功；失败的那次未改动 DB（注入前读数见 `inject-attempt1.log`）。

### 2.2 第 1 次尝试（操作偏差，留档 `spell.log` / `b2-spell-typed.*` / `b3-spell-checked.*` / `attempt1-db.txt`）
- 现象：按初始 dump 坐标逐键输入 `i c e - c r e a m`，第 9 键「字母 m」点 (841,1955) 后实际输入为 `ice-creaz`；点「检查」→ 界面显示「正确拼写  ice-cream」「可以继续下一词」（未拼对提示），DB state `input="ice-creaz" checked=true correct=false attempt=1 errors=[3834] elapsedMs=38014`，`spell_log` 1 行（`…/0/0 | 3834 | 1 | correct=0 | elapsed=38014`）。
- 原因定位（QA 侧）：默认 `spell_show_length=false`，格子 `slots = max(8, typed+1)`；输入到第 8 字符 `ice-crea` 时 slots 8→9，格子由 1 行变 2 行，键盘整体**下移 138px**（`b4` vs `b1`：row1 y 1427→1565）——原坐标 (841,1955) 在新布局落在 row3「字母 z」[772,1873][911,2005] 上。**属 QA 点按坐标未随布局刷新，非应用缺陷**；该轮结果仍被应用如实判错并写 `spell_log(correct=0)`，行为正确。

### 2.3 第 2 次尝试（QA 夹具重复，留档 `spell2-conflict.log` / `b6c-save-conflict.nodes.txt`）
- 处置：留档后 `h05-inject.sh` 重新注入「干净」state（attempt 重置为 0）再跑；输入：`ice-cream` 拼对成功（`b4`/`b5` 读数一致）。
- 现象：点「检查」后未出现「拼对了」，界面切到降级面板：
  「拼写暂时不可用」「载入或保存未完成，练习已暂停。」**「拼写保存失败，已暂停练习：同一拼写记录存在冲突，操作已取消」**「重新载入已保存的位置」；DB state 仍为 `checked=false`，`spell_log` 仍 1 行。
- 原因：第 1 次尝试已写入 `attempt_key = 0a050000-…/0/0`（格式 `key/index/attempt`，attempt 0 起）；重注入把 attempt 重置回 0，重算同一 attempt_key → 唯一键冲突被保存层拒绝。**属 QA 夹具重复，非产品缺陷**；顺带观察到该冲突路径**不崩溃**、降级面板与「重新载入已保存的位置」出口均正常渲染（`FATAL EXCEPTION` 0）。

### 2.4 夹具修正 + 第 3 次干净拼对（`reset.log` / `spell2.log` / `b1,b4,b5,b6`）

**夹具修正（`reset.sql` / `reset.log`，12:11:14）**：`DELETE FROM spell_log WHERE attempt_key GLOB '0a050000-0000-4000-8000-000000000001/*'` → `del=1`；state 重置为 `attempt=0/input=""/errors=[]` → `upd=1`；`PRAGMA integrity_check`=`ok`；`spell_log=0`。

**干净重跑（12:11:23–12:12:38）**，逐键输入并重读布局：

| 步骤 | 证据文件 | 关键节点读数（原文） |
| --- | --- | --- |
| 进入拼写页（初态） | `b1-spell-initial.nodes.txt`（png: b1） | 「1 / 1」「拼写释义 冰淇淋的；乳白色的，长按拿起卡片」「adj.」「冰淇淋的；乳白色的」「/ˈaiskriːm/」「发音」；**单词文本不显示（headwordText=0）**；格子 8 个：`第 1 格，提示，未填`，`第 2..8 格，未检查，未填`；应用内键盘 4 行字母 `q w e r t y u` / `i o p a s d f` / `g h j k l z x` / `c v b n m`（cd「字母 x」）+ 底行「删除一个字母(删除)」「输入连字符(-)」「输入空格(空格)」「检查(检查)」；**`输入连字符` 键 bounds [234,2043][387,2175]**，`检查` [787,2043][1058,2175] |
| 逐键 `i c e - c r e a`（8 键） | `b4-spell-8typed.nodes.txt`（png: b4） | EditText `ice-crea`；`第 4 格，未检查，字符 -`、`第 8 格，未检查，字符 a`；**行尾连字符 glyph `‐`（U+2010）[980,988][994,1054]**；换行后 `第 9 格，未检查，未填` [493,1103][587,1224]；键盘下移 138px：`字母 q` [22,1565][161,1697] |
| 重读布局后点「字母 m」(841,2093) | `b5-spell-9typed.nodes.txt`（png: b5） | EditText `ice-cream`；`第 4 格，未检查，字符 -`、`第 9 格，未检查，字符 m` [438,1103][532,1224]、`第 10 格，未检查，未填`；行尾 `‐` 仍在 [980,988][994,1054] |
| 点「检查」(923,2195) | `b6-spell-correct.nodes.txt`（png: b6） | **「拼对了」**[72,1268][210,1334]；内容区「下一词」[105,1373][221,1428]；格子：`第 1 格，正确，字符 i` … `第 4 格，正确，字符 -` … `第 8 格，正确，字符 a`、`第 9 格，正确，字符 m` [493,1103][587,1224]；`正确拼写` 命中 0 |

**DB 终态（`db-final.txt` / `spell2.log`）**：
- `study_resume`：`{"key":"0a050000-0000-4000-8000-000000000001","words":[[3834,1]],"index":0,"input":"ice-cream","checked":true,"correct":true,"revealed":false,"attempt":1,"errors":[],"elapsedMs":45671,"summary":false}`
- `spell_log`：`spell_log_cnt=1`，`row=2|0a050000-0000-4000-8000-000000000001/0/0|3834|1|1|0|45671`（lexicon 3834 / bank 1 / correct=1 / revealed=0 / elapsed 45671 ms）
- 其余计数未变；logcat（`spell2-logcat.txt` 618 行，仓库外）`FATAL EXCEPTION` 0、`ANR in com.ciyi.app` 0（`fatal-check.txt`）。

### 2.5 阶段 B 结论
- 连字符键盘（含底行 `-` 键）渲染与输入、判定链路通过：`-` 键可输入、格子呈现 `字符 -`、逐键拼出 `ice-cream` 判对（`correct=true`），并验证了错误拼写（`ice-creaz`）被如实判错（第 1 次尝试留档）。`SpellCheck.normalize` 保留 `-`、`SpellKeyboard.accepts` 允许 `-` 的落盘行为与 JVM 逻辑一致。

---

## 3. 观察项（非阻断，供项目管理员/开发参考）

1. **拼写页长词布局下移（UX/布局观察）**：默认 `spell_show_length=false` 下输入到第 8 字符后格子由 1 行变 2 行，键盘整体下移 138px；`b4`/`b5` 底部操作行 bounds 被安全区折线截断为 [22,2181][223,2208] 等（仅剩顶部 27px 可点，实际点 (923,2195) 有效）；判定后反馈行加入再移 66px（`b6`），底部操作行完全出视口（`b6` dump 中无底行节点；内容列本身是 `verticalScroll`，可滚动到达；内容区「下一词」文字按钮仍可见可用）。建议开发评估是否在 9+ 字符/2 行格子时自动滚动或收窄键盘。
2. **拼写保存冲突守卫**：重复 `attempt_key` 时界面降级为「拼写暂时不可用 / 拼写保存失败，已暂停练习：同一拼写记录存在冲突，操作已取消」+「重新载入已保存的位置」，不崩溃（`b6c-save-conflict.nodes.txt`）。由 QA 夹具重复触发，说明幂等/冲突保护按设计生效。
3. **听音模式降级**：无 TTS 引擎设备上 picker 与题面均显示「本设备无离线朗读引擎，听音模式暂不可用。」，题面不露单词、无播放按钮（不泄题）。真实音频播放未验证（not-run）。
4. **系统 ANR 弹窗（环境侧）**：preflight 时存在 `Application Not Responding: com.android.systemui`；脚本点「Wait」关闭后本轮执行未受影响。

---

## 4. 未验证 / not-run 与残余风险

| 项 | 状态 | 说明 |
| --- | --- | --- |
| 听音模式实际音频（TTS 播放） | **not-run** | 模拟器无离线朗读引擎；需 TTS 引擎设备或真机。本轮只验证了无引擎降级 UI。 |
| 有 TTS 引擎时的「播放读音」按钮/自动朗读 | **not-run** | 同上，模拟器不可达。 |
| 连字符键盘在 `show_length=true`、横屏/小屏（compactHeight / 横向滚动字母行）、系统键盘模式下的渲染 | **not-run** | 本轮只取默认设置（隐藏长度 + 应用内键盘）+ 本机分辨率。 |
| 错拼后的「再拼一遍」（`spell_require_retry=true`）与自动下一词（`spell_auto_advance=true`）分支 | **not-run** | 非 H-05 范围；逻辑由 JVM 覆盖。 |
| 真机结论 | 不适用 | 本轮全部为 emulator-5554 本地模拟器证据，不等同真机结论。 |

---

## 5. 收尾（`wrapup.log` / `after-restore.sha256` / `restore-diff.txt` / `post-final.txt`）

- [x] `sop.sh restore H-05`：`restore verified: 7 files identical`（`restore-diff.txt` 为空；`after-restore.sha256` 与 `base-files.sha256` 一致），`restore_exit=0`。
- [x] `sop.sh finalize H-05 --rooted`：force-stop + unroot + 清 `/data/local/tmp/qa_*` + 清 `/sdcard/Download/qa-bad-*.json` + `logcat -c`，`finalize_exit=0`。
- [x] 收尾后核对（`post-final.txt`，12:13:11）：`shell_uid=2000`（已 unroot）、`date=Sun Dec 20 04:13:11 GMT 2026`、`tz=GMT`、`auto_time=1 auto_time_zone=1`、`ciyi_pid=[]`、`tmp_qa_left=0`、`download_qa_left=0`。
- [x] 纪律：只绑 emulator-5554；未改源码/测试；未 commit/push；DB 夹具注入仅限 `study_resume` spell 行（+ 清理 QA 自造的 `spell_log` 重复行），已由 `base.tar` 逐字节还原覆盖。

---

## 6. 证据清单（仓库内，`qa/evidence/sim-20261220/H-05/`）

- 前置/收尾：`preflight.txt`、`base-files.sha256`、`base.ls.txt`、`base.meta`、`after-restore.sha256`、`restore-diff.txt`、`cmd.log`、`wrapup.log`、`post-final.txt`、`db-final.txt`、`fatal-check.txt`
- 基线探索：`explore.txt`、`explore-prefs.xml`
- 阶段 A：`quiz.log`、`a2-quiz-picker-listen.nodes.txt`、`a3-picker-listen-picked.nodes.txt`、`a4-quiz-listen-hint.nodes.txt`、`a5-quiz-listen-revealed.nodes.txt`、`a6-quiz-cloze-hint.nodes.txt`、`a6a-picker-cloze-picked.nodes.txt`、`a7-quiz-cloze-revealed.nodes.txt`、`a8-feed-after.nodes.txt`
- 阶段 B：`inject-attempt1.log`、`inject-before-attempt1.txt`、`inject-after-attempt1.txt`、`inject-update.sql`、`inject.log`、`inject-before.txt`、`inject-after.txt`、`attempt1-db.txt`、`spell.log`、`b1-spell-initial.nodes.txt`、`b2-spell-typed.nodes.txt`、`b3-spell-checked.nodes.txt`、`reset.log`、`reset-before.txt`、`reset-after.txt`、`reset.sql`、`spell2-conflict.log`、`b6c-save-conflict.nodes.txt`、`spell2.log`、`b4-spell-8typed.nodes.txt`、`b5-spell-9typed.nodes.txt`、`b6-spell-correct.nodes.txt`
- 仓库外大文件（`A:\projects\ciyi_qa_work\sim-20261220\H-05\`）：`base.tar`、全部 XML 全文 dump（`a2`…`a8`、`b1`…`b6`、`b6c`）、截图 png（a2/a3/a4/a5/a6/a6a/a7/b1/b2/b3/b4/b5/b6/b6c）、logcat 全文（`quiz-logcat.txt` / `spell-logcat.txt` / `spell2-logcat.txt`）。
