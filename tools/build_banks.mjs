#!/usr/bin/env node
// 构建内置词库包（assets/packs/*.tsv + manifest.json）
//
// 数据来源（需先运行 --fetch 拉取到 .cache/）：
//   ECDICT      https://github.com/skywind3000/ECDICT      MIT
//   Tatoeba     https://tatoeba.org                        例句 CC-BY 2.0 FR
//
// 用法：
//   node tools/build_banks.mjs --fetch   # 下载原始数据到 .cache/（约 30MB）
//   node tools/build_banks.mjs           # 生成词库包
//
// 词条字段：headword, phonetic, pos, meaning, example, exampleZh, mnemonic, tier, source
// tier=1 为全局核心词（1200 个），要求音标/释义/英文例句/中文翻译齐全。

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';

import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const CACHE = path.join(ROOT, '.cache');
const SRC_BANKS = path.join(ROOT, 'app/src/main/assets/banks');
const OUT_DIR = path.join(ROOT, 'app/src/main/assets/packs');
const CORE_TARGET = 1500;
const PACK_VERSION = 3;

const BANKS = [
  { code: 'cet4', name: '四级', tags: ['cet4'] },
  { code: 'cet6', name: '六级', tags: ['cet6'] },
  { code: 'kaoyan', name: '考研', tags: ['ky'] },
  { code: 'ielts', name: '雅思', tags: ['ielts'] },
];

// 虚词/功能词不进核心词表，避免“学 in / the”这类卡片
const STOP = new Set(('a an the of to in on at by for with from about as into over after before under above ' +
  'and or but so yet nor not no yes if then than that this these those there here when where why how ' +
  'i me my mine you your yours he him his she her hers it its we us our ours they them their theirs ' +
  'am is are was were be been being do does did done have has had having will would can could may might ' +
  'must shall should ought used able ' +
  'all any both each few more most some such other another same own very too just only also again once ' +
  'up down out off than ever never always often sometimes usually ' +
  'what which who whom whose whoever whatever however ' +
  'one two three four five six seven eight nine ten first second third next last many much lot ' +
  'get got go goes going went gone come comes came coming make makes made making take takes took taken ' +
  'say says said see sees saw seen know knows knew known think thinks thought want wants wanted use uses used ' +
  'give gives gave given find finds found tell tells told put puts keep keeps kept let lets').split(/\s+/));

// 繁体中文字符黑名单：命中的中文译文不采用，保持与 App 简体 UI 一致
const TRAD = new Set(('這個們說時會學習國麼為樣對過還讓從來裡覺開關點電話語讀寫聽買賣車馬鳥魚網頁體認識記練習' +
  '愛樂見現將無問題應該當經給與義譯詞單獨幾條關於機關係報導處務員動態勢區醫藥廠場長門問間隊際陸續' +
  '費價錢鐘錶頭腦腳臉書畫筆記號碼數字總統計較僅據類別標準確實際執業專題論證據').split(''));

const POS_MAP = {
  a: 'adj.', adj: 'adj.', ad: 'adv.', adv: 'adv.', n: 'n.', pl: 'n.', v: 'v.', vt: 'vt.', vi: 'vi.',
  prep: 'prep.', conj: 'conj.', pron: 'pron.', num: 'num.', art: 'art.', int: 'int.', aux: 'aux.', abbr: 'abbr.',
};

function log(...a) { console.log(...a); }

// ------------------------------------------------------------------ 下载

function fetchTo(url, dest) {
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  if (fs.existsSync(dest) && fs.statSync(dest).size > 0) { log('  cached', path.relative(ROOT, dest)); return; }
  log('  download', url);
  execFileSync('curl', ['-sSL', '--max-time', '900', '-o', dest + '.part', url], { stdio: 'inherit' });
  fs.renameSync(dest + '.part', dest);
}

