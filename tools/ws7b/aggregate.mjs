#!/usr/bin/env node
// WS7-B 步骤 4：校验通过后的待审汇总（只写 output/ws7-b/review/；绝不写 packs-src/assets/DB）。
// 用法：node tools/ws7b/aggregate.mjs [--inputs output/ws7-b/batches] [--outputs output/ws7-b/outputs] [--out output/ws7-b/review]
//       node tools/ws7b/aggregate.mjs --self-test
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { ROOT, OUT_DIR, RULES_VERSION, guardHashes, assertGuardUnchanged, checkBatchOutput, writeJson } from './lib.mjs';

function option(name, fallback) {
  const i = process.argv.indexOf(name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
}

function readWordsTsv(file) {
  const map = new Map();
  if (!fs.existsSync(file)) return map;
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    if (!line || line.startsWith('id\t')) continue;
    const [id, headword, pos, meaning, banks, tier, sourceType] = line.split('\t');
    if (!id) continue;
    map.set(id, { headword, pos, meaning, banks, tier: Number(tier) || 2, sourceType });
  }
  return map;
}

export function aggregate({ inputsDir, outputsDir, outDir }) {
  const guardBefore = guardHashes();
  const batchFiles = fs.readdirSync(inputsDir).filter(f => /^batch-\d+\.json$/.test(f)).sort();
  if (!batchFiles.length) throw new Error(`没有批次输入：${inputsDir}`);
  const wordsMeta = readWordsTsv(path.join(inputsDir, '..', 'words.tsv'));
  const rows = [];
  const missing = [];
  const failed = [];
  for (const f of batchFiles) {
    const batch = JSON.parse(fs.readFileSync(path.join(inputsDir, f), 'utf8'));
    const outFile = path.join(outputsDir, f.replace(/\.json$/, '.out.json'));
    if (!fs.existsSync(outFile)) { missing.push(f); continue; }
    let parsed;
    try {
      parsed = JSON.parse(fs.readFileSync(outFile, 'utf8'));
    } catch (e) {
      failed.push({ file: f, errors: [`JSON 解析失败：${e.message}`] });
      continue;
    }
    const expected = batch.words.map(w => ({ id: w.id, headword: w.headword }));
    const verdict = checkBatchOutput(expected, parsed);
    if (!verdict.ok) { failed.push({ file: f, errors: verdict.errors, itemErrors: verdict.itemErrors }); continue; }
    const inputById = new Map(batch.words.map(w => [w.id, w]));
    for (const item of parsed.items) {
      const w = inputById.get(item.id);
      const meta = wordsMeta.get(item.id);
      rows.push({
        id: item.id,
        headword: w.headword,
        banks: meta ? meta.banks : '',
        tier: meta ? meta.tier : 2,
        pos: (meta && meta.pos) || w.pos || '',
        meaning: (meta && meta.meaning) || w.meaning || '',
        example_en: item.example_en.trim(),
        example_zh: item.example_zh.trim(),
        collocation: item.collocation.trim(),
        source_type: meta ? meta.sourceType : 'pure_generation',
        batch_id: batch.batch_id,
      });
    }
  }
  if (missing.length || failed.length) {
    const err = new Error(`汇总中止：缺输出 ${missing.length} 批，校验失败 ${failed.length} 批（未写入 review）`);
    err.missing = missing;
    err.failed = failed;
    throw err;
  }
  fs.mkdirSync(outDir, { recursive: true });
  const header = ['id', 'headword', 'banks', 'tier', 'pos', 'meaning', 'example_en', 'example_zh', 'collocation', 'source_type', 'batch_id'];
  const clean = s => String(s ?? '').replace(/[\t\r\n]+/g, ' ');
  const tsv = [header.join('\t'), ...rows.map(r => header.map(h => clean(r[h])).join('\t'))].join('\n') + '\n';
  fs.writeFileSync(path.join(outDir, 'candidates.tsv'), tsv);
  const guardAfter = assertGuardUnchanged(guardBefore, 'aggregate');
  const report = {
    generatedAt: new Date().toISOString(),
    rulesVersion: RULES_VERSION,
    applied: false,
    note: '仅生成待审文件；QA 抽检（≥10% 且 ≥30 词）通过并由后续任务批准后才可入库；本脚本不修改 packs-src/assets/DB。',
    batches: batchFiles.length,
    rows: rows.length,
    bySourceType: {
      pure_generation: rows.filter(r => r.source_type === 'pure_generation').length,
      tatoeba_reference: rows.filter(r => r.source_type === 'tatoeba_reference').length,
    },
    outputs: ['candidates.tsv'],
    guardBefore,
    guardAfter,
  };
  writeJson(path.join(outDir, 'review-report.json'), report);
  return report;
}

