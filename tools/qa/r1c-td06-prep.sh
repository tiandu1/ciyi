#!/usr/bin/env bash
# TD-06 夹具 A 构建（设备端，89 复验用）：基线还原 → 造可辨识状态 → 快照
#   状态：system 卡 手动回忆×1 + 熟词提交 + 下一卡提交；word_tags: system:qatag；card_folders: 默认夹 + qafolder；folder_items: 1 条
# 用法: bash tools/qa/r1c-td06-prep.sh [输出子目录，默认 R1-c-89/td06-prep]
set -u
ROOT="${QA_ROOT:-/a/projects/ciyi_qa_work/sim-20261220}"
. "$ROOT/tools/r1a-lib.sh"
ROOTW="${QA_ROOT_W:-A:/projects/ciyi_qa_work/sim-20261220}"
. "$(cd "$(dirname "$0")" && pwd)/r1c-td06-lib.sh"
SELF_W="$(cd "$(dirname "$0")" && pwd -W)"
W="$ROOT/${1:-R1-c-89/td06-prep}"; export W; mkdir -p "$W"; LOG="$W/td06-prep.log"; : > "$LOG"
PKW="$ROOTW/tools/r1b87-pick.cjs"
pick() { node "$PKW" "$UIXMLW" "$1" "${2:-EditText}" "${3:-}" "${4:-0}" 2>/dev/null; }
tapxy() { [ -n "${1:-}" ] && a shell input tap $1 >/dev/null; }
imeshown() { d "dumpsys input_method | grep -m1 mInputShown" | grep -q 'mInputShown=true' && echo yes || echo no; }
hide_ime() { if [ "$(imeshown)" = yes ]; then a shell input keyevent 4 >/dev/null; sleep 0.8; ui_dump; fi; }
cardnow() { grep -m1 -o '单词卡片[^"]*' "$UIXML" 2>/dev/null | head -1; }
say "===== TD-06 prep $(date '+%F %T') ver=[$(d 'dumpsys package com.ciyi.app | grep -E "versionCode|versionName"' | tr '\n' ' ')] uid=$(d "su 0 stat -c '%u:%g' $DATA" | tr -d '\r')"
d "wm size reset" >/dev/null; d "wm density reset" >/dev/null; d "settings put system accelerometer_rotation 1" >/dev/null; d "settings put system user_rotation 0" >/dev/null; d "settings put system font_scale 1.0" >/dev/null
d "svc power stayon true" >/dev/null 2>&1 || true; d "input keyevent 224" >/dev/null; sleep 1; d "wm dismiss-keyguard" >/dev/null 2>&1 || true
say "restore baseline: $(td_restore_base "$ROOT/RV-85/base.tar" "$ROOT/RV-85/base-files.sha256")"
td_snapshot "$W/snapshot-before.txt"
d "logcat -c" >/dev/null 2>&1 || true
launch_feed >/dev/null; save "$W/00-feed" >/dev/null; say "feed card=[$(cardnow)]"

# 1) 背面 system：手动回忆 ×1（多义卡）
ui_dump; if ! echo "$(cardnow)" | grep -q '背面'; then a shell input swipe 900 1300 200 1300 220 >/dev/null; sleep 1.0; ui_dump; fi
xy=$(ui_center '标记回忆' || true); say "  标记回忆 [$xy]"; tapxy "$xy"; sleep 1.3; ui_dump; save "$W/01-mark-recall" >/dev/null
say "  after mark: manual=$(q "SELECT COUNT(*) FROM sense_recall_events WHERE source='MANUAL';")"

# 2) 提交 2 张卡（熟词 + 上滑；首滑偶发未翻页 → 按 progress 变化重试至多 3 次/张）
for k in 1 2; do
  local_ok=0
  for try in 1 2 3; do
    before=$(q 'SELECT COUNT(*) FROM progress;')
    ui_dump
    if ! echo "$(cardnow)" | grep -q '背面'; then a shell input swipe 900 1300 200 1300 220 >/dev/null; sleep 1.0; ui_dump; fi
    xy=$(ui_center '熟词' || true); say "  submit$k try$try card=[$(cardnow)] 熟词[$xy]"; tapxy "$xy"; sleep 0.7
    a shell input swipe 540 1500 540 600 240 >/dev/null; sleep 2.0; ui_dump
    after=$(q 'SELECT COUNT(*) FROM progress;')
    if [ "$after" != "$before" ]; then local_ok=1; save "$W/02-submit$k" >/dev/null; say "  submit$k -> ok card=[$(cardnow)] progress=$after review_log=$(q 'SELECT COUNT(*) FROM review_log;')"; break; fi
  done
  [ "$local_ok" = 1 ] || say "  submit$k -> WARN 未提交成功（progress 未增）"
done

