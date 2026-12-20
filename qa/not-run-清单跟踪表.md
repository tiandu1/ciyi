# 词忆 ciyi · not-run 清单跟踪表

> 维护人：测试验收工程师（QA）｜创建：2026-12-20
> 数据来源（合并）：① `tools/release-gate.cjs:16-27` `notRunReasons` 10 条（df5d3694 门禁 sidecar 逐字保留）② `docs/项目交接文档.md` §2 not-run 汇总（57–66 行）③ `docs/自测报告.md` 补账 V（5084–5092，1.28 集中真机验收 7 项）与补账 W（5094–5105），并补收补账 L/N/O/P/Q 的历史真机留验项
> 约定：**未跑如实标 not-run；通过前不得标 verified**。当前状态：**verified 17 项**（模拟器补证 8：NR-03/04/05/06/07/08、H-05、NT-12；真机老板验收 9：NR-02、NR-09、V-01/02/03/04/05/06/07，来源老板真机反馈 Friday seq526/542 转述、版本经 seq534 确认为 1.28.7(84)（老板转述文案与源码措辞略有差异，源码口径=ExtrasScreens:1159「暂无标签，可给这个词打上「易混」「高频」等自定义标记。」/1132「词条内容与学习进度按单词全局共享…」，非缺陷）；NR-03 仅模拟器 force-idle Doze 路径，H-05 仅渲染截图、听音实际音频 not-run，NT-12 仅渲染截图类，V-06 的 ≥48dp 手测 not-run）；**not-run 8 项**（NR-01/10、NT-11、H-01/02/03/04/06）。`not-run` 项数：门禁 10 + 交接 §2 追加 2 + 补账 V 7 + 历史遗留 6 = 25 项（含 verified 17）

## 编号规则与维护约定

| 前缀 | 含义 | 数量 |
| --- | --- | --- |
| `NR-xx` | `release-gate.cjs` `notRunReasons`（门禁 sidecar 必填项，逐字对应） | 10 |
| `NT-xx` | 交接文档 §2 not-run 汇总中**超出** NR 10 条的追加项 | 2 |
| `V-xx` | 补账 V「1.28 集中真机验收清单」7 项（与 NR-02/NR-09/NR-10 交叉） | 7 |
| `H-xx` | 历史真机留验（补账 L/N/O/P/Q，1.25–1.27 遗留） | 6 |

- **更新时机**：每次门禁出件（sidecar 的 notRun 数组变化时同步 NR 行）；每次真机验收后把已验项改状态并登记证据；禁止凭主观印象改状态。
- **状态取值**：`not-run`（未执行）/ `in-progress`（自动化补证进行中）/ `verified`（真机/设备证据通过）/ `waived`（项目管理员裁定豁免，须写明理由）。**注意：NR-03~NR-08、H-05 与 NT-12 的 verified 来自模拟器（emulator-5554）补证；NR-02、NR-09 与 V-01/02/03/04/05/06/07 的 verified 来自老板真机验收反馈（seq526/542，非本团队设备证据），版本经 seq534 确认 1.28.7(84)）。真机团队操作仍 D6 暂缓。**
- **角色**：QA=测试验收工程师；Dev=Android 开发工程师；User=用户（真机操作）；PM=项目管理员。
- **D6**：真机操作默认未授权、验收暂缓（由用户安排）；破坏性实验只在模拟器 `ciyi_test`（emulator-5554）执行，跑前 `run-as` 快照、跑后逐字节还原（交接文档 §7）。

---

## A. 门禁 sidecar notRunReasons 10 条（`tools/release-gate.cjs:16-27`，df5d3694 sidecar 原样保留）

