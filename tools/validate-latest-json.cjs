#!/usr/bin/env node
// 发布前 latest.json 全字段断言（镜像 UpdateManifestCodec.parse）。
// 用法: node tools/validate-latest-json.cjs <path-to-latest.json>
// 背景: 91 Release 曾漏 "schema":1 致检查更新 INVALID_MANIFEST（D-A3 老板真机发现）。
// 必需字段: schema=1 / versionCode>=1 / versionName / apkUrl(白名单https) / sha256(64hex小写) /
//           sizeBytes>0 / changelog(非空string) / releasedAt(非空string) / minSdk>=1；mirrors 可选。
const fs = require('fs');
const file = process.argv[2];
if (!file) { console.error('usage: validate-latest-json.cjs <latest.json>'); process.exit(2); }
let j;
try { j = JSON.parse(fs.readFileSync(file, 'utf8')); } catch (e) { console.error('FAIL: not valid JSON: ' + e.message); process.exit(1); }
const ALLOWED_HOSTS = ['github.com', 'objects.githubusercontent.com', 'release-assets.githubusercontent.com', 'tiandu1.github.io', 'raw.githubusercontent.com'];
const fails = [];
const ok = (cond, msg) => { if (!cond) fails.push(msg); };
const isInt = (v) => Number.isInteger(v);
const allowedUrl = (u) => { try { const x = new URL(u); return x.protocol === 'https:' && ALLOWED_HOSTS.includes(x.hostname) && !x.username && !x.password && (x.port === '' || x.port === '443'); } catch { return false; } };
ok(j.schema === 1, 'schema must === 1 (got ' + JSON.stringify(j.schema) + ')');
ok(isInt(j.versionCode) && j.versionCode >= 1, 'versionCode int >=1');
ok(typeof j.versionName === 'string' && /^\d+\.\d+\.\d+$/.test(j.versionName.trim()), 'versionName semver string');
ok(typeof j.apkUrl === 'string' && allowedUrl(j.apkUrl.trim()), 'apkUrl https whitelisted host');
ok(typeof j.sha256 === 'string' && /^[0-9a-f]{64}$/.test(j.sha256.trim()), 'sha256 64-hex lowercase');
ok(isInt(j.sizeBytes) && j.sizeBytes >= 1, 'sizeBytes int >=1');
ok(typeof j.changelog === 'string' && j.changelog.length > 0, 'changelog non-empty string');
ok(typeof j.releasedAt === 'string' && j.releasedAt.trim().length > 0, 'releasedAt non-empty string');
ok(isInt(j.minSdk) && j.minSdk >= 1, 'minSdk int >=1');
if (j.mirrors !== undefined && j.mirrors !== null) {
  ok(Array.isArray(j.mirrors), 'mirrors array');
  if (Array.isArray(j.mirrors)) j.mirrors.forEach((m, i) => ok(typeof m === 'string' && allowedUrl(m.trim()), 'mirrors[' + i + '] https whitelisted'));
}
if (fails.length) { console.error('FAIL latest.json (' + fails.length + '):'); fails.forEach(f => console.error('  - ' + f)); process.exit(1); }
console.log('PASS latest.json all required fields: schema=1 vc=' + j.versionCode + ' vn=' + j.versionName + ' size=' + j.sizeBytes + ' sha=' + j.sha256.slice(0, 12) + ' minSdk=' + j.minSdk);