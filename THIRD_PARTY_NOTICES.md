# 第三方数据与许可

词忆内置词库由 `tools/build_banks.mjs` 生成，数据来源如下。

| 来源 | 用途 | 许可 | 链接 |
| --- | --- | --- | --- |
| ECDICT | 词条、音标、释义 | MIT | https://github.com/skywind3000/ECDICT |
| Tatoeba | 英文例句与中文译文 | CC-BY 2.0 FR | https://tatoeba.org |

许可证原文随 APK 一起打包在 `assets/packs/licenses/` 中：
- `ECDICT-LICENSE.txt`
- `TATOEBA-NOTICE.txt`

词库包中的例句以 `tatoeba:<句子ID>` 标注，可在 https://tatoeba.org 查询原句与贡献者。