| 编号 | 项目 | 来源 | 现状 | 可自动化补证方案 | 负责角色 | 依赖 | 最近核验 | 证据路径 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| NR-01 | 真实设备 TTS 音频输出与 1.22.3 未触达的字段显隐、排序组合（模拟器无可用 TTS 引擎） | gate notRunReasons[0]；交接 §2；补账 N/Q/W | not-run（模拟器无 TTS 引擎；TTS 相关状态机/降级路径由 JVM 覆盖） | 带 TTS 引擎的模拟器镜像或真机：adb 触发朗读 + logcat 抓 `TextToSpeech` 回调；听感需真机人工 1 分钟 | QA + User | 真机或含 TTS 引擎的模拟器（D6 暂缓） | 2026-12-07 补账 N/Q/W；2026-12-20 sidecar 留存 | 自测报告:5002,5023,5105；`qa/门禁证据核对-1.28.1-78-df5d3694.md` |
| NR-02 | 真机端到端验收 | gate notRunReasons[1]；交接 §2；补账 V/W | **verified（2026-12-21 真机老板验收：R1–R7 全部通过（R5 经 seq542 正确入口重测通过）；DF-07 另单 P2→R1-c、DF-08 偶发未复现转观察；版本 seq534 确认 84）**：覆盖升级冷启 2 次不闪退、进度/卡片夹/设置一致、标签/集合/批量/撤销/大词库主流程真机通过；模拟器侧 adb+uiautomator 冒烟自动化仍为旁证 | 模拟器侧可 adb+uiautomator 冒烟自动化；真机 7 项走人工清单（见 V-01~V-07） | User（主执行）+ QA（记录/脚本） | 真机设备、用户时间（团队 D6 暂缓；老板自测已覆盖大部分） | 2026-12-21 老板真机验收（Friday seq526 转述） | 群消息 seq526；`qa/真机验收7项-执行清单与记录模板.md`；自测报告:5084-5105 |
| NR-03 | 本地提醒自然到点、Doze／省电策略与真机通知听感／振感的设备端验证（模拟器广播与冷启动补投已覆盖） | gate notRunReasons[2]；交接 §2 | **verified（2026-12-20 模拟器 Doze force-idle 路径补证通过，1.28.5(82)；真机/自然 Doze 未验）**：S1b 真实时钟（12-22 20:24 GMT 夹具→force-idle deep→20:30:31/20:34:01 两检查点均 pending 且 device_idle 约束为正 → defer）→ unforce（20:35:01）后补投恰 1 次（occurrenceAt=1797971400000、deliveredAt=1797971782688、snoozed=false）→ 重排次日 20:30（scheduled_at=1798057800000）→ 通知 id 7303「今日目标还未完成」→ FATAL 0 → DB 计数不变；S2 边界（Doze 内 set-time +2h05m → TIME_SET 送达 → 重排 1798144200000，与 reminder-mirror-v82 期望一致；无补投/无新通知）通过。首轮 S1a 遇模拟器 Watchdog 杀 system_server（环境侧，非 ciyi 缺陷，ciyi FATAL=0），按 PM seq=367 裁定重试一次成功；软重启后 BOOT_COMPLETED 补投 1 条为观察项（非 S1 口径路径）。**仍 not-run**：真机 Doze/厂商省电、自然 Doze 时序、维护窗口投递、真机听感/振感（D6） | 模拟器 `dumpsys deviceidle force-idle` 走 Doze 路径 + adb 广播观察；听感/振感真机人工 | QA（模拟器侧）+ User（真机听感） | 模拟器 ciyi_test；真机 | 2026-12-20 模拟器 Doze 路径补证通过（PM 评审） | `qa/evidence/sim-20261220/NR-03/`（result.md + 49 文件）；`qa/模拟器补证runbook.md` §3.6；`tools/release-gate.cjs:19` |
| NR-04 | 进程被杀与断电故障注入 | gate notRunReasons[3]；交接 §2 | **verified（2026-12-20 模拟器补证通过；真机未验）**：A 10 轮 `kill -9`（4 后提交 / 6 前整步丢失 / 半写 0）；B 4 有效轮 `adb reboot` 全部提交后整步一致（原 B2/B3 注入无效记 not-run 已由补轮覆盖）；`verify-after-kill.json` / `verify-after-reboot.json` PASS | 模拟器：`adb shell am force-stop`/`am kill` 中途杀进程后重启验数据一致；`adb reboot` 模拟断电（仅模拟器） | QA | 模拟器 ciyi_test；快照/还原规范（交接 §7） | 2026-12-20 模拟器补证通过 | `qa/模拟器补证记录-20261220.md` §1；`qa/evidence/sim-20261220/NR-04/` |
| NR-05 | SharedPreferences 磁盘写入失败注入 | gate notRunReasons[4]；交接 §2 | **verified（2026-12-20 模拟器补证通过，注入有效；真机未验）**：`chmod 500 shared_prefs` → 3 次 apply 各 1 条 logcat `Couldn't rename`、磁盘逐字节不变、重启回退旧值；`chmod 700` 后写入成功并保留；`commit()` 探针重启后 `Reminder.ensure` cancel 自愈（观察项：`scheduleAt` 忽略返回值） | 模拟器 `run-as` 将 `shared_prefs` 置只读/制造写入失败 → 改设置 → 验证降级与恢复后补写 | QA | 模拟器 ciyi_test（run-as/root） | 2026-12-20 模拟器补证通过 | `qa/模拟器补证记录-20261220.md` §2；`qa/evidence/sim-20261220/NR-05/` |
| NR-06 | 设备端到端恢复故障注入 | gate notRunReasons[5]；交接 §2 | **verified（1.28.5(82) 模拟器复验通过；1.28.2(79) 曾不通过→DF-03/DF-04；真机未验）**：8 坏样本（huge 130 MiB / gzip 66 MiB / 6 校验类）均得正确拒绝文案且设置页卡内红字持久可见（t+3s/t+5s），huge 不崩；正向 good-v13 预览/取消正常 | 模拟器：截断 JSON / 缺字段 / 超大文件走「从备份恢复」→ 验证拒绝提示且现有数据不损 | QA | 模拟器 ciyi_test | 2026-12-20 复验通过（DF-03/DF-04 关闭） | `qa/模拟器补证记录-20261220.md` §3；`qa/evidence/sim-20261220/NR-06/`、`NR-RV-82/` |
| NR-07 | 空自定义夹升级与算法切换并发的设备端注入（真实 SQLite 与源码机械回归已覆盖） | gate notRunReasons[6]；交接 §2 | **verified（2026-12-20 模拟器补证通过；真机未验）**：A2 构造 v14 库升级 14→15 断言 PASS；B1 连点、B2 切换中强杀 14 轮（12 committed / 2 rolled_back / 0 HALF_WRITE）、B3 切换×评分 6 轮 verify+algo-assert PASS；NR-07-EXT：DF-02 数据层残留属实（88 B）/UI 不可达/本次无害（1.28.3(80) 已修） | 模拟器：建空自定义夹后升级 + 算法切换并发注入，验证不崩、数据一致 | QA | 模拟器 ciyi_test；旧版本 APK | 2026-12-20 模拟器补证通过 | `qa/模拟器补证记录-20261220.md` §4（§4.5 NR-07-EXT）；`qa/evidence/sim-20261220/NR-07/` |
| NR-08 | 真实系统时间回拨、时区与夏令时变化的设备端注入 | gate notRunReasons[7]；交接 §2 | **verified（2026-12-20 模拟器补证通过；真机未验）**：1.28.2(79) 10 场景 8/8 一致，D/D2 墙钟 ±1h 记 DF-05（低·边缘，PM seq=294）；1.28.5(82) D/Dp/D2 定向复验通过（D=1805070600000、D2=1825637400000）；「02:30 不存在时刻」子项 not-run | 模拟器：`settings put global auto_time 0` + `date` 回拨、`setprop persist.sys.timezone` 切时区 → 验到期/提醒计算 | QA | 模拟器 ciyi_test（可 root） | 2026-12-20 模拟器补证 + 1.28.5(82) 复验通过 | `qa/模拟器补证记录-20261220.md` §5；`qa/evidence/sim-20261220/NR-08/`、`NR-RV-82/` |
| NR-09 | 真实设备 TalkBack 焦点、朗读顺序与触控目标验证（模拟器已检查语义结构） | gate notRunReasons[8]；交接 §2；补账 L/W | **verified（2026-12-21 真机老板验收 R6：TalkBack 正常、横屏/分屏正常；≥48dp 触控手测老板标 not-run；版本 seq534 确认 84）**：模拟器语义结构检查仍为旁证 | 模拟器 `uiautomator dump` 可自动核对 contentDescription/可点区域（已做）；真机 TalkBack 朗读走清单 R6 人工（老板已测） | User（真机 TalkBack）+ QA（语义 dump） | 真机 + TalkBack | 2026-12-21 老板真机 R6（seq526） | 群消息 seq526；`qa/真机验收7项-执行清单与记录模板.md` R6；自测报告:5105 |
| NR-10 | Compose 帧率、recomposition 与大词库性能基准（本轮只做稳定 remember 边界与源码机械检查） | gate notRunReasons[9]；交接 §2；补账 V | not-run（无量化数字、不编造；仅有源码机械检查 + N+1/全表扫两处修复） | 引入 AndroidX Macrobenchmark（`FrameTimingMetric`）跑基准——属源码改动需 PM 批准；先做 R7 定性观感 | Dev（引入 benchmark）+ QA（执行） | 设备/模拟器可测；新增模块需批准 | 2026-12-07 补账 V（5077-5082,5092） | 自测报告:5077-5082,5092；`qa/真机验收7项-执行清单与记录模板.md` R7 |

