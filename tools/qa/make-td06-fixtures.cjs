#!/usr/bin/env node
"use strict";
// TD-06 坏样本夹具生成（R1-c 89 复验）：基于 RV-85/df08 有效/缺字段样本派生，重算 canonical sha256
// 用法: node tools/qa/make-td06-fixtures.cjs <RV-85/df08/samples 目录> <输出目录>
const fs = require("node:fs"), path = require("node:path"), crypto = require("node:crypto");
const srcDir = process.argv[2], outDir = process.argv[3];
if (!srcDir || !outDir) { console.error("usage: make-td06-fixtures.cjs <samplesDir> <outDir>"); process.exit(2); }
fs.mkdirSync(outDir, { recursive: true });
function canon(v) {
  if (v === null) return "null";
  if (Array.isArray(v)) return "[" + v.map(canon).join(",") + "]";
  if (typeof v === "object") return "{" + Object.keys(v).sort().map((k) => JSON.stringify(k) + ":" + canon(v[k])).join(",") + "}";
  return JSON.stringify(v);
}
function resign(obj) { delete obj.sha256; obj.sha256 = crypto.createHash("sha256").update(canon(obj), "utf8").digest("hex"); return obj; }
function load(name) { return JSON.parse(fs.readFileSync(path.join(srcDir, name), "utf8")); }
const baseV13 = load("qa-bad-df08-missing-wordtags.json");
const legacyV2 = load("qa-bad-df08-legacy-v2.json");
const report = [];
function emit(name, text, expect, kind) {
  const p = path.join(outDir, name);
  fs.writeFileSync(p, text);
  const sha = crypto.createHash("sha256").update(fs.readFileSync(p)).digest("hex");
  report.push({ name, bytes: Buffer.byteLength(text), sha256: sha, kind, expect });
}
// 1) 缺字段（RV-85 原样）
emit("qa-bad-df08-missing-wordtags.json", JSON.stringify(load("qa-bad-df08-missing-wordtags.json")), "拒绝：备份缺少字段 word_tags", "缺字段（v13 无 word_tags，sha 有效）");
// 2) legacy v2（RV-85 原样，应可预览）
emit("qa-bad-df08-legacy-v2.json", JSON.stringify(legacyV2), "可预览（旧版兼容）", "legacy v2");
// 3) 截断 JSON
const full = JSON.stringify(resign(JSON.parse(JSON.stringify(baseV13))));
emit("qa-bad-truncated.json", full.slice(0, Math.floor(full.length / 2)), "拒绝：备份文件不是合法 JSON", "截断 JSON");
// 4) 类型错：word_tags 为对象（非数组）
const wrongType = JSON.parse(JSON.stringify(baseV13)); wrongType.word_tags = {};
emit("qa-bad-wrongtype-wordtags-object.json", JSON.stringify(resign(wrongType)), "拒绝：备份缺少字段 word_tags（非数组）", "类型错（word_tags 非数组，sha 有效）");
// 5) 语义坏行：word_tags 空标签
const emptyTag = JSON.parse(JSON.stringify(baseV13)); emptyTag.word_tags = [{ lexicon_id: 1, tag: "" }];
emit("qa-bad-semantic-wordtags-empty-tag.json", JSON.stringify(resign(emptyTag)), "拒绝：词级标签为空", "语义坏行（word_tags 空 tag，sha 有效）");
// 6) 语义坏行：word_tags 悬空 lexicon_id
const dangling = JSON.parse(JSON.stringify(baseV13)); dangling.word_tags = [{ lexicon_id: 999999, tag: "x" }];
emit("qa-bad-semantic-wordtags-dangling.json", JSON.stringify(resign(dangling)), "拒绝：词级标签悬空引用 lexicon_id=999999", "语义坏行（悬空引用，sha 有效）");
// 7) 未知高版本
const unknown = JSON.parse(JSON.stringify(baseV13)); unknown.schemaVersion = 999;
emit("qa-bad-unknown-version-999.json", JSON.stringify(resign(unknown)), "拒绝：备份来自更高版本（schemaVersion=999）", "未知高版本");
// 8) 过旧版本
const tooOld = JSON.parse(JSON.stringify(legacyV2)); tooOld.schemaVersion = 1;
emit("qa-bad-too-old-v1.json", JSON.stringify(resign(tooOld)), "拒绝：备份版本过旧（schemaVersion=1）", "过旧版本");
fs.writeFileSync(path.join(outDir, "fixtures-index.json"), JSON.stringify(report, null, 2));
console.log(JSON.stringify(report, null, 2));
