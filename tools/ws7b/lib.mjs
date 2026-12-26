// WS7-B 例句/译文生成管线：共享规则与只读数据读取（零模型调用；不修改 app 源码 / assets / packs-src / DB）。
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

export const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
export const OUT_DIR = path.join(ROOT, 'output', 'ws7-b');
export const WS7A_DIR = path.join(ROOT, 'output', 'ws7-a');
export const RULES_VERSION = 'ws7b-v1-20261227';
export const BATCH_SIZE = 25;
export const EXPECTED_GAP_WORDS = 2763;
export const EXPECTED_BATCHES = 111;
export const COST_CAP_YUAN_DEFAULT = 50;

// 与 tools/ws7a_wordgap.mjs / build_banks.mjs 同一份繁中黑名单（strict 简体口径）。
export const TRAD = new Set(('這個們說時會學習國麼為樣對過還讓從來裡覺開關點電話語讀寫聽買賣車馬鳥魚網頁體認識記練習' +
  '愛樂見現將無問題應該當經給與義譯詞單獨幾條關於機關係報導處務員動態勢區醫藥廠場長門問間隊際陸續' +
  '費價錢鐘錶頭腦腳臉書畫筆記號碼數字總統計較僅據類別標準確實際執業專題論證據').split(''));

// 包源 TSV（只读）：assets/packs/cet4.tsv + packs-src/{cet6,kaoyan,ielts}.tsv。
export const PACK_SOURCES = [
  { id: 'cet4', file: path.join(ROOT, 'app', 'src', 'main', 'assets', 'packs', 'cet4.tsv') },
  { id: 'cet6', file: path.join(ROOT, 'packs-src', 'cet6.tsv') },
  { id: 'kaoyan', file: path.join(ROOT, 'packs-src', 'kaoyan.tsv') },
  { id: 'ielts', file: path.join(ROOT, 'packs-src', 'ielts.tsv') },
];

// 管线只读守卫范围：生成/校验/汇总全过程不得改动这些路径。
export const READONLY_GUARD_FILES = [
  ...PACK_SOURCES.map(p => p.file),
  path.join(ROOT, 'release', 'packs.json'),
  path.join(ROOT, 'app', 'src', 'main', 'assets', 'packs', 'manifest.json'),
];

