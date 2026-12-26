#!/usr/bin/env node
// WS7-B 步骤 1：只读盘点 → 2763 缺口词 → 25 词/批 × 111 批输入文件（不调模型、不计费）。
// 用法：node tools/ws7b/prepare.mjs [--gaps output/ws7-a/remaining-gaps.tsv] [--references refs.tsv] [--out output/ws7-b]
import fs from 'node:fs';
import path from 'node:path';
import {
  ROOT, OUT_DIR, RULES_VERSION, BATCH_SIZE, EXPECTED_GAP_WORDS, EXPECTED_BATCHES,
  guardHashes, assertGuardUnchanged, loadMergedWords, loadGapHeadwords, loadCeiling, loadReferences, writeJson,
} from './lib.mjs';

function option(name, fallback) {
  const i = process.argv.indexOf(name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
}
const hasFlag = name => process.argv.includes(name);

const outDir = path.resolve(ROOT, option('--out', path.relative(ROOT, OUT_DIR)));
const batchSize = Number(option('--batch-size', String(BATCH_SIZE)));
const allowDrift = hasFlag('--allow-count-drift');

const guardBefore = guardHashes();
const merged = loadMergedWords();
const gaps = loadGapHeadwords({ gapsFile: option('--gaps', '') ? path.resolve(ROOT, option('--gaps', '')) : undefined });
const ceiling = loadCeiling();
const references = loadReferences(option('--references', '') ? path.resolve(ROOT, option('--references', '')) : '');
const hasRefsFile = references.size > 0;

const seen = new Set();
const words = [];
const missingFromPacks = [];
for (const headword of gaps.rows) {
  const key = headword.toLowerCase();
  if (seen.has(key)) continue;
  seen.add(key);
  const meta = merged.get(key);
  if (!meta) {
    missingFromPacks.push(headword);
    continue;
  }
  const refStat = ceiling.get(key);
  const refPairs = refStat ? refStat.simplified + refStat.traditional : 0;
  const ref = references.get(key);
  words.push({
    id: `w7b-${String(words.length + 1).padStart(4, '0')}`,
    headword: meta.headword,
    pos: meta.pos,
    meaning: meta.meaning,
    banks: meta.banks,
    tier: meta.tier,
    source_type: (hasRefsFile ? !!ref : refPairs > 0) ? 'tatoeba_reference' : 'pure_generation',
    ref_pairs: refPairs,
    reference_en: ref ? ref.example_en : '',
    reference_zh: ref ? ref.example_zh : '',
  });
}

if (missingFromPacks.length) throw new Error(`缺口词在包源中找不到：${missingFromPacks.slice(0, 5).join(', ')}（共 ${missingFromPacks.length}）`);
if (!allowDrift && words.length !== EXPECTED_GAP_WORDS) {
  throw new Error(`缺口词数量漂移：期望 ${EXPECTED_GAP_WORDS}，实际 ${words.length}（如确认口径变更请加 --allow-count-drift）`);
}
if (words.length !== EXPECTED_GAP_WORDS && allowDrift) {
  console.warn(`[warn] 缺口词数量漂移（允许）：${words.length}，期望 ${EXPECTED_GAP_WORDS}`);
}

const batches = [];
for (let i = 0; i < words.length; i += batchSize) {
  const chunk = words.slice(i, i + batchSize);
  const batchId = `b${String(batches.length + 1).padStart(3, '0')}`;
  batches.push({
    batch_id: batchId,
    rules_version: RULES_VERSION,
    words: chunk.map(w => ({
      id: w.id,
      headword: w.headword,
      pos: w.pos,
      meaning: w.meaning,
      ...(w.reference_en ? { reference_en: w.reference_en, reference_zh: w.reference_zh } : {}),
    })),
  });
}
if (!allowDrift && batches.length !== EXPECTED_BATCHES) {
  throw new Error(`批次数漂移：期望 ${EXPECTED_BATCHES}，实际 ${batches.length}`);
}

fs.mkdirSync(path.join(outDir, 'batches'), { recursive: true });
for (const b of batches) writeJson(path.join(outDir, 'batches', `batch-${b.batch_id.slice(1)}.json`), b);

const wordsTsv = ['id\theadword\tpos\tmeaning\tbanks\ttier\tsource_type\tref_pairs'];
for (const w of words) {
  const clean = s => String(s || '').replace(/[\t\r\n]+/g, ' ');
  wordsTsv.push([w.id, w.headword, w.pos, w.meaning, w.banks.join(','), w.tier, w.source_type, w.ref_pairs].map(clean).join('\t'));
}
fs.writeFileSync(path.join(outDir, 'words.tsv'), wordsTsv.join('\n') + '\n');

const guardAfter = assertGuardUnchanged(guardBefore, 'prepare');
const pure = words.filter(w => w.source_type === 'pure_generation').length;
const withRef = words.filter(w => w.source_type === 'tatoeba_reference').length;
writeJson(path.join(outDir, 'manifest.json'), {
  generatedAt: new Date().toISOString(),
  rulesVersion: RULES_VERSION,
  gapSource: gaps.source,
  batchSize,
  counts: {
    words: words.length,
    batches: batches.length,
    pureGeneration: pure,
    withTatoebaReference: withRef,
    ceilingAppearedWords: words.filter(w => w.ref_pairs > 0).length,
    referenceSentencesProvided: words.filter(w => w.reference_en).length,
  },
  guardBefore,
  guardAfter,
  appDataUntouched: true,
  outputs: ['words.tsv', 'batches/batch-*.json', 'manifest.json'],
});
console.log(`words=${words.length} batches=${batches.length} batchSize=${batchSize} pure=${pure} withRef=${withRef} refSentences=${words.filter(w => w.reference_en).length}`);
console.log(`gapSource=${gaps.source} out=${path.relative(ROOT, outDir)} (只读守卫通过，未修改任何包源/资产)`);
