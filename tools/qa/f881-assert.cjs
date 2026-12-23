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
  chk("banner_gone", !banner && !bannerDesc, banner ? "still present" : "gone");
  // F-88-1 判据：回位后词头/释义可读（≥113px 量级；允许 100..145 区间，破损态为 46/27px）
  chk("word_h>=100(readable)", !!word && word.h >= 100 && word.h <= 145, word ? `h=${word.h} box=[${word.x1},${word.y1}][${word.x2},${word.y2}]` : "missing");
  chk("meaning_h>=100(readable)", !!meaning && meaning.h >= 100, meaning ? `h=${meaning.h}` : "missing");
  chk("chips_visible", chipsOk, `生词=${countDesc("生词")} 模糊=${countDesc("模糊")} 熟词=${countDesc("熟词")}`);
  chk("no_overlap_word_chips", !!word && countDesc("熟词") > 0 && byDesc(/^熟词$/).y1 >= word.y2, word && byDesc(/^熟词$/) ? `wordBottom=${word.y2} chipsTop=${byDesc(/^熟词$/).y1}` : "n/a");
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
