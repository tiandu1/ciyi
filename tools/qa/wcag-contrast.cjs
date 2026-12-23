#!/usr/bin/env node
"use strict";
// WCAG 2.x 对比度核验（A11Y-01 token 用）：解析 Theme.kt 调色板 → 计算文本/底色对比例
// 用法: node wcag-contrast.cjs [Theme.kt 路径] [--md]
const fs = require("node:fs");
const themePath = process.argv.find((a) => a.endsWith(".kt")) || require("node:path").join(__dirname, "..", "..", "app", "src", "main", "java", "com", "ciyi", "app", "ui", "Theme.kt");
const md = process.argv.includes("--md");
const src = fs.readFileSync(themePath, "utf8");

function parsePalette(name) {
  const m = src.match(new RegExp(name + "\\s*=\\s*CiyiPalette\\(([\\s\\S]*?)\\)\\s*\\n", "m"));
  if (!m) throw new Error("palette not found: " + name);
  const out = {};
  for (const line of m[1].split(/\r?\n/)) {
    const mm = line.match(/^\s*(\w+)\s*=\s*Color\(0x([0-9A-Fa-f]{8})\)/);
    if (mm) out[mm[1]] = mm[2].slice(2); // RGB
  }
  return out;
}
function parseAccents() {
  const res = {};
  for (const mode of ["SAGE", "MIST", "CLAY", "PLUM"]) {
    const line = src.split(/\r?\n/).find((l) => l.includes("AccentMode." + mode + " ->"));
    const cols = [...line.matchAll(/0x([0-9A-Fa-f]{8})/g)].map((x) => x[1].slice(2));
    res[mode] = { dark: cols[0], light: cols[1] }; // 顺序：if (dark) 深色 else 浅色
  }
  const l2 = src.split(/\r?\n/).filter((l) => l.includes("accentSoftColor") || l.trim().startsWith("AccentMode."));
  res._soft = {};
  const block = src.match(/accentSoftColor\(dark: Boolean\): Color = when \(this\) \{([\s\S]*?)\n\}/);
  for (const line of block[1].split(/\r?\n/)) {
    const mm = line.match(/AccentMode\.(\w+) ->.*0x([0-9A-Fa-f]{8}).*else Color\(0x([0-9A-Fa-f]{8})\)/);
    if (mm) res._soft[mm[1]] = { dark: mm[2].slice(2), light: mm[3].slice(2) };
  }
  return res;
}
function srgbToLin(v) { v /= 255; return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }
function lum(hex) {
  const r = parseInt(hex.slice(0, 2), 16), g = parseInt(hex.slice(2, 4), 16), b = parseInt(hex.slice(4, 6), 16);
  return 0.2126 * srgbToLin(r) + 0.7152 * srgbToLin(g) + 0.0722 * srgbToLin(b);
}
function ratio(fg, bg) { const a = lum(fg) + 0.05, b = lum(bg) + 0.05; return a > b ? a / b : b / a; }
function blend(fgHex, bgHex, alpha) {
  const c = (i) => Math.round(parseInt(fgHex.slice(i, i + 2), 16) * alpha + parseInt(bgHex.slice(i, i + 2), 16) * (1 - alpha));
  return [c(0), c(2), c(4)].map((x) => x.toString(16).padStart(2, "0")).join("");
}
const light = parsePalette("CiyiLightPalette"), dark = parsePalette("CiyiDarkPalette"), acc = parseAccents();
const rows = [];
function add(theme, accentName, label, fg, bg, note, need = 4.5) {
  const r = ratio(fg, bg);
  rows.push({ theme, accent: accentName, label, fg: "#" + fg, bg: "#" + bg, ratio: r, need, ok: r >= need, note });
}
for (const [tname, P] of [["LIGHT", light], ["DARK", dark]]) {
  for (const mode of ["SAGE", "MIST", "CLAY", "PLUM"]) {
    const a = acc[mode][tname.toLowerCase()], soft = acc._soft[mode][tname.toLowerCase()];
    const isSage = mode === "SAGE";
    const surfBg = [["bg", P.bg], ["surface", P.surface]];
    for (const [bgName, bgHex] of surfBg) {
      for (const [fgName, need, note] of [["ink", 4.5, "正文"], ["inkSoft", 4.5, "次要正文"], ["muted", 4.5, "辅助/说明文字"], ["warn", 4.5, "错误/警示文字"], ["hard", 4.5, "困难档文字"]]) {
        add(tname, mode, `${fgName} / ${bgName}`, P[fgName], bgHex, note, need);
      }
      add(tname, mode, `accent / ${bgName}`, a, bgHex, "强调文字/按钮文字", 4.5);
    }
    add(tname, mode, "accent / accentSoft", a, soft, "选中 chip 文字", 4.5);
    add(tname, mode, "ink / accentSoft", P.ink, soft, "accentSoft 面板正文", 4.5);
    add(tname, mode, "inkSoft / accentSoft", P.inkSoft, soft, "accentSoft 面板次要", 4.5);
    add(tname, mode, "muted / accentSoft", P.muted, soft, "accentSoft 面板辅助", 4.5);
    // 禁用态（alpha 0.38 over bg / surface）
    for (const [bgName, bgHex] of surfBg) {
      for (const [fgName, note] of [["ink", "禁用正文"], ["muted", "禁用辅助"]]) {
        add(tname, mode, `disabled ${fgName}@0.38 / ${bgName}`, blend(P[fgName], bgHex, 0.38), bgHex, note, 4.5);
      }
      add(tname, mode, `disabled accent@0.38 / ${bgName}`, blend(a, bgHex, 0.38), bgHex, "禁用强调", 4.5);
    }
    add(tname, mode, "faintHint muted@0.45 / bg", blend(P.muted, P.bg, 0.45), P.bg, "FaintHint 小字", 4.5);
    add(tname, mode, "faintHint muted@0.45 / surface", blend(P.muted, P.surface, 0.45), P.surface, "FaintHint 小字", 4.5);
  }
}
if (md) {
  console.log("| 主题 | 强调色 | 对 | 前景 | 背景 | 对比度 | 要求 | 结果 | 说明 |");
  console.log("|------|--------|----|------|------|--------|------|------|------|");
  for (const r of rows) console.log(`| ${r.theme} | ${r.accent} | ${r.label} | ${r.fg} | ${r.bg} | ${r.ratio.toFixed(2)} | ≥${r.need} | ${r.ok ? "PASS" : "FAIL"} | ${r.note} |`);
} else {
  for (const r of rows) if (!r.ok) console.log(`FAIL ${r.theme}/${r.accent} ${r.label} ${r.fg} on ${r.bg} = ${r.ratio.toFixed(2)} (<${r.need}) [${r.note}]`);
}
const byKey = new Map();
for (const r of rows) {
  const k = `${r.theme} (${r.label} ${r.fg} on ${r.bg})`;
  if (!byKey.has(k) || r.accent === "SAGE") byKey.set(k, r);
}
const fails = rows.filter((r) => !r.ok);
console.log(`\nTOTAL=${rows.length} FAIL=${fails.length}（全部 4 强调色 × 主题均计；同一对不同强调色重复计）`);
console.log("SAGE 主强调色失败项：");
for (const r of rows.filter((r) => !r.ok && r.accent === "SAGE")) console.log(`  ${r.theme} ${r.label} ${r.fg} on ${r.bg} = ${r.ratio.toFixed(2)} (<${r.need}) [${r.note}]`);
