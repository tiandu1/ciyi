const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');

const root = path.resolve(__dirname, '..');
const appGradle = path.join(root, 'app', 'build.gradle.kts');
const wrapperJar = path.join(root, 'gradle', 'wrapper', 'gradle-wrapper.jar');
const wrapperProperties = path.join(root, 'gradle', 'wrapper', 'gradle-wrapper.properties');
const releaseApk = path.join(root, 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');
const testResults = path.join(root, 'app', 'build', 'test-results', 'testDebugUnitTest');
const lintReport = path.join(root, 'app', 'build', 'reports', 'lint-results-release.xml');
const wrapperJarSha256 = '3b8a25775a69158b5ad2b1d17a80a88dc7b40a352a73eb27d06c612a7ce68e98';
const expectedApplicationId = 'com.ciyi.app';

function fail(message) {
  throw new Error(message);
}

function sha256(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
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

function aggregateTests(startedAt) {
  if (!fs.existsSync(testResults)) fail('测试结果目录缺失');
  const files = fs.readdirSync(testResults).filter(name => name.endsWith('.xml'));
  if (files.length === 0) fail('没有 JUnit XML 测试结果');
  const totals = { suites: files.length, total: 0, failures: 0, errors: 0, skipped: 0 };
  let newest = 0;
  for (const name of files) {
    const file = path.join(testResults, name);
    const stat = fs.statSync(file);
    newest = Math.max(newest, stat.mtimeMs);
    if (startedAt && stat.mtimeMs < startedAt - 2000) fail(`测试结果不是本轮新产物：${name}`);
    const xml = fs.readFileSync(file, 'utf8');
    const tag = xml.match(/<testsuite\b[^>]*>/);
    if (!tag) fail(`测试 XML 缺少 testsuite：${name}`);
    const attrs = Object.fromEntries([...tag[0].matchAll(/([\w-]+)="([^"]*)"/g)].map(match => [match[1], match[2]]));
    totals.total += Number(attrs.tests || 0);
    totals.failures += Number(attrs.failures || 0);
    totals.errors += Number(attrs.errors || 0);
    totals.skipped += Number(attrs.skipped || 0);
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

function findDebugKeystore() {
  const candidates = [];
  if (process.env.ANDROID_USER_HOME) candidates.push(path.join(process.env.ANDROID_USER_HOME, 'debug.keystore'));
  if (process.platform === 'win32' && process.env.USERPROFILE) candidates.push(path.join(process.env.USERPROFILE, '.android', 'debug.keystore'));
  if (process.env.HOME) candidates.push(path.join(process.env.HOME, '.android', 'debug.keystore'));
  return candidates.find(file => fs.existsSync(file)) || null;
}

function verifySigner(apk, buildTools, javaHome) {
  const java = executable(path.join(javaHome, 'bin'), 'java');
  if (!java) fail('JDK 缺少 java');
  const result = run(java, ['-jar', buildTools.apksignerJar, 'verify', '--verbose', '--print-certs', apk]);
  requireSuccess(result, 'APK 签名验证', `${result.stdout || ''}${result.stderr || ''}`);
  const output = `${result.stdout || ''}${result.stderr || ''}`;
  const digest = output.match(/Signer #1 certificate SHA-256 digest:\s*([a-fA-F0-9]+)/)?.[1]?.toLowerCase();
  if (!digest) fail('apksigner 未返回签名证书 SHA-256');
  const keystore = findDebugKeystore();
  if (!keystore) fail('未找到 debug.keystore，无法核对个人开发签名证书');
  const keytool = executable(path.join(javaHome, 'bin'), 'keytool');
  if (!keytool) fail('JDK 缺少 keytool');
  const cert = run(keytool, ['-list', '-v', '-keystore', keystore, '-storepass', 'android', '-alias', 'androiddebugkey']);
  requireSuccess(cert, 'debug 签名证书读取', `${cert.stdout || ''}${cert.stderr || ''}`);
  const expected = `${cert.stdout || ''}${cert.stderr || ''}`.match(/SHA256:\s*([a-fA-F0-9:]+)/)?.[1]?.replace(/:/g, '').toLowerCase();
  if (!expected || expected !== digest) fail(`APK 签名证书与本机 debug.keystore 不一致：${digest}`);
  return { sha256: digest, matchesDebugKeystore: true, keystore };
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
  if (badging.permissions.includes('android.permission.INTERNET')) fail('APK 含有 INTERNET 权限');
  if (badging.debuggable) fail('APK 为 debuggable 构建，拒绝交付');
  const manifestResult = run(buildTools.aapt2, ['dump', 'xmltree', '--file', 'AndroidManifest.xml', apk]);
  requireSuccess(manifestResult, 'AndroidManifest.xml 读取', `${manifestResult.stdout || ''}${manifestResult.stderr || ''}`);
  const manifest = `${manifestResult.stdout || ''}${manifestResult.stderr || ''}`;
  const debuggableLine = manifest.split(/\r?\n/).find(line => line.includes('android:debuggable'));
  if (debuggableLine && /0xffffffff/i.test(debuggableLine)) fail('AndroidManifest.xml 声明 debuggable=true');
  const signer = verifySigner(apk, buildTools, javaHome);
  const digest = sha256(apk);
  return {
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

function verifyDocs(version, tests) {
  const readme = fs.readFileSync(path.join(root, 'README.md'), 'utf8');
  const usage = fs.readFileSync(path.join(root, 'docs', '使用与构建说明.md'), 'utf8');
  const expectedVersion = `当前交付：\`${version.versionName} (${version.versionCode})\``;
  const expectedUsage = `适用源码版本：\`${version.versionName} (versionCode ${version.versionCode})\``;
  const expectedTests = `${tests.suites} 套件 / ${tests.total} 用例`;
  if (!readme.includes(expectedVersion)) fail(`README 未声明 ${expectedVersion}`);
  if (!usage.includes(expectedUsage)) fail(`使用与构建说明未声明 ${expectedUsage}`);
  if (!readme.includes(expectedTests) || !usage.includes(expectedTests)) fail(`文档测试计数与本轮不一致：${expectedTests}`);
}

function writeArtifact(metadata) {
  const dist = path.join(root, 'dist');
  fs.mkdirSync(dist, { recursive: true });
  const name = `ciyi-${metadata.versionName}-${metadata.versionCode}-release-${metadata.sha256}.apk`;
  const destination = path.join(dist, name);
  if (fs.existsSync(destination)) {
    if (sha256(destination) !== metadata.sha256) fail(`同名交付件已存在但哈希不同：${destination}`);
  } else {
    fs.copyFileSync(metadata.path, destination, fs.constants.COPYFILE_EXCL);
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
  const runId = new Date().toISOString().replace(/[:.]/g, '-');
  const evidenceDir = path.join(root, 'output', 'release-gate', runId);
  fs.mkdirSync(evidenceDir, { recursive: true });
  const logPath = path.join(evidenceDir, 'build.log');
  const logFd = fs.openSync(logPath, 'w');
  const wrapperArgs = ['-classpath', wrapperJar, 'org.gradle.wrapper.GradleWrapperMain'];
  const startedAt = Date.now();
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
  const kotlinProblem = buildLog.split(/\r?\n/).find(line => /^[we]: /.test(line));
  if (kotlinProblem) fail(`Gradle 日志存在 Kotlin 警告/错误：${kotlinProblem}\n日志：${logPath}`);
  const executedTasks = verifyExecutedTasks(buildLog);
  const tests = aggregateTests(startedAt);
  if (!fs.existsSync(lintReport) || fs.statSync(lintReport).mtimeMs < startedAt - 2000) fail('Lint XML 不是本轮新产物');
  const lintXml = fs.readFileSync(lintReport, 'utf8');
  if (/<issue\b[^>]*severity="Error"/.test(lintXml)) fail('Lint 报告存在 Error');
  verifyDocs(version, tests);
  console.log('[2/4] 核验 release APK 版本、权限、debuggable 与签名');
  const metadata = verifyApk(releaseApk, version, buildTools, javaHome, wrapper, startedAt);
  metadata.tests = tests;
  metadata.lint = { report: lintReport, errors: 0 };
  metadata.buildLog = logPath;
  metadata.startedAt = new Date(startedAt).toISOString();
  metadata.gradleArgs = gradleArgs;
  metadata.executedTasks = executedTasks;
  console.log('[3/4] 生成不可覆盖的版本 + 完整 SHA-256 交付件');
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
}

try {
  main();
} catch (error) {
  console.error(`[发布门禁失败] ${error.message}`);
  if (process.env.DEBUG) console.error(error.stack);
  process.exitCode = 1;
}
