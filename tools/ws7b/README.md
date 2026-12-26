# WS7-B 例句/译文生成管线（预备；默认零模型调用、零计费）

> 范围：阶段 B 2,763 个 tier2 缺口词（已排除阶段 A strict 13 条；1,947 纯生成 + 816 有 Tatoeba 平行句可参考）。
> 口径：`docs/WS7-阶段B-例句2763-费用估量-20261223.md`（25 词/批 × 111 批；只生成例句/译文/搭配，不改音标/词性/释义；建议费用上限 ¥50，**启动计费生成前须老板批准**）。
> 本目录全部脚本**只读**词库存量：不修改 `app/`、`packs-src/`、`assets/`、`release/`、DB；输出只落 `output/ws7-b/`（gitignored）。

## 文件

| 文件 | 作用 |
| --- | --- |
| `lib.mjs` | 共享规则：繁中黑名单（与 ws7a/build_banks 同一份）、目标词恰现一次、6–14 词/12–120 字符、生僻专名、搭配、简体；只读守卫哈希；批次输入/输出校验。 |
| `prepare.mjs` | 读 `output/ws7-a/remaining-gaps.tsv`（category=example，2763 行）+ 包源元数据 + `example-ceiling.tsv` + 可选 `--references` → `output/ws7-b/words.tsv`、`batches/batch-001..111.json`、`manifest.json`；缺 gaps 时从包源回退盘点（排除 A strict 提案）。 |
| `extract-references.mjs` | 从既有 `.cache/tatoeba`（只读、零模型成本）为缺口词抽参考平行句（宽松规则：5–18 词/10–160 字符/目标词恰现一次/无生僻专名；**参考句允许繁体译文**，最终输出仍 strict 简体）→ `output/ws7-b/references.tsv` + `references-report.json`。 |
| `prompt.md` | System 提示词模板（固定 JSON schema、硬规则、few-shot）。 |
| `run-batches.mjs` | 批跑器。**默认 `--dry-run`**：只把 111 批组装为 `requests/batch-*.json` + `plan.json`，不联网、不计费。`--live` 为 fail-closed：必须 `WS7B_ALLOW_PAID=1` + `WS7B_MODEL_BASE_URL`(https) + `WS7B_MODEL_API_KEY` + `WS7B_MODEL_NAME` + `WS7B_PRICE_IN_PER_M`/`WS7B_PRICE_OUT_PER_M` + `WS7B_COST_CAP_YUAN`（≤50）且最坏预算预检通过，默认仅 1 批；超出上限立即中止；凭证不落盘。 |
| `validate.mjs` | 批次输出校验器：`--self-test`（20/20：正例 + 18 类负例变异 + 直调 checkItem）/ 单批 `<input> <output>` / `--dir <inputs> <outputs>`；失败非零退出。 |
| `aggregate.mjs` | 仅当全部批次输出存在且校验通过时，汇总为 `review/candidates.tsv` + `review/report.json`（`applied:false` 待审）；`--self-test` 验证正例/负例拒绝。 |

## 标准流程（获批准后）

1. 盘点/参考/分批（只读）：
   - `node tools/ws7b/extract-references.mjs` → 参考平行句（零模型成本；2026-12-27 实跑：437/2763 词有可用参考句 = 69 简体 + 368 繁体参考；另 379 词 ceiling 曾出现但不满足宽松规则、1947 词从未出现）；
   - `node tools/ws7b/prepare.mjs --references output/ws7-b/references.tsv` → 期望 `words=2763 batches=111 pure=2326 withRef=437 refSentences=437`（不传 `--references` 时按 ceiling 816 标记参考可用但无参考句文本）。
2. 校验器自检：`node tools/ws7b/validate.mjs --self-test`。
3. 组装请求（不联网）：`node tools/ws7b/run-batches.mjs --dry-run` → `output/ws7-b/requests/` + `plan.json`（`paidCalls=0`）。
4. **待老板批准模型/单价/费用上限后**：配置环境变量，谨慎小批试跑（先 `--live --max-batches 1`，核对 usage/账单/校验结果），再逐批放量（`--max-batches` 递增，硬上限 ≤¥50）；每批输出落 `output/ws7-b/outputs/batch-XXXX.out.json` + `raw.txt`，`ledger.json` 记录 token/估算费用。
5. 全量校验+待审汇总：`node tools/ws7b/validate.mjs --dir output/ws7-b/batches output/ws7-b/outputs` → `node tools/ws7b/aggregate.mjs` → `output/ws7-b/review/candidates.tsv`（列：id/headword/banks/tier/pos/meaning/example_en/example_zh/collocation/source_type/batch_id）。
6. QA 抽检（≥10% 且 ≥30 词；重点：目标词恰现一次、简体无繁体、语义不虚构、搭配自然、参考句改写非错译）；抽检/打回按批重生成（重试余量已含 +20%）。
7. 入库另立任务：仅经 QA 通过 + PM/老板批准后才写回 `packs-src` 源 TSV（**本管线不提供/不执行入库写入**），再走 WS5 `build-pack` 发布流程。

## 只读与安全守卫

- 每次脚本运行记录 `READONLY_GUARD_FILES`（4 个包源 TSV、`assets/packs/manifest.json`、`release/packs.json`）运行前后 sha256；任一变化立即报错（`appDataUntouched`）。
- `run-batches.mjs --dry-run` 不引用 `fetch`；`--live` 无批准环境变量直接拒绝退出；`aggregate.mjs` 固定 `applied:false`。
- 凭证只从环境变量读取，不写文件、不打印；不硬编码任何模型端点/密钥。

## 当前状态（2026-12-27 预备）

- 已执行：`extract-references.mjs`（437 参考句：69 简体 + 368 繁体参考，零模型成本）、`prepare.mjs --references`（2763 词/111 批：pure=2326、withRef=437）、`validate.mjs --self-test`（20/20）、`aggregate.mjs --self-test`（PASS）、`run-batches.mjs --dry-run`（111 请求、paidCalls=0）、`--live` 无凭据拒绝自检（EXIT=1 拒绝）。
- **not-run**：任何真实模型调用/计费生成/QA 抽检/入库/发布；费用上限（建议 ¥50）待老板批准。
