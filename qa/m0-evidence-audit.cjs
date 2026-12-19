// QA 只读审计脚本：独立核对 1.28.1(78) 重跑门禁产物 df5d3694 的证据真实性。
// 只读 dist/、output/release-gate/ 与 sidecar；不写任何仓库文件（仅 stdout / 供重定向）。
// 用法：node qa/m0-evidence-audit.cjs [sidecar路径]
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');

const root = path.resolve(__dirname, '..');
const sidecarRelArg = process.argv[2]
  || 'dist/ciyi-1.28.1-78-release-df5d3694b48563f7e3f9b2c7ebc2e58b4c4e52d26bbc1a649f66b6bf4abf93b9.apk.json';
const sidecarPath = path.resolve(root, sidecarRelArg);
const AAPT2 = 'A:/Apps/android-sdk/build-tools/36.0.0/aapt2.exe';
const APKSIGNER_JAR = 'A:/Apps/android-sdk/build-tools/36.0.0/lib/apksigner.jar';
const JAVA = 'A:/Apps/jdk-17.0.2/bin/java.exe';

const checks = [];
function record(id, name, pass, detail) {
  checks.push({ id, name, status: pass ? 'pass' : 'fail', detail });
}
const sha256 = file => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
const iso = ms => new Date(ms).toISOString();

const meta = JSON.parse(fs.readFileSync(sidecarPath, 'utf8'));
const startedAt = Date.parse(meta.startedAt);
const completedAt = Date.parse(meta.completedAt);
const runDir = path.join(root, 'output', 'release-gate', meta.evidence.runId);

// ---- 1. sidecar 元数据 ----
record('M1', 'sidecar 基本字段', meta.schemaVersion === 2 && /^[a-f0-9]{64}$/.test(meta.sha256 || '')
  && Number.isSafeInteger(meta.bytes) && meta.applicationId === 'com.ciyi.app'
  && meta.versionName === '1.28.1' && meta.versionCode === 78
  && meta.buildVariant === 'release' && meta.applicationDebuggable === false,
  `schema=${meta.schemaVersion} id=${meta.applicationId} v=${meta.versionName}(${meta.versionCode}) variant=${meta.buildVariant} debuggable=${meta.applicationDebuggable} bytes=${meta.bytes}`);

record('M2', 'runId 与 startedAt 绑定', meta.evidence.runId === meta.startedAt.replace(/[:.]/g, '-'),
  `runId=${meta.evidence.runId} startedAt=${meta.startedAt}`);
record('M3', '时间戳顺序 startedAt≤builtAt≤completedAt',
  startedAt <= Date.parse(meta.builtAt) && Date.parse(meta.builtAt) <= completedAt,
  `startedAt=${meta.startedAt} builtAt=${meta.builtAt} completedAt=${meta.completedAt}`);

// ---- 2. dist APK 身份 ----
const apkPath = path.join(root, 'dist', `ciyi-${meta.versionName}-${meta.versionCode}-release-${meta.sha256}.apk`);
const apkExists = fs.existsSync(apkPath);
const apkSha = apkExists ? sha256(apkPath) : null;
const apkStat = apkExists ? fs.statSync(apkPath) : null;
record('A1', 'dist APK 存在且文件名=版本+哈希', apkExists && path.basename(apkPath) === `ciyi-1.28.1-78-release-${meta.sha256}.apk`, apkPath);
record('A2', 'dist APK 实际 SHA-256 == sidecar.sha256', apkSha === meta.sha256, `actual=${apkSha}`);
record('A3', 'dist APK 实际字节数 == sidecar.bytes', apkStat && apkStat.size === meta.bytes, `actual=${apkStat && apkStat.size} sidecar=${meta.bytes}`);
record('A4', 'dist APK mtime == sidecar.builtAt', apkStat && apkStat.mtime.toISOString() === meta.builtAt, `mtime=${apkStat && apkStat.mtime.toISOString()} builtAt=${meta.builtAt}`);
record('A5', 'deliveryPath 指向同一 dist 文件', path.basename(meta.deliveryPath.replace(/\\/g, '/')) === path.basename(apkPath), meta.deliveryPath);

