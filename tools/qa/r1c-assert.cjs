#!/usr/bin/env node
"use strict";
// R1-c(89) 复验断言器（配合各轮 save 出来的 *.nodes.txt；格式 "text" | "desc" | rid | Class | clickable | [x1,y1][x2,y2]）
// 用法: node r1c-assert.cjs <case> <nodes.txt> [options]
// case: txt02 | txt03 | txt04 | txt01 | df07 | ui04 | a11y02 | a11y03 | td02 | touch-scan
//   txt02 <nodes>：断言不出现「其它」(TXT-02 其它→其他)
//   txt03 <nodes>：词表提示不得含「用搜索可进一步缩小范围」；须含「顶栏」或「返回」且含「搜索」；词表页顶栏「返回」入口存在
//   txt04 <topbar.nodes> <drawer.nodes> <expectLabel>：顶栏 desc 与抽屉标题含 expectLabel 且一致（无 expectLabel 时只打印抽取到的导入入口）
//   txt01 <nodes...> [--forbid <term>]：抽取 词库/词本 术语计数；--forbid 后对含该词的文本/desc 判 FAIL
//   df07 <nodes> <substring> [--screen 1080x2340]：断言可见节点含 substring 且在屏内（DF-07 / F-87-1 提示可见）
//   ui04 <nodes> [--screen 1080x2340]：studyFailed 覆盖层存在，且与卡背手势提示/进度失败消息节点 bbox 不相交（让位）
//   a11y02 <nodes>：存在显式「多选」入口（text/desc 含 多选 且 clickable=true）
//   a11y03 <nodes> [--min 132]：上移词性/下移词性 控制 bounds 宽高 ≥ min(px)（48dp=132px@440）
//   td02 <nodes> [substring=恢复] [--screen 1080x2340] [--margin 22]：恢复提示文本在屏内且距底 ≥margin(8dp=22px)，h≥30
//   touch-scan <nodes...> [--min 132]：扫描 clickable=true 且含 text/desc 的 in-app 节点，任一边 < min 即 FAIL（列出）
const fs = require("node:fs");
const argv = process.argv.slice(2);
const kase = argv.shift();
function opt(name, def) { const i = argv.indexOf("--" + name); if (i < 0) return def; const v = argv[i + 1]; argv.splice(i, 2); return v; }
const screen = (opt("screen", "1080x2340") || "1080x2340").split("x").map(Number);
const minPx = Number(opt("min", "132"));
const margin = Number(opt("margin", "22"));
function load(file) {
  const rows = [];
  for (const line of fs.readFileSync(file, "utf8").split(/\r?\n/)) {
    const p = line.split(" | "); if (p.length < 6) continue;
    let t = "", cd = "", cls = ""; try { t = JSON.parse(p[0]); cd = JSON.parse(p[1]); cls = p[3]; } catch { continue; }
    const b = p[5].match(/\[(\d+),(\d+)\]\[(\d+),(\d+)\]/); if (!b) continue;
    const x1 = +b[1], y1 = +b[2], x2 = +b[3], y2 = +b[4];
    rows.push({ t, cd, cls, click: p[4] === "true", x1, y1, x2, y2, w: x2 - x1, h: y2 - y1 });
  }
  return rows;
}
let bad = 0;
function chk(name, ok, detail) { if (!ok) bad++; console.log((ok ? "PASS" : "FAIL") + " | " + kase + " | " + name + " | " + detail); }
function note(s) { console.log("INFO | " + kase + " | " + s); }
function overlap(a, b) { return !(a.x2 <= b.x1 || b.x2 <= a.x1 || a.y2 <= b.y1 || b.y2 <= a.y1); }
function box(r) { return `[${r.x1},${r.y1}][${r.x2},${r.y2}]`; }

