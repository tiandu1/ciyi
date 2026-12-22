# 87 BM 复跑 vs 85 基线（同设备同 swiftshader 同夹具，5 iter / warmup 0 / None）

> 被测 benchmark 变体 APK（88 源码 555aa3f，含 87 全部改动）：app-benchmark sha256 `49ef142841ae1c6db0945d73012105efb1be7623d7358ddf23062458b73b4c53`；benchmark-benchmark sha256 `ad689bccf387be4cd6da71ce23e72aa702dbdf0f7f5acb7cba5df4d9c4416571`（21e9a69 测试代码，与 85 基线期一致）。
> 设备 `emulator-5554` / AVD `ciyi_test` / `-gpu swiftshader_indirect` / Android 15-API35；1080×2340@440、font 1.0、rot 0、anim 0/0/0。**模拟器 + 软件渲染，非真机结论。**
> 复跑批次：`bm01-87b` / `bm03-87b` / `bm04-87b` / `bm05-87b`（23:11–23:26，冷启新模拟器会话后）；`bm02-87`（22:29–22:39，首轮旧会话，保留）。

| 用例 | 指标 | 基线 85 P50/P90/P99 | 87 复跑 P50/P90/P99 | ΔP50 | ΔP90 | 判定(P50≥10%/P90≥15%) |
|------|------|---------------------|---------------------|------|------|------------------------|
| BM-01 冷启动 TTID | timeToInitialDisplayMs | 2741.28 / 2824.42 / 2852.17 | 2639.61 / 2968.96 / 3114.00 | -3.7% | +5.1% | 未达标 |
|  | runs(85) | 2855.2, 2741.3, 2778.2, 2738.4, 2733.9 | | | | |
|  | runs(87) | 3130.1, 2727.2, 2639.6, 2569.0, 2357.1 | | | | |
|  | 数据文件 | manual-bm01 | manual-bm01-87b | | | |
| bm02 | frameDurationCpuMs | 200.63 / 240.09 / 288.56 | 200.33 / 273.35 / 348.15 | -0.1% | +13.9% | 未达标 |
| bm02 | frameOverrunMs | 272.36 / 327.05 / 403.07 | 268.00 / 370.10 / 458.84 | -1.6% | +13.2% | 未达标 |
|  | frameCount runs(85 / 87) | 592/589/587/587/589 | 592/596/585/594/590 | | | |
|  | 数据文件 | manual-bm02 | manual-bm02-87 | | | |
| bm03 | frameDurationCpuMs | 113.45 / 163.61 / 232.68 | 29.10 / 42.26 / 51.92 | -74.4% | -74.2% | 达标 |
| bm03 | frameOverrunMs | 124.67 / 217.92 / 342.48 | 16.47 / 32.61 / 52.19 | -86.8% | -85.0% | 达标 |
|  | frameCount runs(85 / 87) | 282/277/277/285/283 | 330/325/337/330/329 | | | |
|  | 数据文件 | manual-bm03 | manual-bm03-87b | | | |
| bm04 | frameDurationCpuMs | 107.42 / 170.64 / 346.62 | 30.65 / 46.63 / 96.44 | -71.5% | -72.7% | 达标 |
| bm04 | frameOverrunMs | 118.41 / 225.55 / 393.77 | 19.00 / 38.18 / 112.78 | -84.0% | -83.1% | 达标 |
|  | frameCount runs(85 / 87) | 299/291/295/294/290 | 338/329/335/327/327 | | | |
|  | 数据文件 | manual-bm04 | manual-bm04-87b | | | |
| bm05 | frameDurationCpuMs | 147.98 / 206.49 / 275.44 | 36.87 / 65.68 / 102.38 | -75.1% | -68.2% | 达标 |
| bm05 | frameOverrunMs | 190.06 / 273.17 / 382.14 | 25.89 / 67.89 / 118.01 | -86.4% | -75.1% | 达标 |
|  | frameCount runs(85 / 87) | 530/542/530/529/541 | 578/597/574/585/586 | | | |
|  | 数据文件 | manual-bm05 | manual-bm05-87b | | | |

## 批次与环境波动披露（必读）

1. **首轮批次（22:25–22:53，`job-bm-87.log`，同一长时运行模拟器会话，设备 uptime ≈15.5h）出现明显降级/失败，未采用为 87 结果但如实留证：**
   - `bm01-87`：TTID runs [18827.6, 15457.5, 13352.6, 12535.7, 13025.4] ms（iter0 `Status: timeout` 15.7s）——约为基线的 4.6–6.8 倍慢；
   - `bm02-87`：P50 200.33 / P90 273.35 / P99 348.15（P50 与基线持平，本表采用）；
   - `bm03-87`：P50 189.63 / P90 262.93 / P99 339.01（较基线 +67% 慢）；
   - `bm04-87`：失败 `IllegalStateException: 多义词表为空`（CiyiBenchmarks.kt:128；夹具注入已核验 `multi=120 match=YES`），耗时 178s，无 benchmarkData.json（`results/manual-bm04-87/am-instrument.out`、`logcat-benchmark.txt`、`traces/bm04-87/` 2 个 trace）；
   - `bm05-87`：失败 `IllegalStateException: 等待节点超时：descStartsWith(新入待学)`，耗时 43s（`results/manual-bm05-87/`）。
2. **处理**：23:08 硬重启 AVD（清锁冷启，参数同基线 `-gpu swiftshader_indirect -no-window -no-audio -no-snapshot-load`），23:10 启动 `job-bm-87b.log` 重跑 bm01/bm03/bm04/bm05（每项 prep2 重新校验 7 文件 IDENTICAL + 夹具 sha match=YES）。
3. **判读警示**：同一 APK（49ef1428）在首轮与冷启会话之间出现数倍差异（bm03 189.63→29.10 ms），说明**模拟器会话/宿主负载对帧耗时影响极大**；87 源码对集合词表/智能集合页面（BM-03/04/05 场景）无改动，故 bm03/04/05 的「达标」不能全部归因于 87 代码，bm01/02 的「未达标」亦受环境噪声影响。本表仅作同口径参考，原始 JSON 均归档（`R1-b-87/bm/` 含 *-87 与 *-87b 全部结果）。
4. **PERF-01 说明**：87 的 PERF-01 改动为 `persistStudy` 内 `recordSenseRecalls` 改 `Dispatchers.IO`（刷卡评分提交链路）；BM-01~05 矩阵不含该提交链路，本表仅为 BM 同环境回归对照，不直接度量 PERF-01 单点收益。
