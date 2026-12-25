# ciyi 1.29.0(90) 验证简报（QA · 模拟器）— 2026-12-26

> 口径：PM seq=1020（夜间折扣窗 22–08）。设备 emulator-5554（AVD ciyi_test，Android 15），`adb root`。
> 被测件：Release v1.29.0-90 / commit `16a7e39`；APK `dist/ciyi-1.29.0-90-release-274be827…c66e.apk`（9,854,762 B）。
> 结论：**K0 通过；F-89-1 恢复往返 90 通过（先红后绿）；WS5/B 关键路径 全部通过**（含 debug seam 下载/取消/校验错拒/重下/删除/删空/重拉不复活/网络审计）；**无新增阻塞缺陷**；2 条观察（均非阻塞）；3 类 not-run 如实披露。
> 收尾：03:03 还原 90 干净基线（7 文件 IDENTICAL / preflight 90 match=YES / finalize --rooted / uid=2000 / fatal=0 / 无 qa_* / DNAT 与 CA 挂载与 seam 全部撤除）。

## 1. 结论总表

| 项 | 结果 | 证据（工作目录 `A:\projects\ciyi_qa_work\sim-20261220\R1-c-90\`） |
|---|---|---|
| K0 出件核对（sha/证书/5 权限/覆盖 7 文件 IDENTICAL/preflight/wcag） | ✅ PASS | `state/install90.log`、`state/deliverable-check.txt`、`state/before-install.sha256`、`state/after-install.sha256`、`state/preflight.out`、`a11y/wcag-90-full.md` |
| F-89-1 恢复往返回归（先红 89 → 后绿 90） | ✅ PASS | `td06/f891-a.log`、`td06/f891-b.log`、`td06/snapshot-90-*.txt`、`td06/exports/fixtureA90-export.json`、`td06/f891*.nodes.txt`；89 红对照见 `R1-c-89/td06/{exports-index.txt,snapshot-restored.txt,restore-06-detail.nodes.txt}` |
| WS5/B 删除全库/残留=0/删空空态/重拉不复活（release 90） | ✅ PASS | `ws5/ws5-release.log`、`ws5/0*-*.nodes.txt` |
| WS5/B 下载/取消/sha 错拒/size 错拒/需升级/重下/删除残留（debug seam） | ✅ PASS | `ws5/ws5-debug-b.log`、`ws5/db-*.nodes.txt`、`ws5/server-requests.log` |
| 网络审计（白名单 GET 无体 + 静态入口） | ✅ PASS（范围见 §5） | `ws5/net-audit.txt`、`ws5/net-audit-static.txt`、`ws5/server-requests.log` |
| 收尾/终态 | ✅ PASS | `wrapup/wrapup.log`、`wrapup/restored.sha256`、`wrapup/preflight.out`、`wrapup/post-final.txt` |

## 2. K0 出件核对（02:12，release 90）
- 主机：`274be827febb11c1bd0c9323ebbe2aafbb04a1702aa8130b148db795c1ffc66e` / **9,854,762 B**（match=YES）；apksigner 证书 SHA-256 `b0bc9cd88819dbb4deb3e833952ada9415468ce39baa10e331b5e538db8b2079`（DN CN=ciyi, OU=release）；aapt2 `com.ciyi.app` versionCode **90** / versionName **1.29.0** / targetSdk 37 / 非 debuggable。
- 权限：`ws6-assert update-perms --expect 5` → **PASS**（`["DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION","INTERNET","POST_NOTIFICATIONS","RECEIVE_BOOT_COMPLETED","RECORD_AUDIO"]`，extra=[]，**无 REQUEST_INSTALL_PACKAGES**）。
- wcag v2 全表：`TOTAL=168 FAIL=0`（`a11y/wcag-90-full.md`）。
- 设备：装前 89/1.28.12 + 基线 7 文件 IDENTICAL（RV-85）→ `install -r 90` **Success** → 90/1.29.0、设备 APK sha=`274be827…`、**7 文件 IDENTICAL**（覆盖保留数据）；`preflight R1-c-90 --apk-sha256 274be…` → `match=YES`。

## 3. F-89-1 恢复往返回归（先红 → 后绿）
- **先红（89 路径，K4 既有证据 `R1-c-89/td06/`）**：导出 JSON `recalls=2:MANUAL` → 89 卸载重装后替换全部恢复 → DB `7828:AUTO`（`snapshot-restored.txt`）；详情无「手动标记」段仅「语境回忆 · 回忆 1 次」（`restore-06-detail.nodes.txt`）。
- **90 绿 A（89 产出的夹具 A 导出件 → 90 restore）**：设置→备份与换机→从备份恢复→选 `ciyi-backup-20261224-1908.json`→替换全部→确认替换 → 提示「已恢复：新增 7826 词 · 1 条进度 · 1 条复习记录 · 1 条卡片夹」；DB `sense_recall_events` = **`7828:MANUAL`**（manual=1，word_tags=1，folders=2，folder_items=1，progress=1）；详情滚动见「手动标记」+「手动 · 12-24 19:01」+ desc「删除手动回忆：系统；体系；…」（`f891b-01-detail-manual.nodes.txt`；`f891a-05-detail` 首屏在折叠下方）；appfatal=0。
- **90 导出**：设置→导出完整备份 → `/sdcard/Download/ciyi-backup-20261225-1819.json`（5,287,358 B，sha256 `438c5a25…b4d4c`）→ 拉回 `td06/exports/fixtureA90-export.json`：`schema=13 recalls=[{lex:7828,sense:00000002-0000-4000-8000-000000000002,source:"MANUAL",grade:5}] word_tags=["7828:qatag"] folders=2(卡片夹),3(qafolder) items=1 progress=1`。
- **90 绿 B（卸载重装 90 干净 → 从 90 导出件恢复）**：`uninstall Success` → `install 90 Success`（新 uid 10160）→ 跳过引导（「稍后设置」）→ 替换全部恢复 90 导出件 → 提示「已恢复：新增 7826 词 · 1 条进度 · 1 条复习记录 · 1 条卡片夹」；DB recalls = **`3848:MANUAL`**（新库 lexicon 重映射 7828→3848；manual=1，tags=1，folders=2，items=1，progress=1）；详情「手动标记」=1 +「删除手动回忆」desc `[765,1785][925,1917]` +「手动 · 12-24 19:01」；点「删除手动回忆」`[845 1851]` → **manual=0 recalls=0 revoked=0**，详情 手动标记/删除/语境回忆 均 0；appfatal=0、pid 稳定。
- 结论：**F-89-1 在 90 上修复成立（MANUAL 保留 + 详情手动回忆入口可见可用）**；对照 89 红证据一致。

## 4. WS5/B 关键路径
### 4.1 release 90（无网：生产端点不可达 → 本地列表+错误提示）
- 包管理页（抽屉「词库包管理」）：加载后 `indexError=「无法连接网络或连接超时，请检查网络后重试」`+「重试」；rows 4 库「本地 / 3846 词 · — (本地)」等，删除按钮可用（`01/02-*.nodes.txt`）。
- 删除内置库：六级（id=3, builtin=1）→ 对话框「删除词库？」+「将删除「六级」词库及本机下载的包/缓存；学习记录保留（挂到 -1），卡片夹与个人内容保留。此操作不可…」→ 确认 → 提示「已删除「六级」词库，学习记录、卡片夹与个人内容保留」；**banks 4→3、bank_words 19158→13724（-5434）**；残留：`cet6` 库=0、bank_words(bank3)=0、prefs 键=0、cache 包文件=0、files=0；`ciyi_packs.xml` 保留 `asset_seed_cet4=3`。
- 删空：逐个删除剩余（四级/考研/雅思，均 builtin）→ **banks=0 bank_words=0 study_resume=0 undo_stack=0**、review_log/learning_events 归属置 -1（rl_m1=1、le_m1=2）；包管理页「还没有词库」+「去词库页下载内置词库，或导入自己的词本」；首页空态「还没有词库」+「下载词库」+「导入自定义词本」。
- 重拉不复活：冷启后 `banks=0`、仍「还没有词库 / 下载词库」、appfatal=0；`ciyi_packs.xml` 仍仅 `asset_seed_cet4=3`（NO_REVIVE 生效）。

### 4.2 debug seam（packs 未发布 → 本地 HTTPS 测试端点；仅调试）
- 环境：干净 16a7e39 树构建 `app-90-debug-clean.apk`（13,964,866 B / sha256 `efe6f237…459e`，BuildConfig.DEBUG=true）；QA CA + server 证书（SAN tiandu1.github.io 等 4 域）经 zygote 挂载注入系统 CA 目录（仅本机测试环境，收尾已撤除）；`iptables -t nat` DNAT 443→10.0.2.2:8443；seam `externalFilesDir/pack_index_endpoints.txt`（release 恒不读，源码 `packIndexEndpointsForClient`）。
- **索引加载**：`GET /ciyi/seam90-packs.json?t=…` → 200；rows：四级「已下载 3846 词 · 301 KB」、六级/考研/雅思「可下载 5434/4800/5078 词 · 387/361/357 KB」，无报错。
- **下载成功（六级）**：对话框「下载词库包？」+「将下载并安装「六级」（387 KB）；学习进度按词保留。」→ 确认 → 提示「已安装「六级」：5434 词，新增 1984 词」；banks 1→2、bank_words 9280；行态变「已下载」；`cache/packs` 空（导入后删 zip）；服务端 `GET /ciyi/pack-cet6-v3.zip 200 395982B`。
- **取消（慢速考研）+ 重下**：进度条「正在下载 53%（196608 / 369481 字节）」+「取消」；点取消 → 提示「已取消」、行回「可下载」、`cache/packs` 空、kaoyan 库=0；服务端 `slow aborted by client sent=…`；再正常下载 → 「已安装「考研」：4800 词，新增 341 词」、banks=3。
- **sha256 错拒（更新态 v4，sha=0×64）**：对话框「更新词库包？」+「将按最新包重建「六级」词库顺序，已学进度按词保留。」→ 确认 → 提示「下载校验失败，已删除临时文件，请重试」；cet6 仍 v3、banks=3、cache 空；服务端 2 次 GET（重试上限）。
- **size 错拒（更新态 v4，size+12345）**：提示「下载文件大小不符，已删除临时文件，请重试」；cet6 仍 v3、cache 空。
- **非白名单 URL**：清单含 `http://example.com/...` → 清单整体被拒：「词库清单无效或已过期，请稍后重试」+「重试」（解析层 `isAllowedUrl` 校验；未向 example.com 发任何请求，服务端日志无该域）；旧索引保留（后续误触旧索引更新只走白名单旧 URL，得 size 不符文案）。
- **需升级 App（minAppVersion=99）**：六级行「需升级 App」+「5434 词 · 387 KB (需升级 App)」+「需升级 App 后下载」（无可点下载按钮）。
- **重新下载**：对话框「重新下载词库包？」→ 确认 → 「已安装「六级」：5434 词」；banks=3；cache 空。
- **删除已下载包（六级）**：提示「已删除「六级」词库，学习记录、卡片夹与个人内容保留」；banks 3→2；残留扫描：`cet6_bank=0`、bank_words 8646、`cache/packs` 目录已删、prefs `cet6` 键=0、`$DATA/files` cet6 文件=0、外部 files cet6=0；`ciyi_packs.xml` 仍 `asset_seed_cet4=3`；appfatal=0。

