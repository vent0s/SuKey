# 词库与授权合规核查 — 里程碑

完成本工作区后，SuKey 已查清候选引擎、前端模块及原生传递依赖与 `GPL-3.0-only` 的合法组合条件，锁定首版可随安装包离线再分发的基础词表白名单与排除清单，并备齐 Phase 1 合入所需的第三方声明草稿。

**当前进度：第一至第三阶段核查已全部完成。** 审查结论已同步至 [上游调研](../../../../../docs/research/upstream-evaluation.md) 与选型提案 [ADR 0003](../../../../../docs/decisions/0003-android-route-and-engine.md)，解除了 [上游构建与路线评估](../../phase0-upstream-eval/doc/里程碑-phase0-upstream-eval.md) 的跨工作区授权前置阻碍。待维护者确认选型 ADR 后，本工作区即可按 `archive-workspace` 规范归档。背景与约束见 [概述](概述.md)。

## 共用审查准则、文档出口与验证约定

- **核查红线**：遵循 [许可管理](../../../../../docs/legal/licensing.md) 四步审查法，固定 40 位提交哈希与文件 SHA-256，分开核查代码、输入方案、词表与语言模型；严禁引入商业专有词库或附加非商业限制（如 `CC BY-NC`）的语料。
- **正式文档归属**：在 Phase 1 实际合入第三方文件前，保持 [第三方声明](../../../../../THIRD_PARTY_NOTICES.md) 的零引入真实状态；本轮完整证据回写至 [上游调研](../../../../../docs/research/upstream-evaluation.md) 与 [ADR 0003](../../../../../docs/decisions/0003-android-route-and-engine.md)，准入条目草稿保存在历史实录中备查。
- **验证与公开审计**：核查方法与已执行命令结果见 [harness.md](harness.md)。

## 第一阶段：候选引擎、前端模块与原生传递依赖许可核查

结果摘要：已完成锁定提交下 `librime`（`BSD-3-Clause` 及 6 项 BSD/MIT/Apache/BSL 原生依赖）、`Trime`（`GPL-3.0-or-later` 及 8 个子模块）、`fcitx5` / `libime` / `kenlm`（`LGPL-2.1-or-later` + BSD 例外文件）、`fcitx5-chinese-addons`（确认零 `GPL-2.0-only` 文件，识别出必须剔除的 `scel2org5` 与 `cloudpinyin`）、`Xime`（排除无文件级 `-or-later` 声明的代码、品牌及无源码模型）和 `HeliBoard`（确认 `Apache-2.0 AND GPL-3.0-only` 与 `CC BY-SA 4.0` 图标边界）的逐项兼容性核定。完整矩阵见 [2026-12-13 核查实录](历史/2026-12-13-代码依赖与词表两层授权核查实录.md)，验收对应 [harness.md](harness.md) `DL-01`。本阶段**已完成**。

## 第二阶段：输入方案、基础词表与语言模型溯源

结果摘要：已完成两层向上溯源——确认 `rime-pinyin-simp`（`0c6861ef...`，`Apache-2.0`，单一 AOSP `PinyinIME` 源头，已记录文件级 SHA-256）可作为 100% 干净的首版全拼与九键共享词表基线；确认 `libime` 官方 `dict-20260907.tar.zst` 与 `lm_sc.arpa-20260629.tar.zst` 由 `REUSE.toml` 标注为 `LGPL-2.1-or-later` 但缺少原始训练语料明细；明确将混有论坛无证词源的 `rime-luna-pinyin`、含非商用词向量衍生表 `tencent.dict.yaml` 的 `rime-ice` 以及 `Xime` 未附源码的模型与膨胀词表列入排除清单。完整溯源记录见 [2026-12-13 核查实录](历史/2026-12-13-代码依赖与词表两层授权核查实录.md)，验收对应 [harness.md](harness.md) `DL-02`。本阶段**已完成**。

## 第三阶段：确定首批离线数据包清单与第三方声明准备

结果摘要：已产出 Phase 1 首选组合（`librime` + `rime-pinyin-simp` + SuKey 自有 `GPL-3.0-only` 全拼/九键方案）的准入白名单、排除项清单、GPLv3 对应源码分发义务说明以及可直接迁入 `THIRD_PARTY_NOTICES.md` 的标准化草稿，并汇入 [ADR 0003](../../../../../docs/decisions/0003-android-route-and-engine.md)。全文见 [2026-12-13 核查实录](历史/2026-12-13-代码依赖与词表两层授权核查实录.md)，验收对应 [harness.md](harness.md) `DL-03` 与 `DL-04`。本阶段**已完成**。

---

## 维护信息

- 工作区类型：常规实施工作区（开源合规与数据资产溯源）
- 所属规划索引：[devSchedule/README.md](../../../../../devSchedule/README.md)
- 最近更新：2026-12-13（完成 DL-01 至 DL-04 全部核查并归档实录）
- 正式文档出口：[upstream-evaluation.md](../../../../../docs/research/upstream-evaluation.md)、[0003-android-route-and-engine.md](../../../../../docs/decisions/0003-android-route-and-engine.md)、[roadmap.md](../../../../../docs/product/roadmap.md)、[THIRD_PARTY_NOTICES.md](../../../../../THIRD_PARTY_NOTICES.md)（Phase 1 实际合入时写入）
