#!/usr/bin/env node
"use strict";
// 编辑 ciyi_updates.xml 的键值：node set-update-prefs.cjs <in.xml> <out.xml> key=value [key=value...]（值以 T/F 前缀表 boolean，纯数字表 long）
const fs = require("node:fs");
const [inF, outF, ...kvs] = process.argv.slice(2);
let x = fs.readFileSync(inF, "utf8");
for (const kv of kvs) {
  const i = kv.indexOf("=");
  const k = kv.slice(0, i), v = kv.slice(i + 1);
  const type = /^[TF]$/.test(v) ? "boolean" : "long";
  const val = type === "boolean" ? (v === "T" ? "true" : "false") : v;
  const re = new RegExp(`<(boolean|long|int|string) name="${k}" value="[^"]*"`);
  if (re.test(x)) x = x.replace(re, `<${type} name="${k}" value="${val}"`);
  else x = x.replace("</map>", `    <${type} name="${k}" value="${val}" />\n</map>`);
}
fs.writeFileSync(outF, x);
console.log(x.replace(/\n/g, " ").slice(0, 240));