## 5. 网络审计（本环境范围）
- 服务端请求日志（`ws5/server-requests.log`，19 条 HTTP）：**GET 19/19、非 GET=0、带请求体=0（body=0 全部）**；`host` 全部 `tiandu1.github.io`；路径仅 packs 索引（seam90-*.json，带 `?t=` 防缓存）与 `pack-*.zip`（含 slow 节流 1 条）；UA 为 `ciyi`（索引）与 `Dalvik/2.1.0 (… Android 15 …)`（zip 下载 HttpURLConnection 默认）；请求头仅 `cache-control,pragma,accept,connection`。
- 静态（`16a7e39`）：全仓网络入口仅 `DownloadClient.kt:40` `URL(url).openConnection() as HttpURLConnection`；`requestMethod = "GET"`、无 `setDoOutput/getOutputStream`、无 Cookie/deviceId/androidId；白名单 5 域且仅 https/默认 443；主清单 5 权限（含 INTERNET，无 REQUEST_INSTALL_PACKAGES）。
- 12 条 `TLS_CLIENT_ERROR`（CERTIFICATE_UNKNOWN）：为 CA 生效前的手动尝试与自动更新检查（WS6 接线随 90 出件）对未覆盖域名/证书的握手失败，**未形成任何 HTTP 请求**。
- **局限（not-run 如实披露）**：① packs 资产尚未发布 → 真实公网下载/真实 gh-pages 索引 未验；② 未以 `-tcpdump` 重启抓包，审计基于端点服务端日志+静态入口；③ 85→90 覆盖安装 未验（本轮为 89→90）；④ 真机 未验。

