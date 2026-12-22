# perf-20261221 · 性能基线（模拟器）运行记录（1.28.8(85)）

> 详细报告：`qa/性能基线报告（模拟器）.md`（本目录 `result.md` 为运行/证据索引短记录）。

## 运行流水（全部 emulator-5554 / AVD ciyi_test / API35 / 基线态）

| # | 时间（CST） | 用例 | 触发/commit（benchmark 源码） | APK（app / bench sha256 前 8） | 判读 | 结果 |
|---|-------------|------|-------------------------------|-------------------------------|------|------|
| 1 | 00:19–00:21 | BM-01 connected 冒烟 | 6c3e095→0ce93b5 | - / - | UTP XML failures=1 | ❌ grant 权限（阻塞#3）→ `failures/bm-failure/` |
| 2 | 00:35–00:37 | BM-01 connected 冒烟 bm01d | 7ab61cc | - / - | UTP XML tests=1 failures=0（57.0s） | ✅ 冒烟通过（TTID median 2787.3ms；首启引导页）→ `connected-smoke-bm01d/` |
| 3 | 00:38–00:39 | BM-03 connected | 7ab61cc | - / - | UTP XML failures=1 等待 打开词库与设置 超时 | ❌ 首启引导页（阻塞#5）→ `failures/bm-failure3-selector/` |
| 4 | 00:42–00:47 | BM-03 手工（759e 前） | 7ab61cc | - | am instrument FAIL | ❌ 抽屉入口（阻塞#5）→ `failures/bm-failure3-selector/` |
| 5 | 01:02–01:03 | **BM-01 基线态**（手工） | 755e9d8 | 85c1aa4f / 785f01c1 | OK (1 test) 59.29s | ✅ TTID P50 2741.3 / P90 2824.4 / P99 2852.2 ms；TTFD not-run → `bm01/` |
| 6 | 01:04–01:05 | BM-03（6 卡页） | 755e9d8 | 85c1aa4f / 785f01c1 | FAIL no renderthread slices | ❌ 不可滚（阻塞#6）→ `failures/bm-failure4-bm03-bm05/` |
| 7 | 01:06–01:07 | BM-05（首批修） | 755e9d8 | 85c1aa4f / 785f01c1 | FAIL 未出现「已选 20 个词」 | ❌ 可见行不足（阻塞#7）→ `failures/bm-failure4-bm03-bm05/` |
| — | 01:12–07:16 | （主机待机/关机；emulator 终止） | — | — | — | 07:18 QA 清 stale lock 冷启 + adb root |
| 8 | 07:21–07:29 | **BM-02**（400 到期+30 review_log 夹具） | 755e9d8 | 85c1aa4f / 785f01c1 | OK (1 test) 480.13s | ✅ DurationCpu P50 200.63/P90 240.09/P99 288.56；Overrun 272.36/327.05/403.07 → `bm02/` |
| 9 | 07:30–07:36 | **BM-04**（120 多义夹具） | 755e9d8 | 85c1aa4f / 785f01c1 | OK (1 test) 331.98s | ✅ DurationCpu 107.42/170.64/346.62；Overrun 118.41/225.55/393.77 → `bm04/` |
| 10 | 07:40–07:45 | **BM-03 复跑**（新口径 新入待学 400 行） | 2071929（APK 为 998b300 构建；BM-03 代码未动） | 3cb595e0 / a3ed875b | OK (1 test) 323.00s | ✅ DurationCpu 113.45/163.61/232.68；Overrun 124.67/217.92/342.48 → `bm03/` |
| 11 | 07:46–07:47 | BM-05（998b300） | 998b300 | 3cb595e0 / a3ed875b | FAIL 连点未推进到已选 6 个 | ❌ 反选竞态（阻塞#7 续）→ `failures/bm-failure5-bm05/` |
| 12 | 07:49–07:52 | QA 探针 probe-bm05b（0.9s 间隔连点） | — | — | 已选 1→7 全推进 | 佐证竞态 → `bm05/probe-bm05b.log` |
| 13 | 07:52 | 设备恢复干净 release 85 基线（未 finalize） | — | — | sha match / 7 文件 IDENTICAL | → `env/restore85.log` |
| 14 | 08:07–08:09 | BM-05（0492a1a） | 0492a1a | 0cda499c / 3435e265 | FAIL 45000ms 内未选满 20 个（停 13/滚动 4） | ❌ 慢帧+轮询耗时超 45s（阻塞#9）→ `failures/bm-failure7-bm05-deadline/` |
| 15 | 08:14–08:26 | **BM-05 复跑**（21e9a69；detached） | 21e9a69 | b18e9ba9 / ad689bcc | OK (1 test) 677.25s | ✅ DurationCpu 147.98/206.49/275.44；Overrun 190.06/273.17/382.14；frames 530/542/530/529/541 → `bm05/` |
| 16 | 08:27–08:28 | 收尾：卸载变体→重装 85+还原 7 文件 IDENTICAL+preflight match=YES+回退 screen 60000/stayon 0+finalize --rooted | — | — | 终态 uid=2000(shell)、pid 空、85/1.28.8、sha 3017592a…fe0b、fatal 0 | → `env/`、`fatal-check.txt`、工作目录 `wrapup/` |

## 关键路径
- 工作目录：`A:\projects\ciyi_qa_work\sim-20261220\perf-20261221\`（`results/manual-bm0x/`、`logs/manual-bm0x.log`、`traces/`、`manual/`、`fixtures`、`wrapup/`、`bm-failure*/`）
- 仓库归档：`qa/evidence/sim-20261220/perf-20261221/` + `qa/evidence/sim-20261220/MANIFEST.sha256`