function fetchSources() {
  log('拉取 ECDICT（npm 镜像，MIT）…');
  const tgz = path.join(CACHE, 'ecdict/ecdict.tgz');
  fetchTo('https://registry.npmjs.org/ecdict/-/ecdict-0.0.4.tgz', tgz);
  execFileSync('tar', ['xzf', tgz, '-C', path.join(CACHE, 'ecdict')], { stdio: 'inherit' });

  log('拉取 Tatoeba 英中句对（CC-BY 2.0 FR）…');
  fetchTo('https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2',
    path.join(CACHE, 'tatoeba/eng_sentences.tsv.bz2'));
  fetchTo('https://downloads.tatoeba.org/exports/per_language/cmn/cmn_sentences.tsv.bz2',
    path.join(CACHE, 'tatoeba/cmn_sentences.tsv.bz2'));
  fetchTo('https://downloads.tatoeba.org/exports/per_language/eng/eng-cmn_links.tsv.bz2',
    path.join(CACHE, 'tatoeba/eng-cmn_links.tsv.bz2'));
}

// ------------------------------------------------------------------ 解析

function parseCsv(line) {
  const out = []; let cur = ''; let q = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (q) { if (c === '"') { if (line[i + 1] === '"') { cur += '"'; i++; } else q = false; } else cur += c; }
    else if (c === '"') q = true;
    else if (c === ',') { out.push(cur); cur = ''; }
    else cur += c;
  }
  out.push(cur); return out;
}

