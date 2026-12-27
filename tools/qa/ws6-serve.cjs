#!/usr/bin/env node
"use strict";
// WS6/A 91 更新流 QA 本地 HTTPS 测试端点（模拟 GitHub 生产端点；仅测试环境：模拟器 iptables DNAT 443→10.0.2.2:8443 + QA CA 注入系统信任）
// 服务内容：
//   GET *latest.json  → 按 mode 文件生成 latest.json（URL 走白名单域 github.com / tiandu1.github.io）
//   GET *.apk         → 返回 --apk 指定 APK（可节流：mode=slow）
//   GET 其它          → 404
// 用法：
//   node ws6-serve.cjs --apk <91.apk> --version-code 91 --version-name 1.29.1 [--port 8443] [--cert server.pem --key server.key] [--mode-file mode.txt] [--log requests.log] [--sha <hex>]
// mode 文件内容（单行）：good | uptodate | unsupported | badhash | badsize | invalid | slow | err500（默认 good）
// 92 起支持按主机覆盖（多行 key=value，key ∈ default / tiandu1.github.io / github.com / packs）：
//   例：default=good / tiandu1.github.io=invalid（镜像坏清单→github 回退）；packs=invalid（/ciyi/packs.json 返回坏索引）
const https = require("node:https");
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");
function arg(name, def) {
  const i = process.argv.indexOf("--" + name);
  if (i < 0) return def;
  const v = process.argv[i + 1];
  return v === undefined || v.startsWith("--") ? true : v;
}
const APK = arg("apk", "");
const PORT = +arg("port", 8443);
const VC = +arg("version-code", 91);
const VN = arg("version-name", "1.29.1");
const CERT = arg("cert", "");
const KEY = arg("key", "");
const MODEF = arg("mode-file", path.join(path.dirname(process.argv[1]), "ws6-mode.txt"));
const LOG = arg("log", path.join(path.dirname(process.argv[1]), "ws6-requests.log"));
if (!APK || !fs.existsSync(APK)) { console.error("usage: --apk <path> required"); process.exit(2); }
const apkBuf = fs.readFileSync(APK);
const apkSha = String(arg("sha", "") || crypto.createHash("sha256").update(apkBuf).digest("hex"));
const ts = () => new Date().toISOString().slice(11, 19);
const log = (s) => fs.appendFileSync(LOG, `[${ts()}] ${s}\n`);
const modeRaw = () => { try { return fs.readFileSync(MODEF, "utf8").trim() || "good"; } catch { return "good"; } };
// 92：mode 文件支持按主机覆盖（多行 key=value：default / tiandu1.github.io / github.com / packs）；单行旧格式保持兼容。
function modeFor(host, u) {
  const raw = modeRaw();
  if (!raw.includes("=")) return raw;
  const map = {};
  for (const line of raw.split(/\r?\n/)) { const i = line.indexOf("="); if (i > 0) map[line.slice(0, i).trim()] = line.slice(i + 1).trim(); }
  const key = u === "/ciyi/packs.json" ? "packs" : (host.split(":")[0] || "");
  return map[key] || map.default || "good";
}
function latestJson(m) {
  const base = { schema: 1, versionCode: VC, versionName: VN, apkUrl: `https://github.com/tiandu1/ciyi/releases/download/v${VN}-${VC}/ciyi-${VN}-${VC}-release.apk`, sha256: apkSha, sizeBytes: apkBuf.length, changelog: "1.29.1(91) QA 更新测试：应用内自动更新（测试清单）", releasedAt: "2026-12-26T00:00:00Z", minSdk: 26, mirrors: [] };
  if (m === "uptodate") { base.versionCode = VC - 1; }
  if (m === "unsupported") { base.minSdk = 99; }
  if (m === "badhash") { base.sha256 = "0".repeat(64); }
  if (m === "badsize") { base.sizeBytes = apkBuf.length + 4096; }
  if (m === "invalid") { return Buffer.from("{\"schema\":1}", "utf8"); }
  return Buffer.from(JSON.stringify(base), "utf8");
}
const server = https.createServer({ key: fs.readFileSync(KEY), cert: fs.readFileSync(CERT) }, (req, res) => {
  const ua = req.headers["user-agent"] || "";
  const host = req.headers.host || "";
  let body = 0;
  req.on("data", (c) => { body += c.length; });
  req.on("end", () => {
    const u = (req.url || "").split("?")[0];
    const m = modeFor(host, u);
    const head = `${req.method} ${req.url} host=${host} ua="${ua}" reqHeaders=${Object.keys(req.headers).filter((k) => !["host", "user-agent", "accept-encoding"].includes(k)).join(",")} body=${body}`;
    if (req.method !== "GET") { res.writeHead(405); res.end("method not allowed"); log(`${head} -> 405`); return; }
    if (m === "err500") {
      res.writeHead(500, { "Content-Type": "text/plain" });
      res.end("server error");
      log(`${head} -> 500 mode=err500`);
      return;
    }
    if (u === "/ciyi/packs.json") {
      if (m === "invalid") {
        const data = Buffer.from("{\"schema\":1}", "utf8");
        res.writeHead(200, { "Content-Type": "application/json", "Content-Length": data.length });
        res.end(data);
        log(`${head} -> 200 packs.json mode=invalid ${data.length}B`);
        return;
      }
      const packs = "A:/projects/ciyi/release/packs.json";
      if (fs.existsSync(packs)) {
        const data = fs.readFileSync(packs);
        res.writeHead(200, { "Content-Type": "application/json", "Content-Length": data.length });
        res.end(data);
        log(`${head} -> 200 packs.json mode=${m} ${data.length}B`);
        return;
      }
      res.writeHead(404); res.end("not found"); log(`${head} -> 404 packs.json`);
      return;
    }
    if (u.endsWith("/latest.json")) {
      const data = latestJson(m);
      res.writeHead(200, { "Content-Type": "application/json", "Content-Length": data.length });
      res.end(data);
      log(`${head} -> 200 latest.json mode=${m} ${data.length}B`);
      return;
    }
    if (u.endsWith(".apk")) {
      if (m === "slow") {
        res.writeHead(200, { "Content-Type": "application/vnd.android.package-archive", "Content-Length": apkBuf.length });
        let off = 0, sent = 0, closed = false;
        res.on("close", () => { closed = true; log(`${head} -> slow apk aborted sent=${sent}/${apkBuf.length}`); });
        const t = setInterval(() => {
          if (closed) { clearInterval(t); return; }
          if (off >= apkBuf.length) { clearInterval(t); res.end(); log(`${head} -> slow apk 200 ${apkBuf.length}B`); return; }
          const c = apkBuf.subarray(off, Math.min(off + 65536, apkBuf.length));
          off += c.length; sent += c.length; res.write(c);
        }, 300);
        return;
      }
      res.writeHead(200, { "Content-Type": "application/vnd.android.package-archive", "Content-Length": apkBuf.length });
      let sent = 0;
      const rs = fs.createReadStream(APK);
      rs.on("data", (c) => { sent += c.length; });
      rs.on("error", (e) => { log(`${head} -> apk stream error ${e.code || e.message} sent=${sent}`); try { res.destroy(); } catch {} });
      res.on("close", () => { if (sent < apkBuf.length) log(`${head} -> apk closed early sent=${sent}/${apkBuf.length}`); else log(`${head} -> 200 apk ${sent}B`); });
      rs.pipe(res);
      return;
    }
    res.writeHead(404); res.end("not found"); log(`${head} -> 404`);
  });
});
server.on("tlsClientError", (e) => log(`TLS_CLIENT_ERROR ${e.code || ""} ${String(e.message || "").slice(0, 100)}`));
server.listen(PORT, "127.0.0.1", () => log(`== ws6-serve listening 127.0.0.1:${PORT} apk=${path.basename(APK)} bytes=${apkBuf.length} vc=${VC} vn=${VN} ${new Date().toISOString()}`));