// ---- 3. aapt2 badging / manifest ----
const badging = spawnSync(AAPT2, ['dump', 'badging', apkPath], { encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
const bo = `${badging.stdout || ''}${badging.stderr || ''}`;
const pkgLine = bo.split(/\r?\n/).find(l => l.startsWith('package: ')) || '';
const vName = pkgLine.match(/versionName='([^']*)'/)?.[1];
const vCode = Number(pkgLine.match(/versionCode='([^']*)'/)?.[1]);
const perms = [...bo.matchAll(/^uses-permission(?:-sdk-23)?: name='([^']+)'/gm)].map(m => m[1]).sort();
const appDebuggable = /^application-debuggable\b/m.test(bo);
record('P1', 'aapt2 badging: 包名/版本', pkgLine.includes("name='com.ciyi.app'") && vName === '1.28.1' && vCode === 78, `name=com.ciyi.app versionName=${vName} versionCode=${vCode}`);
record('P2', 'aapt2 badging: 无 INTERNET 权限', !perms.includes('android.permission.INTERNET'), `permissions=[${perms.join(', ')}]`);
record('P3', 'aapt2 badging: 非 debuggable（badging 无 application-debuggable 行）', appDebuggable === false, `application-debuggable=${appDebuggable}`);
const xmltree = spawnSync(AAPT2, ['dump', 'xmltree', '--file', 'AndroidManifest.xml', apkPath], { encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
const mt = `${xmltree.stdout || ''}${xmltree.stderr || ''}`;
const dbgLine = mt.split(/\r?\n/).find(l => l.includes('android:debuggable'));
record('P4', 'AndroidManifest.xml 未声明 debuggable=true', !(dbgLine && /0xffffffff/i.test(dbgLine)), dbgLine ? dbgLine.trim() : 'no android:debuggable attribute');

// ---- 4. 签名 ----
const sig = spawnSync(JAVA, ['-jar', APKSIGNER_JAR, 'verify', '--verbose', '--print-certs', apkPath], { encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
const so = `${sig.stdout || ''}${sig.stderr || ''}`;
const certSha = so.match(/Signer #1 certificate SHA-256 digest:\s*([a-fA-F0-9]+)/)?.[1]?.toLowerCase() || null;
const verified = /Verifies\s*\n?\s*Verified using v\d+ scheme.*true/.test(so) || /Verifies/.test(so);
record('S1', 'apksigner 校验通过且证书 == sidecar.signer.sha256', sig.status === 0 && certSha === meta.signer.sha256, `exit=${sig.status} cert=${certSha} sidecar=${meta.signer.sha256} matchesDebugKeystore=${meta.signer.matchesDebugKeystore}`);

// ---- 5. build.log ----
const buildLogPath = path.join(root, meta.evidence.buildLog);
const buildLog = fs.existsSync(buildLogPath) ? fs.readFileSync(buildLogPath, 'utf8') : '';
const logLines = buildLog.split(/\r?\n/);
const taskLine = t => logLines.find(l => l.startsWith(`> Task ${t}`)) || null;
const requiredTasks = [':app:testDebugUnitTest', ':app:lintRelease', ':app:assembleRelease'];
const taskStatus = requiredTasks.map(t => ({ task: t, line: taskLine(t), executed: !!taskLine(t) && !/UP-TO-DATE|SKIPPED|FROM-CACHE/.test(taskLine(t)) }));
record('B1', '3 个核心门禁任务均 executed（非 UP-TO-DATE/SKIPPED/FROM-CACHE）', taskStatus.every(t => t.executed), taskStatus.map(t => `${t.task} → ${t.line}`).join(' | '));
record('B2', 'build.log 含 BUILD SUCCESSFUL 且无 Kotlin w:/e: 行', buildLog.includes('BUILD SUCCESSFUL') && !logLines.some(l => /^[we]: /.test(l)),
  (logLines.find(l => l.includes('BUILD SUCCESSFUL')) || 'no BUILD SUCCESSFUL').trim() + ' | actionable=' + (logLines.find(l => /actionable tasks/.test(l)) || '').trim());
record('B3', 'sidecar.executedTasks 与 build.log 一致', Array.isArray(meta.executedTasks) && meta.executedTasks.join('|') === taskStatus.map(t => t.line || 'MISSING').join('|'), JSON.stringify(meta.executedTasks));

// ---- 6. 归档 JUnit XML ----
const testsDir = path.join(root, meta.evidence.testResultsDir);
const xmlFiles = fs.existsSync(testsDir) ? fs.readdirSync(testsDir).filter(n => n.endsWith('.xml')) : [];
let suites = 0, total = 0, failures = 0, errors = 0, skipped = 0, testcaseCount = 0, badNodes = 0;
let minMtime = Infinity, maxMtime = -Infinity, outOfWindow = [];
for (const name of xmlFiles) {
  const file = path.join(testsDir, name);
  const st = fs.statSync(file);
  minMtime = Math.min(minMtime, st.mtimeMs);
  maxMtime = Math.max(maxMtime, st.mtimeMs);
  if (st.mtimeMs < startedAt - 2000 || st.mtimeMs > completedAt + 2000) outOfWindow.push(name);
  const xml = fs.readFileSync(file, 'utf8').replace(/<!--[\s\S]*?-->/g, '').replace(/<!\[CDATA\[[\s\S]*?\]\]>/g, '');
  const tag = xml.match(/<testsuite\b[^>]*>/);
  if (!tag) continue;
  const attrs = Object.fromEntries([...tag[0].matchAll(/([\w-]+)\s*=\s*(["'])(.*?)\2/g)].map(m => [m[1], m[3]]));
  suites += 1;
  total += Number(attrs.tests || 0);
  failures += Number(attrs.failures || 0);
  errors += Number(attrs.errors || 0);
  skipped += Number(attrs.skipped || 0);
  testcaseCount += (xml.match(/<testcase\b/g) || []).length;
  badNodes += (xml.match(/<(failure|error|skipped)\b/g) || []).length;
}
record('J1', '归档测试 XML 数量=93', xmlFiles.length === 93, `xmlFiles=${xmlFiles.length} dir=${meta.evidence.testResultsDir}`);
record('J2', '归档 XML 全部为本轮新产物（mtime ∈ [startedAt, completedAt]，±2s）', outOfWindow.length === 0,
  `min=${iso(minMtime)} max=${iso(maxMtime)} outOfWindow=${outOfWindow.length}`);
record('J3', '聚合读数 93 套件/1006 用例，0 失败/0 错误/0 跳过', suites === 93 && total === 1006 && failures === 0 && errors === 0 && skipped === 0,
  `suites=${suites} total=${total} failures=${failures} errors=${errors} skipped=${skipped}`);
record('J4', 'testcase 节点数 == 用例总数，且无 failure/error/skipped 节点', testcaseCount === total && badNodes === 0, `testcaseCount=${testcaseCount} badNodes=${badNodes}`);
record('J5', 'sidecar.tests 与归档聚合一致', meta.tests.suites === suites && meta.tests.total === total && meta.tests.failures === failures && meta.tests.errors === errors && meta.tests.skipped === skipped,
  JSON.stringify({ sidecar: { suites: meta.tests.suites, total: meta.tests.total, failures: meta.tests.failures, errors: meta.tests.errors, skipped: meta.tests.skipped } }));
record('J6', 'newestXmlAt 与 sidecar 一致（±1ms）且 ≤ completedAt+2s', Math.abs(maxMtime - Date.parse(meta.tests.newestXmlAt)) <= 1 && Date.parse(meta.tests.newestXmlAt) <= completedAt + 2000,
  `auditMax=${iso(maxMtime)} sidecar=${meta.tests.newestXmlAt}`);

// ---- 7. 证据哈希清单 ----
const hashEntries = Object.entries(meta.evidence.sha256);
let hashOk = 0; const hashBad = [];
const outsideRunDir = [];
for (const [rel, expected] of hashEntries) {
  const file = path.resolve(root, rel);
  if (!file.startsWith(runDir + path.sep)) outsideRunDir.push(rel);
  if (fs.existsSync(file) && sha256(file) === expected) hashOk += 1; else hashBad.push(rel);
}
record('E1', '证据哈希清单逐条复核一致', hashBad.length === 0 && hashOk === hashEntries.length,
  `entries=${hashEntries.length} ok=${hashOk} bad=${hashBad.length}${hashBad.length ? ' badFiles=' + hashBad.slice(0, 3).join(',') : ''}`);
record('E2', '证据清单条数=95（build.log + lint XML + 93 测试 XML）且全部位于本轮 runDir 内',
  hashEntries.length === 95 && outsideRunDir.length === 0,
  `entries=${hashEntries.length} outsideRunDir=${outsideRunDir.length} buildLog=${!!meta.evidence.sha256[meta.evidence.buildLog]} lint=${!!meta.evidence.sha256[meta.evidence.lintReport]} xml=${hashEntries.filter(([k]) => k.startsWith(meta.evidence.testResultsDir + '/') && k.endsWith('.xml')).length}`);

// ---- 8. Lint ----
const lintPath = path.join(root, meta.evidence.lintReport);
const lintXml = fs.existsSync(lintPath) ? fs.readFileSync(lintPath, 'utf8') : '';
const severityCounts = {};
for (const m of lintXml.matchAll(/<issue\b[^>]*\bseverity\s*=\s*["']([^"']+)["']/g)) severityCounts[m[1]] = (severityCounts[m[1]] || 0) + 1;
record('L1', 'Lint 归档存在且无 Error/Fatal', fs.existsSync(lintPath) && /<issues\b/.test(lintXml) && !(severityCounts.Error || severityCounts.Fatal),
  `severities=${JSON.stringify(severityCounts)} sidecar.lint.errors=${meta.lint.errors}`);

// ---- 9. notRun ----
const gateSrc = fs.readFileSync(path.join(root, 'tools', 'release-gate.cjs'), 'utf8');
const nrBlock = gateSrc.match(/const notRunReasons = \[([\s\S]*?)\];/)?.[1] || '';
const expectedNotRun = [...nrBlock.matchAll(/'([^']+)'/g)].map(m => m[1]);
const notRunSame = expectedNotRun.length === 10 && meta.notRun.length === 10 && expectedNotRun.every(r => meta.notRun.includes(r));
record('N1', 'sidecar.notRun 保留 10 条且与 release-gate.cjs notRunReasons 完全一致', notRunSame,
  `sidecar=${meta.notRun.length} gate=${expectedNotRun.length} exactMatch=${notRunSame}`);

// ---- 10. wrapper 身份 ----
const wrapperJar = path.join(root, 'gradle', 'wrapper', 'gradle-wrapper.jar');
const wrapperProps = fs.readFileSync(path.join(root, 'gradle', 'wrapper', 'gradle-wrapper.properties'), 'utf8');
const distSha = wrapperProps.match(/^distributionSha256Sum=(.*)$/m)?.[1]?.trim();
const distUrl = wrapperProps.match(/^distributionUrl=(.*)$/m)?.[1]?.trim();
const wrapperOk = sha256(wrapperJar) === meta.wrapper.jarSha256 && distSha === meta.wrapper.distributionSha256Sum && distUrl === meta.wrapper.distributionUrl;
record('W1', 'sidecar.wrapper 与当前 gradle wrapper 文件一致', wrapperOk, `jar=${sha256(wrapperJar).slice(0, 12)}… distSum=${(distSha || '').slice(0, 12)}…`);

// ---- 11. 文档回填（审计时点快照） ----
const readme = fs.readFileSync(path.join(root, 'README.md'), 'utf8').split(/\n## /)[0];
const usage = fs.readFileSync(path.join(root, 'docs', '使用与构建说明.md'), 'utf8').split(/\n## /)[0];
const changelog = fs.readFileSync(path.join(root, 'CHANGELOG.md'), 'utf8');
const chAt = changelog.indexOf('## 1.28.1 (78)');
const chSection = chAt >= 0 ? changelog.slice(chAt).split(/\n## /)[0] : '';
record('D1', '审计时点 README/使用说明/CHANGELOG 1.28.1(78) 区已含 df5d3694 哈希',
  readme.includes(meta.sha256) && usage.includes(meta.sha256) && chSection.includes(meta.sha256),
  `README=${readme.includes(meta.sha256)} usage=${usage.includes(meta.sha256)} CHANGELOG(1.28.1区)=${chSection.includes(meta.sha256)}`);

const failed = checks.filter(c => c.status !== 'pass');
const out = {
  auditAt: new Date().toISOString(),
  sidecar: sidecarRelArg,
  gitHead: spawnSync('git', ['-C', root, 'rev-parse', '--short', 'HEAD'], { encoding: 'utf8' }).stdout.trim(),
  summary: { total: checks.length, pass: checks.length - failed.length, fail: failed.length },
  checks
};
console.log(JSON.stringify(out, null, 2));
process.exitCode = failed.length === 0 ? 0 : 1;
