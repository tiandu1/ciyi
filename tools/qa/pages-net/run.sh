#!/usr/bin/env bash
# Pages 国内网络预测探针：在模拟器 NAT 内实测目标 URL 的可达性/耗时/失败与重试（D-B2 前置证据模板）
# 用法: bash tools/qa/pages-net/run.sh [输出目录] [目标URL]
#   输出目录默认 $QA_ROOT/pages-net-<YYYYMMDD>；目标 URL 默认 https://tiandu1.github.io/ciyi/
# 环境变量：QA_ROOT（默认 /a/projects/ciyi_qa_work/sim-20261220）、ADB（默认 /a/Apps/android-sdk/platform-tools/adb.exe）、SERIAL（默认 emulator-5554）
# 说明：仅用 adb shell + app_process 运行探针；跑后清理 /data/local/tmp/qa_net；不启动/不修改被测 app。
set -u
ROOT="${QA_ROOT:-/a/projects/ciyi_qa_work/sim-20261220}"
ADB="${ADB:-/a/Apps/android-sdk/platform-tools/adb.exe}"
SER="${SERIAL:-emulator-5554}"
SELF_POSIX="$(cd "$(dirname "$0")" && pwd)"
SELF_WIN="$(cd "$(dirname "$0")" && pwd -W)"
URL="${2:-https://tiandu1.github.io/ciyi/}"
OUT_DIR="${1:-$ROOT/pages-net-$(date +%Y%m%d)}"
mkdir -p "$OUT_DIR"
OUT="$OUT_DIR/net-$(date +%Y%m%d).log"; : > "$OUT"
say() { echo "$@" | tee -a "$OUT"; }
run() { MSYS_NO_PATHCONV=1 "$ADB" -s "$SER" shell "$1" 2>&1 | tr -d '\r'; }
[ -f "$SELF_POSIX/probe.jar" ] || bash "$SELF_POSIX/build.sh" "$SELF_POSIX/probe.jar" 2>&1 | tee -a "$OUT"

say "===== Pages net probe $(date '+%F %T') ====="
say "--- device/network state"
run "date; getprop ro.build.version.release; getprop ro.kernel.qemu; dumpsys connectivity | grep -E 'Active default network|NetworkAgentInfo' | head -3; getprop | grep -E 'net.dns[0-9]' | head -4; settings get global airplane_mode_on" | tee -a "$OUT"
say "--- interface/route"
run "ip addr show wlan0 2>/dev/null | head -3; ip route | head -3" | tee -a "$OUT"
say "--- ping (ICMP, may be blocked)"
run "ping -c 3 -W 5 $(printf '%s' "$URL" | sed -E 's|^https?://([^/:]+).*|\1|')" | tee -a "$OUT"
say "--- push probe.jar"
MSYS_NO_PATHCONV=1 "$ADB" -s "$SER" shell "mkdir -p /data/local/tmp/qa_net"
MSYS_NO_PATHCONV=1 "$ADB" -s "$SER" push "$SELF_WIN/probe.jar" /data/local/tmp/qa_net/probe.jar 2>&1 | tee -a "$OUT"
say "--- [A] cold start ×10 attempts, interval 1500ms, timeout 8000ms: $URL"
run "CLASSPATH=/data/local/tmp/qa_net/probe.jar app_process /system/bin NetProbe $URL 10 1500 8000" | tee -a "$OUT"
say "--- [B] burst ×10 attempts, interval 300ms: $URL"
run "CLASSPATH=/data/local/tmp/qa_net/probe.jar app_process /system/bin NetProbe $URL 10 300 8000" | tee -a "$OUT"
say "--- [C] failure path: unresolvable host: https://nonexistent-qa.invalid/ciyi/"
run "CLASSPATH=/data/local/tmp/qa_net/probe.jar app_process /system/bin NetProbe https://nonexistent-qa.invalid/ciyi/ 2 500 8000" | tee -a "$OUT"
say "--- [D] failure path: closed port 444: https://$(printf '%s' "$URL" | sed -E 's|^https?://([^/:]+).*|\1|'):444/ciyi/"
run "CLASSPATH=/data/local/tmp/qa_net/probe.jar app_process /system/bin NetProbe https://$(printf '%s' "$URL" | sed -E 's|^https?://([^/:]+).*|\1|'):444/ciyi/ 2 500 8000" | tee -a "$OUT"
say "--- [E] recovery: immediate retry after failure: $URL ×3"
run "CLASSPATH=/data/local/tmp/qa_net/probe.jar app_process /system/bin NetProbe $URL 3 500 8000" | tee -a "$OUT"
say "--- cleanup"
run "rm -rf /data/local/tmp/qa_net; ls -d /data/local/tmp/qa_* 2>&1"
say "===== done $(date '+%F %T') ====="
