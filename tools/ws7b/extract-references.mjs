#!/usr/bin/env node
// WS7-B 预备补充：从既有 Tatoeba eng-cmn 缓存（只读，零模型成本）为缺口词抽取「参考平行句」供生成时改写。
// 参考句不是最终产物：允许繁体译文（仅作参考，模型须改写为简体）；最终输出仍由 validate.mjs 按 strict 简体校验。
// 用法：node tools/ws7b/extract-references.mjs [--out output/ws7-b/references.tsv]
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import {
  ROOT, OUT_DIR, guardHashes, assertGuardUnchanged, loadGapHeadwords, hasTraditional, hasRareProperNoun, countTargetOccurrences,
} from './lib.mjs';

function option(name, fallback) {
  const i = process.argv.indexOf(name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
}
const outFile = path.resolve(ROOT, option('--out', path.relative(ROOT, path.join(OUT_DIR, 'references.tsv'))));
const cacheDir = path.join(ROOT, '.cache', 'tatoeba');
function bzRead(file) {
  if (!fs.existsSync(file)) throw new Error(`缺少 Tatoeba 缓存：${path.relative(ROOT, file)}（先运行 node tools/ws7a_wordgap.mjs --fetch）`);
  return execFileSync('bzip2', ['-dc', file], { maxBuffer: 1 << 30 }).toString();
}
const clean = s => s.replace(/[\t\r\n]+/g, ' ').trim();

const guardBefore = guardHashes();
const gaps = loadGapHeadwords({});
const gapSet = new Set(gaps.rows.map(w => w.toLowerCase()));
const multiTargets = gaps.rows.map(w => w.toLowerCase()).filter(t => t.includes(' ') || t.includes('-'));

const cmn = new Map();
for (const line of bzRead(path.join(cacheDir, 'cmn_sentences.tsv.bz2')).split('\n')) {
  if (!line) continue;
  const [id, lang, text] = line.split('\t');
  if (lang === 'cmn' && text) cmn.set(id, clean(text));
}
const pairs = [];
const wantedEng = new Set();
for (const line of bzRead(path.join(cacheDir, 'eng-cmn_links.tsv.bz2')).split('\n')) {
  if (!line) continue;
  const [a, b] = line.split('\t');
  if (cmn.has(b)) { pairs.push([a, b]); wantedEng.add(a); }
}
const eng = new Map();
for (const line of bzRead(path.join(cacheDir, 'eng_sentences.tsv.bz2')).split('\n')) {
  if (!line) continue;
  const [id, lang, text] = line.split('\t');
  if (lang === 'eng' && text && wantedEng.has(id)) eng.set(id, clean(text));
}

const best = new Map(); // lower headword -> { en, zh, enId, zhId, score }
let scannedPairs = 0;
for (const [enId, zhId] of pairs) {
  const en = eng.get(enId);
  const zh = cmn.get(zhId);
  if (!en || !zh) continue;
  scannedPairs++;
  if (en.length < 10 || en.length > 160) continue;
  if (!/[.!?]$/.test(en) || /[<>{}\[\]|_*#@~^]/.test(en) || /[\u4e00-\u9fff]/.test(en)) continue;
  const n = en.split(/\s+/).filter(Boolean).length;
  if (n < 5 || n > 18) continue;
  if (zh.length < 4 || zh.length > 120 || !/[\u4e00-\u9fff]/.test(zh)) continue;
  const tokens = (en.toLowerCase().match(/[a-z]+(?:'[a-z]+)*/g) || []);
  const hits = new Set();
  for (const t of tokens) if (gapSet.has(t)) hits.add(t);
  for (const t of multiTargets) if (countTargetOccurrences(en, t) > 0) hits.add(t);
  const trad = hasTraditional(zh) ? 1 : 0;
  for (const target of hits) {
    if (countTargetOccurrences(en, target) !== 1) continue;
    if (hasRareProperNoun(en, target)) continue;
    const score = [trad, Math.abs(n - 9), en.length, zh.length, Number(enId) || Number.MAX_SAFE_INTEGER];
    const cur = best.get(target);
    if (!cur || compare(score, cur.score) < 0) best.set(target, { en, zh, enId, zhId, score });
  }
}

function compare(a, b) {
  for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return a[i] - b[i];
  return 0;
}

fs.mkdirSync(path.dirname(outFile), { recursive: true });
const lines = ['headword\texample_en\texample_zh\tzh_script\ttatoeba_en_id\ttatoeba_zh_id\tsource_ref'];
let withRef = 0;
let simplified = 0;
let traditional = 0;
for (const headword of gaps.rows) {
  const hit = best.get(headword.toLowerCase());
  if (!hit) continue;
  withRef++;
  const script = hasTraditional(hit.zh) ? 'traditional' : 'simplified';
  if (script === 'simplified') simplified++; else traditional++;
  lines.push([headword, hit.en, hit.zh, script, hit.enId, hit.zhId, `tatoeba:${hit.enId}/${hit.zhId}`].map(s => String(s).replace(/[\t\r\n]+/g, ' ')).join('\t'));
}
fs.writeFileSync(outFile, lines.join('\n') + '\n');
const guardAfter = assertGuardUnchanged(guardBefore, 'extract-references');
fs.writeFileSync(path.join(path.dirname(outFile), 'references-report.json'), JSON.stringify({
  generatedAt: new Date().toISOString(),
  gapWords: gaps.rows.length,
  withReference: withRef,
  simplifiedZh: simplified,
  traditionalZhOnly: traditional,
  scannedPairs,
  guardBefore,
  guardAfter,
  note: '仅参考平行句（传统译文可作参考）；最终生成仍按 strict 简体校验；零模型成本。',
}, null, 2) + '\n');
console.log(`references: withRef=${withRef}/${gaps.rows.length} simplified=${simplified} traditionalRef=${traditional} scannedPairs=${scannedPairs} -> ${path.relative(ROOT, outFile)}`);