---

## B. 交接文档 §2 not-run 汇总追加项（超出 gate 10 条部分）

| 编号 | 项目 | 来源 | 现状 | 可自动化补证方案 | 负责角色 | 依赖 | 最近核验 | 证据路径 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| NT-11 | 真实设备录音 / 回放（模拟器无麦克风）；SPEAK 面板交互设备未走通 | 交接 §2（「真实设备 TTS 音频输出、录音/回放」）；补账 Q:5023；补账 W:5105 | not-run（`VoiceRecallControllerTest` 7 项 JVM 覆盖状态机；aapt 确认声明 RECORD_AUDIO；模拟器无麦） | 模拟器可自动：`pm revoke` 验拒绝降级 + 权限弹窗流程（uiautomator）；录音/回放真机由用户 1 分钟验证（清单可选加项） | User（真机）+ QA | 真机（麦克风） | 2026-12-07 补账 Q | 自测报告:5023,5105 |
| NT-12 | SAF 文件选择类设备截图未取到（导入预览、抽屉内 quiz/集合页；adb 导航摩擦，记 not-run 非失败） | 交接 §2（第 8 条）；补账 U:5070；补账 V:5092 | **verified（2026-12-20 模拟器补证通过：渲染截图类，1.28.5(82)；真机未验）**：导入预览三文案落图——全已存在「识别到 3 个单词，跳过 3 行 / 3 个已在词库中，只补空字段、不覆盖已有内容；其余 0 个为新增。」、混合「识别到 5 个单词，跳过 1 行 / 3 个已在词库中…其余 2 个为新增。」、全新增「识别到 2 个单词 / 全部为新增词条。」；DocumentsUI 打开即落 Downloads、点行即选；三次均点「取消」，DB 计数=基线、新词未落库；抽屉本体（词库 4 库 + 学习工具 9 项）、自主小测出题页（4 种出题 chips + 开始小测（0））、智能集合六卡（新入待学 1072 词，其余 5 张 0 卡不可点）、点开新入待学词表页（「共 1072 个，仅列前 400 个；用搜索可进一步缩小范围。」+ 词条行）截图齐；FATAL 0。**仍 not-run**：点「导入」确认后的落库、非 CSV（JSON/APKG/TXT）与异常分支预览（超大/空结果）、集合多选/BatchUndoBar/长列表滚动、真机 SAF | 模拟器预置 CSV 到 `/sdcard/Download` + uiautomator 点 SAF 选择器补截图；真机 R5 一次覆盖 | QA（模拟器）+ User（真机 R5） | 模拟器 ciyi_test；真机 | 2026-12-20 模拟器渲染截图补证通过（PM 评审） | `qa/evidence/sim-20261220/NT-12/`（result.md + 47 文件）；自测报告:5070,5092；清单 R5 |

---

