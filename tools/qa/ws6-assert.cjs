#!/usr/bin/env node
"use strict";
// WS6/A（91 应用内自动更新）节点/prefs/权限/备份/缓存断言器（配合 S1–S7；UI 文案按方案 §5.4，最终以 Dev 实现为准，可用 --text 参数覆盖）
// 用法: node tools/qa/ws6-assert.cjs <case> <file...> [options]
//   prefs <ciyi_updates.xml> [--enabled true|false] [--last-attempt-zero] [--last-attempt-after ms] [--last-attempt-before ms] [--last-attempt-recent min] [--pending N] [--pending-absent]
//   card <nodes.txt> [--status <substr>] [--copy-required] : 应用更新卡（标题/开关/当前版本/检查更新 ≥132px/文案关键词）
//   dialog <nodes.txt> [--ver 1.29.1] [--code 91] : 新版弹窗（发现新版本 / 稍后 / 立即更新|继续安装 ≥132px / 当前版本）
//   update-perms <badging.txt> --expect 4|5|6 : 权限分阶段（4 基础；5 +INTERNET；6 +REQUEST_INSTALL_PACKAGES）
//   backup-no-updates <export.json> : 导出 JSON 不含 ciyi_updates（last_attempt_ms/pending_apk_version/ciyi_updates）
//   no-part <ls 输出.txt> [--expect-apk <name>] : cacheDir/updates 无 .part；可选期望存在某 .apk
//   visible <nodes.txt> <substr> | absent <nodes.txt> <substr> : 节点可见/不含子串
const fs = require("node:fs");
const argv = process.argv.slice(2);
const kase = argv.shift();
function opt(name, def) { const i = argv.indexOf("--" + name); if (i < 0) return argv.includes("--" + name) ? true : def; const v = argv[i + 1]; argv.splice(i, 2); return v; }
let bad = 0;
function chk(name, ok, detail) { if (!ok) bad++; console.log((ok ? "PASS" : "FAIL") + " | " + kase + " | " + name + " | " + detail); }
function info(s) { console.log("INFO | " + kase + " | " + s); }
function loadNodes(file) {
  const rows = [];
  for (const line of fs.readFileSync(file, "utf8").split(/\r?\n/)) {
    const p = line.split(" | "); if (p.length < 6) continue;
    let t = "", cd = ""; try { t = JSON.parse(p[0]); cd = JSON.parse(p[1]); } catch { continue; }
    const b = p[5].match(/\[(\d+),(\d+)\]\[(\d+),(\d+)\]/); if (!b) continue;
    rows.push({ t, cd, click: p[4] === "true", x1: +b[1], y1: +b[2], x2: +b[3], y2: +b[4], w: +b[3] - +b[1], h: +b[4] - +b[2] });
  }
  return rows;
}
const box = (r) => `[${r.x1},${r.y1}][${r.x2},${r.y2}]`;
// 文本节点在 Compose TextButton 内只占文字大小；取包含其中心的 clickable 容器（最小面积）作触控目标
function touchTarget(rows, target) {
  const cx = (target.x1 + target.x2) / 2, cy = (target.y1 + target.y2) / 2;
  const cands = rows.filter((r) => r.click && cx >= r.x1 && cx <= r.x2 && cy >= r.y1 && cy <= r.y2);
  cands.sort((a, b) => a.w * a.h - b.w * b.h);
  return cands[0] || target;
}

