#!/usr/bin/env node
"use strict";
// WS7-B 例句生成 QA 抽检器（预备，零依赖）
// 用法：
//   node tools/qa/ws7b-sample-check.cjs --batches <批次json目录> --out <输出目录>
//        [--rate 0.10] [--min-batch 3] [--min-total 30] [--seed <hex>] [--existing-tsv <pack.tsv>]
// 批次 JSON 约定（WS7-B §1）：{"items":[{"id","headword","example_en","example_zh","collocation"}]}，每批 20–30 条。
// 产出：auto-report.txt（全量自动校验）、sample.json（确定性抽检样本）、manual-review.md（人工评审表骨架）、summary.txt
// 自动校验（全量）：schema/重复/词头恰现一次/英文 6–14 词 & 12–120 字符 & 句末标点/无 HTML·URL·特殊符号/
//   中文简体 strict（常用繁体独有字表命中即 FAIL）/译文与搭配长度/搭配含词头/与既有例句重复（--existing-tsv 可选）。
// 人工评审（抽检样本）：词义是否匹配、译文是否准确（无错译）、例句是否自然无虚构事实/常识错误、搭配自然、难度适配 tier。
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");

function arg(name, def) { const i = process.argv.indexOf("--" + name); if (i < 0) return def; const v = process.argv[i + 1]; return v === undefined || v.startsWith("--") ? true : v; }
const BATCH_DIR = arg("batches", ""); const OUT = arg("out", "");
if (!BATCH_DIR || !OUT) { console.error("usage: node ws7b-sample-check.cjs --batches <dir> --out <dir> [--rate 0.10 --min-batch 3 --min-total 30 --seed <hex> --existing-tsv <tsv>]"); process.exit(2); }
const RATE = +arg("rate", 0.10), MIN_BATCH = +arg("min-batch", 3), MIN_TOTAL = +arg("min-total", 30);
const EXISTING = arg("existing-tsv", "");
fs.mkdirSync(OUT, { recursive: true });

// 「简体 strict」启发式：常用繁体字形（简化后字形不同）——命中即 FAIL，人工可复核误报。
const TRAD = new Set(("個這為說學漢語詞書讀寫聽見問時間開關進來長門馬鳥魚風飛車東頭題發現實際歡讓認識記憶單譯準確簡體習測試難錯誤標註點線頁張塊條組層級類別號碼從對們會產業務農醫藥護衛軍黨國區縣鄉鎮鐵設備機電腦網絡數據資訊軟盤鍵顯錄儲檔夾圖聲視頻攝製暫繼續結處執運擇刪編輯尋隱鎖冊帳驗證權協協議費價優購買銷售訂貨評質離溫氣預報聞紙雜誌廣傳參簽獎勵積載還連斷瀏覽輸轉換壓縮掃複撥掛鈴聲藍顏樣設計創構靈觀點見議論條件環境統習慣節遊導飛機鐵計輪碼頭場飯賓館廳飲鮮葉紅煙禮紀念視響麥克儀隨纜鈕燈風爐熱塵鬧鐘錶鏡傘褲襪圍帶鑰牆樓陽園樹種實島嶼脈峽橋樑宮廟劇體廣銀郵診兒辦廠倉庫漁礦壩繩鏈釘絲錘鋸鏟鋤鐮針紙筆硯臺圓規話講衛籌備").split(""));