## 6. 观察（非阻塞，供 91 参考）
- **O-90-1（文案一致性，低）**：删空后首页空态按钮为「导入自定义词本」，与 89 TXT 统一的「导入词本」（顶栏/抽屉）不一致（90 新空态引入）。建议 91 统一为「导入词本」。
- **O-90-2（说明）**：非白名单 pack URL 在清单解析层即被整份拒绝（提示「词库清单无效或已过期，请稍后重试」），「下载地址不受信任，已停止下载」为 DownloadClient 层兜底文案（JVM 覆盖）；行为安全，仅提示语与“下载地址”字面略有差异。
- **O-90-3（说明）**：90 主清单已含 INTERNET，WS6 自动检查（预留接线）会在启动时尝试拉取 latest 清单并在无网/证书不符时静默失败；WS6 正式启用/授权按计划在 91（REQUEST_INSTALL_PACKAGES 仍 staged）。

## 7. 收尾终态（03:03）
- 撤除测试环境：DNAT 规则已删（nat OUTPUT 空）、CA bind mount 已 umount（zygote 145/145）、`/data/local/tmp/qa_cacerts`、`/data/misc/keychain/cacerts-added`、外部 files 目录（含 seam）、QA 新导出件已删；QA node 服务端已停。
- 卸 debug → 装回 **release 90**（设备 APK sha `274be827…`）→ 基线还原 7 文件 **IDENTICAL** → 配置复位（1080×2340/440、font_scale 1.0、accel_rot 1、user_rot 0、screen_off_timeout 60000、stay_on 0、DARK）。
- `preflight R1-c-90` `match=YES`；`finalize --rooted` → `uid=2000(shell)`、pid 空、`90/1.29.0`、`fatal_after_finalize(app)=0`、无 `/data/local/tmp/qa_*`、无 `/sdcard/Download/qa-*`。**设备持 90 干净基线（未 root）**。

