# 归档快照 · 2026-12-13 Phase 0 技术选型与授权核查工作区

- **归档日期**：2026-12-13
- **来源路径**：`devSchedule/phase0-upstream-eval/`、`devSchedule/phase0-data-licensing/`
- **归档原因**：[ADR 0003（采用自研 Android 前端与薄桥接接入 librime 及袖珍拼音基线）](../../docs/decisions/0003-android-route-and-engine.md) 经维护者确认为“已接受”，Phase 0 收官并进入 Phase 1。原工作区的稳定结论已沉淀至 [上游调研](../../docs/research/upstream-evaluation.md)、[ADR 0003](../../docs/decisions/0003-android-route-and-engine.md) 与 [产品路线图](../../docs/product/roadmap.md)。
- **仍在使用的测试材料去向**：原 `phase0-upstream-eval/doc/harness.md` 中的合成测试样本集 `CS-01` 至 `CS-06` 已迁入活跃工作区 [phase1-engine-skeleton 的 harness.md](../../devSchedule/phase1-engine-skeleton/doc/harness.md) 及 Android 工程自动化回归测试（`android/app/src/test/`）。
- **原位置处理**：已在完成字节数、原始 SHA-256 比对及外向相对链接层级修正后移除 `devSchedule/` 下的原 Phase 0 目录，活跃规划索引见 [devSchedule/README.md](../../devSchedule/README.md)。

## 快照清单与 SHA-256 校验表

归档复制时首先逐项核对了全部 8 个源文件的原始字节大小与 SHA-256（完全一致）；随后因归档目录层级较原 `devSchedule/` 加深两层，为保持全仓 `node tools/check-docs.mjs` 相对链接有效，仅修正了指向仓库根与 `docs/` 的外向相对前缀 `../`，工作区内部与跨工作区相对链接及正文事实均保持原文未改。

| 归档内相对路径 | 原始字节 / 原始 SHA-256 | 修正外向链接后字节 / 最终 SHA-256 |
| --- | --- | --- |
| [devSchedule/phase0-upstream-eval/doc/里程碑-phase0-upstream-eval.md](devSchedule/phase0-upstream-eval/doc/里程碑-phase0-upstream-eval.md) | 6467<br>`b4713a576ffe2a2126a06669ec499dd05079b04f14bd760e7bd90ca6f5e5725c` | 6578<br>`1105380a9191e37610cd79afd3928519ca44e15053a54a91c55161528e213f59` |
| [devSchedule/phase0-upstream-eval/doc/概述.md](devSchedule/phase0-upstream-eval/doc/概述.md) | 3394<br>`53b3e8bf3b1cb103750117f4b0515a22e0dce94c78b1cdf1d129e6b5333179f2` | 3424<br>`24ea1bb84c5cb553e4c855632f159c50cbc44efa1f4e868913c1b37f27a55ac7` |
| [devSchedule/phase0-upstream-eval/doc/harness.md](devSchedule/phase0-upstream-eval/doc/harness.md) | 7348<br>`aa12d726bb3155dfd1340ceaae4fd24746c4c52b1fa8f62b5d05058fce1ca180` | 7354<br>`45024724ff51634bf220c27e8bdb8b027e773ac13fe08e18daaa85ded107f52c` |
| [devSchedule/phase0-upstream-eval/doc/历史/2026-12-13-上游发行包清单与源码硬边界核查实录.md](devSchedule/phase0-upstream-eval/doc/历史/2026-12-13-上游发行包清单与源码硬边界核查实录.md) | 10810<br>`16aa9872557b246a572d8483550012215d7182bfc62cda960235187eef13963d` | 10816<br>`54a6e09226d1dad911feb55692bc1ac5eeea444ea25d58a6767af3a61dccbf9f` |
| [devSchedule/phase0-data-licensing/doc/里程碑-phase0-data-licensing.md](devSchedule/phase0-data-licensing/doc/里程碑-phase0-data-licensing.md) | 4543<br>`8cc16787eccda1ec5cf374daf423fdc1efea2954a69ce3e7925076f9f3e98cf3` | 4630<br>`3845788ec0e475d5369b4dd1358477a60048c43a2f4e2dd7cbd1cef5d2e04b40` |
| [devSchedule/phase0-data-licensing/doc/概述.md](devSchedule/phase0-data-licensing/doc/概述.md) | 3039<br>`cfc419a966baae0694b27d4d6ee65bedc23e70d8b2d1dc00d3ee9a10281814cf` | 3063<br>`1fb39b63b4df73fe11d952f48c3a539cef993f26e074c48e471ecee87dabf6fc` |
| [devSchedule/phase0-data-licensing/doc/harness.md](devSchedule/phase0-data-licensing/doc/harness.md) | 4565<br>`9ad479a933214ae43db255807cffabe5d30ca6044dc0685384a5b0b07d060d1a` | 4583<br>`3c09dd14576063b879a6788e391c7c7637afcd3b9d4ecffa8dd27ae89365b04f` |
| [devSchedule/phase0-data-licensing/doc/历史/2026-12-13-代码依赖与词表两层授权核查实录.md](devSchedule/phase0-data-licensing/doc/历史/2026-12-13-代码依赖与词表两层授权核查实录.md) | 12580<br>`2cc32eb7764a8801f020ef928e105929e8536737e5c20d3a2059798bcb35d9f5` | 12580<br>`2cc32eb7764a8801f020ef928e105929e8536737e5c20d3a2059798bcb35d9f5` |

## 校验方式

在仓库根目录执行 PowerShell `Get-FileHash -Algorithm SHA256` 比对上表最终 SHA-256，并运行 `node tools/check-docs.mjs` 与 `node tools/audit.mjs worktree` 确认链接完整且无隐私审计命中。