function scanTrad(s) { const hits = []; for (const ch of String(s || "")) if (TRAD.has(ch)) hits.push(ch); return [...new Set(hits)]; }
function words(s) { return (String(s || "").toLowerCase().match(/[a-z]+(?:'[a-z]+)?/g) || []); }
function lemmaForms(hw) {
  const w = String(hw || "").toLowerCase().trim(); const out = new Set([w]);
  if (w.length > 3 && w.endsWith("y")) out.add(w.slice(0, -1) + "ies");
  if (w.length > 2 && /[^s]$/.test(w)) out.add(w + "s");
  if (w.length > 2 && /[^s]$/.test(w)) out.add(w + "es");
  if (w.length > 3 && !w.endsWith("e")) out.add(w + "ed"); else if (w.length > 2 && w.endsWith("e")) out.add(w + "d");
  if (w.length > 4 && w.endsWith("e")) out.add(w.slice(0, -1) + "ing"); else if (w.length > 3) out.add(w + "ing");
  return out;
}
const HTML_RE = /[<>]|https?:\/\/|www\.|&[a-z]+;|\{[^}]*\}/i;
const PLACEHOLDER_RE = /待补|TODO|TBD|N\/A|\.\.\.|……|XXX/i;

// 读批次
const files = fs.readdirSync(BATCH_DIR).filter((f) => /\.json$/i.test(f)).sort();
const items = []; const batchOf = new Map(); const dupId = []; const seenId = new Set();
for (const f of files) {
  let j; try { j = JSON.parse(fs.readFileSync(path.join(BATCH_DIR, f), "utf8")); } catch (e) { console.log("BATCH_JSON_ERR " + f + ": " + e.message); continue; }
  const arr = Array.isArray(j.items) ? j.items : null;
  if (!arr) { console.log("BATCH_SCHEMA_ERR " + f + ": missing items[]"); continue; }
  for (const it of arr) { if (!it || typeof it !== "object") continue; const id = String(it.id || ""); if (seenId.has(id)) dupId.push(id); seenId.add(id); items.push(it); batchOf.set(id, f); }
}
let existing = null;
if (EXISTING && fs.existsSync(EXISTING)) { existing = new Set(); for (const line of fs.readFileSync(EXISTING, "utf8").split(/\r?\n/)) { const c = line.split("\t"); if (c.length >= 7 && c[6]) existing.add(c[6].trim().toLowerCase()); } }

const fails = []; const warns = [];
const fail = (id, rule, detail) => fails.push({ id, rule, detail });
const warn = (id, rule, detail) => warns.push({ id, rule, detail });
if (dupId.length) fail("-", "dup_id", dupId.join(","));
const enDup = new Map(); const zhDup = new Map();
for (const it of items) {
  const id = String(it.id || ""), hw = String(it.headword || "").trim(), en = String(it.example_en || "").trim(), zh = String(it.example_zh || "").trim(), col = String(it.collocation || "").trim();
  if (!id) { fail("-", "schema", "missing id"); continue; }
  for (const kv of [["headword", hw], ["example_en", en], ["example_zh", zh], ["collocation", col]]) if (!kv[1]) fail(id, "schema", "empty " + kv[0]);
  if (PLACEHOLDER_RE.test(en) || PLACEHOLDER_RE.test(zh) || PLACEHOLDER_RE.test(col)) fail(id, "placeholder", `${en} | ${zh} | ${col}`);
  if (HTML_RE.test(en) || HTML_RE.test(zh) || /[<>]|https?:\/\//i.test(col)) fail(id, "html_or_url", `${en} | ${zh}`);
  const wc = words(en).length;
  if (wc < 6 || wc > 14) fail(id, "en_length_words", `words=${wc} "${en}"`);
  if (en.length < 12 || en.length > 120) fail(id, "en_length_chars", `chars=${en.length}`);
  if (!/[.!?]$/.test(en)) fail(id, "en_terminal_punct", en);
  const forms = lemmaForms(hw); const toks = words(en);
  let hitN = toks.filter((t) => forms.has(t)).length;
  if (hw.includes(" ")) hitN = (en.toLowerCase().match(new RegExp("\\b" + hw.toLowerCase().replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + "\\b", "g")) || []).length;
  if (hitN !== 1) fail(id, "headword_exact_once", `headword=${hw} hits=${hitN}`);
  const tr = [...new Set([...scanTrad(zh), ...scanTrad(col)])];
  if (tr.length) fail(id, "traditional_chars", `hits=${tr.join("")} "${zh}" | "${col}"`);
  if (zh.length < 3 || zh.length > 80) warn(id, "zh_length", `chars=${zh.length}`);
  const cw = words(col).length;
  if (cw < 1 || cw > 5) warn(id, "collocation_words", `words=${cw} "${col}"`);
  if (col && ![words(col)[0], words(col)[cw - 1]].some((t) => t && forms.has(t))) warn(id, "collocation_headword", `"${col}" hw=${hw}`);
  const ek = en.toLowerCase();
  if (ek) { if (enDup.has(ek)) fail(id, "dup_example_en", "same as " + enDup.get(ek)); else enDup.set(ek, id); }
  if (zh) { if (zhDup.has(zh)) fail(id, "dup_example_zh", "same as " + zhDup.get(zh)); else zhDup.set(zh, id); }
  if (existing && ek && existing.has(ek)) warn(id, "same_as_existing_pack_example", en);
}
// 确定性抽检：每批 ceil(rate*n) 且≥min_batch；全局不足 min_total 时补足
const seedBase = String(arg("seed", "") || crypto.createHash("sha256").update(items.map((i) => String(i.id)).sort().join("|")).digest("hex"));
const rank = (id) => crypto.createHash("sha256").update(seedBase + ":" + id).digest("hex");
const byBatch = new Map(); for (const f of files) byBatch.set(f, []);
for (const it of items) { const b = batchOf.get(String(it.id)); if (b && byBatch.has(b)) byBatch.get(b).push(it); }
const sampled = new Map();
for (const kv of byBatch) {
  const arr = kv[1]; if (!arr.length) continue;
  const k = Math.max(MIN_BATCH, Math.ceil(arr.length * RATE));
  arr.slice().sort((a, b) => rank(String(a.id)).localeCompare(rank(String(b.id)))).slice(0, Math.min(k, arr.length)).forEach((it) => sampled.set(String(it.id), { ...it, batch: kv[0] }));
}
if (sampled.size < MIN_TOTAL) {
  for (const it of items.slice().sort((a, b) => rank(String(a.id)).localeCompare(rank(String(b.id))))) { if (sampled.size >= MIN_TOTAL) break; sampled.set(String(it.id), { ...it, batch: batchOf.get(String(it.id)) || "" }); }
}
const total = items.length, batchN = [...byBatch.values()].filter((a) => a.length).length;
const sampledIds = new Set(sampled.keys());
const failSample = fails.filter((x) => sampledIds.has(x.id) || x.id === "-");
const out = [];
out.push("== WS7-B QA 抽检自动报告 " + new Date().toISOString());
out.push(`batches=${batchN} files=${files.length} items=${total} seed=${seedBase.slice(0, 32)}`);
out.push(`sample: rate=${RATE} min_batch=${MIN_BATCH} min_total=${MIN_TOTAL} -> sampled=${sampled.size} (${total ? (sampled.size * 100 / total).toFixed(1) : 0}%)`);
out.push(`auto_fails=${fails.length} (in_sample=${failSample.length}) auto_warns=${warns.length}`);
const ruleCnt = {}; for (const x of fails) ruleCnt[x.rule] = (ruleCnt[x.rule] || 0) + 1;
out.push("fail_rules=" + JSON.stringify(ruleCnt));
for (const x of fails.slice(0, 200)) out.push(`FAIL | ${x.id} | ${x.rule} | ${x.detail}`);
for (const x of warns.slice(0, 120)) out.push(`WARN | ${x.id} | ${x.rule} | ${x.detail}`);
fs.writeFileSync(path.join(OUT, "auto-report.txt"), out.join("\n") + "\n");
fs.writeFileSync(path.join(OUT, "sample.json"), JSON.stringify({ seed: seedBase, rate: RATE, sampled: sampled.size, total, items: [...sampled.values()] }, null, 1));
const md = [];
md.push("# WS7-B 例句生成 · QA 抽检人工评审表（自动生成骨架）");
md.push("");
md.push(`- 批次文件 ${files.length} 个 / 总条目 ${total} / 抽检 ${sampled.size} 条（${total ? (sampled.size * 100 / total).toFixed(1) : 0}%，seed=${seedBase.slice(0, 16)}）`);
md.push(`- 自动校验 FAIL ${fails.length}（样本内 ${failSample.length}）/ WARN ${warns.length}；先处理 FAIL 再人工评审`);
md.push("");
md.push("评审口径（每项 通过/问题）：① 词义匹配（例句用法与词头/词性/释义相符）② 译文准确（无错译/漏译/增译）③ 例句自然（语法/搭配地道）④ 无虚构（不编造事实/常识/数据）⑤ 简体 strict（无繁体/异体字）⑥ 目标词恰现一次 ⑦ 搭配自然 ⑧ 难度适配（tier）——**错译/虚构 = Critical，命中即该批返工重生成**；其余轻微问题记 note 并汇总率。");
md.push("");
md.push("| # | id | headword | example_en | example_zh | collocation | 自动 | ①词义 | ②译文 | ③自然 | ④无虚构 | ⑤简体 | ⑥恰现 | ⑦搭配 | 结论 |");
md.push("|---|----|---------|-----------|-----------|------------|------|------|------|------|--------|------|------|------|------|");
let n = 0;
for (const it of sampled.values()) {
  n++;
  const bad = failSample.some((x) => x.id === String(it.id)) ? "FAIL" : "ok";
  const esc = (s) => String(s || "").replace(/\|/g, "\\|");
  md.push(`| ${n} | ${it.id} | ${it.headword} | ${esc(it.example_en)} | ${esc(it.example_zh)} | ${esc(it.collocation)} | ${bad} | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |`);
}
fs.writeFileSync(path.join(OUT, "manual-review.md"), md.join("\n") + "\n");
const sum = `batches=${batchN} items=${total} sampled=${sampled.size} (${total ? (sampled.size * 100 / total).toFixed(1) : 0}%) auto_fails=${fails.length} fail_in_sample=${failSample.length} warns=${warns.length} seed=${seedBase.slice(0, 16)}\n门禁建议：auto_fails>0 → 阻断；样本内 Critical（错译/虚构）>0 → 对应批返工重生成后重新抽检；轻微问题率 >5% → 复查该批。`;
fs.writeFileSync(path.join(OUT, "summary.txt"), sum + "\n");
console.log(sum);
process.exit(fails.length ? 1 : 0);