## 8. 产物 / 归档 / 待提交
- 工作目录：`A:\projects\ciyi_qa_work\sim-20261220\R1-c-90\`（png/raw xml/base.tar/debug APK/tls 密钥留工作目录）；本简报 `R1-c-90/REPORT.md`。
- 仓库证据：`qa/evidence/sim-20261220/R1-c-90/`（文本：log/nodes.txt/txt/md/sha256）+ `MANIFEST.sha256` 更新。
- 待 PM 提交（QA 未 commit）：`qa/R1-c-90-验证简报（QA）-20261226.md`、`qa/evidence/sim-20261220/R1-c-90/`、`qa/evidence/sim-20261220/MANIFEST.sha256`。
- 未跑（余量/后续窗）：真实公网 packs 下载与真实网络审计（待 packs 发布）、85→90 覆盖、真机；全矩阵补验余量（PERF-02/03/04、A11Y-03 主用例、R0–R6、TD-06 余例）接续。

## 9. 余量补验（03:07–03:43，90 实机 + 脚本修正）
> 说明：03:03 首轮 wrapup 因 QA 脚本竞态（`adb exec-in` 返回早于 tar 解包完成 → `chown -R` 先于文件写入，文件属主残留旧 uid）导致 03:07 复跑时 App 读不到数据（首页「还没有词库」，DB 实为 4 库）——**QA 收尾脚本问题，非产品缺陷**（覆盖安装 uid 不变不触发）。已复赋属主（find -not -user=0）恢复；wrapup 脚本已加「解包后校验/重试 chown」（二次收尾 `chown try1 left_not_owner=[0]`）。以下余量项在修正后的 90 基线上执行，03:42 重新收尾终态同 §7（uid 10163→finalize uid=2000；`prepare finished … banks=4` 复核数据可读；preflight match=YES；fatal 0）。
- **R3 TD-07 写类持锁抽验 3 处（90）PASS**（`r3/r3-write.log`）：
  - markSenseRecalled：`W ciyi markSenseRecalled 失败：database is locked (code 5 SQLITE_BUSY)`，manual 0→0；解锁重试 0→1；
  - addWordTag：`addWordTag 失败：database is locked (code 5 SQLITE_BUSY)`，word_tags=0，ScreenMessage「添加标签失败，请重试」PASS；重试 → 1、chip 在；
  - deleteManualRecall：`deleteManualRecall 失败：database is locked (code 5 SQLITE_BUSY)`，manual 保持，ScreenMessage「删除手动回忆记录失败，已保留上次状态，可重试」PASS；重试 → manual−1、条目消失；全程 appfatal=0。
- **A11Y-03 主用例（设置→卡片字段顺序）PASS**（`a11y03/a11y03.log`、`a11y03-*.nodes.txt`）：上移/下移按钮全部 **132×132px**（48dp@440，≥132 阈值）；点「下移音标」→ 行序 词性→中文释义→音标→例句，prefs `card_display.order` `[PART_OF_SPEECH,PHONETIC,MEANING,…]`→`[PART_OF_SPEECH,MEANING,PHONETIC,…]`；冷启重进设置行序保持（持久化）；点「上移音标」恢复默认（prefs 回读一致）。注：过程中一次脚本取旧坐标误触致顺序偏移，已按规范恢复默认并留痕（非产品问题）。
- **TD-06 余例 04/05 PASS**（`td06/td06-rest.log`）：
  - 04 恢复预览「取消」：预览含 替换全部/合并导入/取消；点取消后对话框关闭，业务表计数不变（`0/0/1/1/0/1/1`），compare 仅 `study_resume` 会话摘要随回前台重存变化（预期噪声）；
  - 05「合并导入」：提示「已恢复：新增 0 词 · 1 条进度 · 1 条复习记录 · 1 条卡片夹」；计数 `0/0/1/1/0/1/1 → 1/1/1/2/1/2/2`（progress+1、review_log+1、word_tags 同标签不重复=1、card_folders+1、folder_items+1、MANUAL 事件本机+备份两条并存=2）；appfatal=0。
- **R0 默认回归页走查（90）PASS**（`r0/r0-walk.log`）：feed 背（档位 生词/模糊/熟词 + hint）→ 正（legend）→ 抽屉（词忆/词库包管理/导入词本/设置）→ 搜索（system 6 命中）→ 详情（词条详情+释义）→ 学习统计（自定义在）→ 拼写（26 字母键渲染）→ 回刷卡 → 顶栏「导入词本」（打开系统文件选择器 DocumentsUI）→ 设置（外观/卡片字段分组展开）→ 词库包管理（header + 本地行）；**fatal=0 anr=0 pid 不变**。
- **未跑（如实）**：PERF-02/03/04（89 已由 JVM `R1cWiringTest` 覆盖：goalCache/longSessionPrune/autoSnapshotOutsideTx；本窗未做设备侧性能量测）；R2 键盘 A~I 抽样（`7358b9b→aa37a28` 与 `aa37a28→16a7e39` 的 app/src/main diff 均未触 Spell/Keyboard 代码；R0 已见拼写页 26 键）；TD-06 03 legacy/08 中断；BM 可选（未跑）。

## 10. 余窗补验（03:47–04:42）：TD-06 余例收尾 + WS6 预演 + F-90-1
### 10.1 TD-06 余例（90 实机，`td06/td06-rest2.log`）
- **TD06-06 替换全部（覆盖异态）PASS**：先替换全部得夹具 A 态（`1/1/1/2/1/1/1/4/19158`）→ SQL 造异态（额外 MANUAL，manual=2）→ 再从导出件替换全部 → 计数回 `1/1/1/2/1/1/1/4/19158`（异态独有条目被覆盖，manual 2→1）。注：每次「替换全部」重新导入 lexicon 行（id 7828→15654…），compare 的 DIGEST/ID 差异仅源于 id 重映射，语义计数一致。
- **TD06-08 恢复中断 PASS**：异态（manual=2）→ 替换全部→确认替换 → **+0.25s `am force-stop`**（pid 为空）→ `PRAGMA integrity_check`=ok → 重拉 feed 正常（卡片 government、无「还没有词库/载入失败」，appfatal=0）→ 计数保持异态 `1/1/1/2/1/2/2/4/19158`（事务回滚，旧态完整，无半写）→ 再次替换全部恢复成功 → `1/1/1/2/1/1/1/4/19158`（manual=1）。
- **TD06-03 legacy-v2 预览（90 复核）PASS**：push `qa-bad-df08-legacy-v2.json` → 从备份恢复选入 → 预览「1 个词库 · 1 个单词」+ 替换全部/合并导入 → 取消 → 计数不变。
- **TD06-11 统计读数（轻）PASS**：恢复后开「学习统计」→「今日目标 10 个不同单词」「还差 10 个 · 今天已学 0 个」；DB `progress=1 review_log=1 今日(本地日界)=0`（夹具事件为 12-24）→ 一致，无负值。

### 10.2 WS6/A 更新流 QA 预演（90 release + QA 本地 HTTPS 端点，`ws6-rehearsal/`）
> 目的：准备 91 验收脚本/用例并在 90 已落地的 WS6 客户端流上预演（安装步骤 90 无权限/provider，按预期暴露 F-90-1）。端点接管生产路径 `github.com/.../releases/latest/download/latest.json`（DNAT 443→10.0.2.2:8443 + QA CA 注入 zygote/init 系统 CA，收尾已撤）。
- **通过**：冷启自动检查→弹窗「发现新版本 v1.29.1 (91)」/当前版本 1.29.0 (90)/稍后/立即更新（`ws6-assert dialog` bad=0，prefs last_attempt 更新）；下载 9.8MB 真实 APK 载荷→「安装包已下载并校验通过。」+「继续安装」/pending=91/`update-91.apk` 9,854,762 B/无 .part；取消（slow 21%→取消→回 Available、缓存清空、服务端 aborted）；手动检查 uptodate→「已是最新版本」；minSdk 99→「当前系统版本不满足新版本要求」；badhash→2 次重试后拒（缓存清空、pending 清、无 .part）；24h 节流（近期 last_attempt→冷启 0 请求；=1→请求+弹窗+last_attempt 更新）；enabled=false→冷启 0 请求；设置卡断言 bad=0（标题/开关/当前版本/检查更新/文案）；端点日志全 GET、body=0、host=github.com。
- **F-90-1（新发现，P1 建议，条件触发）**：90 上「继续安装」→ `java.lang.SecurityException: Need to declare android.permission.REQUEST_INSTALL_PACKAGES to call this api`（`UpdateInstaller.canRequestPackageInstalls:77`←`install:94`←`MainViewModel.continueInstall:1198`←`AppRoot.kt:581`）→ 崩溃；重拉无弹窗/无「继续安装」（pending+apk 残留不续装），再查再崩。根因：90 已带 WS6 客户端 UI+自动检查（INTERNET），但 REQUEST_INSTALL_PACKAGES/FileProvider staged 到 91；**当前 latest.json 未发布故 90 日常不触发；91 发布 latest.json 后 90 用户命中此路径**。证据：`ws6-rehearsal/{u10-crash.log,u10-crash-fatal.txt,u10-crash-focus.txt,u10-crash-screenshot.png,u10-before-tap-crash.nodes.txt,u10-after-relaunch.nodes.txt}`；11 字段与处置建议已报 PM（seq=1050）。QA 不修代码。
- **QA 工具修正**：本地端点 APK 必须流式发送（`createReadStream().pipe`；一次性 `res.end` 在 ~90% 被客户端 IOException 中断）；`ws6-assert` 触控断言（Compose dump 无 clickable wrapper → 有容器才量，否则 INFO 以源码/测试为准）、`--enabled` 兼容 1/0/true/false 且 absent=默认 true。
- **产出（待 PM 提交）**：`qa/WS6-A-91-验收执行单与用例（QA）-20261226.md`（K0 91 + U1–U15 用例 + 环境/收尾/局限）、`tools/qa/ws6-serve.cjs`、`tools/qa/ws6-set-prefs.cjs`、`tools/qa/ws6-audit-91.sh`、`tools/qa/ws6-assert.cjs`（修正）。
- 未跑：真实 GitHub latest.json/APK（待 91 Release）；真机 D-A3（老板）；pcap（服务端日志+静态替代）；U12 备份不含更新 prefs（90 预演未跑）。

### 10.3 余窗终态（04:42 收尾）
- 撤 DNAT/CA 挂载/qa_cacerts/seam/端点；卸重装回 release 90（sha 274be827…）；基线还原 7 文件 IDENTICAL（`chown try1 left_not_owner=[0]`，并清 cache/updates、cache/packs）；preflight 90 match=YES；finalize --rooted → uid=2000 / pid 空 / 90·1.29.0 / fatal 0 / 无 qa_*；`wrapup/wrapup.log`。

## 11. WS5/B 真实公网验证（packs 发布后，05:49–05:16；90 release，无 seam/DNAT/CA 全真实生产路径）
> 背景：老板批准 packs 对外发布（4× `pack-<id>-v3` Release tag + gh-pages `packs.json`，PM 执行）。本段在 90 release（sha 274be827…）上走真实公网。
- **packs.json 公网**：`https://tiandu1.github.io/ciyi/packs.json` 设备 NetProbe `httpCode=200 bytes=2097`（两次）；主机拉取 200 / 2097 B / sha256 `d0917261…8ea09` 与仓库 `release/packs.json` **IDENTICAL**（`ws5-public/packs-gh-pages.json` 留工作目录）。
- **4 个 Release 资产交叉核对**（gh API，`ws5-public/probe.log`）：4 tag 均 target=a14f3cc、非 draft/pre；asset size/digest 与 packs.json 逐一吻合（cet4 308212/54d54d1c…90e2；cet6 395982/508608b9…b50f；kaoyan 369481/1786d5f2…d259；ielts 365366/e6d8c16d…42f8）。
- **设备侧真实下载（App 内，生产 URL：github.com→release-assets.githubusercontent.com 302→200）全部成功**（`ws5-public/final.log`、`fin-*.nodes.txt`）：
  - 重新下载：四级 5s「已安装「四级」：3846 词」；考研 5s「已安装「考研」：4800 词」；雅思 5s「已安装「雅思」：5078 词」；六级（首轮）9s「已安装「六级」：5434 词」；每次后 `cache/packs` 空（无 .part/.zip）；
  - 删除六级：msg「已删除「六级」词库，学习记录、卡片夹与个人内容保留」；banks 4→3、bank_words 19158→13724；残留 cache=0 / prefs=0 / files=0；`ciyi_packs.xml` 保留 `asset_seed_cet4=3`；
  - 真实「下载」六级（全新安装）：5s「已安装「六级」：5434 词」、banks=4、cet6 库=1、cache 清空；
  - 再删除六级：banks=3、残留 cache/prefs=0；appfatal=0、pid 稳定。
- **本网络对 github.com 不稳定（如实披露）**：设备 NetProbe 首轮 `github.com` TCP connect 12s 超时（解析 20.247.166.64）、`raw.githubusercontent.com` TLS reset；主机 curl/node 曾 ECONNRESET；但 `tiandu1.github.io`=200、`api.github.com`=200、`objects.githubusercontent.com` TCP/TLS 可达；随后网络恢复时主机 node 直连 github.com 抓 kaoyan zip 成功（655ms 369481 B），App 全部下载成功。期间失败尝试（四级/考研/雅思首轮 ~0% 卡住）App 表现：提示「无法连接网络或连接超时，请检查网络后重试」、行回可下载、缓存清空、无崩溃（优雅失败）；重试即成功。→ 结论：**packs 公网发布物（索引+4 资产）可用；本环境对 github.com 间歇阻断为网络环境因素，非产品缺陷**；建议用户侧网络异常时重试（应用内已支持重试）。
- 收尾：`tools/r1c90-restore-base.sh` 还原 90 基线（7 文件 IDENTICAL、chown left=0）→ 转 91 K0（91 验证另见 `qa/R1-c-91-*.md`）。
