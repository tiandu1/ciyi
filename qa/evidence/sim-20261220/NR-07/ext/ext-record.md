# NR-07-EXT（DF-02 设备侧可达性实证）执行记录

- 执行人：测试验收工程师（QA）｜宿主机时间：2026-12-20 07:18–07:33 +0800（设备墙钟 2026-12-19 23:18–23:33 GMT；设备时区/时钟在 NR-08 前未改）
- 设备：emulator-5554 / AVD `ciyi_test` / Android 15（SDK 35）/ 1080×2340 @440dpi
- APK：`com.ciyi.app` versionName 1.28.2 / versionCode 79（源码基线 `8eabdfc`；本轮未换包）
- 取证通道：A（release + `adb -s emulator-5554 root` / `su 0`）
- 目的与口径：`qa/模拟器补证runbook.md` §3.4「附加 NR-07-EXT」；`expectations.md` §4（四件事 ①–④）
- 前置状态：NR-07 B 部分 B3 结束态（algo=SM2 / prog=5 / sw=54 / rev=6 / undo=6），`currentBank`=四级；`word_tags` 空表；`learning_meta` 仅 `algorithm=SM2`；`undo_stack`=6；banks=5；lexicon=7829；progress=5 行（lex 1/2/6/7/8）

---

## ① 批量操作后：`last_batch_undo` 与撤销提示条

**UI 操作（全部经 uiautomator dump 节点文本/坐标驱动）**
1. 抽屉 →「智能集合」→「新入待学：1069 词」卡（四级 · 当前词库）→ 集合词表页（`01-collections.xml`、`02-collection-words.xml`）。
2. 长按 `abandon` 行进入多选 → 点选 `ability` → 顶栏「已选 2 个」+ 底部操作栏「已选 2 个词 / 加标签 / 移标签 / 放入夹 / 移夹 / 标已掌握 / 重置进度 / 移出库」（`05-selected2.xml`）。
3. 点「加标签」→ 对话框「添加标签到 2 个词」→ 点「标签名」输入 `qatag` → 点「确定」。
4. 结果页出现 **BatchUndoBar：「已加标签 2 个词」+「撤销」+「×」**（`06-after-addtag.png`、`07-after-addtag.xml`，提示条节点 `Text "已加标签 2 个词" [61,442][699,508]`，`撤销` [740,448][818,503]）。

**DB 只读查询（`08-after-batch-db.txt`）**

| 查询 | 结果 |
| --- | --- |
| `SELECT lexicon_id\|\|'\|'\|\|tag FROM word_tags ORDER BY lexicon_id,tag` | `358\|qatag`、`889\|qatag`（2 行；abandon=889、ability=358） |
| `SELECT key,length(value) FROM learning_meta WHERE key='last_batch_undo'` | **`last_batch_undo\|88`**（存在） |
| `SELECT value FROM learning_meta WHERE key='last_batch_undo'` | `{"kind":"TAG_ADD","items":[{"id":889,"had":false},{"id":358,"had":false}],"tag":"qatag"}` |
| `SELECT count(*) FROM undo_stack` | 6（评分撤销栈不受批量操作影响，未变） |
| `SELECT key\|\|'\|'\|\|length(value) FROM learning_meta ORDER BY key` | `algorithm\|3`、`last_batch_undo\|88` |

→ **① 结论：批量操作后 `last_batch_undo` 存在（88 B），界面撤销提示条出现。**

---

## 可达性探针（为什么不是「直接点抽屉/设置」）

- **预期外发现**：智能集合页是 `ModalNavigationDrawer` 之上的同级覆盖层（`AppRoot.kt:194-197` 注释与 `:397-403` `screen == "smart-collections"` 的 `when` 分支），**抽屉手势不在这一层**。
  - 实测：在集合词表页做边缘右滑 `input swipe 5 1200 800 1200 250` → 未出现抽屉节点 `Close navigation menu`，事件被词表行消费，进入「词条详情 absolutely」（第一次，未单独留存 dump）；恢复后同手势复现 →「词条详情 absorb」（`18-edge-swipe-on-collection.xml`）。
  - 静态对照：`ModalNavigationDrawer(gesturesEnabled = screen != "quiz" && !vm.setupGuideVisible)` 只包住 feed/spelling 内容（`AppRoot.kt:199-297`）；集合页在 `Box` 里叠加于其上。
