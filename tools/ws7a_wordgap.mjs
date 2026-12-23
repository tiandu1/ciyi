#!/usr/bin/env node
// WS7 阶段 A（词库质量补齐，零模型成本）脚本骨架：2026-12-23
//
// 职责（只读数据源与当前词库，输出待审文件；绝不修改 app 源码 / assets/packs / 数据库）：
//   1) 盘点 assets/packs/*.tsv 的 tier1/tier2 字段缺口（按 headword 去重合并）；
//   2) ECDICT（MIT）补缺失音标与词性：音标归一化（normPhonetic），词性从 translation 前缀 / pos 列提取；
//   3) Tatoeba（CC-BY 2.0 FR）按规则筛选缺失例句 + 中文译文：
//      目标词恰现一次、句长 6–14 词、有译文、去重（en/zh/句子 ID 全局不复用）、避开生僻专名（非句首大写词）、
//      简体过滤（沿用 build_banks 的繁中黑名单）、明显符号/特殊字符过滤、确定性择优；
//   4) 产出待审文件（pending-*.tsv）、覆盖率报告（report.json）、QA 抽检样例（qa-sample.tsv）。
//
// 数据来源（.cache/ 缓存；缺失时用 --fetch 拉取，许可说明见 assets/packs/licenses/）：
//   ECDICT npm mirror  https://registry.npmjs.org/ecdict/-/ecdict-0.0.4.tgz  （MIT，上游 https://github.com/skywind3000/ECDICT）
//   Tatoeba eng/cmn/links  https://downloads.tatoeba.org/exports/per_language/... （CC-BY 2.0 FR）
//
// 用法：
//   node tools/ws7a_wordgap.mjs --check-sources
//   node tools/ws7a_wordgap.mjs --fetch            # 缓存缺失时下载原始数据到 .cache/
//   node tools/ws7a_wordgap.mjs                    # 生成待审文件到 output/ws7-a/
//   node tools/ws7a_wordgap.mjs --out <dir>        # 指定输出目录（默认 output/ws7-a）
//
// 阶段 A 正式执行窗口（计划 v1.4 §5）：1-10~1-12；本脚本仅骨架/试跑，未经 QA 抽检不得入库。

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const CACHE = path.join(ROOT, '.cache');
const PACKS_DIR = path.join(ROOT, 'app/src/main/assets/packs');
const LICENSES_DIR = path.join(PACKS_DIR, 'licenses');
const RULES_VERSION = 'ws7a-v1-20261223';

const SOURCES = {
  ecdict: {
    url: 'https://registry.npmjs.org/ecdict/-/ecdict-0.0.4.tgz',
    file: path.join(CACHE, 'ecdict/ecdict.tgz'),
    license: 'MIT',
    licenseFile: path.join(LICENSES_DIR, 'ECDICT-LICENSE.txt'),
    upstream: 'https://github.com/skywind3000/ECDICT',
  },
  tatoebaEng: {
    url: 'https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2',
    file: path.join(CACHE, 'tatoeba/eng_sentences.tsv.bz2'),
    license: 'CC-BY 2.0 FR',
    licenseFile: path.join(LICENSES_DIR, 'TATOEBA-NOTICE.txt'),
    upstream: 'https://tatoeba.org',
  },
  tatoebaCmn: {
    url: 'https://downloads.tatoeba.org/exports/per_language/cmn/cmn_sentences.tsv.bz2',
    file: path.join(CACHE, 'tatoeba/cmn_sentences.tsv.bz2'),
    license: 'CC-BY 2.0 FR',
    licenseFile: path.join(LICENSES_DIR, 'TATOEBA-NOTICE.txt'),
    upstream: 'https://tatoeba.org',
  },
  tatoebaLinks: {
    url: 'https://downloads.tatoeba.org/exports/per_language/eng/eng-cmn_links.tsv.bz2',
    file: path.join(CACHE, 'tatoeba/eng-cmn_links.tsv.bz2'),
    license: 'CC-BY 2.0 FR',
    licenseFile: path.join(LICENSES_DIR, 'TATOEBA-NOTICE.txt'),
    upstream: 'https://tatoeba.org',
  },
};

const ARGS = process.argv.slice(2);
const hasFlag = name => ARGS.includes(name);
function option(name, fallback) {
  const i = ARGS.indexOf(name);
  return i >= 0 && ARGS[i + 1] && !ARGS[i + 1].startsWith('--') ? ARGS[i + 1] : fallback;
}
const OUT_DIR = path.resolve(ROOT, option('--out', 'output/ws7-a'));