export function sha256File(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

export function guardHashes() {
  const out = {};
  for (const file of READONLY_GUARD_FILES) {
    out[path.relative(ROOT, file).replace(/\\/g, '/')] = fs.existsSync(file) ? sha256File(file) : 'MISSING';
  }
  return out;
}

export function assertGuardUnchanged(before, label) {
  const after = guardHashes();
  for (const key of Object.keys(before)) {
    if (before[key] !== after[key]) throw new Error(`${label}: 只读守卫文件被修改：${key}`);
  }
  return after;
}

export function hasTraditional(text) {
  for (const ch of text) if (TRAD.has(ch)) return true;
  return false;
}

export function tokensOf(text) {
  return text.toLowerCase().match(/[a-z]+(?:'[a-z]+)*/g) || [];
}

const ALLOW_UPPER = new Set(['I', "I'm", "I've", "I'll", "I'd", 'TV', 'OK']);

export function hasRareProperNoun(en, targetLower) {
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

export function countTargetOccurrences(en, headword) {
  const target = headword.toLowerCase().trim();
  if (target.includes(' ') || target.includes('-')) {
    const escaped = target.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').replace(/-/g, '[- ]');
    const re = new RegExp(`(?:^|[^a-z])${escaped}(?:$|[^a-z])`, 'gi');
    return (en.match(re) || []).length;
  }
  return tokensOf(en).filter(t => t === target).length;
}

/** 读取 9 列 TSV（与 PackCatalog.parseRow 同口径：>=8 列、首列为空忽略）。 */
export function parseTsvLine(line) {
  if (!line || !line.trim()) return null;
  const p = line.replace(/^\uFEFF/, '').split('\t');
  if (p.length < 8) return null;
  const headword = p[0].trim();
  if (!headword) return null;
  return {
    headword,
    phonetic: p[1].trim(),
    pos: p[2].trim(),
    meaning: p[3].trim(),
    example: (p[4] || '').trim(),
    exampleZh: (p[5] || '').trim(),
    mnemonic: (p[6] || '').trim(),
    tier: p[7].trim() === '1' ? 1 : 2,
    source: (p[8] || '').trim(),
  };
}

/** 按 headword（小写）合并四个包源；tier 取最小（任一包 tier1 即 tier1），banks 记录来源包。 */
export function loadMergedWords() {
  const map = new Map();
  for (const src of PACK_SOURCES) {
    if (!fs.existsSync(src.file)) throw new Error(`缺少包源 TSV：${path.relative(ROOT, src.file)}`);
    for (const line of fs.readFileSync(src.file, 'utf8').split(/\r?\n/)) {
      const row = parseTsvLine(line);
      if (!row) continue;
      const key = row.headword.toLowerCase();
      const cur = map.get(key);
      if (!cur) {
        map.set(key, { ...row, banks: [src.id] });
      } else {
        if (!cur.banks.includes(src.id)) cur.banks.push(src.id);
        if (row.tier < cur.tier) cur.tier = row.tier;
        for (const f of ['phonetic', 'pos', 'meaning', 'example', 'exampleZh', 'mnemonic']) {
          if (!cur[f] && row[f]) cur[f] = row[f];
        }
      }
    }
  }
  return map;
}

/** 缺口词清单：优先 output/ws7-a/remaining-gaps.tsv（category=example，2763 行 = 阶段 B 口径，已排除 A strict 13）。 */
export function loadGapHeadwords(options = {}) {
  const gapsFile = options.gapsFile || path.join(WS7A_DIR, 'remaining-gaps.tsv');
  if (fs.existsSync(gapsFile)) {
    const rows = [];
    for (const line of fs.readFileSync(gapsFile, 'utf8').split(/\r?\n/)) {
      if (!line || line.startsWith('category\t')) continue;
      const [category, headword] = line.split('\t');
      if (category === 'example' && headword && headword.trim()) rows.push(headword.trim());
    }
    return { rows, source: path.relative(ROOT, gapsFile).replace(/\\/g, '/') };
  }
  // 回退：从包源直接盘点 tier2 且缺 example 或 exampleZh，并排除 A 阶段 strict 已提案词（qa-sample-examples.tsv）。
  const merged = loadMergedWords();
  const strictA = new Set();
  const sampleA = path.join(WS7A_DIR, 'qa-sample-examples.tsv');
  if (fs.existsSync(sampleA)) {
    for (const line of fs.readFileSync(sampleA, 'utf8').split(/\r?\n/)) {
      if (!line || line.startsWith('headword\t')) continue;
      const h = line.split('\t')[0];
      if (h && h.trim()) strictA.add(h.trim().toLowerCase());
    }
  }
  const rows = [];
  for (const [key, w] of merged) {
    if (w.tier !== 2) continue;
    if (w.example && w.exampleZh) continue;
    if (strictA.has(key)) continue;
    rows.push(w.headword);
  }
  return { rows, source: 'computed-from-packs (fallback)' };
}

/** example-ceiling 诊断（可选）：pairsWithSimplifiedZh/pairsWithTraditionalZh 判断是否有可参考平行句。 */
export function loadCeiling() {
  const file = path.join(WS7A_DIR, 'example-ceiling.tsv');
  const map = new Map();
  if (!fs.existsSync(file)) return map;
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    if (!line || line.startsWith('headword\t')) continue;
    const [headword, pairs, simp, trad] = line.split('\t');
    if (!headword) continue;
    const s = Number(simp) || 0;
    const t = Number(trad) || 0;
    map.set(headword.toLowerCase(), { pairs: Number(pairs) || 0, simplified: s, traditional: t });
  }
  return map;
}

/** 可选参考句 TSV（headword, example_en, example_zh）→ map。 */
export function loadReferences(file) {
  const map = new Map();
  if (!file || !fs.existsSync(file)) return map;
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    if (!line || line.startsWith('headword\t')) continue;
    const [headword, en, zh] = line.split('\t');
    if (!headword || !en || !zh) continue;
    map.set(headword.trim().toLowerCase(), { example_en: en.trim(), example_zh: zh.trim() });
  }
  return map;
}

export const ITEM_RULES = {
  enMinWords: 6,
  enMaxWords: 14,
  enMinChars: 12,
  enMaxChars: 120,
  zhMinChars: 4,
  zhMaxChars: 100,
  collocationMaxChars: 60,
};

/** 单条输出校验（纯函数，供 validate.mjs 与 run-batches.mjs 共用；返回 errors 数组，空=通过）。 */
export function checkItem(item, expected = {}) {
  const errors = [];
  if (!item || typeof item !== 'object' || Array.isArray(item)) return ['item 不是对象'];
  const id = typeof item.id === 'string' ? item.id.trim() : '';
  const headword = typeof item.headword === 'string' ? item.headword.trim() : '';
  const en = typeof item.example_en === 'string' ? item.example_en.trim() : '';
  const zh = typeof item.example_zh === 'string' ? item.example_zh.trim() : '';
  const collocation = typeof item.collocation === 'string' ? item.collocation.trim() : '';
  if (expected.id != null && id !== expected.id) errors.push(`id 不匹配：期望 ${expected.id}，实际 ${id || '(空)'}`);
  if (expected.headword != null && headword !== expected.headword) errors.push(`headword 不匹配：期望 ${expected.headword}，实际 ${headword || '(空)'}`);
  if (!headword) errors.push('headword 为空');
  const targetLower = (expected.headword || headword).toLowerCase();
  if (!en) {
    errors.push('example_en 为空');
  } else {
    const words = en.split(/\s+/).filter(Boolean);
    if (words.length < ITEM_RULES.enMinWords || words.length > ITEM_RULES.enMaxWords) {
      errors.push(`example_en 词数越界：${words.length}（需 ${ITEM_RULES.enMinWords}-${ITEM_RULES.enMaxWords}）`);
    }
    if (en.length < ITEM_RULES.enMinChars || en.length > ITEM_RULES.enMaxChars) {
      errors.push(`example_en 长度越界：${en.length}（需 ${ITEM_RULES.enMinChars}-${ITEM_RULES.enMaxChars}）`);
    }
    if (!/[.!?]$/.test(en)) errors.push('example_en 未以 .!? 结尾');
    if (/[\u4e00-\u9fff]/.test(en)) errors.push('example_en 含中文字符');
    if (/[<>{}\[\]|_*#@~^]/.test(en)) errors.push('example_en 含禁用符号');
    if (targetLower && countTargetOccurrences(en, targetLower) !== 1) {
      errors.push(`目标词恰现一次校验失败：${headword} 出现 ${countTargetOccurrences(en, targetLower)} 次`);
    }
    if (targetLower && hasRareProperNoun(en, targetLower)) errors.push('example_en 含疑似生僻专名（句中大写词）');
  }
  if (!zh) {
    errors.push('example_zh 为空');
  } else {
    if (zh.length < ITEM_RULES.zhMinChars || zh.length > ITEM_RULES.zhMaxChars) {
      errors.push(`example_zh 长度越界：${zh.length}（需 ${ITEM_RULES.zhMinChars}-${ITEM_RULES.zhMaxChars}）`);
    }
    if (!/[\u4e00-\u9fff]/.test(zh)) errors.push('example_zh 不含中文');
    if (hasTraditional(zh)) errors.push('example_zh 含繁体中文字（strict 简体口径）');
    if (zh === en) errors.push('example_zh 与英文例句相同');
  }
  if (!collocation) {
    errors.push('collocation 为空');
  } else {
    if (collocation.length > ITEM_RULES.collocationMaxChars) errors.push(`collocation 过长：${collocation.length}`);
    if (/[\u4e00-\u9fff]/.test(collocation)) errors.push('collocation 含中文');
    if (!/^[A-Za-z][A-Za-z' -]*$/.test(collocation)) errors.push('collocation 只允许英文词与空格/撇号/连字符');
    if (tokensOf(collocation).length < 2) errors.push('collocation 至少两个英文词');
  }
  return errors;
}

/** 整批输出校验：输出必须是 {"items":[...]} 且与批次输入 id/headword 一一对应。 */
export function checkBatchOutput(expectedItems, parsed) {
  const errors = [];
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return { ok: false, errors: ['输出不是 JSON 对象'], itemErrors: {} };
  if (!Array.isArray(parsed.items)) return { ok: false, errors: ['缺少 items 数组'], itemErrors: {} };
  const items = parsed.items;
  const expectedById = new Map(expectedItems.map(w => [w.id, w]));
  const seen = new Set();
  const itemErrors = {};
  if (items.length !== expectedItems.length) {
    errors.push(`items 数量不符：期望 ${expectedItems.length}，实际 ${items.length}`);
  }
  for (const item of items) {
    const id = item && typeof item.id === 'string' ? item.id.trim() : '';
    if (!expectedById.has(id)) {
      errors.push(`出现未知 id：${id || '(空)'}`);
      continue;
    }
    if (seen.has(id)) {
      errors.push(`重复 id：${id}`);
      continue;
    }
    seen.add(id);
    const errs = checkItem(item, expectedById.get(id));
    if (errs.length) itemErrors[id] = errs;
  }
  for (const w of expectedItems) {
    if (!seen.has(w.id)) errors.push(`缺少 id：${w.id}（${w.headword}）`);
  }
  const ok = errors.length === 0 && Object.keys(itemErrors).length === 0;
  return { ok, errors, itemErrors };
}

export function writeJson(file, value) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(value, null, 2) + '\n');
}
