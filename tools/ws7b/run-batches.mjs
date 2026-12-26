#!/usr/bin/env node
// WS7-B 步骤 3：批跑器（默认 --dry-run：只组装请求，绝不联网/不计费）。
// 付费调用（--live）为 fail-closed：必须 WS7B_ALLOW_PAID=1 + 模型端点/密钥/名称 + 单价 + 费用上限（≤¥50）全部显式提供且预算预检通过；
// 未获老板批准费用上限前不得启用。凭证只从环境变量读取，绝不落盘/打印。
// 用法：
//   node tools/ws7b/run-batches.mjs [--dry-run] [--inputs output/ws7-b/batches] [--out output/ws7-b/requests]
//   node tools/ws7b/run-batches.mjs --live --max-batches 1
import fs from 'node:fs';
import path from 'node:path';
import {
  ROOT, OUT_DIR, EXPECTED_BATCHES, COST_CAP_YUAN_DEFAULT, guardHashes, assertGuardUnchanged, checkBatchOutput, writeJson,
} from './lib.mjs';

function option(name, fallback) {
  const i = process.argv.indexOf(name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
}
const hasFlag = name => process.argv.includes(name);

const inputsDir = path.resolve(ROOT, option('--inputs', path.relative(ROOT, path.join(OUT_DIR, 'batches'))));
const manifestFile = path.join(inputsDir, '..', 'manifest.json');
if (!fs.existsSync(manifestFile)) throw new Error(`缺少 manifest：${manifestFile}（请先运行 node tools/ws7b/prepare.mjs）`);
const manifest = JSON.parse(fs.readFileSync(manifestFile, 'utf8'));
const batchFiles = fs.readdirSync(inputsDir).filter(f => /^batch-\d+\.json$/.test(f)).sort();
if (!batchFiles.length) throw new Error(`没有批次输入文件：${inputsDir}`);
if (batchFiles.length !== EXPECTED_BATCHES) console.warn(`[warn] 批次数=${batchFiles.length}（基准 ${EXPECTED_BATCHES}）`);

const promptFile = path.join(ROOT, 'tools', 'ws7b', 'prompt.md');
const promptMd = fs.readFileSync(promptFile, 'utf8');
function substringAfter(text, marker) { const i = text.indexOf(marker); if (i < 0) throw new Error(`prompt.md 缺少 ${marker}`); return text.slice(i + marker.length); }
function substringBefore(text, marker) { const i = text.indexOf(marker); if (i < 0) throw new Error(`prompt.md 缺少 ${marker}`); return text.slice(0, i); }
const systemPrompt = substringBefore(substringAfter(promptMd, '## System'), '## 输出约束').trim();

function buildRequest(batch, model, temperature, maxTokens) {
  const words = (batch.words || []).map(w => ({
    id: w.id,
    headword: w.headword,
    pos: w.pos || '',
    meaning: w.meaning || '',
    ...(w.reference_en ? { reference_en: w.reference_en, reference_zh: w.reference_zh } : {}),
  }));
  return {
    batch_id: batch.batch_id,
    model,
    temperature,
    max_tokens: maxTokens,
    response_format: { type: 'json_object' },
    messages: [
      { role: 'system', content: systemPrompt },
      { role: 'user', content: JSON.stringify({ task: '生成本批 25 个词的例句/译文/搭配，严格按系统规则只输出 JSON', words }) },
    ],
  };
}

function estimateTokens(batchCount) {
  const inputLow = Math.round(batchCount * 1500 * 1.2);
  const inputHigh = Math.round(batchCount * 2400 * 1.2);
  const outputLow = Math.round(batchCount * 1550 * 1.2);
  const outputHigh = Math.round(batchCount * 2350 * 1.2);
  return {
    inputTokens: [inputLow, inputHigh],
    outputTokens: [outputLow, outputHigh],
    totalTokens: [inputLow + outputLow, inputHigh + outputHigh],
    retryAllowance: '+20% 已计入',
    costFormula: 'cost_yuan = input_tokens/1e6*in_price + output_tokens/1e6*out_price',
    suggestedCapYuan: COST_CAP_YUAN_DEFAULT,
  };
}

function runDryRun() {
  const outDir = path.resolve(ROOT, option('--out', path.relative(ROOT, path.join(OUT_DIR, 'requests'))));
  const temperature = Number(option('--temperature', '0.3'));
  const maxTokens = Number(option('--max-tokens', '3500'));
  const model = process.env.WS7B_MODEL_NAME || 'TBD-prompt-prep-only';
  const guardBefore = guardHashes();
  fs.mkdirSync(outDir, { recursive: true });
  let wordCount = 0;
  for (const f of batchFiles) {
    const batch = JSON.parse(fs.readFileSync(path.join(inputsDir, f), 'utf8'));
    wordCount += batch.words.length;
    writeJson(path.join(outDir, f), buildRequest(batch, model, temperature, maxTokens));
  }
  const guardAfter = assertGuardUnchanged(guardBefore, 'run-batches dry-run');
  const plan = {
    mode: 'dry-run',
    paidCalls: 0,
    networkUsed: false,
    generatedAt: new Date().toISOString(),
    batches: batchFiles.length,
    words: wordCount,
    model,
    temperature,
    max_tokens: maxTokens,
    response_format: 'json_object',
    estimate: estimateTokens(batchFiles.length),
    guardBefore,
    guardAfter,
    note: 'dry-run 仅生成请求文件；未调用任何模型、未产生费用。--live 需老板批准费用上限且显式设置环境变量。',
  };
  writeJson(path.join(outDir, '..', 'plan.json'), plan);
  console.log(`dry-run: batches=${batchFiles.length} words=${wordCount} requests=${path.relative(ROOT, outDir)} paidCalls=0 networkUsed=false`);
  console.log(`estimate tokens in=${plan.estimate.inputTokens.join('-')} out=${plan.estimate.outputTokens.join('-')} capYuan=${COST_CAP_YUAN_DEFAULT}（未计费）`);
}

async function runLive() {
  if (process.env.WS7B_ALLOW_PAID !== '1') {
    throw new Error('拒绝付费调用：未获批准。需老板批准费用上限后显式设置 WS7B_ALLOW_PAID=1 及相关环境变量。');
  }
  const baseUrl = (process.env.WS7B_MODEL_BASE_URL || '').replace(/\/+$/, '');
  const apiKey = process.env.WS7B_MODEL_API_KEY || '';
  const model = process.env.WS7B_MODEL_NAME || '';
  const inPrice = Number(process.env.WS7B_PRICE_IN_PER_M || 'NaN');
  const outPrice = Number(process.env.WS7B_PRICE_OUT_PER_M || 'NaN');
  const capYuan = Number(process.env.WS7B_COST_CAP_YUAN || String(COST_CAP_YUAN_DEFAULT));
  if (!baseUrl || !apiKey || !model) throw new Error('缺少 WS7B_MODEL_BASE_URL / WS7B_MODEL_API_KEY / WS7B_MODEL_NAME，拒绝付费调用');
  if (!/^https:\/\//.test(baseUrl)) throw new Error('WS7B_MODEL_BASE_URL 必须为 https');
  if (!Number.isFinite(inPrice) || !Number.isFinite(outPrice) || inPrice < 0 || outPrice < 0) throw new Error('缺少有效单价 WS7B_PRICE_IN_PER_M / WS7B_PRICE_OUT_PER_M，无法做费用上限预检');
  if (!Number.isFinite(capYuan) || capYuan <= 0 || capYuan > COST_CAP_YUAN_DEFAULT) throw new Error(`费用上限必须在 (0, ${COST_CAP_YUAN_DEFAULT}] 元内`);
  const maxBatches = Math.max(1, Math.min(Number(option('--max-batches', '1')) || 1, batchFiles.length));
  const temperature = Number(option('--temperature', '0.3'));
  const maxTokens = Number(option('--max-tokens', '3500'));
  const worstPerBatch = (2400 * 1.2 / 1e6) * inPrice + (2350 * 1.2 / 1e6) * outPrice;
  const worst = worstPerBatch * maxBatches * 2;
  if (worst > capYuan) throw new Error(`预算预检拒绝：最坏估算 ¥${worst.toFixed(4)}（含 1 次重试）> 上限 ¥${capYuan}`);
  const outputsDir = path.resolve(ROOT, option('--out', path.relative(ROOT, path.join(OUT_DIR, 'outputs'))));
  fs.mkdirSync(outputsDir, { recursive: true });
  let spent = 0;
  const ledger = [];
  for (const f of batchFiles.slice(0, maxBatches)) {
    const batch = JSON.parse(fs.readFileSync(path.join(inputsDir, f), 'utf8'));
    const request = buildRequest(batch, model, temperature, maxTokens);
    let accepted = null;
    let lastError = '';
    for (let attempt = 1; attempt <= 2 && !accepted; attempt++) {
      const res = await fetch(`${baseUrl}/chat/completions`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${apiKey}` },
        body: JSON.stringify(request),
        signal: AbortSignal.timeout(60_000),
      });
      if (!res.ok) { lastError = `HTTP ${res.status}`; continue; }
      const body = await res.json();
      const usage = body.usage || {};
      const inTok = Number(usage.prompt_tokens) || 0;
      const outTok = Number(usage.completion_tokens) || 0;
      spent += (inTok / 1e6) * inPrice + (outTok / 1e6) * outPrice;
      if (spent > capYuan) throw new Error(`已达到费用上限 ¥${capYuan}（已用 ¥${spent.toFixed(4)}），中止并保留已落盘结果`);
      const content = body.choices?.[0]?.message?.content ?? '';
      fs.writeFileSync(path.join(outputsDir, f.replace(/\.json$/, '.raw.txt')), content);
      let parsed = null;
      try {
        const cleaned = content.trim().replace(/^```(?:json)?\s*/i, '').replace(/```$/i, '').trim();
        parsed = JSON.parse(cleaned);
      } catch (e) {
        lastError = `JSON 解析失败：${e.message}`;
      }
      if (parsed) {
        const verdict = checkBatchOutput(batch.words.map(w => ({ id: w.id, headword: w.headword })), parsed);
        if (verdict.ok) {
          accepted = parsed;
          writeJson(path.join(outputsDir, f.replace(/\.json$/, '.out.json')), parsed);
        } else {
          lastError = `校验失败：${verdict.errors.join('; ') || JSON.stringify(verdict.itemErrors)}`;
        }
      }
      ledger.push({ batch: batch.batch_id, attempt, inputTokens: inTok, outputTokens: outTok, costYuan: Number(((inTok / 1e6) * inPrice + (outTok / 1e6) * outPrice).toFixed(6)), accepted: !!accepted, error: accepted ? '' : lastError });
    }
    if (!accepted) throw new Error(`批次 ${batch.batch_id} 重试后仍失败：${lastError}`);
  }
  writeJson(path.join(outputsDir, '..', 'ledger.json'), { generatedAt: new Date().toISOString(), batches: maxBatches, spentYuan: Number(spent.toFixed(6)), capYuan, ledger });
  console.log(`live: batches=${maxBatches} accepted=${ledger.filter(l => l.accepted).length} spentYuan=${spent.toFixed(4)} cap=${capYuan}`);
}

if (hasFlag('--live')) {
  runLive().catch(e => { console.error('LIVE-REFUSED/FAILED:', e.message); process.exit(1); });
} else {
  runDryRun();
}