## C. 补账 V：1.28 集中真机验收 7 项（`docs/自测报告.md:5084-5091`）

> 与 A 组关系：V-01~V-05 属 NR-02「真机端到端验收」的细化；V-06 对应 NR-09；V-07 对应 NR-10。
> 执行清单与空白记录模板：`qa/真机验收7项-执行清单与记录模板.md`（R1–R7 一一对应）。

| 编号 | 项目 | 来源 | 现状 | 可自动化补证方案 | 负责角色 | 依赖 | 最近核验 | 证据路径 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| V-01 | 升级：旧数据 v11/v14→v15 迁移不崩、word_tags 空表建好、既有语境/进度/收藏不受影响 | 自测报告:5085；补账 R/W | **verified（2026-12-21 真机老板验收 R1 通过：覆盖升级后冷启动 2 次未闪退、复习进度/卡片夹/设置与升级前一致；版本 seq534 确认 84）**；JVM MigrationV15Test 8 项 + 模拟器 v13→v15 装机确证为旁证 | 迁移 DDL/幂等已 JVM 覆盖；真机旧库升级链走清单 R1 人工（老板已测） | User + QA | 真机装有旧库的旧版本 App | 2026-12-21 老板真机 R1（seq526） | 群消息 seq526；自测报告:5033,5103；清单 R1 |
| V-02 | 词级标签：词详情加/移标签、重名提示、杀进程仍在；备份导出→清库→恢复标签回来；MERGE 不丢不重 | 自测报告:5086；补账 R | **verified（2026-12-21 真机老板验收 R2 主流程通过：加标签正常、加「高频」删「易混」杀进程重启保留、合并备份后标签正常；**DF-07 同名标签重复添加无「该标签已存在」提示（未产生重复标签）另单 P2→R1-c**；版本 seq534 确认 84）** | 数据库层效果 JVM 已覆盖；真机走清单 R2 人工（老板已测） | User + QA | 真机 | 2026-12-21 老板真机 R2（seq526） | 群消息 seq526；自测报告:5033-5034；清单 R2 |
| V-03 | 智能集合：抽屉入口六卡计数与实际一致；点进词表→跳详情→返回保留选择态；核心词开关口径 | 自测报告:5087；补账 S | **verified（2026-12-21 真机老板验收 R3 通过：六卡数量正常、集合→词表→详情→返回保留词表与选择状态、只学核心词开关计数正常；版本 seq534 确认 84）** | 计数 SQL JVM 已覆盖；真机走清单 R3 人工（老板已测） | User + QA | 真机（带学习数据） | 2026-12-21 老板真机 R3（seq526） | 群消息 seq526；自测报告:5044-5045；清单 R3 |
| V-04 | 批量编辑：五类操作 + 撤销整步回退；再做一批→上一批不可撤销（单槽） | 自测报告:5088；补账 T | **verified（2026-12-21 真机老板验收 R4 通过：多选各操作与撤销均正常、仅能撤销一步符合单槽设计；版本 seq534 确认 84）** | 存储效果 JVM 已覆盖；真机走清单 R4 人工（老板已测） | User + QA | 真机（带学习数据） | 2026-12-21 老板真机 R4（seq526） | 群消息 seq526；自测报告:5057-5058；清单 R4 |
| V-05 | 导入：CSV 含库内已存在词→预览「N 已在库、只补空不覆盖」→确认后非空字段确未覆盖、空字段补齐 | 自测报告:5089；补账 U | **verified（2026-12-21 真机老板验收 R5 通过：抽屉→「导入自定义词本」选 CSV，预览/只补空不覆盖/新词入库/重复导入均正常；seq542）** | 纯函数计数 JVM 已覆盖；真机走清单 R5 人工（老板已测） | User + QA | 真机 + 测试 CSV | 2026-12-21 老板真机 R5（seq542） | 群消息 seq542；自测报告:5069-5070；清单 R5 |
| V-06 | 无障碍/响应式：标签胶囊、集合卡、批量底部栏、撤销条 48dp；大字号/横屏/窄屏不破版；TalkBack 读计数与「移除标签：…」 | 自测报告:5090；补账 V | **verified（2026-12-21 真机老板验收 R6：横屏/分屏正常、TalkBack 正常；**≥48dp 手测老板标 not-run**；版本 seq534 确认 84）**；模拟器语义 dump 为旁证 | 语义 dump 可自动（已做）；48dp/破版/TalkBack 真机走清单 R6（老板已测，48dp 除外） | User（真机 TalkBack）+ QA | 真机 + TalkBack + 开发者选项 | 2026-12-21 老板真机 R6（seq526） | 群消息 seq526；自测报告:5090；清单 R6 |
| V-07 | 性能观感：大词库打开集合页/多义词表/批量选中无明显卡顿；400 截断提示出现且可用 | 自测报告:5091；补账 V | **verified（2026-12-21 真机老板验收 R7 通过：大词库不卡无 ANR、3749 词「共3749个，仅列前400个」正常；**词表页无页内搜索入口而 hint 提示「用搜索」→ R1-TXT-03（P2→R1-c）+ FR-01 页内搜索/A-Z 索引功能需求另评**；版本 seq534 确认 84）** | 量化需 Macrobenchmark（已批，QA 基线进行中）；真机观感老板已测 | User + QA（+Dev 如需基准） | 真机/模拟器；benchmark 模块已批 | 2026-12-21 老板真机 R7（seq526） | 群消息 seq526；自测报告:5077-5082,5091-5092；清单 R7 |

