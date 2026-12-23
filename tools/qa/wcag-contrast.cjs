#!/usr/bin/env node
"use strict";
// WCAG 2.x 对比度核验（A11Y-01 token 用）：解析 Theme.kt 调色板 → 计算文本/底色对比例
// 口径 v2（2026-12-23，R1-c 89 Dev 定稿，经 PM 确认方向：禁用态用实体 token 达标色值、FaintHint 文字为不透明 muted）：
//   - 常规文字 16 对/主题/强调色：ink/inkSoft/muted/warn/hard/accent 对 bg 与 surface；accent/ink/inkSoft/muted 对 accentSoft；
//   - 禁用文字 3 对：CiyiPalette.disabled 对 bg / surface / accentSoft（缺 disabled token → FAIL 提示 token 缺失）；
//   - FaintHint 2 对：文字实际为 CiyiMuted 100% 不透明 → muted 对 bg / surface（Alpha.faintHint=0.45 仅装饰线，不参与文字对比度）。
//   合计 21 对 × 2 主题 × 4 强调色 = 168 项。
// 旧口径复现：--legacy-alpha（88 及之前：禁用=ink/muted/accent @0.38 与背景 alpha 合成；FaintHint=muted @0.45 合成）→ 24 对 × 8 = 192 项；
//   注：alpha 0.38/0.45 合成在任何调色板下数学上均无法达到 4.5（0.38 浅底最高约 2.7），故 89 起改用实体 token。
// 用法: node wcag-contrast.cjs [Theme.kt 路径] [--md] [--legacy-alpha]
const fs = require("node:fs");
const themePath = process.argv.find((a) => a.endsWith(".kt")) || require("node:path").join(__dirname, "..", "..", "app", "src", "main", "java", "com", "ciyi", "app", "ui", "Theme.kt");
const md = process.argv.includes("--md");
const legacyAlpha = process.argv.includes("--legacy-alpha");
const src = fs.readFileSync(themePath, "utf8");

