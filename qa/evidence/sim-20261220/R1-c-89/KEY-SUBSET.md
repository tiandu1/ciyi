# 1.28.12(89) 关键子集复验简报（QA · 模拟器）— 2026-12-25

> 依据：seq=949/970（PM 复核推 `aa37a28` + Release `v1.28.12-89`；QA 起跑 K0–K5 关键子集：f881 矩阵 + 核心抽页 P1–P5 + TD-06 关键例；全矩阵补验排 12–14 或 22–08 窗）。
> 被测：`dist/ciyi-1.28.12-89-release-3eb40183…dc0b.apk`（10,947,018 B，sha256 `3eb401836bf634a459888343dda2f228f42a2c16b4453042610c136ecb60dc0b`）；证书 `b0bc9cd8…2079`；89/1.28.12；4 权限。
> 时间：2026-12-25 02:33–04:36（host +0800）；设备 `emulator-5554`（AVD ciyi_test，1080×2340@440）。**模拟器结论，非真机结论。**
> 结论：**关键子集未全绿** —— **K0/K1/K2/K3 通过；K4 发现 1 项数据类缺陷 F-89-1（建议 P1：TD-06 恢复丢失 `sense_recall_events.source`，MANUAL→AUTO）**；K4 其余（导出校验 / 换态替换全部恢复 + 重映射保留 / 坏样本 7 拒 + legacy 预览 / 抽屉撤销 / 批量撤销）通过；K5 收尾完成。**建议：F-89-1 属恢复路径既有缺陷（blame `3dd654f`，非 89 新引入），日常主流程不触发；89 是否照发 / 修复排 90 或热修 由 PM 裁定。**
> 设备终态：**89（1.28.12）干净基线**（7 文件 IDENTICAL、preflight match=YES、finalize --rooted、fatal_after=0、60000/0、无 qa_* 残留）。证据：工作目录 `A:\projects\ciyi_qa_work\sim-20261220\R1-c-89\`；归档 `qa/evidence/sim-20261220/R1-c-89/` + MANIFEST。

## 0. 关键子集结果总表

| 序 | 块 | 判定 | 要点 |
|----|----|------|------|
| K0 | 出件核对 + 88→89 install -r + preflight + wcag | ✅ 通过 | sha/bytes/证书/89/1.28.12/非 debuggable；`update-perms --expect 4` PASS（4 权限）；88 基线 7 文件 IDENTICAL → install -r Success → 覆盖后 7 文件 **IDENTICAL**；device apk sha 一致；preflight match=YES；wcag v2 全表 **168/0**（`a11y/wcag-89-full.md`） |
| K1 | **F-88-1 矩阵 v2**（`f881-matrix.sh R1-c-89/f881`） | ✅ **TOTAL=18 FAILS=0** | 89 去横幅后 900/760 进入 tight 单滚动列：词头 h=113、音标完整、释义 h=258、首屏在屏内不重叠；chips 折叠下方，盒内上滑 4 次可达并可点；860 回位正常（chips 首屏可见）；landscape 2340×1080+横幅（余量不误伤）/default/860 无横幅均 PASS；fatal0/anr0。矩阵 v2 说明见 §1 |
| K2 | **A11Y-01 实色抽页 P1–P5**（`a11y-pages-capture.sh R1-c-89`） | ✅ 通过 | 8 组 nodes+png 齐全：P4 hint 背/正文案在；P2 a11y03 3/3 PASS（132×132）+ 禁用箭头实色；P1 提醒星期 sheet + 单日选中禁用 chip；P3 拼写键盘 keys=26、空输入「检查」+ 敲 q；P5 LIGHT feed 背；与 `oldstate-88/` 并排目视禁用/Hint 为实色不透明（非 alpha 淡化）；fatal0/anr0 |
| K3 | TXT 关键文案 | ✅ 通过 | `txt03` 新 hint「共 1072 个，仅列前 400 个；可返回首页用顶栏搜索（默认搜索当前词库，可切换全部词库）缩小范围。」`[61,441][1019,573]` 4 断言 PASS；`txt04` 顶栏/抽屉均「导入词本」；`txt01 --forbid 导入自定义词本/重命名词库/删除词库` PASS；`txt02` hits=0 |
| K4 | **TD-06 关键例** | ⚠ **部分通过（F-89-1）** | 导出校验 ✓；换态重装 + 替换全部恢复 ✓（提示原文、重映射保留）；坏样本 7 拒 + legacy 预览 ✓；抽屉撤销 ✓；批量撤销 ✓；**恢复丢失手动回忆 source → F-89-1** |
| K5 | 收尾 + 归档 + 简报 | ✅ 通过 | 还原基线 7 文件 IDENTICAL、配置复位、60000/0、preflight 89 match=YES、finalize --rooted、终态回读 OK；文本证据归档 + MANIFEST（§4） |

## 1. K1 矩阵 v2 说明（为何 TOTAL=18 而非 15）
- 89 修复后 900/760 去横幅行为 = 与原「+横幅」一致的 tight 单滚动列：首屏词头/释义可读（≥113px 量级），**评分档位在首屏折叠下方、上滑可达**（属设计预期，非缺失）。
- 原 `dismiss` 断言里的「chips 首屏可见」对修复后行为过严 → 改为：词头 h∈[100,145] + 释义 h≥100 + 词头/释义在屏内 + 词头/释义不重叠（若 chips 在首屏则查不与词头重叠）；并**新增 3 项 `d{860,900,760}-dismiss-chips-reachable`**（采纳/忽略去横幅后盒内上滑至「熟词」可达：860 swipes=1、900 swipes=4、760 swipes=4）。
- 判别力保留：对 88 旧节点同断言仍判 **4 FAIL**（d900/d760 word/meaning h=46/27；`word_in_viewport` 等其余 PASS）、d860 PASS → 旧态可区分。改后工具 `tools/qa/f881-assert.cjs`、`f881-matrix.sh` 已更新。
- 其他回归点：`land`（正常横屏 2340×1080+横幅：词头 113、音标 66、释义 172、三档、说明 ABSENT）PASS —— 预算 120dp vs 可用 ~132.4dp 的 12.4dp 余量不误伤；`default`（标准 2 行横幅/legend/词头 113）PASS；`nobanner`（860 基线）PASS；fatal0/anr0。

## 2. K2/K3 摘要
- K2：`R1-c-89/a11y/page-{p1-reminder-sheet,p1-reminder-one-day-left,p2-stats-layout,p3-spell-empty,p3-spell-typed,p4-hint-back,p4-hint-front,p5-light-feed}` 8 组；P2 a11y03 3/3 PASS；P3 keys=26；P5 feed 卡=背面 system；目视对照：禁用/Hint 文字为实色（`CiyiDisabled`/`CiyiMuted` 不透明），旧 88 为淡化观感。
- K3：`R1-c-89/txt/txt-00-feed,01-drawer,02-smart,03-newimports` + 断言输出（txt03/04/01×3/02 全 PASS；`fatal=0 anr=0`）。

## 3. K4 TD-06 关键例明细
- **夹具 A（`td06-prep/`）**：基线还原 → 手动回忆×1 + 提交×1 + 标签 `qatag` + 卡片夹 `qafolder` + 放入 1 词；快照：progress=1 `2:2:5:1:0`、review_log=1、word_tags `2:qatag`、manual `2:MANUAL`、folders `1:卡片夹 2:qafolder`、folder_items `1:2`。
- **TD06-01 导出（✅）**：设置→备份与换机(展开)→导出完整备份→DocumentsUI SAVE → `/sdcard/Download/ciyi-backup-20261224-1908.json`（5,258,252 B，sha256 记 `exports-index.txt`）→ 结构校验：`schemaVersion=13`、含 `word_tags`/`sense_recall_events`/`card_folders`/`folder_items` 等；行数=快照（word_tags 1、folders 2、items 1、progress 1、review_log 1、learning_events 2、recalls 1 且 `source:"MANUAL"`）。
- **TD06-02 换态重装 + 替换全部恢复（✅ 基本通过，除 F-89-1）**：`pm uninstall` → 全新装 89 → 跳过引导（「稍后设置」）；fresh progress=0/folders=1 → 设置→从备份恢复→选导出件→预览（「4 个词库 · 7826 个单词」「1 条学习进度 · 1 条复习记录 · 1 条卡片夹」「本机有 1 个未完成会话…」）→ 替换全部 → 确认「替换全部数据？」→「确认替换」→ 完成提示「已恢复：新增 7826 词 · 1 条进度 · 1 条复习记录 · 1 条卡片夹」。结果：progress=1、review_log=1、word_tags=1、folders=2、folder_items=1、learning_events 2（revoked 1）；**按 headword 重映射保留**：lexicon 2→7828、progress/review_log/word_tags/folder_items 指向 7828；folders 1/2→2/3（名称保留）；详情 UI「移除标签：qatag」在（`restore-06-detail`）。预期差异：`undo_stack` 1→0（备份 schema 不含）；`study_resume` 清空（恢复重置会话，预览已提示）。**非预期：recall source MANUAL→AUTO（F-89-1）**。
  - 备注：`r1c-td06-compare.sh` 原为原始 id 语义对比，在 lexicon/folder id 重映射后必然 DIFF；本次以「逐项逻辑核对（headword/名称/计数）+ 快照」判定，compare 脚本限制记入改进（后续可加 headword 级对比）。
- **TD06-07 坏样本（✅ 7 拒 + 1 预览）**：逐件选入（`bad/bad-*.nodes.txt`）——
  | 样本 | 期望/实测文案 | 预览窗 | DB 计数 |
  |------|----------------|--------|---------|
  | missing-wordtags | 「备份缺少字段 word_tags」✓ | 无 | 1/1/2 不变 |
  | wrongtype-wordtags-object | 「备份缺少字段 word_tags」✓ | 无 | 1/1/2 不变 |
  | truncated | 「备份文件不是合法 JSON」✓ | 无 | 不变 |
  | semantic-wordtags-empty-tag | 「词级标签为空」✓ | 无 | 1/1/2 不变 |
  | semantic-wordtags-dangling | 「词级标签悬空引用 lexicon_id=999999」✓ | 无 | 1/1/2 不变 |
  | unknown-version-999 | 「备份来自更高版本（schemaVersion=999）」✓ | 无 | 1/1/2 不变 |
  | too-old-v1 | 「备份版本过旧（schemaVersion=1）」✓ | 无 | 1/1/2 不变 |
  | legacy-v2 | 可预览（预览含「个词库」）✓ → 取消 | 有 | 取消无写入 |
- **TD06-09 抽屉撤销（✅）**：`undo-0-submitted`（P/R/U/revoked = 2/2/1/1）→ 抽屉底「撤销上一次标记」→ **1/1/0/2**（progress/review_log/undo_stack 回退、learning_events revoked +1）。
- **TD06-10 批量撤销（✅）**：新入待学→显式「多选」入口（`a11y02` PASS：节点「多选」`[900,331][978,386]`）→ 进入多选（已选 0 个/全选/退出多选）→ 点选 2 词（已选 abandon / 已选 ability，标题「已选 2 个」）→ 底部动作「加标签/标已掌握/移出库/移标签」→「标已掌握」→ BatchUndoBar「已标记已掌握 2 个词」+撤销，progress 1→3 → 点「撤销」→ **1/1/0** 回退 ✓。

### F-89-1（建议 P1，待 PM 定级；非 89 新引入）TD-06 备份恢复丢失「手动回忆」来源（MANUAL→AUTO），详情页手动标记条目消失
- 严重度：建议 **P1（数据保真/恢复路径）**；影响：备份恢复（换机/替换全部/合并）后，所有 `sense_recall_events.source='MANUAL'` 记录变为 `'AUTO'`——恢复后详情页不再显示「手动标记」条目（变为「语境回忆 · 回忆 1 次」），依赖 MANUAL 的展示/删除入口失效；计数仍在。属换机/恢复路径既有缺陷（blame `3dd654f` 2026-12-20），非 89 新引入；日常不触发。
- 页面与入口：设置 → 备份与换机 → 从备份恢复 → 选导出件 → 替换全部 → 确认替换 → 词条详情（搜索 `system`）。
- 配置态：1080×2340@440；89/1.28.12（同缺陷适用于 88/85 的恢复路径）；夹具 A（manual 1）。
- 复现步骤：1) 夹具 A 下手动标记 system（`source=MANUAL`）→ 导出完整备份；2) 卸载重装 89 → 从备份恢复 → 替换全部 → 确认替换；3) 查 DB `SELECT source FROM sense_recall_events WHERE lexicon_id=7828;` → `AUTO`（导出 JSON 中为 `MANUAL`）；4) 搜 system 进详情：无「手动标记」段，仅「语境回忆 · 回忆 1 次」。
- 期望 vs 实际：期望 `source` 原样保留 MANUAL，详情仍显示「手动标记」条目并可「删除手动回忆」；**实际** `RestoreRunner.kt:396-402` INSERT 列 `(event_key,sense_id,lexicon_id,grade,at,duration_ms,revoked)` 未含 `source` → 落 schema 默认 `'AUTO'`（`PRAGMA table_info` 默认 `'AUTO'`）。
- 证据：`td06/snapshot-restored.txt`（`sense_recall_events detail: 7828:AUTO`；`snapshot-fixtureA` 原 `2:MANUAL`）；`td06/exports-index.txt`（导出 `source:"MANUAL"`）；`td06/restore-06-detail.nodes.txt`（有「语境回忆／回忆 1 次」，无「手动标记」）；源码 `RestoreRunner.kt:394-402`。
- 建议修法（供 Dev）：INSERT 增加 `source` 列并取 `row.optString("source","AUTO")`（按 `RecallSource.ALL` 校验/回落 AUTO）；补单测：MANUAL/AUTO 往返保留 + 变异（漏 source → 红）。
- 归属批次：待 PM 裁定（89 是否带此已知项发布 / 90 或热修修）；状态：open；发现人/日期：测试验收工程师 / 2026-12-25。

## 4. 设备终态 / 证据 / 待提交
- 终态（`R1-c-89/wrapup/post-final.txt`）：7 文件 IDENTICAL；配置复位（1080×2340@440、font 1.0、rot 1/0、DARK）；60000 / stayon 0；preflight 89 match=YES；finalize --rooted；`uid=2000(shell)`、pid 空、89/1.28.12、fatal_after_finalize(app)=0、无 qa_* 残留、sdcard media 空。**设备持 89 干净基线**（全矩阵补验可直接续跑）。
- 归档 `qa/evidence/sim-20261220/R1-c-89/`：`state/`、`f881/`、`a11y/`（nodes/log + `wcag-89-full.md`）、`txt/`、`td06/`（nodes/log/snapshot/exports-index）、`wrapup/`、`oldstate-88/`（88 旧态文本对照）、`fatal-check.txt`、`KEYS-SUBSET-result.md` + MANIFEST（`mf-check-all`）。
- 未提交文件（QA 红线不 commit，请 PM 挑以下路径）：`tools/qa/f881-assert.cjs`、`tools/qa/f881-matrix.sh`（矩阵 v2）、`tools/qa/r1c-assert.cjs`（a11y02 入口断言修正为文本节点存在 + 流程核对）、`tools/qa/README.md`（如更新）、`qa/R1-c-89-关键子集复验简报（QA）-20261225.md`（本文件）、`qa/evidence/sim-20261220/R1-c-89/`、`qa/evidence/sim-20261220/MANIFEST.sha256`。
- **未跑（补验批，跨窗 12–14 或 22–08）**：TD-02 恢复提示裁切、TD-03 commit 6 处、TD-07 读类 12 处逐项持锁、DF-07/F-87-1 ScreenMessage 可见、PERF-02/03/04 行为/证据复核、A11Y-02（已由多选流程验证入口+点击，仍补节点断言留档）/A11Y-03 主用例（设置页 上移/下移词性）、TXT-01/02/04 全项、TD-05/UI-04、R0–R6 回归（键盘 A~I 抽样、页面走查、TD-07 写类抽验、BM 可选）、TD-06 余例（05 合并导入、06 替换覆盖异态、08 恢复中断、04 取消、03 legacy 取消后状态）。**全部如实 not-run，不阻塞关键子集结论。**
