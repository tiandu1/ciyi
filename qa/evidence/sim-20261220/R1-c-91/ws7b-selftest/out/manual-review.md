# WS7-B 例句生成 · QA 抽检人工评审表（自动生成骨架）

- 批次文件 3 个 / 总条目 30 / 抽检 30 条（100.0%，seed=7fa62755761bc39c）
- 自动校验 FAIL 40（样本内 40）/ WARN 0；先处理 FAIL 再人工评审

评审口径（每项 通过/问题）：① 词义匹配（例句用法与词头/词性/释义相符）② 译文准确（无错译/漏译/增译）③ 例句自然（语法/搭配地道）④ 无虚构（不编造事实/常识/数据）⑤ 简体 strict（无繁体/异体字）⑥ 目标词恰现一次 ⑦ 搭配自然 ⑧ 难度适配（tier）——**错译/虚构 = Critical，命中即该批返工重生成**；其余轻微问题记 note 并汇总率。

| # | id | headword | example_en | example_zh | collocation | 自动 | ①词义 | ②译文 | ③自然 | ④无虚构 | ⑤简体 | ⑥恰现 | ⑦搭配 | 结论 |
|---|----|---------|-----------|-----------|------------|------|------|------|------|--------|------|------|------|------|
| 1 | w3 | abstract | We should abstract this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | abstract habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 2 | w4 | academic | We should academic this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | academic habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 3 | w5 | accept | We should accept this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accept habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 4 | w107 | accident | They will accident the plan together. | 他们会一起执行这个计划。 | plan accident | ok | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 5 | w108 | accompany | We could accompany <b>this</b> code quickly. | 我们可以快速完成这段代码。 | accompany code | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 6 | w100 | abandon | We should abandon this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | abandon habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 7 | w205 | accept | We should accept this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accept habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 8 | w209 | accomplish | We should accomplish this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accomplish habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 9 | w206 | access | We should access this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | access habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 10 | w109 | accomplish | We should accomplish this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accomplish habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 11 | w106 | access | Running every morning helps me access my stress. | 每天早上跑步帮助我缓解压力。 | access stress | ok | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 12 | w102 | absorb | This is a short sentence. | 这是一个短句。 | absorb test | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 13 | w105 | accept | She did accept the plan and then accept it again. | 她两次执行了计划。 | accept plan | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 14 | w104 | academic | They will academic the plan | 他们会执行这个计划。 | academic plan | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 15 | w101 | ability | We should ability this old plan today. | 這個方法很有效。 | ability plan | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 16 | w200 | abandon | We should abandon this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | abandon habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 17 | w2 | absorb | We should absorb this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | absorb habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 18 | w203 | abstract | We should abstract this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | abstract habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 19 | w0 | abandon | We should abandon this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | abandon habit | ok | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 20 | w208 | accompany | We should accompany this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accompany habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 21 | w207 | accident | We should accident this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accident habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 22 | w6 | access | We should access this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | access habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 23 | w1 | ability | We should ability this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | ability habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 24 | w9 | accomplish | We should accomplish this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accomplish habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 25 | w201 | ability | We should ability this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | ability habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 26 | w202 | absorb | We should absorb this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | absorb habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 27 | w204 | academic | We should academic this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | academic habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 28 | w103 | abstract | He was able to abstract the task easily with his team. | 他很容易就完成了任务。 | abstract task | ok | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 29 | w7 | accident | We should accident this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accident habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
| 30 | w8 | accompany | We should accompany this old habit within one short month. | 我们应该在一个月内改掉这个旧习惯。 | accompany habit | FAIL | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ | ☐ |