---

## D. 历史真机留验（补账 L / N / O / P / Q，1.25–1.27 遗留；供排期参考）

| 编号 | 项目 | 来源 | 现状 | 可自动化补证方案 | 负责角色 | 依赖 | 最近核验 | 证据路径 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| H-01 | 语境卡片真机复核（2× 字号/窄屏/横屏长义项换行不裁切、档位触控可点） | 补账 L:4962 | not-run（模拟器 dev63/64 初验） | 模拟器可复测换行/触控；真机复核字体渲染差异 | User + QA | 真机 | 2026-12-04 补账 L | 自测报告:4962 |
| H-02 | 手动回忆标记真机 48dp 触控与词详情「手动标记」删除 | 补账 L:4963 | not-run（模拟器初验过） | uiautomator 边界检查 + 真机手测 | User + QA | 真机 | 2026-12-04 补账 L | 自测报告:4963 |
| H-03 | 统计页「语境回忆」汇总卡真机数据与学习一致 | 补账 L:4964 | not-run（模拟器 `output/v1250-stats-card.png` 已验） | 数据由 JVM `StatisticsStoreTest` 覆盖；真机复核渲染 | User + QA | 真机 | 2026-12-04 补账 L | 自测报告:4963-4964 |
| H-04 | 深色主题状态栏/导航栏图标对比度真机复核（配置变化/旋转/弹层） | 补账 L:4965 | not-run | 模拟器可复测配置变化；真机复核对比度 | User + QA | 真机 | 2026-12-04 补账 L | 自测报告:4965 |
| H-05 | 1.27 quiz 屏设备证据未取：听音模式实际音频、quiz 屏（听音/挖空）渲染截图、连字符键盘渲染截图 | 补账 N:5002、O:5009、P:5016 | **verified（2026-12-20 模拟器补证通过：渲染截图；听音实际音频 not-run）**：quiz 屏（听音/挖空）picker→题面→揭示自评全链截图+节点（听音在无 TTS 引擎模拟器按设计降级「本设备无离线朗读引擎，听音模式暂不可用。」，题面不露词、无播放按钮；挖空句 `____` 空位正常）；连字符键盘 4 行字母+底行「删除 / - / 空格 / 检查」入镜，逐键拼 `ice-cream` →「拼对了」9 格全「正确」、DB correct=true、spell_log correct=1；FATAL 0。**仍 not-run**：听音实际音频（模拟器无朗读引擎，需 TTS 引擎/真机）、show_length=true/横屏/小屏/系统键盘、retry/auto_advance 分支 | 模拟器 uiautomator 稳定导航后补截图；听音音频需 TTS 引擎/真机 | QA（截图）+ User（音频） | 模拟器/真机 | 2026-12-20 模拟器渲染截图补证通过（PM 评审） | 自测报告:5002,5009,5016；`qa/evidence/sim-20261220/H-05/`（result.md + 45 文件） |
| H-06 | 发音按钮 48dp 与 TTS 朗读真机复核 | 补账 L:4967 | not-run | 同 NR-01 | User + QA | 真机 | 2026-12-04 补账 L | 自测报告:4967 |

---

## E. 汇总与下一步

| 组 | 项数 | not-run | verified |
| --- | --- | --- | --- |
| A 门禁 notRunReasons | 10 | 2（NR-01/10） | 8（NR-03~08 模拟器补证；NR-02/09 真机老板验收） |
| B 交接 §2 追加 | 2 | 1（NT-11） | 1（NT-12，模拟器截图补证） |
| C 补账 V 真机 7 项 | 7 | 0 | 7（V-01~07 真机老板验收，R5 经 seq542） |
| D 历史真机留验 | 6 | 5 | 1（H-05，模拟器截图补证） |
| **合计** | **25** | **8** | **17**（模拟器 8 + 真机老板验收 9；老板安装包版本 seq534 确认 84；团队真机操作 D6 仍暂缓） |

**下一步优先级（建议）**
1. **P0（等用户档期/D6 解除）**：真机执行 V-01~V-07（清单已备 R1–R7）——覆盖 NR-02、NR-09、V-06 的 TalkBack、NT-11 录音回放。
2. **已完成（2026-12-20，模拟器补证 + 1.28.5(82) 复验）**：NR-04（进程被杀/断电注入）、NR-05（prefs 写失败注入）、NR-06（坏样本注入 + 正向合并导入；DF-03/DF-04 在 1.28.5(82) 复验通过）、NR-07（A2 升级 + B1/B2/B3 并发 + NR-07-EXT DF-02 实证）、NR-08（时间回拨/时区/DST 10 场景；DF-05 在 1.28.5(82) 复验通过）——见 `qa/模拟器补证记录-20261220.md`；NR-03（Doze force-idle 路径，1.28.5(82)：S1b 到点 defer→退出补投恰 1 次→重排次日，S2 边界注入通过）——见 `qa/evidence/sim-20261220/NR-03/result.md`；H-05（quiz 屏听音/挖空渲染截图 + 连字符键盘渲染截图，1.28.5(82)；听音实际音频 not-run）——见 `qa/evidence/sim-20261220/H-05/result.md`；NT-12（SAF 导入预览三文案 + 抽屉/自主小测/智能集合渲染截图，1.28.5(82)；确认导入落库/非 CSV 异常分支/集合多选 not-run）——见 `qa/evidence/sim-20261220/NT-12/result.md`。
3. **P1（QA，模拟器）**：本表内可自动化的设备截图/注入类补证已全部完成（NR-03~NR-08、H-05、NT-12 均于 2026-12-20 以 1.28.5(82) 在 emulator-5554 补证入库）；NT-12 残余（确认导入落库、非 CSV 异常分支预览、集合多选）与优化计划 v1.1 的 Q4 DF-02 清理路径复验、Q5 NR-RV-83（1.28.6(83)）随 QA 排期推进，不在本表行内。真机 Doze/省电与听感/振感仍随 P0。
4. **P2（需 PM 批准）**：NR-10 / V-07 量化基准（Macrobenchmark 模块属源码改动，QA 不改源码）。
5. **P2**：H-01~H-04、H-06 随真机批次顺带复核。

