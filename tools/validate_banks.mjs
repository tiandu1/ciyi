// 词库校验：
//   1) 手工源词库 app/src/main/assets/banks/*.tsv（7 列）
//   2) 构建产物 app/src/main/assets/packs/*.tsv + manifest.json
// 任何问题都会打印并以退出码 1 结束，便于 CI/门禁。
import fs from 'node:fs';
import path from 'node:path';

import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..');
const srcDir = path.join(root, 'app/src/main/assets/banks');
const packDir = path.join(root, 'app/src/main/assets/packs');
let problems = 0;
const fail = (...a) => { problems++; console.log('  [FAIL]', ...a); };

// ---------------------------------------------------------------- 手工源词库
console.log('== 手工源词库（banks/*.tsv）');
const srcWords = new Set();
for (const f of ['cet4.tsv', 'cet6.tsv', 'kaoyan.tsv', 'ielts.tsv']) {
  const file = path.join(srcDir, f);
  if (!fs.existsSync(file)) { fail(`${f} 不存在`); continue; }
  const lines = fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '')
    .split(/\r?\n/).filter(l => l.trim());
  const seen = new Set();
  lines.forEach((line, i) => {
    const p = line.split('\t');
    const where = `${f}:${i + 1}`;
    if (p.length !== 7) { fail(`${where} 列数 ${p.length} != 7`); return; }
    const [word, ipa, pos, meaning, ex, exZh, mnem] = p.map(s => s.trim());
    if (!word || !ipa || !pos || !meaning || !ex || !exZh || !mnem) fail(`${where} ${word} 有空字段`);
    if (!/^[a-z][a-z'’ -]*$/i.test(word)) fail(`${where} 词形异常 ${word}`);
    if (!ipa.startsWith('/') || !ipa.endsWith('/')) fail(`${where} ${word} 音标缺斜杠`);
    if (!/[\u4e00-\u9fa5]/.test(meaning)) fail(`${where} ${word} 释义无中文`);
    if (!/[\u4e00-\u9fa5]/.test(exZh)) fail(`${where} ${word} 例句翻译无中文`);
    const stem = word.replace(/[^a-z]/gi, '').slice(0, 3).toLowerCase();
    const toks = ex.toLowerCase().match(/[a-z]+/g) || [];
    if (!toks.some(t => t.startsWith(stem))) fail(`${where} ${word} 例句未包含词形`);
    if (seen.has(word)) fail(`${where} ${f} 内重复 ${word}`);
    seen.add(word);
    srcWords.add(word.toLowerCase());
  });
  console.log(`  ${f}: ${lines.length} 行`);
}

// ---------------------------------------------------------------- 构建产物
console.log('\n== 词库包（packs/）');
const manifestFile = path.join(packDir, 'manifest.json');
if (!fs.existsSync(manifestFile)) {
  fail('manifest.json 不存在，请运行 node tools/build_banks.mjs');
} else {
  const manifest = JSON.parse(fs.readFileSync(manifestFile, 'utf8'));
  console.log(`  format=${manifest.format} coreWords=${manifest.coreWords} generatedAt=${manifest.generatedAt}`);
  if (manifest.format !== 2) fail(`manifest.format 应为 2，实际 ${manifest.format}`);
  if (!(manifest.coreWords >= 1000 && manifest.coreWords <= 1500)) {
    fail(`核心词数量 ${manifest.coreWords} 不在 1000–1500`);
  }
  if (!Array.isArray(manifest.banks) || manifest.banks.length !== 4) fail('manifest.banks 应为 4 个词库');

  const globalCore = new Map(); // headword -> tier，跨词库一致性
  for (const bank of manifest.banks || []) {
    const file = path.join(packDir, bank.file);
    if (!fs.existsSync(file)) { fail(`${bank.code} 文件缺失`); continue; }
    const raw = fs.readFileSync(file);
    const sha = crypto.createHash('sha256').update(raw).digest('hex');
    if (sha !== bank.sha256) fail(`${bank.code} sha256 不匹配`);
    const lines = raw.toString("utf8").split('\n').filter(l => l.trim());
    if (lines.length !== bank.total) fail(`${bank.code} total ${bank.total} != 实际 ${lines.length}`);
    if (lines.length < 3000) fail(`${bank.code} 去重后仅 ${lines.length} 词（< 3000）`);
    const seen = new Set();
    let tier1 = 0; let exCount = 0;
    lines.forEach((line, i) => {
      const p = line.split('\t');
      const where = `${bank.code}:${i + 1}`;
      if (p.length !== 9) { fail(`${where} 列数 ${p.length} != 9`); return; }
      const [word, ipa, pos, meaning, ex, exZh, , tier, source] = p;
      if (seen.has(word.toLowerCase())) fail(`${where} 重复 ${word}`);
      seen.add(word.toLowerCase());
      if (tier !== '1' && tier !== '2') fail(`${where} tier 非法 ${tier}`);
      if (!meaning || !/[\u4e00-\u9fa5]/.test(meaning)) fail(`${where} ${word} 释义缺失/无中文`);
      if (ipa && (!ipa.startsWith('/') || !ipa.endsWith('/'))) fail(`${where} ${word} 音标未包裹`);
      if (ex && !/[\u4e00-\u9fa5]/.test(exZh)) fail(`${where} ${word} 有例句但无中文译文`);
      if (!/^(ciyi|ecdict|tatoeba:\d+)$/.test(source)) fail(`${where} ${word} 来源标记异常 ${source}`);
      if (ex) exCount++;
      if (tier === '1') {
        tier1++;
        if (!ipa || !pos || !meaning || !ex || !exZh) fail(`${where} ${word} 核心词字段不完整`);
      }
      if (globalCore.has(word.toLowerCase()) && globalCore.get(word.toLowerCase()) !== tier) {
        fail(`${word} 跨词库 tier 不一致：${globalCore.get(word.toLowerCase())} vs ${tier}`);
      }
      globalCore.set(word.toLowerCase(), tier);
    });
    if (tier1 !== bank.tier1) fail(`${bank.code} tier1 ${bank.tier1} != 实际 ${tier1}`);
    const withIpa = lines.filter(l => l.split('\t')[1]).length;
    console.log(`  ${bank.code}: ${lines.length} 词 · 核心 ${tier1} · 例句 ${exCount} · 音标 ${withIpa} · ${(raw.length / 1024).toFixed(0)} KB`);
  }
  const coreTotal = [...globalCore.values()].filter(t => t === '1').length;
  if (coreTotal !== manifest.coreWords) fail(`核心词实际 ${coreTotal} != manifest ${manifest.coreWords}`);
  console.log(`  全局核心词 ${coreTotal}，词条并集 ${globalCore.size}`);
}

console.log(`\nPROBLEMS: ${problems}`);
process.exit(problems === 0 ? 0 : 1);