// 与 tools/build_banks.mjs 同一份词性映射与繁中黑名单
const POS_MAP = {
  a: 'adj.', adj: 'adj.', s: 'adj.', j: 'adj.', ad: 'adv.', adv: 'adv.', r: 'adv.', n: 'n.', pl: 'n.',
  v: 'v.', vt: 'vt.', vi: 'vi.', prep: 'prep.', conj: 'conj.', c: 'conj.', pron: 'pron.', num: 'num.',
  art: 'art.', int: 'int.', interj: 'int.', aux: 'aux.', abbr: 'abbr.', p: 'prep.',
};
const TRAD = new Set(('這個們說時會學習國麼為樣對過還讓從來裡覺開關點電話語讀寫聽買賣車馬鳥魚網頁體認識記練習' +
  '愛樂見現將無問題應該當經給與義譯詞單獨幾條關於機關係報導處務員動態勢區醫藥廠場長門問間隊際陸續' +
  '費價錢鐘錶頭腦腳臉書畫筆記號碼數字總統計較僅據類別標準確實際執業專題論證據').split(''));

function log(...args) { console.log(...args); }

function sha256File(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

function sourceManifest() {
  const out = {};
  for (const [key, source] of Object.entries(SOURCES)) {
    const exists = fs.existsSync(source.file);
    out[key] = {
      url: source.url,
      upstream: source.upstream,
      license: source.license,
      licenseFile: path.relative(ROOT, source.licenseFile).replace(/\\/g, '/'),
      licensePresent: fs.existsSync(source.licenseFile),
      cached: exists,
      bytes: exists ? fs.statSync(source.file).size : 0,
      sha256: exists ? sha256File(source.file) : '',
    };
  }
  return out;
}

function checkSources() {
  const manifest = sourceManifest();
  for (const [key, info] of Object.entries(manifest)) {
    log(`${key}: cached=${info.cached} bytes=${info.bytes} sha256=${info.sha256 || '-'} license=${info.license} (${info.cached ? 'OK' : 'MISSING -> run --fetch'})`);
    if (!info.licensePresent) throw new Error(`缺少许可文件：${info.licenseFile}`);
  }
  return manifest;
}

function fetchTo(url, dest) {
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  if (fs.existsSync(dest) && fs.statSync(dest).size > 0) {
    log('  cached', path.relative(ROOT, dest));
    return;
  }
  log('  download', url);
  execFileSync('curl', ['-sSL', '--max-time', '900', '-o', `${dest}.part`, url], { stdio: 'inherit' });
  fs.renameSync(`${dest}.part`, dest);
}

function fetchSources() {
  fetchTo(SOURCES.ecdict.url, SOURCES.ecdict.file);
  const ecdictDir = path.join(CACHE, 'ecdict');
  const csv = path.join(ecdictDir, 'package/assets/ecdict.csv');
  if (!fs.existsSync(csv)) {
    log('  extract', path.relative(ROOT, SOURCES.ecdict.file));
    execFileSync('tar', ['xzf', SOURCES.ecdict.file, '-C', ecdictDir], { stdio: 'inherit' });
  }
  fetchTo(SOURCES.tatoebaEng.url, SOURCES.tatoebaEng.file);
  fetchTo(SOURCES.tatoebaCmn.url, SOURCES.tatoebaCmn.file);
  fetchTo(SOURCES.tatoebaLinks.url, SOURCES.tatoebaLinks.file);
  log('数据源确认：ECDICT 为 MIT（assets/packs/licenses/ECDICT-LICENSE.txt）；Tatoeba 例句/译文为 CC-BY 2.0 FR（assets/packs/licenses/TATOEBA-NOTICE.txt，逐句保留 tatoeba:<id> 来源标注）。');
}

// ------------------------------------------------------------------ 当前词库（只读）

function cleanText(s) {
  return (s || '').replace(/\t/g, ' ').replace(/\r?\n/g, ' ').replace(/\s+/g, ' ').trim();
}

function loadCurrentPacks() {
  const manifestPath = path.join(PACKS_DIR, 'manifest.json');
  const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
  const words = new Map();
  const bankSummary = {};
  for (const bank of manifest.banks) {
    const file = path.join(PACKS_DIR, bank.file);
    const lines = fs.readFileSync(file, 'utf8').split(/\r?\n/);
    let rows = 0;
    for (const line of lines) {
      if (!line.trim()) continue;
      const cols = line.split('\t');
      if (cols.length < 8) continue;
      const headword = cleanText(cols[0]);
      if (!headword) continue;
      rows++;
      const row = {
        headword,
        phonetic: cleanText(cols[1]),
        pos: cleanText(cols[2]),
        meaning: cleanText(cols[3]),
        example: cleanText(cols[4]),
        exampleZh: cleanText(cols[5]),
        mnemonic: cleanText(cols[6]),
        tier: cols[7].trim() === '1' ? 1 : 2,
        source: cleanText(cols[8] || ''),
      };
      const key = headword.toLowerCase();
      const existing = words.get(key);
      if (!existing) {
        words.set(key, {
          headword: row.headword,
          tier: row.tier,
          banks: [bank.code],
          phonetic: row.phonetic,
          pos: row.pos,
          meaning: row.meaning,
          example: row.example,
          exampleZh: row.exampleZh,
          mnemonic: row.mnemonic,
        });
      } else {
        existing.tier = Math.min(existing.tier, row.tier);
        if (!existing.banks.includes(bank.code)) existing.banks.push(bank.code);
        for (const field of ['phonetic', 'pos', 'meaning', 'example', 'exampleZh', 'mnemonic']) {
          if (!existing[field] && row[field]) existing[field] = row[field];
        }
      }
    }
    bankSummary[bank.code] = { rows, declaredTotal: bank.total, declaredTier1: bank.tier1 };
  }
  return { manifest, words, bankSummary };
}

function gapStats(words) {
  const stats = {
    totalHeadwords: words.size,
    tier1: { total: 0, missingPhonetic: 0, missingPos: 0, missingMeaning: 0, missingExampleOrZh: 0, missingMnemonic: 0 },
    tier2: { total: 0, missingPhonetic: 0, missingPos: 0, missingMeaning: 0, missingExampleEn: 0, missingExampleZh: 0, missingExampleOrZh: 0, missingMnemonic: 0 },
  };
  for (const w of words.values()) {
    const bucket = w.tier === 1 ? stats.tier1 : stats.tier2;
    bucket.total++;
    if (!w.phonetic) bucket.missingPhonetic++;
    if (!w.pos) bucket.missingPos++;
    if (!w.meaning) bucket.missingMeaning++;
    if (w.example && !w.exampleZh) bucket.missingExampleZh = (bucket.missingExampleZh || 0) + 1;
    if (!w.example || !w.exampleZh) bucket.missingExampleOrZh++;
    if (!w.mnemonic) bucket.missingMnemonic++;
  }
  return stats;
}

// ------------------------------------------------------------------ ECDICT

function parseCsv(line) {
  const out = []; let cur = ''; let q = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (q) {
      if (c === '"') {
        if (line[i + 1] === '"') { cur += '"'; i++; } else q = false;
      } else cur += c;
    } else if (c === '"') q = true;
    else if (c === ',') { out.push(cur); cur = ''; } else cur += c;
  }
  out.push(cur);
  return out;
}