if (kase === "txt02") {
  const rows = load(argv[0]);
  const hits = rows.filter((r) => (r.t + r.cd).includes("其它"));
  chk("no_其它", hits.length === 0, `hits=${hits.length}` + (hits.length ? " e.g. " + JSON.stringify(hits[0].t || hits[0].cd) : ""));
} else if (kase === "txt03") {
  const rows = load(argv[0]);
  const hint = rows.find((r) => /仅列前|仅显示前|仅显示前\s*\d+|只显示前/.test(r.t) && /400|上限/.test(r.t));
  chk("hint_present", !!hint, hint ? `text="${hint.t}" box=${box(hint)}` : "未找到截断提示行（需在 >400 行的集合词表页，如 新入待学）");
  const htxt = hint ? hint.t : rows.map((r) => r.t).join("\n");
  chk("no_misleading_search", !htxt.includes("用搜索可进一步缩小范围"), htxt ? "提示文本=" + htxt.slice(0, 80) : "无提示");
  chk("points_to_topbar_or_back", /(顶栏|返回)/.test(htxt) && /搜索/.test(htxt), htxt.slice(0, 80));
  chk("back_entry_present", rows.some((r) => (r.cd === "返回" || r.t === "返回") && r.click), "词表页顶栏「返回」clickable 入口（词表页无页内搜索，提示须指向返回顶栏搜索）");
} else if (kase === "txt04") {
  const tb = load(argv[0]), dw = load(argv[1]), expect = argv[2] || "";
  const tbImp = tb.filter((r) => r.cd.includes("导入") || r.t.includes("导入")).map((r) => r.cd || r.t);
  const dwImp = dw.filter((r) => (r.t.includes("导入") || r.cd.includes("导入")) && r.t.length <= 20).map((r) => r.cd || r.t);
  note("topbar import labels=" + JSON.stringify(tbImp));
  note("drawer import labels=" + JSON.stringify([...new Set(dwImp)]));
  if (!expect) { note("未给 expectLabel（仅抽取，待 Dev 文案定稿后传参断言）"); }
  else {
    chk("topbar_has_expect", tbImp.some((s) => s.includes(expect)), `topbar=${JSON.stringify(tbImp)} expect=${expect}`);
    chk("drawer_has_expect", dwImp.some((s) => s.includes(expect)), `drawer=${JSON.stringify([...new Set(dwImp)])} expect=${expect}`);
  }
} else if (kase === "txt01") {
  const forbid = opt("forbid", "");
  let ck = 0, cb = 0; const files = argv.filter((a) => fs.existsSync(a));
  const forbidHits = [];
  for (const f of files) for (const r of load(f)) {
    const s = r.t + r.cd;
    if (s.includes("词库")) ck++; if (s.includes("词本")) cb++;
    if (forbid && s.includes(forbid)) forbidHits.push((fs.basename(f)) + ":" + (r.t || r.cd));
  }
  note(`files=${files.length} 词库hits=${ck} 词本hits=${cb}`);
  if (forbid) chk(`no_forbid_${forbid}`, forbidHits.length === 0, `hits=${forbidHits.length} ` + forbidHits.slice(0, 5).join(" / "));
  else note("未传 --forbid <term>（仅抽取计数）");
} else if (kase === "df07") {
  const rows = load(argv[0]), sub = argv[1] || "";
  const hits = rows.filter((r) => (r.t + r.cd).includes(sub) && r.x1 >= 0 && r.y1 >= 0 && r.x2 <= screen[0] && r.y2 <= screen[1] && r.w > 0 && r.h >= 30);
  chk("message_visible", hits.length > 0, `sub="${sub}" visibleHits=${hits.length}` + (hits[0] ? ` first=${JSON.stringify(hits[0].t || hits[0].cd)} box=${box(hits[0])}` : "（详情页未渲染或不在屏内）"));
} else if (kase === "ui04") {
  const rows = load(argv[0]);
  const ov = rows.find((r) => (r.t + r.cd).includes("保存或载入未完成"));
  chk("overlay_present", !!ov, ov ? `${JSON.stringify(ov.t || ov.cd)} box=${box(ov)}` : "未找到 studyFailed 覆盖层（需持锁翻面触发）");
  if (ov) {
    const others = rows.filter((r) => r !== ov && /(轻点选档位|上滑提交|右滑回正面|上滑提交 · 轻点选档位)/.test(r.t + r.cd));
    const msgs = rows.filter((r) => r !== ov && /(进度刷新失败|已保留上次结果)/.test(r.t + r.cd));
    const badOv = others.filter((r) => overlap(ov, r));
    chk("no_overlap_card_hint", badOv.length === 0, badOv.length ? badOv.map(box).join(",") : `cardHintHits=${others.length}（0 或已让位）`);
    chk("no_overlap_fail_message", msgs.every((r) => !overlap(ov, r)), `msgHits=${msgs.length}`);
    chk("overlay_in_screen", ov.x2 <= screen[0] && ov.y2 <= screen[1], box(ov));
  }
} else if (kase === "a11y02") {
  const rows = load(argv[0]);
  const hit = rows.find((r) => /多选/.test(r.t + r.cd) && r.click);
  chk("multi_select_entry_clickable", !!hit, hit ? `${JSON.stringify(hit.t || hit.cd)} box=${box(hit)}` : "未找到 clickable 的「多选」入口");
} else if (kase === "a11y03") {
  const rows = load(argv[0]);
  for (const label of ["上移词性", "下移词性"]) {
    const cand = rows.filter((r) => (r.t === label || r.cd === label));
    if (!cand.length) { chk(label + "_present", false, "未找到（设置→卡片字段需展开并滚动到排序区）"); continue; }
    const best = cand.reduce((a, b) => (b.w * b.h > a.w * a.h ? b : a));
    chk(label + "_touch>=48dp", best.w >= minPx && best.h >= minPx, `${best.w}x${best.h}px box=${box(best)} clickable=${best.click} min=${minPx}px`);
  }
} else if (kase === "td02") {
  const rows = load(argv[0]); const sub = argv[1] && !argv[1].startsWith("--") ? argv[1] : "恢复";
  const hits = rows.filter((r) => r.t.includes(sub) && r.h >= 30 && r.w >= 40);
  if (!hits.length) chk("restore_text_present", false, `sub="${sub}" 无命中`);
  for (const h of hits.slice(0, 6)) chk("restore_text_in_view", h.y2 <= screen[1] - margin && h.x1 >= 0 && h.x2 <= screen[0], `${JSON.stringify(h.t.slice(0, 40))} box=${box(h)} bottomMargin=${screen[1] - h.y2}px`);
} else if (kase === "touch-scan") {
  const files = argv.filter((a) => fs.existsSync(a));
  let n = 0; const smalls = [];
  for (const f of files) for (const r of load(f)) {
    if (!r.click) continue; const lab = r.cd || r.t; if (!lab) continue; // 无标签可点节点由 a11y 扫描单列
    if (/quicksearchbox|systemui|DocumentsUI|com\.android\./i.test(r.cls)) continue;
    n++;
    if (r.w < minPx || r.h < minPx) smalls.push(`${fs.basename(f)} "${lab}" ${r.w}x${r.h} ${box(r)}`);
  }
  chk("no_clickable_below_48dp", smalls.length === 0, `checked=${n} small=${smalls.length}` + (smalls.length ? " :: " + smalls.slice(0, 8).join(" | ") : ""));
} else { console.log("unknown case " + kase); process.exit(2); }
console.log(`RESULT ${kase} bad=${bad}`);
process.exit(bad ? 1 : 0);
