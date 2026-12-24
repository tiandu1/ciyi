#!/usr/bin/env node
// WS5/B §3.2 词库包打包工具（零第三方依赖）：TSV → PackExchange zip → dist/packs/pack-<id>-v<N>.zip + 更新 release/packs.json。
// 用法：node tools/build-pack.cjs [--out dist/packs] [--only cet6,ielts]
'use strict';

const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');
const crypto = require('node:crypto');

const ROOT = path.resolve(__dirname, '..');
const PACKS_JSON = path.join(ROOT, 'release', 'packs.json');
const ASSET_TSV_DIR = path.join(ROOT, 'app', 'src', 'main', 'assets', 'packs');
const SRC_TSV_DIR = path.join(ROOT, 'packs-src');
const PACKS_SCHEMA = 1;
const DEFAULT_OUT = path.join(ROOT, 'dist', 'packs');
const MIN_APP_VERSION = 90;
const MAX_SIZE_BYTES = 8 * 1024 * 1024;
const LICENSE = 'ECDICT (MIT) / Tatoeba (CC-BY 2.0 FR)';
const RELEASE_BASE = 'https://github.com/tiandu1/ciyi/releases/download';

// 与 assets/packs/manifest.json 及 release/packs.json 顺序一致；新增词库在此登记（id 正则 ^[a-z0-9_]{1,32}$）。
const PACK_DEFS = [
  { id: 'cet4', name: '四级', description: 'CET-4 核心词库（含例句与助记）', version: 3, source: 'asset' },
  { id: 'cet6', name: '六级', description: 'CET-6 核心词库（含例句与助记）', version: 3, source: 'packs-src' },
  { id: 'kaoyan', name: '考研', description: '考研英语核心词库（含例句与助记）', version: 3, source: 'packs-src' },
  { id: 'ielts', name: '雅思', description: '雅思核心词库（含例句与助记）', version: 3, source: 'packs-src' },
];

// ---------- CRC32 / ZIP（deflate）----------
const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[n] = c >>> 0;
  }
  return table;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

// 固定 DOS 时间（2026-01-01 00:00:00），保证相同输入产出字节一致、sha256 可复现。
const FIXED_DOS_TIME = 0;
const FIXED_DOS_DATE = ((2026 - 1980) << 9) | (1 << 5) | 1;

function zipEntries(entries) {
  const locals = [];
  const centrals = [];
  let offset = 0;
  for (const { name, data } of entries) {
    const nameBuf = Buffer.from(name, 'utf8');
    const raw = Buffer.isBuffer(data) ? data : Buffer.from(data, 'utf8');
    const deflated = zlib.deflateRawSync(raw, { level: 9 });
    const useDeflate = deflated.length < raw.length;
    const body = useDeflate ? deflated : raw;
    const method = useDeflate ? 8 : 0;
    const crc = crc32(raw);
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(0x0800, 6);
    local.writeUInt16LE(method, 8);
    local.writeUInt16LE(FIXED_DOS_TIME, 10);
    local.writeUInt16LE(FIXED_DOS_DATE, 12);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(body.length, 18);
    local.writeUInt32LE(raw.length, 22);
    local.writeUInt16LE(nameBuf.length, 26);
    local.writeUInt16LE(0, 28);
    locals.push(local, nameBuf, body);

    const central = Buffer.alloc(46);
    central.writeUInt32LE(0x02014b50, 0);
    central.writeUInt16LE(20, 4);
    central.writeUInt16LE(20, 6);
    central.writeUInt16LE(0x0800, 8);
    central.writeUInt16LE(method, 10);
    central.writeUInt16LE(FIXED_DOS_TIME, 12);
    central.writeUInt16LE(FIXED_DOS_DATE, 14);
    central.writeUInt32LE(crc, 16);
    central.writeUInt32LE(body.length, 20);
    central.writeUInt32LE(raw.length, 24);
    central.writeUInt16LE(nameBuf.length, 28);
    central.writeUInt16LE(0, 30);
    central.writeUInt16LE(0, 32);
    central.writeUInt16LE(0, 34);
    central.writeUInt16LE(0, 36);
    central.writeUInt32LE(0, 38);
    central.writeUInt32LE(offset, 42);
    centrals.push(central, nameBuf);
    offset += local.length + nameBuf.length + body.length;
  }
  const centralBuf = Buffer.concat(centrals);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(0, 4);
  eocd.writeUInt16LE(0, 6);
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralBuf.length, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20);
  return Buffer.concat([...locals, centralBuf, eocd]);
}

// ---------- TSV 统计与清单 ----------
function sourcePath(def) {
  if (def.source === 'asset') return path.join(ASSET_TSV_DIR, `${def.id}.tsv`);
  return path.join(SRC_TSV_DIR, `${def.id}.tsv`);
}

function readRows(file) {
  const text = fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '');
  const seen = new Set();
  const rows = [];
  for (const line of text.split(/\r?\n/)) {
    if (!line.trim()) continue;
    const cols = line.split('\t');
    if (cols.length < 8) continue;
    const word = cols[0].trim();
    if (!word) continue;
    const key = word.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    rows.push({ line: cols.slice(0, 9).join('\t'), tier1: cols[7].trim() === '1' });
  }
  return rows;
}

function buildManifestJson(def, total, tier1) {
  return JSON.stringify({
    banks: [{
      code: def.id,
      name: def.name,
      version: def.version,
      file: `${def.id}.tsv`,
      total,
      tier1,
    }],
  });
}