- 因此进入设置/恢复的 UI 路径只有两条，本次走**内存 hint 保留最久的那条**：
  - (A) 系统返回键：`BackHandler` 的 `screen != "feed" -> screen = "feed"`（`AppRoot.kt:187`）——**不调用** `vm.closeCollection()`，`batchUndoHint` 仍在 VM 里；再到 feed → 抽屉「设置」→ 设置页「从备份恢复」。本次采用。
  - (B) 点集合页头「返回」→ `vm.closeCollection()`（`MainViewModel.kt:1465-1470`）→ 直接清 `batchUndoHint = null`；且抽屉「智能集合」入口 `onOpenSmartCollections = { vm.closeCollection(); screen = "smart-collections" }`（`AppRoot.kt:240`）同样先清 hint。
- 执行记录：keyevent 4 → feed（`09-after-sysback-feed.xml`，四级词卡 `part`）；抽屉 → 顶部「设置」→ 设置页滚动 → 展开「备份与换机」组 →「从备份恢复」。

---

## ② REPLACE 恢复（不点撤销）

1. 系统文件选择器（Downloads）选 `qa-good-v13.json`（`android:id/title` 文本定位，中心 350,1374）。
2. 恢复预览对话框（`10-restore-dialog.xml` / `10-restore-dialog.png`）：标题「从备份恢复」；`qa-good-v13.json`；**「4 个词库 · 7826 个单词」**；「0 条学习进度 · 0 条复习记录」；「导出时间 2026-12-19 20:54」；「本机有 1 个未完成会话（刷卡 80 张）。恢复后这些进度会放弃，从队首重新开始。」；「0 条个人内容 · 0 个合并冲突」；按钮 取消/替换全部/合并导入。
3. 点「替换全部」→ 二次确认「替换全部数据？」（`11-confirm-replace.xml` / `11-confirm-replace.png`）→ 点「确认替换」（host 单调时钟 `1797722965542` ms）。
4. 恢复后 DB（`13-after-replace-db.txt`，07:30:35）：

| 查询 | 恢复后 |
| --- | --- |
| `banks` | 6\|四级\|3846、7\|六级\|5434、8\|考研\|4800、9\|雅思\|5078（id 由 1–5 变为 6–9，内容重建自备份） |
| `SELECT count(*) FROM lexicon` | 7826（id 范围 7830..15655；`sqlite_sequence.lexicon=15655`、`banks=9`，**AUTOINCREMENT 未复用旧 id**） |
| `progress` | 0 行 |
| `word_tags` | 0 行（备份 `word_tags:[]`，REPLACE 清表后为空） |
| `undo_stack` | **0**（评分撤销栈已被 restore 清空，符合预期） |
| `learning_meta` | `algorithm\|3`（SM2）、**`last_batch_undo\|88`（仍在，值与 ① 完全相同）** |
| `SELECT value FROM learning_meta WHERE key='last_batch_undo'` | `{"kind":"TAG_ADD","items":[{"id":889,"had":false},{"id":358,"had":false}],"tag":"qatag"}` |

→ **② 结论：REPLACE 恢复成功后 `last_batch_undo` 仍在（length=88，stale 快照）；`undo_stack` 清空符合预期。DF-02 的「数据层残留」在设备上复现。**

恢复成功提示观察（非判定依据）：在设置页执行恢复时，`vm.message`「已恢复：新增 …」只由 FeedScreen 底部 message 通道渲染（`FeedScreen.kt:454-460`，2 s 后 `clearMessage`），且 `feedHiddenFromAccessibility` 时 FeedScreen 语义被 `clearAndSetSemantics` 清掉（`AppRoot.kt:195-196,260`）；轮询 12 次（1 s 间隔）未在设置页 dump 到「已恢复」文本。恢复成功以 DB 读数 + 后续界面（集合页 1072 词）判定。此现象与 1.28.4(81)「设置页恢复失败反馈」修复同域，仅作观察记录。

