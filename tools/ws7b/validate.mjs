#!/usr/bin/env node
// WS7-B 步骤 2：批次输出 JSON 校验器（结构/数量/id/目标词恰现一次/6–14 词/简体/专名/搭配）。
// 用法：
//   node tools/ws7b/validate.mjs --self-test            # 正例+负例变异自检（不读网络/不写 output）
//   node tools/ws7b/validate.mjs <batch-input.json> <batch-output.json>
//   node tools/ws7b/validate.mjs --dir <inputs-dir> <outputs-dir>
import fs from 'node:fs';
import path from 'node:path';
import { checkBatchOutput, checkItem } from './lib.mjs';

function loadJson(file) {
  const text = fs.readFileSync(file, 'utf8').trim();
  try {
    return { ok: true, value: JSON.parse(text) };
  } catch (e) {
    return { ok: false, error: `JSON 解析失败：${e.message}` };
  }
}

function validatePair(inputFile, outputFile) {
  const input = loadJson(inputFile);
  if (!input.ok) return { ok: false, errors: [input.error], itemErrors: {} };
  const expected = (input.value.words || []).map(w => ({ id: w.id, headword: w.headword }));
  const out = loadJson(outputFile);
  if (!out.ok) return { ok: false, errors: [out.error], itemErrors: {} };
  return checkBatchOutput(expected, out.value);
}

function validateDir(inputsDir, outputsDir) {
  const files = fs.readdirSync(inputsDir).filter(f => /^batch-\d+\.json$/.test(f)).sort();
  const missing = [];
  const failures = {};
  let passed = 0;
  for (const f of files) {
    const outFile = path.join(outputsDir, f.replace(/\.json$/, '.out.json'));
    if (!fs.existsSync(outFile)) {
      missing.push(f);
      continue;
    }
    const r = validatePair(path.join(inputsDir, f), outFile);
    if (r.ok) passed++;
    else failures[f] = r;
  }
  const ok = missing.length === 0 && Object.keys(failures).length === 0;
  return { ok, batches: files.length, passed, missing, failures };
}

function selfTest() {
  const expected = [
    { id: 'w7b-0001', headword: 'abandon' },
    { id: 'w7b-0002', headword: 'benefit' },
  ];
  const good = {
    items: [
      {
        id: 'w7b-0001', headword: 'abandon',
        example_en: 'They had to abandon the old plan after the storm.',
        example_zh: '暴风雨过后，他们不得不放弃那个旧计划。',
        collocation: 'abandon a plan',
      },
      {
        id: 'w7b-0002', headword: 'benefit',
        example_en: 'Regular exercise will benefit both your body and mind.',
        example_zh: '经常锻炼对身心都有好处。',
        collocation: 'benefit from',
      },
    ],
  };
  const results = [];
  const expect = (name, okWanted, fn) => {
    const r = fn();
    const pass = r.ok === okWanted;
    results.push({ name, pass, expected: okWanted, actual: r.ok, errors: r.errors || r.itemErrors });
    if (!pass) console.error(`[SELF-TEST FAIL] ${name}: expected ok=${okWanted}, actual=${r.ok}`);
  };
  expect('valid-batch', true, () => checkBatchOutput(expected, good));
  const clone = () => JSON.parse(JSON.stringify(good));
  expect('missing-item', false, () => { const g = clone(); g.items.pop(); return checkBatchOutput(expected, g); });
  expect('extra-unknown-id', false, () => { const g = clone(); g.items.push({ ...g.items[0], id: 'w7b-9999' }); return checkBatchOutput(expected, g); });
  expect('duplicate-id', false, () => { const g = clone(); g.items[1].id = 'w7b-0001'; return checkBatchOutput(expected, g); });
  expect('wrong-headword', false, () => { const g = clone(); g.items[0].headword = 'ability'; return checkBatchOutput(expected, g); });
  expect('target-missing', false, () => { const g = clone(); g.items[0].example_en = 'They had to leave the old plan after the storm.'; return checkBatchOutput(expected, g); });
  expect('target-twice', false, () => { const g = clone(); g.items[0].example_en = 'They had to abandon and abandon the old plan.'; return checkBatchOutput(expected, g); });
  expect('too-few-words', false, () => { const g = clone(); g.items[0].example_en = 'They abandon it.'; return checkBatchOutput(expected, g); });
  expect('too-many-words', false, () => { const g = clone(); g.items[0].example_en = 'They really had to abandon the very old plan after the terrible storm last night.'; return checkBatchOutput(expected, g); });
  expect('no-ending-punctuation', false, () => { const g = clone(); g.items[0].example_en = 'They had to abandon the old plan after the storm'; return checkBatchOutput(expected, g); });
  expect('cjk-in-english', false, () => { const g = clone(); g.items[0].example_en = 'They had to abandon 旧计划 after the storm.'; return checkBatchOutput(expected, g); });
  expect('traditional-chinese', false, () => { const g = clone(); g.items[0].example_zh = '暴風雨過後，他們不得不放棄那個舊計劃。'; return checkBatchOutput(expected, g); });
  expect('rare-proper-noun', false, () => { const g = clone(); g.items[0].example_en = 'They had to abandon the plan in London after the storm.'; return checkBatchOutput(expected, g); });
  expect('collocation-chinese', false, () => { const g = clone(); g.items[0].collocation = '放弃计划'; return checkBatchOutput(expected, g); });
  expect('collocation-single-word', false, () => { const g = clone(); g.items[0].collocation = 'abandon'; return checkBatchOutput(expected, g); });
  expect('empty-translation', false, () => { const g = clone(); g.items[0].example_zh = ''; return checkBatchOutput(expected, g); });
  expect('not-json-root', false, () => checkBatchOutput(expected, { foo: [] }));
  expect('non-object', false, () => checkBatchOutput(expected, ['x']));
  // 目标词屈折形式不计入 target？规则要求目标词本身现一次：abandoned 不算 abandon。
  expect('inflected-only-fails', false, () => { const g = clone(); g.items[0].example_en = 'They abandoned the old plan after the storm.'; return checkBatchOutput(expected, g); });
  expect('item-check-direct', true, () => { const e = checkItem(good.items[0], expected[0]); return { ok: e.length === 0, errors: e }; });

  const failed = results.filter(r => !r.pass);
  for (const r of results) console.log(`${r.pass ? 'PASS' : 'FAIL'} ${r.name}`);
  console.log(`self-test: ${results.length - failed.length}/${results.length} passed`);
  if (failed.length) process.exit(1);
}

const args = process.argv.slice(2);
if (args.includes('--self-test')) {
  selfTest();
} else if (args[0] === '--dir') {
  const r = validateDir(path.resolve(args[1]), path.resolve(args[2]));
  console.log(JSON.stringify(r, null, 2));
  if (!r.ok) process.exit(1);
} else if (args.length >= 2) {
  const r = validatePair(path.resolve(args[0]), path.resolve(args[1]));
  if (r.ok) {
    console.log('PASS');
  } else {
    console.log(JSON.stringify(r, null, 2));
    process.exit(1);
  }
} else {
  console.error('usage: validate.mjs --self-test | <input.json> <output.json> | --dir <inputs-dir> <outputs-dir>');
  process.exit(2);
}
