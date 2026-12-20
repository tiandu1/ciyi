# NR-07 B2 强杀轮判定（按 pre/post 读数重算）

总轮数=14 committed=12 rolled_back=2 HALF_WRITE_FAIL=0 fatal=0 anr=0

| 组 | 轮 | 名义延迟ms | 目标 | kill_rel(ms) | kill后立即读数 | 重启后读数 | 判定 | 新增SWITCH核对 | kill后==重启后 | FATAL | ANR |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| B2 主轮（foreground input tap + sleep 0/100/300ms） | 1 | 0 | FSRS | 85 | FSRS/14 | FSRS/14 | committed | OK(2/2) | OK | 0 | 0 |
| B2 主轮（foreground input tap + sleep 0/100/300ms） | 2 | 100 | SM2 | 287 | SM2/16 | SM2/16 | committed | OK(2/2) | OK | 0 | 0 |
| B2 主轮（foreground input tap + sleep 0/100/300ms） | 3 | 300 | FSRS | 456 | FSRS/18 | FSRS/18 | committed | OK(2/2) | OK | 0 | 0 |
| B2 主轮（foreground input tap + sleep 0/100/300ms） | 4 | 0 | SM2 | 89 | SM2/20 | SM2/20 | committed | OK(2/2) | OK | 0 | 0 |
| B2 主轮（foreground input tap + sleep 0/100/300ms） | 5 | 100 | FSRS | 323 | FSRS/22 | FSRS/22 | committed | OK(2/2) | OK | 0 | 0 |
| B2 主轮（foreground input tap + sleep 0/100/300ms） | 6 | 300 | SM2 | 426 | SM2/24 | SM2/24 | committed | OK(2/2) | OK | 0 | 0 |
| B2b 补轮（background input tap，名义 40–90ms） | 1 | 40 | FSRS | 164 | FSRS/26 | FSRS/26 | committed | OK(2/2) | OK | 0 | 0 |
| B2b 补轮（background input tap，名义 40–90ms） | 2 | 50 | SM2 | 148 | SM2/28 | SM2/28 | committed | OK(2/2) | OK | 0 | 0 |
| B2b 补轮（background input tap，名义 40–90ms） | 3 | 60 | FSRS | 269 | FSRS/30 | FSRS/30 | committed | OK(2/2) | OK | 0 | 0 |
| B2b 补轮（background input tap，名义 40–90ms） | 4 | 70 | SM2 | 221 | SM2/32 | SM2/32 | committed | OK(2/2) | OK | 0 | 0 |
| B2b 补轮（background input tap，名义 40–90ms） | 5 | 80 | FSRS | 228 | FSRS/34 | FSRS/34 | committed | OK(2/2) | OK | 0 | 0 |
| B2b 补轮（background input tap，名义 40–90ms） | 6 | 90 | SM2 | 256 | SM2/36 | SM2/36 | committed | OK(2/2) | OK | 0 | 0 |
| B2c 补轮（background input tap，D=0 立即 kill） | 1 | 0 | FSRS | 54 | SM2/36 | SM2/36 | rolled_back | OK(0) | OK | 0 | 0 |
| B2c 补轮（background input tap，D=0 立即 kill） | 2 | 0 | FSRS | 53 | SM2/36 | SM2/36 | rolled_back | OK(0) | OK | 0 | 0 |