function parseArgs(argv) {
  const out = { outDir: DEFAULT_OUT, only: null };
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === '--out' && argv[i + 1]) out.outDir = path.resolve(argv[++i]);
    else if (argv[i] === '--only' && argv[i + 1]) out.only = new Set(argv[++i].split(',').map(s => s.trim()).filter(Boolean));
    else throw new Error(`unknown argument: ${argv[i]}`);
  }
  return out;
}

function main() {
  const args = parseArgs(process.argv.slice(2));
  fs.mkdirSync(args.outDir, { recursive: true });
  const existing = fs.existsSync(PACKS_JSON) ? JSON.parse(fs.readFileSync(PACKS_JSON, 'utf8')) : null;
  const existingById = new Map(((existing && existing.packs) || []).map(p => [p.id, p]));
  const entries = new Map();
  const summary = [];
  for (const def of PACK_DEFS) {
    if (args.only && !args.only.has(def.id)) {
      const prior = existingById.get(def.id);
      if (prior) entries.set(def.id, prior);
      continue;
    }
    const src = sourcePath(def);
    if (!fs.existsSync(src)) throw new Error(`missing source TSV: ${src}`);
    const rows = readRows(src);
    if (!rows.length) throw new Error(`no valid rows in ${src}`);
    const tier1 = rows.filter(r => r.tier1).length;
    const tsv = rows.map(r => r.line).join('\n') + '\n';
    const manifest = buildManifestJson(def, rows.length, tier1);
    const zip = zipEntries([
      { name: 'manifest.json', data: manifest },
      { name: `${def.id}.tsv`, data: tsv },
    ]);
    if (zip.length > MAX_SIZE_BYTES) throw new Error(`${def.id}: zip exceeds ${MAX_SIZE_BYTES} bytes`);
    const sha256 = crypto.createHash('sha256').update(zip).digest('hex');
    const assetName = `pack-${def.id}-v${def.version}.zip`;
    const zipPath = path.join(args.outDir, assetName);
    fs.writeFileSync(zipPath, zip);
    const prior = existingById.get(def.id);
    entries.set(def.id, {
      id: def.id,
      name: def.name,
      description: def.description,
      version: def.version,
      wordCount: rows.length,
      tier1,
      sizeBytes: zip.length,
      sha256,
      url: `${RELEASE_BASE}/pack-${def.id}-v${def.version}/${assetName}`,
      mirrors: Array.isArray(prior && prior.mirrors) ? prior.mirrors.slice(0, 3) : [],
      minAppVersion: MIN_APP_VERSION,
      license: LICENSE,
    });
    summary.push(`${def.id} v${def.version}: words=${rows.length} tier1=${tier1} bytes=${zip.length} sha256=${sha256} -> ${zipPath}`);
  }
  const packs = PACK_DEFS.map(d => entries.get(d.id)).filter(Boolean);
  if (!packs.length) throw new Error('no packs to publish');
  const updatedAt = process.env.PACKS_UPDATED_AT || new Date().toISOString().replace(/\.\d{3}Z$/, 'Z');
  const doc = { schema: PACKS_SCHEMA, updatedAt, packs };
  // 自校验（对齐 PackIndexCodec 规则）：id/name/version/size/hash/url/minAppVersion。
  const idRe = /^[a-z0-9_]{1,32}$/;
  const shaRe = /^[0-9a-f]{64}$/;
  const seen = new Set();
  for (const p of packs) {
    if (!idRe.test(p.id) || seen.has(p.id)) throw new Error(`invalid/duplicate id: ${p.id}`);
    seen.add(p.id);
    if (!p.name || p.name.length > 24) throw new Error(`${p.id}: invalid name`);
    if ((p.description || '').length > 120) throw new Error(`${p.id}: description too long`);
    if (!Number.isInteger(p.version) || p.version < 1) throw new Error(`${p.id}: invalid version`);
    if (!Number.isInteger(p.wordCount) || p.wordCount < 1 || p.wordCount > 100000) throw new Error(`${p.id}: invalid wordCount`);
    if (!Number.isInteger(p.tier1) || p.tier1 < 0 || p.tier1 > p.wordCount) throw new Error(`${p.id}: invalid tier1`);
    if (!Number.isInteger(p.sizeBytes) || p.sizeBytes < 1 || p.sizeBytes > MAX_SIZE_BYTES) throw new Error(`${p.id}: invalid sizeBytes`);
    if (!shaRe.test(p.sha256)) throw new Error(`${p.id}: invalid sha256`);
    if (!p.url.startsWith('https://github.com/tiandu1/ciyi/releases/download/')) throw new Error(`${p.id}: invalid url`);
    if (!Number.isInteger(p.minAppVersion) || p.minAppVersion < 1) throw new Error(`${p.id}: invalid minAppVersion`);
    if (!Array.isArray(p.mirrors) || p.mirrors.length > 3) throw new Error(`${p.id}: invalid mirrors`);
    if ((p.license || '').length > 120) throw new Error(`${p.id}: license too long`);
  }
  fs.mkdirSync(path.dirname(PACKS_JSON), { recursive: true });
  fs.writeFileSync(PACKS_JSON, JSON.stringify(doc, null, 2) + '\n');
  for (const line of summary) console.log(line);
  console.log(`packs.json updated: ${packs.length} packs -> ${PACKS_JSON}`);
}

main();
