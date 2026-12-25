const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');

const root = path.resolve(__dirname, '..');
const appGradle = path.join(root, 'app', 'build.gradle.kts');
const changelog = path.join(root, 'CHANGELOG.md');
const wrapperJar = path.join(root, 'gradle', 'wrapper', 'gradle-wrapper.jar');
const wrapperProperties = path.join(root, 'gradle', 'wrapper', 'gradle-wrapper.properties');
const releaseApk = path.join(root, 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');
const testResults = path.join(root, 'app', 'build', 'test-results', 'testDebugUnitTest');
const lintReport = path.join(root, 'app', 'build', 'reports', 'lint-results-release.xml');
const wrapperJarSha256 = '3b8a25775a69158b5ad2b1d17a80a88dc7b40a352a73eb27d06c612a7ce68e98';
const expectedApplicationId = 'com.ciyi.app';
// 权限分阶段（老板 seq 559/720）：90=5 权限（+INTERNET，仅词库包白名单 HTTPS GET）；91=6 权限（+REQUEST_INSTALL_PACKAGES 应用内更新安装）。
const permissionStages = {
  90: {
    allowed: [
      'android.permission.INTERNET',
      'android.permission.POST_NOTIFICATIONS',
      'android.permission.RECEIVE_BOOT_COMPLETED',
      'android.permission.RECORD_AUDIO',
      'com.ciyi.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
    ].sort(),
    required: [
      'android.permission.INTERNET',
      'android.permission.POST_NOTIFICATIONS',
      'android.permission.RECEIVE_BOOT_COMPLETED',
      'android.permission.RECORD_AUDIO'
    ].sort()
  },
  91: {
    allowed: [
      'android.permission.INTERNET',
      'android.permission.POST_NOTIFICATIONS',
      'android.permission.RECEIVE_BOOT_COMPLETED',
      'android.permission.RECORD_AUDIO',
      'android.permission.REQUEST_INSTALL_PACKAGES',
      'com.ciyi.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
    ].sort(),
    required: [
      'android.permission.INTERNET',
      'android.permission.POST_NOTIFICATIONS',
      'android.permission.RECEIVE_BOOT_COMPLETED',
      'android.permission.RECORD_AUDIO',
      'android.permission.REQUEST_INSTALL_PACKAGES'
    ].sort()
  }
};

function permissionStageFor(versionCode) {
  if (versionCode >= 91) return permissionStages[91];
  if (versionCode >= 90) return permissionStages[90];
  return {
    allowed: [
      'android.permission.POST_NOTIFICATIONS',
      'android.permission.RECEIVE_BOOT_COMPLETED',
      'android.permission.RECORD_AUDIO',
      'com.ciyi.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
    ].sort(),
    required: [
      'android.permission.POST_NOTIFICATIONS',
      'android.permission.RECEIVE_BOOT_COMPLETED',
      'android.permission.RECORD_AUDIO'
    ].sort()
  };
}

function verifyPermissions(permissions, label, versionCode) {
  const stage = permissionStageFor(versionCode);
  if (!Array.isArray(permissions) || permissions.some(value => typeof value !== 'string')) fail(`${label}权限列表无效`);
  const unknown = permissions.filter(name => !stage.allowed.includes(name));
  if (unknown.length) fail(`${label}含非白名单权限：${unknown.join('、')}`);
  const missing = stage.required.filter(name => !permissions.includes(name));
  if (missing.length) fail(`${label}缺少必需权限：${missing.join('、')}`);
}

const notRunReasons = [
  '真实设备 TTS 音频输出与 1.22.3 未触达的字段显隐、排序组合（模拟器无可用 TTS 引擎）',
  '真机端到端验收',
  '本地提醒自然到点、Doze／省电策略与真机通知听感／振感的设备端验证（模拟器广播与冷启动补投已覆盖）',
  '进程被杀与断电故障注入',
  'SharedPreferences 磁盘写入失败注入',
  '设备端到端恢复故障注入',
  '空自定义夹升级与算法切换并发的设备端注入（真实 SQLite 与源码机械回归已覆盖）',
  '真实系统时间回拨、时区与夏令时变化的设备端注入',
  '真实设备 TalkBack 焦点、朗读顺序与触控目标验证（模拟器已检查语义结构）',
  'Compose 帧率、recomposition 与大词库性能基准（本轮只做稳定 remember 边界与源码机械检查）',
  '真实网络词库包下载、取消、残留扫描与网络审计（90 由 QA 设备端验证）',
  '85→90 覆盖安装保留四库与进度、老库「本地」展示（90 由 QA 设备端验证）',
  '真实系统安装器界面、未知来源授权、真实公网更新下载与 D-A3 真机覆盖安装（91 由 QA/老板真机验证）'
];

function fail(message) {
  throw new Error(message);
}

function sha256(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

function verifyDigest(actual, expected, label) {
  if (actual !== expected) fail(`${label}哈希不匹配：${actual}，应为 ${expected}`);
}

function relativeProjectPath(file) {
  return path.relative(root, file).replace(/\\/g, '/');
}

function isPathInside(base, candidate) {
  const relative = path.relative(base, candidate);
  return relative !== '' && relative !== '..' && !relative.startsWith(`..${path.sep}`) && !path.isAbsolute(relative);
}

function assertProjectPath(file, label) {
  if (!isPathInside(root, file)) fail(`${label}必须位于项目目录内：${file}`);
  let existing = file;
  while (!fs.existsSync(existing)) {
    const parent = path.dirname(existing);
    if (parent === existing) fail(`${label}没有可解析的项目内父目录：${file}`);
    existing = parent;
  }
  const realRoot = fs.realpathSync(root);
  const realExisting = fs.realpathSync(existing);
  if (realExisting !== realRoot && !isPathInside(realRoot, realExisting)) fail(`${label}通过链接越出项目目录：${file}`);
  return file;
}

function resolveProjectPath(relative) {
  if (typeof relative !== 'string' || !relative || path.isAbsolute(relative)) fail('证据路径必须是项目相对路径');
  return assertProjectPath(path.resolve(root, relative), `证据路径 ${relative}`);
}

function executable(dir, name) {
  const names = process.platform === 'win32' ? [`${name}.exe`, `${name}.bat`] : [name];
  for (const candidate of names) {
    const file = path.join(dir, candidate).replace(/\\/g, '/');
    if (fs.existsSync(file)) return file;
  }
  return null;
}

function parseProperties(file) {
  const out = {};
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const match = line.match(/^([^#!\s][^=]*?)\s*=\s*(.*)$/);
    if (match) out[match[1].trim()] = match[2].trim();
  }
  return out;
}

function readVersion() {
  const source = fs.readFileSync(appGradle, 'utf8');
  const name = source.match(/^\s*versionName\s*=\s*"([^"]+)"\s*$/m);
  const code = source.match(/^\s*versionCode\s*=\s*(\d+)\s*$/m);
  if (!name || !code) fail('无法从 app/build.gradle.kts 读取 versionName/versionCode');
  if (!/^\d+\.\d+\.\d+$/.test(name[1])) fail(`versionName 格式无效：${name[1]}`);
  const versionCode = Number(code[1]);
  if (!Number.isSafeInteger(versionCode) || versionCode < 1) fail(`versionCode 无效：${code[1]}`);
  return { versionName: name[1], versionCode };
}

function verifyWrapper() {
  if (!fs.existsSync(wrapperJar) || !fs.existsSync(wrapperProperties)) fail('Gradle Wrapper 文件缺失');
  const actualJar = sha256(wrapperJar);
  if (actualJar !== wrapperJarSha256) fail(`Gradle Wrapper JAR 哈希不匹配：${actualJar}`);
  const properties = parseProperties(wrapperProperties);
  const distribution = properties.distributionSha256Sum || '';
  if (!/^[a-f0-9]{64}$/.test(distribution)) fail('gradle-wrapper.properties 缺少有效的 distributionSha256Sum');
  return { jarSha256: actualJar, distributionSha256Sum: distribution, distributionUrl: properties.distributionUrl };
}

function findJava() {
  const candidates = [];
  if (process.env.JAVA_HOME) candidates.push(process.env.JAVA_HOME);
  if (process.platform === 'win32') {
    candidates.push(
      'A:\\Apps\\jdk-17.0.2',
      'C:\\Program Files\\Android\\Android Studio\\jbr',
      'C:\\Program Files\\Java\\jdk-17',
      path.join(process.env.LOCALAPPDATA || '', 'Programs', 'Eclipse Adoptium', 'jdk-17.0.2+8')
    );
  } else {
    candidates.push(
      '/a/Apps/jdk-17.0.2',
      '/usr/lib/jvm/java-17-openjdk-amd64',
      '/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home'
    );
  }
  for (const candidate of candidates) {
    if (!candidate) continue;
    const java = executable(path.join(candidate, 'bin'), 'java');
    if (!java) continue;
    const result = spawnSync(java, ['-version'], { encoding: 'utf8' });
    const output = `${result.stdout || ''}${result.stderr || ''}`;
    const match = output.match(/version\s+"(\d+)(?:\.\d+)*/);
    if (result.status === 0 && match && Number(match[1]) >= 17) return candidate;
  }
  fail('未找到可用的 JDK 17+，请设置 JAVA_HOME');
}

function findSdk() {
  const candidates = [process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT];
  const localProperties = path.join(root, 'local.properties');
  if (fs.existsSync(localProperties)) {
    const sdk = parseProperties(localProperties)['sdk.dir'];
    if (sdk) candidates.push(sdk.replace(/\\:/g, ':').replace(/\\\\/g, '/'));
  }
  if (process.platform === 'win32') {
    candidates.push(
      path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk'),
      'A:\\Apps\\android-sdk'
    );
  } else {
    candidates.push(path.join(process.env.HOME || '', 'Android', 'Sdk'), '/a/Apps/android-sdk');
  }
  for (const candidate of candidates) {
    if (candidate && fs.existsSync(path.join(candidate, 'platforms'))) return candidate;
  }
  fail('未找到 Android SDK，请设置 ANDROID_HOME/ANDROID_SDK_ROOT 或 local.properties');
}

function newestBuildTools(sdk) {
  const dir = path.join(sdk, 'build-tools');
  if (!fs.existsSync(dir)) fail('Android SDK 缺少 build-tools');
  const versions = fs.readdirSync(dir)
    .filter(name => /^\d+\.\d+\.\d+$/.test(name))
    .sort((a, b) => {
      const left = a.split('.').map(Number);
      const right = b.split('.').map(Number);
      for (let i = 0; i < 3; i++) if (left[i] !== right[i]) return right[i] - left[i];
      return 0;
    });
  for (const version of versions) {
    const aapt2 = executable(path.join(dir, version), 'aapt2');
    const apksignerJar = path.join(dir, version, 'lib', 'apksigner.jar');
    if (aapt2 && fs.existsSync(apksignerJar)) return { version, dir: path.join(dir, version), aapt2, apksignerJar };
  }
  fail('build-tools 中未找到同时包含 aapt2 与 apksigner.jar 的版本');
}

function run(command, args, options = {}) {
  const result = spawnSync(command, args, {
    cwd: root,
    encoding: 'utf8',
    maxBuffer: 64 * 1024 * 1024,
    ...options
  });
  if (result.error) fail(`${path.basename(command)} 无法执行：${result.error.message}`);
  return result;
}

function requireSuccess(result, label, output = '') {
  if (result.status !== 0) {
    const detail = output.trim().split(/\r?\n/).slice(-80).join('\n');
    fail(`${label}失败（exit ${result.status}）${detail ? `\n${detail}` : ''}`);
  }
}

function verifyJUnitXmlContents(xml) {
  const content = xml.replace(/<!--[\s\S]*?-->/g, '').replace(/<!\[CDATA\[[\s\S]*?\]\]>/g, '');
  const tokens = [...content.matchAll(/<testsuite\b[^>]*\/>|<testsuite\b[^>]*>|<\/testsuite\s*>/g)];
  if (tokens.length === 0) fail('测试 XML 缺少 testsuite');
  const stack = [];
  const leaves = [];
  for (const token of tokens) {
    const tag = token[0];
    if (/^<\/testsuite/.test(tag)) {
      if (stack.length === 0) fail('测试 XML testsuite 闭合不匹配');
      const suite = stack.pop();
      if (!suite.nested) leaves.push(suite.tag);
    } else if (tag.endsWith('/>')) {
      if (stack.length > 0) stack[stack.length - 1].nested = true;
      leaves.push(tag);
    } else {
      if (stack.length > 0) stack[stack.length - 1].nested = true;
      stack.push({ tag, nested: false });
    }
  }
  if (stack.length > 0) fail('测试 XML testsuite 未闭合');
  const totals = { suites: leaves.length, total: 0, failures: 0, errors: 0, skipped: 0 };
  for (const tag of leaves) {
    const attrs = Object.fromEntries([...tag.matchAll(/([\w-]+)\s*=\s*(["'])(.*?)\2/g)].map(match => [match[1], match[3]]));
    for (const key of ['tests', 'failures', 'errors', 'skipped']) {
      if (!/^\d+$/.test(attrs[key] || '')) fail(`testsuite 缺少有效 ${key} 属性`);
    }
    totals.total += Number(attrs.tests);
    totals.failures += Number(attrs.failures);
    totals.errors += Number(attrs.errors);
    totals.skipped += Number(attrs.skipped);
  }
  const testcaseCount = (content.match(/<testcase\b/g) || []).length;
  if (testcaseCount !== totals.total) fail(`测试 XML testcase 数与 suite 读数不一致：${testcaseCount} / ${totals.total}`);
  if (/<(failure|error|skipped)\b/.test(content)) fail('测试 XML 存在失败／错误／跳过节点');
  if (totals.total < 1 || totals.failures || totals.errors || totals.skipped) fail(`测试门禁未通过：${JSON.stringify(totals)}`);
  return totals;
}

function aggregateTests(startedAt, directory = testResults) {
  if (!fs.existsSync(directory)) fail(`测试结果目录缺失：${directory}`);
  const files = fs.readdirSync(directory).filter(name => name.endsWith('.xml'));
  if (files.length === 0) fail('没有 JUnit XML 测试结果');
  const totals = { suites: 0, total: 0, failures: 0, errors: 0, skipped: 0 };
  let newest = 0;
  for (const name of files) {
    const file = path.join(directory, name);
    const stat = fs.statSync(file);
    newest = Math.max(newest, stat.mtimeMs);
    if (startedAt && stat.mtimeMs < startedAt - 2000) fail(`测试结果不是本轮新产物：${name}`);
    const parsed = verifyJUnitXmlContents(fs.readFileSync(file, 'utf8'));
    for (const key of ['suites', 'total', 'failures', 'errors', 'skipped']) totals[key] += parsed[key];
  }
  if (totals.total < 1 || totals.failures || totals.errors || totals.skipped) {
    fail(`测试门禁未通过：${JSON.stringify(totals)}`);
  }
  totals.newestXmlAt = new Date(newest).toISOString();
  return totals;
}

function parseBadging(output) {
  const packageLine = output.split(/\r?\n/).find(line => line.startsWith('package: '));
  if (!packageLine) fail('aapt2 badging 缺少 package 行');
  const value = key => packageLine.match(new RegExp(`${key}='([^']*)'`))?.[1];
  const versionName = value('versionName');
  const versionCode = Number(value('versionCode'));
  const applicationId = value('name');
  const permissions = [...output.matchAll(/^uses-permission(?:-sdk-23)?: name='([^']+)'/gm)].map(match => match[1]).sort();
  const debuggable = /^application-debuggable\b/m.test(output);
  return { applicationId, versionName, versionCode, permissions, debuggable };
}

function releaseSigningConfig() {
  const localProperties = path.join(root, 'local.properties');
  const props = fs.existsSync(localProperties) ? parseProperties(localProperties) : {};
  const value = (envName, propName) => (process.env[envName] && process.env[envName].trim()) || (props[propName] && props[propName].trim()) || '';
  const storeFileRaw = value('CIYI_RELEASE_STORE_FILE', 'ciyi.release.storeFile')
    .replace(/\\:/g, ':')
    .replace(/\\\\/g, '/');
  const storePassword = value('CIYI_RELEASE_STORE_PASSWORD', 'ciyi.release.storePassword');
  const keyAlias = value('CIYI_RELEASE_KEY_ALIAS', 'ciyi.release.keyAlias');
  const missing = [];
  if (!storeFileRaw) missing.push('CIYI_RELEASE_STORE_FILE / ciyi.release.storeFile');
  if (!storePassword) missing.push('CIYI_RELEASE_STORE_PASSWORD / ciyi.release.storePassword');
  if (!keyAlias) missing.push('CIYI_RELEASE_KEY_ALIAS / ciyi.release.keyAlias');
  if (missing.length) fail(`缺少 release 签名配置（${missing.join('、')}），无法核对 release 证书`);
  const storeFile = path.isAbsolute(storeFileRaw) ? storeFileRaw : path.resolve(root, storeFileRaw);
  if (!fs.existsSync(storeFile)) fail(`未找到 release keystore：${storeFile}`);
  return { storeFile, storePassword, keyAlias };
}

function verifySigner(apk, buildTools, javaHome) {
  const java = executable(path.join(javaHome, 'bin'), 'java');
  if (!java) fail('JDK 缺少 java');
  const result = run(java, ['-jar', buildTools.apksignerJar, 'verify', '--verbose', '--print-certs', apk]);
  requireSuccess(result, 'APK 签名验证', `${result.stdout || ''}${result.stderr || ''}`);
  const output = `${result.stdout || ''}${result.stderr || ''}`;
  const digest = output.match(/Signer #1 certificate SHA-256 digest:\s*([a-fA-F0-9]+)/)?.[1]?.toLowerCase();
  if (!digest) fail('apksigner 未返回签名证书 SHA-256');
  const signing = releaseSigningConfig();
  const keytool = executable(path.join(javaHome, 'bin'), 'keytool');
  if (!keytool) fail('JDK 缺少 keytool');
  const cert = run(
    keytool,
    ['-J-Duser.language=en', '-list', '-v', '-keystore', signing.storeFile, '-storepass:env', 'CIYI_GATE_STORE_PASSWORD', '-alias', signing.keyAlias],
    { env: { ...process.env, CIYI_GATE_STORE_PASSWORD: signing.storePassword } }
  );
  requireSuccess(cert, 'release 签名证书读取', `${cert.stdout || ''}${cert.stderr || ''}`);
  const expected = `${cert.stdout || ''}${cert.stderr || ''}`.match(/SHA256:\s*([a-fA-F0-9:]+)/)?.[1]?.replace(/:/g, '').toLowerCase();
  if (!expected || expected !== digest) fail(`APK 签名证书与本机 release keystore 不一致：${digest}`);
  return { sha256: digest, matchesReleaseKeystore: true, keystore: signing.storeFile, alias: signing.keyAlias };
}

function verifyApk(apk, version, buildTools, javaHome, wrapper, startedAt = 0) {
  if (!fs.existsSync(apk)) fail(`APK 不存在：${apk}`);
  const stat = fs.statSync(apk);
  if (startedAt && stat.mtimeMs < startedAt - 2000) fail('APK 不是本轮新产物');
  const badgingResult = run(buildTools.aapt2, ['dump', 'badging', apk]);
  requireSuccess(badgingResult, 'aapt2 badging', `${badgingResult.stdout || ''}${badgingResult.stderr || ''}`);
  const badging = parseBadging(`${badgingResult.stdout || ''}${badgingResult.stderr || ''}`);
  if (badging.applicationId !== expectedApplicationId) fail(`APK 包名不匹配：${badging.applicationId}`);
  if (badging.versionName !== version.versionName || badging.versionCode !== version.versionCode) {
    fail(`APK 版本不匹配：${badging.versionName}(${badging.versionCode})，应为 ${version.versionName}(${version.versionCode})`);
  }
  verifyPermissions(badging.permissions, 'APK ', badging.versionCode);
  if (badging.debuggable) fail('APK 为 debuggable 构建，拒绝交付');
  const manifestResult = run(buildTools.aapt2, ['dump', 'xmltree', '--file', 'AndroidManifest.xml', apk]);
  requireSuccess(manifestResult, 'AndroidManifest.xml 读取', `${manifestResult.stdout || ''}${manifestResult.stderr || ''}`);
  const manifest = `${manifestResult.stdout || ''}${manifestResult.stderr || ''}`;
  const debuggableLine = manifest.split(/\r?\n/).find(line => line.includes('android:debuggable'));
  if (debuggableLine && /0xffffffff/i.test(debuggableLine)) fail('AndroidManifest.xml 声明 debuggable=true');
  const signer = verifySigner(apk, buildTools, javaHome);
  const digest = sha256(apk);
  return {
    schemaVersion: 2,
    path: apk,
    bytes: stat.size,
    sha256: digest,
    applicationId: badging.applicationId,
    versionName: badging.versionName,
    versionCode: badging.versionCode,
    buildVariant: 'release',
    applicationDebuggable: false,
    permissions: badging.permissions,
    signer,
    wrapper,
    builtAt: stat.mtime.toISOString()
  };
}

function verifyExecutedTasks(buildLog) {
  const required = [':app:testDebugUnitTest', ':app:lintRelease', ':app:assembleRelease'];
  return required.map(task => {
    const line = buildLog.split(/\r?\n/).find(value => value.startsWith(`> Task ${task}`));
    if (!line || /UP-TO-DATE|SKIPPED|FROM-CACHE/.test(line)) fail(`核心门禁任务未实际执行：${task}`);
    return line;
  });
}

function verifyDocContents(readme, usage, changelogText, version, tests, apkSha256 = '') {
  const expectedVersion = `当前交付：\`${version.versionName} (${version.versionCode})\``;
  const expectedUsage = `适用源码版本：\`${version.versionName} (versionCode ${version.versionCode})\``;
  const expectedTests = `${tests.suites} 套件 / ${tests.total} 用例`;
  const heading = `## ${version.versionName} (${version.versionCode})`;
  const readmeCurrent = readme.split(/\n## /)[0];
  const usageCurrent = usage.split(/\n## /)[0];
  if (!readmeCurrent.includes(expectedVersion)) fail(`README 当前交付区未声明 ${expectedVersion}`);
  if (!usageCurrent.includes(expectedUsage)) fail(`使用与构建说明当前交付区未声明 ${expectedUsage}`);
  if (!readmeCurrent.includes(expectedTests) || !usageCurrent.includes(expectedTests)) fail(`当前交付区测试计数与本轮不一致：${expectedTests}`);
  const headingAt = changelogText.indexOf(heading);
  if (headingAt < 0) fail(`CHANGELOG 缺少当前版本章节：${heading}`);
  if (apkSha256) {
    const section = changelogText.slice(headingAt).split(/\n## /)[0];
    if (!readmeCurrent.includes(apkSha256) || !usageCurrent.includes(apkSha256) || !section.includes(apkSha256)) {
      fail(`当前交付区缺少本轮 APK SHA-256：${apkSha256}`);
    }
  }
}

function verifyDocs(version, tests, apkSha256 = '') {
  verifyDocContents(
    fs.readFileSync(path.join(root, 'README.md'), 'utf8'),
    fs.readFileSync(path.join(root, 'docs', '使用与构建说明.md'), 'utf8'),
    fs.readFileSync(changelog, 'utf8'),
    version,
    tests,
    apkSha256
  );
}

function verifyTestTotals(totals, expected) {
  for (const key of ['suites', 'total', 'failures', 'errors', 'skipped']) {
    if (totals[key] !== expected[key]) fail(`测试读数不一致：${key}=${totals[key]}，应为 ${expected[key]}`);
  }
  if (totals.total < 1 || totals.failures || totals.errors || totals.skipped) fail(`测试门禁未通过：${JSON.stringify(totals)}`);
}

function verifyLintContents(xml) {
  if (!/<issues\b[^>]*>/.test(xml)) fail('Lint XML 缺少 issues 根节点');
  if (/<issue\b[^>]*\bseverity\s*=\s*(["'])(?:Error|Fatal)\1/i.test(xml)) fail('Lint 报告存在 Error／Fatal');
}

function verifyBuildLogContents(log) {
  verifyExecutedTasks(log);
  if (!log.includes('BUILD SUCCESSFUL')) fail('构建日志缺少 BUILD SUCCESSFUL');
  const kotlinProblem = log.split(/\r?\n/).find(line => /^[we]: /.test(line));
  if (kotlinProblem) fail(`Gradle 日志存在 Kotlin 警告/错误：${kotlinProblem}`);
}

function archiveReports(evidenceDir, logPath) {
  const reportsDir = path.join(evidenceDir, 'reports');
  const archivedTestsDir = path.join(reportsDir, 'test-results');
  const archivedLint = path.join(reportsDir, 'lint-results-release.xml');
  fs.mkdirSync(archivedTestsDir, { recursive: true });
  const files = fs.readdirSync(testResults).filter(name => name.endsWith('.xml'));
  if (files.length === 0) fail('没有可归档的 JUnit XML');
  for (const name of files) {
    const source = path.join(testResults, name);
    const destination = path.join(archivedTestsDir, name);
    fs.copyFileSync(source, destination, fs.constants.COPYFILE_EXCL);
    const stat = fs.statSync(source);
    fs.utimesSync(destination, stat.atime, stat.mtime);
  }
  fs.copyFileSync(lintReport, archivedLint, fs.constants.COPYFILE_EXCL);
  const lintStat = fs.statSync(lintReport);
  fs.utimesSync(archivedLint, lintStat.atime, lintStat.mtime);
  verifyTestTotals(aggregateTests(0, archivedTestsDir), aggregateTests(0));
  verifyLintContents(fs.readFileSync(archivedLint, 'utf8'));
  const hashes = {};
  for (const file of [logPath, ...files.map(name => path.join(archivedTestsDir, name)), archivedLint]) {
    hashes[relativeProjectPath(file)] = sha256(file);
  }
  return {
    testResultsDir: relativeProjectPath(archivedTestsDir),
    lintReport: relativeProjectPath(archivedLint),
    sha256: hashes
  };
}

function isIsoTimestamp(value) {
  return typeof value === 'string' && Number.isFinite(Date.parse(value)) && new Date(value).toISOString() === value;
}

function verifyEvidenceMetadata(metadata, version) {
  if (!metadata || typeof metadata !== 'object' || Array.isArray(metadata)) fail('sidecar 必须是 JSON 对象');
  if (metadata.schemaVersion !== 2) fail('sidecar schemaVersion 必须为 2；旧格式不受支持');
  if (!/^[a-f0-9]{64}$/.test(metadata.sha256 || '')) fail('sidecar 缺少有效 APK SHA-256');
  if (!Number.isSafeInteger(metadata.bytes) || metadata.bytes < 1) fail('sidecar APK 字节数无效');
  if (metadata.versionName !== version.versionName || metadata.versionCode !== version.versionCode) {
    fail(`sidecar 版本不匹配：${metadata.versionName}(${metadata.versionCode})，应为 ${version.versionName}(${version.versionCode})`);
  }
  if (metadata.applicationId !== expectedApplicationId || metadata.buildVariant !== 'release' || metadata.applicationDebuggable !== false) {
    fail('sidecar APK 身份不是预期的非 debuggable release');
  }
  verifyPermissions(metadata.permissions, 'sidecar ', metadata.versionCode);
  const expectedName = `ciyi-${version.versionName}-${version.versionCode}-release-${metadata.sha256}.apk`;
  if (path.basename((metadata.deliveryPath || '').replace(/\\/g, '/')) !== expectedName) fail('sidecar deliveryPath 文件名与版本/哈希不一致');
  const signer = metadata.signer;
  const signerVerified = signer && /^[a-f0-9]{64}$/.test(signer.sha256 || '') &&
    (signer.matchesReleaseKeystore === true || signer.matchesDebugKeystore === true);
  if (!signerVerified) {
    fail('sidecar 缺少已核验的发布签名身份');
  }
  const wrapper = verifyWrapper();
  if (metadata.wrapper?.jarSha256 !== wrapper.jarSha256 || metadata.wrapper?.distributionSha256Sum !== wrapper.distributionSha256Sum || metadata.wrapper?.distributionUrl !== wrapper.distributionUrl) {
    fail('sidecar Gradle Wrapper 身份与当前源码不一致');
  }
  if (!isIsoTimestamp(metadata.startedAt) || !isIsoTimestamp(metadata.builtAt) || !isIsoTimestamp(metadata.completedAt) || Date.parse(metadata.builtAt) < Date.parse(metadata.startedAt) || Date.parse(metadata.completedAt) < Date.parse(metadata.builtAt)) {
    fail('sidecar 构建时间戳无效或早于门禁开始时间');
  }
  if (!metadata.tests || metadata.lint?.errors !== 0) fail('sidecar 测试或 Lint 读数不完整');
  if (!isIsoTimestamp(metadata.tests.newestXmlAt) || Date.parse(metadata.tests.newestXmlAt) > Date.parse(metadata.completedAt) + 2000) {
    fail('sidecar JUnit 时间戳无效或晚于门禁完成时间');
  }
  if (!Array.isArray(metadata.notRun) || notRunReasons.some(reason => !metadata.notRun.includes(reason))) fail('sidecar 未显式保留 not-run 项');
  const evidence = metadata.evidence;
  if (!evidence || typeof evidence.runId !== 'string' || !evidence.runId || !evidence.sha256 || typeof evidence.sha256 !== 'object' || Array.isArray(evidence.sha256)) {
    fail('sidecar 缺少归档证据索引');
  }
  const expectedRunId = metadata.startedAt.replace(/[:.]/g, '-');
  if (evidence.runId !== expectedRunId) fail(`证据 runId 与开始时间不一致：${evidence.runId}`);
  const runDir = `output/release-gate/${evidence.runId}`;
  const expectedBuildLog = `${runDir}/build.log`;
  const expectedTestsDir = `${runDir}/reports/test-results`;
  const expectedLint = `${runDir}/reports/lint-results-release.xml`;
  const expectedVerification = `${runDir}/verification.json`;
  if (metadata.buildLog !== expectedBuildLog || evidence.buildLog !== expectedBuildLog) fail('构建日志路径未绑定到本轮 runId');
  if (metadata.tests.reportDir !== expectedTestsDir || evidence.testResultsDir !== expectedTestsDir) fail('JUnit 归档路径未绑定到本轮 runId');
  if (metadata.lint.report !== expectedLint || evidence.lintReport !== expectedLint) fail('Lint 归档路径未绑定到本轮 runId');
  if (evidence.verification && evidence.verification !== expectedVerification) fail('独立核验记录路径未绑定到本轮 runId');
  for (const key of [evidence.buildLog, evidence.testResultsDir, evidence.lintReport, ...(evidence.verification ? [evidence.verification] : [])]) resolveProjectPath(key);
  for (const key of [evidence.buildLog, evidence.lintReport, ...(evidence.verification ? [evidence.verification] : [])]) {
    if (!/^[a-f0-9]{64}$/.test(evidence.sha256[key] || '')) fail(`归档证据缺少哈希：${key}`);
  }
  const xmlKeys = Object.keys(evidence.sha256).filter(key => key.startsWith(`${evidence.testResultsDir}/`) && key.endsWith('.xml'));
  if (xmlKeys.length === 0) fail('归档证据缺少 JUnit XML 哈希');
  for (const key of xmlKeys) {
    const relative = key.slice(evidence.testResultsDir.length + 1);
    if (!relative || relative === '.' || relative === '..' || relative.includes('/') || relative.includes('\\')) fail(`JUnit 证据必须是归档目录直接子项：${key}`);
    const file = resolveProjectPath(key);
    const directory = resolveProjectPath(evidence.testResultsDir);
    if (fs.existsSync(file) && fs.existsSync(directory) && path.dirname(fs.realpathSync(file)) !== fs.realpathSync(directory)) {
      fail(`JUnit 证据通过链接越出归档目录：${key}`);
    }
  }
  for (const key of Object.keys(evidence.sha256)) {
    if (key !== evidence.buildLog && key !== evidence.lintReport && key !== evidence.verification && !(key.startsWith(`${evidence.testResultsDir}/`) && key.endsWith('.xml'))) {
      fail(`归档证据包含越界路径：${key}`);
    }
    if (!/^[a-f0-9]{64}$/.test(evidence.sha256[key])) fail(`归档证据哈希无效：${key}`);
  }
}

function scanCorpus(corpus, needle) {
  return corpus.reduce((count, text) => count + text.split(needle).length - 1, 0);
}

function negativeControlSelfTest(version, tests, docContents, metadata, corpus, apkSha256 = '') {
  const rejected = [];
  const mustReject = (name, block) => {
    let didReject = false;
    try {
      block();
    } catch {
      didReject = true;
    }
    if (!didReject) fail(`负对照未拒绝：${name}`);
    rejected.push(name);
  };
  mustReject('version-mismatch', () => verifyEvidenceMetadata({ ...metadata, versionName: '0.0.0', versionCode: 0 }, version));
  const changedSha = `${metadata.sha256[0] === 'a' ? 'b' : 'a'}${metadata.sha256.slice(1)}`;
  mustReject('apk-sha256-mismatch', () => verifyDigest(metadata.sha256, changedSha, 'APK'));
  const evidenceFile = Object.keys(metadata.evidence.sha256)[0];
  mustReject('evidence-sha256-mismatch', () => verifyDigest('0'.repeat(64), metadata.evidence.sha256[evidenceFile], '归档证据'));
  mustReject('run-id-time-mismatch', () => verifyEvidenceMetadata({
    ...metadata,
    evidence: { ...metadata.evidence, runId: `${metadata.evidence.runId}-tampered` }
  }, version));
  mustReject('evidence-path-mismatch', () => verifyEvidenceMetadata({
    ...metadata,
    evidence: { ...metadata.evidence, buildLog: `${metadata.evidence.runId}/tampered.log` }
  }, version));
  const junitKey = Object.keys(metadata.evidence.sha256).find(key => key.startsWith(`${metadata.evidence.testResultsDir}/`) && key.endsWith('.xml'));
  mustReject('junit-path-traversal', () => verifyEvidenceMetadata({
    ...metadata,
    evidence: {
      ...metadata.evidence,
      sha256: { ...metadata.evidence.sha256, [`${metadata.evidence.testResultsDir}/../${path.basename(junitKey)}`]: metadata.evidence.sha256[junitKey] }
    }
  }, version));
  mustReject('junit-failure', () => verifyTestTotals({ ...tests, failures: 1 }, tests));
  mustReject('junit-second-suite-failure', () => verifyJUnitXmlContents('<testsuite tests="1" failures="0" errors="0" skipped="0"><testcase name="ok"/></testsuite><testsuite tests="1" failures="1" errors="0" skipped="0"><testcase name="bad"><failure/></testcase></testsuite>'));
  mustReject('lint-error', () => verifyLintContents('<issues><issue severity="Error" /></issues>'));
  mustReject('lint-single-quote-error', () => verifyLintContents("<issues><issue id='x' severity = 'Error' /></issues>"));
  mustReject('lint-fatal', () => verifyLintContents("<issues><issue severity='Fatal' /></issues>"));
  const expectedVersion = `当前交付：\`${version.versionName} (${version.versionCode})\``;
  mustReject('document-version-anchor-missing', () => verifyDocContents(
    docContents.readme.split(expectedVersion).join('__MISSING_VERSION__'),
    docContents.usage,
    docContents.changelog,
    version,
    tests,
    apkSha256
  ));
  if (apkSha256) {
    mustReject('document-apk-hash-missing', () => verifyDocContents(
      docContents.readme.split(apkSha256).join('__MISSING_APK_HASH__'),
      docContents.usage,
      docContents.changelog,
      version,
      tests,
      apkSha256
    ));
  }
  mustReject('not-run-omitted', () => verifyEvidenceMetadata({ ...metadata, notRun: [] }, version));
  const stage = permissionStageFor(version.versionCode);
  mustReject('apk-non-whitelisted-permission', () => verifyPermissions([...stage.required, 'android.permission.CAMERA'], 'APK ', version.versionCode));
  mustReject('apk-missing-required-internet', () => verifyPermissions(stage.required.filter(name => name !== 'android.permission.INTERNET'), 'APK ', version.versionCode));
  const forbiddenPermission = stage.allowed.includes('android.permission.REQUEST_INSTALL_PACKAGES')
    ? 'android.permission.CAMERA'
    : 'android.permission.REQUEST_INSTALL_PACKAGES';
  mustReject('sidecar-unknown-permission', () => verifyEvidenceMetadata({
    ...metadata,
    permissions: [...metadata.permissions, forbiddenPermission]
  }, version));
  mustReject('sidecar-missing-required-permission', () => verifyEvidenceMetadata({
    ...metadata,
    permissions: metadata.permissions.filter(name => name !== 'android.permission.INTERNET')
  }, version));
  if (version.versionCode >= 91) {
    mustReject('sidecar-missing-request-install-packages', () => verifyEvidenceMetadata({
      ...metadata,
      permissions: metadata.permissions.filter(name => name !== 'android.permission.REQUEST_INSTALL_PACKAGES')
    }, version));
  }
  const marker = `CIYI_NEVER_1_22_4_${crypto.randomBytes(24).toString('hex')}`;
  if (scanCorpus(corpus, marker) !== 0) fail('随机从没存在过的对照串意外命中');
  if (scanCorpus(corpus, expectedApplicationId) < 1) fail('已知存在串未命中，扫描器负对照无效');
  rejected.push('random-absent-and-known-present-scanner');
  return rejected;
}

function verifyEvidenceFileTimes(metadata, files) {
  const startedAt = Date.parse(metadata.startedAt);
  const completedAt = Date.parse(metadata.completedAt);
  for (const file of files) {
    const mtime = fs.statSync(file).mtimeMs;
    if (mtime < startedAt - 2000 || mtime > completedAt + 2000) {
      fail(`归档证据时间戳不在本轮构建区间：${relativeProjectPath(file)}`);
    }
  }
}

function verifyEvidence(sidecarArgument) {
  const sidecar = assertProjectPath(path.resolve(root, sidecarArgument), 'sidecar');
  if (!fs.existsSync(sidecar)) fail(`sidecar 不存在：${sidecar}`);
  let metadata;
  try {
    metadata = JSON.parse(fs.readFileSync(sidecar, 'utf8'));
  } catch (error) {
    fail(`sidecar JSON 无效：${error.message}`);
  }
  const version = readVersion();
  verifyEvidenceMetadata(metadata, version);
  const apk = assertProjectPath(path.join(root, 'dist', `ciyi-${version.versionName}-${version.versionCode}-release-${metadata.sha256}.apk`), '交付 APK');
  if (!fs.existsSync(apk)) fail(`交付 APK 不存在：${apk}`);
  verifyDigest(sha256(apk), metadata.sha256, '交付 APK');
  const apkStat = fs.statSync(apk);
  if (apkStat.size !== metadata.bytes) fail('交付 APK 字节数与 sidecar 不一致');
  if (apkStat.mtime.toISOString() !== metadata.builtAt) fail('交付 APK 修改时间与 sidecar 不一致');
  const evidence = metadata.evidence;
  const evidenceFiles = [];
  for (const [relative, expected] of Object.entries(evidence.sha256)) {
    const file = resolveProjectPath(relative);
    if (!fs.existsSync(file)) fail(`归档证据不存在：${relative}`);
    verifyDigest(sha256(file), expected, `归档证据 ${relative}`);
    evidenceFiles.push(file);
  }
  verifyEvidenceFileTimes(metadata, evidenceFiles);
  const buildLog = fs.readFileSync(resolveProjectPath(evidence.buildLog), 'utf8');
  verifyBuildLogContents(buildLog);
  const tests = aggregateTests(0, resolveProjectPath(evidence.testResultsDir));
  verifyTestTotals(tests, metadata.tests);
  // Windows 复制归档时的文件时间量化可能相差 1 毫秒。
  if (Math.abs(Date.parse(tests.newestXmlAt) - Date.parse(metadata.tests.newestXmlAt)) > 1) fail('JUnit 最新修改时间与 sidecar 不一致');
  const lintXml = fs.readFileSync(resolveProjectPath(evidence.lintReport), 'utf8');
  verifyLintContents(lintXml);
  const docContents = {
    readme: fs.readFileSync(path.join(root, 'README.md'), 'utf8'),
    usage: fs.readFileSync(path.join(root, 'docs', '使用与构建说明.md'), 'utf8'),
    changelog: fs.readFileSync(changelog, 'utf8')
  };
  verifyDocContents(docContents.readme, docContents.usage, docContents.changelog, version, tests, metadata.sha256);
  const testFiles = fs.readdirSync(resolveProjectPath(evidence.testResultsDir)).filter(name => name.endsWith('.xml'));
  for (const name of testFiles) {
    const key = `${evidence.testResultsDir}/${name}`;
    if (!/^[a-f0-9]{64}$/.test(evidence.sha256[key] || '')) fail(`JUnit XML 缺少归档哈希：${name}`);
  }
  const corpus = [
    fs.readFileSync(__filename, 'utf8'),
    fs.readFileSync(appGradle, 'utf8'),
    fs.readFileSync(sidecar, 'utf8'),
    docContents.readme,
    docContents.usage,
    docContents.changelog,
    buildLog,
    lintXml,
    ...(evidence.verification ? [fs.readFileSync(resolveProjectPath(evidence.verification), 'utf8')] : []),
    ...testFiles.map(name => fs.readFileSync(path.join(resolveProjectPath(evidence.testResultsDir), name), 'utf8'))
  ];
  const negativeControls = negativeControlSelfTest(version, tests, docContents, metadata, corpus, metadata.sha256);
  console.log(JSON.stringify({
    status: 'pass',
    checks: [
      { name: 'source-version', status: 'pass', detail: `${version.versionName}(${version.versionCode})` },
      { name: 'apk-identity', status: 'pass', detail: `${metadata.bytes} bytes / ${metadata.sha256}` },
      { name: 'archived-evidence-hashes', status: 'pass', detail: `${Object.keys(evidence.sha256).length} files` },
      { name: 'build-log', status: 'pass', detail: 'test/lint/assemble executed; BUILD SUCCESSFUL; no Kotlin warnings' },
      { name: 'junit', status: 'pass', detail: `${tests.suites} suites / ${tests.total} tests / 0 failures / 0 errors / 0 skipped` },
      { name: 'lint', status: 'pass', detail: '0 Error' },
      { name: 'documents', status: 'pass', detail: 'README / CHANGELOG / usage version and APK hash anchors' },
      { name: 'negative-controls', status: 'pass', detail: negativeControls }
    ],
    notRun: metadata.notRun.map(reason => ({ status: 'not-run', reason }))
  }, null, 2));
}

function writeArtifact(metadata) {
  const dist = path.join(root, 'dist');
  assertProjectPath(dist, '交付目录');
  fs.mkdirSync(dist, { recursive: true });
  assertProjectPath(dist, '交付目录');
  const name = `ciyi-${metadata.versionName}-${metadata.versionCode}-release-${metadata.sha256}.apk`;
  const destination = assertProjectPath(path.join(dist, name), '交付 APK');
  if (fs.existsSync(destination)) {
    if (sha256(destination) !== metadata.sha256) fail(`同名交付件已存在但哈希不同：${destination}`);
    if (fs.statSync(destination).size !== metadata.bytes) fail(`同名交付件字节数不一致：${destination}`);
    if (fs.statSync(destination).mtime.toISOString() !== metadata.builtAt) fail(`同名交付件时间戳不一致：${destination}`);
  } else {
    const sourceStat = fs.statSync(metadata.path);
    fs.copyFileSync(metadata.path, destination, fs.constants.COPYFILE_EXCL);
    fs.utimesSync(destination, sourceStat.atimeMs / 1000, sourceStat.mtimeMs / 1000);
  }
  metadata.deliveryPath = destination;
  const metadataPath = `${destination}.json`;
  const payload = JSON.stringify(metadata, null, 2) + '\n';
  if (fs.existsSync(metadataPath)) {
    if (fs.readFileSync(metadataPath, 'utf8') !== payload) fail(`同名交付元数据已存在但内容不同：${metadataPath}`);
  } else {
    fs.writeFileSync(metadataPath, payload, { flag: 'wx' });
  }
  return { destination, metadataPath };
}

function main() {
  const args = process.argv.slice(2);
  const verifyEvidenceOnly = args[0] === '--verify-evidence';
  const sidecarArgument = verifyEvidenceOnly ? args[1] : null;
  if (verifyEvidenceOnly && (args.length !== 2 || !sidecarArgument)) fail('用法：node tools/release-gate.cjs --verify-evidence <sidecar 路径>');
  if (verifyEvidenceOnly) {
    verifyEvidence(sidecarArgument);
    return;
  }
  const verifyOnly = args[0] === '--verify-apk';
  const apkArgument = verifyOnly ? args[1] : null;
  if (verifyOnly && (args.length !== 2 || !apkArgument)) fail('用法：node tools/release-gate.cjs --verify-apk <APK 路径>');
  const allowedGradleArgs = new Set(['--offline', '--stacktrace', '--warning-mode=all']);
  const gradleArgs = verifyOnly ? [] : args.filter(arg => allowedGradleArgs.has(arg));
  if (!verifyOnly && gradleArgs.length !== args.length) {
    fail(`不支持的发布门禁参数：${args.filter(arg => !allowedGradleArgs.has(arg)).join(' ')}`);
  }
  const version = readVersion();
  const wrapper = verifyWrapper();
  const javaHome = findJava();
  const sdk = findSdk();
  const buildTools = newestBuildTools(sdk);
  const javaBin = path.join(javaHome, 'bin');
  const java = executable(javaBin, 'java');
  if (!java) fail('JDK 缺少 java');
  const env = {
    ...process.env,
    JAVA_HOME: javaHome,
    ANDROID_HOME: sdk,
    ANDROID_SDK_ROOT: sdk,
    GRADLE_USER_HOME: process.env.GRADLE_USER_HOME || path.join(root, '.gradle-home'),
    PATH: `${javaBin}${path.delimiter}${process.env.PATH || ''}`
  };
  if (verifyOnly) {
    const apk = path.resolve(root, apkArgument);
    const metadata = verifyApk(apk, version, buildTools, javaHome, wrapper);
    console.log(JSON.stringify(metadata, null, 2));
    return;
  }
  const startedAt = Date.now();
  const runId = new Date(startedAt).toISOString().replace(/[:.]/g, '-');
  const evidenceDir = path.join(root, 'output', 'release-gate', runId);
  assertProjectPath(evidenceDir, '证据目录');
  fs.mkdirSync(evidenceDir, { recursive: true });
  assertProjectPath(evidenceDir, '证据目录');
  const logPath = assertProjectPath(path.join(evidenceDir, 'build.log'), '构建日志');
  const logFd = fs.openSync(logPath, 'w');
  const wrapperArgs = ['-classpath', wrapperJar, 'org.gradle.wrapper.GradleWrapperMain'];
  try {
    const versionResult = run(java, [...wrapperArgs, '--version'], { env, stdio: ['ignore', logFd, logFd] });
    requireSuccess(versionResult, 'Gradle Wrapper 启动');
    console.log(`[1/4] 执行测试、Lint 与 release 构建：${version.versionName} (${version.versionCode})`);
    const buildResult = run(java, [
      ...wrapperArgs,
      ':app:testDebugUnitTest',
      ':app:lintRelease',
      ':app:assembleRelease',
      '--rerun-tasks',
      '--console=plain',
      '--no-daemon',
      ...gradleArgs
    ], { env, stdio: ['ignore', logFd, logFd] });
    requireSuccess(buildResult, 'Gradle 发布门禁');
  } finally {
    fs.closeSync(logFd);
  }
  const buildLog = fs.readFileSync(logPath, 'utf8');
  verifyBuildLogContents(buildLog);
  const executedTasks = verifyExecutedTasks(buildLog);
  const tests = aggregateTests(startedAt);
  if (!fs.existsSync(lintReport) || fs.statSync(lintReport).mtimeMs < startedAt - 2000) fail('Lint XML 不是本轮新产物');
  const lintXml = fs.readFileSync(lintReport, 'utf8');
  verifyLintContents(lintXml);
  verifyDocs(version, tests);
  console.log('[2/4] 核验 release APK 版本、权限、debuggable 与签名');
  assertProjectPath(releaseApk, 'release APK');
  const metadata = verifyApk(releaseApk, version, buildTools, javaHome, wrapper, startedAt);
  const archived = archiveReports(evidenceDir, logPath);
  metadata.tests = { ...tests, reportDir: archived.testResultsDir };
  metadata.lint = { report: archived.lintReport, errors: 0 };
  metadata.buildLog = relativeProjectPath(logPath);
  metadata.evidence = { runId, buildLog: relativeProjectPath(logPath), ...archived };
  metadata.notRun = [...notRunReasons];
  metadata.startedAt = new Date(startedAt).toISOString();
  metadata.completedAt = new Date().toISOString();
  metadata.gradleArgs = gradleArgs;
  metadata.executedTasks = executedTasks;
  metadata.deliveryPath = path.join(root, 'dist', `ciyi-${version.versionName}-${version.versionCode}-release-${metadata.sha256}.apk`);
  verifyEvidenceMetadata(metadata, version);
  const docContents = {
    readme: fs.readFileSync(path.join(root, 'README.md'), 'utf8'),
    usage: fs.readFileSync(path.join(root, 'docs', '使用与构建说明.md'), 'utf8'),
    changelog: fs.readFileSync(changelog, 'utf8')
  };
  const testFiles = fs.readdirSync(resolveProjectPath(archived.testResultsDir)).filter(name => name.endsWith('.xml'));
  const corpus = [
    fs.readFileSync(__filename, 'utf8'),
    fs.readFileSync(appGradle, 'utf8'),
    JSON.stringify(metadata),
    docContents.readme,
    docContents.usage,
    docContents.changelog,
    buildLog,
    lintXml,
    ...testFiles.map(name => fs.readFileSync(path.join(resolveProjectPath(archived.testResultsDir), name), 'utf8'))
  ];
  const negativeControls = negativeControlSelfTest(version, tests, docContents, metadata, corpus);
  console.log(`[3/4] 证据校验器 ${negativeControls.length} 项负对照通过，生成不可覆盖的版本 + 完整 SHA-256 交付件`);
  const artifact = writeArtifact(metadata);
  console.log('[4/4] 发布门禁通过');
  console.log(JSON.stringify({
    apk: artifact.destination,
    metadata: artifact.metadataPath,
    version: `${metadata.versionName}(${metadata.versionCode})`,
    sha256: metadata.sha256,
    bytes: metadata.bytes,
    debuggable: metadata.applicationDebuggable,
    internet: metadata.permissions.includes('android.permission.INTERNET'),
    tests,
    log: logPath
  }, null, 2));
  console.log('[交付前] 将本轮 APK 哈希回填 README、CHANGELOG 与使用说明后，运行：');
  console.log(`node tools/release-gate.cjs --verify-evidence ${relativeProjectPath(artifact.metadataPath)}`);
}

try {
  main();
} catch (error) {
  console.error(`[发布门禁失败] ${error.message}`);
  if (process.env.DEBUG) console.error(error.stack);
  process.exitCode = 1;
}
