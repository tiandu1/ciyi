#!/usr/bin/env bash
# TD-06 公共库：DB/prefs 快照（计数 + 关键表内容 sha256 digest）与 restore 基线
# 用法: source tools/qa/r1c-td06-lib.sh（需先 source $QA_ROOT/tools/r1a-lib.sh，W/W_W 已设）
set -u
q() { d "su 0 sqlite3 -readonly $DATA/databases/ciyi.db \"$1\"" | tr -d '\r' | tr '\n' ' '; }
td_tables="banks bank_words lexicon progress review_log undo_stack word_tags sense_recall_events card_folders folder_items learning_events study_resume sense_tags"
td_digest() {
  local t out
  for t in $td_tables; do
    out=$(d "su 0 sh -c \"sqlite3 -readonly $DATA/databases/ciyi.db 'SELECT * FROM $t ORDER BY 1' 2>/dev/null | sha256sum\"" | awk '{print $1}')
    echo "  digest[$t]=$out"
  done
}
td_snapshot() { # td_snapshot <outfile>
  local f="$1"
  {
    echo "== TD-06 DB snapshot $(date '+%F %T') =="
    echo "  db_sha256=$(d "su 0 sha256sum $DATA/databases/ciyi.db" | awk '{print $1}')"
    echo "  prefs_sha256=$(d "su 0 sha256sum $DATA/shared_prefs/ciyi_prefs.xml" | awk '{print $1}')"
    echo "  banks=$(q 'SELECT COUNT(*) FROM banks;') bank_words=$(q 'SELECT COUNT(*) FROM bank_words;') lexicon=$(q 'SELECT COUNT(*) FROM lexicon;')"
    echo "  progress=$(q 'SELECT COUNT(*) FROM progress;') review_log=$(q 'SELECT COUNT(*) FROM review_log;') undo_stack=$(q 'SELECT COUNT(*) FROM undo_stack;')"
    echo "  word_tags=$(q 'SELECT COUNT(*) FROM word_tags;') sense_recall_events=$(q 'SELECT COUNT(*) FROM sense_recall_events;')"
    echo "  card_folders=$(q 'SELECT COUNT(*) FROM card_folders;') folder_items=$(q 'SELECT COUNT(*) FROM folder_items;')"
    echo "  learning_events=$(q 'SELECT COUNT(*) FROM learning_events;') learning_events_revoked=$(q 'SELECT COUNT(*) FROM learning_events WHERE revoked=1;')"
    echo "  study_resume=$(q 'SELECT COUNT(*) FROM study_resume;') sense_tags=$(q 'SELECT COUNT(*) FROM sense_tags;')"
    echo "  -- progress detail: $(q "SELECT group_concat(lexicon_id||':'||state||':'||last_grade||':'||reps||':'||lapses,' ') FROM (SELECT * FROM progress ORDER BY lexicon_id);")"
    echo "  -- review_log detail: $(q "SELECT group_concat(id||':'||lexicon_id||':'||grade,' ') FROM (SELECT * FROM review_log ORDER BY id);")"
    echo "  -- word_tags detail: $(q "SELECT group_concat(lexicon_id||':'||tag,' ') FROM (SELECT * FROM word_tags ORDER BY lexicon_id,tag);")"
    echo "  -- card_folders detail: $(q "SELECT group_concat(id||':'||name,' ') FROM (SELECT * FROM card_folders ORDER BY id);")"
    echo "  -- folder_items detail: $(q "SELECT group_concat(folder_id||':'||lexicon_id,' ') FROM (SELECT * FROM folder_items ORDER BY folder_id,lexicon_id);")"
    echo "  -- sense_recall_events detail: $(q "SELECT group_concat(lexicon_id||':'||source,' ') FROM (SELECT * FROM sense_recall_events ORDER BY 1,2);")"
    td_digest
  } > "$f" 2>&1
}
td_restore_base() { # td_restore_base <base.tar 路径> <期望 base-files.sha256 路径> [uid]
  local tar="$1" exp="$2" ug="${3:-}"
  d "am force-stop com.ciyi.app" >/dev/null; sleep 1
  ug="${ug:-$(d "su 0 stat -c '%u:%g' $DATA" | tr -d '\r')}"
  a exec-in "su 0 sh -c 'cd $DATA && rm -rf databases shared_prefs files/backups && tar -xf - && mkdir -p files'" < "$tar" || return 3
  d "su 0 chown -R $ug $DATA/databases $DATA/shared_prefs $DATA/files"; d "su 0 restorecon -R $DATA" || true
  local h; h=$(a exec-out "su 0 sh -c 'cd $DATA && { find databases shared_prefs -type f 2>/dev/null; [ -d files/backups ] && find files/backups -type f 2>/dev/null; true; } | sort | while IFS= read -r f; do sha256sum \"\$f\"; done'" | tr -d '\r')
  if diff <(echo "$h" | sort) <(sort "$exp") >/dev/null; then echo "base_restore=IDENTICAL"; return 0; else echo "base_restore=DIFF"; diff <(echo "$h" | sort) <(sort "$exp"); return 1; fi
}
