#!/usr/bin/env bash
# TD-06 快照语义对比：忽略时间戳与 db/prefs 原始 sha（恢复重写/导出后字节可能不同），对比计数与明细行
# 用法: bash tools/qa/r1c-td06-compare.sh <snapshot-A> <snapshot-B>
set -u
f1="$1"; f2="$2"
filter() { grep -v -E '^== TD-06 DB snapshot|^  db_sha256=|^  prefs_sha256=' "$1"; }
if diff <(filter "$f1") <(filter "$f2") > /tmp/td06-diff.txt 2>&1; then
  echo "TD06_COMPARE: IDENTICAL (semantic) :: $f1 == $f2"
else
  echo "TD06_COMPARE: DIFF :: $f1 vs $f2"
  sed 's/^/  /' /tmp/td06-diff.txt
  exit 1
fi