function selfTest() {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ws7b-agg-'));
  try {
    const inputsDir = path.join(tmp, 'batches');
    const outputsDir = path.join(tmp, 'outputs');
    const outDir = path.join(tmp, 'review');
    fs.mkdirSync(inputsDir, { recursive: true });
    fs.mkdirSync(outputsDir, { recursive: true });
    const batch = {
      batch_id: 'b001',
      rules_version: RULES_VERSION,
      words: [
        { id: 'w7b-0001', headword: 'abandon', pos: 'v.', meaning: '放弃' },
        { id: 'w7b-0002', headword: 'benefit', pos: 'v.', meaning: '有益于' },
      ],
    };
    writeJson(path.join(inputsDir, 'batch-001.json'), batch);
    fs.writeFileSync(path.join(tmp, 'words.tsv'), 'id\theadword\tpos\tmeaning\tbanks\ttier\tsource_type\tref_pairs\nw7b-0001\tabandon\tv.\t放弃\tcet4\t2\tpure_generation\t0\nw7b-0002\tbenefit\tv.\t有益于\tcet4\t2\ttatoeba_reference\t3\n');
    const good = {
      items: [
        { id: 'w7b-0001', headword: 'abandon', example_en: 'They had to abandon the old plan after the storm.', example_zh: '暴风雨过后，他们不得不放弃那个旧计划。', collocation: 'abandon a plan' },
        { id: 'w7b-0002', headword: 'benefit', example_en: 'Regular exercise will benefit both your body and mind.', example_zh: '经常锻炼对身心都有好处。', collocation: 'benefit from' },
      ],
    };
    writeJson(path.join(outputsDir, 'batch-001.out.json'), good);
    const report = aggregate({ inputsDir, outputsDir, outDir });
    const tsv = fs.readFileSync(path.join(outDir, 'candidates.tsv'), 'utf8').trim().split('\n');
    if (report.applied !== false) throw new Error('self-test: applied 必须为 false');
    if (report.rows !== 2 || tsv.length !== 3) throw new Error(`self-test: 行数不符 ${report.rows}/${tsv.length}`);
    if (report.bySourceType.pure_generation !== 1 || report.bySourceType.tatoeba_reference !== 1) throw new Error('self-test: source_type 统计不符');
    if (!tsv[1].includes('abandon a plan')) throw new Error('self-test: candidates 内容缺失');
    // 负例：目标词缺失 → aggregate 必须抛错且不写 candidates
    const bad = JSON.parse(JSON.stringify(good));
    bad.items[0].example_en = 'They had to leave the old plan after the storm.';
    writeJson(path.join(outputsDir, 'batch-001.out.json'), bad);
    fs.rmSync(outDir, { recursive: true, force: true });
    let threw = false;
    try { aggregate({ inputsDir, outputsDir, outDir }); } catch { threw = true; }
    if (!threw) throw new Error('self-test: 非法输出未被 aggregate 拒绝');
    if (fs.existsSync(path.join(outDir, 'candidates.tsv'))) throw new Error('self-test: 校验失败仍写出了 candidates.tsv');
    console.log('aggregate self-test: PASS (2 行/负例拒绝/applied=false)');
  } finally {
    fs.rmSync(tmp, { recursive: true, force: true });
  }
}

const args = process.argv.slice(2);
if (args.includes('--self-test')) {
  selfTest();
} else {
  const inputsDir = path.resolve(ROOT, option('--inputs', path.relative(ROOT, path.join(OUT_DIR, 'batches'))));
  const outputsDir = path.resolve(ROOT, option('--outputs', path.relative(ROOT, path.join(OUT_DIR, 'outputs'))));
  const outDir = path.resolve(ROOT, option('--out', path.relative(ROOT, path.join(OUT_DIR, 'review'))));
  try {
    const report = aggregate({ inputsDir, outputsDir, outDir });
    console.log(`aggregate: batches=${report.batches} rows=${report.rows} pure=${report.bySourceType.pure_generation} ref=${report.bySourceType.tatoeba_reference} applied=false out=${path.relative(ROOT, outDir)}`);
  } catch (e) {
    console.error('AGGREGATE-REFUSED:', e.message);
    if (e.missing) console.error('missing:', e.missing.join(', '));
    if (e.failed) console.error('failed:', JSON.stringify(e.failed).slice(0, 800));
    process.exit(1);
  }
}
