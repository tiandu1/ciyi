#!/usr/bin/env bash
# 词忆 ciyi - 一键构建 Release APK (macOS / Linux / Git Bash)
set -euo pipefail

cd "$(dirname "$0")"

exec node tools/release-gate.cjs "$@"