if (kase === "prefs") {
  const file = argv[0]; const x = fs.readFileSync(file, "utf8");
  const get = (name) => { const m = x.match(new RegExp(`<(boolean|long|int|string) name="${name}" value="([^"]*)"`)); return m ? { type: m[1], val: m[2] } : null; };
  const en = get("enabled"), la = get("last_attempt_ms"), pe = get("pending_apk_version"), ls = get("last_seen_version_code");
  info(`enabled=${en ? en.val : "(absent)"} last_attempt_ms=${la ? la.val : "(absent)"} pending_apk_version=${pe ? pe.val : "(absent)"} last_seen_version_code=${ls ? ls.val : "(absent)"}`);
  const expEnRaw = opt("enabled", "");
  const expEn = expEnRaw === "1" ? "true" : expEnRaw === "0" ? "false" : expEnRaw;
  if (expEn !== "") chk("enabled==" + expEn, (en ? en.val : "true") === expEn, en ? en.val : "absent(默认 true)");
  const expZero = argv.includes("--last-attempt-zero"); if (expZero) chk("last_attempt_zero", !la || la.val === "0", la ? la.val : "absent");
  const after = opt("last-attempt-after", null); if (after !== null) chk("last_attempt_after", !!la && +la.val >= +after, `${la ? la.val : "absent"} >= ${after}`);
  const before = opt("last-attempt-before", null); if (before !== null) chk("last_attempt_before", !!la && +la.val <= +before, `${la ? la.val : "absent"} <= ${before}`);
  const recent = opt("last-attempt-recent", null); if (recent !== null) chk("last_attempt_recent", !!la && Math.abs(Date.now() - +la.val) <= +recent * 60000, `${la ? la.val : "absent"} within ${recent}min`);
  const pend = opt("pending", null); if (pend !== null) chk("pending==" + pend, !!pe && pe.val === String(pend), pe ? pe.val : "absent");
  if (argv.includes("--pending-absent")) chk("pending_absent", !pe || pe.val === "0", pe ? pe.val : "absent");
} else if (kase === "card") {
  const rows = loadNodes(argv[0]);
  const has = (sub) => rows.find((r) => (r.t + r.cd).includes(sub));
  chk("title_应用更新", !!has("应用更新"), has("应用更新") ? `"${has("应用更新").t || has("应用更新").cd}"` : "missing");
  chk("switch_启动时自动检查更新", !!has("启动时自动检查更新"), has("启动时自动检查更新") ? "present" : "missing");
  const cur = has("当前版本"); chk("current_version_line", !!cur, cur ? `"${cur.t || cur.cd}"` : "missing");
  const btn = rows.find((r) => (r.t === "检查更新" || r.cd === "检查更新") && r.click) || rows.find((r) => (r.t === "检查更新" || r.cd === "检查更新"));
  chk("check_button_present", !!btn, btn ? `"${btn.t || btn.cd}" click=${btn.click} ${box(btn)}` : "missing");
  if (btn) { const tt = touchTarget(rows, btn); if (tt !== btn) chk("check_button_touch>=48dp", tt.h >= 132 && tt.w >= 132, `container=${tt.w}x${tt.h}px ${box(tt)}`); else info(`check_button_touch: dump 无 clickable 容器（text=${btn.w}x${btn.h}px），触控高度以源码 heightIn(min=touchTarget)/wiring 测试为准`); }
  const statusSub = opt("status", "");
  if (statusSub !== "") chk("status_contains", !!has(statusSub), `status="${statusSub}" hit=${!!has(statusSub)}`);
  const kw = ["词库包", "不上传", "只下载", "仅"];
  const copyHits = kw.filter((k) => has(k));
  info("copy keyword hits=" + JSON.stringify(copyHits));
  if (argv.includes("--copy-required")) chk("copy_declares_scope", has("词库包") && (has("不上传") || has("只下载")), "需含「词库包」与「不上传/只下载」说明");
} else if (kase === "dialog") {
  const rows = loadNodes(argv[0]);
  const has = (sub) => rows.find((r) => (r.t + r.cd).includes(sub));
  const title = has("发现新版本") || has("已是最新版本") || has("检查失败");
  chk("new_version_title", !!has("发现新版本"), has("发现新版本") ? `"${has("发现新版本").t || has("发现新版本").cd}"` : "missing");
  const ver = opt("ver", ""), code = opt("code", "");
  if (ver || code) { const tt = rows.map((r) => r.t + r.cd).join(" | "); chk("dialog_shows_version", (!ver || tt.includes(ver)) && (!code || new RegExp("\\(\\s*" + code + "\\s*\\)|（" + code + "）| " + code + " ").test(tt)), `ver=${ver} code=${code}`); }
  const cur = has("当前版本"); chk("dialog_current_version", !!cur, cur ? `"${cur.t || cur.cd}"` : "missing");
  const later = rows.find((r) => r.t === "稍后" || r.cd === "稍后");
  chk("button_稍后", !!later, later ? box(later) : "missing");
  const go = rows.find((r) => (r.t === "立即更新" || r.cd === "立即更新" || r.t === "继续安装" || r.cd === "继续安装"));
  chk("button_立即更新_or_继续安装", !!go, go ? `"${go.t || go.cd}" ${box(go)}` : "missing");
  if (go) { const tt = touchTarget(rows, go); if (tt !== go) chk("primary_button_touch>=48dp", tt.h >= 132 && tt.w >= 80, `container=${tt.w}x${tt.h}px (h>=132)`); else info(`primary_button_touch: dump 无 clickable 容器（text=${go.w}x${go.h}px），触控高度以源码 heightIn(min=touchTarget)/wiring 测试为准`); }
} else if (kase === "update-perms") {
  const txt = fs.readFileSync(argv[0], "utf8");
  const perms = [...txt.matchAll(/uses-permission: name='([^']+)'/g)].map((m) => m[1]);
  const short = perms.map((p) => p.replace("android.permission.", "").replace("com.ciyi.app.", "")).sort();
  const base = ["POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "RECORD_AUDIO", "DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"];
  const exp = opt("expect", "4"); const want = [...base];
  if (exp === "5" || exp === "6") want.push("INTERNET");
  if (exp === "6") want.push("REQUEST_INSTALL_PACKAGES");
  want.sort();
  chk("perm_count==" + exp, short.length === want.length && JSON.stringify(short) === JSON.stringify(want), `actual=${JSON.stringify(short)} expected=${JSON.stringify(want)}`);
  chk("no_unexpected_perm", short.every((p) => want.includes(p)), `extra=${JSON.stringify(short.filter((p) => !want.includes(p)))}`);
} else if (kase === "backup-no-updates") {
  const raw = fs.readFileSync(argv[0], "utf8");
  let j = null; try { j = JSON.parse(raw); } catch (_) {}
  chk("valid_json", !!j, j ? "ok" : "parse fail");
  for (const k of ["last_attempt_ms", "pending_apk_version", "ciyi_updates"]) chk("no_" + k, !raw.includes(k), raw.includes(k) ? "FOUND" : "absent");
} else if (kase === "no-part") {
  const txt = fs.readFileSync(argv[0], "utf8");
  const parts = txt.split(/\r?\n/).filter((l) => l.includes(".part"));
  chk("no_part_files", parts.length === 0, parts.length ? parts.slice(0, 4).join(" | ") : "none");
  const expApk = opt("expect-apk", ""); if (expApk) chk("apk_present", txt.includes(expApk), "expect " + expApk);
} else if (kase === "visible" || kase === "absent") {
  const rows = loadNodes(argv[0]); const sub = argv[1] || "";
  const hits = rows.filter((r) => (r.t + r.cd).includes(sub) && (kase === "absent" || (r.w > 0 && r.h > 0)));
  chk(kase === "visible" ? "visible" : "absent", kase === "visible" ? hits.length > 0 : hits.length === 0, `sub="${sub}" hits=${hits.length}` + (hits[0] ? ` first="${(hits[0].t || hits[0].cd).slice(0, 40)}" ${box(hits[0])}` : ""));
} else { console.log("unknown case " + kase); process.exit(2); }
console.log(`RESULT ${kase} bad=${bad}`);
process.exit(bad ? 1 : 0);
