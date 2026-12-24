#!/usr/bin/env bash
# F-88-1 复验矩阵（出件即跑）：用法 bash tools/f881-matrix.sh <输出子目录，相对 sim-20261220，如 R1-c-89/f881>
# 覆盖：860/900/760 + 横幅（首屏可见/不叠字/单行 ellipsis/上滑达 chips）→ 采纳/忽略去横幅回位（词头/释义可读）
#       + 回归：横屏 2340×1080+横幅 / 默认 1080×2340+横幅 / 短屏 860 无横幅（基线数据）
set -u
ROOT="${QA_ROOT:-/a/projects/ciyi_qa_work/sim-20261220}"
. "$ROOT/tools/r1a-lib.sh"
ROOTW="${QA_ROOT_W:-A:/projects/ciyi_qa_work/sim-20261220}"
REL="${1:-f881-run}"; W="$ROOT/$REL"; export W; mkdir -p "$W"
LOG="$W/f881.log"; : > "$LOG"; CHK="$W/f881-checks.txt"; : > "$CHK"
AST="$(cd "$(dirname "$0")" && pwd -W)/f881-assert.cjs"
UG=$(d "su 0 stat -c '%u:%g' $DATA" | tr -d '\r')
TOT=0; FAILS=0
say "===== F-88-1 matrix $REL $(date '+%F %T') ver=[$(d 'dumpsys package com.ciyi.app | grep -E "versionCode|versionName"' | tr '\n' ' ')] apk=$(d "su 0 sha256sum \$(pm path com.ciyi.app | sed 's/^package://')" | awk '{print $1}') uid=$UG"
# 先唤醒并保持常亮（空闲后设备休眠会导致黑屏/无焦点，本轮试跑教训）
d "svc power stayon true" >/dev/null 2>&1 || true
d "input keyevent 224" >/dev/null; sleep 1; d "wm dismiss-keyguard" >/dev/null 2>&1 || true
say "screen: wakefulness=[$(d 'dumpsys power | grep -m1 -o "mWakefulness=[A-Za-z]*"')]"
card() { grep -m1 -o '单词卡片[^"]*' "$UIXML" 2>/dev/null | head -1; }
inject_t11r() {
  d "am force-stop com.ciyi.app" >/dev/null; sleep 1
  a push "$ROOTW/T11-R/fixture/ciyi-fixture.db" /data/local/tmp/qa_t11r.db >/dev/null 2>&1
  a push "$ROOTW/T11-R/fixture/prefs-fixture.xml" /data/local/tmp/qa_t11r_prefs.xml >/dev/null 2>&1
  d "su 0 cp /data/local/tmp/qa_t11r.db $DATA/databases/ciyi.db"; d "su 0 rm -f $DATA/databases/ciyi.db-wal $DATA/databases/ciyi.db-shm"
  d "su 0 chown $UG $DATA/databases/ciyi.db"; d "su 0 chmod 660 $DATA/databases/ciyi.db"; d "su 0 restorecon $DATA/databases/ciyi.db" || true
  d "su 0 cp /data/local/tmp/qa_t11r_prefs.xml $DATA/shared_prefs/ciyi_prefs.xml"; d "su 0 chown $UG $DATA/shared_prefs/ciyi_prefs.xml"; d "su 0 chmod 660 $DATA/shared_prefs/ciyi_prefs.xml"; d "su 0 restorecon $DATA/shared_prefs/ciyi_prefs.xml" || true
  d "su 0 rm -f /data/local/tmp/qa_t11r.db /data/local/tmp/qa_t11r_prefs.xml"
}
wait_banner() { local i; for i in $(seq 1 14); do sleep 1; dismiss_anr >/dev/null 2>&1 || true; ui_dump; grep -q '每日队列自适应建议' "$UIXML" 2>/dev/null && return 0; done; return 1; }
cfg() { case "$1" in
  short860) d "wm size 1080x860" >/dev/null; d "wm density reset" >/dev/null; d "settings put system accelerometer_rotation 1" >/dev/null; d "settings put system user_rotation 0" >/dev/null ;;
  short900) d "wm size 1080x900" >/dev/null ;;
  short760) d "wm size 1080x760" >/dev/null ;;
  landscape) d "wm size reset" >/dev/null; d "wm density reset" >/dev/null; d "settings put system accelerometer_rotation 0" >/dev/null; d "settings put system user_rotation 1" >/dev/null ;;
  default) d "wm size reset" >/dev/null; d "wm density reset" >/dev/null; d "settings put system accelerometer_rotation 1" >/dev/null; d "settings put system user_rotation 0" >/dev/null ;;
esac; sleep 1.2; }
chk() { # chk <nodes-posix> <case> <label>
  local nw="${1/\/a\//A:/}" out rc
  out=$(node "$AST" "$nw" "$2" 2>&1); rc=$?
  { echo "### [$3] case=$2 file=$(basename "$1")"; echo "$out"; } >> "$CHK"
  TOT=$((TOT+1))
  if [ "$rc" -eq 0 ]; then say "PASS $3 ($2)"; else FAILS=$((FAILS+1)); say "FAIL $3 ($2)"; echo "$out" | grep '^FAIL' | tee -a "$LOG"; fi
}

