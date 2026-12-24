#!/usr/bin/env bash
# A11Y-01 实色抽页一键采集（P1–P5；89 复验/任意已装版本；需 adb root + 基线数据；跑后由独立 wrapup 还原基线/finalize）
# 用法: bash tools/qa/a11y-pages-capture.sh <输出子目录，相对 QA_ROOT，如 R1-c-89>
# 产出: $QA_ROOT/<out>/a11y/page-{p1..p5}-*.{nodes.txt,png,xml} + a11y-pages.log
#   对照 88 旧态: $QA_ROOT/R1-c-prep-20261223/oldstate-88/（P1=05、P2=03、P3=06、P4=01/02）
set -u
ROOT="${QA_ROOT:-/a/projects/ciyi_qa_work/sim-20261220}"
ROOTW="${QA_ROOT_W:-A:/projects/ciyi_qa_work/sim-20261220}"
. "$ROOT/tools/r1a-lib.sh"
SELF_W="$(cd "$(dirname "$0")" && pwd -W)"
OUTREL="${1:-R1-c-89}"
W="$ROOT/$OUTREL/a11y"; export W; mkdir -p "$W"; LOG="$W/a11y-pages.log"; : > "$LOG"
PKW="$ROOTW/tools/r1b87-pick.cjs"
UG=$(d "su 0 stat -c '%u:%g' $DATA" | tr -d '\r')
say "===== a11y pages capture $(date '+%F %T') ver=[$(d 'dumpsys package com.ciyi.app | grep -E "versionCode|versionName"' | tr '\n' ' ')] apk=$(d "su 0 sha256sum \$(pm path com.ciyi.app | sed 's/^package://')" | awk '{print $1}')"
d "svc power stayon true" >/dev/null 2>&1 || true; d "input keyevent 224" >/dev/null; sleep 1; d "wm dismiss-keyguard" >/dev/null 2>&1 || true
d "wm size reset" >/dev/null; d "wm density reset" >/dev/null; d "settings put system accelerometer_rotation 1" >/dev/null; d "settings put system user_rotation 0" >/dev/null; d "settings put system font_scale 1.0" >/dev/null
pk() { node "$PKW" "$UIXMLW" "$1" "${2:-EditText}" "${3:---contains}" "${4:-0}" 2>/dev/null; }
card() { grep -m1 -o '单词卡片[^"]*' "$UIXML" 2>/dev/null | head -1; }
ensure_feed() { # 确保处于刷卡 feed（若在拼写模式/其它页则切回）
  local i xy
  for i in $(seq 1 10); do
    ui_dump
    grep -q '单词卡片' "$UIXML" 2>/dev/null && return 0
    if grep -q '键盘测试\|拼写练习' "$UIXML" 2>/dev/null; then
      xy=$(ui_center '刷卡' || true); [ -n "$xy" ] && { a shell input tap $xy >/dev/null; sleep 1.2; continue; }
    fi
    a shell input keyevent 4 >/dev/null 2>&1; sleep 0.8
  done
  return 1
}
d "logcat -c" >/dev/null 2>&1 || true

