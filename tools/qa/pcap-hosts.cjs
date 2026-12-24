#!/usr/bin/env node
"use strict";
// WS6/A 网络审计 pcap 解析器：从 tcpdump pcap 提取 DNS 查询名 / TLS SNI / 外网目的端点，并按白名单核对。
// 用法: node tools/qa/pcap-hosts.cjs <capture.pcap> [--baseline <base.pcap>] [--allow h1,h2,...] [--json]
//       node tools/qa/pcap-hosts.cjs --selftest
// 说明：支持 classic pcap（micro/nano，大小端）、linktype 1(Ethernet，含 802.1Q VLAN) 与 101(raw IP)；
//       解析 DNS(QNAME，UDP 53) 与 TLS ClientHello SNI(TCP 443)；忽略 10.0.2.0/24、127/8、0.0.0.0/8 等本地/私网 IPv4。
//       审计语义（WS6/A §5.5）：仅允许白名单域名的 HTTPS(443) 连接；明文 HTTP(80) 或非白名单域连接 → 违规。
const fs = require("node:fs");
const argv = process.argv.slice(2);
if (argv.includes("--selftest")) { selftest(); process.exit(0); }
const file = argv.find((a) => !a.startsWith("--") && fs.existsSync(a));
function opt(name, def) { const i = argv.indexOf("--" + name); if (i < 0) return def; const v = argv[i + 1]; return v; }
const baselineFile = opt("baseline", "");
const allowArg = opt("allow", "");
const asJson = argv.includes("--json");
if (!file) { console.error("usage: pcap-hosts.cjs <capture.pcap> [--baseline <base.pcap>] [--allow a,b] [--json] | --selftest"); process.exit(2); }

