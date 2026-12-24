#!/usr/bin/env node
"use strict";
// F-88-1 复验断言器：node f881-assert.cjs <nodes.txt> <case>
// case: init | dismiss | land | default | nobanner
const fs = require("node:fs");
const file = process.argv[2], kase = process.argv[3];
const rows = [];
for (const line of fs.readFileSync(file, "utf8").split(/\r?\n/)) {
  const p = line.split(" | "); if (p.length < 6) continue;
  let t = "", cd = "", cls = ""; try { t = JSON.parse(p[0]); cd = JSON.parse(p[1]); cls = p[3]; } catch { continue; }
  const b = p[5].match(/\[(\d+),(\d+)\]\[(\d+),(\d+)\]/); if (!b) continue;
  rows.push({ t, cd, cls, x1: +b[1], y1: +b[2], x2: +b[3], y2: +b[4], h: +b[4] - +b[2], w: +b[3] - +b[1] });
}
const byText = (re) => rows.find((r) => re.test(r.t));
const byDesc = (re) => rows.find((r) => re.test(r.cd));
const countText = (s) => rows.filter((r) => r.t === s).length;
const countDesc = (s) => rows.filter((r) => r.cd === s).length;
let bad = 0;
function chk(name, ok, detail) { if (!ok) bad++; console.log((ok ? "PASS" : "FAIL") + " | " + kase + " | " + name + " | " + detail); }
const boxOf = (r) => `[${r.x1},${r.y1}][${r.x2},${r.y2}]`;
const overlap = (a, b) => !(a.x2 <= b.x1 || b.x2 <= a.x1 || a.y2 <= b.y1 || b.y2 <= a.y1);
const word = byText(/^system$/);
const meaning = byText(/^n\. 系统；体系/);
const phonetic = byText(/^\/ˈs[ɪi]stəm\/$/);
const banner = byDesc(/^每日队列自适应建议/);
const bannerDesc = byText(/^积压约 400 词/);
const chipsOk = countDesc("生词") > 0 && countDesc("熟词") > 0 && countDesc("模糊") > 0;
const legend = rows.filter((r) => /上滑提交/.test(r.t)).length;

if (kase === "init") {
  chk("banner_present", !!banner, banner ? `banner=[${banner.x1},${banner.y1}][${banner.x2},${banner.y2}]` : "missing");
  chk("compact_banner_single_line", !!bannerDesc && bannerDesc.h <= 70, bannerDesc ? `descH=${bannerDesc.h}` : "missing");
  chk("word_visible_h>=100", !!word && word.h >= 100 && word.h <= 145, word ? `h=${word.h} box=[${word.x1},${word.y1}][${word.x2},${word.y2}]` : "missing");
  chk("meaning_visible_h>=60", !!meaning && meaning.h >= 60, meaning ? `h=${meaning.h}` : "missing");
  chk("no_overlap_banner_card", !!banner && !!word && word.y1 >= banner.y2, banner && word ? `bannerBottom=${banner.y2} cardTop=${word.y1} gap=${word.y1 - banner.y2}` : "n/a");
} else if (kase === "dismiss") {
  const root = rows[0] || { x2: 1080, y2: 900 }; const SW = root.x2, SH = root.y2;
  chk("banner_gone", !banner && !bannerDesc, banner ? "still present" : "gone");
  // F-88-1 判据：回位后词头/释义可读（≥113px 量级；允许 100..145 区间，破损态为 46/27px）
  chk("word_h>=100(readable)", !!word && word.h >= 100 && word.h <= 145, word ? `h=${word.h} box=${boxOf(word)}` : "missing");
  chk("meaning_h>=100(readable)", !!meaning && meaning.h >= 100, meaning ? `h=${meaning.h}` : "missing");
  chk("word_in_viewport", !!word && word.x1 >= 0 && word.x2 <= SW && word.y2 <= SH, word ? `box=${boxOf(word)} screen=${SW}x${SH}` : "missing");
  chk("meaning_in_viewport", !!meaning && meaning.x1 >= 0 && meaning.x2 <= SW && meaning.y2 <= SH, meaning ? `box=${boxOf(meaning)} screen=${SW}x${SH}` : "missing");
  chk("word_meaning_no_overlap", !!word && !!meaning && !overlap(word, meaning), word && meaning ? `word=${boxOf(word)} meaning=${boxOf(meaning)}` : "missing");
  // 89 修复后 900/760 去横幅走 tight 单滚动列：档位允许在首屏下方（由 matrix 滚动步骤核实可达）；若在首屏则须不与词头重叠
  if (chipsOk) {
    const chip = byDesc(/^熟词$/);
    chk("no_overlap_word_chips", !!word && !!chip && chip.y1 >= word.y2, word && chip ? `wordBottom=${word.y2} chipsTop=${chip.y1}` : "n/a");
  } else {
    console.log("INFO | " + kase + " | chips below fold（tight 单滚动列；由 matrix 滚动步骤 d* -*-chips-reachable 核实可达）");
  }
} else if (kase === "land") {
  chk("banner_present", !!banner, banner ? `banner=[${banner.x1},${banner.y1}][${banner.x2},${banner.y2}]` : "missing");
  chk("word_visible_h>=100", !!word && word.h >= 100 && word.h <= 145, word ? `h=${word.h}` : "missing");
  chk("phonetic_full_h>=50", !!phonetic && phonetic.h >= 50, phonetic ? `h=${phonetic.h} box=[${phonetic.x1},${phonetic.y1}][${phonetic.x2},${phonetic.y2}]` : "missing");
  chk("meaning_visible_h>=140", !!meaning && meaning.h >= 140, meaning ? `h=${meaning.h}` : "missing");
  chk("chips_visible", chipsOk, `生词=${countDesc("生词")} 熟词=${countDesc("熟词")}`);
  chk("legend_absent", legend === 0, `legendHits=${legend}`);
} else if (kase === "default") {
  chk("standard_banner_2line", !!banner && banner.h >= 300 && !!bannerDesc && bannerDesc.h >= 90, banner ? `bannerH=${banner.h} descH=${bannerDesc ? bannerDesc.h : "na"}` : "missing");
  chk("legend_present", legend > 0, `legendHits=${legend}`);
  chk("word_visible_h>=100", !!word && word.h >= 100 && word.h <= 145, word ? `h=${word.h}` : "missing");
  chk("meaning_visible", !!meaning && meaning.h >= 60, meaning ? `h=${meaning.h}` : "missing");
  chk("chips_visible", chipsOk, `生词=${countDesc("生词")} 熟词=${countDesc("熟词")}`);
} else if (kase === "nobanner") {
  chk("banner_absent", !banner && !bannerDesc, banner ? "present" : "absent");
  chk("word_h>=100", !!word && word.h >= 100 && word.h <= 145, word ? `h=${word.h} box=[${word.x1},${word.y1}][${word.x2},${word.y2}]` : "missing");
  chk("meaning_visible", !!meaning && meaning.h >= 60, meaning ? `h=${meaning.h}` : "missing");
  chk("chips_visible", chipsOk, `生词=${countDesc("生词")} 熟词=${countDesc("熟词")}`);
} else { console.log("unknown case " + kase); process.exit(2); }
process.exit(bad ? 1 : 0);