# ---------- P4 FaintHint（feed 背/正） ----------
say "== P4 hint back/front"
launch_feed >/dev/null; save "$W/page-p4-hint-back" >/dev/null
say "  p4-back: hint=[$(grep -o -E '[^"]*(轻点选档位 · 上滑提交 · 右滑回正面)[^"]*' "$W/page-p4-hint-back.nodes.txt" | head -1)]"
a shell input swipe 200 1300 900 1300 220 >/dev/null; sleep 1.0; save "$W/page-p4-hint-front" >/dev/null
say "  p4-front: hint=[$(grep -o -E '[^"]*(上滑提交 · 轻点选档位 · 左滑翻面 · 右滑开抽屉)[^"]*' "$W/page-p4-hint-front.nodes.txt" | head -1)]"

# ---------- P2 统计布局编辑（禁用箭头） ----------
say "== P2 stats layout editor"
xy=$(ui_center '学习统计' || true); say "  tap 学习统计 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.0; dismiss_anr >/dev/null 2>&1 || true; ui_dump
xy=$(ui_center '自定义' || true); say "  tap 自定义 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 1.8; ui_dump
save "$W/page-p2-stats-layout" >/dev/null
say "  p2: 自定义统计=$(grep -c '自定义统计' "$W/page-p2-stats-layout.nodes.txt" || true) 上移=$(grep -c '上移' "$W/page-p2-stats-layout.nodes.txt" || true) 下移=$(grep -c '下移' "$W/page-p2-stats-layout.nodes.txt" || true)"
node "$SELF_W/r1c-assert.cjs" a11y03 "$ROOTW/$OUTREL/a11y/page-p2-stats-layout.nodes.txt" --labels 上移今日,下移今日,下移里程碑 | tee -a "$LOG"

# ---------- P1 提醒星期 sheet（禁用 ChoiceChip） ----------
say "== P1 reminder days sheet"
launch_feed >/dev/null; tapn '打开词库与设置' >/dev/null 2>&1 || true; sleep 1.8; ui_dump
xy=$(pk '设置'); say "  drawer 设置 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.0; ui_dump
for i in $(seq 1 16); do ui_dump; grep -q '本地提醒分组' "$UIXML" && break; a shell input swipe 540 1750 540 600 250 >/dev/null; sleep 0.7; done
xy=$(pk '本地提醒分组'); say "  tap 本地提醒分组 [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 1.3; ui_dump
for i in $(seq 1 4); do ui_dump; grep -q '星期' "$UIXML" && break; a shell input swipe 540 1700 540 900 250 >/dev/null; sleep 0.7; done
xy=$(pk '星期'); say "  tap 星期 row [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 1.5; ui_dump
save "$W/page-p1-reminder-sheet" >/dev/null
say "  p1 sheet: 至少选择一天=$(grep -c '至少选择一天' "$W/page-p1-reminder-sheet.nodes.txt" || true) labels=$(grep -o -E '^"周[一二三四五六日]"' "$W/page-p1-reminder-sheet.nodes.txt" | tr '\n' ' ')"
if [ "$(grep -c '至少选择一天' "$W/page-p1-reminder-sheet.nodes.txt" || true)" != "0" ]; then
  for dd in 周一 周二 周三 周四 周五 周六; do
    xy=$(node "$PKW" "$UIXMLW" "$dd" '' '' 0 2>/dev/null)
    if [ -n "$xy" ]; then a shell input tap $xy >/dev/null; sleep 0.42; ui_dump; fi
  done
  save "$W/page-p1-reminder-one-day-left" >/dev/null
  say "  p1 left: $(grep -E '^"周[一二三四五六日]"' "$W/page-p1-reminder-one-day-left.nodes.txt" | cut -c1-90 | tr '\n' ' ')"
  xy=$(ui_center '取消' || true); [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 0.9; ui_dump
else say "  p1 WARN: sheet 未打开（节点缺 至少选择一天）"; fi

# ---------- P3 拼写键盘空输入（检查键禁用） ----------
say "== P3 spell keypad (empty input)"
a push "$ROOTW/R1-b-86/fixture-kbd/ciyi.db" /data/local/tmp/qa_kbd.db >/dev/null 2>&1
a push "$ROOTW/R1-b-86/fixture-kbd/prefs-base.xml" /data/local/tmp/qa_kbd_prefs.xml >/dev/null 2>&1
d "am force-stop com.ciyi.app" >/dev/null; sleep 1
d "su 0 cp /data/local/tmp/qa_kbd.db $DATA/databases/ciyi.db"; d "su 0 rm -f $DATA/databases/ciyi.db-wal $DATA/databases/ciyi.db-shm"
d "su 0 chown $UG $DATA/databases/ciyi.db"; d "su 0 chmod 660 $DATA/databases/ciyi.db"; d "su 0 restorecon $DATA/databases/ciyi.db" || true
d "su 0 cp /data/local/tmp/qa_kbd_prefs.xml $DATA/shared_prefs/ciyi_prefs.xml"; d "su 0 chown $UG $DATA/shared_prefs/ciyi_prefs.xml"; d "su 0 chmod 660 $DATA/shared_prefs/ciyi_prefs.xml"; d "su 0 restorecon $DATA/shared_prefs/ciyi_prefs.xml" || true
d "su 0 rm -f /data/local/tmp/qa_kbd.db /data/local/tmp/qa_kbd_prefs.xml"
printf "INSERT OR REPLACE INTO study_resume(scope,state) VALUES('spell/7/-1/true/true','{\"key\":\"0a880000-0000-4000-8000-000000000088\",\"words\":[[910001,7]],\"index\":0,\"input\":\"\",\"checked\":false,\"correct\":false,\"revealed\":false,\"attempt\":0,\"errors\":[],\"elapsedMs\":0,\"summary\":false}');\n" > "$W/spell-a11y.sql"
a push "$ROOTW/$OUTREL/a11y/spell-a11y.sql" /data/local/tmp/qa_spell.sql >/dev/null 2>&1
d "su 0 sqlite3 $DATA/databases/ciyi.db < /data/local/tmp/qa_spell.sql"; d "su 0 rm -f /data/local/tmp/qa_spell.sql"
SR=$(d "su 0 sqlite3 -readonly $DATA/databases/ciyi.db 'SELECT COALESCE(group_concat(scope),\"-\") FROM study_resume;'" | tr '\n' ' ')
say "  spell resume rows=[$SR]"
d "am start -n com.ciyi.app/.MainActivity" >/dev/null
for i in $(seq 1 20); do sleep 1; dismiss_anr >/dev/null 2>&1 || true; ui_dump; grep -q 'content-desc="字母 ' "$UIXML" 2>/dev/null && break; grep -q '打开词库与设置' "$UIXML" 2>/dev/null && { ensure_feed >/dev/null 2>&1 || true; tapn '打开词库与设置' >/dev/null 2>&1 || true; sleep 1.4; ui_dump; for j in 1 2 3 4 5; do grep -q '拼写练习' "$UIXML" && break; a shell input swipe 540 1750 540 650 250 >/dev/null 2>&1; sleep 0.7; ui_dump; done; xy=$(ui_center '拼写练习' || true); [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 2.2; for i in $(seq 1 8); do sleep 1; ui_dump; grep -q 'content-desc="字母 ' "$UIXML" 2>/dev/null && break; done; break; }; done
save "$W/page-p3-spell-empty" >/dev/null
say "  p3: keys=$(grep -c '"字母 ' "$W/page-p3-spell-empty.nodes.txt" || true) 检查=[$(grep -E '^"检查" \|' "$W/page-p3-spell-empty.nodes.txt" | head -1 | cut -c1-90)]"
if [ "$(grep -c '"字母 ' "$W/page-p3-spell-empty.nodes.txt" || true)" != "0" ]; then
  xy=$(node "$PKW" "$UIXMLW" '字母 q' '' '' 0 2>/dev/null); say "  p3 tap 字母 q [$xy]"; [ -n "$xy" ] && a shell input tap $xy >/dev/null; sleep 0.7; ui_dump; save "$W/page-p3-spell-typed" >/dev/null
  say "  p3 typed: 检查=[$(grep -E '^"检查" \|' "$W/page-p3-spell-typed.nodes.txt" | head -1 | cut -c1-90)]"
fi

# ---------- P5 浅色主题对照（恢复基线 → prefs 切 LIGHT → feed 背） ----------
say "== P5 light theme (feed back)"
d "am force-stop com.ciyi.app" >/dev/null; sleep 1
a exec-in "su 0 sh -c 'cd $DATA && rm -rf databases shared_prefs files/backups && tar -xf - && mkdir -p files'" < "$ROOT/RV-85/base.tar"
d "su 0 chown -R $UG $DATA/databases $DATA/shared_prefs $DATA/files"; d "su 0 restorecon -R $DATA" || true
P="$DATA/shared_prefs/ciyi_prefs.xml"
d "su 0 sed -i -E 's|theme_mode\">[A-Za-z]+<|theme_mode\">LIGHT<|' $P"
say "  prefs theme now: $(d "su 0 grep -o -E 'theme_mode\">[A-Za-z]+' $P | head -1")"
d "am force-stop com.ciyi.app" >/dev/null; sleep 1; launch_feed >/dev/null; ensure_feed >/dev/null 2>&1 || true; save "$W/page-p5-light-feed" >/dev/null
say "  p5 feed card=[$(card)]"
# 复原基线（DARK）
d "am force-stop com.ciyi.app" >/dev/null; sleep 1
a exec-in "su 0 sh -c 'cd $DATA && rm -rf databases shared_prefs files/backups && tar -xf - && mkdir -p files'" < "$ROOT/RV-85/base.tar"
d "su 0 chown -R $UG $DATA/databases $DATA/shared_prefs $DATA/files"; d "su 0 restorecon -R $DATA" || true
say "  prefs restored: $(d "su 0 grep -o -E 'theme_mode\">[A-Za-z]+' $P | head -1")"

say "fatal=$(d 'logcat -d' | grep -c 'FATAL EXCEPTION' || true) anr=$(d 'logcat -d' | grep -c 'ANR in com.ciyi.app' || true)"
d "svc power stayon false" >/dev/null 2>&1 || true
say "===== a11y pages capture done $(date '+%F %T') ====="