# ============ A. 短屏 860/900/760 + 横幅：首屏 / 上滑达 chips / 采纳+忽略回位 ============
for H in 860 900 760; do
  say "===== [$H] + banner initial / scroll-chips / dismiss ====="
  cfg "short$H"; inject_t11r; launch_feed >/dev/null; wait_banner || say "  (banner not seen at $H)"
  save "$W/i$H-init" >/dev/null
  chk "$W/i$H-init.nodes.txt" init "i$H-init"
  # 滚动盒内上滑直到 熟词 可见（起点 y=H-250，止点 y=H-430）
  found=0
  for i in $(seq 1 12); do
    ui_dump; xy=$(ui_center '熟词' || true); if [ -n "$xy" ]; then found=$i; break; fi
    a shell input swipe 540 $((H-250)) 540 $((H-430)) 300 >/dev/null; sleep 0.8
  done
  save "$W/i$H-chips" >/dev/null
  TOT=$((TOT+1)); if [ "$found" != "0" ]; then say "PASS i$H-chips-reachable (swipes=$found)"; else FAILS=$((FAILS+1)); say "FAIL i$H-chips-reachable (not reached in 12 swipes)"; fi
  ui_dump; xy=$(ui_center '熟词' || true); if [ -n "$xy" ]; then a shell input tap $xy >/dev/null; sleep 0.8; ui_dump; save "$W/i$H-chips-tapped" >/dev/null; say "  tapped 熟词 [$xy]"; else say "  (熟词 not visible; skip tap)"; fi
  # 采纳
  inject_t11r; launch_feed >/dev/null; wait_banner || say "  (banner not seen)"; xy=$(ui_center '采纳' || true); say "  tap 采纳 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.6; ui_dump; save "$W/d$H-accept" >/dev/null
  chk "$W/d$H-accept.nodes.txt" dismiss "d$H-accept"
  # 去横幅回位后：盒内上滑确认档位可达（89 修复后 900/760 为 tight 单滚动列，chips 可在首屏折叠下方）
  dfnd=0
  for i in $(seq 1 10); do
    ui_dump; xy=$(ui_center '熟词' || true); if [ -n "$xy" ]; then dfnd=$i; break; fi
    a shell input swipe 540 $((H-250)) 540 $((H-430)) 300 >/dev/null; sleep 0.8
  done
  save "$W/d$H-accept-chips" >/dev/null
  TOT=$((TOT+1)); if [ "$dfnd" != "0" ]; then say "PASS d$H-dismiss-chips-reachable (swipes=$dfnd)"; else FAILS=$((FAILS+1)); say "FAIL d$H-dismiss-chips-reachable (not reached in 10 swipes)"; fi
  # 忽略
  inject_t11r; launch_feed >/dev/null; wait_banner || say "  (banner not seen)"; xy=$(ui_center '忽略' || true); say "  tap 忽略 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.6; ui_dump; save "$W/d$H-ignore" >/dev/null
  chk "$W/d$H-ignore.nodes.txt" dismiss "d$H-ignore"
done

# ============ B. 回归：横屏 2340×1080 / 默认 1080×2340 / 短屏 860 无横幅 ============
say "===== regression landscape 2340x1080 + banner ====="
cfg landscape; inject_t11r; launch_feed >/dev/null; wait_banner || say "  (banner not seen)"; save "$W/reg-landscape" >/dev/null
chk "$W/reg-landscape.nodes.txt" land "reg-landscape"
say "===== regression default 1080x2340 + banner ====="
cfg default; inject_t11r; launch_feed >/dev/null; wait_banner || say "  (banner not seen)"; save "$W/reg-default" >/dev/null
chk "$W/reg-default.nodes.txt" default "reg-default"
say "===== regression short 860 no-banner (RV-85 baseline data) ====="
cfg short860
d "am force-stop com.ciyi.app" >/dev/null; sleep 1
a exec-in "su 0 sh -c 'cd $DATA && rm -rf databases shared_prefs files/backups && tar -xf - && mkdir -p files'" < "$ROOT/RV-85/base.tar"
d "su 0 chown -R $UG $DATA/databases $DATA/shared_prefs $DATA/files"; d "su 0 restorecon -R $DATA" || true
launch_feed >/dev/null; ui_dump; save "$W/reg-860-nobanner" >/dev/null
chk "$W/reg-860-nobanner.nodes.txt" nobanner "reg-860-nobanner"

# ============ 汇总 + 配置复原 ============
cfg default; d "am force-stop com.ciyi.app" >/dev/null
d "svc power stayon false" >/dev/null 2>&1 || true
say "fatal=$(d 'logcat -d' | grep -c 'FATAL EXCEPTION' || true) anr=$(d 'logcat -d' | grep -c 'ANR in com.ciyi.app' || true)"
say "===== F-88-1 matrix result: TOTAL=$TOT FAILS=$FAILS ====="
[ "$FAILS" -eq 0 ]
