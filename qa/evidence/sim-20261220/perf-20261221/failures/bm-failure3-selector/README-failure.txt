BM 第四阻塞（1.28.8(85)，7ab61cc 自仪器化修之后）：BM-01 冒烟已通过；BM-02..05 的 setup 卡在抽屉入口「智能集合」
====================================================================
【已通过】BM-01 冒烟（connected gradle，7ab61cc）：
- bm01d.log：BUILD SUCCESSFUL 1m45s；UTP XML tests=1 failures=0 errors=0 time=57.032s（bm01d-utp-TEST.xml）。
- logcat 仅 `W Benchmark: WARNING: Running on Emulator`（WARNING，非 error）→ suppressErrors=EMULATOR 生效（emulator 项降级为 warning）。
- 产出：benchmarkData.json + 5 个 perfetto trace + benchmark-message.txt（已存 perf-20261221/results/bm01/）。
- 注意：connected UTP 每次全新安装（无 prefs）→ 首启显示「学习设置引导」3 步引导（setup_guide_seen=false），
  BM-01 冷启 5 次迭代均起在引导页（首次帧仍有效）；BM-01 正式基线改由手工 am instrument 在基线态重跑（见报告）。

【BM-02..05 阻塞（选择器/前置，benchmark 测试代码；未改 build/源码）】
1) connected 跑 BM-03（bm03.log，00:38）：`IllegalStateException: 等待节点超时：descStartsWith(打开词库与设置)` @ awaitFeedReady(CiyiBenchmarks.kt:159) ← bm03 setupBlock。
   根因：connected 每次全新安装 → 首启为「学习设置引导」（3 步，本页有「稍后设置」跳过按钮）而非词流；awaitFeedReady 等 10 s 等不到“打开词库与设置”。
2) 手工 am instrument（按方案 §4 备选路径）：
   - 首启点「稍后设置」→ feed 就绪、setup_guide_seen=true（prep.log / step2-init-fresh-prefs.log / init-feed.nodes.txt：卡片 government）。
   - 但全新安装的默认 prefs 无 `drawer_sections` → 抽屉里「学习工具」分组默认**已收起**（probe-fresh-drawer-learningtools-collapsed.nodes.txt：`学习工具 分组，已收起` / `展开`）→ 智能集合/卡片夹/学习统计等永不渲染 → openDrawerAndTap 循环 10 s 无效 → `抽屉中未找到入口：智能集合`（bm03-am-instrument.out 第一次 00:42）。
   - 改用基线 7 文件（RV-85/base.tar，含 prefs drawer_sections=词库,学习工具 + setup_guide_seen=true）逐字节注入 → 重跑（00:46）仍报 `抽屉中未找到入口：智能集合`（bm03-am-instrument.out，现有文件即第二次）。
3) 第二次失败根因（uiautomator 语义）：CiyiBenchmarks.kt 的 `device.swipe(x, fromY, toY, 300)` 调用的是 UiDevice 5 参重载
   `swipe(int startX, int startY, int endX, int endY, int steps)` —— 第 5 参是 **steps** 不是毫秒（javap：日志串
   "Swiping from (%d, %d) to (%d, %d) in %d steps."；InteractionController.swipe 每步 SystemClock.sleep(5)）
   → 300 steps ≈ 1.5 s 慢拖、无 fling 惯性；openDrawerAndTap 的 10 s 循环内只能拖 ~2 次（≈1700px），
   够不到抽屉 ~4360px 处的「智能集合」（需 ~3 次 2500px+）。QA 探针（probe-drawer.log，adb input swipe 快速 fling）
   同一基线态 2 次即滑到「智能集合」(y≈2031) → 佐证是 swipe 语义/距离不足，不是节点名不符。
   （measure block 的 `device.swipe(x, fromY, toY, 300)` 同样是 1.5 s 慢拖，与注释/计划「300ms」不符；
     BM-05 的 click/longClick 不受影响，但 setup 同样走 openDrawerAndTap → 一样失败。）

【建议最小修（仅 benchmark/src/main/java/.../CiyiBenchmarks.kt，供 PM 转 Dev 定）】
A. openDrawerAndTap：把 5 参 swipe 的步数改成可真正产生滑动距离的方式，例如
   - `device.swipe(x, (H*0.78).toInt(), x, (H*0.30).toInt(), 60)`（60 steps ≈ 300ms 快滑带惯性，且加大行程）；
   - 或循环里允许最多 8 次滑动并把 deadline 提到 20–25 s；
   - 或不用滑动：直接 `device.findObject(By.textContains("智能集合"))` 前先点「学习工具」展开（若分组未展开）——但更稳的是 A 的滑动+更长时间。
B. （可选）measure block 的 swipe 若意图是 300ms，改 60 steps（300ms）；若意图是慢拖，把注释/报告口径改为「慢速拖动 ~1.5s」。
C. 前置口径（QA 侧已解决，不需 Dev 改）：BM matrix 以「基线态」为公共前置（install → 首启建数据 → 逐字节注入基线 7 文件：
   prefs 已含 setup_guide_seen=true 与 drawer_sections=词库,学习工具；BM-02 另注入 T11-R 400 到期+30 review_log 夹具，
   BM-04 另注入 ≥100 多义夹具）。这样 5 个用例前置一致，不依赖首启引导与默认折叠态。
D. awaitFeedReady 在基线态下工作正常（手工第二次 run 已越过该断言到达 openDrawerAndTap）。

设备：三次手工 run 结束均已卸载 app+test APK；QA 随后重装 85 + 还原基线 7 文件 + 回退防休眠。