---

## ③ 恢复后界面是否仍显示批量撤销提示条

逐屏 dump + grep（关键词 `已加标签`/`撤销`/`×`）：

| 界面 | 证据 | 命中数 |
| --- | --- | --- |
| 设置页（恢复完成处，仍停留） | `14-after-replace-settings.xml` | 0 |
| feed（系统返回，四级词卡 `government`） | `15-after-replace-feed.xml` / `15-after-replace-feed.png` | 0 |
| 抽屉 →「智能集合」列表（`新入待学：1072 词`，恢复后四级） | `16-collections-restored.xml` | （列表页不渲染提示条） |
| 点开「新入待学」→ 集合词表页（abandon/ability/absence…） | `17-collection-words-after-restore.xml` / `17-collection-words-after-restore.png` | **0** |

→ **③ 结论：恢复后任何界面都不再显示批量撤销提示条（不可见、不可点）。**
（根因：`BatchUndoBar` 仅在 `CollectionWords` 渲染（`ExtrasScreens.kt:1467-1468`）；恢复入口只在 feed/settings 页，那两页没有渲染槽位；再进集合必经抽屉「智能集合」入口 → `vm.closeCollection()` 已把 `batchUndoHint` 置 null。即便走系统返回键保留了内存 hint，也到不了集合词表页。）

---

## ④ 若可点：点「撤销」的文案与前后快照

**未执行**：UI 不可达，没有可点的「撤销」按钮（见 ③ 逐屏 dump 命中 0）。未对 DB 做任何手工改写去模拟点击。

补充静态/只读分析（说明「即便可点，本次后果」）：
- 恢复后 stale 槽 `items=[889,358]` 在恢复库中**无命中**：`SELECT count(*) FROM lexicon WHERE id IN (358,889)` = 0（`19-idmap-after-replace.txt`；恢复后 abandon=8713、ability=8181，lexicon id 从 7830 起、AUTOINCREMENT 未复用被删 id）。
- 该槽 kind 为 `TAG_ADD`，`BatchEditStore.undoLast()` 对其只做 `DELETE FROM word_tags WHERE lexicon_id=? AND tag=?`（且 `reverted++` 无条件计数）→ 在 `word_tags` 为空、id 无命中的恢复库上实际删 0 行。
- 若旧槽是 `RESET_PROGRESS`/`MARK_KNOWN`/`UNLINK_BANK` 等作用于 `progress`/`bank_words` 的操作，且其 id 在新库命中（如 resetBankProgress/deleteBank 不删 lexicon id 的场景），误改风险仍存在——属静态推论，本次设备实证未触发、不宣称已复现。

---

## 判定与结论

- **DF-02 在 1.28.2(79) 设备端：数据层残留「证实」；UI 触达「不可达」→ 实际未被触发、本次场景无害。**
  - ① `last_batch_undo` 存在（88 B）✔
  - ② REPLACE 后仍在（88 B，stale）✔ ← 残留属实
  - ③ 恢复后无任何界面显示提示条 ✔（逐屏 dump 命中 0）
  - ④ 不可点；未发生撤销操作；恢复后的 `word_tags=0`、`progress=0`、`lexicon=7826` 未受任何撤销影响
- **版本说明**：DF-02 已在 **1.28.3(80) `fb1f148`** 修复（`BatchEditStore.clearSlot()` + `clearUndoHistory(db)` 三处：restore/resetBankProgress/deleteBank；`MainViewModel.synchronizeRestoredUi` 与删除/重置词库成功路径补 `batchUndoHint = null`）。**本实证仅适用 1.28.2(79)**；1.28.3+ 上该路径应读不到 `last_batch_undo`（未在 1.28.3 设备上复测，不在本次范围）。
- **回填**：`qa/JVM覆盖盲点分析-20261220.md` DF-02 / K-03、§0 摘要 →「已实证（1.28.2(79) 设备：DB 残留属实、UI 不可达；1.28.3(80) 已修）」。不新增缺陷单（1.28.2(79) 上未造成可见损害，且 1.28.3 已修复）；不改产品代码。
- **残余风险**：若后续版本（1.28.2 之后的任意分支）把恢复入口放进集合页、或让 batchUndoHint 跨进程持久化，stale 槽将重新变成可达路径；建议保留 1.28.3 的清除逻辑并补 JVM 回归（K-02）。