function normPhonetic(raw) {
  const s = (raw || '').trim().replace(/^\/+|\/+$/g, '')
    .replace(/ә/g, 'ə').replace(/є/g, 'e').replace(/'/g, 'ˈ').replace(/:/g, 'ː')
    .replace(/\s+/g, ' ');
  if (!s) return '';
  // 至少含一个国际音标字符才算有效，避免把英文拼写当音标
  if (!/[əɪʊɛæɑɒɔʌɜθðʃʒŋˈˌːɜː]/.test(s) && !/[':,]/.test(s)) return '';
  return `/${s}/`;
}

function cleanText(s) {
  return (s || '').replace(/\t/g, ' ').replace(/\r?\n/g, ' ').replace(/\s+/g, ' ').trim();
}

/** ECDICT translation → { pos, meaning }，只保留真实词典义项，丢弃 [网络]/[医] 等标签行 */
function parseTranslation(raw) {
  const lines = (raw || '').replace(/\\n/g, '\n').split('\n').map(s => s.trim()).filter(Boolean)
    .filter(s => !/^\[[^\]]+\]/.test(s));
  const kept = [];
  const poss = new Set();
  for (const line of lines) {
    const m = line.match(/^([a-zA-Z]+)\.\s*(.+)$/);
    if (m) {
      const key = m[1].toLowerCase();
      const pos = POS_MAP[key];
      if (pos && !poss.has(pos)) poss.add(pos);
      // 去掉 “abandon的过去式” 这类词形说明
      const gloss = m[2].replace(/[;,]\s*/g, '；').replace(/的(过去式|过去分词|现在分词|复数|比较级|最高级).*$/, '').trim();
      if (gloss) kept.push((pos ? pos + ' ' : '') + gloss);
    } else if (kept.length === 0 && !/^[a-z]+\s/.test(line)) {
      const gloss = line.replace(/[;,]\s*/g, '；').trim();
      if (gloss) kept.push(gloss);
    }
    if (kept.length >= 2) break;
  }
  // 单义项时省去词性前缀（UI 已单独展示词性），多义项保留以区分
  const meaning = kept.length === 1 ? kept[0].replace(/^[a-z]+\.\s*/, '') : kept.join('；');
  return { pos: [...poss].join('/'), meaning };
}

function readEcdict() {
  const file = path.join(CACHE, 'ecdict/package/assets/ecdict.csv');
  if (!fs.existsSync(file)) throw new Error('缺少 ECDICT 数据，请先运行 node tools/build_banks.mjs --fetch');
  const lines = fs.readFileSync(file, 'utf8').split('\n');
  const byWord = new Map();
  for (let i = 1; i < lines.length; i++) {
    if (!lines[i].trim()) continue;
    const p = parseCsv(lines[i]);
    const word = (p[0] || '').trim();
    if (!/^[a-z][a-z'-]*$/i.test(word)) continue;
    const key = word.toLowerCase();
    const rec = {
      word,
      phonetic: normPhonetic(p[1]),
      translation: p[3] || '',
      tags: (p[7] || '').split(' ').filter(Boolean),
      bnc: Number(p[8]) || 0,
      frq: Number(p[9]) || 0,
      exchange: p[10] || '',
    };
    const prev = byWord.get(key);
    // 同一词条多次出现时保留信息更全的一条
    if (!prev || (!prev.phonetic && rec.phonetic) || (!prev.translation && rec.translation)) byWord.set(key, rec);
  }
  return byWord;
}

function bzRead(file) {
  return execFileSync('bzip2', ['-dc', file], { maxBuffer: 1 << 30 }).toString();
}

function readTatoeba() {
  const dir = path.join(CACHE, 'tatoeba');
  for (const f of ['eng_sentences.tsv.bz2', 'cmn_sentences.tsv.bz2', 'eng-cmn_links.tsv.bz2']) {
    if (!fs.existsSync(path.join(dir, f))) throw new Error(`缺少 ${f}，请先运行 node tools/build_banks.mjs --fetch`);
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

function hasTraditional(text) {
  for (const ch of text) if (TRAD.has(ch)) return true;
  return false;
}

function tokens(text) {
  return text.toLowerCase().match(/[a-z]+(?:'[a-z]+)*/g) || [];
}

function exampleIndex(tatoeba) {
  const idx = new Map();
  for (const [enId, zhId] of tatoeba.pairs) {
    const en = tatoeba.eng.get(enId);
    const zh = tatoeba.cmn.get(zhId);
    if (!en || !zh) continue;
    if (en.length > 95 || en.length < 15) continue;
    if (!/[.!?]$/.test(en)) continue;
    if (/[0-9]/.test(en) || /[<>{}\[\]|_*#@]/.test(en)) continue;
    if (/[\u4e00-\u9fa5]/.test(en)) continue;
    if (zh.length < 4 || zh.length > 60) continue;
    if (!/[\u4e00-\u9fa5]/.test(zh)) continue;
    if (hasTraditional(zh)) continue;
    const n = en.split(/\s+/).length;
    if (n < 5 || n > 14) continue;
    const ts = new Set(tokens(en));
    for (const t of ts) {
      if (!idx.has(t)) idx.set(t, []);
      idx.get(t).push({ id: enId, en, zh, n });
    }
  }
  return idx;
}

function inflections(rec) {
  const forms = new Set([rec.word.toLowerCase()]);
  for (const part of (rec.exchange || '').split('/')) {
    const v = part.slice(2);
    if (v && /^[a-z][a-z'-]*$/i.test(v)) v.split(',').forEach(x => forms.add(x.toLowerCase()));
  }
  return forms;
}

function pickExample(rec, idx, used) {
  const forms = inflections(rec);
  const cands = [];
  for (const f of forms) {
    for (const c of idx.get(f) || []) cands.push({ ...c, base: f === rec.word.toLowerCase() });
  }
  if (!cands.length) return null;
  const score = c => (c.base ? 0 : 3) + Math.abs(c.n - 9) + c.en.length / 40 + (used.has(c.id) ? 50 : 0);
  cands.sort((a, b) => score(a) - score(b));
  return cands[0];
}

function readAuthored() {
  const out = new Map();
  for (const b of BANKS) {
    const file = path.join(SRC_BANKS, `${b.code}.tsv`);
    if (!fs.existsSync(file)) continue;
    for (const line of fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '').split(/\r?\n/)) {
      if (!line.trim()) continue;
      const p = line.split('\t').map(s => s.trim());
      if (p.length < 4) continue;
      out.set(p[0].toLowerCase(), {
        word: p[0], phonetic: p[1] || '', pos: p[2] || '', meaning: p[3] || '',
        example: p[4] || '', exampleZh: p[5] || '', mnemonic: p[6] || '',
      });
    }
  }
  return out;
}

// ------------------------------------------------------------------ 构建

function build() {
  const ecdict = readEcdict();
  log(`ECDICT 词条 ${ecdict.size}`);
  const tatoeba = readTatoeba();
  log(`Tatoeba 句对 ${tatoeba.pairs.length}`);
  const idx = exampleIndex(tatoeba);
  log(`可索引英文句 ${[...idx.values()].reduce((n, a) => n + a.length, 0)} 条`);

  const authored = readAuthored();
  log(`已有手工词条 ${authored.size}`);

  // 每个词库的候选词条
  const bankRows = new Map();
  for (const b of BANKS) {
    const set = new Set();
    for (const rec of ecdict.values()) if (rec.tags.some(t => b.tags.includes(t))) set.add(rec.word.toLowerCase());
    // 手工词条即使未打 tag 也保留
    for (const key of authored.keys()) if (!set.has(key)) {
      // 手工词只归入它原本所属的词库
      const src = fs.readFileSync(path.join(SRC_BANKS, `${b.code}.tsv`), 'utf8').toLowerCase();
      if (src.includes(key + '\t')) set.add(key);
    }
    bankRows.set(b.code, set);
    log(`${b.name}: ${set.size} 词`);
  }

  // 核心词表：全部词库并集中“字段齐全”的词，按词频取前 1200
  const union = new Map();
  const usedSentences = new Set();
  for (const b of BANKS) {
    for (const key of bankRows.get(b.code)) {
      if (union.has(key)) continue;
      const rec = ecdict.get(key);
      if (!rec) continue;
      const { pos, meaning } = parseTranslation(rec.translation);
      const ex = pickExample(rec, idx, usedSentences);
      const a = authored.get(key);
      const row = {
        word: a?.word || rec.word,
        phonetic: a?.phonetic || rec.phonetic,
        pos: a?.pos || pos,
        meaning: a?.meaning || meaning,
        example: a?.example || ex?.en || '',
        exampleZh: a?.exampleZh || ex?.zh || '',
        mnemonic: a?.mnemonic || '',
        bnc: rec.bnc || rec.frq || 0,
        authored: !!a,
        sentenceId: a ? '' : (ex?.id || ''),
      };
      if (row.example && row.exampleZh && row.sentenceId) usedSentences.add(row.sentenceId);
      union.set(key, row);
    }
  }

  const fillable = [...union.values()].filter(r =>
    r.word.length >= 3 && !STOP.has(r.word.toLowerCase()) &&
    r.phonetic && r.pos && r.meaning && r.example && r.exampleZh
  );
  fillable.sort((a, b) => (a.bnc || 1e9) - (b.bnc || 1e9));
  // 手工词条优先入选核心词，其余按词频补足
  const core = new Set();
  for (const r of fillable) if (r.authored) core.add(r.word.toLowerCase());
  for (const r of fillable) {
    if (core.size >= CORE_TARGET) break;
    core.add(r.word.toLowerCase());
  }
  log(`核心词 ${core.size}（手工 ${[...union.values()].filter(r => r.authored).length}），可完整填充 ${fillable.length}`);

  fs.mkdirSync(OUT_DIR, { recursive: true });
  const manifestBanks = [];
  for (const b of BANKS) {
    const rows = [...bankRows.get(b.code)].map(k => union.get(k)).filter(r => r && r.meaning);
    rows.sort((x, y) => {
      const tx = core.has(x.word.toLowerCase()) ? 0 : 1;
      const ty = core.has(y.word.toLowerCase()) ? 0 : 1;
      if (tx !== ty) return tx - ty;
      return (x.bnc || 1e9) - (y.bnc || 1e9) || x.word.localeCompare(y.word);
    });
    const out = rows.map(r => {
      const tier = core.has(r.word.toLowerCase()) ? 1 : 2;
      const source = r.authored ? 'ciyi' : (r.sentenceId ? `tatoeba:${r.sentenceId}` : 'ecdict');
      return [r.word, r.phonetic, r.pos, r.meaning, r.example, r.exampleZh, r.mnemonic, tier, source].join('\t');
    });
    const body = Buffer.from(out.join('\n') + '\n', 'utf8');
    // 明文 TSV：APK 打包时由 aapt2 自动压缩，AssetManager 读取时透明解压。
    // 不用 .gz 后缀——aapt2 会剥掉后缀并把内容解压，导致 manifest 里的文件名对不上。
    const file = path.join(OUT_DIR, `${b.code}.tsv`);
    fs.writeFileSync(file, body);
    const tier1 = rows.filter(r => core.has(r.word.toLowerCase())).length;
    manifestBanks.push({
      code: b.code, name: b.name, version: PACK_VERSION,
      file: `${b.code}.tsv`, total: rows.length, tier1,
      bytes: body.length, sha256: crypto.createHash('sha256').update(body).digest('hex'),
    });
    log(`${b.name}: ${rows.length} 词（核心 ${tier1}），${(body.length / 1024).toFixed(0)} KB`);
  }

  const manifest = {
    format: 2,
    generatedAt: new Date().toISOString(),
    coreWords: core.size,
    sources: [
      { name: 'ECDICT', url: 'https://github.com/skywind3000/ECDICT', license: 'MIT', use: '词条、音标、释义' },
      { name: 'Tatoeba', url: 'https://tatoeba.org', license: 'CC-BY 2.0 FR', use: '英文例句与中文译文' },
    ],
    banks: manifestBanks,
  };
  fs.writeFileSync(path.join(OUT_DIR, 'manifest.json'), JSON.stringify(manifest, null, 2) + '\n');

  // 许可证与出处
  const licDir = path.join(OUT_DIR, 'licenses');
  fs.mkdirSync(licDir, { recursive: true });
  const ecdictLicense = execFileSync('curl', ['-sSL', '--max-time', '60',
    'https://testingcf.jsdelivr.net/gh/skywind3000/ECDICT@master/LICENSE']).toString();
  fs.writeFileSync(path.join(licDir, 'ECDICT-LICENSE.txt'), ecdictLicense);
  fs.writeFileSync(path.join(licDir, 'TATOEBA-NOTICE.txt'), [
    'Tatoeba - https://tatoeba.org',
    '',
    '本词库包中的英文例句与中文译文来自 Tatoeba 语料库，',
    '按 Creative Commons Attribution 2.0 France (CC-BY 2.0 FR) 许可使用。',
    '许可证全文：https://creativecommons.org/licenses/by/2.0/fr/legalcode',
    '',
    '每条例句在词库包中以 “tatoeba:<句子ID>” 标注来源，',
    '可在 https://tatoeba.org/en/sentences/show/<句子ID> 查看原句与贡献者。',
    '例句仅做了必要的标点与空白整理，未改写内容。',
    '',
  ].join('\n'));

  fs.writeFileSync(path.join(ROOT, 'THIRD_PARTY_NOTICES.md'), [
    '# 第三方数据与许可',
    '',
    '词忆内置词库由 `tools/build_banks.mjs` 生成，数据来源如下。',
    '',
    '| 来源 | 用途 | 许可 | 链接 |',
    '| --- | --- | --- | --- |',
    '| ECDICT | 词条、音标、释义 | MIT | https://github.com/skywind3000/ECDICT |',
    '| Tatoeba | 英文例句与中文译文 | CC-BY 2.0 FR | https://tatoeba.org |',
    '',
    '许可证原文随 APK 一起打包在 `assets/packs/licenses/` 中：',
    '- `ECDICT-LICENSE.txt`',
    '- `TATOEBA-NOTICE.txt`',
    '',
    '词库包中的例句以 `tatoeba:<句子ID>` 标注，可在 https://tatoeba.org 查询原句与贡献者。',
    '',
  ].join('\n'));

  log(`manifest: coreWords=${core.size}, banks=${manifestBanks.length}`);
  log('完成：app/src/main/assets/packs/');
}

if (process.argv.includes('--fetch')) fetchSources();
build();
