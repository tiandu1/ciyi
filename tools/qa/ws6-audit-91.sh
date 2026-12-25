#!/usr/bin/env bash
# WS6/A 91 应用内自动更新 · 设备验收编排（91 出件后执行；90 上已预演并通过除安装步骤外的全部客户端流）
# 用法: APK_W="A:/projects/ciyi/dist/<91 release apk>" bash tools/qa/ws6-audit-91.sh
#   前置：91 release 已安装（或 90→91 升级用 90 安装 + 本脚本 U10/U11 步骤人工确认）；adb root；QA 端点用本机 8443 + DNAT + QA CA 注入（脚本自动完成，收尾自动撤）
#   环境：QA_ROOT(默认 /a/projects/ciyi_qa_work/sim-20261220)｜OUT(默认 $QA_ROOT/R1-c-91/ws6)｜TLS 目录默认 $QA_ROOT/R1-c-90/ws5/tls（server.pem/server.key/d8e7b627.0）
#   说明：本脚本为 91 预备稿（基于 90 预演实测块组装）；91 文案/行为若与预案有差异，按输出 INFO 调整断言（不改被测）。
set -u
ROOT="${QA_ROOT:-/a/projects/ciyi_qa_work/sim-20261220}"
ROOTW="${QA_ROOT_W:-A:/projects/ciyi_qa_work/sim-20261220}"
SELF_POSIX="$(cd "$(dirname "$0")" && pwd)"
SELF_WIN="$(cd "$(dirname "$0")" && pwd -W)"
. "$ROOT/tools/r1a-lib.sh"
OUT="${OUT:-$ROOT/R1-c-91/ws6}"; export OUT; mkdir -p "$OUT" "$OUT/ws6"; LOG="$OUT/ws6-audit.log"; : > "$LOG"
W="$OUT/ws6"; OUTW="${ROOTW}/R1-c-91/ws6"
PKW="$ROOTW/tools/r1b87-pick.cjs"; ASTW="$SELF_WIN/ws6-assert.cjs"; SETPW="$SELF_WIN/ws6-set-prefs.cjs"; SERVEW="$SELF_WIN/ws6-serve.cjs"
TLS="${WS6_TLS:-$ROOT/R1-c-90/ws5/tls}"; TLSD="${TLS#/a/}"; TLSW="A:/$TLSD"
PORT=8443; SRVLOG="$W/ws6-requests.log"; MODEF="$W/ws6-mode.txt"
APK_W="${APK_W:-}"; APK_POSIX="$(printf '%s' "$APK_W" | sed 's|^A:|/a|')"
pick() { node "$PKW" "$UIXMLW" "$1" "${2:-EditText}" "${3:-}" "${4:-0}" 2>/dev/null; }
appfatal() { d "logcat -d | grep -A3 'FATAL EXCEPTION' | grep -c 'com.ciyi.app' || true"; }
push_out() { echo "$*" | tee -a "$LOG"; }
srvn() { grep -c '' "$SRVLOG" 2>/dev/null || echo 0; }
srvdiff() { tail -n +$(($1+1)) "$SRVLOG" | cut -c1-200 | tr '\n' '|'; }
set_mode() { printf '%s\n' "$1" > "$MODEF"; }
pull_prefs() { d "su 0 cat $DATA/shared_prefs/ciyi_updates.xml 2>/dev/null" > "$W/ciyi_updates.xml"; }
push_prefs() {
  local ug; ug=$(d "su 0 stat -c '%u:%g' $DATA/databases/ciyi.db" | tr -d '\r')
  a push "$OUTW/ws6/ciyi_updates.xml" $DATA/shared_prefs/ciyi_updates.xml >/dev/null 2>&1
  d "su 0 chown $ug $DATA/shared_prefs/ciyi_updates.xml; su 0 chmod 660 $DATA/shared_prefs/ciyi_updates.xml; su 0 restorecon $DATA/shared_prefs/ciyi_updates.xml"
}
set_prefs_kv() { pull_prefs; node "$SETPW" "$OUTW/ws6/ciyi_updates.xml" "$OUTW/ws6/ciyi_updates_new.xml" "$@" >/dev/null; cp -f "$W/ciyi_updates_new.xml" "$W/ciyi_updates.xml"; push_prefs; }
wait_text() { local i; for i in $(seq 1 ${2:-20}); do ui_dump >/dev/null; grep -q "$1" tmp/r1a-ui.xml 2>/dev/null && { echo "yes@${i}"; return 0; }; sleep 0.8; done; echo "no"; return 1; }
cache_ls() { d "su 0 ls -la $DATA/cache/updates 2>&1" | tr -d '\r' | tr '\n' ' ' | cut -c1-230; }
save_cache() { d "su 0 ls -la $DATA/cache/updates 2>&1" > "$W/cache-updates.txt"; }
dismiss_dialog() { ui_dump >/dev/null; local xy; xy=$(pick '稍后' '' ''); [ -z "$xy" ] && xy=$(pick '关闭' '' ''); [ -n "$xy" ] && { a shell input tap $xy >/dev/null; sleep 0.9; ui_dump >/dev/null; }; }
open_update_card() { # feed→设置→滚到底部找「应用更新」卡
  launch_feed >/dev/null || true; ui_dump >/dev/null
  if grep -q '发现新版本' tmp/r1a-ui.xml 2>/dev/null; then dismiss_dialog; fi
  tapn '打开词库与设置' >/dev/null 2>&1 || true; sleep 1.6; ui_dump >/dev/null
  local xy; xy=$(pick '设置' '' ''); [ -z "$xy" ] && xy=$(pick '设置' '' '--contains'); [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.0; ui_dump >/dev/null
  local i; for i in $(seq 1 12); do grep -q '应用更新' tmp/r1a-ui.xml 2>/dev/null && break; a shell input swipe 540 1750 540 450 180 >/dev/null; sleep 0.35; a shell input swipe 540 1750 540 450 180 >/dev/null; sleep 0.35; ui_dump >/dev/null; done
  grep -q '应用更新' tmp/r1a-ui.xml 2>/dev/null && echo "found@${i}" || echo "notfound"
}
SRV_PID=""
start_server() {
  printf 'good\n' > "$MODEF"
  node "$SERVEW" --apk "$APK_W" --version-code "${VC:-91}" --version-name "${VN:-1.29.1}" \
    --cert "$TLSW/server.pem" --key "$TLSW/server.key" --mode-file "$OUTW/ws6/ws6-mode.txt" --log "$OUTW/ws6/ws6-requests.log" >/dev/null 2>&1 &
  SRV_PID=$!; sleep 2
  push_out "  server start pid=$SRV_PID: $(tail -1 "$SRVLOG" 2>/dev/null | cut -c1-140)"
}
stop_server() { [ -n "$SRV_PID" ] && kill "$SRV_PID" 2>/dev/null; }
cleanup() {
  stop_server
  d "su 0 iptables -t nat -D OUTPUT -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:$PORT 2>/dev/null; su 0 iptables -t nat -D OUTPUT -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:$PORT 2>/dev/null; true" || true
  local zy; zy=$(d "pidof zygote64" | tr -d '\r')
  d "su 0 sh -c 'nsenter -t $zy -m -- umount /apex/com.android.conscrypt/cacerts 2>/dev/null; nsenter -t $zy -m -- umount /system/etc/security/cacerts 2>/dev/null; nsenter -t 1 -m -- umount /apex/com.android.conscrypt/cacerts 2>/dev/null; nsenter -t 1 -m -- umount /system/etc/security/cacerts 2>/dev/null; rm -rf /data/local/tmp/qa_cacerts; true'" || true
  push_out "  cleanup done (server/DNAT/CA mounts/qa_cacerts)"
}
trap cleanup EXIT
if [ -z "$APK_W" ] || [ ! -f "$APK_POSIX" ]; then echo "usage: APK_W=A:/projects/ciyi/dist/<91.apk> bash tools/qa/ws6-audit-91.sh"; exit 2; fi
push_out "===== WS6/A 91 audit $(date '+%F %T') ver=[$(d 'dumpsys package com.ciyi.app | grep -E "versionCode|versionName"' | tr '\n' ' ')] apk=[$(basename "$APK_POSIX")]"
a root >/dev/null 2>&1 || true; sleep 3; a wait-for-device >/dev/null 2>&1 || true
d "su 0 pkill -f uiautomator 2>/dev/null; svc power stayon true" >/dev/null 2>&1 || true; d "input keyevent 224" >/dev/null; sleep 0.5; d "wm dismiss-keyguard" >/dev/null 2>&1 || true
# --- CA 注入（zygote/init ns）+ DNAT + 本地端点 ---
d "su 0 rm -rf /data/local/tmp/qa_cacerts; mkdir -p /data/local/tmp/qa_cacerts; cp /apex/com.android.conscrypt/cacerts/* /data/local/tmp/qa_cacerts/"
a push "$TLSW/d8e7b627.0" /data/local/tmp/qa_cacerts/d8e7b627.0 >/dev/null 2>&1
ZY=$(d "pidof zygote64" | tr -d '\r')
d "su 0 sh -c 'nsenter -t $ZY -m -- mount -o bind /data/local/tmp/qa_cacerts /apex/com.android.conscrypt/cacerts; nsenter -t $ZY -m -- mount -o bind /data/local/tmp/qa_cacerts /system/etc/security/cacerts; nsenter -t 1 -m -- mount -o bind /data/local/tmp/qa_cacerts /apex/com.android.conscrypt/cacerts; nsenter -t 1 -m -- mount -o bind /data/local/tmp/qa_cacerts /system/etc/security/cacerts'"
d "su 0 iptables -t nat -D OUTPUT -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:$PORT 2>/dev/null; su 0 iptables -t nat -A OUTPUT -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:$PORT"
start_server
push_out "  ca_in_zygote=$(d "su 0 sh -c 'nsenter -t $ZY -m -- ls /apex/com.android.conscrypt/cacerts | wc -l'" | tr -d '\r') iptables=[$(d 'su 0 iptables -t nat -L OUTPUT -n' | tr '\n' ' ' | cut -c1-120)]"

# ---------- U1/U3-1 自动检查 + 弹窗 ----------
push_out "== U1/U3-1 auto check on cold launch"
set_mode good; d "am force-stop com.ciyi.app" >/dev/null; sleep 1; d "su 0 rm -f $DATA/shared_prefs/ciyi_updates.xml"; d "logcat -c" >/dev/null 2>&1 || true
T0=$(d 'date +%s%3N' | tr -d '\r'); N0=$(srvn); d "am start -n com.ciyi.app/.MainActivity" >/dev/null
push_out "  dialog=$(wait_text '发现新版本' 30)"; sleep 0.4; ui_dump >/dev/null; save "$W/u1-auto-dialog" >/dev/null
node "$ASTW" dialog "$OUTW/ws6/u1-auto-dialog.nodes.txt" --ver "${VN:-1.29.1}" --code "${VC:-91}" 2>&1 | tee -a "$LOG"
pull_prefs; node "$ASTW" prefs "$OUTW/ws6/ciyi_updates.xml" --enabled 1 --last-attempt-after "$T0" 2>&1 | tee -a "$LOG"
push_out "  server: $(srvdiff $N0)"
# ---------- U7 下载 → ReadyToInstall ----------
push_out "== U7 download -> ReadyToInstall"
xy=$(pick '立即更新' '' ''); push_out "  立即更新 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null
push_out "  ready=$(wait_text '继续安装' 40)"; sleep 0.4; ui_dump >/dev/null; save "$W/u7-ready" >/dev/null
pull_prefs; node "$ASTW" prefs "$OUTW/ws6/ciyi_updates.xml" --pending "${VC:-91}" 2>&1 | tee -a "$LOG"
save_cache; node "$ASTW" no-part "$OUTW/ws6/cache-updates.txt" --expect-apk update- 2>&1 | tee -a "$LOG"; push_out "  cache: $(cache_ls)"
# ---------- U10 未知来源引导/续装（91 有权限声明；未授权时）----------
push_out "== U10 continueInstall（91：未授权→引导；授权→安装器）"
d "cmd appops set com.ciyi.app REQUEST_INSTALL_PACKAGES ignore" >/dev/null 2>&1 || true
xy=$(pick '继续安装' '' ''); push_out "  继续安装 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.6; dismiss_anr >/dev/null 2>&1 || true; ui_dump >/dev/null; save "$W/u10-gate" >/dev/null
push_out "  gate focus=[$(d 'dumpsys window | grep -m1 mCurrentFocus' | cut -c1-100)] nodes=[$(grep -E '未知来源|安装未知|允许|词忆' "$W/u10-gate.nodes.txt" | head -5 | cut -c1-80 | tr '\n' ' ')]"
d "cmd appops set com.ciyi.app REQUEST_INSTALL_PACKAGES allow" >/dev/null 2>&1 || true
a shell input keyevent 4 >/dev/null 2>&1; sleep 2.2; dismiss_anr >/dev/null 2>&1 || true; ui_dump >/dev/null; save "$W/u10-installer" >/dev/null
push_out "  after return focus=[$(d 'dumpsys window | grep -m1 mCurrentFocus' | cut -c1-100)] nodes=[$(grep -E '安装|更新|继续安装|已打开' "$W/u10-installer.nodes.txt" | head -5 | cut -c1-80 | tr '\n' ' ')]"
a shell input keyevent 4 >/dev/null 2>&1; sleep 1.0; ui_dump >/dev/null
# ---------- U6 取消（slow）----------
push_out "== U6 cancel slow download"
set_mode slow; d "am force-stop com.ciyi.app" >/dev/null; sleep 1; d "su 0 rm -f $DATA/shared_prefs/ciyi_updates.xml"; d "logcat -c" >/dev/null 2>&1 || true
N1=$(srvn); d "am start -n com.ciyi.app/.MainActivity" >/dev/null; push_out "  dialog=$(wait_text '发现新版本' 25)"; ui_dump >/dev/null
xy=$(pick '立即更新' '' ''); push_out "  立即更新 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 3.4; ui_dump >/dev/null; save "$W/u6-downloading" >/dev/null
push_out "  progress=[$(grep -E '正在下载|取消' "$W/u6-downloading.nodes.txt" | head -3 | cut -c1-80 | tr '\n' ' ')]"
xy=$(pick '取消' '' ''); push_out "  取消 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 1.6; ui_dump >/dev/null; save "$W/u6-cancelled" >/dev/null
save_cache; node "$ASTW" no-part "$OUTW/ws6/cache-updates.txt" 2>&1 | tee -a "$LOG"; push_out "  after cancel: [$(grep -E '已取消|发现新版本|立即更新' "$W/u6-cancelled.nodes.txt" | head -3 | cut -c1-80 | tr '\n' ' ')] cache=$(cache_ls) server=$(srvdiff $N1)"
dismiss_dialog
# ---------- U5 uptodate + U5b unsupported + U8 badhash（设置卡）----------
push_out "== U5/U5b/U8 via settings card: open=$(open_update_card)"; sleep 0.3; ui_dump >/dev/null; save "$W/u1-card" >/dev/null
node "$ASTW" card "$OUTW/ws6/u1-card.nodes.txt" --copy-required 2>&1 | tee -a "$LOG"
set_mode uptodate; ui_dump >/dev/null; xy=$(pick '检查更新' '' ''); push_out "  [U5] 检查更新 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; push_out "  uptodate=$(wait_text '已是最新版本' 15)"
set_mode unsupported; ui_dump >/dev/null; xy=$(pick '检查更新' '' ''); [ -n "$xy" ] && a shell input tap $xy >/dev/null; push_out "  [U5b] unsupported=$(wait_text '当前系统版本不满足新版本要求' 15)"
set_mode badhash; ui_dump >/dev/null; xy=$(pick '检查更新' '' ''); [ -n "$xy" ] && a shell input tap $xy >/dev/null; push_out "  [U8] dialog=$(wait_text '发现新版本' 20)"; ui_dump >/dev/null
xy=$(pick '立即更新' '' ''); [ -n "$xy" ] && a shell input tap $xy >/dev/null
push_out "  [U8] badhash_msg=$(wait_text '校验失败' 30)"; ui_dump >/dev/null; save "$W/u8-badhash" >/dev/null
pull_prefs; node "$ASTW" prefs "$OUTW/ws6/ciyi_updates.xml" --pending-absent 2>&1 | tee -a "$LOG"; save_cache; node "$ASTW" no-part "$OUTW/ws6/cache-updates.txt" 2>&1 | tee -a "$LOG"
# ---------- U3-2 24h 节流 ----------
push_out "== U3-2 throttle"
set_mode good; d "am force-stop com.ciyi.app" >/dev/null; sleep 1; pull_prefs
N2=$(srvn); d "am start -n com.ciyi.app/.MainActivity" >/dev/null; sleep 11; ui_dump >/dev/null
push_out "  recent(last_attempt 近期): newRequests=$(( $(srvn) - N2 ))（期望 0） dialog=[$(grep -c '发现新版本' tmp/r1a-ui.xml || true)]"
d "am force-stop com.ciyi.app" >/dev/null; sleep 1; set_prefs_kv last_attempt_ms=1
T3=$(d 'date +%s%3N' | tr -d '\r'); N3=$(srvn); d "am start -n com.ciyi.app/.MainActivity" >/dev/null
push_out "  expired(last_attempt=1): dialog=$(wait_text '发现新版本' 25)"; pull_prefs; node "$ASTW" prefs "$OUTW/ws6/ciyi_updates.xml" --last-attempt-after "$T3" 2>&1 | tee -a "$LOG"; push_out "  server=$(srvdiff $N3)"
# ---------- U2 开关关=零网络 ----------
push_out "== U2 switch off"
d "am force-stop com.ciyi.app" >/dev/null; sleep 1; set_prefs_kv enabled=F last_attempt_ms=1
pull_prefs; node "$ASTW" prefs "$OUTW/ws6/ciyi_updates.xml" --enabled 0 2>&1 | tee -a "$LOG"
N4=$(srvn); d "logcat -c" >/dev/null 2>&1 || true; d "am start -n com.ciyi.app/.MainActivity" >/dev/null; sleep 11; ui_dump >/dev/null; save "$W/u2-switch-off" >/dev/null
push_out "  switch off: newRequests=$(( $(srvn) - N4 ))（期望 0） dialog=[$(grep -c '发现新版本' "$W/u2-switch-off.nodes.txt" || true)] feed=[$(grep -m1 '单词卡片' "$W/u2-switch-off.nodes.txt" | cut -c1-50)]"
d "am force-stop com.ciyi.app" >/dev/null; sleep 0.8; set_prefs_kv enabled=T
push_out "  END appfatal=$(appfatal) pid=$(d pidof com.ciyi.app)"
push_out "===== WS6/A 91 audit done $(date '+%F %T') ====="