function parsePalette(name) {
  const m = src.match(new RegExp(name + "\\s*=\\s*CiyiPalette\\(([\\s\\S]*?)\\)\\s*\\n", "m"));
  if (!m) throw new Error("palette not found: " + name);
  const out = {};
  for (const line of m[1].split(/\r?\n/)) {
    const mm = line.match(/^\s*(\w+)\s*=\s*Color\(0x([0-9A-Fa-f]{8})\)/);
    if (mm) out[mm[1]] = mm[2].slice(2);
  }
  return out;
}
function parseAccents() {
  const res = { _soft: {} };
  for (const mode of ["SAGE", "MIST", "CLAY", "PLUM"]) {
    const line = src.split(/\r?\n/).find((l) => l.includes("AccentMode." + mode + " ->"));
    const cols = [...line.matchAll(/0x([0-9A-Fa-f]{8})/g)].map((x) => x[1].slice(2));
    res[mode] = { dark: cols[0], light: cols[1] }; // 顺序：if (dark) 深色 else 浅色
  }
  const block = src.match(/accentSoftColor\(dark: Boolean\): Color = when \(this\) \{([\s\S]*?)\n\}/);
  if (block) for (const line of block[1].split(/\r?\n/)) {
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
function add(theme, accentName, label, fg, bg, note, need = 4.5, forceFail = false) {
  const r = ratio(fg, bg);
  rows.push({ theme, accent: accentName, label, fg: fg ? "#" + fg : "-", bg: "#" + bg, ratio: r, need, ok: !forceFail && r >= need, note });
}
for (const [tname, P] of [["LIGHT", light], ["DARK", dark]]) {
  for (const mode of ["SAGE", "MIST", "CLAY", "PLUM"]) {
    const a = acc[mode][tname.toLowerCase()], soft = acc._soft[mode][tname.toLowerCase()];
    const surfBg = [["bg", P.bg], ["surface", P.surface]];
    for (const [bgName, bgHex] of surfBg) {
      for (const [fgName, note] of [["ink", "正文"], ["inkSoft", "次要正文"], ["muted", "辅助/说明文字"], ["warn", "错误/警示文字"], ["hard", "困难档文字"]]) {
        add(tname, mode, `${fgName} / ${bgName}`, P[fgName], bgHex, note);
      }
      add(tname, mode, `accent / ${bgName}`, a, bgHex, "强调文字/按钮文字");
    }
    add(tname, mode, "accent / accentSoft", a, soft, "选中 chip 文字");
    add(tname, mode, "ink / accentSoft", P.ink, soft, "accentSoft 面板正文");
    add(tname, mode, "inkSoft / accentSoft", P.inkSoft, soft, "accentSoft 面板次要");
    add(tname, mode, "muted / accentSoft", P.muted, soft, "accentSoft 面板辅助");
    if (legacyAlpha) {
      for (const [bgName, bgHex] of surfBg) {
        for (const [fgName, note] of [["ink", "禁用正文"], ["muted", "禁用辅助"]]) add(tname, mode, `disabled ${fgName}@0.38 / ${bgName}`, blend(P[fgName], bgHex, 0.38), bgHex, note + "（旧口径 alpha 合成）");
        add(tname, mode, `disabled accent@0.38 / ${bgName}`, blend(a, bgHex, 0.38), bgHex, "禁用强调（旧口径 alpha 合成）");
      }
      add(tname, mode, "faintHint muted@0.45 / bg", blend(P.muted, P.bg, 0.45), P.bg, "FaintHint 小字（旧口径 alpha 合成）");
      add(tname, mode, "faintHint muted@0.45 / surface", blend(P.muted, P.surface, 0.45), P.surface, "FaintHint 小字（旧口径 alpha 合成）");
    } else {
      // 禁用态：实体 token CiyiPalette.disabled（CiyiDisabled）对 bg / surface / accentSoft
      if (P.disabled) {
        add(tname, mode, "disabled(CiyiDisabled) / bg", P.disabled, P.bg, "禁用文字（实体 token）");
        add(tname, mode, "disabled(CiyiDisabled) / surface", P.disabled, P.surface, "禁用文字（实体 token）");
        add(tname, mode, "disabled(CiyiDisabled) / accentSoft", P.disabled, soft, "禁用文字（实体 token）");
      } else {
        add(tname, mode, "disabled token MISSING / bg", "-", P.bg, "缺 CiyiPalette.disabled 实体 token", 4.5, true);
        add(tname, mode, "disabled token MISSING / surface", "-", P.surface, "缺 CiyiPalette.disabled 实体 token", 4.5, true);
        add(tname, mode, "disabled token MISSING / accentSoft", "-", soft, "缺 CiyiPalette.disabled 实体 token", 4.5, true);
      }
      // FaintHint：文字为 CiyiMuted 100% 不透明（0.45 仅装饰线，不参与文字对比度）
      add(tname, mode, "faintHint muted(100%) / bg", P.muted, P.bg, "FaintHint 文字= muted 不透明");
      add(tname, mode, "faintHint muted(100%) / surface", P.muted, P.surface, "FaintHint 文字= muted 不透明");
    }
  }
}
const decor = [];
for (const [tname, P] of [["LIGHT", light], ["DARK", dark]]) {
  for (const [bgName, bgHex] of [["bg", P.bg], ["surface", P.surface]]) {
    decor.push({ theme: tname, label: `decorative divider muted@0.45 / ${bgName}`, ratio: ratio(blend(P.muted, bgHex, 0.45), bgHex) });
  }
}
const modeLabel = legacyAlpha ? "legacy-alpha（旧口径：alpha 0.38/0.45 合成，192 项）" : "v2（CiyiDisabled 实体 token + FaintHint muted 不透明，168 项；装饰线 alpha 另列不入表）";
if (md) {
  console.log(`<!-- wcag-contrast.cjs 口径: ${modeLabel}; theme=${themePath} -->`);
  console.log("| 主题 | 强调色 | 对 | 前景 | 背景 | 对比度 | 要求 | 结果 | 说明 |");
  console.log("|------|--------|----|------|------|--------|------|------|------|");
  for (const r of rows) console.log(`| ${r.theme} | ${r.accent} | ${r.label} | ${r.fg} | ${r.bg} | ${r.ratio.toFixed(2)} | ≥${r.need} | ${r.ok ? "PASS" : "FAIL"} | ${r.note} |`);
  if (!legacyAlpha) {
    console.log("");
    console.log("### 装饰项（非文字，不参与文字对比度判定，仅备注）");
    console.log("| 主题 | 项 | 合成对比度 | 说明 |");
    console.log("|------|----|-----------|------|");
    for (const d of decor) console.log(`| ${d.theme} | ${d.label} | ${d.ratio.toFixed(2)} | Alpha.faintHint=0.45 仅用于 FaintHint 分隔线/SpellingScreen 分隔线（Box/背景），非文字 |`);
  }
} else {
  for (const r of rows) if (!r.ok) console.log(`FAIL ${r.theme}/${r.accent} ${r.label} ${r.fg} on ${r.bg} = ${r.ratio.toFixed(2)} (<${r.need}) [${r.note}]`);
  if (!legacyAlpha) for (const d of decor) console.log(`DECOR(非文字/不计判定) ${d.theme} ${d.label} = ${d.ratio.toFixed(2)} [装饰分隔线，0.45 alpha 仅用于非文字元素]`);
}
const fails = rows.filter((r) => !r.ok);
console.log(`\n口径: ${modeLabel}`);
console.log(`TOTAL=${rows.length} FAIL=${fails.length}（4 强调色 × 2 主题均计；装饰项不计入）`);
if (fails.length) {
  console.log("SAGE 主强调色失败项：");
  for (const r of rows.filter((r) => !r.ok && r.accent === "SAGE")) console.log(`  ${r.theme} ${r.label} ${r.fg} on ${r.bg} = ${r.ratio.toFixed(2)} (<${r.need}) [${r.note}]`);
}
process.exit(fails.length ? 1 : 0);