function normPhonetic(raw) {
  const s = (raw || '').trim().replace(/^\/+|\/+$/g, '')
    .replace(/ә/g, 'ə').replace(/є/g, 'e').replace(/'/g, 'ˈ').replace(/:/g, 'ː')
    .replace(/\s+/g, ' ');
  if (!s || s.length > 80) return '';
  if (!/[a-zæðŋθʃʒʌɑɒɔəɜɛɪʊɚɝ]/i.test(s)) return '';
  if (/[一-鿿]/.test(s)) return '';
  return `/${s}/`;
}

function posFromEcdict(rec) {
  const found = [];
  const push = raw => {
    const mapped = POS_MAP[String(raw || '').toLowerCase().replace(/\.$/, '')];
    if (mapped && !found.includes(mapped)) found.push(mapped);
  };
  for (const line of (rec.translation || '').split(/\\n|\n/)) {
    const m = line.trim().match(/^([a-z]{1,12})\./i);
    if (m) push(m[1]);
  }
  if (found.length === 0) {
    for (const line of (rec.definition || '').split(/\\n|\n/)) {
      const m = line.trim().match(/^([a-z]{1,3})\.\s*/);
      if (m) push(m[1]);
    }
  }
  if (found.length === 0 && rec.posRaw) {
    for (const part of String(rec.posRaw).split(/[\/\s,]+/)) {
      const prefix = part.split(':')[0];
      if (prefix && prefix !== part) push(prefix);
      else if (/^[a-z]{1,5}\.$/i.test(part)) push(part);
    }
  }
  return found.join('/');
}

function lemmaCandidate(word) {
  const w = word.toLowerCase();
  const tries = [];
  if (w.endsWith('ies') && w.length > 4) tries.push(w.slice(0, -3) + 'y');
  if (w.endsWith('es') && w.length > 3) tries.push(w.slice(0, -2));
  if (w.endsWith('s') && !w.endsWith('ss') && w.length > 3) tries.push(w.slice(0, -1));
  if (w.endsWith('ing') && w.length > 5) { tries.push(w.slice(0, -3)); tries.push(w.slice(0, -3) + 'e'); }
  if (w.endsWith('ed') && w.length > 4) { tries.push(w.slice(0, -2)); tries.push(w.slice(0, -1)); }
  return tries;
}

function exchangeLemma(rec) {
  const m = String(rec.exchange || '').match(/(?:^|\/)0:([^/]+)/);
  return m ? m[1].toLowerCase() : '';
}

function readEcdict() {
  const file = path.join(CACHE, 'ecdict/package/assets/ecdict.csv');
  if (!fs.existsSync(file)) throw new Error('缺少 ECDICT 数据，请先运行 node tools/ws7a_wordgap.mjs --fetch');
  const lines = fs.readFileSync(file, 'utf8').split('\n');
  const byWord = new Map();
  for (let i = 1; i < lines.length; i++) {
    if (!lines[i].trim()) continue;
    const p = parseCsv(lines[i]);
    const word = (p[0] || '').trim();
    if (!word) continue;
    const key = word.toLowerCase();
    const rec = {
      word,
      phonetic: normPhonetic(p[1]),
      definition: p[2] || '',
      translation: p[3] || '',
      posRaw: p[4] || '',
      tag: p[7] || '',
      exchange: p[10] || '',
    };
    const prev = byWord.get(key);
    if (!prev || (!prev.phonetic && rec.phonetic) || (!prev.translation && rec.translation)) byWord.set(key, rec);
  }
  return byWord;
}

function resolvePhonetic(headword, ecdict) {
  const rec = ecdict.get(headword.toLowerCase());
  if (rec && rec.phonetic) return { value: rec.phonetic, ref: `ecdict:${rec.word}` };
  const bases = [];
  if (rec) {
    const ex = exchangeLemma(rec);
    if (ex) bases.push(ex);
  }
  bases.push(...lemmaCandidate(headword));
  for (const base of bases) {
    const brec = ecdict.get(base);
    if (brec && brec.phonetic) {
      return { value: brec.phonetic, ref: `ecdict:${brec.word} (lemma of ${headword})` };
    }
  }
  return null;
}

function resolvePos(headword, ecdict) {
  const rec = ecdict.get(headword.toLowerCase());
  if (!rec) return null;
  let pos = posFromEcdict(rec);
  let ref = `ecdict:${rec.word}`;
  if (!pos) {
    const bases = [];
    const ex = exchangeLemma(rec);
    if (ex) bases.push(ex);
    bases.push(...lemmaCandidate(headword));
    for (const base of bases) {
      const brec = ecdict.get(base);
      if (!brec) continue;
      pos = posFromEcdict(brec);
      if (pos) { ref = `ecdict:${brec.word} (lemma of ${headword})`; break; }
    }
  }
  return pos ? { value: pos, ref } : null;
}

// ------------------------------------------------------------------ Tatoeba

function bzRead(file) {
  return execFileSync('bzip2', ['-dc', file], { maxBuffer: 1 << 30 }).toString();
}

function hasTraditional(text) {
  for (const ch of text) if (TRAD.has(ch)) return true;
  return false;
}

function tokensOf(text) {
  return text.toLowerCase().match(/[a-z]+(?:'[a-z]+)*/g) || [];
}

function readTatoeba() {
  const dir = path.join(CACHE, 'tatoeba');
  for (const f of ['eng_sentences.tsv.bz2', 'cmn_sentences.tsv.bz2', 'eng-cmn_links.tsv.bz2']) {
    if (!fs.existsSync(path.join(dir, f))) throw new Error(`缺少 ${f}，请先运行 node tools/ws7a_wordgap.mjs --fetch`);
  }
  const cmn = new Map();
  for (const l of bzRead(path.join(dir, 'cmn_sentences.tsv.bz2')).split('\n')) {
    if (!l) continue;
    const [id, lang, text] = l.split('\t');
    if (lang === 'cmn' && text) cmn.set(id, cleanText(text));
  }
  const eng = new Map();
  for (const l of bzRead(path.join(dir, 'eng_sentences.tsv.bz2')).split('\n')) {
    if (!l) continue;
    const [id, lang, text] = l.split('\t');
    if (lang === 'eng' && text) eng.set(id, cleanText(text));
  }
  const pairs = [];
  for (const l of bzRead(path.join(dir, 'eng-cmn_links.tsv.bz2')).split('\n')) {
    if (!l) continue;
    const [a, b] = l.split('\t');
    if (eng.has(a) && cmn.has(b)) pairs.push([a, b]);
  }
  return { eng, cmn, pairs };
}

const ALLOW_UPPER = new Set(['I', "I'm", "I've", "I'll", "I'd", 'TV', 'OK']);

function hasRareProperNoun(en, targetLower) {
  const words = en.match(/[A-Za-z][A-Za-z'’-]*/g) || [];
  for (let i = 0; i < words.length; i++) {
    const w = words[i];
    if (i === 0) continue;
    if (!/^[A-Z]/.test(w)) continue;
    if (w.toLowerCase() === targetLower || ALLOW_UPPER.has(w)) continue;
    return true;
  }
  return false;
}

function countTargetOccurrences(en, headword) {
  const target = headword.toLowerCase().trim();
  if (target.includes(' ') || target.includes('-')) {
    const escaped = target.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').replace(/-/g, '[- ]');
    const re = new RegExp(`(?:^|[^a-z])${escaped}(?:$|[^a-z])`, 'gi');
    return (en.match(re) || []).length;
  }
  return tokensOf(en).filter(t => t === target).length;
}

function collectTatoebaCandidates(pairs, eng, cmn, targets, stats) {
  const targetSet = new Set(targets.map(w => w.headword.toLowerCase()).filter(t => !t.includes(' ')));
  const multiTargets = targets.map(w => w.headword.toLowerCase()).filter(t => t.includes(' '));
  const byTarget = new Map();
  for (const [enId, zhId] of pairs) {
    stats.pairs++;
    const en = eng.get(enId);
    const zh = cmn.get(zhId);
    if (!en || !zh) { stats.skipMissing++; continue; }
    if (en.length < 12 || en.length > 120 || !/[.!?]$/.test(en) || /[<>{}\[\]|_*#@~^]/.test(en) || /[\u4e00-\u9fa5]/.test(en)) {
      stats.skipEnShape++; continue;
    }
    const n = en.split(/\s+/).length;
    if (n < 6 || n > 14) { stats.skipWordCount++; continue; }
    if (zh.length < 4 || zh.length > 80 || !/[\u4e00-\u9fa5]/.test(zh) || hasTraditional(zh)) {
      stats.skipZh++; continue;
    }
    stats.basicPass++;
    const tokenList = tokensOf(en);
    if (tokenList.length < 6) { stats.skipEnShape++; continue; }
    const hits = new Set();
    for (const t of tokenList) if (targetSet.has(t)) hits.add(t);
    for (const t of multiTargets) if (countTargetOccurrences(en, t) > 0) hits.add(t);
    for (const target of hits) {
      if (countTargetOccurrences(en, target) !== 1) { stats.skipOccurrence++; continue; }
      if (hasRareProperNoun(en, target)) { stats.skipProperNoun++; continue; }
      const arr = byTarget.get(target) || [];
      const score = [
        (n >= 8 && n <= 10) ? 0 : 1,
        Math.abs(n - 9),
        en.length,
        zh.length,
        Number(enId) || Number.MAX_SAFE_INTEGER,
      ];
      arr.push({ enId, zhId, en, zh, n, score });
      arr.sort((a, b) => compareScore(a.score, b.score));
      if (arr.length > 8) arr.length = 8;
      byTarget.set(target, arr);
      stats.candidateRows++;
    }
  }
  stats.candidateWords = byTarget.size;
  return byTarget;
}

/**
 * 全量语料 ceiling 诊断（零模型成本）：评估在既有完整 eng-cmn links + cmn sentences 下，
 * 放宽长度/繁简规则最多还能覆盖多少缺失例句词，用来说明「为什么 2776 缺口主力必须落阶段 B」。
 * 仅统计，不产出待审例句；strict 规则结果仍以 collectTatoebaCandidates 为准。
 */
function analyzeExampleCeiling(pairs, eng, cmn, targets) {
  const targetSet = new Set(targets.map(t => t.toLowerCase()));
  const appeared = new Map();
  let pairsContaining = 0;
  for (const [enId, zhId] of pairs) {
    const en = eng.get(enId);
    const zh = cmn.get(zhId);
    if (!en || !zh) continue;
    const hits = new Set(tokensOf(en).filter(t => targetSet.has(t)));
    if (hits.size === 0) continue;
    pairsContaining++;
    const trad = hasTraditional(zh);
    for (const t of hits) {
      const row = appeared.get(t) || { pairs: 0, simplifiedZh: 0, traditionalZh: 0 };
      row.pairs++;
      if (trad) row.traditionalZh++; else row.simplifiedZh++;
      appeared.set(t, row);
    }
  }
  const relaxedWords = new Set();
  const relaxedNoProper = new Set();
  for (const [enId, zhId] of pairs) {
    const en = eng.get(enId);
    const zh = cmn.get(zhId);
    if (!en || !zh) continue;
    const n = en.split(/\s+/).length;
    if (n < 5 || n > 18) continue;
    if (en.length < 10 || en.length > 160) continue;
    if (!/[.!?]$/.test(en)) continue;
    const tl = tokensOf(en);
    for (const t of new Set(tl)) {
      if (!targetSet.has(t)) continue;
      if (tl.filter(x => x === t).length !== 1) continue;
      relaxedWords.add(t);
      if (!hasRareProperNoun(en, t)) relaxedNoProper.add(t);
    }
  }
  const wordsWithSimplified = [...appeared.values()].filter(v => v.simplifiedZh > 0).length;
  const wordRows = targets
    .map(headword => {
      const row = appeared.get(headword.toLowerCase());
      return [headword, row ? row.pairs : 0, row ? row.simplifiedZh : 0, row ? row.traditionalZh : 0];
    })
    .filter(r => r[1] > 0)
    .sort((a, b) => b[2] - a[2] || b[1] - a[1] || a[0].localeCompare(b[0]));
  return {
    summary: {
      engSentences: eng.size,
      cmnSentences: cmn.size,
      pairs: pairs.length,
      missingExampleWords: targetSet.size,
      pairsContainingMissingWord: pairsContaining,
      appearedWords: appeared.size,
      appearedWithSimplifiedZh: wordsWithSimplified,
      appearedOnlyTraditionalZh: appeared.size - wordsWithSimplified,
      neverAppeared: targetSet.size - appeared.size,
      relaxedAllowTraditionalWords: relaxedWords.size,
      relaxedAllowTraditionalNoProperWords: relaxedNoProper.size,
      relaxedRule: '允许繁体中文、英文 5–18 词/10–160 字符、目标恰现一次、非句首大写专名过滤；不要求 zh 长度',
    },
    wordRows,
  };
}

function compareScore(a, b) {
  for (let i = 0; i < Math.min(a.length, b.length); i++) {
    if (a[i] !== b[i]) return a[i] - b[i];
  }
  return 0;
}

// ------------------------------------------------------------------ 生成待审文件

function tsvEscape(v) {
  return String(v ?? '').replace(/\t/g, ' ').replace(/\r?\n/g, ' ');
}

function writeRows(file, header, rows) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const body = rows.map(r => r.map(tsvEscape).join('\t')).join('\n');
  fs.writeFileSync(file, `${[header.join('\t'), body].filter(Boolean).join('\n')}\n`);
}

function main() {
  if (hasFlag('--fetch')) {
    fetchSources();
    return;
  }
  if (hasFlag('--check-sources')) {
    const manifest = checkSources();
    log(JSON.stringify(manifest, null, 2));
    return;
  }

  const sources = checkSources();
  const beforeHashes = Object.fromEntries(
    fs.readdirSync(PACKS_DIR).filter(n => n.endsWith('.tsv') || n === 'manifest.json')
      .map(n => [n, sha256File(path.join(PACKS_DIR, n))])
  );
  const { words, bankSummary } = loadCurrentPacks();
  const baseline = gapStats(words);
  log(`当前词库：headword 去重 ${baseline.totalHeadwords}（tier1=${baseline.tier1.total}, tier2=${baseline.tier2.total}）；` +
    `tier2 缺音标=${baseline.tier2.missingPhonetic} 缺词性=${baseline.tier2.missingPos} 缺例句/译文=${baseline.tier2.missingExampleOrZh}`);

  const ecdict = readEcdict();
  log(`ECDICT 词条 ${ecdict.size}`);

  const pendingPhonetic = [];
  const remainingPhonetic = [];
  const pendingPos = [];
  const remainingPos = [];
  for (const w of [...words.values()].sort((a, b) => a.headword.localeCompare(b.headword))) {
    const rec = ecdict.get(w.headword.toLowerCase());
    if (!w.phonetic) {
      const ph = resolvePhonetic(w.headword, ecdict);
      if (ph) {
        pendingPhonetic.push([w.headword, w.banks.join(','), w.tier, w.phonetic, ph.value, 'ECDICT', ph.ref, RULES_VERSION]);
      } else {
        remainingPhonetic.push([w.headword, w.banks.join(','), w.tier]);
      }
    }
    if (!w.pos) {
      const pos = resolvePos(w.headword, ecdict);
      if (pos) {
        pendingPos.push([w.headword, w.banks.join(','), w.tier, w.pos, pos.value, 'ECDICT', pos.ref, RULES_VERSION]);
      } else {
        remainingPos.push([w.headword, w.banks.join(','), w.tier]);
      }
    }
  }

  const missingExampleWords = [...words.values()].filter(w => !w.example || !w.exampleZh);
  const tatoeba = readTatoeba();
  log(`Tatoeba 句对 ${tatoeba.pairs.length}；待补例句词 ${missingExampleWords.length}`);
  const tatoebaStats = {
    pairs: 0, skipMissing: 0, skipEnShape: 0, skipWordCount: 0, skipZh: 0,
    basicPass: 0, skipOccurrence: 0, skipProperNoun: 0, candidateRows: 0, candidateWords: 0,
  };
  const candidates = collectTatoebaCandidates(
    tatoeba.pairs, tatoeba.eng, tatoeba.cmn, missingExampleWords, tatoebaStats
  );
  const ceiling = analyzeExampleCeiling(
    tatoeba.pairs, tatoeba.eng, tatoeba.cmn, missingExampleWords.map(w => w.headword)
  );

  const usedSentences = new Set();
  const usedZh = new Set();
  const pendingExamples = [];
  const remainingExamples = [];
  for (const w of missingExampleWords.sort((a, b) => a.headword.localeCompare(b.headword))) {
    const list = candidates.get(w.headword.toLowerCase()) || [];
    const pick = list.find(c => !usedSentences.has(c.enId) && !usedZh.has(c.zh));
    if (!pick) {
      remainingExamples.push([w.headword, w.banks.join(','), w.tier, w.example ? 'has_en_missing_zh' : 'missing']);
      continue;
    }
    usedSentences.add(pick.enId);
    usedZh.add(pick.zh);
    pendingExamples.push([
      w.headword, w.banks.join(','), w.tier, w.example, w.exampleZh, pick.en, pick.zh,
      `tatoeba:${pick.enId}`,
      `https://tatoeba.org/en/sentences/show/${pick.enId}`,
      RULES_VERSION,
    ]);
  }

  const afterHashes = Object.fromEntries(
    fs.readdirSync(PACKS_DIR).filter(n => n.endsWith('.tsv') || n === 'manifest.json')
      .map(n => [n, sha256File(path.join(PACKS_DIR, n))])
  );
  const appDataUntouched = Object.keys(beforeHashes).every(k => beforeHashes[k] === afterHashes[k]);

  fs.mkdirSync(OUT_DIR, { recursive: true });
  writeRows(path.join(OUT_DIR, 'pending-phonetics.tsv'),
    ['headword', 'banks', 'tier', 'current', 'proposed', 'source_kind', 'source_ref', 'rules_version'], pendingPhonetic);
  writeRows(path.join(OUT_DIR, 'pending-pos.tsv'),
    ['headword', 'banks', 'tier', 'current', 'proposed', 'source_kind', 'source_ref', 'rules_version'], pendingPos);
  writeRows(path.join(OUT_DIR, 'pending-examples.tsv'),
    ['headword', 'banks', 'tier', 'current_en', 'current_zh', 'proposed_en', 'proposed_zh', 'source_ref', 'source_url', 'rules_version'], pendingExamples);
  writeRows(path.join(OUT_DIR, 'remaining-gaps.tsv'),
    ['category', 'headword', 'banks', 'tier'],
    [
      ...remainingPhonetic.map(r => ['phonetic', ...r]),
      ...remainingPos.map(r => ['pos', ...r]),
      ...remainingExamples.map(r => ['example', ...r]),
    ]);

  // QA 抽检样例（确定性）：全部待补词性 + 音标等距 50 + 例句等距 150（不足则全量）
  function evenSample(rows, count) {
    if (rows.length <= count) return rows.slice();
    const out = [];
    for (let i = 0; i < count; i++) out.push(rows[Math.floor(i * (rows.length - 1) / (count - 1))]);
    return out;
  }
  const qaPhonetic = evenSample(pendingPhonetic, 50);
  const qaExamples = evenSample(pendingExamples, 150);
  writeRows(path.join(OUT_DIR, 'qa-sample-phonetics.tsv'),
    ['headword', 'banks', 'tier', 'current', 'proposed', 'source_kind', 'source_ref', 'rules_version'], qaPhonetic);
  writeRows(path.join(OUT_DIR, 'qa-sample-pos.tsv'),
    ['headword', 'banks', 'tier', 'current', 'proposed', 'source_kind', 'source_ref', 'rules_version'], pendingPos);
  writeRows(path.join(OUT_DIR, 'qa-sample-examples.tsv'),
    ['headword', 'banks', 'tier', 'current_en', 'current_zh', 'proposed_en', 'proposed_zh', 'source_ref', 'source_url', 'rules_version'], qaExamples);
  writeRows(path.join(OUT_DIR, 'example-ceiling.tsv'),
    ['headword', 'pairsWithWord', 'pairsWithSimplifiedZh', 'pairsWithTraditionalZh'], ceiling.wordRows);

  const report = {
    rulesVersion: RULES_VERSION,
    generatedAt: new Date().toISOString(),
    appDataUntouched,
    baseline,
    bankSummary,
    sources,
    rules: {
      phonetic: 'normPhonetic（build_banks 同口径归一化 + 至少一个 IPA 字符）；缺失时按 ECDICT exchange 的 0:<lemma> 与常见屈折还原 base 后再查（source_ref 标注 lemma of）',
      pos: 'ECDICT translation 前缀词性映射（POS_MAP）→ definition 前缀 → pos 列 → lemma 兜底；输出形如 n./vt.',
      tatoeba: {
        targetOccurrence: 1,
        wordCountMin: 6,
        wordCountMax: 14,
        requiresZh: true,
        zhLength: '4..80 且含中文、繁中黑名单过滤',
        enLength: '12..120 字符，[.!?] 结尾，无 HTML/符号；允许数字',
        properNoun: '非句首大写词仅允许目标词 / I 系列 / TV / OK，其余拒绝（避生僻专名）',
        dedupe: 'enId/zh 全局不复用；同词候选按 8..10 词优先→|n-9|→en 长度→zh 长度→id 确定性择优',
      },
    },
    tatoebaStats,
    exampleCeiling: ceiling.summary,
    proposals: {
      phonetics: pendingPhonetic.length,
      pos: pendingPos.length,
      examples: pendingExamples.length,
    },
    remaining: {
      phonetics: remainingPhonetic.length,
      pos: remainingPos.length,
      examples: remainingExamples.length,
    },
    coverage: {
      tier2ExampleBefore: baseline.tier2.total ? +(100 * (baseline.tier2.total - baseline.tier2.missingExampleOrZh) / baseline.tier2.total).toFixed(2) : 100,
      tier2ExampleAfterProposal: baseline.tier2.total ? +(100 * (baseline.tier2.total - baseline.tier2.missingExampleOrZh + pendingExamples.length) / baseline.tier2.total).toFixed(2) : 100,
    },
    qaSample: { phonetics: qaPhonetic.length, pos: pendingPos.length, examples: qaExamples.length },
    outputs: {
      dir: path.relative(ROOT, OUT_DIR).replace(/\\/g, '/'),
      files: ['pending-phonetics.tsv', 'pending-pos.tsv', 'pending-examples.tsv', 'remaining-gaps.tsv',
        'qa-sample-phonetics.tsv', 'qa-sample-pos.tsv', 'qa-sample-examples.tsv',
        'example-ceiling.tsv', 'report.json'],
    },
  };
  fs.writeFileSync(path.join(OUT_DIR, 'report.json'), JSON.stringify(report, null, 2) + '\n');
  log(JSON.stringify({
    baseline,
    proposals: report.proposals,
    remaining: report.remaining,
    coverage: report.coverage,
    appDataUntouched,
    outDir: OUT_DIR,
  }, null, 2));
  if (!appDataUntouched) throw new Error('检测到 assets/packs 发生变化：本脚本只读，不得修改词库数据！');
}

try {
  main();
} catch (error) {
  console.error(`[ws7a] ${error.message}`);
  process.exitCode = 1;
}