## 偏离与意外（如实记录）

1. 计划用「集合页边缘手势拉抽屉 → 抽屉从备份恢复」不可行：实测手势被集合词表消费（进词条详情）；改为系统返回键（保留内存 hint 的最大残留路径）→ 抽屉 → 设置 → 从备份恢复，与 runbook「设置 → 从备份恢复」一致。
2. 恢复成功提示「已恢复：…」在设置页不可见（FeedScreen 底部通道 2 s 清空 + 非 feed 页 clearAndSetSemantics），轮询未捕获；以 DB 读数与后续界面判定恢复成功。
3. `tools/ext-snap.sh` 首版 `word_tags` 查询误带 `created_at` 列（表无此列，schema 仅 `lexicon_id, tag`）→ 已修脚本并重出 `08-after-batch-db.txt`；`04-pre-db.txt` 的 word_tags 段为空但 count=0 正确。
4. 恢复后 `progress=0` 是 good-v13 备份本身无进度所致（非数据丢失）：与 `expectations.md` §1 的预览文案「0 条学习进度」一致。
5. 正常收尾将用 NR-07 基线快照 `sop.sh restore` 还原（B3 结束态 DB 另有 `b/b3/db-after/` 离线副本留证）。

## 证据文件清单（`A:\projects\ciyi_qa_work\sim-20261220\NR-07\ext\`）

| 文件 | 内容 |
| --- | --- |
| `01-collections.xml` | 智能集合列表（四级，改前） |
| `02-collection-words.xml` | 新入待学词表（改前，1069 词） |
| `03-pre-state.txt` | 改前 nr07-state（alg/prog/sw/rev/undo + progress 行） |
| `04-pre-db.txt` | 改前 DB 快照（word_tags 0、learning_meta 仅 algorithm、undo_stack 6、banks 5、lexicon 7829） |
| `05-selected2.xml` | 多选 2 词 + 操作栏 |
| `06-after-addtag.png` / `07-after-addtag.xml` | 批量加标签后：BatchUndoBar「已加标签 2 个词 / 撤销 / ×」 |
| `08-after-batch-db.txt` | ① 批量后 DB：word_tags 2 行、`last_batch_undo\|88` |
| `09-after-sysback-feed.xml` | 系统返回键 → feed（未清 hint 路径） |
| `10-restore-dialog.xml` / `.png` | 恢复预览对话框（4 词库 / 7826 词） |
| `11-confirm-replace.xml` / `.png` | 「替换全部数据？」二次确认 |
| `13-after-replace-db.txt` | ② REPLACE 后 DB：banks 6–9、lexicon 7826、progress 0、word_tags 0、undo_stack 0、`last_batch_undo\|88` 仍在 |
| `14-after-replace-settings.xml` | 恢复后设置页 dump（无提示条） |
| `15-after-replace-feed.xml` / `.png` | 恢复后 feed（government 卡，无提示条） |
| `16-collections-restored.xml` | 恢复后智能集合列表（新入待学 1072 词） |
| `17-collection-words-after-restore.xml` / `.png` | 恢复后集合词表（无 BatchUndoBar） |
| `18-edge-swipe-on-collection.xml` | 集合页边缘右滑复现 → 词条详情 absorb（抽屉不可达） |
| `19-idmap-after-replace.txt` | 恢复后 id 映射（lexicon 7830..15655；abandon=8713/ability=8181；stale 358/889 命中 0；last_batch_undo 全文） |
| 工具 | `tools/ext-snap.sh`、`tools/ext-idmap.sh`、`tools/ui-find-tap.sh`、`tools/ui-top.sh`、`tools/ui-wait.sh`（QA 工装，工作目录内） |