**变更记录**
- 2026-12-20（创建）：合并 gate notRunReasons 10 + 交接 §2 + 补账 V/W；补收补账 L/N/O/P/Q 历史留验；全部 25 项维持 not-run（当日仅跑 JVM 基线与只读证据核对，未做任何设备操作）。
- 2026-12-20（模拟器补证回填）：NR-04/05/06/07/08 在 emulator-5554 完成补证并登记 verified（模拟器证据，真机未验），详见 `qa/模拟器补证记录-20261220.md` 与 `qa/evidence/sim-20261220/`。要点：NR-06 在 1.28.2(79) 不通过（DF-03 崩溃级 / DF-04 UX 级）→ 1.28.5(82) 复验通过；NR-08 D/D2 记 DF-05（低·边缘）→ 1.28.5(82) 定向复验通过；NR-07-EXT：DF-02 数据层残留属实 / UI 不可达 / 本次无害（1.28.3(80) 已修）。not-run 口径：1.28.4(81) 单独复验取消记 not-run（被 1.28.5(82) 包含）、NR-08「02:30 不存在时刻」not-run、NR-04「翻面未评分→被杀」not-run、NR-04 原 B2/B3 注入无效（已由补轮覆盖）。A 组 verified 5 / not-run 5；全表 verified 5 / not-run 20。`/sdcard/Download/qa-good-v13.json` 已按 PM seq=331 约定删除。设备已还原基线并 unroot（终态 1.28.5(82)）。
- 2026-12-20（NR-03 回填）：NR-03 在 emulator-5554 以 1.28.5(82) 完成 Doze force-idle 路径补证（S1b 通过 · S2 通过，注入路径有效；见 `qa/evidence/sim-20261220/NR-03/result.md`，49 文件，MANIFEST 182 行），按 PM 裁定登记 verified（仅模拟器 force-idle 路径；真机 Doze/厂商省电、自然 Doze 时序、维护窗口投递、真机听感/振感仍 not-run）。首轮 S1a 遇模拟器 Watchdog 杀 system_server（环境侧，非 ciyi 缺陷，ciyi FATAL=0），按 PM seq=367 裁定重试一次（S1b）成功；软重启后 BOOT_COMPLETED 补投 1 条记为观察项（非 S1 口径路径）；S1b 补投发生在 unforce 后 81.7 s（系统派发时序）、通知复用同一 id 7303 为观察项。收尾 7/7 还原、auto_time/auto_time_zone 1/1、TZ GMT、unroot。A 组 verified 6 / not-run 4；全表 verified 6 / not-run 19。
- 2026-12-20（H-05 回填）：H-05 在 emulator-5554 以 1.28.5(82) 完成渲染类补证（quiz 屏听音/挖空 picker→题面→揭示自评截图+节点；听音在无 TTS 引擎模拟器按设计降级不泄题；连字符键盘 4 行+底行「删除/-/空格/检查」，逐键拼 ice-cream →「拼对了」9 格全「正确」、DB correct=true、spell_log correct=1；FATAL 0；见 `qa/evidence/sim-20261220/H-05/result.md`，45 文件，MANIFEST 227 行），按 PM 裁定登记 verified（仅渲染截图；听音实际音频 not-run：模拟器无离线朗读引擎，需 TTS 引擎/真机）。偏离均 QA 侧并留档（坐标未随格子换行刷新致 ice-creaz；夹具重复注入撞 spell_log attempt_key 唯一键 → 应用降级「同一拼写记录存在冲突，操作已取消」不崩溃，冲突保护按设计生效）。观察项（非阻断，转开发技术债候选评估）：默认隐藏长度时 9+ 字符两行格子致键盘下移 138px，底部操作行被安全区截断/判定反馈后出视口（页面可滚动、内容区「下一词」可见可用）。收尾 7/7 还原、finalize --rooted（uid=2000、GMT、auto_time=1、ciyi 停、/data/local/tmp 无残留）。D 组 verified 1 / not-run 5；全表 verified 7 / not-run 18。
- 2026-12-20（NT-12 回填）：NT-12 在 emulator-5554 以 1.28.5(82) 完成渲染截图类补证（导入预览三文案：全已存在/混合/全新增；DocumentsUI 打开即落 Downloads、点行即选；三次点「取消」后 DB 计数=基线、新词未落库；抽屉本体、自主小测出题页、智能集合六卡（新入待学 1072 词，其余 0 卡不可点）、新入待学词表页「共 1072 个，仅列前 400 个」截图齐；FATAL 0；见 `qa/evidence/sim-20261220/NT-12/result.md`，47 文件，MANIFEST 274 行），按 PM 裁定登记 verified（仅渲染截图类；仍 not-run：点「导入」确认后的落库、非 CSV（JSON/APKG/TXT）与异常分支预览（超大/空结果）、集合多选/BatchUndoBar/长列表滚动、真机 SAF）。非缺陷记录：CSV1 含数字词（qa-nt12-alpha/beta）被 `WordImporter.isPlausibleWord` 判不可信丢弃致「跳过 3 行」（2 数字词 + 1 空行），第 2/3 轮改用纯字母新词覆盖混合/全新增分支；设备侧 DB 文件字节因 WAL 变动但逻辑计数=基线，restore 后 7/7 逐字节还原。收尾 7/7 还原、finalize --rooted（uid=2000、GMT、ciyi 停、/data/local/tmp 与 /sdcard 夹具无残留）。B 组 verified 1 / not-run 1；全表 verified 8 / not-run 17。
- 2026-12-20（NR-RV-83 注记）：Q5 NR-RV-83 在 emulator-5554 以 1.28.6(83) 完成 8/8 项复验通过（换装/30 秒冒烟/O-1/O-2/O-3/NR-06 抽测/NR-05 commit 探针/收尾；见 `qa/evidence/sim-20261220/NR-RV-83/result.md`，86 文件，MANIFEST 445 行）：O-1 修复确认（chmod 500 写失败时 logcat「提醒排程写入失败，跳过本次闹钟设置」且 Pending 无 u0a149，与 1.28.2 旧观察相反）；O-2 成功提示「已恢复：新增 0 词 · 0 条进度」卡内 t1/t+3s/t+5s 持久（首屏滚动位被导航栏裁 6px、下滑后完整——转技术债候选/R1 清单）；O-3 选入新文件即清旧提示（changed-payload t1 槽位空）。NR-RV-83 属复验项不占本表 25 行，计数不变（verified 8 / not-run 17）。not-run：NR-06 未抽 gzip65/future/no-schema/v1/missing-table（82 已全量）、真实到点通知、t+3s/t+5s 精确采样、1.28.6 JVM 全量 QA 重跑、真机 D6。
- 2026-12-20（T11-R 注记）：T11-R 在 emulator-5554 以 1.28.7(84) 完成回归并通过（见 `qa/evidence/sim-20261220/T11-R/result.md`，111 文件，MANIFEST 556 行）：C0 在 1.28.6(83) 复现叠字（banner 外扩底 853 > wordHead.top 456，重叠 397px）证明夹具有效；核心断言 A1/A3/A6/A8 在 V0 默认/V1 小屏/V2 大字体 1.3/V4 crowded/V6 浅色全 PASS（V0 gap 66/196/275px、V4 gap 22px 即顶距 0 分支仍预留），V8 采纳（prefs 5/58、重启不再建议、wordHead 回 baseTop 456）、V9 忽略（prefs 10/50、重启再现属预期）PASS；全态 FATAL/ANR 0；收尾 restore 7/7、finalize --rooted、wm/density/font/rotation 复位。not-run（视口/帧率限制，按确认口径）：V3 短屏 1080×860 A1–A3（内容区仅 49px）、V5 横屏背面 A3（内容零高度）、V7 过渡帧（连拍约 1s/帧）；真机 D6、分屏/小窗/平板、84 JVM 全量 QA 重跑。观察裁定：①横屏+横幅内容压成 33px 细条/背零高度 ②短屏+横幅内容 49px 词头裁出 ③常驻手势说明在短屏/横屏压横幅按钮行 33px → 进 R1 排查清单 UI 域候选（P1 候选，R1 评审定级；③并入 TD-05 范围）；④83 浮层期间无障碍树畸变（84 各态正常）⑤忽略仅本会话 ⑥采纳瞬态消息未捕获 → 不立项。T11-R 属复验项不占本表 25 行，计数不变（verified 8 / not-run 17）；seq 388 横幅遮挡缺陷闭环。
- 2026-12-20（DF-06 开单）：R1-a D1 走查新发现崩溃类缺陷 DF-06（P0）：外部连接持 ciyi.db 写锁（BEGIN IMMEDIATE 注入）下词流翻面 → 约 4–5s 后 FATAL（SQLiteDatabaseLockedException code 5 SQLITE_BUSY @ WordRepository.refreshAchievements beginTransaction，2e147d8 行号 1840 ← MainViewModel.computeGoalView:1177 ← refreshDailyProgress 的 viewModelScope.launch:1217 无 try/catch，异常出协程主线程未捕获）；2/2 可复现，锁释放重启恢复。证据：ciyi_qa_work 工作目录 R1-a/UI/r1-td05a/（run1/run2 crash-logcat 完整栈+前后截图/nodes）。裁定：P0（崩溃类），不等 12-22 R1 评审，提前热修出 1.28.8(85)（Dev 修+QA 复验+PM 复核发布）；修法方向=refreshDailyProgress 协程内 try/catch 降级保留上次进度/提示重试 + refreshAchievements 锁失败回退 + 同模式未捕获点扫描清单。TD-05a（studyFailed 覆盖与 BottomBar 同底）因注入即崩记 not-run（被 DF-06 阻断），85 修复后恢复采集。本表 25 行计数不变（DF-06 属缺陷单不占 not-run 行）。
- 2026-12-21（真机老板验收登记 + DF-07/DF-08 开单）：老板真机验收 1.28.x（Friday seq526 转述；版本经 seq534 确认 1.28.7(84)，老板转述文案与源码措辞差异非缺陷）。登记：R1 通过→V-01/NR-02；R2 主流程通过→V-02（**DF-07 开单 P2→R1-c：同名标签重复添加无「该标签已存在」提示；根因=MainViewModel:1347 设 message 但详情页/标签 UI 无 message 渲染通道（仅 feed BottomBar 与拼写页渲染）；CONFLICT_IGNORE 保证不产生重复标签，无数据损害**）；R3→V-03；R4→V-04（单槽符合设计）；R5 待测→V-05 维持 not-run（CSV 已由 Friday 交老板）；R6 横屏/分屏/TalkBack 通过、≥48dp 手测 not-run→V-06/NR-09；R7 通过→V-07（**词表页无页内搜索入口而 hint 误导→R1-TXT-03 P2→R1-c；FR-01 页内搜索+A-Z 索引功能需求待 Dev 估时+评审排期**）。**DF-08 按偶发未复现记观察项、不开缺陷单（seq534：老板多次重试未复现；QA 模拟器侧大/损坏备份错误路径验证并入既有 NR-06 回归口径，不另派复现矩阵）**。计数：verified 16 / not-run 9（A 8/2、B 1/1、C 6/1、D 1/5）。
- 2026-12-21（seq534 补充）：① 真机版本确认 1.28.7(84)，登记口径去除「版本待确认」；② DF-08 关闭开单转观察（偶发未复现）；③ R5 老板首次用错入口：顶栏「导入词库包」仅接 ZIP 包，选 CSV 提示缺 manifest.json 属正确拒绝；正确入口=抽屉→词库区→「导入自定义词本」（副标题 CSV/JSON/TXT/APKG），Friday 已告知老板，R5 待正确入口重测后登记；④ 新增 UX/文案候选 R1-TXT-04（P2→R1-c 评审）：顶栏导入图标/「导入词库包」与抽屉「导入自定义词本」文案易混淆，建议入口文案/副标题区分或引导，不另开缺陷单。
- 2026-12-21（seq542）：R5 真机通过（老板按正确入口抽屉→「导入自定义词本」选 CSV：预览/只补空不覆盖/新词入库/重复导入均正常）→V-05 verified、NR-02 全 7 项闭环；计数 verified 17 / not-run 8（A 8/2、B 1/1、C 7/0、D 1/5）。新增体验优化候选 **FR-02（P2→R1-c 评审，非 bug）**：搜索页点词详情返回后光标停查询串开头（ExtrasScreens SearchScreen：OutlinedTextField value=String vm.searchQuery + LaunchedEffect focus.requestFocus() 未设 selection）；建议改 TextFieldValue 或聚焦时置 TextRange(query.length) 使光标停末尾；估时约 0.1–0.2 人日（待 Dev 确认）+QA 抽验；排期建议 R1-c（12-25~31，1.28.11(88) 起）与 FR-01/TXT 批同评审。
- 2026-12-21（RV-85 复验回填）：QA 在 emulator-5554 以 1.28.8(85) 完成复验（qa/evidence/sim-20261220/RV-85/ 58 文件、MANIFEST 614 行，我核 614/614 OK、restore 7/7 逐字节、FATAL/ANR 0）：**DF-06 → verified（模拟器 85）**：BEGIN IMMEDIATE 持锁 30s+翻面 ×2 进程存活（对比 84 同注入 4–5s 崩），logcat W/CiyiGoal + SQLiteDatabaseLockedException(code 5) 全栈、降级 message「进度刷新失败，已保留上次结果，可重试」、studyFailed 覆盖层+重试后词流恢复、学习统计前后逐字一致（旧值保留）；**T12 → verified**：提交后 T0+0.8/3.4/10.0s 截屏+节点无 UndoBar/无「已记录/已更正/专项」反馈（改判亦无）、抽屉撤销 DB progress/review_log/undo_stack 1→0 且 learning_events revoked、集合 BatchUndoBar 仍在且撤销 4→3、非提交 message 与 studyFailed 保留、30s 冒烟 FATAL 0；**DF-08 → 关闭观察项**：v13 缺 word_tags（校验和正确）→ 红字「备份缺少字段 word_tags」+不弹预览窗=正确拒绝（与老板现象一致），legacy v2 极简备份预览窗正常（旧版兼容），未复现竞态/SAF 间歇失败；**TD-05a/R1-UI-04 → 确认 P2 视觉遮挡**（DF-06 降级给出 studyFailed 稳定态：覆盖层标题 [274,1955][806,2021] 与卡背提示 [182,1959][315,2025] 交叠、BottomBar message 同锚点），R1-c 修；抽屉撤销入口初始滚动位被导航栏上缘裁切（需滚到底）=观察不立项（滚动可达）。环境披露接受：上一轮 84 BM connected gradle 收尾卸载 app 致 data 丢失→本轮全新装 85（新 uid u0_a150）+perf base.tar 还原 7 文件逐字节一致；emulator 负载飙升 adb reboot 一次恢复；**screen_off_timeout=max/stayon true 未回退（已披露）→ 要求 BM 收尾回退**。not-run：补签/取消补签 guard 设备抽测（JVM 覆盖）、真机 D6、85 JVM 全量 QA 重跑。本表 25 行计数不变（verified 17/not-run 8；DF-06/T12/DF-08 属缺陷/复验单不占行）。