function isPrivateV4(ip) {
  const p = ip.split(".").map(Number);
  if (p[0] === 10 || p[0] === 127 || p[0] === 0) return true;
  if (p[0] === 172 && p[1] >= 16 && p[1] <= 31) return true;
  if (p[0] === 192 && p[1] === 168) return true;
  if (p[0] === 169 && p[1] === 254) return true;
  return false;
}
function isLocalV6(ip) {
  const h = ip.toLowerCase();
  return h === "::1" || h === "::" || h.startsWith("fe80") || h.startsWith("fec0") || h.startsWith("fc") || h.startsWith("fd");
}
function dnsNames(buf, off) {
  const out = [];
  if (buf.length < off + 12) return out;
  const qd = buf.readUInt16BE(off + 4);
  let p = off + 12;
  for (let i = 0; i < qd && p < buf.length; i++) {
    const labels = [];
    let guard = 0;
    while (p < buf.length && guard++ < 128) {
      const len = buf[p++];
      if (len === 0) break;
      if (len & 0xc0) { p += 1; break; } // 压缩指针（问题区一般不用，保守跳过）
      if (p + len > buf.length) break;
      labels.push(buf.toString("ascii", p, p + len)); p += len;
    }
    if (labels.length) out.push(labels.join(".").toLowerCase());
    p += 4; // qtype+qclass
  }
  return out;
}
function tlsSni(buf, off) {
  // 期望 TLS record: 0x16 0x03 0x?? len(2) | handshake 0x01 ...
  if (buf.length < off + 5) return null;
  if (buf[off] !== 0x16 || buf[off + 1] !== 0x03) return null;
  const recLen = buf.readUInt16BE(off + 3);
  let p = off + 5;
  const end = Math.min(buf.length, p + recLen);
  if (p + 4 > end || buf[p] !== 0x01) return null; // ClientHello
  let hp = p + 4 + 2 + 32; // type(1)+len(3)+ver(2)+random(32)
  if (hp + 1 > end) return null;
  hp += 1 + buf[hp]; // session id
  if (hp + 2 > end) return null;
  hp += 2 + buf.readUInt16BE(hp); // cipher suites
  if (hp + 1 > end) return null;
  hp += 1 + buf[hp]; // compression methods
  if (hp + 2 > end) return null;
  const extTotal = buf.readUInt16BE(hp); hp += 2;
  const extEnd = Math.min(end, hp + extTotal);
  while (hp + 4 <= extEnd) {
    const type = buf.readUInt16BE(hp), len = buf.readUInt16BE(hp + 2); hp += 4;
    if (type === 0x0000 && hp + 5 <= extEnd) {
      // server_name_list: list_len(2) type(1=host) name_len(2) name
      let q = hp + 2;
      while (q + 3 <= hp + len) {
        const nt = buf[q], nl = buf.readUInt16BE(q + 1);
        if (nt === 0 && q + 3 + nl <= buf.length) return buf.toString("ascii", q + 3, q + 3 + nl).toLowerCase();
        q += 3 + nl;
      }
    }
    hp += len;
  }
  return null;
}
function parsePcap(path) {
  const b = fs.readFileSync(path);
  if (b.length < 24) throw new Error("pcap too small: " + path);
  const m = b.readUInt32BE(0);
  let le, nano;
  if (m === 0xa1b2c3d4) { le = false; nano = false; }
  else if (m === 0xd4c3b2a1) { le = true; nano = false; }
  else if (m === 0xa1b23c4d) { le = false; nano = true; }
  else if (m === 0x4d3cb2a1) { le = true; nano = true; }
  else throw new Error("unsupported pcap magic " + m.toString(16));
  const linktype = (le ? b.readUInt32LE(20) : b.readUInt32BE(20)) & 0xffff;
  const res = { dnsQueries: new Map(), sni: new Map(), dests: new Map(), http80: new Set(), flows: 0, packets: 0, linktype, file: path };
  let off = 24;
  const u16 = (x) => (le ? b.readUInt16LE(x) : b.readUInt16BE(x));
  const u32 = (x) => (le ? b.readUInt32LE(x) : b.readUInt32BE(x));
  const inc = (map, k, n = 1) => map.set(k, (map.get(k) || 0) + n);
  while (off + 16 <= b.length) {
    const inclLen = u32(off + 8); off += 16;
    if (off + inclLen > b.length) break;
    const pkt = b.subarray(off, off + inclLen); off += inclLen;
    res.packets++;
    let p = 0, ethType;
    if (linktype === 1) {
      if (pkt.length < 14) continue;
      ethType = pkt.readUInt16BE(12); p = 14;
      while (ethType === 0x8100 && pkt.length >= p + 4) { ethType = pkt.readUInt16BE(p + 2); p += 4; }
    } else if (linktype === 101) { ethType = (pkt[0] >> 4) === 6 ? 0x86dd : 0x0800; p = 0; }
    else continue;
    let proto, src, dst, l4;
    if (ethType === 0x0800) {
      if (pkt.length < p + 20) continue;
      const ihl = (pkt[p] & 0x0f) * 4; proto = pkt[p + 9];
      src = `${pkt[p + 12]}.${pkt[p + 13]}.${pkt[p + 14]}.${pkt[p + 15]}`;
      dst = `${pkt[p + 16]}.${pkt[p + 17]}.${pkt[p + 18]}.${pkt[p + 19]}`;
      l4 = p + ihl;
    } else if (ethType === 0x86dd) {
      if (pkt.length < p + 40) continue;
      proto = pkt[p + 6];
      const hex = (s) => Array.from(pkt.subarray(p + s, p + s + 16)).map((x) => x.toString(16).padStart(2, "0")).join("");
      const fmt = (h) => h.match(/.{4}/g).join(":").replace(/:0+:?/g, "::");
      src = fmt(hex(8)); dst = fmt(hex(24)); l4 = p + 40;
    } else continue;
    if (proto === 17 && pkt.length >= l4 + 8) {
      const sp = pkt.readUInt16BE(l4), dp = pkt.readUInt16BE(l4 + 2);
      if (dp === 53 || sp === 53) {
        for (const n of dnsNames(pkt, l4 + 8)) inc(res.dnsQueries, n);
        inc(res.dests, (isPrivateV4(dst) ? "" : dst) + ":53");
      }
    } else if (proto === 6 && pkt.length >= l4 + 20) {
      const sp = pkt.readUInt16BE(l4), dp = pkt.readUInt16BE(l4 + 2);
      const doff = (pkt[l4 + 12] >> 4) * 4; const data = l4 + doff;
      const local4 = /^[0-9.]+$/.test(dst) ? isPrivateV4(dst) : isLocalV6(dst);
      if (dp === 443 || sp === 443) {
        res.flows++; inc(res.dests, dst + ":" + (dp === 443 ? 443 : sp));
        const sni = tlsSni(pkt, data);
        if (sni) inc(res.sni, sni);
      } else if (dp === 80) {
        res.http80.add(dst); inc(res.dests, dst + ":80");
      }
    }
  }
  return res;
}
function hostsOf(r) {
  // 主机名集合 = DNS 查询名 + SNI；外网目的 IP 集合 = dests（去掉本地/私网）
  return [...new Set([...r.dnsQueries.keys(), ...r.sni.keys()])].filter(Boolean).sort();
}
function allowed(host, allow) {
  return allow.some((a) => host === a || host.endsWith("." + a));
}
function summarize(r) {
  return {
    file: r.file, packets: r.packets, tlsFlows: r.flows,
    hosts: hostsOf(r), dns: [...r.dnsQueries.entries()], sni: [...r.sni.entries()],
    dests: [...r.dests.entries()].filter(([k]) => k && !k.startsWith(":")).sort(), http80: [...r.http80]
  };
}
function selftest() {
  // 构造合成 pcap：Ethernet/IPv4/UDP-DNS(q=tiandu1.github.io) + TCP ClientHello(SNI=github.com) + HTTP/80 + 私有地址 DNS
  function ethIp(proto, src, dst, l4) {
    const ip = Buffer.alloc(20); ip[0] = 0x45; ip[2] = 0; ip[8] = 64; ip[9] = proto;
    Buffer.from(src.split(".")).copy(ip, 12); Buffer.from(dst.split(".")).copy(ip, 16);
    const eth = Buffer.alloc(14); eth[12] = 0x08; eth[13] = 0x00;
    return Buffer.concat([eth, ip, l4]);
  }
  function dnsQuery(name) {
    const hdr = Buffer.alloc(12); hdr.writeUInt16BE(1, 4);
    const labels = [Buffer.from([0])]; const parts = name.split(".").map((l) => Buffer.concat([Buffer.from([l.length]), Buffer.from(l)]));
    const q = Buffer.concat([...parts, Buffer.from([0]), Buffer.from([0, 1, 0, 1])]);
    const udp = Buffer.alloc(8); udp.writeUInt16BE(40000, 0); udp.writeUInt16BE(53, 2); udp.writeUInt16BE(12 + q.length, 4);
    return Buffer.concat([udp, hdr, q]);
  }
  function clientHello(sni) {
    const name = Buffer.from(sni);
    const sniEntry = Buffer.concat([Buffer.from([0, (name.length >> 8) & 255, name.length & 255]), name]);
    const sniList = Buffer.concat([Buffer.from([(sniEntry.length >> 8) & 255, sniEntry.length & 255]), sniEntry]);
    const ext = Buffer.concat([Buffer.from([0, 0, (sniList.length >> 8) & 255, sniList.length & 255]), sniList]);
    const hello = Buffer.concat([Buffer.from([0x01, 0, 0, 0]), Buffer.from([0x03, 0x03]), Buffer.alloc(32), Buffer.from([0]), Buffer.from([0, 2, 0x13, 0x01]), Buffer.from([1, 0]), Buffer.from([(ext.length >> 8) & 255, ext.length & 255]), ext]);
    hello.writeUIntBE(hello.length - 4, 1, 3);
    const rec = Buffer.concat([Buffer.from([0x16, 0x03, 0x01, (hello.length >> 8) & 255, hello.length & 255]), hello]);
    const tcp = Buffer.alloc(20); tcp.writeUInt16BE(50000, 0); tcp.writeUInt16BE(443, 2); tcp[12] = 0x50;
    return Buffer.concat([tcp, rec]);
  }
  const pkts = [
    ethIp(17, "10.0.2.15", "10.0.2.3", dnsQuery("tiandu1.github.io")),
    ethIp(17, "10.0.2.15", "10.0.2.3", dnsQuery("github.com")),
    ethIp(6, "10.0.2.15", "140.82.112.3", clientHello("github.com")),
    ethIp(6, "10.0.2.15", "140.82.112.3", (() => { const t = Buffer.alloc(20); t.writeUInt16BE(50001, 0); t.writeUInt16BE(80, 2); t[12] = 0x50; return t; })())
  ];
  const gh = Buffer.alloc(24); gh.writeUInt32LE(0xa1b2c3d4, 0); gh.writeUInt16LE(2, 4); gh.writeUInt16LE(4, 6); gh.writeUInt32LE(65535, 16); gh.writeUInt32LE(1, 20);
  const chunks = [gh];
  for (const p of pkts) { const h = Buffer.alloc(16); h.writeUInt32LE(p.length, 8); h.writeUInt32LE(p.length, 12); chunks.push(h, p); }
  const si = argv.indexOf("--selftest");
  const keep = argv[si + 1] && !argv[si + 1].startsWith("--") ? argv[si + 1] : "";
  const tmp = keep || require("node:path").join(require("node:os").tmpdir(), "pcap-hosts-selftest-" + process.pid + ".pcap");
  fs.writeFileSync(tmp, Buffer.concat(chunks));
  const r = parsePcap(tmp); const s = summarize(r);
  const ok = s.hosts.includes("tiandu1.github.io") && s.hosts.includes("github.com") && s.sni.some(([h]) => h === "github.com") && s.http80.includes("140.82.112.3");
  if (!keep) { try { fs.unlinkSync(tmp); } catch (_) {} }
  console.log((ok ? "PASS" : "FAIL") + " | selftest | hosts=" + JSON.stringify(s.hosts) + " sni=" + JSON.stringify(s.sni) + " http80=" + JSON.stringify(s.http80) + " dests=" + JSON.stringify(s.dests) + (keep ? " kept=" + keep : ""));
  if (!ok) process.exit(1);
}
const cur = summarize(parsePcap(file));
const base = baselineFile ? summarize(parsePcap(baselineFile)) : null;
const allow = allowArg ? allowArg.split(",").map((s) => s.trim().toLowerCase()).filter(Boolean) : [];
let bad = 0;
const res = { ...cur, baseline: baselineFile || null };
if (asJson) { console.log(JSON.stringify(res, null, 2)); }
else {
  console.log(`file=${file} packets=${cur.packets} tlsFlows=${cur.tlsFlows}`);
  console.log("DNS queries=" + JSON.stringify(cur.dns));
  console.log("TLS SNI=" + JSON.stringify(cur.sni));
  console.log("dest endpoints=" + JSON.stringify(cur.dests.map(([k, v]) => `${k}x${v}`)));
  console.log("plaintext_http80=" + JSON.stringify(cur.http80));
}
if (base) {
  const bd = new Set(base.dests.map(([k]) => k)); const bh = new Set(base.hosts);
  const deltaDests = cur.dests.filter(([k]) => !bd.has(k));
  const deltaHosts = cur.hosts.filter((h) => !bh.has(h));
  const delta80 = cur.http80.filter((h) => !base.http80.includes(h));
  if (!asJson) console.log("delta_vs_baseline: hosts=" + JSON.stringify(deltaHosts) + " dests=" + JSON.stringify(deltaDests.map(([k]) => k)) + " http80=" + JSON.stringify(delta80));
  var auditHosts = deltaHosts, auditDests = deltaDests, audit80 = delta80;
} else { var auditHosts = cur.hosts, auditDests = cur.dests, audit80 = cur.http80; }
if (allow.length || allowArg === "") {
  if (allow.length) {
    const badHosts = auditHosts.filter((h) => !allowed(h, allow));
    const badSni = cur.sni.map(([h]) => h).filter((h) => !allowed(h, allow));
    const badNames = [...new Set([...badHosts, ...badSni])];
    if (badNames.length) { bad++; console.log("FAIL allowlist hosts NOT allowed: " + JSON.stringify(badNames)); } else console.log("PASS allowlist: all DNS/SNI hosts within allow (" + allow.length + " domains)");
    if (audit80.length) { bad++; console.log("FAIL plaintext_http80: " + JSON.stringify(audit80)); } else console.log("PASS no plaintext http(80) connections");
  }
}
console.log(`RESULT pcap-hosts bad=${bad}`);
process.exit(bad ? 1 : 0);