# 3) 详情 system：加标签 qatag（先回 feed 再冷启，避免页面栈残留）
launch_feed >/dev/null; tapn '搜索词条' >/dev/null 2>&1 || true; sleep 1.5; ui_dump
EB=$(grep -o '<node[^>]*EditText[^>]*>' "$UIXML" | head -1 | grep -o -E '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | sed 's/\]\[/ /; s/[][]//g; s/,/ /g')
if [ -n "$EB" ]; then set -- $EB; tapxy "$(( ($1+$3)/2 )) $(( ($2+$4)/2 ))"; sleep 0.5; fi
d "input text system"; sleep 1.3; ui_dump
xy=$(pick 'system' 'EditText' '' 400); say "  pick result [$xy]"; tapxy "$xy"; sleep 2.2; dismiss_anr >/dev/null 2>&1 || true; ui_dump
find_btn() { local i xy y; for i in $(seq 1 12); do ui_dump; xy=$(ui_center "$1" || true); if [ -n "$xy" ]; then y=${xy#* }; if [ "$y" -ge 250 ] && [ "$y" -le 2050 ]; then echo "$xy"; return 0; elif [ "$y" -gt 2050 ]; then a shell input swipe 540 1750 540 1150 250 >/dev/null 2>&1; else a shell input swipe 540 1150 540 1750 250 >/dev/null 2>&1; fi; else a shell input swipe 540 1750 540 1150 250 >/dev/null 2>&1; fi; sleep 0.55; done; return 1; }
type_into_edit() {
  local v="$1" eb
  ui_dump; eb=$(grep -o '<node[^>]*EditText[^>]*>' "$UIXML" | head -1 | grep -o -E '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | sed 's/\]\[/ /; s/[][]//g; s/,/ /g')
  if [ -n "$eb" ]; then set -- $eb; a shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )) >/dev/null; sleep 0.6; fi
  d "input text $v"; sleep 0.9; ui_dump; hide_ime
}
B=$(find_btn '添加标签' || true); say "  添加标签 [$B]"; set -- $B; tapxy "${1:-} ${2:-}"; sleep 1.0
type_into_edit qatag
AB=$(pick '添加' 'EditText' '' 0); say "  添加 [$AB]"; tapxy "$AB"; sleep 1.5; ui_dump; save "$W/03-tag-added" >/dev/null
say "  after tag: word_tags=$(q 'SELECT COUNT(*) FROM word_tags;')"

# 4) 抽屉 → 卡片夹 → 新建 qafolder
back_to_feed >/dev/null; tapn '打开词库与设置' >/dev/null 2>&1 || true; sleep 1.4; ui_dump
for i in 1 2 3 4 5; do ui_dump; grep -q '卡片夹' "$UIXML" && break; a shell input swipe 540 1750 540 650 250 >/dev/null; sleep 0.7; done
xy=$(pick '卡片夹' '' '' 0); [ -z "$xy" ] && xy=$(ui_center '卡片夹' || true); say "  tap 卡片夹 [$xy]"; tapxy "$xy"; sleep 1.8; dismiss_anr >/dev/null 2>&1 || true; ui_dump
xy=$(ui_center '新建卡片夹' || true); say "  tap 新建卡片夹 [$xy]"; tapxy "$xy"; sleep 1.0; ui_dump
type_into_edit qafolder
xy=$(pick '确定' 'EditText' '' 0); say "  确定 [$xy]"; tapxy "$xy"; sleep 1.8; ui_dump; save "$W/04-folder-created" >/dev/null
say "  after createFolder: card_folders=$(q 'SELECT COUNT(*) FROM card_folders;') qafolder=$(grep -c 'qafolder' "$UIXML" || true)"
back_to_feed >/dev/null

# 5) 详情 system：放入卡片夹（首行）→ 完成（先冷启回 feed 再搜索）
launch_feed >/dev/null; tapn '搜索词条' >/dev/null 2>&1 || true; sleep 1.5; ui_dump
EB=$(grep -o '<node[^>]*EditText[^>]*>' "$UIXML" | head -1 | grep -o -E '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | sed 's/\]\[/ /; s/[][]//g; s/,/ /g')
if [ -n "$EB" ]; then set -- $EB; tapxy "$(( ($1+$3)/2 )) $(( ($2+$4)/2 ))"; sleep 0.5; fi
d "input text system"; sleep 1.3; ui_dump
xy=$(pick 'system' 'EditText' '' 400); say "  pick result [$xy]"; tapxy "$xy"; sleep 2.2; dismiss_anr >/dev/null 2>&1 || true; ui_dump
xy=$(ui_center '放入卡片夹' || true); [ -z "$xy" ] && xy=$(ui_center '已放入' || true); say "  bookmark chip [$xy]"; tapxy "$xy"; sleep 1.2; ui_dump; save "$W/05-folder-dialog" >/dev/null
FB=$(pick '放入卡片夹' 'EditText' '' 900); say "  dialog row 放入卡片夹 [$FB]"; tapxy "$FB"; sleep 1.5; ui_dump; save "$W/06-folder-added" >/dev/null
xy=$(pick '完成' 'EditText' '' 900); [ -z "$xy" ] && xy=$(ui_center '完成' || true); say "  完成 [$xy]"; tapxy "$xy"; sleep 0.9; ui_dump
say "  after addToFolder: folder_items=$(q 'SELECT COUNT(*) FROM folder_items;') folders=$(q 'SELECT COUNT(*) FROM card_folders;')"
back_to_feed >/dev/null

td_snapshot "$W/snapshot-fixtureA.txt"
say "fatal=$(d 'logcat -d' | grep -c 'FATAL EXCEPTION' || true) anr=$(d 'logcat -d' | grep -c 'ANR in com.ciyi.app' || true)"
say "fixtureA snapshot:"; sed 's/^/    /' "$W/snapshot-fixtureA.txt" | head -20 | tee -a "$LOG"
d "svc power stayon false" >/dev/null 2>&1 || true
say "===== TD-06 prep done $(date '+%F %T') ====="
